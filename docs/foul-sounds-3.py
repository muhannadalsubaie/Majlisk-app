# أصوات فاول (الدفعة الرابعة، تجربة). التشغيل: python3 foul-sounds-3.py <مجلد أصوات Mixkit> <مجلد أصوات التطبيق> <مجلد الناتج>
import numpy as np, subprocess, sys, wave
R=44100; src,app,out=sys.argv[1:4]; rng=np.random.default_rng(3)
def load(p): return np.frombuffer(subprocess.run(['ffmpeg','-loglevel','error','-i',p,'-f','s16le','-ac','1','-ar',str(R),'-'],capture_output=True).stdout,np.int16)/32768
def cut(a,d,fade=.15):
    k=np.where(abs(a)>.03*abs(a).max())[0]; a=a[k[0]:k[0]+int(d*R)].copy(); n=min(int(fade*R),len(a)//2); a[-n:]*=np.linspace(1,0,n)**2; return a/abs(a).max()
def T(d): return np.arange(int(d*R))/R
def soft(f,d):  # نغمة ناعمة مثل تنبيهات الجوال
    t=T(d); return (np.sin(2*np.pi*f*t)+.25*np.sin(4*np.pi*f*t)*np.exp(-t*12))*np.exp(-t*8)*np.minimum(1,t/.006)*np.minimum(1,(d-t)/.05)
def boom(d=.55):  # ضربة عميقة تنزل
    t=T(d); f=60+110*np.exp(-t*16); x=np.sin(2*np.pi*np.cumsum(f)/R); x=np.tanh(2.2*x)*np.exp(-t*6); c=rng.normal(size=len(t))*np.exp(-t*160)*.35; return (x+c)*np.minimum(1,(d-t)/.08)
def sweep(d,f0,f1,q=5):  # خربشة: ضجيج يمر بفلتر يتحرك
    n=int(d*R); f=np.linspace(f0,f1,n); x=rng.normal(size=n); lo=bp=0.; y=np.empty(n)
    for i in range(n):
        g=2*np.sin(np.pi*f[i]/R); lo+=g*bp; hi=x[i]-lo-bp/q; bp+=g*hi; y[i]=bp
    return y/abs(y).max()*np.sin(np.pi*np.linspace(0,1,n))**.5
def mix(*p):
    x=np.zeros(max(int(o*R)+len(a) for o,a,_ in p))
    for o,a,g in p: i=int(o*R); x[i:i+len(a)]+=a*g
    return x
S={'16-نغمتين-ناعمة':mix((0,soft(440,.22),.8),(.15,soft(330,.4),.9)),
   '17-ضربة-عميقة':boom(),
   '18-خربشة-اسطوانة':mix((0,sweep(.12,700,3200),.8),(.13,sweep(.24,3400,450),1)),
   '19-جيتار-نازل':cut(load(f'{src}/2324.mp3'),.57),
   '20-طبلة-خسارة':cut(load(f'{src}/2023.mp3'),1.0,.25)}
for k,x in S.items():
    x=x/abs(x).max(); x=x*min(.09/np.sqrt((x**2).mean()),.7)
    f=wave.open('/tmp/f.wav','wb'); f.setparams((1,2,R,0,'NONE','')); f.writeframes((x*32767).astype('<i2').tobytes()); f.close()
    subprocess.run(['ffmpeg','-nostdin','-loglevel','error','-y','-i','/tmp/f.wav','-b:a','128k',f'{out}/{k}.mp3'],check=True)
    print(k,round(len(x)/R,2),'s peak',round(float(abs(x).max()),2),[round(float(np.sqrt((q**2).mean())),2) for q in np.array_split(x,8)])
