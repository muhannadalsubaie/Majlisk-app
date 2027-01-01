# نموذج قائمة الطاولات مع فرز حسب اللعبة: أ شريط فوق القائمة، ب صفحة ألعاب ثم طاولاتها
import os,sys
M=os.path.abspath(os.path.join(os.path.dirname(__file__),'../..')); R='file://'+M+'/android/app/src/main/'
FONT=sys.argv[1]; OUT=sys.argv[2]
IMG={'baloot':'baloot_table','domino':'domino_table','jackaroo':'jackaroo_table','ludo':'ludo_table'}
FAN={'tarneeb':['SA','HK','D7'],'trix':['HK','SQ','DJ'],'konkan':['C5','C6','JK'],'shayeb':['DQ','CQ','HK'],'lono':['H7','DA','S4'],'n99':['C9','SK','H10'],'scopa':['D7','CA','HK']}
EMO={'farkle':'⚅⚀','pool':'🎱'}
G=[('baloot','بلوت',12),('jackaroo','جاكارو',7),('tarneeb','طرنيب',5),('ludo','لودو',4),('domino','دومينو',3),('trix','تريكس',2),('chess','شطرنج',2),('pool','بلياردو',1),('konkan','كنكان',0),('shayeb','شايب',0),('lono','لونو',0),('n99','99',0),('farkle','فاركل',0),('scopa','سكوبا',0)]
TOTAL=sum(g[2] for g in G)
def icon(k,w):
    if k in IMG: return f'<img src="{R}res/drawable-nodpi/{IMG[k]}.png" style="width:{w}px;height:{w*.68}px;object-fit:contain">'
    if k=='chess': return f'<img src="{R}res/drawable-nodpi/chess_wn.png" style="height:{w*.68}px">'
    if k in FAN:
        c=w*.36
        return f'<div style="position:relative;width:{w}px;height:{w*.68}px">'+''.join(f'<img src="{R}assets/cards/{x}.webp" style="position:absolute;width:{c}px;height:{c*1.42}px;background:#fff;border-radius:3px;box-shadow:0 1px 3px #0008;left:{w/2-c/2+(i-1)*c*.62}px;top:{w*.1-(2 if i==1 else 0)}px;transform:rotate({(i-1)*13}deg)">' for i,x in enumerate(FAN[k]))+'</div>'
    return f'<div style="font-size:{w*.46}px;line-height:{w*.68}px;height:{w*.68}px;color:#f3ead2">{EMO[k]}</div>'
def seats(n,f): return '<div class=seats>'+''.join(f'<i class="{"on" if i<f else ""}"></i>' for i in range(n))+'</div>'
def row(k,name,game,st,act,n=0,f=0,extra=''):
    c='w' if st=='في الانتظار' else 'p'
    return f'<div class=row><div class=th>{icon(k,54)}</div><div class=mid><b>{name}</b><div class=l2><span>{game}</span><em class={c}>{st}</em>{extra}</div>{seats(n,f) if n else ""}</div><div class="btn {"g" if act=="انضمام" else ""}">{act}</div></div>'
def num(n): return f'<span class=n>{n}</span>'
BAL=[row('baloot','طاولة أبو فهد','بلوت','في الانتظار','انضمام',4,3),row('baloot','طاولة سالم','بلوت','في الانتظار','انضمام',4,2),row('baloot','🔒 طاولة ريم','بلوت · خاصة','في الانتظار','طلب'),row('baloot','طاولة نواف','بلوت','قيد اللعب','دخول',extra='<span>👤 6</span>'),row('baloot','طاولة خالد','بلوت','قيد اللعب','دخول',extra='<span>👤 4</span>'),row('baloot','طاولة ماجد','بلوت','قيد اللعب','دخول',extra='<span>👤 5</span>')]
ico=['🏠 الرئيسية','👥 الأصدقاء','🎴 الطاولات','☰ المزيد']
nav='<div class=nav>'+''.join(f'<div class="{"on" if "الطاولات" in x else ""}"><u>{x.split()[0]}</u>{x.split()[1]}</div>' for x in ico)+'</div>'
def phone(body): return f'<div class=phone><div class=sb><span>9:41</span><span>▮▮▮ 100%</span></div>{body}{nav}</div>'
def chip(k,name,n,on=False):
    ic=f'<div style="font-size:24px;height:36px;line-height:36px">🎮</div>' if k=='all' else icon(k,52)
    return f'<div class="chip {"on" if on else ""} {"z" if n==0 else ""}">{ic}<b>{name}</b>{num(n)}</div>'
