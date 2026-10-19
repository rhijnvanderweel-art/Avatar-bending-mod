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
        register(path, "Element symbols", f"32x32 {el} element symbol (element selection, skill tree header, HUD badge)")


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


def main() -> None:
    gen_mod_icon()
    gen_element_symbols()
    out = ROOT / "tools/manifest_textures.json"
    out.write_text(json.dumps(sorted(MANIFEST, key=lambda e: e["path"]), indent=1) + "\n")
    print(f"generated {len(MANIFEST)} textures")


if __name__ == "__main__":
    main()
