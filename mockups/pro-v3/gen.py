#!/usr/bin/env python3
"""Generates three design-direction mockups (home + baloot table) for the new subscriber look."""
import pathlib, urllib.parse

HERE = pathlib.Path(__file__).parent

def svg(s):
    return "url(\"data:image/svg+xml," + urllib.parse.quote(s) + "\")"

# نقشة الخاتم (نجمة ثمانية) مطعّمة بالصدف
KHATAM = svg('<svg xmlns="http://www.w3.org/2000/svg" width="44" height="44" viewBox="0 0 44 44">'
             '<g fill="none" stroke="#E9DFC9" stroke-opacity=".16" stroke-width="1.2">'
             '<rect x="12" y="12" width="20" height="20"/><rect x="12" y="12" width="20" height="20" transform="rotate(45 22 22)"/>'
             '<path d="M0 0L12 12M44 0L32 12M0 44L12 32M44 44L32 32"/></g></svg>')
KHATAM_RIM = svg('<svg xmlns="http://www.w3.org/2000/svg" width="26" height="26" viewBox="0 0 26 26">'
                 '<g fill="#EFE7D6" fill-opacity=".85"><path d="M13 3l2.6 7.4L23 13l-7.4 2.6L13 23l-2.6-7.4L3 13l7.4-2.6z"/></g></svg>')
# طبقات صخور العلا
ROCKS = svg('<svg xmlns="http://www.w3.org/2000/svg" width="390" height="120" viewBox="0 0 390 120" preserveAspectRatio="none">'
            '<path d="M0 120V70l30-18 22 10 30-34 26 20 18-8 40 30 24-26 30 12 22-30 36 28 20-6 30 22 34-24 28 18v46z" fill="#7A3E2A" fill-opacity=".55"/>'
            '<path d="M0 120V92l40-12 30 10 44-20 30 16 40-8 36 14 30-18 40 16 34-10 66 18v24z" fill="#3B1F24"/></svg>')
STARS = svg('<svg xmlns="http://www.w3.org/2000/svg" width="120" height="120"><g fill="#F3E6D0">'
            '<circle cx="12" cy="20" r=".9" opacity=".7"/><circle cx="70" cy="8" r=".6" opacity=".5"/><circle cx="100" cy="46" r="1" opacity=".6"/>'
            '<circle cx="40" cy="70" r=".5" opacity=".5"/><circle cx="88" cy="96" r=".7" opacity=".4"/><circle cx="18" cy="104" r=".6" opacity=".5"/></g></svg>')
# شريط القط العسيري
QATT = svg('<svg xmlns="http://www.w3.org/2000/svg" width="48" height="24" viewBox="0 0 48 24">'
           '<path d="M0 24L12 0L24 24z" fill="#E2483D"/><path d="M24 24L36 0L48 24z" fill="#F2B632"/>'
           '<path d="M12 0L24 24L36 0z" fill="#1E8A5B"/><path d="M36 0L48 24V0z" fill="#2C5BD9"/><path d="M0 0V24L12 0z" fill="#2C5BD9"/></svg>')

