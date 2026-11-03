"""Original 16x16 block textures in the Minecraft style for the trailer world.

All pixel art here is drawn by code (palettes + seeded noise), not copied from the game. Run with any Python that has
Pillow and numpy; writes trailer/textures/*.png. build_trailer.py calls make_all() itself.
"""
from __future__ import annotations

import math
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "textures"
N = 16


def hexc(h: str) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def rng(seed: int) -> np.random.Generator:
    return np.random.default_rng(seed)


def smooth_noise(r: np.random.Generator, n: int = N, cell: int = 4, wrap: bool = True) -> np.ndarray:
    """Tileable value noise in 0..1."""
    g = r.random((n // cell + 1, n // cell + 1))
    if wrap:
        g[-1, :] = g[0, :]
        g[:, -1] = g[:, 0]
    out = np.zeros((n, n))
    for y in range(n):
        for x in range(n):
            fx, fy = x / cell, y / cell
            x0, y0 = int(fx), int(fy)
            tx, ty = fx - x0, fy - y0
            tx = tx * tx * (3 - 2 * tx)
            ty = ty * ty * (3 - 2 * ty)
            a = g[y0, x0] * (1 - tx) + g[y0, x0 + 1] * tx
            b = g[y0 + 1, x0] * (1 - tx) + g[y0 + 1, x0 + 1] * tx
            out[y, x] = a * (1 - ty) + b * ty
    return out


def palette_map(v: np.ndarray, pal: list[str], r: np.random.Generator, jitter: float = 0.18) -> np.ndarray:
    """Map 0..1 values to a palette (dark → light) with per-pixel jitter so it reads as pixel art."""
    cols = [hexc(p) for p in pal]
    k = len(cols)
    img = np.zeros((v.shape[0], v.shape[1], 4), np.uint8)
    vv = np.clip(v + (r.random(v.shape) - 0.5) * jitter, 0, 0.999)
    idx = (vv * k).astype(int)
    for y in range(v.shape[0]):
        for x in range(v.shape[1]):
            img[y, x] = cols[idx[y, x]]
    return img


def save(img: np.ndarray, name: str) -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    Image.fromarray(img.astype(np.uint8), "RGBA").save(OUT / f"{name}.png")


# ------------------------------------------------------------------------------------------------ ground

DIRT = ["#5E412B", "#6F4D33", "#7C573A", "#896246", "#987052"]
GRASS = ["#3F7A27", "#4B8A2E", "#579A35", "#64A83E", "#72B548"]
PATH = ["#7A5E34", "#87693C", "#947546", "#A08250", "#AD905D"]


def dirt(seed: int = 1) -> np.ndarray:
    r = rng(seed)
    v = smooth_noise(r, cell=4) * 0.6 + r.random((N, N)) * 0.4
    img = palette_map(v, DIRT, r, 0.25)
    # a few pebbles
    for _ in range(5):
        x, y = r.integers(0, N, 2)
        img[y, x] = hexc("#A58566")
        img[(y + 1) % N, x] = hexc("#5A3E28")
    return img


def grass_top(seed: int = 2) -> np.ndarray:
    r = rng(seed)
    v = smooth_noise(r, cell=4) * 0.5 + r.random((N, N)) * 0.5
    img = palette_map(v, GRASS, r, 0.3)
    return img


def grass_side(seed: int = 3) -> np.ndarray:
    img = dirt(seed)
    r = rng(seed + 100)
    top = grass_top(seed + 7)
    for x in range(N):
        depth = 2 + int(r.integers(0, 3)) + (1 if r.random() < 0.25 else 0)
        for y in range(depth):
            img[y, x] = top[y, x]
        # shadowed lip under the grass
        if depth < N:
            c = img[depth, x].astype(int)
            img[depth, x] = np.clip(c * 0.82, 0, 255).astype(np.uint8)
            img[depth, x, 3] = 255
    return img


def path_top(seed: int = 4) -> np.ndarray:
    r = rng(seed)
    v = smooth_noise(r, cell=8) * 0.35 + r.random((N, N)) * 0.65
    # faint ruts along the path direction
    for y in range(N):
        v[y, :] += 0.12 * math.sin(y * 0.9 + 1.3)
    img = palette_map(np.clip(v, 0, 1), PATH, r, 0.2)
    return img


def path_side(seed: int = 5) -> np.ndarray:
    img = dirt(seed)
    top = path_top(seed + 3)
    img[0, :] = top[0, :]
    img[1, :] = np.where(rng(seed).random((N, 1)) < 0.5, top[1, :], img[1, :])
    return img


def coarse_dirt(seed: int = 6) -> np.ndarray:
    img = dirt(seed)
    r = rng(seed)
    for _ in range(26):
        x, y = r.integers(0, N, 2)
        img[y, x] = hexc(["#6E6A66", "#85807A", "#5B5753", "#4D3A2A"][r.integers(0, 4)])
    return img


def sand(seed: int = 7) -> np.ndarray:
    r = rng(seed)
    v = r.random((N, N)) * 0.7 + smooth_noise(r, cell=8) * 0.3
    return palette_map(v, ["#C9B98A", "#D3C496", "#DBCDA0", "#E2D6AB"], r, 0.2)


def clay(seed: int = 8) -> np.ndarray:
    r = rng(seed)
    v = r.random((N, N)) * 0.5 + smooth_noise(r, cell=4) * 0.5
    return palette_map(v, ["#8F95A3", "#9AA0AE", "#A4AAB7", "#AEB3BF"], r, 0.15)


# ------------------------------------------------------------------------------------------------ stone

STONE = ["#5F5F5F", "#6C6C6C", "#777777", "#818181", "#8C8C8C", "#979797"]


def stone(seed: int = 10) -> np.ndarray:
    r = rng(seed)
    v = smooth_noise(r, cell=4) * 0.55 + r.random((N, N)) * 0.45
    img = palette_map(v, STONE, r, 0.2)
    # short darker streaks
    for _ in range(6):
        x, y = r.integers(0, N, 2)
        ln = r.integers(2, 5)
        for i in range(ln):
            img[y, (x + i) % N] = hexc("#5A5A5A")
    return img


def cobblestone(seed: int = 11, moss: bool = False) -> np.ndarray:
    r = rng(seed)
    pts = r.random((9, 2)) * N
    img = np.zeros((N, N, 4), np.uint8)
    tones = [r.choice(["#7E7E7E", "#8A8A8A", "#969696", "#737373", "#A2A2A2"]) for _ in pts]
    for y in range(N):
        for x in range(N):
            d = []
            for (px, py) in pts:
                dx = min(abs(x - px), N - abs(x - px))
                dy = min(abs(y - py), N - abs(y - py))
                d.append(dx * dx + dy * dy)
            o = np.argsort(d)
            edge = math.sqrt(d[o[1]]) - math.sqrt(d[o[0]])
            if edge < 1.0:
                c = hexc("#4C4C4C")
            else:
                c = hexc(tones[o[0]])
                # light from the upper left
                py_ = pts[o[0]][1]
                if y < py_ - 1.5:
                    c = tuple(min(255, v + 18) for v in c[:3]) + (255,)
                elif y > py_ + 2:
                    c = tuple(max(0, v - 16) for v in c[:3]) + (255,)
            img[y, x] = c
    if moss:
        mv = smooth_noise(rng(seed + 5), cell=4)
        for y in range(N):
            for x in range(N):
                if mv[y, x] > 0.52 + r.random() * 0.15:
                    img[y, x] = hexc(r.choice(["#4E6B2C", "#5B7A33", "#66883A", "#43602A"]))
    return img


# ------------------------------------------------------------------------------------------------ wood

def log_side(seed: int, pal: list[str]) -> np.ndarray:
    r = rng(seed)
    img = np.zeros((N, N, 4), np.uint8)
    colv = r.random(N)
    for x in range(N):
        base = colv[x]
        for y in range(N):
            v = base * 0.6 + 0.4 * r.random()
            # bark ridges every few columns
            if x % 4 == 0:
                v *= 0.45
            img[y, x] = hexc(pal[min(len(pal) - 1, int(v * len(pal)))])
    return img


def oak_log_side() -> np.ndarray:
    return log_side(20, ["#3F2F1B", "#4E3B22", "#5B4529", "#685032", "#77603C"])


def log_top(seed: int, bark: str, rings: list[str]) -> np.ndarray:
    img = np.zeros((N, N, 4), np.uint8)
    r = rng(seed)
    for y in range(N):
        for x in range(N):
            if x in (0, N - 1) or y in (0, N - 1):
                img[y, x] = hexc(bark)
                continue
            d = max(abs(x - 7.5), abs(y - 7.5))
            ring = int(d) % 3
            img[y, x] = hexc(rings[ring])
            if r.random() < 0.08:
                img[y, x] = hexc(rings[(ring + 1) % 3])
    return img


def oak_log_top() -> np.ndarray:
    return log_top(21, "#4E3B22", ["#A9874F", "#B9975D", "#9A7A46"])


def birch_log_side() -> np.ndarray:
    r = rng(22)
    img = np.zeros((N, N, 4), np.uint8)
    for y in range(N):
        for x in range(N):
            img[y, x] = hexc(["#D9D7CF", "#E4E2DB", "#EEEDE7", "#CFCDC4"][r.integers(0, 4)])
    # dark lenticels: short horizontal dashes
    for _ in range(9):
        x, y = r.integers(0, N, 2)
        ln = int(r.integers(2, 6))
        for i in range(ln):
            img[y, (x + i) % N] = hexc(["#2E2E2B", "#45443F"][r.integers(0, 2)])
        if r.random() < 0.5:
            img[(y + 1) % N, (x + 1) % N] = hexc("#5E5D57")
    return img


def birch_log_top() -> np.ndarray:
    return log_top(23, "#D9D7CF", ["#C8B57F", "#D6C48F", "#BBA772"])


def leaves(seed: int, pal: list[str], holes: float = 0.2) -> np.ndarray:
    r = rng(seed)
    v = smooth_noise(r, cell=4) * 0.5 + r.random((N, N)) * 0.5
    img = palette_map(v, pal, r, 0.35)
    hv = smooth_noise(rng(seed + 9), cell=2) * 0.5 + r.random((N, N)) * 0.5
    img[hv < holes, 3] = 0
    # highlights on leaf tips (upper-left lit)
    for y in range(1, N):
        for x in range(1, N):
            if img[y, x, 3] and not img[y - 1, x, 3]:
                c = img[y, x, :3].astype(int)
                img[y, x, :3] = np.clip(c * 1.15 + 6, 0, 255)
    return img


OAK_LEAVES = ["#2B5F18", "#36721F", "#418427", "#4D932E", "#5AA236"]
BIRCH_LEAVES = ["#4E7A2E", "#5D8C38", "#6C9C42", "#7BAA4D", "#8AB858"]


# ------------------------------------------------------------------------------------------------ plants (cutout)

def short_grass(seed: int = 30) -> np.ndarray:
    r = rng(seed)
    img = np.zeros((N, N, 4), np.uint8)
    for b in range(9):
        x = int(r.integers(1, 15))
        h = int(r.integers(5, 15))
        lean = r.uniform(-0.35, 0.35)
        for i in range(h):
            xx = int(round(x + lean * i))
            if 0 <= xx < N:
                t = i / h
                img[N - 1 - i, xx] = hexc(GRASS[min(4, int(t * 4.5))])
    return img


def fern(seed: int = 31) -> np.ndarray:
    r = rng(seed)
    img = np.zeros((N, N, 4), np.uint8)
    for stem_x, lean in ((5, -0.45), (8, 0.0), (11, 0.45)):
        h = int(r.integers(9, 15))
        for i in range(h):
            x = int(round(stem_x + lean * i))
            y = N - 1 - i
            if 0 <= x < N:
                img[y, x] = hexc("#3E7525")
                if i > 2 and i % 2 == 0:
                    for dx in (-1, 1):
                        if 0 <= x + dx < N:
                            img[y, x + dx] = hexc("#4F8E2E" if r.random() < 0.6 else "#5FA038")
    return img


def flower(seed: int, petal: list[str], center: str | None, tall: int = 10) -> np.ndarray:
    r = rng(seed)
    img = np.zeros((N, N, 4), np.uint8)
    for i in range(tall):
        img[N - 1 - i, 7] = hexc("#3F7A27" if i % 3 else "#4B8A2E")
    img[N - 4, 8] = hexc("#4B8A2E")
    img[N - 5, 6] = hexc("#4B8A2E")
    cy = N - 1 - tall
    for dy in range(-2, 2):
        for dx in range(-2, 3):
            if abs(dx) + abs(dy) <= 2:
                img[cy + dy, 7 + dx] = hexc(petal[(dx + dy) % len(petal)])
    if center:
        img[cy, 7] = hexc(center)
        img[cy - 1, 7] = hexc(center)
    return img


def tall_grass_flowers() -> dict[str, np.ndarray]:
    return {
        "poppy": flower(40, ["#C8241C", "#E0372B", "#A81A14"], "#2B2B12", 9),
        "dandelion": flower(41, ["#F2D22E", "#E8BE22", "#FFE45A"], "#C99A12", 8),
        "daisy": flower(42, ["#F2F2EC", "#E3E3DA", "#FFFFFF"], "#E8C12A", 9),
        "cornflower": flower(43, ["#4D6FE0", "#3A58C8", "#6A88F0"], "#2A3A90", 9),
        "allium": flower(44, ["#B565D8", "#9C4FC4", "#C985E6"], "#7A3AA0", 11),
    }


# ------------------------------------------------------------------------------------------------ misc

def water(seed: int = 50) -> np.ndarray:
    r = rng(seed)
    img = np.zeros((N, N, 4), np.uint8)
    for y in range(N):
        for x in range(N):
            v = 0.5 + 0.25 * math.sin((x + y * 0.5) * 0.8) + 0.25 * r.random()
            img[y, x] = hexc(["#2A55B8", "#3263C7", "#3B6FD3", "#4A7FDD"][min(3, int(v * 4))])
    return img


def ice(seed: int = 51) -> np.ndarray:
    r = rng(seed)
    v = smooth_noise(r, cell=4) * 0.6 + r.random((N, N)) * 0.4
    img = palette_map(v, ["#7FA9E8", "#8DB5EE", "#9CC1F3", "#ADCDF7", "#BFD9FA"], r, 0.2)
    for _ in range(3):
        x, y = r.integers(0, N, 2)
        for i in range(int(r.integers(3, 7))):
            xx, yy = (x + i) % N, (y + (i // 2)) % N
            img[yy, xx] = hexc("#E8F2FF")
    return img


def mossy_stone(seed: int = 12) -> np.ndarray:
    return cobblestone(seed, moss=True)


def make_all() -> dict[str, Path]:
    tex = {
        "dirt": dirt(),
        "grass_top": grass_top(),
        "grass_side": grass_side(),
        "path_top": path_top(),
        "path_side": path_side(),
        "coarse_dirt": coarse_dirt(),
        "sand": sand(),
        "clay": clay(),
        "stone": stone(),
        "cobblestone": cobblestone(),
        "mossy_cobblestone": mossy_stone(),
        "oak_log": oak_log_side(),
        "oak_log_top": oak_log_top(),
        "birch_log": birch_log_side(),
        "birch_log_top": birch_log_top(),
        "oak_leaves": leaves(24, OAK_LEAVES, 0.22),
        "birch_leaves": leaves(25, BIRCH_LEAVES, 0.22),
        "short_grass": short_grass(),
        "fern": fern(),
        "water": water(),
        "ice": ice(),
    }
    tex.update(tall_grass_flowers())
    paths = {}
    for k, v in tex.items():
        save(v, k)
        paths[k] = OUT / f"{k}.png"
    return paths


if __name__ == "__main__":
    p = make_all()
    names = list(p)
    cell = 96
    cols = 7
    rows = (len(names) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell, rows * (cell + 14)), (40, 40, 40, 255))
    from PIL import ImageDraw
    d = ImageDraw.Draw(sheet)
    for i, k in enumerate(names):
        im = Image.open(p[k]).resize((cell, cell), Image.NEAREST)
        x, y = (i % cols) * cell, (i // cols) * (cell + 14)
        sheet.alpha_composite(im, (x, y))
        d.text((x + 2, y + cell + 1), k, fill="white")
    import sys
    sheet.save(sys.argv[1] if len(sys.argv) > 1 else "/tmp/tex_sheet.png")
