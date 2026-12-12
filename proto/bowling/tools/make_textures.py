#!/usr/bin/env python3
"""Builds all textures for the venue as raw RGBA files (8-byte header: width, height).

- PBR textures (Poly Haven, CC0) resized to 1024.
- Neon sign masks ("مجلسك") : R = bright tube core, G = soft halo.
- Masking-unit artwork per theme and lane.
- Realistic score screens (Arabic names, 10 frames, totals).
"""
import os
import struct
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

TEX_SRC = sys.argv[1]   # folder with Poly Haven jpgs
FONTS = sys.argv[2]     # folder with fonts
OUT = sys.argv[3]
os.makedirs(OUT, exist_ok=True)

RUQAA = os.path.join(FONTS, 'ArefRuqaa-Bold.ttf.ttf')
KUFI = os.path.join(FONTS, 'ReemKufi.ttf')
TAJ_B = os.path.join(FONTS, 'Tajawal-ExtraBold.ttf.ttf')
TAJ_M = os.path.join(FONTS, 'Tajawal-Medium.ttf.ttf')
NAME = 'مجلسك'


def save(img, name):
    img = img.convert('RGBA')
    with open(os.path.join(OUT, name + '.rgba'), 'wb') as f:
        f.write(struct.pack('<II', img.width, img.height))
        f.write(img.tobytes())


def font(path, size, weight=None):
    f = ImageFont.truetype(path, size)
    if weight:
        try:
            f.set_variation_by_axes([weight])
        except Exception:
            pass
    return f


# ---------------------------------------------------------------- PBR
for base in ['leather_white', 'brown_leather', 'marble_01', 'black_walnut_veneer_01', 'oak_veneer_01',
             'herringbone_parquet', 'plastered_wall', 'metal_plate_02']:
    for kind in ['diff', 'nor', 'rough']:
        p = os.path.join(TEX_SRC, f'{base}_{kind}.jpg')
        if os.path.exists(p):
            save(Image.open(p).convert('RGB').resize((1024, 1024), Image.LANCZOS), f'{base}_{kind}')


