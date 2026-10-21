"""
Textures for Hama's house and the Fire Temple (all original pixel art): Hama's key (an old iron key with a blue and
white charm), her locked chest (dark aged wood with iron straps, corner bands and a padlock; the block model is
models/block/hamas_chest.json), the golden sun lens in the temple ceiling and the shaft of noon light below it.

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import math
import random
from pathlib import Path

from PIL import Image

from pixelart import hexc, outline, save

# dark aged wood, darkest gap to highlight
WOOD = ["#1d130e", "#2e1f17", "#3d2a1f", "#4b3427", "#5b402f", "#6c4e39"]
# old iron, darkest to highlight, and rust
IRON = ["#16171a", "#26282d", "#383b42", "#4f535b", "#6b7079", "#8e939c"]
RUST = ["#5a3a26", "#7a4e30"]


def _px(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), hexc(c) if isinstance(c, str) else c)


# ---------------------------------------------------------------- Hama's key

def hamas_key() -> Image.Image:
    """16x16: a heavy old key lying diagonally (ring at the top left, bit at the bottom right) with a cord, a blue
    bead and a small white tassel hanging from the ring."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    cx, cy = 4.5, 4.5
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5, y + 0.5
            d = math.hypot(px - cx, py - cy)
            if 1.45 <= d <= 3.55:  # the ring (bow)
                ang = math.atan2(py - cy, px - cx)
                lit = -math.cos(ang + math.pi / 4)  # lit from the top left
                c = IRON[5] if lit > 0.6 else IRON[4] if lit > 0.1 else IRON[3] if lit > -0.5 else IRON[2]
                _px(img, x, y, c)
    # the shaft from the ring down to the bit, two pixels wide: the upper-left edge lit
    for i in range(7):
        x, y = 7 + i, 7 + i
        _px(img, x, y, IRON[4] if i % 3 else IRON[5])
        _px(img, x - 1, y, IRON[4])
        _px(img, x, y - 1, IRON[2])
    # the collar where the shaft meets the ring
    for (x, y) in ((6, 7), (7, 6), (7, 8), (8, 7)):
        _px(img, x, y, IRON[3])
    # the bit: two teeth sticking out to the lower left near the end
    for (x, y, c) in ((10, 12, IRON[3]), (9, 13, IRON[2]), (10, 13, IRON[3]), (12, 14, IRON[3]), (11, 15, IRON[2]),
                      (12, 15, IRON[2]), (11, 14, IRON[2])):
        _px(img, x, y, c)
    # age: a few rust spots
    for (x, y) in ((2, 6), (9, 10), (12, 13)):
        _px(img, x, y, RUST[1])
    _px(img, 6, 2, RUST[0])
    # the charm: a cord from the ring, a blue bead, a white tassel with a blue band
    for (x, y) in ((2, 8), (2, 9)):
        _px(img, x, y, "#7a5a3a")
    for (x, y, c) in ((1, 10, "#3f7fd0"), (2, 10, "#8cc4f2"), (1, 11, "#24508f"), (2, 11, "#3f7fd0")):
        _px(img, x, y, c)
    for (x, y, c) in ((1, 12, "#2d64b0"), (2, 12, "#2d64b0"), (1, 13, "#f2f2ee"), (2, 13, "#dcdad4"),
                      (0, 14, "#f2f2ee"), (1, 14, "#cfccc4"), (2, 14, "#f2f2ee"), (3, 14, "#dcdad4"),
                      (1, 15, "#dcdad4"), (3, 15, "#cfccc4")):
        _px(img, x, y, c)
    return outline(img, hexc("#141217"))


# ---------------------------------------------------------------- Hama's chest

