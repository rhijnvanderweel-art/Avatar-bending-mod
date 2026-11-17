"""
Round 22 art (decision 130; original pixel art, the official element symbols in reference/symbols/ are the one allowed
exception): the four element entrances, the small temples whose floor opens on a rough shaft down through the
bedrock into the void, the way into the spirit wilds.

- the seals: each element's seal is one 48 x 48 picture (the official symbol inlaid in a carved ring on that
  element's stone) cut into the nine 16 x 16 tiles of a 3 x 3 floor; the seal block's ``part`` picks the tile and its
  ``facing`` turns it, so a temple built turned still shows the whole emblem the right way round;
- the glyphs: the symbol glowing on dark stone, set in each temple's ceiling right above the seal (one looks up at it
  to open the seal);
- passage stone, the dark unbreakable rock the shafts are lined with, its four element rune stones (glowing carved
  runes) and four element crystals (cluster sprites drawn like vanilla's amethyst clusters, but original).

Also writes the blocks' models, blockstates and item models (like oasis_textures.py): 72 seal states per element.
Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

import official_symbols
from pixelart import hexc, save
from spirit_wilds_textures import emboss, fbm, levels, noise, paint

N = 16
NS = "avatarbending"
ELEMENTS = ("fire", "water", "earth", "air")

# per element: the seal's stone ramp (dark to light), its inlay (dark line, main, highlight) and its glow
STONE = {
    "fire": ["#170c0f", "#22121a", "#2f1a1f", "#3d2225", "#4e2d2c", "#623834"],
    "water": ["#7f97b3", "#93abc6", "#a8bfd8", "#bcd1e6", "#d0e2f2", "#e6f1fa"],
    "earth": ["#26302a", "#334036", "#425142", "#53634f", "#67795f", "#7f9174"],
    "air": ["#a88d62", "#b99e72", "#c9b084", "#d8c197", "#e5d2ad", "#f1e3c8"],
}
INLAY = {
    "fire": ("#3d0408", "#e2482a", "#ffc46b"),
    "water": ("#06132e", "#1d4f9e", "#7fc8f8"),
    "earth": ("#082410", "#2f8f45", "#a8e39a"),
    "air": ("#4a2a04", "#e3a020", "#ffe7a3"),
}
GLOW = {"fire": "#ff7a2e", "water": "#5fc8ff", "earth": "#6fe07f", "air": "#ffe08a"}
CRYSTAL = {
    "fire": ["#4a0b0b", "#94201a", "#d8462a", "#ff8a3d", "#ffd27a", "#fff2c9"],
    "water": ["#0b2552", "#1d4f9e", "#3c84d8", "#6fc0f5", "#b8ecff", "#f2fdff"],
    "earth": ["#0d3318", "#1f6b33", "#35a04f", "#5fcf72", "#a8f0a0", "#ecffe4"],
    "air": ["#6b4f22", "#b88a3a", "#eec060", "#ffe7a3", "#fff8e0", "#ffffff"],
}
PASSAGE = ["#110f18", "#18161f", "#201d2b", "#292637", "#343145", "#423e57"]


def _rgb(c: str) -> np.ndarray:
    return np.array(hexc(c)[:3], float)


def _mix(a: str, b: str, t: float) -> tuple[int, int, int, int]:
    v = _rgb(a) * (1 - t) + _rgb(b) * t
    return int(v[0]), int(v[1]), int(v[2]), 255


# =============================================================================================== seals

def _stone(el: str, size: int, seed: int) -> np.ndarray:
    """Ramp indices of a carved stone surface of size x size (soft mottling and fine grain, lit from the top left)."""
    rng = np.random.default_rng(seed)
    from scipy import ndimage
    big = ndimage.gaussian_filter(rng.random((size, size)), 3.0, mode="wrap")
    fine = ndimage.gaussian_filter(rng.random((size, size)), 0.8, mode="wrap")
    h = (big - big.min()) / (np.ptp(big) + 1e-9) * 0.7 + (fine - fine.min()) / (np.ptp(fine) + 1e-9) * 0.3
    lit = h + emboss(h) * 1.4
    return levels(lit, [1, 2, 3, 3, 2, 1])


def seal_picture(el: str) -> Image.Image:
    """The whole 48 x 48 seal: the element's stone, nine slabs with worn joints, a carved ring with four studs, and the
    official symbol inlaid in the middle (dark outline, main colour, highlight on its top-left edges)."""
    S = 48
    idx = _stone(el, S, 9100 + ELEMENTS.index(el))
    img = paint(idx, STONE[el]).copy()
    p = img.load()
    dark, main, light = INLAY[el]
    ramp = STONE[el]
    # slab joints: a darker line on the bottom and right edge of every tile, a lighter one on its top and left
    for y in range(S):
        for x in range(S):
            if x % 16 == 15 or y % 16 == 15:
                p[x, y] = hexc(ramp[0])
            elif x % 16 == 0 or y % 16 == 0:
                p[x, y] = hexc(ramp[-1])
    cx = cy = 23.5
    # the carved ring: a groove (dark) with a metal band inside it
    for y in range(S):
        for x in range(S):
            r = math.hypot(x - cx, y - cy)
            if 20.6 <= r < 21.6:
                p[x, y] = hexc(dark)
            elif 21.6 <= r < 22.8:
                top_left = (x - cx) + (y - cy) < 0
                p[x, y] = hexc(light if top_left else main)
            elif 22.8 <= r < 23.6:
                p[x, y] = hexc(dark)
    # four studs on the ring, and four small rune ticks in the corners outside it
    for a in (45, 135, 225, 315):
        sx = cx + math.cos(math.radians(a)) * 22.2
        sy = cy + math.sin(math.radians(a)) * 22.2
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                if abs(dx) + abs(dy) < 2:
                    p[int(round(sx)) + dx, int(round(sy)) + dy] = hexc(light if dx + dy < 0 else main)
    for (x0, y0) in ((3, 3), (41, 3), (3, 41), (41, 41)):
        for k in range(4):
            p[x0 + k, y0 + (k % 2)] = hexc(main)
            p[x0 + k, y0 + 2 + (k % 2)] = hexc(dark)
    # the official symbol, 30 x 30 in the middle
    n = 30
    cells = official_symbols._pixel(official_symbols._mask(el), n, 0.42)
    off = (S - n) // 2
    ink = np.zeros((S, S), bool)
    for y in range(n):
        for x in range(n):
            ink[off + y, off + x] = cells[y][x]
    for y in range(S):
        for x in range(S):
            if ink[y, x]:
                edge = (y > 0 and not ink[y - 1, x]) or (x > 0 and not ink[y, x - 1])
                p[x, y] = hexc(light if edge else main)
            elif any(0 <= y + dy < S and 0 <= x + dx < S and ink[y + dy, x + dx] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                p[x, y] = hexc(dark)
    return img


def seal_tiles(el: str) -> list[Image.Image]:
    """The nine tiles, row by row from the north-west corner (part = row * 3 + column)."""
    big = seal_picture(el)
    return [big.crop((c * N, r * N, c * N + N, r * N + N)) for r in range(3) for c in range(3)]


def seal_side(el: str) -> Image.Image:
    """The seal slabs' sides (seen only from inside the open shaft's mouth): the stone with a dark joint at the top."""
    img = paint(_stone(el, N, 9200 + ELEMENTS.index(el)), STONE[el]).copy()
    for x in range(N):
        img.putpixel((x, 0), hexc(STONE[el][0]))
        img.putpixel((x, 1), hexc(INLAY[el][1]))
    return img


# =============================================================================================== glyph, runes, stone

def glyph(el: str) -> Image.Image:
    """The ceiling glyph: the official symbol (its 16 x 16 drawing) burning white-hot in its element's colour on dark
    stone: its lines glow, the paper inside it is a dim wash of the colour, its outline a ring of glow."""
    base = paint(levels(fbm(9300 + ELEMENTS.index(el), (1.5, 1.0), (0.6, 0.4)), [2, 3, 3, 2, 1, 1]), PASSAGE).copy()
    p = base.load()
    sym = official_symbols.symbol(el, N).load()
    paper = hexc(official_symbols.PAPER)
    fill, light, line = (hexc(c) for c in official_symbols.COLORS[el])
    for y in range(N):
        for x in range(N):
            c = sym[x, y]
            if c[3] == 0:
                continue
            if c[:3] == paper[:3]:
                p[x, y] = _mix(PASSAGE[1], GLOW[el], 0.18)
            elif c[:3] == line[:3]:
                p[x, y] = _mix(PASSAGE[1], GLOW[el], 0.7)
            else:
                p[x, y] = _mix(GLOW[el], "#ffffff", 0.6)
    return base


def passage_stone() -> Image.Image:
    """Passage stone: very dark violet-grey rock, rough and cracked, with a few cold glints."""
    h = fbm(9400, (2.2, 0.5), (0.9, 0.35), (0.5, 0.15))
    cracks = noise(9401, 1.2)
    lit = h + emboss(h) * 1.6
    idx = levels(lit, [1, 2, 3, 3, 2, 1])
    idx[(cracks > 0.47) & (cracks < 0.53)] = 0
    img = paint(idx, PASSAGE).copy()
    for (x, y) in ((3, 11), (12, 4), (9, 13)):
        img.putpixel((x, y), hexc("#7d76b0"))
    return img


RUNES = {
    # little carved signs, one per element (original): rows of 8 pixels, '#' lit
    "fire": ["...#....", "..###...", ".#.#.#..", "#..#..#.", "...#....", "..#.#...", ".#...#..", "#.....#."],
    "water": ["#......#", ".#....#.", "..####..", "........", "..####..", ".#....#.", "#......#", "........"],
    "earth": ["########", "#......#", "#.####.#", "#.#..#.#", "#.####.#", "#......#", "########", "........"],
    "air": ["..####..", ".#....#.", "#..##..#", "#.#..#.#", "#..#...#", ".#..##..", "..#.....", "...###.."],
}


def rune(el: str) -> Image.Image:
    """A rune stone: passage stone with a carved sign glowing in its element's colour, a faint glow round the cuts."""
    img = passage_stone()
    p = img.load()
    sign = RUNES[el]
    lit = np.zeros((N, N), bool)
    for y, row in enumerate(sign):
        for x, ch in enumerate(row):
            if ch == "#":
                lit[4 + y, 4 + x] = True
    from scipy import ndimage
    near = ndimage.distance_transform_edt(~lit)
    for y in range(N):
        for x in range(N):
            if lit[y, x]:
                p[x, y] = _mix(GLOW[el], "#ffffff", 0.35)
            elif near[y, x] <= 1.0:
                p[x, y] = _mix(PASSAGE[3], GLOW[el], 0.5)
    # a thin frame of glow round the stone's face
    for k in range(N):
        for (x, y) in ((k, 0), (k, N - 1), (0, k), (N - 1, k)):
            p[x, y] = _mix(PASSAGE[1], GLOW[el], 0.25)
    return img


