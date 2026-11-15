"""Textures of the Koizilla's water (decision 128): the water form, the whirlpool, and the high-resolution waves that lap
round the fighting hotbar of someone who can become the Koizilla.

Run through tools/gen_textures.py. Everything is painted with numpy, smooth (not pixel art): the water is meant to look
like water. Deterministic (fixed seeds).

- entity/koizilla/water_form.png (256x256, tiles): the water form's surface: near white with soft cells of light and
  darker veins, so the colour the renderer gives each vertex (deep blue facing you, pale at the edges) shows through.
- entity/koizilla/whirlpool.png (512x512): the turning sea of the whirlpool, painted in polar form round the middle
  (the renderer lays it flat on the water and turns each ring): spiral arms of lighter and darker water winding into a
  black eye, opaque inside the circle and clear outside it.
- entity/koizilla/whirlpool_foam.png (512x512): foam streaks along the arms, thicker towards the rim, and a heaped ring
  of foam at the rim itself.
- gui/koizilla/waves_back.png, waves_mid.png, waves_front.png, waves_glow.png (1536x128): the hotbar's waves, three
  periods of 512 texels each (the HUD scrolls a window over them with sub-pixel steps), four texels to a GUI pixel.
- gui/koizilla/waves_curl_left.png, waves_curl_right.png (256x128): the curling crests that close the ends.
"""
from __future__ import annotations

import math
from pathlib import Path

import numpy as np
from PIL import Image

SS = 2  # supersampling for smooth edges