THEMES = {
  "a-oud": dict(
    title="خشب العود والصدف",
    css=f"""
    :root{{--bg:#1E130D;--bg2:#2B1C13;--panel:#34231A;--line:#4A3426;--ink:#F3EBDD;--dim:#B9A68C;
      --brass:#C9A45C;--brass2:#E6CB8D;--felt:#0E4743;--felt2:#0A302E;--accent:#C9A45C;--on-accent:#24170F;
      --display:'Aref Ruqaa',serif;--body:'IBM Plex Sans Arabic',sans-serif;}}
    .phone{{background:radial-gradient(120% 60% at 80% 0%,#3A2618 0%,var(--bg) 60%),var(--bg);}}
    .phone::before{{content:"";position:absolute;inset:0;background:{KHATAM};opacity:.9;pointer-events:none}}
    .hero{{background:linear-gradient(160deg,#3B281C,#22160F);border:1px solid #5A402C;}}
    .hero::after{{content:"";position:absolute;inset:6px;border:1px solid rgba(233,223,201,.14);border-radius:18px;pointer-events:none}}
    .rim{{background:{KHATAM_RIM} center/26px repeat,linear-gradient(160deg,#4A2E1C,#2A190F);}}
    .tile{{background:linear-gradient(170deg,#3A281D,#2A1B13);border:1px solid #4E3727}}
    .tile.big{{background:linear-gradient(160deg,#124C47,#0B2F2C);border-color:#2E6A63}}
    """),
  "b-ula": dict(
    title="ليل العلا",
    css=f"""
    :root{{--bg:#140F22;--bg2:#1E1631;--panel:#251B3A;--line:#3A2C52;--ink:#F6ECE0;--dim:#B8A9C4;
      --brass:#E0A45E;--brass2:#F3C98E;--felt:#3E2A5C;--felt2:#221838;--accent:#E0A45E;--on-accent:#2A160C;
      --display:'Reem Kufi',sans-serif;--body:'IBM Plex Sans Arabic',sans-serif;}}
    .phone{{background:{STARS},linear-gradient(180deg,#1B1230 0%,#2A1631 55%,#140F22 100%);}}
    .hero{{background:{ROCKS} bottom/100% 60% no-repeat,linear-gradient(180deg,#34204A,#4A2634);border:1px solid #5A3A5E}}
    .rim{{background:repeating-linear-gradient(8deg,#8A4A32 0 6px,#7A3F2B 6px 11px,#93553A 11px 15px);}}
    .tile{{background:linear-gradient(170deg,#2B2043,#201833);border:1px solid #3C2E57}}
    .tile.big{{background:{ROCKS} bottom/100% 55% no-repeat,linear-gradient(170deg,#4A2A3A,#2A1A30);border-color:#6A4050}}
    """),
  "c-qatt": dict(
    title="القط العسيري",
    css=f"""
    :root{{--bg:#15171C;--bg2:#1D2027;--panel:#22262F;--line:#323844;--ink:#F7F5F0;--dim:#A6ADBA;
      --brass:#F2B632;--brass2:#FFD772;--felt:#17503A;--felt2:#0E3325;--accent:#F2B632;--on-accent:#1A1406;
      --display:'Noto Kufi Arabic',sans-serif;--body:'IBM Plex Sans Arabic',sans-serif;}}
    .phone{{background:var(--bg)}}
    .topband{{display:block!important}}
    .hero{{background:linear-gradient(160deg,#242933,#1A1D24);border:1px solid #343B48}}
    .hero::before{{content:"";position:absolute;top:0;left:0;right:0;height:12px;background:{QATT} 0 0/24px 12px repeat-x;border-radius:20px 20px 0 0}}
    .rim{{background:{QATT} 0 0/28px 14px repeat,#222}}
    .tile{{background:#20242C;border:1px solid #323844}}
    .tile .ic{{box-shadow:inset 0 -4px 0 var(--k)}}
    .tile.big{{background:linear-gradient(160deg,#1D5A40,#103826);border-color:#2C7A55}}
    .qbar{{background:{QATT} 0 0/24px 12px repeat-x}}
    """),
}

