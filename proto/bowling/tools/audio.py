#!/usr/bin/env python3
"""Synthesize a spatial (binaural-style) soundtrack for a simulated throw.

Input: <name>.events.txt written by `bowl video` (ball track + contact events).
Output: <name>.wav (stereo 48 kHz) aligned with the rendered clips.

Spatialization: listener at the bowler's position facing the pins.
Each source gets interaural time difference, interaural level difference with
head-shadow low-pass on the far ear, distance attenuation and a shared room reverb.
"""
import sys
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve

SR = 48000
WIDEN = 4.0
rng = np.random.default_rng(7)

# Real recordings cut by tools/cut_sounds.py (sounds/bank). NOBANK=1 keeps the old synthesized sounds.
import os
from scipy.io import wavfile
BANK_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'sounds', 'bank')
BANK = {}
if not os.environ.get('NOBANK') and os.path.isdir(BANK_DIR):
    for f in sorted(os.listdir(BANK_DIR)):
        if f.endswith('.wav'):
            sr_, x_ = wavfile.read(os.path.join(BANK_DIR, f))
            x_ = x_.astype(np.float64) / (2 ** 31 if x_.dtype == np.int32 else 2 ** 15 if x_.dtype == np.int16 else 1)
            BANK[f[:-4]] = x_


def bank(prefix):
    """A random take of one sound (strike_1..6 -> 'strike'), so repeated hits never sound identical."""
    keys = [k for k in BANK if k == prefix or (k.startswith(prefix + '_') and k[len(prefix) + 1:].isdigit())]
    return BANK[keys[rng.integers(len(keys))]].copy() if keys else None


def looped(x, rate):
    """Play a loop with a varying rate (per output sample): pitch and pace follow the ball speed."""
    ph = np.cumsum(rate) % len(x)
    i = ph.astype(int)
    f = ph - i
    return x[i] * (1 - f) + x[(i + 1) % len(x)] * f


def load(path):
    roll, ev = [], []
    for line in open(path):
        if line.startswith('R '):
            roll.append([float(x) for x in line.split()[1:]])
        elif line.startswith('E '):
            p = line.split()[1:]
            ev.append((float(p[0]), int(p[1]), float(p[2]), float(p[3]), float(p[4]), float(p[5])))
    return np.array(roll), ev


def spatial_gains(pos, listener):
    """pos: (N,3). Returns per-sample (gL, gR, delayL, delayR, shadowL, shadowR)."""
    d = pos - listener
    # game-audio widening: the lane is narrow, so lateral offsets are exaggerated
    d = d * np.array([WIDEN, 1.0, 1.0])
    dist = np.maximum(np.linalg.norm(d, axis=1), 0.3)
    az = np.arctan2(d[:, 0], d[:, 2])  # +x is the listener's left (facing +z)
    s = np.sin(az)
    att = 1.0 / (1.0 + 0.12 * dist)
    # level difference ~ up to 8 dB
    gl = att * (1.0 + 0.8 * s) / 1.8
    gr = att * (1.0 - 0.8 * s) / 1.8
    itd = 0.00066 * s  # seconds, left ear leads when s > 0
    dl = np.maximum(-itd, 0)
    dr = np.maximum(itd, 0)
    return gl, gr, dl, dr, dist, s


def place(out, sig, t0, pos, listener, gain=1.0):
    """Mix a short one-shot at a fixed position."""
    gl, gr, dl, dr, dist, s = spatial_gains(np.array([pos]), listener)
    shadow_cut = 2500 + 9000 * (1 - abs(s[0]))
    far = sosfilt(butter(2, shadow_cut, 'low', fs=SR, output='sos'), sig)
    left = far if s[0] < 0 else sig
    right = far if s[0] > 0 else sig
    i0 = int(t0 * SR)
    for ch, x, g, dly in ((0, left, gl[0], dl[0]), (1, right, gr[0], dr[0])):
        k = i0 + int(dly * SR)
        if k < 0:
            continue
        n = min(len(x), out.shape[0] - k)
        if n > 0:
            out[k:k + n, ch] += x[:n] * g * gain


