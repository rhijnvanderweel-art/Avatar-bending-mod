"""32x32 ability symbols: a framed, lit tile in the element's colours with a shaded pictogram of what the ability
does (a projectile with its trail, a wall facing an arrow, a figure riding something ...).

Called from tools/gen_textures.py. Output: textures/gui/sprites/ability/<group>/<name>.png, which is the sprite
id AbilityDef.iconPath() points at (avatarbending:ability/air/gust ...). Used by the fighting hotbar, the skill tree,
the info panel and the unlock toast. The game draws them at 16x16 GUI units, so at GUI scale 2 every one of the 32
pixels shows; the subjects are kept big and high-contrast so they still read when shrunk to 16 px.

How a symbol is built (all original pixel art, drawn by code):
- The tile: a dark background in the element's 5-tone ramp, brighter towards the top centre (a soft spotlight behind
  the subject, dithered between tones), a faint element texture (wind curls, ripples, rising embers, strata, sparks,
  veins, stars) and an inset edge; around it a bevelled frame (dark rim, lit top-left with a shine, shaded
  bottom-right) with rounded corners.
- The pictogram: built from objects (discs, ellipses, polygons, tapered strokes, arcs). Each object is filled
  from a named colour ramp of 3-5 tones (dark to light) with a shading function (sphere, linear, along a stroke), gets
  an automatic rim light on its top-left edge and shade on its bottom-right edge, a 1-px outline in a dark shade of
  its own colour, and optionally a pixel glow halo. Motion streaks fade out towards the tail, sparkles and small
  particles add life.
- Families: air orange/yellow/cream, water blues, fire reds/oranges/gold, earth greens and browns, lightning electric
  blue/violet/white, blood crimson, avatar light blue with the four element colours. The Avatar State moves carry four
  small gems in the element colours on the frame corners.
- Full moon: every water symbol the game can show while its full-moon version is active (Sprites.ability: water
  element, not passive) also gets <name>_moon.png, the same pictogram redrawn with the night palette: a deep night-blue
  tile with stars, silvery glyph colours and a small full moon on the top right corner. The two bloodbending Avatar
  State moves (water element) get a crimson night version the same way.
"""
from __future__ import annotations

import math
from pathlib import Path
from typing import Callable

import numpy as np
from PIL import Image
from scipy import ndimage

from pixelart import hexc, save

S = 32  # tile size
_J, _I = np.mgrid[0:S, 0:S]
X = _I + 0.5  # pixel centres
Y = _J + 0.5
BAYER2 = np.array([[0.125, 0.625], [0.875, 0.375]])[_J % 2, _I % 2]
BAYER4 = ((np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) + 0.5) / 16)[_J % 4, _I % 4]


def rgb(h: str) -> np.ndarray:
    return np.array(hexc(h)[:3], float)


# ------------------------------------------------------------------------------------------------ palettes
# Every ramp runs dark -> light. Glyph code paints with ramp names; a theme can swap any ramp (the full-moon themes
# swap the water, people and highlight ramps for night colours).

BASE_RAMPS = {
    # people and things
    "skin": ["#5a321c", "#9c6038", "#d89a6c", "#f8cca0"],
    "person": ["#4a443c", "#8e8472", "#cfc4ac", "#f6efe0"],
    "cloth": ["#4a443c", "#8e8472", "#cfc4ac", "#f6efe0"],
    "white": ["#767e92", "#b6bed2", "#e8eefa", "#ffffff"],
    "hostile": ["#4a060c", "#a3161e", "#ee3c2c", "#ff9884"],
    "steel": ["#2a2e3a", "#585e70", "#959bae", "#d0d5e2", "#ffffff"],
    "wood": ["#33200c", "#5e3a1a", "#8c5a2c", "#bc8446", "#e4b474"],
    "good": ["#10400c", "#2a8420", "#66c848", "#c0f29a"],
    "eye": ["#0a0a0e", "#ffffff"],
    "shadow": ["#000000", "#000000"],
    # air
    "wind": ["#a84e10", "#e88224", "#ffb83e", "#ffe6a0", "#fffcf0"],
    "pale": ["#8e5e30", "#cf9c5e", "#f2d6a2", "#fff6e0"],
    # water
    "water": ["#113888", "#1c5fc8", "#3790ea", "#84c8ff", "#e4f6ff"],
    "ice": ["#2a6aa4", "#58b0e0", "#9fe2fa", "#e6fbff", "#ffffff"],
    "foam": ["#76b4de", "#c2eaff", "#ffffff"],
    # fire
    "flame": ["#8e0e16", "#dc261c", "#ff7216", "#ffc038", "#fff4be"],
    "gold": ["#7e4206", "#c88016", "#ffc436", "#fff09c"],
    "char": ["#1a0c08", "#36201a", "#5a3a2c", "#82584a"],
    # earth
    "rock": ["#3a2810", "#604222", "#8a6638", "#b8925c", "#e4cc94"],
    "stone": ["#34302a", "#5c5648", "#888070", "#b6ae98", "#e2dcc6"],
    "grass": ["#1a4612", "#367624", "#62a63a", "#a4d66c"],
    "dust": ["#6e5a3e", "#a08a64", "#c8b48c", "#ece0c0"],
    # lightning
    "bolt": ["#3c22c0", "#6c52ff", "#5ec4ff", "#c4eeff", "#ffffff"],
    "violet": ["#34168a", "#6430d0", "#9c6cff", "#d6beff"],
    "cloud": ["#1c1830", "#383252", "#5c567c", "#8c86ae"],
    # blood
    "blood": ["#540514", "#9c0c26", "#dc2844", "#ff687e", "#ffc6d0"],
    # avatar: the glow and the four elements
    "spirit": ["#1a64cc", "#38a8f6", "#88dcff", "#d4f6ff", "#ffffff"],
    "a": ["#9e4c0c", "#ec861c", "#ffbe48", "#fff0b0"],
    "w": ["#103892", "#2866dc", "#56a6ff", "#b6deff"],
    "f": ["#860e0e", "#de281c", "#ff7a28", "#ffd07e"],
    "e": ["#1a5412", "#3a9628", "#74ca46", "#c2ee8e"],
    "moon": ["#968a60", "#cec08a", "#faeec0", "#fffcec"],
    "hair": ["#160e0a", "#2e2018", "#4c3626"],
    "arrow": ["#173f86", "#2f78d4", "#73b8ff"],
}

# per element: tile background ramp, frame ramp (rim, shade, main, light, shine), outline ink, glow colour, the
# faint background texture, and ramp overrides
THEMES = {
    "air": {"bg": ["#240d03", "#3e1b08", "#5a2b0e", "#763c13", "#93521b"],
            "frame": ["#221002", "#a4521a", "#e8892b", "#fabf52", "#fff2c4"],
            "ink": "#1c0a02", "glow": "#ffcf6e", "motif": "air", "bald": True,
            "ramps": {"cloth": ["#7e360a", "#cc6a1c", "#ffa238", "#ffd47c"]}},
    "water": {"bg": ["#020a22", "#051840", "#0a265e", "#11367c", "#1a489a"],
              "frame": ["#020a1e", "#1c58a6", "#4a9cf0", "#98d2ff", "#e6f6ff"],
              "ink": "#020a1e", "glow": "#7cc6ff", "motif": "water",
              "ramps": {"cloth": ["#163a78", "#2b66b6", "#589ee6", "#9cd0ff"]}},
    # the water symbols under a full moon: night blue tile with stars, silvery glyphs, a small moon on the corner
    "water_moon": {"bg": ["#010209", "#03071a", "#070d2c", "#0c1540", "#121e54"],
                   "frame": ["#020310", "#3a4276", "#7c88be", "#bac4ea", "#f2f4ff"],
                   "ink": "#010209", "glow": "#9aa8f0", "motif": "night", "moon": True,
                   "ramps": {"water": ["#141a4e", "#263280", "#4252b0", "#7a8cda", "#ccd5ff"],
                             "ice": ["#2a3474", "#5060a6", "#8898dc", "#c6d0ff", "#f2f4ff"],
                             "foam": ["#6672ac", "#a8b2e2", "#eef1ff"],
                             "cloth": ["#181c40", "#2c346e", "#4a569e", "#8894d2"],
                             "person": ["#2e3248", "#646a88", "#a2a8c4", "#dfe3f2"],
                             "skin": ["#3e3044", "#76627a", "#b4a2b8", "#e6dcea"],
                             "white": ["#5a6288", "#9aa4cc", "#dce2fa", "#f6f8ff"],
                             "hostile": ["#3c081c", "#8a1e3c", "#dc4c6a", "#ff9eb0"],
                             "cloud": ["#0a0c1e", "#1a1e3a", "#2e3458", "#4a527c"],
                             "bolt": ["#3a3a9a", "#6a70d8", "#a8b4ff", "#e2e8ff", "#ffffff"]}},
    "fire": {"bg": ["#1c0306", "#36070c", "#520c12", "#6e1418", "#8a1e1c"],
             "frame": ["#1c0305", "#a01e1e", "#ff5a2e", "#ffa04a", "#ffe6a0"],
             "ink": "#1a0304", "glow": "#ff9a3a", "motif": "fire",
             "ramps": {"cloth": ["#5a0c10", "#a81c20", "#e0402c", "#ff8a5a"],
                       "hostile": ["#2a2e3a", "#7a8094", "#c8cedc", "#ffffff"]}},
    "earth": {"bg": ["#0a1605", "#15260b", "#1f3811", "#2a4a18", "#375c21"],
              "frame": ["#0a1505", "#4a7a2a", "#86c25a", "#bfe48c", "#f0ffd0"],
              "ink": "#0b1305", "glow": "#d6ec9a", "motif": "earth",
              "ramps": {"cloth": ["#1e4a14", "#3a7a26", "#68aa3e", "#a8d870"]}},
    "lightning": {"bg": ["#04051a", "#0a0d32", "#11164c", "#191f64", "#22297c"],
                  "frame": ["#04051a", "#4a52c0", "#8a9cff", "#c4ceff", "#f4f6ff"],
                  "ink": "#03041a", "glow": "#8c7cff", "motif": "lightning",
                  "ramps": {"cloth": ["#5a0c10", "#a81c20", "#e0402c", "#ff8a5a"]}},
    "blood": {"bg": ["#14020a", "#280614", "#3e0a1e", "#561028", "#6e1834"],
              "frame": ["#140208", "#8a1430", "#e8405e", "#ff8aa0", "#ffe0e8"],
              "ink": "#120107", "glow": "#ff4a6a", "motif": "blood",
              "ramps": {"cloth": ["#2a2238", "#4a3e5e", "#76688c", "#a89abc"]}},
    # the bloodbending Avatar State moves under a full moon: crimson night with a silver moon
    "blood_moon": {"bg": ["#040108", "#0c0314", "#160622", "#200a30", "#2a103e"],
                   "frame": ["#04010a", "#5e2648", "#a85a84", "#dca4c0", "#fff0f6"],
                   "ink": "#030006", "glow": "#d0507a", "motif": "night", "moon": True,
                   "ramps": {"blood": ["#40061a", "#7e1232", "#c42c52", "#f06a8a", "#ffccd8"],
                             "cloth": ["#16122a", "#2c2448", "#4a3e6c", "#7c70a0"],
                             "person": ["#2e2a40", "#625a7e", "#a098ba", "#e0dcee"],
                             "skin": ["#3a2a3c", "#6e5670", "#ae96ae", "#e4d6e4"],
                             "white": ["#5c5a80", "#9c9ac4", "#dedcf6", "#f8f6ff"]}},
    "avatar": {"bg": ["#040918", "#0a132e", "#111e46", "#192a60", "#22387a"],
               "frame": ["#040814", "#2a78c6", "#6cd0ff", "#b8ecff", "#ffffff"],
               "ink": "#030712", "glow": "#7fd8ff", "motif": "avatar",
               "ramps": {}},
}

ELEMENT_GEMS = (("a", (2, 2)), ("w", (29, 2)), ("e", (2, 29)), ("f", (29, 29)))

# ------------------------------------------------------------------------------------------------ shapes
# Masks are boolean 32x32 arrays tested at pixel centres; coordinates are tile pixels (pixel x covers x..x+1).


def m_disc(cx, cy, r):
    return (X - cx) ** 2 + (Y - cy) ** 2 <= r * r


def m_ell(cx, cy, rx, ry, rot=0.0):
    c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))
    u = (X - cx) * c + (Y - cy) * s
    v = -(X - cx) * s + (Y - cy) * c
    return (u / rx) ** 2 + (v / ry) ** 2 <= 1


def m_ring(cx, cy, r0, r1):
    d2 = (X - cx) ** 2 + (Y - cy) ** 2
    return (d2 > r0 * r0) & (d2 <= r1 * r1)


def m_rect(x0, y0, x1, y1):
    """Inclusive pixel rectangle."""
    return (_I >= x0) & (_I <= x1) & (_J >= y0) & (_J <= y1)


def m_poly(pts):
    res = np.zeros((S, S), bool)
    n = len(pts)
    for i in range(n):
        (x0, y0), (x1, y1) = pts[i], pts[(i + 1) % n]
        if y0 == y1:
            continue
        res ^= ((y0 > Y) != (y1 > Y)) & (X < (x1 - x0) * (Y - y0) / (y1 - y0) + x0)
    return res


def stroke(pts, w0, w1=None):
    """Thick polyline; w0 is the width at the start (or a function of the position 0..1 along it), w1 at the end.
    Returns the mask and, per pixel, the position 0..1 along the stroke (for gradients)."""
    if w1 is None:
        w1 = w0
    width = w0 if callable(w0) else (lambda s: w0 + (w1 - w0) * s)
    p = np.array(pts, float)
    if len(p) == 1:
        p = np.vstack([p, p + 1e-3])
    seg = p[1:] - p[:-1]
    ln = np.hypot(seg[:, 0], seg[:, 1])
    cum = np.concatenate([[0.0], np.cumsum(ln)])
    tot = cum[-1] or 1.0
    inside = np.zeros((S, S), bool)
    best = np.full((S, S), np.inf)
    pos = np.zeros((S, S))
    for i in range(len(seg)):
        (ax, ay), (dx, dy) = p[i], seg[i]
        l2 = dx * dx + dy * dy
        u = np.clip(((X - ax) * dx + (Y - ay) * dy) / l2, 0, 1) if l2 > 0 else np.zeros((S, S))
        d = np.hypot(X - (ax + u * dx), Y - (ay + u * dy))
        s = (cum[i] + u * ln[i]) / tot
        ok = d <= np.vectorize(width)(s) / 2 if callable(w0) else d <= (w0 + (w1 - w0) * s) / 2
        closer = ok & (d < best)
        best = np.where(closer, d, best)
        pos = np.where(closer, s, pos)
        inside |= ok
    return inside, pos


def m_line(pts, w):
    return stroke(pts, w)[0]


def arcpts(cx, cy, r, a0, a1, n=48, ry=None):
    ry = r if ry is None else ry
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + ry * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def bez(p0, p1, p2, p3, n=40):
    out = []
    for i in range(n + 1):
        t = i / n
        a, b, c, d = (1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3
        out.append((a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1]))
    return out


def curl(x0, y0, x1, r, up=True, turns=0.85, n=40):
    """A straight streak from (x0, y0) to (x1, y0) ending in a spiral curl that rolls over the top (or the bottom)."""
    pts = [(x0, y0), (x1, y0)]
    cy = y0 - r if up else y0 + r
    for i in range(1, n + 1):
        t = i / n
        ang = math.radians(90 - 360 * turns * t if up else -90 + 360 * turns * t)
        rr = r * (1 - 0.5 * t)
        pts.append((x1 + rr * math.cos(ang), cy + rr * math.sin(ang)))
    return pts


