#!/usr/bin/env bash
# فحص الطاولات: كل لعبة على جوال صغير وجوال كبير (وضع العرض)
set -u
# tables=store: صور المتجرين للنسخة الحالية (الألعاب الجديدة أول)
if [ "${TABLES:-}" = store ]; then
  export SHOTS="01-home|home|0|1|0 02-pool|z-pool|0|0|0 03-baloot|baloot|0|0|0 04-chess|z-chess|0|0|0 05-lono|z-lono|0|0|0 06-n99|z-n99|0|0|0 07-scopa|z-scopa|0|0|0 08-farkle|z-farkle|0|0|0 09-jackaroo|jackaroo|0|0|0 10-look|look-pool-3|0|0|0"
  exec bash .github/shots-android.sh
fi
# tables=publish: صور النشر الشاملة بدل فحص الطاولات
[ "${TABLES:-}" = publish ] && exec bash .github/shots-publish-android.sh
PKG=com.majlisk.app
adb wait-for-device
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
for size in "small 720x1280 320" "large 1080x2400 420"; do
  set -- $size
  NAME=$1; mkdir -p "shots/android/$NAME"
  adb shell wm size "$2"; adb shell wm density "$3"; sleep 4
  for screen in $TABLES; do
    adb shell am force-stop $PKG
    adb shell am start -W -n $PKG/.MainActivity --es demo "$screen" --ei demoColor 0 --ei demoBg 0 >/dev/null
    # حركة: صور متتالية
    case "$screen" in *-break) for i in 1 2 3 4 5 6; do sleep 1; adb exec-out screencap -p > "shots/android/$NAME/$screen-$i.png"; done;; esac
    sleep 7
    adb exec-out screencap -p > "shots/android/$NAME/$screen.png"
    adb logcat -d -t 400 AndroidRuntime:E '*:S' > "shots/android/$NAME/$screen.log" || true
  done
done
