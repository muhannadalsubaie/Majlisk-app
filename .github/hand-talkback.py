"""أوراق اليد مع TalkBack الحقيقي: نلمس كل ورقة من طرفيها ونسحب ورقة ورقة، ونتأكد إن المربع الأخضر على الورقة هذي بس، والمنطوق اسمها.
TABLES = hands <small|large> شاشة شاشة…"""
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
import numpy as np
args = os.environ['TABLES'].split(); NAME = args[1]; SCREENS = args[2:]
W, H, DPI = (720, 1280, 320) if NAME == 'small' else (1080, 2400, 420)
sh(f'wm size {W}x{H}; wm density {DPI}'); time.sleep(4)
svc = 'com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService'
TB = 'com.google.android.marvin.talkback'
# TalkBack يكتب كل اللي ينطقه في السجل
P = f'/data/user_de/0/{TB}/shared_prefs'
open('/tmp/p.xml', 'w').write('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n<string name="pref_log_level">2</string>\n</map>\n')
adb('push', '/tmp/p.xml', '/data/local/tmp/p.xml')
say(sh(f'am force-stop {TB}; mkdir -p {P}; cp /data/local/tmp/p.xml {P}/{TB}_preferences.xml; chown -R $(stat -c %u:%g /data/user_de/0/{TB}) {P}; restorecon -R {P}; chmod 660 {P}/*.xml; ls -l {P}').strip())
def reader(on):
    if on: sh(f'settings put secure enabled_accessibility_services {svc}; settings put secure accessibility_enabled 1'); time.sleep(7)
    else: sh('settings put secure accessibility_enabled 0; settings delete secure enabled_accessibility_services'); time.sleep(2)
# إعداداته تنكتب أول ما يشتغل: نضيف مستوى السجل بعدها
reader(True); reader(False); sh(f'am force-stop {TB}')
say(sh(f'grep -q pref_log_level {P}/{TB}_preferences.xml || sed -i \'s#</map>#<string name="pref_log_level">2</string></map>#\' {P}/{TB}_preferences.xml; ls -l {P}; grep -c pref_log_level {P}/*.xml').strip())
info = sh('getevent -pl'); dev = None
for blk in info.split('add device')[1:]:
    if 'ABS_MT_POSITION_X' in blk and (dev is None or re.search(r'multi_touch_1"', blk)):
        dev = re.search(r'(/dev/input/event\d+)', blk).group(1)
        mx = int(re.search(r'ABS_MT_POSITION_X.*?max (\d+)', blk).group(1)); my = int(re.search(r'ABS_MT_POSITION_Y.*?max (\d+)', blk).group(1)); btn = 'BTN_TOUCH' in blk
