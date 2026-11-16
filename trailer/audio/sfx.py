"""Sound effect recipes for every bending move and impact in the trailer (all synthesized, original)."""
from __future__ import annotations

import numpy as np

from synth import (SR, bp, brown, env_adsr, env_exp, env_points, fade, hp, lp, n, norm, osc, pink, resample_speed,
                   reverb, soft_clip, stereo, sweep_bp, sweep_lp, t_axis, white)


def R(seed):
    return np.random.default_rng(seed)


def whoosh(dur=0.6, f0=300, f1=2400, q=1.6, peak=0.45, seed=1, width=0.3):
    x = sweep_bp(pink(dur, R(seed)), f0, f1, q)
    e = env_points(dur, [(0, 0), (dur * peak, 1), (dur, 0)]) ** 1.5
    return stereo(norm(x * e), width)


def crackle(dur, density=60, seed=2, hp_f=1800, decay=0.004):
    rng = R(seed)
    out = np.zeros(n(dur))
    k = n(0.02)
    for _ in range(int(density * dur)):
        i = rng.integers(0, max(1, len(out) - k))
        g = rng.uniform(0.2, 1.0)
        burst = rng.uniform(-1, 1, k) * np.exp(-np.arange(k) / (SR * decay * rng.uniform(0.5, 2)))
        out[i:i + k] += burst * g
    return hp(out, hp_f)


def thump(f0=90, f1=35, dur=0.6, decay=0.18):
    return osc(dur, f0, f1) * env_exp(dur, decay, 0.001)


def boom(dur=1.6, f0=70, f1=28, seed=3):
    body = thump(f0, f1, dur, 0.35)
    nz = lp(brown(dur, R(seed)), 260) * env_exp(dur, 0.4, 0.002)
    return soft_clip(norm(body * 0.9 + nz * 0.7), 1.4)


def rock_debris(dur=1.2, seed=4, density=40):
    rng = R(seed)
    out = np.zeros(n(dur))
    for _ in range(int(density * dur)):
        at = rng.uniform(0, dur * 0.9) ** 1.3 / dur ** 0.3
        L = n(rng.uniform(0.02, 0.07))
        f = rng.uniform(500, 2400)
        g = rng.uniform(0.2, 1.0) * np.exp(-at * 1.5)
        b = bp(rng.uniform(-1, 1, L), f * 0.6, f * 1.6) * np.exp(-np.arange(L) / (L * 0.25))
        i = n(at)
        out[i:i + L] += b[:len(out) - i] * g
    return out


# ------------------------------------------------------------------------------------------------ earth

def earth_rumble(dur, seed=5):
    """The rolling Earth Wave: deep rumble, grinding, rocks clattering."""
    rng = R(seed)
    base = lp(brown(dur, rng), 110) * 1.2
    mid = bp(brown(dur, rng), 120, 600) * (0.6 + 0.4 * np.sin(2 * np.pi * 5.5 * t_axis(dur)))
    clat = rock_debris(dur, seed + 1, density=26) * 0.6
    x = norm(base + mid * 0.5 + clat)
    return stereo(x, 0.5)


def stomp(seed=6):
    x = thump(110, 40, 0.7, 0.12) + lp(white(0.7, R(seed)), 900) * env_exp(0.7, 0.05) * 0.6
    deb = np.pad(rock_debris(0.5, seed, 30) * 0.5, (n(0.05), 0))
    x[:len(deb)] += deb[:len(x)]
    return stereo(norm(soft_clip(x, 1.5)), 0.2)


def boulder_rise(seed=7):
    dur = 0.9
    g = lp(brown(dur, R(seed)), 400) * env_points(dur, [(0, 0), (0.08, 1), (0.5, 0.6), (0.9, 0)])
    crack = hp(white(dur, R(seed + 1)), 1500) * env_exp(dur, 0.04) * 0.7
    deb = rock_debris(dur, seed + 2, 30) * 0.7
    return stereo(norm(g + crack + deb), 0.4)


def boulder_throw(seed=8):
    return whoosh(0.7, 140, 900, 1.2, 0.35, seed) * 1.0


