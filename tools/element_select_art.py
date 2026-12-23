#!/usr/bin/env python3
"""The art of the element selection screen (decision 139), cut out of the owner's own design.

The owner drew the screen (reference/design/element_select.png): five cards over a night landscape, under a logo. This
script takes the design apart into the pictures the game puts together again:

  textures/gui/element_select/background.png   the night landscape with the logo, without the cards and texts (1152x648)
  textures/gui/element_select/card_<id>.png    the five cards without their symbol and name (180x263)
  textures/gui/sprites/screen/choose*.png      the button under the cards (nine-slice)

The design is a picture of the finished screen: the landscape was drawn at 1.25 and the cards at 1.3 times their own size,
so both can be read back pixel for pixel. What a card or a text hid is filled in: the sky and the mist run on behind the
cards, with the mountains and the pines drawn on between what can be seen of them left and right.

tools/gen_textures.py runs it with all the others; on its own: python3 tools/element_select_art.py [--preview <dir>]
"""
import argparse
import os

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage
from scipy.sparse import coo_matrix
from scipy.sparse.linalg import splu

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DESIGN = os.path.join(ROOT, "reference/design/element_select.png")
TEXTURES = os.path.join(ROOT, "src/main/resources/assets/avatarbending/textures")

ORDER = ("air", "water", "fire", "earth", "avatar")
# where the cards stand in the design (fire is the one under the mouse, three GUI pixels higher)
CARD_AT = {"air": (45, 195), "water": (300, 195), "fire": (555, 186), "earth": (810, 195), "avatar": (1065, 195)}
CARD_SCREEN = (234, 342)
CARD = (180, 263)
WIDE, HIGH = 1152, 648
# the design shows the landscape's columns from here on
FIRST = 38


def design():
    return np.array(Image.open(DESIGN).convert("RGB"))


# ---------------------------------------------------------------------------------------------------- the cards

def pick(n, m, off):
    """For each of n own pixels the one of the m on the screen that lies most in its middle (they were drawn at 1.3)."""
    f = (np.arange(m) + off) / 1.3
    return np.array([int(np.argmin(np.abs(f - (k + 0.5)))) for k in range(n)])


def raw_cards(d):
    across, down = pick(CARD[0], CARD_SCREEN[0], 0.5), pick(CARD[1], CARD_SCREEN[1], 0.6)
    return {name: d[y + down][:, x + across].copy() for name, (x, y) in CARD_AT.items()}


# the round frame the symbol stands in, in a card's own pixels
RING = (90.0, 72.0)
RING_IN = 44.6
# the colours the design's texts were written in, and their shadows
NAME, NAME_SHADOW = (255, 243, 217), (63, 60, 54)
LETTERS = {
    "choose": ((505, 125, 840, 165), (252, 236, 204), (63, 59, 51)),
    "role": ((540, 560, 805, 595), (255, 172, 120), (63, 43, 30)),
    "about": ((190, 598, 1155, 632), (230, 244, 244), (57, 61, 61)),
    "once": ((345, 738, 1000, 770), (217, 199, 158), (54, 49, 39)),
}
BUTTON = (426, 669, 918, 729)


def radius(shape, at):
    ys, xs = np.mgrid[0:shape[0], 0:shape[1]]
    return np.hypot(xs - at[0], ys - at[1])


def like(c, colour, off=2):
    return np.abs(c.astype(int) - np.array(colour)).max(-1) <= off


def parts(mask, least):
    """The mask without its pieces of fewer than this many pixels."""
    named, n = ndimage.label(mask, np.ones((3, 3)))
    size = ndimage.sum(mask, named, range(n + 1))
    return mask & (size[named] >= least)


