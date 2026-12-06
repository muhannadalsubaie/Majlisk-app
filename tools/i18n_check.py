#!/usr/bin/env python3
"""
فحص الترجمة: يطلع كل النصوص العربية من التطبيقين (والخادم لو انعطى مساره)،
ويترجمها بنفس طريقة التطبيق (I18n.swift / I18n.kt): نص مطابق، أو قالب، أو تقسيم على الفواصل.
أي نص يبقى فيه عربي بعد الترجمة = ناقص من القاموس (i18n.json).
الاستخدام: python3 tools/i18n_check.py [مسار الخادم] [--all]
"""
import json, re, sys, glob, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DICT = os.path.join(ROOT, 'ios/Majlisk/i18n.json')
AR = re.compile('[ء-ي]')
SEPS = [("\n", "\n"), (". ", ". "), (" — ", " — "), ("، ", ", "), ("،", ","), (": ", ": "), (" · ", " · "), (" و", " & ")]

def load():
    d = json.load(open(DICT, encoding='utf-8'))
    exact, tpls = {}, []
    for k, o in d.items():
        if '{0}' not in k:
            exact[k] = o.get('en', k); continue
        lit = re.sub(r'\{\d\}', '', k)
        if not AR.search(lit): continue
        pat, rest, first = '^', k, True
        while True:
            m = re.search(r'\{\d\}', rest)
            if not m: break
            l = rest[:m.start()]
            pat += re.escape(l) + (r'(\S+)' if (not first and l == ' ') else '(.*?)')
            first = False
            rest = rest[m.end():]
        pat += re.escape(rest) + '$'
        tpls.append((re.compile(pat, re.S), o.get('en', k), len(lit)))
    tpls.sort(key=lambda t: -t[2])
    return d, exact, tpls

def leftover(s): return len(AR.findall(s))

def translate(s, exact, tpls, depth=0):
    if not s or depth > 8 or not AR.search(s): return s
    if s in exact: return exact[s]
    t = s.strip(' ')
    if len(t) != len(s) and t:
        i = s.index(t)
        return s[:i] + translate(t, exact, tpls, depth + 1) + s[i + len(t):]
    best = None
    for re_, out, _ in tpls:
        m = re_.match(s)
        if not m: continue
        for n, g in enumerate(m.groups()):
            out = out.replace('{%d}' % n, translate(g, exact, tpls, depth + 1))
        best = out
        break
    if best is not None and leftover(best) == 0: return best
    for sep, rep in SEPS:
        if sep in s:
            alt = rep.join(translate(p, exact, tpls, depth + 1) for p in s.split(sep))
            if best is not None and leftover(alt) >= leftover(best): return best
            return alt
    return best if best is not None else s

# النصوص: نستبدل الأجزاء المتغيرة باسم لاتيني (مثل اسم لاعب)
SAMPLE = 'Sam'
def strip_interp(s, lang):
    if lang == 'swift':
        out, i = '', 0
        while i < len(s):
            if s.startswith('\\(', i):
                depth, j = 1, i + 2
                while j < len(s) and depth:
                    depth += {'(': 1, ')': -1}.get(s[j], 0); j += 1
                out += SAMPLE; i = j
            else:
                out += s[i]; i += 1
        return out.replace('\\n', '\n').replace('\\"', '"')
    if lang == 'kt':
        s = re.sub(r'\$\{[^{}]*(\{[^{}]*\}[^{}]*)*\}', SAMPLE, s)
        s = re.sub(r'\$[A-Za-z_][A-Za-z0-9_.]*', SAMPLE, s)
        return s.replace('\\n', '\n').replace('\\"', '"')
    s = re.sub(r'\$\{[^{}`]*(\{[^{}`]*\}[^{}`]*)*\}', SAMPLE, s)
    return s.replace('\\n', '\n')

# أجزاء نص تتركب وقت التشغيل (تتترجم كاملة بقالبها)، ونصوص مقصود تبقى عربي:
# أرقام بالكلمات وتسميات الأوراق الشامية (للعربي بس) واسم «العربية» في قائمة اللغات
# وفي الخادم: سجل اللعب والتشخيص ورسائل الدعم وأسماء الروبوتات (tools/i18n_ignore.json، والمتغير فيها Sam)
IGNORE = {'ال', 'العقود: '} | set(json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'i18n_ignore.json'), encoding='utf-8')))
IGNORE_FILES = ('I18n.swift', 'I18n.kt', 'badwords.ts', 'report.ts', 'qaidReport.ts', 'username.ts')
SKIP = re.compile(r'[\^\$\*\|\[\]]|\(\?|\\p\{|ر\.س')  # أنماط regex وأسعار

