"""An original score for the trailer, following its moods (all synthesized).

0-4.4 calm forest (soft pad, a few plucked notes, a breathy flute) · 4.4-13.4 the ride (taiko groove, plucked ostinato)
· 13.4-24.6 playful sparring (bouncy plucks, hits on the impacts) · 24.6-29.2 the dust: suspense, almost nothing ·
29.2-46.4 full energy · 46.4-51.6 happy, major · 51.6 everything stops · tense drone, heartbeat · 55.7 Azula: a dark hit,
accelerating drums · 60.2 slow motion: the bottom drops out · 62.6 Aang: an airy rising choir · 66.4 the awakening.
"""
from __future__ import annotations

import numpy as np

from synth import (SR, bp, brown, env_adsr, env_exp, env_points, fade, hp, lp, n, norm, osc, pan, pink, place, reverb,
                   soft_clip, stereo, sweep_lp, t_axis, white)

BPM = 108
BEAT = 60 / BPM


def midi(m):
    return 440.0 * 2 ** ((m - 69) / 12)


# D minor pentatonic & D major pentatonic note sets (MIDI)
DMIN = [62, 65, 67, 69, 72, 74, 77, 79, 81]
DMAJ = [62, 64, 66, 69, 71, 74, 76, 78, 81]


# ------------------------------------------------------------------------------------------------ instruments

def pluck(freq, dur=1.2, bright=0.6, seed=0):
    """Karplus-Strong string, a bit like a guzheng."""
    rng = np.random.default_rng(seed)
    N = n(dur)
    L = max(2, int(SR / freq))
    buf = rng.uniform(-1, 1, L)
    buf = lp(buf, 2000 + 6000 * bright)
    out = np.zeros(N)
    damp = 0.996 - (1 - bright) * 0.004
    i = 0
    prev = 0.0
    # vectorised in blocks of L
    while i < N:
        k = min(L, N - i)
        out[i:i + k] = buf[:k]
        nb = damp * 0.5 * (buf + np.roll(buf, 1))
        buf = nb
        i += k
    out *= env_exp(dur, dur * 0.45, 0.001)
    # slight pitch bend at the attack, like a pressed string
    return out


def flute(freq, dur, seed=1):
    t = t_axis(dur)
    vib = 1 + 0.006 * np.sin(2 * np.pi * 5.2 * t) * np.clip(t / 0.3, 0, 1)
    tone = osc(dur, freq * vib) + 0.18 * osc(dur, 2 * freq * vib) + 0.06 * osc(dur, 3 * freq * vib)
    breath = bp(white(dur, np.random.default_rng(seed)), freq * 0.8, freq * 3) * 0.12
    return (tone + breath) * env_adsr(dur, 0.08, 0.1, 0.8, 0.25)


def pad(freqs, dur, cutoff=1400, seed=2):
    x = np.zeros(n(dur))
    for k, f in enumerate(freqs):
        for d in (-0.06, 0.06):
            x += osc(dur, f * (1 + d / 12), kind="saw", phase=k * 1.7 + d * 10)
    x = lp(x, cutoff, 2)
    return x / (len(freqs) * 2) * env_adsr(dur, 0.6, 0.3, 0.85, 0.8)


def bass(freq, dur):
    x = osc(dur, freq) + 0.35 * osc(dur, freq, kind="saw")
    return lp(x, 500) * env_adsr(dur, 0.005, 0.12, 0.6, 0.08)


def taiko(pitch=1.0, dur=0.9, seed=3, gain=1.0):
    b = osc(dur, 120 * pitch, 55 * pitch) * env_exp(dur, 0.22, 0.001)
    sk = lp(white(dur, np.random.default_rng(seed)), 1800) * env_exp(dur, 0.025, 0.0005) * 0.6
    return soft_clip((b + sk) * gain, 1.3)


def rim(seed=4):
    dur = 0.12
    return (bp(white(dur, np.random.default_rng(seed)), 1800, 6000) * env_exp(dur, 0.012) + osc(dur, 900) * env_exp(dur, 0.01) * 0.4)