def rot_pts(pts, cx, cy, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [(cx + (x - cx) * c - (y - cy) * s, cy + (x - cx) * s + (y - cy) * c) for x, y in pts]


# shading functions: 0 = darkest, 1 = brightest


def sh_lin(x0, y0, x1, y1):
    """0 at (x0, y0) rising to 1 at (x1, y1)."""
    dx, dy = x1 - x0, y1 - y0
    return np.clip(((X - x0) * dx + (Y - y0) * dy) / (dx * dx + dy * dy), 0, 1)


def sh_sph(cx, cy, r, lx=-0.55, ly=-0.65):
    """A ball lit from the top left."""
    dx, dy = (X - cx) / r, (Y - cy) / r
    nz = np.sqrt(np.clip(1 - dx * dx - dy * dy, 0, 1))
    lz = math.sqrt(max(0.0, 1 - lx * lx - ly * ly))
    return np.clip(dx * lx + dy * ly + nz * lz, 0, 1)


def sh_rad(cx, cy, r):
    return np.clip(1 - np.hypot(X - cx, Y - cy) / r, 0, 1)


def _shift(a, dx, dy, fill=False):
    """b[y, x] = a[y + dy, x + dx] (fill outside)."""
    out = np.full_like(a, fill)
    ys, yd = slice(max(0, -dy), S - max(0, dy)), slice(max(0, dy), S - max(0, -dy))
    xs, xd = slice(max(0, -dx), S - max(0, dx)), slice(max(0, dx), S - max(0, -dx))
    out[ys, xs] = a[yd, xd]
    return out


N4 = ((1, 0), (-1, 0), (0, 1), (0, -1))


def _dilate4(m):
    out = m.copy()
    for dx, dy in N4:
        out |= _shift(m, dx, dy)
    return out


def _erode4(m):
    out = m.copy()
    for dx, dy in N4:
        out &= _shift(m, dx, dy)
    return out


# ------------------------------------------------------------------------------------------------ the tile


def _motif(kind: str) -> tuple[np.ndarray, np.ndarray]:
    """The faint background texture of a theme: (pixels one tone lighter, pixels two tones lighter)."""
    one = np.zeros((S, S), bool)
    two = np.zeros((S, S), bool)
    rng = np.random.default_rng(7)
    if kind == "air":
        one |= m_line(curl(3, 7.5, 10, 2.2, True), 1.0)
        one |= m_line(curl(17, 26.5, 25, 2.2, False), 1.0)
        one |= m_line([(20, 4.5), (27, 4.5)], 1.0)
        one |= m_line([(4, 23.5), (9, 23.5)], 1.0)
    elif kind == "water":
        for cx, cy in ((6, 6), (25, 25), (25, 7), (6, 25), (16, 28)):
            one |= m_line(arcpts(cx, cy, 2.6, 200, 340, 12), 1.0)
        for x, y in ((10, 4), (21, 27), (28, 16), (3, 15)):
            one |= m_ring(x + 0.5, y + 0.5, 0.4, 1.3)
    elif kind == "fire":
        for _ in range(14):
            x, y = rng.integers(3, 29), rng.integers(3, 29)
            (two if y > 18 and rng.random() < 0.5 else one)[y, x] = True
            if rng.random() < 0.5:
                one[min(28, y + 1), x] = True
        one |= m_poly([(3, 29), (5, 24), (7, 29)]) | m_poly([(24, 29), (26.5, 23), (29, 29)])
        one |= m_poly([(12, 29), (14, 25.5), (16, 29)])
    elif kind == "earth":
        one |= m_line([(3, 24.5), (8, 23.5), (13, 24.5), (19, 23.5), (24, 24.5), (29, 23.5)], 1.0)
        one |= m_line([(3, 27.5), (11, 28.5), (17, 27.5), (29, 28.5)], 1.0)
        for x, y in ((6, 5), (24, 8), (27, 4), (4, 14), (27, 18), (9, 26)):
            one |= m_rect(x, y, x + 1, y)
            two |= m_rect(x, y, x, y)
    elif kind == "lightning":
        one |= m_line([(3, 9), (6, 7), (5, 5), (9, 3)], 1.0)
        one |= m_line([(29, 21), (26, 24), (27, 26), (23, 29)], 1.0)
        for x, y in ((25, 5), (6, 25), (28, 12), (3, 18)):
            two[y, x] = True
    elif kind == "blood":
        one |= m_line([(3, 26), (6, 23), (6, 19), (9, 16)], 1.0) | m_line([(6, 23), (10, 24)], 1.0)
        one |= m_line([(29, 6), (26, 9), (26, 13), (23, 15)], 1.0) | m_line([(26, 9), (22, 8)], 1.0)
        for x, y in ((25, 25), (7, 7)):
            one |= m_disc(x + 0.5, y + 0.5, 1.1)
    elif kind in ("night", "avatar"):
        for x, y in ((5, 5), (11, 3), (19, 6), (4, 13), (27, 15), (8, 21), (24, 23), (14, 27), (28, 27), (4, 28)):
            (two if (x + y) % 3 == 0 else one)[y, x] = True
        for x, y in ((8, 9), (25, 19)):
            one |= m_rect(x - 1, y, x + 1, y) | m_rect(x, y - 1, x, y + 1)
            two[y, x] = True
    return one, two


_SHAPE = np.ones((S, S), bool)
for _x, _y in ((0, 0), (1, 0), (0, 1)):
    for _fx, _fy in ((_x, _y), (S - 1 - _x, _y), (_x, S - 1 - _y), (S - 1 - _x, S - 1 - _y)):
        _SHAPE[_fy, _fx] = False
_RIM = _SHAPE & ~_erode4(_SHAPE)
_INNER1 = _erode4(_SHAPE)
_RING = _INNER1 & ~_erode4(_INNER1)
_CONTENT = _erode4(_INNER1)


class Obj:
    """One part of a pictogram, painted from colour ramps; committed to the icon with outline, rim light and glow."""

    def __init__(self, ic: "Icon", outline=True, bevel=True, glow=None):
        self.ic = ic
        self.outline = outline
        self.bevel = bevel
        self.glow = glow
        self.idx = np.full((S, S), -1)
        self.rid = np.zeros((S, S), int)
        self.a = np.ones((S, S))

    def paint(self, mask, ramp, t=1.0, lo=0, hi=-1, dither=False, alpha=1.0):
        """Fill mask from ramp: t (0..1, scalar or per pixel) picks the tone between lo and hi."""
        rid = self.ic.ramp(ramp)
        n = len(self.ic.ramps[rid])
        lo = n + lo if lo < 0 else lo
        hi = n + hi if hi < 0 else hi
        t = np.broadcast_to(np.clip(np.asarray(t, float), 0, 1), (S, S))
        v = lo + t * (hi - lo)
        q = np.clip(np.floor(v + (BAYER2 if dither else 0.5)).astype(int), min(lo, hi), max(lo, hi))
        self.idx[mask] = q[mask]
        self.rid[mask] = rid
        self.a[mask] = np.broadcast_to(np.asarray(alpha, float), (S, S))[mask]
        return self

    def tone(self, mask, ramp, i, alpha=1.0):
        return self.paint(mask, ramp, 1.0, i, i, alpha=alpha)

    def erase(self, mask):
        self.idx[mask] = -1
        return self

    def mask(self):
        return self.idx >= 0

    def __enter__(self):
        return self

    def __exit__(self, *exc):
        if exc[0] is None:
            self.ic.commit(self)


class Icon:
    """A 32x32 symbol being drawn in one theme."""

    def __init__(self, theme: str, avatar_move: bool = False):
        self.th = THEMES[theme]
        self.ramps: list[np.ndarray] = []
        self.rids: dict[str, int] = {}
        self.ink = rgb(self.th["ink"])
        self.avatar_move = avatar_move
        self.occ = np.zeros((S, S), bool)
        self.c = self._background()

    def ramp(self, name: str) -> int:
        if name not in self.rids:
            hexes = self.th["ramps"].get(name) or BASE_RAMPS[name]
            self.rids[name] = len(self.ramps)
            self.ramps.append(np.array([rgb(h) for h in hexes]))
        return self.rids[name]

    def obj(self, outline=True, bevel=True, glow=None) -> Obj:
        """glow: True (theme glow colour), a hex colour, or (colour, radius, strength)."""
        return Obj(self, outline, bevel, glow)

    def _background(self) -> np.ndarray:
        bg = np.array([rgb(h) for h in self.th["bg"]])
        ty = (Y - 2) / 28
        rd = np.hypot(X - 16, (Y - 13) * 1.1) / 17
        v = np.clip(0.6 * (1 - rd) + 0.4 * (1 - ty), 0, 1) * 3.3
        # dithered only across the middle of each step between two tones, flat bands elsewhere
        idx = np.clip(np.floor(v) + ((v - np.floor(v)) > 0.5 + (BAYER4 - 0.5) * 0.6), 0, 3).astype(int)
        one, two = _motif(self.th["motif"])
        idx = np.where(two, np.minimum(idx + 2, 4), np.where(one, np.minimum(idx + 1, 4), idx))
        c = bg[idx]
        # inset: the content edge is shaded on the top and left, lit on the bottom and right
        edge = _CONTENT & ~_erode4(_CONTENT)
        top_left = edge & ((_J == 2) | (_I == 2))
        c[top_left] = c[top_left] * 0.55 + self.ink * 0.45
        bottom_right = edge & ~top_left
        fr = rgb(self.th["frame"][2])
        c[bottom_right] = c[bottom_right] * 0.8 + fr * 0.2
        return c

    def commit(self, o: Obj) -> None:
        m = o.mask()
        if not m.any():
            return
        idx = o.idx.copy()
        top = np.array([len(r) - 1 for r in self.ramps])[o.rid]
        if o.bevel:
            up, lf, dn, rt = _shift(m, 0, -1), _shift(m, -1, 0), _shift(m, 0, 1), _shift(m, 1, 0)
            thick = (up | dn) & (lf | rt)
            hl = m & thick & (~up | ~lf)
            sh = m & thick & (~dn | ~rt) & ~hl
            if o.bevel in (True, "hl"):
                idx = np.where(hl, np.minimum(idx + 1, top), idx)
            if o.bevel in (True, "sh"):
                idx = np.where(sh, np.maximum(idx - 1, 0), idx)
        if o.glow:
            g = o.glow
            if g is True:
                g = (self.th["glow"], 2.5, 0.45)
            elif isinstance(g, str):
                g = (g, 2.5, 0.45)
            col, r, amax = rgb(g[0]), g[1], g[2]
            d = ndimage.distance_transform_edt(~m)
            a = np.where((d > 1.0) & (d <= r + 1.0), amax * (1 - (d - 1.0) / (r + 0.75)), 0.0)
            a = np.ceil(a / amax * 3) / 3 * amax
            a = np.where(self.occ, a * 0.35, a)
            self.c = self.c * (1 - a[..., None]) + col * a[..., None]
        if o.outline:
            out = _dilate4(m) & ~m
            if o.outline == "sep":
                out &= self.occ
            oc = np.zeros((S, S, 3))
            done = np.zeros((S, S), bool)
            fixed = rgb(o.outline) if isinstance(o.outline, str) and o.outline.startswith("#") else None
            for dx, dy in N4:
                nb = out & _shift(m, dx, dy) & ~done
                if not nb.any():
                    continue
                if fixed is not None:
                    oc[nb] = fixed
                else:
                    nrid = _shift(o.rid, dx, dy, 0)
                    for rid in np.unique(nrid[nb]):
                        sel = nb & (nrid == rid)
                        oc[sel] = self.ramps[rid][0] * 0.42 + self.ink * 0.58
                done |= nb
            self.c[out] = oc[out]
            self.occ |= out
        cols = np.zeros((S, S, 3))
        for rid in np.unique(o.rid[m]):
            sel = m & (o.rid == rid)
            cols[sel] = self.ramps[rid][idx[sel]]
        a = o.a[..., None]
        mixed = self.c * (1 - a) + cols * a
        self.c[m] = mixed[m]
        self.occ |= m & (o.a > 0.5)

    def finish(self) -> Image.Image:
        c = self.c.copy()
        fr = np.array([rgb(h) for h in self.th["frame"]])
        c[_RIM] = fr[0]
        tone = np.full((S, S), 2)
        tone[(_J == 1) | (_I == 1)] = 3
        tone[(_J == S - 2) | (_I == S - 2)] = 1
        tone[((_J == 1) & (_I >= 3) & (_I <= 11)) | ((_I == 1) & (_J >= 3) & (_J <= 8))] = 4
        tone[2, 1] = tone[1, 2] = 4
        tone[1, S - 3] = tone[2, S - 2] = 2
        tone[S - 3, 1] = tone[S - 2, 2] = 2
        c[_RING] = fr[tone[_RING]]
        if self.avatar_move:
            for name, (gx, gy) in ELEMENT_GEMS:
                r = self.ramps[self.ramp(name)]
                gem = m_rect(gx - 1, gy, gx + 1, gy) | m_rect(gx, gy - 1, gx, gy + 1)
                ring = _dilate4(gem) & ~gem
                c[ring & _SHAPE] = r[0] * 0.4 + self.ink * 0.6
                c[gem] = r[2]
                c[gy, gx] = r[-1]
                c[gy - 1, gx] = r[-1]
        if self.th.get("moon"):
            cx, cy, rr = 26.0, 6.0, 3.6
            d = np.hypot(X - cx, Y - cy)
            halo = (d > rr + 1) & (d <= rr + 3.2) & _CONTENT
            a = np.where(d <= rr + 2.1, 0.38, 0.18)
            gl = rgb(self.th["glow"])
            c[halo] = c[halo] * (1 - a[halo, None]) + gl * a[halo, None]
            disc = d <= rr
            outl = (d > rr) & (d <= rr + 1.0) & _SHAPE
            c[outl] = self.ink
            mr = self.ramps[self.ramp("moon")]
            t = sh_sph(cx, cy, rr)
            mi = np.clip(np.floor(t * 3.4 + 0.5), 0, 3).astype(int)
            c[disc] = mr[mi[disc]]
            for x, y in ((26, 5), (24, 7), (27, 8)):
                c[y, x] = mr[1]
            c[4, 24] = mr[3]
        img = np.zeros((S, S, 4), np.uint8)
        img[..., :3] = np.clip(np.round(c), 0, 255).astype(np.uint8)
        img[..., 3] = np.where(_SHAPE, 255, 0)
        img[~_SHAPE] = 0
        return Image.fromarray(img, "RGBA")


# ------------------------------------------------------------------------------------------------ drawing helpers


def streak(ic: Icon, pts, w0, w1, ramp, lo=0, hi=-1, a0=0.25, a1=1.0, glow=None, outline=False):
    """A motion streak: thin at the tail, faded towards it."""
    m, s = stroke(pts, w0, w1)
    with ic.obj(outline=outline, bevel=False, glow=glow) as o:
        o.paint(m, ramp, s, lo, hi, alpha=a0 + (a1 - a0) * s)


def sparkle(ic: Icon, x, y, ramp="white", big=False, glow=None):
    """A small twinkle: a bright centre with a cross of arms (longer and fading when big)."""
    with ic.obj(outline=False, bevel=False, glow=glow) as o:
        if big:
            o.tone(m_rect(x - 2, y, x + 2, y) | m_rect(x, y - 2, x, y + 2), ramp, -3, alpha=0.75)
        o.tone(m_rect(x - 1, y, x + 1, y) | m_rect(x, y - 1, x, y + 1), ramp, -2)
        o.tone(m_rect(x, y, x, y), ramp, -1)


def dots(ic: Icon, pts, ramp, i=-1, alpha=1.0, outline=False):
    with ic.obj(outline=outline, bevel=False) as o:
        for x, y in pts:
            o.tone(m_rect(x, y, x, y), ramp, i, alpha=alpha)


def blob(ic: Icon, pts, ramp, i=-2, size=1, outline=True):
    """Small droplets / chunks (2x2 or 1x1) with outline."""
    with ic.obj(outline=outline, bevel=False) as o:
        for x, y in pts:
            o.tone(m_rect(x, y, x + size - 1, y + size - 1), ramp, i)
            if size > 1:
                o.tone(m_rect(x, y, x, y), ramp, -1)


POSES = {
    # shoulder->hand polylines, hip->foot polylines (head top at (0, 0), about 15 px tall at s=1)
    "stance": ([[(-1.3, 5.3), (-3.6, 6.4), (-5.6, 5.0)], [(1.3, 5.3), (3.6, 6.4), (5.6, 5.0)]],
               [[(-0.9, 9.6), (-1.9, 12.2), (-2.7, 14.6)], [(0.9, 9.6), (1.9, 12.2), (2.7, 14.6)]]),
    "up": ([[(-1.3, 5.2), (-3.4, 3.2), (-4.4, 0.4)], [(1.3, 5.2), (3.4, 3.2), (4.4, 0.4)]],
           [[(-0.9, 9.6), (-1.6, 12.2), (-2.2, 14.6)], [(0.9, 9.6), (1.6, 12.2), (2.2, 14.6)]]),
    "push": ([[(0.8, 5.3), (3.6, 5.4), (6.4, 5.0)], [(0.4, 6.2), (3.2, 7.4), (6.0, 7.2)]],
             [[(-0.9, 9.6), (-2.6, 12.0), (-3.6, 14.6)], [(0.9, 9.6), (2.4, 12.0), (3.4, 14.6)]]),
    "ride": ([[(-1.3, 5.3), (-3.8, 5.6), (-6.0, 4.2)], [(1.3, 5.3), (3.8, 5.6), (6.0, 4.2)]],
             [[(-0.9, 9.6), (-3.0, 11.6), (-2.6, 14.2)], [(0.9, 9.6), (3.0, 11.6), (2.6, 14.2)]]),
    "puppet": ([[(-1.3, 5.3), (-3.6, 3.8), (-5.0, 1.6)], [(1.3, 5.3), (3.6, 3.8), (5.0, 1.6)]],
               [[(-0.8, 9.6), (-1.4, 12.4), (-1.2, 15.0)], [(0.8, 9.6), (1.6, 12.2), (2.6, 14.4)]]),
    "down": ([[(-1.3, 5.3), (-2.8, 8.0), (-3.2, 10.4)], [(1.3, 5.3), (2.8, 8.0), (3.2, 10.4)]],
             [[(-0.9, 9.6), (-1.5, 12.2), (-1.9, 14.6)], [(0.9, 9.6), (1.5, 12.2), (1.9, 14.6)]]),
    "duck": ([[(-1.3, 5.3), (-3.6, 4.0), (-4.2, 1.6)], [(1.3, 5.3), (3.6, 4.0), (4.2, 1.6)]],
             [[(-0.9, 9.6), (-3.2, 11.0), (-3.0, 14.0)], [(0.9, 9.6), (3.2, 11.0), (3.0, 14.0)]]),
    "kick": ([[(-1.3, 5.3), (-3.8, 4.4), (-5.8, 2.8)], [(1.3, 5.3), (3.4, 6.8), (4.2, 9.0)]],
             [[(-0.9, 9.6), (-1.9, 12.2), (-2.5, 14.6)], [(0.9, 9.6), (4.2, 8.8), (7.6, 7.4)]]),
}


def figure(ic: Icon, x, y, pose="stance", s=1.0, flip=False, cloth="cloth", skin="skin", glow=None, outline=True,
           bevel=True, eyes=None, hair=True):
    """The bender (or a target): a small person whose head top is at (x, y). Airbenders are bald with the blue arrow."""
    def P(dx, dy):
        return (x + (-dx if flip else dx) * s, y + dy * s)
    arms, legs = POSES[pose]
    body = stroke([P(0, 4.3), P(0, 9.9)], 3.8 * s, 3.0 * s)[0]
    limbs = np.zeros((S, S), bool)
    hands = np.zeros((S, S), bool)
    for a in arms:
        limbs |= m_line([P(*q) for q in a], max(1.0, 1.9 * s))
        hands |= m_disc(*P(*a[-1]), max(0.6, 1.05 * s))
    for leg in legs:
        limbs |= m_line([P(*q) for q in leg], max(1.0, 2.1 * s))
    hx, hy = P(0, 2.3)
    hr = 2.35 * s
    head = m_disc(hx, hy, hr)
    with ic.obj(outline=outline, bevel=bevel, glow=glow) as o:
        light = 1 - sh_lin(x - 5 * s, y, x + 5 * s, y + 15 * s) * 0.9
        o.paint(body | limbs, cloth, light, 0, -1)
        o.paint(hands, skin, 0.8, 1, -1)
        o.paint(head, skin, sh_sph(hx, hy, hr), 1, -1)
        if hair and s >= 0.6:
            if ic.th.get("bald"):
                o.paint(head & (np.abs(X - hx) < 0.9) & (Y < hy + 0.2), "arrow", sh_lin(hx, hy, hx, hy - hr), 1, -1)
            else:
                cap = head & (Y < hy - 0.35 * hr + (X - hx) * 0.25 * (-1 if flip else 1))
                o.paint(cap, "hair", sh_lin(hx + hr, hy, hx - hr, hy - hr), 0, -1)
        if eyes:
            o.tone(m_rect(int(hx - 1.2 * s), int(hy), int(hx - 1.2 * s), int(hy)) |
                   m_rect(int(hx + 0.6 * s), int(hy), int(hx + 0.6 * s), int(hy)), eyes, -1)


def arrow_head(tip, direction, length, half_w):
    dx, dy = direction
    n = math.hypot(dx, dy)
    dx, dy = dx / n, dy / n
    bx, by = tip[0] - dx * length, tip[1] - dy * length
    return [tip, (bx - dy * half_w, by + dx * half_w), (bx + dy * half_w, by - dx * half_w)]


def arrow(ic: Icon, tail, tip, ramp, w=2.2, head=4.5, hw=3.6, glow=None, lo=1, hi=-1):
    """A bold arrow from tail to tip."""
    d = (tip[0] - tail[0], tip[1] - tail[1])
    n = math.hypot(*d)
    back = (tip[0] - d[0] / n * head * 0.8, tip[1] - d[1] / n * head * 0.8)
    m = m_line([tail, back], w) | m_poly(arrow_head(tip, d, head, hw))
    with ic.obj(glow=glow) as o:
        o.paint(m, ramp, sh_lin(tail[0], tail[1], tip[0], tip[1]), lo, hi)


def hostile_arrow(ic: Icon, tail, tip):
    """An enemy arrow (shaft, head and fletching)."""
    d = (tip[0] - tail[0], tip[1] - tail[1])
    n = math.hypot(*d)
    ux, uy = d[0] / n, d[1] / n
    with ic.obj() as o:
        o.tone(m_line([tail, (tip[0] - ux * 2, tip[1] - uy * 2)], 1.2), "wood", 3)
        o.tone(m_poly(arrow_head(tip, d, 3.4, 2.0)), "hostile", 2)
        fx, fy = tail[0] + ux * 1.5, tail[1] + uy * 1.5
        o.tone(m_line([(fx, fy), (fx - ux * 2 - uy * 1.6, fy - uy * 2 + ux * 1.6)], 1.0) |
               m_line([(fx, fy), (fx - ux * 2 + uy * 1.6, fy - uy * 2 - ux * 1.6)], 1.0), "hostile", 3)


def tornado(ic: Icon, top_y, bot_y, top_hw, bot_hw, cx_fn, ramp="wind", stripes=4.0, lo=0, hi=-1, glow=None):
    """A funnel: half-width shrinking from top to bottom, with diagonal swirl bands and cylinder shading."""
    t = np.clip((Y - top_y) / (bot_y - top_y), 0, 1)
    hw = top_hw + (bot_hw - top_hw) * t ** 0.8
    cx = np.vectorize(cx_fn)(Y)
    u = (X - cx) / hw
    m = (np.abs(u) <= 1) & (Y >= top_y) & (Y <= bot_y)
    band = np.mod(Y * 1.0 + u * 2.2 * hw / 3.0, stripes) < stripes / 2
    shade = 0.75 - 0.5 * u - 0.15 * t
    shade = np.where(band, shade + 0.28, shade - 0.12)
    with ic.obj(glow=glow) as o:
        o.paint(m, ramp, shade, lo, hi)
    return m


def boulder(ic: Icon, cx, cy, r, ramp="rock", seed=0, cracks=True, glow=None):
    """A lumpy rock lit from the top left, with a few facets and cracks."""
    rng = np.random.default_rng(seed)
    pts = []
    for k in range(11):
        a = 2 * math.pi * k / 11 + rng.uniform(-0.12, 0.12)
        rr = r * rng.uniform(0.86, 1.06)
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    m = m_poly(pts)
    with ic.obj(glow=glow) as o:
        t = sh_sph(cx, cy, r * 1.05)
        o.paint(m, ramp, t, 0, -1)
        # a lit facet on the top left
        o.paint(m & m_poly([(cx - r * 0.75, cy - r * 0.2), (cx - r * 0.2, cy - r * 0.8), (cx + r * 0.1, cy - r * 0.25),
                            (cx - r * 0.35, cy + r * 0.05)]), ramp, 1.0, -2, -1)
        if cracks:
            o.tone(m & m_line([(cx + r * 0.1, cy - r * 0.25), (cx + r * 0.45, cy + r * 0.1), (cx + r * 0.35, cy + r * 0.6)],
                              1.0), ramp, 0)
            o.tone(m & m_line([(cx - r * 0.35, cy + r * 0.05), (cx - r * 0.55, cy + r * 0.55)], 1.0), ramp, 1)
    return m


def bricks(o: Obj, m, ramp, x0, y0, bw=5, bh=3, lo=1, hi=3):
    """Fill mask with staggered bricks (mortar one tone darker, each brick lit on its top row)."""
    row = np.floor((Y - y0) / bh).astype(int)
    off = np.where(row % 2 == 0, 0, bw // 2)
    col = np.floor((X - x0 + off) / bw).astype(int)
    mortar = (np.mod(_J - y0, bh) == bh - 1) | (np.mod(_I - x0 + off, bw) == bw - 1)
    toprow = np.mod(_J - y0, bh) == 0
    var = ((row * 7 + col * 13) % 3 == 0)
    o.tone(m, ramp, lo + 1)
    o.tone(m & var, ramp, lo)
    o.tone(m & toprow & ~mortar, ramp, hi)
    o.tone(m & mortar, ramp, max(0, lo - 1))


# ------------------------------------------------------------------------------------------------ glyph registry

GLYPHS: dict[str, Callable] = {}


def glyph(ability_id: str):
    def deco(fn):
        GLYPHS[ability_id] = fn
        return fn
    return deco


# ------------------------------------------------------------------------------------------------ air

@glyph("air.light_step")
def _(ic):
    # a feather drifting down onto a soft cushion of air: you land lightly
    for y, x0, x1, ph in ((24.5, 5, 27, 0.0), (27.5, 8, 24, 1.6)):
        pts = [(x0 + (x1 - x0) * t, y + 1.1 * math.sin(t * 2 * math.pi * 1.5 + ph)) for t in [i / 40 for i in range(41)]]
        m, s = stroke(pts, (lambda s: 0.6 + 1.8 * math.sin(math.pi * s)))
        with ic.obj(glow=("#ffd890", 1.2, 0.3)) as o:
            o.paint(m, "wind", 0.4 + 0.6 * math.sin(0), 1, -1)
    bx, by, tx, ty = 7.0, 19.0, 26.0, 3.5
    dx, dy = tx - bx, ty - by
    ln = math.hypot(dx, dy)
    ux, uy = dx / ln, dy / ln
    nx, ny = uy, -ux  # points up-left of the quill

    def at(t):
        bend = -1.6 * math.sin(math.pi * t)
        return bx + dx * t + nx * bend, by + dy * t + ny * bend
    upper, lower = [], []
    for i in range(25):
        t = 0.1 + 0.9 * i / 24
        w = 5.0 * math.sin(math.pi * min(1.0, (t - 0.1) / 0.9 * 0.92 + 0.08)) ** 0.7
        px, py = at(t)
        upper.append((px + nx * w, py + ny * w))
        lower.append((px - nx * w * 0.8, py - ny * w * 0.8))
    vane = m_poly(upper + lower[::-1])
    quill = stroke([at(i / 16) for i in range(17)], 1.4, 0.8)[0]
    up_side = ((X - bx) * nx + (Y - by) * ny) > 0
    with ic.obj(glow=("#fff0c8", 1.6, 0.35)) as o:
        o.paint(vane & up_side, "white", sh_lin(bx, by, tx, ty) * 0.6 + 0.4, 1, -1)
        o.paint(vane & ~up_side, "pale", sh_lin(bx, by, tx, ty) * 0.7 + 0.2, 1, -1)
        for t, side in ((0.42, 1), (0.62, 1), (0.52, -1), (0.75, -1)):
            px, py = at(t)
            o.erase(m_line([(px + nx * side * 2.2, py + ny * side * 2.2),
                            (px + nx * side * 6.5 - ux * 2.0, py + ny * side * 6.5 - uy * 2.0)], 0.9))
        o.tone(quill, "wind", 1)
    sparkle(ic, 24, 15, "wind")
    sparkle(ic, 6, 8, "wind", big=True)
    dots(ic, [(4, 14), (28, 19)], "wind", 3)


@glyph("air.gust")
def _(ic):
    # two curling gusts of wind blowing to the right
    prof = (lambda s: 1.0 + 2.6 * min(1.0, s * 2.2) * (1 - 0.4 * max(0.0, s - 0.55) / 0.45))
    for pts in (curl(3, 13.5, 18, 3.6, True), curl(7, 20.5, 22, 3.6, False)):
        m, s = stroke(pts, prof)
        with ic.obj(glow=("#ffd890", 1.5, 0.3)) as o:
            o.paint(m, "wind", s, 1, -1)
    streak(ic, [(3, 17.5), (14, 17.5)], 1.0, 1.0, "wind", 2, 3, a0=0.15)
    streak(ic, [(13, 26.5), (22, 26.5)], 1.0, 1.0, "wind", 2, 3, a0=0.15)
    streak(ic, [(9, 6.5), (17, 6.5)], 1.0, 1.0, "wind", 2, 3, a0=0.15)
    sparkle(ic, 27, 15, "wind")


@glyph("air.vortex_beam")
def _(ic):
    # a vortex lying on its side; its narrow end runs back to you as an arrow: it pulls
    xn, xw, cy = 11.0, 28.5, 15.5
    t = np.clip((X - xn) / (xw - xn), 0, 1)
    hw = 1.4 + 10.0 * t ** 0.9
    cyy = cy + 1.2 * np.sin((X - xn) / 4.0)
    v = (Y - cyy) / hw
    m = (np.abs(v) <= 1) & (X >= xn) & (X <= xw)
    band = np.mod(X + v * 2.2 * hw / 3.0, 4.2) < 2.1
    shade = np.where(band, 0.95, 0.5) - 0.35 * v - 0.1 * (1 - t)
    with ic.obj(glow=("#ffd890", 1.5, 0.3)) as o:
        o.paint(m, "wind", shade, 0, -1)
    arrow(ic, (12.5, cy), (2.5, cy), "wind", w=2.6, head=5.4, hw=4.4, lo=2, hi=-1, glow=("#ffe2a0", 1.5, 0.35))
    dots(ic, [(26, 3), (28, 28), (20, 27)], "wind", 3)


@glyph("air.air_scooter")
def _(ic):
    # the bender balancing on a spinning ball of air, speed lines behind
    for y, x0 in ((16.5, 3), (21.5, 2), (26.5, 4)):
        streak(ic, [(x0, y), (x0 + 6, y)], 1.0, 1.4, "wind", 1, 3, a0=0.2)
    cx, cy, r = 17.0, 21.5, 6.6
    with ic.obj(glow=("#ffd890", 2.0, 0.35)) as o:
        o.paint(m_disc(cx, cy, r), "wind", sh_sph(cx, cy, r), 0, 3)
        o.tone(m_line(arcpts(cx, cy, 4.2, 200, 330, 20), 1.2), "wind", 4)
        o.tone(m_line(arcpts(cx, cy, 2.2, 20, 150, 16), 1.0), "wind", 3)
        o.tone(m_line(arcpts(cx, cy, 5.4, 40, 110, 12), 1.0), "wind", 1)
    figure(ic, 17, 1.0, "ride", s=0.85)
    dots(ic, [(26, 27), (8, 13), (27, 17)], "wind", 3)


@glyph("air.gale_slash")
def _(ic):
    # a crescent blade of air flying right, a fading echo and speed lines behind it
    def crescent(ox):
        return m_disc(ox + 9.0, 15.5, 12.5) & ~m_disc(ox + 4.6, 15.5, 12.4) & (Y > 2.5) & (Y < 29)
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(crescent(-5), "wind", 0.5, 1, 2, alpha=0.45)
    with ic.obj(glow=("#ffe0a0", 2.0, 0.4)) as o:
        o.paint(crescent(0), "wind", sh_lin(14, 15.5, 22, 15.5), 1, -1)
    for y, x0, x1 in ((9.5, 3, 13), (15.5, 2, 15), (21.5, 3, 13)):
        streak(ic, [(x0, y), (x1, y)], 1.0, 1.0, "wind", 2, 4, a0=0.15)
    sparkle(ic, 26, 26, "wind")


@glyph("air.stomp_burst")
def _(ic):
    # a boot stamps down and a ring of air blasts out along the ground
    with ic.obj(outline=False, bevel=False, glow=("#ffd890", 1.4, 0.3)) as o:
        o.paint(m_ell(16, 24.0, 13.2, 4.4) & ~m_ell(16, 24.0, 11.6, 3.2), "wind", sh_lin(16, 29, 16, 19), 1, -1)
        o.paint(m_ell(16, 24.0, 8.6, 2.6) & ~m_ell(16, 24.0, 7.2, 1.7), "wind", 0.6, 2, -1)
    with ic.obj() as o:
        leg = m_poly([(12.5, 2), (17.5, 2), (17.5, 15), (12.5, 15)])
        o.paint(leg, "cloth", 1 - sh_lin(12.5, 2, 17.5, 2), 1, -1)
        o.tone(m_rect(12, 12, 17, 12), "cloth", 0)
        boot = m_poly([(11.5, 14.5), (18, 14.5), (18.5, 17.0), (23.5, 18.5), (24.5, 21.5), (11.5, 21.5)])
        o.paint(boot, "wood", 1 - sh_lin(11.5, 14.5, 22, 21.5), 1, -1)
        o.tone(m_rect(11, 21, 24, 22) & m_poly([(11, 20.5), (25, 20.5), (25, 23), (11, 23)]), "wood", 0)
    for a in (195, 222, 318, 345):
        ca, sa = math.cos(math.radians(a)), math.sin(math.radians(a))
        streak(ic, [(17 + ca * 9.5, 21 + sa * 6), (17 + ca * 13.5, 21 + sa * 9.5)], 1.0, 1.4, "wind", 2, 4, a0=0.9,
               a1=0.4)
    dots(ic, [(5, 18), (28, 17), (7, 14), (26, 12)], "wind", 3)


@glyph("air.twister")
def _(ic):
    # a tornado touching down, kicking up dust, debris spinning round it
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_ell(16, 26.5, 9, 2.4), "wind", 0.3, 0, 1, alpha=0.8)
    tornado(ic, 3.5, 26.0, 11.5, 1.3, lambda y: 16 + 2.2 * math.sin((y - 4) / 6.0), glow=("#ffd890", 1.5, 0.3))
    blob(ic, [(4, 18), (26, 11), (23, 22), (7, 9)], "wood", 3, size=2)
    dots(ic, [(28, 18), (3, 24), (26, 27)], "wind", 3)


@glyph("air.wind_sphere")
def _(ic):
    # the bender safe inside a bubble of air, an arrow glancing off it
    cx, cy, r = 14.0, 17.5, 10.6
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_disc(cx, cy, r - 1.5), "wind", sh_rad(cx - 3, cy - 4, 14), 1, 3, alpha=0.28)
    figure(ic, cx, 10.0, "stance", s=0.85)
    with ic.obj(glow=("#ffe0a0", 1.6, 0.35)) as o:
        ring = m_ring(cx, cy, r - 2.0, r)
        o.paint(ring, "wind", sh_lin(cx + r, cy + r, cx - r, cy - r), 1, -1)
        o.tone(m_line(arcpts(cx, cy, r - 3.2, 195, 255, 16), 1.1), "wind", 4)
    hostile_arrow(ic, (21.5, 9.5), (28.5, 2.5))
    sparkle(ic, 22, 9, "white", big=True)
    with ic.obj(outline=False, bevel=False) as o:
        o.tone(m_line(arcpts(23.5, 9.5, 2.5, 100, 190, 10), 1.0), "white", 2, alpha=0.6)


