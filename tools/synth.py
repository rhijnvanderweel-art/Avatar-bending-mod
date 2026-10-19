"""Tiny synthesizer for placeholder sound effects (numpy + scipy), encoded to Ogg Vorbis with ffmpeg.

All sounds are mono 44.1 kHz so Minecraft can play them positionally.
"""
from __future__ import annotations

import subprocess
import tempfile
import wave
from pathlib import Path

import numpy as np
from scipy import signal

SR = 44100
_rng = np.random.default_rng(1234)


def seed(s: int) -> None:
    global _rng
    _rng = np.random.default_rng(s)


def t_axis(dur: float) -> np.ndarray:
    return np.arange(int(dur * SR)) / SR


# ------------------------------------------------------------------ sources

def white(dur: float) -> np.ndarray:
    return _rng.uniform(-1, 1, int(dur * SR))


def pink(dur: float) -> np.ndarray:
    w = white(dur)
    b, a = [0.049922035, -0.095993537, 0.050612699, -0.004408786], [1, -2.494956002, 2.017265875, -0.522189400]
    return normalize(signal.lfilter(b, a, w))


def brown(dur: float) -> np.ndarray:
    w = white(dur)
    return normalize(signal.lfilter([1], [1, -0.995], w))


def osc(dur: float, f0: float, f1: float | None = None, kind: str = "sine", curve: str = "exp") -> np.ndarray:
    """Oscillator with an optional pitch glide from f0 to f1."""
    n = int(dur * SR)
    f1 = f0 if f1 is None else f1
    if curve == "exp" and f0 > 0 and f1 > 0:
        freq = f0 * (f1 / f0) ** (np.arange(n) / max(1, n - 1))
    else:
        freq = np.linspace(f0, f1, n)
    phase = 2 * np.pi * np.cumsum(freq) / SR
    if kind == "sine":
        return np.sin(phase)
    if kind == "square":
        return np.sign(np.sin(phase)) * 0.6
    if kind == "saw":
        return 2 * ((phase / (2 * np.pi)) % 1.0) - 1
    if kind == "tri":
        return 2 * np.abs(2 * ((phase / (2 * np.pi)) % 1.0) - 1) - 1
    raise ValueError(kind)


def crackle(dur: float, density: float = 60.0, decay: float = 0.004) -> np.ndarray:
    """Sparse random clicks, like burning wood / electric sparks."""
    n = int(dur * SR)
    out = np.zeros(n)
    count = int(density * dur)
    pos = _rng.integers(0, max(1, n - 1), count)
    amp = _rng.uniform(0.3, 1.0, count) * _rng.choice([-1, 1], count)
    k = np.exp(-np.arange(int(decay * SR * 6)) / (decay * SR))
    for p, a in zip(pos, amp):
        seg = out[p:p + len(k)]
        seg += a * k[:len(seg)]
    return out


# ------------------------------------------------------------------ filters

def lowpass(x: np.ndarray, fc: float, order: int = 2) -> np.ndarray:
    b, a = signal.butter(order, min(fc, SR / 2 - 100) / (SR / 2), "low")
    return signal.lfilter(b, a, x)


def highpass(x: np.ndarray, fc: float, order: int = 2) -> np.ndarray:
    b, a = signal.butter(order, fc / (SR / 2), "high")
    return signal.lfilter(b, a, x)


def bandpass(x: np.ndarray, lo: float, hi: float, order: int = 2) -> np.ndarray:
    b, a = signal.butter(order, [lo / (SR / 2), min(hi, SR / 2 - 100) / (SR / 2)], "band")
    return signal.lfilter(b, a, x)


def sweep_bandpass(x: np.ndarray, f_start: float, f_end: float, q: float = 2.0, block: int = 256) -> np.ndarray:
    """Band-pass whose centre frequency glides (exponentially) over the sound: the classic whoosh."""
    n = len(x)
    out = np.zeros(n)
    zi = None
    for i in range(0, n, block):
        t = i / max(1, n - 1)
        fc = f_start * (f_end / f_start) ** t
        bw = fc / q
        lo, hi = max(20.0, fc - bw / 2), min(SR / 2 - 200, fc + bw / 2)
        b, a = signal.butter(2, [lo / (SR / 2), hi / (SR / 2)], "band")
        if zi is None or len(zi) != max(len(a), len(b)) - 1:
            zi = signal.lfilter_zi(b, a) * 0
        y, zi = signal.lfilter(b, a, x[i:i + block], zi=zi)
        out[i:i + block] = y
    return out


