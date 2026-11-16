"""
Round 8 sky art (decision 115, original placeholders): the moon Moon Call drags into the sky.

- entity/sky/summoned_moon.png: a 128x128 full moon disc (transparent outside it): pale silver-grey with dark seas,
  craters with a lit and a shadowed rim, a few bright ray craters, darker towards the edge.
- entity/sky/moon_veins.png: the red cracks that spread over it while it is held there, premultiplied (black where
  nothing glows) because the emissive render type adds its colour and ignores alpha.
- entity/sky/moon_halo.png: a soft round glow falling smoothly to black at the edge, with no rings anywhere
  (premultiplied, tinted in code).

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import math
import random

import numpy as np
from PIL import Image

from pixelart import save


def _smooth_noise(size: int, seed: int, octaves: int = 5) -> np.ndarray:
    """Repeatable value noise in 0..1 (several octaves of bilinear-blown-up random grids)."""
    rnd = np.random.default_rng(seed)
    out = np.zeros((size, size))
    amp, total = 1.0, 0.0
    for o in range(octaves):
        cells = 4 * 2 ** o
        grid = rnd.random((cells + 1, cells + 1))
        ys = np.linspace(0, cells, size, endpoint=False)
        y0 = ys.astype(int)
        fy = ys - y0
        xs, x0, fx = ys, y0, fy
        a = grid[np.ix_(y0, x0)]
        b = grid[np.ix_(y0, x0 + 1)]
        c = grid[np.ix_(y0 + 1, x0)]
        d = grid[np.ix_(y0 + 1, x0 + 1)]
        fxm = fx[None, :] * fx[None, :] * (3 - 2 * fx[None, :])
        fym = fy[:, None] * fy[:, None] * (3 - 2 * fy[:, None])
        layer = (a * (1 - fxm) + b * fxm) * (1 - fym) + (c * (1 - fxm) + d * fxm) * fym
        out += layer * amp
        total += amp
        amp *= 0.5
    return out / total


def summoned_moon() -> Image.Image:
    n = 128
    c = (n - 1) / 2
    r = n / 2 - 1.5
    yy, xx = np.mgrid[0:n, 0:n]
    dx, dy = (xx - c) / r, (yy - c) / r
    d2 = dx * dx + dy * dy
    inside = d2 <= 1.0
    # base: pale silver with soft dark seas
    seas = _smooth_noise(n, 1151, 5)
    sea = np.clip((seas - 0.52) * 4.0, 0, 1)
    light = 0.86 - 0.30 * sea + (_smooth_noise(n, 1152, 6) - 0.5) * 0.10
    # craters: a dark bowl, a shadowed upper-left rim and a lit lower-right rim; a few young ones throw bright rays
    rnd = random.Random(115)
    for k in range(46):
        cr = rnd.choice((1.6, 2.2, 3.0, 3.8, 5.0, 7.5)) if k > 4 else rnd.uniform(8.0, 12.0)
        a = rnd.random() * math.tau
        rr = math.sqrt(rnd.random()) * (r - cr - 2)
        cx, cy = c + math.cos(a) * rr, c + math.sin(a) * rr
        ddx, ddy = xx - cx, yy - cy
        dd = np.sqrt(ddx * ddx + ddy * ddy) / cr
        bowl = dd < 0.85
        light = np.where(bowl, light - 0.11 * (1 - dd), light)
        rim = (dd >= 0.85) & (dd < 1.15)
        side = (ddx + ddy) / (np.sqrt(ddx * ddx + ddy * ddy) + 1e-6)  # +1 lower right, -1 upper left
        light = np.where(rim, light + 0.09 * side, light)
        if k in (3, 11, 27):
            ang = np.arctan2(ddy, ddx)
            rays = (np.cos(ang * 7 + k) > 0.82) & (dd > 1.1) & (dd < 4.5)
            light = np.where(rays, light + 0.10 * (1 - (dd - 1.1) / 3.4), light)
    # darker towards the edge (the limb), and a crisp pixel edge
    limb = np.sqrt(np.clip(1 - d2, 0, 1))
    light = light * (0.62 + 0.38 * limb ** 0.6)
    light = np.clip(light, 0, 1)
    # quantise to a small palette so it reads as pixel art
    steps = np.round(light * 12) / 12
    tint = np.array([0.93, 0.95, 1.0])
    rgb = (steps[..., None] * tint[None, None, :] * 255).clip(0, 255)
    alpha = np.where(inside, 255, 0)
    img = np.dstack([rgb, alpha]).astype(np.uint8)
    return Image.fromarray(img, "RGBA")


def moon_veins() -> Image.Image:
    """Branching cracks from a few wounds, glowing red, premultiplied on black."""
    n = 128
    c = (n - 1) / 2
    r = n / 2 - 2
    glow = np.zeros((n, n))
    rnd = random.Random(1150)

    def walk(x: float, y: float, a: float, length: int, width: float, depth: int) -> None:
        for _ in range(length):
            a += rnd.uniform(-0.45, 0.45)
            x += math.cos(a) * 1.2
            y += math.sin(a) * 1.2
            if (x - c) ** 2 + (y - c) ** 2 > (r - 1) ** 2:
                return
            ix, iy = int(round(x)), int(round(y))
            for oy in range(-2, 3):
                for ox in range(-2, 3):
                    px, py = ix + ox, iy + oy
                    if 0 <= px < n and 0 <= py < n:
                        dd = math.hypot(ox, oy)
                        v = 0.85 if dd <= width * 0.5 else max(0.0, 0.28 - (dd - width * 0.5) * 0.16)
                        glow[py, px] = max(glow[py, px], v)
            if depth > 0 and rnd.random() < 0.035:
                walk(x, y, a + rnd.choice((-1, 1)) * rnd.uniform(0.5, 1.1), length // 2, max(1.0, width - 0.6), depth - 1)

    for k in range(4):
        a0 = rnd.random() * math.tau
        rr = rnd.uniform(0.15, 0.6) * r
        x0, y0 = c + math.cos(a0) * rr, c + math.sin(a0) * rr
        for b in range(rnd.randint(2, 3)):
            walk(x0, y0, rnd.random() * math.tau, rnd.randint(22, 42), 1.0, 2)
        # the wound itself
        for oy in range(-3, 4):
            for ox in range(-3, 4):
                px, py = int(x0) + ox, int(y0) + oy
                if 0 <= px < n and 0 <= py < n:
                    glow[py, px] = max(glow[py, px], max(0.0, 1 - math.hypot(ox, oy) / 3.6))
    hot = np.array([235, 36, 28])
    core = np.array([255, 150, 110])
    rgb = hot[None, None, :] * glow[..., None] + (core - hot)[None, None, :] * (glow[..., None] ** 6)
    rgb = rgb.clip(0, 255)
    alpha = (glow * 255).clip(0, 255)
    return Image.fromarray(np.dstack([rgb, alpha]).astype(np.uint8), "RGBA")


def moon_halo() -> Image.Image:
    n = 64
    yy, xx = np.mgrid[0:n, 0:n]
    d2 = ((xx - (n - 1) / 2) ** 2 + (yy - (n - 1) / 2) ** 2) / (n / 2) ** 2
    k = 3.2
    floor = math.exp(-k)
    v = np.clip((np.exp(-k * d2) - floor) / (1 - floor), 0, 1)
    c = (v * 255).round()
    return Image.fromarray(np.dstack([c, c, c, c]).astype(np.uint8), "RGBA")


def generate(tex, register) -> None:
    for name, make, what in (
            ("summoned_moon", summoned_moon, "128x128 full moon disc with seas, craters and rays (Moon Call)"),
            ("moon_veins", moon_veins, "128x128 red glowing cracks over the summoned moon (emissive, premultiplied)"),
            ("moon_halo", moon_halo, "64x64 soft round glow without rings, tinted in code (emissive, premultiplied)")):
        path = tex / f"entity/sky/{name}.png"
        save(make(), path)
        register(path, "Effects", what)
