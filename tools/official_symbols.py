"""
Pixel-art element symbols made from the official Air, Fire, Water and Earth symbols in reference/symbols/ (supplied by
the project owner, who asked for the official symbols on the element cards, the HUD and the skill tree). Each symbol is
cut out of its white background, scaled down to a crisp pixel mask, filled with its element colour and outlined.
The avatar symbol puts the four together.
"""
from __future__ import annotations

from pathlib import Path

from PIL import Image

from pixelart import hexc, outline

REF = Path(__file__).resolve().parent.parent / "reference/symbols"
FILES = {"air": "air.jpg", "fire": "fire.png", "water": "water.png", "earth": "earth.png"}
# fill, light (top-left pixels), outline
COLORS = {
    "air": ("#e3a020", "#ffd768", "#4a2a04"),
    "fire": ("#c4121f", "#f2554a", "#3d0408"),
    "water": ("#1d4f9e", "#4f86d8", "#06132e"),
    "earth": ("#1f7d34", "#53b05e", "#082410"),
}


PAPER = "#f6efdc"
# share of a pixel the ink must cover to become a line pixel (small symbols keep thinner strokes visible)
THRESHOLD = {True: 0.5, False: 0.42}


def _mask(name: str) -> Image.Image:
    """The symbol's ink as a square greyscale mask (255 = ink), cropped to the drawing with a small margin."""
    img = Image.open(REF / FILES[name]).convert("RGB")
    w, h = img.size
    px = img.load()
    mask = Image.new("L", (w, h), 0)
    mp = mask.load()
    for y in range(h):
        for x in range(w):
            r, g, b = px[x, y]
            # ink is anything clearly darker or more saturated than the white paper
            light = (r + g + b) / 3
            sat = max(r, g, b) - min(r, g, b)
            mp[x, y] = 255 if light < 170 or sat > 70 else 0
    box = mask.getbbox()
    mask = mask.crop(box)
    side = max(mask.size)
    pad = int(side * 0.04)
    sq = Image.new("L", (side + 2 * pad, side + 2 * pad), 0)
    sq.paste(mask, ((side - mask.size[0]) // 2 + pad, (side - mask.size[1]) // 2 + pad))
    return sq


def _pixel(mask: Image.Image, n: int, threshold: float) -> list[list[bool]]:
    small = mask.resize((n, n), Image.Resampling.BOX)
    p = small.load()
    return [[p[x, y] >= threshold * 255 for x in range(n)] for y in range(n)]


def _silhouette(cells: list[list[bool]], n: int) -> list[list[bool]]:
    """The symbol's outer shape: ink plus every gap enclosed by it (flood fill from the border)."""
    outside = [[False] * n for _ in range(n)]
    stack = [(x, y) for x in range(n) for y in (0, n - 1)] + [(x, y) for y in range(n) for x in (0, n - 1)]
    while stack:
        x, y = stack.pop()
        if x < 0 or y < 0 or x >= n or y >= n or outside[y][x] or cells[y][x]:
            continue
        outside[y][x] = True
        stack += [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]
    return [[not outside[y][x] for x in range(n)] for y in range(n)]


def _paint(cells: list[list[bool]], element: str, n: int) -> Image.Image:
    """Coloured lines on a cream ground inside the symbol's shape, like the printed symbols, outlined outside."""
    fill, light, line = (hexc(c) for c in COLORS[element])
    paper = hexc(PAPER)
    shape = _silhouette(cells, n)
    img = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    p = img.load()
    for y in range(n):
        for x in range(n):
            if cells[y][x]:
                lit = (y > 0 and not cells[y - 1][x]) or (x > 0 and not cells[y][x - 1])
                p[x, y] = light if lit and n >= 32 else fill
            elif shape[y][x]:
                p[x, y] = paper
    return outline(img, line)


def symbol(element: str, n: int = 32) -> Image.Image:
    """The element's symbol at n x n pixels, one pixel of outline included."""
    inner = n - 2
    cells = _pixel(_mask(element), inner, THRESHOLD[n >= 32])
    framed = [[False] * n for _ in range(n)]
    for y in range(inner):
        for x in range(inner):
            framed[y + 1][x + 1] = cells[y][x]
    return _paint(framed, element, n)


def small(img32: Image.Image) -> Image.Image:
    """16 x 16 version of a 32 x 32 symbol: every other pixel, which keeps the lines and gaps of the drawing."""
    return img32.resize((img32.width // 2, img32.height // 2), Image.Resampling.NEAREST)


def avatar(n: int = 32) -> Image.Image:
    """The avatar: the four symbols together, air and fire on top, water and earth below."""
    img = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    half = n // 2
    for el, (x, y) in {"air": (0, 0), "fire": (half, 0), "water": (0, half), "earth": (half, half)}.items():
        img.alpha_composite(small(symbol(el, n)) if half * 2 == n else symbol(el, half), (x, y))
    return img
