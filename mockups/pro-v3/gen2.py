#!/usr/bin/env python3
"""ليل العلا v2: new table shape + custom icon set (Hegra crow-step motif)."""
import pathlib, urllib.parse
HERE = pathlib.Path(__file__).parent
def uri(s): return "url(\"data:image/svg+xml," + urllib.parse.quote(s) + "\")"

GOLD = '<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FBE0B0"/><stop offset="1" stop-color="#D08F4A"/></linearGradient></defs>'
def ic(body, sw=1.8):
    return (f'<svg viewBox="0 0 32 32" fill="none" stroke="url(#g)" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">{GOLD}{body}</svg>')

ICONS = {
 "بلوت": ic('<rect x="6" y="8" width="11" height="16" rx="2" transform="rotate(-14 11 16)"/><rect x="14" y="7" width="11" height="16" rx="2" transform="rotate(10 19 15)"/><path d="M19.5 12.5c1.2-1.6 3.4-.4 2.6 1.3L20 17l-2.5-2.6c-1-1.5.9-3.1 2-1.9z" fill="url(#g)" stroke="none"/>'),
 "جاكارو": ic('<circle cx="16" cy="16" r="10"/><circle cx="16" cy="6" r="2.2" fill="url(#g)"/><circle cx="26" cy="16" r="2.2"/><circle cx="16" cy="26" r="2.2" fill="url(#g)"/><circle cx="6" cy="16" r="2.2"/><path d="M13 16h6M16 13v6"/>'),
 "دومينو": ic('<rect x="10" y="4" width="12" height="24" rx="3"/><path d="M10 16h12"/><circle cx="14" cy="9" r="1.1" fill="url(#g)"/><circle cx="18" cy="11" r="1.1" fill="url(#g)"/><circle cx="16" cy="22" r="1.1" fill="url(#g)"/>'),
 "لودو": ic('<rect x="5" y="5" width="22" height="22" rx="5"/><circle cx="11" cy="11" r="1.5" fill="url(#g)"/><circle cx="21" cy="11" r="1.5" fill="url(#g)"/><circle cx="16" cy="16" r="1.5" fill="url(#g)"/><circle cx="11" cy="21" r="1.5" fill="url(#g)"/><circle cx="21" cy="21" r="1.5" fill="url(#g)"/>'),
 "تريكس": ic('<path d="M7 22l-1-11 5.5 4L16 8l4.5 7 5.5-4-1 11z"/><path d="M7 26h18"/>'),
 "طرنيب": ic('<path d="M16 5c-4 5-9 8-9 12.5 0 3 3.5 4.6 7 2.3L13 26h6l-1-6.2c3.5 2.3 7 .7 7-2.3C25 13 20 10 16 5z"/>'),
 "بلياردو": ic('<circle cx="16" cy="16" r="11"/><circle cx="16" cy="16" r="4.6"/><path d="M14.6 14.4a1.4 1.4 0 112.8 0 1.4 1.4 0 01-2.8 0zM14.3 17.8a1.7 1.5 0 113.4 0 1.7 1.5 0 01-3.4 0z" stroke-width="1.2"/>'),
 "شطرنج": ic('<path d="M10 26h12M11 22h10l-1.2-7H12.2z"/><path d="M11 9v4h10V9h-2.5v2h-1.8V9h-1.4v2h-1.8V9z"/>'),
 "كنكان": ic('<rect x="5" y="9" width="10" height="14" rx="2"/><rect x="11" y="9" width="10" height="14" rx="2"/><rect x="17" y="9" width="10" height="14" rx="2"/><path d="M22 14v4"/>'),
 "شايب": ic('<rect x="9" y="5" width="14" height="22" rx="2.5"/><circle cx="16" cy="13" r="3"/><path d="M11.5 22c1-3 2.5-4 4.5-4s3.5 1 4.5 4"/>'),
 "لونو": ic('<rect x="8" y="5" width="16" height="22" rx="3"/><ellipse cx="16" cy="16" rx="6" ry="8.5" transform="rotate(28 16 16)"/>'),
 "99": ic('<rect x="4" y="5" width="24" height="22" rx="5"/><path d="M14.5 14a3 3 0 10-3 3 3 3 0 003-3c0 4-1 6-4 7.500M23.500 14a3 3 0 10-3 3 3 3 0 003-3c0 4-1 6-4 7.500"/>'),
 "فاركل": ic('<rect x="4" y="11" width="13" height="13" rx="3" transform="rotate(-10 10 17)"/><rect x="15" y="7" width="13" height="13" rx="3" transform="rotate(12 21 13)"/><circle cx="10.5" cy="17.5" r="1.2" fill="url(#g)"/><circle cx="19" cy="10.5" r="1.1" fill="url(#g)"/><circle cx="23.5" cy="15" r="1.1" fill="url(#g)"/>'),
 "سكوبا": ic('<path d="M25 5L15 16"/><path d="M11.500 13.500l7 6.500"/><path d="M11.500 13.500L5 21l7.500 6.500 6-7.500"/><path d="M9 23.500l3.500-4M7 21.500l3-3.500"/>'),
}
NAV = [
 ("الرئيسية", ic('<path d="M6 27V14L16 5l10 9v13"/><path d="M13 27v-6a3 3 0 016 0v6"/>'), True),
 ("الأصدقاء", ic('<circle cx="12" cy="11" r="4"/><path d="M4 26c1-5 4-7 8-7s7 2 8 7"/><circle cx="22" cy="12" r="3"/><path d="M21 19c3.5 0 6 2 7 6"/>'), False),
 ("الطاولات", ic('<ellipse cx="16" cy="15" rx="11" ry="7"/><path d="M8 20v5M24 20v5"/>'), False),
 ("البطولات", ic('<path d="M10 5h12v6a6 6 0 01-12 0z"/><path d="M10 7H6a4 4 0 004 5M22 7h4a4 4 0 01-4 5M16 17v5M11 27h10M13 22h6"/>'), False),
 ("المزيد", ic('<path d="M6 9h20M6 16h20M6 23h20"/>'), False),
]
TOP = {"mic": ic('<rect x="12" y="4" width="8" height="15" rx="4"/><path d="M8 15a8 8 0 0016 0M16 23v5"/><path d="M6 5l20 22" stroke="#fff" stroke-width="2.4"/>'),
       "chat": ic('<path d="M5 8a3 3 0 013-3h16a3 3 0 013 3v11a3 3 0 01-3 3H13l-6 5v-5a3 3 0 01-2-3z"/>'),
       "more": ic('<circle cx="8" cy="16" r="1.6" fill="url(#g)"/><circle cx="16" cy="16" r="1.6" fill="url(#g)"/><circle cx="24" cy="16" r="1.6" fill="url(#g)"/>'),
       "log": ic('<path d="M9 5h14v22H9z"/><path d="M13 11h6M13 16h6M13 21h4"/>'),
       "bell": ic('<path d="M8 22h16l-2-3v-6a6 6 0 00-12 0v6z"/><path d="M13.5 25a2.5 2.5 0 005 0"/>'),
       "coin": '<svg viewBox="0 0 32 32">' + GOLD + '<circle cx="16" cy="16" r="11" fill="url(#g)"/><path d="M16 9l2 5 5 .5-4 3.5 1.3 5L16 20.5 11.7 23l1.3-5-4-3.5 5-.5z" fill="#6B3A1A" opacity=".55"/></svg>'}

