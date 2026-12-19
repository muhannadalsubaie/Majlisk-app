#!/usr/bin/env bash
# فحص الطاولات: كل لعبة على جوال صغير وجوال كبير (وضع العرض)
set -u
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
    sleep 7
    adb exec-out screencap -p > "shots/android/$NAME/$screen.png"
  done
done
