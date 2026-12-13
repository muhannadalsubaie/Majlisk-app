#!/usr/bin/env python3
"""Make a hall GLB phone-ready: every embedded PNG/JPEG texture becomes a
KTX2 (Basis Universal ETC1S, mipmapped) texture via KHR_texture_basisu.
Filament's gltfio transcodes it on the device to the GPU's own compressed
format (ASTC / ETC2 / BC), so the hall needs ~8x less GPU memory and the
download shrinks too. --mode hq keeps every texture at its original resolution in UASTC
(near-lossless); --mode lite is for weak phones: ETC1S, hero surfaces
(lane, ball, pins, neon) 1024 px, the rest 512 px.

    optimize_glb.py <in.glb> <out.glb> --basisu /path/to/basisu
"""
import argparse
import io
import json
import os
import struct
import subprocess
import tempfile

from PIL import Image

HERO = ("lane", "ball", "pin", "neon", "logo", "approach")


def read_glb(path):
    b = open(path, "rb").read()
    assert b[:4] == b"glTF", "not a GLB"
    off = 12
    js, binc = None, b""
    while off < len(b):
        ln, typ = struct.unpack("<II", b[off:off + 8])
        chunk = b[off + 8:off + 8 + ln]
        if typ == 0x4E4F534A:
            js = json.loads(chunk)
        elif typ == 0x004E4942:
            binc = chunk
        off += 8 + ln
    return js, binc