def modal(freqs, decays, amps, dur, click=0.0):
    t = np.arange(int(dur * SR)) / SR
    y = np.zeros_like(t)
    for f, d, a in zip(freqs, decays, amps):
        f *= 1 + rng.normal(0, 0.02)
        y += a * np.sin(2 * np.pi * f * t + rng.uniform(0, 6.28)) * np.exp(-t / d)
    if click > 0:
        n = int(0.004 * SR)
        y[:n] += click * rng.normal(0, 1, n) * np.linspace(1, 0, n)
    return y


def pin_hit(strength):
    base = [640, 1210, 1830, 2950, 4300]
    return modal(base, [0.18, 0.12, 0.08, 0.05, 0.03], [1.0, 0.7, 0.5, 0.35, 0.2], 0.6, click=0.6) * strength


def ball_pin(strength):
    thump = modal([95, 160, 240], [0.12, 0.08, 0.05], [1.0, 0.6, 0.3], 0.6)
    return (thump * 1.3 + pin_hit(1.0) * 1.1) * strength


def pin_floor(strength):
    return modal([210, 380, 720, 1500], [0.08, 0.06, 0.04, 0.02], [1.0, 0.6, 0.4, 0.25], 0.35, click=0.4) * strength


def wall_knock(strength):
    return modal([150, 310, 520, 900], [0.15, 0.1, 0.06, 0.04], [1.0, 0.7, 0.4, 0.2], 0.5, click=0.3) * strength


def roll_track(roll, listener, dur):
    """Continuous rolling rumble following the ball."""
    n = int(dur * SR)
    t_ev = roll[:, 0]
    t = np.arange(n) / SR
    px = np.interp(t, t_ev, roll[:, 1])
    py = np.interp(t, t_ev, roll[:, 2])
    pz = np.interp(t, t_ev, roll[:, 3])
    sp = np.interp(t, t_ev, roll[:, 4])
    on = np.interp(t, t_ev, np.maximum(roll[:, 5], roll[:, 6] * 0.8))
    gut = np.interp(t, t_ev, roll[:, 6])
    noise = rng.normal(0, 1, n)
    low = sosfilt(butter(4, [40, 260], 'band', fs=SR, output='sos'), noise)
    mid = sosfilt(butter(2, [300, 1400], 'band', fs=SR, output='sos'), noise)
    hiss = sosfilt(butter(2, [2000, 6000], 'band', fs=SR, output='sos'), rng.normal(0, 1, n))
    # dry back end is grittier: more mid content after ~12 m
    grit = np.clip((pz - 10) / 5, 0, 1)
    # thump from the finger holes once per revolution (~5 rev/s)
    rev = np.cumsum(sp / (2 * np.pi * 0.1085)) / SR
    holes = 1 + 0.25 * np.maximum(np.sin(2 * np.pi * rev), 0) ** 8
    sig = (low * 1.0 + mid * (0.18 + 0.35 * grit) + hiss * 0.04) * holes
    if 'roll_loop' in BANK:
        # recorded roll: the lane loop for the texture, the rumble loop for the weight, both sped up/slowed
        # with the ball; the dry back end gets a little more of the brighter loop
        rate = np.clip(sp / 8.0, 0.55, 1.35)
        lane = looped(BANK['roll_loop'], rate)
        rum = looped(BANK['roll_rumble_loop'], rate * 0.9)
        sig = (lane * (0.8 + 0.4 * grit) + rum * 0.7) * 0.35 * holes
    sig = sig * np.clip(sp / 8.0, 0, 1.2) * on
    # gutter: metallic hollow roll
    gsrc = sig if 'roll_loop' in BANK else noise
    gsig = sosfilt(butter(2, [500, 900], 'band', fs=SR, output='sos'), gsrc) * gut * np.clip(sp / 8, 0, 1) * (2.0 if 'roll_loop' in BANK else 0.6)
    sig = sig + gsig
    pos = np.stack([px, py, pz], 1)
    gl, gr, dl, dr, dist, s = spatial_gains(pos, listener)
    out = np.zeros((n, 2))
    # per-sample fractional delay via interpolation
    idx = np.arange(n)
    for ch, g, dly, side in ((0, gl, dl, -1), (1, gr, dr, 1)):
        src = idx - dly * SR
        x = np.interp(src, idx, sig, left=0, right=0)
        # head shadow: blend towards a low-passed copy when the source is on the other side
        lp = sosfilt(butter(2, 2200, 'low', fs=SR, output='sos'), x)
        far = np.clip(side * s, 0, 1)
        out[:, ch] = (x * (1 - far) + lp * far) * g
    return out * 2.2


