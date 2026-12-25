"""يحلل مربعات قارئ الشاشة: أي عنصرين راكبين على بعض، وأي عنصر طالع برا الشاشة، ومقاس كروتك."""
import sys
data = {}
for line in open(sys.argv[1], encoding='utf-8', errors='replace'):
    i = line.find('AX|')
    if i < 0: continue
    p = line[i:].rstrip('\n').split('|', 4)
    if len(p) < 5: print('!!', line.strip()); continue
    e = (p[2], tuple(float(v) for v in p[3].split(',')), p[4])
    got = data.setdefault(p[1], [])
    if e not in got and (e[2] or not got): got.append(e)
for s, els in data.items():
    W, H = els[0][1][2:]; els = els[1:]
    print(f'== {s} ({W:.0f}x{H:.0f}) {len(els)} elements')
    for t, (x, y, w, h), l in els:
        if y > H * 0.55: print(f'   {x:.0f},{y:.0f} {w:.0f}x{h:.0f} [{t}] {l[:50]}')
        if x < -1 or y < -1 or x + w > W + 1 or y + h > H + 1: print(f'   OUT {x:.0f},{y:.0f} {w:.0f}x{h:.0f} {l[:50]}')
    for i in range(len(els)):
        for j in range(i + 1, len(els)):
            a, b = els[i][1], els[j][1]
            ow = min(a[0] + a[2], b[0] + b[2]) - max(a[0], b[0]); oh = min(a[1] + a[3], b[1] + b[3]) - max(a[1], b[1])
            if ow > 2 and oh > 2: print(f'   OVERLAP {ow:.0f}x{oh:.0f}: «{els[i][2][:40]}» {a[0]:.0f},{a[1]:.0f} {a[2]:.0f}x{a[3]:.0f} / «{els[j][2][:40]}» {b[0]:.0f},{b[1]:.0f} {b[2]:.0f}x{b[3]:.0f}')
