"""
Phase 11 art (all original pixel art, placeholders): the spirit oasis and Spirit World blocks, the meditation mat,
Tui and La (a white and a black koi, one 32x32 texture each for the box model in SpiritFishRenderer), and the
sprites of the meditation mini-game and the spirit dialogue box.

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import json
import math
import random
from pathlib import Path

from PIL import Image

from pixelart import hexc, save

LINE = "#14121a"


def px(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), hexc(c) if isinstance(c, str) else c)


def noise_fill(img, colors, seed, x0=0, y0=0, x1=None, y1=None, weights=None):
    rnd = random.Random(seed)
    x1 = img.width if x1 is None else x1
    y1 = img.height if y1 is None else y1
    for y in range(y0, y1):
        for x in range(x0, x1):
            px(img, x, y, rnd.choices(colors, weights=weights)[0])


# =============================================================================================== blocks

def oasis_stone() -> Image.Image:
    """Moon-white stone with soft blue veins and a carved wave band."""
    img = Image.new("RGBA", (16, 16))
    noise_fill(img, ["#dfe8f0", "#d3dee9", "#e9f0f6", "#c7d4e2"], 101, weights=[5, 4, 2, 1])
    rnd = random.Random(7)
    for _ in range(3):  # veins
        x, y = rnd.randint(0, 15), rnd.randint(0, 15)
        for _ in range(6):
            px(img, x, y, "#a9bfd8")
            x = (x + rnd.choice((-1, 0, 1))) % 16
            y = (y + 1) % 16
    for x in range(16):  # carved wave
        y = 11 + int(round(math.sin(x / 16 * math.pi * 2) * 1.2))
        px(img, x, y, "#9fb3cc")
        px(img, x, y - 1, "#f4f8fb")
    return img


def oasis_grass_top() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    noise_fill(img, ["#4fae5a", "#5cbd63", "#469f52", "#6fcb6b"], 202, weights=[5, 4, 3, 1])
    rnd = random.Random(3)
    for _ in range(4):  # tiny white blossoms
        x, y = rnd.randint(1, 14), rnd.randint(1, 14)
        px(img, x, y, "#f4fbff")
        px(img, x + 1, y, "#cfe8ff")
    return img


def oasis_grass_side() -> Image.Image:
    img = oasis_stone()
    rnd = random.Random(5)
    for x in range(16):
        depth = 3 + rnd.choice((0, 0, 1, 1, 2))
        for y in range(depth):
            px(img, x, y, rnd.choice(["#4fae5a", "#5cbd63", "#469f52"]))
        px(img, x, depth, "#3b8a46")
    return img


def spirit_water(frame: int, frames: int) -> Image.Image:
    """Translucent glowing water; ripples drift diagonally across the frames (the strip loops)."""
    img = Image.new("RGBA", (16, 16))
    ph = frame / frames * math.pi * 2
    for y in range(16):
        for x in range(16):
            w = math.sin((x + y) / 16 * math.pi * 2 * 2 + ph) + 0.6 * math.sin((x - 2 * y) / 16 * math.pi * 2 + ph)
            if w > 1.25:
                c = (196, 236, 255, 205)
            elif w > 0.6:
                c = (110, 186, 245, 175)
            elif w > -0.4:
                c = (64, 140, 226, 160)
            else:
                c = (44, 110, 204, 160)
            img.putpixel((x, y), c)
    # moon glints
    gx = int((frame * 16 / frames) * 2) % 16
    for (x, y) in ((gx, 4), ((gx + 7) % 16, 11)):
        img.putpixel((x, y), (240, 252, 255, 230))
    return img


def spirit_grass_top() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    noise_fill(img, ["#8fe3c8", "#a4ecd4", "#7fd6bd", "#c4f5e4"], 303, weights=[5, 4, 3, 1])
    rnd = random.Random(9)
    for _ in range(5):  # glowing motes in the grass
        px(img, rnd.randint(0, 15), rnd.randint(0, 15), "#f2fffb")
    return img


def spirit_stone() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    noise_fill(img, ["#9a90b8", "#8b81aa", "#a99fc6", "#7b7199"], 404, weights=[5, 4, 2, 1])
    rnd = random.Random(11)
    for _ in range(2):  # pale crystal veins
        x, y = rnd.randint(0, 15), rnd.randint(0, 15)
        for _ in range(7):
            px(img, x, y, "#d9d2f2")
            x = (x + 1) % 16
            y = (y + rnd.choice((-1, 0, 1))) % 16
    return img


def spirit_grass_side() -> Image.Image:
    img = spirit_stone()
    rnd = random.Random(13)
    for x in range(16):
        depth = 3 + rnd.choice((0, 1, 1, 2))
        for y in range(depth):
            px(img, x, y, rnd.choice(["#8fe3c8", "#a4ecd4", "#7fd6bd"]))
        px(img, x, depth, "#5fb8a0")
    return img


# ---- decision 121: the Spirit World's own trees, plants, lights and carved stone (no overworld blocks any more)

def spirit_log_side() -> Image.Image:
    """Pale silver-lilac bark in long vertical ridges, with faint glowing cyan veins running up it."""
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(121)
    for x in range(16):
        base = ["#c8c2dc", "#b9b2d0", "#d6d1e8", "#a9a1c4"][(x * 7 + 3) % 4 if x % 3 else 3]
        for y in range(16):
            c = base if rnd.random() > 0.18 else rnd.choice(["#a49cbf", "#dcd8ec"])
            px(img, x, y, c)
    for vx in (4, 11):  # the glowing veins wander up the trunk
        x = vx
        for y in range(16):
            px(img, x, y, "#8ff0ff" if y % 5 else "#e4fdff")
            if rnd.random() < 0.3:
                x = max(1, min(14, x + rnd.choice((-1, 1))))
    return img


def spirit_log_top() -> Image.Image:
    """Rings in pale violet round a softly glowing heart."""
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d > 7.2:
                c = "#a9a1c4"
            elif d < 1.6:
                c = "#e4fdff"
            elif d < 2.6:
                c = "#8ff0ff"
            else:
                c = "#d6d1e8" if int(d) % 2 else "#bdb6d4"
            px(img, x, y, c)
    return img


def spirit_leaves() -> Image.Image:
    """Translucent-looking teal and white leaves (cut out: holes show the sky) sprinkled with glowing specks."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    rnd = random.Random(1210)
    for y in range(16):
        for x in range(16):
            if rnd.random() < 0.2:
                continue  # a hole
            px(img, x, y, rnd.choices(["#8fe8d8", "#b6f4e8", "#6fd2c4", "#d9fff6"], weights=[5, 4, 3, 1])[0])
    for _ in range(6):
        px(img, rnd.randint(0, 15), rnd.randint(0, 15), "#ffffff")
    return img