def boulder_flyby(seed=9):
    """Passing close: a low whoosh with a Doppler-ish drop."""
    dur = 0.9
    x = sweep_bp(brown(dur, R(seed)) + pink(dur, R(seed + 1)) * 0.4, 900, 160, 1.3)
    e = env_points(dur, [(0, 0), (0.35, 1), (0.45, 1), (0.9, 0)]) ** 1.4
    l = x * e
    r = np.concatenate([np.zeros(n(0.015)), l[:-n(0.015)]])
    pan_ = np.linspace(-0.9, 0.9, len(l))
    return np.stack([l * (1 - pan_) / 2, r * (1 + pan_) / 2], 1) * 1.6


def crash(seed=10):
    dur = 1.8
    x = boom(dur, 80, 30, seed) * 0.9 + rock_debris(dur, seed + 1, 60) * 0.7
    x += lp(pink(dur, R(seed + 2)), 1200) * env_exp(dur, 0.5, 0.005) * 0.4
    return reverb(stereo(norm(x), 0.6), 1.4, 0.18)


def wall_rise(seed=11, dur=0.6):
    g = bp(brown(dur, R(seed)), 60, 500) * env_points(dur, [(0, 0), (0.05, 1), (dur * 0.7, 0.8), (dur, 0)])
    grind = bp(white(dur, R(seed + 1)), 300, 1200) * (0.5 + 0.5 * np.sin(2 * np.pi * 23 * t_axis(dur))) * env_exp(dur, 0.3) * 0.5
    return stereo(norm(g + grind + rock_debris(dur, seed + 2, 25) * 0.5 + thump(70, 40, dur, 0.2) * 0.6), 0.5)


def dust_veil(seed=12, dur=2.6):
    big = whoosh(1.2, 150, 1400, 1.0, 0.25, seed) * 1.2
    sand = hp(pink(dur, R(seed + 1)), 2500) * env_points(dur, [(0, 0), (0.25, 1), (1.4, 0.5), (dur, 0)])
    rum = lp(brown(dur, R(seed + 2)), 90) * env_exp(dur, 0.6)
    x = stereo(norm(sand * 0.5 + rum), 0.6)
    x[:len(big)] += big
    return reverb(x, 2.0, 0.25)


def seismic_pulse(seed=13):
    dur = 1.6
    x = osc(dur, 42, 36) * env_points(dur, [(0, 0), (0.05, 1), (1.6, 0)]) ** 2
    x += lp(brown(dur, R(seed)), 70) * env_exp(dur, 0.5) * 0.5
    return reverb(stereo(norm(x), 0.2), 2.4, 0.3)


# ------------------------------------------------------------------------------------------------ fire

def fire_launch(seed=20, big=1.0):
    dur = 0.8
    foom = lp(brown(dur, R(seed)), 500) * env_points(dur, [(0, 0), (0.03, 1), (0.25, 0.5), (0.8, 0)])
    ws = sweep_bp(pink(dur, R(seed + 1)), 400, 2800, 1.4) * env_points(dur, [(0, 0), (0.06, 1), (0.8, 0)])
    cr = crackle(dur, 90, seed + 2) * env_exp(dur, 0.35) * 0.7
    x = norm(foom * 0.9 + ws * 0.6 + cr) * big
    return stereo(x, 0.4)


def fire_travel(dur, seed=21):
    x = bp(pink(dur, R(seed)), 300, 3000) * 0.5 + crackle(dur, 50, seed + 1) * 0.6
    return stereo(norm(x) * env_points(dur, [(0, 0), (0.05, 1), (dur, 0.8)]), 0.3)


def fire_explode(seed=22):
    dur = 1.6
    x = boom(dur, 90, 34, seed) * 0.9 + crackle(dur, 120, seed + 1) * env_exp(dur, 0.6) * 0.7
    x += sweep_lp(pink(dur, R(seed + 2)), 6000, 400) * env_exp(dur, 0.4) * 0.5
    return reverb(stereo(norm(x), 0.5), 1.6, 0.2)


def fire_puff(seed=23):
    dur = 0.5
    x = sweep_bp(pink(dur, R(seed)), 2600, 500, 1.3) * env_exp(dur, 0.15, 0.004) + crackle(dur, 80, seed) * env_exp(dur, 0.2) * 0.5
    return stereo(norm(x), 0.5)


