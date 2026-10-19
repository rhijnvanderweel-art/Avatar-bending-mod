#!/usr/bin/env python3
"""Generates every placeholder texture of the mod and records it in tools/manifest_textures.json.

Run from the repository root:  python3 tools/gen_textures.py
Every output is original placeholder pixel art (nothing copied from the show or other mods) and is listed
in ASSETS_TODO.md (rebuild it with tools/gen_assets_todo.py).
"""
from __future__ import annotations

import json
import math
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
from pixelart import Canvas, hexc, outline, save, shade  # noqa: E402
import ability_icons  # noqa: E402
import ui_textures  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/avatarbending"
TEX = ASSETS / "textures"

# One palette per element, shared by symbols, ability icons, HUD accents and particles.
PALETTES = {
    "air": {"dark": "#8a4b12", "main": "#e8892b", "light": "#f7c55a", "pale": "#fbf0d2"},
    "water": {"dark": "#123a7a", "main": "#2e6fd8", "light": "#7fc8f8", "pale": "#e6f6ff"},
    "fire": {"dark": "#6e0f16", "main": "#d7263d", "light": "#f46036", "pale": "#ffd166"},
    "earth": {"dark": "#2b4a1c", "main": "#3f7d32", "light": "#7fb069", "pale": "#d9c38a"},
    "avatar": {"dark": "#1f2a44", "main": "#4fb3ff", "light": "#9fe7ff", "pale": "#ffffff"},
}

MANIFEST: list[dict] = []


def register(path: Path, category: str, description: str) -> None:
    MANIFEST.append({"path": str(path.relative_to(ROOT)), "category": category, "description": description})


def P(element: str, key: str, a: int = 255):
    return hexc(PALETTES[element][key], a)


# ---------------------------------------------------------------- element symbols (32x32)

def symbol_air(n=32) -> Image.Image:
    c = Canvas(n, n)
    cx = cy = n / 2
    for k in range(3):
        pts = c.spiral_points(cx, cy, 1.2, n * 0.42, 0.85, phase=k * 2 * math.pi / 3)
        c.line(pts, P("air", "main"), width=2.6)
    c.ellipse(cx - 2.2, cy - 2.2, cx + 2.2, cy + 2.2, fill=P("air", "light"))
    img = shade(c.reduce())
    return outline(img, hexc("#3a1d06"))


def symbol_water(n=32) -> Image.Image:
    c = Canvas(n, n)
    cx, cy, r = n / 2, n / 2, n * 0.42
    c.ellipse(cx - r, cy - r, cx + r, cy + r, fill=P("water", "main"))
    # crescent moon in the upper half
    c.ellipse(cx - 6, 4.5, cx + 6, 16.5, fill=P("water", "pale"))
    c.ellipse(cx - 3.5, 2.5, cx + 8.5, 14.0, fill=P("water", "main"))
    # three waves
    for i, y in enumerate((18.5, 22.5, 26.0)):
        half = r - 3 - 1.5 * i
        xs = [cx - half + j * 0.5 for j in range(int(4 * half) + 1)]
        c.line([(x, y + 1.3 * math.sin((x - cx) / 2.3)) for x in xs], P("water", "light"), width=1.6)
    img = shade(c.reduce())
    return outline(img, hexc("#0a1f45"))


def symbol_fire(n=32) -> Image.Image:
    c = Canvas(n, n)
    cx = n / 2
    flame = [(cx + 1, 1.5), (cx + 4, 8), (cx + 5, 5), (cx + 9, 11), (cx + 11, 8.5), (cx + 11.5, 17), (cx + 9, 25),
             (cx + 4, 29.5), (cx - 4, 29.5), (cx - 9, 25), (cx - 11.5, 17), (cx - 10, 10), (cx - 7, 14), (cx - 5, 7),
             (cx - 2, 10)]
    c.poly(flame, fill=P("fire", "main"))
    inner = [(cx + 1, 11), (cx + 4, 17), (cx + 6, 15), (cx + 6.5, 22), (cx + 3, 27), (cx - 3, 27), (cx - 6.5, 22), (cx - 5, 16), (cx - 2, 18)]
    c.poly(inner, fill=P("fire", "light"))
    c.poly([(cx + 0.5, 18), (cx + 3, 23), (cx + 1.5, 27), (cx - 1.5, 27), (cx - 3, 23)], fill=P("fire", "pale"))
    img = shade(c.reduce())
    return outline(img, hexc("#2a0508"))


