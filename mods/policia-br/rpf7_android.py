#!/usr/bin/env python3
"""
Native RPF7 (0x0ffffff9, 1-round AES-256-ECB + Zstd resources) builder & verifier
for GTA V Android Port (Muguet / com.playgta5.launcher).
"""
import os, struct, zlib, subprocess
from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes

ANDROID_RPF7_KEY = bytes.fromhex(
    "b38973af8b9e263a8df170321442b3938bd3f21fa4d04dff882e04660ff99dfd"
)
RPF7_MAGIC = 0x52504637  # 'RPF7'
RPF7_ENC_AES1 = 0x0FFFFFF9

def aes1_enc(data: bytes) -> bytes:
    n = (len(data) // 16) * 16
    if n == 0:
        return data
    enc = Cipher(algorithms.AES(ANDROID_RPF7_KEY), modes.ECB()).encryptor()
    return enc.update(data[:n]) + data[n:]

def aes1_dec(data: bytes) -> bytes:
    n = (len(data) // 16) * 16
    if n == 0:
        return data
    dec = Cipher(algorithms.AES(ANDROID_RPF7_KEY), modes.ECB()).decryptor()
    return dec.update(data[:n]) + data[n:]

def raw_deflate(data: bytes, level: int = 6) -> bytes:
    c = zlib.compressobj(level, zlib.DEFLATED, -15)
    return c.compress(data) + c.flush()

def zstd_compress(data: bytes, level: int = 3) -> bytes:
    p = subprocess.run(["zstd", f"-{level}", "-c", "-q"], input=data, capture_output=True)
    if p.returncode != 0:
        raise RuntimeError(f"zstd failed: {p.stderr.decode(errors='replace')}")
    return p.stdout

def align512(n: int) -> int:
    return (n + 511) & ~511

def align16(n: int) -> int:
    return (n + 15) & ~15

class RpfNode:
    def __init__(self, name: str, is_dir: bool = False):
        self.name = name
        self.is_dir = is_dir
        self.children = {}  # lower_name -> RpfNode
        # File properties:
        self.is_resource = False
        self.payload = b""        # Stored payload bytes (already compressed/encrypted if needed)
        self.uncompressed_size = 0
        self.compressed_size = 0  # 0 for uncompressed binary (nested .rpf / .awc)
        self.is_encrypted = 0     # 1 for AES1 binary, 0 for raw binary
        self.sys_flags = 0
        self.gfx_flags = 0

class Rpf7Builder:
    def __init__(self):
        self.root = RpfNode("", is_dir=True)

    def _ensure_dir(self, parts):
        cur = self.root
        for part in parts:
            k = part.lower()
            if k not in cur.children:
                cur.children[k] = RpfNode(part, is_dir=True)
            cur = cur.children[k]
        return cur

    def add_binary(self, rel_path: str, raw_bytes: bytes, compress_and_encrypt: bool = True):
        parts = [p for p in rel_path.replace("\\", "/").split("/") if p]
        parent = self._ensure_dir(parts[:-1])
        node = RpfNode(parts[-1], is_dir=False)
        node.is_resource = False
        if compress_and_encrypt:
            comp = raw_deflate(raw_bytes)
            node.payload = aes1_enc(comp)
            node.compressed_size = len(node.payload)
            node.uncompressed_size = len(raw_bytes)
            node.is_encrypted = 1
        else:
            # Nested .rpf or raw .awc: stored uncompressed & unencrypted (csz=0, w2=size, w3=0)
            node.payload = raw_bytes
            node.compressed_size = 0
            node.uncompressed_size = len(raw_bytes)
            node.is_encrypted = 0
        parent.children[node.name.lower()] = node

    def add_resource(self, rel_path: str, decompressed_rsc7_body: bytes, version: int, sys_flags: int, gfx_flags: int, zstd_level: int = 3):
        parts = [p for p in rel_path.replace("\\", "/").split("/") if p]
        parent = self._ensure_dir(parts[:-1])
        node = RpfNode(parts[-1], is_dir=False)
        node.is_resource = True
        node.sys_flags = sys_flags
        node.gfx_flags = gfx_flags
        zdata = zstd_compress(decompressed_rsc7_body, level=zstd_level)
        # 16-byte RSC7 header + unencrypted zstd stream (exact Android Muguet format!)
        hdr16 = struct.pack("<4sIII", b"RSC7", version, sys_flags, gfx_flags)
        full = hdr16 + zdata
        if len(full) >= 0xFFFFFF:
            # Re-try higher zstd compression if > 16MB
            zdata = zstd_compress(decompressed_rsc7_body, level=9)
            full = hdr16 + zdata
        if len(full) >= 0xFFFFFF:
            raise ValueError(f"Resource {rel_path} still >= 16MB after zstd-9 ({len(full):,} B)")
        node.payload = full
        node.compressed_size = len(full)
        parent.children[node.name.lower()] = node

    def build_bytes(self) -> bytes:
        # Breadth-first allocation so every directory's children are contiguous and sorted by ASCII lowercase!
        entries_list = [self.root]
        name_map = {"": 0}
        names_buf = bytearray(b"\x00")

        def add_name(name: str) -> int:
            if name in name_map:
                return name_map[name]
            off = len(names_buf)
            names_buf.extend(name.encode("ascii") + b"\x00")
            name_map[name] = off
            return off

        dir_ranges = {}  # id(node) -> (start_idx, count)
        queue = [self.root]
        while queue:
            cur = queue.pop(0)
            sorted_kids = [cur.children[k] for k in sorted(cur.children.keys())]
            start_idx = len(entries_list)
            for kid in sorted_kids:
                add_name(kid.name)
                entries_list.append(kid)
                if kid.is_dir:
                    queue.append(kid)
            dir_ranges[id(cur)] = (start_idx, len(sorted_kids))

        # Pad names_buf to 16-byte alignment
        while len(names_buf) % 16 != 0:
            names_buf.append(0)

        ecnt = len(entries_list)
        nlen = len(names_buf)
        data_start = align512(16 + ecnt * 16 + nlen)

        # Assign 512-byte sector offsets to all files
        cur_off = data_start
        file_offsets = {}
        for idx, node in enumerate(entries_list):
            if not node.is_dir:
                assert cur_off % 512 == 0
                file_offsets[idx] = cur_off
                cur_off = align512(cur_off + len(node.payload))

        # Build unencrypted entries table
        entries_raw = bytearray(ecnt * 16)
        for idx, node in enumerate(entries_list):
            noff = name_map[node.name]
            if node.is_dir:
                first_child, child_cnt = dir_ranges[id(node)]
                struct.pack_into("<IIII", entries_raw, idx * 16, noff, 0x7FFFFF00, first_child, child_cnt)
            elif node.is_resource:
                off_s = file_offsets[idx] // 512
                assert off_s < 0x800000, f"Offset overflow for {node.name}"
                csz = node.compressed_size
                e = bytearray(16)
                struct.pack_into("<H", e, 0, noff)
                e[2] = csz & 0xFF
                e[3] = (csz >> 8) & 0xFF
                e[4] = (csz >> 16) & 0xFF
                e[5] = off_s & 0xFF
                e[6] = (off_s >> 8) & 0xFF
                e[7] = ((off_s >> 16) & 0x7F) | 0x80
                struct.pack_into("<II", e, 8, node.sys_flags, node.gfx_flags)
                entries_raw[idx*16:(idx+1)*16] = e
            else:
                off_s = file_offsets[idx] // 512
                assert off_s < 0x1000000, f"Offset overflow for {node.name}"
                csz = node.compressed_size
                e = bytearray(16)
                struct.pack_into("<H", e, 0, noff)
                e[2] = csz & 0xFF
                e[3] = (csz >> 8) & 0xFF
                e[4] = (csz >> 16) & 0xFF
                e[5] = off_s & 0xFF
                e[6] = (off_s >> 8) & 0xFF
                e[7] = (off_s >> 16) & 0xFF
                struct.pack_into("<II", e, 8, node.uncompressed_size, node.is_encrypted)
                entries_raw[idx*16:(idx+1)*16] = e

        # Encrypt entries + names with 1-round AES-256-ECB
        enc_entries = aes1_enc(bytes(entries_raw))
        enc_names = aes1_enc(bytes(names_buf))

        out = bytearray(cur_off)
        struct.pack_into("<IIII", out, 0, RPF7_MAGIC, ecnt, nlen, RPF7_ENC_AES1)
        out[16:16 + len(enc_entries)] = enc_entries
        out[16 + len(enc_entries):16 + len(enc_entries) + len(enc_names)] = enc_names
        for idx, off in file_offsets.items():
            pl = entries_list[idx].payload
            out[off:off + len(pl)] = pl
        return bytes(out)

def verify_rpf7(data: bytes, depth: int = 0) -> list:
    ver, ecnt, nlen, enc = struct.unpack_from("<IIII", data, 0)
    assert ver == RPF7_MAGIC and enc == RPF7_ENC_AES1
    er = aes1_dec(data[16:16 + ecnt*16])
    nr = aes1_dec(data[16 + ecnt*16:16 + ecnt*16 + nlen])
    def gn(no): return nr[no:nr.index(0, no)].decode("ascii")
    results = []
    def walk(idx, cur):
        e = er[idx*16:(idx+1)*16]
        w0, w1, w2, w3 = struct.unpack("<IIII", e)
        if w1 == 0x7FFFFF00:
            nm = gn(w0 & 0xFFFF) if idx != 0 else ""
            sub = (cur + "/" + nm).strip("/") if nm else cur
            # Verify sorted order inside every directory!
            kid_names = []
            for c in range(w2, w2 + w3):
                ce = er[c*16:(c+1)*16]
                kn = gn(struct.unpack_from("<H", ce, 0)[0]).lower()
                kid_names.append(kn)
            assert kid_names == sorted(kid_names), f"Unsorted dir {sub}: {kid_names}"
            for c in range(w2, w2 + w3):
                walk(c, sub)
        else:
            is_res = (w1 & 0x80000000) != 0
            nm = gn(struct.unpack_from("<H", e, 0)[0])
            full = (cur + "/" + nm).strip("/")
            csz = e[2] | (e[3]<<8) | (e[4]<<16)
            off_s = e[5] | (e[6]<<8) | ((e[7] & (0x7F if is_res else 0xFF))<<16)
            off = off_s * 512
            if is_res:
                pl = data[off:off + csz]
                assert pl[:4] == b"RSC7" and pl[16:20] == b"\x28\xb5\x2f\xfd", f"Bad RSC7+Zstd on {full}"
                results.append((full, "RES", csz))
            else:
                sz = csz if csz > 0 else w2
                pl = data[off:off + sz]
                if w3 == 1:
                    dec = zlib.decompress(aes1_dec(pl), -15)
                    assert len(dec) == w2
                elif full.lower().endswith(".rpf") and depth < 2:
                    results.extend(verify_rpf7(pl, depth + 1))
                results.append((full, "BIN", sz))
    walk(0, "")
    return results

if __name__ == "__main__":
    # Self-test roundtrip!
    inner = Rpf7Builder()
    inner.add_resource("test.ytd", b"HELLO_RSC7_BODY" * 100, 13, 0x00020000, 0xD0020100)
    inner_bytes = inner.build_bytes()
    outer = Rpf7Builder()
    outer.add_binary("setup2.xml", b"<SSetupData/>", True)
    outer.add_binary("content.xml", b"<CDataFileMgr__ContentsOfDataFileXml/>", True)
    outer.add_binary("x64/levels/gta5/vehicles.rpf", inner_bytes, False)
    outer_bytes = outer.build_bytes()
    res = verify_rpf7(outer_bytes)
    print(f"SELF-TEST PASSED! outer={len(outer_bytes):,} B, entries={res}")
