#!/usr/bin/env bash
# فحص الطاولات: كل لعبة على أصغر آيفون وأكبر آيفون (وضع العرض)
set -u
# tables=store: صور المتجرين للنسخة الحالية (الألعاب الجديدة أول)
if [ "${TABLES:-}" = store ]; then
  export SHOTS="01-home|home|0|1|0 02-pool|z-pool|0|0|0 03-baloot|baloot|0|0|0 04-chess|z-chess|0|0|0 05-lono|z-lono|0|0|0 06-n99|z-n99|0|0|0 07-scopa|z-scopa|0|0|0 08-farkle|z-farkle|0|0|0 09-jackaroo|jackaroo|0|0|0 10-look|look-pool-3|0|0|0"
  exec bash .github/shots-ios.sh
fi
# tables=publish: صور النشر الشاملة بدل فحص الطاولات
[ "${TABLES:-}" = publish ] && exec bash .github/shots-publish-ios.sh
APP=$(ls -d ios/build/Build/Products/Debug-iphonesimulator/*.app | head -1)
BID=$(/usr/libexec/PlistBuddy -c "Print CFBundleIdentifier" "$APP/Info.plist")
pick() { xcrun simctl list devices available -j | python3 -c "
import json,sys
d=json.load(sys.stdin)['devices']
c=[x for k,v in sorted(d.items()) if 'iOS' in k for x in v if x['name'].startswith('$1') and '$2' in x['name']]
print(c[-1]['udid'] if c else '')"; }
shoot() {
UDID=$1; DIR=shots/ios/$2
[ -z "$UDID" ] && { echo "no device for $2"; return; }
xcrun simctl boot "$UDID" || true
xcrun simctl bootstatus "$UDID" -b
xcrun simctl ui "$UDID" appearance dark || true
xcrun simctl install "$UDID" "$APP"
mkdir -p "$DIR"
for screen in $TABLES; do
  xcrun simctl terminate "$UDID" "$BID" 2>/dev/null || true
  xcrun simctl launch "$UDID" "$BID" -demo "$screen" -demoColor 0 -demoBg 0
  case "$screen" in *-break) for i in 1 2 3 4 5 6; do sleep 1; xcrun simctl io "$UDID" screenshot "$DIR/$screen-$i.png"; done;; esac
  sleep 7
  xcrun simctl io "$UDID" screenshot "$DIR/$screen.png"
done
xcrun simctl shutdown "$UDID" || true
}
SMALL=$(pick 'iPhone SE' ''); [ -z "$SMALL" ] && SMALL=$(pick 'iPhone 16e' ''); [ -z "$SMALL" ] && SMALL=$(pick 'iPhone 1' 'mini')
shoot "$SMALL" small
shoot "$(pick iPhone 'Pro Max')" large