def fill(art, hole, kinds=None, across=1.0, down=0.35):
    """Fills a hole from what surrounds it, smoothly (more along the rows than down them, as sky and mist run). Pixels of
    different kinds do not mix: the edge between two kinds stays sharp."""
    h, w = hole.shape
    kinds = np.zeros((h, w), int) if kinds is None else kinds
    number = -np.ones((h, w), int)
    number[hole] = np.arange(hole.sum())
    n = int(hole.sum())
    rows, cols, vals, right = [], [], [], np.zeros((n, art.shape[2]))
    diagonal = np.zeros(n)
    for dy, dx, weight in ((0, 1, across), (0, -1, across), (1, 0, down), (-1, 0, down)):
        ys, xs = np.nonzero(hole)
        y2, x2 = ys + dy, xs + dx
        ok = (y2 >= 0) & (y2 < h) & (x2 >= 0) & (x2 < w)
        ys, xs, y2, x2 = ys[ok], xs[ok], y2[ok], x2[ok]
        ok = kinds[ys, xs] == kinds[y2, x2]
        ys, xs, y2, x2 = ys[ok], xs[ok], y2[ok], x2[ok]
        me, other = number[ys, xs], number[y2, x2]
        diagonal += np.bincount(me, minlength=n) * weight
        free = other >= 0
        rows.append(me[free]), cols.append(other[free]), vals.append(np.full(free.sum(), -weight))
        for c in range(art.shape[2]):
            right[:, c] += np.bincount(me[~free], weights=art[y2[~free], x2[~free], c] * weight, minlength=n)
    # a pixel nothing known reaches keeps what it had
    lost = diagonal == 0
    diagonal[lost] = 1
    m = coo_matrix((np.concatenate(vals + [diagonal + 1e-9]), (np.concatenate(rows + [np.arange(n)]), np.concatenate(cols + [np.arange(n)]))), shape=(n, n)).tocsc()
    out = art.copy()
    out[hole] = splu(m).solve(right)
    return out


def grain(rng, shape, strength):
    """The design's own grain: every pixel a touch lighter or darker, all colours together."""
    return np.round(rng.normal(0, strength, shape))[..., None]


def cards(d):
    raw = raw_cards(d)
    rng = np.random.default_rng(139)
    r = radius((CARD[1], CARD[0]), RING)
    inside = r < RING_IN
    # the glint along the top of the frame and the frame itself are the same on every card: where one symbol hides them
    # another card shows them
    glint, frame = np.zeros(inside.shape, bool), np.zeros(inside.shape, bool)
    colours = {}
    for name, c in raw.items():
        middle = int(RING[0])
        disc, band, ring, shine = c[int(RING[1]) + 38, middle], c[29, middle], c[26, middle], c[34, middle]
        colours[name] = [v.astype(float) for v in (disc, band, ring, shine)]
        glint |= (r > 35.4) & (r < 42) & (np.arange(CARD[1])[:, None] < RING[1] - 10) & like(c, shine, 6)
        frame |= (r > 43) & (r < 48) & like(c, ring, 6)
    glint, frame = parts(glint, 5), parts(frame, 5)
    # the rounded corners: what lies outside the dark rim is not part of the card
    cut = {}
    for name, c in raw.items():
        rim = like(c, (8, 22, 28), 6)
        outside = np.zeros(inside.shape, bool)
        named, _ = ndimage.label(~rim)
        for y in (0, CARD[1] - 1):
            for x in (0, CARD[0] - 1):
                if named[y, x]:
                    piece = named == named[y, x]
                    if piece.sum() < 60:
                        outside |= piece
        cut[name] = outside
    out = {}
    for name, c in raw.items():
        disc, band, ring, shine = colours[name]
        art = c.astype(float)
        art[inside] = np.where((r > 41)[..., None], band, disc)[inside]
        art[glint] = shine
        art[frame] = ring
        # the name
        letters = np.zeros(inside.shape, bool)
        letters[222:250, 40:140] = (like(c, NAME, 3) | like(c, NAME_SHADOW, 3))[222:250, 40:140]
        letters = ndimage.binary_dilation(letters)
        # (the sea's glints lie flat: they run on through the letters along their rows)
        smooth = fill(art, letters, across=1.0 if name == "water" else 0.6, down=0.02 if name == "water" else 0.4)
        art = np.where(letters[..., None], smooth + grain(rng, inside.shape, 0.9), art)
        # the line under the frame: the design's halves lie half a pixel apart
        art = line(art, c)
        rgba = np.dstack([art.clip(0, 255), np.where(cut[name], 0, 255)]).astype(np.uint8)
        out[name] = rgba
    return out


