"""
Round 22 art (decision 130; all original pixel art): the blocks of the spirit wilds' five new lands.

- the Still Mirror: pearl sand under a sheet of still water, pearl stone for its lonely arches;
- the Drifting Isles: skystone, the pale blue rock of the islands' undersides, veined with light;
- the Prism Garden: prism crystal in five hues (rose, amber, mint, azure, violet; see-through), the opal ground it
  grows from and the prism bloom, a flower of crystal petals;
- the Glowcap Hollows: the giant glowcaps' fibrous stem, glowing spotted cap and gills, and spore moss;
- the Ink-Wash Vale: paper turf, ink stone, ink wood and ink needles (a world drawn with a brush) and the vermilion
  lily, its only colour.

Made like spirit_wilds_textures.py (and with its toolkit): small height maps and Voronoi cells on a 16 x 16 torus, lit
from the top left and quantised into hand-picked ramps; the plants are drawn pixel by pixel. Nothing is copied from the
show or other mods. Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import math
from pathlib import Path

import numpy as np
from PIL import Image

from pixelart import hexc, save
from spirit_wilds_textures import GRID_X, GRID_Y, N, cells, emboss, levels, noise, paint, put, sprite

# =============================================================================================== the Still Mirror

PEARL = ["#b9b2c9", "#c9c2d6", "#d7d1e1", "#e3dfeb", "#eeebf3", "#f8f6fb"]
SHEEN = ("#ffe8f4", "#e2f6ff", "#f2ffe8", "#fff3dc")


def pearl_sand() -> Image.Image:
    """Pale pearly sand, almost white, with faint ripples and grains of every soft colour catching the light."""
    ripple = np.sin(2 * math.pi * 2 * (GRID_X + GRID_Y) / N + 1.6 * noise(2200, 2.4)) * 0.5 + 0.5
    v = 0.25 * emboss(ripple * 2) + 0.2 * ripple + 0.5 * noise(2201, 0.8) + 0.2 * noise(2202, 2.2)
    img = paint(levels(v, [3, 10, 28, 33, 19, 7]), PEARL).copy()
    rnd = np.random.default_rng(2203)
    for k in range(7):
        put(img, int(rnd.integers(0, N)), int(rnd.integers(0, N)), SHEEN[k % 4])
    return img


def pearl_stone() -> Image.Image:
    """Smooth white stone with swirling nacre veins in pink, blue and green."""
    swirl = np.sin((GRID_X * 0.7 + GRID_Y * 0.4) * 2 * math.pi / N * 2 + 3.0 * noise(2210, 2.0))
    v = 0.4 * noise(2211, 1.6) + 0.3 * noise(2212, 0.7) + 0.15 * swirl
    img = paint(levels(v, [2, 8, 26, 34, 22, 8]), PEARL).copy()
    vein = np.abs(swirl) < 0.12
    for y in range(N):
        for x in range(N):
            if vein[y, x]:
                put(img, x, y, SHEEN[(x // 4 + y // 5) % 3])
    return img


# =============================================================================================== the Drifting Isles

SKY = ["#4f5e7a", "#5f7090", "#7284a4", "#8698b6", "#9cadc7", "#b4c3d8"]


def skystone() -> Image.Image:
    """The islands' undersides: pale blue-grey rock in soft broken plates, thin veins of light in the cracks."""
    cid, f1, f2 = cells(2300, 9, gap=3.0)
    plate = np.clip(f2 - f1, 0, 2.0)
    v = 0.5 * emboss(plate) + 0.4 * plate + 0.3 * noise(2301, 0.8)
    img = paint(levels(v, [6, 14, 26, 28, 18, 8]), SKY).copy()
    crack = (f2 - f1) < 0.45
    for y in range(N):
        for x in range(N):
            if crack[y, x]:
                put(img, x, y, "#bff4ff" if (x + 2 * y) % 5 else "#ffffff")
    return img


