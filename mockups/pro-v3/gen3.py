#!/usr/bin/env python3
"""AlUla design in every app colour theme (values from Theme.kt COLORS)."""
import re, gen2
def rgb(h): return [int(h[i:i+2],16) for i in (0,2,4)]
def mix(a,b,t): return "".join("%02X"%round(x+(y-x)*t) for x,y in zip(rgb(a),rgb(b)))
# name: deep, glow, card, card2, light, mid, dark, ink, [text, dim]
T = {
 "gold":("ليلي ذهبي","0B0F14","1B2530","141B22","2B3A4A","F1DDA0","D9B45A","8A6A22","2A1E05"),
 "emerald":("زمرّدي","06231A","0F4A37","0E3327","16503D","A8EFC9","3FCB8B","1E7A52","04261A"),
 "navy":("كحلي ملكي","070D1F","16264D","101A36","1C2B55","B9D4FF","5B9BFF","2A5BB0","06122B"),
 "maroon":("عنّابي","1F070C","4A1220","2E0C14","4A1622","F7B8C4","E0607A","8E2238","2A0710"),
 "mgold":("عنّابي وذهبي","1F070C","4A1220","2E0C14","4A1622","F1DDA0","D9B45A","8A6A22","2A1E05"),
 "violet":("بنفسجي ملكي","140A24","33195A","1F1236","2E1C4E","DCC6FF","A97BFF","6338B8","170A30"),
 "desert":("صحراوي","1C130B","4A3420","2B1E13","3D2B1B","F2C98A","D08A45","8A5222","2A1405"),
 "silver":("أسود فضي","08090B","23262B","16181C","24272D","E8ECF1","B4BCC8","6B7380","111418"),
 "teal":("فيروزي","04191C","0E4248","0B2C30","124449","A6F0EC","35C9C1","13827C","03211F"),
 "glass":("أسود زجاجي","000000","1C1C1F","141416","26272B","F2F3F5","C9CDD3","80868F","0B0B0C"),
}
# light: night(bg), glow, gameB, line, accent text, mid, dark, text, dim
L = {
 "pearl":("لؤلؤي","EFE6D4","FBF7EF","F1E7D3","E2D6BF","8A6420","C9A24A","9C7A2E","2B2418","7A6E5C"),
 "sky":("سماوي","E1ECF7","F7FBFF","E3EEF9","CFE0EF","1F5AA6","3E82D6","2A64B0","14263A","5E748A"),
}
m = re.search(r'UiColors\("وردي رملي"(.*?)\n\s*(?:UiColors|\))', open(gen2.HERE/"../../android/app/src/main/java/com/majlisk/app/ui/Theme.kt").read()+"\n)", re.S)
if m:
    b=m[1]; c=re.findall(r'(?<![=] )Color\(0xFF(\w{6})\)', b); k=dict(re.findall(r'(\w+) = Color\(0xFF(\w{6})\)', b))
    L["rose"]=("وردي رملي",k["night"],c[1],k["gameB"],k["line"],c[4],c[5],c[6],k["text"],k["dim"])
L["white"]=("أبيض","EEF0F3","FFFFFF","F1F2F5","E3E5E9","9A7418","D4AF37","A8841E","1C1F24","6B7280")

def dark(t):
    _,deep,glow,card,c2,li,mid,dk,ink=t
    W="FFFFFF"
    return {"1B1230":mix(deep,card,.7),"2A1631":mix(card,glow,.55),"140F22":deep,
     "3A2250":mix(card,glow,.6),"4A2634":mix(glow,dk,.3),"5A3A5E":mix(glow,mid,.3),
     "7A3E2A":mix(dk,glow,.25),"3B1F24":mix(deep,dk,.3),
     "46336A":mix(c2,mid,.14),"211833":mix(deep,card,.8),"8A4636":mix(dk,mid,.15),"3A1C2C":mix(deep,dk,.4),
     "3A2A55":mix(c2,mid,.1),"241A38":card,"3A2C52":mix(c2,W,.1),
     "FBE0B0":li,"E8B27A":mix(mid,li,.25),"C9824A":mid,"D08F4A":mid,"7A4422":dk,"2A160C":ink,
     "F6ECE0":mix(li,W,.75),"B8A9C4":mix(mix(li,W,.3),card,.35),"D9C9D9":mix(mix(li,W,.5),card,.18),
     "463062":mix(glow,mid,.14),"231838":mix(deep,glow,.35),
     "A45E3C":mix(dk,mid,.12),"8E4E31":mix(dk,deep,.15),"B36B45":mix(dk,mid,.3),"7E4329":mix(dk,deep,.3),
     "F3C98E":li,"A7652F":mix(mid,dk,.4)}
