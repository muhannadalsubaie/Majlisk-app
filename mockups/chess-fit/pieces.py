"""طقم شطرنج مجلسك: مرسوم من الصفر (مو منقول من أي تطبيق). viewBox 100×100 وكل قطعة داخله."""
BASE='<path class="b" d="M22 82h56c3 0 5 3 5 6v5H17v-5c0-3 2-6 5-6z"/>'
P={
# الجندي: رأس صغير ورقبة نحيفة تتوسع عند القاعدة، وأقصر من الباقي (نسب بس، والرسم لنا)
'P':'<path class="b" d="M44 47h12c1 14 4 22 11 28 4 3 6 5 6 9H27c0-4 2-6 6-9 7-6 10-14 11-28z"/><path class="b" d="M37.500 43h25c1.800 0 3 1.300 3 3s-1.200 3-3 3h-25c-1.800 0-3-1.300-3-3s1.200-3 3-3z"/><circle class="b" cx="50" cy="31.500" r="11.300"/><path class="h" d="M43.500 29a7 7 0 0 1 5-4.500M46.500 55c-1 8-4 14-8 19"/><path class="b" d="M28 83h44c2.500 0 4 2.300 4 5v5H24v-5c0-2.700 1.500-5 4-5z"/>',
'R':'<path class="b" d="M31 40h38l4 43H27z"/><path class="b" d="M22 13h13v8h9v-8h12v8h9v-8h13v20l-7 9H29l-7-9z"/><path class="l" d="M29 42h42M28 72h44"/><path class="h" d="M28 19v12M37 48l-2 19"/>'+BASE,
'N':'<path class="b" d="M25 84c0-17 9-25 19-35-6 1-10 4-14 8-4 5-11 5-14 0-3-4-2-9 1-13l12-16c1-6 4-10 8-13l0-11 10 8c21 1 34 19 34 43 0 11-2 20-4 29z"/><path class="l" d="M58 20c12 7 16 20 16 34 0 8-1 15-2 21M47 47c5-2 9-6 10-11"/><circle class="e" cx="40" cy="29" r="3.2"/><circle class="e" cx="22.500" cy="47.500" r="1.900"/><path class="h" d="M34 29l-11 15M52 54c-9 9-16 15-18 26"/>'+BASE,
'B':'<path class="b" d="M50 15c17 10 24 22 24 33 0 9-5 15-11 19H37c-6-4-11-10-11-19 0-11 7-23 24-33z"/><circle class="b" cx="50" cy="11" r="6"/><path class="b" d="M34 66h32l6 17H28z"/><path class="l" d="M60 27L48 45M33 73h34"/><path class="h" d="M33 50c0-8 4-15 10-21"/>'+BASE,
'Q':'<path class="b" d="M15 34l16 20 2-32 12 28 5-34 5 34 12-28 2 32 16-20-11 42H26z"/><circle class="b" cx="14" cy="31" r="5.500"/><circle class="b" cx="33" cy="19" r="5.500"/><circle class="b" cx="50" cy="12" r="6"/><circle class="b" cx="67" cy="19" r="5.500"/><circle class="b" cx="86" cy="31" r="5.500"/><path class="b" d="M26 70h48l3 13H23z"/><path class="g" d="M50 73l4 3.500-4 3.500-4-3.500zM36 74l3 2.500-3 2.500-3-2.500zM64 74l3 2.500-3 2.500-3-2.500z"/><path class="h" d="M24 48l4 17"/>'+BASE,
'K':'<path class="b" d="M50 38c-6-13-35-13-36 7-1 12 9 18 13 28h46c4-10 14-16 13-28-1-20-30-20-36-7z"/><path class="b" d="M50 24c8 5 10 14 0 36-10-22-8-31 0-36z"/><path class="c" d="M50 5v17M42.500 12h15"/><path class="l" d="M50 60v11"/><path class="b" d="M26 70h48l3 13H23z"/><path class="g" d="M50 73l4 3.500-4 3.500-4-3.500zM36 74l3 2.500-3 2.500-3-2.500zM64 74l3 2.500-3 2.500-3-2.500z"/><path class="h" d="M21 49c-1-7 4-12 12-12"/>'+BASE}
SK={'w':dict(a='#FFFBF1',m='#F3E4C6',z='#CDB288',o='#2A1D12',h='#FFFFFF',l='#7A6040',g='#B8862E'),
    'b':dict(a='#6A6661',m='#37332F',z='#171412',o='#050404',h='#B9B3AA',l='#9A9389',g='#D9B45A')}
