#!/usr/bin/env python3
"""Cut the downloaded bowling recordings (sounds/originals, not in git) into a small sound bank.

Output: sounds/bank/*.wav, 48 kHz 24-bit.
  - One-shots and loops are MONO: the game places them in 3D itself (tools/audio.py, later the app's
    spatial audio), so the recording must not carry its own left/right.
  - The room ambience stays STEREO: it surrounds the player and is not a point source.

Sources (Freesound ids, see sounds/originals):
  766870 ball roll loop, 108273 ball rumble, 441862 rolling thunder, 441856 ball strikes pins,
  766871 strike hard, 446366 full bowling session, 870831 distant hits, 684422 room machine + pins,
  675332 pinsetter machine.

Usage: python3 tools/cut_sounds.py   (needs ffmpeg, numpy, scipy)
"""
import os
import subprocess
import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt

SR = 48000
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
SRC = os.path.join(ROOT, 'sounds', 'originals')
OUT = os.path.join(ROOT, 'sounds', 'bank')


def load(fid, stereo=False):
    path = next(os.path.join(SRC, f) for f in os.listdir(SRC) if f.startswith(fid))
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-ac', '2' if stereo else '1', '-ar', str(SR),
                          '-f', 'f32le', '-'], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, np.float32).astype(np.float64)
    return x.reshape(-1, 2) if stereo else x


def seg(x, t0, dur):
    return x[int(t0 * SR): int((t0 + dur) * SR)].copy()


def fade(x, fin=0.004, fout=0.25):
    a, b = int(fin * SR), int(fout * SR)
    env = np.ones(len(x))
    if a:
        env[:a] = np.linspace(0, 1, a)
    if b:
        env[-b:] = np.minimum(env[-b:], np.linspace(1, 0, b) ** 2)
    return x * (env[:, None] if x.ndim == 2 else env)


def onset(x, t_guess, look=0.15):
    """Snap to the real start of the hit near t_guess (first sample above 30% of the local peak)."""
    a = max(int((t_guess - look) * SR), 0)
    w = np.abs(x[a: a + int(2 * look * SR)])
    k = np.argmax(w > 0.3 * w.max())
    return (a + k) / SR - 0.003


def hp(x, f=35):
    return sosfilt(butter(2, f, 'high', fs=SR, output='sos'), x, axis=0)


def peak_norm(x, db=-1.0):
    return x / (np.max(np.abs(x)) + 1e-12) * 10 ** (db / 20)


def rms_norm(x, db):
    return x / (np.sqrt(np.mean(x ** 2)) + 1e-12) * 10 ** (db / 20)


def loop(x, xf=0.25):
    """Seamless loop: crossfade the tail into the head (equal power)."""
    n = int(xf * SR)
    head, body, tail = x[:n], x[n:-n], x[-n:]
    t = np.linspace(0, np.pi / 2, n)
    if x.ndim == 2:
        t = t[:, None]
    blend = tail * np.cos(t) + head * np.sin(t)
    return np.concatenate([body, blend])


def save(name, x):
    os.makedirs(OUT, exist_ok=True)
    pcm = np.clip(x, -1, 1)
    pcm = (pcm * (2 ** 31 - 1)).astype(np.int32)  # 32-bit container, ffmpeg turns it into 24-bit
    tmp = os.path.join(OUT, name + '.tmp.wav')
    wavfile.write(tmp, SR, pcm)
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', tmp, '-c:a', 'pcm_s24le', os.path.join(OUT, name + '.wav')], check=True)
    os.remove(tmp)
    print(f'{name:22s} {len(x) / SR:5.2f}s {"stereo" if x.ndim == 2 else "mono"}')


def one_shot(x, t, dur, fout=0.35):
    t0 = onset(x, t)
    return peak_norm(fade(hp(seg(x, t0, dur)), fout=fout))


def main():
    # --- rolling: loops the game plays at a rate that follows the ball speed ---
    roll = load('766870')
    save('roll_loop', rms_norm(loop(hp(seg(roll, 1.0, 2.75))), -20))
    rumble = load('108273')
    save('roll_rumble_loop', rms_norm(loop(hp(seg(rumble, 24.4, 6.2), 30)), -20))
    thunder = load('441862')
    save('roll_close', peak_norm(fade(hp(thunder), fout=0.5)))  # ball passing close to the bowler

    # --- release: the ball landing on the lane ---
    save('ball_drop_1', one_shot(roll, 0.2, 0.7, fout=0.3))
    session = load('446366')
    for i, t in enumerate((26.95, 29.63, 102.31), 2):
        save(f'ball_drop_{i}', one_shot(session, t, 0.6, fout=0.3))

    # --- ball into the pins (picked by strength: strike > hit) ---
    save('strike_1', one_shot(load('766871'), 0.21, 1.45, fout=0.5))
    pins = load('441856')
    save('strike_2', one_shot(pins, 0.85, 2.7, fout=0.8))
    for i, t in enumerate((6.94, 12.60, 47.66, 85.36), 3):
        save(f'strike_{i}', one_shot(session, t, 2.4, fout=0.8))
    for i, t in enumerate((9.14, 21.10, 32.04), 1):
        save(f'hit_{i}', one_shot(load('870831'), t, 1.8, fout=0.6))

    # --- pins knocking each other / falling on the deck (short, bright) ---
    room = load('684422')
    for i, t in enumerate((3.75, 7.79, 17.67, 25.85, 54.02), 1):
        save(f'pins_{i}', one_shot(room, t, 0.9, fout=0.4))

    # --- pinsetter sweeping and setting the rack ---
    save('pinsetter', peak_norm(fade(hp(seg(load('675332'), 0.7, 9.0)), fin=0.02, fout=1.5), -3))

    # --- room ambience (stereo, other lanes far away), loops under the game ---
    amb = load('684422', stereo=True)
    save('ambience_loop', rms_norm(loop(hp(seg(amb, 112.0, 24.0)), xf=1.5), -30))
    sess = load('446366', stereo=True)
    save('ambience_busy_loop', rms_norm(loop(hp(seg(sess, 186.0, 21.0)), xf=1.5), -30))


if __name__ == '__main__':
    main()