GIFT = ic('<rect x="5" y="13" width="22" height="14" rx="2"/><path d="M4 9h24v4H4zM16 9v18M16 9c-6 0-7-5-4-5s4 5 4 5 1-5 4-5 2 5-4 5"/>')
FIRE = ic('<path d="M16 3c1 6 8 8 8 16a8 8 0 01-16 0c0-4 2-5 3-8 2 1 3 2 3 4 2-3 3-7 2-12z"/>')
# درج مدائن صالح (الحِجر): زخرفة الدرجات
STEP = uri('<svg xmlns="http://www.w3.org/2000/svg" width="40" height="12" viewBox="0 0 40 12"><path d="M0 12V8h4V4h4V0h4v4h4v4h4v4z" fill="#E8B27A" fill-opacity=".9"/></svg>')
STARS = uri('<svg xmlns="http://www.w3.org/2000/svg" width="140" height="140"><g fill="#F3E6D0"><circle cx="12" cy="20" r=".9" opacity=".7"/><circle cx="70" cy="8" r=".6" opacity=".5"/><circle cx="118" cy="46" r="1" opacity=".6"/><circle cx="40" cy="78" r=".5" opacity=".5"/><circle cx="96" cy="110" r=".7" opacity=".4"/><circle cx="18" cy="124" r=".6" opacity=".5"/></g></svg>')
ROCKS = uri('<svg xmlns="http://www.w3.org/2000/svg" width="390" height="120" viewBox="0 0 390 120" preserveAspectRatio="none"><path d="M0 120V70l30-18 22 10 30-34 26 20 18-8 40 30 24-26 30 12 22-30 36 28 20-6 30 22 34-24 28 18v46z" fill="#7A3E2A" fill-opacity=".55"/><path d="M0 120V92l40-12 30 10 44-20 30 16 40-8 36 14 30-18 40 16 34-10 66 18v24z" fill="#3B1F24"/></svg>')
TOPO = uri('<svg xmlns="http://www.w3.org/2000/svg" width="300" height="300" viewBox="0 0 300 300"><g fill="none" stroke="#fff" stroke-opacity=".05" stroke-width="1.2"><path d="M-20 60c60-30 120 20 180-10s120-20 160 10"/><path d="M-20 110c70-30 110 30 190 0s110-10 150 20"/><path d="M-20 170c50-20 130 30 200 0s100-10 140 10"/><path d="M-20 230c80-30 120 20 190-5s110 0 150 20"/></g></svg>')