def svg(p,x=0,y=0,s=100):
    c=SK[p[0]]; i=p
    st=f'.{i} .b{{fill:url(#g{i});stroke:{c["o"]};stroke-width:2.4;stroke-linejoin:round}}.{i} .l{{fill:none;stroke:{c["l"]};stroke-width:2.1;stroke-linecap:round}}.{i} .h{{fill:none;stroke:{c["h"]};stroke-width:2.4;stroke-linecap:round;opacity:.75}}.{i} .e{{fill:{c["o"] if p[0]=="w" else c["h"]}}}.{i} .g{{fill:{c["g"]}}}.{i} .c{{fill:none;stroke:{c["o"]};stroke-width:8;stroke-linecap:round}}.{i} .d{{fill:none;stroke:{c["m"] if p[0]=="w" else c["a"]};stroke-width:4;stroke-linecap:round}}'
    body=P[p[1]].replace('<path class="c" d="M50 5v17M42.500 12h15"/>','<path class="c" d="M50 7v15M42.500 13h15"/><path class="d" d="M50 7v15M42.500 13h15"/>')
    rim='' if p[0]=='w' else f'<g style="filter:drop-shadow(0 0 1.1px #fff) drop-shadow(0 0 .8px #fff)">'
    return f'<svg class="{i}" x="{x}" y="{y}" width="{s}" height="{s}" viewBox="-3 -1 106 100"><style>{st}</style><defs><linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="20" y1="10" x2="82" y2="92"><stop offset="0" stop-color="{c["a"]}"/><stop offset=".5" stop-color="{c["m"]}"/><stop offset="1" stop-color="{c["z"]}"/></linearGradient></defs>{rim}{body}{"</g>" if rim else ""}</svg>'
POS=['bR .. bB bQ bK .. bN bR','bP bP .. bP .. bP bP bP','.. .. bN .. .. .. .. ..','.. bB bP .. bP .. .. ..','.. .. wB .. wP wQ .. ..','.. .. wN wP .. wN .. ..','wP wP wP wB wK wP wP wP','wR .. .. .. .. .. .. wR']
def board(cw,ch):
    s=f'<svg width="{cw*8}" height="{ch*8}" style="display:block;direction:ltr"><defs><linearGradient id="L" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#F8F7F3"/><stop offset="1" stop-color="#E2E0DA"/></linearGradient><linearGradient id="D" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#4A4A4D"/><stop offset="1" stop-color="#2A2A2C"/></linearGradient></defs>'
    for r in range(8):
        for c in range(8): s+=f'<rect x="{c*cw}" y="{r*ch}" width="{cw}" height="{ch}" fill="url(#{"L" if (r+c)%2==0 else "D"})"/>'
        s+=f'<text x="3" y="{r*ch+13}" font-size="12" font-weight="700" font-family="sans-serif" fill="{"#3A3A3C" if r%2==0 else "#F2F1ED"}">{8-r}</text>'
    z=min(cw,ch)*1.0
    for r in range(8):
        for c,p in enumerate(POS[r].split()):
            if p!='..': s+=svg(p,c*cw+(cw-z)/2,r*ch+(ch-z)/2,z)
    return s+'</svg>'
SHOT='../shots-2.0.15/09-chess.png'   # 1080×2160 => 540×1080
def phone(cap,mode):
    W=540; x0,y0,bw,bh=7,202,526,661
    cover='<div style="position:absolute;left:0;top:189.5px;width:540px;height:13.5px;background:#141D26"></div><div style="position:absolute;left:290px;top:187px;width:26px;height:1.7px;background:#383D42"></div><div style="position:absolute;left:290px;top:188.7px;width:26px;height:1.5px;background:#141D26"></div>'
    if mode=='tall': inner=cover+f'<div style="position:absolute;left:{x0}px;top:{y0}px">{board(bw/8,bh/8)}</div>'
    else:
        t=y0+(bh-bw)/2
        inner=cover+f'<div style="position:absolute;left:0;top:{y0-6}px;width:540px;height:{bh+13}px;background:#121A22"></div><div style="position:absolute;left:{x0}px;top:{t}px;box-shadow:0 0 0 3px #1a1a1c,0 10px 24px #000">{board(bw/8,bw/8)}</div>'
    return f'<div><h2>{cap}</h2><div style="position:relative;width:540px;height:1005px;overflow:hidden;border-radius:26px"><img src="{SHOT}" style="width:540px;display:block">{inner}</div></div>'
open('new-set.html','w').write(f'<!doctype html><meta charset=utf-8><style>body{{margin:0;background:#0c0c0e;display:flex;gap:36px;padding:20px 36px 36px;width:max-content;direction:rtl}}h2{{font:700 25px sans-serif;color:#F1DDA0;text-align:center;margin:8px 0 16px}}</style>{phone("أ: القطع الجديدة على رقعتنا الحالية","tall")}{phone("ب: القطع الجديدة ومربعات متساوية","sq")}')
open('sheet.html','w').write('<!doctype html><body style="margin:0;background:#8a8f96;width:1200px">'+board(10,10).replace('width="80" height="80"','width="0" height="0"')+''.join(f'<svg width="200" height="200">{svg(c+k,10,10,180)}</svg>' for c in 'wb' for k in 'KQRBNP'))
