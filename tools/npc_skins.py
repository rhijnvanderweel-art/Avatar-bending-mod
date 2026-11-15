"""
NPC skins (player skin layout, 64x64, both layers) and their spawn eggs (16x16). All original pixel art.

- The hostile benders, three of each: the air, water and earth benders are drawn from simple rules per body part (an
  Air Nomad in yellow and orange robes with the blue arrow, a Water Tribe warrior in a blue parka with white fur, an
  Earth Kingdom bender in green and tan); the firebenders and Fire Nation soldiers are drawn pixel by pixel with ramp
  palettes (see "detailed characters" below): tunics with gold trim, topknots with a gold flame piece and arm wraps;
  lacquered plate armour, a red helmet and a pale mask.
- The story characters drawn pixel by pixel: Hama (slim model), Iroh, the Northern Water Tribe villagers, the Air
  Nomad villagers, the Kyoshi Warriors (slim model) and the spirits of Avatars Roku and Kyoshi; dialogue portraits of
  Hama and Iroh.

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


HAIRS = ["#2a1a12", "#5a3a22", "#141010"]


def skins():
    """{name: image} for every NPC skin."""
    out = {}
    for n in range(3):
        tone = TONES[n]
        out[f"air_{n}"] = air(100 + n, tone)
        out[f"water_{n}"] = water(200 + n, tone, HAIRS[n % 2])
        out[f"fire_{n}"] = fire_bender(n)
        out[f"earth_{n}"] = earth(400 + n, tone, HAIRS[(n + 1) % 3])
        out[f"soldier_{n}"] = fire_soldier(n)
    return out


EGG_COLORS = {"air": ("#f2aa22", "#3c7fd8"), "water": ("#2d5ea8", "#ecf0f3"), "fire": ("#8e1c1c", "#d9a838"),
              "earth": ("#3f7a35", "#c8a65a"), "soldier": ("#3a1212", "#c8281c"),
              "air_nomad": ("#d8681c", "#f8da72"), "kyoshi_warrior": ("#2d6c37", "#ddb046")}
EGG_IDS = {"air": "air_bender", "water": "water_bender", "fire": "fire_bender", "earth": "earth_bender",
           "soldier": "fire_nation_soldier", "air_nomad": "air_nomad", "kyoshi_warrior": "kyoshi_warrior"}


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


# ------------------------------------------------------------------ detailed characters (ramp palettes)
# The firebenders, the Fire Nation soldiers, the Air Nomad villagers, the Kyoshi Warriors and the spirits of Avatars
# Roku and Kyoshi. Like the story characters above they are drawn pixel by pixel, but every palette is a set of ramps
# (a string of letters from dark to light with one colour each), so a pixel can be shaded along its ramp. Fills get the
# light of their side on top of what they draw: lit from the upper left, the top brightest, the left side, the back and
# the underside darker. The outer layer carries the volume: hair, helmets, collars, belts, armour plates and skirts.

LIGHT = {"top": 1, "right": 0, "front": 0, "left": -1, "back": -1, "bottom": -2}


class Art(Drawn):
    def __init__(self, ramps: dict, slim: bool = False):
        pal, self.ramp_of = {}, {}
        for keys, cols in ramps.items():
            cols = [cols] if isinstance(cols, str) else cols
            assert len(keys) == len(cols), keys
            for i, k in enumerate(keys):
                assert k not in pal, k
                pal[k] = cols[i]
                if len(keys) > 1:
                    self.ramp_of[k] = (keys, i)
        super().__init__(pal, slim)

    def sh(self, k: str, d: int) -> str:
        """k moved d steps along its ramp (lighter for d > 0)."""
        if not d or k not in self.ramp_of:
            return k
        keys, i = self.ramp_of[k]
        return keys[max(0, min(len(keys) - 1, i + d))]

    def paint(self, part: str, fn, faces=None, light: bool = True) -> None:
        """Like fill, with the light of each face added."""
        for face, (x0, y0, w, h) in self.parts[part].items():
            if faces and face not in faces:
                continue
            for y in range(h):
                for x in range(w):
                    k = fn(face, x, y, w, h)
                    if k and k != ".":
                        self.img.putpixel((x0 + x, y0 + y), self.pal[self.sh(k, LIGHT[face]) if light else k])

    def lgrid(self, part: str, face: str, rows: str, d: int | None = None) -> None:
        """A grid with the light of its face (or d steps) added."""
        d = LIGHT[face] if d is None else d
        self.grid(part, face, " ".join("".join(c if c == "." else self.sh(c, d) for c in r) for r in rows.split()))

    def put(self, part: str, face: str, pts: str, k: str) -> None:
        """'x,y x,y ...' on one face."""
        x0, y0, _, _ = self.parts[part][face]
        for pt in pts.split():
            x, y = pt.split(",")
            self.img.putpixel((x0 + int(x), y0 + int(y)), self.pal[k])

    def copy_face(self, src: str, dst: str, face: str, keep) -> None:
        """Copy the pixels of one face whose palette letter passes keep(letter) onto another part (the outer layer)."""
        inv = {v: k for k, v in self.pal.items()}
        x0, y0, w, h = self.parts[src][face]
        dx0, dy0, _, _ = self.parts[dst][face]
        for y in range(h):
            for x in range(w):
                c = self.img.getpixel((x0 + x, y0 + y))
                if c[3] and keep(inv.get(c, "?"), x, y):
                    self.img.putpixel((dx0 + x, dy0 + y), c)


def around(face: str, x: int, w: int, d: int) -> int:
    """Position round a limb or body (right side -> front -> left side -> back), for patterns that wrap round it."""
    return {"right": 0, "front": d, "left": d + w, "back": d + w + d}.get(face, 0) + x


# ---- firebenders: tunics with gold trim, topknots with a small gold flame piece, arm wraps

FIRE_SKIN = [  # deep, shade, base, light, highlight; lips, mouth, cheek
    (["#94593f", "#b87b5a", "#d69d77", "#eab991", "#f6d0ab"], "#b8695a", "#94503f", "#dd9a7e"),
    (["#6f4128", "#8f5a39", "#ac744d", "#c58f65", "#d8a87c"], "#94523e", "#6e3826", "#b97a57"),
    (["#3f2416", "#57331f", "#70442a", "#8a5a3a", "#a1704d"], "#6a3626", "#4a2416", "#7f4a32"),
]
CRIMSON = ["#360b13", "#5a111b", "#821b22", "#a3272a", "#c23a30", "#de5a3c"]
MAROON = ["#26091a", "#3f0f22", "#5c172e", "#79203a", "#963047", "#b24658"]
FN_BLACK = ["#0c090a", "#171113", "#231a1d", "#312528", "#45363a", "#5e4b4c"]
GOLD = ["#583812", "#87591b", "#b6852b", "#ddb046", "#f6dc80"]
HAIR_BLACK = ["#09070a", "#151014", "#231b21", "#372d35", "#544853"]
HAIR_BROWN = ["#170d08", "#29170e", "#3e2516", "#573521", "#734b2f"]
EYE = {"e": "#efe9de", "E": "#c4bab0", "k": "#140d0c"}


def fire_palette(n: int) -> dict:
    skin, lip, mouth, cheek = FIRE_SKIN[n]
    main, second = [(CRIMSON, FN_BLACK), (FN_BLACK, CRIMSON), (MAROON, FN_BLACK)][n]
    return dict(EYE, **{
        "dsSLh": skin, "l": lip, "m": mouth, "c": cheek, "i": ["#a0661a", "#7a4a12", "#b07a22"][n],
        "b": [HAIR_BLACK, HAIR_BROWN, HAIR_BLACK][n][1],
        "54321": [HAIR_BLACK, HAIR_BROWN, HAIR_BLACK][n],
        "qrRBAF": main, "uvwxyz": second, "oOgGY": GOLD,
        "6789": [["#140e10", "#21181b", "#302427", "#43353a"], ["#26090f", "#3a0e17", "#521520", "#6c1e2a"],
                 ["#140e10", "#21181b", "#302427", "#43353a"]][n],
        "VWXZ": ["#1c0809", "#330e12", "#50171c", "#722326"],
        "fjJK": [["#120e10", "#2b2327", "#463b40", "#62565a"], ["#7d6c58", "#a8977d", "#cfc0a5", "#ece2cc"],
                 ["#120e10", "#2b2327", "#463b40", "#62565a"]][n],
    })


FIRE_FACES = [
    """
    54322345
    4hhLLLs4
    sLhLLLSs
    SbbLSbbs
    SeiLSieS
    scLLsScs
    dsSmmSsd
    dsSLSSsd""",
    """
    54322345
    4hLLLLs4
    3LhLLLS3
    4bbLSbb4
    4eiLSie4
    4cLLsSc4
    43SmmS34
    54433445""",
    """
    54322345
    4LhhLLs4
    sbLLLLbs
    SbbLSbbS
    SeiLSieS
    scLLsScs
    dS4mm4Sd
    ds3443sd""",
]
FIRE_SIDES = [
    """
    33222334
    43322244
    4433344s
    544LSSSS
    544sdSSS
    554ssSSS
    55sSSSSs
    5ssSSSsd""",
    """
    33222334
    43322234
    44333344
    544LS434
    544sd434
    554ss434
    55sSS444
    5ssSS445""",
    """
    33222334
    43322244
    4433344s
    544LSSSS
    544sdSSS
    554ssSSS
    55sSSS4s
    5ssSS44d""",
]


def turns(face, x, y, w, d, keys: str, y0: int = 0) -> str:
    """Cloth wound round a limb: turns of three rows (the lit edge, the cloth, the shadow under the next turn) that
    step down a row every two pixels round the limb, so they spiral."""
    return keys[(y - y0 - around(face, x, w, d) // 2) % 3]


def fire_bender(n: int) -> Image.Image:
    """A firebender (three variants): 0 a young adept in a sleeveless crimson tunic with black wraps, 1 a brown-haired
    bender with sideburns and a short beard in a black short-sleeved tunic with crimson trim and bandaged forearms,
    2 a senior bender with a goatee in a maroon tunic under a black yoke piped in gold."""
    s = Art(fire_palette(n))
    # ---- head: the face, hair pulled back tight into a topknot, ears
    s.grid("head", "front", FIRE_FACES[n])
    s.grid("head", "right", FIRE_SIDES[n])
    s.lgrid("head", "left", mirror(FIRE_SIDES[n]), -1)
    s.grid("head", "back", """
        32233223
        23232232
        43323234
        34333343
        44343444
        54444445
        s544445s
        dssssssd""")
    s.grid("head", "top", """
        43333334
        34322343
        33432433
        33322333
        32322323
        23212332
        32323223
        23232323""")
    s.fill("head", lambda f, x, y, w, h: "s" if y < 3 else "d", faces=["bottom"])
    # hat: the topknot with its gold flame piece (the tip of the flame shows over the hairline), the tight hair
    # standing out a little at the sides and the back where it is gathered up
    big = n == 2
    s.grid("hat", "top", """
        ........
        ..4334..
        .43GY34.
        .3gYGg3.
        .4OgGO4.
        ..4oo4..
        ........
        ........""" if big else """
        ........
        ...44...
        ..4GY4..
        ..3gG3..
        ..4Og4..
        ...43...
        ........
        ........""")
    s.grid("hat", "front", ("..oGYo.." if big else "...GY...") + " ........" * 7)
    hat_side = """
        3221233.
        43322...
        44......
        ........
        ........
        ........
        ........
        ........""" if n != 1 else """
        3221233.
        4332234.
        443.....
        54......
        ........
        ........
        ........
        ........"""
    s.grid("hat", "right", hat_side)
    s.lgrid("hat", "left", mirror(hat_side), -1)
    s.grid("hat", "back", """
        33212333
        43233234
        .432234.
        ..4334..
        ........
        ........
        ........
        ........""")

    # ---- body: wrap-over tunic, collar band with gold piping, sash with a gold buckle, the skirt split in front, a
    # small gold flame stitched on the back
    front = """
        AxgSsgxB
        BAxgsgxR
        BBAxgxRr
        BBBqxgRr
        ABRRqxgr
        ABRrRqxg
        BRrRRRqx
        yyyGYyyx
        xxxgGxxw
        vvvOgvvu
        BRRRRxgr
        RRrRRxgq"""
    if n == 2:  # a black yoke piped in gold with a small medallion, a gold plate on the sash
        front = """
        yxgSsgxy
        yxxggxxw
        gyxGYxxg
        BgxOgxgr
        BBgxxgRr
        ABRggRrr
        BRrRRRRr
        yyoGYoyx
        xxOgGOxw
        vvvOOvvu
        BRRRRxgr
        RRrRRxgq"""
    s.grid("body", "front", front)
    back = """
        RxxxxxxR
        rRggggRB
        rRRRRRRB
        rRRRYRRB
        rRRGYRAB
        rRgGGgRB
        qrROORRR
        yyyyyyyy
        xxxyyxxx
        vvvvvvvv
        rRRqRRRR
        qrRqRRRR"""
    if n == 2:  # the yoke over the shoulders behind
        back = """
        yxxxxxxy
        xxxxxxxx
        gxxxxxxg
        rggggggB
        rRRRYRRB
        rRRGYRAB
        qrgGGgRR
        yyyyyyyy
        xxxyyxxx
        vvvvvvvv
        rRRqRRRR
        qrRqRRRR"""
    s.lgrid("body", "back", back, 0)
    side = """
        RRAB
        RRRB
        rRRB
        rRRR
        rRRR
        rRRR
        rrRR
        yyyy
        xxxx
        vvvv
        rRRR
        qrRR""" if n != 2 else """
        xxyy
        xxxy
        gggg
        rRRR
        rRRR
        rRRR
        rrRR
        yyyy
        xxxx
        vvvv
        rRRR
        qrRR"""
    s.lgrid("body", "right", side, 0)
    s.lgrid("body", "left", mirror(side), -1)
    s.paint("body", lambda f, x, y, w, h: ("S" if y >= 1 else "s") if 3 <= x <= 4 else "x" if x in (2, 5) or n == 2
            else "B", faces=["top"], light=False)
    s.paint("body", lambda f, x, y, w, h: "q", faces=["bottom"], light=False)
    # (the jacket's edge columns lie in the same plane as the sleeves' inner columns: left empty beside the sleeves)
    edge = lambda x, y: x in (0, 7) and y <= 4 and n
    s.copy_face("body", "jacket", "front", lambda k, x, y: k in "uvwxyzgGYoO" and y != 11 and not edge(x, y))
    s.copy_face("body", "jacket", "back", lambda k, x, y: (7 <= y <= 9 or y == 0 or (n == 2 and y < 4))
                and not edge(x, y))
    for f in ("right", "left"):
        s.copy_face("body", "jacket", f, lambda k, x, y: 7 <= y <= 9)

    # ---- arms: bare upper arms with a gold band (0) or short sleeves with a gold cuff (1; 2 under the yoke), wraps
    # wound from the elbow over the back of the hand
    def arm(face, x, y, w, h):
        if face == "top":
            return "x" if n == 2 else "B" if n else "L"
        if face == "bottom":
            return "s"
        if 6 <= y <= 10:
            return turns(face, x, y, w, 4, "Jjf")
        if y == 11:
            return {"front": "LSSs", "right": "sSSL", "left": "ssss", "back": "ssss"}[face][x]
        if n and y <= 4:
            if y == 4:
                return "G" if face in ("front", "right") and x != 3 else "g"
            if n == 2 and y < 2:
                return {"front": "yxxw", "right": "wxxy", "left": "wwww", "back": "wxxw"}[face][x]
            return {"front": "ABRr", "right": "rRBA", "left": "rrrr", "back": "rRRr"}[face][x]
        if not n and y == 2:
            return "G" if face in ("front", "right") and x != 3 else "g"
        if face == "front":
            return ("hLSs" if y < 2 else "LhSs" if y < 4 else "LLSs" if y < 5 else "SLSs")[x]
        if face == "right":
            return ("SLLh" if y < 2 else "sSLL" if y < 5 else "sSSL")[x]
        return "s" if face == "left" else "S" if x > 1 else "s"

    s.paint("right_arm", arm)

    def sleeve(face, x, y, w, h):
        if face == "bottom":
            return None
        if not n:
            return None if face == "top" else ("G" if face in ("front", "right") else "g") if y == 2 else None
        if face == "top":
            return "x" if n == 2 else "B"
        if y > 4 or (face == "left" and y > 1):
            return None
        return arm(face, x, y, w, h)

    s.paint("right_sleeve", sleeve)
    s.mirror_part("right_arm", "left_arm")
    s.mirror_part("right_sleeve", "left_sleeve")

    # ---- legs: loose dark trousers bunched over crimson-black boots with a gold rim, the tunic's flaps (slit at the
    # sides, hemmed in gold, the front one split) on the outer layer
    def leg(face, x, y, w, h):
        if face == "top":
            return "7"
        if face == "bottom":
            return "V"
        if y == 8:
            return "G" if face in ("front", "right") and x in (1, 2) else "g"
        if y >= 9:
            if face == "front":
                return ("WZXW" if y < 11 else "XZZW")[x]
            if face == "right":
                return ("VWXZ" if y < 11 else "VWZZ")[x]
            return "W" if face == "left" else "VWWV"[x]
        if face == "front":
            return ["8987", "8987", "8987", "8987", "8977", "8787", "7877", "9998"][y][x]
        if face == "right":
            return ["7889", "7889", "7898", "7898", "7889", "7898", "7788", "8999"][y][x]
        if face == "left":
            return "8" if y == 7 else "7" if y < 6 else "6"
        return ["7887", "7887", "7787", "7787", "7887", "7787", "6777", "8888"][y][x]

    s.paint("right_leg", leg)

    def flap(face, x, y, w, h):
        if face in ("top", "bottom", "left") or y > 4:
            return None
        if face == "right":
            return ("rRRB" if y == 0 else "rRRR")[x] if y < 2 else None
        if y == 4:
            return "G" if x in (1, 2) else "g"
        if face == "front":
            return ["rBAR", "rBRR", "rBRr", "qRrr"][y][x]
        return ["RRRr", "qRRr", "qRrr", "qrrq"][y][x]

    s.paint("right_pants", flap)
    s.mirror_part("right_leg", "left_leg")
    s.mirror_part("right_pants", "left_pants")
    # the split front of the skirt runs down the left flap, carrying on the line of the tunic above
    rf = ["rBAR", "rBRR", "rBRr", "qRrr"]
    s.paint("left_pants", lambda f, x, y, w, h: (rf[y][3] + "xgR")[x] if y < 4 else None, faces=["front"])
    return s.img


# ---- Fire Nation soldiers: lacquered plate armour over a black undersuit, a red helmet with a black crest and neck
# guard, a pale face mask on the outer layer whose eye holes show the eyes behind it

LACQUER = ["#26070b", "#440c12", "#68131a", "#8a1d20", "#ae2e2a", "#d65a44"]
TRIMS = [["#3e2410", "#6a3f1c", "#96602c", "#c08848", "#e6b878"],  # bronze
         ["#34343a", "#56565e", "#82828a", "#acacb4", "#dcdce2"],  # iron
         GOLD]
MASK = ["#5e554a", "#90877a", "#bcb3a3", "#ddd5c6", "#f5f0e5"]


def soldier_palette(n: int) -> dict:
    skin = FIRE_SKIN[(0, 2, 1)[n]][0]
    return dict(EYE, **{
        "dsSLh": skin, "i": "#9a6418",
        "qrRBAF": LACQUER, "uvwxyz": ["#0a0809", "#141012", "#1e181a", "#2a2224", "#3a3033", "#504448"],
        "oOgGY": TRIMS[n], "12345": MASK, "VWXZ": ["#0e0a0a", "#1c1515", "#2c2222", "#44383a"],
    })


SOLDIER_MASKS = [  # helmet brim over the mask; '.' = the eye holes
    """
    rRBxyBRr
    OgGGGGgO
    43345433
    3..44..3
    44454443
    34444433
    33222233
    .333333.""",
    """
    rRBxyBRr
    OgGGGGgO
    43345433
    3..44..3
    4A4544A3
    4A4444A3
    33222233
    .333333.""",
    """
    rRBAFBRr
    OgGYYGgO
    GGg44gGG
    3..44..3
    44454443
    34444433
    3gGYYGg3
    .333333.""",
]


def fire_soldier(n: int) -> Image.Image:
    """A Fire Nation soldier (three variants): 0 bronze-trimmed, 1 iron-trimmed with red war paint on the mask,
    2 an officer in gold with a red crest on the helmet and a gold flame on the breastplate."""
    s = Art(soldier_palette(n))
    # ---- head: the dark lining of the helmet and the eyes behind the mask; the helmet and mask are the outer layer
    s.grid("head", "front", """
        vvvvvvvv
        vvvvvvvv
        vdssssdv
        veiddiev
        vdssssdv
        vvddddvv
        vvvvvvvv
        vvvvvvvv""")
    s.fill("head", lambda f, x, y, w, h: "v" if y < 6 or f == "top" else "d", faces=["right", "left", "back", "top"])
    s.fill("head", lambda f, x, y, w, h: "d", faces=["bottom"])
    s.grid("hat", "front", SOLDIER_MASKS[n])
    crest = "AF" if n == 2 else "xy"
    s.grid("hat", "top", "\n".join(row[:3] + crest + row[5:] for row in """
        rRR..RRr
        RBB..BRr
        RBA..BRr
        RAA..BRr
        RAF..BRr
        RBA..BRr
        rBB..BRr
        gGG..GGg""".split()))
    hat_side = """
        rRBBAABB
        ggGGGGGG
        xyyyyyz4
        xyyGyyy4
        xyyyyyy3
        xxyyyy.3
        Oggggg..
        ........"""
    s.grid("hat", "right", hat_side)
    s.lgrid("hat", "left", mirror(hat_side), -1)
    s.lgrid("hat", "back", ("rRB" + crest + "BRr") + """
        gggggggg
        xyyzyyyx
        xyyyyyyx
        OggGgggO
        xxyyyyxx
        wxxxxxxw
        oOOOOOOo""", 0)

    # ---- body: a glossy breastplate edged in trim (in two plates), belt with a buckle, a tasset over each leg
    s.grid("body", "front", """
        yxwvvwxw
        xgGGGGgw
        xBAFBRrw
        xBABBRrw
        xBBBRRrw
        xqgggggw
        xBBRRRrw
        xxxGYxxw
        vvvOgvvu
        BAArrAAB
        BBRrrRBB
        RRrqqrRR""" if n != 2 else """
        yxwvvwxw
        xgGGGGgw
        xBBRYRrw
        xBAGYRrw
        xBgGGgrw
        xqgggggw
        xBBRRRrw
        xxxGYxxw
        vvvOgvvu
        BAArrAAB
        BBRrrRBB
        RRrqqrRR""")
    s.lgrid("body", "back", """
        xwwwwwwx
        xgGGGGgx
        xRBBBBAx
        xRBBBBAx
        xRRBBBBx
        xgggggqx
        xRRRRRBx
        xxxxxxxx
        vvvvvvvv
        BAArrAAB
        BBRrrRBB
        RRrqqrRR""", 0)
    side = """
        yyzy
        xxyy
        xxyy
        xxxy
        xxxy
        xxxy
        wxxx
        xxxx
        vvvv
        rBBA
        rRBB
        qrRR"""
    s.lgrid("body", "right", side, 0)
    s.lgrid("body", "left", mirror(side), -1)
    s.fill("body", lambda f, x, y, w, h: "v" if 2 <= x <= 5 and 1 <= y <= 2 else "y", faces=["top"])
    s.fill("body", lambda f, x, y, w, h: "q", faces=["bottom"])
    s.copy_face("body", "jacket", "front", lambda k, x, y: 1 <= x <= 6 and 1 <= y <= 10)
    s.copy_face("body", "jacket", "back", lambda k, x, y: 1 <= x <= 6 and 1 <= y <= 10)
    for f in ("right", "left"):
        s.copy_face("body", "jacket", f, lambda k, x, y: 7 <= y <= 10)

    # ---- arms: black sleeves, glossy shoulder plates and bracers on the outer layer, leather gloves
    def arm(face, x, y, w, h):
        if face == "top":
            return "x"
        if face == "bottom":
            return "V"
        if y >= 10:
            return {"front": "ZXXW", "right": "WXXZ", "left": "WWWW", "back": "WXXW"}[face][x] if y == 10 else \
                {"front": "XZZW", "right": "WXZZ", "left": "VWWV", "back": "VWWV"}[face][x]
        if y == 7:
            return "G" if face in ("front", "right") and 0 < x < 3 else "g"
        if y in (8, 9):
            return {"front": "BAFR" if y == 8 else "BBRr", "right": "rRBA" if y == 8 else "rRBB",
                    "left": "rrrr", "back": "rRRr"}[face][x]
        return {"front": "yxxw", "right": "wxxy", "left": "wwww", "back": "wxxw"}[face][x]

    s.paint("right_arm", arm)

    def pauldron(face, x, y, w, h):
        if face == "bottom" or face == "left":
            return None
        if face == "top":
            return "g" if x in (0, 3) or y in (0, 3) else "F" if (x, y) == (1, 1) else "A"
        if y <= 3:
            return {"front": ["BAFB", "BAAR", "RBRr", "gGGg"], "right": ["BAAB", "RBBA", "rRRB", "gGGg"],
                    "back": ["RBBR", "rRRr", "rRRr", "gggg"]}[face][y][x]
        if 7 <= y <= 9:
            return arm(face, x, y, w, h)
        return None

    s.paint("right_sleeve", pauldron, light=False)
    s.mirror_part("right_arm", "left_arm")
    s.mirror_part("right_sleeve", "left_sleeve")

    # ---- legs: black trousers, glossy greaves edged in trim, pointed black boots; the tassets on the outer layer
    def leg(face, x, y, w, h):
        if face == "top":
            return "x"
        if face == "bottom":
            return "V"
        if y >= 10:
            if face == "front":
                return ("WZXW" if y == 10 else "XZZX")[x]
            return {"right": "VWXZ", "left": "WWWW", "back": "VWWV"}[face][x]
        if y == 7:
            return "G" if face in ("front", "right") and 0 < x < 3 else "g"
        if y in (8, 9):
            return {"front": "BAFR" if y == 8 else "BBRr", "right": "rRBA" if y == 8 else "rRBB", "left": "rrrr",
                    "back": "rRRr"}[face][x]
        if face == "front":
            return ["yyxw", "yxxw", "yxxw", "yxww", "xyxw", "yxxw", "wxxw"][y][x]
        if face == "right":
            return ["wxyy", "wxyy", "wxxy", "wxyx", "wxxy", "wxxy", "wwxx"][y][x]
        return "w" if face == "left" else "wxxw"[x]

    s.paint("right_leg", leg)

    def tasset(face, x, y, w, h):
        if face in ("top", "bottom", "left"):
            return None
        if y <= 3:
            if y == 3:
                return "G" if face in ("front", "right") and 0 < x < 3 else "g"
            return {"front": ["BAAr", "BBRr", "RRrq"], "right": ["rBBA", "rRBB", "qrRR"],
                    "back": ["rBBA", "rRBB", "qrRR"]}[face][y][x]
        if 7 <= y <= 9 and face != "back":
            return leg(face, x, y, w, h)
        return None

    s.paint("right_pants", tasset)
    s.mirror_part("right_leg", "left_leg")
    s.mirror_part("right_pants", "left_pants")
    return s.img


# ---- Air Nomad villagers: saffron and orange robes in layers with sashes, bald monks, the master's blue arrows

AIR_SKIN = [  # deep, shade, base, light, highlight; lips, mouth, cheek
    (["#7e4f35", "#a06a4a", "#bf8660", "#d6a07a", "#e6b892"], "#a35e4c", "#7a4234", "#cc8a6a"),
    (["#4a2c1c", "#663d27", "#835135", "#9d6644", "#b47c56"], "#7a3e2e", "#552a1e", "#955a3e"),
    (["#a26a50", "#c48a6a", "#dfa684", "#f0c09e", "#f9d6b8"], "#c4645c", "#9a4a44", "#eb9f8c"),
]


def air_palette(n: int) -> dict:
    skin, lip, mouth, cheek = AIR_SKIN[n]
    return dict(EYE, **{
        "dsSLh": skin, "l": lip, "m": mouth, "c": cheek, "i": ["#5e5248", "#3a2a1e", "#4c6a88"][n],
        "b": ["#e2ded6", "#22160f", "#22160f"][n],
        "jJyYZ": ["#7e4e0e", "#b07418", "#d89a26", "#eebc3c", "#f8da72"],
        "56789": ["#5a2008", "#86340c", "#b44c12", "#d8681c", "#ef8c38"],
        "nNU": ["#1d4a94", "#2d6cc4", "#5592e0"],
        "uvwx": ["#9c8058", "#c6a87c", "#e2cba0", "#f4e6c4"],
        "OPQT": ["#24160c", "#3e2616", "#5c3a22", "#7c5232"],
        "gGHW": ["#8e8a84", "#bebab2", "#e2ded6", "#f8f6f0"],
        "4321": ["#1c120c", "#2f1f15", "#47301f", "#64442c"],
    })


AIR_FACES = [
    """
    LNNUUNNs
    LhNUUNLs
    sLhNNLSs
    SbbLSbbs
    SeiLSieS
    scLLsScs
    dsHmmHsd
    dsGWWGsd""",
    """
    LLhhhhLL
    LhhLLLLs
    sLLLLLSs
    SbbLSbbs
    SeiLSieS
    scLLsScs
    dSlmmlSd
    dsSLSSsd""",
    """
    32211223
    3L3223L3
    4LhLLLS4
    4bbLSbb4
    3keLSek3
    4cLLsSc4
    4sSllSs4
    4dsSSsd4""",
]


def air_nomad(n: int) -> Image.Image:
    """An Air Nomad villager (three variants): 0 a master with the blue arrows (down the head to the forehead, down the
    back, onto the backs of the hands), white brows and goatee, an orange robe draped over a saffron undershirt; 1 a
    young monk in an orange tunic under a saffron collar; 2 a young nun with a short dark bob, in a long saffron dress
    under an orange collar."""
    s = Art(air_palette(n))
    bald = n != 2
    arrow = n == 0
    # ---- head
    s.grid("head", "front", AIR_FACES[n])
    if bald:
        side = """
            hLLLhhLL
            LLLLLLLL
            SLLLLLLL
            SLLhLLLL
            SSLsdLLL
            SSLssLLL
            sSSLLLLS
            ssSSSSSs"""
        s.grid("head", "right", side)
        s.lgrid("head", "left", mirror(side), -1)
        s.lgrid("head", "back", """
            LLhhhhLL
            SLLhhLLS
            SLLLLLLS
            SSLLLLSS
            sSLLLLSs
            sSSSSSSs
            ssSSSSss
            dssssssd""", 0)
        s.grid("head", "top", """
            SLLLLLLS
            LLLhLLLL
            LLhhhLLL
            LhhhhLLL
            LhhhLLLL
            LLhLLLLL
            LLLLLLLS
            SLLLLLSS""")
        if arrow:  # the arrow runs from the back of the neck over the crown to the forehead
            for f in ("top", "back"):
                s.paint("head", lambda f_, x, y, w, h: ("U" if f_ == "top" else "N") if x == 3 else
                        ("N" if f_ == "top" else "n") if x == 4 else None, faces=[f], light=False)
    else:  # short dark bob with a fringe
        side = """
            32211223
            33222233
            43322L33
            433LSS34
            433sdS34
            4433SS44
            44334444
            .444444."""
        s.grid("head", "right", side.replace(".", "4"))
        s.lgrid("head", "left", mirror(side.replace(".", "4")), -1)
        s.grid("head", "back", """
            32211223
            33221233
            33322333
            43332334
            43333334
            44333344
            44433444
            sdddddds""")
        s.grid("head", "top", """
            33222233
            32211223
            32122123
            32211223
            33212233
            32211223
            32122123
            32211223""")
        s.grid("hat", "front", """
            21122112
            3.2..2.3
            3......3
            3......3
            3......3
            4......4
            4......4
            ........""")
        hat_side = """
            21122112
            22221122
            32222.22
            3322..23
            3332..33
            43333334
            44433444
            .444444."""
        s.grid("hat", "right", hat_side)
        s.lgrid("hat", "left", mirror(hat_side), -1)
        s.grid("hat", "back", """
            21122112
            22211222
            32222223
            33222233
            43322334
            44333344
            44444444
            .444444.""")
        s.grid("hat", "top", """
            22112211
            21122112
            11221122
            21122112
            22112211
            21122112
            12211221
            22112211""")
        s.put("hat", "back", "3,2 4,2", "8")  # an orange tie in the hair
    s.fill("head", lambda f, x, y, w, h: "s" if y < 3 else "d", faces=["bottom"])
    if n == 0:
        s.grid("hat", "front", "........ " * 7 + "..GWWG..")

    # ---- body
    if n == 0:  # saffron undershirt, the orange robe over the left shoulder, an orange sash knotted at the right hip
        s.grid("body", "front", """
            YZyLs989
            ZYyY9888
            YyY98878
            yyY98878
            yY988787
            Y9888787
            98887877
            ZYYYYYYy
            yyyyyyyJ
            87888887
            78788878
            77877877""")
        s.lgrid("body", "back", """
            898yyYYZ
            8889yyYY
            88789yyY
            878889yy
            7878889y
            77878889
            77787888
            yyyyyyyy
            JJJJJJJJ
            78888878
            87888787
            77877877""", 0)
        side = """
            YYYY
            yyYY
            yyyY
            yyyy
            9yyy
            89yy
            889y
            YYYY
            yyyy
            7888
            8787
            7787"""
        s.lgrid("body", "right", side, 0)
        side_l = """
            8889
            8888
            8788
            8878
            8788
            7878
            8787
            yyyy
            JJJJ
            8878
            7887
            7787"""
        s.lgrid("body", "left", side_l, -1)
        s.fill("body", lambda f, x, y, w, h: ("L" if y >= 1 else "s") if 3 <= x <= 4 else "8" if x > 4 else "Y",
               faces=["top"])
        s.copy_face("body", "jacket", "front", lambda k, x, y: (k in "9" and y < 7) or 7 <= y <= 9 and 0 < x < 7)
        s.copy_face("body", "jacket", "back", lambda k, x, y: 7 <= y <= 9 and 0 < x < 7)
        s.copy_face("body", "jacket", "right", lambda k, x, y: 7 <= y <= 9)
        s.copy_face("body", "jacket", "left", lambda k, x, y: 7 <= y <= 9)
        s.put("jacket", "front", "0,7 0,8 1,8 0,9", "Z")  # the knot of the sash
        s.put("jacket", "front", "1,7 1,9", "Y")
    else:  # a tunic (orange for the monk, saffron for the nun) under a round collar that lies over the shoulders
        t, c = ("7", "Y") if n == 1 else ("Y", "8")
        tl, tdk = ("8", "6") if n == 1 else ("Z", "J")
        cl, cdk = ("Z", "J") if n == 1 else ("9", "6")
        sash, sash_l, sash_d = ("Y", "Z", "J") if n == 1 else ("7", "8", "6")
        rows = []
        for y in range(12):
            row = ""
            for x in range(8):
                if y <= 2:
                    k = (cl if x < 2 else c) if (y < 2 or x in (0, 7) or 2 <= x <= 5) else c
                    if y == 0 and x in (3, 4):
                        k = "L" if x == 3 else "s"
                    if y == 2:
                        k = cdk if x in (1, 6) or 2 <= x <= 5 else c
                elif y in (7, 8):
                    k = sash_l if (y == 7 and x < 3) else sash_d if y == 8 and x > 4 else sash
                else:
                    k = tl if x == 1 and y < 7 else tdk if (x == 6 or (y > 8 and x in (2, 5))) else t
                row += k
            rows.append(row)
        rows[2] = cdk + cdk + c + cdk + cdk + c + cdk + cdk
        rows[1] = cl + cl + c + "s" + "s" + c + c + cdk
        s.grid("body", "front", " ".join(rows))
        back = [r.replace("L", c).replace("s", c) for r in rows]
        back[0] = cl + c * 6 + cdk
        s.lgrid("body", "back", " ".join(back), 0)
        side = " ".join((r[:4] if y not in (0, 1, 2) else (c * 4 if y < 2 else cdk * 4)) for y, r in enumerate(rows))
        side = " ".join(r.replace(cl, c).replace("L", t) for r in side.split())
        s.lgrid("body", "right", side, 0)
        s.lgrid("body", "left", side, -1)
        s.fill("body", lambda f, x, y, w, h: ("L" if y >= 1 else "s") if 3 <= x <= 4 else c, faces=["top"])
        for f in ("front", "back"):
            s.copy_face("body", "jacket", f, lambda k, x, y: (y <= 2 or 7 <= y <= 8) and (y > 0 or x not in (3, 4))
                        and not (x in (0, 7) and y <= 2))
        for f in ("right", "left"):
            s.copy_face("body", "jacket", f, lambda k, x, y: 7 <= y <= 8)
    s.fill("body", lambda f, x, y, w, h: "6", faces=["bottom"])

    # ---- arms: long saffron sleeves with orange cuffs (master, nun) or a short sleeve and wrapped forearms (monk)
    def arm(face, x, y, w, h):
        if face == "top":
            return "Y" if n != 1 else "7"
        if face == "bottom":
            return "s"
        if y >= 10:
            if arrow and face == "right":
                return ("NUUN" if y == 10 else ".UN.")[x].replace(".", "S")
            return {"front": "LSSs", "right": "sSSL", "left": "ssss", "back": "ssss"}[face][x] if y == 11 else \
                {"front": "SLSs", "right": "sSLS", "left": "ssss", "back": "sSSs"}[face][x]
        if n == 1:
            if y <= 3:
                return {"front": "8778", "right": "6789", "left": "6666", "back": "6776"}[face][x] if y < 3 else "6"
            if 7 <= y <= 9:
                return turns(face, x, y, w, 4, "xwv")
            return {"front": "LLSs", "right": "sSLL", "left": "ssss", "back": "sSSs"}[face][x]
        if y in (8, 9):
            return ("8" if face in ("front", "right") else "7") if y == 8 else "6"
        sl = {"front": "ZYyJ", "right": "JyYZ", "left": "JJJJ", "back": "JyyJ"}[face]
        return sl[x] if y < 6 else sl[x].replace("Z", "Y").replace("Y", "y")

    s.paint("right_arm", arm)

    def sleeve(face, x, y, w, h):
        if face in ("top", "bottom") or (face == "left" and y < 6):
            return None
        if n == 1:
            return arm(face, x, y, w, h) if y <= 3 and face != "left" else None
        if 6 <= y <= 9:  # the sleeve widens to the cuff
            return arm(face, x, y, w, h)
        return None

    s.paint("right_sleeve", sleeve)
    s.mirror_part("right_arm", "left_arm")
    s.mirror_part("right_sleeve", "left_sleeve")
    if n == 0:  # the robe lies over the left shoulder
        s.paint("left_arm", lambda f, x, y, w, h: "8" if f == "top" else ("8977" if f == "front" else "7789")[x]
                if y < 2 and f in ("front", "back") else "8" if y < 2 and f == "left" else None)
        s.paint("left_sleeve", lambda f, x, y, w, h: "8" if f == "top" else
                {"front": "9877", "back": "7789", "left": "8898"}.get(f, "....")[x] if y < 3 else None)

    # ---- legs: orange trousers with wrapped shins (the nun's dress reaches the ankles), soft brown shoes
    def leg(face, x, y, w, h):
        if face == "top":
            return "6"
        if face == "bottom":
            return "O"
        if y == 11:
            return {"front": "PQQP", "right": "OPQQ", "left": "OPPO", "back": "OPPO"}[face][x]
        if n == 2:
            if y == 10:
                return "6" if face != "front" else "7667"[x]
            return {"front": "ZYyJ", "right": "JyYZ", "left": "JJJJ", "back": "JyyJ"}[face][x] if y < 9 else "J"
        if 6 <= y <= 10:
            return turns(face, x, y, w, 4, "xwv")
        return {"front": "8987", "right": "6789", "left": "6666", "back": "6776"}[face][x]

    s.paint("right_leg", leg)

    def skirt(face, x, y, w, h):
        if face in ("top", "bottom") or (face == "left" and n != 2):
            return None
        if n == 0:  # the robe to the knee, its hem on the outer layer
            if y > 3:
                return None
            return "6" if y == 3 else {"front": "9877", "right": "6789", "left": "6666", "back": "6776"}[face][x]
        if n == 2:  # the long dress, an orange hem
            if y > 10:
                return None
            if y == 10:
                return "7" if face != "left" else "6"
            if y == 9:
                return "8" if face in ("front", "right") else "7"
            return {"front": "ZYyJ" if y < 5 else "YyyJ", "right": "JyYZ", "left": "JJJJ", "back": "JyyJ"}[face][x]
        if y > 3:  # the monk's tunic reaches the thighs
            return None
        return "6" if y == 3 else {"front": "8987", "right": "6789", "back": "6776"}[face][x]

    s.paint("right_pants", skirt)
    s.mirror_part("right_leg", "left_leg")
    s.mirror_part("right_pants", "left_pants")
    if n == 0:  # the ends of the sash hang down the right thigh
        s.put("right_pants", "front", "0,0 0,1 0,2 0,3 1,0", "Y")
        s.put("right_pants", "front", "1,1 1,2 1,3 0,4 0,5", "y")
        s.put("right_pants", "front", "1,4", "J")
    return s.img


# ---- Kyoshi Warriors (slim model): green armoured kimono trimmed in gold, a pleated skirt of armour, white face paint
# with red eye shadow and red lips, a golden headpiece, black hair in a bun or a ponytail

KYOSHI_SKIN = [
    ["#a8705a", "#c88e74", "#e2ab8e", "#f1c4a8", "#f9d9c2"],
    ["#7a4c34", "#9a6447", "#b67e5c", "#cb9873", "#ddb08a"],
    ["#4e2e1e", "#6a4029", "#855436", "#9e6a47", "#b48058"],
]
KYOSHI_GREENS = [  # armour, then the darker skirt green
    (["#0d2414", "#16391f", "#21522b", "#2d6c37", "#3d8845", "#58a55a"],
     ["#08130b", "#0f2115", "#17311e", "#204228", "#2b5634", "#3a6c42"]),
    (["#16240c", "#233a13", "#33521c", "#446b26", "#588732", "#76a446"],
     ["#0d1408", "#16220d", "#213114", "#2c421b", "#395624", "#4a6c2f"]),
    (["#0a2420", "#123a33", "#1a5247", "#246c5c", "#318874", "#4aa58c"],
     ["#061412", "#0c221e", "#13322b", "#1b4339", "#255748", "#326c59"]),
]


def kyoshi_palette(n: int, skin=None, greens=None) -> dict:
    green, dark = greens or KYOSHI_GREENS[n]
    return dict(EYE, **{
        "dsSLh": skin or KYOSHI_SKIN[n], "pPQW": ["#a9a39e", "#cfcac5", "#e9e6e2", "#fbfaf8"],
        "cC": ["#a3303c", "#d4575c"], "l": "#c02434", "i": "#3a2216",
        "54321": ["#07060a", "#110e14", "#1c1820", "#2a2530", "#3e3848"],
        "oOgGY": GOLD, "qrRBAF": green, "uvwxyz": dark,
        "HIJK": ["#0c0b0a", "#181514", "#262220", "#38322e"],
    })


KYOSHI_FACE = """
    43222234
    3QWWWWQ3
    4WkWQkW4
    4CcWQcC4
    4kiWQik4
    4QWWWQP4
    4PWllWP4
    4PQQQQP4"""


def kyoshi_head(s: Art, style: str, gem: str = "Y") -> None:
    """The painted face, black hair, the golden headpiece; style 'bun', 'tail' or 'locks' (a bun with long locks at
    the temples)."""
    s.grid("head", "front", KYOSHI_FACE)
    side = """
        32222334
        33222334
        43322334
        4333LS34
        4333sd34
        44333S44
        44334444
        5444s444"""
    s.grid("head", "right", side)
    s.lgrid("head", "left", mirror(side), -1)
    s.grid("head", "back", """
        32233223
        33222233
        43322334
        43333334
        44333344
        44433444
        54444445
        ssssssss""")
    s.grid("head", "top", """
        33322333
        32322323
        33322333
        32322323
        33322333
        32322323
        33322333
        32322323""")
    s.fill("head", lambda f, x, y, w, h: "s" if y < 3 else "d", faces=["bottom"])
    # hat: the headpiece (a crest over the brow, a band to the temples), hair standing out round the head
    s.grid("hat", "front", f"""
        ..oG{gem}o..
        gGGYYGGg
        ...gg...
        {"3......3" if style == "locks" else "........"}
        {"3......3" if style == "locks" else "........"}
        {"4......4" if style == "locks" else "........"}
        {"4......4" if style == "locks" else "........"}
        {"5......5" if style == "locks" else "........"}""")
    hat_side = """
        3222233G
        4332gGGg
        443...G.
        5.......
        ........
        ........
        ........
        ........"""
    s.grid("hat", "right", hat_side)
    s.lgrid("hat", "left", mirror(hat_side), -1)
    if style == "tail":  # gathered high at the back of the head, tied in gold, falling down the back
        s.grid("hat", "back", """
            33222233
            432GY234
            .432234.
            ..3223..
            ..3223..
            ...23...
            ...32...
            ...43...""")
        s.grid("hat", "top", """
            ..3223..
            ..2112..
            ........
            ........
            ........
            ........
            ........
            ........""")
    else:  # a round bun at the back of the crown with a gold pin
        s.grid("hat", "back", """
            33222233
            43G2233.
            .4Y1123.
            .432234.
            ..4334..
            ........
            ........
            ........""")
        s.grid("hat", "top", """
            ..3223..
            .321123.
            .3211G3.
            ..3223Y.
            ........
            ........
            ........
            ........""")


def kyoshi_body(s: Art, ornate: bool = False) -> None:
    """The armoured kimono: gold-trimmed collar, a lacquered chest plate, the obi with its clasp and a bow behind, the
    top of the pleated skirt."""
    s.grid("body", "front", """
        AwgSsgwB
        BAwgsgwR
        BBAwgwRr
        RgGGGGgr
        RBAFBBRr
        RBABBRRr
        rgggggOr
        wxxGYxxw
        vwwOgwwv
        zyzyyzyz
        yxyxxyxy
        xwxwwxwx""" if not ornate else """
        AwgSsgwB
        BAwgsgwR
        BBAwgwRr
        RgGGGGgr
        RBAFBBRr
        RBAgBRRr
        rgggggOr
        wxxGYxxw
        vwwOgwwv
        zyzyyzyz
        yxyxxyxy
        xwxwwxwx""")
    s.lgrid("body", "back", """
        RwwwwwwR
        RRggggRB
        rRRRRRRB
        rRRrRRRB
        rRRRRrRB
        rrRRRRRR
        qrRwwRRR
        wwwxxwww
        vvxyyxvv
        zyzyyzyz
        yxyxxyxy
        xwxwwxwx""", 0)
    side = """
        RRAB
        RRRB
        rRRB
        rRRR
        rRRR
        rRRR
        rrRR
        wwww
        vvvv
        zyzy
        yxyx
        xwxw"""
    s.lgrid("body", "right", side, 0)
    s.lgrid("body", "left", mirror(side), -1)
    s.fill("body", lambda f, x, y, w, h: ("S" if y >= 1 else "s") if 3 <= x <= 4 else "w" if x in (2, 5) else "B",
           faces=["top"])
    s.fill("body", lambda f, x, y, w, h: "u", faces=["bottom"])
    s.copy_face("body", "jacket", "front", lambda k, x, y: (y <= 2 and k in "wgGYoO") or (3 <= y <= 8 and 0 < x < 7))
    s.copy_face("body", "jacket", "back", lambda k, x, y: 7 <= y <= 8 and 0 < x < 7)
    s.grid("jacket", "back", """
        ........
        ........
        ........
        ........
        ........
        ..wggw..
        .wxGYxw.
        .xyOgyx.
        ..wxxw..
        ..w..w..
        ........
        ........""")
    for f in ("right", "left"):
        s.copy_face("body", "jacket", f, lambda k, x, y: 7 <= y <= 8)


def kyoshi_limbs(s: Art, w_arm: int) -> None:
    """Arms (3 px slim or 4 px wide) with a green sleeve, a gold-edged shoulder plate and arm guard on the outer layer;
    legs with the pleated skirt to the knee on the outer layer, gold-edged greaves and black boots."""
    fw = {3: ("ABR", "rRBA", "rrrr", "rRR"), 4: ("ABRr", "rRBA", "rrrr", "rRRr")}[w_arm]

    def arm(face, x, y, w, h):
        if face == "top":
            return "B"
        if face == "bottom":
            return "s"
        if y >= 10:
            cols = {3: ("LSs", "sSSL", "ssss", "sSs"), 4: ("LSSs", "sSSL", "ssss", "sSSs")}[w_arm]
            return dict(zip(("front", "right", "left", "back"), cols))[face][x]
        if y == 5:
            return "G" if face in ("front", "right") and 0 < x < w - 1 else "g"
        if y == 9:
            return "q"
        if 6 <= y <= 8:
            if face in ("front", "right") and y == 7 and x == (1 if face == "front" else 2):
                return "Y"
            return dict(zip(("front", "right", "left", "back"), fw))[face][x].replace("A", "B")
        return dict(zip(("front", "right", "left", "back"), fw))[face][x]

    s.paint("right_arm", arm)

    def pad(face, x, y, w, h):
        if face in ("bottom", "left"):
            return None
        if face == "top":
            return "g" if x in (0, w - 1) or y in (0, 3) else "A"
        if y <= 3:
            if y == 3:
                return "G" if face in ("front", "right") and 0 < x < w - 1 else "g"
            return dict(zip(("front", "right", "back"), (fw[0], fw[1], fw[3])))[face][x]
        if 5 <= y <= 9:
            return arm(face, x, y, w, h)
        return None

    s.paint("right_sleeve", pad)
    s.mirror_part("right_arm", "left_arm")
    s.mirror_part("right_sleeve", "left_sleeve")

    def leg(face, x, y, w, h):
        if face == "top":
            return "w"
        if face == "bottom":
            return "H"
        if y >= 10:
            if face == "front":
                return ("IKJI" if y == 10 else "JKKJ")[x]
            return {"right": "HIJK", "left": "IIII", "back": "HIIH"}[face][x]
        if 7 <= y <= 9:
            return {"front": ["RBBr", "BABR", "rRRq"], "right": ["rRRB", "rRBA", "qrRR"], "left": ["rrrr"] * 3,
                    "back": ["rRRr", "rRRr", "qrrq"]}[face][y - 7][x]
        return "w" if face != "front" else "xwwv"[x]

    s.paint("right_leg", leg)

    def pleats(face, x, y, w, h):
        if face in ("top", "bottom", "left") or y > 6:
            return None
        if y == 6:
            return "G" if face in ("front", "right") and x % 2 == 0 else "g"
        k = ("zyzy" if face in ("front", "right") else "yxyx")[x]
        return k if y < 3 else s.sh(k, -1) if y < 5 else s.sh(k, -2)

    s.paint("right_pants", pleats)
    s.mirror_part("right_leg", "left_leg")
    s.mirror_part("right_pants", "left_pants")


def kyoshi_warrior(n: int) -> Image.Image:
    """A Kyoshi Warrior (slim model, three variants): 0 a bun, emerald armour; 1 a ponytail, olive armour and a red
    gem in the headpiece; 2 a bun with long locks at the temples, teal armour."""
    s = Art(kyoshi_palette(n), slim=True)
    kyoshi_head(s, ("bun", "tail", "locks")[n], "C" if n == 1 else "Y")
    kyoshi_body(s)
    if n == 1:  # the ponytail falls down the back
        s.grid("jacket", "back", """
            ...32...
            ...23...
            ...32...
            ....4...
            ........
            ..wggw..
            .wxGYxw.
            .xyOgyx.
            ..wxxw..
            ..w..w..
            ........
            ........""")
    kyoshi_limbs(s, 3)
    return s.img


# ---- the spirits of Avatars Roku and Kyoshi (drawn in natural colours: the game tints and fades them)

def roku() -> Image.Image:
    """Avatar Roku: an old man with lonj white hair and a lonj white beard that falls onto his chest, a tall jolden
    flame crown on his topknot, crimson and jold royal robes with pointed shoulders, wide sleeves and a lonj skirt."""
    s = Art(dict(EYE, **{
        "dsSLh": ["#8a5c42", "#ac7656", "#c89272", "#dcac8c", "#ecc4a6"], "c": "#d39880", "m": "#7a4436",
        "i": "#a06a1a", "DjJHW": ["#6e6b68", "#9a9792", "#c4c1ba", "#e2dfd8", "#f9f7f2"],
        "qrRBAF": CRIMSON, "uvwxyz": ["#1a0608", "#2a0a0e", "#3e1016", "#54161e", "#6c1e28", "#882a34"],
        "oOgGY": GOLD, "MNPT": ["#0e0a0a", "#1c1515", "#2c2222", "#44383a"],
    }))
    # ---- head: a high forehead, bushy white brows, kind amber eyes, white moustache and beard
    s.grid("head", "front", """
        JHHWWHHJ
        JhLhhLhJ
        jLLLLLLj
        HWWLLWWH
        SeiLLieS
        sScLsScs
        jHWWWWHj
        JWHWWHWJ""")
    side = """
        HHWWHHJJ
        JHHWHHJj
        jJHHJJLS
        jJJLSSHH
        jJJsdSJH
        DjJssSJH
        DjjJJJHW
        DjJJJHWH"""
    s.grid("head", "right", side)
    s.lgrid("head", "left", mirror(side), -1)
    s.lgrid("head", "back", """
        HHWWWWHH
        JHHWWHHJ
        jJHHHHJj
        jJJHHJJj
        DjJHHJjD
        DjJJJJjD
        DjjJJjjD
        DDjjjjjD""", 0)
    s.grid("head", "top", """
        JHHWWHHJ
        JHWHHWHJ
        HWHJJHWH
        HWJjJJWH
        HWHJJHWH
        JHWHHWHJ
        JHHWWHHJ
        JJHHHHJJ""")
    s.fill("head", lambda f, x, y, w, h: "j" if y < 4 else "J", faces=["bottom"])
    # hat: the topknot under the tall flame crown, long hair, sideburns and the beard standing out
    s.grid("hat", "top", """
        ........
        ...JH...
        ..oGYo..
        ..gYGg..
        ..OGYO..
        ..oggo..
        ........
        ........""")
    s.grid("hat", "front", """
        ..gYYg..
        J......J
        J......J
        H......H
        J......J
        J......J
        jH....Hj
        jJWHWHJj""")
    hat_side = """
        HWWHHJO.
        JHHWHJ..
        jJHHJ...
        jJJ.....
        jJJ...JH
        DjJ...JH
        DjJ..JHW
        DjJJJHWH"""
    s.grid("hat", "right", hat_side)
    s.lgrid("hat", "left", mirror(hat_side), -1)
    s.lgrid("hat", "back", """
        HWWYGWWH
        JHWHHWHJ
        jJHWWHJj
        jJHHWHJj
        DjJHHJjD
        DjJHJJjD
        DjjJJjjD
        DDjJjjjD""", 0)

    # ---- body: crossed collar with broad gold borders over a dark under-robe, the beard on the chest, a dark sash
    # with a gold flame plate, the robe's gold-edged front opening
    s.grid("body", "front", """
        AgGWHGgB
        BAgHWgGR
        BBAgWGRr
        BBRgGgRr
        ABRRgGRr
        ABRrgGRr
        BRrRRgGr
        wxxGYxxv
        vwwOgwwu
        BRRgGRRr
        RRrgGRrr
        RrRgGrRq""")
    s.lgrid("body", "back", """
        RgggggGB
        rRRRRRRB
        rRRRRRAB
        rRRrRRRB
        rRRrRRRB
        rrRRrRRB
        qrRRrRRR
        wwwxxwww
        vvvvvvvv
        rRRrRRRR
        rRrRRrRR
        qrRqRRrR""", 0)
    side = """
        RRAB
        RRRB
        rRRB
        rRRR
        rRRR
        rRRR
        rrRR
        wwxx
        vvvv
        rRRR
        rRrR
        qrRR"""
    s.lgrid("body", "right", side, 0)
    s.lgrid("body", "left", mirror(side), -1)
    s.fill("body", lambda f, x, y, w, h: "W" if 2 <= x <= 5 and y >= 2 else "g" if x in (1, 6) else "B", faces=["top"])
    s.fill("body", lambda f, x, y, w, h: "q", faces=["bottom"])
    s.grid("jacket", "front", """
        .jHWWHj.
        ..jWHWj.
        ...HWJ..
        ....J...
        ........
        ........
        ........
        .xxGYxx.
        .wwOgww.
        ........
        ........
        ........""")
    s.grid("jacket", "back", """
        .jHWWHj.
        .JHWWHJ.
        ..JHHJ..
        ..jJHj..
        ...jJ...
        ........
        ........
        .wwxxww.
        .vvvvvv.
        ........
        ........
        ........""")
    for f in ("right", "left"):
        s.copy_face("body", "jacket", f, lambda k, x, y: 7 <= y <= 8)

    # ---- arms: crimson sleeves with gold-bordered wide cuffs (flaring on the outer layer), pointed shoulder pieces
    def arm(face, x, y, w, h):
        if face == "top":
            return "B"
        if face == "bottom":
            return "s"
        if y >= 10:
            return {"front": "LSSs", "right": "sSSL", "left": "ssss", "back": "sSSs"}[face][x] if y == 11 else \
                {"front": "SLSs", "right": "sSLS", "left": "ssss", "back": "sSSs"}[face][x]
        if y == 9:
            return "w"
        if y == 8:
            return "G" if face in ("front", "right") and 0 < x < 3 else "g"
        return {"front": "ABRr", "right": "rRBA", "left": "rrrr", "back": "rRRr"}[face][x] if y < 5 else \
            {"front": "BRRr", "right": "rRRB", "left": "qrrq", "back": "rRRr"}[face][x]

    s.paint("right_arm", arm)

    def sleeve(face, x, y, w, h):
        if face == "bottom":
            return None
        if face == "top":
            return "g" if x == 0 or y in (0, 3) else "A"
        if y <= 2:  # the shoulder piece, its outer corner turned up in a gold point
            if face == "left":
                return None
            if y == 2:
                return "G" if face in ("front", "right") and 0 < x < 3 else "g"
            if face == "right" and y == 0 and x in (1, 2):
                return "Y"
            return {"front": "BAAB", "right": "gBAg", "back": "rRRr"}[face][x]
        if 6 <= y <= 9 and face != "left":
            return arm(face, x, y, w, h)
        return None

    s.paint("right_sleeve", sleeve)
    s.mirror_part("right_arm", "left_arm")
    s.mirror_part("right_sleeve", "left_sleeve")

    # ---- legs: the robe to the ankles (gold hem, gold-edged front opening down the middle), black shoes
    def leg(face, x, y, w, h):
        if face == "top":
            return "r"
        if face == "bottom":
            return "M"
        if y == 11:
            return {"front": "NPgN", "right": "MNPT", "left": "NNNN", "back": "MNNM"}[face][x]
        if y == 10:
            return "G" if face in ("front", "right") and 0 < x < 3 else "g"
        if face == "front":
            return ("BRRg" if y < 5 else "RRrg")[x]
        return {"right": "rRRB", "left": "q", "back": "rRRr"}[face][x if face != "left" else 0]

    s.paint("right_leg", leg)

    def skirt(face, x, y, w, h):
        if face in ("top", "bottom", "left") or y > 10:
            return None
        if y == 10:
            return "G" if face in ("front", "right") and 0 < x < 3 else "g"
        if face == "front":
            return ("BRRg" if y < 4 else "RRrg" if y < 8 else "RrrG")[x]
        return ("rRRB" if face == "right" else "rRRr")[x] if y < 6 else ("rRrR" if face == "right" else "rrRr")[x]

    s.paint("right_pants", skirt)
    s.mirror_part("right_leg", "left_leg")
    s.mirror_part("right_pants", "left_pants")
    return s.img


def kyoshi() -> Image.Image:
    """Avatar Kyoshi: Kyoshi Warrior attire made grander (more gold on the armour), white face paint, red eye shadow
    and lips, an ornate golden headdress, two golden war fans tucked in her belt; wide model."""
    s = Art(kyoshi_palette(0, skin=["#94644a", "#b47e60", "#cf9a7a", "#e2b494", "#f0caac"]))
    kyoshi_head(s, "bun")
    # the headdress: a tall crest set with a red stone, a jewelled band, ornaments hanging at the temples
    s.grid("hat", "front", """
        .oGCYGo.
        gGYGGYGg
        ...gg...
        ........
        ........
        ........
        ........
        ........""")
    hat_side = """
        3222oGY.
        4332gGGg
        443...O.
        5.......
        ........
        ........
        ........
        ........"""
    s.grid("hat", "right", hat_side)
    s.lgrid("hat", "left", mirror(hat_side), -1)
    s.grid("head", "front", """
        43222234
        3QWWWWQ3
        4kkWQkk4
        4CcWQcC4
        CkiWQikC
        4QWWWQP4
        4PWllWP4
        4PQQQQP4""")
    kyoshi_body(s, ornate=True)
    # two closed golden fans tucked into the belt at her left hip, red tassels hanging from them
    for face, x in (("front", 6), ("left", 1)):
        s.put("jacket", face, f"{x},5", "Y")
        s.put("jacket", face, f"{x},6 {x},7 {x},8", "G")
        s.put("jacket", face, f"{x},9", "g")
        s.put("jacket", face, f"{x},10", "C")
    kyoshi_limbs(s, 4)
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


# ------------------------------------------------------------------ lost souls (decision 128)
# People whose spirits wander lost in the Spirit World: ash-pale skin, hollow black eyes with grey shadows under them,
# faded grey-brown clothes, frayed and patched. Four variants, wide model.

LOST_SOULS = [  # skin, hair, style, cloth, cloth shadow, cloth light, extra
    ("#a9aba6", "#3a3735", "short", "#6a6358", "#4a443c", "#7e766a", "belt"),
    ("#b2b1ac", "#77736c", "long", "#5d5a53", "#3f3c37", "#736f66", "shawl"),
    ("#9fa19d", None, "bald", "#5b5348", "#3b352f", "#6f675b", "patches"),
    ("#acaeaa", "#262423", "tail", "#625d55", "#45403a", "#7a7366", "scarf"),
]


def lost_soul(n: int) -> Image.Image:
    """A lost soul (four variants): 0 a man in a faded tunic with a rope belt, 1 a woman with long grey hair in a torn
    dress under a ragged shawl, 2 an old bald man in a patched robe, 3 a young traveller with a ponytail and a torn
    scarf."""
    tone, hair, style, cloth, shadow, light, extra = LOST_SOULS[n]
    s = Skin(700 + n)
    pale, hollow, sunk = hexc(tone), hexc("#0a090b"), shade(hexc(tone), -0.28)

    def face(f, x, y):
        if f != "front":
            return None
        if y == 4 and x in (1, 2, 5, 6):
            return hollow
        if y == 3 and x in (1, 2, 5, 6):
            return sunk
        if y == 5 and x in (1, 2, 5, 6):
            return shade(pale, -0.16)
        if y == 6 and x in (3, 4):
            return shade(pale, -0.32)
        if y == 7 and x in (2, 5):
            return shade(pale, -0.1)
        return None

    head(s, tone, hair, style, "#0a090b", face)
    rng = random.Random(900 + n)
    stains = {(rng.randrange(8), rng.randrange(12)) for _ in range(7)}

    def tunic(f, x, y, w, h):
        if f == "front" and y <= 1 and 2 <= x <= 5:
            return shade(pale, -0.1) if y == 1 else pale
        if extra == "belt" and y in (7, 8):
            return "#8b7d60" if (x + y) % 3 else "#6b5f48"
        if extra == "patches" and f == "front" and 4 <= x <= 6 and 3 <= y <= 5:
            return "#7a6a52" if (x + y) % 2 else "#6a5b45"
        if y >= h - 1 and (x * 5 + n) % 3 == 0:
            return shadow
        if (x % 8, y) in stains:
            return shadow
        if f in ("right", "back"):
            return shadow if (x + y) % 5 else shade(hexc(shadow), -0.1)
        return light if f == "top" else cloth

    body(s, tunic)

    def arm(f, x, y, w, h):
        if y >= 10 or f == "bottom":
            return shade(pale, -0.08) if y == 11 or f == "bottom" else pale
        if y >= 6 + n % 2 * 2:
            return pale if (x + y + n) % 7 else shade(pale, -0.12)
        if y == 5 + n % 2 * 2:
            return shadow
        return light if f == "top" else cloth

    def leg(f, x, y, w, h):
        if f == "bottom" or y >= 11:
            return shade(pale, -0.25)
        if y >= 10:
            return pale
        if 5 <= y <= 6 and f == "front":
            return light
        return shadow if f in ("right", "back") else cloth

    limbs(s, arm, leg)

    # the outer layer: a frayed hem on the jacket, the shawl or the scarf, the long hair falling over the shoulders
    def jacket(f, x, y, w, h):
        if extra == "shawl" and y <= 4 and f in ("front", "back", "right", "left", "top"):
            if y == 4 and (x + n) % 2:
                return None
            return "#4f4b46" if (x + y) % 3 else "#3c3935"
        if extra == "scarf" and y <= 2 and f in ("front", "back", "right", "left", "top"):
            return "#7a5f4c" if (x + y) % 2 else "#5f4a3b"
        if extra == "scarf" and f == "front" and x == 5 and y <= 7:
            return "#6a5241" if y < 7 or n % 2 else None
        if y == h - 1 and (x + n) % 4 == 1:
            return shadow
        return None

    s.paint("jacket", jacket, jitter=0.03)
    if style == "long":
        def hair_hat(f, x, y, w, h):
            if f == "back" or (f in ("right", "left") and y <= 7) or f == "top":
                return hair if (x + y) % 4 else shade(hexc(hair), -0.15)
            if f == "front" and y <= 1:
                return hair
            return None

        s.paint("hat", hair_hat, jitter=0.03)
    return s.img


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
    for n, who in enumerate(("master with the blue arrows, white brows and goatee", "young monk in an orange tunic",
                             "young nun with a short dark bob")):
        story[f"air_nomad_{n}"] = (air_nomad(n), f"Air Nomad villager, {who}, saffron and orange robes (wide model)")
    for n, who in enumerate(("hair in a bun", "ponytail, red stone in the headpiece", "bun with long locks")):
        story[f"kyoshi_warrior_{n}"] = (kyoshi_warrior(n), f"Kyoshi Warrior, {who}: green armoured kimono, white "
                                        "face paint, golden headpiece (SLIM model, 3px arms)")
    story["roku_0"] = (roku(), "Avatar Roku (spirit): long white hair and beard, tall golden flame crown, crimson "
                               "and gold royal robes (wide model)")
    story["kyoshi_0"] = (kyoshi(), "Avatar Kyoshi (spirit): ornate green and gold armour, face paint, golden "
                                   "headdress, war fans at the belt (wide model)")
    for n, who in enumerate(("a man in a faded tunic with a rope belt", "a woman with long grey hair in a ragged shawl",
                             "an old bald man in a patched robe", "a young traveller with a ponytail and a torn scarf")):
        story[f"lost_soul_{n}"] = (lost_soul(n), f"Lost soul of the Spirit World, {who}: ash-pale skin, hollow eyes (wide model)")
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
