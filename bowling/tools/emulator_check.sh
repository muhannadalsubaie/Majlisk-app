#!/usr/bin/env bash
# Emulator check for the bowling game (CI): install, open the bowling screen,
# start a practice game, screenshot along the way, and print any crash.
#   emulator_check.sh <apk> <outdir>
set -u
APK=$1; OUT=$2
mkdir -p "$OUT"
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb install -r -g "$APK" || { echo "::error::install failed"; exit 1; }
adb logcat -c
read -r W H < <(adb shell wm size | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p' | tail -n1)
W=${W:-1080}; H=${H:-1920}; echo "screen ${W}x${H}"
shot() { echo "shot $1 $(date +%T)"; timeout 40 adb exec-out screencap -p > "$OUT/$1.png" || echo "::warning::screencap $1 timed out"; }
tap_text() {  # tap the first UI node whose text or content-desc contains $1
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
  python3 - "$1" "$OUT/ui.xml" <<'PY' > /tmp/xy
import re, sys
want, path = sys.argv[1], sys.argv[2]
x = open(path, encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', x):
    n = m.group(0)
    if want in n:
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            a, c, d, e = map(int, b.groups()); print((a + d) // 2, (c + e) // 2); break
PY
  read -r X Y < /tmp/xy || return 1
  [ -n "${X:-}" ] && adb shell input tap "$X" "$Y"
}
# 1) شاشة الاختيار تفتح
timeout 40 adb shell am start -n com.majlisk.app/.bowling.BowlingActivity
sleep 8; shot 1-setup
timeout 30 adb shell am force-stop com.majlisk.app; sleep 2
# 2) تدريب على طول (بدون لمس الأزرار): المشهد ثلاثي الأبعاد واللعب
timeout 40 adb shell am start -n com.majlisk.app/.bowling.BowlingActivity --ez ci_practice true
for i in 2 3 4 5; do sleep 6; shot "$i-game"; done
# تخطي الحركة الأولى (زر «تخطي» تحت) لو باقية
timeout 40 adb shell input tap $((W / 2)) $((H * 93 / 100)); sleep 3
# a flick up from the ball (throw)
timeout 40 adb shell input swipe $((W / 2)) $((H * 88 / 100)) $((W / 2 + 5)) $((H * 55 / 100)) 120
for i in 6 7 8; do sleep 4; shot "$i-throw"; done
timeout 60 adb logcat -d -b crash > "$OUT/crash.txt" 2>/dev/null || true
timeout 60 adb logcat -d | grep -E "bowling|Bowling|FATAL|AndroidRuntime|DEBUG|libc|E Filament" | tail -n 400 > "$OUT/log.txt"
echo "----- crash buffer -----"; cat "$OUT/crash.txt"
echo "----- log -----"; tail -n 120 "$OUT/log.txt"
if grep -q "FATAL\|Fatal signal" "$OUT/crash.txt" "$OUT/log.txt"; then echo "::error::the game crashed"; exit 1; fi
timeout 30 adb shell pidof com.majlisk.app >/dev/null || { echo "::error::app not running"; exit 1; }
echo "bowling ran without crashing"
