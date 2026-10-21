"""16x16 ability symbols: a flat, dark tile in the element's colours with a bright 1-px frame, and on it a pictogram
of what the ability does (a projectile with its trail, a wall facing an arrow, a figure riding something ...).

Called from tools/gen_textures.py. Output: textures/gui/sprites/ability/<group>/<name>.png, which is the sprite
id AbilityDef.iconPath() points at (avatarbending:ability/air/gust ...). Used by the fighting hotbar, the skill tree,
the info panel and the unlock toast.

Each glyph is drawn pixel by pixel on the 14x14 inside of the tile, as a grid of palette letters (hand-placed rows of
text, or exact pixel shapes: discs, thick lines, polygons). Every shape then gets a dark 1-px outline automatically, so
glyphs stay readable at 16 px. Letters: W white, M/L/D the element's light, mid and deep glyph colours, P the bender
(a person), R a hostile projectile, plus a few fixed colours (wood, metal, ice, stone ...). The full-moon water symbols
are the same glyphs drawn with the night-blue water_moon palette and a small full moon on the frame corner.
"""
from __future__ import annotations

import math
from pathlib import Path
from typing import Callable

from PIL import Image

from pixelart import hexc, save

N = 14  # glyph area: the inside of the 16x16 tile

# colours every element shares (an element palette may override them)
COMMON = {
    "W": "#ffffff",  # highlight / white
    "P": "#f4f1ea",  # the bender (a person)
    "R": "#ff4a3d",  # hostile projectile
    "B": "#9a6232",  # wood
    "H": "#5b5f6e",  # dark metal / handles
    "G": "#c9ced8",  # steel
    "K": "#101014",  # pupil, deep shadow
    "Y": "#ffe14d",  # yellow
    "V": "#ffffff",  # eye white
    "E": "#7fd06a",  # green: unharmed / fine
}

# per element: tile frame, tile background, glyph outline and glyph colours
PALETTES = {
    "air": {"frame": "#f6a63c", "bg": "#5c2c0b", "k": "#1d0c02",
            "M": "#fff1c4", "L": "#ffc93f", "D": "#f07f22", "S": "#8a4815"},
    "water": {"frame": "#4fa3f0", "bg": "#0f3170", "k": "#03102b",
              "M": "#d4f0ff", "L": "#62b6f2", "D": "#2a6fd0", "I": "#a8ecff"},
    # the same water symbols under a full moon: night blue with silvery glyphs
    "water_moon": {"frame": "#b9c6f2", "bg": "#070f33", "k": "#01030f",
                   "W": "#f2f5ff", "M": "#c9d4ff", "L": "#8399ea", "D": "#4a5cc0", "I": "#b4c3ff",
                   "P": "#e4e8f6", "R": "#ff6a7a", "moon": "#fff6c8"},
    "fire": {"frame": "#ff6a3a", "bg": "#4c0a0f", "k": "#1c0305",
             "W": "#fffbe2", "M": "#ffd84a", "L": "#ff8a1f", "D": "#e3262c", "R": "#ffffff"},
    "earth": {"frame": "#86c25a", "bg": "#22401a", "k": "#0d1806",
              "W": "#f3e6bd", "M": "#d2ae6c", "L": "#a27a45", "D": "#6b4e2a", "E": "#7fd06a"},
    "lightning": {"frame": "#93a8ff", "bg": "#161a4c", "k": "#05061a",
                  "M": "#d2f4ff", "L": "#7fd2ff", "D": "#3d74ff"},
    "blood": {"frame": "#ec4b6c", "bg": "#3e081b", "k": "#130208",
              "M": "#f6bccb", "L": "#e8324f", "D": "#8e0f2b"},
    "avatar": {"frame": "#7fd8ff", "bg": "#18223d", "k": "#04070f",
               "M": "#c4f2ff", "L": "#4fc3ff", "D": "#2b5f9c", "S": "#3c4e74",
               "a": "#ffa733", "w": "#3f8fff", "f": "#ff4a2a", "e": "#5fc045"},
}

GLYPHS: dict[str, Callable] = {}


def glyph(ability_id: str):
    def deco(fn):
        GLYPHS[ability_id] = fn
        return fn
    return deco


EMPTY = "._,"  # '.' empty, ',' empty that never gets an outline ('_' in art() also clears to empty)


