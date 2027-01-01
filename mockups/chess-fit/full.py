# الشاشة كاملة: الرقعة المعتمدة (مربعات متساوية) وكل الحجار في أماكنها
import pieces as P
from PIL import Image
im=Image.open('../shots-2.0.15/09-chess.png').convert('RGB'); print(im.size)
# رؤوس القطع القديمة فوق الرقعة: نعيد خط الشريط نظيف من عمود جنبها
k=im.width/1080
col=im.crop((int(540*k),int(366*k),int(541*k),int(406*k)))
im.paste(col.resize((int(480*k),col.height)),(int(300*k),int(366*k)))
im.save('/tmp/claude-0/s/692259054308/scratchpad/base.png')
P.POS[:]=['bR bN bB bQ bK bB bN bR','bP '*8]+['.. '*8]*4+['wP '*8,'wR wN wB wQ wK wB wN wR']
W=540;H=W*im.height/im.width;x0,y0,bw,bh=7,202,526,661;t=y0+(bh-bw)/2;c=bw/8
F=['أ','ب','ج','د','هـ','و','ز','ح']
let=''.join(f'<span style="position:absolute;left:{x0+i*c}px;width:{c-2}px;top:{t+bw-15}px;font:700 10px sans-serif;text-align:right;direction:ltr;color:{"#F2F1ED" if i%2==0 else "#3A3A3C"}">{f}</span>' for i,f in enumerate(F))
open('full.html','w').write(f'''<!doctype html><meta charset=utf-8><body style="margin:0"><div style="position:relative;width:540px;height:{H}px;overflow:hidden"><img src="/tmp/claude-0/s/692259054308/scratchpad/base.png" style="width:540px;display:block"><div style="position:absolute;left:0;top:{y0-7}px;width:540px;height:{bh+13}px;background:linear-gradient(#141D26,#10161D)"></div><div style="position:absolute;left:{x0}px;top:{t}px;box-shadow:0 0 0 3px #1a1a1c,0 10px 24px #000">{P.board(c,c)}</div>{let}</div>''')
