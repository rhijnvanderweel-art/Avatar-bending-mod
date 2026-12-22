#!/usr/bin/env python3
"""Generates every placeholder texture of the mod and records it in tools/manifest_textures.json.

Run from the repository root:  python3 tools/gen_textures.py
Every output is original placeholder pixel art (nothing copied from the show or other mods), except the four element
symbols, which the project owner asked to be the official ones (made from reference/symbols/). Everything is listed in
ASSETS_TODO.md (rebuild it with tools/gen_assets_todo.py).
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
import element_select_art  # noqa: E402
import official_symbols  # noqa: E402
import ui_textures
import npc_skins  # noqa: E402
import item_textures  # noqa: E402
import spirit_textures  # noqa: E402
import quest_textures  # noqa: E402
import sky_textures  # noqa: E402
import sanctuary_textures  # noqa: E402
import oasis_textures  # noqa: E402
import spirit_wilds_textures  # noqa: E402
import entrance_textures  # noqa: E402
import wilds_dream_textures  # noqa: E402
import matter_textures  # noqa: E402
import koizilla_water_textures  # noqa: E402
import koh_textures  # noqa: E402
import vfx_textures  # noqa: E402
import trials_textures  # noqa: E402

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
# The official Air, Fire, Water and Earth symbols (owner-supplied, reference/symbols/), turned into pixel art by
# official_symbols.py; the avatar symbol puts the four together.

SYMBOLS = {el: (lambda n=32, el=el: official_symbols.symbol(el, n)) for el in ("air", "water", "fire", "earth")}
SYMBOLS["avatar"] = lambda n=32: official_symbols.avatar(n)


def gen_element_symbols() -> None:
    for el, fn in SYMBOLS.items():
        path = TEX / f"gui/sprites/element/{el}.png"
        big = fn()
        save(big, path)
        register(path, "Element symbols", f"32x32 {el} element symbol (element selection, skill tree header)")
        small = TEX / f"gui/sprites/element/{el}_small.png"
        save(official_symbols.small(big), small)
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


@ach("ungrateful_with_a_blessing")
def _a25(c):
    # a blue flame snuffed out: smoke curling from a dark wick, a crossed-out blue ember beside it
    _flame(c, 6, 15, 1.5, 4.5, hexc("#1f5fd6"), hexc("#4fb3ff"), hexc("#d6f3ff"))
    c.line(c.spiral_points(11.5, 5, 0.4, 3.2, 1.0), hexc("#8a8a96"), 1.0)
    c.line([(2, 14), (13.5, 2.5)], hexc("#e8e2d0"), 1.4)
    c.line([(2.6, 14.6), (14, 3)], hexc("#5a5a66"), 0.6)


@ach("full_potential")
def _a26(c):
    # glowing eyes inside a ring of the four elements
    for el, a0 in [("air", -90), ("fire", 0), ("earth", 90), ("water", 180)]:
        c.line(c.arc_points(8, 8, 6.6, a0 + 6, a0 + 84, 12), P(el, "main"), 1.6)
    c.rect(3.5, 6.2, 12.5, 9.8, hexc("#d9a46c"))
    c.rect(4.5, 7, 7, 9, hexc("#9fe7ff"))
    c.rect(9, 7, 11.5, 9, hexc("#9fe7ff"))
    c.rect(5.2, 7.5, 6.3, 8.5, hexc("#ffffff"))
    c.rect(9.7, 7.5, 10.8, 8.5, hexc("#ffffff"))


@ach("the_avatar_whole")
def _a27(c):
    # four element orbs around a bright figure with an arrow on the forehead
    for el, (x, y) in {"air": (8, 2.4), "fire": (13.6, 8), "earth": (8, 13.6), "water": (2.4, 8)}.items():
        c.ellipse(x - 2, y - 2, x + 2, y + 2, fill=P(el, "main"))
        c.ellipse(x - 0.9, y - 0.9, x + 0.9, y + 0.9, fill=P(el, "light"))
    c.ellipse(5.2, 5.2, 10.8, 10.8, fill=hexc("#22304f"))
    c.ellipse(6.4, 6.4, 9.6, 9.6, fill=hexc("#9fe7ff"))
    c.poly([(8, 5.6), (9.1, 7.4), (6.9, 7.4)], fill=hexc("#ffffff"))


# round 20 (decision 128)
@ach("into_the_wilds")
def _a28(c):
    # a crack in the bedrock and a figure falling through into pale spirit light
    c.rect(0, 0, 16, 5, hexc("#3a3a40"))
    c.poly([(6, 5), (8, 2), (10, 5)], fill=hexc("#151518"))
    c.ellipse(1, 9, 15, 16, fill=hexc("#7fd8e8"))
    c.ellipse(4, 11, 12, 15, fill=hexc("#c8f4ff"))
    c.rect(7.2, 5.5, 8.8, 10, hexc("#e0b088"))
    c.ellipse(6.6, 4.6, 9.4, 7, fill=hexc("#e0b088"))


@ach("the_way_below")
def _a28b(c):
    # a small temple roof over a round seal, light rising from the shaft beneath it
    c.poly([(2, 6), (8, 1.5), (14, 6)], fill=hexc("#6b2a24"))
    c.rect(3.5, 6, 12.5, 9, hexc("#d9c7a0"))
    c.ellipse(4, 9, 12, 15.5, fill=hexc("#1a1622"))
    c.ellipse(5.5, 10.5, 10.5, 14.5, fill=hexc("#5fc8ff"))
    c.ellipse(7, 11.6, 9, 13.4, fill=hexc("#effcff"))
    c.ellipse(7.2, 3.4, 8.8, 5, fill=hexc("#ffd768"))


@ach("lost_in_the_fog")
def _a29(c):
    # a grey figure head down in the fog
    for y, a in ((3, 0.6), (9, 0.8), (13, 0.7)):
        c.rect(0, y, 16, y + 2.4, hexc("#8a8a96"))
    c.ellipse(6, 3, 10, 7, fill=hexc("#5a5a66"))
    c.poly([(5.5, 7), (10.5, 7), (11, 15), (5, 15)], fill=hexc("#4a4a56"))
    c.rect(6.4, 5.4, 7.4, 6.2, hexc("#c0ff8a"))
    c.rect(8.6, 5.4, 9.6, 6.2, hexc("#c0ff8a"))


@ach("peace_of_mind")
def _a30(c):
    # a potion with a calm leaf on it
    c.rect(6.5, 1, 9.5, 4, hexc("#c8b080"))
    c.ellipse(3, 4, 13, 15, fill=hexc("#cfe8f0"))
    c.ellipse(4, 7, 12, 14.5, fill=hexc("#5fbf9a"))
    c.poly([(8, 7.5), (10.5, 10), (8, 13), (5.5, 10)], fill=hexc("#d8f5c8"))


@ach("spirit_hunter")
def _a31(c):
    # a lantern wisp with a spear through its light
    c.ellipse(4, 3, 12, 11, fill=hexc("#9fe0ff"))
    c.ellipse(6, 5, 10, 9, fill=hexc("#ffffff"))
    c.line([(5, 8), (3, 15)], hexc("#9fe0ff"), 1.0)
    c.line([(11, 8), (13, 15)], hexc("#9fe0ff"), 1.0)
    c.line([(1, 15), (15, 1)], hexc("#8a5a2b"), 1.3)
    c.poly([(15, 1), (12, 2), (14, 4)], fill=hexc("#d9d9d9"))


@ach("he_who_knows")
def _a32(c):
    # the owl's heart-shaped face with golden eyes
    c.ellipse(1, 1, 15, 15, fill=hexc("#3a2a1e"))
    c.poly([(8, 3), (13, 5), (12.5, 11), (8, 14), (3.5, 11), (3, 5)], fill=hexc("#e8dcc4"))
    for x in (5.5, 10.5):
        c.ellipse(x - 1.8, 6, x + 1.8, 9.6, fill=hexc("#e8a020"))
        c.ellipse(x - 0.7, 7.1, x + 0.7, 8.5, fill=hexc("#1a1008"))
    c.poly([(8, 9.5), (9, 11.5), (8, 12.5), (7, 11.5)], fill=hexc("#c89a3a"))


@ach("you_can_look")
def _a33(c):
    # a gold ingot and a diamond in a hand, a staring eye above
    c.ellipse(4, 1, 12, 5, fill=hexc("#e8dcc4"))
    c.ellipse(6.6, 1.8, 9.4, 4.2, fill=hexc("#e8a020"))
    c.rect(7.6, 2.6, 8.4, 3.4, hexc("#1a1008"))
    c.poly([(2, 10), (14, 10), (13, 15), (3, 15)], fill=hexc("#e0b088"))
    c.poly([(5, 7), (8, 5.5), (11, 7), (8, 10.5)], fill=hexc("#5ff0e8"))
    c.poly([(6.2, 7), (8, 6.2), (9.8, 7), (8, 9)], fill=hexc("#c8fffa"))


@ach("a_ride_home")
def _a34(c):
    # great dark wings over a small figure, rising
    c.poly([(8, 7), (1, 3), (2, 8), (5, 9)], fill=hexc("#3a2a1e"))
    c.poly([(8, 7), (15, 3), (14, 8), (11, 9)], fill=hexc("#3a2a1e"))
    c.ellipse(6, 4, 10, 9, fill=hexc("#5a4632"))
    c.ellipse(6.8, 9.5, 9.2, 11.5, fill=hexc("#e0b088"))
    c.rect(7.2, 11.5, 8.8, 15, hexc("#3f7d32"))


@ach("face_to_face")
def _a35(c):
    # Koh's white mask in the dark
    c.ellipse(1, 1, 15, 15, fill=hexc("#141018"))
    c.ellipse(4, 2.5, 12, 14, fill=hexc("#ece6dc"))
    for x in (6, 10):
        c.ellipse(x - 1.4, 6, x + 1.4, 8.4, fill=hexc("#141018"))
        c.rect(x - 0.4, 8.4, x + 0.4, 11, hexc("#141018"))
    c.rect(7, 11.6, 9, 12.4, hexc("#b01828"))


@ach("faceless")
def _a36(c):
    # a head with nothing on its face
    c.ellipse(3, 1.5, 13, 14.5, fill=hexc("#c8a080"))
    c.ellipse(4.5, 3, 11.5, 12, fill=hexc("#dcb898"))
    c.rect(2, 1, 14, 3.5, hexc("#3a2a1e"))


@ach("a_face_like_stone")
def _a37(c):
    # a calm face carved in stone
    c.ellipse(3, 1.5, 13, 14.5, fill=hexc("#8a8a90"))
    c.ellipse(4.5, 3, 11.5, 12.5, fill=hexc("#a8a8ae"))
    c.rect(5, 7, 7, 7.8, hexc("#5a5a60"))
    c.rect(9, 7, 11, 7.8, hexc("#5a5a60"))
    c.rect(6.5, 11, 9.5, 11.6, hexc("#5a5a60"))


@ach("the_face_stealer_falls")
def _a38(c):
    # Koh's mask split in two
    c.ellipse(1, 1, 15, 15, fill=hexc("#141018"))
    c.poly([(4, 3), (7.6, 2.5), (6.6, 8), (7.8, 14), (4, 12)], fill=hexc("#ece6dc"))
    c.poly([(8.6, 2.5), (12, 3), (12, 12), (8.4, 14), (9.4, 8)], fill=hexc("#ece6dc"))
    c.ellipse(4.8, 6, 6.6, 8, fill=hexc("#141018"))
    c.ellipse(9.6, 6, 11.4, 8, fill=hexc("#141018"))


@ach("push_and_pull")
def _a39(c):
    # the two fish circling: white and black
    c.ellipse(1, 1, 15, 15, fill=hexc("#1a2a4a"))
    c.poly([(8, 2), (13, 5), (12, 9), (8, 8), (5, 4)], fill=hexc("#f0f0f0"))
    c.poly([(8, 14), (3, 11), (4, 7), (8, 8), (11, 12)], fill=hexc("#101010"))
    c.rect(10, 4, 11, 5, hexc("#101010"))
    c.rect(5, 11, 6, 12, hexc("#f0f0f0"))


@ach("koizilla")
def _a40(c):
    # a towering figure of water with a blue light in its chest
    c.poly([(8, 1), (12, 4), (13, 10), (11, 15), (5, 15), (3, 10), (4, 4)], fill=hexc("#2f6fd6"))
    c.poly([(8, 2.5), (10.5, 5), (11, 10), (8, 13), (5, 10), (5.5, 5)], fill=hexc("#5fb3ff"))
    c.ellipse(6.4, 6.4, 9.6, 9.6, fill=hexc("#d6f3ff"))
    c.rect(5.5, 3.6, 6.8, 4.6, hexc("#ffffff"))
    c.rect(9.2, 3.6, 10.5, 4.6, hexc("#ffffff"))


@ach("clash_of_wills")
def _a41(c):
    # a fire beam and a blue beam meeting in a burst
    c.line([(0, 8), (8, 8)], hexc("#ff7a1a"), 2.4)
    c.line([(8, 8), (16, 8)], hexc("#3f8cf0"), 2.4)
    c.ellipse(5, 5, 11, 11, fill=hexc("#fff2c0"))
    for a in range(0, 360, 45):
        import math
        c.line([(8, 8), (8 + 7 * math.cos(math.radians(a)), 8 + 7 * math.sin(math.radians(a)))], hexc("#fff2c0"), 0.6)


@ach("the_stronger_will")
def _a42(c):
    # one beam pushing through the other
    c.line([(0, 8), (12, 8)], hexc("#ff7a1a"), 3.0)
    c.line([(12, 8), (16, 8)], hexc("#3f8cf0"), 1.0)
    c.ellipse(10, 4.5, 16, 11.5, fill=hexc("#fff2c0"))
    c.line([(1, 8), (11, 8)], hexc("#ffe0a0"), 1.0)


@ach("last_stand")
def _a43(c):
    # a cracked heart with a flame rising from it
    c.poly([(8, 15), (2, 8), (2.5, 4), (5.5, 3), (8, 5.5), (10.5, 3), (13.5, 4), (14, 8)], fill=hexc("#c8202a"))
    c.line([(8, 5.5), (7, 8.5), (9, 10), (7.8, 13)], hexc("#3a0a0e"), 0.8)
    _flame(c, 8, 7, 1, 2.6, hexc("#ff7a1a"), hexc("#ffc04a"), hexc("#fff2c0"))


@ach("flying_too_close")
def _a44(c):
    # a figure riding twin flames into a crater
    c.poly([(0, 15), (4, 11), (12, 11), (16, 15)], fill=hexc("#5a4632"))
    c.ellipse(4, 11.5, 12, 15, fill=hexc("#2a2018"))
    c.ellipse(9.5, 1.5, 12.5, 4.5, fill=hexc("#e0b088"))
    c.line([(11, 4.5), (8.5, 8)], hexc("#c8202a"), 1.4)
    _flame(c, 6, 11, 7, 1.8, hexc("#ff7a1a"), hexc("#ffc04a"), hexc("#fff2c0"))


@ach("the_sky_falls")
def _a45(c):
    # a burning comet falling
    c.line([(1, 1), (10, 10)], hexc("#ff7a1a"), 3.0)
    c.line([(2, 2), (10, 10)], hexc("#ffc04a"), 1.4)
    c.ellipse(8, 8, 15, 15, fill=hexc("#5a3020"))
    c.ellipse(9.5, 9.5, 13.5, 13.5, fill=hexc("#ff9a3a"))


@ach("a_moon_of_stone")
def _a46(c):
    # a sphere of rock under a crescent
    c.ellipse(2, 3, 14, 15, fill=hexc("#7a6a58"))
    c.ellipse(4, 5, 9, 9, fill=hexc("#8e7e6a"))
    c.ellipse(9, 10, 12, 13, fill=hexc("#5a4a3a"))
    c.ellipse(10, 0.5, 15.5, 6, fill=hexc("#f0f0d0"))
    c.ellipse(11.4, 0, 16, 4.6, fill=hexc("#1d2233"))


@ach("eye_of_the_storm")
def _a47(c):
    c.line(c.spiral_points(8, 8, 0.6, 7.2, 2.2), hexc("#dfe9f2"), 1.4)
    c.ellipse(6.6, 6.6, 9.4, 9.4, fill=hexc("#9fe7ff"))


@ach("the_oceans_wrath")
def _a48(c):
    # a great curling wave
    c.poly([(0, 15), (0, 9), (4, 4), (9, 2), (14, 4), (15, 8), (12, 6), (9, 7), (8, 11), (16, 15)], fill=hexc("#2f6fd6"))
    c.poly([(4, 5), (9, 3), (13.5, 5), (12, 5.5), (9, 4.6), (5, 6)], fill=hexc("#d6f3ff"))


@ach("walls_of_titans")
def _a49(c):
    # a towering wall of stone rising out of the ground
    c.rect(2, 2, 14, 15, hexc("#7a6a58"))
    for y in (4, 8, 12):
        c.line([(2, y), (14, y)], hexc("#5a4a3a"), 0.6)
    for x, y in ((6, 2), (10, 6), (5, 10), (11, 14)):
        c.line([(x, y), (x, y + 2)], hexc("#5a4a3a"), 0.6)
    c.rect(0, 14, 16, 16, hexc("#3a5a2a"))


@ach("the_state_mastered")
def _a50(c):
    # ten points of light round glowing eyes
    import math
    for k in range(10):
        a = math.radians(k * 36 - 90)
        x, y = 8 + 6.4 * math.cos(a), 8 + 6.4 * math.sin(a)
        c.ellipse(x - 1, y - 1, x + 1, y + 1, fill=hexc("#9fe7ff"))
    c.rect(4, 6.5, 12, 9.5, hexc("#d9a46c"))
    c.rect(5, 7.2, 7.4, 8.8, hexc("#ffffff"))
    c.rect(8.6, 7.2, 11, 8.8, hexc("#ffffff"))


@ach("every_achievement")
def _a51(c):
    # a golden arrow mark inside a full ring of the four elements, a star at the top
    for el, a0 in [("air", -90), ("fire", 0), ("earth", 90), ("water", 180)]:
        c.line(c.arc_points(8, 8, 6.8, a0, a0 + 90, 12), P(el, "main"), 2.0)
    c.poly([(8, 3.5), (10.5, 8), (9, 8), (9, 12.5), (7, 12.5), (7, 8), (5.5, 8)], fill=hexc("#ffd84a"))


# decision 135: the Avatar trials
@ach("the_trials_begin")
def _a52(c):
    # the Potion of Trials: a round bottle of white-gold light with the four elements' motes
    c.rect(6.5, 1, 9.5, 3.5, hexc("#c8a070"))
    c.rect(6.5, 3.5, 9.5, 5.5, hexc("#9fb4d8"))
    c.ellipse(2.5, 5, 13.5, 15.5, fill=hexc("#3a4a66"))
    c.ellipse(3.5, 6, 12.5, 14.5, fill=hexc("#ffe7a8"))
    c.ellipse(5.5, 8, 10.5, 12.5, fill=hexc("#ffffff"))
    for (x, y), el in zip(((5, 9), (10.5, 9.5), (8, 13), (4.5, 11.5)), ("air", "water", "earth", "fire")):
        c.rect(x - 0.6, y - 0.6, x + 0.6, y + 0.6, P(el, "main"))


@ach("on_the_wind")
def _a53(c):
    # a golden ring in the sky and a figure gliding through it on wings
    c.line(c.arc_points(9, 7, 5.5, 0, 360, 24), hexc("#ffd978"), 1.4)
    c.poly([(2, 12), (8, 9), (14, 12), (8, 10.5)], fill=hexc("#6a5a8a"))
    c.ellipse(7, 8.5, 9, 10.5, fill=hexc("#e0b088"))
    c.line([(1, 15), (5, 12.5)], hexc("#e8f4ff"), 0.8)


@ach("still_waters")
def _a54(c):
    # a single drop over perfectly still water, its one faint ring
    c.rect(0, 10, 16, 16, hexc("#2d6fae"))
    c.rect(0, 10, 16, 11, hexc("#bfeaff"))
    c.line(c.arc_points(8, 10.5, 4.5, 180, 360, 16), hexc("#e2f7ff"), 0.7)
    c.poly([(8, 2), (10.2, 6.5), (8, 8.5), (5.8, 6.5)], fill=hexc("#5fc8ff"))
    c.rect(7.2, 4.5, 8, 5.5, hexc("#ffffff"))


@ach("the_long_climb")
def _a55(c):
    # stones spiralling up round a pillar, a flag of green light at the top
    c.rect(7, 1.5, 9, 16, hexc("#4a3a2a"))
    for k, (x, y) in enumerate(((3, 14), (11, 12), (4, 9.5), (11.5, 7), (4.5, 4.5))):
        c.rect(x - 1.8, y - 0.9, x + 1.8, y + 0.9, hexc("#7f9174" if k % 2 else "#67795f"))
    c.poly([(9, 1), (13, 2.2), (9, 3.4)], fill=hexc("#6fe07f"))


@ach("through_the_fire")
def _a56(c):
    # a grid of squares aflame, one safe square glowing white
    for gx in range(3):
        for gy in range(3):
            x0, y0 = 1 + gx * 5, 1 + gy * 5
            safe = (gx, gy) == (1, 1)
            c.rect(x0, y0, x0 + 4, y0 + 4, hexc("#fff4d8" if safe else "#d8281a"))
            if not safe:
                c.rect(x0 + 1, y0 + 1, x0 + 3, y0 + 3, hexc("#ffa42e"))


@ach("the_avatar_reborn")
def _a57(c):
    # the shining orb at the centre of the four elements' gates
    for el, (x, y) in {"air": (8, 1.8), "fire": (14.2, 8), "earth": (8, 14.2), "water": (1.8, 8)}.items():
        c.rect(x - 1.6, y - 1.6, x + 1.6, y + 1.6, P(el, "main"))
    c.ellipse(3.5, 3.5, 12.5, 12.5, fill=hexc("#cfd8f0"))
    c.ellipse(4.8, 4.8, 11.2, 11.2, fill=hexc("#ffffff"))
    c.poly([(8, 5.6), (9.2, 7.6), (6.8, 7.6)], fill=hexc("#5fc8ff"))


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
    # decision 128: Peace of Mind (the Potion of Peaceful): a calm leaf over still water
    c = Canvas(18, 18)
    c.ellipse(2, 11, 16, 16, fill=hexc("#3f8a9a"))
    c.ellipse(4, 12, 14, 15, fill=hexc("#7fd0c8"))
    c.poly([(9, 2), (13.5, 6), (13, 10), (9, 12.5), (5, 10), (4.5, 6)], fill=hexc("#5fbf6a"))
    c.line([(9, 3.5), (9, 11.5)], hexc("#d8f5c8"), 1.0)
    img = outline(shade(c.reduce()), hexc("#123a2a"))
    path = TEX / "mob_effect/peace_of_mind.png"
    save(img, path)
    register(path, "Status effects", "18x18 icon of the Peace of Mind effect (decision 128)")
    # decision 130: Spirit Passage (the void cannot hurt you): a pale veil of light falling through a dark ring
    c = Canvas(18, 18)
    c.ellipse(1.5, 1.5, 16.5, 16.5, fill=hexc("#1a1f3a"))
    c.ellipse(3.5, 3.5, 14.5, 14.5, fill=hexc("#2d3a6e"))
    c.poly([(7, 2), (11, 2), (12.5, 16), (5.5, 16)], fill=hexc("#b9c9ff"))
    c.poly([(8.2, 2), (9.8, 2), (10.4, 16), (7.6, 16)], fill=hexc("#f2f6ff"))
    for x, y in [(4.5, 6), (13, 8.5), (5.5, 12.5), (12.5, 13.5)]:
        c.ellipse(x - 0.7, y - 0.7, x + 0.7, y + 0.7, fill=hexc("#dfe8ff"))
    img = outline(shade(c.reduce()), hexc("#0c0f22"))
    path = TEX / "mob_effect/spirit_passage.png"
    save(img, path)
    register(path, "Status effects", "18x18 icon of the Spirit Passage effect (decision 130)")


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


def _px_alpha(img, x, y, a, rgb=(255, 255, 255)):
    """Writes a pixel keeping the stronger alpha (sprites are drawn as overlapping strokes)."""
    w, h = img.size
    if 0 <= x < w and 0 <= y < h:
        old = img.getpixel((x, y))
        if old[3] < a:
            img.putpixel((x, y), (rgb[0], rgb[1], rgb[2], int(a)))


def _stroke(img, pts, a0, a1, rgb=(255, 255, 255), width=1):
    """Polyline whose alpha fades from a0 to a1 along its length; width 1 or 2 pixels."""
    n = len(pts)
    for i, (x, y) in enumerate(pts):
        a = a0 + (a1 - a0) * i / max(1, n - 1)
        _px_alpha(img, round(x), round(y), a, rgb)
        if width > 1:
            _px_alpha(img, round(x), round(y) + 1, a * 0.7, rgb)


TINT_HI = (255, 255, 255)
TINT_LO = (214, 232, 244)


def particle_air_puff(frame: int) -> Image.Image:
    """16x16 curling wisp of air: a bright leading curl with a fading tail; it opens up and frays over 6 frames."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    c = 7.5
    open_ = frame / 5
    for arm in range(3):
        base = arm * math.tau / 3 + frame * 0.55
        r0, r1 = 1.2 + open_ * 1.5, 4.2 + open_ * 3.0
        pts = []
        for k in range(28):
            t = k / 27
            ang = base + t * (2.4 - open_ * 0.6)
            r = r0 + (r1 - r0) * t
            pts.append((c + r * math.cos(ang), c + r * math.sin(ang)))
        fade = 1 - open_ * 0.75
        _stroke(img, pts, 250 * fade, 70 * fade, TINT_HI if arm != 2 else TINT_LO, 2 if frame < 3 else 1)
    if frame < 2:
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1)):
            _px_alpha(img, 7 + dx, 7 + dy, 220 - frame * 60)
    if frame >= 4:  # fraying: knock out a few pixels
        px = img.load()
        for y in range(16):
            for x in range(16):
                if (x * 7 + y * 13 + frame) % 5 == 0:
                    px[x, y] = (0, 0, 0, 0)
    return img