CSS = f"""
:root{{--bg:#140F22;--bg2:#1E1631;--panel:#251B3A;--line:#3A2C52;--ink:#F6ECE0;--dim:#B8A9C4;--sand:#E8B27A;--sand2:#FBE0B0;--copper:#C9824A;
--display:'Reem Kufi',sans-serif;--body:'IBM Plex Sans Arabic',sans-serif}}
*{{box-sizing:border-box;margin:0;padding:0}}
body{{background:#0c0c0e;display:flex;gap:40px;padding:50px 40px 40px;font-family:var(--body);color:var(--ink)}}
.wrap{{position:relative}} .cap{{position:absolute;top:-30px;right:0;color:#999;font:600 14px var(--body)}}
.phone{{position:relative;width:390px;height:844px;border-radius:44px;overflow:hidden;direction:rtl;box-shadow:0 0 0 10px #000,0 0 0 11px #333;
  background:{STARS},linear-gradient(180deg,#1B1230 0%,#2A1631 55%,#140F22 100%)}}
.status{{height:50px;display:flex;justify-content:space-between;align-items:center;padding:0 28px;font:600 15px var(--body)}}
.island{{position:absolute;top:11px;left:50%;transform:translateX(-50%);width:120px;height:34px;background:#000;border-radius:20px}}
svg{{display:block;width:100%;height:100%}}
.pad{{padding:4px 18px}}
.head{{display:flex;align-items:center;gap:12px}}
.av{{position:relative;width:54px;height:54px;border-radius:50%;display:grid;place-items:center;background:linear-gradient(160deg,#3A2A55,#241A38);font:700 20px var(--display);color:var(--sand2);border:2px solid var(--sand)}}
.lv{{position:absolute;bottom:-8px;left:50%;transform:translateX(-50%);white-space:nowrap;background:linear-gradient(180deg,var(--sand2),var(--copper));color:#2A160C;font:700 10px var(--body);padding:1px 8px;border-radius:8px}}
.who b{{display:block;font:700 18px var(--body)}} .who small{{color:var(--dim);font-size:12px}}
.right{{margin-inline-start:auto;display:flex;gap:8px}}
.chip{{display:flex;align-items:center;gap:6px;height:38px;padding:0 12px;border-radius:19px;background:rgba(255,255,255,.05);border:1px solid var(--line);font:700 14px var(--body)}}
.chip i{{width:20px;height:20px;display:block}} .col{{display:flex;flex-direction:column;gap:7px}} .col .chip{{height:34px;justify-content:center;font-size:13px}} .right{{align-items:center}}
.chip.sq{{width:38px;padding:0;justify-content:center}}
.hero{{position:relative;margin-top:16px;border-radius:26px;padding:22px 20px 18px;min-height:210px;overflow:hidden;
  background:{ROCKS} bottom/100% 64% no-repeat,radial-gradient(60% 50% at 20% 10%,rgba(251,224,176,.25),transparent 70%),linear-gradient(180deg,#3A2250,#4A2634);border:1px solid #5A3A5E}}
.moon{{position:absolute;top:18px;left:22px;width:34px;height:34px;border-radius:50%;box-shadow:inset -9px 2px 0 0 #FBE0B0;transform:rotate(-20deg);opacity:.9}}
.hero h1{{font:700 31px/1.1 var(--display);color:var(--sand2)}}
.hero p{{margin-top:8px;color:#D9C9D9;font-size:14px}}
.live{{display:flex;gap:14px;margin-top:12px;font-size:12.5px}}
.live span{{display:flex;align-items:center;gap:6px}} .live i{{width:8px;height:8px;border-radius:50%;background:#5BD69A;box-shadow:0 0 0 4px rgba(91,214,154,.18)}}
.cta{{position:relative;margin-top:18px;display:flex;gap:10px}}
.btn{{flex:1;height:52px;border-radius:16px;display:grid;place-items:center;font:700 17px var(--body);color:#2A160C;
  background:linear-gradient(180deg,var(--sand2),var(--copper));box-shadow:0 4px 0 #7A4422,inset 0 1px 0 rgba(255,255,255,.6)}}
.btn.ghost{{flex:.75;color:var(--ink);background:rgba(20,15,34,.55);border:1px solid rgba(232,178,122,.45);box-shadow:none;backdrop-filter:blur(6px)}}
.champ{{margin-top:12px;display:flex;align-items:center;gap:10px;height:46px;padding:0 14px;border-radius:14px;background:rgba(255,255,255,.04);border:1px solid var(--line);font-size:14px;white-space:nowrap}}
.champ b{{color:var(--sand2)}} .champ i{{width:22px;height:22px;display:block}}
.sec{{display:flex;justify-content:space-between;align-items:baseline;margin:18px 2px 12px}}
.sec h2{{font:700 20px var(--display)}} .sec a{{color:var(--dim);font-size:13px}}
.grid{{display:grid;grid-template-columns:repeat(4,1fr);gap:14px 8px}}
.g{{display:flex;flex-direction:column;align-items:center;gap:8px}}
.door{{position:relative;width:78px;height:80px;display:grid;place-items:center;padding-top:14px}}
.door>svg{{position:absolute;inset:0;filter:drop-shadow(0 5px 7px rgba(0,0,0,.45))}}
.door .in{{position:relative;width:46px;height:46px}}
.g b{{font:600 13px var(--body)}}
.tabs{{position:absolute;bottom:0;left:0;right:0;height:86px;padding:10px 10px 0;display:flex;justify-content:space-around;background:linear-gradient(0deg,#140F22 65%,transparent)}}
.tabs div{{display:flex;flex-direction:column;align-items:center;gap:5px;font-size:11px;color:var(--dim)}}
.tabs i{{width:26px;height:26px;display:block;opacity:.55}} .tabs .on{{color:var(--sand2)}} .tabs .on i{{opacity:1}}
/* الطاولة */
.tbar{{display:flex;align-items:center;gap:10px;padding:2px 16px}}
.rb{{width:44px;height:44px;border-radius:50%;display:grid;place-items:center;background:rgba(255,255,255,.05);border:1px solid var(--line)}}
.rb i{{width:22px;height:22px;display:block}} .rb.mic{{background:#B3302B;border-color:#E0574F}}
.score{{margin:0 auto;position:relative;display:flex;padding:6px;border-radius:14px;border:1.5px solid var(--sand);background:linear-gradient(180deg,#46336A,#211833);box-shadow:0 4px 0 #7A4422,0 10px 18px rgba(0,0,0,.4)}}
.score div{{padding:0 16px;text-align:center}} .score div+div{{border-inline-start:1px solid var(--line)}}
.score small{{display:block;font-size:10px;color:var(--dim)}} .score b{{font:700 24px/1.1 var(--display);color:var(--sand2)}}
.meta{{display:flex;justify-content:center;gap:8px;margin-top:8px;font-size:12px;color:var(--dim)}}
.meta span{{padding:2px 10px;border-radius:10px;background:rgba(255,255,255,.05);border:1px solid var(--line)}} .meta .r{{color:#FF8A80}}
.table{{position:relative;margin:22px auto 0;width:340px;height:390px}}
/* الإطار: صخر رملي بطبقات، وحزام نحاس بدرجات الحِجر عند كل لاعب */
.rim{{position:absolute;inset:0;border-radius:64px;
  background:repeating-linear-gradient(172deg,#A45E3C 0 7px,#8E4E31 7px 12px,#B36B45 12px 16px,#7E4329 16px 21px);
  box-shadow:0 24px 50px rgba(0,0,0,.6),inset 0 3px 0 rgba(255,220,180,.35),inset 0 -6px 14px rgba(0,0,0,.45)}}
.band{{position:absolute;inset:14px;border-radius:52px;background:linear-gradient(180deg,#F3C98E,#A7652F);box-shadow:inset 0 1px 0 #fff8}}
.felt{{position:absolute;inset:20px;border-radius:46px;background:{TOPO},radial-gradient(70% 55% at 50% 45%,#463062 0%,#231838 100%);box-shadow:inset 0 12px 30px rgba(0,0,0,.55)}}
.emb{{position:absolute;left:50%;top:50%;transform:translate(-50%,-50%);width:110px;height:110px;opacity:.09}}
.notch{{position:absolute;width:56px;height:16px;background:{STEP} center/40px 12px no-repeat}}
.n-t{{top:4px;left:50%;transform:translateX(-50%)}} .n-b{{bottom:4px;left:50%;transform:translateX(-50%) rotate(180deg)}}
.n-l{{left:-16px;top:50%;transform:translateY(-50%) rotate(-90deg)}} .n-r{{right:-16px;top:50%;transform:translateY(-50%) rotate(90deg)}}
.seat{{position:absolute;display:flex;flex-direction:column;align-items:center;gap:4px;z-index:2}}
.seat .av{{width:54px;height:54px;font-size:19px}}
.seat.turn .av{{box-shadow:0 0 0 4px #140F22,0 0 0 6px var(--sand2),0 0 24px 6px rgba(251,224,176,.35)}}
.plate{{background:rgba(20,15,34,.85);border:1px solid rgba(232,178,122,.4);border-radius:10px;padding:2px 10px;font-size:12px;font-weight:600;white-space:nowrap}}
.plate em{{font-style:normal;color:var(--sand2);font-size:10px;margin-inline-start:4px}}
.timer{{position:absolute;inset:-6px;border-radius:50%;background:conic-gradient(var(--sand2) 0 68%,transparent 68%);-webkit-mask:radial-gradient(circle,transparent 30px,#000 31px)}}
.s-top{{top:-22px;left:50%;transform:translateX(-50%)}} .s-l{{left:-14px;top:41%}} .s-r{{right:-14px;top:41%}}
.played{{position:absolute;left:50%;top:48%;transform:translate(-50%,-50%);width:150px;height:150px}}
.card{{position:absolute;width:60px;height:86px;border-radius:8px;background:linear-gradient(180deg,#FFFDF8,#F1EADF);box-shadow:0 4px 10px rgba(0,0,0,.4);color:#1B1B1B;font:700 16px var(--body);padding:4px 6px;line-height:1}}
.card.r{{color:#C3262B}} .card .s{{font-size:30px;position:absolute;left:50%;top:54%;transform:translate(-50%,-50%)}}
.hand{{position:absolute;bottom:92px;left:0;right:0;height:130px}}
.hand .card{{width:68px;height:98px;bottom:0;transform-origin:50% 140%}}
.you{{position:absolute;bottom:226px;left:50%;transform:translateX(-50%);padding:3px 18px;border-radius:12px;font:700 14px var(--body);color:#2A160C;background:linear-gradient(180deg,var(--sand2),var(--copper));box-shadow:0 0 22px rgba(251,224,176,.35);z-index:3}}
.bar{{position:absolute;bottom:0;left:0;right:0;height:88px;padding:12px 14px 0;display:flex;gap:8px;background:linear-gradient(0deg,#140F22 70%,transparent)}}
.bar .btn{{height:50px;font-size:16px}} .bar .btn.ghost{{flex:1}}
/* ترتيب طاولة التطبيق الحالي بالمليمتر */
.app{{position:absolute;left:0;top:14px;width:400px;height:852px;transform:scale(.975);transform-origin:0 0;direction:ltr}}
.app>*{{position:absolute}}
.app .rb{{width:39px;height:39px}} .app .rb.dots{{width:33px;height:33px}} .app .rb i{{width:21px;height:21px}}
.sc{{left:106px;top:33px;width:185px;height:47px;display:flex;gap:7px;padding:3px 7px 0;border-radius:11px;border:1.5px solid var(--sand);background:linear-gradient(180deg,#46336A,#211833);box-shadow:0 3px 0 #7A4422}}
.sc div{{flex:1;text-align:center}} .sc small{{display:block;font-size:10px;line-height:11px;color:var(--ink)}} .sc b{{display:block;height:20px;border-radius:10px;background:rgba(20,15,34,.8);font:700 17px/20px var(--display);color:var(--sand2)}}
.sc em{{position:absolute;left:0;right:0;bottom:0;text-align:center;font:700 9px/10px var(--body);color:var(--dim)}}
.lg{{left:298px;top:40px;width:49px;height:33px;border-radius:9px;display:grid;place-items:center;font:700 13px var(--body);border:1px solid var(--sand);background:linear-gradient(180deg,#46336A,#211833)}}
.ln{{left:0;top:85px;width:400px;height:1px;background:linear-gradient(90deg,transparent,var(--sand),transparent)}}
.tt{{right:16px;top:91px;font-size:11.5px;color:var(--dim);direction:rtl}}
.tb{{left:30px;top:215px;width:340px;height:266px}}
.tb .rim{{border-radius:42px}} .tb .band{{inset:9px;border-radius:34px}} .tb .felt{{inset:12px;border-radius:31px}}
.st{{width:0;height:0}} .st>*{{position:absolute}}
.sa{{left:-20px;top:-20px;width:40px;height:40px;border-radius:50%;display:grid;place-items:center;background:linear-gradient(160deg,#3A2A55,#241A38);border:1.5px solid var(--sand);font:700 16px var(--display);color:var(--sand2)}}
.bk{{width:31px;height:45px;border-radius:4px;border:1.5px solid #E9D9B0;background:linear-gradient(135deg,#7A1D2A,#4E0F19);text-align:center;box-shadow:0 2px 4px rgba(0,0,0,.35)}}
.bk span{{display:block;font:700 5.5px/8px var(--body);color:#E9D9B0;margin-top:1px}} .bk img{{width:16px;height:16px;border-radius:4px;margin-top:1px}}
.sp{{top:25px;transform:translateX(-50%);padding:2px 4px 3px;border-radius:8px;background:rgba(20,15,34,.9);border:1px solid var(--sand);text-align:center;white-space:nowrap}}
.sp small{{display:block;font-size:8.5px;line-height:12px;color:var(--dim)}} .sp b{{display:block;min-width:34px;padding:0 6px;border-radius:5px;background:linear-gradient(180deg,var(--sand2),var(--copper));color:#2A160C;font:700 11.5px/17px var(--body)}}
.gl{{left:0;width:400px;top:274px;text-align:center;font-size:12px;color:var(--ink);opacity:.85}}
.pc img{{width:100%;height:100%;display:block;border-radius:6px;background:#fff;box-shadow:0 2px 6px rgba(0,0,0,.4)}}
.tn{{left:145px;top:664px;height:44px;width:110px;display:flex;flex-direction:row;justify-content:flex-end;align-items:center;gap:6px;direction:rtl;font-size:12px;color:var(--dim);justify-content:flex-start}}
.tn b{{color:var(--sand2);font-size:13px}} .ring{{flex:none;width:42px;height:42px;border-radius:50%;border:4px solid var(--sand);display:grid;place-items:center;font:700 15px var(--display);color:var(--sand2);background:rgba(20,15,34,.6)}}
.ex{{top:672px;width:30px;height:27px;border-radius:7px;border:1px solid var(--line);background:linear-gradient(180deg,#46336A,#211833);padding:4px 5px}} .ex i{{display:block;width:18px;height:18px}}
.ab{{left:0;top:717px;width:400px;height:140px;border-radius:20px 20px 0 0;border-top:1px solid var(--sand);background:#140F22;padding:11px 11px 0;display:flex;gap:7px}}
.ab .btn{{height:42px;font-size:14.5px;border-radius:11px;box-shadow:0 3px 0 #7A4422}} .ab .btn.w{{flex:1.4;display:flex;justify-content:center;align-items:center;gap:5px;direction:rtl}} .ab .btn.ghost{{flex:1;box-shadow:none}} .ab s{{text-decoration:none;color:#C3262B}}
/* لوحة الأيقونات */
.sheet{{width:390px;height:844px;border-radius:28px;background:linear-gradient(180deg,#1B1230,#140F22);direction:rtl;padding:26px 22px}}
.sheet h3{{font:700 22px var(--display);color:var(--sand2);margin-bottom:6px}} .sheet p{{color:var(--dim);font-size:13px;margin-bottom:18px}}
.sheet .grid{{gap:18px 8px}} .row{{display:flex;justify-content:space-around;margin-top:20px;padding-top:18px;border-top:1px solid var(--line)}}
.row div{{display:flex;flex-direction:column;align-items:center;gap:6px;font-size:11px;color:var(--dim)}} .row i{{width:30px;height:30px;display:block}}
"""

