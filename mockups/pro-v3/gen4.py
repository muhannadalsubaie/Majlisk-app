#!/usr/bin/env python3
"""Places x time of day x occasions + win moment. Mockups only."""
import re, math, random, urllib.parse, gen2, gen3
from gen3 import mix, rgb
OUT = gen2.HERE/"places"; OUT.mkdir(exist_ok=True)
uri = gen2.uri
_n = [0]
def uid(): _n[0]+=1; return f"s{_n[0]}"

SKY = {"dawn":("4A4A86","C77F8C","FFD3A0"),"noon":("2E7DB5","6DB4DA","CFEAF0"),"sunset":("3A1E52","B5483F","F8AE57"),"night":("120E2A","241A45","4A2F5C")}
TINT = {"dawn":("C07A80",.22),"noon":("FFFFFF",.0),"sunset":("4A1830",.42),"night":("0D0A20",.6)}
def scene(place, time, W=354, H=240, sky=None, extra="", stars=True):
    i = uid(); a,b,c = sky or SKY[time]
    if time=="night" and not sky: a,b,c = {"alula":("120E2A","2A1A48","5A3352"),"diriyah":("150D1E","3A1E28","7A4428"),"jeddah":("0B1428","16284A","3B4A6A"),"asir":("0D1620","1A3038","41605E"),"redsea":("04182A","0A3A4E","1F7478")}[place]
    tc,ta = TINT[time]
    L = lambda h,k=1.0: "#"+mix(h,tc,min(1,ta*k))
    lit = {"dawn":"#FFD58A","noon":"#3A2418","sunset":"#FFC458","night":"#FFC458"}[time]
    glow = time in ("night","sunset")
    s = f'<defs><linearGradient id="{i}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#{a}"/><stop offset=".5" stop-color="#{b}"/><stop offset=".8" stop-color="#{c}"/></linearGradient><radialGradient id="{i}r"><stop offset="0" stop-color="#FFF0C4" stop-opacity=".85"/><stop offset="1" stop-color="#FFD9A0" stop-opacity="0"/></radialGradient></defs><rect width="{W}" height="{H}" fill="url(#{i})"/>'
    r = random.Random(7)
    if time=="night":
        if stars: s += "".join(f'<circle cx="{r.uniform(0,W):.0f}" cy="{r.uniform(0,110):.0f}" r="{r.choice((.5,.7,1.1))}" fill="#FFF3DC" opacity="{r.uniform(.35,.9):.2f}"/>' for _ in range(46))
        s += f'<circle cx="52" cy="44" r="44" fill="url(#{i}r)" opacity=".35"/><path d="M52 26a18 18 0 1 0 15 28a15 15 0 1 1-15-28z" fill="#FBE6BE"/>'
    else:
        x,y,rr,col = {"dawn":(66,118,17,"#FFE9B8"),"noon":(50,40,17,"#FFF6D2"),"sunset":(66,112,22,"#FFD070")}[time]
        s += f'<circle cx="{x}" cy="{y}" r="{rr*3.4}" fill="url(#{i}r)"/><circle cx="{x}" cy="{y}" r="{rr}" fill="{col}"/>'
    def win(x,y,w,h,shape="r"):
        g = f'<rect x="{x-2}" y="{y-2}" width="{w+4}" height="{h+4}" rx="3" fill="#FFC458" opacity=".22"/>' if glow else ""
        if shape=="t": return f'<path d="M{x} {y+h}l{w/2}-{h} {w/2} {h}z" fill="{lit}"/>'
        if shape=="a": return g+f'<path d="M{x} {y+h}v-{h-w/2}a{w/2} {w/2} 0 0 1 {w} 0v{h-w/2}z" fill="{lit}"/>'
        return g+f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx=".6" fill="{lit}"/>'
    def palm(x,y,h,k=1):
        t = L("4B3320"); g = L("3F5A2C")
        f = "".join(f'<path d="M{x} {y-h}q{dx*.5*k} {dy*k} {dx*k} {dy2*k}q{-dx*.45*k} {-dy2*.35*k} {-dx*k} {-dy2*k}z" fill="{g}"/>' for dx,dy,dy2 in ((-22,-9,7),(22,-9,7),(-17,-15,-4),(17,-15,-4),(-15,0,17),(15,0,17),(-3,-16,-16)))
        return f'<path d="M{x-1.6} {y}q1.5-{h/2} .4-{h}h2.4q1 {h/2} 1.8 {h}z" fill="{t}"/>{f}'
    if place=="alula":
        s += f'<path d="M0 240V142l22-14 16 6 18-22 30 2 14 20 34-8 20 14 40-18 26 2 16-20 34 4 18 18 30-8 36 20V240z" fill="{L("C98A62",.9)}" opacity=".75"/>'
        s += f'<path d="M0 240V172q30-16 70-8 30-34 50-34l14 12 10 22q60-8 90 2l20-6q50-10 100 4V240z" fill="{L("B5683F")}"/>'
        # صخرة قصر الفريد
        s += f'<path d="M206 186c-8-26-6-62 6-78 12-15 58-17 74-3 15 14 18 52 12 81z" fill="{L("C57A4C")}"/><path d="M212 108c12-15 58-17 74-3 8 8 12 24 13 42-14-26-60-38-87-39z" fill="{L("DE9A68")}" opacity=".6"/>'
        f = L("E3A878"); d = L("9A5733")
        s += f'<path d="M230 186v-58h-2v-5h3v-9h5v4h5v5h4v4h14v-4h4v-5h5v-4h5v9h3v5h-2v58z" fill="{f}"/><path d="M228 128h48M228 133h48M232 146h40" stroke="{d}" stroke-width="1.3"/><path d="M236 186v-38M268 186v-38M247 186v-38M257 186v-38" stroke="{d}" stroke-width="1" opacity=".5"/><path d="M245 152l7-6 7 6z" fill="{d}"/>'
        s += win(247,157,10,29)
        for x,k in ((18,.5),(322,.6)): s += palm(x,186,26,k)
        s += f'<path d="M0 240V186q60-12 130-3t120-1 104 2V240z" fill="{L("8A4A2C")}"/><path d="M0 240V212q90-16 180-4t174-6V240z" fill="{L("6B3520")}"/>'
    if place=="diriyah":
        m1,m2,m3 = L("C08A5C"),L("A86F44"),L("8C5630")
        def tower(x,w,top,base,c,step=7):
            n = max(2,int(w//step)); q=w/n
            cr = "".join(f'l{q/2:.1f}-7 {q/2:.1f} 7' for _ in range(n))
            return f'<path d="M{x-2} {base}L{x} {top}{cr}L{x+w+2} {base}z" fill="{c}"/>'
        s += f'<path d="M0 240V158q80-14 170-6t184-6V240z" fill="{L("A57650",1.1)}" opacity=".6"/>'
        for x,h,k in ((20,48,.8),(146,62,.9),(338,58,.9)): s += palm(x,186,h,k)
        s += tower(168,42,128,190,m2)+tower(296,34,132,190,m2)+tower(206,92,140,190,m1)+tower(232,30,98,190,m3)+tower(44,70,148,190,m1)+tower(60,22,118,190,m3)
        for x,y in ((240,108),(248,108),(240,118),(248,118),(66,128),(73,128)): s += win(x,y,6,6,"t")
        for x in range(214,292,10):
            if not 228<x<262: s += win(x,148,5,5,"t")
        for x in range(50,110,10): s += win(x,156,5,5,"t")
        for x,y in ((178,140),(192,140),(304,144),(316,144)): s += win(x,y,6,7,"t")
        s += win(241,162,12,26,"a")+win(188,168,7,16)+win(308,168,7,16)+win(86,170,8,18)
        s += f'<path d="M0 240V188q120-10 354-2V240z" fill="{L("7A4828")}"/><path d="M0 240V214q150-14 354-2V240z" fill="{L("5A3219")}"/>'
    if place=="jeddah":
        wall = [L("E8DCC4"),L("D9C7A6"),L("F0E6D2"),L("CFBB98")]; wood=[L("7A4A28"),L("2F6B5A"),L("8A5A30"),L("3A7A80")]
        s += f'<path d="M0 240V150h30v-14h26v20h40v-18h34v12h36v-22h30v16h40v-14h34v20h40v-10h44V240z" fill="{L("A89A88",1.1)}" opacity=".55"/>'
        # منارة
        s += f'<path d="M150 190l2-76h-3v-5h4l1-16h8l1 16h4v5h-3l2 76z" fill="{wall[2]}"/><path d="M153 93q5-14 10 0z" fill="{wood[1]}"/><path d="M158 79v5" stroke="{wood[1]}" stroke-width="1.4"/>'+win(155,98,5,8,"a")
        r2 = random.Random(3)
        for k,(x,w,t) in enumerate(((0,44,132),(46,42,112),(92,48,136),(174,46,104),(222,40,126),(264,50,98),(316,40,120))):
            s += f'<rect x="{x}" y="{t}" width="{w}" height="{192-t}" fill="{wall[k%4]}"/><path d="M{x-1} {t}h{w+2}v-3h-{w+2}z" fill="{L("B9A27C")}"/>'
            c = wood[k%4]; nn = 2 if w>40 else 1; bw = 13
            for col in range(nn):
                bx = x+(w-nn*bw-(nn-1)*6)/2+col*(bw+6)
                for y in range(t+8,168,24):
                    s += f'<path d="M{bx-1} {y}h{bw+2}l-1-3h-{bw}z" fill="{c}"/><rect x="{bx}" y="{y}" width="{bw}" height="17" fill="{c}"/>'
                    on = r2.random()<.72
                    f = lit if on else L("3A2414")
                    s += (f'<rect x="{bx-2}" y="{y}" width="{bw+4}" height="17" fill="#FFC458" opacity=".18"/>' if on and glow else "")+f'<rect x="{bx+1.5}" y="{y+2}" width="{bw-3}" height="9" fill="{f}"/><path d="M{bx+4.8} {y+2}v9M{bx+8.2} {y+2}v9M{bx+1.5} {y+6.5}h{bw-3}" stroke="{c}" stroke-width="1"/><path d="M{bx} {y+17}l2 3h{bw-4}l2-3z" fill="{c}"/>'
        s += f'<path d="M0 190h354v50H0z" fill="{L("7A654C")}"/><path d="M0 206h354v34H0z" fill="{L("5C4A36")}"/>'
        if glow: s += '<path d="M0 126q60 22 130 6t110-10 114 4" fill="none" stroke="#FFC458" stroke-opacity=".4" stroke-width=".8"/>'+"".join(f'<circle cx="{x}" cy="{y}" r="1.7" fill="#FFD98A"/>' for x,y in ((20,133),(44,138),(70,140),(98,138),(126,133),(190,125),(220,122),(250,121),(282,121),(312,123),(338,125)))
    if place=="asir":
        for col,o,p in (("7FA39A",.55,"M0 240V122l40-26 34 20 44-40 40 32 36-20 50 34 44-28 66 30V240z"),("56807A",.75,"M0 240V150l50-28 40 22 46-20 50 28 60-26 50 22 58-18V240z"),("3D6350",1,"M0 240V176l60-20 70 16 70-14 80 14 74-16V240z")):
            s += f'<path d="{p}" fill="{L(col,.9)}" opacity="{o}"/>'
        s += "".join(f'<ellipse cx="{x}" cy="{y}" rx="{w}" ry="7" fill="#fff" opacity="{.10 if time=="night" else .28}"/>' for x,y,w in ((80,140,90),(250,128,100),(170,160,120)))
        stone=[L("8C7660"),L("77634F"),L("9A846C")]; qz = L("F4EEE2"); cols=["D8402F","F2B63C","2E8B57","2F62C4"]
        for k,(x,w,t) in enumerate(((186,34,128),(222,40,104),(264,34,120),(300,38,138),(34,36,140),(72,32,122))):
            s += f'<path d="M{x-2} 190L{x+1} {t}l2-5 3 5h{w-12}l3-5 2 5L{x+w+2} 190z" fill="{stone[k%3]}"/>'
            for y in range(t+5,186,13): s += f'<path d="M{x+1} {y}h{w-2}" stroke="{qz}" stroke-width="1.8" stroke-dasharray="3 1.4"/>'
            for y in range(t+9,180,26):
                for cx in (x+7,x+w-14):
                    cc="#"+mix(cols[(k+y)%4],tc,ta*.45)
                    s += f'<rect x="{cx-1.5}" y="{y-1.5}" width="10" height="12" fill="{cc}"/>'+win(cx,y,7,9)
        s += f'<path d="M0 240V186q90-10 180-1t174-3V240z" fill="{L("3A5A38")}"/><path d="M0 240V212q100-14 200-3t154-5V240z" fill="{L("26402A")}"/>'
    if place=="redsea":
        sea = L("1AA0A6",.9); deep = L("0B6A78"); sand=L("F0D9B4")
        s += f'<path d="M0 142q40-16 90-9 30-10 64 9z" fill="{L("8A6A70",1)}" opacity=".7"/><path d="M220 142q50-22 134-12v12z" fill="{L("94727A",1)}" opacity=".6"/>'
        s += f'<rect y="141" width="354" height="99" fill="{sea}"/><path d="M0 168q45-7 90 0t90 0 90 0 90 0V240H0z" fill="{deep}"/><path d="M0 200q45-7 90 0t90 0 90 0 90 0V240H0z" fill="{L("08505E")}"/>'
        gx = 54 if time in("night","noon") else 66
        s += "".join(f'<path d="M{gx-w/2} {146+6*k}h{w}" stroke="#FFEBC0" stroke-width="1.6" stroke-linecap="round" opacity="{.75-.1*k}"/>' for k,w in enumerate((34,24,38,18,26,12)))
        # سنبوك
        s += f'<path d="M206 170q48 14 98-7l-8 19q-42 9-80 1z" fill="{L("6A3A1E")}"/><path d="M207 171q48 13 96-7" fill="none" stroke="{L("E8C27A")}" stroke-width="1.6"/><path d="M250 172V92" stroke="{L("5A3018")}" stroke-width="2.2"/><path d="M222 128L274 86Q300 130 292 160 262 168 236 160 246 140 222 128z" fill="{L("FFF4E2",.7)}"/><path d="M274 86Q282 130 268 163" stroke="{L("D9C4A4")}" fill="none" stroke-width="1"/><path d="M222 128l54-44" stroke="{L("5A3018")}" stroke-width="2"/>'
        if glow: s += '<circle cx="300" cy="160" r="9" fill="#FFC458" opacity=".25"/><circle cx="300" cy="160" r="2.6" fill="#FFD98A"/>'
    s += f'<linearGradient id="{i}t" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#{a}" stop-opacity=".55"/><stop offset=".45" stop-color="#{a}" stop-opacity=".4"/><stop offset="1" stop-color="#{a}" stop-opacity="0"/></linearGradient><rect width="{W}" height="130" fill="url(#{i}t)"/>'
    return f'<svg class="scn" viewBox="0 0 {W} {H}" preserveAspectRatio="xMidYMax slice">{s}{extra}</svg>'

# deep, glow, card, card2, light, mid, dark, ink
P = {
 "alula":("العلا",None),
 "diriyah":("الدرعية",("","1A0F0B","4E2A1C","2B1912","4A2C1E","F8DCA8","D99B52","8A5224","2A1505")),
 "jeddah":("جدة البلد",("","0B1424","1E3558","14233C","22395C","FFE0A0","E9AE4C","8F5F1E","2A1804")),
 "asir":("عسير",("","101615","24403A","18231F","2A3F38","FFE08A","F2B63C","96681A","2A1C02")),
 "redsea":("البحر الأحمر",("","041C26","0C4A58","0A303C","125262","FFE0D0","F39A78","A8523A","3A1408")),
}
FELT = {"diriyah":("74291E","36100C"),"jeddah":("1F5A49","0C2A24"),"asir":("24427E","101C3A"),"redsea":("14848A","06444E")}
TAIL = "V68a10 10 0 01-10 10H12A10 10 0 012 68z"
DOOR0 = "M2 6a4 4 0 014-4h8v8h9v8h32v-8h9V2h8a4 4 0 014 4v62a10 10 0 01-10 10H12A10 10 0 012 68z"
DOOR = {"alula":DOOR0,
 "diriyah":"M2 15"+"l7.4-12 7.4 12"*5+TAIL,
 "jeddah":"M2 26Q2 15 15 14 31 12 39 2 47 12 63 14 76 15 76 26"+TAIL,
 "asir":"M2 3l9 10h56l9-10"+TAIL,
 "redsea":"M2 14"+"a9.25 10 0 0 1 18.5 0"*4+TAIL}
RIM = {
 "diriyah":uri('<svg xmlns="http://www.w3.org/2000/svg" width="17" height="17"><rect width="17" height="17" fill="#B0713F"/><path d="M0 16.500h17" stroke="#7A4622"/><path d="M3.500 12l5-9 5 9z" fill="#5A2E14"/><path d="M5.500 11l3-5.500" stroke="#D89A62" stroke-width=".8"/></svg>'),
 "jeddah":uri('<svg xmlns="http://www.w3.org/2000/svg" width="12" height="12"><rect width="12" height="12" fill="#4A2712"/><path d="M0 0l12 12M12 0L0 12" stroke="#A06A38" stroke-width="2"/><circle cx="6" cy="6" r="2" fill="#C98F52"/><circle cx="0" cy="0" r="1.800" fill="#C98F52"/><circle cx="12" cy="0" r="1.800" fill="#C98F52"/><circle cx="0" cy="12" r="1.800" fill="#C98F52"/><circle cx="12" cy="12" r="1.800" fill="#C98F52"/></svg>'),
 "asir":uri('<svg xmlns="http://www.w3.org/2000/svg" width="48" height="12"><rect width="48" height="12" fill="#F4EEE2"/><path d="M0 12l6-12 6 12z" fill="#D8402F"/><path d="M12 12l6-12 6 12z" fill="#F2B63C"/><path d="M24 12l6-12 6 12z" fill="#2E8B57"/><path d="M36 12l6-12 6 12z" fill="#2F62C4"/><path d="M4 12l2-4 2 4zM16 12l2-4 2 4zM28 12l2-4 2 4zM40 12l2-4 2 4z" fill="#16181A"/></svg>'),
 "redsea":uri('<svg xmlns="http://www.w3.org/2000/svg" width="20" height="20"><g fill="none" stroke="#fff" stroke-opacity=".75"><path d="M0 10a10 10 0 0120 0M4 10a6 6 0 0112 0M-10 20a10 10 0 0120 0M10 20a10 10 0 0120 0M-6 20a6 6 0 0112 0M14 20a6 6 0 0112 0"/></g></svg>')+",linear-gradient(115deg,#E9C9C4,#A9D8D6 22%,#F3DCC8 42%,#B7C6E6 62%,#9AD2CC 80%,#EFC8BE)",
}
MOTIF = { # card back pattern
 "alula":('#7A3B24','#3A1626','<path d="M0 12V9h3V6h3V3h4v3h3v3h3v3z" fill="#F3C98E" opacity=".45"/>',16,14),
 "diriyah":('#8A4A26','#4A220F','<path d="M2 11l5-8 5 8z" fill="#F8DCA8" opacity=".45"/>',14,13),
 "jeddah":('#23604E','#0E2E28','<path d="M0 0l12 12M12 0L0 12" stroke="#FFE0A0" stroke-opacity=".45"/>',12,12),
 "asir":('#1B1D20','#1B1D20','<path d="M0 10l4-9 4 9z" fill="#D8402F"/><path d="M8 10l4-9 4 9z" fill="#F2B63C"/><path d="M16 10l4-9 4 9z" fill="#2E8B57"/><path d="M24 10l4-9 4 9z" fill="#2F62C4"/>',32,12),
 "redsea":('#128088','#063E4A','<path d="M0 10a7 7 0 0114 0M3 10a4 4 0 018 0" fill="none" stroke="#FFE0D0" stroke-opacity=".6"/>',14,10)}
def mot(p):
    a,b,g,w,h = MOTIF[p]; return uri(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}">{g}</svg>')+f",linear-gradient(150deg,{a},{b})"
def extra_css(p):
    c = """
.hero{background:none;min-height:236px;padding:18px 20px 16px;margin-top:12px;display:flex;flex-direction:column}
.hero .scn{position:absolute;inset:0;width:100%;height:100%} .hero>*:not(.scn){position:relative}
.hero h1{color:#FFF1D6;text-shadow:0 2px 10px rgba(0,0,0,.35)} .hero .live{color:#fff;text-shadow:0 1px 4px rgba(0,0,0,.5);margin-top:8px}
.hero .cta{margin-top:auto} .sec{margin:12px 2px 9px} .grid{gap:10px 8px}
.pano{left:0;top:86px;width:400px;height:168px;opacity:.42;-webkit-mask:linear-gradient(transparent,#000 45%,#000 60%,transparent)} .pano svg{width:100%;height:100%}
.sname{position:absolute!important}
"""+f".bk{{background:{mot(p)}}} .bk span{{background:rgba(0,0,0,.35);margin-top:0}}"
    if p in RIM:
        r = RIM[p]; c += f".rim{{background:{r}}}"
        f1,f2 = FELT[p]; g = {"diriyah":MOTIF["diriyah"],"jeddah":MOTIF["jeddah"],"asir":("","",'<path d="M0 20L10 0l10 20z" fill="none" stroke="#fff" stroke-opacity=".8"/>',20,20),"redsea":("","",'<path d="M0 12a16 12 0 0132 0" fill="none" stroke="#fff" stroke-opacity=".8"/>',32,12)}[p]
        pat = uri(f'<svg xmlns="http://www.w3.org/2000/svg" width="{g[3]*2}" height="{g[4]*2}"><g opacity=".13">{g[2]}</g></svg>')
        c += f".felt{{background:{pat},radial-gradient(70% 60% at 50% 45%,#{f1},#{f2})}}"
    return c
TITLE = {"dawn":"صباح المجلس","noon":"المجلس مفتوح","sunset":"مساء المجلس","night":"المجلس عامر الليلة"}
LIVE = '<div class="live"><span><i></i>1,284 متصل</span><span>38 طاولة مفتوحة</span></div>'
def hero(p, t, title=None, **k):
    return f'<div class="hero">{scene(p,t,**k)}<h1>{title or TITLE[t]}</h1>{LIVE}<div class="cta"><div class="btn">العب الحين</div></div></div>'
def theme(p):
    t = P[p][1]
    if not t: return {}
    return gen3.dark(t)
def recolor(html, p):
    mp = theme(p)
    if not mp: return html
    html = re.sub("|".join(mp), lambda m: mp[m[0]], html)
    for a,b in (("20,15,34","140F22"),("232,178,122","E8B27A"),("251,224,176","FBE0B0")):
        html = html.replace("rgba("+a, "rgba(%d,%d,%d"%tuple(rgb(mp[b])))
    return html
def doc(p, body, w=""):
    return f"<!doctype html><html lang='ar'><meta charset='utf-8'><style>{gen2.fonts}</style><style>{recolor(gen2.CSS,p)}{extra_css(p)}{w}</style><body>{body}</body></html>"
def home(p, t="night"):
    h = recolor(gen2.home().replace(DOOR0,DOOR[p]), p)
    return re.sub(r'<div class="hero">.*?</div></div></div>', lambda m: hero(p,t), h, flags=re.S)
def table(p, t="night"):
    h = recolor(gen2.table(), p)
    return h.replace('<div class="app">', f'<div class="app"><div class="pano">{scene(p,t,stars=False)}</div>',1)
def phone(cap, h): return f"<div class='wrap'><div class='cap'>{cap}</div>{h}</div>"
for p,(n,_) in P.items():
    (OUT/f"{p}.html").write_text(doc(p, phone(n,home(p))+phone(f"طاولة {n}",table(p))))

# --- الوقت والمناسبات
BOARD = "body{display:block;padding:24px;direction:rtl} .b{display:grid;gap:16px} .b h3{font:700 22px var(--display);color:#FBE0B0;align-self:center} .b .hd{font:600 17px var(--body);color:#cfc6d6;text-align:center} .b .hero{margin:0;width:354px;height:240px} .oc p{font:600 16px var(--body);color:#cfc6d6;margin:8px 4px 0}"
T4 = {"dawn":"الشروق","noon":"الظهر","sunset":"الغروب","night":"الليل"}
# كل مكان بصفّه، أزراره بألوانه
def btncss(p):
    t = P[p][1]; l,m,d,k = (t[5],t[6],t[7],t[8]) if t else ("FBE0B0","C9824A","7A4422","2A160C")
    return f".k-{p} .btn{{background:linear-gradient(180deg,#{l},#{m});color:#{k};box-shadow:0 4px 0 #{d}}}"
allbtn = "".join(btncss(p) for p in P)
rows = "".join(f'<h3>{P[p][0]}</h3>'+"".join(f'<div class="k-{p}">{hero(p,t)}</div>' for t in T4) for p in P)
(OUT/"times.html").write_text(doc("alula", f'<div class="b" style="grid-template-columns:110px repeat(4,354px)"><span></span>{"".join(f"<div class=hd>{v}</div>" for v in T4.values())}{rows}</div>', BOARD+allbtn))
def lantern(x,y,k=1,c="#F2B63C"):
    return f'<g transform="translate({x} {y}) scale({k})"><path d="M0-{y/k}V-16" stroke="#F3C98E" stroke-width="{1/k}"/><circle r="26" fill="#FFC458" opacity=".18"/><path d="M-5-10q5-9 10 0z" fill="{c}"/><path d="M-8-9h16l3 5-4 17h-14l-4-17z" fill="{c}"/><path d="M-6-4h5v13h-3.500zM1-4h5l-1.500 13H1z" fill="#FFF0B8"/><path d="M-6 13h12v3H-6z" fill="{c}"/></g>'
def fire(x,y,r,c):
    return f'<g stroke="{c}" stroke-linecap="round" stroke-width="1.6">'+"".join(f'<path d="M{x+r*.4*math.cos(a):.1f} {y+r*.4*math.sin(a):.1f}L{x+r*math.cos(a):.1f} {y+r*math.sin(a):.1f}" opacity=".9"/>' for a in [k*math.pi/6 for k in range(12)])+"</g>"+"".join(f'<circle cx="{x+r*1.2*math.cos(a):.1f}" cy="{y+r*1.2*math.sin(a):.1f}" r="1.2" fill="{c}"/>' for a in [k*math.pi/6 for k in range(12)])
SADU = '<g>'+"".join(f'<path d="M{x} 0h12l-6 9z" fill="{"#B3302B" if (x//12)%2 else "#F4EEE2"}"/>' for x in range(0,360,12))+'<rect y="0" width="354" height="2" fill="#1B1B1B"/></g>'
OCC = [("رمضان",hero("jeddah","night","مجلس رمضان",extra=lantern(104,46,.8)+lantern(140,72,.62,"#D8644A")+lantern(22,84,.55,"#3A9A8A")),"jeddah"),
 ("العيد",hero("redsea","night","عيدكم مبارك",extra=fire(112,58,20,"#FFD27A")+fire(150,92,13,"#FF9E80")+fire(26,98,12,"#8FE0D8")),"redsea"),
 ("اليوم الوطني",hero("alula","night","دام عزك يا وطن",sky=("04210F","0B5A30","2F9A58"),extra=fire(112,62,19,"#D8FFE4")+fire(146,96,12,"#8FF0B0")+fire(28,96,11,"#FFFFFF")),"alula"),
 ("يوم التأسيس",hero("diriyah","sunset","يوم بدينا",extra=SADU),"diriyah")]
(OUT/"occasions.html").write_text(doc("alula", '<div class="b oc" style="grid-template-columns:354px 354px">'+"".join(f'<div class="k-{k}">{h}<p>{n}</p></div>' for n,h,k in OCC)+'</div>', BOARD+allbtn))

# --- لحظة الفوز (زمن متحرك: ثانيتين ونص)
def star(r1,r2,n=16):
    return " ".join(f"{100+(r1 if k%2==0 else r2)*math.sin(k*math.pi/n):.1f},{100-(r1 if k%2==0 else r2)*math.cos(k*math.pi/n):.1f}" for k in range(2*n))
SEAL = f'''<svg viewBox="0 0 200 200"><defs><linearGradient id="sg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFF0C8"/><stop offset=".45" stop-color="#E0A65C"/><stop offset=".6" stop-color="#FBE0B0"/><stop offset="1" stop-color="#A8652C"/></linearGradient><radialGradient id="si"><stop offset="0" stop-color="#5A2E3C"/><stop offset="1" stop-color="#2A1631"/></radialGradient></defs>
<polygon points="{star(98,88)}" fill="url(#sg)"/><circle cx="100" cy="100" r="82" fill="none" stroke="#7A4422" stroke-width="1.5"/><circle cx="100" cy="100" r="74" fill="url(#si)" stroke="#FBE0B0" stroke-width="2"/><path d="M78 62l-3-20 13 9 12-16 12 16 13-9-3 20z" fill="url(#sg)"/></svg>'''
WIN = """
.dim{inset:0;width:400px;height:852px;background:rgba(6,4,14,.66);animation:fd 2.5s linear both}
.tb{z-index:3} .st{z-index:4} .tb .shine{position:absolute;inset:0;border-radius:42px;padding:12px;background:conic-gradient(from var(--a),transparent 0 62%,#FFF6DC 78%,#FBE0B0 84%,transparent 92%);-webkit-mask:linear-gradient(#000 0 0) content-box,linear-gradient(#000 0 0);-webkit-mask-composite:xor;animation:sp 2.5s linear both,fd 2.5s linear both}
.tb .gl2{position:absolute;inset:-2px;border-radius:44px;box-shadow:0 0 46px 8px rgba(251,206,140,.6);animation:fd 2.5s linear both}
@property --a{syntax:'<angle>';inherits:false;initial-value:0deg}
@keyframes sp{0%{--a:0deg}60%,100%{--a:520deg}}
@keyframes fd{0%{opacity:0}12%{opacity:1}86%{opacity:1}100%{opacity:0}}
.seal{left:100px;top:248px;width:200px;height:200px;z-index:5;animation:sl 2.5s both}
.seal b{position:absolute;left:0;right:0;top:73px;text-align:center;font:700 31px/36px var(--display);color:#FFF1D6} .seal u{position:absolute;left:0;right:0;top:110px;text-align:center;text-decoration:none;font:600 14px var(--body);color:#FBE0B0} .seal s{position:absolute;left:0;right:0;top:130px;text-align:center;text-decoration:none;font:700 15px var(--display);color:#E8B27A}
@keyframes sl{0%,20%{opacity:0;transform:translateY(-190px) scale(1.5) rotate(-14deg);animation-timing-function:cubic-bezier(.5,0,.9,.5)}36%{opacity:1;transform:scale(.94)}42%{transform:scale(1.04)}48%,86%{opacity:1;transform:none}100%{opacity:0;transform:scale(1.04)}}
.ringw{left:200px;top:348px;width:0;height:0;z-index:4} .ringw i{position:absolute;left:-100px;top:-100px;width:200px;height:200px;border-radius:50%;border:3px solid #FBE0B0;animation:rw 2.5s both}
@keyframes rw{0%,35%{opacity:0;transform:scale(.8)}38%{opacity:.9}62%,100%{opacity:0;transform:scale(1.9)}}
"""
def winphone(p="alula"):
    h = table(p).replace('<div class="felt"></div></div>','<div class="felt"></div><div class="gl2"></div><div class="shine"></div></div>',1)
    h = re.sub(r'<div class="gl">.*?</div><div class="pc".*?</div>','',h,count=1,flags=re.S).replace(">86<",">152<")
    h = re.sub(r'<div class="pc".*?</div>','',h,flags=re.S)
    h = re.sub(r'<div class="tn">.*?</div></div>\n    </div></div>','</div></div>',h,flags=re.S)
    h = re.sub(r'<div class="bk".*?</div>','',h,flags=re.S)
    add = f'<div class="dim" style="z-index:2"></div><div class="ringw"><i></i></div><div class="seal">{SEAL}<b>أبو فهد</b><u>وماجد</u><s>152</s></div>'
    k = h.rindex("</div></div>"); return h[:k]+add+h[k:]
(OUT/"win.html").write_text(doc("alula", phone("لحظة الفوز", winphone()), WIN))
print("ok")