# =============================================================================================== the Prism Garden

HUES = [  # dark edge, body, light face, highlight
    ("#a3365f", "#e0628f", "#f7a4c2", "#fff0f6"),  # rose
    ("#a8661c", "#e8a53c", "#f8d07a", "#fff6dc"),  # amber
    ("#2a8a6a", "#4fd3a0", "#9df2cf", "#effff8"),  # mint
    ("#2a5fa8", "#4f9ae8", "#9fcff8", "#f0f9ff"),  # azure
    ("#5f3aa8", "#9a6fe8", "#c8acf8", "#f6f0ff"),  # violet
]


def prism_crystal(hue: int) -> Image.Image:
    """A see-through crystal: long facets running up the block, each a band of the hue lit on its left, with bright
    glints along the facet edges. Alpha varies so the light behind shows through more in the middle of a facet."""
    dark, body, light, hi = (hexc(c) for c in HUES[hue])
    img = Image.new("RGBA", (N, N))
    edges = [0, 4, 7, 11, 16]
    for y in range(N):
        for x in range(N):
            f = max(i for i, e in enumerate(edges) if e <= x)
            a, b = edges[f], edges[min(f + 1, len(edges) - 1)]
            t = (x - a) / max(1, b - a - 1)
            tilt = (y + x * 0.5 + f * 3) % 16
            if x == a:
                c = dark[:3]
                alpha = 235
            elif t < 0.35:
                c = light[:3]
                alpha = 190
            else:
                c = body[:3]
                alpha = 150 + int(40 * abs(t - 0.6))
            if tilt in (0, 1) and x != a:
                c, alpha = hi[:3], 220
            img.putpixel((x, y), (*c, alpha))
    return img


OPAL = ["#8f88a8", "#a39cbc", "#b8b2cf", "#ccc7df", "#dedaeb", "#efecf6"]


def opal_ground() -> Image.Image:
    """The Prism Garden's floor: pale lilac-white crust in small crazed plates, flecks of rainbow colour in it."""
    cid, f1, f2 = cells(2400, 13, gap=2.4)
    plate = np.clip(f2 - f1, 0, 1.6)
    v = 0.45 * emboss(plate) + 0.35 * plate + 0.35 * noise(2401, 0.8)
    img = paint(levels(v, [4, 12, 26, 30, 20, 8]), OPAL).copy()
    rnd = np.random.default_rng(2402)
    for k in range(9):
        put(img, int(rnd.integers(0, N)), int(rnd.integers(0, N)), HUES[k % 5][2])
    return img


def prism_bloom() -> Image.Image:
    """A flower of crystal: a thin pale stem and a cup of five petals, one of each hue."""
    return sprite([
        "................",
        "......c...a.....",
        ".....cCc.aAa....",
        "....r.cCaAa.....",
        "...rRr.cWa..m...",
        "....rRrWWWmMm...",
        ".....rWWWWWm....",
        "......vWWWv.....",
        ".....vVv.vVv....",
        "......v...v.....",
        ".......ss.......",
        "........s.......",
        "......l.s.......",
        ".....ll.s.l.....",
        "........sll.....",
        "........s.......",
    ], {"r": HUES[0][1], "R": HUES[0][2], "a": HUES[1][1], "A": HUES[1][2], "m": HUES[2][1], "M": HUES[2][2],
        "c": HUES[3][1], "C": HUES[3][2], "v": HUES[4][1], "V": HUES[4][2], "W": "#ffffff", "s": "#c8d8e0", "l": "#a8e8d8"})


# =============================================================================================== the Glowcap Hollows

STEM = ["#6f7f96", "#8496ae", "#9aacc4", "#b0c1d8", "#c6d5e8", "#dbe7f5"]
CAP = ["#0f3a5a", "#155277", "#1c6c95", "#2687b4", "#34a3cf", "#4fc0e6"]
SPORE = ["#1a1631", "#241d42", "#2e2653", "#3a3066", "#473b7a", "#56478f"]


