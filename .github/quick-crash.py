"""يلعب «لعب سريع» حقيقي مع الروبوتات في كل لعبة، بلمس عشوائي، مرة بدون قارئ الشاشة ومرة معه، ويطبع أي خروج مفاجئ
TABLES = quick [لعبة لعبة…]"""
import glob, os, re, subprocess, time
OUT = 'shots/android/quick'; os.makedirs(OUT, exist_ok=True)
PKG = 'com.majlisk.app'; TB = 'com.google.android.marvin.talkback'
def adb(*a): return subprocess.run(['adb', *a], capture_output=True, text=True, errors='replace').stdout
def sh(c): return adb('shell', c)
def say(*a): print(*a, flush=True)
adb('root'); time.sleep(4); adb('wait-for-device'); sh('setenforce 0; settings put global hide_error_dialogs 1')
say(adb('install', '-r', '-g', sorted(glob.glob('android/app/build/outputs/apk/debug/*.apk'))[0]).strip())
sh(f'pm grant {TB} android.permission.POST_NOTIFICATIONS')
def reader(on):
    if on: sh(f'settings put secure enabled_accessibility_services {TB}/{TB}.TalkBackService; settings put secure accessibility_enabled 1'); time.sleep(5)
    else: sh('settings put secure accessibility_enabled 0; settings delete secure enabled_accessibility_services'); time.sleep(1)
def crashed():
    log = adb('logcat', '-d', '-b', 'crash,main,system')
    out = re.findall(r'(?:FATAL EXCEPTION|Fatal signal|ANR in com.majlisk|ForegroundServiceDidNot).*', log)
    return [l for l in log.splitlines() if ('AndroidRuntime' in l or 'libc    :' in l or 'DEBUG   :' in l or 'ANR in' in l)][:45] if out else []
bad = 0
for g in os.environ['TABLES'].split()[1:] or 'baloot domino jackaroo ludo tarneeb trix konkan shayeb chess pool lono n99 farkle scopa'.split():
    for tb in (False, True):
        reader(False); sh(f'am force-stop {PKG}'); adb('logcat', '-b', 'all', '-c')
        if tb: reader(True)
        sh(f'am start -W -n {PKG}/.MainActivity --es demo quick-{g}'); time.sleep(6); pid = sh(f'pidof {PKG}').strip(); end = time.time() + 45; seed = 1
        while time.time() < end:
            if tb:
                # قارئ الشاشة: ينتقل بين العناصر ويضغطها (نفس اللاعب الكفيف)
                sh('for i in 1 2 3; do input keyevent --longpress 0; input swipe 300 1300 800 1300 60; sleep 0.3; done; input tap 540 1900; input tap 540 1900')
            else: sh(f'monkey -p {PKG} -s {seed} --pct-touch 85 --pct-motion 15 --pct-syskeys 0 --pct-nav 0 --pct-majornav 0 --pct-appswitch 0 --pct-anyevent 0 --throttle 60 120')
            seed += 1
            if sh(f'pidof {PKG}').strip() != pid: break
        now = sh(f'pidof {PKG}').strip(); c = crashed()
        ok = now == pid and pid and not c
        bad += not ok
        say(f'== {g} {"reader" if tb else "touch"}: {"ok" if ok else "CRASH"} pid {pid} -> {now} front {sh("dumpsys activity activities | grep -m1 -o ResumedActivity.*").strip()[:90]}')
        for l in c: say('   ', l[:260])
        open(f'{OUT}/{g}-{"r" if tb else "t"}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
# الدخول والخروج السريع: الخدمة تنطلب وتوقف قبل ما تشتغل
reader(False); adb('logcat', '-b', 'all', '-c')
for i in range(12):
    sh(f'am start -n {PKG}/.MainActivity --es demo quick-baloot --activity-clear-task --activity-new-task; sleep 0.{i % 6 + 3}; am start -n {PKG}/.MainActivity --es demo home --activity-clear-task --activity-new-task'); time.sleep(1.5)
time.sleep(12); c = crashed(); bad += bool(c); say('== fast in/out:', 'CRASH' if c else 'ok')
for l in c: say('   ', l[:260])
say('TOTAL BAD', bad)
