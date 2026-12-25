"""يحلل مربعات قارئ الشاشة في الأندرويد"""
import re,sys,html,glob,os
# مربعات قارئ الشاشة من ملف الأندرويد: الترتيب، والتراكب، واللي برا
for f in sys.argv[1:]:
    s=open(f,encoding='utf-8',errors='replace').read()
    els=[]
    for m in re.finditer(r'<node [^>]*>',s):
        n=m.group(0); g=lambda k:html.unescape((re.search(r'\b'+k+r'="([^"]*)"',n) or [0,''])[1])
        t=g('content-desc') or g('text'); b=list(map(int,re.findall(r'-?\d+',g('bounds'))))
        if t and g('package').startswith('com.majlisk'): els.append((t,b,g('clickable')))
    W=max((b[2] for _,b,_ in els),default=0); H=max((b[3] for _,b,_ in els),default=0)
    print('==',os.path.basename(f),len(els),W,H)
    hand=[e for e in els if e[2]=='true' and e[1][1]>H*.5]
    print('  ',' | '.join(f'{t[:16]} {b[0]},{b[1]} {b[2]-b[0]}x{b[3]-b[1]}' for t,b,_ in hand))
    for i in range(len(els)):
        for j in range(i+1,len(els)):
            a,b=els[i][1],els[j][1]; w=min(a[2],b[2])-max(a[0],b[0]); h=min(a[3],b[3])-max(a[1],b[1])
            if w>6 and h>6: print(f'   OVER {w}x{h}: {els[i][0][:30]} {a} / {els[j][0][:30]} {b}')
