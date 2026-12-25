"""البلياردو باللمس (بدون قارئ شاشة): تدوير العصا وأنت ماسكها، والقوة، وراس المضرب وهو يتحرك"""
import json, math, os, re, subprocess, time
PKG, OUT = 'com.majlisk.app', 'shots/android/pooltouch'
os.makedirs(OUT, exist_ok=True)
def sh(c): return subprocess.run(['adb', 'shell', c], capture_output=True, text=True).stdout
def shot(n): open(f'{OUT}/{n}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
def ev(k, x, y): sh(f'input motionevent {k} {int(x)} {int(y)}')
sh('wm size 1080x2400; wm density 420'); time.sleep(4)
sh(f'am force-stop {PKG}'); sh(f'am start -W -n {PKG}/.MainActivity --es demo z-pool --ei demoColor 0 --ei demoBg 0'); time.sleep(9)
sh('uiautomator dump /sdcard/p.xml'); xml = sh('cat /sdcard/p.xml')
bs = [tuple(map(int, b)) for b in re.findall(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)]
size = {}
for b in bs: size.setdefault((round((b[2] - b[0]) / 4), round((b[3] - b[1]) / 4)), []).append(b)
cells = max(size.values(), key=len); print('cells', len(cells))
L, T, R, B = min(b[0] for b in cells), min(b[1] for b in cells), max(b[2] for b in cells), max(b[3] for b in cells)
s = (R - L) / 1.27; print('table', L, T, R, B, 's', s, (B - T) / 2.54)
demo = json.load(open('android/app/src/debug/assets/demo/z-pool.json')); ui = demo['cards']['ui']; pool = ui.get('pool') or demo['cards'].get('pool')
bl = {b['n']: (L + b['x'] * s, T + b['y'] * s) for b in pool['balls']}
w = bl[0]; mine = min((bl[b['n']] for b in pool['balls'] if b.get('mine')), key=lambda p: math.dist(p, w))
a = math.atan2(w[1] - mine[1], w[0] - mine[0])  # من البيضاء لجسم العصا
at = lambda ang, r: (w[0] + math.cos(ang) * r, w[1] + math.sin(ang) * r)
shot('1-start')
r = 0.4 * s; ev('DOWN', *at(a, r))
for i in range(1, 7): ev('MOVE', *at(a + math.radians(15 * i), r))
shot('2-turn-90')
for i in range(7, 13): ev('MOVE', *at(a + math.radians(15 * i), r))
shot('3-turn-180')
for i in range(13, 19): ev('MOVE', *at(a + math.radians(15 * i), r))
ev('UP', *at(a + math.radians(270), r)); shot('4-turn-270')
a += math.radians(270)
ev('DOWN', *at(a, r)); [ev('MOVE', *at(a, r + 20 * i)) for i in range(1, 7)]; shot('5-pull'); [ev('MOVE', *at(a, r + 20 * i)) for i in range(5, -1, -1)]; ev('UP', *at(a, r))
sh(f'input tap {int(w[0])} {int(w[1])}'); time.sleep(1); shot('6-spin-open')
W, H = 1080, 0; vx = (L + R) / 2; vy = (T + B) / 2
ev('DOWN', vx, vy)
for n, (dx, dy) in {'7-spin-right': (130, 0), '8-spin-up': (0, -130), '9-spin-left': (-130, 0), '10-spin-down': (0, 130), '11-spin-right-up': (95, -95)}.items(): ev('MOVE', vx + dx, vy + dy); time.sleep(0.3); shot(n)
ev('UP', vx + 95, vy - 95); time.sleep(0.3); sh(f'input tap {int(L + 20)} {int(B - 40)}'); time.sleep(0.6); shot('12-spin-closed')
print(subprocess.run(['adb', 'logcat', '-d', '-t', '200', 'AndroidRuntime:E', '*:S'], capture_output=True, text=True).stdout)
