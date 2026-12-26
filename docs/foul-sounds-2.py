# أصوات فاول من جو البلياردو (تجربة). التشغيل: python3 foul-sounds-2.py <مجلد الأصوات الأصلية> <مجلد أصوات التطبيق> <مجلد الناتج>
import numpy as np, subprocess, sys, wave
R=44100; src,app,out=sys.argv[1:4]
def load(p):
    return np.frombuffer(subprocess.run(['ffmpeg','-loglevel','error','-i',p,'-f','s16le','-ac','1','-ar',str(R),'-'],capture_output=True).stdout,np.int16)/32768
def cut(a,s,e,fade=.1):
    a=a[int(s*R):int(e*R)].copy(); k=np.where(abs(a)>.03*abs(a).max())[0]; a=a[max(0,k[0]-100):]
    n=min(int(fade*R),len(a)//2); a[-n:]*=np.linspace(1,0,n)**2; return a/abs(a).max()
def bar(f,d):   # خشبة ماريمبا: نغمة خشب دافية تخف بسرعة
    t=np.arange(int(d*R))/R; return sum(g*np.sin(2*np.pi*f*k*t)*np.exp(-t*c) for k,g,c in((1,1,9),(3.93,.3,28),(9.2,.1,60)))*np.minimum(1,t/.002)
def bell(f,d):  # جرس صالة
    t=np.arange(int(d*R))/R; return sum(g*np.sin(2*np.pi*f*k*t)*np.exp(-t*c) for k,g,c in((1,1,6),(2.0,.5,9),(2.76,.45,12),(5.4,.2,22)))*np.minimum(1,t/.002)*np.minimum(1,(d-t)/.1)
def mix(*p):
    x=np.zeros(max(int(o*R)+len(a) for o,a,_ in p))
    for o,a,g in p: i=int(o*R); x[i:i+len(a)]+=a*g
    return x
ball=cut(load(f'{app}/pl-ball.mp3'),0,.28); w=cut(load(f'{src}/17017.mp3'),.08,.95); cue=cut(load(f'{src}/365536.mp3'),.3,1.05)
c=load(f'{src}/376.mp3'); n=int(1.1*R); st=int(R*.1)
i=max(range(0,max(1,len(c)-n),st),key=lambda i:(c[i:i+n]**2).mean()) # أوضح جزء
aww=cut(c,i/R,(i+n)/R,.35); aww[:1500]*=np.linspace(0,1,1500)
S={'11-دقتين-على-الخشب':w,'12-العصا-تنحط-على-الطاولة':cue,'13-حسرة-الجمهور':aww,
   '14-كورة-ونغمة-خشب':mix((0,ball,.8),(.1,bar(294,.35),.7),(.27,bar(208,.45),.8)),
   '15-كورة-وجرس-الصالة':mix((0,ball,.8),(.1,bell(784,.7),.6))}
for k,x in S.items():
    x=x/abs(x).max(); g=min(.09/np.sqrt((x**2).mean()),.75); x=x*g
    f=wave.open('/tmp/f.wav','wb'); f.setparams((1,2,R,0,'NONE','')); f.writeframes((x*32767).astype('<i2').tobytes()); f.close()
    subprocess.run(['ffmpeg','-nostdin','-loglevel','error','-y','-i','/tmp/f.wav','-b:a','128k',f'{out}/{k}.mp3'],check=True)
    print(k,round(len(x)/R,2),'s peak',round(float(abs(x).max()),2),[round(float(np.sqrt((q**2).mean())),2) for q in np.array_split(x,8)])
