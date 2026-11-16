#!/usr/bin/env python3
"""Smooth effect textures for fire, air and the beam clash (decision 128), and for water and earth (decision 129: drops,
splashes, foam, dust, rock chips and ice shards).

The rest of the mod is pixel art; these are not. Fire and wind read as cheap when they are hard-edged blocks of colour,
so every texture here is a soft gradient: a looping flipbook of a licking flame (white-yellow core, orange body, red
edges; and the same in blue fire's colours), smoke puffs, wind wisps, a soft round glow, a spark, a wind streak, a
shock ring, a sphere's rim, a crescent of compressed air, a swirl, a scorch mark, a star flare, and two bands that tile
round a shape (a curtain of flame, a band of wind). Everything is made here from noise and simple shapes: nothing is
copied from anywhere. The same module also draws the smooth sprites of the mod's own particles (flame, ember, smoke,
spark, air puff, wind streak, air ring), which gen_textures.py writes with its particle definitions.

Run through tools/gen_textures.py (python3 tools/gen_textures.py); the preview contact sheet is
tools/previews/vfx_textures.png.
"""
from __future__ import annotations

import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

# ---------------------------------------------------------------- noise


def _fade(t):
    return t * t * t * (t * (t * 6 - 15) + 10)


def tile_noise(w: int, h: int, cx: int, cy: int, seed: int) -> np.ndarray:
    """Value noise in 0..1 on a w x h grid that tiles: cx x cy random cells, wrapped at both edges, quintic blend."""
    rng = np.random.default_rng(seed)
    lat = rng.random((cy, cx))
    xs = np.arange(w) / w * cx
    ys = np.arange(h) / h * cy
    x0 = np.floor(xs).astype(int)
    y0 = np.floor(ys).astype(int)
    fx = _fade(xs - x0)[None, :]
    fy = _fade(ys - y0)[:, None]
    x1 = (x0 + 1) % cx
    y1 = (y0 + 1) % cy
    x0 %= cx
    y0 %= cy
    a = lat[y0][:, x0]
    b = lat[y0][:, x1]
    c = lat[y1][:, x0]
    d = lat[y1][:, x1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def fbm(w: int, h: int, cx: int, cy: int, seed: int, octaves: int = 4, gain: float = 0.5) -> np.ndarray:
    """Tiling fractal noise in 0..1 (octaves of tile_noise, each twice as fine)."""
    out = np.zeros((h, w))
    amp, total = 1.0, 0.0
    for o in range(octaves):
        out += amp * tile_noise(w, h, cx << o, cy << o, seed * 31 + o * 7919)
        total += amp
        amp *= gain
    return out / total


def sample_wrap(field: np.ndarray, x: np.ndarray, y: np.ndarray) -> np.ndarray:
    """Bilinear sample of a tiling field at fractional pixel coordinates (wrapping)."""
    h, w = field.shape
    x0 = np.floor(x).astype(int)
    y0 = np.floor(y).astype(int)
    fx = x - x0
    fy = y - y0
    x0 %= w
    y0 %= h
    x1 = (x0 + 1) % w
    y1 = (y0 + 1) % h
    return ((field[y0, x0] * (1 - fx) + field[y0, x1] * fx) * (1 - fy) + (field[y1, x0] * (1 - fx) + field[y1, x1] * fx) * fy)


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def grid(n: int, m: int | None = None):
    """Pixel centres of an n wide, m high image as x in -1..1 (left to right) and y in -1..1 (bottom to top)."""
    m = n if m is None else m
    x = (np.arange(n) + 0.5) / n * 2 - 1
    y = 1 - (np.arange(m) + 0.5) / m * 2
    return np.meshgrid(x, y)


def to_image(rgb: np.ndarray, alpha: np.ndarray) -> Image.Image:
    """Float rgb (h, w, 3) in 0..1 and alpha (h, w) in 0..1 to an RGBA image; colour kept where alpha is zero."""
    a = np.clip(alpha, 0, 1)
    px = np.dstack([np.clip(rgb, 0, 1), a])
    return Image.fromarray((px * 255 + 0.5).astype(np.uint8), "RGBA")


def white(alpha: np.ndarray, shade: np.ndarray | None = None) -> Image.Image:
    """A white (or grey, by {@code shade}) texture whose alpha carries the shape: tinted in code."""
    s = np.ones_like(alpha) if shade is None else shade
    return to_image(np.dstack([s, s, s]), alpha)


def ramp(h: np.ndarray, stops) -> np.ndarray:
    """Colour ramp: stops are (position, (r, g, b)) with positions rising; h in 0..1."""
    pos = np.array([p for p, _ in stops])
    cols = np.array([c for _, c in stops], dtype=float) / 255.0
    out = np.zeros(h.shape + (3,))
    for ch in range(3):
        out[..., ch] = np.interp(h, pos, cols[:, ch])
    return out


# fire's colours by heat: deep red at the edge, orange body, yellow, a white-hot heart
ORANGE = [(0.0, (150, 22, 4)), (0.18, (196, 42, 6)), (0.36, (240, 92, 14)), (0.55, (255, 150, 34)), (0.74, (255, 206, 86)),
        (0.9, (255, 244, 196)), (1.0, (255, 255, 244))]
# blue fire: violet-blue edge, saturated blue body, cyan, a white heart
BLUE = [(0.0, (26, 24, 140)), (0.18, (34, 52, 210)), (0.36, (40, 104, 250)), (0.55, (66, 156, 255)), (0.74, (130, 206, 255)),
        (0.9, (214, 240, 255)), (1.0, (248, 253, 255))]

# ---------------------------------------------------------------- flames


def flame_heat(n: int, frame: int, frames: int, seed: int = 11) -> np.ndarray:
    """Heat (0..1) of one frame of a licking flame, n x n: a soft teardrop whose upper part is pushed about by
    noise into tongues that lick up and tear off; the noise scrolls up by exactly its period over the loop, so the last
    frame runs into the first."""
    x, y = grid(n)
    v = (y + 1) / 2  # 0 at the bottom, 1 at the top
    t = frame / frames
    warp = fbm(n, n, 3, 3, seed + 5, octaves=3)
    detail = fbm(n, n, 4, 4, seed, octaves=5, gain=0.55)
    px = (x + 1) / 2 * n
    py = (1 - v) * n + t * n  # image rows grow downwards: adding t moves the features up
    nx = sample_wrap(warp, px * 0.6, py * 0.8) - 0.5
    nd = sample_wrap(detail, px + nx * n * 0.3, py)
    xs = x - (0.1 * np.sin(2 * math.pi * (v * 1.2 - t)) + nx * 0.7) * v ** 1.1
    w = (0.62 * np.clip(1 - v, 0, 1) ** 0.7 + 0.02) * (0.8 + 0.45 * nd)
    prof = np.exp(-(xs / w) ** 2 * 1.4)
    base = smoothstep(0.0, 0.2, v)
    # the upper part splits into tongues
    tongue = 0.5 + 0.5 * np.cos((xs / w) * math.pi * 1.7 + (nd - 0.5) * 5.0 + nx * 4.0)
    split = 1 - smoothstep(0.25, 0.75, v) * (1 - tongue) * 0.9
    heat = prof * base * split * np.clip(1 - v ** 1.4, 0, 1) * (0.5 + 1.0 * nd * (0.35 + 0.9 * v))
    core = np.exp(-(xs / (w * 0.42)) ** 2) * np.clip(1 - v * 1.25, 0, 1) ** 2 * base
    return np.clip(heat * 1.1 + core * 0.45, 0, 1)


def flame_sheet(palette, frames: int = 8, n: int = 128, cols: int = 4) -> Image.Image:
    """The flame flipbook: {@code frames} frames of n x n in a grid {@code cols} wide, coloured by heat."""
    rows = (frames + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * n, rows * n), (0, 0, 0, 0))
    for f in range(frames):
        h = flame_heat(n, f, frames)
        rgb = ramp(h, palette)
        alpha = smoothstep(0.04, 0.34, h)
        sheet.paste(to_image(rgb, alpha), ((f % cols) * n, (f // cols) * n))
    return sheet


def fire_band(palette, w: int = 128, h: int = 128, seed: int = 23) -> Image.Image:
    """A curtain of flame that tiles left to right (u): solid fire at the bottom licking up into tongues at the top. Used
    round rings and along streams with the texture scrolling upwards."""
    x, y = grid(w, h)
    v = (y + 1) / 2
    field = fbm(w, h, 4, 2, seed, octaves=4)
    warp = fbm(w, h, 3, 2, seed + 3, octaves=2)
    px = (x + 1) / 2 * w
    py = (1 - v) * h
    n = sample_wrap(field, px + (warp - 0.5) * w * 0.12, py)
    tongue = np.clip(1.15 - v * 1.25 + (n - 0.5) * 1.1, 0, 1)
    base = np.clip(1 - v * 0.9, 0, 1) ** 0.7
    heat = np.clip(tongue * base * 1.1, 0, 1)
    heat = heat ** 1.15
    rgb = ramp(heat, palette)
    alpha = smoothstep(0.05, 0.38, heat)
    return to_image(rgb, alpha)

# ---------------------------------------------------------------- smoke, wisps


def smoke_puff(n: int, seed: int) -> tuple[np.ndarray, np.ndarray]:
    """One billowing puff filling its square: a cluster of soft round lobes, the edge eaten by noise, lit from above
    (alpha, shade)."""
    rng = np.random.default_rng(seed)
    x, y = grid(n)
    dens = np.zeros_like(x)
    for _ in range(8):
        a = rng.random() * math.tau
        r = rng.random() ** 0.6 * 0.38
        cx, cy = math.cos(a) * r, math.sin(a) * r * 0.8
        s = 0.28 + rng.random() * 0.16
        dens += np.exp(-((x - cx) ** 2 + (y - cy) ** 2) / (2 * s * s))
    dens /= dens.max()
    noise = fbm(n, n, 3, 3, seed + 99, octaves=4, gain=0.5)
    dens = dens * (0.75 + 0.5 * (noise - 0.5))
    edge = 1 - smoothstep(0.72, 0.99, np.sqrt(x * x + y * y))
    dens = np.clip(dens * edge, 0, 1)
    alpha = smoothstep(0.04, 0.6, dens) * 0.95
    # light from above, gently
    shade = np.clip(0.72 + 0.2 * y + 0.18 * dens, 0.5, 1.0)
    return alpha, shade


def wisp(n: int, seed: int) -> np.ndarray:
    """A curl of wind: two or three soft strokes on a spiral, tapering at both ends (alpha)."""
    rng = np.random.default_rng(seed)
    x, y = grid(n)
    out = np.zeros_like(x)
    r = np.sqrt(x * x + y * y)
    theta = np.arctan2(y, x)
    for k in range(2 + seed % 2):
        start = rng.random() * math.tau
        span = 1.6 + rng.random() * 1.6
        r0 = 0.28 + rng.random() * 0.32
        grow = 0.12 + rng.random() * 0.18
        width = 0.035 + rng.random() * 0.04
        # angle along the stroke, unwrapped from its start
        ang = (theta - start) % math.tau
        along = ang / span
        inside = along <= 1
        radius = r0 + grow * along
        d = np.abs(r - radius)
        taper = np.sin(np.clip(along, 0, 1) * math.pi) ** 0.8
        stroke = np.exp(-(d / width) ** 2) * taper * inside
        out = np.maximum(out, stroke * (0.7 + 0.3 * rng.random()))
    noise = fbm(n, n, 4, 4, seed + 7, octaves=3)
    return np.clip(out * (0.75 + 0.5 * noise), 0, 1)


def sheet(images, n: int, cols: int = 4) -> Image.Image:
    rows = (len(images) + cols - 1) // cols
    out = Image.new("RGBA", (cols * n, rows * n), (0, 0, 0, 0))
    for i, im in enumerate(images):
        out.paste(im, ((i % cols) * n, (i // cols) * n))
    return out

# ---------------------------------------------------------------- single shapes


def glow(n: int = 128) -> Image.Image:
    """Soft round light: a gaussian that reaches nothing exactly at the edge."""
    x, y = grid(n)
    r2 = x * x + y * y
    g = (np.exp(-r2 * 4.2) - math.exp(-4.2)) / (1 - math.exp(-4.2))
    return white(np.clip(g, 0, 1))


def spark(w: int = 64, h: int = 32) -> Image.Image:
    """A hot spark with a tail: bright head on the right, a tail fading off to the left (drawn stretched along its
    velocity)."""
    x, y = grid(w, h)
    across = np.exp(-(y / 0.32) ** 2)
    head = np.exp(-((x - 0.62) / 0.2) ** 2)
    tail = np.exp(-((x - 0.62) / 1.0) ** 2) * (x < 0.62)
    a = np.clip(across * np.maximum(head, tail * 0.75), 0, 1)
    shade = np.clip(0.75 + 0.25 * head, 0, 1)
    return white(a, shade)


def streak(w: int = 256, h: int = 32) -> Image.Image:
    """A long wind streak: a thin soft line that swells towards its head (right) and fades at both ends."""
    x, y = grid(w, h)
    u = (x + 1) / 2
    along = smoothstep(0.0, 0.62, u) * (1 - smoothstep(0.8, 1.0, u))
    thick = 0.18 + 0.22 * smoothstep(0.1, 0.75, u)
    across = np.exp(-(y / thick) ** 2)
    core = np.exp(-(y / (thick * 0.35)) ** 2)
    a = np.clip(along * (across * 0.55 + core * 0.6), 0, 1)
    return white(a)


def ring(n: int = 256, radius: float = 0.8, width: float = 0.07, fill: float = 0.12, seed: int = 41) -> Image.Image:
    """A shock ring: a crisp outer edge falling off softly inwards, a faint fill, broken a little by noise."""
    x, y = grid(n)
    r = np.sqrt(x * x + y * y)
    theta = np.arctan2(y, x)
    noise = fbm(n, n, 8, 8, seed, octaves=3)
    inner = np.exp(-((r - radius) / (width * 2.6)) ** 2) * (r < radius)
    outer = np.exp(-((r - radius) / (width * 0.7)) ** 2) * (r >= radius)
    band = inner + outer
    flow = 0.75 + 0.25 * np.sin(theta * 9 + noise * 6)
    inside = fill * smoothstep(0.0, radius, r) * (r < radius)
    a = np.clip(band * flow * (0.8 + 0.4 * noise) + inside, 0, 1) * (1 - smoothstep(0.96, 1.0, r))
    return white(a)


def rim(n: int = 256, seed: int = 53) -> Image.Image:
    """The edge of a ball of air seen from anywhere: nearly clear in the middle, brightening towards the silhouette in
    swirling streaks, then gone just past it."""
    x, y = grid(n)
    r = np.sqrt(x * x + y * y)
    theta = np.arctan2(y, x)
    noise = fbm(n, n, 6, 6, seed, octaves=3)
    fres = smoothstep(0.35, 0.93, r) ** 2.2
    cut = 1 - smoothstep(0.93, 0.995, r)
    swirl = 0.65 + 0.35 * np.sin(theta * 5 + r * 9 + noise * 5)
    a = np.clip(fres * cut * swirl * 0.95 + 0.05 * (r < 0.95), 0, 1)
    return white(a)


def crescent(w: int = 256, h: int = 128, seed: int = 67) -> Image.Image:
    """A blade of compressed air seen from above, flying up the texture: a bright thin leading edge, thickest in the
    middle and thinning to the tips, with streaks of air trailing back from it."""
    x, y = grid(w, h)
    v = (y + 1) / 2
    # the leading edge: an arc highest in the middle
    edge = 0.86 - 0.62 * x * x
    behind = edge - v  # > 0 behind the edge
    thick = 0.26 * (1 - x * x) ** 0.8 + 0.02
    noise = fbm(w, h, 8, 2, seed, octaves=3)
    lead = np.exp(-(behind / 0.025) ** 2)
    body = np.exp(-np.clip(behind, 0, None) / np.maximum(thick, 1e-3) * 2.2) * (behind >= 0)
    streaks = 0.6 + 0.4 * np.sin(x * 46 + noise * 7)
    tips = 1 - smoothstep(0.82, 1.0, np.abs(x))
    a = np.clip((lead * 1.0 + body * 0.62 * streaks) * tips, 0, 1)
    shade = np.clip(0.82 + 0.18 * lead, 0, 1)
    return white(a, shade)


def swirl(n: int = 256, arms: int = 3, seed: int = 79) -> Image.Image:
    """A whirl of air: arms spiralling out from a calm middle, fading at the edge."""
    x, y = grid(n)
    r = np.sqrt(x * x + y * y)
    theta = np.arctan2(y, x)
    noise = fbm(n, n, 6, 6, seed, octaves=3)
    phase = theta * arms + np.log(np.maximum(r, 0.02)) * 4.2 + noise * 1.6
    arm = (0.5 + 0.5 * np.cos(phase)) ** 3
    window = smoothstep(0.08, 0.35, r) * (1 - smoothstep(0.7, 0.98, r))
    a = np.clip(arm * window * 0.95, 0, 1)
    return white(a)


def scorch(n: int = 128, seed: int = 89) -> Image.Image:
    """A scorch mark: charred black in the middle, burnt brown towards a ragged edge (drawn darkening the ground)."""
    x, y = grid(n)
    r = np.sqrt(x * x + y * y)
    noise = fbm(n, n, 5, 5, seed, octaves=4)
    edge = r + (noise - 0.5) * 0.45
    a = (1 - smoothstep(0.45, 0.92, edge)) * 0.9
    t = smoothstep(0.0, 0.8, edge)
    rgb = np.dstack([0.05 + 0.2 * t, 0.04 + 0.12 * t, 0.03 + 0.06 * t])
    return to_image(rgb, a)


def flare(n: int = 128) -> Image.Image:
    """A flash of light: a soft core with four long rays and four short ones."""
    x, y = grid(n)
    r = np.sqrt(x * x + y * y)
    core = np.exp(-r * r * 22) + 0.35 * np.exp(-r * r * 4)
    long_rays = np.exp(-(np.abs(x) / 0.025) ** 1.5) * np.exp(-np.abs(y) * 2.6) + np.exp(-(np.abs(y) / 0.025) ** 1.5) * np.exp(-np.abs(x) * 2.6)
    dx, dy = (x + y) / math.sqrt(2), (x - y) / math.sqrt(2)
    short = (np.exp(-(np.abs(dx) / 0.02) ** 1.5) * np.exp(-np.abs(dy) * 5.5) + np.exp(-(np.abs(dy) / 0.02) ** 1.5) * np.exp(-np.abs(dx) * 5.5)) * 0.6
    a = np.clip(core + long_rays * 0.8 + short, 0, 1) * (1 - smoothstep(0.9, 1.0, r))
    return white(a)


def wind_band(w: int = 256, h: int = 64, seed: int = 97) -> Image.Image:
    """A band of rushing wind that tiles left to right: thin streaks of different lengths and strengths, soft at the
    top and bottom edges. Scrolled along funnels, spheres and beams."""
    rng = np.random.default_rng(seed)
    xs = np.arange(w)[None, :]
    ys = np.arange(h)[:, None] + 0.5
    out = np.zeros((h, w))
    for _ in range(46):
        cy = rng.random() * h
        length = w * (0.15 + rng.random() * 0.55)
        start = rng.random() * w
        width = 0.8 + rng.random() * 2.2
        strength = 0.35 + rng.random() * 0.65
        along = ((xs - start) % w) / length
        inside = along <= 1
        taper = np.sin(np.clip(along, 0, 1) * math.pi) ** 1.2 * inside
        out = np.maximum(out, np.exp(-((ys - cy) / width) ** 2) * taper * strength)
    v = (np.arange(h) + 0.5) / h
    fade = np.sin(v * math.pi)[:, None] ** 0.6
    noise = fbm(w, h, 8, 2, seed + 1, octaves=2)
    a = np.clip(out * fade * (0.8 + 0.4 * noise) + 0.06 * fade, 0, 1)
    return white(a)

# ---------------------------------------------------------------- the particles' own sprites (white, tinted in code)


def _down(img: Image.Image, n: int) -> Image.Image:
    return img.resize((n, n), Image.LANCZOS)


def particle_flame(frame: int) -> Image.Image:
    """32x32 tongue of flame for the mod's flame particle: a white heart greying to its edge (the colour comes from the
    particle), thinning over 6 frames as it burns out."""
    h = flame_heat(128, frame * 2, 12, seed=13)
    h = h * (1 - frame * 0.09)
    alpha = smoothstep(0.05, 0.36, h)
    shade = np.clip(0.55 + 0.45 * h ** 0.7, 0, 1)
    return _down(white(alpha, shade), 32)


def particle_ember(frame: int) -> Image.Image:
    """32x32 glowing ember: a hot point in a soft halo, smaller each frame."""
    x, y = grid(32)
    s = 1 - frame * 0.18
    r2 = (x * x + y * y) / (s * s)
    a = np.clip(np.exp(-r2 * 26) + 0.55 * np.exp(-r2 * 7), 0, 1)
    shade = np.clip(0.7 + 0.3 * np.exp(-r2 * 26), 0, 1)
    return white(a, shade)


def particle_smoke(frame: int) -> Image.Image:
    """32x32 smoke puff, softer and more spread out each frame."""
    alpha, shade = smoke_puff(128, 300 + frame)
    alpha = alpha * (1 - frame * 0.07)
    return _down(white(alpha, shade), 32)


def particle_spark(frame: int) -> Image.Image:
    """32x32 spark: a bright point with four thin rays, then a fading glint."""
    x, y = grid(32)
    r = np.sqrt(x * x + y * y)
    k = 1 - frame * 0.28
    core = np.exp(-r * r * 40 / k)
    rays = (np.exp(-(np.abs(x) / 0.06) ** 2) * np.exp(-np.abs(y) * 5 / k) + np.exp(-(np.abs(y) / 0.06) ** 2) * np.exp(-np.abs(x) * 5 / k))
    return white(np.clip(core + rays * 0.8, 0, 1))


def particle_air_puff(frame: int) -> Image.Image:
    """32x32 curl of air that opens up and frays over 6 frames."""
    a = wisp(128, 500 + frame) * (1 - frame * 0.1)
    x, y = grid(128)
    a = np.maximum(a, 0.18 * np.exp(-(x * x + y * y) * 5) * (1 - frame / 6))
    return _down(white(a), 32)


def particle_wind_streak(frame: int) -> Image.Image:
    """32x32 streak of wind lying across the sprite, thinner and fainter each frame."""
    x, y = grid(128)
    u = (x + 1) / 2
    along = smoothstep(0.0, 0.6, u) * (1 - smoothstep(0.82, 1.0, u))
    bend = y - 0.12 * np.sin(u * math.pi)
    thick = (0.09 + 0.05 * smoothstep(0.1, 0.7, u)) * (1 - frame * 0.15)
    a = np.clip(along * np.exp(-(bend / thick) ** 2) * (1 - frame * 0.16), 0, 1)
    return _down(white(a), 32)


def particle_air_ring(frame: int) -> Image.Image:
    """32x32 shock ring growing over 5 frames."""
    radius = 0.35 + frame * 0.14
    return _down(ring(128, radius=radius, width=0.05 + frame * 0.01, fill=0.08, seed=200 + frame), 32)


# ---------------------------------------------------------------- decision 129: water and earth


def drop(w: int = 64, h: int = 32) -> Image.Image:
    """A flying drop of water drawn stretched along its flight: a round head on the right with a bright glint, a thin
    tail trailing off to the left (white; tinted in code)."""
    x, y = grid(w, h)
    xs = (x + 1) * 0.5 * (w / h)  # 0..2 left to right, in heights
    head_x = w / h - 0.5
    d = np.sqrt((xs - head_x) ** 2 + y ** 2)
    head = 1 - smoothstep(0.32, 0.46, d)
    tail = np.clip((xs - 0.1) / (head_x - 0.1), 0, 1) ** 1.6 * np.exp(-(y / (0.06 + 0.22 * np.clip((xs - 0.1) / head_x, 0, 1))) ** 2)
    alpha = np.clip(np.maximum(head, tail * 0.8), 0, 1)
    glint = np.exp(-(((xs - head_x - 0.1) / 0.09) ** 2 + ((y - 0.15) / 0.09) ** 2))
    shade = np.clip(0.75 + 0.25 * glint + 0.1 * y, 0, 1)
    return white(alpha, shade)


def splash_crown(n: int, seed: int) -> np.ndarray:
    """One splash thrown up: a fan of streams of water rising from the bottom middle and arcing out, each ending in a
    drop, over a low churned sheet (alpha)."""
    rng = np.random.default_rng(seed)
    x, y = grid(n)
    out = np.zeros_like(x)
    for k in range(9 + seed % 4):
        ang = (k / 10.0 - 0.45) * 2.3 + rng.normal(0, 0.12)
        reach = 0.55 + rng.random() * 0.4
        width = 0.06 + rng.random() * 0.05
        ts = np.linspace(0, 1, 40)
        px = np.sin(ang) * reach * ts
        py = -0.85 + np.cos(ang) * reach * 1.4 * ts - 0.5 * reach * ts * ts * abs(np.sin(ang))
        for t, cx, cy in zip(ts, px, py):
            r = width * (1.2 - 0.6 * t)
            out = np.maximum(out, np.exp(-(((x - cx) ** 2 + (y - cy) ** 2) / (r * r))) * (0.6 + 0.4 * t))
        out = np.maximum(out, np.exp(-(((x - px[-1]) ** 2 + (y - py[-1]) ** 2) / (width * width * 2.4))))
    sheet_ = np.exp(-((y + 0.85) / 0.1) ** 2) * (1 - smoothstep(0.35, 0.75, np.abs(x)))
    # a body of water heaped up in the middle, thinning as it rises
    body = (1 - smoothstep(0.0, 1.0, np.abs(x) / np.maximum(0.05, 0.42 * (1 - (y + 0.9) / 1.2)))) * ((y + 0.9) >= 0) * ((y + 0.9) < 1.2)
    sheet_ = np.maximum(sheet_, body * 0.85)
    noise = fbm(n, n, 6, 6, seed + 3, octaves=3)
    out = np.maximum(out, sheet_ * (0.6 + 0.4 * noise))
    return np.clip(out * (0.8 + 0.4 * noise), 0, 1)


def foam_puff(n: int, seed: int) -> tuple[np.ndarray, np.ndarray]:
    """A clump of foam: bubbles of many sizes packed together, each with a bright rim and a clearer middle (alpha,
    shade)."""
    rng = np.random.default_rng(seed)
    x, y = grid(n)
    alpha = np.zeros_like(x)
    shade = np.full_like(x, 0.85)
    for _ in range(26):
        a = rng.random() * math.tau
        rr = rng.random() ** 0.7 * 0.55
        cx, cy = math.cos(a) * rr, math.sin(a) * rr * 0.75
        r = 0.06 + rng.random() * 0.13 * (1 - rr)
        d = np.sqrt((x - cx) ** 2 + (y - cy) ** 2) / r
        body = (d < 1).astype(float)
        rim_ = np.exp(-((d - 0.9) / 0.12) ** 2)
        alpha = np.maximum(alpha, body * 0.55 + rim_ * 0.45)
        shade = np.where(d < 1, np.clip(0.8 + 0.2 * rim_ + 0.15 * (y - cy) / r, 0, 1), shade)
    edge = 1 - smoothstep(0.7, 0.98, np.sqrt(x * x + y * y))
    return np.clip(alpha * edge, 0, 1), shade


def dust_puff(n: int, seed: int) -> tuple[np.ndarray, np.ndarray]:
    """A puff of dust: like smoke, but grainy and ragged at its edge (alpha, shade)."""
    alpha, shade = smoke_puff(n, seed)
    grain = fbm(n, n, 16, 16, seed + 31, octaves=3, gain=0.6)
    alpha = np.clip(alpha * (0.55 + 0.9 * grain) - 0.08 * (1 - grain), 0, 1)
    return alpha, np.clip(shade * (0.85 + 0.25 * grain), 0, 1)


def rock_chip(n: int, seed: int) -> tuple[np.ndarray, np.ndarray]:
    """A chip of rock: an irregular stone with flat faces, lit from the top left, a darker crack across it (alpha,
    shade)."""
    rng = np.random.default_rng(seed)
    x, y = grid(n)
    k = 6 + seed % 3
    angs = np.sort(rng.random(k) * math.tau)
    rad = 0.45 + rng.random(k) * 0.4
    theta = np.arctan2(y, x)
    r = np.sqrt(x * x + y * y)
    # the outline: straight edges between the corners (each face lit by its own facing)
    edge_r = np.zeros_like(x)
    facet = np.zeros_like(x)
    for i in range(k):
        a0, a1 = angs[i], angs[(i + 1) % k] + (math.tau if i == k - 1 else 0)
        p0 = np.array([math.cos(a0) * rad[i], math.sin(a0) * rad[i]])
        p1 = np.array([math.cos(a1) * rad[(i + 1) % k], math.sin(a1) * rad[(i + 1) % k]])
        inside = ((theta - a0) % math.tau) <= ((a1 - a0) % math.tau)
        # distance along the ray to the edge p0-p1
        dvec = p1 - p0
        nrm = np.array([dvec[1], -dvec[0]])
        nrm = nrm / (np.linalg.norm(nrm) + 1e-9)
        dist = abs(float(np.dot(p0, nrm)))
        cosang = np.cos(theta) * nrm[0] + np.sin(theta) * nrm[1]
        er = np.where(cosang > 1e-3, dist / np.maximum(cosang, 1e-3), 2.0)
        edge_r = np.where(inside, er, edge_r)
        light = 0.5 + 0.5 * (-nrm[0] * 0.6 + nrm[1] * 0.8)
        facet = np.where(inside, light, facet)
    alpha = 1 - smoothstep(edge_r - 0.04, edge_r + 0.01, r)
    core = 1 - smoothstep(0.0, 1.0, r / np.maximum(edge_r, 0.05))
    noise = fbm(n, n, 8, 8, seed + 5, octaves=3)
    shade = np.clip(0.45 + 0.3 * facet * (1 - core) + 0.35 * core * (0.6 + 0.4 * (y - x) * 0.5) + 0.15 * (noise - 0.5), 0.2, 1)
    crack = np.exp(-((y - 0.3 * x - (rng.random() - 0.5) * 0.4) / 0.025) ** 2) * (r < 0.5)
    shade = shade * (1 - 0.5 * crack)
    return np.clip(alpha, 0, 1), shade


def ice_shard(n: int, seed: int) -> tuple[np.ndarray, np.ndarray]:
    """A shard of ice: a long sharp crystal at a slant, its edges bright, its body clear with a pale core (alpha,
    shade)."""
    rng = np.random.default_rng(seed)
    x, y = grid(n)
    a = rng.random() * math.pi
    u = x * math.cos(a) + y * math.sin(a)
    v = -x * math.sin(a) + y * math.cos(a)
    length = 0.75 + rng.random() * 0.2
    width = 0.12 + rng.random() * 0.1
    half = width * (1 - np.abs(u) / length)
    inside = (np.abs(u) < length) & (np.abs(v) < half)
    edge = np.exp(-((np.abs(v) - half) / 0.025) ** 2) * (np.abs(u) < length)
    alpha = np.clip(inside * 0.45 + edge * 0.7, 0, 1)
    shade = np.clip(0.75 + 0.25 * edge + 0.15 * (v > 0), 0, 1)
    return alpha, shade

# ---------------------------------------------------------------- output


ENTITY_TEXTURES = {
    "flame": (lambda: flame_sheet(ORANGE), "512x256 flipbook: 8 frames of a licking flame, orange fire"),
    "flame_blue": (lambda: flame_sheet(BLUE), "512x256 flipbook: 8 frames of a licking flame, blue fire"),
    "fire_band": (lambda: fire_band(ORANGE), "128x128 curtain of flame tiling left to right, orange fire"),
    "fire_band_blue": (lambda: fire_band(BLUE), "128x128 curtain of flame tiling left to right, blue fire"),
    "smoke": (lambda: sheet([white(*smoke_puff(128, 7 + i)) for i in range(8)], 128), "512x256: 8 smoke puffs (white, tinted in code)"),
    "wisp": (lambda: sheet([white(wisp(128, 40 + i)) for i in range(8)], 128), "512x256: 8 curls of wind (white)"),
    "glow": (glow, "128x128 soft round light (white)"),
    "spark": (spark, "64x32 spark with a tail, stretched along its flight (white)"),
    "streak": (streak, "256x32 wind streak, head to the right (white)"),
    "ring": (ring, "256x256 shock ring (white)"),
    "rim": (rim, "256x256 edge of a ball of air, the silhouette of a sphere (white)"),
    "crescent": (crescent, "256x128 blade of compressed air flying up the texture (white)"),
    "swirl": (swirl, "256x256 whirl of air (white)"),
    "scorch": (scorch, "128x128 scorch mark (drawn darkening the ground)"),
    "flare": (flare, "128x128 star flare of a flash (white)"),
    "wind_band": (wind_band, "256x64 band of wind streaks tiling left to right (white)"),
    # decision 129: water and earth
    "drop": (drop, "64x32 flying drop of water stretched along its flight, head to the right (white)"),
    "splash": (lambda: sheet([white(splash_crown(128, 300 + i)) for i in range(8)], 128), "512x256: 8 splashes thrown up (white)"),
    "foam": (lambda: sheet([white(*foam_puff(128, 320 + i)) for i in range(8)], 128), "512x256: 8 clumps of foam (white)"),
    "dust": (lambda: sheet([white(*dust_puff(128, 340 + i)) for i in range(8)], 128), "512x256: 8 grainy dust puffs (white, tinted in code)"),
    "rock": (lambda: sheet([white(*rock_chip(64, 360 + i)) for i in range(8)], 64), "256x128: 8 chips of rock (grey, tinted in code)"),
    "shard": (lambda: sheet([white(*ice_shard(64, 380 + i)) for i in range(8)], 64), "256x128: 8 shards of ice (white)"),
}

PARTICLE_SPRITES = {
    "flame": particle_flame,
    "ember": particle_ember,
    "smoke": particle_smoke,
    "spark": particle_spark,
    "air_puff": particle_air_puff,
    "wind_streak": particle_wind_streak,
    "air_ring": particle_air_ring,
}


def generate(tex: Path, register) -> None:
    """Writes every effect texture into textures/entity/vfx/ and the preview contact sheet."""
    made = []
    for name, (fn, desc) in ENTITY_TEXTURES.items():
        img = fn()
        path = tex / f"entity/vfx/{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        img.save(path, optimize=True)
        register(path, "Effects", f"{desc}; smooth effect texture, decision 128")
        made.append((name, img))
    preview(made, Path(__file__).resolve().parent / "previews/vfx_textures.png")


def preview(made, out: Path | None) -> None:
    """A contact sheet of the textures over dark night blue and over a bright sky, so both lights can be judged."""
    if out is None:
        return
    cell = 220
    cols = 4
    rows = (len(made) + cols - 1) // cols
    img = Image.new("RGB", (cols * cell * 2, rows * (cell + 16)), (24, 24, 30))
    d = ImageDraw.Draw(img)
    for i, (name, tex) in enumerate(made):
        sc = min((cell - 8) / tex.width, (cell - 8) / tex.height)
        small = tex.resize((max(1, int(tex.width * sc)), max(1, int(tex.height * sc))), Image.LANCZOS)
        for half, bg in enumerate([(16, 18, 34, 255), (150, 190, 230, 255)]):
            back = Image.new("RGBA", small.size, bg)
            back.alpha_composite(small)
            x = ((i % cols) * 2 + half) * cell + 4
            y = (i // cols) * (cell + 16) + 4
            img.paste(back.convert("RGB"), (x, y))
        d.text(((i % cols) * 2 * cell + 4, (i // cols) * (cell + 16) + cell - 4), name, fill=(240, 240, 240))
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out)