class Grid:
    """The 14x14 glyph as a grid of palette letters."""

    def __init__(self):
        self.p = [["."] * N for _ in range(N)]

    def put(self, x: int, y: int, ch: str) -> None:
        if 0 <= x < N and 0 <= y < N:
            self.p[y][x] = ch

    def art(self, rows: list[str], x0: int = 0, y0: int = 0) -> None:
        """Stamp rows of letters; '.' keeps what is there, '_' clears, ',' clears and blocks the outline."""
        for dy, row in enumerate(rows):
            for dx, ch in enumerate(row):
                if ch == ".":
                    continue
                self.put(x0 + dx, y0 + dy, "." if ch == "_" else ch)

    def _each(self, test, ch):
        for y in range(N):
            for x in range(N):
                if test(x + 0.5, y + 0.5):
                    self.p[y][x] = ch

    def disc(self, cx, cy, r, ch):
        self._each(lambda x, y: (x - cx) ** 2 + (y - cy) ** 2 <= r * r, ch)

    def ring(self, cx, cy, r0, r1, ch):
        self._each(lambda x, y: r0 * r0 < (x - cx) ** 2 + (y - cy) ** 2 <= r1 * r1, ch)

    def rect(self, x0, y0, x1, y1, ch):
        """Inclusive pixel rectangle."""
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.put(x, y, ch)

    def line(self, pts, w, ch):
        """Polyline of thickness w through pixel coordinates (pixel x covers x..x+1)."""
        segs = list(zip(pts, pts[1:])) or [(pts[0], pts[0])]
        self._each(lambda x, y: min(_seg_dist(x, y, a, b) for a, b in segs) <= w / 2, ch)

    def poly(self, pts, ch):
        self._each(lambda x, y: _inside(x, y, pts), ch)

    def arc(self, cx, cy, r, a0, a1, w, ch, steps=40):
        pts = [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / steps)),
                cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / steps))) for i in range(steps + 1)]
        self.line(pts, w, ch)

    def mirror(self) -> None:
        """Flip left-right."""
        self.p = [row[::-1] for row in self.p]

    def over(self, layer: "Grid") -> None:
        """Lay another grid on top, with a dark outline where it covers this one."""
        for y in range(N):
            for x in range(N):
                if layer.p[y][x] in EMPTY:
                    continue
                for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < N and 0 <= ny < N and layer.p[ny][nx] in EMPTY and self.p[ny][nx] not in EMPTY:
                        self.p[ny][nx] = "k"
        for y in range(N):
            for x in range(N):
                if layer.p[y][x] not in EMPTY:
                    self.p[y][x] = layer.p[y][x]

    def figure(self, x0: int, y0: int, ch: str = "P") -> None:
        """The bender: a 6x6 person with the arms out."""
        self.art([s.replace("P", ch) for s in FIGURE], x0, y0)


FIGURE = ["..PP..",
          "..PP..",
          "PPPPPP",
          "..PP..",
          ".PPPP.",
          ".P..P."]


def _seg_dist(px, py, a, b):
    (ax, ay), (bx, by) = a, b
    dx, dy = bx - ax, by - ay
    l2 = dx * dx + dy * dy
    t = 0.0 if l2 == 0 else max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / l2))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def _inside(x, y, pts):
    n, c = len(pts), False
    for i in range(n):
        (x0, y0), (x1, y1) = pts[i], pts[(i + 1) % n]
        if (y0 > y) != (y1 > y) and x < (x1 - x0) * (y - y0) / (y1 - y0) + x0:
            c = not c
    return c


def colour(group: str, ch: str):
    pal = PALETTES[group]
    return hexc(pal[ch] if ch in pal else COMMON[ch])


def tile(group: str) -> Image.Image:
    """Flat dark background, bright 1-px frame, rounded corners."""
    pal = PALETTES[group]
    img = Image.new("RGBA", (16, 16), hexc(pal["bg"]))
    px = img.load()
    fr = hexc(pal["frame"])
    for k in range(16):
        for x, y in ((k, 0), (k, 15), (0, k), (15, k)):
            px[x, y] = fr
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        px[x, y] = fr
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        px[x, y] = (0, 0, 0, 0)
    return img