def glowcap_stem_side() -> Image.Image:
    """The stem of a giant glowcap: pale blue-grey fibres running up it, a few threads glowing."""
    fib = noise(2500, (3.0, 0.45))
    v = 0.7 * fib + 0.3 * noise(2501, 1.0)
    img = paint(levels(v, [4, 12, 28, 30, 18, 8]), STEM).copy()
    for x in (3, 9, 13):
        for y in range(N):
            if (y + x) % 5 < 2:
                put(img, x, y, "#d8fbff")
    return img


def glowcap_stem_top() -> Image.Image:
    """The stem, cut: soft rings of fibre round a glowing pith."""
    r = np.hypot(GRID_X - 8, GRID_Y - 8) + 0.5 * noise(2502, 1.4)
    img = Image.new("RGBA", (N, N))
    for y in range(N):
        for x in range(N):
            rr = r[y, x]
            c = "#e8fdff" if rr < 1.5 else "#9ff0ff" if rr < 2.6 else STEM[2 + int(rr * 1.4) % 3] if rr < 7.2 else STEM[0]
            put(img, x, y, c)
    return img


def glowcap_cap() -> Image.Image:
    """The glowing cap: deep teal-blue skin in soft swells, a few soft round spots of pale light on it (decision 130:
    the first spots were white crosses six to a tile, and a canopy of caps read as glitter)."""
    v = 0.5 * noise(2510, 1.8) + 0.3 * emboss(noise(2511, 1.2)) * 2 + 0.2 * noise(2512, 0.6)
    img = paint(levels(v, [8, 16, 28, 26, 16, 6]), CAP).copy()
    for (x, y) in ((3, 4), (10, 10), (12, 2)):
        # a round spot two pixels across: a pale heart in a soft cyan glow
        for (dx, dy, c) in ((0, 0, "#dff9ff"), (1, 0, "#9fe4f4"), (0, 1, "#9fe4f4"), (1, 1, "#7cd2ea")):
            put(img, x + dx, y + dy, c)
    return img


def glowcap_gills() -> Image.Image:
    """The cap's underside: fine dark violet gills radiating, glowing spores caught between them."""
    a = np.arctan2(GRID_Y - 8, GRID_X - 8)
    gill = np.sin(a * 14 + 0.4 * noise(2520, 1.0) * 6)
    v = 0.6 * gill + 0.3 * noise(2521, 0.8)
    img = paint(levels(v, [8, 16, 26, 26, 16, 8]), SPORE).copy()
    rnd = np.random.default_rng(2522)
    for _ in range(8):
        put(img, int(rnd.integers(0, N)), int(rnd.integers(0, N)), "#7ff8ff")
    return img


def spore_moss_top() -> Image.Image:
    """Spore moss: deep indigo moss in clumps, dotted with tiny glowing cyan spores."""
    cid, f1, f2 = cells(2530, 12, gap=2.0)
    dome = np.clip(f2 - f1, 0, 1.6)
    v = 0.45 * emboss(dome) + 0.35 * dome + 0.35 * noise(2531, 0.9)
    img = paint(levels(v, [2, 10, 26, 32, 22, 8]), SPORE).copy()
    for x, y in ((2, 3), (9, 2), (13, 7), (5, 9), (11, 12), (3, 14), (15, 15)):
        put(img, x, y, "#8ff6ff")
    return img


def spore_moss_side() -> Image.Image:
    """Dark soil under a lip of spore moss."""
    from spirit_wilds_textures import spirit_loam
    img = spirit_loam().copy()
    top = spore_moss_top()
    depth = [3, 4, 3, 3, 5, 4, 3, 2, 3, 4, 5, 4, 3, 3, 4, 3]
    for x in range(N):
        for y in range(depth[x]):
            img.putpixel((x, y), top.getpixel((x, y)))
        put(img, x, depth[x], "#120f22")
    return img


