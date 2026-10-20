"""16x16 ability symbols: a square tile in the element's palette with a simple pictogram on it.

Called from tools/gen_textures.py. Output: textures/gui/sprites/ability/<group>/<name>.png, which is the sprite
id AbilityDef.iconPath() points at (avatarbending:ability/air/gust ...). Used by the fighting hotbar, the skill tree,
the info panel and the unlock toast.
"""
from __future__ import annotations

import math
from pathlib import Path
from typing import Callable

from PIL import Image

from pixelart import Canvas, hexc, outline, save

# Tile palettes: (outline, tile dark, tile light, glyph main, glyph light). Sub-elements get their own palette.
TILES = {
    "air": ("#3a1d06", "#7a3f0c", "#b8661a", "#fbf0d2", "#f7c55a"),
    "water": ("#0a1f45", "#123a7a", "#2a5fb8", "#e6f6ff", "#7fc8f8"),
    # the same water symbols under a full moon: deep night blue with moonlit glyphs
    "water_moon": ("#020617", "#06123a", "#0f2463", "#d6e2ff", "#7d97e0"),
    "fire": ("#2a0508", "#5e0d14", "#9c1a28", "#ffd166", "#f46036"),
    "earth": ("#16260e", "#2b4a1c", "#4b6e33", "#e3cf96", "#9fc27f"),
    "lightning": ("#0b0b26", "#1d1f52", "#343a86", "#ffffff", "#9fd8ff"),
    "blood": ("#1a0610", "#4a0c22", "#7a1634", "#f2d6dc", "#d4344f"),
    "avatar": ("#0c1220", "#1f2a44", "#34507a", "#ffffff", "#7fd8ff"),
}

GLYPHS: dict[str, Callable] = {}


def glyph(ability_id: str):
    def deco(fn):
        GLYPHS[ability_id] = fn
        return fn
    return deco


def tile(group: str) -> Image.Image:
    o, d, l, _, _ = (hexc(c) for c in TILES[group])
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            t = (x + y) / 30.0  # diagonal gradient, light at the top left
            px[x, y] = tuple(int(l[k] * (1 - t) + d[k] * t) for k in range(3)) + (255,)
    for k in range(16):
        for x, y in ((k, 0), (k, 15), (0, k), (15, k)):
            px[x, y] = o
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        px[x, y] = o
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        px[x, y] = (0, 0, 0, 0)
    # bevel
    hl = tuple(min(255, int(c * 1.35)) for c in l[:3]) + (255,)
    for k in range(2, 14):
        px[k, 1] = hl
        px[1, k] = hl
    return img


def icon(group: str, draw: Callable) -> Image.Image:
    o, _, _, main, light = TILES[group]
    c = Canvas(16, 16)
    draw(c, hexc(main), hexc(light))
    g = c.reduce()
    g = outline(g, hexc(o))
    # keep the glyph inside the tile border
    gp = g.load()
    for k in range(16):
        for x, y in ((k, 0), (k, 15), (0, k), (15, k)):
            gp[x, y] = (0, 0, 0, 0)
    base = tile(group)
    base.alpha_composite(g)
    return base


# ------------------------------------------------------------------------------------------------ air

@glyph("air.light_step")
def _(c, m, l):
    c.poly([(12.5, 2.5), (13, 6), (10.5, 10), (6.5, 12.5), (5.5, 11.5), (8.5, 6.5)], fill=m)
    c.line([(3.5, 13.5), (12, 3.5)], l, 0.9)


@glyph("air.gust")
def _(c, m, l):
    for y, x0, x1 in ((4.5, 3, 10), (8, 2.5, 12), (11.5, 4, 9.5)):
        c.line([(x0, y), (x1, y)], m, 1.3)
        c.line(c.arc_points(x1, y + 1.4, 1.4, -90, 100, 12), m, 1.1)
    c.line([(6, 8), (9, 8)], l, 1.0)


@glyph("air.vortex_beam")
def _(c, m, l):
    for x, r in ((4, 1.8), (7, 3), (10, 4.2), (13, 5.4)):
        c.ellipse(x - r * 0.38, 8 - r, x + r * 0.38, 8 + r, outline=m, width=1.0)
    c.line([(2.5, 8), (13.5, 8)], l, 0.9)


