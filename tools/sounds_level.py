#!/usr/bin/env python3
"""مستوى صوت موحّد لكل أصوات التطبيق (مثل البلوت).

يقيس «المستوى المسموع» لكل ملف (متوسط القوة في الأجزاء اللي فيها صوت، بدون السكوت)،
ويعدّل كل ملف لنفس المستوى، مع حد أعلى يمنع التشويه. أي صوت جديد: شغّل السكربت بعد ما تضيفه.

  python3 tools/sounds_level.py measure            # يطبع مستوى كل ملف
  python3 tools/sounds_level.py apply [ملفات...]    # يعدّل (كل الملفات لو ما حددت) في الأندرويد والآيفون
"""
import os, subprocess, sys, statistics
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIRS = [os.path.join(ROOT, 'android/app/src/main/assets/sounds'), os.path.join(ROOT, 'ios/Majlisk/Media/sounds')]
# المستوى المرجعي: متوسط أصوات البلوت (ديسيبل)
TARGET = -22.0  # قديم: لا تستخدم apply (يخفض أصوات البلوت). الطريقة الحالية: رفع القمة لـ-1 بدون ضغط
PEAK = -1.0  # أعلى قمة مسموحة
SR = 44100

def pcm(path):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-ac', '1', '-ar', str(SR), '-f', 's16le', '-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, dtype=np.int16).astype(np.float64) / 32768.0

def level(path):
    """متوسط القوة (dB) في نوافذ ٥٠ مللي ثانية اللي فيها صوت (أعلى من -50 وأعلى من القمة بـ-30)"""
    y = pcm(path)
    if len(y) == 0: return None, None
    w = int(SR * 0.05)
    n = max(1, len(y) // w)
    fr = y[: n * w].reshape(n, w) if len(y) >= w else y.reshape(1, -1)
    rms = np.sqrt(np.mean(fr ** 2, axis=1) + 1e-12)
    db = 20 * np.log10(rms)
    peak = 20 * np.log10(np.max(np.abs(y)) + 1e-12)
    act = db[(db > -50) & (db > db.max() - 30)]
    if len(act) == 0: return None, peak
    return 10 * np.log10(np.mean(10 ** (act / 10))), peak

def apply(path):
    lv, pk = level(path)
    if lv is None: return f'{os.path.basename(path)}: سكوت، تجاوزته'
    g = TARGET - lv
    if abs(g) < 0.5: return f'{os.path.basename(path)}: {lv:.1f} (ما يحتاج)'
    tmp = path + '.tmp.mp3'
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', path, '-af', f'volume={g:.2f}dB,alimiter=limit={10 ** (PEAK / 20):.3f}:level=disabled',
                    '-ar', str(SR), '-b:a', '128k', tmp], check=True)
    os.replace(tmp, path)
    return f'{os.path.basename(path)}: {lv:.1f} → {level(path)[0]:.1f}'

if __name__ == '__main__':
    cmd = sys.argv[1] if len(sys.argv) > 1 else 'measure'
    names = sys.argv[2:]
    for d in DIRS:
        files = sorted(f for f in os.listdir(d) if f.endswith('.mp3') and (not names or f in names or f[:-4] in names))
        for f in files:
            p = os.path.join(d, f)
            if cmd == 'apply': print(os.path.basename(d.rstrip('/').split('/')[-3]), apply(p))
            else:
                lv, pk = level(p); print(f'{f}\t{lv if lv is None else round(lv, 1)}\t{round(pk, 1)}')
        if cmd == 'measure': break