def shaker(seed=5):
    dur = 0.09
    return hp(white(dur, np.random.default_rng(seed)), 5000) * env_points(dur, [(0, 0), (0.015, 1), (0.09, 0)])


def woodblock(freq=800):
    dur = 0.15
    return osc(dur, freq) * env_exp(dur, 0.03, 0.001) + osc(dur, freq * 2.7) * env_exp(dur, 0.012) * 0.3


def choir(freqs, dur, vowel="ah", seed=6):
    formants = {"ah": [(800, 1.0), (1150, 0.5), (2900, 0.25)], "oo": [(350, 1.0), (600, 0.4), (2700, 0.1)]}[vowel]
    src = np.zeros(n(dur))
    t = t_axis(dur)
    for k, f in enumerate(freqs):
        for d in (-0.08, 0.0, 0.08):
            vib = 1 + 0.004 * np.sin(2 * np.pi * (4.8 + k * 0.3) * t + d * 20)
            src += osc(dur, f * (1 + d / 12) * vib, kind="saw")
    out = np.zeros_like(src)
    for fc, g in formants:
        out += bp(src, fc * 0.85, fc * 1.15) * g
    return out / (len(freqs) * 3) * 3.0


def string_drone(freqs, dur):
    x = np.zeros(n(dur))
    t = t_axis(dur)
    for k, f in enumerate(freqs):
        for d in (-0.1, 0.1):
            x += osc(dur, f * (1 + d / 12) * (1 + 0.003 * np.sin(2 * np.pi * 0.3 * t + k)), kind="saw")
    return lp(x, 700) / (2 * len(freqs))


def riser(dur, seed=7):
    x = sweep_lp(white(dur, np.random.default_rng(seed)), 300, 9000) * env_points(dur, [(0, 0), (dur, 1)]) ** 2
    tone = osc(dur, 110, 440, "saw") * env_points(dur, [(0, 0), (dur, 1)]) ** 3 * 0.25
    return lp(tone, 3000) + x * 0.5


# ------------------------------------------------------------------------------------------------ the score