A=phone('<h1>الطاولات النشطة</h1><div class=strip>'+chip('all','الكل',TOTAL)+''.join(chip(k,a,n,k=='baloot') for k,a,n in G[:8])+'</div><div class=hd><b>بلوت</b><span>12 طاولة مفتوحة</span></div>'+''.join(BAL))
def tile(k,a,n): return f'<div class="tile {"z" if n==0 else ""}">{icon(k,64)}<div class=tb><b>{a}</b><span>{("لا توجد طاولات" if n==0 else "طاولة واحدة" if n==1 else "طاولتان" if n==2 else f"{n} طاولات" if n<11 else f"{n} طاولة")}</span></div></div>'
B1=phone(f'<h1>الطاولات النشطة</h1><div class=all><b>كل الطاولات</b>{num(TOTAL)}</div><div class=grid>'+''.join(tile(*g) for g in G)+'</div>')
B2=phone('<div class=back><span>›</span><h1>طاولات البلوت</h1></div><div class=hd><b>12 طاولة مفتوحة</b><span></span></div>'+''.join(BAL))
css='''@font-face{font-family:N;src:url(FONT);font-weight:100 900}@font-face{font-family:L;src:url(LAT);font-weight:100 900}*{box-sizing:border-box}
body{margin:0;background:#05080b;font-family:N,L,"DejaVu Sans","Noto Color Emoji",sans-serif;color:#f5efdf;direction:rtl;display:inline-flex;gap:26px;padding:22px}
.w{width:390px}.w>p{margin:0 0 10px;text-align:center;font-weight:800;color:#f1dda0;font-size:17px}
.phone{width:390px;height:844px;border-radius:34px;overflow:hidden;position:relative;padding:0 14px;background:linear-gradient(#1b2530,#0b0f14 75%);border:1px solid #26323f}
.sb{display:flex;justify-content:space-between;padding:14px 14px 4px;font-size:13px;font-weight:700;direction:ltr}
h1{font-size:23px;margin:10px 2px 12px;color:#d9b45a;font-weight:800}
.strip{display:flex;gap:8px;margin:0 -14px 12px;padding:8px 14px 2px;overflow:hidden}
.chip{flex:none;width:74px;height:92px;border-radius:16px;background:linear-gradient(#2b3a4a,#18212b);border:1px solid #d9b45a30;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:3px;position:relative}
.chip b{font-size:13px;font-weight:700}.chip.on{border:2px solid #d9b45a;background:linear-gradient(#3a3a2c,#2a2a20)}.chip.on b{color:#f1dda0}
.n{background:#d9b45a;color:#2a1e05;font-weight:800;font-size:12px;min-width:24px;height:20px;line-height:20px;border-radius:10px;text-align:center;padding:0 6px}
.chip .n{position:absolute;top:-7px;left:-3px}
.hd{display:flex;justify-content:space-between;align-items:center;margin:2px 4px 10px;font-size:16px}.hd span{color:#b9c4bd;font-size:13px}
.row{display:flex;align-items:center;gap:11px;background:#17202a;border:1px solid #d9b45a2e;border-radius:18px;padding:10px;margin-bottom:9px;height:88px}
.th{width:64px;height:64px;border-radius:15px;background:linear-gradient(#f1dda0,#d9b45a,#8a6a22);display:grid;place-items:center;flex:none}
.mid{flex:1;min-width:0}.mid b{display:block;line-height:22px;font-size:15px;font-weight:800}.l2{display:flex;gap:7px;align-items:center;font-size:12px;color:#b9c4bd;line-height:20px;margin-top:1px;white-space:nowrap}
em{font-style:normal;font-weight:700;font-size:11px;padding:1px 8px;border-radius:10px}.w em.w,em.w{width:auto;color:#86e39a;background:#86e39a29}em.p{color:#f2b65a;background:#f2b65a29}
.seats{display:flex;gap:4px;margin-top:5px}.seats i{width:14px;height:14px;border-radius:50%;background:#0b0f14;box-shadow:inset 0 1px 3px #000}.seats i.on{background:radial-gradient(#b9f5c6,#45b862)}
.btn{flex:none;border-radius:14px;padding:8px 13px;font-size:14px;font-weight:800;border:1px solid #d9b45a80;color:#f1dda0}.btn.g{background:linear-gradient(#f1dda0,#d9b45a);color:#2a1e05}
.nav{position:absolute;bottom:0;left:0;right:0;height:78px;background:#1a232d;border-radius:22px 22px 0 0;display:flex;justify-content:space-around;padding-top:10px;font-size:12px;color:#b9c4bd;text-align:center}.nav u{display:block;text-decoration:none;font-size:20px;line-height:28px}.nav .on{color:#f1dda0;font-weight:800}
.all{display:flex;justify-content:space-between;align-items:center;height:50px;border-radius:16px;padding:0 16px;margin-bottom:10px;background:#17202a;border:1px solid #d9b45a66;font-size:17px}.all .n{font-size:14px;height:24px;line-height:24px}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:8px}.tile{height:77px;border-radius:16px;background:linear-gradient(120deg,#2b3a4a,#18212b);border:1px solid #d9b45a30;display:flex;align-items:center;gap:8px;padding:0 8px}.tb b{display:block;font-size:16px;font-weight:800;line-height:24px}.tb span{font-size:12px;color:#f1dda0;white-space:nowrap}
.z{opacity:.5}.z .n{background:#4a5663;color:#dfe5ea}.z .tb span{color:#b9c4bd}
.back{display:flex;align-items:center;gap:10px}.back span{width:40px;height:40px;border-radius:50%;border:1px solid #d9b45a66;text-align:center;font-size:26px;line-height:34px;color:#d9b45a}'''.replace('FONT',FONT).replace('LAT',FONT.replace('-arabic-wght','-latin-wght'))
def page(n,cols): open(f'{OUT}/{n}.html','w').write(f'<!doctype html><meta charset=utf-8><style>{css}</style><body>'+''.join(f'<div class=w><p>{t}</p>{p}</div>' for t,p in cols))
page('a',[('التصميم أ: شريط الألعاب فوق القائمة',A)])
page('b',[('التصميم ب: صفحة الألعاب',B1),('بعد الضغط على بلوت',B2)])