BASE = """
*{box-sizing:border-box;margin:0;padding:0}
body{background:#0c0c0e;display:flex;gap:40px;padding:40px;font-family:var(--body);color:var(--ink)}
.cap{position:absolute;top:-30px;right:0;color:#999;font:600 14px 'IBM Plex Sans Arabic'}
.wrap{position:relative}
.phone{position:relative;width:390px;height:844px;border-radius:44px;overflow:hidden;direction:rtl;box-shadow:0 0 0 10px #000,0 0 0 11px #333}
.status{position:relative;height:50px;display:flex;justify-content:space-between;align-items:center;padding:0 28px;font:600 15px var(--body)}
.island{position:absolute;top:11px;left:50%;transform:translateX(-50%);width:120px;height:34px;background:#000;border-radius:20px}
.topband{display:none;height:6px}
.pad{position:relative;padding:6px 18px}
/* الترويسة */
.head{display:flex;align-items:center;gap:12px}
.av{position:relative;width:54px;height:54px;border-radius:50%;display:grid;place-items:center;background:var(--panel);font:700 20px var(--display);color:var(--brass2)}
.av svg{position:absolute;inset:-5px}
.lv{white-space:nowrap;position:absolute;bottom:-6px;left:50%;transform:translateX(-50%);background:var(--accent);color:var(--on-accent);font:700 10px var(--body);padding:1px 7px;border-radius:9px}
.who b{display:block;font:700 18px var(--body)} .who small{color:var(--dim);font-size:12px}
.coins{margin-inline-start:auto;display:flex;gap:8px}
.chip{display:flex;align-items:center;gap:6px;height:36px;padding:0 12px;border-radius:18px;background:var(--panel);border:1px solid var(--line);font:600 14px var(--body)}
.dot{width:10px;height:10px;border-radius:50%;background:var(--brass)}
/* البطاقة الرئيسية */
.hero{position:relative;margin-top:16px;border-radius:24px;padding:20px 20px 18px;overflow:hidden;min-height:196px}
.hero h1{font:700 30px/1.15 var(--display);color:var(--brass2)}
.hero p{margin-top:6px;color:var(--dim);font-size:14px}
.live{display:flex;gap:16px;margin-top:14px;font-size:13px;color:var(--ink)}
.live span{display:flex;align-items:center;gap:6px}
.live i{width:8px;height:8px;border-radius:50%;background:#4CD08A;box-shadow:0 0 0 4px rgba(76,208,138,.18)}
.cta{margin-top:16px;display:flex;gap:10px}
.btn{flex:1;height:50px;border-radius:16px;display:grid;place-items:center;font:700 17px var(--body);background:var(--accent);color:var(--on-accent);box-shadow:0 4px 0 rgba(0,0,0,.35)}
.btn.ghost{flex:.7;background:rgba(255,255,255,.06);color:var(--ink);border:1px solid var(--line);box-shadow:none}
/* الأبطال */
.champ{white-space:nowrap;margin-top:12px;display:flex;align-items:center;gap:10px;height:46px;padding:0 14px;border-radius:14px;background:var(--bg2);border:1px solid var(--line);font-size:14px}
.champ b{color:var(--brass2)}
/* الألعاب */
.sec{display:flex;justify-content:space-between;align-items:baseline;margin:18px 2px 10px}
.sec h2{font:700 19px var(--display)} .sec a{color:var(--dim);font-size:13px}
.grid{display:grid;grid-template-columns:1fr 1fr 1fr;gap:10px}
.tile{position:relative;border-radius:18px;height:104px;padding:12px;display:flex;flex-direction:column;justify-content:space-between;overflow:hidden}
.tile.big{grid-column:span 2}
.tile b{font:700 15px var(--body)} .tile small{color:var(--dim);font-size:11px}
.ic{width:40px;height:40px;border-radius:12px;display:grid;place-items:center;background:rgba(255,255,255,.07);font-size:20px}
.tile.big .ic{width:48px;height:48px}
.tile.big b{display:block;font:700 24px/1.3 var(--display);color:var(--brass2)}
.n{position:absolute;top:12px;left:12px;font-size:11px;color:var(--dim);display:flex;align-items:center;gap:4px}
.n i{width:6px;height:6px;border-radius:50%;background:#4CD08A}
.tabs{position:absolute;bottom:0;left:0;right:0;height:84px;padding:10px 14px 0;display:flex;justify-content:space-around;background:linear-gradient(0deg,var(--bg) 60%,transparent);}
.tabs div{display:flex;flex-direction:column;align-items:center;gap:4px;font-size:11px;color:var(--dim)}
.tabs div.on{color:var(--brass2)}
.tabs span{font-size:20px;filter:grayscale(.2)}
/* الطاولة */
.tbar{display:flex;align-items:center;gap:10px;padding:4px 16px}
.rb{width:42px;height:42px;border-radius:50%;display:grid;place-items:center;background:var(--panel);border:1px solid var(--line);font-size:17px}
.rb.mic{background:#C2372F;border-color:#E0574F}
.score{margin:0 auto;display:flex;align-items:stretch;border-radius:16px;overflow:hidden;border:1px solid var(--brass);box-shadow:0 5px 0 rgba(0,0,0,.4),inset 0 1px 0 rgba(255,255,255,.15);background:linear-gradient(180deg,var(--panel),var(--bg2))}
.score div{padding:5px 16px;text-align:center} .score div+div{border-inline-start:1px solid var(--line)}
.score small{display:block;font-size:10px;color:var(--dim)} .score b{font:700 22px var(--body);color:var(--brass2)}
.meta{text-align:center;color:var(--dim);font-size:12px;margin-top:8px}
.table{position:relative;margin:14px auto 0;width:354px;height:430px}
.rim{position:absolute;inset:0;border-radius:150px;box-shadow:0 18px 40px rgba(0,0,0,.55),inset 0 2px 0 rgba(255,255,255,.18)}
.felt{position:absolute;inset:16px;border-radius:134px;background:radial-gradient(70% 60% at 50% 45%,var(--felt) 0%,var(--felt2) 100%);box-shadow:inset 0 10px 30px rgba(0,0,0,.5)}
.felt::after{content:"";position:absolute;inset:14px;border-radius:120px;border:1.5px dashed rgba(255,255,255,.12)}
.logo{position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);font:700 44px var(--display);color:rgba(255,255,255,.07)}
.seat{position:absolute;display:flex;flex-direction:column;align-items:center;gap:4px;z-index:2}
.seat .av{width:52px;height:52px;font-size:18px;border:2px solid var(--line)}
.seat.turn .av{border-color:var(--brass2);box-shadow:0 0 0 5px rgba(230,200,120,.18)}
.plate{background:rgba(0,0,0,.55);backdrop-filter:blur(4px);border:1px solid var(--line);border-radius:10px;padding:2px 9px;font-size:12px;font-weight:600;white-space:nowrap}
.plate em{font-style:normal;color:var(--brass2);font-size:10px;margin-inline-start:4px}
.s-top{top:-10px;left:50%;transform:translateX(-50%)} .s-l{left:-6px;top:44%} .s-r{right:-6px;top:44%}
.played{position:absolute;left:50%;top:48%;transform:translate(-50%,-50%);width:150px;height:150px}
.card{position:absolute;width:62px;height:88px;border-radius:8px;background:#FBFAF6;box-shadow:0 4px 10px rgba(0,0,0,.35);color:#1B1B1B;font:700 16px 'IBM Plex Sans Arabic';padding:4px 6px;line-height:1}
.card.r{color:#C3262B} .card .s{font-size:30px;position:absolute;left:50%;top:54%;transform:translate(-50%,-50%)}
.hand{position:absolute;bottom:92px;left:0;right:0;height:130px}
.hand .card{width:70px;height:100px;bottom:0;transform-origin:50% 140%}
.bar{position:absolute;bottom:0;left:0;right:0;height:86px;padding:12px 14px 0;display:flex;gap:8px;background:linear-gradient(0deg,var(--bg) 70%,transparent)}
.bar .btn{height:48px;font-size:16px}
.bar .btn.ghost{flex:1}
.qbar{height:6px}
"""

