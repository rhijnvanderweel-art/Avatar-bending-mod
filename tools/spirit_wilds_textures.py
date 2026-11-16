"""
Round 20 art (decision 128; all original pixel art): the blocks of the spirit wilds, the spirit world under the
overworld's bedrock.

- the spirit plains: spirit turf (teal and lavender moss with glowing specks, its soil lip on the sides), spirit loam,
  wild stone (the dimension's main stone) with its ruin bricks and a carved panel, and four plants;
- the Fog of Lost Souls: ashen stone (cracked dusty slabs), soul ash and the ridged rust-brown horn stone of the
  curled spikes (rings round the pillar's axis, growth layers on its ends);
- the spirit dunes and Wan Shi Tong's library: spirit sand, the warm library sandstone (banded sides), its bricks, a
  carved panel with an eight-pointed star, the dark teal floor tiles, fluted pillars, gilded trim, dark wood, the
  scroll shelves and the green lamps;
- Koh's lair: dark cave stone, the furrowed bark of the dead tree (rings on its ends), its tangled roots, pale moss.

How they are made: each texture is a small height map (periodic noise, Voronoi cells, bricks, carved masks) lit from
the top left like vanilla's blocks and quantised into a hand-picked ramp of 5 to 7 colours per material. Everything is
computed on a 16 x 16 torus, so the tiles have no seams. The four plants are drawn pixel by pixel. Nothing is copied
from the show or from other mods; the owner's pictures were only looked at for the mood of the places.

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import math
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

from pixelart import hexc, save

N = 16


# =============================================================================================== toolkit

def _norm(a: np.ndarray) -> np.ndarray:
    a = a - a.min()
    m = a.max()
    return a / m if m > 1e-9 else a


def noise(seed: int, sigma) -> np.ndarray:
    """Smooth noise in 0..1 that tiles: white noise blurred round the torus. sigma may be (along y, along x)."""
    white = np.random.default_rng(seed).random((N, N))
    return _norm(ndimage.gaussian_filter(white, sigma, mode="wrap"))


def fbm(seed: int, *octaves: tuple) -> np.ndarray:
    """A sum of noise octaves, each (sigma, weight)."""
    return _norm(sum(w * noise(seed * 31 + i, s) for i, (s, w) in enumerate(octaves)))


GRID_Y, GRID_X = np.mgrid[0:N, 0:N] + 0.5


def torus_delta(a, b):
    d = np.abs(a - b)
    return np.minimum(d, N - d)


def cells(seed: int, count: int, gap: float = 0.0, sx: float = 1.0, sy: float = 1.0):
    """Voronoi cells on the torus: (cell index, distance to the nearest point, to the second nearest) per pixel.
    gap keeps the points apart (even cells); sx, sy stretch the distances (cells wider than tall with sy > sx)."""
    rnd = np.random.default_rng(seed)
    pts: list[tuple[float, float]] = []
    tries = 0
    while len(pts) < count and tries < 5000:
        tries += 1
        p = (rnd.random() * N, rnd.random() * N)
        if all(math.hypot(min(abs(p[0] - q[0]), N - abs(p[0] - q[0])) * sx,
                          min(abs(p[1] - q[1]), N - abs(p[1] - q[1])) * sy) >= gap for q in pts):
            pts.append(p)
    d = np.stack([np.hypot(torus_delta(GRID_X, x) * sx, torus_delta(GRID_Y, y) * sy) for x, y in pts])
    order = np.argsort(d, axis=0)
    f = np.take_along_axis(d, order[:2], axis=0)
    return order[0], f[0], f[1]


def emboss(h: np.ndarray) -> np.ndarray:
    """Light from the top left: positive where the surface faces it (the top-left side of a bump), negative on the
    bottom-right side. Wraps round, so it keeps the texture seamless."""
    dx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) / 2
    dy = (np.roll(h, -1, 0) - np.roll(h, 1, 0)) / 2
    return dx + dy


def levels(v: np.ndarray, fractions) -> np.ndarray:
    """Ramp indices (darkest first) so that level i covers about fractions[i] of the pixels."""
    f = np.asarray(fractions, float)
    cuts = np.cumsum(f)[:-1] / f.sum()
    return np.digitize(v, np.quantile(v, cuts))


def quant(v: np.ndarray, n: int, lo: float = 0.0, hi: float = 1.0) -> np.ndarray:
    """Ramp indices by value (not by share): v at lo is level 0, at hi the top level."""
    return np.clip(np.floor((v - lo) / (hi - lo) * n), 0, n - 1).astype(int)


def paint(idx: np.ndarray, ramp: list[str]) -> Image.Image:
    pal = np.array([hexc(c) for c in ramp], np.uint8)
    return Image.fromarray(pal[np.clip(idx, 0, len(ramp) - 1)], "RGBA")


def put(img: Image.Image, x: int, y: int, c: str) -> None:
    """One pixel, wrapping round the tile (details may cross the edge)."""
    img.putpixel((x % N, y % N), hexc(c))


def lift(idx: np.ndarray, mask: np.ndarray, by: int, top: int) -> np.ndarray:
    out = idx.copy()
    out[mask] = np.clip(out[mask] + by, 0, top)
    return out


def shifted(mask: np.ndarray, dx: int, dy: int) -> np.ndarray:
    """mask moved by (dx, dy), wrapping round."""
    return np.roll(np.roll(mask, dy, 0), dx, 1)


def sprite(rows: list[str], legend: dict[str, str]) -> Image.Image:
    """A hand-drawn 16 x 16 picture: one character per pixel, '.' is transparent."""
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    assert len(rows) == N, len(rows)
    for y, row in enumerate(rows):
        assert len(row) == N, (y, row)
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), hexc(legend[ch]))
    return img


def bricks(rows: list[tuple[int, list[int]]]):
    """A course of bricks on the torus: rows of (height, joint x positions). Returns the height map (1 on a brick's
    face, falling off over its last pixel to the joints), the joint mask and a brick number per pixel."""
    h = np.zeros((N, N))
    joint = np.zeros((N, N), bool)
    brick = np.zeros((N, N), int)
    y0 = 0
    n = 0
    for height, joints in rows:
        js = sorted(j % N for j in joints)
        for y in range(y0, y0 + height):
            for x in range(N):
                if y == y0 + height - 1 or x in js:
                    joint[y, x] = True
                    continue
                # the brick's own span along x, wrapping round
                left = max([j for j in js if j < x], default=js[-1] - N)
                right = min([j for j in js if j > x], default=js[0] + N)
                dx = min(x - left, right - x)
                dy = min(y - y0 + 1, y0 + height - 1 - y)
                h[y, x] = min(1.0, 0.55 + 0.45 * (min(dx, dy) - 1))
                brick[y, x] = n * 100 + (left % N)
        y0 += height
        n += 1
    assert y0 == N
    return h, joint, brick


def bresenham(x0: int, y0: int, x1: int, y1: int) -> list[tuple[int, int]]:
    pts = []
    dx, dy = abs(x1 - x0), -abs(y1 - y0)
    sx, sy = (1 if x0 < x1 else -1), (1 if y0 < y1 else -1)
    err = dx + dy
    while True:
        pts.append((x0, y0))
        if (x0, y0) == (x1, y1):
            return pts
        e2 = 2 * err
        if e2 >= dy:
            err += dy
            x0 += sx
        if e2 <= dx:
            err += dx
            y0 += sy


def curve(p0, p1, p2) -> list[tuple[int, int]]:
    """The pixels of a quadratic curve from p0 to p2 bent towards p1, one pixel wide and connected."""
    out: list[tuple[int, int]] = []
    prev = None
    for i in range(41):
        t = i / 40
        x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0]
        y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1]
        q = (int(round(x)), int(round(y)))
        if prev is None:
            out.append(q)
        elif q != prev:
            out.extend(bresenham(*prev, *q)[1:])
        prev = q
    return out


# =============================================================================================== the spirit plains

TURF_TEAL = ["#2b5560", "#376b72", "#458481", "#559c91", "#6bb4a4", "#88cab8", "#a8decf"]
TURF_LAV = ["#45436d", "#575481", "#6a6796", "#7e7bab", "#9491bf", "#ada9d2", "#c6c2e3"]
SPECK = ("#e4fdff", "#9cecf3")
LOAM = ["#271d29", "#342736", "#423344", "#514053", "#614e62", "#735f72"]


def _turf(seed: int):
    """Moss in soft clumps, in the middle five colours of its ramp only (the darkest and the palest made a block of
    it look like static from a few blocks away, round 20's in-game pictures), with small patches of lavender moss
    scattered through it (a fifth of it, from smooth noise, so no clump-sized blots repeat from block to block)."""
    cid, f1, f2 = cells(seed, 11, gap=2.2)
    dome = np.clip(f2 - f1, 0, 1.8)
    rnd = np.random.default_rng(seed + 1)
    tone = rnd.normal(0, 0.05, 64)[cid]
    v = 0.4 * emboss(dome) + 0.35 * dome + 0.45 * noise(seed + 2, 0.9) + 0.25 * noise(seed + 5, 2.2) + tone
    idx = levels(v, [0, 8, 22, 34, 24, 12, 0])
    ln = noise(seed + 3, 1.7)
    lav = ln > np.quantile(ln, 0.8)
    return idx, lav


def _paint_turf(idx: np.ndarray, lav: np.ndarray) -> Image.Image:
    teal = np.array([hexc(c) for c in TURF_TEAL], np.uint8)
    lv = np.array([hexc(c) for c in TURF_LAV], np.uint8)
    return Image.fromarray(np.where(lav[..., None], lv[idx], teal[idx]).astype(np.uint8), "RGBA")


def spirit_turf_top() -> Image.Image:
    """Teal moss in soft clumps with patches of lavender, sprinkled with tiny pale-cyan glowing specks."""
    idx, lav = _turf(1280)
    img = _paint_turf(idx, lav)
    for x, y in ((3, 2), (12, 5), (6, 10), (14, 13), (9, 15)):
        put(img, x, y, SPECK[0])
        put(img, x + 1, y, SPECK[1])
    return img


def spirit_loam() -> Image.Image:
    """Soft dark violet-brown soil: small clods lit from the top left, a few pale pebbles."""
    cid, f1, f2 = cells(1281, 14, gap=2.8)
    clod = np.clip(f2 - f1, 0, 1.6)
    tone = np.random.default_rng(1282).normal(0, 0.14, 64)[cid]
    v = 0.5 * emboss(clod) + 0.45 * noise(1283, 0.7) + 0.2 * noise(1284, 2.0) + tone
    idx = levels(v, [5, 15, 29, 28, 16, 7])
    img = paint(idx, LOAM)
    for x, y in ((4, 3), (11, 9), (2, 13)):  # pebbles: a lit top-left pixel, shadow at the bottom right
        put(img, x, y, "#8a7686")
        put(img, x + 1, y, "#6d5b6b")
        put(img, x, y + 1, "#5d4c5c")
        put(img, x + 1, y + 1, "#2c2230")
    return img


def spirit_turf_side() -> Image.Image:
    """Loam under a lip of the turf's moss that hangs down in uneven drips, with a shadow under it."""
    img = spirit_loam()
    idx, lav = _turf(1290)
    moss = _paint_turf(np.clip(idx, 1, 6), lav)
    depth = [3, 4, 3, 2, 3, 5, 6, 4, 3, 3, 4, 3, 5, 6, 4, 3]  # how far the lip hangs down per column
    for x in range(N):
        d = depth[x]
        for y in range(d):
            img.putpixel((x, y), moss.getpixel((x, y)))
        put(img, x, d - 1, TURF_LAV[1] if lav[d - 1, x] else TURF_TEAL[1])  # the lip's dark lower edge
        put(img, x, d, LOAM[0] if x % 3 else LOAM[1])  # the soil in its shadow
        put(img, x, 0, TURF_LAV[5] if lav[0, x] else TURF_TEAL[5])  # the top row catches the light
    for x, y in ((5, 1), (13, 2)):
        put(img, x, y, SPECK[0])
    return img


WILD = ["#5c5671", "#716b87", "#86809c", "#9b96b1", "#b0acc5", "#c6c3d8"]


def _wild_value(seed: int) -> np.ndarray:
    streak = noise(seed, (0.5, 1.8))  # short horizontal streaks, like worn stone
    patch = noise(seed + 1, 2.6)  # soft larger patches
    fine = noise(seed + 3, 0.6)
    return 0.55 * streak + 0.3 * patch + 0.15 * fine


def wild_stone() -> Image.Image:
    """Pale lavender-grey stone, the main stone of the spirit wilds: quiet streaks and soft patches, so that a whole
    hillside of it does not show the tile."""
    idx = levels(_wild_value(1300), [3, 11, 33, 33, 14, 6])
    img = paint(idx, WILD)
    for x, y in ((3, 4), (10, 11)):  # two small pits
        put(img, x, y, WILD[0])
        put(img, x + 1, y + 1, WILD[4])
    return img


def wild_stone_bricks() -> Image.Image:
    """Old weathered bricks of wild stone for the ruins: rough courses, chipped corners, one cracked brick."""
    h, joint, brick = bricks([(5, [2, 10]), (6, [6, 13]), (5, [0, 9])])
    tone = {b: t for b, t in zip(sorted(set(brick.flat)), np.random.default_rng(1310).normal(0, 0.09, 64))}
    face = np.vectorize(tone.get)(brick)
    v = 0.75 * emboss(h) + 0.32 * _wild_value(1311) + face + 0.5 * h
    idx = levels(v, [10, 12, 24, 28, 18, 8])
    idx[joint] = np.minimum(idx[joint], 1)
    idx[joint & (noise(1312, 0.6) > 0.55)] = 0
    img = paint(idx, WILD)
    for x, y in ((9, 4), (10, 4), (9, 3), (5, 10), (12, 15), (12, 14), (1, 14)):  # chipped corners
        put(img, x, y, WILD[0])
    for x, y in ((3, 6), (4, 7), (4, 8), (5, 9)):  # a crack through one brick, its lower lip lit
        put(img, x, y, WILD[0])
        put(img, x + 1, y, WILD[4])
    return img


def chiseled_wild_stone() -> Image.Image:
    """A carved panel of wild stone: a raised frame, a carved ring and a raised diamond in the middle."""
    h = np.full((N, N), 0.8)
    for y in range(N):
        for x in range(N):
            edge = min(x, y, N - 1 - x, N - 1 - y)
            r = math.hypot(x - 7.5, y - 7.5)
            if edge == 0:
                h[y, x] = 0.35  # the seam between panels
            elif edge == 1:
                h[y, x] = 1.0  # the raised frame
            elif edge == 2:
                h[y, x] = 0.85
            if edge >= 3 and abs(r - 4.6) < 0.62:
                h[y, x] = 0.4  # the carved ring
            if abs(x - 7.5) + abs(y - 7.5) <= 2.6:
                h[y, x] = 1.05  # the raised diamond
    v = 1.2 * emboss(h) + 0.6 * h + 0.18 * _wild_value(1320)
    idx = levels(v, [9, 14, 25, 26, 17, 9])
    img = paint(idx, WILD)
    put(img, 7, 7, WILD[5])
    put(img, 8, 8, WILD[3])
    for x, y in ((7, 1), (8, 1), (1, 7), (1, 8)):  # notches in the frame on the lit sides
        put(img, x, y, WILD[2])
    for x, y in ((7, 14), (8, 14), (14, 7), (14, 8)):
        put(img, x, y, WILD[1])
    return img


# =============================================================================================== the Fog of Lost Souls

ASHEN = ["#3a2e29", "#4e3f38", "#625047", "#766256", "#8a7568", "#9f8a7b"]


def ashen_stone() -> Image.Image:
    """Grey-brown dusty valley stone: wide, faintly lit slabs split by thin broken cracks, specks of pale dust."""
    cid, f1, f2 = cells(1330, 6, gap=5.0)
    edge = f2 - f1
    slab = np.clip(edge, 0, 2.5)
    tone = np.random.default_rng(1331).normal(0, 0.07, 64)[cid]
    v = 0.3 * emboss(slab) + 0.55 * fbm(1332, (1.6, 0.6), (0.6, 0.4)) + tone
    idx = levels(v, [4, 13, 31, 30, 15, 7])
    crack = (edge < 0.5) & (noise(1333, 1.0) > 0.52)
    idx[crack] = 0
    lip = shifted(crack, 1, 1) & ~crack
    idx[lip] = np.maximum(idx[lip], 3)
    img = paint(idx, ASHEN)
    for x, y in ((2, 3), (9, 6), (13, 12), (5, 13)):
        put(img, x, y, "#b4a597")
    return img


ASH = ["#7a7672", "#8c8884", "#9e9a95", "#b0aca7", "#c2beb9", "#d4d1cc"]


def soul_ash() -> Image.Image:
    """Pale grey ash: soft powdery heaps with no direction to them, two dark cinders and a bluish fleck."""
    cid, f1, f2 = cells(1340, 7, gap=4.5)
    heap = np.clip(f1, 0, 4.0)
    v = -0.3 * emboss(heap) - 0.1 * heap + 0.5 * noise(1341, 0.9) + 0.25 * noise(1342, 2.2)
    idx = levels(v, [2, 12, 34, 33, 13, 6])
    img = paint(idx, ASH)
    put(img, 4, 5, "#57524e")
    put(img, 5, 5, "#77716c")
    put(img, 12, 11, "#625c58")
    put(img, 9, 2, "#e3ecf0")
    return img


HORN = ["#26130e", "#391b13", "#50261a", "#683221", "#80412b", "#985236", "#ae6744"]


def horn_stone_side() -> Image.Image:
    """Dark rust-brown horn stone: three broad ridges ring the pillar's axis like a horn's growth rings, waving a
    little, with a fine grain along the horn."""
    warp = 2.0 * (noise(1350, (6.0, 2.0)) - 0.5)
    phase = (GRID_Y + warp) / (N / 3)
    saw = phase - np.floor(phase)
    prof = np.where(saw < 0.7, saw / 0.7, (1 - saw) / 0.3)  # a long rise, then a short drop into the groove
    h = prof + 0.15 * noise(1351, (1.2, 0.5))
    v = 0.9 * emboss(h) + 0.55 * h + 0.18 * noise(1352, (2.5, 0.6)) + 0.1 * noise(1353, 1.5)
    idx = levels(v, [6, 11, 20, 25, 20, 12, 6])
    img = paint(idx, HORN)
    for x, y in ((5, 7), (12, 13)):  # pits
        put(img, x, y, HORN[0])
        put(img, x + 1, y + 1, HORN[5])
    return img


def horn_stone_top() -> Image.Image:
    """The end of a horn: rounded growth layers round a dark core, a short crack, a darker ridged rim."""
    img = Image.new("RGBA", (N, N))
    warp = noise(1354, 1.8)
    for y in range(N):
        for x in range(N):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            r = (dx ** 2.6 + dy ** 2.6) ** (1 / 2.6) + 0.8 * (warp[y, x] - 0.5)
            lit = x + y < 15
            if r > 6.9:
                c = HORN[2] if (x + 2 * y) % 3 else HORN[1]
                if r > 7.4 and not lit:
                    c = HORN[0]
            elif r < 1.3:
                c = HORN[0]
            elif r < 2.0:
                c = HORN[2]
            else:
                band = (r - 2.0) % 1.6
                c = HORN[2] if band < 0.45 else (HORN[5] if r < 4.5 else HORN[4])
                if band >= 0.45 and lit and band < 0.8:
                    c = HORN[6] if r < 4.5 else HORN[5]
            img.putpixel((x, y), hexc(c))
    for x, y in ((9, 6), (10, 5), (11, 4)):  # a radial crack
        put(img, x, y, HORN[1])
    return img


# =============================================================================================== the dunes and the library

SAND = ["#b78f57", "#c6a065", "#d4b175", "#e0c186", "#ead09b", "#f3dfb3"]


def spirit_sand() -> Image.Image:
    """Pale golden sand: soft wind ripples across the block, a few darker grains and a faint shimmer of bright and
    cyan grains. The ripples run one way, so the block is only ever turned half round (they stay parallel)."""
    ripple = np.sin(2 * math.pi * 3 * GRID_Y / N + 2.0 * noise(1360, (2.4, 3.0))) * 0.5 + 0.5
    v = 0.35 * emboss(ripple * 2) + 0.2 * ripple + 0.45 * noise(1361, 0.8) + 0.2 * noise(1362, 2.0)
    idx = levels(v, [4, 13, 30, 31, 16, 6])
    img = paint(idx, SAND)
    for x, y in ((3, 2), (11, 9)):
        put(img, x, y, "#fff6dc")
    put(img, 7, 13, "#d9fff3")
    for x, y in ((12, 4), (5, 7)):
        put(img, x, y, SAND[0])
    return img


LIB = ["#9c7646", "#ac8552", "#bb9460", "#c9a26e", "#d5b07d", "#e0bf8f", "#eacda2"]


def library_sandstone_side() -> Image.Image:
    """Smooth warm sandstone with fine sediment bands across the sides."""
    band = (np.sin(2 * math.pi * GRID_Y / N * 3 + 0.5) * 0.6 + np.sin(2 * math.pi * GRID_Y / N * 5 + 1.1) * 0.4)
    wob = noise(1370, (1.0, 3.0))
    v = 0.55 * band + 0.36 * (wob - 0.5) + 0.3 * noise(1371, (0.45, 2.4))
    idx = levels(v, [4, 12, 22, 26, 20, 11, 5])
    return paint(idx, LIB)


def library_sandstone_top() -> Image.Image:
    """The smooth top of the sandstone: a quiet mottling, nothing to repeat."""
    v = 0.6 * noise(1372, 1.7) + 0.4 * noise(1373, 0.6)
    idx = levels(v, [0, 6, 22, 38, 26, 8, 0])
    return paint(idx, LIB)


def library_bricks() -> Image.Image:
    """Neat sandstone bricks in a running bond: crisp lit edges, slightly different stones, thin dark joints."""
    h, joint, brick = bricks([(4, [3, 11]), (4, [7, 15]), (4, [3, 11]), (4, [7, 15])])
    tone = {b: t for b, t in zip(sorted(set(brick.flat)), np.random.default_rng(1380).normal(0, 0.1, 64))}
    face = np.vectorize(tone.get)(brick)
    v = 0.7 * emboss(h) + 0.6 * h + face + 0.15 * noise(1381, (0.5, 1.8))
    idx = levels(v, [9, 9, 18, 26, 22, 11, 5])
    idx[joint] = 0
    return paint(idx, LIB)


GOLD = ["#4a2c0c", "#6d4513", "#93621c", "#b98326", "#d8a536", "#efc759", "#fbe6a0"]
TEAL_GEM = ("#0f3d40", "#1f6b6b", "#5fc7bd", "#d9fff6")


def library_carved() -> Image.Image:
    """A carved sandstone medallion (an original geometric design): a raised frame, sunk corners, two lozenges cut
    one inside the other (each groove dark, its lower lip catching the light) and a small gold boss in the middle."""
    h = np.full((N, N), 0.85)
    for y in range(N):
        for x in range(N):
            edge = min(x, y, N - 1 - x, N - 1 - y)
            d = abs(x - 7.5) + abs(y - 7.5)
            if edge == 0:
                h[y, x] = 0.4
            elif edge == 1:
                h[y, x] = 1.0
            elif d >= 10:
                h[y, x] = 0.5  # the sunk corners
    v = 1.3 * emboss(h) + 0.75 * h + 0.1 * noise(1390, (0.5, 1.6))
    idx = levels(v, [8, 14, 22, 26, 18, 8, 4])
    groove = np.zeros((N, N), bool)
    for y in range(N):
        for x in range(N):
            d = abs(x - 7.5) + abs(y - 7.5)
            groove[y, x] = min(x, y, N - 1 - x, N - 1 - y) >= 2 and d in (3, 7)
    lip = shifted(groove, 1, 0) & ~groove
    idx[lip] = 5
    idx[groove] = 1
    img = paint(idx, LIB)
    for x, y, c in ((7, 7, GOLD[6]), (8, 7, GOLD[4]), (7, 8, GOLD[4]), (8, 8, GOLD[2])):
        put(img, x, y, c)
    return img


TILE_A = ["#0e2527", "#133133", "#193d3f", "#20494b", "#29575a", "#356a6b"]
TILE_B = ["#102c2d", "#16393a", "#1d4747", "#255555", "#2f6564", "#3c7976"]
GROUT = ("#7a603d", "#9c7f56", "#c9ab7c", "#e6cf9f")


def library_tiles() -> Image.Image:
    """The library's floor: glazed dark teal tiles in a two-tone check with sand-coloured joints and a small sand
    lozenge where four tiles meet."""
    img = Image.new("RGBA", (N, N))
    glaze = noise(1400, 1.4)
    for y in range(N):
        for x in range(N):
            tx, ty = x % 8, y % 8
            if tx == 0 or ty == 0:
                img.putpixel((x, y), hexc(GROUT[0] if (tx + ty) % 2 else GROUT[1]))
                continue
            ramp = TILE_A if ((x // 8) + (y // 8)) % 2 else TILE_B
            lvl = 2 + int(glaze[y, x] * 1.99)
            if tx == 1 or ty == 1:
                lvl = 4  # the glaze's lit top and left edges
            if tx == 7 or ty == 7:
                lvl = 1  # its shadowed bottom and right edges
            if tx == 1 and ty == 1:
                lvl = 5
            if 2 <= tx <= 4 and tx + ty in (5, 6):  # a soft streak of reflected light
                lvl = min(5, lvl + 1)
            img.putpixel((x, y), hexc(ramp[lvl]))
    for cx, cy in ((0, 0), (8, 8), (0, 8), (8, 0)):  # the lozenges where the joints cross
        put(img, cx, cy, GROUT[3])
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            put(img, cx + dx, cy + dy, GROUT[2])
    return img


def library_pillar_side() -> Image.Image:
    """A fluted sandstone column: two broad flutes, each a shaded left wall, a hollow and a lit right wall, between
    narrow lit fillets; a moulding on top and a drum joint below."""
    img = Image.new("RGBA", (N, N))
    grain = noise(1410, (3.0, 0.6))
    profile = (5, 4, 1, 2, 2, 3, 4, 5)  # across one flute (8 pixels)
    for y in range(N):
        for x in range(N):
            lvl = profile[x % 8]
            if grain[y, x] > 0.88:
                lvl = min(6, lvl + 1)
            elif grain[y, x] < 0.1:
                lvl = max(0, lvl - 1)
            if y == 0:
                lvl = 6 if x % 8 not in (2, 3) else 4
            elif y == 1:
                lvl = 2
            elif y == N - 1:
                lvl = 0
            img.putpixel((x, y), hexc(LIB[lvl]))
    return img


def library_pillar_top() -> Image.Image:
    """The column's end: a smooth round face with a raised rim, the scallops of the flutes round it, a rosette."""
    img = Image.new("RGBA", (N, N))
    soft = noise(1411, 1.5)
    for y in range(N):
        for x in range(N):
            r = math.hypot(x - 7.5, y - 7.5)
            a = math.atan2(y - 7.5, x - 7.5)
            lit = x + y < 15
            c = LIB[3] if soft[y, x] < 0.6 else LIB[4]
            if r >= 7.6:
                c = LIB[2]
            elif r > 6.0:
                c = LIB[1] if math.cos(8 * a) > 0.25 else (LIB[5] if lit else LIB[3])
            elif r > 5.0:
                c = LIB[5] if lit else LIB[2]
            elif r > 4.2:
                c = LIB[2] if lit else LIB[5]
            elif r < 1.2:
                c = LIB[6]
            elif r < 2.1:
                c = LIB[2] if lit else LIB[5]
            img.putpixel((x, y), hexc(c))
    return img


def library_gold() -> Image.Image:
    """Gilded trim: a beaded frame and a raised lozenge holding a teal gem, polished highlights on the lit sides."""
    h = np.full((N, N), 0.55)
    for y in range(N):
        for x in range(N):
            edge = min(x, y, N - 1 - x, N - 1 - y)
            d = abs(x - 7.5) + abs(y - 7.5)
            if edge == 0:
                h[y, x] = 0.3
            elif edge == 1:
                h[y, x] = 1.0 if (x + y) % 2 == 0 else 0.85  # beads
            elif edge == 2:
                h[y, x] = 0.45
            if d <= 6.2 and edge >= 3:
                h[y, x] = 0.95 - 0.06 * d
    v = 1.3 * emboss(h) + 0.7 * h + 0.08 * noise(1420, 0.8)
    idx = levels(v, [8, 12, 18, 22, 20, 13, 7])
    img = paint(idx, GOLD)
    for x, y, c in ((7, 6, TEAL_GEM[2]), (6, 7, TEAL_GEM[2]), (7, 7, TEAL_GEM[3]), (8, 7, TEAL_GEM[1]),
                    (7, 8, TEAL_GEM[1]), (8, 8, TEAL_GEM[0]), (8, 6, TEAL_GEM[1]), (6, 8, TEAL_GEM[1]),
                    (9, 7, GOLD[1]), (7, 9, GOLD[1]), (8, 9, GOLD[0]), (9, 8, GOLD[0])):
        put(img, x, y, c)
    for x, y in ((2, 2), (3, 2), (2, 3), (5, 5)):  # glints
        put(img, x, y, GOLD[6])
    return img


SEAL_STONE = ["#1b140d", "#251b12", "#302318", "#3c2c1e"]


def library_seal() -> Image.Image:
    """The guardian's seal over a doorway (decision 128): dark carved stone, a ring of gold glyph strokes round a
    staring owl's eye with a teal pupil, glowing (the block gives light)."""
    h = fbm(1460, (1.2, 1.0), (0.6, 0.5))
    idx = levels(0.6 * emboss(h) + 0.4 * h, [30, 34, 24, 12])
    img = paint(idx, SEAL_STONE)
    # the ring of glyphs: short strokes on a circle, every other one bent
    for k in range(12):
        a = k / 12 * 2 * math.pi
        x0, y0 = 7.5 + 6.2 * math.cos(a), 7.5 + 6.2 * math.sin(a)
        x1, y1 = 7.5 + 4.9 * math.cos(a + 0.12), 7.5 + 4.9 * math.sin(a + 0.12)
        for t in np.linspace(0, 1, 4):
            put(img, int(round(x0 + (x1 - x0) * t)), int(round(y0 + (y1 - y0) * t)), GOLD[5 if k % 2 else 4])
    # the eye: a lens of gold lids round a dark iris and a bright pupil
    for x in range(3, 13):
        lid = 2.6 * math.sin((x - 2.5) / 10 * math.pi)
        for sign in (-1, 1):
            put(img, x, int(round(7.5 + sign * lid)), GOLD[6] if abs(x - 7.5) < 3 else GOLD[5])
    for y in range(6, 10):
        for x in range(6, 10):
            if (x - 7.5) ** 2 + (y - 7.5) ** 2 <= 3.2:
                put(img, x, y, TEAL_GEM[1])
    for x, y, c in ((7, 7, TEAL_GEM[3]), (8, 7, TEAL_GEM[2]), (7, 8, TEAL_GEM[2]), (8, 8, TEAL_GEM[0])):
        put(img, x, y, c)
    return img


DARK_WOOD = ["#191310", "#241b16", "#30241d", "#3d2e24", "#4b392c", "#5b4636"]


def library_dark_wood() -> Image.Image:
    """Dark wood planks: four boards with their own grain, staggered end joints and pegs."""
    img = Image.new("RGBA", (N, N))
    grain = noise(1430, (0.45, 3.2))
    joints = [5, 12, 2, 9]  # each board's end joint
    for y in range(N):
        board, row = divmod(y, 4)
        for x in range(N):
            lvl = 2 + int(grain[y, x] * 2.99)
            if row == 0:
                lvl = min(5, lvl + 1)  # the board's lit top edge
            if row == 3:
                lvl = 0  # the gap under it
            if x == joints[board] and row != 3:
                lvl = 0
            elif x == (joints[board] + 1) % N and row != 3:
                lvl = min(5, lvl + 1)
            img.putpixel((x, y), hexc(DARK_WOOD[lvl]))
    for board, j in enumerate(joints):  # pegs beside the joints
        put(img, j - 2, board * 4 + 1, DARK_WOOD[0])
        put(img, j + 3, board * 4 + 1, DARK_WOOD[0])
    return img


SHELF_BACK = ("#070e0c", "#0c1714")
BOOKS = [  # (dark, mid, light) of the spines and scroll cases: greens, teals, a muted red, ochre, sage
    ("#16291f", "#23412f", "#33573f"),
    ("#123433", "#1d4c4a", "#2b6663"),
    ("#3b1714", "#5a2420", "#76352c"),
    ("#4a3818", "#6b5124", "#8d6c34"),
    ("#2a3a2a", "#3e5640", "#567356"),
]
SCROLL = ("#4f4733", "#776b4b", "#998b63", "#b6a87d")  # parchment in the shelf's shadow
TAG = ("#5a1611", "#a3342a")


def library_bookshelf() -> Image.Image:
    """Tall dark shelves: upright scroll cases and books above, a pile of rolled scrolls in the shadow below (some in
    coloured cases), red tags hanging from the boards."""
    img = Image.new("RGBA", (N, N))
    for y in range(N):
        for x in range(N):
            img.putpixel((x, y), hexc(SHELF_BACK[(x * 5 + y * 3) % 7 == 0]))
    for x in range(N):  # the boards: a lit edge on top, a shadow under
        put(img, x, 0, DARK_WOOD[3])
        put(img, x, 7, DARK_WOOD[4] if x % 8 else DARK_WOOD[2])
        put(img, x, 8, DARK_WOOD[1])
        put(img, x, 15, DARK_WOOD[1])
    x = 0
    for w, hgt, c in [(2, 6, 0), (1, 5, 3), (2, 6, 1), (1, 6, 4), (2, 4, 2), (1, 5, 0), (2, 6, 4), (1, 6, 1),
                      (2, 5, 3), (2, 6, 0)]:
        dark, mid, light = BOOKS[c]
        top = 7 - hgt
        for yy in range(top, 7):
            put(img, x, yy, light if (yy == top or w == 2) else mid)
            if w == 2:
                put(img, x + 1, yy, mid if yy == top else dark)
        if w == 2 and hgt >= 5:  # a pale label band
            put(img, x, top + 2, SCROLL[2])
            put(img, x + 1, top + 2, SCROLL[1])
        x += w
    # rolled scrolls piled on the lower shelf (rows 9..14): (first x, last x, top row, case colour or None)
    for x0, x1, y0, case in [(0, 3, 13, None), (5, 9, 13, 1), (11, 14, 13, None),
                             (2, 6, 11, 2), (8, 12, 11, None), (5, 9, 9, 4)]:
        for xx in range(x0, x1 + 1):
            if case is None:
                put(img, xx, y0, SCROLL[2] if xx < x1 else SCROLL[1])
                put(img, xx, y0 + 1, SCROLL[1] if xx < x1 else SCROLL[0])
            else:
                put(img, xx, y0, BOOKS[case][2] if xx < x1 else BOOKS[case][1])
                put(img, xx, y0 + 1, BOOKS[case][1] if xx < x1 else BOOKS[case][0])
        put(img, x0, y0, SCROLL[3])  # the rolled end, lit
        put(img, x0, y0 + 1, SCROLL[1])
    for tx, ty in ((5, 1), (1, 9), (14, 9)):  # red tags hanging from the boards
        put(img, tx, ty, TAG[1])
        put(img, tx, ty + 1, TAG[0])
    return img


LAMP_GLOW = ["#103a18", "#1b6a26", "#2fa338", "#5fd65a", "#a6f58e", "#e4ffd4", "#ffffff"]
LAMP_FRAME = ("#1c170d", "#3b3018", "#6a5626", "#a08540", "#d2b45e")


def library_lamp() -> Image.Image:
    """A green lamp: a dark gilt frame and two bars in front of glass that glows from a tall white-green core."""
    img = Image.new("RGBA", (N, N))
    for y in range(N):
        for x in range(N):
            edge = min(x, y, N - 1 - x, N - 1 - y)
            d = math.hypot((x - 7.5) / 0.8, (y - 7.5) / 1.25)
            if edge == 0:
                c = LAMP_FRAME[0]
            elif edge == 1:
                c = LAMP_FRAME[3] if (x == 1 or y == 1) else LAMP_FRAME[1]
            elif y in (2, 13):
                c = LAMP_FRAME[2] if y == 2 else LAMP_FRAME[1]  # the cap and the foot inside the frame
            else:
                c = LAMP_GLOW[max(1, 6 - int(max(0.0, d - 0.9) / 1.0))]
                if x in (4, 11):  # the bars in front of the glass
                    c = LAMP_FRAME[2] if x == 4 else LAMP_FRAME[1]
            img.putpixel((x, y), hexc(c))
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14), (4, 2), (11, 2)):  # rivets
        put(img, x, y, LAMP_FRAME[4])
    return img


# =============================================================================================== Koh's lair

KOH = ["#0f1217", "#161a21", "#1e232c", "#272d38", "#313845", "#3d4553", "#4a5363"]
SICK_MOSS = ("#46523f", "#5c6a52", "#7a8a68")


def koh_stone() -> Image.Image:
    """Very dark grey-blue cave stone: rough lumpy rock lit faintly from the top left, a few cracks, pale moss
    creeping out of them."""
    bump = fbm(1440, (1.8, 0.6), (0.8, 0.4))
    v = 1.5 * emboss(bump) + 0.55 * bump + 0.1 * noise(1442, 0.6)
    idx = levels(v, [7, 14, 25, 24, 16, 9, 5])
    cid, f1, f2 = cells(1441, 5, gap=6.0)
    crack = ((f2 - f1) < 0.5) & (noise(1443, 1.0) > 0.45)
    idx[crack] = 0
    lip = shifted(crack, 1, 1) & ~crack
    idx[lip] = np.maximum(idx[lip], 4)
    img = paint(idx, KOH)
    ys, xs = np.nonzero(crack)
    for k, (x, y) in enumerate(list(zip(xs, ys))[::7][:3]):  # moss creeping out of a few cracks
        put(img, x, y, SICK_MOSS[k % 2])
        put(img, x + 1, y, SICK_MOSS[2] if k == 0 else SICK_MOSS[0])
    return img


KOH_BARK = ["#120f0d", "#1d1915", "#29231e", "#362f28", "#443b33", "#544a3f", "#665b4e"]


def koh_bark_side() -> Image.Image:
    """Deeply furrowed dead bark, dark grey-brown: long plates that split and join between deep furrows, their left
    edges lit, their right edges falling into shadow, here and there a plate broken across."""
    cid, f1, f2 = cells(1450, 6, gap=2.4, sx=1.0, sy=0.17)
    edge = f2 - f1
    plate = np.clip(edge, 0, 1.6)
    tone = np.random.default_rng(1451).normal(0, 0.08, 64)[cid]
    h = plate + 0.15 * noise(1452, (2.5, 0.5))
    v = 1.1 * emboss(h) + 0.7 * h + tone + 0.12 * noise(1453, (2.0, 0.5))
    idx = levels(v, [6, 10, 17, 23, 21, 15, 8])
    furrow = edge < 0.42
    idx[furrow] = 0
    side = shifted(furrow, 1, 0) & ~furrow
    idx[side] = np.minimum(idx[side], 1)
    breaks = (noise(1454, (0.4, 1.2)) > 0.93) & ~furrow
    idx[breaks] = np.minimum(idx[breaks], 1)
    return paint(idx, KOH_BARK)


def koh_bark_top() -> Image.Image:
    """The cut end of the dead tree: pale grey-brown heartwood with dark rings, a thin split from the pith, bark."""
    img = Image.new("RGBA", (N, N))
    warp = noise(1455, 1.6)
    wood = ["#3f372e", "#544a3d", "#6a5f4f", "#7f7461", "#958a75"]
    for y in range(N):
        for x in range(N):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            r = (dx ** 2.6 + dy ** 2.6) ** (1 / 2.6) + 0.8 * (warp[y, x] - 0.5)
            edge = min(x, y, N - 1 - x, N - 1 - y)
            if edge == 0:
                c = KOH_BARK[1] if (x * 3 + y) % 4 else KOH_BARK[0]
            elif edge == 1:
                c = KOH_BARK[3] if (x + y) % 3 else KOH_BARK[2]
            elif r < 1.0:
                c = KOH_BARK[1]
            else:
                ring = (r - 1.0) % 1.6
                c = wood[1] if ring < 0.45 else wood[3 if r < 4.6 else 2]
                if 5.0 <= r < 5.8 and ring >= 0.45:
                    c = wood[4]
            img.putpixel((x, y), hexc(c))
    for x, y in ((9, 9), (10, 10), (11, 11)):  # a thin split from the pith
        put(img, x, y, wood[0])
    return img


ROOTS = [  # (start x, start y, run x, run y, wobble x, wobble y, phase, radius, height): curves that close round the torus
    (0.0, 2.0, 16, 16, 1.6, 1.0, 0.3, 1.8, 0.6),
    (4.0, 15.0, 16, -16, 1.2, 1.4, 1.9, 1.6, 0.9),
    (0.0, 9.0, 16, 0, 0.0, 1.8, 0.8, 1.2, 1.1),
    (11.0, 0.0, 0, 16, 1.5, 0.0, 2.6, 1.0, 0.7),
]
ROOT_WOOD = ["#0d0b0a", "#2a221c", "#3a3027", "#4b3f34", "#5e5143", "#726453", "#887965"]


def koh_roots() -> Image.Image:
    """Gnarled roots knotted together: thick and thin ones weaving over and under each other, swelling at knots, lit
    along their tops, with dark earth in the gaps."""
    h = np.full((N, N), -1.0)
    on = np.zeros((N, N), bool)
    t = np.linspace(0, 1, 400, endpoint=False)
    for i, (x0, y0, rx, ry, wx, wy, ph, rad, z) in enumerate(ROOTS):
        cx = x0 + rx * t + wx * np.sin(2 * math.pi * 2 * t + ph)
        cy = y0 + ry * t + wy * np.sin(2 * math.pi * 3 * t + ph * 1.7)
        r = rad * (1 + 0.28 * np.sin(2 * math.pi * 3 * t + ph * 2.3))  # knots
        zz = z + 0.55 * np.sin(2 * math.pi * 2 * t + ph * 3.1)  # weaving over and under
        d = np.hypot(torus_delta(GRID_X[..., None], cx), torus_delta(GRID_Y[..., None], cy)) / r
        k = np.argmin(d, axis=-1)
        dk = np.take_along_axis(d, k[..., None], -1)[..., 0]
        inside = dk < 1
        top = zz[k] + np.sqrt(np.clip(1 - dk ** 2, 0, 1))
        better = inside & (top > h)
        h[better] = top[better]
        on |= inside
    h[~on] = -0.8
    v = 1.0 * emboss(h) + 0.3 * h + 0.12 * noise(1460, (0.6, 1.4))
    idx = levels(v, [8, 14, 22, 22, 17, 11, 6])
    idx[~on] = 0
    edge = on & ~shifted(on, 1, 1)  # the lower-right rim of a root, against the earth
    idx[edge] = np.minimum(idx[edge], 2)
    img = paint(idx, ROOT_WOOD)
    for x, y in ((6, 2), (13, 10)):
        put(img, x, y, SICK_MOSS[2])
        put(img, x + 1, y, SICK_MOSS[1])
    return img


PALE_MOSS = ["#575d4a", "#6c735d", "#828a71", "#99a186", "#b0b79b", "#c7ccb1"]


def pale_moss() -> Image.Image:
    """Sickly pale moss in soft lumps with dark hollows between, fibrous, a few dark spore dots and pale tips."""
    cid, f1, f2 = cells(1470, 12, gap=3.0)
    lump = np.clip(f2 - f1, 0, 2.0)
    v = 0.85 * emboss(lump) + 0.4 * noise(1471, (0.5, 0.9)) + 0.25 * lump
    idx = levels(v, [6, 13, 25, 27, 19, 10])
    hollow = (f2 - f1) < 0.35
    idx[hollow] = np.minimum(idx[hollow], 1)
    img = paint(idx, PALE_MOSS)
    for x, y in ((3, 6), (10, 2), (13, 9), (7, 13)):
        put(img, x, y, "#454a39")
    for x, y in ((6, 4), (12, 12), (1, 1)):
        put(img, x, y, "#dde1c9")
    return img


# =============================================================================================== plants (cross models)

def spirit_lily() -> Image.Image:
    """A glowing white-blue lily on a slim stem, petal tips curled out, a cyan heart and pale stamens."""
    return sprite([
        "................",
        "......y..y......",
        ".w.....cc.....w.",
        ".Pw..wPccPw..wP.",
        "..Pw.wPccPw.wP..",
        "..pPwPcWWcPwPp..",
        "...pPwcWWcwPp...",
        "....pPwccwPp....",
        ".....qpPPpq.....",
        "......qSsq......",
        ".......Ss.......",
        "..ll...Ss...ll..",
        "...lL..sS..Ll...",
        "....dlLSsLld....",
        "......dSsd......",
        ".......Ss.......",
    ], {"W": "#ffffff", "w": "#e6f5ff", "P": "#b4dcff", "p": "#7fb4ec", "q": "#5a86cf", "c": "#8ff3ff",
        "y": "#f2ffd6", "S": "#5fae95", "s": "#3d7d6c", "L": "#6fc2a2", "l": "#3f8a73", "d": "#2c6455"})


GHOST = ["#557a7e", "#78a0a4", "#9cc4c4", "#c2e2de", "#e4f8f4", "#ffffff"]


def ghost_grass() -> Image.Image:
    """Tall pale grass that looks see-through: slim blades fading from a soft foot to glowing tips, the ones behind
    a shade darker."""
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    blades = [  # (foot, bend, tip, behind)
        ((3, 15), (3, 9), (1, 4), True),
        ((12, 15), (12, 9), (14, 5), True),
        ((7, 15), (6, 8), (5, 2), False),
        ((8, 15), (9, 7), (10, 0), False),
        ((10, 15), (11, 11), (13, 8), False),
        ((5, 15), (4, 12), (2, 10), False),
        ((9, 15), (8, 10), (7, 6), True),
    ]
    for foot, bend, tip, behind in blades:
        pts = curve(foot, bend, tip)
        for i, (x, y) in enumerate(pts):
            f = i / max(1, len(pts) - 1)
            lvl = min(5, 1 + int(f * 4.6))
            if behind:
                lvl -= 1
            put(img, x, y, GHOST[lvl])
    return img


def wisp_cap() -> Image.Image:
    """A cluster of glowing mushrooms: a big teal cap with bright spots, a small one and a tiny one, pale stems."""
    return sprite([
        "................",
        "................",
        "................",
        "................",
        ".....mMMm.......",
        "...mMoMMmm......",
        "..mMMMmmoKm.....",
        "..KmmoKmmKKk....",
        "..kKKKKKKKkk....",
        "...gggggggg.mMm.",
        "......tTu..mmoKk",
        "......tTu..kggkk",
        ".mMm..tTu...tu..",
        "mmoKk.tTu...tu..",
        ".kgk.tTTu...Tu..",
        "..tu.tTTuu.tTTu.",
    ], {"k": "#1f6f7d", "K": "#33a3ad", "m": "#6fdcd8", "M": "#b9fff4", "o": "#f4fffd", "g": "#1a4f5c",
        "t": "#e3e9ee", "T": "#b9c3cc", "u": "#8a96a3"})


REED = ["#3a3531", "#55504a", "#726a63", "#8f877e", "#aaa298"]
SEED_HEAD = ("#3f342e", "#5e4d42", "#7a6656")


def soul_reed() -> Image.Image:
    """Dead grey reeds of the fog valley: straight thin stalks with darker joints, two withered seed heads, one
    stalk broken over, a curled dead leaf."""
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    stalks = [((4, 15), (4, 8), (3, 2)), ((10, 15), (10, 9), (11, 3)), ((12, 15), (13, 12), (13, 8)),
              ((2, 15), (2, 12), (1, 7))]
    for foot, bend, tip in stalks:
        pts = curve(foot, bend, tip)
        for i, (x, y) in enumerate(pts):
            c = REED[3] if i % 2 else REED[2]
            if i % 4 == 3:
                c = REED[1]  # a joint
            if i == len(pts) - 1:
                c = REED[4]
            put(img, x, y, c)
    broken = curve((7, 15), (7, 7), (7, 5)) + curve((7, 5), (9, 3), (11, 6))[1:]
    for i, (x, y) in enumerate(broken):
        put(img, x, y, REED[3] if i < 10 else REED[2] if i % 2 else REED[1])
    for (x, y), rows in (((3, 1), 4), ((11, 2), 4)):  # withered seed heads
        for k in range(rows):
            put(img, x, y + k, SEED_HEAD[1] if k else SEED_HEAD[2])
            put(img, x + 1, y + k, SEED_HEAD[0])
    for x, y in curve((5, 14), (7, 11), (8, 10)):  # a curled dead leaf
        put(img, x, y, REED[2])
    return img


# =============================================================================================== write


# =============================================================================================== decision 129: the new lands

MUD = ["#1c2a2c", "#243638", "#2d4346", "#375253", "#436262", "#557575"]
BLOSSOM = ["#7a4a74", "#965c8c", "#b273a6", "#cc8fbe", "#e2acd4", "#f2cbe6", "#fde6f4"]
ELDER_BARK = ["#1f3236", "#2a4147", "#365157", "#436167", "#527379", "#66888c"]
ELDER_LEAF = ["#1d4f4e", "#256260", "#2f7671", "#3b8b82", "#4ba094", "#62b6a6", "#86ccbc"]
GLOW = ("#d6fff6", "#8ff0e0")


def spirit_mud() -> Image.Image:
    """Wet dark teal mud of the Lantern Marsh: soft swells, darker hollows where water stands, a few glossy glints."""
    smooth = noise(1501, 1.8)
    v = 0.35 * emboss(smooth * 2.0) + 0.7 * smooth + 0.15 * noise(1502, 0.9)
    idx = levels(v, [10, 22, 30, 22, 11, 5])
    wet = noise(1503, 2.2)
    idx[wet < np.quantile(wet, 0.14)] = 0  # standing water in the hollows
    img = paint(idx, MUD)
    for x, y in ((4, 3), (11, 8), (6, 13), (14, 1)):
        put(img, x, y, "#7ea6a2")  # glints on the wet surface
    return img


def _blossom_top(seed: int) -> Image.Image:
    """The turf's moss, but gone pink: soft clumps of blossom moss with fallen petals and a few teal shoots."""
    idx, _lav = _turf(seed)
    img = paint(idx, BLOSSOM)
    rnd = np.random.default_rng(seed + 9)
    for _ in range(7):  # fallen petals: two pixels, a pale one lit from the top left
        x, y = int(rnd.integers(0, N - 1)), int(rnd.integers(0, N))
        put(img, x, y, BLOSSOM[6])
        put(img, x + 1, y, BLOSSOM[4])
    for x, y in ((2, 9), (9, 3), (13, 11)):
        put(img, x, y, TURF_TEAL[4])
        put(img, x, y + 1, TURF_TEAL[2])
    return img


def blossom_turf_top() -> Image.Image:
    """Blossom turf, top: pink-lavender moss with fallen petals and a few teal shoots."""
    return _blossom_top(1510)


def blossom_turf_side() -> Image.Image:
    """Loam under a lip of blossom moss hanging down in uneven drips."""
    img = spirit_loam()
    top = _blossom_top(1511)
    depth = [3, 3, 4, 5, 4, 3, 2, 3, 4, 6, 5, 3, 3, 4, 3, 2]
    for x in range(N):
        d = depth[x]
        for y in range(d):
            img.putpixel((x, y), top.getpixel((x, y)))
        put(img, x, d - 1, BLOSSOM[1])
        put(img, x, d, LOAM[0] if x % 3 else LOAM[1])
        put(img, x, 0, BLOSSOM[5])
    return img


def elder_log_side() -> Image.Image:
    """Elder bark: deep vertical furrows in teal-grey bark, faint glowing lines in the deepest cracks."""
    yy, xx = np.mgrid[0:N, 0:N]
    wave = np.sin((xx + 1.3 * np.sin(yy * 2 * math.pi / N * 2 + 0.7)) * 2 * math.pi / 5.33)
    v = 0.7 * wave + 0.35 * noise(1520, (2.2, 0.6)) + 0.15 * noise(1521, 1.0)
    idx = levels(v, [8, 18, 28, 26, 14, 6])
    img = paint(idx, ELDER_BARK)
    crack = wave < -0.92
    for y in range(N):
        for x in range(N):
            if crack[y, x] and (x * 7 + y * 3) % 11 == 0:
                put(img, x, y, "#5fd6c6")  # the wood's glow showing through
    return img


def elder_log_top() -> Image.Image:
    """Elder wood, cut end: pale rings round a glowing core, the furrowed bark round the edge."""
    yy, xx = np.mgrid[0:N, 0:N]
    r = np.hypot(xx - 7.5, yy - 7.5) + 0.6 * noise(1522, 1.2)
    img = Image.new("RGBA", (N, N))
    ring = ["#7fa7a2", "#93bbb4", "#a8cec6", "#93bbb4"]
    for y in range(N):
        for x in range(N):
            if r[y, x] > 7.2:
                c = ELDER_BARK[1 + (x + y) % 3]
            elif r[y, x] < 1.6:
                c = GLOW[1] if r[y, x] > 0.8 else GLOW[0]
            else:
                c = ring[int(r[y, x] * 1.3) % 4]
            put(img, x, y, c)
    return img


def _leaves(seed: int, ramp: list[str], specks, holes: float) -> Image.Image:
    """Leaves in small clumps lit from the top left, with holes to see through (cut out) and bright specks."""
    cid, f1, f2 = cells(seed, 18, gap=1.6)
    clump = np.clip(f2 - f1, 0, 1.5)
    v = 0.6 * emboss(clump) + 0.4 * clump + 0.3 * noise(seed + 1, 0.8)
    idx = levels(v, [6, 12, 20, 24, 20, 12, 6])
    img = paint(idx, ramp)
    gap = (f2 - f1) < holes
    a = np.array(img)
    a[gap, 3] = 0
    img = Image.fromarray(a, "RGBA")
    rnd = np.random.default_rng(seed + 2)
    for _ in range(5):
        x, y = int(rnd.integers(0, N)), int(rnd.integers(0, N))
        if not gap[y, x]:
            put(img, x, y, specks[int(rnd.integers(0, len(specks)))])
    return img


def elder_leaves() -> Image.Image:
    """Elder leaves: dense teal clumps with gaps, specked with glowing cyan buds."""
    return _leaves(1530, ELDER_LEAF, GLOW, 0.22)


def blossom_leaves() -> Image.Image:
    """Blossom leaves: pink and lavender flowers crowded together, a few pale centres."""
    return _leaves(1540, BLOSSOM, ("#fff4fb", "#ffe0f0", "#a8decf"), 0.2)


def elder_vine() -> Image.Image:
    """Three strands of vine hanging down, with glowing cyan beads along them (cross plant)."""
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    for x0, ph, bead in ((3, 0.0, 4), (8, 1.7, 9), (12, 3.1, 2)):
        for y in range(N):
            x = int(round(x0 + 0.8 * math.sin(y * 0.55 + ph)))
            put(img, x, y, ELDER_LEAF[2] if y % 3 else ELDER_LEAF[4])
            if y % 4 == 1:
                put(img, x + 1, y, ELDER_LEAF[1])  # a small leaf
        for y in (bead, bead + 6):
            if y < N:
                x = int(round(x0 + 0.8 * math.sin(y * 0.55 + ph)))
                put(img, x, y, GLOW[0])
                put(img, x - 1, y, GLOW[1])
    return img


def lantern_reed() -> Image.Image:
    """Slim reeds, the tallest carrying a glowing bulb like a paper lantern, warm gold at its heart (cross plant)."""
    return sprite([
        "......lLl.......",
        ".....lYYYl......",
        ".....LYWYL......",
        ".....lYYYl......",
        "......lLl.......",
        ".......s........",
        "..r....s....r...",
        "..r....s...r....",
        "...r...s...r....",
        "...r..ss..r.....",
        "...r..s...r..r..",
        "....r.s..r..r...",
        "....r.s..r..r...",
        "....rss.r..r....",
        ".....sR.r.r.....",
        ".....RsRRr......",
    ], {"W": "#fffbe0", "Y": "#ffd77a", "L": "#e8a64a", "l": "#9fe8dc", "s": "#4f9a86", "r": "#3f7d6d", "R": "#2d5e52"})


def moon_lotus() -> Image.Image:
    """A round pad with a notch, seen from above, and a pale glowing flower in its middle."""
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    for y in range(N):
        for x in range(N):
            dx, dy = x - 7.5, y - 7.5
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            if r > 7.4 or (abs(ang - 0.9) < 0.22 and r > 1.5):
                continue  # outside the pad, or its notch
            vein = abs(math.sin(ang * 6)) < 0.18
            c = ["#2f6d5d", "#3c8270", "#4c9682", "#5ea993"][min(3, int(r / 2.2))] if not vein else "#6fbea4"
            put(img, x, y, c)
    flower = {(7, 7): "#ffffff", (8, 7): "#f2f8ff", (7, 8): "#f2f8ff", (8, 8): "#e0f0ff",
              (6, 7): "#cfe4ff", (9, 8): "#cfe4ff", (7, 6): "#cfe4ff", (8, 9): "#cfe4ff",
              (6, 6): "#a8c8f8", (9, 6): "#a8c8f8", (6, 9): "#a8c8f8", (9, 9): "#a8c8f8",
              (5, 7): "#8fb0ec", (10, 8): "#8fb0ec", (7, 5): "#8fb0ec", (8, 10): "#8fb0ec"}
    for (x, y), c in flower.items():
        put(img, x, y, c)
    return img


BLOCK_TEXTURES = {
    "spirit_turf_top": (spirit_turf_top, "spirit turf, top: teal and lavender moss with glowing specks"),
    "spirit_turf_side": (spirit_turf_side, "spirit turf, side: loam under a lip of moss"),
    "spirit_loam": (spirit_loam, "spirit loam, soft dark violet-brown soil"),
    "wild_stone": (wild_stone, "wild stone, the pale lavender-grey main stone of the spirit wilds"),
    "wild_stone_bricks": (wild_stone_bricks, "weathered wild stone bricks of the ruins"),
    "chiseled_wild_stone": (chiseled_wild_stone, "chiselled wild stone panel (ring and diamond)"),
    "ashen_stone": (ashen_stone, "ashen stone, the cracked dusty floor of the Fog of Lost Souls"),
    "soul_ash": (soul_ash, "soul ash, pale grey ash ground"),
    "horn_stone_side": (horn_stone_side, "horn stone, side: rust-brown ridges round the axis"),
    "horn_stone_top": (horn_stone_top, "horn stone, end: growth layers round a dark core"),
    "spirit_sand": (spirit_sand, "spirit sand, pale golden with a faint shimmer"),
    "library_sandstone": (library_sandstone_side, "library sandstone, side: fine bands"),
    "library_sandstone_top": (library_sandstone_top, "library sandstone, smooth top and bottom"),
    "library_bricks": (library_bricks, "library sandstone bricks"),
    "library_carved": (library_carved, "carved library sandstone: eight-pointed star with a gold boss"),
    "library_tiles": (library_tiles, "library floor tiles: dark teal check with sand joints"),
    "library_pillar_side": (library_pillar_side, "fluted library pillar, side"),
    "library_pillar_top": (library_pillar_top, "library pillar, end"),
    "library_gold": (library_gold, "gilded library trim with a teal gem"),
    "library_dark_wood": (library_dark_wood, "dark library wood planks"),
    "library_seal": (library_seal, "the guardian's glowing seal over a doorway: gold glyphs round an owl's eye"),
    "library_bookshelf": (library_bookshelf, "library shelf of scroll cases, books and scrolls (side)"),
    "library_lamp": (library_lamp, "green library lamp (light 14)"),
    "koh_stone": (koh_stone, "Koh's cave stone, very dark grey-blue with faint moss"),
    "koh_bark_side": (koh_bark_side, "furrowed dead bark of Koh's tree, side"),
    "koh_bark_top": (koh_bark_top, "Koh's tree, cut end with rings"),
    "koh_roots": (koh_roots, "gnarled roots of Koh's tree"),
    "pale_moss": (pale_moss, "sickly pale moss of Koh's lair"),
    "spirit_lily": (spirit_lily, "spirit lily, glowing white-blue flower (cross plant)"),
    "ghost_grass": (ghost_grass, "ghost grass, tall pale grass (cross plant)"),
    "wisp_cap": (wisp_cap, "wisp cap, glowing mushrooms (cross plant)"),
    "soul_reed": (soul_reed, "soul reed, dead grey reeds of the fog valley (cross plant)"),
    # decision 129: the Lantern Marsh, the Elder Grove and the Petal Drifts
    "spirit_mud": (spirit_mud, "spirit mud, wet dark teal mud of the Lantern Marsh"),
    "blossom_turf_top": (blossom_turf_top, "blossom turf, top: pink moss with fallen petals"),
    "blossom_turf_side": (blossom_turf_side, "blossom turf, side: loam under a lip of blossom moss"),
    "elder_log_side": (elder_log_side, "elder wood, side: furrowed teal bark with glowing cracks"),
    "elder_log_top": (elder_log_top, "elder wood, cut end: pale rings round a glowing core"),
    "elder_leaves": (elder_leaves, "elder leaves: teal clumps with glowing buds (cut out)"),
    "blossom_leaves": (blossom_leaves, "blossom leaves: pink and lavender flowers (cut out)"),
    "elder_vine": (elder_vine, "elder vine: hanging strands with glowing beads (cross plant)"),
    "lantern_reed": (lantern_reed, "lantern reed: reeds with a glowing lantern bulb (cross plant)"),
    "moon_lotus": (moon_lotus, "moon lotus: a pad with a pale glowing flower, seen from above"),
}


def generate(tex: Path, register) -> None:
    for name, (fn, desc) in BLOCK_TEXTURES.items():
        img = fn()
        assert img.size == (N, N), name
        path = tex / f"block/{name}.png"
        save(img, path)
        register(path, "Blocks", f"16x16 {desc} (spirit wilds, decision 128)")