def flame_guard(seed=24):
    dur = 0.6
    x = sweep_bp(pink(dur, R(seed)), 300, 2200, 1.0) * env_points(dur, [(0, 0), (0.04, 1), (0.6, 0)])
    x += lp(brown(dur, R(seed + 1)), 300) * env_exp(dur, 0.12) * 0.8
    return stereo(norm(x + crackle(dur, 80, seed + 2) * env_exp(dur, 0.2) * 0.5), 0.5)


def crescent_kick(seed=25):
    dur = 0.8
    x = sweep_bp(pink(dur, R(seed)), 500, 3200, 1.2) * env_points(dur, [(0, 0), (0.3, 1), (0.8, 0)])
    x += crackle(dur, 100, seed + 1) * env_points(dur, [(0, 0), (0.3, 1), (0.8, 0)]) * 0.6
    l = x
    r = x * np.linspace(0.3, 1.0, len(x))
    return np.stack([l * np.linspace(1.0, 0.3, len(x)), r], 1)


def flame_loop(dur, seed=26):
    x = bp(pink(dur, R(seed)), 200, 2500) * 0.6 + crackle(dur, 70, seed + 1)
    return stereo(norm(x), 0.5)


# ------------------------------------------------------------------------------------------------ water & ice

def water_swish(seed=30):
    dur = 0.45
    x = sweep_bp(white(dur, R(seed)), 800, 4500, 2.0) * env_points(dur, [(0, 0), (0.15, 1), (0.45, 0)]) ** 1.3
    gl = bp(white(dur, R(seed + 1)), 300, 1200) * (0.5 + 0.5 * np.sin(2 * np.pi * 30 * t_axis(dur))) * 0.3
    return stereo(norm(x + gl * env_exp(dur, 0.2)), 0.4)


def splash(seed=31, big=1.0):
    rng = R(seed)
    dur = 0.9
    x = bp(white(dur, rng), 600, 6000) * env_exp(dur, 0.12, 0.002)
    for _ in range(26):
        at = rng.uniform(0.02, 0.6)
        L = n(0.04)
        f0 = rng.uniform(900, 2600)
        d = osc(0.04, f0, f0 * rng.uniform(1.5, 2.6)) * env_exp(0.04, 0.012)
        i = n(at)
        x[i:i + L] += d[:len(x) - i] * rng.uniform(0.1, 0.4) * np.exp(-at * 3)
    x += lp(brown(dur, rng), 300) * env_exp(dur, 0.08) * 0.6
    return reverb(stereo(norm(x) * big, 0.5), 1.0, 0.15)


def steam(seed=32):
    dur = 1.2
    x = hp(white(dur, R(seed)), 3500) * env_points(dur, [(0, 0), (0.03, 1), (1.2, 0)]) ** 1.5
    return stereo(norm(x) * 0.7, 0.6)


def ice_form(seed=33, dur=1.0):
    rng = R(seed)
    x = np.zeros(n(dur))
    for _ in range(40):
        at = rng.uniform(0, dur * 0.85)
        f = rng.uniform(2200, 7500)
        L = n(0.25)
        s = osc(0.25, f) * env_exp(0.25, rng.uniform(0.03, 0.09))
        i = n(at)
        x[i:i + L] += s[:len(x) - i] * rng.uniform(0.1, 0.4)
    x += crackle(dur, 120, seed + 1, 3000, 0.002) * 0.4
    return reverb(stereo(norm(x), 0.7), 1.6, 0.3)


def ice_fire(seed=34):
    dur = 0.4
    w = whoosh(dur, 1200, 5000, 2.0, 0.2, seed) * 0.8
    wh = osc(dur, 3200, 1400) * env_exp(dur, 0.12) * 0.15
    return w + stereo(wh, 0.2)


def ice_shatter(seed=35):
    rng = R(seed)
    dur = 1.0
    x = hp(white(dur, rng), 2000) * env_exp(dur, 0.05, 0.001)
    for _ in range(36):
        at = rng.uniform(0, 0.4) ** 1.5
        f = rng.uniform(2500, 9000)
        s = osc(0.3, f) * env_exp(0.3, rng.uniform(0.02, 0.08))
        i = n(at)
        L = len(s)
        x[i:i + L] += s[:len(x) - i] * rng.uniform(0.1, 0.5)
    x += thump(180, 80, dur, 0.04) * 0.4
    return reverb(stereo(norm(x), 0.6), 1.2, 0.2)