# ---------------------------------------------------------------- neon masks
def neon(text, fpath, size, w, h, name, stroke=0, underline=False):
    core = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(core)
    f = font(fpath, size, 700)
    bbox = d.textbbox((0, 0), text, font=f, direction='rtl', language='ar')
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    x = (w - tw) // 2 - bbox[0]
    y = (h - th) // 2 - bbox[1] - (h // 14 if underline else 0)
    # tube look: draw outline-ish strokes then a thinner bright center
    d.text((x, y), text, font=f, fill=255, direction='rtl', language='ar', stroke_width=stroke, stroke_fill=255)
    if underline:
        uy = y + bbox[3] + h // 22
        d.rounded_rectangle([w * 0.2, uy, w * 0.8, uy + h // 60], radius=h // 120, fill=255)
        for cx in (w * 0.17, w * 0.83):
            r = h // 45
            d.ellipse([cx - r, uy + h // 120 - r, cx + r, uy + h // 120 + r], fill=255)
    # tube: erode a bit so the core is a tube inside the glyph
    tube = core.filter(ImageFilter.MinFilter(5))
    edge = core.filter(ImageFilter.GaussianBlur(2))
    corev = Image.blend(edge, tube, 0.5)
    halo1 = core.filter(ImageFilter.GaussianBlur(w / 160))
    halo2 = core.filter(ImageFilter.GaussianBlur(w / 50))
    halo = Image.blend(halo1, halo2, 0.5)
    halo = halo.point(lambda v: min(255, int(v * 1.8)))
    img = Image.merge('RGBA', (corev, halo, Image.new('L', (w, h), 0), Image.new('L', (w, h), 255)))
    save(img, name)


neon(NAME, RUQAA, 300, 1600, 700, 'neon_ruqaa', underline=True)
neon(NAME, KUFI, 260, 1600, 560, 'neon_kufi')
neon('ستررايك', KUFI, 200, 1400, 420, 'neon_strike')

# ---------------------------------------------------------------- themes
THEMES = {
    'night': dict(bg=(8, 7, 10), line=(212, 160, 70), glow=(255, 190, 90), num=(255, 214, 140)),
    'light': dict(bg=(236, 228, 214), line=(176, 136, 70), glow=(200, 150, 80), num=(120, 84, 40)),
    'sadu': dict(bg=(40, 8, 12), line=(214, 120, 60), glow=(255, 140, 80), num=(255, 210, 170)),
    'dark': dict(bg=(10, 11, 14), line=(150, 165, 190), glow=(140, 190, 255), num=(220, 232, 250)),
}
AR_DIGITS = '٠١٢٣٤٥٦٧٨٩'


def ar_num(n):
    return ''.join(AR_DIGITS[int(c)] for c in str(n))


def star_lattice(d, w, h, col, step, width):
    """Eight-point star lattice (Islamic geometric pattern)."""
    import math
    for cy in range(-step, h + step, step):
        for cx in range(-step, w + step, step):
            r = step * 0.42
            pts = []
            for k in range(16):
                a = math.pi / 8 * k
                rr = r if k % 2 == 0 else r * 0.62
                pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
            d.line(pts + [pts[0]], fill=col, width=width)
            # connecting lines
            d.line([(cx + r, cy), (cx + step - r, cy)], fill=col, width=width)
            d.line([(cx, cy + r), (cx, cy + step - r)], fill=col, width=width)


for tname, t in THEMES.items():
    for lane in range(7):
        w, h = 1088, 1004
        img = Image.new('RGB', (w, h), t['bg'])
        d = ImageDraw.Draw(img)
        # dimmed lattice
        lat = Image.new('RGB', (w, h), (0, 0, 0))
        star_lattice(ImageDraw.Draw(lat), w, h, t['line'], 170, 5)
        lat = lat.filter(ImageFilter.GaussianBlur(1.2))
        img = Image.blend(img, Image.composite(lat, img, lat.convert('L')), 0.55)
        d = ImageDraw.Draw(img)
        # frame
        d.rectangle([18, 18, w - 18, h - 18], outline=t['line'], width=6)
        # lane number medallion
        cx, cy, r = w // 2, int(h * 0.74), 120
        glow = Image.new('RGB', (w, h), (0, 0, 0))
        gd = ImageDraw.Draw(glow)
        gd.ellipse([cx - r, cy - r, cx + r, cy + r], outline=t['glow'], width=14)
        glow = glow.filter(ImageFilter.GaussianBlur(10))
        img = Image.composite(glow, img, glow.convert('L').point(lambda v: min(255, v * 3)))
        d = ImageDraw.Draw(img)
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=t['bg'], outline=t['line'], width=8)
        f = font(TAJ_B, 170)
        num = ar_num(lane + 1)
        d.text((cx, cy), num, font=f, fill=t['num'], anchor='mm', direction='rtl', language='ar')
        save(img, f'mask_{tname}_{lane}')

# ---------------------------------------------------------------- score screens
GAMES = [
    [('فهد', ['X', '9/', 'X', '8-1', 'X', 'X', '7/', '9-', 'X', 'X9/'], [30, 50, 69, 78, 105, 125, 144, 153, 182, 202]),
     ('سعود', ['8/', '9-', 'X', '7/', '8-1', 'X', '9/', 'X', ''], [19, 28, 48, 66, 75, 95, 115, None, None, None])],
    [('نورة', ['9/', 'X', 'X', 'X', '8/', '7-2', 'X', '9/', '', ''], [20, 50, 78, 98, 115, 124, 144, None, None, None]),
     ('ريم', ['7-2', 'X', '9/', '8-', 'X', 'X', '6/', '', '', ''], [9, 29, 47, 55, 81, 101, None, None, None, None])],
    [('عبدالله', ['X', 'X', 'X', 'X', 'X', 'X', '', '', '', ''], [30, 60, 90, 120, 150, None, None, None, None, None])],
    [('خالد', ['8-1', '7/', 'X', '9-', '8/', '', '', '', '', ''], [9, 29, 48, 57, None, None, None, None, None, None]),
     ('ماجد', ['X', '9-', '8/', 'X', '', '', '', '', '', ''], [19, 28, 48, None, None, None, None, None, None, None]),
     ('سلطان', ['6/', 'X', '7-2', '9/', '', '', '', '', '', ''], [20, 39, 48, None, None, None, None, None, None, None])],
]


def frame_marks(s):
    """Split a frame string into roll marks (max 3)."""
    if s == 'X':
        return ['', 'X']
    if len(s) == 3 and s.startswith('X'):
        return list(s)
    return list(s) + [''] * (2 - len(s))


for gi, game in enumerate(GAMES):
    w, h = 1280, 740
    img = Image.new('RGB', (w, h), (6, 12, 28))
    d = ImageDraw.Draw(img)
    # gradient
    for y in range(h):
        c = int(6 + 22 * y / h)
        d.line([(0, y), (w, y)], fill=(c // 3, c // 2 + 6, c + 14))
    # header bar
    d.rectangle([0, 0, w, 92], fill=(10, 24, 56))
    d.rectangle([0, 92, w, 98], fill=(212, 160, 70))
    d.text((w - 30, 46), NAME, font=font(TAJ_B, 56), fill=(255, 214, 140), anchor='rm', direction='rtl', language='ar')
    d.text((30, 46), f'المسار {ar_num(gi + 3)}', font=font(TAJ_B, 44), fill=(220, 230, 255), anchor='lm', direction='rtl', language='ar')
    # table: frames right-to-left (Arabic reading order)
    rows = len(game)
    top = 130
    rowh = min(170, (h - top - 70) // rows)
    namew = 220
    totw = 150
    fx1 = w - 24 - namew
    fx0 = 24 + totw
    fw = (fx1 - fx0) / 10
    # frame numbers
    for k in range(10):
        x1 = fx1 - k * fw
        d.text((x1 - fw / 2, top - 14), ar_num(k + 1), font=font(TAJ_M, 26), fill=(150, 170, 210), anchor='mm', direction='rtl', language='ar')
    for r, (name, frames, totals) in enumerate(game):
        y0 = top + r * rowh
        y1 = y0 + rowh - 14
        active = (r == 0 and gi != 2) or gi == 2
        d.rounded_rectangle([24, y0, w - 24, y1], radius=14, fill=(18, 36, 78) if active else (14, 26, 56),
                            outline=(212, 160, 70) if active else (40, 70, 130), width=3 if active else 2)
        d.text((w - 40, (y0 + y1) / 2), name, font=font(TAJ_B, 48), fill=(255, 255, 255), anchor='rm', direction='rtl', language='ar')
        for k in range(10):
            x1 = fx1 - k * fw
            x0 = x1 - fw
            d.rectangle([x0 + 3, y0 + 10, x1 - 3, y1 - 10], outline=(60, 95, 160), width=2)
            marks = frame_marks(frames[k]) if k < len(frames) and frames[k] else []
            boxw = fw / 3
            for m, mk in enumerate(reversed(marks)):
                bx1 = x1 - 3 - m * boxw * 1.05
                d.rectangle([bx1 - boxw, y0 + 10, bx1, y0 + 10 + boxw], outline=(60, 95, 160), width=2)
                if mk:
                    col = (255, 90, 90) if mk == 'X' else (255, 214, 140) if mk == '/' else (230, 235, 255)
                    d.text((bx1 - boxw / 2, y0 + 10 + boxw / 2), mk, font=font(TAJ_B, 30), fill=col, anchor='mm')
            if k < len(totals) and totals[k] is not None:
                d.text((x0 + fw / 2, (y0 + 10 + boxw + y1 - 10) / 2 + 4), str(totals[k]), font=font(TAJ_B, 36), fill=(255, 255, 255), anchor='mm')
        last = [t for t in totals if t is not None]
        d.rounded_rectangle([30, y0 + 10, 24 + totw - 10, y1 - 10], radius=10, fill=(212, 160, 70))
        d.text((24 + totw / 2 + 2, (y0 + y1) / 2), str(last[-1] if last else 0), font=font(TAJ_B, 56), fill=(20, 16, 10), anchor='mm')
    # footer
    d.text((w / 2, h - 34), 'دورك يا ' + game[0][0] + ' 🎳'.replace(' 🎳', ''), font=font(TAJ_M, 34), fill=(200, 215, 255), anchor='mm', direction='rtl', language='ar')
    save(img, f'score_{gi}')

print('textures written to', OUT)