# the full moon on the top right corner of the full-moon water symbols (tile coordinates)
MOON = [(13, 0), (14, 0), (12, 1), (13, 1), (14, 1), (15, 1), (12, 2), (13, 2), (14, 2), (15, 2), (13, 3), (14, 3)]
MOON_RIM = [(11, 1), (11, 2), (12, 3), (12, 4), (13, 4), (14, 4), (12, 0)]


def icon(group: str, draw: Callable) -> Image.Image:
    g = Grid()
    draw(g)
    base = tile(group)
    px = base.load()
    k = colour(group, "k")
    for y in range(N):
        for x in range(N):
            ch = g.p[y][x]
            if ch in EMPTY:
                if ch == "." and any(0 <= x + dx < N and 0 <= y + dy < N and g.p[y + dy][x + dx] not in EMPTY
                                     for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1))):
                    px[x + 1, y + 1] = k
                continue
            px[x + 1, y + 1] = colour(group, ch)
    if group == "water_moon":
        for x, y in MOON_RIM:
            if 1 <= x <= 14 and 1 <= y <= 14:
                px[x, y] = k
        for x, y in MOON:
            px[x, y] = colour(group, "moon")
    return base


# ------------------------------------------------------------------------------------------------ air

@glyph("air.light_step")
def _(g):
    # a feather drifting down onto a soft cushion of air: you land lightly
    g.art(["..............",
           "...........MM.",
           ".........MMMM.",
           "........MMMDM.",
           ".......MMMDMM.",
           "......MMMDMM..",
           ".....MMMDMM...",
           "....MMMDMM....",
           "....MMDMM.....",
           "....MDMM......",
           "....D.........",
           "......LL.LL...",
           "..LLLLLLLLLLL.",
           ".............."])


@glyph("air.gust")
def _(g):
    # two curling gusts of wind blowing to the right
    g.art(["..............",
           "........WWWW..",
           ".......WW..WW.",
           "...........WW.",
           "..WWWWWWWWWW..",
           ".WWWWWWWWWW...",
           "..............",
           "..............",
           ".LLLLLLLLLL...",
           "..LLLLLLLLLL..",
           "...........LL.",
           ".......LL..LL.",
           "........LLLL..",
           ".............."])


@glyph("air.vortex_beam")
def _(g):
    # a tornado lying on its side, its tip an arrow pointing back at you: it pulls
    g.art(["..............",
           "...........LW.",
           ".........LWLW.",
           "........WLWLW.",
           "..D...WLWLWLW.",
           ".DD..LWLWLWLW.",
           "DDD.WLWLWLWLW.",
           "DDD.WLWLWLWLW.",
           "DDD.WLWLWLWLW.",
           ".DD..LWLWLWLW.",
           "..D.....WLWLW.",
           "..........WLW.",
           "...........LW.",
           ".............."])


@glyph("air.air_scooter")
def _(g):
    # the bender balancing on a spinning ball of air, speed lines behind
    g.figure(4, 0)
    g.art(["......LLLL....",
           ".....LMMLLL...",
           "WW..LMLLDLLL..",
           "....LLLLDLLL..",
           "WW..LLLDLLLL..",
           ".....LDDLLL...",
           "WW....LLLL...."], 0, 6)


@glyph("air.gale_slash")
def _(g):
    # a crescent blade of air flying right with speed lines
    g.art(["..............",
           ".......MW.....",
           "........MWW...",
           ".........MWW..",
           ".LLLL....MMWW.",
           "..........MWW.",
           "LLLLLLL...MWW.",
           "LLLLLLL...MWW.",
           "..........MWW.",
           ".LLLL....MMWW.",
           ".........MWW..",
           "........MWW...",
           ".......MW.....",
           ".............."])


@glyph("air.staff_slash")
def _(g):
    # the wind staff swung in a wide arc, throwing a long blade of air
    g.arc(0.5, 13.5, 11.2, -84, -72, 1.3, "W")
    g.arc(0.5, 13.5, 11.2, -74, -16, 2.6, "W")
    g.arc(0.5, 13.5, 11.2, -18, -4, 1.3, "W")
    g.arc(0.5, 13.5, 10.2, -66, -24, 1.0, "M")
    g.line([(1, 13), (6.5, 7.5)], 2.0, "B")
    g.art(["DD", "DD"], 6, 6)