def particle_wind_streak(frame: int) -> Image.Image:
    """16x16 long gently curved streak with tapered ends; it thins and fades over 4 frames."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    length = 14 - frame * 2
    start = 1 + frame
    pts = [(start + i, 7.5 + 1.6 * math.sin((i / max(1, length)) * math.pi * 1.2 - 0.6)) for i in range(length)]
    n = len(pts)
    for i, (x, y) in enumerate(pts):
        taper = math.sin(math.pi * (i + 0.5) / n)
        a = (60 + 190 * taper) * (1 - frame * 0.2)
        _px_alpha(img, round(x), round(y), a, TINT_HI if i > n // 3 else TINT_LO)
        if taper > 0.7 and frame < 2:
            _px_alpha(img, round(x), round(y) + 1, a * 0.5, TINT_LO)
    return img


def particle_air_ring(frame: int) -> Image.Image:
    """16x16 shock ring with a soft inner edge; it widens and thins over 5 frames."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    c = 7.5
    r = 2.5 + frame * 1.2
    for k in range(160):
        ang = k / 160 * math.tau
        for dr, a in ((0, 235), (-1, 120), (0.6, 160)):
            _px_alpha(img, round(c + (r + dr) * math.cos(ang)), round(c + (r + dr) * math.sin(ang)), a * (1 - frame * 0.16))
    return img