def symbol_earth(n=32) -> Image.Image:
    c = Canvas(n, n)
    cx, cy, r = n / 2, n / 2, n * 0.42
    c.ellipse(cx - r, cy - r, cx + r, cy + r, fill=P("earth", "main"))
    c.ellipse(cx - r + 2.5, cy - r + 2.5, cx + r - 2.5, cy + r - 2.5, fill=P("earth", "light"))
    # trapezoid "stone" in the middle
    c.poly([(cx - 5.5, cy - 6), (cx + 5.5, cy - 6), (cx + 8, cy + 6), (cx - 8, cy + 6)], fill=P("earth", "dark"))
    c.poly([(cx - 3.5, cy - 3.5), (cx + 3.5, cy - 3.5), (cx + 5, cy + 3.5), (cx - 5, cy + 3.5)], fill=P("earth", "pale"))
    img = shade(c.reduce())
    return outline(img, hexc("#16260e"))


def symbol_avatar(n=32) -> Image.Image:
    c = Canvas(n, n)
    cx, cy, r = n / 2, n / 2, n * 0.42
    quads = [("air", -90), ("fire", 0), ("earth", 90), ("water", 180)]
    for el, a0 in quads:
        pts = [(cx, cy)] + c.arc_points(cx, cy, r, a0, a0 + 90, 24)
        c.poly(pts, fill=P(el, "main"))
    c.ellipse(cx - r * 0.55, cy - r * 0.55, cx + r * 0.55, cy + r * 0.55, fill=hexc("#22304f"))
    c.poly([(cx, cy - 5.5), (cx + 4, cy), (cx, cy + 5.5), (cx - 4, cy)], fill=P("avatar", "light"))
    c.poly([(cx, cy - 3), (cx + 2, cy), (cx, cy + 3), (cx - 2, cy)], fill=P("avatar", "pale"))
    img = shade(c.reduce())
    return outline(img, hexc("#0c1220"))


SYMBOLS = {"air": symbol_air, "water": symbol_water, "fire": symbol_fire, "earth": symbol_earth, "avatar": symbol_avatar}


def gen_element_symbols() -> None:
    for el, fn in SYMBOLS.items():
        path = TEX / f"gui/sprites/element/{el}.png"
        save(fn(), path)
        register(path, "Element symbols", f"32x32 {el} element symbol (element selection, skill tree header)")
        small = TEX / f"gui/sprites/element/{el}_small.png"
        save(ability_icons.small_symbol(fn()), small)
        register(small, "Element symbols", f"16x16 {el} element symbol (HUD badge, avatar skill tree nodes)")


# ---------------------------------------------------------------- mod icon

def gen_mod_icon() -> None:
    base = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    bg = Canvas(64, 64)
    bg.ellipse(2, 2, 62, 62, fill=hexc("#1b2238"))
    bg.ellipse(4, 4, 60, 60, fill=hexc("#28345a"))
    base.alpha_composite(bg.reduce())
    for el, (x, y) in {"air": (4, 4), "fire": (28, 4), "water": (4, 28), "earth": (28, 28)}.items():
        base.alpha_composite(SYMBOLS[el](32).resize((28, 28), Image.Resampling.NEAREST), (x + 2, y + 2))
    icon = base.resize((128, 128), Image.Resampling.NEAREST)
    path = ASSETS / "icon.png"
    save(icon, path)
    register(path, "Mod icon", "128x128 mod icon (mod menu / launcher)")



# ---------------------------------------------------------------- achievement icons (16x16) and tab background

def _icon(draw, outline_color="#14121a"):
    c = Canvas(16, 16)
    draw(c)
    return outline(shade(c.reduce(), amount=0.15), hexc(outline_color))


