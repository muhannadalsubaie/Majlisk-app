#!/usr/bin/env bash
# صور نشر شاملة آيفون: كل الطاولات والشاشات والمظاهر وأشكال الطاولات (وضع العرض)
set -u
APP=$(ls -d ios/build/Build/Products/Debug-iphonesimulator/*.app | head -1)
BID=$(/usr/libexec/PlistBuddy -c "Print CFBundleIdentifier" "$APP/Info.plist")
pick() { xcrun simctl list devices available -j | python3 -c "
import json,sys
d=json.load(sys.stdin)['devices']
c=[x for k,v in sorted(d.items()) if 'iOS' in k for x in v if x['name'].startswith('$1') and '$2' in x['name']]
print(c[-1]['udid'] if c else '')"; }
UDID=$(pick iPhone 'Pro Max')
[ -z "$UDID" ] && { echo "no iPhone Pro Max simulator"; exit 1; }
xcrun simctl boot "$UDID" || true
xcrun simctl bootstatus "$UDID" -b
xcrun simctl ui "$UDID" appearance dark || true
xcrun simctl install "$UDID" "$APP"
shoot() { # الاسم الشاشة اللون الخلفية الشكل المظهر [free]
  local name=$1 screen=$2 color=$3 bg=$4 shape=$5 look=$6 free=${7:-}
  mkdir -p "shots/ios/$(dirname "$name")"
  xcrun simctl terminate "$UDID" "$BID" 2>/dev/null || true
  if [ "$free" = free ]; then
    xcrun simctl launch "$UDID" "$BID" -demo "$screen" -demoColor "$color" -demoBg "$bg" -demoShape "$shape" -demoLook "$look" -demoFree >/dev/null
  else
    xcrun simctl launch "$UDID" "$BID" -demo "$screen" -demoColor "$color" -demoBg "$bg" -demoShape "$shape" -demoLook "$look" >/dev/null
  fi
  sleep 7
  xcrun simctl io "$UDID" screenshot "shots/ios/$name.png"
}
i=0
for screen in baloot domino jackaroo ludo tarneeb trix konkan shayeb z-lono z-lono-teams z-n99 z-n99move z-n99tricks z-farkle z-scopa z-scopa-es z-chess z-konkan6 z-konkan-teams z-trixc z-shayeb6 z-ludo-teams z-jackaroo-c z-domino4 z-tarneeb z-baloot; do
  shoot "tables/$screen" "$screen" $((i % 9)) $((i % 4)) $((i % 4)) "$i"
  i=$((i + 1))
done
for shape in 0 1 2 3; do
  shoot "shapes/baloot-shape$shape" z-baloot 0 1 "$shape" "$shape"
  shoot "shapes/n99-shape$shape" z-n99 2 3 "$shape" $((shape + 1))
  shoot "shapes/scopa-shape$shape" z-scopa 1 2 "$shape" $((shape + 2))
  shoot "shapes/farkle-shape$shape" z-farkle 8 3 "$shape" $((shape + 3))
  shoot "shapes/trix-shape$shape" trix 3 0 "$shape" $((shape + 4))
done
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
for color in 0 1 2 3 4 5 6 7 8; do
  for bg in 0 1 2 3; do
    shoot "themes/home-color$color-bg$bg" home "$color" "$bg" 0 "$color"
  done
done
find shots/ios -name '*.png' | wc -l
xcrun simctl shutdown "$UDID" || true
