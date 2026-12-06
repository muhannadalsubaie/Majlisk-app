#!/usr/bin/env python3
"""يضيف ترجمات للقاموس (i18n.json في التطبيقين نفس الملف) بدون ما يغيّر ترتيب الموجود.
الاستخدام: python3 tools/i18n_add.py additions.json   ({"نص عربي": ["English", "Français"], ...})"""
import json, sys, os
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FILES = [os.path.join(ROOT, 'ios/Majlisk/i18n.json'), os.path.join(ROOT, 'android/app/src/main/assets/i18n.json')]
add = json.load(open(sys.argv[1], encoding='utf-8'))
d = json.load(open(FILES[0], encoding='utf-8'))
new = 0
for k, (en, fr) in add.items():
    if k not in d: new += 1
    d[k] = {'en': en, 'fr': fr}
s = json.dumps(d, ensure_ascii=False, indent=1) + '\n'
for f in FILES: open(f, 'w', encoding='utf-8').write(s)
print(f'added {new}, total {len(d)}')