def reverb(x, rt=1.2, mix=0.14):
    n = int(rt * SR)
    t = np.arange(n) / SR
    ir = np.stack([rng.normal(0, 1, n), rng.normal(0, 1, n)], 1) * np.exp(-6.9 * t / rt)[:, None]
    ir = np.stack([sosfilt(butter(2, 4500, 'low', fs=SR, output='sos'), ir[:, c]) for c in range(2)], 1)
    ir[: int(0.012 * SR)] = 0  # pre-delay
    wet = np.stack([fftconvolve(x[:, c], ir[:, c])[: len(x)] for c in range(2)], 1)
    wet /= np.max(np.abs(wet)) + 1e-9
    dry_peak = np.max(np.abs(x)) + 1e-9
    return x + wet * dry_peak * mix


def sim_track(roll, ev, listener, dur):
    out = roll_track(roll, listener, dur)
    if BANK:
        return bank_events(out, ev, listener, dur)
    for (t, kind, x, y, z, v) in ev:
        if t >= dur:
            continue
        st = min(v / 4.0, 1.5) ** 0.8
        if kind == 0:
            sig = ball_pin(st)
        elif kind == 1:
            sig = pin_hit(st) * 0.8
        elif kind == 2:
            sig = pin_floor(st) * 0.7
        elif kind == 3:
            sig = wall_knock(st) * 0.8
        else:
            sig = wall_knock(st) * 0.3
        place(out, sig, t, (x, y, z), listener)
    return out