def _save(arr: np.ndarray, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    img = Image.fromarray(np.clip(arr * 255.0 + 0.5, 0, 255).astype(np.uint8), "RGBA")
    img.save(path, optimize=True)


def _down(arr: np.ndarray, f: int) -> np.ndarray:
    h, w, c = arr.shape
    # premultiplied average, so clear texels do not darken the edges
    a = arr[..., 3:4]
    pm = np.concatenate([arr[..., :3] * a, a], axis=-1)
    pm = pm.reshape(h // f, f, w // f, f, c).mean(axis=(1, 3))
    out = pm.copy()
    alpha = pm[..., 3:4]
    out[..., :3] = np.where(alpha > 1e-6, pm[..., :3] / np.maximum(alpha, 1e-6), 0.0)
    return out


def _hex(c: str) -> np.ndarray:
    c = c.lstrip("#")
    return np.array([int(c[i:i + 2], 16) / 255.0 for i in (0, 2, 4)])


def _smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def _tile_noise(w: int, h: int, cells: int, seed: int, octaves: int = 4) -> np.ndarray:
    """Smooth value noise that tiles in both directions, 0..1."""
    rng = np.random.default_rng(seed)
    out = np.zeros((h, w))
    amp, total = 1.0, 0.0
    for o in range(octaves):
        n = cells * (2 ** o)
        grid = rng.random((n, n))
        ys = np.linspace(0, n, h, endpoint=False)
        xs = np.linspace(0, n, w, endpoint=False)
        y0 = np.floor(ys).astype(int)
        x0 = np.floor(xs).astype(int)
        fy = _smooth(0, 1, ys - y0)[:, None]
        fx = _smooth(0, 1, xs - x0)[None, :]
        a = grid[y0 % n][:, x0 % n]
        b = grid[y0 % n][:, (x0 + 1) % n]
        c = grid[(y0 + 1) % n][:, x0 % n]
        d = grid[(y0 + 1) % n][:, (x0 + 1) % n]
        out += amp * ((a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy)
        total += amp
        amp *= 0.5
    return out / total


def water_form() -> np.ndarray:
    n = 256
    base = _tile_noise(n, n, 4, 11, 4)
    veins = _tile_noise(n, n, 6, 12, 3)
    # caustic cells: bright where two ridged noises cross
    ridge = 1.0 - np.abs(veins * 2 - 1)
    ridge2 = 1.0 - np.abs(_tile_noise(n, n, 5, 13, 3) * 2 - 1)
    caustic = np.clip((ridge * ridge2 - 0.55) * 3.0, 0, 1) ** 1.5
    lum = 0.78 + 0.16 * base + 0.22 * caustic - 0.1 * np.clip(0.35 - ridge, 0, 1)
    rgb = np.stack([lum * 0.96, lum * 0.99, lum], axis=-1)
    a = np.ones((n, n, 1))
    return np.concatenate([np.clip(rgb, 0, 1), a], axis=-1)


def _polar(n: int):
    y, x = np.mgrid[0:n, 0:n].astype(float)
    u = (x + 0.5) / n * 2 - 1
    v = (y + 0.5) / n * 2 - 1
    r = np.sqrt(u * u + v * v)
    th = np.arctan2(v, u)
    return r, th


def whirlpool() -> np.ndarray:
    n = 512 * SS
    r, th = _polar(n)
    rr = np.maximum(r, 1e-3)
    # four arms on a logarithmic spiral: they wind tighter as they near the eye
    arms = 4
    phase = arms * th + 5.5 * np.log(rr)
    band = 0.5 + 0.5 * np.cos(phase)
    fine = 0.5 + 0.5 * np.cos(phase * 3 + 1.3)
    deep, mid, light, eye = _hex("#071a3a"), _hex("#14498c"), _hex("#3f8fd8"), _hex("#010611")
    t = np.clip(band * 0.75 + fine * 0.25, 0, 1)[..., None]
    col = deep * (1 - t) + mid * t
    # light catches the outer arms
    hi = (_smooth(0.35, 0.95, r) * _smooth(0.65, 0.95, band))[..., None]
    col = col * (1 - hi * 0.7) + light * hi * 0.7
    # the eye: darker and darker towards the middle
    e = (1 - _smooth(0.0, 0.42, r))[..., None]
    col = col * (1 - e) + eye * e
    alpha = (1 - _smooth(0.96, 1.0, r))[..., None]
    return _down(np.concatenate([np.clip(col, 0, 1), alpha], axis=-1), SS)


def whirlpool_foam() -> np.ndarray:
    n = 512 * SS
    r, th = _polar(n)
    rr = np.maximum(r, 1e-3)
    rng = np.random.default_rng(21)
    alpha = np.zeros_like(r)
    # streaks along the arms, broken into dashes, thicker outwards
    for k, (arms, wind, width, off) in enumerate(((4, 5.5, 0.10, 0.0), (6, 6.2, 0.06, 1.1), (9, 7.0, 0.035, 2.3))):
        phase = arms * th + wind * np.log(rr) + off
        streak = np.cos(phase)
        line = _smooth(1 - width * (0.6 + r), 1.0, streak)
        dashes = 0.5 + 0.5 * np.sin(th * (23 + 7 * k) + np.log(rr) * 31 + k)
        alpha = np.maximum(alpha, line * _smooth(0.25, 0.75, dashes) * (0.55 + 0.45 * r))
    # the heaped ring at the rim
    ring = np.exp(-((r - 0.88) / 0.07) ** 2)
    lumps = 0.6 + 0.4 * np.sin(th * 37 + 2 * np.sin(th * 5))
    alpha = np.maximum(alpha, ring * lumps)
    # flecks
    for _ in range(320):
        a = rng.random() * 2 * math.pi
        d = 0.15 + 0.85 * math.sqrt(rng.random())
        cx, cy = (math.cos(a) * d * 0.5 + 0.5) * n, (math.sin(a) * d * 0.5 + 0.5) * n
        s = (0.8 + 1.6 * rng.random()) * SS * (0.5 + d)
        y0, y1, x0, x1 = int(max(0, cy - 3 * s)), int(min(n, cy + 3 * s)), int(max(0, cx - 3 * s)), int(min(n, cx + 3 * s))
        yy, xx = np.mgrid[y0:y1, x0:x1]
        alpha[y0:y1, x0:x1] = np.maximum(alpha[y0:y1, x0:x1], 0.5 * np.exp(-((xx - cx) ** 2 + (yy - cy) ** 2) / (s * s)))
    alpha *= (1 - _smooth(0.97, 1.0, r)) * _smooth(0.05, 0.2, r)
    col = np.ones(r.shape + (3,)) * np.array([0.93, 0.97, 1.0])
    return _down(np.concatenate([col, alpha[..., None]], axis=-1), SS)


# ------------------------------------------------------------------------------------------------ the hotbar's waves

W, H, PERIOD = 1536, 128, 512


def _crest(x: np.ndarray, crests: int, lean: float) -> np.ndarray:
    """0..1 wave profile with ``crests`` crests a period, rising slowly and falling steeply ahead (a breaking wave)."""
    p = (x / PERIOD * crests) % 1.0
    p = np.where(p < lean, p / lean * 0.5, 0.5 + (p - lean) / (1 - lean) * 0.5)
    return 0.5 - 0.5 * np.cos(p * 2 * math.pi)


def _layer(surface: np.ndarray, top: str, bottom: str, edge: str, depth_px: float, alpha: float, seed: int, foam: float) -> np.ndarray:
    hh, ww = H * SS, W * SS
    y = (np.arange(hh)[:, None] + 0.5) / SS
    s = surface[None, :]
    d = y - s
    inside = _smooth(-0.6, 0.6, d)
    t = np.clip(d / depth_px, 0, 1)[..., None]
    col = _hex(top) * (1 - t) + _hex(bottom) * t
    # a bright line along the surface, and grain of light in the water
    line = np.exp(-(d / 2.2) ** 2)[..., None] * (d >= -1)[..., None]
    col = col * (1 - line * 0.8) + _hex(edge) * line * 0.8
    xs = np.arange(ww) / SS
    grain = _tile_noise(ww // SS, hh // SS, 8, seed, 3)
    grain = np.kron(grain, np.ones((SS, SS)))[:hh, :ww]
    streaks = 0.5 + 0.5 * np.sin((xs[None, :] * 0.045 + y * 0.6 + grain * 6))
    col = col * (0.9 + 0.1 * streaks[..., None] * (t < 0.7))
    a = inside * alpha
    if foam > 0:
        # foam along the crests: where the surface is highest (smallest y), and spray above them
        crest = _smooth(0.55, 0.95, 1 - (surface - surface.min()) / max(1e-6, surface.max() - surface.min()))[None, :]
        fband = np.exp(-((d + 0.5) / 3.0) ** 2) * crest * foam
        col = col * (1 - fband[..., None]) + np.array([0.95, 0.98, 1.0]) * fband[..., None]
        a = np.maximum(a, fband * alpha)
        rng = np.random.default_rng(seed + 100)
        for _ in range(int(140 * foam)):
            cx = rng.random() * PERIOD
            xi = int(cx * SS)
            sy = surface[min(ww - 1, xi)] - (3 + 14 * rng.random())
            r = (0.8 + 1.6 * rng.random()) * SS
            for rep in range(3):
                X = (cx + rep * PERIOD) * SS
                y0, y1 = int(max(0, sy * SS - 3 * r)), int(min(hh, sy * SS + 3 * r))
                x0, x1 = int(max(0, X - 3 * r)), int(min(ww, X + 3 * r))
                if y1 <= y0 or x1 <= x0:
                    continue
                yy, xx = np.mgrid[y0:y1, x0:x1]
                g = 0.85 * np.exp(-((xx - X) ** 2 + (yy - sy * SS) ** 2) / (r * r))
                a[y0:y1, x0:x1] = np.maximum(a[y0:y1, x0:x1], g * crest[0, x0:x1] * 1.0)
                col[y0:y1, x0:x1] = col[y0:y1, x0:x1] * (1 - g[..., None]) + g[..., None]
    return _down(np.concatenate([np.clip(col, 0, 1), a[..., None]], axis=-1), SS)


def _x():
    return (np.arange(W * SS) + 0.5) / SS


def waves_back() -> np.ndarray:
    x = _x()
    s = 50 + 9 * np.sin(x / PERIOD * 2 * math.pi * 2 + 0.4) + 5 * np.sin(x / PERIOD * 2 * math.pi * 3 + 1.9)
    return _layer(s, "#174f9e", "#061a42", "#4f8fd0", 60, 0.92, 1, 0.0)


def waves_mid() -> np.ndarray:
    x = _x()
    s = 74 - 30 * _crest(x, 3, 0.7) - 4 * np.sin(x / PERIOD * 2 * math.pi * 5)
    return _layer(s, "#2d7fe0", "#0b3a8a", "#8fd2ff", 50, 1.0, 2, 1.0)


def waves_front() -> np.ndarray:
    x = _x()
    s = 96 - 18 * _crest(x + 170, 4, 0.66) - 3 * np.sin(x / PERIOD * 2 * math.pi * 7 + 0.6)
    return _layer(s, "#3c95ec", "#123f8c", "#b8e6ff", 36, 0.96, 3, 0.8)


def waves_glow() -> np.ndarray:
    """La's light under the waves: soft blue-white glows and light drifting up through the water."""
    hh, ww = H * SS, W * SS
    a = np.zeros((hh, ww))
    rng = np.random.default_rng(4)
    for _ in range(26):
        cx = rng.random() * PERIOD
        cy = 60 + 50 * rng.random()
        rx, ry = 20 + 40 * rng.random(), 8 + 14 * rng.random()
        for rep in range(3):
            X, Y = (cx + rep * PERIOD) * SS, cy * SS
            yy, xx = np.mgrid[0:hh, max(0, int(X - 3 * rx * SS)):min(ww, int(X + 3 * rx * SS))]
            if xx.size == 0:
                continue
            g = np.exp(-(((xx - X) / (rx * SS)) ** 2 + ((yy - Y) / (ry * SS)) ** 2))
            sl = slice(xx[0, 0], xx[0, -1] + 1)
            a[:, sl] = np.maximum(a[:, sl], g * (0.45 + 0.35 * rng.random()))
    for _ in range(120):
        cx, cy = rng.random() * PERIOD, 30 + 90 * rng.random()
        r = (0.6 + 1.2 * rng.random()) * SS
        for rep in range(3):
            X, Y = (cx + rep * PERIOD) * SS, cy * SS
            y0, y1, x0, x1 = int(max(0, Y - 4 * r)), int(min(hh, Y + 4 * r)), int(max(0, X - 4 * r)), int(min(ww, X + 4 * r))
            if y1 <= y0 or x1 <= x0:
                continue
            yy, xx = np.mgrid[y0:y1, x0:x1]
            a[y0:y1, x0:x1] = np.maximum(a[y0:y1, x0:x1], 0.9 * np.exp(-((xx - X) ** 2 + (yy - Y) ** 2) / (r * r)))
    col = np.ones((hh, ww, 3)) * _hex("#a9e4ff")
    return _down(np.concatenate([col, a[..., None]], axis=-1), SS)


def waves_curl(right: bool) -> np.ndarray:
    """A crest curling over at the end of the strip, foam at its lip, fading out towards the outside."""
    w, h = 256 * SS, H * SS
    y, x = np.mgrid[0:h, 0:w].astype(float) / SS
    u = x if not right else (256 - x)
    # the wave's face rises towards the inner side and curls over the outer side
    top = 100 - 70 * _smooth(0, 200, u) + 18 * np.exp(-((u - 150) / 30) ** 2)
    d = y - top
    inside = _smooth(-0.7, 0.7, d)
    tt = np.clip(d / 50, 0, 1)[..., None]
    col = _hex("#2d7fe0") * (1 - tt) + _hex("#0b3a8a") * tt
    lip = np.exp(-((d + 1) / 3.5) ** 2) * _smooth(60, 200, u)
    col = col * (1 - lip[..., None]) + lip[..., None] * np.array([0.95, 0.98, 1.0])
    # the curl: a hollow of the face under the lip
    hollow = np.exp(-(((u - 175) / 26) ** 2 + ((y - (top + 22)) / 12) ** 2))
    col = col * (1 - 0.45 * hollow[..., None])
    # clear at the outside, and at the inside where it meets the scrolling waves
    a = np.maximum(inside, lip) * _smooth(0, 70, u) * (1 - _smooth(150, 250, u))
    return _down(np.concatenate([np.clip(col, 0, 1), a[..., None]], axis=-1), SS)


def generate(tex: Path, register) -> None:
    for rel, fn, cat, desc in (
            ("entity/koizilla/water_form.png", water_form, "Entities", "256x256 surface of the Koizilla's water form (decision 128)"),
            ("entity/koizilla/whirlpool.png", whirlpool, "Entities", "512x512 turning sea of the Koizilla's whirlpool, painted in polar form (decision 128)"),
            ("entity/koizilla/whirlpool_foam.png", whirlpool_foam, "Entities", "512x512 foam streaks and rim of the whirlpool (decision 128)"),
            ("gui/koizilla/waves_back.png", waves_back, "GUI", "1536x128 far swell of the Koizilla hotbar waves (decision 128)"),
            ("gui/koizilla/waves_mid.png", waves_mid, "GUI", "1536x128 breaking waves of the Koizilla hotbar (decision 128)"),
            ("gui/koizilla/waves_front.png", waves_front, "GUI", "1536x128 near waves and spray of the Koizilla hotbar (decision 128)"),
            ("gui/koizilla/waves_glow.png", waves_glow, "GUI", "1536x128 La's light under the Koizilla hotbar waves (decision 128)"),
            ("gui/koizilla/waves_curl_left.png", lambda: waves_curl(False), "GUI", "256x128 curling crest at the left end of the hotbar waves"),
            ("gui/koizilla/waves_curl_right.png", lambda: waves_curl(True), "GUI", "256x128 curling crest at the right end of the hotbar waves"),
    ):
        path = tex / rel
        _save(fn(), path)
        register(path, cat, desc)


if __name__ == "__main__":
    import sys
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("/tmp/koi_tex")
    generate(out, lambda p, c, d: print(p))