@glyph("air.sky_tempest")
def _(ic):
    # lifted high on a rising wind, throwing blades of air down and out from up there
    with ic.obj(outline=False, bevel=False) as o:
        for cx, cy in ((5.5, 5.5), (26.0, 4.5)):
            o.paint(m_ell(cx, cy, 3.4, 1.5) | m_disc(cx + 0.8, cy - 1.0, 1.7), "white", sh_lin(cx, cy + 2, cx, cy - 2),
                    0, 2, alpha=0.6)
    for x0, sway in ((13.5, 1.0), (18.5, -1.0)):
        pts = [(x0 + sway * 1.2 * math.sin(t * 6.0), 28 - t * 9) for t in [i / 20 for i in range(21)]]
        streak(ic, pts, 1.0, 1.6, "wind", 1, 3, a0=0.15, a1=0.8)
    figure(ic, 16, 2.5, "stance", s=0.82)
    for (cx, cy, ang) in ((7.0, 21.0, 125), (25.0, 21.0, 55)):
        a = math.radians(ang)
        dxu, dyu = math.cos(a), math.sin(a)
        R = 4.8
        bl = m_disc(cx, cy, R) & ~m_disc(cx - dxu * 2.1, cy - dyu * 2.1, R)
        hx = 16 + (4.6 if dxu > 0 else -4.6) * 0.82
        streak(ic, [(hx + dxu * 1.0, 7.0 + dyu * 1.0), (cx - dxu * 3.0, cy - dyu * 3.0)], 1.0, 2.6, "wind", 2, 4,
               a0=0.1, a1=0.85)
        with ic.obj(glow=("#ffe0a0", 1.5, 0.45)) as o:
            o.paint(bl, "wind", np.clip(((X - cx) * dxu + (Y - cy) * dyu) / R + 0.4, 0, 1), 1, -1)
    dots(ic, [(10, 27), (22, 27), (16, 21)], "wind", 3)


