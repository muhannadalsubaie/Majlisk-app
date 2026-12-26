"""أصوات فاول البلياردو: خطأ إلكتروني، حاد شوي، ضربة وحدة. مصنوعة عندنا (بدون رخصة). python3 docs/foul-sounds-err.py <مجلد>"""
import subprocess, sys, os
import numpy as np
SR = 44100; out = sys.argv[1]; os.makedirs(out, exist_ok=True)
def T(d): return np.arange(int(SR * d)) / SR
def saw(f, t, n=14): return sum(np.sin(2 * np.pi * f * k * t) / k for k in range(1, n + 1) if f * k < 9000)
def sqr(f, t, n=15): return sum(np.sin(2 * np.pi * f * k * t) / k for k in range(1, n + 1, 2) if f * k < 9000)
def env(t, d, a=.004, r=.05): return np.minimum(1, t / a) * np.clip((d - t) / r, 0, 1)
def save(name, x):
    x = np.concatenate([x, np.zeros(int(SR * .08))]); x = x / np.abs(x).max()
    x *= 10 ** (-17 / 20) / np.sqrt(np.mean(x[np.abs(x) > .02] ** 2)); x = np.tanh(x * 1.1) / 1.1
    x *= min(1, .89 / np.abs(x).max())
    p = f'{out}/{name}'; raw = (x * 32767).astype('<i2').tobytes()
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-f', 's16le', '-ar', str(SR), '-ac', '1', '-i', '-', '-b:a', '192k', p + '.mp3'], input=raw, check=True)
    X = np.abs(np.fft.rfft(x)); f = np.fft.rfftfreq(len(x), 1 / SR); print(name, f'{len(x)/SR:.2f}s peak {abs(x).max():.2f} centre {int((X*f).sum()/X.sum())}Hz')
d = .32; t = T(d); save('خطأ-1', sqr(440, t) * env(t, d))                                  # صفارة رقمية ثابتة
d = .30; t = T(d); save('خطأ-2', (saw(330, t) + saw(349, t)) * env(t, d))                    # نغمتين متنافرتين مع بعض: طنين رفض
d = .28; t = T(d); p = 620 - 260 * (t / d); save('خطأ-3', np.sign(np.sin(2 * np.pi * np.cumsum(p) / SR)) * .6 * env(t, d) + np.sin(2 * np.pi * np.cumsum(p) / SR) * .6 * env(t, d))  # ينزل نزلة سريعة
d = .38; t = T(d); save('خطأ-4', np.sin(2 * np.pi * 523 * t + 4 * np.exp(-t * 7) * np.sin(2 * np.pi * 740 * t)) * np.exp(-t * 7) * env(t, d))  # رنة معدنية رقمية
d = .20; t = T(d); save('خطأ-5', (sqr(880, t) + .7 * sqr(932, t)) * env(t, d, r=.03))        # قصير وأحدّ واحد
d = .34; t = T(d); save('خطأ-6', saw(233, t) * (1 + .5 * np.sin(2 * np.pi * 70 * t)) * env(t, d))  # أغلظ، مثل جهاز يرفض البطاقة

# على وصف رسالة وصلته: «نبضتان حادتان هابطتان، واضح أنه فاول». ph = نبضة تنزل من f0 إلى f1
def ph(f0, f1, d, kind='sqr', r=.025):
    t = T(d); c = 2 * np.pi * np.cumsum(f0 * (f1 / f0) ** (t / d)) / SR; n = range(1, 16, 2) if kind == 'sqr' else range(1, 13)
    return sum(np.sin(k * c) / k for k in n if f0 * k < 10000) * env(t, d, .003, r)
def two(a, b, gap): return np.concatenate([a, np.zeros(int(SR * gap)), b])
save('هابط-1', two(ph(880, 740, .10), ph(660, 494, .16), .035))                 # الثانية أوطى وأطول
save('هابط-2', two(ph(1175, 880, .08), ph(880, 587, .12), .03))                 # أحدّ وأقصر
save('هابط-3', two(ph(622, 523, .12, 'saw'), ph(466, 330, .20, 'saw'), .035))   # أغلظ
save('هابط-4', two(ph(988, 784, .09), ph(988, 622, .15), .04))                  # نفس البداية مرتين
save('هابط-5', ph(988, 494, .22))                                               # نبضة وحدة
save('هابط-6', ph(740, 311, .26, 'saw'))                                        # نبضة وحدة أغلظ

# على الجزء الأول من التسجيل اللي أرسله (رسالة صديقه): نبضة وحدة 0.32 ث، تنزل من 320 إلى 100 هرتز بخط مستقيم،
# موجة مربعة + ضعف التردد بـ0.29 (مقاسة من التسجيل، ومصنوعة عندنا من جديد)
def ref(f0, f1, d=.32, a=.018, r=.018):
    t = T(d); c = 2 * np.pi * np.cumsum(f0 + (f1 - f0) * t / d) / SR
    return (sum(np.sin(n * c) / n for n in range(1, 40, 2)) + .29 * np.sin(2 * c)) * env(t, d, a, r)
save('فاول-نفسه', ref(320, 100))
save('فاول-أحد', ref(480, 170, .30))