def particle_flame(frame: int) -> Image.Image:
    """16x16 flame tongue (white/grey, tinted orange or blue in code): a bright core, a flickering pointed top; it
    shrinks, leans and splits into licks over 6 frames."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    top = 1.0 + frame * 1.5
    bottom = 14.5 - frame * 0.6
    for y in range(16):
        if y < top or y > bottom:
            continue
        t = (y - top) / max(1.0, bottom - top)          # 0 at the tip, 1 at the base
        half = 5.2 * (math.sin(math.pi * min(1.0, t * 0.95 + 0.05)) ** 0.75) * (1 - frame * 0.08)
        sway = math.sin(y * 0.7 + frame * 1.3) * (0.6 + frame * 0.25) * (1 - t)
        cx = 7.5 + sway
        for x in range(16):
            d = abs(x - cx) / max(0.6, half)
            if d > 1.0:
                continue
            if frame >= 3 and (x * 5 + y * 3 + frame) % 7 == 0 and d > 0.4:
                continue  # splitting into separate licks
            core = (1 - d) * (0.45 + 0.55 * t)
            v = int(170 + 85 * min(1.0, core * 1.6))
            a = int(255 * min(1.0, 0.35 + core * 1.4) * (1 - frame * 0.1))
            px[x, y] = (v, v, v, a)
    return img


def particle_ember(frame: int) -> Image.Image:
    """16x16 glowing ember: a bright dot with a soft glow that shrinks over 4 frames (tinted in code)."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    size = [3, 2, 2, 1][frame]
    glow = [5, 4, 3, 2][frame]
    c = 8
    for y in range(16):
        for x in range(16):
            d = max(abs(x + 0.5 - c), abs(y + 0.5 - c))
            if d <= size / 2 + 0.01:
                _px_alpha(img, x, y, 255 - frame * 30)
            elif math.hypot(x + 0.5 - c, y + 0.5 - c) <= glow:
                _px_alpha(img, x, y, 70 - frame * 12, (235, 235, 235))
    return img