@glyph("air.tailwind")
def _(ic):
    # fast forward: a wind that pushes everyone along
    for y, x0, x1 in ((7.5, 3, 9), (24.5, 3, 9), (15.5, 2, 6)):
        streak(ic, [(x0, y), (x1, y)], 1.0, 1.0, "wind", 2, 3, a0=0.15)
    for k, x0 in enumerate((7.5, 16.0)):
        pts = [(x0, 5.0), (x0 + 8.5, 15.5), (x0, 26.0)]
        m = m_line(pts, 5.0)
        with ic.obj(glow=("#ffd890", 1.5, 0.3 + 0.1 * k)) as o:
            o.paint(m, "wind", sh_lin(x0 - 2, 15.5, x0 + 9, 15.5), 1 + k, -1)
    dots(ic, [(28, 6), (28, 25), (29, 15)], "wind", 3)


@glyph("air.staff_slash")
def _(ic):
    # the wind staff swung round throws a long blade of air that flies off on its own
    bx, by, R = 16.5, 15.5, 11.0
    blade = m_disc(bx, by, R) & ~m_disc(bx - 3.4, by, R) & (Y > 3) & (Y < 28)
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_disc(bx - 4.0, by, R) & ~m_disc(bx - 6.6, by, R) & (Y > 5) & (Y < 26), "wind", 0.5, 1, 2, alpha=0.4)
    with ic.obj(glow=("#ffe0a0", 1.8, 0.45)) as o:
        o.paint(blade, "wind", np.clip((X - bx - R + 3.4) / 3.4, 0, 1), 1, -1)
    for y, x0, x1 in ((9.5, 14, 21), (15.5, 15, 23), (21.5, 14, 21)):
        streak(ic, [(x0, y), (x1, y)], 1.0, 1.0, "wind", 2, 3, a0=0.1, a1=0.7)
    with ic.obj() as o:
        o.paint(m_line([(4.5, 29.0), (10.5, 4.5)], 2.4), "wood", sh_lin(10, 4, 4, 29), 1, -1)
        fins = m_poly([(8.6, 7.0), (12.4, 9.8), (10.8, 14.8), (7.0, 12.0)])
        o.paint(fins, "cloth", sh_lin(12, 14, 8, 7), 1, -1)
        o.tone(fins & m_line([(9.6, 8.0), (8.8, 13.2)], 0.9), "cloth", 0)
        o.paint(m_disc(10.7, 4.2, 1.3), "wood", 0.8, 2, -1)
    sparkle(ic, 23, 26, "wind")
    dots(ic, [(17, 26), (19, 4)], "wind", 3)


@glyph("air.sky_maelstrom")
def _(ic):
    # Avatar State: a tornado filling the sky, the tiny glowing avatar flung high at its top, debris whirling round
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_ell(16, 27.5, 8, 1.8), "wind", 0.3, 0, 1, alpha=0.8)
    tornado(ic, 6.0, 28.0, 13.0, 1.6, lambda y: 16 + 2.5 * math.sin((y - 6) / 5.0), stripes=3.4,
            glow=("#ffd890", 1.5, 0.3))
    figure(ic, 16, 1.0, "up", s=0.5, cloth="spirit", skin="spirit", glow=("#9fe7ff", 1.6, 0.5))
    blob(ic, [(4, 13), (27, 18), (6, 23), (25, 8)], "rock", 3, size=2)
    blob(ic, [(10, 26), (22, 25)], "wood", 3, size=1)


@glyph("air.gale_cannon")
def _(ic):
    # Avatar State: cupped hands fire a thick straight beam of wind across the tile
    with ic.obj(glow=("#fff0c0", 2.5, 0.5)) as o:
        beam = m_rect(9, 11, 29, 20)
        o.paint(beam, "wind", 1 - np.abs(Y - 15.5) / 5.6, 1, -1)
        tw = [(9 + i * 0.5, 15.5 + 3.2 * math.sin(i * 0.5 / 2.2)) for i in range(42)]
        o.tone(beam & m_line(tw, 1.0), "wind", 2)
    with ic.obj(outline=False, bevel=False) as o:
        for x in (16, 23):
            o.tone(m_ell(x, 15.5, 1.6, 7.4) & ~m_ell(x, 15.5, 0.6, 6.4) & ~m_rect(0, 12, 31, 19), "wind", 3, alpha=0.8)
    with ic.obj() as o:
        o.paint(m_ell(6.5, 10.5, 3.6, 3.0) | m_ell(6.5, 20.5, 3.6, 3.0), "skin", sh_lin(9, 24, 4, 8), 1, -1)
        o.paint(m_rect(2, 8, 4, 13) | m_rect(2, 18, 4, 23), "cloth", 0.6, 1, -1)
    sparkle(ic, 11, 15, "white", big=True)


# ------------------------------------------------------------------------------------------------ water

@glyph("water.water_bond")
def _(ic):
    # a big drop of water with rain falling around it and a ripple below
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_ell(16, 27.0, 10, 2.2) & ~m_ell(16, 27.0, 8.4, 1.2), "foam", 0.5, 0, 1, alpha=0.8)
    cx, cy, r = 16.0, 18.0, 7.6
    drop = m_disc(cx, cy, r) | m_poly([(cx, 2.5), (cx - r * 0.92, cy - 2.6), (cx + r * 0.92, cy - 2.6)])
    with ic.obj(glow=("#8fd0ff", 2.0, 0.4)) as o:
        o.paint(drop, "water", sh_sph(cx, cy - 1, r + 1.5), 0, -2)
        o.tone(m_ell(cx - 3.2, cy - 1.5, 1.3, 2.6, 20) & drop, "water", 4)
        o.tone(m_rect(int(cx - 4), int(cy + 2), int(cx - 4), int(cy + 3)), "water", 3)
        o.paint(drop & m_ring(cx, cy, r - 1.6, r) & (X > cx) & (Y > cy), "water", 0.0, 2, 3)
    for x, y in ((5, 5), (26, 7), (6, 17), (27, 19), (11, 3), (21, 2)):
        streak(ic, [(x + 1.2, y - 2), (x, y + 1)], 1.0, 1.0, "water", 2, 3, a0=0.2)


@glyph("water.water_spout")
def _(ic):
    # the bender riding a spinning column of water above the waves
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_rect(3, 25, 28, 28), "water", sh_lin(16, 29, 16, 25), 0, 2)
    t = np.clip((Y - 14) / 13, 0, 1)
    hw = 3.6 + 3.6 * t ** 1.6
    cxs = 16 + 0.8 * np.sin((Y - 14) / 2.5)
    u = (X - cxs) / hw
    col = (np.abs(u) <= 1) & (Y >= 13.5) & (Y <= 27)
    band = np.mod(Y + u * 3, 4.0) < 2
    with ic.obj(glow=("#8fd0ff", 1.5, 0.35)) as o:
        o.paint(col, "water", np.where(band, 0.95, 0.6) - 0.35 * u, 0, -1)
    with ic.obj(outline=False, bevel=False) as o:
        o.tone(m_ell(16, 25.2, 9.5, 1.8) & ~m_ell(16, 25.2, 7.5, 1.0), "foam", 2)
    blob(ic, [(5, 21), (25, 20), (8, 18), (23, 17)], "foam", 1, size=2)
    figure(ic, 16, 0.5, "ride", s=0.82)


@glyph("water.tide_shield")
def _(ic):
    # the bender behind a curved wall of water that stops an arrow
    figure(ic, 8.0, 8.5, "push", s=0.85)
    cx, cy, r = 4.5, 16.0, 14.5
    prof = (lambda s: 2.0 + 3.8 * math.sin(math.pi * (0.1 + 0.8 * s)))
    m, s = stroke(arcpts(cx, cy, r, -58, 58, 40), prof)
    with ic.obj(glow=("#8fd0ff", 1.6, 0.4)) as o:
        o.paint(m, "water", np.clip((np.hypot(X - cx, Y - cy) - r + 3) / 6, 0, 1), 0, -1)
        o.tone(m & m_line(arcpts(cx, cy, r + 1.0, -50, -10, 12), 1.0), "water", 4)
    hostile_arrow(ic, (29.5, 15.5), (21.0, 15.5))
    blob(ic, [(22, 11), (23, 19), (25, 13)], "foam", 1, size=1)
    sparkle(ic, 21, 15, "foam")


@glyph("water.water_whip")
def _(ic):
    # a lash of water swung from the fist, cracking at the tip
    pts = bez((8.5, 23.5), (13.0, 8.0), (21.0, 28.0), (26.0, 6.0), 48)
    m, s = stroke(pts, 4.0, 1.6)
    with ic.obj(glow=("#8fd0ff", 1.6, 0.4)) as o:
        o.paint(m, "water", 0.35 + 0.65 * s, 0, -1)
        o.tone(stroke(pts[:30], 1.0)[0] & m, "water", 4)
    with ic.obj() as o:
        fist = m_ell(6.5, 25.0, 3.4, 3.0)
        o.paint(fist, "skin", sh_sph(6.5, 25.0, 3.4), 1, -1)
        o.tone(m_line([(4.5, 23.8), (8.5, 23.8)], 0.8) & fist, "skin", 1)
        o.paint(m_rect(2, 26, 4, 29), "cloth", 0.5, 1, -1)
    sparkle(ic, 26, 5, "foam", big=True)
    blob(ic, [(22, 3), (29, 9), (23, 8)], "foam", 1, size=1)