def spirit_bloom() -> Image.Image:
    """A glowing bell flower on a thin curved stem, petals white at the rim and cyan inside (a cross plant)."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, x in ((15, 8), (14, 8), (13, 8), (12, 7), (11, 7), (10, 7), (9, 7), (8, 8)):
        px(img, x, y, "#4fa88f")
    for (x, y) in ((6, 12), (5, 11), (9, 13), (10, 12)):  # two small leaves
        px(img, x, y, "#6fd2a8")
    # the bell, hanging open downwards
    for (x, y, c) in ((7, 3, "#f2fffd"), (8, 3, "#f2fffd"), (6, 4, "#f2fffd"), (7, 4, "#c4f8ff"), (8, 4, "#c4f8ff"), (9, 4, "#f2fffd"),
                      (5, 5, "#f2fffd"), (6, 5, "#8ff0ff"), (7, 5, "#5fe6ff"), (8, 5, "#5fe6ff"), (9, 5, "#8ff0ff"), (10, 5, "#f2fffd"),
                      (5, 6, "#dcfbff"), (6, 6, "#8ff0ff"), (7, 6, "#ffffff"), (8, 6, "#ffffff"), (9, 6, "#8ff0ff"), (10, 6, "#dcfbff"),
                      (4, 7, "#f2fffd"), (6, 7, "#c4f8ff"), (9, 7, "#c4f8ff"), (11, 7, "#f2fffd")):
        px(img, x, y, c)
    return img


def spirit_vine() -> Image.Image:
    """Hanging tendrils with small glowing bulbs (a cross plant, hangs under islands and branches)."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    rnd = random.Random(1212)
    for x0 in (3, 8, 12):
        x = x0
        for y in range(16):
            if y > 12 + (x0 % 3):
                break
            px(img, x, y, "#5fbfa8" if y % 4 else "#7fd6bd")
            if rnd.random() < 0.25:
                x = max(1, min(14, x + rnd.choice((-1, 1))))
        px(img, x, min(15, 13 + (x0 % 3)), "#dcfbff")
        px(img, x, min(15, 14 + (x0 % 3)), "#8ff0ff")
    return img