def crystal(el: str) -> Image.Image:
    """An element crystal cluster (a cross sprite): five pointed shards growing from the bottom middle, lit on their
    left faces, with a bright tip on each."""
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    ramp = CRYSTAL[el]
    # shards: (foot x, height, half width, lean in pixels over its height)
    shards = [(8, 15, 2.2, 0.0), (5, 11, 1.7, -2.5), (11, 12, 1.8, 2.5), (3, 7, 1.3, -2.0), (13, 8, 1.3, 2.0)]
    for fx, h, w, lean in shards:
        for y in range(N - 1, N - 1 - h, -1):
            t = (N - 1 - y) / h  # 0 at the foot, 1 at the tip
            half = w * (1 - t) ** 0.8 + 0.35
            mid = fx + lean * t
            for x in range(N):
                d = x + 0.5 - mid
                if abs(d) <= half:
                    side = d / max(half, 0.5)
                    k = 2 + int((1 - side) * 1.2) + (1 if t > 0.7 else 0)
                    img.putpixel((x, y), hexc(ramp[min(5, max(1, k))]))
        tip_y = N - h
        tx = int(round(fx + lean - 0.5))
        if 0 <= tx < N and 0 <= tip_y < N:
            img.putpixel((tx, tip_y), hexc(ramp[5]))
    # the dark foot
    for x in range(4, 13):
        if img.getpixel((x, N - 1))[3]:
            img.putpixel((x, N - 1), hexc(ramp[0]))
    return img


