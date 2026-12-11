#!/usr/bin/env python3
"""Corner overlay for the motion demo: a phone that tilts with gravity.x and swings with the arm,
plus an Arabic hint. Writes <name>.overlay/%05d.png (RGBA) at FPS for the aim phase."""
import sys, os, math
import numpy as np
from PIL import Image, ImageDraw, ImageFont
TAJ_B = os.path.join(os.environ.get('FONTS', ''), 'Tajawal-ExtraBold.ttf.ttf')

name, fps, W, H = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4])
S = np.loadtxt(name + '.sensors.txt')
adur = [float(l.split()[1]) for l in open(name + '.events.txt') if l.startswith('M ')][0]
t, gx, wx = S[:, 0], S[:, 1], S[:, 2]
pitch = np.cumsum(wx) * (t[1] - t[0])            # arm swing angle (rad)
os.makedirs(name + '.overlay', exist_ok=True)
font = ImageFont.truetype(TAJ_B, int(H * 0.045), layout_engine=ImageFont.Layout.RAQM)
n = int(round(adur * fps))
for i in range(n):
    vt = i / max(1, n - 1) * adur
    g = np.interp(vt, t, gx); p = np.interp(vt, t, pitch)
    img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    ph = int(H * 0.2); pw = int(ph * 0.5)
    phone = Image.new('RGBA', (pw + 8, ph + 8), (0, 0, 0, 0))
    d = ImageDraw.Draw(phone)
    sq = max(0.25, math.cos(p))                   # swing: the phone foreshortens as it rotates about x
    hh = int(ph * sq)
    y0 = (ph - hh) // 2 + 4
    d.rounded_rectangle([4, y0, 4 + pw, y0 + hh], radius=int(pw * 0.18), fill=(20, 20, 24, 235), outline=(235, 190, 110, 255), width=3)
    if hh > 24: d.rounded_rectangle([10, y0 + 8, pw - 2, y0 + hh - 8], radius=int(pw * 0.1), fill=(40, 70, 120, 220))
    rot = phone.rotate(-math.degrees(math.asin(max(-1, min(1, g)))), resample=Image.BICUBIC, expand=True)
    cx, cy = int(W * 0.84), int(H * 0.74)
    img.alpha_composite(rot, (cx - rot.width // 2, cy - rot.height // 2))
    swing = vt > adur - 0.95
    txt = 'ارمِ: أرجح يدك' if swing else 'ميّل الجوال يمين ويسار'
    D = ImageDraw.Draw(img)
    tw = D.textlength(txt, font=font, direction='rtl')
    D.text((cx - tw / 2, cy + ph * 0.62), txt, font=font, fill=(255, 235, 200, 255), direction='rtl',
           stroke_width=3, stroke_fill=(0, 0, 0, 200))
    img.save(f'{name}.overlay/{i:05d}.png')
print('overlay frames', n)
