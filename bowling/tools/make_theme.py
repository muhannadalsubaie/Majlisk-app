#!/usr/bin/env python3
"""Make a hall theme GLB from Karim's dark hall (same geometry, same texture
resolution) by recolouring its textures and material factors to a palette
from the 3-theme design spec (majlisak-3themes-spec: Royal Navy Gold,
Midnight Black, Ivory Light).

Recolouring keeps every texture's detail (wood grain, sadu pattern, fabric):
each pixel keeps its brightness relative to the texture average and takes the
theme colour, in linear light. Roughness / metallic maps are rescaled to the
spec values; clearcoat follows the spec. Output is a PNG GLB; run
optimize_glb.py on it for the phone (hq + lite) like the other halls.

    make_theme.py <majlisak_hall_dark_hq.glb> <theme id> <out.glb>
    theme id: royal | midnight | ivory
"""
import io
import json
import struct
import sys

import numpy as np
from PIL import Image


def hexrgb(h):
    h = h.lstrip("#")
    return [int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]


def to_lin(c):
    c = np.asarray(c, dtype=np.float32)
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def to_srgb(c):
    c = np.clip(c, 0.0, 1.0)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * np.power(c, 1 / 2.4) - 0.055)


# slot: (colour, roughness, metallic, contrast)  contrast<1 softens the pattern
# factor-only materials: (colour, roughness, metallic)
THEMES = {
    "royal": {
        "tex": {
            "dark_wall": ("#0B1626", 0.82, 0.0, 0.9),
            "wall_inlay": ("#10203A", 0.65, 0.05, 1.0),
            "ceiling_dark": ("#0A1018", 0.85, 0.0, 0.8),
            "carpet_dark": ("#0E1B30", 0.95, 0.0, 0.9),
            "gold_trim": ("#C9A227", 0.32, 1.0, 0.8),
            "lane_wood": ("#2A1D16", 0.16, 0.0, 1.0),
            "approach_wood": ("#2A1D16", 0.18, 0.0, 1.0),
            "gutter_metal": ("#14181F", 0.28, 0.85, 0.8),
            "leather_dark": ("#12294D", 0.95, 0.0, 0.9),
        },
        "factor": {
            "black_metal": ("#3A2E22", 0.35, 0.6),
            "dark_wood": ("#1C1410", 0.30, 0.1),
            "cushion_gold": ("#D9B45B", 0.85, 0.25),
            "cushion_teal": ("#12294D", 0.95, 0.0),
            "porcelain_gold": ("#C9A227", 0.25, 1.0),
            "brass_dark": ("#C9A227", 0.25, 1.0),
        },
        "emissive": {"neon": ("#FFC766", 3.5), "light_strip": ("#FFC766", 3.4), "score_screen": ("#F2D98C", 1.2)},
        "clearcoat": {"lane_wood": (1.0, 0.08), "approach_wood": (1.0, 0.08)},
    },
    "midnight": {
        "tex": {
            "dark_wall": ("#0C0B0A", 0.78, 0.0, 0.9),
            "wall_inlay": ("#161310", 0.55, 0.1, 1.0),
            "ceiling_dark": ("#070605", 0.85, 0.0, 0.7),
            "carpet_dark": ("#101114", 0.12, 0.0, 0.6),
            "gold_trim": ("#A1866C", 0.30, 1.0, 0.8),
            "lane_wood": ("#141416", 0.06, 0.0, 0.6),
            "approach_wood": ("#141416", 0.07, 0.0, 0.6),
            "gutter_metal": ("#6E747A", 0.35, 0.4, 0.8),
            "leather_dark": ("#17161A", 0.45, 0.0, 1.0),
        },
        "factor": {
            "black_metal": ("#B9C4CC", 0.22, 1.0),   # lighter silver edges framing the black lane
            "dark_wood": ("#111010", 0.40, 0.0),
            "cushion_gold": ("#A1866C", 0.85, 0.2),
            "cushion_teal": ("#111010", 0.95, 0.0),
            "porcelain_gold": ("#C9A227", 0.25, 1.0),
            "brass_dark": ("#A1866C", 0.30, 1.0),
        },
        "emissive": {"neon": ("#FFE3B3", 4.2), "light_strip": ("#FFE3B3", 1.6), "score_screen": ("#E8D9B0", 1.0)},
        "clearcoat": {"lane_wood": (1.0, 0.03), "approach_wood": (1.0, 0.03), "carpet_dark": (0.9, 0.06)},
    },
    "ivory": {
        "tex": {
            "dark_wall": ("#D8C7A8", 0.85, 0.0, 0.6),
            "wall_inlay": ("#DCCBAE", 0.70, 0.0, 0.7),
            "ceiling_dark": ("#FAF6EE", 0.90, 0.0, 0.5),
            "carpet_dark": ("#EFE6D8", 0.25, 0.0, 0.6),
            "gold_trim": ("#B98A2F", 0.32, 1.0, 0.8),
            "lane_wood": ("#D2AC7C", 0.20, 0.0, 0.9),
            "approach_wood": ("#D2AC7C", 0.22, 0.0, 0.9),
            "gutter_metal": ("#2B2622", 0.30, 0.7, 0.8),
            "leather_dark": ("#E9DFCE", 0.92, 0.0, 0.7),
        },
        "factor": {
            "black_metal": ("#8A6A45", 0.35, 0.55),  # brushed bronze edges
            "dark_wood": ("#C7A377", 0.70, 0.0),
            "cushion_gold": ("#D9BE8C", 0.85, 0.1),
            "cushion_teal": ("#E9DFCE", 0.92, 0.0),
            "porcelain_gold": ("#B98A2F", 0.25, 1.0),
            "brass_dark": ("#B98A2F", 0.25, 1.0),
        },
        "emissive": {"neon": ("#E8B45A", 2.2), "light_strip": ("#FFE7C4", 0.9), "score_screen": ("#F2D98C", 0.9)},
        "clearcoat": {"lane_wood": (0.9, 0.10), "approach_wood": (0.9, 0.10), "carpet_dark": (0.5, 0.15)},
    },
}