@glyph("water.deep_freeze")
def _(ic):
    # the target frozen solid inside a block of ice, frost glittering on it
    figure(ic, 16, 8.5, "duck", s=0.9, cloth="water", skin="ice", bevel=False)
    with ic.obj(glow=("#bff0ff", 1.5, 0.35)) as o:
        block = m_rect(5, 6, 26, 27)
        o.paint(block, "ice", 1 - sh_lin(5, 6, 26, 27), 0, 3, alpha=0.5)
        o.paint(m_poly([(5, 6), (8, 3), (29, 3), (26, 6)]) & ~block, "ice", 0.9, 3, -1)
        o.paint(m_poly([(26, 6), (29, 3), (29, 24), (26, 27)]) & ~block, "ice", 0.3, 0, 2)
        o.tone(m_line([(7, 13), (12, 8)], 1.2) | m_line([(7, 19), (17, 9)], 1.0), "ice", 4, alpha=0.85)
        o.tone(m_rect(5, 6, 25, 6) | m_rect(5, 6, 5, 27), "ice", 4)
    sparkle(ic, 24, 22, "white", big=True)
    sparkle(ic, 9, 25, "white")


@glyph("water.crashing_wave")
def _(ic):
    # a big wave curling over to the right, foam on the crest, spray flying off it
    wave = m_poly([(3, 28.5), (3, 18), (5, 12), (9, 7.5), (14, 4.8), (19, 4.2), (23.5, 5.5), (26.5, 8.5), (27.8, 12),
                   (27, 15.2), (25, 17.2), (24.6, 14.2), (23.0, 12.0), (20.5, 11.2), (18, 12.4), (16.4, 15.5),
                   (16.6, 19.5), (18.6, 23), (22, 24.6), (28.5, 24.6), (28.5, 28.5)])
    with ic.obj(glow=("#8fd0ff", 1.4, 0.35)) as o:
        o.paint(wave, "water", sh_lin(5, 28, 22, 6), 0, -2)
        crest = [(3.5, 17), (5.5, 11.5), (9.5, 7.2), (14, 4.9), (19, 4.4), (23.5, 5.7), (26.4, 8.7), (27.6, 12),
                 (26.8, 15.0), (25.2, 16.8)]
        o.paint(wave & stroke(crest, 1.6, 3.4)[0], "foam", sh_lin(8, 14, 24, 5), 0, -1)
        o.tone(wave & m_line([(18.5, 13.5), (20.5, 12.4), (23, 13), (24.5, 15)], 1.0), "water", 1)
        o.tone(wave & m_line([(6, 25), (9, 17), (13, 11)], 1.0), "water", 3)
        o.tone(wave & m_line([(10, 26), (12.5, 20), (15, 15.5)], 1.0), "water", 3)
    with ic.obj(outline=False, bevel=False) as o:
        o.tone(m_rect(3, 24, 28, 24) & ~wave, "foam", 1)
    blob(ic, [(28, 4), (25, 2), (29, 18), (21, 2)], "foam", 1, size=2)
    dots(ic, [(29, 9), (17, 2)], "foam", 2)


@glyph("water.icefall")
def _(ic):
    # ice spikes falling and smashing into the ground
    with ic.obj() as o:
        o.paint(m_rect(3, 25, 28, 28), "ice", sh_lin(16, 29, 16, 25), 0, 2)
    for cx, top, w, ln in ((8.5, 4.0, 6.0, 15.0), (16.0, 2.5, 7.4, 20.0), (23.5, 5.0, 6.0, 14.0)):
        spike = m_poly([(cx - w / 2, top), (cx + w / 2, top), (cx, top + ln)])
        with ic.obj(glow=("#bff0ff", 1.4, 0.35)) as o:
            o.paint(spike, "ice", 0.4, 1, 2)
            o.paint(spike & (X < cx), "ice", 1 - sh_lin(cx, top, cx, top + ln) * 0.4, 2, -1)
            o.tone(spike & m_line([(cx - w / 2 + 1.2, top + 0.5), (cx - 0.4, top + ln - 2)], 0.9), "ice", 4)
        streak(ic, [(cx - 1, top - 3.5), (cx - 1, top - 0.5)], 1.0, 1.0, "ice", 2, 3, a0=0.1)
        streak(ic, [(cx + 1.5, top - 2.5), (cx + 1.5, top - 0.5)], 1.0, 1.0, "ice", 2, 3, a0=0.1)
    blob(ic, [(3, 22), (12, 23), (19, 23), (27, 22), (14, 24)], "ice", 3, size=2)
    sparkle(ic, 16, 24, "white", big=True)


@glyph("water.frost_barrage")
def _(ic):
    # a volley of ice spikes shooting out, frost trailing behind
    for x0, y, ln in ((11.5, 7.5, 15.0), (6.0, 15.5, 21.0), (10.0, 23.5, 16.0)):
        spike = m_poly([(x0, y - 2.8), (x0 + ln, y), (x0, y + 2.8), (x0 - 2.0, y)])
        streak(ic, [(x0 - 9.0, y), (x0 - 2.0, y)], 1.0, 2.2, "ice", 1, 3, a0=0.1, a1=0.7)
        with ic.obj(glow=("#bff0ff", 1.3, 0.35)) as o:
            o.paint(spike, "ice", sh_lin(x0, y, x0 + ln, y) * 0.5, 1, 2)
            o.paint(spike & (Y < y), "ice", sh_lin(x0, y, x0 + ln, y), 2, -1)
            o.tone(spike & m_line([(x0, y - 1.0), (x0 + ln - 3, y - 0.2)], 0.8), "ice", 4)
    sparkle(ic, 4, 4, "ice")
    sparkle(ic, 27, 12, "white")
    dots(ic, [(4, 11), (3, 20), (28, 27), (27, 19)], "ice", 3)


@glyph("water.water_cannon")
def _(ic):
    # water squeezed into a dense swirling ball between the hands, then fired as a straight beam
    with ic.obj(glow=("#8fd0ff", 2.0, 0.45)) as o:
        beam, s = stroke([(13, 15.5), (29.5, 15.5)], 5.0, 7.5)
        o.paint(beam, "water", 1 - np.abs(Y - 15.5) / 4.2, 0, -1)
        tw = [(13 + i * 0.5, 15.5 + 2.0 * math.sin(i * 0.5 / 2.6)) for i in range(34)]
        o.tone(beam & m_line(tw, 1.0), "foam", 2)
        tw2 = [(13 + i * 0.5, 15.5 - 2.0 * math.sin(i * 0.5 / 2.6)) for i in range(34)]
        o.tone(beam & m_line(tw2, 1.0), "foam", 1)
    cx, cy, r = 11.5, 15.5, 6.6
    with ic.obj(glow=("#8fd0ff", 1.6, 0.4)) as o:
        o.paint(m_disc(cx, cy, r), "water", sh_sph(cx, cy, r), 0, -2)
        sp = [(cx + (0.6 + 4.6 * t) * math.cos(t * 4.2 * math.pi), cy + (0.6 + 4.6 * t) * math.sin(t * 4.2 * math.pi))
              for t in [i / 60 for i in range(61)]]
        o.tone(m_line(sp, 1.0) & m_disc(cx, cy, r - 0.8), "foam", 1)
        o.tone(m_rect(int(cx - 3), int(cy - 4), int(cx - 2), int(cy - 4)) | m_rect(int(cx - 4), int(cy - 3),
                                                                                 int(cx - 4), int(cy - 2)), "water", 4)
    with ic.obj() as o:
        hands = m_ell(5.6, 8.4, 3.2, 2.4, 35) | m_ell(5.6, 22.6, 3.2, 2.4, -35)
        o.paint(hands, "skin", sh_lin(8, 25, 3, 6), 1, -1)
        o.paint(m_rect(2, 5, 3, 9) | m_rect(2, 22, 3, 26), "cloth", 0.6, 1, -1)
    blob(ic, [(22, 9), (27, 22), (19, 22), (28, 9)], "foam", 1, size=1)


@glyph("water.oceans_wrath")
def _(ic):
    # Avatar State: a towering wave curling over a tiny figure, lightning in the storm cloud above
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_ell(22, 5.5, 7.5, 3.0) | m_ell(26, 7.0, 4, 2.6) | m_ell(17, 6.5, 3.6, 2.4), "cloud",
                sh_lin(22, 9, 22, 2), 0, -1)
    with ic.obj(glow=("#fff6c0", 1.4, 0.45)) as o:
        o.paint(m_line([(23.5, 8.5), (21.5, 12.5), (24.0, 13.0), (22.0, 17.5)], 1.4), "bolt", 1.0, 3, -1)
    wave = m_poly([(2.5, 29), (2.5, 9), (6, 4), (11, 2.5), (16, 3.5), (18.5, 7), (17.5, 10), (15, 8.2), (13, 9),
                   (12.5, 13), (14, 20), (17, 29)])
    with ic.obj(glow=("#8fd0ff", 1.4, 0.35)) as o:
        o.paint(wave, "water", sh_lin(3, 28, 14, 4), 0, -2)
        o.paint(wave & m_line([(3, 10), (6.5, 5), (11, 3.5), (15.5, 4.5), (18, 7.5)], 2.2), "foam", 0.8, 1, -1)
        o.tone(wave & m_line([(5, 26), (8, 16), (11, 11)], 1.0), "water", 3)
    figure(ic, 22.0, 15.5, "duck", s=0.72)
    with ic.obj() as o:
        o.paint(m_rect(3, 27, 28, 28), "water", 0.4, 0, 2)
    blob(ic, [(20, 9), (19, 12), (17, 14)], "foam", 1, size=1)


# ------------------------------------------------------------------------------------------------ blood

@glyph("blood.puppet_master")
def _(ic):
    # a puppeteer's control bar pulls glowing strings tied to a limp figure: it moves as you will
    figure(ic, 16, 12.5, "puppet", s=0.95, glow=("#ff4a6a", 1.6, 0.45))
    with ic.obj(outline=False, bevel=False, glow=("#ff4a6a", 0.8, 0.25)) as o:
        for (ax, ay), (bx, by) in (((6.0, 5.5), (11.2, 14.0)), ((26.0, 5.5), (20.8, 14.0)), ((16.0, 9.5), (16.0, 12.5)),
                                   ((9.5, 5.5), (13.4, 27.5)), ((22.5, 5.5), (18.6, 26.5))):
            o.tone(m_line([(ax, ay), (bx, by)], 1.0) & ~m_rect(12, 13, 20, 26), "blood", 3)
    with ic.obj(glow=("#ff4a6a", 1.4, 0.4)) as o:
        o.paint(m_rect(5, 4, 26, 5), "wood", sh_lin(16, 6, 16, 4), 1, -1)
        o.paint(m_rect(15, 2, 16, 9), "wood", sh_lin(14, 9, 17, 2), 1, -1)
        o.paint(m_rect(8, 3, 10, 6) | m_rect(21, 3, 23, 6), "wood", 0.5, 2, 3)
    sparkle(ic, 27, 19, "blood")
    sparkle(ic, 4, 21, "blood")
    dots(ic, [(27, 28), (4, 28), (16, 29)], "blood", 3)


@glyph("blood.disarm")
def _(ic):
    # the target's grip is forced open and the sword drops, tumbling
    with ic.obj(glow=("#ff4a6a", 1.5, 0.45)) as o:
        palm = m_ell(9.0, 10.5, 3.4, 3.0)
        o.paint(palm, "skin", sh_sph(9.0, 10.0, 3.6), 1, -1)
        for x0, x1, top in ((6.4, 5.4, 3.6), (8.2, 7.8, 2.6), (10.0, 10.2, 2.8), (11.6, 12.6, 4.0)):
            o.paint(m_line([(x0, 9.0), (x1, top)], 1.6), "skin", 0.8, 1, -1)
        o.paint(m_line([(6.2, 11.5), (3.6, 8.8)], 1.6), "skin", 0.7, 1, -1)
        o.paint(m_rect(7, 13, 11, 15), "cloth", 0.5, 1, -1)
    with ic.obj(outline=False, bevel=False) as o:
        o.tone(m_line(arcpts(13, 13, 6, 300, 360, 12), 1.0), "blood", 3, alpha=0.7)
        o.tone(m_line(arcpts(13, 13, 8, 305, 350, 12), 1.0), "blood", 2, alpha=0.5)
    with ic.obj() as o:
        rot = 125
        c = (18.5, 20.0)
        blade = m_poly(rot_pts([(17.6, 13.5), (19.4, 13.5), (19.4, 25.5), (18.5, 27.8), (17.6, 25.5)], *c, rot))
        o.paint(blade, "steel", sh_lin(14, 14, 22, 24), 1, -1)
        o.tone(blade & m_line(rot_pts([(18.2, 14), (18.2, 25.5)], *c, rot), 0.8), "steel", 4)
        o.paint(m_line(rot_pts([(15.0, 13.2), (22.0, 13.2)], *c, rot), 1.8), "gold", 0.7, 1, -1)
        o.paint(m_line(rot_pts([(18.5, 12.6), (18.5, 9.4)], *c, rot), 1.8), "wood", 0.6, 1, -1)
        hx, hy = rot_pts([(18.5, 8.8)], *c, rot)[0]
        o.paint(m_disc(hx, hy, 1.3), "gold", 0.8, 1, -1)
    arrow(ic, (26.5, 4.5), (26.5, 14.5), "blood", w=2.2, head=4.2, hw=3.2, lo=1, glow=("#ff4a6a", 1.2, 0.35))
    dots(ic, [(5, 26), (12, 28), (27, 26)], "blood", 3)


@glyph("blood.blood_frenzy")
def _(ic):
    # Avatar State: glowing red eyes on every side, all turned on one figure in the middle
    figure(ic, 16, 9.0, "duck", s=0.85)
    for (ex, ey, flip) in ((7.5, 7.0, False), (24.5, 7.0, True), (6.5, 24.0, False), (25.5, 24.0, True)):
        sgn = -1 if flip else 1
        with ic.obj(glow=("#ff3a5a", 1.6, 0.55)) as o:
            eye = m_disc(ex, ey + 2.8, 4.2) & m_disc(ex, ey - 2.4, 4.2) & ((Y - ey) > (X - ex) * 0.35 * sgn - 1.4)
            o.paint(eye, "blood", sh_lin(ex, ey + 2, ex, ey - 1.5), 2, -1)
            o.paint(eye & m_disc(ex + sgn * 0.6, ey + 0.3, 1.6), "gold", 0.9, 2, -1)
            o.tone(eye & (np.abs(X - (ex + sgn * 0.6)) < 0.55) & (np.abs(Y - ey - 0.3) < 1.6), "eye", 0)
            brow = m_line([(ex - 4.2 * sgn, ey - 2.6 - 1.2), (ex + 3.6 * sgn, ey - 1.2 + 0.4)], 1.2)
            o.tone(brow, "blood", 1)
        streak(ic, [(ex + (16 - ex) * 0.32, ey + (16 - ey) * 0.32), (ex + (16 - ex) * 0.5, ey + (16 - ey) * 0.5)],
               1.0, 1.0, "blood", 2, 3, a0=0.2)


@glyph("blood.moon_call")
def _(ic):
    # Avatar State: a great full moon called into the sky, the bender below it with raised arms
    cx, cy, r = 16.0, 10.5, 7.8
    with ic.obj(glow=("#ff5070", 2.6, 0.5)) as o:
        o.paint(m_disc(cx, cy, r), "moon", sh_sph(cx, cy, r), 0, -1)
        for (x, y, rr) in ((13.5, 8, 1.7), (19.0, 12.5, 2.0), (13.5, 13.8, 1.1), (19.0, 6.8, 1.0)):
            o.tone(m_disc(x, y, rr) & m_disc(cx, cy, r - 0.8), "moon", 1)
            o.tone(m_disc(x - 0.5, y - 0.5, rr * 0.6) & m_disc(cx, cy, r - 0.8), "moon", 0)
        o.paint(m_ring(cx, cy, r - 1.6, r) & (X + Y > cx + cy + 4), "blood", 0.6, 2, 3)
    figure(ic, 16, 17.5, "up", s=0.78, cloth="blood", glow=("#ff5070", 1.2, 0.3))
    sparkle(ic, 5, 6, "white")
    sparkle(ic, 27, 22, "white")
    dots(ic, [(4, 17), (27, 4), (6, 27)], "white", 2)


