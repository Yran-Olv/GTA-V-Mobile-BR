#!/usr/bin/env python3
"""
Builds a lightweight Android-native EUP DLC pack (`x64/dlcPacks/eup/dlc.rpf`)
from the PC `eup/dlc.rpf`, keeping only the Android-compatible `mp_m_freemode_01`
component folders + props so all 5 Brazilian police uniforms work on mobile.
"""
import os, struct, sys, zlib
sys.path.insert(0, "/home/yran/.gemini/antigravity/brain/5e59d3f9-d812-4598-8403-ec7e6d7c3503/scratch")
import rpf7_android as rpf

EUP_PC_RPF = "/home/yran/Downloads/Mod Policia (GTA V Legacy)/mods/update/x64/dlcpacks/eup/dlc.rpf"
OUT_DIR    = "/home/yran/.gemini/antigravity/brain/5e59d3f9-d812-4598-8403-ec7e6d7c3503/scratch/eup_dlc"

KEEP_COMP_DIRS = {
    "mp_m_freemode_01",
    "mp_m_freemode_01_male_freemode_beach",
    "mp_m_freemode_01_male_freemode_business",
    "mp_m_freemode_01_male_freemode_business2",
    "mp_m_freemode_01_male_freemode_hipster",
    "mp_m_freemode_01_male_freemode_independence",
    "mp_m_freemode_01_male_freemode_mplts",
    "mp_m_freemode_01_male_freemode_valentines",
}

KEEP_PROP_DIRS = {
    "mp_m_freemode_01_p",
    "mp_m_freemode_01_p_male_freemode_hipster",
    "mp_m_freemode_01_p_male_freemode_independence",
    "mp_m_freemode_01_p_male_freemode_mplts",
}

def extract_open_rpf_filtered(raw: bytes, keep_dirs: set):
    m, cnt, nlen, enc = struct.unpack_from("<4I", raw, 0)
    assert m == 0x52504637 and enc == 0x4E45504F
    ent = raw[16:16 + cnt * 16]
    nam = raw[16 + cnt * 16:16 + cnt * 16 + nlen]

    builder = rpf.Rpf7Builder()
    total_files = 0
    for i in range(1, cnt):
        b = ent[i * 16:(i + 1) * 16]
        no = struct.unpack_from("<H", b, 0)[0]
        dname = nam[no:nam.index(b"\x00", no)].decode("ascii", "replace")
        w1 = struct.unpack_from("<I", b, 4)[0]
        w2, w3 = struct.unpack_from("<2I", b, 8)
        if w1 == 0x7FFFFF00 and dname in keep_dirs:
            for c in range(w2, w2 + w3):
                bc = ent[c * 16:(c + 1) * 16]
                nc = struct.unpack_from("<H", bc, 0)[0]
                fname = nam[nc:nam.index(b"\x00", nc)].decode("ascii", "replace")
                csz = bc[2] | (bc[3] << 8) | (bc[4] << 16)
                off_raw = bc[5] | (bc[6] << 8) | (bc[7] << 16)
                is_res = bool(off_raw & 0x800000)
                off = (off_raw & 0x7FFFFF) * 512
                w2c, w3c = struct.unpack_from("<2I", bc, 8)
                sz = csz if csz > 0 else w2c
                chunk = raw[off:off + sz]
                if is_res:
                    # Decompress PC zlib after 16-byte RSC7 header; Rpf7Builder compresses with Zstd
                    ver = struct.unpack_from("<I", chunk, 4)[0]
                    dec = zlib.decompress(chunk[16:], -15)
                    builder.add_resource(f"{dname}/{fname}", dec, ver, w2c, w3c)
                else:
                    builder.add_binary(f"{dname}/{fname}", chunk, compress_and_encrypt=False)
                total_files += 1
    return builder.build_bytes(), total_files

def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(EUP_PC_RPF, "rb") as f:
        pc_data = f.read()

    # Extract content.xml (off=512, csz=388), setup2.xml (off=1024, csz=274)
    content_xml = zlib.decompress(pc_data[512:512 + 388], -15).decode("utf-8")
    # Remove script_txds.rpf reference since we only need componentpeds + props
    import re
    content_xml = re.sub(r"\s*<Item>\s*<filename>dlc_eup:/%PLATFORM%/script_txds\.rpf</filename>.*?</Item>", "", content_xml, flags=re.S)
    content_xml = re.sub(r"\s*<Item>dlc_eup:/%PLATFORM%/script_txds\.rpf</Item>", "", content_xml)
    content_xml = content_xml.encode("utf-8")
    setup2_xml  = zlib.decompress(pc_data[1024:1024 + 274], -15)

    with open(os.path.join(OUT_DIR, "content.xml"), "wb") as f:
        f.write(content_xml)
    with open(os.path.join(OUT_DIR, "setup2.xml"), "wb") as f:
        f.write(setup2_xml)

    print("Building Android eup_componentpeds.rpf ...")
    comp_rpf, n1 = extract_open_rpf_filtered(pc_data[1536:1536 + 465123840], KEEP_COMP_DIRS)
    print(f"  eup_componentpeds.rpf: {n1} files, {len(comp_rpf)/1048576:.1f} MB")

    print("Building Android eup_componentpeds_p.rpf ...")
    prop_rpf, n2 = extract_open_rpf_filtered(pc_data[465125376:465125376 + 42475008], KEEP_PROP_DIRS)
    print(f"  eup_componentpeds_p.rpf: {n2} files, {len(prop_rpf)/1048576:.1f} MB")

    dlc_builder = rpf.Rpf7Builder()
    dlc_builder.add_binary("content.xml", content_xml, compress_and_encrypt=True)
    dlc_builder.add_binary("setup2.xml", setup2_xml, compress_and_encrypt=True)
    dlc_builder.add_binary("x64/eup_componentpeds.rpf", comp_rpf, compress_and_encrypt=False)
    dlc_builder.add_binary("x64/eup_componentpeds_p.rpf", prop_rpf, compress_and_encrypt=False)
    dlc_bytes = dlc_builder.build_bytes()

    out_rpf = os.path.join(OUT_DIR, "dlc.rpf")
    with open(out_rpf, "wb") as f:
        f.write(dlc_bytes)
    print(f"Built {out_rpf}: {len(dlc_bytes)} bytes ({len(dlc_bytes)/1048576:.1f} MB)")

if __name__ == "__main__":
    main()
