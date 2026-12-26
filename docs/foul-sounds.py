import numpy as np, subprocess, wave
R=44100
def load(i):
    r=subprocess.run(['ffmpeg','-loglevel','error','-i',f'raw2/{i}.mp3','-f','s16le','-ac','1','-ar',str(R),'-'],capture_output=True)
    return np.frombuffer(r.stdout,np.int16)/32768
def cut(a,d):
    k=np.where(abs(a)>0.02*abs(a).max())[0]; a=a[k[0]:k[-1]+1][:int(d*R)].copy()
    n=min(len(a)//3,int(.08*R)); a[-n:]*=np.linspace(1,0,n)**2; return a
def buzz(f,d,h=9,end=None):   # باز ناعم: توافقيات فردية تخف بسرعة
    t=np.arange(int(d*R))/R; fr=np.linspace(f,end or f,len(t)); ph=2*np.pi*np.cumsum(fr)/R
    x=sum(np.sin(ph*k)/k**1.3 for k in range(1,h+1,2)); x*=1+.35*np.sin(2*np.pi*28*t)
    e=np.minimum(1,t/.008)*np.minimum(1,(d-t)/.07); return x*e
gap=np.zeros(int(.05*R))
S={'6-باز-مزدوج':(np.concatenate([buzz(170,.11),gap,buzz(170,.16)]),4000),
   '7-باز-نازل':(buzz(260,.32,9,120),4000),
   '8-جرس-باب':(cut(load(932),.4),4000),
   '9-نغمة-فشل':(cut(load(2876),.6),5000),
   '10-عطل-قصير':(cut(load(2947),.5),4000)}
for n,(x,lp) in S.items():
    x=x/abs(x).max(); g=min(10**(-22/20)/np.sqrt((x**2).mean()),.7); x=x*g
    w=wave.open('t.wav','wb'); w.setparams((1,2,R,0,'NONE','')); w.writeframes((x*32767).astype('<i2').tobytes()); w.close()
    subprocess.run(['ffmpeg','-nostdin','-loglevel','error','-y','-i','t.wav','-af',f'lowpass=f={lp}','-b:a','128k',f'new/{n}.mp3'],check=True)
    s=abs(np.fft.rfft(x)); fr=np.fft.rfftfreq(len(x),1/R)
    print(n,round(len(x)/R,2),'s peak',round(float(abs(x).max()),2),'Hz',round(fr[s.argmax()]),'env',[round(float(np.sqrt((c**2).mean())),2) for c in np.array_split(x,8)])