@glyph("air.stomp_burst")
def _(g):
    # a boot stamps down and a ring of air blasts out along the ground
    g.art(["...LLLLLLLL...",
           ".LL........LL.",
           "LL..........LL",
           ".LL........LL.",
           "...LLLLLLLL..."], 0, 7)
    boot = Grid()
    boot.art(["..M......M....",
              "..M......M....",
              "..............",
              ".....WWW......",
              ".....WWW......",
              ".....WWW......",
              ".....WWW......",
              ".....WWWW.....",
              ".....WWWWWW...",
              ".....DDDDDD..."])
    g.over(boot)


@glyph("air.twister")
def _(g):
    # a tornado touching down
    g.art(["..............",
           ".WWWWWWWWWWWW.",
           ".LLLLLLLLLLLL.",
           "..WWWWWWWWWW..",
           "...LLLLLLLLL..",
           "...WWWWWWWW...",
           "....LLLLLLL...",
           ".....WWWWWW...",
           "......LLLLL...",
           "......WWWW....",
           "......LLL.....",
           ".....WWW......",
           "...DDDDDDDD...",
           ".............."])


@glyph("air.wind_sphere")
def _(g):
    # the bender safe inside a bubble of air, an arrow about to bounce off
    g.ring(5.5, 8.5, 4.2, 5.4, "L")
    g.arc(5.5, 8.5, 3.5, 200, 250, 1.0, "W")
    g.figure(3, 6)
    g.art(["...R",
           "R.R.",
           "RR..",
           "RRR."], 10, 0)


@glyph("air.sky_tempest")
def _(g):
    # high up on the wind, firing blades down in every direction
    g.figure(4, 0)
    g.art(["....LLLLLL....",
           "..............",
           "..WW......WW..",
           ".WW...WW...WW.",
           "WW....WW....WW",
           "......WW......"], 0, 7)


@glyph("air.tailwind")
def _(g):
    # fast-forward: the wind pushes everyone along
    g.art(["..............",
           ".WW...LL......",
           ".WWW..LLL.....",
           "..WWW..LLL....",
           "...WWW..LLL...",
           "....WWW..LLL..",
           ".....WWW..LLL.",
           ".....WWW..LLL.",
           "....WWW..LLL..",
           "...WWW..LLL...",
           "..WWW..LLL....",
           ".WWW..LLL.....",
           ".WW...LL......",
           ".............."])


# ------------------------------------------------------------------------------------------------ water

@glyph("water.water_bond")
def _(g):
    # a big drop of water with rain around it
    g.art(["..............",
           "............M.",
           "......LL....M.",
           "......LL......",
           ".M...LLLL.....",
           ".M...LLLL.....",
           "....LLLLLL....",
           "...LWLLLLLL...",
           "...WWLLLLLL...",
           "...WLLLLLLD...",
           "...LLLLLLLD...",
           "....LLLLDD....",
           ".....DDDD.....",
           ".............."])


@glyph("water.water_spout")
def _(g):
    # the bender riding a spinning column of water
    g.figure(4, 0)
    g.art(["....WWWWWW....",
           ".....LLDD.....",
           ".....LDDL.....",
           "....LDDLLD....",
           "....DDLLDD....",
           "...LDLLDDLL...",
           "..MLLLDDLLLM..",
           "MMMMMMMMMMMMMM"], 0, 6)


@glyph("water.tide_shield")
def _(g):
    # a wall of water stopping an incoming arrow
    g.art(["...WWWW.......",
           "..WMMMMWW.....",
           "..MLLLLMMW....",
           "..MLLDL..W....",
           "..MLLDL.......",
           "..MLDLLL......",
           "..MLDLLL..R...",
           "..MLDLLL.RRRRR",
           "..MLLDLL..R...",
           "..MLLDLL......",
           ".MLLLDLLL.....",
           ".MLLLLDLL.....",
           "MLLLLLLLLL....",
           ".............."])


@glyph("water.water_whip")
def _(g):
    # a lash of water swung from the fist, cracking at the tip
    pts = [(2.5, 10), (4, 7.5), (6.5, 6.5), (8.5, 7.8), (10.5, 7.2), (11.8, 4.5), (12.3, 2.5)]
    g.line(pts, 2.6, "L")
    g.line(pts[:4], 1.0, "M")
    g.art(["PPP", "PPP", "PP."], 0, 10)
    g.art(["W.W", ".W.", "W.W"], 11, 0)