@glyph("air.air_scooter")
def _(c, m, l):
    c.ellipse(5, 4, 14, 13, fill=l)
    c.line(c.spiral_points(9.5, 8.5, 0.6, 3.6, 1.1), m, 1.1)
    for y in (6, 9, 12):
        c.line([(1.8, y), (4, y)], m, 0.9)


@glyph("air.gale_slash")
def _(c, m, l):
    outer = c.arc_points(8, 15, 10, -150, -30, 24)
    inner = c.arc_points(8, 17.5, 9, -35, -145, 24)
    c.poly(outer + inner, fill=m)
    c.line([(2.5, 11), (5, 10.5)], l, 0.8)
    c.line([(11, 10.5), (13.5, 11)], l, 0.8)


@glyph("air.staff_slash")
def _(c, m, l):
    # the staff across the tile and a blade of wind leaving its tip
    c.line([(2.5, 13.5), (9.5, 6.5)], l, 1.3)
    outer = c.arc_points(9, 14, 9, -120, -20, 20)
    inner = c.arc_points(9, 16, 8.2, -25, -115, 20)
    c.poly(outer + inner, fill=m)


@glyph("air.stomp_burst")
def _(c, m, l):
    c.poly([(6, 1.5), (10, 1.5), (10, 5.5), (12.5, 5.5), (8, 10), (3.5, 5.5), (6, 5.5)], fill=m)
    c.line([(1.8, 13.2), (14.2, 13.2)], l, 1.2)
    c.line(c.arc_points(8, 14, 6, 195, 235, 8), m, 1.2)
    c.line(c.arc_points(8, 14, 6, 305, 345, 8), m, 1.2)



@glyph("air.twister")
def _(c, m, l):
    for y, x0, x1 in ((3, 2.5, 13.5), (5.7, 3.8, 12.5), (8.4, 5.2, 11.5), (11, 6.2, 10.2), (13.3, 7.2, 9.2)):
        c.line([(x0, y), (x1, y)], m if y < 9 else l, 1.2)


@glyph("air.wind_sphere")
def _(c, m, l):
    c.ellipse(2.5, 2.5, 13.5, 13.5, outline=m, width=1.3)
    c.line(c.spiral_points(8, 8, 0.5, 3.2, 1.0, phase=1.0), l, 1.0)


@glyph("air.sky_tempest")
def _(c, m, l):
    c.poly([(8, 1.5), (12, 6), (9.5, 6), (9.5, 10), (6.5, 10), (6.5, 6), (4, 6)], fill=m)
    c.line(c.arc_points(3.5, 13, 3, -80, 10, 10), l, 1.1)
    c.line(c.arc_points(12.5, 13, 3, 170, 260, 10), l, 1.1)
    c.line([(6.5, 13.5), (9.5, 13.5)], l, 1.1)



@glyph("air.tailwind")
def _(c, m, l):
    c.poly([(9, 3), (14, 8), (9, 13), (9, 10), (5, 10), (5, 6), (9, 6)], fill=m)
    c.line([(1.8, 5), (3.8, 5)], l, 0.9)
    c.line([(1.8, 8), (3.8, 8)], l, 0.9)
    c.line([(1.8, 11), (3.8, 11)], l, 0.9)


# ------------------------------------------------------------------------------------------------ water

@glyph("water.water_bond")
def _(c, m, l):
    c.poly([(8, 2), (11.5, 8), (4.5, 8)], fill=l)
    c.ellipse(4.3, 5.5, 11.7, 13.5, fill=l)
    c.ellipse(5.8, 8, 8, 10.6, fill=m)


@glyph("water.water_spout")
def _(c, m, l):
    c.poly([(6, 4), (10, 4), (11, 9), (13, 13), (3, 13), (5, 9)], fill=l)
    c.line([(5.5, 7), (10.5, 9)], m, 0.9)
    c.line([(5, 10.5), (11, 12)], m, 0.9)
    c.ellipse(6.5, 1.5, 9.5, 4.5, fill=m)


@glyph("water.tide_shield")
def _(c, m, l):
    c.line(c.arc_points(15, 8, 9, 145, 215, 20), m, 2.4)
    c.line(c.arc_points(15, 8, 6, 140, 220, 20), l, 1.2)


