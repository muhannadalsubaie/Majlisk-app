"""يلعب لعبة ورق «لعب سريع» كاملة لين آخرها مع الروبوتات (مو لمس عشوائي): يضغط أوراقه والأزرار، ثم «العب مرة ثانية».
TABLES = quick-full [لعبة…]"""
import glob, os, random, re, subprocess, time
import xml.etree.ElementTree as ET
OUT = 'shots/android/quick'; os.makedirs(OUT, exist_ok=True)
PKG = 'com.majlisk.app'
def adb(*a): return subprocess.run(['adb', *a], capture_output=True, text=True, errors='replace').stdout
def sh(c): return adb('shell', c)
def say(*a): print(*a, flush=True)
def shot(n): open(f'{OUT}/{n}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
adb('root'); time.sleep(4); adb('wait-for-device'); sh('setenforce 0; settings put global hide_error_dialogs 1')
say(adb('install', '-r', '-g', sorted(glob.glob('android/app/build/outputs/apk/debug/*.apk'))[0]).strip())
H = int(re.findall(r'x(\d+)', sh('wm size'))[-1])
def nodes():
    sh('uiautomator dump /sdcard/u.xml >/dev/null 2>&1'); s = sh('cat /sdcard/u.xml')
    try: root = ET.fromstring(s[s.index('<?xml'):])
    except Exception: return []
    r = []
    for n in root.iter('node'):
        t = (n.get('content-desc') or n.get('text') or '').strip(); b = list(map(int, re.findall(r'\d+', n.get('bounds', ''))))
        if len(b) == 4 and b[2] > b[0] and b[3] > b[1]: r.append((t, n.get('clickable') == 'true', b))
    # زر بلا اسم والاسم داخله («مرّر»، «لونو!»، كومة السحب): الاسم يصير للزر نفسه
    def named(t, c, b):
        if t or not c: return t
        return next((u for u, _, d in r if u and d[0] >= b[0] and d[1] >= b[1] and d[2] <= b[2] and d[3] <= b[3]), '')
    return [(named(*x), x[1], x[2]) for x in r]
def tap(b): sh(f'input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}')
NO = re.compile(r'خروج|رجوع|إغلاق|غادر|دعوة|مايك|ميكروفون|محادثة|دردش|إعداد|قائمة|كيفية|صوت|إيماء|بطاقات|تغيير|سجل')
bad = 0
for g in os.environ['TABLES'].split()[1:] or ['lono']:
    sh(f'am force-stop {PKG}'); adb('logcat', '-b', 'all', '-c')
    sh(f'am start -W -n {PKG}/.MainActivity --es demo quick-{g}'); time.sleep(6)
    pid = sh(f'pidof {PKG}').strip(); end = time.time() + 540; games = taps = 0; seen = []; quiet = 0; score = None; rounds = 0
    while time.time() < end and games < 3:
        ns = nodes(); now = sh(f'pidof {PKG}').strip()
        if now != pid: break
        sc = tuple(t for t, _, _ in ns if re.fullmatch(r'[^0-9،]+ \d+', t) and '🂠' not in t)[:4]
        if len(sc) == 4 and sc != score:
            if score: rounds += 1; say(f'{g}: نهاية جولة {rounds}:', ' | '.join(sc)); shot(f'{g}-round{rounds}')
            score = sc
        for t, _, _ in ns:
            if t and t not in seen: seen.append(t)
        # المحاكي فيه نت، فيسأله «رجع الإنترنت، تبي تطلع؟»: لا، ونكمل
        no = next((x for x in ns if x[0] == 'لا'), None)
        if no: tap(no[2]); time.sleep(1); continue
        again = next((x for x in ns if 'العب مرة ثانية' in x[0]), None)
        if again:
            games += 1; say(f'{g}: نهاية لعبة {games} بعد {taps} ضغطة:', ' | '.join(t for t, _, _ in ns if t)[:400]); shot(f'{g}-over{games}'); tap(again[2]); time.sleep(4); continue
        # زر اللون: الاسم داخل الزر، فنضغط الاسم نفسه
        col = [x for x in ns if x[0] in ('أحمر', 'أصفر', 'أخضر', 'أزرق')]
        if col: tap(random.choice(col)[2]); taps += 1; time.sleep(1); continue
        can = [x for x in ns if x[1] and x[0] and not NO.search(x[0]) and x[2][1] > H * .3]
        if not can: quiet += 1; time.sleep(1); continue
        go = [x for x in can if re.search(r'لونو!|اكشف|اعترض|ابدأ الآن', x[0])] or can
        for x in random.sample(go, min(4, len(go))): tap(x[2]); taps += 1
    log = adb('logcat', '-d', '-b', 'crash,main,system'); now = sh(f'pidof {PKG}').strip()
    boom = now != pid or not pid or re.search(r'FATAL EXCEPTION|Fatal signal|ANR in com.majlisk|ForegroundServiceDidNot', log)
    bad += bool(boom); shot(f'{g}-full')
    say(f'== {g} full: {"CRASH" if boom else "ok"} games {games} rounds {rounds} taps {taps} quiet {quiet} pid {pid} -> {now}')
    if not games and not rounds: say('   last:', ' | '.join(f'{t}{b}' for t, c, b in ns if t or c)[:1500]); say('   seen:', ' | '.join(seen)[:1500]); bad += 1
    if boom:
        for l in [l for l in log.splitlines() if 'AndroidRuntime' in l or 'DEBUG   :' in l or 'ANR in' in l][:50]: say('   ', l[:260])
say('TOTAL BAD', bad)