def freeze(seed=36):
    dur = 1.0
    x = crackle(dur, 260, seed, 2000, 0.003) * env_points(dur, [(0, 0), (0.1, 1), (0.7, 0.6), (1.0, 0)])
    x += lp(brown(dur, R(seed + 1)), 200) * env_exp(dur, 0.2) * 0.5
    out = reverb(stereo(norm(x), 0.6), 1.4, 0.25)
    tink = ice_form(seed + 2, 0.8)
    out[:len(tink)] += tink * 0.5
    return out


# ------------------------------------------------------------------------------------------------ air

def gust(seed=40, dur=0.5):
    return whoosh(dur, 500, 3000, 1.3, 0.3, seed)


def air_blast(seed=41):
    dur = 2.2
    low = sweep_lp(brown(dur, R(seed)), 300, 80) * env_exp(dur, 0.35, 0.003)
    hi = sweep_bp(pink(dur, R(seed + 1)), 2000, 400, 0.8) * env_points(dur, [(0, 0), (0.02, 1), (dur, 0)]) ** 2
    th = thump(80, 32, dur, 0.25)
    x = norm(low * 0.8 + hi * 0.7 + th * 0.9)
    return reverb(stereo(soft_clip(x, 1.3), 0.7), 2.2, 0.3)


def air_jump(seed=42):
    dur = 1.1
    x = sweep_bp(pink(dur, R(seed)), 300, 2500, 1.0) * env_points(dur, [(0, 0), (0.05, 1), (0.5, 0.6), (1.1, 0)])
    x += thump(100, 50, dur, 0.06) * 0.5
    return stereo(norm(x), 0.6)


def wind_spin(seed=43):
    dur = 0.9
    x = bp(pink(dur, R(seed)), 400, 2600) * (0.6 + 0.4 * np.sin(2 * np.pi * 9 * t_axis(dur))) * env_points(dur, [(0, 0), (0.2, 1), (0.9, 0)])
    return stereo(norm(x), 0.8)


# ------------------------------------------------------------------------------------------------ bodies

def body_hit(seed=50):
    dur = 0.4
    x = thump(130, 60, dur, 0.06) + lp(white(dur, R(seed)), 1500) * env_exp(dur, 0.03) * 0.5
    return stereo(norm(x), 0.1)


def body_fall(seed=51):
    dur = 0.7
    x = thump(90, 40, dur, 0.1) + lp(white(dur, R(seed)), 900) * env_exp(dur, 0.06) * 0.6
    x += rock_debris(dur, seed + 1, 10) * 0.2
    return stereo(norm(x), 0.2)


def footstep(seed=52, soft=1.0):
    dur = 0.12
    x = bp(white(dur, R(seed)), 300, 2500) * env_exp(dur, 0.025, 0.002) + thump(120, 70, dur, 0.02) * 0.4
    return norm(x) * soft


def footsteps(dur, rate, seed=53, gain=0.35):
    out = np.zeros(n(dur))
    k = 0
    t = 0.0
    while t < dur - 0.13:
        s = footstep(seed + k)
        i = n(t)
        out[i:i + len(s)] += s * gain * R(seed + k).uniform(0.7, 1.0)
        k += 1
        t += 1.0 / rate
    return stereo(out, 0.2)


def jump_hop(seed=54):
    return stereo(footstep(seed) * 0.5, 0.1)


def block_break(seed=55, dur=0.9):
    """The title smashing apart: blocky cracks and pieces clattering."""
    rng = R(seed)
    x = np.zeros(n(dur))
    for _ in range(50):
        at = rng.uniform(0, 0.5) ** 1.4
        L = n(rng.uniform(0.03, 0.08))
        f = rng.uniform(300, 1800)
        b = bp(rng.uniform(-1, 1, L), f * 0.5, f * 2) * np.exp(-np.arange(L) / (L * 0.2))
        i = n(at)
        x[i:i + L] += b[:len(x) - i] * rng.uniform(0.3, 1.0)
    x += thump(150, 60, dur, 0.05) * 0.5
    return stereo(norm(x), 0.7)


def fist_bump(seed=56):
    dur = 0.2
    return stereo(norm(thump(200, 120, dur, 0.02) + bp(white(dur, R(seed)), 800, 3000) * env_exp(dur, 0.01) * 0.3), 0.1)