@glyph("water.water_whip")
def _(c, m, l):
    pts = [(2.5 + t * 11, 8 + 4 * math.sin(t * 2 * math.pi * 1.1)) for t in [i / 30 for i in range(31)]]
    c.line(pts, m, 1.4)
    c.ellipse(12, 10, 14.5, 12.5, fill=l)


@glyph("water.deep_freeze")
def _(c, m, l):
    for a in (90, 30, 150):
        dx, dy = 6 * math.cos(math.radians(a)), 6 * math.sin(math.radians(a))
        c.line([(8 - dx, 8 - dy), (8 + dx, 8 + dy)], m, 1.1)
    for a in (90, 210, 330):
        x, y = 8 + 4 * math.cos(math.radians(a - 180)), 8 + 4 * math.sin(math.radians(a - 180))
        c.ellipse(x - 0.9, y - 0.9, x + 0.9, y + 0.9, fill=l)


@glyph("water.crashing_wave")
def _(c, m, l):
    c.poly([(2, 13.5), (3, 9), (6, 5), (10, 3), (13.5, 4.5), (11, 5.5), (9.5, 8), (12, 10), (14, 13.5)], fill=m)
    c.line(c.arc_points(11.5, 6.5, 2, 180, 330, 12), l, 0.9)


@glyph("water.icefall")
def _(c, m, l):
    for x in (4.5, 8, 11.5):
        top = 2.5 if x == 8 else 3.5
        c.poly([(x - 1.8, top), (x + 1.8, top), (x, top + 7)], fill=m)
    c.line([(2.5, 13), (13.5, 13)], l, 1.0)


@glyph("water.frost_barrage")
def _(c, m, l):
    c.line(c.arc_points(8, 8, 5, 0, 360, 36), l, 0.8)
    for a in (-90, 30, 150):
        x, y = 8 + 5 * math.cos(math.radians(a)), 8 + 5 * math.sin(math.radians(a))
        c.poly([(x, y - 3.2), (x + 2.2, y), (x, y + 3.2), (x - 2.2, y)], fill=m)



@glyph("blood.puppet_master")
def _(c, m, l):
    c.rect(2.5, 2, 13.5, 3.8, m)
    for x in (4, 8, 12):
        c.line([(x, 3.5), (x, 8.5)], l, 1.0)
    c.ellipse(6.3, 7.2, 9.7, 10.6, fill=m)
    c.rect(6.6, 10.3, 9.4, 14, m)



@glyph("blood.disarm")
def _(c, m, l):
    c.line([(3.5, 2.5), (10, 9)], m, 1.6)
    c.line([(8, 11), (12, 7)], m, 1.4)
    c.line([(10.5, 10.5), (13, 13)], l, 1.4)
    c.poly([(2.5, 9.5), (5.5, 9.5), (5.5, 11.5), (7, 11.5), (4, 14.5), (1, 11.5), (2.5, 11.5)], fill=l)



# ------------------------------------------------------------------------------------------------ fire

def flame(c, cx, base, top, w, outer, inner):
    c.poly([(cx + 0.5, top), (cx + w * 0.6, top + 3.5), (cx + w * 0.8, top + 2.2), (cx + w, base - 3), (cx + w * 0.55, base),
            (cx - w * 0.55, base), (cx - w, base - 3), (cx - w * 0.7, top + 2.5), (cx - w * 0.3, top + 4.5)], fill=outer)
    c.poly([(cx + 0.3, top + 4), (cx + w * 0.45, base - 2.5), (cx + w * 0.25, base - 0.6), (cx - w * 0.25, base - 0.6),
            (cx - w * 0.45, base - 2.5)], fill=inner)


@glyph("fire.ember_skin")
def _(c, m, l):
    c.ellipse(2.2, 2.2, 13.8, 13.8, outline=l, width=1.0)
    flame(c, 8, 12.5, 3.5, 4, m, l)


@glyph("fire.fireball")
def _(c, m, l):
    c.poly([(2, 6), (7, 5), (7, 11), (2, 10), (4.5, 8)], fill=l)
    c.ellipse(6, 3.5, 14, 11.5, fill=l)
    c.ellipse(7.5, 5, 12.5, 10, fill=m)


