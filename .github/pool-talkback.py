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
sh('pm grant com.google.android.marvin.talkback android.permission.POST_NOTIFICATIONS')
# ورقة من أوراق اللاعب في البلوت: مكانها على الشاشة (قبل تشغيل قارئ الشاشة)
def acts(): sh(f'am force-stop {PKG}'); sh(f'am start -W -n {PKG}/.MainActivity --es demo z-acts --ei demoColor 0 --ei demoBg 0')
acts(); time.sleep(14); sh('uiautomator dump /sdcard/a.xml'); xml = sh('cat /sdcard/a.xml')
cards = [tuple(map(int, m)) for m in re.findall(r'class="android.widget.Button"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)]
cards = [c for c in cards if c[1] > 1300 and 60 < c[2] - c[0] < 420 and c[3] - c[1] > 100]
card = max(cards, key=lambda c: c[1]) if cards else (480, 1950, 600, 2100)
say('card', card, 'of', len(cards))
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
    fs = []
    for i in range(n + 1): fs.append({s: (x + s * 170 + dx * i / n, y + dy * i / n) for s in range(fingers)})
    return run(fs + [{s: None for s in range(fingers)}], gap)
def tap2(x, y, fingers=1):
    dn = {s: (x + s * 170, y) for s in range(fingers)}; up = {s: None for s in range(fingers)}
    return run([dn, up, dn, up], 0.05)
def step(name, f, wait=2.2):
    adb('logcat', '-c'); e = f(); e and say('   ', e); time.sleep(wait)
    say(f'== {name}'); say('\n'.join(l.split(' D pool')[-1] for l in adb('logcat', '-d', '-s', 'pool:D').splitlines() if ' D pool' in l) or '   (nothing)')
# إجراءات الورقة: تتغير الجولة والمؤشر في مكانه. لازم تطلع إجراءات الجولة الجديدة (0 = بدون الإصلاح للمقارنة)
cx, cy = (card[0] + card[2]) // 2, (card[1] + card[3]) // 2
for fix in (0, 1):
    sh(f'settings put global majlisk_nofresh {1 - fix}'); acts(); t0 = time.time(); time.sleep(10)
    step(f'acts fix={fix}: touch the card', lambda: run([{0: (cx, cy)}] * 25 + [{0: None}], 0.04)); shot(f'acts-{fix}-before')
    for i in range(2):
        step(f'acts fix={fix} round 1: swipe up', lambda: swipe(0, -500, y=1500)); step(f'acts fix={fix} round 1: double tap', lambda: tap2(540, 1200))
    time.sleep(max(0, 50 - (time.time() - t0))); shot(f'acts-{fix}-after')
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
step('aim: two finger double tap', lambda: tap2(400, 1300, 2), 3)
step('system back', lambda: sh('input keyevent 4'))
step('double tap and hold', lambda: run([{0: (540, 1300)}, {0: None}, {0: (540, 1300)}] + [{0: (540, 1300)}] * 22 + [{0: None}], 0.05), 3)
shot('3-end')