def line(art, c):
    """The line with a diamond in its middle, both halves alike."""
    colour = c[212, 120].astype(float)
    old = np.zeros(c.shape[:2], bool)
    old[205:220] = like(c[205:220], colour, 4)
    xs = np.nonzero(old)[1]
    # one row more above and below: the halves were drawn half a pixel apart, which left a mixed row
    around = ndimage.binary_dilation(old, np.ones((3, 1)))
    around[:, 81:100] = old[:, 81:100]
    art = fill(art, around, across=0.05, down=1.0)
    reach = max(90 - xs.min(), xs.max() - 90)
    art[212:214, 90 - reach:82] = colour
    art[212:214, 99:90 + reach + 1] = colour
    return art


# ------------------------------------------------------------------------------------------------ the landscape

def known(size, off=0):
    """Which of the design's columns (rows with off) hold a whole pixel of the landscape, and which pixel that is."""
    i = np.arange(size)
    own = 4 * (i // 5) + (np.array([0, 1, 2, 3, -1]) if off == 0 else np.array([0, 1, -1, 2, 3]))[i % 5]
    ok = i % 5 != (4 if off == 0 else 2)
    return i[ok], own[ok]


def landscape(d):
    """The landscape as far as the design shows it, and what must be made up."""
    across, own_x = known(d.shape[1])
    down, own_y = known(d.shape[0], 1)
    art = np.zeros((HIGH, WIDE, 3))
    seen = np.zeros((HIGH, WIDE), bool)
    ok = own_y < HIGH
    art[np.ix_(own_y[ok], own_x + FIRST)] = d[np.ix_(down[ok], across)]
    seen[np.ix_(own_y[ok], own_x + FIRST)] = True
    return art, seen


def box(x0, y0, x1, y1, more=0):
    """A box of the design's screen, in the landscape's own pixels."""
    return (int(np.floor(x0 / 1.25)) + FIRST - more, int(np.floor(y0 / 1.25)) - more,
            int(np.ceil(x1 / 1.25)) + FIRST + more, int(np.ceil(y1 / 1.25)) + more)


def ridge(rng, points, rough):
    """The top of a mountain range through the given points: broken steps between them, never a straight line."""
    xs = np.array([p[0] for p in points], float)
    ys = np.array([p[1] for p in points], float)
    x = np.arange(WIDE)
    line = np.interp(x, xs, ys)
    for size, high in ((37, 1.0), (17, 0.55), (7, 0.3), (3, 0.2)):
        knots = rng.normal(0, rough * high, WIDE // size + 3)
        bumps = np.interp(x / size, np.arange(len(knots)), knots)
        near = np.min(np.abs(x[:, None] - xs[None]), axis=1)
        line += bumps * np.clip(near / 14.0, 0, 1)
    return np.round(line)


def pines(rng, shape, stand):
    """Dark pines: for each (x, top, foot, half width at the foot) a ragged silhouette with drooping boughs."""
    mask = np.zeros(shape, bool)
    for x, top, foot, half in stand:
        reach = 1.0
        for y in range(int(top), int(foot)):
            k = max(0.0, y - top) / max(1.0, foot - top)
            # every bough starts narrow under the one above and hangs out further down
            bough = ((y - top) % 9) / 9.0
            reach = half * (k ** 0.85) * (0.62 + 0.38 * bough) + rng.uniform(-0.6, 0.6)
            x0, x1 = int(round(x - reach)), int(round(x + reach))
            mask[y, max(0, x0):max(0, x1 + 1)] = True
        mask[int(top) - 4:int(top), x] = True
    return mask


def scene(rng, veil, below):
    """What lies behind the cards, as the design's landscape goes on there: sky with drifting clouds, the moon in its
    ring, two ranges of mountains going down to the valley in the middle, and the pines before them."""
    ys, xs = np.mgrid[0:HIGH, 0:WIDE].astype(float)

    def down(stops):
        at = np.array([s[0] for s in stops], float)
        return np.stack([np.interp(ys[:, 0], at, [s[1][c] for s in stops]) for c in range(3)], -1)[:, None, :]

    sky = down([(86, (24, 41, 55)), (112, (26, 44, 59)), (133, (29, 49, 64)), (160, (33, 55, 71)), (180, (36, 60, 77)),
                (200, (39, 64, 81)), (220, (41, 67, 85)), (240, (44, 71, 89)), (300, (50, 80, 100)), (360, (58, 88, 105))])
    out = np.broadcast_to(sky, (HIGH, WIDE, 3)).copy()
    halo = np.hypot(xs - 898, ys - 175) < 104
    out[halo] = out[halo] + (np.array([18, 22, 20]) * (1.0 - (ys[halo][:, None] - 71) / 260.0))
    moon = (np.hypot(xs - 898, ys - 175) < 58) & (ys >= 130) & (ys < 221)
    out[moon] = (164, 158, 140)
    cloud = np.array([62, 92, 107])
    for _ in range(46):
        y, x, long, thick = rng.integers(150, 330), rng.integers(40, 1110), rng.integers(30, 150), rng.integers(2, 9)
        weight = rng.uniform(0.35, 0.9)
        for row in range(thick):
            trim = abs(row - thick // 2) * rng.integers(4, 16)
            a, b = max(0, x - long // 2 + trim + rng.integers(0, 9)), min(WIDE, x + long // 2 - trim + rng.integers(0, 9))
            if b > a:
                out[y + row, a:b] = out[y + row, a:b] * (1 - weight) + cloud * weight
    far = ridge(rng, ((0, 262), (38, 235), (74, 284), (128, 322), (236, 348), (330, 352), (820, 352), (950, 338), (1040, 306),
                      (1080, 279), (1110, 240), (1151, 262)), 5)
    near = ridge(rng, ((0, 338), (38, 329), (74, 302), (112, 288), (150, 306), (205, 331), (262, 352), (278, 346), (372, 352),
                       (466, 345), (570, 349), (680, 345), (790, 353), (874, 358), (890, 356), (960, 332), (1020, 303), (1052, 311), (1080, 324),
                       (1114, 350), (1151, 340)), 6)
    m = ys >= far[None, :]
    out[m] = np.broadcast_to(down([(240, (100, 122, 118)), (290, (101, 122, 119)), (345, (100, 121, 118)), (440, (84, 104, 106))]), out.shape)[m]
    m = ys >= near[None, :]
    out[m] = np.broadcast_to(down([(285, (83, 105, 106)), (330, (81, 102, 104)), (380, (79, 100, 103)), (440, (74, 94, 98))]), out.shape)[m]
    # the forest: mist-pale pines behind, dark ones before them, tall at the sides and gone in the middle
    behind, before = [], []
    for x in np.arange(60, 1110, 11):
        side = min(1.0, max(0.0, (abs(x - 576) - 250) / 270.0))
        if side <= 0:
            continue
        x = int(x + rng.integers(-4, 5))
        behind.append((x + 5, 446 - side * rng.uniform(40, 86), 470, rng.uniform(9, 16)))
    # the dark ones grow up out of those the design shows under the cards
    named, n = ndimage.label(below)
    for i in range(1, n + 1):
        xs_ = np.nonzero(named == i)[0]
        wide = len(xs_)
        if wide < 5:
            continue
        trees = max(1, int(round(wide / 17.0)))
        for k in range(trees):
            half = wide / trees * 0.5
            x = int(xs_[0] + half * (2 * k + 1) + rng.integers(-2, 3) * (trees > 1))
            side = min(1.0, max(0.0, (abs(x - 576) - 230) / 290.0))
            before.append((x, 438 - half * rng.uniform(1.4, 2.4) - side * rng.uniform(4, 46), 440, half + 1.5))
    out[pines(rng, (HIGH, WIDE), behind)] = (46, 69, 82)
    out[pines(rng, (HIGH, WIDE), before)] = (20, 38, 49)
    dark = np.array([15.0, 25.0, 36.0])
    return dark + (out - dark) * veil[None, :, None]


def veil(art, hole):
    """How much of the landscape shows through the dark the design laid over its middle, column by column."""
    dark = np.array([15.0, 25.0, 36.0])
    ratio = np.ones((60, WIDE)) * np.nan
    for i, y in enumerate(range(86, 146)):
        row, free = art[y], ~hole[y]
        side = np.concatenate([np.nonzero(free[:80])[0], 1080 + np.nonzero(free[1080:1112])[0]])
        base = np.median(row[side], axis=0) - dark
        got = ((row - dark) / np.maximum(base, 1)).mean(1)
        ratio[i, free] = got[free]
    x = np.arange(WIDE)
    good = ~np.isnan(ratio).all(0) & ((x < 780) | (x > 1005))
    column = np.interp(x, x[good], np.nanpercentile(ratio[:, good], 40, axis=0)).clip(0.2, 1.05)
    return ndimage.gaussian_filter1d(ndimage.median_filter(column, 31), 12)


def streaks(rng, drawn, art, behind, veil):
    """The clouds the design shows between two cards end at the cards: they run on behind them, each a bit further."""
    dark = np.array([15.0, 25.0, 36.0])
    out = drawn.copy()
    edge = np.diff(behind[300].astype(int))
    for at in np.nonzero(edge)[0]:
        # the last column that can be seen, and which way the hidden part lies
        x, way = (at, 1) if edge[at] > 0 else (at + 1, -1)
        if x < FIRST or x > FIRST + 1072:
            continue
        clean = (art[:, x] - dark) / veil[x] + dark
        inner = (art[:, x - way * 5] - dark) / veil[x] + dark
        ground = (drawn[:, x] - dark) / veil[x] + dark
        off = ndimage.median_filter((clean - ground).mean(1), 3)
        # a star is small: what is not there five columns on is one
        cloud = (np.abs(off) > 7) & (np.abs(clean - inner).max(1) < 14)
        named, n = ndimage.label(cloud[:345])
        for i in range(1, n + 1):
            rows = np.nonzero(named == i)[0]
            if rows[0] < 140 or len(rows) < 2:
                continue
            run = rng.integers(20, 78)
            for k, y in enumerate(rows):
                rim = min(k, len(rows) - 1 - k)
                long = max(3, run - (18 if rim == 0 else 7 if rim == 1 else 0) + rng.integers(-3, 4))
                to = np.arange(x + way, x + way * long, way)
                to = to[(to > 40) & (to < 1112)]
                out[y, to] = dark + (clean[y] - dark) * veil[to][:, None]
    return out


def spires(rng, full):
    """The design's outermost pines end in flat stumps: each gets the thin top a pine has."""
    for x0, x1, y, high in ((FIRST - 5, FIRST + 4, 353, 19), (47, 52, 349, 17), (1084, 1089, 364, 16), (1093, 1099, 360, 19)):
        middle, wide = (x0 + x1) / 2.0, (x1 - x0) / 2.0 + 0.5
        for k in range(high):
            # every bough starts narrow under the one above it
            bough = 0.62 + 0.38 * ((k % 6) / 5.0)
            half = wide * (k / high) ** 0.8 * bough + rng.uniform(-0.3, 0.3)
            a, b = int(round(middle - half)), int(round(middle + half))
            full[y - high + k, max(0, a):b + 1] = (18, 37, 47) + grain(rng, (1,), 0.9)[0]
    # the wood behind the last card ends in a straight side, and the pine beside it is cut open: two whole ones before them
    whole = pines(rng, full.shape[:2], ((1077, 371, 446, 14), (FIRST + 1076, 362, 446, 17)))
    whole[:, FIRST + 1077:] = False
    full[whole] = (np.array([18, 37, 47]) + grain(rng, whole.shape, 0.9))[whole]


def background(d):
    rng = np.random.default_rng(1390)
    art, seen = landscape(d)
    hole = ~seen
    behind = np.zeros(hole.shape, bool)
    for name, (x, y) in CARD_AT.items():
        edge = 6 if name == "fire" else 1
        x0, y0, x1, y1 = box(x - edge, y - edge, x + CARD_SCREEN[0] + edge, y + 351 + edge, 1)
        behind[y0:y1, x0:x1] = True
    hole |= behind
    for (x0, y0, x1, y1), colour, shadow in LETTERS.values():
        letters = np.zeros(d.shape[:2], bool)
        letters[y0:y1, x0:x1] = (like(d, colour, 4) | like(d, shadow, 4))[y0:y1, x0:x1]
        ys, xs = np.nonzero(letters)
        for oy in (-1, 0, 1):
            for ox in (-1, 0, 1):
                hole[(np.floor((ys + 0.5) / 1.25).astype(int) + oy).clip(0, HIGH - 1), np.floor((xs + 0.5) / 1.25).astype(int) + FIRST + ox] = True
    x0, y0, x1, y1 = box(*BUTTON, 1)
    hole[y0:y1, x0:x1] = True
    inner = (np.arange(WIDE) >= FIRST) & (np.arange(WIDE) < FIRST + 1076)
    # the texts lay on plain ground: smooth over them
    full = fill(art, hole & inner, across=1.0, down=0.06)
    # behind the cards the landscape is drawn on, then bent to meet what can be seen around it
    through = veil(art, hole)
    foot = (art[441] - (15, 25, 36)) / through[:, None] + (15, 25, 36)
    drawn = scene(rng, through, (foot.mean(1) < 44) & ~hole[441])
    drawn = streaks(rng, drawn, art, behind, through)
    off = np.where(hole[..., None], 0.0, (art - drawn).clip(-9, 9))
    off = fill(off, behind & inner)
    full = np.where((behind & inner)[..., None], drawn + off, full)
    # the thin line left of the name lies on a row the screen lost: it is the right one's mirror image
    full[66, 331:370] = (219, 182, 116)
    hole[66, 331:370] = False
    spires(rng, full)
    # what the design cuts off left and right goes on as in a mirror
    full[:, :FIRST] = full[:, 2 * FIRST - 1:FIRST - 1:-1]
    last = FIRST + 1076
    full[:, last:] = full[:, last - 1:last - 1 - (WIDE - last):-1]
    made = hole & inner
    full = np.where(made[..., None], full + grain(rng, made.shape, 0.9), full)
    return full.clip(0, 255).astype(np.uint8), hole


# --------------------------------------------------------------------------------------------------- the button

def button(face, light, shade, rim):
    """The bar under the cards, in GUI pixels, to be stretched over its middle (nine-slice)."""
    im = Image.new("RGBA", (16, 20), face + (255,))
    g = ImageDraw.Draw(im)
    g.rectangle((0, 0, 15, 19), outline=(8, 22, 34, 255))
    g.rectangle((1, 1, 14, 18), outline=rim + (255,))
    g.line((2, 2, 13, 2), fill=light + (255,))
    g.line((2, 17, 13, 17), fill=shade + (255,))
    return im


BUTTONS = {
    # nothing picked yet, as the design shows it; a card is picked; and the mouse on it
    "choose": ((21, 38, 51), (29, 51, 62), (12, 32, 42), (48, 68, 82)),
    "choose_ready": ((38, 48, 52), (84, 76, 62), (22, 28, 32), (214, 170, 104)),
    "choose_hover": ((64, 62, 54), (128, 106, 74), (34, 36, 36), (255, 226, 168)),
}


def generate(tex, register):
    """Writes the pictures under `tex` (assets/avatarbending/textures) and tells `register` about each."""
    d = design()
    faces, (land, _) = cards(d), background(d)

    def put(name, image, what):
        path = os.path.join(tex, "gui", name + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        image.save(path, optimize=True)
        register(type(tex)(path), "Screens", what)
        return path

    put("element_select/background", Image.fromarray(land), "1152x648 landscape of the element selection with the logo (the owner's design)")
    for name, art in faces.items():
        put("element_select/card_" + name, Image.fromarray(art), f"180x263 card of the element selection: {name} (the owner's design; symbol and name are drawn on it)")
    for name, look in BUTTONS.items():
        path = put("sprites/screen/" + name, button(*look), "16x20 nine-slice button under the cards of the element selection")
        with open(path + ".mcmeta", "w") as f:
            f.write('{"gui": {"scaling": {"type": "nine_slice", "width": 16, "height": 20, "border": 3}}}\n')
    return faces, land


def main():
    a = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    a.add_argument("--preview", help="also write enlarged pictures into this folder")
    args = a.parse_args()
    faces, land = generate(TEXTURES, lambda path, category, what: None)
    if args.preview:
        os.makedirs(args.preview, exist_ok=True)
        Image.fromarray(land).resize((1728, 972), Image.NEAREST).save(os.path.join(args.preview, "land_big.png"))
        sheet = Image.new("RGB", (190 * 5, 263), (255, 0, 255))
        for i, name in enumerate(ORDER):
            im = Image.fromarray(faces[name])
            sheet.paste(im, (190 * i, 0), im)
        sheet.resize((1900, 526), Image.NEAREST).save(os.path.join(args.preview, "cards_big.png"))


if __name__ == "__main__":
    main()