@glyph("fire.flame_stream")
def _(c, m, l):
    pts = [(2.5 + t * 11, 8 + 2.2 * math.sin(t * 2 * math.pi * 1.3)) for t in [i / 30 for i in range(31)]]
    c.line(pts, l, 3.2)
    c.line(pts, m, 1.2)
    c.ellipse(1.5, 6.5, 4.5, 9.5, fill=m)



@glyph("fire.crescent_kick")
def _(c, m, l):
    outer = c.arc_points(8, 14, 9.5, -160, -20, 24)
    inner = c.arc_points(8, 16.5, 8.5, -25, -155, 24)
    c.poly(outer + inner, fill=l)
    c.line(c.arc_points(8, 14.8, 8.8, -150, -30, 20), m, 0.8)


@glyph("fire.flame_guard")
def _(c, m, l):
    c.poly([(3, 3), (13, 3), (13, 8), (8, 14), (3, 8)], fill=l)
    flame(c, 8, 11, 4, 3, m, l)


@glyph("fire.rising_slash")
def _(c, m, l):
    c.poly([(6, 14), (5, 10), (7, 7), (6, 3.5), (8.5, 1.8), (10, 5), (9, 8), (11, 11), (10, 14)], fill=l)
    c.poly([(7.2, 13), (6.6, 10), (8.2, 7.5), (7.8, 4.5), (8.8, 6), (8.2, 8.5), (9.5, 11), (9, 13)], fill=m)


@glyph("fire.fire_slam")
def _(c, m, l):
    c.line([(2, 13.5), (14, 13.5)], m, 1.0)
    c.ellipse(5, 6, 11, 12, fill=l)
    for a in (200, 240, 300, 340):
        x0, y0 = 8 + 4.5 * math.cos(math.radians(a)), 9 + 4.5 * math.sin(math.radians(a))
        x1, y1 = 8 + 6.8 * math.cos(math.radians(a)), 9 + 6.8 * math.sin(math.radians(a))
        c.line([(x0, y0), (x1, y1)], m, 1.0)


@glyph("fire.fire_daggers")
def _(c, m, l):
    c.poly([(2.5, 13.5), (4.5, 14), (13, 3.5), (13.5, 2), (11.8, 2.8)], fill=l)
    c.poly([(13.5, 13.5), (11.5, 14), (3, 3.5), (2.5, 2), (4.2, 2.8)], fill=m)



@glyph("fire.inferno_blast")
def _(c, m, l):
    c.poly([(2, 7), (2, 9), (14, 14.5), (14, 1.5)], fill=l)
    c.poly([(2, 7.5), (2, 8.5), (13, 11.5), (13, 4.5)], fill=m)
    c.ellipse(1.5, 6.5, 4, 9.5, fill=l)


@glyph("lightning.lightning_strike")
def _(c, m, l):
    c.poly([(9.5, 1.5), (4, 9), (7.5, 9), (5.5, 14.5), (12, 6.5), (8.5, 6.5), (11, 1.5)], fill=m)
    c.poly([(9.2, 3.5), (6.2, 8.2), (8.4, 8.2), (7.6, 11.5), (10.3, 7.4), (8, 7.4)], fill=l)


@glyph("lightning.redirect")
def _(c, m, l):
    c.line([(2.5, 3), (5, 5.5), (4, 7), (7, 9.5)], m, 1.2)
    c.line(c.arc_points(7, 13, 3.5, 270, 360, 10), l, 1.1)
    c.poly([(10.5, 10.5), (14, 13), (10.5, 15)], fill=l)


# ------------------------------------------------------------------------------------------------ earth

@glyph("earth.grounded")
def _(c, m, l):
    c.poly([(8, 2.5), (13.5, 5.5), (8, 8.5), (2.5, 5.5)], fill=m)
    c.poly([(2.5, 5.5), (8, 8.5), (8, 14), (2.5, 11)], fill=l)
    c.poly([(13.5, 5.5), (8, 8.5), (8, 14), (13.5, 11)], fill=hexc("#8a7a4e"))



@glyph("earth.stone_wall")
def _(c, m, l):
    c.rect(2.5, 3, 13.5, 13.5, m)
    for y in (6.5, 10):
        c.line([(2.5, y), (13.5, y)], l, 0.7)
    for x, y0, y1 in ((8, 3, 6.5), (5, 6.5, 10), (11, 6.5, 10), (8, 10, 13.5)):
        c.line([(x, y0), (x, y1)], l, 0.7)