# ------------------------------------------------------------------------------------------------ fire

@glyph("fire.ember_skin")
def _(ic):
    # standing in the flames unharmed: the skin glows like embers
    left = [(3, 29), (3, 18), (5, 13), (7, 18), (8.5, 15), (10.5, 21), (11.5, 29)]
    right = [(20.5, 29), (21.5, 21), (23.5, 15), (25, 18), (27, 13), (29, 18), (29, 29)]
    for poly in (left, right):
        with ic.obj(glow=("#ff8a30", 1.6, 0.4)) as o:
            o.paint(m_poly(poly), "flame", 1 - sh_lin(16, 13, 16, 29), 0, -1)
    figure(ic, 16, 2.5, "stance", s=1.0, outline="#ffc53a", glow=("#ffb030", 1.4, 0.45))
    mid = [(8, 29), (10.5, 22.5), (12.5, 25.5), (16, 20.5), (19.5, 25.5), (21.5, 22.5), (24, 29)]
    with ic.obj(glow=("#ff8a30", 1.6, 0.4)) as o:
        o.paint(m_poly(mid), "flame", 1 - sh_lin(16, 20, 16, 29), 0, -1)
    dots(ic, [(6, 9), (26, 8), (9, 4), (23, 4)], "flame", 3)


@glyph("fire.fireball")
def _(ic):
    # a fireball streaking to the right, its flaming tail and sparks behind it
    tail = m_poly([(2.5, 15.5), (6, 12.5), (5, 10.0), (10, 10.5), (12, 8.0), (16, 9.5), (16, 21.5), (12, 23), (10, 20.5),
                   (5, 21.0), (6, 18.5)])
    with ic.obj(glow=("#ff8a30", 1.6, 0.4)) as o:
        o.paint(tail, "flame", sh_lin(3, 15.5, 17, 15.5), 0, 3)
        o.paint(tail & m_poly([(7, 15.5), (11, 13), (16, 12), (16, 19), (11, 18)]), "flame", 0.8, 2, 3)
    cx, cy, r = 19.5, 15.5, 7.0
    with ic.obj(glow=("#ffb040", 2.4, 0.5)) as o:
        t = sh_rad(cx + 1.6, cy - 1.0, r + 1.5)
        o.paint(m_disc(cx, cy, r), "flame", t * 1.15, 1, -1)
    dots(ic, [(4, 9), (3, 22), (8, 25), (9, 6)], "flame", 3)
    sparkle(ic, 21, 13, "white")


@glyph("fire.flame_stream")
def _(ic):
    # a stream of fire pouring from the fist, widening as it goes
    pts = [(9 + t * 20, 16 + 2.2 * math.sin(t * 2 * math.pi * 1.1)) for t in [i / 40 for i in range(41)]]
    m, s = stroke(pts, 3.0, 10.5)
    with ic.obj(glow=("#ff8a30", 1.8, 0.45)) as o:
        o.paint(m, "flame", 1 - s * 0.75, 0, -1)
        core = stroke(pts, 1.4, 4.0)[0]
        o.paint(core, "flame", 1 - s * 0.5, 2, -1)
    with ic.obj() as o:
        fist = m_ell(6.5, 16.0, 3.4, 3.6)
        o.paint(fist, "skin", sh_sph(6.5, 16, 3.6), 1, -1)
        o.tone(m_line([(8.2, 13.5), (8.2, 18.5)], 0.8) & fist, "skin", 1)
        o.paint(m_rect(2, 13, 3, 19), "cloth", 0.5, 1, -1)
    dots(ic, [(14, 9), (22, 6), (26, 25), (18, 25)], "flame", 3)


@glyph("fire.crescent_kick")
def _(ic):
    # a high kick throws a crescent of fire flying out from the foot
    figure(ic, 8.5, 9.0, "kick", s=0.88)
    cx, cy = 14.0, 14.0
    crescent = m_ell(cx + 4.0, cy, 9.5, 12.5) & ~m_ell(cx + 0.5, cy, 9.0, 12.5) & (Y > 2.5) & (Y < 29) & (X > 14)
    with ic.obj(glow=("#ff8a30", 1.8, 0.45)) as o:
        o.paint(crescent, "flame", np.clip((X - 18.0) / 5.5, 0, 1), 0, -1)
    for y in (6.5, 11, 18, 22.5):
        x = 18.5 + 4.5 * math.sqrt(max(0.0, 1 - ((y - cy) / 12.5) ** 2))
        with ic.obj(outline=False, bevel=False, glow=("#ff8a30", 1.0, 0.25)) as o:
            o.paint(m_poly([(x - 0.2, y - 1.2), (x - 4.5, y + 0.4), (x - 0.2, y + 1.4)]) & ~crescent, "flame", 0.6, 1, 3,
                    alpha=0.85)
    sparkle(ic, 27, 26, "flame")
    dots(ic, [(26, 4), (12, 27)], "flame", 3)


@glyph("fire.flame_guard")
def _(ic):
    # a shield of fire; the blow that hits it is sent back where it came from
    shield = m_poly([(4, 5), (17, 5), (17, 15), (15.5, 21), (10.5, 27), (5.5, 21), (4, 15)])
    with ic.obj(glow=("#ff8a30", 2.0, 0.45)) as o:
        o.paint(shield, "flame", 1 - sh_lin(10.5, 5, 10.5, 27), 0, -1)
        emb = m_poly([(10.5, 8), (13.5, 15), (12, 20), (10.5, 23), (9, 20), (7.5, 15)])
        o.paint(emb, "flame", 1 - sh_lin(10.5, 8, 10.5, 23), 2, -1)
        o.tone(m_rect(4, 5, 17, 5) | m_rect(4, 5, 4, 15), "gold", 3)
    with ic.obj(outline=False, bevel=False) as o:
        o.tone(m_line([(19.5, 16.0), (28.5, 7.5)], 1.0), "hostile", 1, alpha=0.6)
    arrow(ic, (20.0, 17.0), (28.5, 25.5), "hostile", w=1.8, head=4.0, hw=3.0, lo=1, glow=("#ffffff", 1.0, 0.3))
    sparkle(ic, 19, 16, "gold", big=True)


@glyph("fire.rising_slash")
def _(ic):
    # a tall crooked fin of fire rising out of a glowing cut in the ground
    with ic.obj() as o:
        o.paint(m_rect(3, 25, 28, 28), "char", sh_lin(16, 29, 16, 25), 0, -1)
        o.paint(m_line([(4, 26.5), (9, 25.5), (14, 26.5)], 1.2), "gold", 0.9, 1, -1)
    fin = m_poly([(8, 25.5), (9.5, 17), (13, 10), (18, 5), (24, 2.5), (20.5, 7), (18.5, 12), (17.5, 18.5), (17.0, 25.5)])
    with ic.obj(glow=("#ff8a30", 2.0, 0.45)) as o:
        o.paint(fin, "flame", 1 - sh_lin(16, 4, 12, 25), 0, -1)
        o.paint(fin & m_poly([(10.5, 25.5), (12, 18), (15, 12), (16, 18), (15, 25.5)]), "flame", 1.0, 3, -1)
    dots(ic, [(22, 10), (25, 17), (5, 18), (24, 22), (6, 11)], "flame", 3)
    sparkle(ic, 13, 25, "gold")


@glyph("fire.fire_slam")
def _(ic):
    # a fireball slammed into the ground bursts apart, flinging rocks
    streak(ic, [(16, 2.5), (16, 12)], 1.5, 4.0, "flame", 1, 3, a0=0.2)
    cx, cy = 16.0, 24.5
    star = []
    for k in range(17):
        a = math.radians(180 + k * 180 / 16)
        r = (11.5 if k % 4 == 2 else 9.0) if k % 2 == 1 else 5.0
        star.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    star = [(3, 25)] + star + [(29, 25)]
    with ic.obj(glow=("#ffb040", 2.2, 0.5)) as o:
        m = m_poly(star)
        o.paint(m, "flame", sh_rad(cx, cy, 11.5) * 1.3, 0, -1)
    with ic.obj() as o:
        o.paint(m_rect(3, 25, 28, 28), "char", sh_lin(16, 29, 16, 25), 0, -1)
        o.paint(m_ell(16, 25.5, 6, 1.2), "gold", 0.8, 2, -1)
    blob(ic, [(5, 8), (26, 9), (8, 3), (23, 4)], "char", 3, size=2)


@glyph("fire.fire_daggers")
def _(ic):
    # two crossed daggers with blades of fire
    for flip in (False, True):
        def F(x, y):
            return (31 - x, y) if flip else (x, y)
        blade = m_poly([F(9.5, 20.5), F(11.5, 22.5), F(26.5, 5.5), F(27.5, 3.5), F(25.5, 4.5)])
        with ic.obj(glow=("#ff8a30", 1.6, 0.45)) as o:
            o.paint(blade, "flame", sh_lin(*F(10, 22), *F(26, 5)), 1, -1)
            o.tone(blade & m_line([F(11, 21), F(25.5, 5.5)], 0.9), "flame", 4)
        with ic.obj() as o:
            o.paint(m_line([F(6.5, 20.5), F(12.0, 26.0)], 2.0), "gold", 0.8, 1, -1)
            o.paint(m_line([F(9.0, 23.5), F(4.5, 28.0)], 2.4), "wood", 0.5, 1, -1)
            o.paint(m_disc(*F(4.0, 28.5), 1.3), "gold", 0.8, 1, -1)
    sparkle(ic, 16, 14, "white", big=True)
    dots(ic, [(16, 4), (6, 10), (25, 10)], "flame", 3)


@glyph("fire.inferno_blast")
def _(ic):
    # both fists blast a huge cone of fire
    cone = m_poly([(7, 13), (7, 18), (29, 29), (26, 25), (29, 21), (26.5, 15.5), (29, 10), (26, 6), (29, 2)])
    with ic.obj(glow=("#ff8a30", 1.6, 0.45)) as o:
        o.paint(cone, "flame", 1 - sh_lin(7, 15.5, 29, 15.5) * 0.9, 0, -1)
        o.paint(cone & m_poly([(7, 14), (7, 17), (25, 22), (22, 15.5), (25, 9)]), "flame", 1 - sh_lin(7, 15.5, 25, 15.5),
                2, -1)
    with ic.obj() as o:
        for y in (11.5, 19.5):
            fist = m_ell(5.0, y, 2.8, 2.6)
            o.paint(fist, "skin", sh_sph(5, y, 2.8), 1, -1)
        o.paint(m_rect(2, 9, 2, 22), "cloth", 0.5, 1, -1)
    dots(ic, [(16, 5), (20, 27), (13, 25)], "flame", 3)


@glyph("fire.phoenix_dive")
def _(ic):
    # Avatar State: a firebird diving with its wings spread
    with ic.obj(glow=("#ffa040", 2.0, 0.5)) as o:
        lw = m_poly([(15, 13), (10, 9), (6, 4), (3.5, 3.5), (5, 8), (3, 9), (6, 12.5), (4.5, 14), (9, 16), (14, 18)])
        rw = m_poly([(31 - x, y) for x, y in [(15, 13), (10, 9), (6, 4), (3.5, 3.5), (5, 8), (3, 9), (6, 12.5), (4.5, 14),
                                              (9, 16), (14, 18)]])
        o.paint(lw | rw, "flame", sh_lin(4, 4, 15, 16), 0, -1)
        tail = m_poly([(14.5, 13), (13, 6), (14.5, 7.5), (15.5, 3), (16.5, 7.5), (18, 6), (16.5, 13)])
        o.paint(tail, "flame", sh_lin(16, 3, 16, 13), 1, 3)
        body = m_ell(15.5, 18.0, 2.6, 5.0)
        o.paint(body, "flame", 1 - sh_lin(15.5, 13, 15.5, 23) * 0.4, 2, -1)
        head = m_disc(15.5, 23.5, 2.3)
        o.paint(head, "gold", sh_sph(15.5, 23.5, 2.3), 1, -1)
        o.paint(m_poly([(14.3, 25), (16.7, 25), (15.5, 28.5)]), "gold", 0.3, 0, 2)
        o.tone(m_rect(14, 23, 14, 23) | m_rect(17, 23, 17, 23), "char", 0)
    dots(ic, [(10, 21), (21, 21), (8, 25), (23, 26)], "flame", 3)


@glyph("fire.comet_fall")
def _(ic):
    # Avatar State: a huge flaming comet plunging at the ground, its fiery tail behind it
    tail, ts = stroke([(2.5, 2.5), (16, 16)], 2.0, 12.0)
    with ic.obj(glow=("#ff8a30", 1.6, 0.4)) as o:
        o.paint(tail, "flame", ts, 0, -1)
        o.paint(stroke([(6, 6), (16, 16)], 1.0, 5.0)[0], "flame", 1.0, 3, -1)
    with ic.obj() as o:
        o.paint(m_rect(3, 26, 28, 28), "char", 0.5, 0, -1)
        o.paint(m_ell(20.5, 26.5, 7.5, 1.3), "gold", 0.8, 1, -1)
    cx, cy, r = 19.0, 18.5, 6.8
    with ic.obj(glow=("#ffb040", 2.4, 0.55)) as o:
        o.paint(m_disc(cx, cy, r), "flame", sh_rad(cx + 2.4, cy + 2.4, r * 1.6) * 1.2, 0, -1)
        core = m_poly([(cx - 4.2, cy - 1.5), (cx - 2.5, cy - 4.0), (cx + 0.5, cy - 3.8), (cx + 1.6, cy - 1.0),
                       (cx, cy + 1.2), (cx - 3.0, cy + 1.0)])
        o.paint(core, "char", sh_sph(cx - 1.5, cy - 1.5, 4.0), 2, -1)
        o.tone(core & m_line([(cx - 3.2, cy - 0.6), (cx - 1.0, cy - 2.0), (cx + 0.6, cy - 1.0)], 1.0), "gold", 2)
    dots(ic, [(9, 19), (6, 14), (13, 6), (25, 10), (27, 14)], "flame", 3)


# ------------------------------------------------------------------------------------------------ lightning

@glyph("lightning.lightning_strike")
def _(ic):
    # a bolt of lightning with forks, crackling with sparks
    bolt = m_poly([(21, 2.5), (9.5, 15.5), (15.0, 15.5), (8.5, 29), (23.5, 12.5), (17.5, 12.5), (25.0, 2.5)])
    with ic.obj(glow=("#8c7cff", 2.6, 0.55)) as o:
        o.paint(bolt, "bolt", 0.5, 1, 2)
        core = m_poly([(21.8, 4), (12.2, 14.6), (17.3, 14.6), (12.5, 24), (21.0, 13.5), (15.6, 13.5), (23.3, 4)])
        o.paint(core & bolt, "bolt", 1.0, 3, -1)
    with ic.obj(outline=False, bevel=False, glow=("#8c7cff", 1.0, 0.35)) as o:
        o.tone(m_line([(10.5, 15.5), (6.5, 19.5), (7.0, 22.5)], 1.0), "bolt", 3)
        o.tone(m_line([(22.5, 13.0), (26.5, 17.0), (25.5, 20.5)], 1.0), "bolt", 3)
    sparkle(ic, 6, 6, "bolt", big=True)
    sparkle(ic, 26, 25, "bolt")
    dots(ic, [(4, 12), (27, 9), (14, 27)], "violet", 3)