def ring(p):
    c = 2 * 3.1416 * 30
    return (f'<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="none" stroke="rgba(255,255,255,.1)" stroke-width="3"/>'
            f'<circle cx="32" cy="32" r="30" fill="none" stroke="var(--brass)" stroke-width="3" stroke-linecap="round" '
            f'stroke-dasharray="{c*p:.0f} {c:.0f}" transform="rotate(-90 32 32)"/></svg>')

def card(rank, suit, x, y, rot=0, cls=""):
    red = suit in "♥♦"
    return (f'<div class="card {"r" if red else ""} {cls}" style="left:{x}px;top:{y}px;transform:rotate({rot}deg)">'
            f'{rank}<br>{suit}<span class="s">{suit}</span></div>')

STATUS = '<div class="status"><span>9:41</span><div class="island"></div><span>●●● 100</span></div>'

def home():
    games = [("دومينو", "🁫", "#F2B632", 212), ("جاكارو", "🟢", "#1E8A5B", 388), ("لودو", "🎲", "#2C5BD9", 164),
             ("تريكس", "♣", "#E2483D", 96), ("طرنيب", "♠", "#F2B632", 71), ("بلياردو", "🎱", "#1E8A5B", 140),
             ("شطرنج", "♞", "#2C5BD9", 58)]
    tiles = ('<div class="tile big"><div class="n"><i></i>٥٢٠ يلعبون</div><div class="ic">♥</div>'
             '<div><b>بلوت</b><small>صن وحكم، أربع لاعبين</small></div></div>')
    for name, ic, k, n in games:
        tiles += f'<div class="tile" style="--k:{k}"><div class="n"><i></i>{n}</div><div class="ic">{ic}</div><b>{name}</b></div>'
    return f"""<div class="phone">{STATUS}<div class="topband qbar"></div><div class="pad">
    <div class="head"><div class="av">{ring(.64)}ف<span class="lv">مستوى ٣</span></div>
      <div class="who"><b>أبو فهد</b><small>عضو ذهبي</small></div>
      <div class="coins"><div class="chip"><span class="dot"></span>١٬٢٥٠</div><div class="chip">🔔</div></div></div>
    <div class="hero"><h1>المجلس عامر الليلة</h1><p>طاولات مفتوحة تنتظرك، أو خلّ التطبيق يلاقي لك خصم</p>
      <div class="live"><span><i></i>١٬٢٨٤ متصل</span><span>٣٨ طاولة مفتوحة</span><span>بطولة الساعة ٩</span></div>
      <div class="cta"><div class="btn">العب الحين</div><div class="btn ghost">أنشئ طاولة</div></div></div>
    <div class="champ">👑 <span>أبطال ديسمبر</span><b>بطل البلوت: سلطان، ٩ فوز متتالي</b></div>
    <div class="sec"><h2>الألعاب</h2><a>الكل ١٦</a></div>
    <div class="grid">{tiles}</div></div>
    <div class="tabs"><div class="on"><span>🏠</span>الرئيسية</div><div><span>👥</span>الأصدقاء</div><div><span>🃏</span>الطاولات</div><div><span>🏆</span>البطولات</div><div><span>☰</span>المزيد</div></div></div>"""