def card(rank, suit, x, y, rot=0):
    red = suit in "♥♦"
    return f'<div class="card {"r" if red else ""}" style="left:{x}px;top:{y}px;transform:rotate({rot}deg)">{rank}<br>{suit}<span class="s">{suit}</span></div>'

STATUS = '<div class="status"><span>9:41</span><div class="island"></div><span>100</span></div>'
def doorbg(hot):
    a, b = ("#8A4636", "#3A1C2C") if hot else ("#46336A", "#211833")
    k = "h" if hot else "c"
    d = "M2 6a4 4 0 014-4h8v8h9v8h32v-8h9V2h8a4 4 0 014 4v62a10 10 0 01-10 10H12A10 10 0 012 68z"
    return (f'<svg viewBox="0 0 78 80"><defs><linearGradient id="d{k}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{a}"/><stop offset="1" stop-color="{b}"/></linearGradient>'
            f'<linearGradient id="e{k}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FBE0B0"/><stop offset="1" stop-color="#C9824A" stop-opacity=".35"/></linearGradient></defs>'
            f'<path d="{d}" fill="url(#d{k})" stroke="url(#e{k})" stroke-width="1.5" stroke-linejoin="round"/></svg>')
def door(name, hot=False):
    return (f'<div class="g {"hot" if hot else ""}"><div class="door">{doorbg(hot)}<div class="in">{ICONS[name]}</div></div><b>{name}</b>'
            + '</div>')