def light(t):
    _,bg,glow,gb,line,acc,mid,dk,tx,dim=t
    W="FFFFFF"
    return {"1B1230":glow,"2A1631":mix(bg,glow,.4),"140F22":bg,
     "3A2250":mix(mid,W,.72),"4A2634":mix(mid,W,.5),"5A3A5E":mix(line,mid,.35),
     "7A3E2A":mix(mid,W,.25),"3B1F24":mix(mid,dk,.45),
     "46336A":W,"211833":mix(gb,mid,.1),"8A4636":mix(mid,W,.55),"3A1C2C":mix(mid,W,.25),
     "3A2A55":W,"241A38":gb,"3A2C52":line,
     "FBE0B0":acc,"E8B27A":mix(mid,dk,.3),"C9824A":dk,"D08F4A":mix(acc,dk,.4),"7A4422":mix(dk,"000000",.25),"2A160C":W,
     "F6ECE0":tx,"B8A9C4":mix(dim,tx,.15),"D9C9D9":mix(dim,tx,.45),
     "463062":mix(mid,W,.72),"231838":mix(mid,W,.5),
     "A45E3C":mix(mid,W,.3),"8E4E31":mix(mid,W,.12),"B36B45":mix(mid,W,.42),"7E4329":mid,
     "F3C98E":mix(mid,W,.75),"A7652F":dk}
LIGHT_CSS = """
.btn,.lv,.you{background:linear-gradient(180deg,MID,DK)!important;color:#fff!important}
.btn.ghost{background:rgba(255,255,255,.88)!important;color:INK!important;border-color:DK!important;box-shadow:none!important}
.chip,.rb,.champ,.meta span,.lg,.ex{background:#fff!important}
.rb.mic{background:#B3302B!important}
.btn s{color:#fff!important}
.sc{box-shadow:0 3px 0 DK!important} .sc b{background:#fff!important}
.sp{background:rgba(255,255,255,.95)!important} .sp b{background:linear-gradient(180deg,MID,DK)!important;color:#fff!important}
.ring{background:#fff!important}
.plate{background:rgba(255,255,255,.95)!important;border-color:DK!important}
.meta .r{color:#B3262B!important}
.door>svg{filter:drop-shadow(0 4px 6px rgba(60,50,40,.18))!important}
.score{box-shadow:0 4px 0 DK,0 8px 14px rgba(60,50,40,.18)!important}
.rim{box-shadow:0 18px 34px rgba(60,50,40,.3),inset 0 3px 0 rgba(255,255,255,.5),inset 0 -6px 14px rgba(0,0,0,.18)!important}
.felt{box-shadow:inset 0 8px 20px rgba(60,50,40,.22)!important}
.moon{box-shadow:none!important;background:radial-gradient(circle,#FFF6D8 0 35%,#F6C85A 100%);outline:7px solid rgba(246,200,90,.25)}
.hero{background-blend-mode:normal}
.rb.mic svg [stroke],.rb.mic svg{stroke:#fff!important}
.tabs i{opacity:.75!important}
"""
def page(key):
    lt = key in L; t = (L if lt else T)[key]; mp = (light if lt else dark)(t)
    if key=="white": mp.update({"3A2250":"FFFFFF","4A2634":"E6E8EC","5A3A5E":"DCDFE4","7A3E2A":"D3D7DD","3B1F24":"C3C8D0","463062":"F1F2F5","231838":"D9DCE2"})
    if key=="mgold": mp.update({"4A2634":"5E1A2A","5A3A5E":"7A5230","7A3E2A":"7A2436","3B1F24":"3A0D17","46336A":"5C1C2B","211833":"2A0A12","8A4636":"9A2A42","3A1C2C":"4A0F1D","463062":"6A1A2C","231838":"300A14","A45E3C":"7A2434","8E4E31":"631A28","B36B45":"8E3040","7E4329":"551522"})
    css = gen2.CSS; 
    if lt: css = css.replace(gen2.STARS+",","")
    html = f"<style>{css}</style><body><div class='wrap'><div class='cap'>{t[0]}</div>{gen2.home()}</div><div class='wrap'><div class='cap'>{t[0]}</div>{gen2.table()}</div></body>"
    html = re.sub("|".join(mp), lambda m: mp[m[0]], html)
    # rgba() tints that come from the sand / night colours
    html = html.replace("rgba(20,15,34","rgba(%d,%d,%d"%tuple(rgb(mp["140F22"]))).replace("rgba(232,178,122","rgba(%d,%d,%d"%tuple(rgb(mp["E8B27A"])))
    html = html.replace("rgba(251,224,176","rgba(%d,%d,%d"%tuple(rgb(mp["FBE0B0"] if not lt else "FFFFFF")))
    if lt: html = html.replace('opacity=".55"/></svg>','opacity="1"/></svg>').replace('fill="#6B3A1A"','fill="#FFFFFF"')
    if lt: html += "<style>"+LIGHT_CSS.replace("MID","#"+mix(t[6],"FFFFFF",.05)).replace("DK","#"+t[7]).replace("INK","#"+t[8])+"</style>"
    return f"<!doctype html><html lang='ar'><meta charset='utf-8'><style>{gen2.fonts}</style>{html}</html>"
out = gen2.HERE/"themes"; out.mkdir(exist_ok=True)
for k in [*T,*L]: (out/f"{k}.html").write_text(page(k))
print(*T,*L)