def particle_smoke(frame: int) -> Image.Image:
    """16x16 soft grey smoke puff, lumpy edge, growing and thinning over 6 frames."""
    import random
    rnd = random.Random(900 + frame)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    r = 3.2 + frame * 0.75
    for y in range(16):
        for x in range(16):
            ang = math.atan2(y - 7.5, x - 7.5)
            edge = r * (1 + 0.18 * math.sin(ang * 3 + frame) + 0.1 * math.sin(ang * 5 - frame * 0.7))
            d = math.hypot(x - 7.5, y - 7.5)
            if d > edge:
                continue
            v = int(150 + 50 * (1 - d / edge) + rnd.randint(-12, 12))
            a = int((150 - frame * 18) * (0.55 + 0.45 * (1 - d / edge)))
            img.putpixel((x, y), (v, v, v, max(0, a)))
    return img


def particle_spark(frame: int) -> Image.Image:
    """16x16 lightning spark: a jagged bright filament with a fork, shorter each of 3 frames (tinted in code)."""
    import random
    rnd = random.Random(77 + frame)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    length = [7, 5, 3][frame]
    x, y = 8.0, 8.0
    ang = -0.6
    pts = [(x, y)]
    for _ in range(length):
        ang += rnd.uniform(-0.9, 0.9)
        x += math.cos(ang) * 1.3
        y += math.sin(ang) * 1.3
        pts.append((x, y))
    _stroke(img, pts, 255, 200 - frame * 40, (255, 255, 255), 1)
    if frame == 0:
        fork = [pts[3]]
        fx, fy = pts[3]
        for k in range(3):
            fx += math.cos(ang + 1.4) * 1.2
            fy += math.sin(ang + 1.4) * 1.2
            fork.append((fx, fy))
        _stroke(img, fork, 220, 120, (235, 240, 255), 1)
    return img