TABS = '<div class="tabs">' + "".join(f'<div class="{"on" if on else ""}"><i>{s}</i>{n}</div>' for n, s, on in NAV) + '</div>'

def home():
    names = ["بلوت", "جاكارو", "دومينو", "لودو", "تريكس", "طرنيب", "بلياردو", "شطرنج"]
    grid = "".join(door(n, i == 0) for i, n in enumerate(names))
    return f"""<div class="phone">{STATUS}<div class="pad">
    <div class="head"><div class="av">ف<span class="lv">مستوى 3</span></div><div class="who"><b>أبو فهد</b><small>عضو ذهبي</small></div>
      <div class="right"><div class="chip sq"><i>{TOP['bell']}</i></div><div class="col"><div class="chip"><i>{TOP['coin']}</i>1,250</div><div class="chip"><i>{NAV[3][1]}</i>المتصدرين</div></div></div></div>
    <div class="champ"><i>{NAV[3][1]}</i><span>أبطال ديسمبر</span><b>بطل البلوت: سلطان، 9 فوز متتالي</b></div>
    <div class="hero"><div class="moon"></div><h1>المجلس عامر الليلة</h1><p>طاولات مفتوحة تنتظرك، أو خلّ التطبيق يلاقي لك خصم</p>
      <div class="live"><span><i></i>1,284 متصل</span><span>38 طاولة مفتوحة</span></div>
      <div class="cta"><div class="btn">العب الحين</div><div class="btn ghost">أنشئ طاولة</div></div></div>
    <div class="sec"><h2>الألعاب</h2><a>الكل 16</a></div><div class="grid">{grid}</div></div>{TABS}</div>"""

