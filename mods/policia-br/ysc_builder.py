#!/usr/bin/env python3
"""
Clean GTA V Android (Grand-V Mobile / RAGE x64 BankRelease RSC7 v12) .ysc Compiler & Packer.
Uses 100% hardware-extracted native hashes from libmuguet.so (scratch/muguet_natives.json).
"""
import json, os, struct, zlib
import rpf7_android as rpf
import disasm_ysc

NATIVES_PATH = "/home/yran/.gemini/antigravity/brain/5e59d3f9-d812-4598-8403-ec7e6d7c3503/scratch/muguet_natives.json"
with open(NATIVES_PATH) as _f:
    NATIVE_DB = {k: int(v, 16) for k, v in json.load(_f).items()}

# Extra 3 WASM/debug natives observed directly in original appcheats.ysc
NATIVE_DB.setdefault("_WASM_GET_VEH_MODEL", 0x0C5271CF0CCAF6E4)
NATIVE_DB.setdefault("_APPCHEATS_UNK42", 0x096BF1FE3E5D27D2)
NATIVE_DB.setdefault("_APPCHEATS_UNK43", 0x98119E8AEBFADF2E)

def joaat(s: str) -> int:
    h = 0
    for c in s.lower().encode("latin1"):
        h = (h + c) & 0xFFFFFFFF
        h = (h + (h << 10)) & 0xFFFFFFFF
        h ^= (h >> 6)
    h = (h + (h << 3)) & 0xFFFFFFFF
    h ^= (h >> 11)
    h = (h + (h << 15)) & 0xFFFFFFFF
    return h

def rotr64(val: int, r: int) -> int:
    r &= 63
    if r == 0:
        return val & 0xFFFFFFFFFFFFFFFF
    return ((val >> r) | (val << (64 - r))) & 0xFFFFFFFFFFFFFFFF

def align16(n: int) -> int:
    return (n + 15) & ~15

def rsc7_sys_flags_single_page(page_size: int) -> int:
    # Single virtual page sizes for base = 0x2000 (shift = 0):
    # n1=0x2000 (bit 17), n2=0x4000 (bit 11), n4=0x8000 (bit 7), n8=0x10000 (bit 5), n16=0x20000 (bit 4)
    table = {
        0x2000:  1 << 17,
        0x4000:  1 << 11,
        0x8000:  1 << 7,
        0x10000: 1 << 5,
        0x20000: 1 << 4,
    }
    if page_size not in table:
        raise ValueError(f"Unsupported single-page size {hex(page_size)}")
    return table[page_size]