def score(cues, total):
    S = np.zeros((n(total), 2))
    R = lambda name: cues[name]["real"]

    def put(x, at, g=1.0, p=0.0):
        place(S, pan(x, p) if x.ndim == 1 else x, at, g)

    def grid(t0, t1, sub=4):
        """Beat grid times between t0 and t1 aligned to t0."""
        k = 0
        out = []
        while True:
            t = t0 + k * BEAT / sub
            if t >= t1:
                return out
            out.append((t, k))
            k += 1

    # --- 0: calm forest
    put(pad([midi(50), midi(57), midi(62), midi(64)], 6.0, 900) * 0.32, 0.0)
    for t, m in [(0.6, 74), (1.5, 78), (2.2, 76), (3.3, 81), (4.0, 78)]:
        put(pluck(midi(m), 2.2, 0.5, int(t * 10)) * 0.22, t, p=0.3 * np.sin(m))
    put(flute(midi(81), 1.4) * 0.12, 1.0, p=-0.2)
    put(flute(midi(78), 1.6) * 0.1, 2.6, p=-0.2)
    put(riser(1.0) * 0.25, R("toph_pass") - 1.0)

    # --- the ride: taiko groove + plucked ostinato in D minor pentatonic
    t0 = R("toph_pass")
    t1 = 13.4
    put(taiko(0.8, 1.4, gain=1.4) * 0.9, t0, p=0.0)
    ost = [62, 69, 72, 69, 67, 69, 74, 72]
    for t, k in grid(t0, t1, 2):
        m = ost[k % len(ost)]
        put(pluck(midi(m), 0.6, 0.75, k) * 0.2, t, p=0.25 if k % 2 else -0.25)
        if k % 4 == 0:
            put(bass(midi(38), BEAT * 1.8) * 0.35, t)
    for t, k in grid(t0, t1, 1):
        put(taiko(1.0 if k % 2 == 0 else 1.25, 0.8, k, 0.9) * (0.75 if k % 4 == 0 else 0.45), t, p=-0.1)
    for t, k in grid(t0, t1, 4):
        put(shaker(k) * 0.08, t, p=0.4)
    for t, m in [(t0 + 1.0, 81), (t0 + 2.2, 79), (t0 + 3.3, 77), (t0 + 4.4, 81), (t0 + 5.5, 84), (t0 + 6.6, 81)]:
        put(flute(midi(m), 1.0) * 0.1, t, p=-0.3)

    # --- sparring: bouncy and playful with a little bite
    t0 = 13.4
    t1 = R("toph_dust")
    ost2 = [62, 65, 67, 69, 67, 65, 62, 60]
    for t, k in grid(t0, t1, 2):
        put(pluck(midi(ost2[k % 8] + (12 if k % 16 >= 8 else 0)), 0.45, 0.8, 100 + k) * 0.17, t, p=0.3 if k % 2 else -0.3)
        if k % 2 == 0:
            put(bass(midi(38 if (k // 8) % 2 == 0 else 41), BEAT * 0.9) * 0.3, t)
    for t, k in grid(t0, t1, 1):
        if k % 2 == 1:
            put(rim(k) * 0.14, t, p=0.2)
        put(taiko(1.1, 0.6, k, 0.7) * (0.5 if k % 2 == 0 else 0.25), t)
    for name in ("toph_hit", "boulder1_miss", "whip_splash"):
        put(taiko(0.7, 1.5, 9, 1.4) * 0.8, R(name))
    put(pad([midi(50), midi(57), midi(60), midi(65)], t1 - t0, 1100) * 0.18, t0)

    # --- the dust: suspense
    t0 = R("toph_dust")
    t1 = R("aang_blast")
    put(string_drone([midi(38), midi(45)], t1 - t0 + 0.5) * 0.35 * np.linspace(0.3, 1, n(t1 - t0 + 0.5))[:, None].ravel(), t0)
    for t, k in grid(t0 + 1.0, t1, 2):
        put(woodblock(1200 if k % 4 else 900) * 0.06, t, p=0.5 if k % 2 else -0.5)
    put(riser(1.4) * 0.3, t1 - 1.4)

    # --- full energy
    t0 = R("aang_blast")
    t1 = 46.3
    put(taiko(0.6, 2.0, 11, 1.6) * 1.0, t0)
    ost3 = [62, 69, 72, 74, 72, 69, 67, 69, 62, 69, 72, 77, 76, 74, 72, 69]
    for t, k in grid(t0, t1, 2):
        put(pluck(midi(ost3[k % 16]), 0.5, 0.85, 200 + k) * 0.19, t, p=0.3 if k % 2 else -0.3)
        if k % 2 == 0:
            put(bass(midi([38, 38, 41, 43][(k // 8) % 4]), BEAT * 0.9) * 0.34, t)
    for t, k in grid(t0, t1, 1):
        put(taiko(1.0 if k % 2 == 0 else 1.3, 0.7, 300 + k, 0.9) * (0.65 if k % 4 == 0 else 0.35), t)
        if k % 2 == 1:
            put(rim(k) * 0.16, t, p=-0.2)
    for t, k in grid(t0, t1, 4):
        put(shaker(400 + k) * 0.07, t, p=0.4)
    for t, m in zip(np.arange(t0 + 2.0, t1 - 2, 1.1), [81, 84, 86, 84, 81, 79, 77, 79, 81, 84, 86, 89, 86, 84]):
        put(flute(midi(m), 0.9) * 0.09, t, p=-0.25)
    put(pad([midi(50), midi(57), midi(62), midi(65)], t1 - t0, 1300) * 0.16, t0)
    for name in ("aang_jump", "wall_up", "boulder2_throw", "freeze_ice", "zuko_kick"):
        put(taiko(0.75, 1.2, 12, 1.3) * 0.7, R(name))
    # comedic beat at Aang's fall: drums stop, one pluck
    fall = R("aang_fall")
    S[n(fall + 0.05):n(fall + 1.0)] *= np.linspace(1, 0.15, n(0.95))[:, None]
    S[n(fall + 1.0):n(t1)] *= 0.15
    put(pluck(midi(74), 1.2, 0.6, 77) * 0.25, fall + 0.25)
    put(pluck(midi(69), 1.2, 0.6, 78) * 0.22, fall + 0.6)

    # --- happy (major)
    t0 = 46.3
    t1 = R("toph_stop")
    put(pad([midi(50), midi(57), midi(62), midi(66), midi(69)], t1 - t0 + 0.4, 1600) * 0.26, t0)
    melody = [74, 76, 78, 81, 78, 76, 74, 76, 78, 81, 83, 81, 78, 81, 86, 83]
    for i, (t, k) in enumerate(grid(t0 + 0.5, t1 - 0.1, 2)):
        put(pluck(midi(melody[k % 16]), 0.9, 0.7, 500 + k) * 0.21, t, p=0.3 * np.sin(k))
        if k % 2 == 0:
            put(bass(midi([38, 43, 45, 38][(k // 8) % 4]), BEAT * 0.9) * 0.3, t)
    for t, k in grid(R("happy_start"), t1 - 0.1, 1):
        put(taiko(1.2, 0.5, 600 + k, 0.7) * 0.3, t)
        if k % 2 == 1:
            put(rim(700 + k) * 0.18, t)
    for t in (49.6, 50.7, 51.2):
        put(flute(midi(86), 0.5) * 0.1, t)

    # --- STOP. tension
    stop = R("toph_stop")
    S[n(stop):] *= 0.0
    tail = reverb(S[max(0, n(stop - 2.0)):n(stop)], 2.0, 0.9)
    # (the hard stop keeps only a short reverb tail)
    ts = R("azula_reveal")
    put(string_drone([midi(26), midi(33)], ts - stop + 1.0) * 0.5 * np.linspace(0, 1, n(ts - stop + 1.0)) ** 0.7, stop + 0.15)
    from sfx import heartbeat, reveal_hit, reverse_swell
    hb = heartbeat()
    t = stop + 0.9
    while t < ts:
        put(hb * 0.55, t)
        t += 0.92
    put(reverse_swell(1.6) * 0.35, ts - 1.6)
    put(reveal_hit() * 0.8, ts)

    # --- Azula: dark pulse, accelerating
    t0 = ts
    t1 = 60.2
    put(string_drone([midi(26), midi(33), midi(39)], t1 - t0) * 0.45, t0)
    put(choir([midi(50), midi(53), midi(56)], t1 - t0, "oo") * 0.12 * np.linspace(0, 1, n(t1 - t0)), t0)
    t = t0 + 0.8
    gap = 0.9
    k = 0
    while t < t1 - 0.05:
        put(taiko(0.8, 0.9, 900 + k, 1.1) * (0.6 + 0.3 * (t - t0) / (t1 - t0)), t, p=0.15 * np.sin(k))
        t += gap
        gap = max(0.16, gap * 0.9 if t > R("charge") else gap * 0.97)
        k += 1
    put(riser(1.3) * 0.35, t1 - 1.3)

    # --- slow motion: the bottom drops out, then Aang's choir rises
    t0 = 60.2
    te = R("eyes_open")
    put(string_drone([midi(26), midi(38)], te - t0) * 0.3 * np.linspace(1, 0.3, n(te - t0)), t0)
    hb2 = heartbeat()
    for t in np.arange(t0 + 0.4, te - 0.3, 1.55):
        put(hb2 * 0.4, t)
    ch_dur = te - 62.4
    put(choir([midi(50), midi(57), midi(62), midi(66)], ch_dur, "ah") * 0.22 * np.linspace(0, 1, n(ch_dur)) ** 1.8, 62.4)
    put(reverse_swell(2.2) * 0.5, te - 2.2)
    # --- the awakening
    end = total
    put(choir([midi(50), midi(57), midi(62), midi(66), midi(69), midi(74)], 2.6, "ah") * 0.38, te)
    put(pad([midi(38), midi(50), midi(57), midi(62), midi(66)], 2.6, 2500) * 0.35, te)
    put(taiko(0.5, 2.5, 999, 2.0) * 1.0, te)
    return S