@glyph("water.deep_freeze")
def _(g):
    # the target frozen solid inside a block of ice
    g.rect(1, 1, 12, 12, "I")
    g.rect(1, 1, 12, 1, "W")
    g.rect(1, 1, 1, 12, "W")
    g.rect(12, 2, 12, 12, "L")
    g.rect(2, 12, 12, 12, "L")
    g.art(["WW", "W."], 2, 2)
    g.figure(4, 4, "D")


@glyph("water.crashing_wave")
def _(g):
    # a big wave curling over to the right
    g.art(["..............",
           ".....WWWWW....",
           "...WWMMMMMWW..",
           "..WMMLLLLLMMW.",
           "..MLLLLL..LLM.",
           ".MLLLLL....LL.",
           ".LLLLL.....L..",
           ".LLLL.........",
           ".LLLLD........",
           ".LLLDDL.......",
           "LLLDDLLL......",
           "LLDDLLLLLLL...",
           "DDDDDDDDDDDDD.",
           ".............."])


@glyph("water.icefall")
def _(g):
    # ice spikes smashing down onto the ground
    for cx, top, w, ln in ((2.5, 2.5, 3.6, 6), (7, 1, 4.6, 10), (11.5, 2.5, 3.6, 6)):
        g.poly([(cx - w / 2, top), (cx + w / 2, top), (cx, top + ln)], "I")
        g.poly([(cx - w / 2, top), (cx - 0.3, top), (cx - 0.3, top + ln)], "W")
    g.rect(2, 0, 2, 1, "M")
    g.rect(11, 0, 11, 1, "M")
    g.rect(0, 12, 13, 13, "D")
    g.art(["W....W"], 4, 11)


@glyph("water.frost_barrage")
def _(g):
    # a volley of ice spikes shooting out
    for x0, y, ln in ((6, 2.5, 7.5), (3, 6.5, 9.5), (5, 10.5, 7.5)):
        g.poly([(x0, y - 1.6), (x0 + ln, y), (x0, y + 1.6)], "I")
        g.poly([(x0, y - 1.6), (x0 + ln, y), (x0, y)], "W")
    g.line([(2, 2.5), (4, 2.5)], 1.0, "L")
    g.line([(0, 6.5), (1, 6.5)], 1.0, "L")
    g.line([(1, 10.5), (3, 10.5)], 1.0, "L")


# ------------------------------------------------------------------------------------------------ blood

@glyph("blood.puppet_master")
def _(g):
    # a hand pulling strings tied to a figure
    g.art(["....MMMMMM....",
           "...MMMMMMMM...",
           "...MMMMMMMM...",
           "..M..M..M..M..",
           "..L..L..L..L..",
           "..L..L..L..L..",
           "..P..LPPL..P..",
           "...P.LPPL.P...",
           "....PPPPPP....",
           "......PP......",
           ".....PPPP.....",
           ".....P..P.....",
           ".....P..P.....",
           ".............."])


@glyph("blood.disarm")
def _(g):
    # the target's sword drops from their grip
    g.art(["...G..........",
           "...B..........",
           "...B......MM..",
           ".GGGGG....MM..",
           "..GVG.....MM..",
           "..GVG.....MM..",
           "..GVG.....MM..",
           "..GVG...MMMMMM",
           "..GVG....MMMM.",
           "..GVG.....MM..",
           "..GVG.........",
           "...V..........",
           "..............",
           ".............."])


# ------------------------------------------------------------------------------------------------ fire

@glyph("fire.ember_skin")
def _(g):
    # standing in flames without burning
    g.art([".L..........L.",
           ".LL.........LL",
           "LML.........ML",
           "LML.........ML",
           "LMML......LMML",
           "LMYL......LYML",
           ".LMYL....LYML.",
           "DLMMMMMMMMMMLD",
           "DDLLMMMMMMLLDD",
           ".DDDDDDDDDDDD."], 0, 2)
    g.figure(4, 1)


@glyph("fire.fireball")
def _(g):
    # a fireball streaking to the right
    g.poly([(0.5, 7), (4, 4.2), (8, 3.5), (8, 10.5), (4, 9.8)], "D")
    g.poly([(2.5, 7), (6, 5), (8, 5), (8, 9), (6, 9)], "L")
    g.disc(9.5, 7, 3.6, "L")
    g.disc(10, 6.8, 2.5, "M")
    g.disc(10.5, 6.3, 1.1, "W")


