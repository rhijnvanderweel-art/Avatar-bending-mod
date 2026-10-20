"""
Placeholder skins for the hostile benders (player skin layout, 64x64) and their spawn eggs (16x16). All original pixel
art, drawn from simple rules per body part: an Air Nomad in yellow and orange robes with the blue arrow, a Water Tribe
warrior in a blue parka with white fur, a Fire Nation bender in dark red and black with gold trim, an Earth Kingdom
bender in green and tan, and a Fire Nation soldier in red armour with a dark helmet and face mask. Three of each, with
different skin tones and hair.

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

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


def generate(tex: Path, register) -> None:
    for name, img in skins().items():
        path = tex / f"entity/npc/{name}.png"
        save(img, path)
        register(path, "NPC skins", f"Hostile bender skin {name} (64x64 player layout)")
    for variant, (base, spot) in EGG_COLORS.items():
        path = tex / f"item/{EGG_IDS[variant]}_spawn_egg.png"
        save(egg(base, spot), path)
        register(path, "Items", f"Spawn egg of the {EGG_IDS[variant].replace('_', ' ')}")