def write_glb(path, js, binc):
    jb = json.dumps(js, separators=(",", ":")).encode()
    jb += b" " * ((4 - len(jb) % 4) % 4)
    binc += b"\0" * ((4 - len(binc) % 4) % 4)
    total = 12 + 8 + len(jb) + 8 + len(binc)
    with open(path, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total))
        f.write(struct.pack("<II", len(jb), 0x4E4F534A) + jb)
        f.write(struct.pack("<II", len(binc), 0x004E4942) + binc)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("src")
    ap.add_argument("dst")
    ap.add_argument("--basisu", required=True)
    ap.add_argument("--mode", choices=["hq", "lite"], default="hq",
                    help="hq: original resolution, UASTC (near-lossless); lite: weak phones, ETC1S, 1024/512")
    ap.add_argument("--hero", type=int, default=0)
    ap.add_argument("--other", type=int, default=0)
    a = ap.parse_args()

    if not a.hero:
        a.hero = 4096 if a.mode == "hq" else 1024
    if not a.other:
        a.other = 4096 if a.mode == "hq" else 512
    js, binc = read_glb(a.src)
    images = js.get("images", [])
    textures = js.get("textures", [])
    # How each image is used: colour (sRGB) or data (linear), and by which material.
    usage = {}  # image index -> {"linear": bool, "normal": bool, "names": set}

    def note(tex_ref, linear, normal, mname):
        if not tex_ref:
            return
        t = textures[tex_ref["index"]]
        src = t.get("source")
        if src is None:
            return
        u = usage.setdefault(src, {"linear": False, "normal": False, "srgb": False, "names": set()})
        u["linear"] |= linear
        u["srgb"] |= not linear
        u["normal"] |= normal
        u["names"].add(mname.lower())

    for m in js.get("materials", []):
        name = m.get("name", "")
        pbr = m.get("pbrMetallicRoughness", {})
        note(pbr.get("baseColorTexture"), False, False, name)
        note(pbr.get("metallicRoughnessTexture"), True, False, name)
        note(m.get("normalTexture"), True, True, name)
        note(m.get("occlusionTexture"), True, False, name)
        note(m.get("emissiveTexture"), False, False, name)
        ext = m.get("extensions", {})
        cc = ext.get("KHR_materials_clearcoat", {})
        note(cc.get("clearcoatTexture"), True, False, name)
        note(cc.get("clearcoatRoughnessTexture"), True, False, name)
        note(cc.get("clearcoatNormalTexture"), True, True, name)

    views = js["bufferViews"]
    new_bin = bytearray()
    new_views = []
    remap = {}

    def add_view(data, extra=None):
        while len(new_bin) % 4:
            new_bin.append(0)
        v = {"buffer": 0, "byteOffset": len(new_bin), "byteLength": len(data)}
        if extra:
            v.update(extra)
        new_bin.extend(data)
        new_views.append(v)
        return len(new_views) - 1

    image_views = {img["bufferView"] for img in images if "bufferView" in img}
    for i, v in enumerate(views):
        if i in image_views:
            continue
        data = binc[v.get("byteOffset", 0):v.get("byteOffset", 0) + v["byteLength"]]
        extra = {k: v[k] for k in ("byteStride", "target") if k in v}
        remap[i] = add_view(data, extra)
    for acc in js.get("accessors", []):
        if "bufferView" in acc:
            acc["bufferView"] = remap[acc["bufferView"]]
    for mesh in js.get("meshes", []):
        for prim in mesh.get("primitives", []):
            for ext in prim.get("extensions", {}).values():
                if "bufferView" in ext:
                    ext["bufferView"] = remap[ext["bufferView"]]

    before = after = 0
    with tempfile.TemporaryDirectory() as tmp:
        for idx, img in enumerate(images):
            v = views[img["bufferView"]]
            raw = binc[v.get("byteOffset", 0):v.get("byteOffset", 0) + v["byteLength"]]
            before += len(raw)
            u = usage.get(idx, {"linear": False, "normal": False, "srgb": True, "names": set()})
            im = Image.open(io.BytesIO(raw))
            im.load()
            hero = any(h in n for n in u["names"] for h in HERO)
            cap = a.hero if hero else a.other
            if max(im.size) > cap:
                s = cap / max(im.size)
                im = im.resize((max(4, int(im.size[0] * s)), max(4, int(im.size[1] * s))), Image.LANCZOS)
            has_alpha = im.mode in ("RGBA", "LA") and im.getchannel("A").getextrema()[0] < 255
            im = im.convert("RGBA" if has_alpha else "RGB")
            png = os.path.join(tmp, f"i{idx}.png")
            im.save(png)
            out = os.path.join(tmp, f"i{idx}.ktx2")
            if a.mode == "hq":
                cmd = [a.basisu, "-ktx2", "-uastc", "-uastc_level", "2", "-uastc_rdo_l", "0.5",
                       "-ktx2_zstandard_level", "9", "-mipmap", "-output_file", out, png]
            else:
                cmd = [a.basisu, "-ktx2", "-etc1s", "-mipmap", "-quality", "85" if hero else "70",
                       "-effort", "4", "-output_file", out, png]
            if u["linear"] and not u["srgb"]:
                cmd.insert(1, "-linear")
            if u["normal"]:
                cmd.insert(1, "-normal_map")
            r = subprocess.run(cmd, capture_output=True, text=True)
            if r.returncode != 0 or not os.path.exists(out):
                raise SystemExit(f"basisu failed on image {idx}: {r.stdout[-400:]} {r.stderr[-400:]}")
            data = open(out, "rb").read()
            after += len(data)
            img.pop("uri", None)
            img["mimeType"] = "image/ktx2"
            img["bufferView"] = add_view(data)
            print(f"image {idx:3d} {sorted(u['names'])[:2]} {im.size} {'hero' if hero else ''} "
                  f"{len(raw) // 1024}K -> {len(data) // 1024}K")

    for t in textures:
        if "source" in t:
            t.setdefault("extensions", {})["KHR_texture_basisu"] = {"source": t.pop("source")}
    for key in ("extensionsUsed", "extensionsRequired"):
        lst = js.setdefault(key, [])
        if "KHR_texture_basisu" not in lst:
            lst.append("KHR_texture_basisu")
    js["bufferViews"] = new_views
    js["buffers"] = [{"byteLength": len(new_bin)}]
    write_glb(a.dst, js, bytes(new_bin))
    print(f"textures {before / 1e6:.1f} MB -> {after / 1e6:.1f} MB; glb {os.path.getsize(a.dst) / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
