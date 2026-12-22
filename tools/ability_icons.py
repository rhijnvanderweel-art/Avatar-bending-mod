"""64x64 ability symbols, cut from the owner's own design sheet (decision 139).

`reference/design/ability_symbols.png` is the sheet the owner drew the symbols on: 64 medallions, 8 a row, each a 64x64
picture shown at one and a half times its size (every other pixel is doubled, in both directions). `cut` takes the
doubling back out, so a symbol here is the owner's picture pixel for pixel; it fails if a single pixel of the sheet does
not fit. The sheet's plain background becomes see-through and the dark rim round each medallion a soft shadow.

The sheet has no symbols for the seven moves of the Koizilla (the full and classic jars only): `KOIZILLA` draws those
in the sheet's own way: its water medallion (recovered from the ten water symbols), its five water colours, flat shapes
in three tones lit from the top left, small plus and dot sparkles, and the gold star of the great moves.

Called from tools/gen_textures.py. Output: textures/gui/sprites/ability/<group>/<name>.png, which is the sprite id
AbilityDef.iconPath() points at (avatarbending:ability/air/gust ...); `_moon` beside a water symbol is its full-moon
version, `_noon` Inferno Blast's at high noon (Sprites.ability picks them). The game draws them at 16x16 GUI units
through its own filter (assets/avatarbending/shaders/core/gui_symbol.fsh), so they stay clean at every GUI scale.
"""
from __future__ import annotations

import math
from pathlib import Path
from typing import Callable

import numpy as np
from PIL import Image, ImageDraw

from pixelart import save

ROOT = Path(__file__).resolve().parent.parent
SHEET = ROOT / "reference/design/ability_symbols.png"
S = 64

# where the sheet doubles a column or row of a symbol: the widths of its 64 pixels on the sheet (96 in all)
WIDTHS = [int(c) for c in "1221121212212121211212121212121212121212212121212121212121212121"]
# the sheet, row by row: ability id, and the variant's suffix
ORDER = """
air.air_scooter air.gale_cannon air.gale_slash air.gust air.light_step air.sky_maelstrom air.sky_tempest air.staff_slash
air.stomp_burst air.twister air.vortex_beam air.wind_sphere avatar.avatar_state blood.blood_frenzy blood.disarm blood.moon_call
blood.puppet_master earth.boulder_throw earth.dust_veil earth.earth_lift earth.earth_wave earth.earthen_moon earth.grounded earth.rising_pillar
earth.stone_armor earth.stone_fists earth.stone_wall earth.titan_wall fire.comet_fall fire.ember_skin fire.fire_bow fire.fire_daggers
fire.fire_jet fire.fire_slam fire.fireball fire.flame_guard fire.flame_stream fire.inferno_blast fire.phoenix_dive lightning.lightning_strike
lightning.redirect lightning.sky_splitter water.crashing_wave water.deep_freeze water.frost_barrage water.icefall water.oceans_wrath water.tide_shield
water.water_bond water.water_cannon water.water_spout water.water_whip blood.blood_frenzy_moon blood.moon_call_moon fire.inferno_blast_noon water.crashing_wave_moon
water.deep_freeze_moon water.frost_barrage_moon water.icefall_moon water.oceans_wrath_moon water.tide_shield_moon water.water_cannon_moon water.water_spout_moon water.water_whip_moon
""".split()

BACKGROUND = (10, 20, 34)
RIM = (7, 16, 31)
SHADOW = (3, 10, 26, 115)

# the sheet's water colours, dark to light, and its gold
NAVY, DEEP, BLUE, SKY, CREAM = (9, 18, 52), (16, 41, 93), (28, 107, 219), (56, 194, 255), (215, 251, 255)
GOLD = (255, 230, 155)