def particle_water_drop(frame: int) -> Image.Image:
    """8x8 water droplet (white, tinted in code): a round bead with a highlight, stretching as it falls (4 frames)."""
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    stretch = 1.0 + frame * 0.22
    for y in range(8):
        for x in range(8):
            dx, dy = (x - 3.5) / 2.6, (y - 4.2) / (2.6 * stretch)
            d = dx * dx + dy * dy
            if d <= 1.0:
                a = 255 if d < 0.7 else 170
                _px_alpha(img, x, y, a, (214, 236, 255) if d > 0.45 else (255, 255, 255))
    _px_alpha(img, 2, 3, 255, (255, 255, 255))
    return img


def particle_ice_shard(frame: int) -> Image.Image:
    """8x8 ice shard (white, tinted in code): an angular splinter, a different shape per frame."""
    img = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    shapes = [[(1, 6), (2, 5), (3, 4), (4, 3), (5, 2), (6, 1), (2, 6), (3, 5), (4, 4), (5, 3)],
              [(3, 1), (3, 2), (4, 2), (3, 3), (4, 3), (3, 4), (4, 4), (4, 5), (4, 6), (2, 3)],
              [(1, 3), (2, 3), (3, 3), (4, 3), (5, 3), (6, 4), (2, 4), (3, 4), (4, 4), (5, 2)]]
    for i, (x, y) in enumerate(shapes[frame % len(shapes)]):
        _px_alpha(img, x, y, 255 if i % 3 else 200, (255, 255, 255) if i % 2 else (210, 238, 255))
    return img

PARTICLES = {"air_puff": (particle_air_puff, 6), "wind_streak": (particle_wind_streak, 4), "air_ring": (particle_air_ring, 5),
             "flame": (particle_flame, 6), "ember": (particle_ember, 4), "smoke": (particle_smoke, 6),
             "spark": (particle_spark, 3), "water_drop": (particle_water_drop, 4), "ice_shard": (particle_ice_shard, 3)}
# decision 128: the fire and air particles (and the smoke the dust, spray and steam share) are smooth sprites now, drawn
# by vfx_textures.py; the frame counts stay the same
for _name, _fn in vfx_textures.PARTICLE_SPRITES.items():
    PARTICLES[_name] = (_fn, PARTICLES[_name][1])

PARTICLE_ALIASES = {"flame_blue": "flame", "ember_blue": "ember", "spark_blue": "spark", "dust": "smoke", "spray": "smoke",
                    "steam": "smoke", "blood_mote": "ember"}


def _caustic(x, y, cells):
    """Distance to the nearest Voronoi edge (F2 - F1) on a 64x64 torus: small near the edges between cells."""
    ds = []
    for cx, cy in cells:
        dx = min(abs(x - cx), 64 - abs(x - cx))
        dy = min(abs(y - cy), 64 - abs(y - cy))
        ds.append(math.hypot(dx, dy))
    ds.sort()
    return ds[1] - ds[0]


