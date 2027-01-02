"""يولد صور الإيموجي الملونة (ويندوز يرسمها أبيض وأسود داخل WPF). الخط: Noto Color Emoji"""
import os, sys
from PIL import Image, ImageDraw, ImageFont
F='/usr/share/fonts/truetype/noto/NotoColorEmoji.ttf'; out=os.path.join(os.path.dirname(__file__),'../Majlisk.Win/Assets/emoji'); os.makedirs(out,exist_ok=True)
f=ImageFont.truetype(F,109)
def draw(s):
    im=Image.new('RGBA',(400,136),(0,0,0,0)); ImageDraw.Draw(im).text((0,0),s,font=f,embedded_color=True); b=im.getbbox()
    return im.crop(b) if b else None
R=list(range(0x1F300,0x1F650))+list(range(0x1F680,0x1F700))+list(range(0x1F7E0,0x1F7F1))+list(range(0x1F900,0x1FB00))+list(range(0x2600,0x27C0))+[0x231A,0x231B,0x23E9,0x23EA,0x23EB,0x23EC,0x23ED,0x23EE,0x23EF,0x23F0,0x23F1,0x23F2,0x23F3,0x23F8,0x23F9,0x23FA,0x2B50,0x2B55,0x2B1B,0x2B1C,0x1F004,0x1F0CF,0x1F18E,0x203C,0x2049]
skip=set(map(ord,'♠♥♣♦✓✕✗★☆'))|set(range(0x1F3FB,0x1F400))
bad=draw('\U0001FAFF'); bb=bad.tobytes() if bad else b''
items=[(f'{c:x}',chr(c)+('\ufe0f' if c<0x1F000 else '')) for c in R if c not in skip]
items+=[('-'.join(f'{ord(x):x}' for x in s if x!='\ufe0f'),s) for s in ['❤️‍🔥','👨‍👩‍👧','🏴‍☠️','👁️‍🗨️','🤷‍♂️','🤷‍♀️','🤦‍♂️','🤦‍♀️','👍🏻','👍🏼','👍🏽','👍🏾','👍🏿','👏🏻','👏🏼','👏🏽','🙏🏻','🙏🏼','🙏🏽','💪🏻','💪🏼','💪🏽','🇸🇦','🇰🇼','🇦🇪','🇶🇦','🇧🇭','🇴🇲','🇾🇪','🇪🇬','🇯🇴','🇮🇶','🇸🇾','🇱🇧','🇵🇸','🇲🇦','🇩🇿','🇹🇳','🇱🇾','🇸🇩']]
n=0
for k,s in items:
    im=draw(s)
    if im is None or im.width<60 or im.width>150 or im.tobytes()==bb: continue
    a=im.getextrema()[3]; side=max(im.size); q=Image.new('RGBA',(side,side),(0,0,0,0)); q.paste(im,((side-im.width)//2,(side-im.height)//2)); q.resize((64,64),Image.LANCZOS).quantize(96,method=Image.Quantize.FASTOCTREE).save(f'{out}/{k}.png',optimize=True); n+=1
print(n)