def _flame(c, cx, base, top, w, main, light, pale):
    c.poly([(cx + 0.5, top), (cx + w * 0.55, top + 4), (cx + w * 0.75, top + 2.5), (cx + w, base - 3.5), (cx + w * 0.6, base),
            (cx - w * 0.6, base), (cx - w, base - 3.5), (cx - w * 0.7, top + 3), (cx - w * 0.3, top + 5)], fill=main)
    c.poly([(cx + 0.5, top + 4.5), (cx + w * 0.5, base - 3), (cx + w * 0.3, base - 0.5), (cx - w * 0.3, base - 0.5), (cx - w * 0.5, base - 3)], fill=light)
    c.poly([(cx + 0.3, top + 7.5), (cx + w * 0.25, base - 1.5), (cx - w * 0.25, base - 1.5)], fill=pale)


ACH = {}


def ach(name):
    def deco(fn):
        ACH[name] = fn
        return fn
    return deco


@ach("choose_your_path")
def _a1(c):
    for el, (x, y) in {"air": (8, 3.5), "fire": (12.5, 8), "earth": (8, 12.5), "water": (3.5, 8)}.items():
        c.ellipse(x - 2.6, y - 2.6, x + 2.6, y + 2.6, fill=P(el, "main"))
    c.ellipse(6.5, 6.5, 9.5, 9.5, fill=hexc("#f4f0e0"))


@ach("fighting_stance")
def _a2(c):
    c.rect(4, 5, 12, 12, hexc("#d9a46c"))
    for k in range(4):
        c.rect(4 + k * 2, 4, 6 + k * 2 - 0.4, 6.5, hexc("#e8b98a"))
    c.rect(3, 7, 5, 11, hexc("#c48a55"))
    c.rect(5, 12, 11, 15, P("avatar", "main"))


@ach("first_bend")
def _a3(c):
    for k in range(2):
        c.line(c.spiral_points(8, 8, 0.8, 6.2, 0.8, phase=k * math.pi), P("air", "light"), width=1.6)
    c.ellipse(6.6, 6.6, 9.4, 9.4, fill=hexc("#ffffff"))


@ach("running_on_empty")
def _a4(c):
    c.rect(2, 6, 14, 10, hexc("#2a2a33"))
    c.rect(3, 7, 5, 9, hexc("#d7263d"))
    c.line([(9, 3), (13, 13)], hexc("#e9e9e9"), 1.2)


@ach("armor_is_optional")
def _a5(c):
    c.poly([(3, 3), (6, 2), (10, 2), (13, 3), (13, 8), (11, 14), (5, 14), (3, 8)], fill=hexc("#b8c4cc"))
    c.poly([(8, 2), (9.5, 6), (7, 9), (9, 14), (7.5, 14), (5.8, 9), (8, 6)], fill=hexc("#14121a"))


@ach("duel")
def _a6(c):
    c.line([(3, 13), (13, 3)], hexc("#e8892b"), 1.6)
    c.line([(3, 3), (13, 13)], hexc("#2e6fd8"), 1.6)
    c.ellipse(6.5, 6.5, 9.5, 9.5, fill=hexc("#ffd166"))


@ach("outnumbered")
def _a7(c):
    for x, y in [(4, 4), (12, 4), (8, 8), (4, 12), (12, 12)]:
        c.ellipse(x - 2.2, y - 2.2, x + 2.2, y + 2.2, fill=hexc("#d7263d"))
        c.rect(x - 1, y - 0.5, x - 0.2, y + 0.3, hexc("#14121a"))
        c.rect(x + 0.2, y - 0.5, x + 1, y + 0.3, hexc("#14121a"))


@ach("apprentice")
def _a8(c):
    c.rect(3, 3, 13, 13, hexc("#e8d9b0"))
    c.rect(2, 2.5, 14, 4, hexc("#b08a4a"))
    c.rect(2, 12, 14, 13.5, hexc("#b08a4a"))
    for k in range(3):
        c.ellipse(4.5 + k * 3, 7, 6.5 + k * 3, 9, fill=P("avatar", "main"))


@ach("elemental_master")
def _a9(c):
    c.poly([(2, 12), (2, 5), (5, 8), (8, 3), (11, 8), (14, 5), (14, 12)], fill=hexc("#f2c14e"))
    c.rect(2, 12, 14, 14, hexc("#c8961e"))
    c.ellipse(7, 8, 9, 10, fill=hexc("#4fb3ff"))