say(re.findall(r'name: .*', info)); say('device', dev, mx, my, btn)
def shot(n): open(f'{OUT}/{n}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
PW, PH = 1080, 2400
S = min(PW / W, PH / H); OX, OY = (PW - W * S) / 2, (PH - H * S) / 2
ev = lambda t, c, v: struct.pack('<qqHHi', 0, 0, t, c, v)
tid = [100]
def run(points, gap):
    """إصبع واحد يمشي على النقاط ثم يرفع"""
    parts = []
    for i, p in enumerate(points + [None]):
        b = ev(3, 47, 0)
        if p is None: b += ev(3, 57, -1)
        else:
            if i == 0: tid[0] += 1; b += ev(3, 57, tid[0])
            b += ev(3, 53, int((p[0] * S + OX) / PW * mx)) + ev(3, 54, int((p[1] * S + OY) / PH * my)) + ev(3, 58, 60) + ev(3, 48, 5)
        if btn: b += ev(1, 330, 0 if p is None else 1)
        parts.append(b + ev(0, 0, 0))
    d = '/tmp/ev'; subprocess.run(['rm', '-rf', d]); os.makedirs(d)
    for i, p in enumerate(parts): open(f'{d}/{i:03d}', 'wb').write(p)
    sh('rm -rf /data/local/tmp/ev'); adb('push', d, '/data/local/tmp/ev')
    sh(f'for i in $(ls /data/local/tmp/ev); do cat /data/local/tmp/ev/$i > {dev}; sleep {gap}; done')
def raw():
    b = subprocess.run(['adb', 'exec-out', 'screencap'], capture_output=True).stdout; w, h = struct.unpack('<II', b[:8])
    return np.frombuffer(b[len(b) - w * h * 4:], np.uint8).reshape(h, w, 4).astype(int)
def gmask():
    """اللي تغيّر عن الشاشة قبل القارئ وصار أخضر: إطار القارئ (حتى فوق ورقة ملونة)"""
    a = raw(); r, g, b = a[..., 0], a[..., 1], a[..., 2]
    return (np.abs(a[..., :3] - base).sum(2) > 45) & (g - b > 50) & (g > r + 8)
base = None
def green():
    """مربع إطار قارئ الشاشة (يسار، فوق، يمين، تحت)"""
    m = gmask()
    m[:60] = False
    X = np.where(m.sum(0) > 40)[0]; Y = np.where(m.sum(1) > 30)[0]
    return (int(X[0]), int(Y[0]), int(X[-1]), int(Y[-1])) if len(X) and len(Y) else None
def spoken():
    return ' '.join(re.findall(r'Speaking fragment text "(.*?)" with spans', adb('logcat', '-d'), re.S))
near = lambda g, b: g is not None and all(abs(p - q) <= 12 for p, q in zip(g, b))
# بدون مسافات وعلامات: TalkBack يقسم الجملة قطع
clean = lambda t: re.sub(r'[\W_]+', '', t)
total = bad = 0
def check(kind, t, b):
    global total, bad
    g = green(); s = spoken(); total += 1
    # المنطوق: اسم الورقة لازم يكون فيه
    ok = near(g, b); heard = clean(t) in clean(s)
    if not ok or not heard: bad += 1
    say('  ', kind, 'ok ' if ok else 'BADFRAME', 'said' if heard else 'NOTSAID', t[:26], b, 'frame', g, '' if heard else f'<< {s[:120]} >>')
    return ok
tbl = 0
for demo in SCREENS:
    reader(False)
    sh(f'am force-stop {PKG}'); sh(f'am start -W -n {PKG}/.MainActivity --es demo {demo} --ei demoColor 0 --ei demoBg 0'); time.sleep(8); els = []
    for _ in range(8):
        els = []; sh('rm -f /sdcard/a.xml'); sh('uiautomator dump /sdcard/a.xml 2>&1'); xml = sh('cat /sdcard/a.xml 2>/dev/null')
        for n in re.findall(r'<node [^>]*>', xml):
            g = lambda k: (re.search(r'\b' + k + '="([^"]*)"', n) or ['', ''])[1]
            b = tuple(map(int, re.findall(r'\d+', g('bounds')))); t = __import__('html').unescape(g('content-desc') or g('text'))
            if t and g('clickable') == 'true' and b[1] > H * 0.5: els.append((t, b))
        if len(els) > 4: break
        time.sleep(2)
    say(f'== {NAME} {demo}: {len(els)} items')
    for i in range(len(els)):
        for j in range(i + 1, len(els)):
            p, q = els[i][1], els[j][1]; w = min(p[2], q[2]) - max(p[0], q[0]); h = min(p[3], q[3]) - max(p[1], q[1])
            if w > 4 and h > 4: bad += 1; say(f'   OVERLAP {w}x{h}: {els[i][0][:24]} {p} / {els[j][0][:24]} {q}')
    base = raw()[..., :3]; reader(True); shot(f'{NAME}-{demo}-0')
    if not els: bad += 1; continue
    if not tbl:
        # أول مرة: كيف يكتب TalkBack منطوقه في السجل، وهل بقي مستوى السجل
        tbl = 1; say(sh(f'grep -o "pref_log_level[^/]*" {P}/*.xml')); pid = sh(f'pidof {TB}').split()
        say('TB LOG:\n' + '\n'.join([l[:220] for l in adb('logcat', '-d').splitlines() if pid and f' {pid[0]} ' in l if 'peak' in l or 'text=' in l or 'ERROR' in l][-25:]))
    # اللمس: طرف الورقة الأيسر ثم الأيمن (مكان التراكب)
    for t, b in els:
        w = b[2] - b[0]; cy = (b[1] + b[3]) // 2
        for side, x in (('L', b[0] + max(6, w // 8)), ('R', b[2] - max(6, w // 8))):
            run([(W / 2, H * 0.3 + i) for i in range(3)], 0.03); time.sleep(0.5); adb('logcat', '-c')
            run([(x, cy - 5 + i) for i in range(10)], 0.05); time.sleep(0.8); check(side, t, b)
    # السحب: من أول عنصر، كل سحبة عنصر واحد بالترتيب
    b = els[0][1]; run([((b[0] + b[2]) / 2, (b[1] + b[3]) / 2 - 5 + i) for i in range(10)], 0.05); time.sleep(0.8)
    for t, b in els[1:]:
        adb('logcat', '-c'); run([(W * 0.4 + i * W * 0.065, H * 0.55) for i in range(7)], 0); time.sleep(1.0)
        check('swipe', t, b)
    shot(f'{NAME}-{demo}-1')
say(f'RESULT {NAME}: {total} checks, bad {bad}')
