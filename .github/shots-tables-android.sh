#!/usr/bin/env bash
# فحص الطاولات: كل لعبة على جوال صغير وجوال كبير (وضع العرض)
set -u
# tables=store: صور المتجرين للنسخة الحالية (البلياردو والشطرنج بس، تنضاف على الصور الحالية)
if [ "${TABLES:-}" = store ]; then
  export SHOTS="20-pool|z-pool|0|0|0 21-chess|z-chess|0|0|0"
  exec bash .github/shots-android.sh
fi
# tables=publish: صور النشر الشاملة بدل فحص الطاولات
[ "${TABLES:-}" = publish ] && exec bash .github/shots-publish-android.sh
PKG=com.majlisk.app
adb wait-for-device
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
# tables=pooltouch: تجربة البلياردو باللمس
[ "${TABLES:-}" = pooltouch ] && exec python3 .github/pool-touch.py
for size in "small 720x1280 320" "large 1080x2400 420" "tablet 1600x2560 320"; do
  set -- $size
  NAME=$1; mkdir -p "shots/android/$NAME"
  adb shell wm size "$2"; adb shell wm density "$3"; sleep 4
  for screen in $TABLES; do
    adb shell am force-stop $PKG
    adb shell am start -W -n $PKG/.MainActivity --es demo "${screen%-glass}" --ei demoColor "$(case "$screen" in *-glass) echo 8;; *) echo 0;; esac)" --ei demoBg 0 >/dev/null
    # حركة: صور متتالية
    case "$screen" in *-break) for i in 1 2 3 4 5 6; do sleep 1; adb exec-out screencap -p > "shots/android/$NAME/$screen-$i.png"; done;; esac
    sleep 7
    adb exec-out screencap -p > "shots/android/$NAME/$screen.png"
    # مربعات قارئ الشاشة ونصوصها بالترتيب (نفس الشجرة اللي يقراها TalkBack)
    [ "$NAME" = tablet ] || { adb shell uiautomator dump /sdcard/ax.xml >/dev/null 2>&1 && adb pull /sdcard/ax.xml "shots/android/$NAME/$screen.xml" >/dev/null 2>&1; }
    adb logcat -d -t 400 AndroidRuntime:E '*:S' > "shots/android/$NAME/$screen.log" || true
  done
done
# أي مربعين داخلين على بعض (نفس اللي يمشي عليه قارئ الشاشة)
for n in small large; do echo "######## $n"; python3 .github/ax-android.py shots/android/$n/*.xml; done