def recolour(im, colour, contrast):
    a = np.asarray(im.convert("RGBA"), dtype=np.float32) / 255.0
    lin = to_lin(a[..., :3])
    lum = lin @ np.array([0.2126, 0.7152, 0.0722], dtype=np.float32)
    mean = max(float(lum.mean()), 1e-4)
    ratio = np.clip(lum / mean, 0.15, 4.0) ** contrast
    out = to_lin(hexrgb(colour))[None, None, :] * ratio[..., None]
    rgb = (to_srgb(out) * 255.0 + 0.5).astype(np.uint8)
    alpha = (a[..., 3] * 255.0 + 0.5).astype(np.uint8)
    return Image.fromarray(np.dstack([rgb, alpha]), "RGBA")


def rescale_mr(im, rough, metal):
    a = np.asarray(im.convert("RGBA"), dtype=np.float32)
    g, b = a[..., 1], a[..., 2]
    g = g * (rough * 255.0 / max(float(g.mean()), 1.0))
    b = b * (metal * 255.0 / max(float(b.mean()), 1.0)) if metal > 0 else b * 0.0
    a[..., 1] = np.clip(g, 0, 255)
    a[..., 2] = np.clip(b, 0, 255)
    return Image.fromarray(a.astype(np.uint8), "RGBA")


def main():
    src, theme_id, dst = sys.argv[1], sys.argv[2], sys.argv[3]
    th = THEMES[theme_id]
    d = open(src, "rb").read()
    ln = struct.unpack("<I", d[12:16])[0]
    g = json.loads(d[20:20 + ln])
    off = 20 + ln
    blen = struct.unpack("<I", d[off:off + 4])[0]
    binbuf = bytes(d[off + 8:off + 8 + blen])

    def img_bytes(bvi):
        bv = g["bufferViews"][bvi]
        o = bv.get("byteOffset", 0)
        return binbuf[o:o + bv["byteLength"]]

    replacements = {}
    for img in g["images"]:
        name = img.get("name", "")
        if name.startswith("mr:"):
            base = name[3:].split("_roughness")[0]
            if base in th["tex"]:
                _, rough, metal, _ = th["tex"][base]
                replacements[img["bufferView"]] = rescale_mr(Image.open(io.BytesIO(img_bytes(img["bufferView"]))), rough, metal)
            continue
        if name.endswith("_baseColor.png"):
            base = name[:-len("_baseColor.png")]
            if base in th["tex"]:
                colour, _, _, contrast = th["tex"][base]
                replacements[img["bufferView"]] = recolour(Image.open(io.BytesIO(img_bytes(img["bufferView"]))), colour, contrast)

    for m in g["materials"]:
        name = m.get("name")
        pbr = m.setdefault("pbrMetallicRoughness", {})
        if name in th["tex"]:
            # the maps carry the values now
            pbr["roughnessFactor"] = 1.0
            pbr["metallicFactor"] = 1.0 if th["tex"][name][2] > 0 else 0.0
        if name in th["factor"]:
            colour, rough, metal = th["factor"][name]
            pbr["baseColorFactor"] = [*to_lin(hexrgb(colour)).tolist(), 1.0]
            pbr["roughnessFactor"] = rough
            pbr["metallicFactor"] = metal
        if name in th["emissive"]:
            colour, strength = th["emissive"][name]
            m["emissiveFactor"] = to_lin(hexrgb(colour)).tolist()
            m.setdefault("extensions", {})["KHR_materials_emissive_strength"] = {"emissiveStrength": strength}
        if name in ("lane_wood", "approach_wood") and "normalTexture" in m:
            # near-flat lacquer: the lane mirrors the sign and lights cleanly (wood grain stays in the colour)
            m["normalTexture"]["scale"] = 0.12
        if name in th["clearcoat"]:
            cc, ccr = th["clearcoat"][name]
            m.setdefault("extensions", {})["KHR_materials_clearcoat"] = {"clearcoatFactor": cc, "clearcoatRoughnessFactor": ccr}
    for ext in ("KHR_materials_clearcoat", "KHR_materials_emissive_strength"):
        if ext not in g.setdefault("extensionsUsed", []):
            g["extensionsUsed"].append(ext)

    new_bin = bytearray()
    for idx, bv in enumerate(g["bufferViews"]):
        if idx in replacements:
            buf = io.BytesIO()
            replacements[idx].save(buf, "PNG")
            data = buf.getvalue()
        else:
            data = img_bytes(idx)
        while len(new_bin) % 4:
            new_bin.append(0)
        bv["byteOffset"] = len(new_bin)
        bv["byteLength"] = len(data)
        new_bin.extend(data)
    g["buffers"][0]["byteLength"] = len(new_bin)
    js = json.dumps(g).encode()
    js += b" " * ((4 - len(js) % 4) % 4)
    new_bin += b"\0" * ((4 - len(new_bin) % 4) % 4)
    out = b"glTF" + struct.pack("<II", 2, 12 + 8 + len(js) + 8 + len(new_bin))
    out += struct.pack("<I", len(js)) + b"JSON" + js
    out += struct.pack("<I", len(new_bin)) + b"BIN\0" + bytes(new_bin)
    open(dst, "wb").write(out)
    print(f"{theme_id}: {len(replacements)} textures recoloured -> {dst} ({len(out) // 1024} KB)")


if __name__ == "__main__":
    main()