def _wood(x, y, rng, along_x=True, plank=4, offset=0):
    """A pixel of dark planks: boards `plank` pixels wide with dark gaps, grain streaks and knots."""
    a, b = (x, y) if along_x else (y, x)  # a runs along the boards, b across them
    row = (b + offset) % plank
    if row == plank - 1:
        return WOOD[0] if (a * 7 + b) % 5 else WOOD[1]  # the gap between boards
    k = 3
    if row == 0:
        k = 4  # the lit upper edge of each board
    grain = (a * 3 + (b // plank) * 5) % 7
    if grain == 0:
        k -= 1
    if (a + 2 * b) % 11 == 0:
        k -= 1
    if rng.random() < 0.06:
        k = 5
    return WOOD[max(1, min(5, k))]


def _strap(img, x0, y0, y1, rivets):
    """A two-pixel vertical iron strap with rivets."""
    for y in range(y0, y1):
        _px(img, x0, y, IRON[3])
        _px(img, x0 + 1, y, IRON[2])
        if y in rivets:
            _px(img, x0, y, IRON[5])
            _px(img, x0 + 1, y, IRON[4])
            if y + 1 < y1:
                _px(img, x0 + 1, y + 1, RUST[0])  # a rust streak under the rivet


def chest_front() -> Image.Image:
    """16x16 front of the chest. The model reads rows 2-5 (lid) and 6-15 (body), columns 1-14."""
    rng = random.Random(61)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            _px(img, x, y, _wood(x, y, rng, plank=3, offset=1))
    for x in range(16):
        _px(img, x, 2, WOOD[5] if x % 4 else WOOD[4])  # the lid's rounded top edge
        _px(img, x, 5, WOOD[1])  # the lid's lower lip
        _px(img, x, 6, WOOD[0])  # the seam between lid and body
        _px(img, x, 15, WOOD[1])
    _strap(img, 3, 2, 16, (3, 8, 13))
    _strap(img, 11, 2, 16, (3, 8, 13))
    # stains and scratches
    for (x, y) in ((6, 12), (7, 12), (7, 13), (8, 13), (9, 9)):
        _px(img, x, y, "#2a1d17")
    for (x, y) in ((13, 9), (14, 10), (5, 4)):
        _px(img, x, y, WOOD[5])
    return img


def chest_side() -> Image.Image:
    """16x16 side (and back) of the chest: the same planks, iron bands at both edges, a ring handle."""
    rng = random.Random(62)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            _px(img, x, y, _wood(x, y, rng, plank=3, offset=1))
    for x in range(16):
        _px(img, x, 2, WOOD[5] if x % 4 else WOOD[4])
        _px(img, x, 5, WOOD[1])
        _px(img, x, 6, WOOD[0])
        _px(img, x, 15, WOOD[1])
    for y in range(2, 16):
        for x, k in ((1, 3), (2, 2), (13, 3), (14, 2)):
            _px(img, x, y, IRON[k])
        if y in (4, 9, 14):
            _px(img, 1, y, IRON[5])
            _px(img, 14, y, IRON[4])
    # the ring handle hanging from a plate
    for (x, y, k) in ((7, 8, 4), (8, 8, 3), (6, 9, 4), (9, 9, 2), (6, 10, 3), (9, 10, 2), (7, 11, 2), (8, 11, 1)):
        _px(img, x, y, IRON[k])
    _px(img, 7, 7, IRON[5])
    _px(img, 8, 7, IRON[3])
    return img


def chest_top() -> Image.Image:
    """16x16 lid seen from above (columns and rows 1-14): boards from side to side, two iron straps running over
    the lid from front to back, a dark rim."""
    rng = random.Random(63)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            _px(img, x, y, _wood(x, y, rng, plank=4, offset=2))
    for i in range(16):
        for (x, y) in ((i, 1), (i, 14), (1, i), (14, i)):
            _px(img, x, y, WOOD[1])
    _strap(img, 3, 1, 15, (2, 7, 12))
    _strap(img, 11, 1, 15, (2, 7, 12))
    for (x, y) in ((7, 5), (8, 5), (8, 6), (6, 10)):
        _px(img, x, y, "#2a1d17")
    return img


def chest_iron() -> Image.Image:
    """16x16 atlas of the chest's iron: padlock face (0-3, 0-4) with its keyhole, padlock sides and top (4-6),
    shackle (8-10), hasp plate (12-14, 0-3), corner bands (0-2 and 4-6, rows 6-16) with rivets."""
    img = Image.new("RGBA", (16, 16), hexc(IRON[2]))
    # padlock face
    face = [[4, 5, 3], [4, 0, 2], [3, 0, 2], [2, 1, 1]]
    for y, row in enumerate(face):
        for x, k in enumerate(row):
            _px(img, x, y, IRON[k])
    _px(img, 2, 3, RUST[0])
    # padlock sides / top / bottom
    for y in range(4):
        for x in range(4, 7):
            _px(img, x, y, IRON[3] if y == 0 else IRON[2] if y < 3 else IRON[1])
    # shackle
    for y in range(4):
        for x in range(8, 11):
            _px(img, x, y, IRON[4] if y == 0 else IRON[3])
    # hasp plate with a rivet
    for y in range(4):
        for x in range(12, 15):
            _px(img, x, y, IRON[3] if x == 12 or y == 0 else IRON[2])
    _px(img, 13, 1, IRON[5])
    # corner bands: lit face and shaded face, rivets every few pixels, a little rust
    for y in range(6, 16):
        for x in range(0, 3):
            _px(img, x, y, IRON[[4, 3, 3][x]])
        for x in range(4, 7):
            _px(img, x, y, IRON[[3, 2, 2][x - 4]])
        if y % 4 == 1:
            _px(img, 1, y, IRON[5])
            _px(img, 5, y, IRON[4])
        if y % 5 == 3:
            _px(img, 2, y, RUST[0])
    # caps on top of the corner bands
    for y in range(6, 9):
        for x in range(8, 11):
            _px(img, x, y, IRON[4] if (x, y) == (8, 6) else IRON[3])
    return img


# ---------------------------------------------------------------- sun lens and the beam of noon light

def sun_lens() -> Image.Image:
    """16x16 golden glass in a thin gold frame: the frame opaque, the glass translucent with a brighter middle,
    faint concentric rings like a lens and a few glints."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    frame = {"hi": hexc("#f2cf6a"), "mid": hexc("#c9962e"), "lo": hexc("#8a6118")}
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                if (x, y) in ((0, 0), (15, 0), (0, 15), (15, 15)):
                    c = frame["mid"]
                elif x == 0 or y == 0:
                    c = frame["hi"] if (x + y) % 5 else frame["mid"]
                else:
                    c = frame["lo"]
                img.putpixel((x, y), c)
                continue
            d = math.hypot(x - 7.5, y - 7.5)
            ring = 0.5 + 0.5 * math.cos(d * 1.9)
            a = int(78 + 50 * max(0.0, 1 - d / 7.5) + 18 * ring)
            r, g, b = 255, int(196 + 34 * max(0.0, 1 - d / 7.5)), int(84 + 60 * max(0.0, 1 - d / 6))
            img.putpixel((x, y), (r, g, min(255, b), min(170, a)))
    for (x, y) in ((3, 3), (4, 3), (3, 4), (11, 12), (12, 11)):
        img.putpixel((x, y), (255, 248, 220, 200))
    return img


def sun_beam() -> Image.Image:
    """16x64 vertical shaft of warm light, tiling top to bottom: brightest in the middle columns, fading out at the
    left and right edges, a slow shimmer and a few dust motes."""
    img = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
    for y in range(64):
        t = y / 64.0
        shimmer = 0.08 * math.sin(2 * math.pi * t) + 0.05 * math.sin(4 * math.pi * t + 1.3)
        for x in range(16):
            u = (x + 0.5 - 8) / 8  # -1 at the left edge, 1 at the right
            across = max(0.0, 1 - u * u) ** 1.6
            a = int(round(122 * across * (1 + shimmer)))
            if a <= 2:
                continue
            warm = across
            img.putpixel((x, y), (255, int(206 + 34 * warm), int(110 + 90 * warm), min(255, a)))
    rng = random.Random(77)
    for _ in range(7):
        x, y = rng.randint(3, 12), rng.randint(0, 63)
        r, g, b, a = img.getpixel((x, y))
        img.putpixel((x, y), (255, 250, 228, min(170, a + 55)))
    return img


def generate(tex: Path, register) -> None:
    path = tex / "item/hamas_key.png"
    save(hamas_key(), path)
    register(path, "Items", "Hama's key: old iron key with a blue and white charm (opens her locked chest)")
    for name, fn, desc in (("front", chest_front, "front (rows 2-15 used; the padlock is a model element)"),
                           ("side", chest_side, "sides and back, with a ring handle"),
                           ("top", chest_top, "lid seen from above"),
                           ("iron", chest_iron, "iron atlas: padlock, hasp, shackle and corner bands")):
        path = tex / f"block/hamas_chest_{name}.png"
        save(fn(), path)
        register(path, "Blocks", f"16x16 Hama's locked chest, {desc}")
    path = tex / "block/sun_lens.png"
    save(sun_lens(), path)
    register(path, "Blocks", "16x16 sun lens in the Fire Temple ceiling: translucent golden glass in a gold frame")
    path = tex / "misc/sun_beam.png"
    save(sun_beam(), path)
    register(path, "Effects", "16x64 shaft of noon sunlight below the sun lens (translucent, tiles vertically)")
