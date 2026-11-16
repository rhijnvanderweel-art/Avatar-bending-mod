"""Small stereo synthesizer for the trailer's sound effects, ambience and music (numpy + scipy only)."""
from __future__ import annotations

import numpy as np
from scipy import signal

SR = 48000
RNG = np.random.default_rng(7)


def n(sec):
    return int(round(sec * SR))


def t_axis(dur):
    return np.arange(n(dur)) / SR


# ------------------------------------------------------------------------------------------------ sources

def white(dur, rng=None):
    return (rng or RNG).uniform(-1, 1, n(dur))


def pink(dur, rng=None):
    w = white(dur, rng)
    b = [0.049922035, -0.095993537, 0.050612699, -0.004408786]
    a = [1, -2.494956002, 2.017265875, -0.522189400]
    return norm(signal.lfilter(b, a, w))


def brown(dur, rng=None):
    return norm(signal.lfilter([1], [1, -0.997], white(dur, rng)))


def osc(dur, f0, f1=None, kind="sine", curve="exp", phase=0.0):
    N = n(dur)
    f1 = f0 if f1 is None else f1
    if np.ndim(f0) == 0 and np.ndim(f1) == 0:
        if curve == "exp" and f0 > 0 and f1 > 0:
            freq = f0 * (f1 / f0) ** (np.arange(N) / max(1, N - 1))
        else:
            freq = np.linspace(f0, f1, N)
    else:
        freq = np.asarray(f0)[:N]
    ph = 2 * np.pi * np.cumsum(freq) / SR + phase
    if kind == "sine":
        return np.sin(ph)
    if kind == "saw":
        x = (ph / (2 * np.pi)) % 1.0
        return 2 * x - 1
    if kind == "square":
        return np.sign(np.sin(ph))
    if kind == "tri":
        x = (ph / (2 * np.pi)) % 1.0
        return 4 * np.abs(x - 0.5) - 1
    raise ValueError(kind)


def norm(x, peak=1.0):
    m = np.max(np.abs(x)) if len(x) else 0
    return x * (peak / m) if m > 0 else x


# ------------------------------------------------------------------------------------------------ filters

def _sos(kind, f, order=2):
    nyq = SR / 2
    if kind in ("bandpass", "bandstop"):
        lo, hi = f
        lo = max(10, lo) / nyq
        hi = min(nyq * 0.98, hi) / nyq
        return signal.butter(order, [lo, hi], btype=kind, output="sos")
    return signal.butter(order, min(f, nyq * 0.98) / nyq, btype=kind, output="sos")


def lp(x, f, order=2):
    return signal.sosfilt(_sos("lowpass", f, order), x, axis=0)


def hp(x, f, order=2):
    return signal.sosfilt(_sos("highpass", f, order), x, axis=0)


def bp(x, lo, hi, order=2):
    return signal.sosfilt(_sos("bandpass", (lo, hi), order), x, axis=0)


def sweep_bp(x, f0, f1, q=2.0, steps=64, curve="exp"):
    """Band-pass with a centre frequency moving from f0 to f1 (block-wise)."""
    out = np.zeros_like(x)
    N = len(x)
    edges = np.linspace(0, N, steps + 1).astype(int)
    zi = None
    for i in range(steps):
        u = i / max(1, steps - 1)
        fc = f0 * (f1 / f0) ** u if curve == "exp" else f0 + (f1 - f0) * u
        bw = fc / q
        sos = _sos("bandpass", (max(20, fc - bw / 2), fc + bw / 2), 2)
        if zi is None:
            zi = signal.sosfilt_zi(sos) * 0
        seg, zi = signal.sosfilt(sos, x[edges[i]:edges[i + 1]], zi=zi)
        out[edges[i]:edges[i + 1]] = seg
    return out


def sweep_lp(x, f0, f1, steps=64):
    out = np.zeros_like(x)
    N = len(x)
    edges = np.linspace(0, N, steps + 1).astype(int)
    zi = None
    for i in range(steps):
        u = i / max(1, steps - 1)
        fc = f0 * (f1 / f0) ** u
        sos = _sos("lowpass", fc, 2)
        if zi is None:
            zi = signal.sosfilt_zi(sos) * 0
        seg, zi = signal.sosfilt(sos, x[edges[i]:edges[i + 1]], zi=zi)
        out[edges[i]:edges[i + 1]] = seg
    return out