def grain(x, n_ms):
    """Just the attack of a recorded pin sound, for the many small pin-on-pin knocks."""
    n = int(n_ms / 1000 * SR)
    g = x[:n].copy()
    g[-n // 2:] *= np.linspace(1, 0, n - n // 2) ** 2
    return g


def bank_events(out, ev, listener, dur):
    """Recorded sounds placed in 3D at each physics contact (same ears/distance/room as the synth)."""
    lane_t = [e for e in ev if e[1] == 4]
    if lane_t:
        t, _, x, y, z, v = lane_t[0]
        place(out, bank('ball_drop') * 0.5, t, (x, y, z), listener)
    first = [e for e in ev if e[1] == 0]
    if first:
        t0 = first[0][0]
        # how hard the ball went in: the first 0.3 s of ball-pin contacts
        power = sum(e[5] for e in first if e[0] - t0 < 0.3)
        knocked = len({round(e[4], 1) for e in ev if e[1] in (1, 2) and e[0] - t0 < 1.5})
        x = np.mean([e[2] for e in first[:3]]); z = np.mean([e[4] for e in first[:3]])
        crash = bank('strike') if power > 9 or knocked > 6 else bank('hit')
        place(out, crash * 2.5 * min(0.55 + power / 25, 1.1), t0 - 0.004, (x, 0.2, z + 0.4), listener)
        # the rack spreads the crash: a softer copy from each side of the pin deck
        for side in (-0.35, 0.35):
            place(out, bank('pins') * 0.35, t0 + 0.03 + rng.uniform(0, 0.04), (side, 0.2, z + 0.6), listener)
        # the pinsetter sweeps and resets the rack after the pins settle
        if 'pinsetter' in BANK and t0 + 3.0 < dur:
            place(out, BANK['pinsetter'] * 0.35, t0 + 3.0, (0.0, 0.9, 19.6), listener)
    last = -1.0
    for (t, kind, x, y, z, v) in ev:
        if t >= dur or kind in (0, 4):
            continue
        st = min(v / 4.0, 1.5) ** 0.8
        if kind == 1:
            if t - last < 0.025:  # dense pile-ups: one knock every 25 ms is plenty under the crash
                continue
            last = t
            place(out, grain(bank('pins'), 120) * st * 0.35, t, (x, y, z), listener)
        elif kind == 2:
            g = sosfilt(butter(2, 2500, 'low', fs=SR, output='sos'), grain(bank('pins'), 200))
            place(out, g * st * 0.3, t, (x, y, z), listener)
        else:
            place(out, wall_knock(st) * (0.5 if kind == 3 else 0.2), t, (x, y, z), listener)
    return out


def ambience(n):
    """Stereo room bed (other lanes, far away): surrounds the player, not placed at a point."""
    a = BANK.get('ambience_loop')
    if a is None:
        return np.zeros((n, 2))
    reps = int(np.ceil(n / len(a)))
    return np.tile(a, (reps, 1))[:n]


def main(name):
    roll, ev = load(name + '.events.txt')
    impact = next((e[0] for e in ev if e[1] == 0), 2.3)
    simdur = roll[-1, 0]
    bowler = np.array([0.0, 1.5, -1.0])
    replay_listener = np.array([0.45, 0.2, 16.9])
    real = reverb(sim_track(roll, ev, bowler, simdur))
    real /= np.max(np.abs(real)) + 1e-9
    rep = reverb(sim_track(roll, ev, replay_listener, simdur), rt=1.6, mix=0.3)
    rep /= np.max(np.abs(rep)) + 1e-9

    def seg(track, start, dur, rate=1.0):
        n = int(round(dur * SR))
        src = start * SR + np.arange(n) * rate
        idx = np.arange(track.shape[0])
        return np.stack([np.interp(src, idx, track[:, c], left=0, right=0) for c in range(2)], 1)

    # must match throwClips() in main.cpp
    follow = impact + 0.1
    import os
    if os.environ.get('SPINCAM'):
        t1 = min(0.9, impact * 0.35)
        t2 = impact - 0.25 - t1
        parts = [
            seg(real, 0.0, t1),
            seg(real, t1, t2 / 0.45, 0.45),
            seg(rep, impact - 0.25, 0.25 / 0.45 + 2.4, 0.45) * 1.1,
            seg(real, impact + 2.0, 1.6),
        ]
    else: parts = [
        seg(real, 0.0, follow),
        seg(real, follow, 2.4),
        seg(rep, impact - 0.35, 4.2, 0.3) * 1.1,  # slow motion: pitched down
            seg(real, impact + 2.6, 1.6),
        ]
    # motion aim phase (phone tilt moves the held ball): a soft rumble that follows the ball between the ears
    aim = [tuple(map(float, l.split()[1:])) for l in open(name + '.events.txt') if l.startswith('A ')]
    mline = [float(l.split()[1]) for l in open(name + '.events.txt') if l.startswith('M ')]
    if aim and mline:
        adur = mline[0]
        n = int(round(adur * SR))
        t = np.arange(n) / SR
        at = np.array([a[0] for a in aim]); ax = np.array([a[1] for a in aim])
        x = np.interp(t, at, ax, right=ax[-1])
        vel = np.abs(np.gradient(x) * SR)
        sw = np.clip((t - (adur - 0.9)) / 0.9, 0, 1)          # swing at the end: whoosh
        noise = rng.normal(0, 1, n)
        hum = sosfilt(butter(2, [60, 220], 'band', fs=SR, output='sos'), noise)
        slide = sosfilt(butter(2, [250, 1200], 'band', fs=SR, output='sos'), rng.normal(0, 1, n))
        whoosh = sosfilt(butter(2, [400, 2500], 'band', fs=SR, output='sos'), rng.normal(0, 1, n)) * np.sin(sw * np.pi) ** 2
        sig = hum * 0.35 + slide * np.clip(vel / 0.5, 0, 1) * 0.9 + whoosh * 0.8
        pos = np.stack([x, np.full(n, 0.6), np.full(n, 0.25)], 1)
        gl, gr, dl, dr, dist, ss = spatial_gains(pos, np.array([0.0, 1.5, -0.6]))
        a = np.stack([sig * gl, sig * gr], 1) * 2.2
        a /= np.max(np.abs(a)) + 1e-9
        parts.insert(0, a * 0.55)
    # gentle fades at cuts
    for p in parts:
        f = int(0.03 * SR)
        p[:f] *= np.linspace(0, 1, f)[:, None]
        p[-f:] *= np.linspace(1, 0, f)[:, None]
    mix = np.concatenate(parts)
    if BANK:
        mix = mix + ambience(len(mix)) * 0.6
    # soft limiter so the rolling sound stays present next to the crash
    mix = np.tanh(mix * 2.2) / np.tanh(2.2)
    mix *= 0.9
    pcm = (mix * 32767).astype(np.int16)
    import wave
    with wave.open(name + '.wav', 'wb') as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    print('wrote', name + '.wav', len(mix) / SR, 's, impact', impact)


if __name__ == '__main__':
    main(sys.argv[1])
