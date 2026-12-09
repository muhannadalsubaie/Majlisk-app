#!/usr/bin/env bash
# صور أندرويد بثلاث مقاسات (Google Play): جوال، تابلت 7، تابلت 10 — من التطبيق الحقيقي بوضع العرض
# (أندرويد 12: بدون شريط المهام اللي يطلع تحت في التابلت بالإصدارات الأحدث)
set -u
PKG=com.majlisk.app
adb wait-for-device
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
# شريط الحالة نظيف: 9:41، بطارية كاملة، بدون إشعارات
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
demo enter
demo clock -e hhmm 0941
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4 -e mobile show -e datatype none -e level 4
demo notifications -e visible false

for size in "phone 1080x2160 380" "tablet-7 1200x1920 320" "tablet-10 1600x2560 320" "tablet-10-landscape 1600x2560 320"; do
  set -- $size
  NAME=$1; RES=$2; DPI=$3
  mkdir -p "shots/android/$NAME"
  # التابلت بالعرض (للتأكد من شكل التطبيق لما يتدوّر، مو لصور المتجر)
  if [ "$NAME" = "tablet-10-landscape" ]; then adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; else adb shell settings put system user_rotation 0; fi
  adb shell wm size "$RES"
  adb shell wm density "$DPI"
  sleep 4
  for spec in $SHOTS; do
    IFS='|' read -r file screen color bg free <<< "$spec"
    adb shell am force-stop $PKG
    extra=""; [ "$free" = "1" ] && extra="--ez demoFree true"
    adb shell am start -W -n $PKG/.MainActivity --es demo "$screen" --ei demoColor "$color" --ei demoBg "$bg" $extra >/dev/null
    sleep 9
    adb exec-out screencap -p > "shots/android/$NAME/$file.png"
    echo "$NAME/$file $(stat -c %s "shots/android/$NAME/$file.png") bytes"
  done
done
adb shell wm size reset
adb shell wm density reset