def spirit_lantern() -> Image.Image:
    """A block of pale crystal lit from within: facets in cyan and white round a bright heart."""
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            facet = (x + y) % 6 < 3
            if d > 6.5:
                c = "#9fd8f0" if facet else "#86c4e4"
            elif d > 4:
                c = "#c4f0ff" if facet else "#aee4fa"
            elif d > 2:
                c = "#e8fbff"
            else:
                c = "#ffffff"
            px(img, x, y, c)
    for (x, y) in ((2, 2), (13, 3), (3, 12), (12, 13)):
        px(img, x, y, "#ffffff")
    return img


def spirit_bricks() -> Image.Image:
    """Carved bricks of spirit stone, each with a small spiral cut into it."""
    img = spirit_stone()
    for y in (0, 8):
        for x in range(16):
            px(img, x, y, "#6a6088")
    for y in range(16):
        x = 0 if y < 8 else 8
        px(img, x, y, "#6a6088")
    for (ox, oy) in ((3, 2), (11, 10)):
        for (dx, dy) in ((0, 0), (1, 0), (2, 0), (2, 1), (2, 2), (1, 2), (0, 2), (0, 1)):
            px(img, ox + dx, oy + dy, "#d9d2f2" if (dx, dy) != (1, 1) else "#8ff0ff")
    return img