@glyph("fire.flame_stream")
def _(g):
    # a stream of fire pouring from the fist
    pts = [(4 + t * 9.5, 7 + 1.8 * math.sin(t * 2 * math.pi * 1.2)) for t in [i / 30 for i in range(31)]]
    g.line(pts, 3.4, "L")
    g.line(pts, 1.2, "M")
    g.art(["PPP.", "PPPP", "PPPP", "PPP."], 0, 5)


@glyph("fire.crescent_kick")
def _(g):
    # a wide arc of fire swept by a kick
    g.arc(7, 15, 10.5, 205, 335, 2.6, "L")
    g.arc(7, 15, 10.5, 215, 325, 1.0, "M")
    g.arc(7, 15, 7.6, 222, 318, 1.0, "D")
    for x, y in ((3, 5), (7, 3), (11, 5)):
        g.poly([(x - 1, y + 1.2), (x + 0.5, y - 2), (x + 1.2, y + 1.2)], "L")


@glyph("fire.flame_guard")
def _(g):
    # a shield of fire that sends the blow back where it came from
    g.art(["..............",
           ".LLLLLLL.....R",
           ".LMMMMML....R.",
           ".LMMDMML...R..",
           ".LMDDMML..R...",
           ".LMDDDML.R....",
           ".LMDWDMLR.....",
           "..LMDML..R....",
           "..LMMML...R...",
           "...LML.....R.R",
           "...LML......RR",
           "....L......RRR",
           "..............",
           ".............."])


@glyph("fire.rising_slash")
def _(g):
    # a slash of fire rising out of a cut in the ground
    g.line([(6, 12.5), (7, 9)], 3.4, "L")
    g.line([(7, 9), (8.2, 5)], 2.6, "L")
    g.line([(8.2, 5), (9, 2)], 1.8, "L")
    g.line([(9, 2), (9.4, 0.3)], 1.0, "L")
    g.line([(6.4, 12), (7.2, 8.5), (8.2, 5)], 1.0, "M")
    g.rect(0, 12, 13, 13, "H")
    g.rect(5, 12, 7, 12, "W")
    g.rect(2, 4, 2, 7, "M")
    g.rect(12, 6, 12, 9, "M")


@glyph("fire.fire_slam")
def _(g):
    # a fireball slammed into the ground bursts
    g.poly([(4.6, 7), (5.5, 2.5), (6.5, 4.5), (7, 0.3), (7.5, 4.5), (8.5, 2.5), (9.4, 7)], "D")
    g.disc(7, 7.5, 2.7, "L")
    g.disc(7, 8, 1.6, "M")
    g.line([(4.5, 11.5), (1, 8.5)], 1.3, "M")
    g.line([(9.5, 11.5), (13, 8.5)], 1.3, "M")
    g.line([(3.5, 11.5), (0.5, 11.5)], 1.0, "L")
    g.line([(10.5, 11.5), (13.5, 11.5)], 1.0, "L")
    g.rect(0, 12, 13, 13, "H")
    g.rect(5, 11, 8, 11, "W")


@glyph("fire.fire_daggers")
def _(g):
    # two crossed daggers with blades of fire
    for flip in (False, True):
        if flip:
            g.mirror()
        g.line([(2, 12), (4, 10)], 2.0, "H")
        g.line([(2.5, 8.5), (5.5, 11.5)], 1.2, "G")
        g.line([(4.5, 9.5), (11.5, 2.5)], 2.6, "L")
        g.line([(5, 9), (11.5, 2.5)], 1.0, "M")


@glyph("fire.inferno_blast")
def _(g):
    # both fists blasting a huge cone of fire
    g.poly([(3, 5.5), (3, 8.5), (13.8, 14), (12, 11), (14, 9), (12, 7), (14, 5), (12, 3), (13.8, 0)], "D")
    g.poly([(3, 6), (3, 8), (13.5, 11.5), (11, 9), (13.5, 7), (11, 5), (13.5, 2.5)], "L")
    g.poly([(3, 6.5), (3, 7.5), (13.5, 9), (12, 7), (13.5, 5)], "M")
    g.art(["PP.", "PPP", "PP.", "...", "...", "PP.", "PPP", "PP."], 0, 3)


# ------------------------------------------------------------------------------------------------ lightning

