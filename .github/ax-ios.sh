#!/usr/bin/env bash
# مربعات قارئ الشاشة لكل لعبة على أصغر وأكبر آيفون (الاثنين مع بعض)
set -u
pick() { xcrun simctl list devices available -j | python3 -c "
import json,sys
d=json.load(sys.stdin)['devices']
c=[x for k,v in sorted(d.items()) if 'iOS' in k for x in v if x['name'].startswith('$1') and '$2' in x['name']]
print(c[-1]['udid'] if c else '')"; }
SMALL=$(pick 'iPhone SE' ''); [ -z "$SMALL" ] && SMALL=$(pick 'iPhone 16e' '')
# مقاس وسط (390x844): أضيق من الكبير، فاللي يضبط عليه يضبط على الأكبر
MID=$(pick 'iPhone 16e' ''); [ -z "$MID" ] && MID=$(pick 'iPhone 14' ''); [ -z "$MID" ] && MID=$(pick 'iPhone 1' 'Pro')
RUN=$(ls ios/build/Build/Products/*.xctestrun | head -1)
run() { xcodebuild test-without-building -xctestrun "$RUN" -destination "id=$1" -resultBundlePath "ax-$2.xcresult" > "ax-$2.log" 2>&1; }
run "$SMALL" small & run "$MID" mid & wait
for d in small mid; do echo "######## $d"; grep -E "error:|TEST (EXECUTE )?(SUCC|FAIL)|with 0 failures" "ax-$d.log" | head; python3 .github/ax-check.py "ax-$d.log"; done
