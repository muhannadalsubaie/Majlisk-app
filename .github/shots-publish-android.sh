#!/usr/bin/env bash
# صور نشر شاملة: كل الطاولات والشاشات والمظاهر وأشكال الطاولات (وضع العرض، نسخة التطوير)
set -u
PKG=com.majlisk.app
adb wait-for-device
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
# مقاس كبير احترافي للنشر
adb shell wm size 1080x2400; adb shell wm density 420; sleep 4
shoot() { # الاسم الشاشة اللون الخلفية الشكل المظهر [free]
  local name=$1 screen=$2 color=$3 bg=$4 shape=$5 look=$6 free=${7:-}
  mkdir -p "shots/android/$(dirname "$name")"
  adb shell am force-stop $PKG
  if [ "$free" = free ]; then
    adb shell am start -W -n $PKG/.MainActivity --es demo "$screen" --ei demoColor "$color" --ei demoBg "$bg" --ei demoShape "$shape" --ei demoLook "$look" --ez demoFree true >/dev/null
  else
    adb shell am start -W -n $PKG/.MainActivity --es demo "$screen" --ei demoColor "$color" --ei demoBg "$bg" --ei demoShape "$shape" --ei demoLook "$look" >/dev/null
  fi
  sleep 7
  adb exec-out screencap -p > "shots/android/$name.png"
}
# الطاولات: كل لعبة ونوع، بأشكال ومظاهر متنوعة
i=0
for screen in baloot domino jackaroo ludo tarneeb trix konkan shayeb z-lono z-lono-teams z-n99 z-n99move z-n99tricks z-farkle z-scopa z-scopa-es z-chess z-konkan6 z-konkan-teams z-trixc z-shayeb6 z-ludo-teams z-jackaroo-c z-domino4 z-tarneeb z-baloot; do
  shoot "tables/$screen" "$screen" $((i % 9)) $((i % 4)) $((i % 4)) "$i"
  i=$((i + 1))
done
# أشكال الطاولات الأربعة للبلوت و٩٩ وسكوبا وفاركل والتريكس
for shape in 0 1 2 3; do
  shoot "shapes/baloot-shape$shape" z-baloot 0 1 "$shape" "$shape"
  shoot "shapes/n99-shape$shape" z-n99 2 3 "$shape" $((shape + 1))
  shoot "shapes/scopa-shape$shape" z-scopa 1 2 "$shape" $((shape + 2))
  shoot "shapes/farkle-shape$shape" z-farkle 8 3 "$shape" $((shape + 3))
  shoot "shapes/trix-shape$shape" trix 3 0 "$shape" $((shape + 4))
done
# الشاشات الرئيسية
shoot "screens/home" home 0 1 0 0
shoot "screens/home-free" free 0 0 0 0 free
shoot "screens/pro" pro 0 0 0 0 free
shoot "screens/look" look 1 2 0 1
shoot "screens/settings" settings 8 3 0 0
shoot "screens/shop" shop 0 0 0 0
shoot "screens/profile" profile 2 1 0 0
shoot "screens/more" more 0 1 0 0
shoot "screens/tours" tours 0 1 0 0
shoot "screens/create" create 0 1 0 0
shoot "screens/join" join 0 1 0 0
shoot "screens/notes" notes 0 1 0 0
shoot "screens/leaders" leaders 0 1 0 0
# كل المظاهر: ٩ ألوان × ٤ خلفيات على الرئيسية
for color in 0 1 2 3 4 5 6 7 8; do
  for bg in 0 1 2 3; do
    shoot "themes/home-color$color-bg$bg" home "$color" "$bg" 0 "$color"
  done
done
find shots/android -name '*.png' | wc -l