@glyph("lightning.lightning_strike")
def _(g):
    # a bolt of lightning
    g.poly([(9.5, 0.5), (3, 8), (6.8, 8), (4, 13.5), (11.5, 5.5), (7.8, 5.5), (11, 0.5)], "L")
    g.poly([(9.3, 2), (5, 7.2), (8, 7.2), (6.5, 10.5), (9.8, 6.3), (6.8, 6.3)], "W")


@glyph("lightning.redirect")
def _(g):
    # lightning caught, bent around and sent back up
    g.line([(1, 0.5), (3.5, 3.5), (1.8, 5), (4, 8)], 1.8, "L")
    g.arc(7, 8, 3, 180, 360, 1.8, "W")
    g.line([(10, 8), (10, 4.5)], 1.8, "W")
    g.poly([(7.4, 5.2), (10, 1.3), (12.6, 5.2)], "W")


# ------------------------------------------------------------------------------------------------ earth

@glyph("earth.grounded")
def _(g):
    # a figure stuck inside solid rock, and fine
    g.art(["..........E...",
           "...........E.E",
           "............E."])
    g.art(["WWWWWWWWWWWWWW",
           "MMMMMMMMMMMMMM",
           "MLMMMMMMMMMMLM",
           "DDDMMMMMMMMDDD",
           "MMMMMMMMMMMMMM",
           "MMLMMMMMMMMLMM",
           "DDDDMMMMMMDDDD",
           "MMMMMMMMMMMMMM",
           "MLMMMMMMMMMMMM",
           "MMMMMMMMMMMMLM"], 0, 4)
    fig = Grid()
    fig.figure(4, 6)
    g.over(fig)


@glyph("earth.stone_wall")
def _(g):
    # a stone wall shoved forward
    g.art(["..............",
           ".WWWWWW.......",
           ".MMDMMM.......",
           ".MMDMMM.......",
           ".DDDDDD...W...",
           ".MDMMDM...WW..",
           ".MDMMDM.WWWWW.",
           ".DDDDDD.WWWWW.",
           ".MMDMMM...WW..",
           ".MMDMMM...W...",
           ".DDDDDD.......",
           ".MDMMDM.......",
           ".MDMMDM.......",
           ".LLLLLL......."])


@glyph("earth.boulder_throw")
def _(g):
    # a boulder hurled through the air
    g.disc(9.5, 5.5, 3.6, "M")
    g._each(lambda x, y: (x - 9.5) ** 2 + (y - 5.5) ** 2 <= 3.6 ** 2 and (x - 9.5) + (y - 5.5) > 1.6, "L")
    g.art(["WW", "W."], 7, 3)
    g.line([(1, 3.5), (4.5, 3.5)], 1.0, "W")
    g.line([(0, 6.5), (4.5, 6.5)], 1.0, "W")
    g.line([(1.5, 9.5), (5, 9.5)], 1.0, "W")
    g.rect(0, 13, 13, 13, "D")


@glyph("earth.rising_pillar")
def _(g):
    # a pillar shooting up and a bridge of stone
    g.art(["...W..........",
           "..WWW.........",
           ".WWWWW........",
           "..............",
           ".MMMMMMMMMMMM.",
           ".MMMMMLLLLLLL.",
           ".MMMMLDDDDDDD.",
           ".DDDDD........",
           ".MMMML........",
           ".MMMML........",
           ".DDDDD........",
           ".MMMML........",
           ".MMMML........",
           ".DDDDD........"])


@glyph("earth.stone_armor")
def _(g):
    # a breastplate of rock
    g.art(["..............",
           ".LMMM....MMML.",
           ".LMWMM..MMMML.",
           ".LMWMMMMMMMML.",
           ".LMWMMMDMMMML.",
           "..LWMMMDMMML..",
           "...WMMMDMML...",
           "...MDDDDDDM...",
           "...WMMMDMML...",
           "...WMMMDMML...",
           "...MDDDDDDM...",
           "...WMMMDMML...",
           "...LLLLLLLL...",
           ".............."])


@glyph("earth.stone_fists")
def _(g):
    # a fist of stone punching
    g.art(["..............",
           "..............",
           "....MMMMMM....",
           "...MWWWWWWM...",
           "LLLMDDDDDD..W.",
           "LLLMMMMMMMM...",
           "LLLMDDDDDD..WW",
           "LLLWWWWWMMM...",
           "LLLWWWWWDD..W.",
           "...MMMMMMMM...",
           "....MMMMMM....",
           "..............",
           "..............",
           ".............."])