def clap(seed=57):
    dur = 0.15
    return stereo(norm(bp(white(dur, R(seed)), 900, 4000) * env_exp(dur, 0.018, 0.001)), 0.2)


# ------------------------------------------------------------------------------------------------ lightning & avatar

def lightning_crackle(dur, seed=60, intensity=1.0):
    rng = R(seed)
    t = t_axis(dur)
    buzz = osc(dur, 118, kind="saw") * 0.25 + osc(dur, 236, kind="square") * 0.08
    am = np.repeat(rng.uniform(0.1, 1.0, int(dur * 40) + 2), n(1 / 40))[:len(t)]
    buzz = bp(buzz * am, 100, 4000)
    zaps = crackle(dur, 140 * intensity, seed + 1, 2500, 0.0025) * 1.2
    sn = np.zeros(len(t))
    for _ in range(int(dur * 6 * intensity)):
        i = rng.integers(0, max(1, len(t) - n(0.08)))
        L = n(0.08)
        sn[i:i + L] += hp(rng.uniform(-1, 1, L), 1500) * np.exp(-np.arange(L) / n(0.015)) * rng.uniform(0.4, 1)
    return stereo(norm(buzz * 0.6 + zaps + sn) * intensity, 0.7)


def reveal_hit(seed=61):
    dur = 3.5
    x = boom(dur, 55, 30, seed) * 0.9
    cl = sum(osc(dur, f, f * 0.99, "saw") for f in (73.4, 77.8, 110.0, 116.5)) * 0.15
    cl = lp(cl, 900) * env_exp(dur, 1.2, 0.01)
    return reverb(stereo(norm(x + cl), 0.6), 3.0, 0.35)


def heartbeat(seed=62):
    dur = 0.7
    b1 = thump(60, 38, 0.3, 0.07)
    b2 = thump(55, 36, 0.3, 0.08) * 0.7
    x = np.zeros(n(dur))
    x[:len(b1)] += b1
    i = n(0.22)
    x[i:i + len(b2)] += b2
    return stereo(lp(x, 200), 0.0)


def slowmo_drop(seed=63):
    """Time slowing down: a falling whoosh into a muffled low tone."""
    dur = 2.0
    x = sweep_bp(pink(dur, R(seed)), 3000, 120, 1.0) * env_points(dur, [(0, 0), (0.1, 1), (2.0, 0)])
    tone = osc(dur, 220, 55) * env_points(dur, [(0, 0), (0.2, 0.5), (2.0, 0)]) * 0.5
    return reverb(stereo(norm(x + tone), 0.6), 3.0, 0.45)


def reverse_swell(dur=2.0, seed=64):
    x = reverb(stereo(hp(white(dur, R(seed)), 1500) * env_exp(dur, 0.25), 0.6), 2.5, 0.8)
    return x[::-1] * np.linspace(0, 1, len(x))[:, None] ** 2


def avatar_awaken(seed=65):
    """The eyes open: sub drop, a bright shimmering chord and a gust of wind."""
    dur = 4.5
    sub = osc(dur, 48, 30) * env_exp(dur, 1.0, 0.004)
    shimmer = np.zeros(n(dur))
    for f in (587.3, 880.0, 1174.7, 1318.5, 1760.0, 2349.3):
        shimmer += osc(dur, f, f * 1.003) * env_points(dur, [(0, 0), (0.05, 1), (dur, 0)]) ** 1.5 * (0.6 if f < 1500 else 0.3)
    shimmer *= 1 + 0.3 * np.sin(2 * np.pi * 6 * t_axis(dur))
    wind = sweep_bp(pink(dur, R(seed)), 300, 2000, 0.7) * env_points(dur, [(0, 0), (0.08, 1), (dur, 0)]) ** 1.5
    x = norm(sub * 1.0 + shimmer * 0.25 + wind * 0.5)
    return reverb(stereo(soft_clip(x, 1.2), 0.7), 3.5, 0.4)


def final_boom(seed=66):
    dur = 4.0
    x = boom(dur, 50, 26, seed)
    return reverb(stereo(norm(x), 0.5), 4.0, 0.45)


def cut_whoosh(seed=67, dur=0.4):
    return whoosh(dur, 600, 3500, 1.5, 0.7, seed) * 0.5