CARDS = (HERE/"../../android/app/src/main/assets/cards").resolve()
LOGO = (HERE/"../../android/app/src/main/res/drawable-nodpi/logo.png").resolve()
def img(code, x, y, w, h, rot=0):
    return f'<div class="pc" style="left:{x}px;top:{y}px;width:{w}px;height:{h}px;transform:rotate({rot}deg)"><img src="file://{CARDS}/{code}.webp"></div>'
def seat(cx, cy, letter, name, lv):
    backs = "".join(f'<div class="bk" style="left:{dx}px;top:{dy}px;transform:rotate({r}deg)"><span>مجلسك</span><img src="file://{LOGO}"></div>' for dx,dy,r in ((-27,-46,-22),(-16,-49,0),(-4,-47,22)))
    return (f'<div class="st" style="left:{cx}px;top:{cy}px">{backs}<div class="sa">{letter}</div>'
            f'<div class="sp"><small>مستوى {lv}</small><b>{name}</b></div></div>')
def table():
    hand = "".join(img(c, x, y, 99, 144, r) for c,x,y,r in (("SJ",7,508,-4),("D7",79,501,-2),("DJ",151,499,0),("CK",221,501,2),("HA",293,504,4)))
    return f"""<div class="phone">{STATUS}<div class="app">
      <div class="rb mic" style="left:14px;top:38px"><i>{TOP['mic']}</i></div><div class="rb" style="left:60px;top:38px"><i>{TOP['chat']}</i></div>
      <div class="sc"><div><small>لهم</small><b>54</b></div><div><small>لنا</small><b>86</b></div><em>152</em></div>
      <div class="lg">السجل</div><div class="rb dots" style="left:353px;top:40px"><i>{TOP['more']}</i></div><div class="ln"></div>
      <div class="tt">بلوت، المالك أبو فهد</div>
      <div class="tb"><div class="rim"></div><div class="band"></div><div class="felt"></div></div>
      {seat(200,136,"م","ماجد",4)}{seat(41,326,"س","سلمان",2)}{seat(360,326,"إ","إبراهيم",5)}
      <div class="gl">ورقة الأرض</div>{img("H7",155,294,90,130)}
      {hand}
      <div class="tn"><div class="ring">12</div><b>دورك</b><span>الموزع</span></div>
      <div class="ex" style="left:326px"><i>{GIFT}</i></div><div class="ex" style="left:361px"><i>{FIRE}</i></div>
      <div class="ab"><div class="btn">أشكل</div><div class="btn w">حكم هاص <s>♥</s></div><div class="btn">صن</div><div class="btn ghost">بس</div></div>
    </div></div>"""

def sheet():
    grid = "".join(door(n) for n in ICONS)
    top = "".join(f'<div><i>{s}</i>{n}</div>' for n, s in [("الميكروفون",TOP['mic']),("الدردشة",TOP['chat']),("السجل",TOP['log']),("الجرس",TOP['bell']),("العملات",TOP['coin'])])
    nav = "".join(f'<div><i>{s}</i>{n}</div>' for n, s, _ in NAV)
    return f"""<div class="sheet"><h3>الأيقونات الجديدة</h3><p>كل لعبة داخل واجهة صخرية بدرج مدائن صالح</p>
    <div class="grid">{grid}</div><div class="row">{nav}</div><div class="row">{top}</div></div>"""

fonts = (HERE / "fonts.css").read_text()
html = f"""<!doctype html><html lang="ar"><head><meta charset="utf-8"><style>{fonts}{CSS}</style></head><body>
<div class="wrap"><div class="cap">الرئيسية</div>{home()}</div>
<div class="wrap"><div class="cap">طاولة البلوت</div>{table()}</div>
<div class="wrap"><div class="cap">الأيقونات</div>{sheet()}</div></body></html>"""
(HERE / "ula-v2.html").write_text(html)
print("ok")