# =============================================================================================== models

def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
CLUSTER = {"up": {}, "down": {"x": 180}, "north": {"x": 90}, "south": {"x": 90, "y": 180},
           "west": {"x": 90, "y": 270}, "east": {"x": 90, "y": 90}}


def block_assets(assets: Path) -> None:
    for el in ELEMENTS:
        seal = f"{el}_seal"
        for part in range(9):
            write_json(assets / f"models/block/{seal}_{part}.json", {"parent": "minecraft:block/cube_bottom_top", "textures": {
                "top": f"{NS}:block/{seal}_{part}", "bottom": f"{NS}:block/{seal}_side", "side": f"{NS}:block/{seal}_side",
                "particle": f"{NS}:block/{seal}_side"}})
        write_json(assets / f"models/block/{seal}_open.json", {"textures": {"particle": f"{NS}:block/{seal}_side"}})
        variants = {}
        for f, r in ROT.items():
            for part in range(9):
                for o in ("false", "true"):
                    v = {"model": f"{NS}:block/{seal}_open" if o == "true" else f"{NS}:block/{seal}_{part}"}
                    if r and o == "false":
                        v["y"] = r
                    variants[f"facing={f},open={o},part={part}"] = v
        write_json(assets / f"blockstates/{seal}.json", {"variants": variants})
        write_json(assets / f"items/{seal}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/{seal}_4"}})
        for kind in ("glyph", "rune"):
            name = f"{el}_{kind}"
            write_json(assets / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/{name}"}})
            write_json(assets / f"blockstates/{name}.json", {"variants": {"": {"model": f"{NS}:block/{name}"}}})
            write_json(assets / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/{name}"}})
        name = f"{el}_crystal"
        write_json(assets / f"models/block/{name}.json", {"parent": "minecraft:block/cross", "textures": {"cross": f"{NS}:block/{name}"}})
        write_json(assets / f"blockstates/{name}.json", {"variants": {
            f"facing={f}": dict({"model": f"{NS}:block/{name}"}, **r) for f, r in CLUSTER.items()}})
        write_json(assets / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/{name}"}})
        write_json(assets / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{name}"}})
    write_json(assets / "models/block/passage_stone.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/passage_stone"}})
    write_json(assets / "blockstates/passage_stone.json", {"variants": {"": {"model": f"{NS}:block/passage_stone"}}})
    write_json(assets / "items/passage_stone.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/passage_stone"}})