@ach("wind_at_your_back")
def _a10(c):
    c.ellipse(2, 3, 14, 15, fill=hexc("#9fd4ff"))
    c.line(c.arc_points(8, 9, 4, 200, 340, 20), hexc("#ffffff"), 1.2)
    c.line(c.arc_points(8, 9, 2, 20, 160, 20), hexc("#5aa8e8"), 1.0)


@ach("chill_out")
def _a11(c):
    c.poly([(8, 1.5), (14, 5), (14, 11.5), (8, 15), (2, 11.5), (2, 5)], fill=hexc("#a9e4ff"))
    c.poly([(8, 1.5), (14, 5), (8, 8.5), (2, 5)], fill=hexc("#e6f9ff"))
    c.line([(8, 8.5), (8, 15)], hexc("#6fc3ec"), 0.8)


@ach("sparks_fly")
def _a12(c):
    _flame(c, 8, 15, 1.5, 5.5, P("fire", "main"), P("fire", "light"), P("fire", "pale"))


@ach("skyscraper")
def _a13(c):
    c.rect(5.5, 2, 10.5, 15, hexc("#8a8a8a"))
    c.rect(5.5, 2, 7, 15, hexc("#a8a8a8"))
    for y in (4, 7, 10, 13):
        c.rect(5.5, y, 10.5, y + 0.6, hexc("#6a6a6a"))
    c.rect(3, 14, 13, 15.5, hexc("#5d4a36"))


@ach("grand_tour")
def _a14(c):
    c.ellipse(2, 2, 14, 14, fill=hexc("#c9a46a"))
    c.ellipse(3.5, 3.5, 12.5, 12.5, fill=hexc("#f3e2b8"))
    c.poly([(8, 3.5), (9.4, 8), (8, 8.8), (6.6, 8)], fill=hexc("#d7263d"))
    c.poly([(8, 12.5), (9.4, 8), (8, 7.2), (6.6, 8)], fill=hexc("#3a3a44"))


@ach("ancient_knowledge")
def _a15(c):
    c.rect(4, 3, 12, 13, hexc("#d9c38a"))
    c.ellipse(2.5, 1.5, 5.5, 4.5, fill=hexc("#a07a3a"))
    c.ellipse(10.5, 11.5, 13.5, 14.5, fill=hexc("#a07a3a"))
    for y in (5.5, 7.5, 9.5):
        c.rect(5.5, y, 10.5, y + 0.7, hexc("#5a4630"))


@ach("high_noon")
def _a16(c):
    for k in range(8):
        a = k * math.pi / 4
        c.line([(8 + 4.5 * math.cos(a), 8 + 4.5 * math.sin(a)), (8 + 7 * math.cos(a), 8 + 7 * math.sin(a))], hexc("#ffb02e"), 1.3)
    c.ellipse(4, 4, 12, 12, fill=hexc("#ffd166"))
    c.ellipse(5.5, 5.5, 9, 9, fill=hexc("#fff1b8"))


@ach("moonlit")
def _a17(c):
    c.ellipse(2.5, 2.5, 13.5, 13.5, fill=hexc("#f2f4ff"))
    c.ellipse(5, 5, 7.5, 7.5, fill=hexc("#cfd5ec"))
    c.ellipse(8.5, 8.5, 11, 11, fill=hexc("#cfd5ec"))


@ach("beyond_the_veil")
def _a18(c):
    c.ellipse(1.5, 1.5, 14.5, 14.5, fill=hexc("#3b2a6e"))
    c.line(c.spiral_points(8, 8, 0.5, 6, 1.2), hexc("#b89cff"), 1.3)
    c.ellipse(7, 7, 9, 9, fill=hexc("#ffffff"))


@ach("a_fair_trade")
def _a19(c):
    c.ellipse(2, 2, 14, 14, fill=hexc("#3a2a44"))
    c.poly([(8, 2)] + c.arc_points(8, 8, 6, -90, 90, 24) + [(8, 14)] + c.arc_points(8, 11, 3, 90, 270, 16)[::-1]
           + c.arc_points(8, 5, 3, 90, -90, 16), fill=hexc("#f6f2ff"))
    c.ellipse(7, 4, 9, 6, fill=hexc("#3a2a44"))
    c.ellipse(7, 10, 9, 12, fill=hexc("#f6f2ff"))