@glyph("lightning.redirect")
def _(ic):
    # incoming lightning caught at the bottom of its path and sent back up and away
    with ic.obj(glow=("#8c7cff", 2.0, 0.5)) as o:
        o.paint(m_line([(3, 3), (8.5, 9.0), (5.0, 11.0), (10.0, 19.0)], 2.6), "bolt", 0.6, 1, 3)
    m, s = stroke(arcpts(15.5, 19.0, 5.5, 180, 360, 30), 2.8)
    with ic.obj(glow=("#c8c0ff", 2.0, 0.5)) as o:
        o.paint(m, "bolt", 1.0, 3, -1)
        o.paint(m_line([(21, 19), (22.5, 10.5)], 2.8), "bolt", 1.0, 3, -1)
    arrow(ic, (22.5, 11.5), (25.0, 3.0), "bolt", w=2.8, head=5.2, hw=4.2, lo=3, glow=("#c8c0ff", 1.5, 0.45))
    sparkle(ic, 15, 24, "white", big=True)
    with ic.obj(outline=False, bevel=False) as o:
        o.tone(m_line(arcpts(15.5, 19.0, 8.0, 40, 140, 16), 1.0), "violet", 2, alpha=0.7)
    dots(ic, [(27, 17), (5, 22), (12, 4), (26, 27)], "violet", 3)


@glyph("lightning.sky_splitter")
def _(ic):
    # Avatar State: a colossal bolt from the storm cloud to the ground, splitting it open
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_ell(16, 4.5, 13, 3.4) | m_ell(9, 6.5, 6, 2.6) | m_ell(23, 6.5, 6, 2.6), "cloud", sh_lin(16, 9, 16, 1),
                0, -1)
    pts = [(16, 6), (12.5, 12), (18, 14), (13, 20.5), (17.5, 22), (15.5, 26)]
    with ic.obj(glow=("#8c7cff", 2.6, 0.55)) as o:
        o.paint(m_line(pts, 4.0), "bolt", 0.5, 1, 2)
        o.paint(m_line(pts, 1.6), "bolt", 1.0, 3, -1)
    with ic.obj() as o:
        ground = m_rect(3, 25, 28, 28) & ~m_poly([(12.5, 25), (19, 25), (16.5, 29)])
        o.paint(ground, "stone", sh_lin(16, 29, 16, 25), 0, 2)
        o.paint(m_poly([(12.5, 25), (19, 25), (16.5, 29)]) & m_rect(3, 25, 28, 28), "bolt", 0.7, 2, 3)
    blob(ic, [(8, 21), (23, 20), (5, 17), (26, 15)], "stone", 3, size=2)


# ------------------------------------------------------------------------------------------------ earth

@glyph("earth.grounded")
def _(ic):
    # stuck inside solid rock, and fine
    with ic.obj() as o:
        rock = m_rect(3, 12, 28, 28)
        o.paint(rock, "rock", sh_lin(16, 28, 16, 12) * 0.7, 0, 3)
        o.tone(m_line([(3, 17.5), (9, 16.5), (16, 18.0), (22, 16.5), (28, 17.5)], 1.0), "rock", 1)
        o.tone(m_line([(3, 23.5), (10, 24.5), (18, 22.5), (28, 23.5)], 1.0), "rock", 1)
        o.tone(m_rect(3, 12, 28, 12), "grass", 3)
        o.tone(m_rect(3, 13, 28, 13), "grass", 2)
        for x, y in ((6, 20), (24, 20), (21, 26), (7, 26)):
            o.tone(m_rect(x, y, x + 1, y), "rock", 4)
    figure(ic, 14.5, 10.0, "stance", s=0.95)
    with ic.obj(glow=("#a8f080", 1.6, 0.5)) as o:
        o.paint(m_line([(20.5, 6.0), (23.0, 8.5), (28.0, 3.0)], 2.4), "good", sh_lin(20, 9, 28, 3), 1, -1)


@glyph("earth.stone_wall")
def _(ic):
    # a slab of stone wall shoved forward
    with ic.obj() as o:
        front = m_rect(5, 7, 15, 27)
        bricks(o, front, "stone", 5, 7, bw=5, bh=4, lo=1, hi=3)
        o.paint(m_poly([(5, 7), (8.5, 3.5), (19, 3.5), (16, 7)]) & ~front, "stone", 0.9, 3, -1)
        o.paint(m_poly([(16, 7), (19, 3.5), (19, 23.5), (16, 28)]) & ~front, "stone", 0.2, 0, 1)
    for y in (10.5, 16.5, 22.5):
        streak(ic, [(2, y), (4, y)], 1.0, 1.0, "dust", 1, 2, a0=0.2)
    arrow(ic, (20.5, 15.5), (29.0, 15.5), "grass", w=3.0, head=5.0, hw=4.5, lo=1, glow=("#d6ec9a", 1.4, 0.4))
    blob(ic, [(18, 26), (21, 24), (7, 28)], "rock", 3, size=1)


@glyph("earth.boulder_throw")
def _(ic):
    # a boulder hurled through the air, dirt trailing behind it
    for y, x0, x1 in ((9.5, 3, 11), (15.5, 2, 9), (21.5, 3, 11)):
        streak(ic, [(x0, y), (x1, y)], 1.0, 1.4, "dust", 1, 3, a0=0.15)
    boulder(ic, 19.0, 15.0, 8.2, "rock", seed=2, glow=("#d6ec9a", 1.2, 0.25))
    blob(ic, [(9, 26), (6, 4), (11, 6), (13, 24)], "rock", 3, size=2)
    with ic.obj() as o:
        o.paint(m_rect(3, 27, 28, 28), "grass", 0.5, 0, 2)


@glyph("earth.rising_pillar")
def _(ic):
    # a pillar shooting up out of the ground and a stone bridge reaching out from it
    with ic.obj() as o:
        o.paint(m_rect(3, 26, 28, 28), "grass", 0.5, 0, 2)
    with ic.obj() as o:
        pil = m_rect(5, 11, 12, 27)
        bricks(o, pil, "stone", 5, 11, bw=8, bh=4, lo=1, hi=3)
        o.tone(m_rect(11, 11, 12, 27), "stone", 0)
        o.paint(m_rect(5, 9, 12, 10), "stone", 1.0, 3, -1)
        bridge = m_rect(12, 11, 28, 14)
        o.paint(bridge, "stone", sh_lin(20, 14, 20, 11), 1, 3)
        o.tone(m_rect(12, 15, 28, 15), "stone", 0)
        for x in (17, 22, 27):
            o.tone(m_rect(x, 11, x, 14), "stone", 1)
    arrow(ic, (8.5, 8.5), (8.5, 2.0), "grass", w=2.4, head=4.4, hw=3.8, lo=1, glow=("#d6ec9a", 1.2, 0.4))
    blob(ic, [(14, 22), (3, 22), (16, 25)], "rock", 3, size=2)
    streak(ic, [(14, 24), (14, 18)], 1.0, 1.0, "dust", 1, 3, a0=0.1)


@glyph("earth.stone_armor")
def _(ic):
    # a breastplate of rock with heavy shoulder plates
    with ic.obj() as o:
        chest = m_poly([(8.5, 7), (12.5, 7), (16, 11), (19.5, 7), (23.5, 7), (24, 14), (21.5, 22), (20, 27), (12, 27),
                        (10.5, 22), (8, 14)])
        o.paint(chest, "rock", 1 - sh_lin(8, 7, 24, 27), 1, -1)
        o.tone(chest & m_line([(16, 11.5), (16, 26.5)], 1.0), "rock", 1)
        o.tone(chest & (m_line(arcpts(12.5, 12.5, 4.0, 40, 140, 12), 1.0) | m_line(arcpts(19.5, 12.5, 4.0, 40, 140, 12),
                                                                                  1.0)), "rock", 0)
        for y in (20, 23.5):
            o.tone(chest & m_line([(10, y), (16, y + 1.0), (22, y)], 1.0), "rock", 0)
            o.tone(chest & m_line([(10, y + 1), (16, y + 2.0), (22, y + 1)], 1.0), "rock", 3)
        o.tone(chest & m_line([(19.5, 9.5), (21, 13), (20, 15)], 1.0), "rock", 0)
    with ic.obj() as o:
        for cx in (6.5, 25.5):
            sh = m_ell(cx, 9.5, 4.0, 3.4)
            o.paint(sh, "stone", sh_sph(cx, 9.5, 4.0), 1, -1)
            o.tone(sh & m_line(arcpts(cx, 13.5, 4.2, 230, 310, 10), 1.0), "stone", 1)
    sparkle(ic, 11, 10, "white")
    blob(ic, [(4, 25), (26, 24), (27, 28)], "rock", 3, size=2)


@glyph("earth.stone_fists")
def _(ic):
    # a fist of stone punching, the impact cracking the air
    with ic.obj() as o:
        arm = m_rect(2, 13, 9, 20)
        o.paint(arm, "stone", sh_lin(5, 20, 5, 13), 0, 2)
        fist = m_poly([(9, 9.5), (19.5, 9.5), (21.5, 11.5), (21.5, 21), (19.5, 23), (9, 23)])
        o.paint(fist, "rock", 1 - sh_lin(9, 9.5, 21, 23), 1, -1)
        for y in (13, 16.5, 20):
            o.tone(fist & m_rect(14, int(y), 21, int(y)), "rock", 0)
        o.paint(m_rect(10, 18, 15, 22), "rock", 0.7, 2, 3)
        o.tone(m_rect(9, 9, 9, 23), "rock", 0)
    for a in (-40, 0, 40):
        ca, sa = math.cos(math.radians(a)), math.sin(math.radians(a))
        streak(ic, [(23.5 + ca * 1.5, 16 + sa * 3.5), (23.5 + ca * 5.5, 16 + sa * 8.5)], 1.6, 1.0, "dust", 2, 3, a0=1.0,
               a1=0.5)
    blob(ic, [(25, 6), (27, 25), (24, 27)], "rock", 3, size=2)


@glyph("earth.dust_veil")
def _(ic):
    # a dust cloud nobody can see through
    with ic.obj() as o:
        cloud = np.zeros((S, S), bool)
        for x, y, r in ((7.5, 18, 5.0), (14, 13, 6.4), (21.5, 14.5, 5.6), (24.5, 21, 4.6), (12, 22, 5.6), (19, 23, 5.0)):
            cloud |= m_disc(x, y, r)
        o.paint(cloud, "dust", sh_lin(16, 27, 14, 7), 0, -1, dither=True)
    with ic.obj() as o:
        eye = m_poly([(7.5, 17.5), (12, 13.5), (20, 13.5), (24.5, 17.5), (20, 21.5), (12, 21.5)])
        o.tone(eye, "white", 2)
        o.paint(m_disc(16, 17.5, 3.0), "grass", sh_sph(16, 17.5, 3.0), 0, -1)
        o.tone(m_disc(16, 17.5, 1.3), "eye", 0)
        o.tone(m_rect(14, 15, 14, 15), "eye", 1)
    with ic.obj() as o:
        o.paint(m_line([(7.5, 25.5), (24.5, 9.5)], 2.6), "hostile", 0.7, 1, -1)


@glyph("earth.sky_crash")
def _(ic):
    # a huge boulder dropping out of the sky onto a marked target
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_ell(16, 25.5, 9.0, 2.6), "shadow", 1.0, alpha=0.35)
    with ic.obj(glow=("#ff7060", 1.2, 0.35)) as o:
        o.paint(m_ell(16, 25.5, 10.0, 3.0) & ~m_ell(16, 25.5, 8.0, 1.8), "hostile", 0.7, 1, -1)
        o.paint(m_ell(16, 25.5, 3.5, 1.0), "hostile", 0.7, 1, -1)
    for x in (8, 13, 19, 24):
        streak(ic, [(x, 2.5), (x, 7.0)], 1.0, 1.0, "dust", 1, 3, a0=0.1)
    boulder(ic, 16.0, 12.5, 8.4, "rock", seed=5)


@glyph("earth.earth_wave")
def _(ic):
    # the bender riding a rolling wave of earth that curls over at the front
    wave = m_poly([(3, 28.5), (3, 24), (8, 21), (13, 17.5), (18, 15), (22.5, 14), (26, 14.8), (28.5, 17.5), (28.5, 21),
                   (26.5, 19.0), (25.5, 22.0), (28.5, 28.5)])
    with ic.obj() as o:
        o.paint(wave, "rock", sh_lin(8, 28, 22, 14), 0, -1)
        for k in range(4):
            o.tone(wave & m_line([(4 + k * 5.5, 28.5), (10 + k * 5.5, 18 - k * 0.6)], 1.0), "rock", 1)
        o.paint(wave & stroke([(4, 23.6), (8, 21), (13, 17.5), (18, 15), (22.5, 14), (26, 14.8), (28.5, 17.5)], 1.2,
                              2.6)[0], "grass", 0.8, 1, -1)
    figure(ic, 19.5, 2.0, "ride", s=0.82)
    blob(ic, [(27, 10), (26, 24), (5, 18), (29, 12)], "rock", 3, size=2)
    for y, x0 in ((9.5, 3), (13.5, 4)):
        streak(ic, [(x0, y), (x0 + 7, y)], 1.0, 1.0, "dust", 1, 3, a0=0.15)


@glyph("earth.titan_wall")
def _(ic):
    # Avatar State: an enormous wall tearing out of the ground and toppling onto a small figure
    with ic.obj(outline=False, bevel=False) as o:
        o.tone(m_line(arcpts(5, 27, 22.5, -80, -35, 20), 1.0), "dust", 3, alpha=0.7)
    with ic.obj() as o:
        slab = m_poly([(3, 27.5), (8.5, 27.5), (26.5, 6.5), (21.0, 2.5)])
        o.paint(slab, "stone", sh_lin(26, 27, 6, 3), 1, 3)
        for k in range(1, 6):
            t = k / 6
            a = (3 + (21 - 3) * t, 27.5 + (2.5 - 27.5) * t)
            b = (8.5 + (26.5 - 8.5) * t, 27.5 + (6.5 - 27.5) * t)
            o.tone(slab & m_line([a, b], 1.0), "stone", 0)
        o.tone(slab & m_line([(4.5, 26), (21.8, 4)], 1.0), "stone", 4)
    figure(ic, 22.5, 13.5, "duck", s=0.75)
    with ic.obj() as o:
        o.paint(m_rect(3, 27, 28, 28), "rock", 0.4, 0, 2)
    blob(ic, [(11, 25), (14, 22), (27, 24)], "rock", 3, size=2)


@glyph("earth.earthen_moon")
def _(ic):
    # Avatar State: a huge ball of torn-up rock overhead, chunks still rising to it from the ground
    with ic.obj() as o:
        o.paint(m_rect(3, 26, 28, 28), "rock", 0.4, 0, 2)
        o.paint(m_ell(16, 26.5, 7, 1.2), "rock", 0.0, 0, 0)
    for x, y0, y1 in ((7, 24, 18), (25, 24, 19), (16, 25, 21)):
        streak(ic, [(x, y0), (x, y1)], 1.0, 1.0, "dust", 1, 3, a0=0.1)
    blob(ic, [(6, 16), (24, 17), (15, 19)], "rock", 3, size=2)
    m = boulder(ic, 16.0, 10.0, 8.8, "rock", seed=9, glow=("#d6ec9a", 1.2, 0.25))
    with ic.obj(outline=False, bevel=False) as o:
        for x, y, r in ((12.5, 8, 1.6), (19, 12.5, 1.9), (18, 6, 1.0)):
            o.tone(m_disc(x, y, r) & m, "rock", 1)
            o.tone(m_disc(x - 0.6, y - 0.6, r * 0.5) & m, "rock", 0)
        o.tone(m & m_line([(9, 14), (13, 17)], 1.0), "grass", 2)


# ------------------------------------------------------------------------------------------------ avatar