def generate(tex: Path, register) -> None:
    for el in ELEMENTS:
        for part, img in enumerate(seal_tiles(el)):
            path = tex / f"block/{el}_seal_{part}.png"
            save(img, path)
            register(path, "Blocks", f"16x16 {el} seal, tile {part} of 9 (the official {el} symbol in a carved ring, decision 130)")
        for name, img, desc in ((f"{el}_seal_side", seal_side(el), f"{el} seal, side of its slabs"),
                                (f"{el}_glyph", glyph(el), f"{el} glyph: the {el} symbol glowing in the entrance's ceiling"),
                                (f"{el}_rune", rune(el), f"{el} rune stone: passage stone with a glowing carved sign"),
                                (f"{el}_crystal", crystal(el), f"{el} crystal cluster (cross sprite) lighting the shaft")):
            path = tex / f"block/{name}.png"
            save(img, path)
            register(path, "Blocks", f"16x16 {desc} (decision 130)")
    path = tex / "block/passage_stone.png"
    save(passage_stone(), path)
    register(path, "Blocks", "16x16 passage stone: the dark unbreakable rock lining the entrances' shafts (decision 130)")
    block_assets(tex.parent)


if __name__ == "__main__":
    out = Path(__file__).resolve().parent / "previews"
    sheet = Image.new("RGBA", (8 * 52, 4 * 52), (40, 40, 48, 255))
    for i, el in enumerate(ELEMENTS):
        sheet.paste(seal_picture(el).resize((48, 48)), (2, i * 52 + 2))
        for j, img in enumerate((glyph(el), rune(el), crystal(el), seal_side(el), passage_stone())):
            sheet.alpha_composite(img.resize((48, 48), Image.Resampling.NEAREST), (54 + j * 52, i * 52 + 2))
    sheet.resize((sheet.width * 2, sheet.height * 2), Image.Resampling.NEAREST).save(out / "entrance_textures.png")
    print("wrote", out / "entrance_textures.png")