def cut() -> dict[str, np.ndarray]:
    """Every symbol of the sheet as 64x64 RGB, checked pixel by pixel against the sheet."""
    sheet = np.array(Image.open(SHEET).convert("RGB"))
    starts = np.concatenate([[0], np.cumsum(WIDTHS)[:-1]])
    out = {}
    for k, name in enumerate(ORDER):
        x0, y0 = 107 + 150 * (k % 8) - 48, 165 + 140 * (k // 8) - 49
        cell = sheet[y0:y0 + 96, x0:x0 + 96]
        small = cell[np.ix_(starts, starts)]
        back = np.repeat(np.repeat(small, WIDTHS, axis=0), WIDTHS, axis=1)
        assert (back == cell).all(), f"{name}: the sheet is not a clean enlargement here"
        out[name] = small
    return out


def see_through(rgb: np.ndarray) -> Image.Image:
    """The sheet's background taken away and its rim made a soft shadow."""
    out = np.dstack([rgb, np.full((S, S), 255, np.uint8)])
    out[(rgb == BACKGROUND).all(axis=2)] = 0
    out[(rgb == RIM).all(axis=2)] = SHADOW
    return Image.fromarray(out, "RGBA")


# ------------------------------------------------------------------------------------------------ the Koizilla's seven

def medallion(symbols: dict[str, np.ndarray]) -> np.ndarray:
    """The empty water medallion: what most of the water symbols agree on, the middle filled with its night blue."""
    stack = np.stack([symbols[n] for n in ORDER if n.startswith("water.") and not n.endswith("_moon")]).astype(int)
    code = (stack[..., 0] << 16) | (stack[..., 1] << 8) | stack[..., 2]
    vote = np.zeros((S, S), int)
    for y in range(S):
        for x in range(S):
            v, c = np.unique(code[:, y, x], return_counts=True)
            vote[y, x] = v[c.argmax()]
    out = np.stack([(vote >> 16) & 255, (vote >> 8) & 255, vote & 255], -1).astype(np.uint8)
    yy, xx = np.mgrid[0:S, 0:S]
    inside = np.hypot(xx - 31.5, yy - 32) < 27
    keep = (out == NAVY).all(axis=2) | (out == DEEP).all(axis=2)
    out[inside & ~keep] = NAVY
    return out


class Canvas:
    """Flat shapes without soft edges on the medallion: drawn eight times as big and cut at half cover."""

    def __init__(self, base: np.ndarray):
        self.px = base.copy()

    def mask(self, draw: Callable[[ImageDraw.ImageDraw, Callable], None]) -> np.ndarray:
        k = 8
        im = Image.new("L", (S * k, S * k), 0)
        draw(ImageDraw.Draw(im), lambda pts: [(x * k, y * k) for x, y in pts])
        return np.array(im.resize((S, S), Image.Resampling.BOX)) >= 128

    def poly(self, pts, colour) -> np.ndarray:
        m = self.mask(lambda d, f: d.polygon(f(pts), fill=255))
        self.px[m] = colour
        return m

    def ellipse(self, cx, cy, rx, ry, colour) -> np.ndarray:
        return self.poly([(cx + rx * math.cos(a), cy + ry * math.sin(a)) for a in np.linspace(0, math.tau, 72, endpoint=False)], colour)

    def stroke(self, pts, widths, colour) -> np.ndarray:
        """A brush stroke along points whose width runs through `widths` (evenly spread along it)."""
        pts = np.array(pts, float)
        d = np.gradient(pts, axis=0)
        d /= np.maximum(1e-6, np.hypot(d[:, 0], d[:, 1]))[:, None]
        n = np.stack([-d[:, 1], d[:, 0]], 1)
        w = np.interp(np.linspace(0, 1, len(pts)), np.linspace(0, 1, len(widths)), widths)[:, None] / 2
        return self.poly([tuple(p) for p in np.concatenate([pts + n * w, (pts - n * w)[::-1]])], colour)

    def sparks(self, plus, dots, colour=BLUE) -> None:
        for x, y in plus:
            for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
                self.px[y + dy, x + dx] = colour
        for x, y in dots:
            self.px[y:y + 2, x:x + 2] = colour

    def star(self, x, y, r, colour) -> None:
        """The sheet's four-pointed star: a plus with a thicker heart."""
        for d in range(-r, r + 1):
            self.px[y + d, x] = colour
            self.px[y, x + d] = colour
        self.px[y - 1:y + 2, x - 1:x + 2] = colour

    def great(self) -> None:
        """The gold underlining of the great moves: the ring's lowest arc and its star."""
        yy, xx = np.mgrid[0:S, 0:S]
        ring = (self.px == SKY).all(axis=2) | (self.px == BLUE).all(axis=2)
        low = ring & (np.hypot(xx - 31.5, yy - 32) > 27) & (yy > 55)
        self.px[low] = GOLD
        self.star(32, 59, 4, GOLD)


def curve(*pts, n=40) -> list[tuple[float, float]]:
    """A smooth line through points (Catmull-Rom)."""
    p = [pts[0], *pts, pts[-1]]
    out = []
    for i in range(1, len(p) - 2):
        a, b, c, d = (np.array(q, float) for q in p[i - 1:i + 3])
        for t in np.linspace(0, 1, n, endpoint=i == len(p) - 3):
            out.append(tuple(0.5 * ((2 * b) + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3)))
    return out


def arc(cx, cy, rx, ry, a0, a1, n=48) -> list[tuple[float, float]]:
    return [(cx + rx * math.cos(math.radians(a)), cy + ry * math.sin(math.radians(a))) for a in np.linspace(a0, a1, n)]


def fists(c: Canvas) -> None:
    # a giant's fist of water coming down, its wrist still a wave, the ground bursting up round it
    c.stroke(curve((50, 9), (44, 16), (36, 21)), [6, 13, 19], BLUE)
    c.stroke(curve((46, 7), (39, 13), (30, 18)), [2, 5, 7], SKY)
    c.poly([(16, 24), (22, 17), (41, 17), (47, 25), (46, 41), (40, 46), (22, 46), (16, 40)], BLUE)
    c.poly([(16, 24), (22, 17), (38, 17), (34, 22), (20, 27), (19, 42), (16, 40)], SKY)
    for k in range(4):
        x = 19 + k * 6.6
        c.poly([(x, 33), (x + 5.2, 32), (x + 5.4, 44), (x + 3, 47), (x + 0.4, 45)], SKY)
        c.poly([(x, 33), (x + 4.6, 32), (x + 4.4, 35), (x, 36.5)], CREAM)
    c.stroke(curve((44, 28), (38, 30), (29, 29)), [5, 5.5, 4], CREAM)
    c.stroke(arc(32, 46, 22, 7, 200, 160), [1, 1], NAVY)
    for x0, y0, x1, y1 in ((14, 48, 7, 38), (20, 51, 14, 44), (50, 48, 57, 37), (44, 51, 51, 44)):
        c.poly([(x0 - 2, y0 + 1), (x0 + 2, y0 + 1), (x1, y1)], CREAM)
    c.stroke(curve((12, 51), (24, 54), (32, 53.5), (42, 54), (53, 50)), [1.5, 3, 3, 3, 1.5], SKY)
    c.sparks([(12, 28), (54, 30)], [(9, 24), (56, 24), (52, 15)])


def oceans_wrath(c: Canvas, symbols) -> None:
    # two seas closing over what stands between them: the sheet's own breaking wave, and its mirror image behind it
    wave = symbols["water.crashing_wave"]
    empty = medallion(symbols)
    subject = (wave != empty).any(axis=2)
    yy, xx = np.mgrid[0:S, 0:S]
    subject &= np.hypot(xx - 31.5, yy - 32) < 26
    dark = {SKY: BLUE, CREAM: SKY, BLUE: (22, 74, 156)}
    for y in range(S):
        for x in range(S):
            if subject[y, x] and 0 <= 63 - x + 3 < S and y - 5 >= 0:
                p = tuple(int(v) for v in wave[y, x])
                tx = 63 - x + 3
                if math.hypot(tx - 31.5, y - 5 - 32) < 26: c.px[y - 5, tx] = dark.get(p, p)
    for y in range(S):
        for x in range(S):
            if subject[y, x] and x - 3 >= 0 and math.hypot(x - 3 - 31.5, y + 2 - 32) < 26: c.px[y + 2, x - 3] = wave[y, x]
    c.star(48, 38, 4, GOLD)


def domain(c: Canvas) -> None:
    # a dome of water standing on the sea, something small held inside it
    c.poly(arc(32, 44, 23, 28, 180, 360), BLUE)
    c.poly(arc(33.5, 45, 19, 23, 180, 360), DEEP)
    c.stroke(arc(32, 44, 21.5, 26.5, 184, 268), [1.5, 4, 1.5], CREAM)
    c.stroke(arc(32, 44, 21.5, 26.5, 282, 352), [1, 2.5, 1], SKY)
    c.stroke(curve((20, 40), (24, 31), (30, 28)), [1, 2.4, 1], SKY)
    # the one held: arms and legs adrift
    c.ellipse(34, 30, 2.9, 2.9, CREAM)
    c.stroke(curve((33, 33), (31, 37), (33, 41)), [4.5, 5, 4], CREAM)
    for pts in ([(32, 35), (27, 33), (24, 36)], [(33, 35), (38, 37), (42, 34)], [(33, 40), (29, 43), (30, 47)], [(34, 40), (38, 43), (41, 42)]):
        c.stroke(curve(*pts), [2.4, 2.2, 1.6], CREAM)
    for y, w, col in ((47, 27, SKY), (50, 24, BLUE), (52.5, 18, SKY)):
        c.stroke(curve((32 - w, y - 2), (32 - w / 2, y), (32, y - 1), (32 + w / 2, y), (32 + w, y - 2)), [1.2, 3, 2.4, 3, 1.2], col)
    c.stroke(curve((8, 45), (18, 47.5), (28, 46)), [1, 2, 1], CREAM)
    c.sparks([(50, 14), (12, 18)], [(55, 22), (45, 9)])


def ice_spikes(c: Canvas) -> None:
    # a row of crystals breaking out of the ground, the tallest in the middle
    for x, base, h, w, lean in ((13, 48, 17, 4.5, -5), (51, 48, 18, 4.5, 5), (21, 50, 27, 5.5, -4), (43, 50, 28, 5.5, 4), (32, 52, 42, 7, 0)):
        tip = (x + lean, base - h)
        left, right, mid = (x - w, base - 3), (x + w, base - 3), (x, base + 1)
        shoulder = 0.32
        l2 = (x - w * 0.95 + lean * shoulder, base - h * (1 - shoulder) * 0.72)
        r2 = (x + w * 0.95 + lean * shoulder, base - h * (1 - shoulder) * 0.72)
        c.poly([tip, r2, right, mid, left, l2], BLUE)
        c.poly([tip, (x + lean * 0.4, base - h * 0.45), mid, left, l2], SKY)
        c.poly([tip, (x - w * 0.2 + lean * 0.4, base - h * 0.45), (x - w * 0.35, base - 1), left, l2], CREAM)
    c.stroke(curve((8, 50), (20, 54), (32, 55), (44, 54), (56, 50)), [1, 2.6, 3, 2.6, 1], SKY)
    c.sparks([(11, 22), (52, 20)], [(17, 14), (47, 12), (8, 34), (55, 35)])


def water_form(c: Canvas) -> None:
    # a koi of living water turning on itself, its fins trailing
    body = curve((49, 21), (41, 13), (28, 13), (18, 22), (17, 35), (25, 45), (35, 46))
    c.stroke(body, [8, 13, 15, 14, 11, 7, 3], BLUE)
    c.stroke(curve((46, 17), (38, 10.5), (27, 10.5), (15.5, 20), (14.5, 34), (22, 44)), [2, 4.5, 5, 5, 4, 1.5], SKY)
    c.stroke(curve((41, 11), (30, 8.6), (18, 15), (13, 26)), [1, 2.4, 2.4, 1], CREAM)
    for tip in ((49, 40), (47, 53), (37, 56)):
        c.stroke(curve((32, 46), ((32 + tip[0]) / 2 + 1, (46 + tip[1]) / 2 - 2), tip), [4, 5, 0.6], SKY)
    c.stroke(curve((33, 46), (41, 46), (50, 46)), [2, 2.4, 0.6], CREAM)
    for pts in ([(33, 18), (38, 25), (36, 31)], [(21, 30), (28, 32), (31, 37)]):
        c.stroke(curve(*pts), [6, 5, 0.8], SKY)
        c.stroke(curve(*[(x - 1, y) for x, y in pts]), [2, 1.6, 0.6], CREAM)
    c.ellipse(45, 18.5, 2.3, 2.3, CREAM)
    c.ellipse(45.6, 18.8, 1.1, 1.1, NAVY)
    c.stroke(curve((50, 24), (54, 27), (53, 32)), [1.6, 1.4, 0.7], SKY)
    c.stroke(curve((46, 26), (48, 31), (46, 35)), [1.6, 1.4, 0.7], SKY)
    c.sparks([(54, 14), (11, 46)], [(8, 38), (56, 40), (24, 56)])


def whirlpool(c: Canvas) -> None:
    # the sea turning round its dark eye, seen from above and before
    c.ellipse(32, 35, 25, 18, BLUE)
    c.ellipse(32, 35.5, 15.5, 10.5, (22, 74, 156))
    c.ellipse(32, 36.5, 7, 4.6, NAVY)
    for k, col in ((0, CREAM), (120, SKY), (240, SKY)):
        pts = []
        for t in np.linspace(0, 1, 60):
            a = math.radians(k + 210 + t * 330)
            r = 24.5 * (1 - t) ** 0.8 + 6.5 * t
            pts.append((32 + math.cos(a) * r, 35 + math.sin(a) * r * 0.72))
        c.stroke(pts, [1, 4.2, 3.4, 2.2, 1], col)
    c.stroke(arc(32, 35, 24.5, 17.6, 200, 262), [1, 2.6, 1], CREAM)
    for x, y, r in ((13, 17, 1.6), (50, 15, 2), (44, 10, 1.2)):
        c.ellipse(x, y, r, r * 1.2, SKY)
    c.sparks([(20, 11), (54, 22)], [(30, 8), (9, 24)])


def spirit_regeneration(c: Canvas, symbols) -> None:
    # the sheet's drop with its cross, streams of the sea winding up round it
    bond = symbols["water.water_bond"]
    empty = medallion(symbols)
    for side in (-1, 1):
        pts = [(32 + side * (6 + 18 * math.sin(t * 2.6) * (1 - 0.35 * t)), 56 - 44 * t) for t in np.linspace(0, 1, 50)]
        c.stroke(pts, [6, 6.5, 5, 2.5, 0.6], BLUE)
        c.stroke([(x - 1.2, y - 0.6) for x, y in pts], [2.4, 3, 2.2, 1.2, 0.4], SKY)
    yy, xx = np.mgrid[0:S, 0:S]
    drop = (bond != empty).any(axis=2) & (np.hypot((xx - 32) / 17, (yy - 34) / 24) < 1.0)
    ys, xs = np.nonzero(drop)
    # three quarters of its size, in the middle
    for y in range(S):
        for x in range(S):
            sx, sy = int(round(32 + (x - 32) / 0.74)), int(round(32 + (y - 30) / 0.74))
            if 0 <= sx < S and 0 <= sy < S and drop[sy, sx]: c.px[y, x] = bond[sy, sx]
    c.star(49, 14, 3, CREAM)
    c.star(14, 18, 2, SKY)
    c.sparks([], [(52, 24), (11, 28), (40, 9)])


KOIZILLA = {"koizilla.fists": fists, "koizilla.oceans_wrath": oceans_wrath, "koizilla.domain": domain, "koizilla.ice_spikes": ice_spikes,
            "koizilla.water_form": water_form, "koizilla.whirlpool": whirlpool, "koizilla.spirit_regeneration": spirit_regeneration}


def draw_koizilla(name: str, symbols: dict[str, np.ndarray]) -> np.ndarray:
    c = Canvas(medallion(symbols))
    glyph = KOIZILLA[name]
    glyph(c, symbols) if glyph.__code__.co_argcount == 2 else glyph(c)
    c.great()
    return c.px


def generate(tex: Path, register: Callable[[Path, str, str], None]) -> list[str]:
    symbols = cut()
    done = []
    for name in ORDER + list(KOIZILLA):
        rgb = symbols[name] if name in symbols else draw_koizilla(name, symbols)
        group, short = name.split(".", 1)
        path = tex / f"gui/sprites/ability/{group}/{short}.png"
        save(see_through(rgb), path)
        what = "the owner's design" if name in symbols else "drawn in the style of the owner's sheet"
        register(path, "Ability symbols", f"64x64 symbol of {name} ({what}; hotbar, skill tree, info panel, toast)")
        done.append(name)
    return done
