#!/usr/bin/env bash
# صور آيفون 6.9 إنش وآيباد 13 إنش (App Store) من التطبيق الحقيقي بوضع العرض
set -u
APP=$(ls -d ios/build/Build/Products/Debug-iphonesimulator/*.app | head -1)
BID=$(/usr/libexec/PlistBuddy -c "Print CFBundleIdentifier" "$APP/Info.plist")
pick() { xcrun simctl list devices available -j | python3 -c "
import json,sys
d=json.load(sys.stdin)['devices']
c=[x for k,v in sorted(d.items()) if 'iOS' in k for x in v if x['name'].startswith('$1') and '$2' in x['name']]
print(c[-1]['udid'])"; }
# أكبر آيفون (Pro Max، 6.9 إنش) وأكبر آيباد (13 إنش): المقاسين المطلوبين في App Store
shoot() {
UDID=$1; DIR=shots/ios/$2
echo "device $UDID app $APP id $BID -> $DIR"
xcrun simctl boot "$UDID" || true
xcrun simctl bootstatus "$UDID" -b
xcrun simctl ui "$UDID" appearance dark || true
xcrun simctl status_bar "$UDID" override --time 9:41 --batteryState charged --batteryLevel 100 --cellularMode active --cellularBars 4 --wifiBars 3 || true
xcrun simctl install "$UDID" "$APP"
xcrun simctl privacy "$UDID" revoke all "$BID" || true
mkdir -p "$DIR"
for spec in $SHOTS; do
  IFS='|' read -r file screen color bg free <<< "$spec"
  xcrun simctl terminate "$UDID" "$BID" 2>/dev/null || true
  extra=""; [ "$free" = "1" ] && extra="-demoFree"
  xcrun simctl launch "$UDID" "$BID" -demo "$screen" -demoColor "$color" -demoBg "$bg" $extra
  sleep 10
  xcrun simctl io "$UDID" screenshot "$DIR/$file.png"
done
ls -la "$DIR"
xcrun simctl shutdown "$UDID" || true
}
shoot "$(pick iPhone 'Pro Max')" iphone-6.9
shoot "$(pick iPad '13')" ipad-13