@glyph("earth.boulder_throw")
def _(c, m, l):
    c.poly([(7, 3), (12, 4), (13.5, 8.5), (11, 12.5), (6, 12.5), (4, 8)], fill=m)
    c.poly([(7.5, 4.5), (10.5, 5), (9, 7.5)], fill=l)
    for y in (6, 9, 12):
        c.line([(1.5, y), (3, y)], l, 0.8)


@glyph("earth.rising_pillar")
def _(c, m, l):
    c.rect(5, 6, 11, 14, m)
    c.rect(5, 6, 6.6, 14, l)
    c.poly([(8, 1.5), (11.5, 5), (4.5, 5)], fill=l)


@glyph("earth.stone_armor")
def _(c, m, l):
    c.poly([(3, 6), (5, 2.5), (11, 2.5), (13, 6), (13, 13.5), (3, 13.5)], fill=m)
    c.rect(4.5, 7, 11.5, 8.6, hexc("#101808"))
    c.line([(8, 9.5), (8, 13)], l, 0.8)


@glyph("earth.stone_fists")
def _(c, m, l):
    c.rect(3, 5, 12, 12.5, m)
    for x in (5.2, 7.4, 9.6):
        c.line([(x, 5), (x, 8)], l, 0.6)
    c.rect(11, 7, 13.5, 11, l)
    c.rect(3.5, 12, 9, 14.5, l)


@glyph("earth.dust_veil")
def _(c, m, l):
    for x, y, r in ((5, 9, 3.2), (9, 7, 3.6), (11.5, 10, 2.8), (7.5, 11, 2.8)):
        c.ellipse(x - r, y - r, x + r, y + r, fill=m)
    for x, y in ((4, 4), (12, 3.5), (13.5, 6.5)):
        c.ellipse(x - 0.8, y - 0.8, x + 0.8, y + 0.8, fill=l)


@glyph("earth.sky_crash")
def _(c, m, l):
    c.ellipse(3, 6.5, 10, 13.5, fill=m)
    for k in range(3):
        c.line([(9 + k * 1.6, 7 - k * 0.3), (12.5 + k * 1.2, 2.5)], l, 0.8)
    c.line([(2, 14.2), (12, 14.2)], l, 0.8)


@glyph("earth.earth_wave")
def _(c, m, l):
    c.poly([(1.5, 14), (3, 10), (6, 6.5), (9.5, 5.5), (12.5, 7.5), (14.5, 14)], fill=m)
    c.line(c.arc_points(9, 12, 5, 200, 320, 16), l, 0.9)


# ------------------------------------------------------------------------------------------------ avatar

@glyph("avatar.avatar_state")
def _(c, m, l):
    c.poly([(8, 1.8), (10.5, 5.5), (8, 4.5), (5.5, 5.5)], fill=l)
    c.rect(2.5, 7.5, 7, 10.5, l)
    c.rect(9, 7.5, 13.5, 10.5, l)
    c.rect(3.5, 8.2, 6, 9.8, m)
    c.rect(10, 8.2, 12.5, 9.8, m)


def group_of(ability_id: str) -> str:
    return ability_id.split(".", 1)[0]


def generate(tex: Path, register: Callable[[Path, str, str], None]) -> list[str]:
    done = []
    for ability_id, draw in GLYPHS.items():
        group, name = ability_id.split(".", 1)
        path = tex / f"gui/sprites/ability/{group}/{name}.png"
        save(icon(group, draw), path)
        register(path, "Ability symbols", f"16x16 symbol of {ability_id} (hotbar, skill tree, info panel, toast)")
        done.append(ability_id)
        if group == "water" and name in MOON_VARIANTS:
            mpath = tex / f"gui/sprites/ability/{group}/{name}_moon.png"
            save(icon("water_moon", draw), mpath)
            register(mpath, "Ability symbols", f"16x16 dark blue full-moon symbol of {ability_id}")
    return done


# water abilities with a full-moon version: their symbol turns dark blue while it is active
MOON_VARIANTS = {"water_spout", "tide_shield", "water_whip", "deep_freeze", "crashing_wave", "icefall", "frost_barrage"}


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