class YscScript:
    def __init__(self, name: str, static_cnt: int = 0, param_cnt: int = 0,
                 globals_sig: int = 0xFEA8BE0E, global_block: int = 0, global_size: int = 0):
        self.name = name
        self.static_cnt = static_cnt
        self.param_cnt = param_cnt
        self.globals_sig = globals_sig
        self.global_block = global_block
        self.global_size = global_size
        self.code = bytearray()
        self.strings = bytearray()
        self.str_map = {}
        self.natives = []
        self.nat_map = {}
        self.labels = {}
        self.funcs = {}
        self.fixups = []  # list of (pos, kind, target_name)
        self._lbl_seq = 0
        self.statics_init = {}  # static_idx -> u64 initial value

    def new_label(self, prefix="L"):
        self._lbl_seq += 1
        return f"__{prefix}_{self._lbl_seq}"

    def _guard_page(self, insn_len: int):
        # Prevent any instruction from crossing a 0x4000 RAGE code page boundary
        rem = 0x4000 - (len(self.code) & 0x3FFF)
        if insn_len > rem:
            self.code.extend(b"\x00" * rem)

    def _emit(self, raw: bytes):
        self._guard_page(len(raw))
        pos = len(self.code)
        self.code.extend(raw)
        return pos

    def label(self, name: str):
        if name in self.labels:
            raise ValueError(f"Duplicate label {name}")
        self.labels[name] = len(self.code)

    def func(self, name: str, params: int = 0, num_locals: int = 0):
        """Begin a function. Args are local 0..params-1; locals start at params+2."""
        frame_size = params + 2 + num_locals
        nm_bytes = name.encode("latin1") + b"\x00" if name else b""
        if len(nm_bytes) > 255:
            nm_bytes = nm_bytes[:254] + b"\x00"
        insn = bytes([0x2D, params]) + struct.pack("<H", frame_size) + bytes([len(nm_bytes)]) + nm_bytes
        pos = self._emit(insn)
        self.funcs[name] = pos
        self.labels[f"FUNC:{name}"] = pos
        return pos

    def ret(self, params: int, returns: int = 0):
        self._emit(bytes([0x2E, params, returns]))

    # --- Constants ---
    def push_int(self, v: int):
        v = int(v)
        if -1 <= v <= 7:
            self._emit(bytes([0x71 + v]))
        elif 0 <= v <= 255:
            self._emit(bytes([0x25, v]))
        elif -32768 <= v <= 32767:
            self._emit(b"\x43" + struct.pack("<h", v))
        elif 0 <= v <= 0xFFFFFF:
            self._emit(bytes([0x64, v & 0xFF, (v >> 8) & 0xFF, (v >> 16) & 0xFF]))
        else:
            self._emit(b"\x28" + struct.pack("<I", v & 0xFFFFFFFF))

    def push_u32(self, v: int):
        self._emit(b"\x28" + struct.pack("<I", v & 0xFFFFFFFF))

    def push_hash(self, s: str):
        self.push_u32(joaat(s))

    def push_float(self, v: float):
        v = float(v)
        if v in (-1.0, 0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0):
            self._emit(bytes([0x7A + int(v)]))
        else:
            self._emit(b"\x29" + struct.pack("<f", v))

    def add_str(self, s: str) -> int:
        if s in self.str_map:
            return self.str_map[s]
        b = s.encode("latin1") + b"\x00"
        # Ensure string does not cross 0x4000 string page boundary
        rem = 0x4000 - (len(self.strings) & 0x3FFF)
        if len(b) > rem:
            self.strings.extend(b"\x00" * rem)
        off = len(self.strings)
        self.strings.extend(b)
        self.str_map[s] = off
        return off

    def push_str(self, s: str):
        off = self.add_str(s)
        self.push_int(off)
        self._emit(b"\x66")  # STRING

    # --- Arithmetic / Logic / Stack ---
    def nop(self):   self._emit(b"\x00")
    def iadd(self):  self._emit(b"\x01")
    def isub(self):  self._emit(b"\x02")
    def imul(self):  self._emit(b"\x03")
    def idiv(self):  self._emit(b"\x04")
    def imod(self):  self._emit(b"\x05")
    def inot(self):  self._emit(b"\x06")
    def ineg(self):  self._emit(b"\x07")
    def ieq(self):   self._emit(b"\x08")
    def ine(self):   self._emit(b"\x09")
    def igt(self):   self._emit(b"\x0A")
    def ige(self):   self._emit(b"\x0B")
    def ilt(self):   self._emit(b"\x0C")
    def ile(self):   self._emit(b"\x0D")
    def fadd(self):  self._emit(b"\x0E")
    def fsub(self):  self._emit(b"\x0F")
    def fmul(self):  self._emit(b"\x10")
    def fdiv(self):  self._emit(b"\x11")
    def fmod(self):  self._emit(b"\x12")
    def fneg(self):  self._emit(b"\x13")
    def feq(self):   self._emit(b"\x14")
    def fne(self):   self._emit(b"\x15")
    def fgt(self):   self._emit(b"\x16")
    def fge(self):   self._emit(b"\x17")
    def flt(self):   self._emit(b"\x18")
    def fle(self):   self._emit(b"\x19")
    def iand(self):  self._emit(b"\x1F")
    def ior(self):   self._emit(b"\x20")
    def ixor(self):  self._emit(b"\x21")
    def i2f(self):   self._emit(b"\x22")
    def f2i(self):   self._emit(b"\x23")
    def dup(self):   self._emit(b"\x2A")
    def drop(self):  self._emit(b"\x2B")
    def load(self):  self._emit(b"\x2F")
    def store(self): self._emit(b"\x30")
    def load_n(self):  self._emit(b"\x32")
    def store_n(self): self._emit(b"\x33")

    def iadd_u8(self, n: int): self._emit(bytes([0x3D, n]))
    def ioffset_u8(self, n: int): self._emit(bytes([0x40, n]))
    def ioffset_u8_load(self, n: int): self._emit(bytes([0x41, n]))
    def ioffset_u8_store(self, n: int): self._emit(bytes([0x42, n]))

    # --- Locals / Statics / Globals ---
    def addr_local(self, i: int):
        if i <= 255: self._emit(bytes([0x37, i]))
        else: self._emit(b"\x4C" + struct.pack("<H", i))

    def load_local(self, i: int):
        if i <= 255: self._emit(bytes([0x38, i]))
        else: self._emit(b"\x4D" + struct.pack("<H", i))

    def store_local(self, i: int):
        if i <= 255: self._emit(bytes([0x39, i]))
        else: self._emit(b"\x4E" + struct.pack("<H", i))

    def addr_static(self, i: int):
        if i <= 255: self._emit(bytes([0x3A, i]))
        else: self._emit(b"\x4F" + struct.pack("<H", i))

    def load_static(self, i: int):
        if i <= 255: self._emit(bytes([0x3B, i]))
        else: self._emit(b"\x50" + struct.pack("<H", i))

    def store_static(self, i: int):
        if i <= 255: self._emit(bytes([0x3C, i]))
        else: self._emit(b"\x51" + struct.pack("<H", i))

    def addr_global(self, i: int):
        if i <= 0xFFFF: self._emit(b"\x52" + struct.pack("<H", i))
        else: self._emit(bytes([0x5E, i & 0xFF, (i >> 8) & 0xFF, (i >> 16) & 0xFF]))

    def load_global(self, i: int):
        if i <= 0xFFFF: self._emit(b"\x53" + struct.pack("<H", i))
        else: self._emit(bytes([0x5F, i & 0xFF, (i >> 8) & 0xFF, (i >> 16) & 0xFF]))

    def store_global(self, i: int):
        if i <= 0xFFFF: self._emit(b"\x54" + struct.pack("<H", i))
        else: self._emit(bytes([0x60, i & 0xFF, (i >> 8) & 0xFF, (i >> 16) & 0xFF]))

    def array_addr(self, elem_size: int = 1):
        self._emit(bytes([0x34, elem_size]))

    def array_load(self, elem_size: int = 1):
        self._emit(bytes([0x35, elem_size]))

    def array_store(self, elem_size: int = 1):
        self._emit(bytes([0x36, elem_size]))

    # --- Control Flow ---
    def _branch(self, op: int, target: str):
        pos = self._emit(bytes([op, 0, 0]))
        self.fixups.append((pos + 1, "j16", target))

    def j(self, target: str):      self._branch(0x55, target)
    def jz(self, target: str):     self._branch(0x56, target)
    def ieq_jz(self, target: str): self._branch(0x57, target)
    def ine_jz(self, target: str): self._branch(0x58, target)
    def igt_jz(self, target: str): self._branch(0x59, target)
    def ige_jz(self, target: str): self._branch(0x5A, target)
    def ilt_jz(self, target: str): self._branch(0x5B, target)
    def ile_jz(self, target: str): self._branch(0x5C, target)

    def call(self, func_name: str):
        pos = self._emit(b"\x5D\x00\x00\x00")
        self.fixups.append((pos + 1, "u24", f"FUNC:{func_name}"))

    def switch(self, cases: list):
        """cases = list of (int_value, target_label)"""
        insn_len = 2 + 6 * len(cases)
        self._guard_page(insn_len)
        self.code.append(0x65)
        self.code.append(len(cases))
        for val, lbl in cases:
            self.code.extend(struct.pack("<i", val))
            fix_pos = len(self.code)
            self.code.extend(b"\x00\x00")
            self.fixups.append((fix_pos, "j16", lbl))

    # --- Natives ---
    def add_native(self, name_or_hash) -> int:
        if isinstance(name_or_hash, int):
            h = name_or_hash
        else:
            if name_or_hash not in NATIVE_DB:
                raise KeyError(f"Native '{name_or_hash}' not in libmuguet.so NATIVE_DB!")
            h = NATIVE_DB[name_or_hash]
        if h not in self.nat_map:
            self.nat_map[h] = len(self.natives)
            self.natives.append(h)
        return self.nat_map[h]

    def native(self, name_or_hash, argc: int, ret: int = 0):
        idx = self.add_native(name_or_hash)
        b0 = ((argc & 0x3F) << 2) | (ret & 3)
        self._emit(bytes([0x2C, b0, (idx >> 8) & 0xFF, idx & 0xFF]))

    # --- Convenience vector helpers ---
    def store_vec3_local(self, base_local: int):
        """Pops x, y, z (pushed as x, y, z from a ret=3 native) into local[base..base+2]."""
        self.push_int(3)
        self.addr_local(base_local)
        self.store_n()

    def load_vec3_local(self, base_local: int):
        """Pushes local[base..base+2] onto stack (as x, y, z)."""
        self.push_int(3)
        self.addr_local(base_local)
        self.load_n()

    # --- Finalize & Pack ---
    def resolve(self):
        for pos, kind, target in self.fixups:
            if target not in self.labels:
                raise KeyError(f"Unresolved label/func: {target}")
            t = self.labels[target]
            if kind == "j16":
                rel = t - (pos + 2)
                if not (-32768 <= rel <= 32767):
                    raise OverflowError(f"Jump out of range for {target}: {rel}")
                struct.pack_into("<h", self.code, pos, rel)
            elif kind == "u24":
                self.code[pos]     = t & 0xFF
                self.code[pos + 1] = (t >> 8) & 0xFF
                self.code[pos + 2] = (t >> 16) & 0xFF

    def build_raw(self) -> tuple:
        """Returns (decompressed_bytes, sys_flags, gfx_flags)."""
        self.resolve()
        code = bytes(self.code)
        code_sz = len(code)
        strings = bytes(self.strings)
        str_sz = len(strings)
        nat_cnt = len(self.natives)

        n_code_pages = max(1, (code_sz + 0x3FFF) // 0x4000)
        n_str_pages = (str_sz + 0x3FFF) // 0x4000 if str_sz > 0 else 0
        has_globals = self.global_size > 0
        n_glob_pages = (self.global_size + 0x3FFFF) // 0x40000 if has_globals else 0

        # Layout everything cleanly inside a single virtual page (up to 128 KB)!
        cur = 0x80
        statics_off = 0
        if self.static_cnt > 0:
            statics_off = cur
            cur = align16(cur + self.static_cnt * 8)

        code_off = cur
        cur = align16(cur + code_sz)

        natives_off = 0
        if nat_cnt > 0:
            natives_off = cur
            cur = align16(cur + nat_cnt * 8)

        globals_data_off = 0
        globals_tbl_off = 0
        if has_globals:
            globals_data_off = cur
            cur = align16(cur + self.global_size * 8)
            globals_tbl_off = cur
            cur = align16(cur + n_glob_pages * 8)

        strings_off = 0
        strings_tbl_off = 0
        if str_sz > 0:
            strings_off = cur
            cur = align16(cur + str_sz)
            strings_tbl_off = cur
            cur = align16(cur + n_str_pages * 8)

        pagemap_off = cur
        cur = align16(cur + 32)

        code_tbl_off = cur
        cur = align16(cur + n_code_pages * 8)

        name_bytes = self.name.encode("latin1") + b"\x00"
        name_off = cur
        cur = align16(cur + len(name_bytes))

        # Pick smallest single page >= cur
        page_sz = None
        for cand in (0x2000, 0x4000, 0x8000, 0x10000, 0x20000):
            if cur <= cand:
                page_sz = cand
                break
        if page_sz is None:
            raise MemoryError(f"Script {self.name} too large ({cur} bytes > 128KB)")

        buf = bytearray(page_sz)
        P = 0x50000000

        global_cnt_field = ((self.global_block & 0x3F) << 18) | (self.global_size & 0x3FFFF) if has_globals else 0

        # Write 128-byte scrProgram header
        struct.pack_into(
            "<QQQIIIIIIQQQQQIIQQIIQ", buf, 0,
            0x00007FF717E9B3A8,          # vtable
            P | pagemap_off,             # pageMap
            P | code_tbl_off,            # codeBlocksPtr
            self.globals_sig,            # globalsSignature
            code_sz,                     # codeSize
            self.param_cnt,              # parameterCount
            self.static_cnt,             # staticCount
            global_cnt_field,            # globalCount (with block in bits 18..23)
            nat_cnt,                     # nativeCount
            (P | statics_off) if statics_off else 0,
            (P | globals_tbl_off) if globals_tbl_off else 0,
            (P | natives_off) if natives_off else 0,
            0, 0,                        # unk48, unk50
            joaat(self.name),            # nameHash
            1,                           # refCount
            P | name_off,                # scriptNamePtr
            (P | strings_tbl_off) if strings_tbl_off else 0,
            str_sz,                      # stringSize
            0,                           # unk74
            0,                           # unk78
        )

        # Statics initial values
        if statics_off:
            for idx, val in self.statics_init.items():
                struct.pack_into("<Q", buf, statics_off + idx * 8, val & 0xFFFFFFFFFFFFFFFF)

        # Code
        buf[code_off:code_off + code_sz] = code
        for i in range(n_code_pages):
            struct.pack_into("<Q", buf, code_tbl_off + i * 8, P | (code_off + i * 0x4000))

        # Natives (rotated right by (i + code_sz) & 63 so engine rotl recovers exact hash!)
        for i, h in enumerate(self.natives):
            enc_h = rotr64(h, (i + code_sz) & 63)
            struct.pack_into("<Q", buf, natives_off + i * 8, enc_h)

        # Globals
        if has_globals:
            for i in range(n_glob_pages):
                struct.pack_into("<Q", buf, globals_tbl_off + i * 8, P | (globals_data_off + i * 0x40000 * 8))

        # Strings
        if str_sz > 0:
            buf[strings_off:strings_off + str_sz] = strings
            for i in range(n_str_pages):
                struct.pack_into("<Q", buf, strings_tbl_off + i * 8, P | (strings_off + i * 0x4000))

        # PageMap: [0, num_pages=1, 0, 0]
        struct.pack_into("<4Q", buf, pagemap_off, 0, 1, 0, 0)

        # Script name
        buf[name_off:name_off + len(name_bytes)] = name_bytes

        sys_flags = rsc7_sys_flags_single_page(page_sz)
        gfx_flags = 0xC0000000  # version low nibble = 12 (0xC)
        return bytes(buf), sys_flags, gfx_flags

    def build_rsc7(self, verify: bool = True) -> tuple:
        """Returns (rsc7_encrypted_bytes, sys_flags, gfx_flags) ready for script_wasm.rpf!"""
        raw, sys_flags, gfx_flags = self.build_raw()
        if verify:
            y = disasm_ysc.parse_ysc(raw)
            assert y["name"] == self.name, f"Name mismatch: {y['name']}"
            assert y["natives"] == self.natives, "Native round-trip mismatch!"
            txt = disasm_ysc.disasm(y)
            assert "???" not in txt, f"Unknown opcode in compiled {self.name}!"
        comp = rpf.raw_deflate(raw)
        enc = rpf.aes1_enc(comp)
        hdr = struct.pack("<4s3I", b"RSC7", 12, sys_flags, gfx_flags)
        return hdr + enc, sys_flags, gfx_flags


def pack_script_wasm_rpf(orig_rpf_path: str, replace_map: dict, add_map: dict, out_path: str):
    """
    Repacks script_wasm.rpf keeping all untouched entries byte-for-byte intact,
    replacing any entry in replace_map {name: (rsc7_bytes, sys_flags, gfx_flags)},
    and adding any new .ysc scripts in add_map {name: (rsc7_bytes, sys_flags, gfx_flags)}.
    """
    with open(orig_rpf_path, "rb") as f:
        orig = f.read()
    magic, cnt, nlen, enc_flag = struct.unpack_from("<4I", orig, 0)
    assert magic == 0x52504637 and enc_flag == 0x0FFFFFF9
    ent_raw = rpf.aes1_dec(orig[16:16 + cnt * 16])
    nam_raw = rpf.aes1_dec(orig[16 + cnt * 16:16 + cnt * 16 + nlen])

    entries = []  # list of (name, is_res, data_bytes, w2, w3)
    for i in range(1, cnt):
        b = ent_raw[i * 16:(i + 1) * 16]
        no = struct.unpack_from("<H", b, 0)[0]
        nm = nam_raw[no:nam_raw.index(b"\x00", no)].decode("ascii")
        csz = b[2] | (b[3] << 8) | (b[4] << 16)
        off_raw = b[5] | (b[6] << 8) | (b[7] << 16)
        is_res = bool(off_raw & 0x800000)
        off = (off_raw & 0x7FFFFF) * 512
        w2, w3 = struct.unpack_from("<2I", b, 8)
        if nm in replace_map:
            blob, sf, gf = replace_map[nm]
            entries.append((nm, True, blob, sf, gf))
        else:
            sz = csz if csz > 0 else w2
            entries.append((nm, is_res, orig[off:off + sz], w2, w3))

    for nm, (blob, sf, gf) in add_map.items():
        entries.append((nm, True, blob, sf, gf))

    # Build names table (root "" at 0, then sorted entries — wait: GTA V sorts entries by name!)
    entries.sort(key=lambda x: x[0].lower())
    names_buf = bytearray(b"\x00")
    name_offs = []
    for nm, *_ in entries:
        name_offs.append(len(names_buf))
        names_buf.extend(nm.encode("ascii") + b"\x00")
    while len(names_buf) % 16 != 0:
        names_buf.append(0)

    total_cnt = 1 + len(entries)
    hdr_total = rpf.align512(16 + total_cnt * 16 + len(names_buf))

    data_buf = bytearray()
    ent_table = bytearray()
    # Root directory entry [0]
    ent_table.extend(struct.pack("<IIII", 0, 0x7FFFFF00, 1, len(entries)))

    for idx, (nm, is_res, blob, w2, w3) in enumerate(entries):
        off_bytes = hdr_total + len(data_buf)
        assert off_bytes % 512 == 0
        off_blocks = off_bytes // 512
        if is_res:
            off_blocks |= 0x800000
        csz = len(blob)
        no = name_offs[idx]
        rec = bytearray(16)
        struct.pack_into("<H", rec, 0, no)
        rec[2] = csz & 0xFF
        rec[3] = (csz >> 8) & 0xFF
        rec[4] = (csz >> 16) & 0xFF
        rec[5] = off_blocks & 0xFF
        rec[6] = (off_blocks >> 8) & 0xFF
        rec[7] = (off_blocks >> 16) & 0xFF
        struct.pack_into("<2I", rec, 8, w2, w3)
        ent_table.extend(rec)

        data_buf.extend(blob)
        pad = rpf.align512(len(data_buf)) - len(data_buf)
        if pad:
            data_buf.extend(b"\x00" * pad)

    rpf_hdr = struct.pack("<4I", 0x52504637, total_cnt, len(names_buf), 0x0FFFFFF9)
    enc_ent = rpf.aes1_enc(bytes(ent_table))
    enc_nam = rpf.aes1_enc(bytes(names_buf))

    out = bytearray(rpf_hdr)
    out.extend(enc_ent)
    out.extend(enc_nam)
    if len(out) < hdr_total:
        out.extend(b"\x00" * (hdr_total - len(out)))
    out.extend(data_buf)

    with open(out_path, "wb") as f:
        f.write(out)
    return len(out)

if __name__ == "__main__":
    # Quick self-test
    s = YscScript("test_smoke", static_cnt=4, global_block=15, global_size=32)
    s.func("__MAIN", params=0, num_locals=1)
    s.push_str("SMOKE OK")
    s.native("CPRINTLN", 1, 0)
    s.push_int(0)
    s.native("WAIT", 1, 0)
    s.native("TERMINATE_THIS_THREAD", 0, 0)
    s.ret(0, 0)
    blob, sf, gf = s.build_rsc7(verify=True)
    print(f"Self-test PASSED! rsc7_len={len(blob)} sys_flags={hex(sf)} gfx_flags={hex(gf)}")