# ------------------------------------------------------------------ envelopes & mixing

def env_adsr(n_or_dur, a: float, d: float, s: float, r: float) -> np.ndarray:
    n = n_or_dur if isinstance(n_or_dur, int) else int(n_or_dur * SR)
    ai, di, ri = int(a * SR), int(d * SR), int(r * SR)
    si = max(0, n - ai - di - ri)
    e = np.concatenate([np.linspace(0, 1, ai, endpoint=False), np.linspace(1, s, di, endpoint=False),
                        np.full(si, s), np.linspace(s, 0, ri)])
    return np.pad(e, (0, max(0, n - len(e))))[:n]


def env_exp(n_or_dur, attack: float, tau: float) -> np.ndarray:
    n = n_or_dur if isinstance(n_or_dur, int) else int(n_or_dur * SR)
    t = np.arange(n) / SR
    att = np.clip(t / max(attack, 1e-4), 0, 1)
    return att * np.exp(-np.maximum(0, t - attack) / tau)


def env_swell(n_or_dur, peak: float = 0.5, sharp: float = 2.0) -> np.ndarray:
    """Rises to a peak at `peak` (0..1 of the length) then falls: shape of a passing whoosh."""
    n = n_or_dur if isinstance(n_or_dur, int) else int(n_or_dur * SR)
    t = np.linspace(0, 1, n)
    up = (t / peak) ** sharp
    down = ((1 - t) / (1 - peak)) ** sharp
    return np.where(t < peak, up, down)


def fit(x: np.ndarray, n: int) -> np.ndarray:
    return np.pad(x, (0, max(0, n - len(x))))[:n]


def mix(*parts) -> np.ndarray:
    """mix((signal, gain, offset_seconds), ...)"""
    n = max(int(off * SR) + len(sig) for sig, _, off in parts)
    out = np.zeros(n)
    for sig, gain, off in parts:
        o = int(off * SR)
        out[o:o + len(sig)] += sig * gain
    return out


def reverb(x: np.ndarray, room: float = 0.35, wet: float = 0.25, tail: float = 0.6) -> np.ndarray:
    """Cheap Schroeder-style reverb."""
    n = len(x) + int(tail * SR)
    dry = fit(x, n)
    acc = np.zeros(n)
    for d_ms, g in ((29.7, 0.77), (37.1, 0.74), (41.1, 0.71), (43.7, 0.70)):
        d = int(d_ms * room * 3 * SR / 1000) + 1
        b = np.zeros(d + 1); b[0] = 1
        a = np.zeros(d + 1); a[0] = 1; a[d] = -g
        acc += signal.lfilter(b, a, dry)
    for d_ms, g in ((5.0, 0.7), (1.7, 0.7)):
        d = int(d_ms * SR / 1000) + 1
        b = np.zeros(d + 1); b[0] = -g; b[d] = 1
        a = np.zeros(d + 1); a[0] = 1; a[d] = -g
        acc = signal.lfilter(b, a, acc)
    return dry + wet * normalize(acc) * np.max(np.abs(dry))


def normalize(x: np.ndarray, peak: float = 0.95) -> np.ndarray:
    m = np.max(np.abs(x)) if len(x) else 0
    return x * (peak / m) if m > 0 else x


def fade(x: np.ndarray, fin: float = 0.003, fout: float = 0.01) -> np.ndarray:
    x = x.copy()
    a, b = int(fin * SR), int(fout * SR)
    if a:
        x[:a] *= np.linspace(0, 1, a)
    if b:
        x[-b:] *= np.linspace(1, 0, b)
    return x


def loopable(x: np.ndarray, xfade: float = 0.15) -> np.ndarray:
    """Crossfade the end into the start so the sound loops without a click."""
    k = int(xfade * SR)
    head, body, tail = x[:k], x[k:-k], x[-k:]
    ramp = np.linspace(0, 1, k)
    return np.concatenate([tail * (1 - ramp) + head * ramp, body])


# ------------------------------------------------------------------ output

def write_ogg(x: np.ndarray, path: Path, quality: int = 5, peak: float = 0.9) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    pcm = (np.clip(normalize(x, peak), -1, 1) * 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        with wave.open(tmp.name, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes(pcm.tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp.name, "-c:a", "libvorbis", "-q:a", str(quality),
                        "-ac", "1", "-ar", str(SR), "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
                        "-metadata", "comment=PLACEHOLDER generated by tools/gen_sounds.py", str(path)], check=True)
    Path(tmp.name).unlink(missing_ok=True)