def gen_effect_textures() -> None:
    """64x64 seamless textures for the 3D effect models: wind (air), flame (orange and blue) and lightning."""
    import random
    rnd = random.Random(20261019)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    # faint cloudy body (seamless: whole-number frequencies), so balls and rings read as solid air, not loose lines
    p1, p2, p3 = (rnd.uniform(0, math.tau) for _ in range(3))
    for y in range(64):
        for x in range(64):
            u, v = x / 64 * math.tau, y / 64 * math.tau
            n = (math.sin(2 * u + v + p1) + math.sin(3 * v - u + p2) + 0.6 * math.sin(5 * u + 2 * v + p3)) / 2.6
            a = 34 + 30 * n
            if rnd.random() < 0.18:
                a += 10  # pixel grain
            img.putpixel((x, y), (*TINT_LO, max(0, int(a))))
    for _ in range(64):
        y0 = rnd.uniform(0, 64)
        x0 = rnd.uniform(0, 64)
        length = rnd.randint(10, 34)
        amp = rnd.uniform(0.4, 2.2)
        phase = rnd.uniform(0, math.tau)
        a = rnd.randint(110, 235)
        rgb = TINT_HI if rnd.random() < 0.65 else TINT_LO
        for i in range(length):
            x = (x0 + i) % 64
            y = (y0 + amp * math.sin(i / length * math.pi * 2 + phase)) % 64
            taper = math.sin(math.pi * (i + 0.5) / length)
            _px_alpha(img, int(x), int(y), a * (0.35 + 0.65 * taper), rgb)
    path = TEX / "entity/air/wind.png"
    save(img, path)
    register(path, "Effects", "64x64 seamless wind streak texture for the 3D air effects (ball, sphere, blades, twister, beam)")

    # fire: tongues of flame rising (seamless in both directions, scrolled upwards by the renderer)
    ramps = {
        "fire": [(0.0, (0, 0, 0, 0)), (0.28, (150, 30, 8, 110)), (0.45, (220, 70, 12, 200)), (0.62, (255, 140, 25, 235)),
                 (0.8, (255, 210, 80, 250)), (1.0, (255, 250, 210, 255))],
        "fire_blue": [(0.0, (0, 0, 0, 0)), (0.28, (20, 30, 140, 110)), (0.45, (35, 80, 220, 200)), (0.62, (60, 140, 255, 235)),
                      (0.8, (140, 210, 255, 250)), (1.0, (235, 250, 255, 255))],
    }
    q1, q2, q3, q4 = (rnd.uniform(0, math.tau) for _ in range(4))
    field = []
    for y in range(64):
        row = []
        for x in range(64):
            u, v = x / 64 * math.tau, y / 64 * math.tau
            # rising tongues: each repeats every 32 pixels upwards, brightest at its base and thinning to a tip;
            # neighbouring columns are offset and waver sideways, so the licks look like flames, not stripes
            wav = 0.9 * math.sin(2 * v + q1) + 0.5 * math.sin(3 * v + u + q2)
            column = 0.5 + 0.5 * math.sin(5 * u + wav)
            phase = (y / 32.0 + 0.25 * math.sin(2 * u + q3) + 0.15 * math.sin(5 * u + q4)) % 1.0
            up = 1 - phase                    # 0 at the bottom of a tongue, 1 at its tip (image y grows downwards)
            tongue = min(1.0, up * 5) * (1 - up) ** 1.3
            n = column ** 1.6 * (0.35 + 0.65 * tongue) + 0.18 * tongue
            row.append(n)
        field.append(row)
    for name, ramp in ramps.items():
        fimg = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        for y in range(64):
            for x in range(64):
                t = max(0.0, min(1.0, field[y][x]))
                for (t0, c0), (t1, c1) in zip(ramp, ramp[1:]):
                    if t0 <= t <= t1:
                        k = (t - t0) / (t1 - t0)
                        fimg.putpixel((x, y), tuple(int(c0[i] + (c1[i] - c0[i]) * k) for i in range(4)))
                        break
        fpath = TEX / f"entity/fire/{name}.png"
        save(fimg, fpath)
        register(fpath, "Effects", f"64x64 seamless {'blue ' if 'blue' in name else ''}flame texture for the 3D fire effects "
                 "(fireballs, slashes, streams, daggers, guard), scrolled upwards")
    # lightning: bright jagged filaments on black (drawn additively, tinted in code)
    limg = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for _ in range(14):
        x0, y0 = rnd.uniform(0, 64), rnd.uniform(0, 64)
        y = y0
        pts = []
        for i in range(48):
            y += rnd.uniform(-1.4, 1.4)
            pts.append(((x0 + i) % 64, y % 64))
        for (x1, y1) in pts:
            for dx, dy, a in ((0, 0, 255), (0, 1, 90), (0, -1, 90)):
                xx, yy = int(x1) % 64, int(y1 + dy) % 64
                old = limg.getpixel((xx, yy))
                if old[3] < a:
                    limg.putpixel((xx, yy), (255, 255, 255, a))
    lpath = TEX / "entity/fire/lightning.png"
    save(limg, lpath)
    register(lpath, "Effects", "64x64 seamless lightning filament texture (white, tinted in code) for bolts and charge arcs")

    # rock: grey-brown stone with darker cracks and lighter chips (boulders, gauntlets, rock chunks, the earth wave)
    rock = Image.new("RGBA", (64, 64), (0, 0, 0, 255))
    q5, q6 = rnd.uniform(0, math.tau), rnd.uniform(0, math.tau)
    for y in range(64):
        for x in range(64):
            u, v = x / 64 * math.tau, y / 64 * math.tau
            n = 0.5 + 0.22 * math.sin(3 * u + 2 * v + q5) + 0.16 * math.sin(5 * v - u + q6) + 0.1 * math.sin(9 * u + 7 * v)
            n += rnd.uniform(-0.06, 0.06)
            g = int(96 + 70 * n)
            rock.putpixel((x, y), (g + 6, g, g - 10, 255))
    for _ in range(18):  # cracks
        x, y = rnd.uniform(0, 64), rnd.uniform(0, 64)
        ang = rnd.uniform(0, math.tau)
        for _ in range(rnd.randint(6, 16)):
            ang += rnd.uniform(-0.7, 0.7)
            x, y = (x + math.cos(ang)) % 64, (y + math.sin(ang)) % 64
            r, g, b, a = rock.getpixel((int(x), int(y)))
            rock.putpixel((int(x), int(y)), (int(r * 0.55), int(g * 0.55), int(b * 0.55), 255))
    for _ in range(40):  # chips
        x, y = rnd.randrange(64), rnd.randrange(64)
        r, g, b, a = rock.getpixel((x, y))
        rock.putpixel((x, y), (min(255, r + 40), min(255, g + 38), min(255, b + 30), 255))
    rpath = TEX / "entity/earth/rock.png"
    save(rock, rpath)
    register(rpath, "Effects", "64x64 seamless rock texture for boulders, stone gauntlets, rock chunks and the earth wave")

    # dust: soft sandy cloud wisps, mostly see-through (dust cloud volume)
    dust = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    q7, q8 = rnd.uniform(0, math.tau), rnd.uniform(0, math.tau)
    for y in range(64):
        for x in range(64):
            u, v = x / 64 * math.tau, y / 64 * math.tau
            n = 0.5 + 0.3 * math.sin(2 * u + v + q7) + 0.2 * math.sin(3 * v - 2 * u + q8) + 0.12 * math.sin(6 * u + 5 * v)
            a = int(max(0.0, min(1.0, n)) * 170)
            dust.putpixel((x, y), (196, 172, 132, a))
    dpath = TEX / "entity/earth/dust.png"
    save(dust, dpath)
    register(dpath, "Effects", "64x64 seamless dust cloud texture (Dust Veil cloud, Sky Crash and wave dust)")

    # Stomp Burst's dust (decision 122): four billowing white puffs (2x2, 32 px each) for camera-facing sprites,
    # nearly opaque inside, soft at the rim, lit from the upper left with grey in the folds
    srnd = random.Random(122)
    puffs = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for cell in range(4):
        ox, oy = (cell % 2) * 32, (cell // 2) * 32
        lobes = [(16.0, 16.0, 9.5)]
        for _ in range(7):
            ang = srnd.uniform(0, math.tau)
            d = srnd.uniform(4.5, 7.5)
            lobes.append((16 + math.cos(ang) * d, 16 + math.sin(ang) * d, srnd.uniform(4.5, 6.8)))
        for y in range(32):
            for x in range(32):
                px, py = x + 0.5, y + 0.5
                # how far inside the nearest lobe (positive inside), and the shading of the lobe it is in
                inside, shade = -9.0, 0.0
                for cx, cy, r in lobes:
                    dd = r - math.hypot(px - cx, py - cy)
                    if dd > inside:
                        inside = dd
                        nx, ny = (px - cx) / r, (py - cy) / r
                        shade = max(0.0, min(1.0, 0.62 - 0.38 * nx - 0.45 * ny))
                if inside <= -1.5:
                    continue
                edge = max(0.0, min(1.0, (inside + 1.5) / 4.0))
                a = int(250 * edge ** 0.8)
                g = int(208 + 46 * shade)
                puffs.putpixel((ox + x, oy + y), (g, g, max(0, g - 4), a))
    spath = TEX / "entity/air/stomp_dust.png"
    save(puffs, spath)
    register(spath, "Effects", "64x64: four billowing white dust puffs, 32 px each (Stomp Burst's dust sprites, decision 122)")

    # stone armour in the vanilla 64x32 armour layout: plated rock all over, an eye slit in the helmet front
    arm = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    for y in range(32):
        for x in range(64):
            base = rock.getpixel((x, y))
            plate = (x // 4 + y // 4) % 2 == 0
            k = 1.0 if plate else 0.86
            edge = (x % 4 == 0 or y % 4 == 0)
            if edge:
                k *= 0.7
            arm.putpixel((x, y), (int(base[0] * k), int(base[1] * k), int(base[2] * k), 255))
    for x in range(9, 15):  # helmet front face is (8..16, 8..16); the eyes sit on row 12
        arm.putpixel((x, 12), (0, 0, 0, 0))
    apath = TEX / "entity/earth/stone_armor.png"
    save(arm, apath)
    register(apath, "Effects", "64x32 stone armour (Stone Armor), vanilla armour UV layout, transparent eye slit")

    # water: deep blue body with lighter ripple bands and bright glints, see-through (scrolled along by the renderer)
    water = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    w1, w2, w3 = (rnd.uniform(0, math.tau) for _ in range(3))
    cells = [(rnd.uniform(0, 64), rnd.uniform(0, 64)) for _ in range(11)]
    for y in range(64):
        for x in range(64):
            u, v = x / 64 * math.tau, y / 64 * math.tau
            ripple = math.sin(3 * v + 0.8 * math.sin(2 * u + w1)) * 0.5 + 0.5
            swirl = math.sin(2 * u - v + w2) * 0.5 + 0.5
            n = 0.55 * ripple + 0.3 * swirl + 0.15 * (math.sin(7 * u + 3 * v + w3) * 0.5 + 0.5)
            r = int(28 + 60 * n)
            g = int(92 + 80 * n)
            b = int(178 + 60 * n)
            a = int(150 + 70 * n)
            # caustics: the edges of a seamless Voronoi pattern, a soft organic net of light lines
            c = _caustic(x, y, cells)
            if c < 1.6:
                k = (1 - c / 1.6) ** 1.5
                r, g, b, a = int(r + (200 - r) * k), int(g + (232 - g) * k), int(b + (255 - b) * k), int(a + (230 - a) * k)
            water.putpixel((x, y), (min(255, r), min(255, g), min(255, b), min(255, a)))
    for _ in range(18):  # sparkles
        x, y = rnd.randrange(64), rnd.randrange(64)
        water.putpixel((x, y), (255, 255, 255, 245))
    wpath = TEX / "entity/water/water.png"
    save(water, wpath)
    register(wpath, "Effects", "64x64 seamless flowing water texture for the 3D water effects (spout, whip, shield, wave, blob)")

    # the tsunami's own water (decision 122): nearly white and opaque, so the model's vertex colours give the hue and
    # the depth; on top, flow lines running up the face, soft swells, a faint net of light and a few glints
    trnd = random.Random(1220)
    tw = [trnd.uniform(0, math.tau) for _ in range(6)]
    tcells = [(trnd.uniform(0, 128), trnd.uniform(0, 128)) for _ in range(16)]
    tsu = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    for y in range(128):
        for x in range(128):
            u, v = x / 128 * math.tau, y / 128 * math.tau
            flow = math.sin(9 * u + 1.2 * math.sin(2 * v + tw[0]) + tw[1]) * 0.5 + 0.5
            flow2 = math.sin(17 * u - 1.5 * math.sin(3 * v + tw[2]) + tw[3]) * 0.5 + 0.5
            swell = math.sin(2 * v + 0.6 * math.sin(3 * u + tw[4])) * 0.5 + 0.5
            n = 0.42 * flow + 0.2 * flow2 + 0.38 * swell
            lum = 0.80 + 0.2 * n
            dx = []
            for cx, cy in tcells:
                ddx = min(abs(x - cx), 128 - abs(x - cx))
                ddy = min(abs(y - cy), 128 - abs(y - cy)) * 1.6
                dx.append(math.hypot(ddx, ddy))
            dx.sort()
            edge = dx[1] - dx[0]
            if edge < 2.2:
                lum += 0.12 * (1 - edge / 2.2) ** 1.5
            g = min(255, int(255 * lum))
            tsu.putpixel((x, y), (g, g, min(255, g + 3), 252))
    for _ in range(24):  # glints
        x, y = trnd.randrange(128), trnd.randrange(128)
        tsu.putpixel((x, y), (255, 255, 255, 255))
    tpath = TEX / "entity/water/tsunami.png"
    save(tsu, tpath)
    register(tpath, "Effects", "128x128 seamless near-white water detail for Ocean's Wrath's tsunami (the model's colours tint it, decision 122)")

    # ice: pale cyan, mostly see-through, with white frost cracks and bright facets
    ice = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    i1, i2 = rnd.uniform(0, math.tau), rnd.uniform(0, math.tau)
    for y in range(64):
        for x in range(64):
            u, v = x / 64 * math.tau, y / 64 * math.tau
            n = 0.5 + 0.25 * math.sin(2 * u + 3 * v + i1) + 0.15 * math.sin(5 * u - 2 * v + i2)
            n += rnd.uniform(-0.04, 0.04)
            ice.putpixel((x, y), (int(170 + 50 * n), int(214 + 30 * n), 255, int(120 + 60 * n)))
    for _ in range(16):  # frost cracks
        x, y = rnd.uniform(0, 64), rnd.uniform(0, 64)
        ang = rnd.uniform(0, math.tau)
        for _ in range(rnd.randint(5, 14)):
            ang += rnd.uniform(-0.5, 0.5)
            x, y = (x + math.cos(ang)) % 64, (y + math.sin(ang)) % 64
            ice.putpixel((int(x), int(y)), (248, 252, 255, 230))
    for _ in range(24):
        x, y = rnd.randrange(64), rnd.randrange(64)
        ice.putpixel((x, y), (255, 255, 255, 250))
    ipath = TEX / "entity/water/ice.png"
    save(ice, ipath)
    register(ipath, "Effects", "64x64 seamless ice texture (ice spikes, Icefall, frozen creatures)")

    # blood: thin dark-red threads on transparency (the strings of Puppet Master), scrolled along the threads
    blood = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for _ in range(10):
        y0 = rnd.uniform(0, 64)
        amp = rnd.uniform(0.5, 2.0)
        ph = rnd.uniform(0, math.tau)
        for x in range(64):
            y = (y0 + amp * math.sin(x / 64 * math.tau * 2 + ph)) % 64
            _px_alpha(blood, x, int(y), 220, (150, 12, 24))
            _px_alpha(blood, x, int(y + 1) % 64, 110, (90, 6, 14))
    bpath = TEX / "entity/blood/blood.png"
    save(blood, bpath)
    register(bpath, "Effects", "64x64 seamless dark-red thread texture (bloodbending strings)")


def gen_avatar_textures() -> None:
    """Avatar State eyes (decisions 110, 112): a 64x64 player-skin-shaped texture that is empty except for the eyes,
    drawn with the emissive eyes render type over the bender's own skin (on the face and on the hat layer in front of
    it, so the glow also shows through a hat). Eyes sit where the default skins have them: face row 12, columns 9-10
    and 13-14.

    The eyes render type adds its colour to the screen and ignores alpha, so every texture here is premultiplied
    (colour times strength, black where nothing shows): a pixel that is meant to be faint must be dark, or it adds its
    full colour and reads as a hard-edged blue patch (the "blue glasses" of round 4)."""
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))

    def faint(rgb: tuple[int, int, int], k: float) -> tuple[int, int, int, int]:
        return (int(rgb[0] * k), int(rgb[1] * k), int(rgb[2] * k), int(255 * k))

    hot, edge, spill = (236, 250, 255), (186, 230, 255), (90, 175, 255)
    for x in (9, 10, 13, 14):
        # the eyes themselves: white-hot, a touch of blue at their outer ends
        rgb = hot if x in (10, 13) else edge
        img.putpixel((x, 12), rgb + (255,))
        img.putpixel((x + 32, 12), rgb + (255,))
    # a little light falling on the skin just above and below the eyes (face layer only, so it is not added twice);
    # the soft bloom in front of the face does the rest
    for x in (9, 10, 13, 14):
        for y in (11, 13):
            img.putpixel((x, y), faint(spill, 0.12))
    path = TEX / "entity/avatar/eyes.png"
    save(img, path)
    register(path, "Effects", "64x64 Avatar State eye glow on the player skin layout (emissive layer, premultiplied)")
    # the bloom drawn in front of each eye: a white gaussian falling to exactly black at the edge (tinted in code and
    # stretched into a wide ellipse), so the light has no rim anywhere
    glow = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    k = 4.5
    floor = math.exp(-k)
    for y in range(32):
        for x in range(32):
            d2 = ((x - 15.5) ** 2 + (y - 15.5) ** 2) / 16.0 ** 2
            v = max(0.0, (math.exp(-k * d2) - floor) / (1 - floor))
            c = int(round(255 * v))
            glow.putpixel((x, y), (c, c, c, c))
    gpath = TEX / "entity/avatar/eye_glow.png"
    save(glow, gpath)
    register(gpath, "Effects", "32x32 soft white bloom (premultiplied gaussian): the Avatar State's faint aura round the body")
    # decision 121: the eyes' neon. Three glows shaped like the eye itself (a 2 x 1 pixel bar), not ovals: each falls
    # off with the distance from the bar's edge, so the light hugs the pixels like a neon tube seen through bloom.
    # 8 texels per skin pixel; the margins (in skin pixels) are 0.5, 1.5 and 3.5.
    for name, margin, k in (("eye_neon_core", 0.5, 2.2), ("eye_neon_mid", 1.5, 3.0), ("eye_neon_wide", 3.5, 3.6)):
        w, h = int((2 + 2 * margin) * 8), int((1 + 2 * margin) * 8)
        img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        floor = math.exp(-k)
        for y in range(h):
            for x in range(w):
                px, py = (x + 0.5) / 8 - (1 + margin), (y + 0.5) / 8 - (0.5 + margin)
                dx, dy = max(0.0, abs(px) - 1.0), max(0.0, abs(py) - 0.5)
                d = math.hypot(dx, dy) / margin
                v = max(0.0, (math.exp(-k * d * d) - floor) / (1 - floor))
                c = int(round(255 * v))
                img.putpixel((x, y), (c, c, c, c))
        npath = TEX / f"entity/avatar/{name}.png"
        save(img, npath)
        register(npath, "Effects", f"{w}x{h} neon glow round one 2 x 1 pixel Avatar State eye ({margin} skin pixels out; premultiplied white)")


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
        # the blue variants of the fire particles share the white sprites; only the tint in code differs
        for alias, of in PARTICLE_ALIASES.items():
            if of == name:
                (ASSETS / f"particles/{alias}.json").write_text(json.dumps({"textures": textures}, indent=2) + "\n")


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
    gen_effect_textures()
    gen_avatar_textures()
    ui_textures.generate(TEX, register)
    npc_skins.generate(TEX, register)
    item_textures.generate(TEX, register)
    spirit_textures.generate(TEX, register)
    quest_textures.generate(TEX, register)
    sky_textures.generate(TEX, register)
    sanctuary_textures.generate(TEX, register)
    oasis_textures.generate(TEX, register)
    spirit_wilds_textures.generate(TEX, register)
    entrance_textures.generate(TEX, register)
    wilds_dream_textures.generate(TEX, register)
    matter_textures.generate(TEX, register)
    koizilla_water_textures.generate(TEX, register)
    koh_textures.generate(TEX, register)
    vfx_textures.generate(TEX, register)
    trials_textures.generate(TEX, register)
    element_select_art.generate(TEX, register)
    icons = ability_icons.generate(TEX, register)
    check_ability_icons(icons)
    out = ROOT / "tools/manifest_textures.json"
    out.write_text(json.dumps(sorted(MANIFEST, key=lambda e: e["path"]), indent=1) + "\n")
    print(f"generated {len(MANIFEST)} textures")


if __name__ == "__main__":
    main()