@ach("four_in_one")
def _a20(c):
    for el, a0 in [("air", -90), ("fire", 0), ("earth", 90), ("water", 180)]:
        c.poly([(8, 8)] + c.arc_points(8, 8, 6.5, a0, a0 + 90, 12), fill=P(el, "main"))
    c.ellipse(5.5, 5.5, 10.5, 10.5, fill=hexc("#22304f"))
    c.ellipse(7, 7, 9, 9, fill=P("avatar", "light"))


@ach("glowing_eyes")
def _a21(c):
    c.rect(1, 4, 15, 12, hexc("#d9a46c"))
    c.rect(3, 6.5, 7, 9.5, hexc("#9fe7ff"))
    c.rect(9, 6.5, 13, 9.5, hexc("#9fe7ff"))
    c.rect(4, 7, 6, 9, hexc("#ffffff"))
    c.rect(10, 7, 12, 9, hexc("#ffffff"))


@ach("true_blue")
def _a22(c):
    _flame(c, 8, 15, 1.5, 5.5, hexc("#1f5fd6"), hexc("#4fb3ff"), hexc("#d6f3ff"))


@ach("lightning_obeys")
def _a23(c):
    c.poly([(9.5, 1), (4, 9), (7.5, 9), (5.5, 15), (12, 6.5), (8.5, 6.5), (11, 1)], fill=hexc("#cfe9ff"))
    c.poly([(9.5, 2.5), (6, 8.2), (8.6, 8.2), (7.6, 12), (10.5, 7.3), (8, 7.3)], fill=hexc("#ffffff"))


@ach("strings_attached")
def _a24(c):
    c.rect(2, 2, 14, 3.5, hexc("#8a5a2b"))
    c.rect(7.25, 0.5, 8.75, 5, hexc("#8a5a2b"))
    for x in (3.5, 8, 12.5):
        c.line([(x, 3.5), (x, 10)], hexc("#d7263d"), 0.6)
    c.ellipse(6, 8.5, 10, 12.5, fill=hexc("#e8b98a"))
    c.rect(6.5, 12, 9.5, 15, hexc("#3f7d32"))


def gen_achievement_icons() -> None:
    for name, fn in ACH.items():
        path = TEX / f"item/achievement/{name}.png"
        save(_icon(fn), path)
        register(path, "Achievement icons", f"16x16 icon of the '{name}' achievement (tab and toast)")
    # tiled tab background: dark slate with a faint four-element pattern
    bg = Image.new("RGBA", (16, 16), hexc("#1d2233"))
    px = bg.load()
    for (x, y), el in {(3, 3): "air", (11, 3): "fire", (3, 11): "water", (11, 11): "earth"}.items():
        px[x, y] = P(el, "dark")
        px[x + 1, y] = P(el, "dark")
    for x in range(16):
        px[x, 15] = hexc("#232a3e")
    path = TEX / "gui/advancements/backgrounds/bending.png"
    save(bg, path)
    register(path, "Achievement icons", "16x16 tiled background of the Bending advancement tab")



# ---------------------------------------------------------------- status effect icons (18x18)

def gen_effect_icons() -> None:
    c = Canvas(18, 18)
    c.poly([(9, 2), (12, 7), (14, 6), (14, 12), (11, 16), (7, 16), (4, 12), (4, 6), (6, 7)], fill=hexc("#5a2a1e"))
    c.poly([(9, 6), (11, 10), (10.5, 14), (7.5, 14), (7, 10)], fill=hexc("#9a4a2e"))
    c.line([(3, 15), (15, 3)], hexc("#d9d9d9"), 1.4)
    img = outline(shade(c.reduce()), hexc("#14121a"))
    path = TEX / "mob_effect/burn_out.png"
    save(img, path)
    register(path, "Status effects", "18x18 icon of the Burn-out effect")
    c = Canvas(18, 18)
    for x, y, r in [(6, 6, 3.2), (12, 9, 3.6), (7, 13, 2.6)]:
        c.poly([(x, y - r * 1.6), (x + r, y + r * 0.3), (x, y + r), (x - r, y + r * 0.3)], fill=hexc("#3f76e4"))
        c.ellipse(x - r, y - r * 0.4, x + r, y + r, fill=hexc("#3f76e4"))
        c.ellipse(x - r * 0.5, y - r * 0.1, x - r * 0.05, y + r * 0.4, fill=hexc("#bfe3ff"))
    img = outline(shade(c.reduce()), hexc("#0a1f45"))
    path = TEX / "mob_effect/wet.png"
    save(img, path)
    register(path, "Status effects", "18x18 icon of the Wet effect")