def table():
    hand = ""
    cards = [("A", "♠"), ("K", "♠"), ("10", "♥"), ("J", "♥"), ("9", "♦"), ("Q", "♣"), ("8", "♣"), ("7", "♦")]
    n = len(cards)
    for i, (r, s) in enumerate(cards):
        rot = (i - (n - 1) / 2) * 7
        x = 160 - (i - (n - 1) / 2) * 27
        y = abs(i - (n - 1) / 2) ** 2 * 1.6
        hand += card(r, s, x, y + 10, -rot)
    played = card("A", "♥", 44, 0, -4) + card("10", "♥", 0, 40, -14) + card("K", "♥", 88, 44, 12)
    return f"""<div class="phone">{STATUS}<div class="topband qbar"></div>
    <div class="tbar"><div class="rb mic">🎙</div><div class="rb">💬</div>
      <div class="score"><div><small>لنا</small><b>٨٦</b></div><div><small>لهم</small><b>٥٤</b></div></div>
      <div class="rb">⋯</div><div class="rb">📜</div></div>
    <div class="meta">بلوت · حكم ♥ · المشتري ماجد</div>
    <div class="table"><div class="rim"></div><div class="felt"><div class="logo">مجلسك</div></div>
      <div class="seat s-top"><div class="av">م</div><div class="plate">ماجد<em>م٤</em></div></div>
      <div class="seat s-r turn"><div class="av">س</div><div class="plate">سلمان<em>م٢</em></div></div>
      <div class="seat s-l"><div class="av">إ</div><div class="plate">إبراهيم<em>م٥</em></div></div>
      <div class="played">{played}</div></div>
    <div class="hand">{hand}</div>
    <div class="bar"><div class="btn">صن</div><div class="btn ghost">حكم</div><div class="btn ghost">أشكل</div><div class="btn ghost">بس</div></div></div>"""

fonts = (HERE / "fonts.css").read_text()
for key, t in THEMES.items():
    html = f"""<!doctype html><html lang="ar"><head><meta charset="utf-8"><style>{fonts}{BASE}{t['css']}</style></head>
<body><div class="wrap"><div class="cap">{t['title']} · الرئيسية</div>{home()}</div>
<div class="wrap"><div class="cap">{t['title']} · طاولة البلوت</div>{table()}</div></body></html>"""
    (HERE / f"{key}.html").write_text(html)
print("ok")
