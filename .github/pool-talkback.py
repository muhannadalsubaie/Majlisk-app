"""فحص إيماءات البلياردو مع TalkBack على المحاكي: نكتب لمسات حقيقية (بأصابع متعددة) في جهاز اللمس، ونقرأ سجل اللعبة."""
import os, re, struct, subprocess, time
OUT = 'shots/android/talkback'; os.makedirs(OUT, exist_ok=True)
PKG = 'com.majlisk.app'
def adb(*a, **k):
    for i in range(4):
        r = subprocess.run(['adb', *a], capture_output=True, text=True, errors='replace', **k)
        if 'offline' in r.stderr or 'no devices' in r.stderr or 'not found' in r.stderr and 'device' in r.stderr:
            print('adb lost:', r.stderr.strip()[:120], '| emulator alive:', subprocess.run('pgrep -c qemu', shell=True, capture_output=True, text=True).stdout.strip(), flush=True)
            time.sleep(6); subprocess.run(['adb', 'wait-for-device'], timeout=60); continue
        break
    return r.stdout
def sh(c): return adb('shell', c)
log = open(f'{OUT}/log.txt', 'w')
def say(*a): print(*a, flush=True); print(*a, file=log, flush=True)
say(adb('root').strip()); time.sleep(4); adb('wait-for-device'); sh('setenforce 0')
say('installed:', sh('pm list packages | grep -iE "talkback|accessib"').strip() or 'none')
apk = sorted(__import__('glob').glob('android/app/build/outputs/apk/debug/*.apk'))[0]
say('install:', adb('install', '-r', '-g', apk).strip())
if 'talkback' not in sh('pm list packages'): raise SystemExit('NO TALKBACK ON THIS IMAGE')
say(sh('id').strip()); say(sh('ls -lZ /dev/input/').strip())
say('talkback:', sh('pm list packages | grep -i talkback').strip() or 'missing', '|', sh('dumpsys package com.google.android.marvin.talkback | grep versionName').strip())
sh('settings put global hide_error_dialogs 1; am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS')
sh('pm grant com.google.android.marvin.talkback android.permission.POST_NOTIFICATIONS')
# طاولة البلوت: جولة شراء أولى، وبعد 45 ثانية جولة ثانية
def acts(): sh(f'am force-stop {PKG}'); sh(f'am start -W -n {PKG}/.MainActivity --es demo z-acts --ei demoColor 0 --ei demoBg 0')
svc = 'com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService'
sh(f'settings put secure enabled_accessibility_services {svc}; settings put secure accessibility_enabled 1'); time.sleep(8)
def shot(n): open(f'{OUT}/{n}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
shot('0-after-enable')
sh(f'am force-stop {PKG}'); sh(f'am start -W -n {PKG}/.MainActivity --es demo z-pool --ei demoColor 0 --ei demoBg 0'); time.sleep(9)
shot('1-table')
say('touch exploration:', sh('settings get secure touch_exploration_enabled').strip())
info = sh('getevent -pl'); dev = None
for blk in info.split('add device')[1:]:
    if 'ABS_MT_POSITION_X' in blk and (dev is None or re.search(r'multi_touch_1"', blk)):
        dev = re.search(r'(/dev/input/event\d+)', blk).group(1)
        mx = int(re.search(r'ABS_MT_POSITION_X.*?max (\d+)', blk).group(1)); my = int(re.search(r'ABS_MT_POSITION_Y.*?max (\d+)', blk).group(1)); btn = 'BTN_TOUCH' in blk
say(re.findall(r'name: .*', info)); say('device', dev, mx, my, btn)
ev = lambda t, c, v: struct.pack('<qqHHi', 0, 0, t, c, v)
tid = [100]
def run(frames, gap):
    """frames: قائمة، كل إطار قاموس {إصبع: (س، ص) أو None يرفع}"""
    live = set(); parts = []
    for f in frames:
        b = b''
        for s, p in f.items():
            b += ev(3, 47, s)
            if p is None: b += ev(3, 57, -1); live.discard(s)
            else:
                if s not in live: tid[0] += 1; b += ev(3, 57, tid[0]); live.add(s)
                b += ev(3, 53, int(p[0] / 1080 * mx)) + ev(3, 54, int(p[1] / 2400 * my)) + ev(3, 58, 60) + ev(3, 48, 5)
        if btn: b += ev(1, 330, 1 if live else 0)
        parts.append(b + ev(0, 0, 0))
    d = '/tmp/ev'; os.makedirs(d, exist_ok=True)
    for i, p in enumerate(parts): open(f'{d}/{i:03d}', 'wb').write(p)
    sh('rm -rf /data/local/tmp/ev'); adb('push', d, '/data/local/tmp/ev')
    subprocess.run(['rm', '-rf', d])
    return sh(f'for i in $(ls /data/local/tmp/ev); do cat /data/local/tmp/ev/$i > {dev}; sleep {gap}; done 2>&1 | sort | uniq -c | head -3').strip()
def swipe(dx, dy, fingers=1, x=540, y=1300, n=10, gap=0.012):
    # إصبع واحد: لازم تكون سريعة، والبطيئة يحسبها TalkBack استكشاف باللمس
    if fingers == 1: n, gap = 6, 0
    fs = []
    for i in range(n + 1): fs.append({s: (x + s * 170 + dx * i / n, y + dy * i / n) for s in range(fingers)})
    return run(fs + [{s: None for s in range(fingers)}], gap)
def tap2(x, y, fingers=1):
    dn = {s: (x + s * 170, y) for s in range(fingers)}; up = {s: None for s in range(fingers)}
    return run([dn, up, dn, up], 0.05)
def step(name, f, wait=2.2):
    adb('logcat', '-c'); e = f(); e and say('   ', e); time.sleep(wait)
    say(f'== {name}'); say('\n'.join(l.split(' D pool')[-1] for l in adb('logcat', '-d', '-s', 'pool:D').splitlines() if ' D pool' in l) or '   (nothing)')
def on_card():
    """إطار قارئ الشاشة الأخضر في منطقة أوراق اللاعب؟"""
    b = subprocess.run(['adb', 'exec-out', 'screencap'], capture_output=True).stdout; w, h = struct.unpack('<II', b[:8]); o = len(b) - w * h * 4; n = 0
    for y in range(1660, 2110, 3):
        for x in range(0, w, 3):
            p = o + (y * w + x) * 4; r, g, bl = b[p], b[p + 1], b[p + 2]
            n += g > 120 and g > r + 50 and g > bl + 80
    return n > 60
def green():
    """مربع إطار قارئ الشاشة على الشاشة (يسار، فوق، يمين، تحت)"""
    b = subprocess.run(['adb', 'exec-out', 'screencap'], capture_output=True).stdout; w, h = struct.unpack('<II', b[:8]); o = len(b) - w * h * 4
    xs, ys = {}, {}
    for y in range(150, h, 2):
        for x in range(0, w, 2):
            p = o + (y * w + x) * 4; r, g, bl = b[p], b[p + 1], b[p + 2]
            if 40 <= r <= 110 and 135 <= g <= 200 and bl <= 80 and g - r > 70: xs[x] = xs.get(x, 0) + 1; ys[y] = ys.get(y, 0) + 1
    X = [x for x, n in xs.items() if n > 25]; Y = [y for y, n in ys.items() if n > 20]
    return (min(X), min(Y), max(X), max(Y)) if X and Y else None
def walk(demo):
    """صفين أوراق: المس كل ورقة وتأكد إن الإطار عليها هي بس، وبعدين امش بالسحب ورقة ورقة"""
    sh('settings put secure accessibility_enabled 0; settings delete secure enabled_accessibility_services'); time.sleep(2)
    sh(f'am force-stop {PKG}'); sh(f'am start -W -n {PKG}/.MainActivity --es demo {demo} --ei demoColor 0 --ei demoBg 0'); time.sleep(8)
    for _ in range(8):
        cards = []; sh('rm -f /sdcard/a.xml'); m = sh('uiautomator dump /sdcard/a.xml 2>&1').strip(); xml = sh('cat /sdcard/a.xml 2>/dev/null')
        for n in re.findall(r'<node [^>]*>', xml):
            g = lambda k: (re.search(r'\b' + k + '="([^"]*)"', n) or ['', ''])[1]
            b = tuple(map(int, re.findall(r'\d+', g('bounds')))); t = g('content-desc') or g('text')
            if t and g('clickable') == 'true' and b[1] > 1300: cards.append((t, b))
        if len(cards) > 6: break
        say('   dump:', m[:100], len(xml), 'items', len(cards)); time.sleep(2)
    sh(f'settings put secure enabled_accessibility_services {svc}; settings put secure accessibility_enabled 1'); time.sleep(7)
    say(f'== walk {demo}: {len(cards)} items'); bad = 0
    for t, b in cards:
        cx, cy = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
        run([{0: (cx - 6 + i, cy)} for i in range(12)] + [{0: None}], 0.05); time.sleep(0.7); g = green()
        ok = g is not None and all(abs(p - q) <= 12 for p, q in zip(g, b)); bad += not ok
        say('  ', 'ok ' if ok else 'BAD', t[:26], b, 'frame', g)
    say(f'== walk {demo}: bad {bad}'); shot(f'walk-{demo}')
    if not cards: return
    b = cards[0][1]; run([{0: ((b[0] + b[2]) // 2 - 6 + i, (b[1] + b[3]) // 2)} for i in range(12)] + [{0: None}], 0.05); time.sleep(0.7); seq = [green()]
    for _ in range(3 * len(cards)):
        swipe(420, 0, n=6, gap=0); time.sleep(0.9); g = green()
        if g != seq[-1]: seq.append(g)
        if g and all(abs(p - q) <= 12 for p, q in zip(g, cards[-1][1])): break
    say('   swipe order:', ' | '.join(next((t[:14] for t, b in cards if g and all(abs(p - q) <= 12 for p, q in zip(g, b))), f'?{g}') for g in seq))
# poolonly: البلياردو لحاله (الأوراق لها فحصها hand-talkback.py)
ONLY = 'poolonly' in os.environ.get('TABLES', '')
for d in () if ONLY else ('z-lono24', 'z-lono14', 'z-lono'): walk(d)
# إجراءات الورقة: تتغير الجولة والمؤشر في مكانه. لازم تطلع إجراءات الجولة الجديدة (0 = بدون الإصلاح للمقارنة)
# نسحب الإصبع ببطء على الورقة الوسطى (على شاشة 1080×2400) عشان المؤشر يوقف عليها
for fix in () if ONLY else (0, 1, 0, 1):
    sh(f'settings put global majlisk_nofresh {1 - fix}'); acts(); t0 = time.time(); time.sleep(10)
    # نحاول نسحب على الورقة، وإذا ما وقف المؤشر عليها نمشي عنصر عنصر لين نوصلها
    step(f'acts fix={fix}: touch the card', lambda: run([{0: (560 - i, 1300 + i * 14)} for i in range(42)] + [{0: None}], 0.04))
    for k in range(40):
        if on_card(): break
        swipe(420, 0); time.sleep(1.2)
    say('on a card:', on_card(), 'moves', k); shot(f'acts-{fix}-before')
    for i in range(2):
        step(f'acts fix={fix} round 1: swipe up', lambda: swipe(0, -500, y=1500)); step(f'acts fix={fix} round 1: double tap', lambda: tap2(540, 1200))
    time.sleep(max(0, 125 - (time.time() - t0))); shot(f'acts-{fix}-after')
    for i in range(4):
        step(f'acts fix={fix} round 2: swipe up', lambda: swipe(0, -500, y=1500)); shot(f'acts-{fix}-r2-{i}'); step(f'acts fix={fix} round 2: double tap', lambda: tap2(540, 1200))
sh('settings delete global majlisk_nofresh')
sh(f'am force-stop {PKG}'); sh(f'am start -W -n {PKG}/.MainActivity --es demo z-pool --ei demoColor 0 --ei demoBg 0'); time.sleep(9)
step('explore: drag one finger slowly over the table', lambda: run([{0: (300 + i * 12, 900 + i * 14)} for i in range(40)] + [{0: None}], 0.04))
step('one finger right (next)', lambda: swipe(420, 0)); step('one finger left (previous)', lambda: swipe(-420, 0))
step('one finger down', lambda: swipe(0, 500)); step('one finger up', lambda: swipe(0, -500, y=1500))
step('two fingers down (next ball)', lambda: swipe(0, 500, 2, x=400)); step('two fingers up (previous ball)', lambda: swipe(0, -500, 2, x=400, y=1600))
step('two fingers left', lambda: swipe(-420, 0, 2, x=600)); step('two fingers right', lambda: swipe(420, 0, 2, x=250))
step('back to a ball', lambda: swipe(0, 500, 2, x=400))
step('double tap (choose the ball)', lambda: tap2(540, 1300), 3)
shot('2-aim')
step('aim: one finger up', lambda: swipe(0, -500, y=1500)); step('aim: one finger down', lambda: swipe(0, 500))
step('aim: two fingers up', lambda: swipe(0, -500, 2, x=400, y=1600)); step('aim: two fingers down', lambda: swipe(0, 500, 2, x=400))
step('aim: two fingers right', lambda: swipe(420, 0, 2, x=250)); step('aim: two fingers left', lambda: swipe(-420, 0, 2, x=600))
step('aim: next item', lambda: swipe(420, 0)); step('power: one finger up', lambda: swipe(0, -500, y=1500))
# التصويب بإصبع واحد: يشتغل بعد ما يرجع له المستخدم بنفسه (TalkBack ما يفعّله لو التطبيق هو اللي نقل المؤشر)
step('aim: back to aim item', lambda: swipe(-420, 0)); step('aim again: one finger up', lambda: swipe(0, -500, y=1500)); step('aim again: one finger down', lambda: swipe(0, 500))
step('aim: two finger double tap', lambda: tap2(400, 1300, 2), 3)
step('system back', lambda: sh('input keyevent 4'))
step('double tap and hold', lambda: run([{0: (540, 1300)}, {0: None}, {0: (540, 1300)}] + [{0: (540, 1300)}] * 22 + [{0: None}], 0.05), 3)
shot('3-end')
# الضربة كاملة: اختر الكورة، امش التصويب ثم القوة ثم نقطة الضرب ثم «اضرب» (204)، وضغطتين
step('shoot: choose the ball', lambda: tap2(540, 1300), 3)
for name in ('power', 'strike point', 'shoot button'): step(f'shoot: next to {name}', lambda: swipe(420, 0))
shot('4-shoot'); step('shoot: double tap on the button', lambda: tap2(540, 1300), 3)
