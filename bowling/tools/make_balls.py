#!/usr/bin/env python3
"""Karim's 16 ball skins -> KTX2 for the in-app customization (bowling/balls/).

  make_balls.py <karim>/assets/textures/balls <outdir> --basisu <path>

Per ball <id>:
  <id>_base.ktx2    base colour, 1024 px, UASTC (sRGB)
  <id>_mr.ktx2      glTF metallic-roughness (G = roughness, B = metallic), 512 px, UASTC linear
  <id>_normal.ktx2  normal map, 512 px, UASTC linear
"""
import argparse, os, subprocess, sys, tempfile
from PIL import Image

ap = argparse.ArgumentParser()
ap.add_argument("src")
ap.add_argument("out")
ap.add_argument("--basisu", required=True)
a = ap.parse_args()
os.makedirs(a.out, exist_ok=True)
ids = sorted({f.rsplit("_", 1)[0] for f in os.listdir(a.src) if f.endswith(".png")})


def enc(png, out, linear, normal):
    cmd = [a.basisu, "-ktx2", "-uastc", "-uastc_level", "2", "-uastc_rdo_l", "0.5",
           "-ktx2_zstandard_level", "9", "-mipmap", "-output_file", out, png]
    if linear:
        cmd.insert(1, "-linear")
    if normal:
        cmd.insert(1, "-normal_map")
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0 or not os.path.exists(out):
        sys.exit(f"basisu failed: {png}: {r.stdout[-300:]} {r.stderr[-300:]}")


with tempfile.TemporaryDirectory() as tmp:
    total = 0
    for i in ids:
        src = lambda k: Image.open(os.path.join(a.src, f"{i}_{k}.png"))
        base = src("baseColor").convert("RGB").resize((1024, 1024), Image.LANCZOS)
        rough = src("roughness").convert("L").resize((512, 512), Image.LANCZOS)
        metal = src("metallic").convert("L").resize((512, 512), Image.LANCZOS)
        mr = Image.merge("RGB", (Image.new("L", (512, 512), 255), rough, metal))
        nrm = src("normal").convert("RGB").resize((512, 512), Image.LANCZOS)
        for name, im, lin, nm in (("base", base, False, False), ("mr", mr, True, False), ("normal", nrm, True, True)):
            p = os.path.join(tmp, f"{i}_{name}.png")
            im.save(p)
            o = os.path.join(a.out, f"{i}_{name}.ktx2")
            enc(p, o, lin, nm)
            total += os.path.getsize(o)
        print(i, flush=True)
    print(f"{len(ids)} balls, {total / 1e6:.1f} MB")