def scan_string(src, i, lang, quote):
    """يقرأ نص يبدأ بعد علامة الفتح عند i، ويرجع (النص الخام بعد استبدال المتغيرات، نهاية النص).
    المتغيرات (\\( ) في سويفت و ${ } في كوتلن وتايبسكربت) تنقرأ كاملة حتى لو فيها نصوص داخلها"""
    out = ''
    n = len(src)
    while i < n:
        c = src[i]
        if c == '\\' and lang == 'swift' and src.startswith('\\(', i):
            i = skip_code(src, i + 2, lang, ')'); out += SAMPLE; continue
        if c == '\\':
            nx = src[i + 1] if i + 1 < n else ''
            out += {'n': '\n', '"': '"', "'": "'", '`': '`', '\\': '\\'}.get(nx, nx); i += 2; continue
        if c == '$' and lang in ('kt', 'ts') and src.startswith('${', i) and (lang == 'kt' or quote == '`'):
            i = skip_code(src, i + 2, lang, '}'); out += SAMPLE; continue
        if c == '$' and lang == 'kt' and i + 1 < n and (src[i + 1].isalpha() or src[i + 1] == '_'):
            j = i + 1
            while j < n and (src[j].isalnum() or src[j] in '_.'): j += 1
            out += SAMPLE; i = j; continue
        if c == quote: return out, i + 1
        if c == '\n' and quote != '`': return out, i
        out += c; i += 1
    return out, i

def skip_code(src, i, lang, close):
    """يتخطى كود داخل متغير لين قوس الإغلاق (مع النصوص والأقواس اللي داخله)"""
    depth = 1
    n = len(src)
    while i < n:
        c = src[i]
        if c in '"\'`' and (c == '"' or lang == 'ts'):
            _, i = scan_string(src, i + 1, lang, c); continue
        if c in '({[': depth += 1
        elif c in ')}]':
            depth -= 1
            if depth == 0: return i + 1
        i += 1
    return i

def literals(path, lang):
    src = open(path, encoding='utf-8').read()
    i, n, line = 0, len(src), 1
    while i < n:
        c = src[i]
        if src.startswith('//', i):
            j = src.find('\n', i); i = n if j < 0 else j; continue
        if src.startswith('/*', i):
            j = src.find('*/', i + 2); i = n if j < 0 else j + 2; continue
        if c == '"' or (lang == 'ts' and c in "'`"):
            start = i
            if lang != 'ts' and src.startswith('"""', i):
                j = src.find('"""', i + 3); i = n if j < 0 else j + 3; continue
            text, i = scan_string(src, i + 1, lang, c)
            if AR.search(text) and not SKIP.search(text):
                yield src.count('\n', 0, start) + 1, text, text
            continue
        i += 1

def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    d, exact, tpls = load()
    files = [(f, 'swift') for f in glob.glob(os.path.join(ROOT, 'ios/Majlisk/Sources/**/*.swift'), recursive=True)]
    files += [(f, 'kt') for f in glob.glob(os.path.join(ROOT, 'android/app/src/main/java/**/*.kt'), recursive=True)]
    for srv in args:
        files += [(f, 'ts') for f in glob.glob(os.path.join(srv, '**/*.ts'), recursive=True)
                  if '/node_modules/' not in f and not f.endswith('.test.ts') and '/test' not in f]
    missing = {}
    for f, lang in files:
        if f.endswith(IGNORE_FILES): continue
        for line, raw, s in literals(f, lang):
            if s in IGNORE: continue
            parts = [p for p in s.split(SAMPLE)]
            # النص كله، وكل جزء ثابت فيه (لو النص يتركب من أجزاء)
            if leftover(translate(s, exact, tpls)) == 0: continue
            missing.setdefault(s, []).append(f'{os.path.relpath(f, ROOT if lang != "ts" else os.path.dirname(args[0]))}:{line}')
    for s, where in sorted(missing.items()):
        print(f'{json.dumps(s, ensure_ascii=False)}\t{where[0]}{" +%d" % (len(where) - 1) if len(where) > 1 else ""}')
    print(f'\n{len(missing)} نص ناقص', file=sys.stderr)
    sys.exit(1 if missing else 0)

if __name__ == '__main__':
    main()