# ---------------------------------------------------------------- particles

def _soft(px, x, y, rgb, a):
    if 0 <= x < len(px) and 0 <= y < len(px[0]):
        r, g, b = rgb
        old = px[x][y]
        if old is None or old[3] < a:
            px[x][y] = (r, g, b, a)


def _grid_to_img(grid):
    n = len(grid)
    img = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    for x in range(n):
        for y in range(n):
            if grid[x][y] is not None:
                img.putpixel((x, y), grid[x][y])
    return img


def particle_air_puff(frame: int) -> Image.Image:
    """8x8 swirl puff; frames grow and thin out. White, tinted per use."""
    n = 8
    g = [[None] * n for _ in range(n)]
    r = 1.6 + frame * 0.75
    c = (n - 1) / 2
    for k in range(48):
        ang = k / 48 * math.tau * 1.4 + frame * 0.9
        rad = r * (0.35 + 0.65 * k / 48)
        x, y = round(c + rad * math.cos(ang)), round(c + rad * math.sin(ang))
        a = max(70, 255 - frame * 45 - (k * 2))
        _soft(g, x, y, (255, 255, 255), a)
    if frame < 2:
        _soft(g, round(c), round(c), (255, 255, 255), 230)
    return _grid_to_img(g)


def particle_wind_streak(frame: int) -> Image.Image:
    """8x8 thin horizontal streak with a fading tail."""
    n = 8
    g = [[None] * n for _ in range(n)]
    length = 7 - frame
    for i in range(length):
        a = int(250 * (i + 1) / length) - frame * 30
        _soft(g, 7 - length + i + (1 if frame else 0) - (1 if frame else 0), 3 + (1 if i < length // 3 else 0), (255, 255, 255), max(60, a))
    return _grid_to_img(g)


def particle_air_ring(frame: int) -> Image.Image:
    """16x16 ring outline that thins as it expands."""
    n = 16
    g = [[None] * n for _ in range(n)]
    r = 3.0 + frame * 1.5
    c = (n - 1) / 2
    for k in range(120):
        ang = k / 120 * math.tau
        x, y = round(c + r * math.cos(ang)), round(c + r * math.sin(ang))
        _soft(g, x, y, (255, 255, 255), 240 - frame * 50)
    return _grid_to_img(g)


PARTICLES = {"air_puff": (particle_air_puff, 4), "wind_streak": (particle_wind_streak, 3), "air_ring": (particle_air_ring, 4)}


def gen_particles() -> None:
    for name, (fn, frames) in PARTICLES.items():
        textures = []
        for f in range(frames):
            path = TEX / f"particle/{name}_{f}.png"
            save(fn(f), path)
            register(path, "Particles", f"{name} particle, frame {f} (white, tinted in code)")
            textures.append(f"avatarbending:{name}_{f}")
        defn = ASSETS / f"particles/{name}.json"
        defn.parent.mkdir(parents=True, exist_ok=True)
        defn.write_text(json.dumps({"textures": textures}, indent=2) + "\n")


def check_ability_icons(done: list[str]) -> None:
    """Every ability in the Java catalog must have a symbol."""
    import re
    src = (ROOT / "src/main/java/com/avatarbending/ability/Abilities.java").read_text()
    ids = re.findall(r'\(\s*(?:new AbilityDef\()?"([a-z_]+\.[a-z_]+)"', src)
    missing = sorted(set(ids) - set(done))
    assert not missing, f"abilities without a symbol: {missing}"


def main() -> None:
    gen_mod_icon()
    gen_element_symbols()
    gen_achievement_icons()
    gen_effect_icons()
    gen_particles()
    ui_textures.generate(TEX, register)
    icons = ability_icons.generate(TEX, register)
    check_ability_icons(icons)
    out = ROOT / "tools/manifest_textures.json"
    out.write_text(json.dumps(sorted(MANIFEST, key=lambda e: e["path"]), indent=1) + "\n")
    print(f"generated {len(MANIFEST)} textures")


if __name__ == "__main__":
    main()