# ------------------------------------------------------------------------------------------------ envelopes

def env_exp(dur, decay, attack=0.002):
    t = t_axis(dur)
    e = np.exp(-t / max(1e-4, decay))
    a = n(attack)
    if a > 0:
        e[:a] *= np.linspace(0, 1, a)
    return e


def env_adsr(dur, a=0.01, d=0.1, s=0.7, r=0.2):
    N = n(dur)
    e = np.ones(N) * s
    na, nd, nr = n(a), n(d), n(r)
    na = min(na, N)
    e[:na] = np.linspace(0, 1, na)
    if na + nd <= N:
        e[na:na + nd] = np.linspace(1, s, nd)
    if nr > 0 and nr < N:
        e[-nr:] *= np.linspace(1, 0, nr)
    return e


def env_points(dur, pts):
    """pts: [(time, value), ...] linear."""
    t = t_axis(dur)
    xs, ys = zip(*pts)
    return np.interp(t, xs, ys)


# ------------------------------------------------------------------------------------------------ stereo, reverb, mixing

def pan(x, p=0.0):
    """Equal-power pan, p in -1..1 → (N, 2)."""
    a = (p + 1) * np.pi / 4
    return np.stack([x * np.cos(a), x * np.sin(a)], 1)


def stereo(x, width=0.0, rng=None):
    if x.ndim == 2:
        return x
    if width <= 0:
        return np.stack([x, x], 1) * 0.7071
    d = n(0.0007 + width * 0.012)
    l = x
    r = np.concatenate([np.zeros(d), x[:-d]]) if d > 0 else x
    return np.stack([l, r], 1) * 0.7071


_IR = {}


def reverb(x, size=1.8, mix=0.3, damp=4500, pre=0.012, seed=3):
    """Convolution with a synthetic decaying stereo noise tail."""
    key = (size, damp, pre, seed)
    if key not in _IR:
        rng = np.random.default_rng(seed)
        N = n(size)
        t = np.arange(N) / SR
        irs = []
        for ch in range(2):
            ir = rng.standard_normal(N) * np.exp(-t * 6.9 / size)
            ir = lp(ir, damp)
            ir = np.concatenate([np.zeros(n(pre)), ir])
            irs.append(ir / np.sqrt(np.sum(ir ** 2)))
        _IR[key] = irs
    irs = _IR[key]
    if x.ndim == 1:
        x = stereo(x)
    wet = np.stack([signal.fftconvolve(x[:, c], irs[c])[:len(x)] for c in range(2)], 1)
    return x * (1 - mix) + wet * mix * 1.4


def place(buf, x, at, gain=1.0):
    """Add x (mono or stereo) into the stereo buffer at time `at` seconds."""
    if x.ndim == 1:
        x = stereo(x)
    i = n(at)
    if i < 0:
        x = x[-i:]
        i = 0
    j = min(len(buf), i + len(x))
    if j > i:
        buf[i:j] += x[:j - i] * gain


def soft_clip(x, drive=1.0):
    return np.tanh(x * drive) / np.tanh(drive)


def resample_speed(x, speed):
    """Play x faster (>1, higher) or slower (<1, lower)."""
    N = len(x)
    idx = np.arange(0, N - 1, speed)
    if x.ndim == 1:
        return np.interp(idx, np.arange(N), x)
    return np.stack([np.interp(idx, np.arange(N), x[:, c]) for c in range(x.shape[1])], 1)


def fade(x, fin=0.005, fout=0.02):
    x = x.copy()
    a, b = n(fin), n(fout)
    if a:
        x[:a] *= np.linspace(0, 1, a)[:, None] if x.ndim == 2 else np.linspace(0, 1, a)
    if b:
        x[-b:] *= np.linspace(1, 0, b)[:, None] if x.ndim == 2 else np.linspace(1, 0, b)
    return x


def write_wav(path, x):
    from scipy.io import wavfile
    x = np.clip(x, -1, 1)
    wavfile.write(str(path), SR, (x * 32767).astype(np.int16))
