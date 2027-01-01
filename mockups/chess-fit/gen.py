# قبل/بعد: القطع داخل مربعاتها (نفس صور التطبيق ونفس مقاس الرقعة 98.7×124 من لقطة 2.0.15)
from PIL import Image, ImageDraw, ImageFont
import glob
R='/home/user/majlisk-next/android/app/src/main/res/drawable-nodpi/'
K=2; CW,CH=99*K//1,124*K
OLD={'K':1.26,'Q':1.21,'B':1.13,'N':1.05,'R':1.01,'P':.95}   # × unit (116)
NEW={'K':.95,'Q':.92,'B':.89,'N':.86,'R':.83,'P':.78}        # × ارتفاع المربع
POS={0:'bR.. bB bQ bK .. bN bR',1:'bP bP .. bP .. bP bP bP',2:'.. .. bN .. .. .. .. ..',3:'.. bB bP .. bP .. .. ..',4:'.. .. wB .. wP wQ .. ..',5:'.. .. wN wP .. wN .. ..',6:'wP wP wP wB wK wP wP wP',7:'wR .. .. .. .. .. .. wR'}
POS[0]='bR .. bB bQ bK .. bN bR'
def board(new):
    im=Image.new('RGB',(CW*8,CH*8)); d=ImageDraw.Draw(im)
    for r in range(8):
        for c in range(8): d.rectangle([c*CW,r*CH,(c+1)*CW,(r+1)*CH],fill='#EFEDE8' if (r+c)%2==0 else '#2B2B2D')
    for r in range(8):
        for c,p in enumerate(POS[r].split()):
            if p=='..': continue
            h=round(NEW[p[1]]*CH if new else OLD[p[1]]*116*K)
            s=Image.open(R+f'chess_{p.lower()}.png').convert('RGBA'); s=s.resize((round(s.width*h/s.height),h),Image.LANCZOS)
            base=(r+1)*CH-round(CH*(.025 if new else .01))
            sh=Image.new('RGBA',im.size,(0,0,0,0)); w=s.width*.5
            ImageDraw.Draw(sh).ellipse([c*CW+CW/2-w,base-14*K,c*CW+CW/2+w,base+2*K],fill=(0,0,0,70)); im.paste(sh,(0,0),sh)
            im.paste(s,(c*CW+(CW-s.width)//2,base-h),s)
    return im
a,b=board(0),board(1); g=50
o=Image.new('RGB',(a.width*2+g*3,a.height+190),'#10161C'); o.paste(b,(g,140)); o.paste(a,(a.width+g*2,140))
o.save('/home/user/majlisk-next/mockups/chess-fit/raw.png')