@glyph("avatar.avatar_state")
def _(ic):
    # the bender blazing with light, eyes glowing, the four elements around
    with ic.obj(outline=False, bevel=False) as o:
        for k in range(8):
            a = math.radians(k * 45 + 22.5)
            o.paint(m_poly([(16 + 3 * math.cos(a - 0.3), 15 + 3 * math.sin(a - 0.3)),
                            (16 + 13.5 * math.cos(a), 15 + 13.5 * math.sin(a)),
                            (16 + 3 * math.cos(a + 0.3), 15 + 3 * math.sin(a + 0.3))]), "spirit", 0.3, 0, 2, alpha=0.55)
    figure(ic, 16, 7.5, "up", s=1.0, cloth="spirit", skin="spirit", glow=("#9fe7ff", 2.2, 0.55), eyes="white")
    # the four elements: air swirl, water drop, earth rock, fire flame
    with ic.obj(glow=("#ffbe48", 1.0, 0.35)) as o:
        o.paint(m_line(curl(4, 8.5, 6.5, 2.0, True), 1.6), "a", 0.8, 1, -1)
    with ic.obj(glow=("#56a6ff", 1.0, 0.35)) as o:
        d = m_disc(26, 7.5, 2.4) | m_poly([(26, 2.5), (23.8, 6.6), (28.2, 6.6)])
        o.paint(d, "w", sh_sph(26, 7, 3), 0, -1)
    with ic.obj(glow=("#74ca46", 1.0, 0.35)) as o:
        r = m_poly([(3.5, 26), (5, 22.5), (8, 22), (9, 25), (7.5, 27.5), (4.5, 27.5)])
        o.paint(r, "e", sh_lin(8, 28, 4, 22), 0, -1)
    with ic.obj(glow=("#ff7a28", 1.0, 0.35)) as o:
        f = m_poly([(23.5, 27.5), (23, 24.5), (25, 21), (25.5, 23.5), (27, 22), (28.5, 25), (28, 27.5)])
        o.paint(f, "f", 1 - sh_lin(26, 21, 26, 28), 0, -1)


# ------------------------------------------------------------------------------------------------ generation

# the Avatar State moves get the four element gems on the frame corners
AVATAR_MOVES = {"air.sky_maelstrom", "air.gale_cannon", "water.oceans_wrath", "blood.blood_frenzy", "blood.moon_call",
                "fire.phoenix_dive", "fire.comet_fall", "lightning.sky_splitter", "earth.titan_wall",
                "earth.earthen_moon"}

# symbols with a full-moon version (Sprites.ability asks for <icon>_moon for every water-element ability that is not a
# passive while the bender is moonlit): the theme it is redrawn in
MOON_VARIANTS = {
    "water.water_spout": "water_moon", "water.tide_shield": "water_moon", "water.water_whip": "water_moon",
    "water.deep_freeze": "water_moon", "water.crashing_wave": "water_moon", "water.icefall": "water_moon",
    "water.frost_barrage": "water_moon", "water.water_cannon": "water_moon", "water.oceans_wrath": "water_moon",
    "blood.blood_frenzy": "blood_moon", "blood.moon_call": "blood_moon",
}


def group_of(ability_id: str) -> str:
    return ability_id.split(".", 1)[0]


def render(ability_id: str, theme: str | None = None) -> Image.Image:
    ic = Icon(theme or group_of(ability_id), ability_id in AVATAR_MOVES)
    GLYPHS[ability_id](ic)
    return ic.finish()


# ------------------------------------------------------------------------------------------------ elite mode (decision 119)

def elite_mark(ic):
    """The elite star: a gold four-pointed spark in the top right corner of every elite symbol."""
    with ic.obj(glow=("#ffe07a", 1.6, 0.6)) as o:
        star = m_poly([(26.5, 1.5), (27.6, 4.4), (30.5, 5.5), (27.6, 6.6), (26.5, 9.5), (25.4, 6.6), (22.5, 5.5), (25.4, 4.4)])
        o.paint(star, "gold", 1 - sh_lin(26.5, 1.5, 26.5, 9.5) * 0.6, 1, -1)
    sparkle(ic, 26, 5, "white")


@glyph("water.elite_tide_bubble")
def _(ic):
    # the bender inside a ball of water that throws an arrow back
    with ic.obj(glow=("#8fd0ff", 1.8, 0.45)) as o:
        o.paint(m_ring(15, 16.5, 9.5, 12.2), "water", np.clip((np.hypot(X - 15, Y - 16.5) - 9.5) / 2.7, 0, 1), 0, -1)
        o.tone(m_ring(15, 16.5, 10.8, 11.6) & (X < 12) & (Y < 13), "water", 4)
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_disc(15, 16.5, 9.4), "water", 0.6, 1, 2, alpha=0.35)
    figure(ic, 15.0, 9.5, "stance", s=0.8)
    hostile_arrow(ic, (30.5, 25.5), (26.0, 23.0))
    blob(ic, [(4, 6), (27, 27), (3, 26)], "foam", 1, size=1)
    elite_mark(ic)


@glyph("water.elite_ring_tide")
def _(ic):
    # waves rolling out in rings from the bender in the middle
    for rx, ry, w in ((13.5, 5.5, 2.2), (9.0, 3.6, 1.8)):
        with ic.obj(glow=("#8fd0ff", 1.2, 0.35)) as o:
            ring = m_ell(16, 22, rx, ry) & ~m_ell(16, 22, rx - w, ry - w * 0.55)
            o.paint(ring, "water", sh_lin(16, 22 + ry, 16, 22 - ry), 0, -1)
            o.tone(ring & (Y < 22 - ry * 0.4), "foam", 2)
    figure(ic, 16.0, 7.0, "push", s=0.8)
    blob(ic, [(3, 18), (29, 18), (6, 26), (26, 27)], "foam", 1, size=1)
    elite_mark(ic)


@glyph("water.elite_glacier_path")
def _(ic):
    # a line of ice spikes, taller and taller, ending in a huge one
    with ic.obj() as o:
        o.paint(m_rect(1, 26, 30, 29), "ice", sh_lin(16, 29, 16, 26), 0, 2)
    for k, (cx, h, w) in enumerate(((4.0, 4.0, 3.0), (8.5, 6.0, 3.6), (13.5, 8.5, 4.2), (19.0, 11.0, 4.8), (25.5, 20.5, 8.5))):
        spike = m_poly([(cx - w / 2, 26), (cx + w / 2, 26), (cx + 0.4, 26 - h)])
        with ic.obj(glow=("#bff0ff", 1.2 + 0.2 * k, 0.35)) as o:
            o.paint(spike, "ice", 0.4, 1, 2)
            o.paint(spike & (X < cx), "ice", 1 - sh_lin(cx, 26 - h, cx, 26) * 0.4, 2, -1)
    blob(ic, [(22, 8), (29, 10), (24, 4)], "ice", 3, size=1)
    sparkle(ic, 25, 9, "white", big=True)
    elite_mark(ic)


@glyph("water.elite_hailstorm")
def _(ic):
    # a dark cloud raining ice spikes
    with ic.obj(glow=("#b6c4e6", 1.0, 0.3)) as o:
        cloud = m_ell(10, 8, 7, 4) | m_ell(18, 6.5, 7.5, 5) | m_ell(23, 9, 6, 3.6)
        o.paint(cloud, "cloud", sh_lin(16, 13, 16, 2), 0, -1)
    for cx, top in ((7, 14), (13, 17), (19, 14.5), (25, 17.5), (10, 22), (22, 23)):
        spike = m_poly([(cx - 1.3, top), (cx + 1.3, top), (cx, top + 5.5)])
        with ic.obj(glow=("#bff0ff", 1.0, 0.3)) as o:
            o.paint(spike, "ice", 0.6, 1, -1)
        streak(ic, [(cx, top - 3), (cx, top - 0.5)], 0.8, 0.8, "ice", 2, 3, a0=0.1)
    with ic.obj() as o:
        o.paint(m_rect(1, 28, 30, 30), "ice", 0.4, 0, 2)
    elite_mark(ic)


@glyph("air.elite_sky_lance")
def _(ic):
    # a beam of wind out of the sky onto the ground, a ring where it strikes
    with ic.obj(glow=("#fff0c0", 2.4, 0.5)) as o:
        beam = m_rect(12, 0, 19, 24)
        o.paint(beam, "wind", 1 - np.abs(X - 15.5) / 4.2, 1, -1)
    with ic.obj(glow=("#fff0c0", 1.4, 0.4)) as o:
        o.paint(m_ell(15.5, 25, 11, 3.0) & ~m_ell(15.5, 25, 8.4, 1.8), "wind", 0.7, 1, -1)
    for x in (6, 25):
        streak(ic, [(15.5, 25), (x, 21)], 1.2, 0.6, "wind", 1, 3, a0=0.3)
    sparkle(ic, 15, 24, "white", big=True)
    elite_mark(ic)


@glyph("air.elite_hand_cannon")
def _(ic):
    # the bender's palm on the target's back, the wind bursting out of the target's chest
    figure(ic, 8.0, 8.0, "push", s=0.95)
    figure(ic, 16.5, 8.0, "stance", s=0.95, cloth="hostile", hair=True)
    cx, cy = 21.0, 15.0
    for a in range(-40, 41, 20):
        r = math.radians(a)
        streak(ic, [(cx, cy), (cx + 9 * math.cos(r), cy + 9 * math.sin(r))], 1.8, 0.5, "wind", 1, -1, a0=0.6, glow=("#fff0c0", 1.4, 0.4))
    sparkle(ic, 20, 15, "white", big=True)
    elite_mark(ic)


@glyph("air.elite_tempest_wall")
def _(ic):
    # both hands thrust forward and a vast fan of wind roaring away
    for k in range(6):
        y = 6 + k * 4.2
        streak(ic, [(10, 15.5 + (y - 15.5) * 0.15), (30, y)], 1.0 + 0.5 * (k % 2), 2.4, "wind", 1, -1, a0=0.5, glow=("#fff0c0", 1.0, 0.3))
    figure(ic, 6.0, 8.0, "push", s=0.9)
    elite_mark(ic)


@glyph("air.elite_undertow_strike")
def _(ic):
    # the target ripped in on the wind, straight into the bender's fist
    for y in (11, 15, 19):
        streak(ic, [(30, y), (17, 15)], 1.0, 0.6, "wind", 1, 3, a0=0.2)
    figure(ic, 18.5, 8.5, "stance", s=0.8, cloth="hostile", flip=True)
    figure(ic, 7.0, 7.5, "push", s=0.95)
    with ic.obj(glow=("#ffffff", 1.8, 0.6)) as o:
        burst = m_poly([(13, 11), (14.5, 14), (18, 14.5), (14.8, 16.2), (15.5, 19.5), (13, 17), (10.5, 19), (11.4, 15.8), (8.5, 14), (11.8, 13.8)])
        o.paint(burst, "wind", 0.9, 2, -1)
    elite_mark(ic)


@glyph("fire.elite_fire_geyser")
def _(ic):
    # a crack in the ground and a column of fire roaring out of it
    with ic.obj() as o:
        o.paint(m_rect(1, 25, 30, 29), "char", sh_lin(16, 29, 16, 25), 0, -1)
        o.tone(m_line([(10, 26), (13, 27), (16, 25.5), (19, 27.5), (22, 26)], 1.0), "gold", 2)
    prof = (lambda t: 3.0 + 4.0 * t)
    m, _s = stroke([(16, 25), (15, 18), (17, 11), (16, 3)], prof)
    with ic.obj(glow=("#ffb040", 2.4, 0.55)) as o:
        o.paint(m, "flame", 1 - sh_lin(16, 3, 16, 25) * 0.8, 0, -1)
        o.tone(m & m_line([(16, 24), (15.4, 16), (16.4, 8)], 1.2), "flame", 4)
    blob(ic, [(9, 9), (23, 7), (25, 14), (7, 16)], "flame", 3, size=1)
    elite_mark(ic)


@glyph("earth.elite_boulder_storm")
def _(ic):
    # four boulders hanging round the bender, ready to fly
    figure(ic, 16.0, 11.0, "up", s=0.75)
    for k, (cx, cy, r) in enumerate(((6.5, 8.5, 4.2), (25.0, 9.5, 4.0), (7.5, 21.0, 4.0), (24.5, 22.0, 4.2))):
        boulder(ic, cx, cy, r, "rock", seed=11 + k)
    with ic.obj() as o:
        o.paint(m_rect(3, 28, 28, 30), "grass", 0.5, 0, 2)
    elite_mark(ic)


@glyph("earth.elite_spike_field")
def _(ic):
    # a great spike of rock bursting out of the ground, someone thrown above it
    with ic.obj() as o:
        o.paint(m_rect(1, 26, 30, 29), "grass", 0.5, 0, 2)
    for cx, h, w in ((7, 7, 4.5), (25, 8, 5)):
        sp = m_poly([(cx - w / 2, 26), (cx + w / 2, 26), (cx, 26 - h)])
        with ic.obj() as o:
            o.paint(sp, "stone", 0.5, 1, 3)
    big = m_poly([(10.5, 26), (21.5, 26), (17, 9), (15.5, 7)])
    with ic.obj() as o:
        o.paint(big, "stone", 1 - sh_lin(10, 16, 22, 16) * 0.7, 1, -1)
        o.tone(big & m_line([(14, 25), (16, 10)], 0.9), "stone", 4)
    figure(ic, 16.0, 0.5, "duck", s=0.6, cloth="hostile")
    blob(ic, [(4, 20), (27, 19), (9, 16)], "rock", 3, size=2)
    elite_mark(ic)


@glyph("earth.elite_fair_duel")
def _(ic):
    # two fighters face each other on a slab of stone high in the sky
    with ic.obj(outline=False, bevel=False) as o:
        o.paint(m_ell(16, 28, 9, 1.6), "shadow", 1.0, alpha=0.3)
    with ic.obj() as o:
        slab = m_rect(2, 19, 29, 22)
        o.paint(slab, "stone", sh_lin(16, 22, 16, 19), 1, -1)
        o.tone(m_rect(2, 23, 29, 23), "stone", 0)
    blob(ic, [(8, 25), (22, 26), (15, 24)], "rock", 2, size=1)
    figure(ic, 9.0, 6.0, "stance", s=0.9)
    figure(ic, 22.0, 6.0, "stance", s=0.9, flip=True, cloth="hostile")
    sparkle(ic, 15.5, 12, "white")
    elite_mark(ic)


@glyph("earth.elite_crushing_walls")
def _(ic):
    # two walls of rock clapped together, crushing what stands between them
    with ic.obj() as o:
        o.paint(m_rect(1, 27, 30, 29), "grass", 0.5, 0, 2)
    with ic.obj() as o:
        bricks(o, m_rect(3, 8, 11, 27), "stone", 3, 8, bw=5, bh=3, lo=1, hi=3)
        bricks(o, m_rect(20, 8, 28, 27), "stone", 20, 8, bw=5, bh=3, lo=1, hi=3)
    arrow(ic, (1.0, 5.0), (9.0, 5.0), "stone", w=1.8, head=3.4, hw=2.8, lo=1)
    arrow(ic, (30.0, 5.0), (22.0, 5.0), "stone", w=1.8, head=3.4, hw=2.8, lo=1)
    with ic.obj(glow=("#fff0c0", 1.8, 0.5)) as o:
        burst = m_poly([(15.5, 11), (17, 15), (20, 16), (17, 17.5), (17.5, 22), (15.5, 18.5), (13.5, 22), (14, 17.5), (11, 16), (14, 15)])
        o.paint(burst, "dust", 0.9, 1, -1)
    elite_mark(ic)


def generate(tex: Path, register: Callable[[Path, str, str], None]) -> list[str]:
    done = []
    for ability_id in GLYPHS:
        group, name = ability_id.split(".", 1)
        path = tex / f"gui/sprites/ability/{group}/{name}.png"
        save(render(ability_id), path)
        register(path, "Ability symbols", f"32x32 symbol of {ability_id} (hotbar, skill tree, info panel, toast)")
        done.append(ability_id)
        if ability_id in MOON_VARIANTS:
            mpath = tex / f"gui/sprites/ability/{group}/{name}_moon.png"
            save(render(ability_id, MOON_VARIANTS[ability_id]), mpath)
            register(mpath, "Ability symbols", f"32x32 night-blue full-moon symbol of {ability_id}")
    return done


def small_symbol(img32: Image.Image) -> Image.Image:
    """16x16 version of a 32x32 element symbol (for skill tree nodes and the HUD badge)."""
    small = img32.resize((16, 16), Image.Resampling.BOX)
    px = small.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a < 128:
                px[x, y] = (0, 0, 0, 0)
            else:
                f = 255.0 / a
                px[x, y] = (min(255, int(r * f)), min(255, int(g * f)), min(255, int(b * f)), 255)
    return small