@glyph("earth.dust_veil")
def _(g):
    # a dust cloud nobody can see through
    g.disc(3.5, 9, 3.3, "M")
    g.disc(7, 6.5, 4.4, "M")
    g.disc(10.5, 9, 3.3, "M")
    g.rect(1, 9, 12, 12, "M")
    g.rect(1, 11, 12, 12, "L")
    eye = Grid()
    eye.art(["....VVVVVV....",
             "..VVVVKKVVVV..",
             "..VVVVKKVVVV..",
             "....VVVVVV...."], 0, 5)
    g.over(eye)
    slash = Grid()
    slash.line([(2.5, 11.5), (11.5, 2.5)], 1.5, "R")
    g.over(slash)


@glyph("earth.sky_crash")
def _(g):
    # a huge boulder falling from the sky onto the ground
    g.disc(7, 7.3, 4.4, "M")
    g._each(lambda x, y: (x - 7) ** 2 + (y - 7.3) ** 2 <= 4.4 ** 2 and (x - 7) + (y - 7.3) > 2.2, "L")
    g.art(["WW", "W."], 4, 4)
    g.rect(3, 0, 3, 2, "W")
    g.rect(7, 0, 7, 1, "W")
    g.rect(11, 0, 11, 2, "W")
    g.rect(0, 12, 13, 13, "D")
    g.art(["L............L", "LL..........LL"], 0, 9)


@glyph("earth.earth_wave")
def _(g):
    # the bender riding a rolling wave of earth
    g.figure(4, 0)
    g.art(["WWW...........",
           "..............",
           ".WWW.........."], 0, 2)
    g.art([".....MMMMMW...",
           "....MMMMMMMW..",
           "...LMMDMMMMMW.",
           "..LLMMMDMMMMM.",
           ".LLDLMMMDMMML.",
           "LLDLLLMMMDMLL.",
           "DDDDDDDDDDDDDD"], 0, 6)


# ------------------------------------------------------------------------------------------------ avatar

@glyph("avatar.avatar_state")
def _(g):
    # eyes blazing with light, the four elements around
    g.art(["aa....LL....ww",
           "aa.L..LL..L.ww",
           "....L....L....",
           ".....SSSS.....",
           "....SSSSSS....",
           "...SSSSSSSS...",
           "LLLVVVSSVVVLLL",
           "...SSSSSSSS...",
           "....SSSSSS....",
           ".....SSSS.....",
           "...SSSSSSSS...",
           "..SSSSSSSSSS..",
           "ff.SSSSSSSS.ee",
           "ff.SSSSSSSS.ee"])


def group_of(ability_id: str) -> str:
    return ability_id.split(".", 1)[0]


def generate(tex: Path, register: Callable[[Path, str, str], None]) -> list[str]:
    done = []
    for ability_id, draw in GLYPHS.items():
        group, name = ability_id.split(".", 1)
        path = tex / f"gui/sprites/ability/{group}/{name}.png"
        save(icon(group, draw), path)
        register(path, "Ability symbols", f"16x16 symbol of {ability_id} (hotbar, skill tree, info panel, toast)")
        done.append(ability_id)
        if group == "water" and name in MOON_VARIANTS:
            mpath = tex / f"gui/sprites/ability/{group}/{name}_moon.png"
            save(icon("water_moon", draw), mpath)
            register(mpath, "Ability symbols", f"16x16 dark blue full-moon symbol of {ability_id}")
    return done


# water abilities with a full-moon version: their symbol turns dark blue while it is active
MOON_VARIANTS = {"water_spout", "tide_shield", "water_whip", "deep_freeze", "crashing_wave", "icefall", "frost_barrage"}


def small_symbol(img32: Image.Image) -> Image.Image:
    """16x16 version of a 32x32 element symbol (for skill tree nodes and the HUD badge)."""
    small = img32.resize((16, 16), Image.Resampling.BOX)
    px = small.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a < 128:
                px[x, y] = (0, 0, 0, 0)
            else:
                f = 255.0 / a
                px[x, y] = (min(255, int(r * f)), min(255, int(g * f)), min(255, int(b * f)), 255)
    return small