# =============================================================================================== the Ink-Wash Vale

PAPER = ["#bdb6a6", "#cdc6b5", "#dbd5c4", "#e6e1d2", "#efebdf", "#f7f4ec"]
INK = ["#0e0e10", "#1c1c20", "#2b2b30", "#3c3c42", "#505056", "#67676d"]


def paper_turf_top() -> Image.Image:
    """Paper turf: cream ground like rice paper, its grain in faint fibres, a few dry brush marks of grey ink."""
    fib = noise(2600, (0.4, 2.4)) * 0.6 + noise(2601, (2.4, 0.4)) * 0.4
    v = 0.6 * fib + 0.4 * noise(2602, 1.2)
    img = paint(levels(v, [2, 8, 24, 34, 24, 8]), PAPER).copy()
    for (x0, y0, n) in ((2, 4, 4), (9, 11, 5), (11, 2, 3)):
        for k in range(n):
            put(img, x0 + k, y0 + (k // 3), INK[4] if k % 2 else INK[5])
    return img


def paper_turf_side() -> Image.Image:
    """Ink stone under a thin rim of paper turf (the brush's edge)."""
    img = ink_stone().copy()
    top = paper_turf_top()
    depth = [2, 3, 2, 2, 3, 4, 3, 2, 2, 3, 2, 2, 3, 3, 2, 2]
    for x in range(N):
        for y in range(depth[x]):
            img.putpixel((x, y), top.getpixel((x, y)))
        put(img, x, depth[x], INK[0])
    return img


def ink_stone() -> Image.Image:
    """Ink stone: near-black rock in long brush strokes, wet ink sheen on their edges."""
    stroke = np.sin((GRID_Y + 0.35 * GRID_X) * 2 * math.pi / N * 3 + 2.2 * noise(2610, 2.0))
    v = 0.55 * stroke + 0.35 * noise(2611, 1.0) + 0.2 * noise(2612, 0.5)
    img = paint(levels(v, [10, 22, 28, 22, 12, 6]), INK).copy()
    for y in range(N):
        for x in range(N):
            if 0.86 < stroke[y, x] < 0.95 and (x + y) % 3 == 0:
                put(img, x, y, "#8a8a92")
    return img


def ink_wood_side() -> Image.Image:
    """Ink wood: black bark in dry vertical brush strokes, pale paper showing through the gaps."""
    stroke = noise(2620, (3.0, 0.5))
    img = paint(levels(stroke, [12, 22, 26, 20, 12, 8]), INK).copy()
    for y in range(N):
        for x in range(N):
            if stroke[y, x] > 0.93:
                put(img, x, y, PAPER[2])
    return img


def ink_wood_top() -> Image.Image:
    """Ink wood, cut: grey rings drawn in one turn of the brush round a dark heart."""
    r = np.hypot(GRID_X - 7.5, GRID_Y - 7.5) + 0.6 * noise(2621, 1.3)
    img = Image.new("RGBA", (N, N))
    for y in range(N):
        for x in range(N):
            rr = r[y, x]
            put(img, x, y, INK[0] if rr > 7.2 else INK[1] if rr < 1.4 else (INK[4] if int(rr * 1.2) % 2 else PAPER[1]))
    return img


def ink_needles() -> Image.Image:
    """Ink needles: dark grey pine needles in flat sprays, gaps between them (cut out)."""
    cid, f1, f2 = cells(2630, 16, gap=1.5)
    clump = np.clip(f2 - f1, 0, 1.4)
    v = 0.6 * emboss(clump) + 0.4 * clump + 0.3 * noise(2631, 0.6)
    img = paint(levels(v, [8, 14, 24, 24, 18, 12]), INK).copy()
    a = np.array(img)
    a[(f2 - f1) < 0.24, 3] = 0
    return Image.fromarray(a, "RGBA")


def vermilion_lily() -> Image.Image:
    """The vale's only colour: a red lily on a black stroke of a stem."""
    return sprite([
        "................",
        "................",
        ".....r....r.....",
        "....rR...rR.....",
        "....rRr.rRr.....",
        ".....rRrRr......",
        "...rrrRYRrrr....",
        "....rRRYRRr.....",
        ".....rrRrr......",
        ".......k........",
        ".......k........",
        "......kk...k....",
        ".......k..kk....",
        "....kk.k.k......",
        ".....kkkk.......",
        ".......k........",
    ], {"r": "#b8141c", "R": "#e8332a", "Y": "#ffd34a", "k": "#141418"})


BLOCK_TEXTURES = {
    "pearl_sand": (pearl_sand, "pearl sand, the Still Mirror's pale opalescent floor"),
    "pearl_stone": (pearl_stone, "pearl stone, white with nacre veins (the Still Mirror's arches)"),
    "skystone": (skystone, "skystone, the Drifting Isles' pale blue undersides with veins of light"),
    **{f"prism_crystal_{h}": ((lambda h=h: prism_crystal(h)), f"prism crystal, {name} (see-through, glowing)")
       for h, name in enumerate(("rose", "amber", "mint", "azure", "violet"))},
    "opal_ground": (opal_ground, "opal ground, the Prism Garden's crazed lilac-white crust"),
    "prism_bloom": (prism_bloom, "prism bloom, a crystal flower of five hues (cross plant)"),
    "glowcap_stem_side": (glowcap_stem_side, "giant glowcap stem, side: pale fibres with glowing threads"),
    "glowcap_stem_top": (glowcap_stem_top, "giant glowcap stem, cut: rings round a glowing pith"),
    "glowcap_cap": (glowcap_cap, "giant glowcap cap: teal-blue with spots of light (glows)"),
    "glowcap_gills": (glowcap_gills, "giant glowcap gills: dark violet, glowing spores"),
    "spore_moss_top": (spore_moss_top, "spore moss, top: indigo moss with glowing spores"),
    "spore_moss_side": (spore_moss_side, "spore moss, side: soil under a lip of moss"),
    "paper_turf_top": (paper_turf_top, "paper turf, top: cream rice-paper ground with dry ink marks"),
    "paper_turf_side": (paper_turf_side, "paper turf, side: ink stone under the paper's edge"),
    "ink_stone": (ink_stone, "ink stone: black rock in brush strokes"),
    "ink_wood_side": (ink_wood_side, "ink wood, side: black bark in dry brush strokes"),
    "ink_wood_top": (ink_wood_top, "ink wood, cut: brushed rings"),
    "ink_needles": (ink_needles, "ink needles: grey-black pine sprays (cut out)"),
    "vermilion_lily": (vermilion_lily, "vermilion lily, the Ink-Wash Vale's one red flower (cross plant)"),
}


def generate(tex: Path, register) -> None:
    for name, (fn, desc) in BLOCK_TEXTURES.items():
        img = fn()
        assert img.size == (N, N), name
        path = tex / f"block/{name}.png"
        save(img, path)
        register(path, "Blocks", f"16x16 {desc} (spirit wilds, decision 130)")


if __name__ == "__main__":
    out = Path(__file__).resolve().parent / "previews/wilds_dream_textures.png"
    names = list(BLOCK_TEXTURES)
    cols = 6
    rows = (len(names) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * 68, rows * 68), (60, 60, 70, 255))
    for i, name in enumerate(names):
        img = BLOCK_TEXTURES[name][0]().resize((64, 64), Image.Resampling.NEAREST)
        sheet.alpha_composite(img, ((i % cols) * 68 + 2, (i // cols) * 68 + 2))
    sheet.resize((sheet.width * 2, sheet.height * 2), Image.Resampling.NEAREST).save(out)
    print("wrote", out)
