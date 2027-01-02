# يجهز صور نسخة الوندز من ملفات الجوال: webp إلى png (وندز ما يفتح webp دايم)، والإيموجي الملونة صور. الاستخدام: python3 tools-assets.py
import os,re,glob,asyncio
from PIL import Image
H=os.path.dirname(os.path.abspath(__file__)); A=H+'/../android/app/src/main/'; O=H+'/Majlisk.Win/Assets/'
def put(src,dst,size=None):
    os.makedirs(os.path.dirname(O+dst),exist_ok=True); im=Image.open(src).convert('RGBA')
    if size and max(im.size)>size: im.thumbnail((size,size),Image.LANCZOS)
    im.save(O+dst,optimize=True)
for f in glob.glob(A+'assets/cards/*.webp'): put(f,'cards/'+os.path.basename(f)[:-5]+'.png')
for f in glob.glob(A+'assets/pool/*'): put(f,'pool/'+os.path.basename(f).rsplit('.',1)[0]+'.png')
for f in glob.glob(A+'res/drawable-nodpi/*.png'): put(f,'img/'+os.path.basename(f),512)
logo=Image.open(A+'res/drawable-nodpi/logo.png').convert('RGBA'); logo.save(H+'/Majlisk.Win/app.ico',sizes=[(s,s) for s in (16,24,32,48,64,128,256)])