def meditation_mat() -> Image.Image:
    """A woven red mat with a gold border and a gold sun in the middle."""
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = "#a3262a" if (x + y) % 2 else "#93202a"
            if x in (0, 15) or y in (0, 15):
                c = "#6e161c"
            elif x in (1, 14) or y in (1, 14):
                c = "#d8a640"
            img.putpixel((x, y), hexc(c))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d < 2.2:
                px(img, x, y, "#f2c45a")
            elif 3.2 < d < 4.1 and (round(math.degrees(math.atan2(y - 7.5, x - 7.5))) // 45) % 2 == 0:
                px(img, x, y, "#d8a640")
    return img


# =============================================================================================== Tui and La

# UV origins of the boxes in SpiritFishRenderer.createModel (texOffs), with their sizes (w, h, d)
FISH_BOXES = {
    "body": ((0, 0), (4, 3, 8)),
    "head": ((0, 11), (3, 3, 3)),
    "tail": ((0, 17), (2, 2, 4)),
    "tail_fin": ((12, 11), (0, 5, 4)),
    "dorsal": ((20, 11), (0, 2, 4)),
    "fins": ((20, 17), (3, 0, 2)),
}


def faces(origin, size):
    """Rectangles (x0, y0, w, h) of a box's faces in the vanilla cube UV layout."""
    (u, v), (w, h, d) = origin, size
    return {
        "up": (u + d, v, w, d), "down": (u + d + w, v, w, d),
        "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
    }


def fish(white: bool) -> Image.Image:
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    if white:
        base, belly, back, fin, fin_dark, spot = "#f4f2ec", "#ffffff", "#e6e2d8", "#f0e2c2", "#d9c08e", "#1c1a22"
    else:
        base, belly, back, fin, fin_dark, spot = "#2a2730", "#3a3642", "#1e1c24", "#3c3a4c", "#2a2838", "#f4f2ec"
    rnd = random.Random(21 if white else 22)

    def rect(r, c, scales=False):
        x0, y0, w, h = r
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                col = c
                if scales and (x + 2 * y) % 5 == 0:
                    col = back
                px(img, x, y, col)

    for name, (origin, size) in FISH_BOXES.items():
        f = faces(origin, size)
        if name in ("tail_fin", "dorsal", "fins"):
            for key in f:
                x0, y0, w, h = f[key]
                for y in range(y0, y0 + h):
                    for x in range(x0, x0 + w):
                        px(img, x, y, fin if (x + y) % 3 else fin_dark)  # fin rays
            continue
        rect(f["up"], back, scales=True)
        rect(f["down"], belly)
        for side in ("right", "left", "front", "back"):
            rect(f[side], base, scales=True)
        if name in ("body", "head"):
            # lighter belly line on the lower row of the sides
            for side in ("right", "left"):
                x0, y0, w, h = f[side]
                for x in range(x0, x0 + w):
                    px(img, x, y0 + h - 1, belly)
    # the spot on the back: the other fish's colour (white with a dark spot, dark with a white spot)
    x0, y0, w, h = faces(*FISH_BOXES["body"])["up"]
    for y in range(y0 + 2, y0 + 5):
        for x in range(x0, x0 + w):
            if math.hypot(x - (x0 + 1.5), y - (y0 + 3.5)) < 1.7:
                px(img, x, y, spot)
    # eyes on both sides of the head, a mouth on the front
    for side in ("right", "left"):
        x0, y0, w, h = faces(*FISH_BOXES["head"])[side]
        ex = x0 + (w - 1 if side == "right" else 0)
        px(img, ex, y0 + 1, "#101014" if white else "#d9f0ff")
    x0, y0, w, h = faces(*FISH_BOXES["head"])["front"]
    px(img, x0 + 1, y0 + 2, "#c85a5a" if white else "#8a5a7a")
    # a few warm scales so the koi is not flat
    for _ in range(4):
        x0, y0, w, h = faces(*FISH_BOXES["body"])[rnd.choice(("right", "left"))]
        px(img, x0 + rnd.randrange(w), y0 + rnd.randrange(h - 1), "#f6d9a0" if white else "#4a4558")
    return img


# =============================================================================================== UI sprites

def nine_slice(path: Path, w: int, h: int, border: int) -> None:
    meta = {"gui": {"scaling": {"type": "nine_slice", "width": w, "height": h, "border": border}}}
    path.with_suffix(".png.mcmeta").write_text(json.dumps(meta, indent=2) + "\n")


def dialogue_box() -> Image.Image:
    """32x32 nine-slice (border 6): deep night blue with a silver frame and moon studs in the corners."""
    img = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            c = (18, 22, 46, 236)
            if (x * 7 + y * 3) % 11 == 0 and 6 <= x < 26 and 6 <= y < 26:
                c = (28, 34, 66, 236)
            img.putpixel((x, y), c)
    for k in range(32):
        for (x, y) in ((k, 0), (k, 31), (0, k), (31, k)):
            px(img, x, y, "#0a0b18")
        for (x, y) in ((k, 1), (k, 30), (1, k), (30, k)):
            px(img, x, y, "#c9d3e6")
        for (x, y) in ((k, 2), (k, 29), (2, k), (29, k)):
            px(img, x, y, "#7f8aa6")
    for (cx, cy) in ((3, 3), (28, 3), (3, 28), (28, 28)):
        for (dx, dy) in ((0, 0), (1, 0), (0, 1), (1, 1)):
            px(img, cx + dx - (1 if cx > 16 else 0), cy + dy - (1 if cy > 16 else 0), "#eef4ff")
    return img


def portrait(white: bool) -> Image.Image:
    """32x32: the koi seen from above inside a round pond frame."""
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    water = [(30, 70, 140, 255), (38, 86, 160, 255)]
    for y in range(32):
        for x in range(32):
            d = math.hypot(x - 15.5, y - 15.5)
            if d < 14.5:
                img.putpixel((x, y), water[(x + y) // 3 % 2])
            elif d < 15.8:
                img.putpixel((x, y), hexc("#c9d3e6"))
    base = hexc("#f4f2ec") if white else hexc("#26232b")
    spot = hexc("#1c1a22") if white else hexc("#f4f2ec")
    # body: a curved teardrop along an arc
    for t in range(40):
        a = math.pi * (0.15 + t / 40 * 1.1)
        cx, cy = 15.5 + math.cos(a) * 7, 15.5 + math.sin(a) * 7
        r = 3.4 * math.sin(min(1.0, (t + 4) / 34) * math.pi) + 0.6
        for y in range(32):
            for x in range(32):
                if math.hypot(x - cx, y - cy) < r:
                    img.putpixel((x, y), base)
    # tail fin at the end of the arc, eye at the head
    a = math.pi * 1.25
    for k in range(5):
        for s in (-1, 1):
            x = int(15.5 + math.cos(a) * (7 + s * k * 0.6) + math.cos(a + math.pi / 2) * k)
            y = int(15.5 + math.sin(a) * (7 + s * k * 0.6) + math.sin(a + math.pi / 2) * k)
            px(img, x, y, base)
    a = math.pi * 0.2
    hx, hy = 15.5 + math.cos(a) * 7, 15.5 + math.sin(a) * 7
    px(img, int(hx), int(hy), spot)
    # the spot of the other colour in the middle of the back
    a = math.pi * 0.7
    sx, sy = 15.5 + math.cos(a) * 7, 15.5 + math.sin(a) * 7
    for y in range(32):
        for x in range(32):
            if math.hypot(x - sx, y - sy) < 1.6:
                img.putpixel((x, y), spot)
    return img


def minigame_track() -> Image.Image:
    """32x14 nine-slice (border 3): a dark water groove in a silver frame."""
    img = Image.new("RGBA", (32, 14))
    for y in range(14):
        for x in range(32):
            c = "#0d1430"
            if y in (0, 13) or x in (0, 31):
                c = "#0a0b18"
            elif y in (1, 12) or x in (1, 30):
                c = "#8f9ab6"
            elif y == 2:
                c = "#060a1c"
            elif (x + y) % 6 == 0:
                c = "#16204a"
            px(img, x, y, c)
    return img


def minigame_zone() -> Image.Image:
    """8x10 nine-slice (border 2), white so the code tints it (moonlight)."""
    img = Image.new("RGBA", (8, 10))
    for y in range(10):
        for x in range(8):
            a = 255 if x in (0, 7) or y in (0, 9) else 150
            img.putpixel((x, y), (255, 255, 255, a))
    return img


def minigame_marker() -> Image.Image:
    """5x18: the swinging marker, a pale moonbeam with a dark outline."""
    img = Image.new("RGBA", (5, 18), (0, 0, 0, 0))
    for y in range(18):
        for x in range(5):
            if x in (0, 4) or y in (0, 17):
                c = "#0a0b18"
            elif x == 2:
                c = "#ffffff"
            else:
                c = "#bfe3ff"
            px(img, x, y, c)
    return img


def moon_pip(full: bool) -> Image.Image:
    """9x9: a moon per hit in a row (empty: an outline)."""
    img = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
    for y in range(9):
        for x in range(9):
            d = math.hypot(x - 4, y - 4)
            if d < 3.6:
                img.putpixel((x, y), hexc("#eef4ff") if full else hexc("#1a2142"))
            elif d < 4.6:
                img.putpixel((x, y), hexc("#0a0b18") if full else hexc("#8f9ab6"))
    if full:
        for (x, y) in ((3, 3), (5, 5), (5, 3)):
            px(img, x, y, "#c9d3e6")  # craters
    return img


# =============================================================================================== write

BLOCK_TEXTURES = {
    "spirit_oasis_stone": (oasis_stone, "Spirit oasis stone (indestructible moon-white stone)"),
    "spirit_oasis_grass_top": (oasis_grass_top, "Spirit oasis grass, top"),
    "spirit_oasis_grass_side": (oasis_grass_side, "Spirit oasis grass, side"),
    "spirit_grass_top": (spirit_grass_top, "Spirit World grass, top"),
    "spirit_grass_side": (spirit_grass_side, "Spirit World grass, side"),
    "spirit_stone": (spirit_stone, "Spirit World stone"),
    "spirit_log_side": (spirit_log_side, "Spirit World tree bark (decision 121)"),
    "spirit_log_top": (spirit_log_top, "Spirit World tree rings (decision 121)"),
    "spirit_leaves": (spirit_leaves, "Spirit World leaves, cut out (decision 121)"),
    "spirit_bloom": (spirit_bloom, "Spirit World glowing bell flower, cross plant (decision 121)"),
    "spirit_vine": (spirit_vine, "Spirit World hanging glowing vine, cross plant (decision 121)"),
    "spirit_lantern": (spirit_lantern, "Spirit World crystal lantern block (decision 121)"),
    "spirit_bricks": (spirit_bricks, "Spirit World carved stone bricks (decision 121)"),
    "meditation_mat": (meditation_mat, "Meditation mat in the Fire Temple"),
}

WATER_FRAMES = 16


def generate(tex: Path, register) -> None:
    for name, (fn, desc) in BLOCK_TEXTURES.items():
        path = tex / f"block/{name}.png"
        save(fn(), path)
        register(path, "Blocks", f"16x16 {desc}")
    strip = Image.new("RGBA", (16, 16 * WATER_FRAMES))
    for f in range(WATER_FRAMES):
        strip.paste(spirit_water(f, WATER_FRAMES), (0, 16 * f))
    path = tex / "block/spirit_water.png"
    save(strip, path)
    path.with_suffix(".png.mcmeta").write_text(json.dumps({"animation": {"frametime": 4, "interpolate": True}}, indent=2) + "\n")
    register(path, "Blocks", f"16x{16 * WATER_FRAMES} spirit oasis water, {WATER_FRAMES} animated frames (translucent)")

    for white, name in ((True, "tui"), (False, "la")):
        path = tex / f"entity/spirit/{name}.png"
        save(fish(white), path)
        register(path, "Entities", f"32x32 {'Tui' if white else 'La'} koi texture (box model in SpiritFishRenderer)")

    sprites = tex / "gui/sprites/spirit"

    def put(rel, img, desc, border=None):
        path = sprites / f"{rel}.png"
        save(img, path)
        if border is not None:
            nine_slice(path, img.width, img.height, border)
        register(path, "Screens", desc)

    put("dialogue_box", dialogue_box(), "32x32 nine-slice spirit dialogue box (night blue, silver frame)", 6)
    put("portrait_tui", portrait(True), "32x32 Tui portrait (white koi in a round pond)")
    put("portrait_la", portrait(False), "32x32 La portrait (black koi in a round pond)")
    put("minigame_track", minigame_track(), "32x14 nine-slice track of the meditation mini-game", 3)
    put("minigame_zone", minigame_zone(), "8x10 nine-slice glowing zone of the mini-game (tinted)", 2)
    put("minigame_marker", minigame_marker(), "5x18 swinging marker of the mini-game")
    put("moon_empty", moon_pip(False), "9x9 empty moon (hits still needed in the mini-game)")
    put("moon_full", moon_pip(True), "9x9 full moon (a hit in the mini-game)")
