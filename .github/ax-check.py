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
        print(f'   {x:.0f},{y:.0f} {w:.0f}x{h:.0f} [{t}] {l[:50]}')
        if x < -1 or y < -1 or x + w > W + 1 or y + h > H + 1: print(f'   OUT {x:.0f},{y:.0f} {w:.0f}x{h:.0f} {l[:50]}')
    for i in range(len(els)):
        for j in range(i + 1, len(els)):
            a, b = els[i][1], els[j][1]
            ow = min(a[0] + a[2], b[0] + b[2]) - max(a[0], b[0]); oh = min(a[1] + a[3], b[1] + b[3]) - max(a[1], b[1])
            if ow > 2 and oh > 2: print(f'   OVERLAP {ow:.0f}x{oh:.0f}: «{els[i][2][:40]}» {a[0]:.0f},{a[1]:.0f} {a[2]:.0f}x{a[3]:.0f} / «{els[j][2][:40]}» {b[0]:.0f},{b[1]:.0f} {b[2]:.0f}x{b[3]:.0f}')

# ترتيب المشي: أوراقك لازم الصف الأول كامل من طرفه لطرفه، وبعده الصف الثاني، بدون ما يرجع ولا ينط
orders = {}; hits = {}
for line in open(sys.argv[1], encoding='utf-8', errors='replace'):
    i = line.find('ORD|')
    if i < 0: continue
    p = line[i:].rstrip('\n').split('|', 3)
    if len(p) == 4 and p[2] == 'HIT': hits.setdefault(p[1], []).append(p[3].split('|')); continue
    if len(p) < 4: print('!! ', line.strip()); continue
    orders.setdefault(p[1], []).append((tuple(float(v) for v in p[2].split(',')), p[3]))
for s, seq in orders.items():
    H = data[s][0][1][3]
    btn = [e for e in data[s][1:] if e[0] == '9' and e[1][1] > H * 0.6 and e[1][3] > 40]
    key = lambda f: tuple(round(v) for v in f)
    want = {key(e[1]) for e in btn}
    hand = [(f, l) for f, l in seq if key(f) in want]
    rows = []
    for f, l in hand:
        if not rows or abs(rows[-1][-1][0][1] - f[1]) > 8: rows.append([])
        rows[-1].append((f, l))
    # كل الصفوف بنفس الاتجاه (يمين أو يسار)، بدون رجعة
    way = lambda r, d: all((a[0][0] < b[0][0]) if d else (a[0][0] > b[0][0]) for a, b in zip(r, r[1:]))
    good = any(all(way(r, d) for r in rows) for d in (True, False)) and all(r[0][0][1] < q[0][0][1] for r, q in zip(rows, rows[1:]))
    print(f'## ORDER {s}: {len(seq)} in order, hand {len(hand)} of {len(btn)}, rows {[len(r) for r in rows]} -> {"OK" if good and hand else "CHECK"}')
    print('   ' + ' > '.join(l[:22] for _, l in seq))
    # الشاشة كلها: رجعة لفوق (العنصر اللي بعده كله فوق اللي قبله)، أو عنصر يتكرر
    for (f, l), (g, m) in zip(seq, seq[1:]):
        if g[1] + g[3] <= f[1] + 2: print(f'   UP {f[1] - g[1]:.0f}: «{l[:32]}» {f[0]:.0f},{f[1]:.0f} -> «{m[:32]}» {g[0]:.0f},{g[1]:.0f}')
    seen = set()
    for f, l in seq:
        if (key(f), l) in seen: print(f'   TWICE «{l[:40]}»')
        seen.add((key(f), l))
# اللمس: طرفي ووسط كل عنصر تحت لازم يعطي نفس العنصر
for s, hs in hits.items():
    wrong = [h for h in hs if len(h) < 5 or h[1] != h[2] or h[3] != h[4]]
    print(f'## TOUCH {s}: {len(hs)} points, wrong {len(wrong)}')
    for h in wrong[:12]: print('   WRONG', ' | '.join(h)[:200])
