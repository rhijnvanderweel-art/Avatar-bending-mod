"""
Placeholder skins for the hostile benders (player skin layout, 64x64) and their spawn eggs (16x16). All original pixel
art, drawn from simple rules per body part: an Air Nomad in yellow and orange robes with the blue arrow, a Water Tribe
warrior in a blue parka with white fur, a Fire Nation bender in dark red and black with gold trim, an Earth Kingdom
bender in green and tan, and a Fire Nation soldier in red armour with a dark helmet and face mask. Three of each, with
different skin tones and hair.

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import math
import random
from pathlib import Path

from PIL import Image

from pixelart import hexc, save


def box(u, v, w, h, d):
    """The six faces of a cube in the skin, as (x, y, width, height)."""
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + d + w + d, v + d, w, h)}


PARTS = {
    "head": box(0, 0, 8, 8, 8), "hat": box(32, 0, 8, 8, 8),
    "body": box(16, 16, 8, 12, 4), "jacket": box(16, 32, 8, 12, 4),
    "right_arm": box(40, 16, 4, 12, 4), "right_sleeve": box(40, 32, 4, 12, 4),
    "left_arm": box(32, 48, 4, 12, 4), "left_sleeve": box(48, 48, 4, 12, 4),
    "right_leg": box(0, 16, 4, 12, 4), "right_pants": box(0, 32, 4, 12, 4),
    "left_leg": box(16, 48, 4, 12, 4), "left_pants": box(0, 48, 4, 12, 4),
}

TONES = ["#e9bc98", "#c88b5f", "#8a5636"]


def shade(c, k):
    r, g, b, a = c
    f = 1 + k
    return (max(0, min(255, int(r * f))), max(0, min(255, int(g * f))), max(0, min(255, int(b * f))), a)


class Skin:
    def __init__(self, seed: int):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.rng = random.Random(seed)

    def paint(self, part, fn, jitter=0.05):
        for face, (x0, y0, w, h) in PARTS[part].items():
            for y in range(h):
                for x in range(w):
                    c = fn(face, x, y, w, h)
                    if c is None:
                        continue
                    if isinstance(c, str):
                        c = hexc(c)
                    if jitter and c[3] == 255:
                        c = shade(c, self.rng.uniform(-jitter, jitter))
                    self.img.putpixel((x0 + x, y0 + y), c)


def toward_back(face, x, w):
    """0 at the front edge of a side face, 1 at its back edge (the right face unwraps back-to-front)."""
    if face == "right":
        return 1 - x / max(1, w - 1)
    if face == "left":
        return x / max(1, w - 1)
    return 0.5


# ------------------------------------------------------------------ heads

def head(s: Skin, tone: str, hair: str | None, style: str, iris: str, extra=None):
    skin = hexc(tone)
    brow = hexc(hair) if hair else shade(skin, -0.35)
    lip = shade(skin, -0.22)

    def fn(face, x, y, w, h):
        if extra:
            c = extra(face, x, y)
            if c:
                return c
        hc = hexc(hair) if hair else None
        if hc and hair_at(style, face, x, y, w):
            return shade(hc, -0.12) if (x + y) % 5 == 0 else hc
        if face == "front":
            if y == 3 and x in (1, 2, 5, 6):
                return brow
            if y == 4:
                if x in (1, 6):
                    return "#f4f1ea"
                if x in (2, 5):
                    return iris
            if y == 5 and x in (3, 4):
                return shade(skin, -0.12)
            if y == 6 and x in (3, 4):
                return lip
        if face == "bottom":
            return shade(skin, -0.15)
        return skin

    s.paint("head", fn, jitter=0.02)


def hair_at(style, face, x, y, w):
    if style == "bald":
        return False
    back = toward_back(face, x, w)
    if face == "top":
        return True
    if face == "bottom":
        return False
    if face == "back":
        return y <= {"short": 5, "long": 7, "knot": 5, "tail": 6}[style]
    if face == "front":
        if style == "long":
            return y == 0 or (y <= 2 and x in (0, 7))
        return y == 0 or (y == 1 and x in (0, 7))
    # sides
    limit = {"short": 2 + 3 * back, "long": 3 + 4 * back, "knot": 2 + 3 * back, "tail": 2 + 4 * back}[style]
    return y <= limit


# ------------------------------------------------------------------ clothes

def body(s: Skin, fn):
    s.paint("body", fn)


def limbs(s: Skin, arm_fn, leg_fn):
    s.paint("right_arm", arm_fn)
    s.paint("left_arm", arm_fn)
    s.paint("right_leg", leg_fn)
    s.paint("left_leg", leg_fn)


def air(seed, tone):
    s = Skin(seed)
    arrow = hexc("#3c7fd8")

    def tattoo(face, x, y):
        if face == "top" and x in (3, 4):
            return arrow
        if face == "back" and x in (3, 4) and y <= 6:
            return arrow
        if face == "front" and ((x in (3, 4) and y <= 2) or (y == 2 and x in (2, 5))):
            return arrow
        return None

    head(s, tone, None, "bald", "#5a5a66", tattoo)
    yellow, orange, dark = hexc("#f2aa22"), hexc("#d9581c"), hexc("#8a3a14")

    def robe(face, x, y, w, h):
        if face in ("top", "bottom"):
            return orange
        if y == 0 or y == 1 and face == "front" and x in (3, 4):
            return orange  # collar
        if face == "front" and abs((x - 1) - (y - 1) * 0.6) < 1.1:
            return orange  # sash across the chest
        if y in (8, 9):
            return dark if y == 9 and face == "front" and x in (3, 4) else orange
        return yellow

    body(s, robe)

    def arm(face, x, y, w, h):
        if face == "bottom" or y >= 10:
            return tone
        if face == "top" or y <= 4:
            return orange
        return yellow if y < 9 else orange

    def leg(face, x, y, w, h):
        if face == "bottom" or y >= 10:
            return "#6a4426"
        return yellow if y <= 1 else orange

    limbs(s, arm, leg)
    return s.img


def water(seed, tone, hair):
    s = Skin(seed)
    head(s, tone, hair, "tail", "#2a5fae")
    blue, dark, fur, belt = hexc("#2d5ea8"), hexc("#1d3c72"), hexc("#ecf0f3"), hexc("#3a2a20")

    def parka(face, x, y, w, h):
        if face == "top":
            return fur
        if face == "bottom" or y >= 10:
            return fur  # fur hem
        if y == 0:
            return fur  # fur collar
        if y == 7:
            return belt
        if face == "front" and x in (3, 4) and 1 <= y <= 6:
            return dark  # opening
        return blue

    body(s, parka)

    def arm(face, x, y, w, h):
        if face == "bottom" or y >= 10:
            return tone
        if y == 9:
            return fur  # cuff
        return blue if y >= 1 else dark

    def leg(face, x, y, w, h):
        if face == "bottom":
            return "#3a2a20"
        if y >= 9:
            return fur if y == 9 else "#5a3e2a"
        return "#2a3350"

    limbs(s, arm, leg)
    return s.img


def fire(seed, tone, hair):
    s = Skin(seed)
    gold = hexc("#d9a838")

    def knot(face, x, y):
        if face == "top" and x in (3, 4) and y in (3, 4):
            return gold
        return None

    head(s, tone, hair, "knot", "#c88a1a", knot)
    red, black, dark = hexc("#8e1c1c"), hexc("#241414"), hexc("#5a1010")

    def tunic(face, x, y, w, h):
        if face in ("top", "bottom"):
            return black
        if y <= 1:
            return gold if y == 1 and face == "front" and 2 <= x <= 5 else black  # shoulder piece and collar
        if y == 8:
            return gold  # belt
        if y >= 10:
            return gold if y == 11 else red
        if face == "front" and x in (3, 4):
            return dark
        return red

    body(s, tunic)

    def arm(face, x, y, w, h):
        if face == "bottom" or y >= 10:
            return tone
        if y <= 3:
            return black
        return gold if y == 9 else red

    def leg(face, x, y, w, h):
        if face == "bottom" or y >= 9:
            return black
        return "#3a1414" if y > 1 else dark

    limbs(s, arm, leg)
    return s.img


def earth(seed, tone, hair):
    s = Skin(seed)
    head(s, tone, hair, "short", "#4a6a2a")
    green, dark, tan, belt = hexc("#3f7a35"), hexc("#2a5424"), hexc("#c8a65a"), hexc("#5a3a20")

    def tunic(face, x, y, w, h):
        if face in ("top", "bottom"):
            return dark
        if y == 0:
            return tan
        if y == 7:
            return belt
        if face == "front" and (x + y) in (5, 6) and y < 7:
            return tan  # the wrap-over of the tunic
        if y >= 10:
            return tan
        return green

    body(s, tunic)

    def arm(face, x, y, w, h):
        if face == "bottom" or y >= 10:
            return tone
        if y in (6, 8):
            return tan  # wraps
        return green if y <= 5 else dark

    def leg(face, x, y, w, h):
        if face == "bottom" or y >= 9:
            return "#4a2e1a"
        return "#9a7a48"

    limbs(s, arm, leg)
    return s.img


def soldier(seed, tone, trim):
    s = Skin(seed)
    helm, ridge, mask = hexc("#3a1212"), hexc("#8a1a1a"), hexc("#2a2626")

    def helmet(face, x, y):
        if face == "top":
            return ridge if x in (3, 4) else helm
        if face in ("back", "right", "left"):
            return helm if y <= 6 else None
        if face == "front":
            if y <= 1:
                return helm
            if y == 4 and x in (1, 2, 5, 6):
                return None  # eye holes (the eyes show)
            if y >= 2:
                return mask if not (y == 6 and x in (2, 3, 4, 5)) else hexc("#d9d4c8")  # teeth of the mask
        return None

    head(s, tone, None, "bald", "#2a1a0a", helmet)
    red, black, gold = hexc("#7a1414"), hexc("#1c1010"), hexc(trim)

    def armour(face, x, y, w, h):
        if face in ("top", "bottom"):
            return red
        if y <= 2:
            return red if face != "front" or x not in (3, 4) else gold
        if y == 8:
            return black
        if face == "front" and y in (3, 5) and 1 <= x <= 6:
            return shade(red, -0.25)  # plates
        if y >= 9:
            return red if (x % 2 == 0) else shade(red, -0.2)  # tassets
        return red

    body(s, armour)

    def arm(face, x, y, w, h):
        if face == "bottom" or y >= 10:
            return black  # gloves
        if y <= 3:
            return red if y else gold  # pauldron
        return black

    def leg(face, x, y, w, h):
        if face == "bottom" or y >= 9:
            return black
        return red if y <= 4 else black

    limbs(s, arm, leg)
    return s.img


HAIRS = ["#2a1a12", "#5a3a22", "#141010"]


def skins():
    """{name: image} for every NPC skin."""
    out = {}
    for n in range(3):
        tone = TONES[n]
        out[f"air_{n}"] = air(100 + n, tone)
        out[f"water_{n}"] = water(200 + n, tone, HAIRS[n % 2])
        out[f"fire_{n}"] = fire(300 + n, tone, "#141010" if n != 1 else "#3a2216")
        out[f"earth_{n}"] = earth(400 + n, tone, HAIRS[(n + 1) % 3])
        out[f"soldier_{n}"] = soldier(500 + n, tone, ["#c89a2a", "#9a9a9a", "#d9a838"][n])
    return out


EGG_COLORS = {"air": ("#f2aa22", "#3c7fd8"), "water": ("#2d5ea8", "#ecf0f3"), "fire": ("#8e1c1c", "#d9a838"),
              "earth": ("#3f7a35", "#c8a65a"), "soldier": ("#3a1212", "#c8281c")}
EGG_IDS = {"air": "air_bender", "water": "water_bender", "fire": "fire_bender", "earth": "earth_bender",
           "soldier": "fire_nation_soldier"}


def egg(base: str, spot: str) -> Image.Image:
    """A 16x16 spawn egg: an egg shape in the base colour with spots, outlined, lit from the top left."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    b, sp, line = hexc(base), hexc(spot), hexc("#1a1418")
    cells = set()
    for y in range(16):
        for x in range(16):
            # an egg: narrower at the top
            cy = 8.6
            ry = 6.4
            rx = 4.6 + 0.9 * (y - 2) / 12
            if ((x + 0.5 - 8) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1:
                cells.add((x, y))
    spots = {(6, 5), (9, 7), (7, 10), (10, 11), (5, 8)}
    for (x, y) in cells:
        c = b
        if (x, y) in spots or (x + 1, y) in spots:
            c = sp
        elif x < 8 and y < 8 and ((x - 1, y) not in cells or (x, y - 1) not in cells):
            c = shade(b, 0.3)
        elif x > 9 and y > 9:
            c = shade(b, -0.25)
        img.putpixel((x, y), c)
    for y in range(16):
        for x in range(16):
            if (x, y) in cells:
                continue
            if any((x + dx, y + dy) in cells for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                img.putpixel((x, y), line)
    return img


# ------------------------------------------------------------------ story characters (drawn pixel by pixel)
# Hama (slim model), Iroh and the friendly Northern Water Tribe villagers. Every face of every part is a small grid
# of palette letters ('.' = leave as it is: transparent on the outer layer), or a rule that picks a letter per pixel.
# The outer layer carries the volume: hair, buns, beards, collars, sashes and the skirts of long robes.

SLIM_PARTS = dict(PARTS, right_arm=box(40, 16, 3, 12, 4), right_sleeve=box(40, 32, 3, 12, 4),
                  left_arm=box(32, 48, 3, 12, 4), left_sleeve=box(48, 48, 3, 12, 4))
MIRROR_FACES = {"front": "front", "back": "back", "top": "top", "bottom": "bottom", "right": "left", "left": "right"}


def mirror(rows: str) -> str:
    return " ".join(r[::-1] for r in rows.split())


class Drawn:
    def __init__(self, palette: dict[str, str], slim: bool = False):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.pal = {k: hexc(v) for k, v in palette.items()}
        self.parts = SLIM_PARTS if slim else PARTS

    def grid(self, part: str, face: str, rows: str) -> None:
        x0, y0, w, h = self.parts[part][face]
        rows = rows.split()
        assert len(rows) == h and all(len(r) == w for r in rows), (part, face, [len(r) for r in rows])
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch != ".":
                    self.img.putpixel((x0 + x, y0 + y), self.pal[ch])

    def fill(self, part: str, fn, faces=None) -> None:
        """fn(face, x, y, w, h) -> palette letter, or None / '.' to leave the pixel."""
        for face, (x0, y0, w, h) in self.parts[part].items():
            if faces and face not in faces:
                continue
            for y in range(h):
                for x in range(w):
                    k = fn(face, x, y, w, h)
                    if k and k != ".":
                        self.img.putpixel((x0 + x, y0 + y), self.pal[k])

    def mirror_part(self, src: str, dst: str) -> None:
        """Copy a limb onto the other one, mirrored (outer side stays outside)."""
        for face, (x0, y0, w, h) in self.parts[src].items():
            dx0, dy0, _, _ = self.parts[dst][MIRROR_FACES[face]]
            for y in range(h):
                for x in range(w):
                    self.img.putpixel((dx0 + w - 1 - x, dy0 + y), self.img.getpixel((x0 + x, y0 + y)))


HAMA_PALETTE = {
    # skin: highlight, light, base, shade, deep shade, wrinkle, lips, mouth line
    "h": "#c99e7a", "L": "#b98c69", "S": "#a67858", "s": "#916347", "d": "#774e38", "w": "#865a41",
    "l": "#6e3b33", "m": "#4a2622",
    # eyes: dim white, pupil
    "i": "#4a3836", "k": "#1a1113",
    # silver-white hair, grey brows
    "W": "#f7f7f9", "H": "#e0e1e7", "G": "#c2c4cd", "g": "#9fa2ae", "D": "#7b7f8c", "b": "#5e5a62",
    # dark hair stick
    "P": "#22161a", "p": "#4e3834",
    # plum robe: highlight, light, base, shade, deep
    "u": "#8c3f63", "U": "#743252", "R": "#5f2644", "r": "#4a1b35", "q": "#331025",
    # lighter maroon inner collar / lining
    "V": "#b65466", "C": "#983a4e", "c": "#76283a",
    # charcoal sash
    "x": "#59514f", "N": "#403a3c", "B": "#2c2729", "n": "#1c181a",
    # shoes
    "E": "#3e2e2a", "F": "#2b1f1c", "f": "#1a1210",
}


def hama() -> Image.Image:
    s = Drawn(HAMA_PALETTE, slim=True)
    # ---- head: a gaunt old face, narrow cold eyes under sharp slanted brows, thin downturned mouth
    s.grid("head", "front", """
        DgGHHGgD
        gSLhhLSg
        sbLhhLbs
        sbbSSbbs
        sikLLkis
        dLwSswLd
        dswllwsd
        dsSSSSsd""")
    right = """
        GHHWHHGg
        gGHHWHGg
        DgGHGgSs
        DggsSSLs
        DDgdsSSs
        DDgssSSd
        DDsSSSsd
        sDsssdsd"""
    s.grid("head", "right", right)
    s.grid("head", "left", mirror(right))
    s.grid("head", "back", """
        GHHWWHHG
        gGHHHHGg
        DgGHHGgD
        DDgGGgDD
        DDgGGgDD
        DDDggDDD
        sDDDDDDs
        ssDDDDss""")
    s.fill("head", lambda f, x, y, w, h: "g" if x in (0, 7) or (x + y) % 3 == 0 else "G", faces=["top"])
    s.fill("head", lambda f, x, y, w, h: "D" if y < 3 else "d", faces=["bottom"])
    # hat: the hair combed back from a centre part, the two small loops at the temples, the bun and its stick
    s.grid("hat", "top", """
        gGGHGGGg
        gGHGHHGg
        GHWHWHHG
        GHWHWWHG
        gHHGHWHg
        gGHgHHGg
        gGGgGHGg
        gGHgHHGg""")
    s.grid("hat", "front", """
        gGHHHHGg
        ........
        ........
        G......G
        g......g
        D......D
        ........
        ........""")
    hat_right = """
        GHHWHHGG
        gGHHWHG.
        ......G.
        .....G.G
        ......gg
        .......D
        ........
        ........"""
    s.grid("hat", "right", hat_right)
    s.grid("hat", "left", mirror(hat_right))
    s.grid("hat", "back", """
        GHHWWHHP
        ..DGGDP.
        .DGHWpD.
        .gHWpGg.
        .gGHGgD.
        .DgGgDD.
        ..DDDD..
        ........""")
    # ---- body: crossed collar with the lighter inner collar at the neck, wide charcoal sash with a cord
    s.grid("body", "front", """
        UqCssCqU
        UUqCCqUU
        RUUUqUUR
        RRUquURR
        RRRquRRR
        rRquRRRr
        NNNNNNNN
        BBBcVcBB
        nnnnnnnn
        rRqURRRr
        rRqURRrr
        rrqURrrr""")
    s.grid("body", "back", """
        UUcCCcUU
        UUUccUUU
        RUUUUUUR
        RRUUUURR
        rRRRRRRr
        rRRRRRRr
        NNNNNNNN
        BBBBBBBB
        nnnnnnnn
        rRRrRRRr
        rRrRRrRr
        rrrRrrrr""")
    side = """
        UUUU
        RUUR
        RRRR
        RRRR
        rRRr
        rRRr
        NNNN
        BBBB
        nnnn
        rRRr
        rRrr
        rrRr"""
    s.grid("body", "right", side)
    s.grid("body", "left", mirror(side))
    s.fill("body", lambda f, x, y, w, h: "C" if 2 <= x <= 5 and y in (1, 2) else "U", faces=["top"])
    s.fill("body", lambda f, x, y, w, h: "q", faces=["bottom"])
    s.grid("jacket", "front", """
        .qC..Cq.
        ..qCCq..
        ........
        ........
        ........
        ........
        NNNNNNNN
        BBBcVcBB
        nnnnnnnn
        rRqURRRr
        rRqURRrr
        ........""")
    s.grid("jacket", "back", """
        .cCCCCc.
        ........
        ........
        ........
        ........
        ..xNNN..
        NNxBBnNN
        BBccccBB
        nnNBBnnn
        rRnnnnRr
        rRrRRrRr
        ........""")
    # (the bottom row stays empty: it would overlap the top of the skirt on the legs and flicker)
    jside = """
        ....
        ....
        ....
        ....
        ....
        ....
        NNNN
        BBBB
        nnnn
        rRRr
        rRrr
        ...."""
    s.grid("jacket", "right", jside)
    s.grid("jacket", "left", mirror(jside))

    # ---- arms (slim): sleeves to the wrists with a lined cuff, thin old hands
    def arm(face, x, y, w, h):
        if face == "top":
            return "U"
        if face == "bottom":
            return "s"
        if y == 10:
            return {"front": "S", "back": "s", "right": "S", "left": "s"}[face]
        if y == 11:
            return {"front": "L", "back": "s", "right": "S", "left": "d"}[face]
        if y == 9:
            return "q"
        if y <= 1:
            return "U" if face in ("front", "right") else "R"
        if face == "left":
            return "r"
        return "R" if y < 7 else "r"

    s.fill("right_arm", arm)

    def sleeve(face, x, y, w, h):
        if face in ("top", "bottom") or y >= 10:
            return None
        if y == 9:
            return "c"
        if face == "left":  # the inner side, in the shadow of the body
            return "r" if y > 1 else "R"
        if y <= 1:
            return "u" if face == "front" and x == 1 and y == 0 else "U"
        if face == "front":  # lit along the outer edge, shaded along the inner one
            return ("U" if y < 5 else "R") if x == 0 else "R" if x == 1 else "r"
        if face == "right":  # the outer side: a long fold of the wide sleeve
            if (x, y) in ((2, 4), (2, 5), (1, 6), (1, 7)):
                return "r"
            return "U" if x == 3 and y < 6 else "R" if y < 8 else "r"
        if face == "back" and x == 2 and y >= 4:
            return "q"
        return "R" if y < 6 else "r"

    s.fill("right_sleeve", sleeve)
    s.mirror_part("right_arm", "left_arm")
    s.mirror_part("right_sleeve", "left_sleeve")

    # ---- legs: the robe to the ankles (the outer layer makes them one long skirt), dark shoes
    def leg(face, x, y, w, h):
        if face == "bottom":
            return "f"
        if face == "top":
            return "r"
        if y == 11:
            return {"front": "E" if x in (1, 2) else "F", "back": "f"}.get(face, "F")
        return "q" if face == "left" else "r"

    s.fill("right_leg", leg)

    def skirt(face, x, y, w, h):
        if face in ("top", "bottom") or y == 11:
            return None
        if y == 10:
            return "c"
        if face == "left":
            return "q"
        if face == "front":
            # the robe's front edge; column 3 overlaps the other leg's column 0 (same colour there, so no flicker)
            return ("rUqU" if y < 4 else "rRqU" if y < 7 else "rrqU")[x]
        if face == "back":
            return "rRrr"[x] if y < 6 else "rrqr"[x]
        return "R" if x in (1, 2) and y < 7 else "r"

    s.fill("right_pants", skirt)
    s.mirror_part("right_leg", "left_leg")
    s.mirror_part("right_pants", "left_pants")

    # the left leg is not a mirror where the robe's front edge runs: a fold instead
    def left_skirt(face, x, y, w, h):
        if face == "front" and y < 10:
            return ("UUrR" if y < 4 else "URrr" if y < 7 else "Urqr")[x]
        return None

    s.fill("left_pants", left_skirt, faces=["front"])
    return s.img


IROH_PALETTE = {
    # light tan skin, rosy cheeks and nose
    "h": "#f3cda6", "L": "#e6b88f", "S": "#d4a27b", "s": "#bb8865", "d": "#9b6a4c",
    "o": "#df9580", "p": "#eba88c", "P": "#c47f69", "m": "#6e3a30",
    # warm dark eyes
    "e": "#f1ebe2", "k": "#2a1b14", "i": "#5c3b26",
    # warm grey hair and beard, the red tie of the topknot
    "W": "#f4f2ed", "H": "#dedad2", "G": "#c0bbb2", "g": "#9f9990", "D": "#7c766e", "z": "#4a1a12",
    # maroon tunic: highlight, light, base, shade, deep
    "A": "#a03b34", "B": "#8e312f", "R": "#782727", "r": "#5f1e21", "q": "#461518",
    # darker red-brown trim
    "Y": "#7c3c2c", "T": "#5e2b1f", "t": "#431b12",
    # khaki undershirt
    "J": "#ecdcb5", "K": "#d6c196", "j": "#b59f77",
    # olive-brown sash
    "Z": "#ab9760", "V": "#8f7c48", "v": "#726136", "u": "#574a28", "U": "#3d331c",
    # dark brown trousers
    "E": "#634937", "b": "#4c3627", "x": "#39281c", "X": "#281b12",
    # boots
    "w": "#45342a", "Q": "#2e221b", "c": "#19120e",
}


IROH_FRONT = """
    RTJJJJTR
    RrTKKTrR
    rRRTTBRr
    rRBBTYBr
    rBBTYBBr
    rBBTYBRr
    rRTYRRrr
    qrTYrrrq
    VVVVVZVu
    uvvvUVuU
    qrTYrvur
    qrTYrvuq"""


def iroh() -> Image.Image:
    s = Drawn(IROH_PALETTE)
    # ---- head: bald crown, grey hair round the sides and back, bushy brows, big rosy nose, full beard
    s.grid("head", "front", """
        LhhhhhhL
        SLhhhhLS
        SLLLLLLS
        sHWLLWHs
        GekLLkeG
        GoSppSoG
        GHWHHWHG
        GggDDggG""")
    right = """
        LhhhhhLS
        SLLLLLLS
        SSSSSSSS
        gGgSsSSs
        GGgsdSSG
        GGGssSGG
        GGGGSGGG
        gGGGGGGG"""
    s.grid("head", "right", right)
    s.grid("head", "left", mirror(right))
    s.grid("head", "back", """
        SLhGGhLS
        SLLGgLLS
        SSSGgSSS
        gGgzzgGg
        GGHGGHGG
        GGGgGGGG
        gGGGGGGg
        DgGggGgD""")
    s.grid("head", "top", """
        SLLHGLLS
        LLhGghLL
        LhhWhhhL
        LhWhhhhL
        LhhhhhhL
        LLhhhhLL
        SLLhhLLS
        SLLLLLLS""")
    s.fill("head", lambda f, x, y, w, h: "g" if y < 5 else "G", faces=["bottom"])
    # hat: sideburns and beard with volume, bushy hair at the sides and back, the topknot
    s.grid("hat", "front", """
        ........
        ........
        ........
        ........
        G......G
        G......G
        GH....HG
        Ggg..ggG""")
    hat_right = """
        ........
        ........
        ........
        gG......
        GGg.....
        GgG...HG
        GGgG.GHG
        gGGgGgGH"""
    s.grid("hat", "right", hat_right)
    s.grid("hat", "left", mirror(hat_right))
    s.grid("hat", "back", """
        ...HG...
        ...WG...
        ...Gg...
        gGgzzgGg
        GGgGGgGG
        GGGgGGGG
        gGGGGGGg
        ........""")
    s.fill("hat", lambda f, x, y, w, h: "g" if y < 5 else "G", faces=["bottom"])

    # ---- body: crossed tunic over the khaki undershirt, the round belly (lit in the middle, shadowed under it and at
    # the flanks), the wide sash with its knot and hanging ends
    front = IROH_FRONT
    s.grid("body", "front", front)
    s.grid("body", "back", """
        BBTTTTBB
        RBBTTBBR
        RBBBBBBR
        rRBBBBRr
        rRRBBRRr
        rRRRRRRr
        rRRRRRRr
        qrRrrRrq
        VVVVVVVV
        uvvvvvvu
        rRrRRrRr
        qrrRrrrq""")
    side = """
        BBBB
        RBBR
        RRRR
        rRRr
        rRRr
        rRRr
        rRRr
        qrrq
        VVVV
        uvvu
        rRRr
        qrrq"""
    s.grid("body", "right", side)
    s.grid("body", "left", mirror(side))
    s.fill("body", lambda f, x, y, w, h: "T" if 2 <= x <= 5 and y in (1, 2) else "B", faces=["top"])
    s.fill("body", lambda f, x, y, w, h: "q", faces=["bottom"])
    # the outer layer: the tunic over the undershirt (the V stays open), the beard's tip on the chest, the sash
    # with its knot and hanging ends
    rows = [list(r) for r in front.split()]
    for y in range(12):
        for x in range(8):
            if rows[y][x] in "KJj" or y == 11:
                rows[y][x] = "."
    rows[0][3], rows[0][4] = "G", "g"
    s.grid("jacket", "front", " ".join("".join(r) for r in rows))
    s.grid("jacket", "back", """
        .BTTTTB.
        ........
        ........
        ........
        ........
        ........
        ........
        ........
        VVVVVVVV
        uvvvvvvu
        rRrRRrRr
        ........""")
    jside = """
        ....
        ....
        ....
        ....
        ....
        ....
        ....
        ....
        VVVV
        uvvu
        rRRr
        ...."""
    s.grid("jacket", "right", jside)
    s.grid("jacket", "left", mirror(jside))

    # ---- arms: wide sleeves with dark trim, khaki undersleeve at the wrist
    def arm(face, x, y, w, h):
        if face == "top":
            return "B"
        if face == "bottom":
            return "s"
        if y >= 10:
            if y == 10:
                return "S" if face in ("front", "right") else "s"
            return {"front": "L", "right": "S", "left": "s", "back": "s"}[face]
        if y == 9:
            return "K" if face in ("front", "right") else "j"
        if y == 8:
            return "T"
        if face == "left":
            return "r"
        return "B" if y <= 1 else "R" if y < 6 else "r"

    s.fill("right_arm", arm)

    def sleeve(face, x, y, w, h):
        if face in ("top", "bottom"):
            return "B" if face == "top" else None
        if y >= 9:
            return None
        if y == 8:
            return "T" if face != "left" else "t"
        if y == 7:
            return "Y" if face in ("front", "right") else "T"
        if face == "left":  # the inner side, in the shadow of the body
            return "r" if y > 1 else "R"
        if y <= 1:
            return "A" if face == "right" and x == 2 and y == 0 else "B"
        if face == "front":  # lit along the outer edge, shaded along the inner one
            return ("B" if y < 5 else "R") if x == 0 else "R" if x < 3 else "r"
        if face == "right":  # the outer side: a fold of the wide sleeve
            if (x, y) in ((2, 3), (2, 4), (1, 5), (1, 6)):
                return "r"
            return "B" if x == 3 and y < 5 else "R" if y < 6 else "r"
        return "R" if y < 5 else "r"

    s.fill("right_sleeve", sleeve)
    s.mirror_part("right_arm", "left_arm")
    s.mirror_part("right_sleeve", "left_sleeve")

    # ---- legs: loose dark trousers into boots, the tunic's skirt on the outer layer
    def leg(face, x, y, w, h):
        if face == "bottom":
            return "c"
        if face == "top":
            return "b"
        if y >= 9:
            if y == 9:
                return "w"
            return "w" if face == "front" and y == 11 and x in (1, 2) else "Q"
        if face == "left":
            return "x"
        if face == "front":
            return "xEbb"[x] if y < 6 else "xbbb"[x] if y < 8 else "xbbx"[x]
        if face == "back":
            return "bxbb"[x] if y < 6 else "xbbx"[x]
        return "E" if x in (1, 2) and y < 4 else "b" if x in (1, 2) else "x"

    s.fill("right_leg", leg)

    def skirt(face, x, y, w, h):
        if face in ("top", "bottom") or y > 9:
            return None
        if y >= 5:
            return "w" if y == 9 else None  # the boot cuff
        if y == 4:
            return "T" if face != "left" else "t"
        if face == "front":
            return "rRTY"[x]
        if face == "left":
            return "q"
        return "rRRr"[x] if face == "back" else "R" if x in (1, 2) else "r"

    s.fill("right_pants", skirt)
    s.mirror_part("right_leg", "left_leg")
    s.mirror_part("right_pants", "left_pants")
    s.fill("left_pants", lambda f, x, y, w, h: "YRrr"[x] if y < 4 else None, faces=["front"])
    s.grid("left_pants", "front", "\n".join([".vu.", ".vu.", ".vu.", ".UU."] + ["...."] * 8))
    return s.img


# Friendly Northern Water Tribe villagers: light-blue or navy parkas with white fur, a patterned hem band, fur-topped
# boots; darker tan skin. Hair keys are digits (1 highlight .. 4 deep).
TRIBE_COMMON = {
    "F": "#f4f2ed", "f": "#dcd8ce", "x": "#b6b0a4",  # fur
    "e": "#efebe5", "m": "#5a2c22", "l": "#9a5648", "r": "#b9705a",  # eye white, mouth, lips, blush
    "O": "#8a6142", "o": "#6c4a31", "Q": "#4c3221",  # boot leather
    "z": "#e6dcc4",  # bone bead
}
TRIBE = [
    {   # young woman: light-blue parka with navy trim, long coat over brown leggings
        "L": "#c58f66", "S": "#ab7552", "s": "#915d3f", "d": "#764731", "i": "#3a74b8", "b": "#3a2418",
        "1": "#6e4834", "2": "#4d3022", "3": "#352015", "4": "#25160e",
        "A": "#a9cdec", "B": "#86b5df", "C": "#6898c9", "E": "#4b79ab", "T": "#25406f", "t": "#1a2e52",
        "P": "#5c4434", "p": "#45321f",
    },
    {   # man: navy parka with light-blue trim, dark leather trousers
        "L": "#b57d55", "S": "#9a6541", "s": "#7f5134", "d": "#653e26", "i": "#2b558f", "b": "#20140d",
        "1": "#4a3426", "2": "#2e1f16", "3": "#1e140d", "4": "#120b07", "v": "#5c4a42",
        "A": "#40609a", "B": "#2e4878", "C": "#22375d", "E": "#182847", "T": "#86b5df", "t": "#6898c9",
        "P": "#4a3a30", "p": "#352920",
    },
    {   # elder: slate-blue parka with white pattern and a fur-rimmed hood, grey hair and beard
        "L": "#bd875f", "S": "#a26d4a", "s": "#875839", "d": "#6b432b", "i": "#3f6fa6", "b": "#9a978f",
        "1": "#eeece6", "2": "#cfccc4", "3": "#a9a59c", "4": "#86827a",
        "A": "#7486ad", "B": "#5a6c94", "C": "#465677", "E": "#33405a", "T": "#e8e4da", "t": "#25406f",
        "P": "#5e554c", "p": "#463f38",
    },
]


def tribe_head(s: Drawn, n: int) -> None:
    if n == 0:  # dark brown hair parted in the middle, loops at the temples, a long braid down the back
        s.grid("head", "front", """
            21122112
            22SLLS22
            2SLLLLS2
            S33SS33S
            SeiSSieS
            SrSssSrS
            SSSllSSS
            dSSSSSSd""")
        side = """
            21121122
            22212222
            32222LS2
            3322SLSS
            33222sSS
            3322SSSS
            33223SSs
            432233sd"""
        s.grid("head", "right", side)
        s.grid("head", "left", mirror(side))
        s.grid("head", "back", """
            21122112
            22122122
            32222223
            32212223
            33222233
            33222233
            43222234
            44322344""")
        s.fill("head", lambda f, x, y, w, h: "32122123"[x], faces=["top"])
        s.fill("head", lambda f, x, y, w, h: "3" if y < 4 else "d", faces=["bottom"])
        s.grid("hat", "front", """
            21122112
            ........
            2......2
            2......2
            3......3
            3......3
            ........
            ........""")
        hat_side = """
            21121122
            22212221
            ......22
            .....3.2
            .....3.3
            ......33
            ........
            ........"""
        s.grid("hat", "right", hat_side)
        s.grid("hat", "left", mirror(hat_side))
        s.grid("hat", "back", """
            21122112
            ...12...
            ...31...
            ...13...
            ...31...
            ...13...
            ...31...
            ...13...""")
        s.fill("hat", lambda f, x, y, w, h: ("22112212" if y % 3 else "32122123")[x], faces=["top"])
    elif n == 1:  # shaved sides, a strip of hair over the top gathered into a wolf tail
        s.grid("head", "front", """
            vv1221vv
            SSSSSSSS
            SSLLLLSS
            SbbSSbbS
            SeiSSieS
            SSSssSSS
            SsSmmSsS
            dSSSSSSd""")
        side = """
            vvvvvvvv
            vvvvvvvv
            vvvvvvSS
            vvvSsSSS
            vvvsdSLS
            vvvssSSS
            vvvSSSSS
            vvSSSSSd"""
        s.grid("head", "right", side)
        s.grid("head", "left", mirror(side))
        s.grid("head", "back", """
            vv2112vv
            vv3223vv
            vv3333vv
            vvvvvvvv
            vvvvvvvv
            vvvvvvvv
            vvvvvvvv
            SvvvvvvS""")
        s.fill("head", lambda f, x, y, w, h: ("2112"[x - 2] if y % 3 else "2332"[x - 2]) if 2 <= x <= 5 else "v",
               faces=["top"])
        s.fill("head", lambda f, x, y, w, h: "d", faces=["bottom"])
        s.grid("hat", "back", """
            ........
            ...12...
            ...zz...
            ...21...
            ...12...
            ...32...
            ....3...
            ........""")
    else:  # grey hair, grey brows and a short grey beard under a fur-rimmed hood
        s.grid("head", "front", """
            21122112
            2SLLLLS2
            SsSLLSsS
            SbbSSbbS
            SeiSSieS
            SrSssSrS
            S21mm12S
            22222222""")
        side = """
            21121122
            22222222
            3222SSSS
            3322SLSS
            3322sSSS
            3322SSS2
            33222S22
            43322222"""
        s.grid("head", "right", side)
        s.grid("head", "left", mirror(side))
        s.fill("head", lambda f, x, y, w, h: "2" if (x + y) % 3 else "3", faces=["back", "top"])
        s.fill("head", lambda f, x, y, w, h: "3", faces=["bottom"])
        # the hood: parka cloth all round, white fur round the face
        s.grid("hat", "front", """
            FfFFFFfF
            F......F
            f......f
            F......F
            F......f
            f......F
            F......F
            x......x""")
        hood_side = """
            CBBABBfF
            CBBBBBFf
            CCBBBBfF
            CCBBBBFF
            ECBBBBfF
            ECCBBBFf
            ECCCBBfF
            EECCCBxx"""
        s.grid("hat", "right", hood_side)
        s.grid("hat", "left", mirror(hood_side))
        s.grid("hat", "back", """
            CBBAABBC
            CBBBBBBC
            CBBBBBBC
            CCBBBBCC
            CCBBBBCC
            ECCBBCCE
            ECCCCCCE
            EEECCEEE""")
        s.grid("hat", "top", """
            CBBBBBBC
            BBAAABBB
            BAAAAABB
            BBAAABBB
            BBBABBBB
            CBBBBBBC
            fFFfFFfF
            FfFFfFFf""")


def tribe(n: int) -> Image.Image:
    s = Drawn(dict(TRIBE_COMMON, **TRIBE[n]))
    tribe_head(s, n)
    long_coat = n != 1
    # ---- parka: fur collar, the front panel with its trimmed edge, a patterned band above the fur hem
    s.grid("body", "front", """
        FfFFFFfF
        CBAATBBC
        CBAATEBC
        CBBBTEBC
        CBBBTEBC
        CBBBTECC
        CBBBTECC
        CCBBTECE
        TTTTTTTT
        TzTTzTTz""".replace("TzTTzTTz", "tTFtTFtT" if n != 2 else "TtFtTtFt") + """
        FfFFFFfF
        fxfffxfx""")
    s.grid("body", "back", """
        FfFFFFfF
        CBAAABBC
        CBBAABBC
        CBBBBBBC
        CBBBBBBC
        CCBBBBCC
        CCBBBBCC
        ECCBBCCE
        TTTTTTTT
        tTFtTFtT
        FfFFFFfF
        fxfffxfx""")
    side = """
        FfFF
        CBBC
        CBBC
        CBBC
        CBBC
        CBBC
        CCBC
        ECCE
        TTTT
        tTFt
        FfFF
        fxff"""
    s.grid("body", "right", side)
    s.grid("body", "left", mirror(side))
    s.fill("body", lambda f, x, y, w, h: "F" if f == "top" else "x", faces=["top", "bottom"])
    if n == 0:  # her braid runs down the back of the parka
        s.grid("jacket", "back", """
            FFf13fFF
            ...31...
            ...13...
            ...31...
            ...13...
            ...31...
            ...zz...
            ...23...
            ...32...
            ........
            ........
            ........""")
    else:
        s.grid("jacket", "back", "FFfFFfFF " + "........ " * 11)
    s.grid("jacket", "front", "FfFFFFfF " + "........ " * 11)
    s.grid("jacket", "right", "FfFF " + ".... " * 11)
    s.grid("jacket", "left", "FFfF " + ".... " * 11)
    if long_coat:  # the fur hem sits on the legs instead
        for face in ("front", "back", "right", "left"):
            x0, y0, w, h = s.parts["body"][face]
            for y in (10, 11):
                for x in range(w):
                    s.img.putpixel((x0 + x, y0 + y), s.img.getpixel((x0 + x, y0 + 7)))

    # ---- sleeves with fur cuffs, bare hands
    def arm(face, x, y, w, h):
        if face == "top":
            return "B"
        if face == "bottom":
            return "s"
        if y >= 10:
            return "S" if face in ("front", "right") else "s"
        if y == 9:
            return "F" if face != "left" else "f"
        if y == 8:
            return "T" if face != "left" else "t"
        if face == "left":
            return "C"
        return "A" if y <= 1 and face != "back" else "B" if y < 6 else "C"

    s.fill("right_arm", arm)
    s.fill("right_sleeve", lambda f, x, y, w, h: ("F" if f != "left" else "f") if y == 9 and f not in ("top", "bottom") else None)
    s.mirror_part("right_arm", "left_arm")
    s.mirror_part("right_sleeve", "left_sleeve")

    # ---- legs: trousers into fur-topped boots; the long coats go on to the knees with their fur hem
    def leg(face, x, y, w, h):
        if face == "bottom":
            return "Q"
        if face == "top":
            return "p"
        if y >= 8:
            if y == 8:
                return "F" if face != "left" else "f"
            return "O" if face == "front" and y == 9 else "o" if y < 11 else "Q"
        return "P" if face in ("front", "right") and x in (1, 2) else "p"

    s.fill("right_leg", leg)

    def coat(face, x, y, w, h):
        if face in ("top", "bottom") or y > 8:
            return None
        if y == 8:
            return "F" if face != "left" else "f"  # boot fur, with volume
        if not long_coat:
            return None
        if y > 5:
            return None
        if y == 5:
            return "fF"[(x + y) % 2]
        if y == 4:
            return "f" if face == "left" else "x" if (x + y) % 3 == 0 else "F"
        if y == 3:
            return "T"
        if face == "front":
            return "CBBT"[x]
        return "C" if face == "left" else "BBCC"[x] if face == "back" else "CBBC"[x]

    s.fill("right_pants", coat)
    s.mirror_part("right_leg", "left_leg")
    s.mirror_part("right_pants", "left_pants")
    if long_coat:  # the front edge only on the right leg's half
        s.fill("left_pants", lambda f, x, y, w, h: "TBBC"[x] if y < 3 else None, faces=["front"])
    return s.img


# ------------------------------------------------------------------ dialogue portraits (48x48, transparent background)
# Head-and-shoulders busts of Hama and Iroh in the palettes of their skins, drawn from shaded shapes (light from the
# upper left) and outlined like the item icons.

class Portrait:
    def __init__(self, palette: dict[str, str]):
        self.img = Image.new("RGBA", (48, 48), (0, 0, 0, 0))
        self.pal = {k: hexc(v) for k, v in palette.items()}

    def put(self, x: int, y: int, key: str) -> None:
        if 0 <= x < 48 and 0 <= y < 48 and key:
            self.img.putpixel((x, y), self.pal[key])

    def region(self, inside, colour) -> None:
        """Paint every pixel whose centre passes inside(x, y) with colour(x, y) (a palette key or None)."""
        for y in range(48):
            for x in range(48):
                if inside(x + 0.5, y + 0.5):
                    self.put(x, y, colour(x + 0.5, y + 0.5))

    def pixels(self, pts: str, key: str) -> None:
        """'x,y x,y ...'"""
        for pt in pts.split():
            x, y = pt.split(",")
            self.put(int(x), int(y), key)

    def outline(self, key: str) -> None:
        src = self.img.copy()
        for y in range(48):
            for x in range(48):
                if src.getpixel((x, y))[3]:
                    continue
                if any(0 <= x + dx < 48 and 0 <= y + dy < 48 and src.getpixel((x + dx, y + dy))[3]
                       for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    self.img.putpixel((x, y), self.pal[key])


def ell(cx, cy, rx, ry):
    return lambda x, y: ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1


def lit(x, y, cx, cy, rx, ry, tones: str, bias=0.0) -> str:
    """The tone (dark .. light letters) of a point on a shaded ellipse, light from the upper left and the front."""
    nx, ny = (x - cx) / rx, (y - cy) / ry
    nz = math.sqrt(max(0.0, 1 - nx * nx - ny * ny))
    b = -0.45 * nx - 0.5 * ny + 0.55 * nz + bias  # about -0.5 .. 1
    i = int((b + 0.35) / 1.25 * len(tones))
    return tones[max(0, min(len(tones) - 1, i))]


def portrait_iroh() -> Image.Image:
    pal = dict(IROH_PALETTE, o="#e0907c", O="#2a1810")
    pt = Portrait(pal)
    cx = 23.5
    # robe: maroon shoulders, khaki undershirt in the V, dark trim
    pt.region(ell(cx, 53, 23, 16.5), lambda x, y: lit(x, y, cx, 50, 26, 18, "qrRBA"))
    pt.region(lambda x, y: y > 35 and abs(x - cx) < (47 - y) * 0.62, lambda x, y: "K" if x < cx + 1 else "j")
    pt.region(lambda x, y: y > 35 and (47 - y) * 0.62 <= abs(x - cx) < (47 - y) * 0.62 + 2.2,
              lambda x, y: "T" if abs(x - cx) > (47 - y) * 0.62 + 1 else "Y")
    # the topknot peeking over the crown, grey hair round the back and sides of the head
    pt.region(ell(cx, 7.0, 3.6, 2.2), lambda x, y: lit(x, y, cx, 7.0, 3.6, 2.2, "gGHW"))
    pt.pixels("21,8 22,8 23,8 24,8 25,8", "z")
    pt.region(lambda x, y: ell(cx, 18.5, 13.2, 8.6)(x, y) and y > 12.5, lambda x, y: lit(x, y, cx, 18, 13.2, 8.6, "DgGGH"))
    # ears in front of the hair
    for ex in (11.7, 35.3):
        pt.region(ell(ex, 22.6, 2.1, 2.8), lambda x, y, ex=ex: "s" if abs(x - ex) < 0.7 and 21 < y < 24.5 else "S")
    # head: bald crown and a broad face
    pt.region(ell(cx, 20.5, 11, 12.2), lambda x, y: lit(x, y, cx, 20.5, 11, 12.2, "dsSLLhh"))
    pt.pixels("18,11 19,11 20,11 17,12 18,12 19,12 18,13", "W")  # the shine on the crown
    pt.pixels("19,14 20,14 21,14 26,14 27,14", "L")  # forehead lines
    # rosy cheeks and the big round nose
    for chx in (16.8, 30.2):
        pt.region(ell(chx, 24.2, 2.5, 1.6), lambda x, y: "o")
    pt.region(ell(cx, 23.4, 3.0, 3.1), lambda x, y: lit(x, y, cx, 23.4, 3.0, 3.1, "PPpph"))
    # bushy white brows that droop at the outer ends, kind eyes with a glint, smile creases under them
    pt.pixels("15,18 16,17 17,16 18,16 19,16 20,16 21,17 14,19 15,19 16,18 17,17 18,17 19,17 20,17", "H")
    pt.pixels("26,17 27,16 28,16 29,16 30,16 31,17 32,18 33,19 32,19 31,18 30,17 29,17 28,17 27,17", "H")
    pt.pixels("17,16 18,16 28,16 29,16 14,19 33,19", "W")
    pt.pixels("17,20 18,20 19,20 28,20 29,20 30,20", "O")
    pt.pixels("17,21 18,21 19,21 28,21 29,21 30,21", "k")
    pt.pixels("17,20 29,20", "e")
    pt.pixels("16,22 17,22 19,22 20,22 27,22 28,22 30,22 31,22", "s")
    # beard: sideburns down the jaw into a full, fairly short grey beard
    beard = lambda x, y: (ell(cx, 29, 12.2, 10.5)(x, y) and y > 25) or (ell(cx, 34.5, 8.5, 5.5)(x, y) and y > 30)
    side = lambda x, y: (x < 15 or x > 32) and 19.5 < y < 30 and ell(cx, 20.5, 11, 12.2)(x, y)
    pt.region(lambda x, y: beard(x, y) or side(x, y), lambda x, y: lit(x, y, cx, 29, 13, 11, "DggGGH", bias=-0.08))
    # moustache: a light sweep under the nose drooping to both sides, the smile under it
    pt.region(lambda x, y: 26 < y < 29 and abs(x - cx) < 8.4 - (y - 26) * 1.1,
              lambda x, y: "W" if y < 27 and abs(x - cx) < 4 else "H" if abs(x - cx) < 6.5 else "G")
    pt.pixels("21,29 22,30 23,30 24,30 25,30 26,29", "m")
    # strands in the beard
    pt.pixels("17,31 17,32 20,34 20,35 23,36 23,37 26,34 26,35 29,31 29,32 14,25 14,26 33,25 33,26", "g")
    pt.pixels("18,30 21,32 24,33 27,32 30,29 15,23 32,23", "H")
    pt.outline("O")
    return pt.img


def portrait_hama() -> Image.Image:
    pal = dict(HAMA_PALETTE, O="#1c1016", e="#d8d0c6", y="#4a3a3e")
    pt = Portrait(pal)
    cx = 23.5
    # the bun behind the crown with its hair stick
    pt.pixels("35,1 34,2 33,3", "P")
    pt.region(ell(29.5, 7.2, 4.2, 3.6), lambda x, y: lit(x, y, 29.5, 7.2, 4.2, 3.6, "DgGHH"))
    pt.pixels("32,4 31,5", "p")
    pt.pixels("27,8 29,9 31,8", "g")
    # plum robe with the crossed collar: the dark outer collar, the lighter maroon inner collar, a little skin
    pt.region(ell(cx, 54, 21.5, 17), lambda x, y: lit(x, y, cx, 50, 24, 18, "qrRRUu"))
    v = lambda y: (47 - y) * 0.3 - 1.2
    pt.region(lambda x, y: y > 36 and abs(x - cx) < v(y) + 3.4,
              lambda x, y: "q" if abs(x - cx) >= v(y) + 2.2 else "V" if abs(x - cx) >= v(y) + 1.4 and y < 40 else "C")
    pt.region(lambda x, y: y > 36 and abs(x - cx) < v(y), lambda x, y: "s")
    # thin neck with its tendons
    pt.region(lambda x, y: 29 < y < 39 and abs(x - cx) < 4.0,
              lambda x, y: "d" if abs(x - cx) > 3.0 else "S" if x < cx else "s")
    pt.pixels("21,33 21,34 21,35 26,33 26,34 26,35", "d")
    # silver hair pulled tight round the head, combed back from a centre part in strands
    def hair(x, y):
        k = lit(x, y, cx, 16.5, 10.6, 12, "DgGGHW", bias=-0.1)
        ang = math.atan2(y - 6, x - cx)
        if int(ang * 9) % 3 == 0 and k in "GHW":
            k = "gGH"["GHW".index(k)]
        return k
    pt.region(ell(cx, 18.2, 10.6, 11.8), hair)
    # gaunt face with a narrowing jaw, the hairline high on the forehead
    def face(x, y):
        rx = 9.2 if y < 22 else 9.2 - (y - 22) * 0.24
        return ((x - cx) / rx) ** 2 + ((y - 20) / 12) ** 2 <= 1 and y > 11.5 + ((x - cx) / 9.2) ** 2 * 7.5
    pt.region(face, lambda x, y: lit(x, y, cx, 19, 9.2, 12, "dsSSLh", bias=-0.15 if y > 24 else 0.05))
    pt.pixels("23,6 23,7 23,8 23,9 23,10", "g")
    # small hair loops hanging at the temples
    for lx in (13.6, 33.4):
        pt.region(lambda x, y, lx=lx: 0.85 <= math.hypot((x - lx) / 1.25, (y - 20.5) / 2.1) <= 1.75,
                  lambda x, y: "H" if y < 20 else "G" if y < 22 else "g")
    # forehead lines, a frown crease, sharp dark brows slanting down to the nose, heavy lids over narrow eyes
    pt.pixels("20,14 21,14 22,14 25,14 26,14 27,14", "s")
    pt.pixels("22,16 22,17 25,16 25,17", "w")
    pt.pixels("15,16 16,16 17,16 18,17 19,17 20,18 21,18 32,16 31,16 30,16 29,17 28,17 27,18 26,18", "y")
    pt.pixels("16,17 17,17 30,17 31,17", "b")
    pt.pixels("16,19 17,19 18,19 19,19 20,19 27,19 28,19 29,19 30,19 31,19", "d")
    pt.pixels("17,20 18,20 19,20 20,20 27,20 28,20 29,20 30,20", "k")
    pt.pixels("16,20 31,20", "w")
    pt.pixels("18,20 29,20", "e")
    pt.pixels("17,21 18,21 19,21 20,21 27,21 28,21 29,21 30,21", "w")
    # long thin nose
    pt.pixels("23,18 23,19 23,20 23,21 23,22 23,23", "h")
    pt.pixels("24,19 24,20 24,21 24,22 24,23 24,24", "S")
    pt.pixels("22,25 25,25", "d")
    pt.pixels("23,25 24,25", "L")
    # hollow cheeks, deep folds down to a thin, downturned mouth
    pt.pixels("15,23 16,24 16,25 32,23 31,24 31,25", "w")
    pt.pixels("20,24 20,25 19,26 27,24 27,25 28,26", "w")
    pt.pixels("21,28 22,28 23,28 24,28 25,28 26,28", "m")
    pt.pixels("20,29 27,29", "m")
    pt.pixels("22,29 23,29 24,29 25,29", "l")
    pt.pixels("23,31 24,31", "s")
    pt.outline("O")
    return pt.img


def generate(tex: Path, register) -> None:
    for name, img in skins().items():
        path = tex / f"entity/npc/{name}.png"
        save(img, path)
        register(path, "NPC skins", f"Hostile bender skin {name} (64x64 player layout)")
    for variant, (base, spot) in EGG_COLORS.items():
        path = tex / f"item/{EGG_IDS[variant]}_spawn_egg.png"
        save(egg(base, spot), path)
        register(path, "Items", f"Spawn egg of the {EGG_IDS[variant].replace('_', ' ')}")
    story = {"hama_0": (hama(), "Hama: old waterbender in a plum robe, silver bun with a hair stick (SLIM model, 3px arms)"),
             "iroh_0": (iroh(), "Iroh: bald, grey beard and topknot, maroon travelling robes, olive sash (wide model)")}
    for n, who in enumerate(("young woman with a braid", "man with a wolf tail", "elder in a fur hood")):
        story[f"tribe_{n}"] = (tribe(n), f"Northern Water Tribe villager, {who} (wide model)")
    for name, (img, desc) in story.items():
        path = tex / f"entity/npc/{name}.png"
        save(img, path)
        register(path, "NPC skins", f"{desc}; 64x64 player layout, both layers")
    for entity, (base, spot), who in (("hama", ("#5f2644", "#d9dbe2"), "Hama"), ("iroh", ("#7a2626", "#dcd8cf"), "Iroh"),
                                      ("water_tribe_bender", ("#86b5df", "#25406f"), "Water Tribe bender")):
        path = tex / f"item/{entity}_spawn_egg.png"
        save(egg(base, spot), path)
        register(path, "Items", f"Spawn egg of {who}")
    for name, fn in (("iroh", portrait_iroh), ("hama", portrait_hama)):
        path = tex / f"gui/sprites/dialogue/{name}.png"
        save(fn(), path)
        register(path, "Screens", f"48x48 dialogue portrait of {name.capitalize()} (head and shoulders, transparent)")
