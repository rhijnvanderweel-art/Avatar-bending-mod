"""The Avatar statues of the air temple's sanctuary and Kyoshi Island, as carved stone Minecraft box models
(decision 115).

Each statue is built from boxes on the texel grid (16 texels per block) by statue_kit.py: real geometry for the
silhouette (sleeves, hair tails, staffs, fans, headdresses, beards, armour plates), carved detail painted into an
opaque pixel-art stone texture (faces, robe folds, hair strands, ornaments, the stone's grain). Four statues per
element, each section in its own stone, plus Kyoshi again for Kyoshi Island. The real Avatars follow their known
looks; the others are original designs. All shapes and patterns are original.

For each statue this writes models/mesh/statue_<id>.abm (at 1/4 scale: the renderer scales by 4; origin at the
centre of the feet, facing +z, a 0.5-block plinth from y = -0.5 to 0), textures/entity/statue/<id>.png, and for the
air statues and Roku a glow mask <id>_glow.png (additive, black where nothing glows: the air statues' eyes, Roku's
forehead gem). Also tools/blender/statues/index.json, tools/blender/blend/statues.blend and the preview sheets
tools/blender/previews/statues_<section>.jpg and statues_special.jpg.

Run: python tools/blender/build_statues.py [ids...]  (with ids: only those statues, previews in statues_test.jpg)
"""
from __future__ import annotations

import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
import build_props as bp  # noqa: E402
import statue_kit as K  # noqa: E402
from statue_kit import VOID, ellipsoid, limb, plate_x, plate_z, rounded, solid, taper  # noqa: E402

import bpy  # noqa: E402
import numpy as np  # noqa: E402

TEX = abx.ASSETS / "textures/entity/statue"
MESH = abx.ASSETS / "models/mesh"
EXPORT_SCALE = 0.25
INDEX = Path(__file__).resolve().parent / "statues/index.json"
VERTEX_BUDGET = 6000
EYE_GLOW = (0.80, 0.90, 1.0)   # white with a little blue
GEM_GLOW = (1.0, 0.24, 0.12)
TAU = 2 * math.pi

# ---------------------------------------------------------------------------------------------------------------------
# Faces. Templates for a head front, rows from the top of the head. 22 x 22: brows on row 8, eyes on rows 9-11 (in
# sockets a texel deep), the nose (a box a texel proud) on rows 12-14, the mouth on rows 17-18, the narrower jaw from
# row 16 down. Column 0 is the statue's right (the viewer's left), where the light comes from. Tokens: see
# statue_kit.FACE_TOKENS, plus k/K (Kyoshi's paint) and L (closed eyes that glow).

FACES = {
    "youth": [
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "....,===,....,===,....",
        "...-####-....-####-...",
        "...=whpw,....,whpw=...",
        "...,wopw-....-wopw,...",
        "....,--,..',..,--,....",
        "..........+-..........",
        ".........,'=,.........",
        "..........,,..........",
        "......................",
        ".......-......-.......",
        "........-====-........",
        ".........''''.........",
        "..........,,..........",
        "......................",
    ],
    "woman": [
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "....-==-......-==-....",
        "...-###=,....,=###-...",
        "...lwhpw,....,whpwl...",
        "....wopw-....-wopw....",
        ".....,,...',...,,.....",
        "..........'-..........",
        ".........,+=,.........",
        "..........,,..........",
        "......................",
        "........,-==-,........",
        ".........'++'.........",
        "..........,,..........",
        "......................",
        "......................",
    ],
    "gentle": [
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "....,--,......,--,....",
        "...,-##=,....,=##-,...",
        "....whpw,....,whpw....",
        "....,--,......,--,....",
        "..........',..........",
        "..........+-..........",
        ".........,+=,.........",
        "..........,,..........",
        "......................",
        "........,....,........",
        ".........-==-.........",
        "..........''..........",
        "......................",
        "......................",
    ],
    "fierce": [
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "...-=,..........,=-...",
        ".....-==-....-==-.....",
        "....-###,....,###-....",
        "....whpw-....-whpw....",
        ".....,--......--,.....",
        "..........',..........",
        "..........+-..........",
        ".........,+=,.........",
        "..........,,..........",
        "......................",
        "........,-==-,........",
        ".........'++'.........",
        "......................",
        "..........,,..........",
        "......................",
    ],
    "man": [
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "...,-==-,....,-==-,...",
        "...-====-....-====-...",
        "....-##=,....,=##-....",
        "....whpw,....,whpw....",
        ".....,--......--,.....",
        "..........',..........",
        "..........+-..........",
        ".........,+=-.........",
        ".........-==-.........",
        "......................",
        "........-====-........",
        ".........''''.........",
        "......................",
        "........,,,,,,........",
        "......................",
    ],
    "elder": [
        "......................",
        "......................",
        "......................",
        "......................",
        ".....,----,,----,.....",
        "......................",
        "......,--------,......",
        "..,-===-,....,-===-,..",
        "..-=====-....-=====-..",
        "...,-##=,....,=##-,...",
        "..,-whpw,....,whpw-,..",
        "...,,--,......,--,,...",
        "..........',..........",
        "..........+-..........",
        ".......,.,+=,.,.......",
        "......,..-==-..,......",
        ".......,......,.......",
        "........-====-........",
        "......................",
        "......................",
        "......................",
        "......................",
    ],
    "calm": [
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "....-==-......-==-....",
        "......................",
        "...,LLLL,....,LLLL,...",
        "....,--,......,--,....",
        "..........',..........",
        "..........+-..........",
        ".........,+=,.........",
        "..........,,..........",
        "......................",
        ".........-==-.........",
        ".........,'',.........",
        "......................",
        "......................",
        "......................",
    ],
    "kyoshi": [
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "....-==-......-==-....",
        ".kkk..............kkk.",
        "..kkkkk........kkkkk..",
        "...k###=,....,=###k...",
        "...lwhpw,....,whpwl...",
        "....wopw-....-wopw....",
        ".....,,...',...,,.....",
        "..........'-..........",
        ".........,+=,.........",
        "..........,,..........",
        "......................",
        "........KkKKkK........",
        ".........kkkk.........",
        "......................",
        "......................",
        "......................",
    ],
    # the big Kyoshi of Kyoshi Island: a 28 x 28 head
    "kyoshi28": [
        "............................",
        "............................",
        "............................",
        "............................",
        "............................",
        "............................",
        "............................",
        "............................",
        ".....-===-........-===-.....",
        ".kkk....................kkk.",
        "..kkkkkk............kkkkkk..",
        "...kk####=,......,=####kk...",
        "....lwwhpw,......,whpwwl....",
        ".....wwopw-......-wopww.....",
        "......,---,......,---,......",
        ".............',.............",
        ".............+,.............",
        ".............+-.............",
        "............,+=,............",
        ".............,,.............",
        "............................",
        "..........,KkKKkK,..........",
        "...........,kkkk,...........",
        "............,,,,............",
        "............................",
        "............................",
        "............................",
        "............................",
    ],
}
for _name, _rows in FACES.items():
    _n = len(_rows)
    assert all(len(r) == _n for r in _rows), _name
FACE_EXTRA = {"k": (-1.7, 0.0, 0.35), "K": (-2.5, 0.0, 0.35), "L": (-2.6, 1.0)}

# Where the carved features sit on a head of each size (rows from the top, columns from the statue's right).
HEAD_LAYOUT = {
    22: dict(jh=6, sock_rows=(9, 12), sock_cols=((3, 9), (13, 19)), nose_rows=(12, 15), nose_cols=(10, 12), ear_rows=(8, 14)),
    28: dict(jh=8, sock_rows=(11, 14), sock_cols=((4, 11), (17, 24)), nose_rows=(15, 19), nose_cols=(13, 15), ear_rows=(10, 18)),
}

FLAME = [  # a carved flame, 9 wide
    "....#....",
    "....##...",
    "...###...",
    "..####.#.",
    "..#####..",
    ".######..",
    ".#######.",
    "#########",
    "#########",
    ".#######.",
    "..#####..",
]


def mask(rows) -> np.ndarray:
    return np.array([[ch == "#" for ch in r] for r in rows])


# ---------------------------------------------------------------------------------------------------------------------
# Painters for the kinds of part this file adds.

def k_head(F: K.Face) -> None:
    """A head: skin, with its face template on the front faces."""
    t = F.tag
    F.tone += t.get("tone", K.SKIN)
    F.smooth += 0.7
    if F.d == "+z" and t.get("face"):
        K.apply_template(F, FACES[t["face"]], t["anchor"], t.get("glow_rgb", EYE_GLOW), FACE_EXTRA)
    if not t.get("glow_eyes"):
        F.glow[:] = 0


def k_swirl(F: K.Face) -> None:
    """Carved swirling air or water: grooves winding round the centre of the part, polished."""
    t = F.tag
    F.tone += t.get("tone", 6.4)
    F.smooth += 0.6
    c = (np.array(F.part.lo) + np.array(F.part.hi)) / 2
    d = F.Q - c
    ang = np.arctan2(d[..., 2], d[..., 0])
    groove = np.sin(2 * ang + d[..., 1] * t.get("twist", 0.75))
    F.incise(np.abs(groove) < 0.3, 0.8, 1.3)
    F.tone[groove > 0.6] += 0.5


def k_cloud(F: K.Face) -> None:
    """A carved cloud: wavy grooves like wind lines, curling at the ends."""
    F.tone += F.tag.get("tone", 6.3)
    F.smooth += 0.4
    if F.tag.get("curl") == F.d:
        # a curling scroll on the puff's face, round the middle of the puff
        c = (np.array(F.part.lo) + np.array(F.part.hi)) / 2
        du = F.u - (c[2] if F.side else c[0])
        dv = F.y - c[1]
        r = np.hypot(du, dv)
        turn = (r / 2.6 - np.arctan2(dv, du) / TAU) % 1.0
        rmax = min(F.part.hi[1] - F.part.lo[1], (F.part.hi[2] - F.part.lo[2]) if F.side else (F.part.hi[0] - F.part.lo[0])) / 2 - 1.5
        F.incise((turn < 0.3) & (r < rmax) & (r > 0.8), 0.9, 1.3)
        F.tone[(turn > 0.45) & (turn < 0.75) & (r < rmax)] += 0.5
        return
    wave = np.sin(F.y * 0.55 + 2.2 * np.sin(F.u * 0.16 + F.y * 0.05))
    F.incise(np.abs(wave) < 0.16, 0.8, 1.1)
    F.tone[wave > 0.55] += 0.5


def k_fan(F: K.Face) -> None:
    """An open war fan: ribs radiating from its pivot, a raised border with a row of studs, a wave band between."""
    t = F.tag
    F.tone += t.get("tone", 5.6)
    F.smooth += 0.3
    px, py = t["pivot"]
    dx, dy = F.x - px, F.y - py
    r = np.hypot(dx, dy)
    a = np.degrees(np.arctan2(dy, dx))
    if F.d in ("+z", "-z"):
        rib = np.abs(((a + 180) % t.get("rib", 13.0)) - t.get("rib", 13.0) / 2) > t.get("rib", 13.0) / 2 - 1.2 * 57.3 / np.maximum(r, 1)
        F.incise(rib & (r < t["r"] - 3), 0.6, 0.8)
        border = r > t["r"] - 3.5
        F.raise_(border, 0.8, 0.6)
        stud = border & (np.abs(((a + 180) % 9.0) - 4.5) < 0.6 * 57.3 / np.maximum(r, 1)) & (np.abs(r - (t["r"] - 1.8)) < 0.8)
        F.tone[stud] += 1.2
        band = (r > t["r"] * 0.55) & (r < t["r"] * 0.55 + 3)
        F.incise(band & (np.abs(np.sin(a * 0.35) * 1.2 + (r - t["r"] * 0.55 - 1.5)) < 0.5), 0.6, 1.0)
        F.tone[r < 3.5] += 1.0


def k_flame(F: K.Face) -> None:
    """A carved flame: tongues of grooves rising, polished."""
    F.tone += F.tag.get("tone", 6.0)
    F.smooth += 0.6
    lick = np.sin(F.u * 1.1 + np.sin(F.y * 0.3) * 1.5)
    F.incise(lick > 0.75, 0.7, 1.0)


def k_rock(F: K.Face) -> None:
    """Rough quarried rock: facets of different tone, cracks between them."""
    F.tone += F.tag.get("tone", 4.2)
    e = bp.voronoi_edge(F.Q * 0.13, 5)
    F.incise(e < 0.06, 0.9, 1.3)
    cell = np.floor(F.Q * 0.13 + 0.5)
    F.tone += (K.hash3(cell, 4) - 0.5) * 1.4


def k_paper(F: K.Face) -> None:
    """A scroll: smooth, with columns of carved glyph marks (original, not a script)."""
    F.tone += F.tag.get("tone", 6.6)
    F.smooth += 1.0
    if F.d in ("+z", "-z"):
        col = np.floor(F.x).astype(int)
        row = np.floor(F.y).astype(int)
        r = K.hash3(np.stack([col // 3, row // 2, col * 0], -1), 9)
        mark = (col % 3 != 2) & (row % 2 == 0) & (r < 0.6) & (F.y > F.part.lo[1] + 2) & (F.y < F.part.hi[1] - 2)
        F.incise(mark, 0.5, 2.0)


def k_straw(F: K.Face) -> None:
    """A woven straw hat: rings on the sides, rays on the top."""
    F.tone += F.tag.get("tone", 5.6)
    if F.d == "+y":
        a = np.arctan2(F.z, F.x)
        F.incise(np.abs(np.sin(a * 18)) < 0.2, 0.5, 0.7)
    else:
        F.incise(np.floor(F.y) % 2 == 0, 0.4, 0.6)


def k_braid(F: K.Face) -> None:
    """A plait: chevrons down its length."""
    F.tone += F.tag.get("tone", K.HAIR)
    c = (F.part.lo[0] + F.part.hi[0]) / 2 if not F.side else (F.part.lo[2] + F.part.hi[2]) / 2
    v = (F.y + np.abs(F.u - c) * 1.2) % 4
    F.incise(v < 1, 0.8, 1.0)
    F.tone[v > 2.5] += 0.6


def k_plinth(F: K.Face) -> None:
    """The plinth: a cap with a border line round its top, a band carved with the element's pattern, a base."""
    t = F.tag
    F.tone += K.PLINTH
    role = t["role"]
    if role == "cap" and F.d == "+y":
        hw, hd = t["hw"], t["hd"]
        ring = ((np.abs(np.abs(F.x) - (hw - 2.5)) < 0.5) & (np.abs(F.z) < hd - 2)) | \
               ((np.abs(np.abs(F.z) - (hd - 2.5)) < 0.5) & (np.abs(F.x) < hw - 2))
        F.incise(ring, 0.7, 0.8)
        F.tone += 0.4
    elif role == "band" and not F.top:
        tile = PLINTH_TILES[t["element"]]
        period = len(tile[0])
        u = np.floor(F.u).astype(int)
        if F.d in ("-z", "+x"):
            u = -u
        r = np.clip(-3 - np.floor(F.y).astype(int), 0, 3)
        cut = np.zeros(F.x.shape, dtype=bool)
        for k in range(4):
            line = np.array([ch == "#" for ch in tile[k]])
            cut |= (r == k) & line[u % period]
        F.incise(cut, 1.0, 1.2)
    elif role == "base" and not F.top:
        F.tone -= 0.4


PLINTH_TILES = {
    "air": ["..###.....", ".#...#....", ".#.#.#####", "..##......"],
    "water": ["...##.....", "..#..#....", ".#..#.#...", "#...##.###"],
    "fire": ["#.......#.", "##..#..##.", ".####.###.", "##########"],
    "earth": ["#######.", "#.....#.", "#.###.#.", "#.#...##"],
}

PAINTERS = {"head": k_head, "swirl": k_swirl, "cloud": k_cloud, "fan": k_fan, "flame": k_flame, "rock": k_rock,
            "paper": k_paper, "straw": k_straw, "braid": k_braid, "plinth": k_plinth}


def plinth(s: K.Statue, element: str, hw: int = 36, hd: int = 36) -> None:
    tag = dict(kind="plinth", element=element, hw=hw, hd=hd)
    s.box((-hw, -8, -hd), (hw, -6, hd), tag, role="base")
    s.box((-hw + 1, -6, -hd + 1), (hw - 1, -2, hd - 1), tag, role="band")
    s.box((-hw, -2, -hd), (hw, 0, hd), tag, role="cap")


# ---------------------------------------------------------------------------------------------------------------------
# Painting effects (a part's tag "fx": functions of the Face).

def fx_arrow_head(F: K.Face) -> None:
    """Aang's arrow on a head: a band over the crown from the nape, its point on the forehead."""
    cx = F.tag["cx"]
    band = np.abs(F.x - cx) < 2.0
    if F.d in ("+y", "-z"):
        sel = band
    elif F.d == "+z":
        row = F.tag["anchor"][1] - 1 - F.cell[..., 1]
        sel = band & (row < 3)
        for r, hw in {3: 4.0, 4: 3.0, 5: 2.0, 6: 1.0}.items():
            sel |= (row == r) & (np.abs(F.x - cx) < hw)
    else:
        return
    F.tone[sel] -= 1.5
    F.h[sel] -= 0.6
    F.smooth[sel] += 0.5


def fx_arrow_line(faces, ucen, vtop, vtip, along_y=True, width=2.0):
    """An arrow band on the given faces: centred on u = {ucen}, from {vtop} to its point at {vtip} (along y, or along
    z when not {along_y}; on top faces u is x)."""
    def fx(F: K.Face) -> None:
        if F.d not in faces:
            return
        u = F.x if (F.top or not F.side) else F.z
        if not F.top and not F.side and not along_y:
            u = F.x
        v = F.y if along_y else F.z
        dirn = 1 if vtop > vtip else -1
        along = (vtop - v) * dirn
        length = abs(vtop - vtip)
        half = np.where(along < length - 4, width, np.clip((length - along) / 2.0, 0, width + 1))
        sel = (np.abs(u - ucen) < half) & (along >= 0) & (along <= length)
        F.tone[sel] -= 1.5
        F.h[sel] -= 0.6
        F.smooth[sel] += 0.5
    return fx


def fx_lines(faces, axis: str, positions, lo=-999, hi=999, depth=0.8, dark=1.0, other=None):
    """Incised lines on the given faces, across {axis} ('x', 'y' or 'z') at {positions}, limited to lo..hi along
    {other} (default: y, or the face's horizontal axis for lines across y)."""
    def fx(F: K.Face) -> None:
        if F.d not in faces:
            return
        c = {"x": F.x, "y": F.y, "z": F.z}[axis]
        o = (F.y if axis != "y" else F.u) if other is None else {"x": F.x, "y": F.y, "z": F.z}[other]
        sel = np.zeros(F.x.shape, dtype=bool)
        for p in positions:
            sel |= np.abs(c - p) < 0.5
        F.incise(sel & (o >= lo) & (o < hi), depth, dark)
    return fx


def fx_trim(faces, y0, y1, pattern="key"):
    """A carved trim band between y0 and y1 on the given faces: a meander key, dots or a wave."""
    def fx(F: K.Face) -> None:
        if F.d not in faces:
            return
        band = (F.y >= y0) & (F.y < y1)
        F.raise_(band, 0.6, 0.3)
        u = np.floor(F.u).astype(int)
        r = np.floor(y1 - 1 - F.y).astype(int)
        hgt = y1 - y0
        if pattern == "dots":
            cut = ((u % 4) == 1) & (r == hgt // 2)
        elif pattern == "wave":
            cut = r == np.round((hgt - 1) / 2 + (hgt - 1) / 2 * np.sin(u * TAU / 8)).astype(int)
        else:
            k = u % 6
            cut = ((r == 0) & (k < 5)) | ((r == hgt - 1) & (k > 0)) | ((k == 0) & (r > 0)) | ((k == 4) & (r < hgt - 1) & (r > 0))
        F.incise(band & cut, 0.6, 1.0)
        F.tone[band & ((r == 0) | (r == hgt - 1))] += 0.2
    return fx


def fx_vdots(x, y0, y1, spacing=5, faces=("+z",)):
    """A column of raised dots (toggles, buttons) at x from y0 to y1."""
    def fx(F: K.Face) -> None:
        if F.d not in faces:
            return
        sel = (np.abs(F.x - x) < 1.0) & (F.y >= y0) & (F.y < y1) & ((np.floor(F.y) - y0) % spacing < 2)
        F.raise_(sel, 1.0, 1.0)
    return fx


def fx_muscles(F: K.Face) -> None:
    """A bare chest: the line between the pectorals, their lower edges, the stomach's rows."""
    if F.d != "+z":
        return
    t = F.tag
    cx, ytop = t["chest"]
    dx = F.x - cx
    dy = ytop - F.y
    centre = (np.abs(dx) < 0.6) & (dy > 2) & (dy < 34)
    pec = (np.abs(dy - (11 + np.abs(dx) * 0.25)) < 0.6) & (np.abs(dx) > 1) & (np.abs(dx) < 11)
    abs_ = ((np.abs(dy - 18) < 0.5) | (np.abs(dy - 24) < 0.5) | (np.abs(dy - 30) < 0.5)) & (np.abs(dx) < 5) & (np.abs(dx) > 0.8)
    F.incise(centre | pec | abs_, 0.8, 1.0)
    F.tone[(dy > 3) & (dy < 10) & (np.abs(dx) > 2) & (np.abs(dx) < 9)] += 0.5


def fx_emblem(rows, x0, ytop, faces=("+z",), light=0.9, depth=0.9):
    """A small raised pixel emblem ('#') with incised outline ('o') on the given faces."""
    m = np.array([[ch for ch in r] for r in rows])

    def fx(F: K.Face) -> None:
        if F.d not in faces:
            return
        c = np.floor(F.x).astype(int) - x0
        r = ytop - 1 - np.floor(F.y).astype(int)
        inside = (c >= 0) & (c < m.shape[1]) & (r >= 0) & (r < m.shape[0])
        cc, rr = np.clip(c, 0, m.shape[1] - 1), np.clip(r, 0, m.shape[0] - 1)
        ch = np.where(inside, m[rr, cc], ".")
        F.raise_(ch == "#", depth, light)
        F.incise(ch == "o", depth, 1.1)
    return fx


# ---------------------------------------------------------------------------------------------------------------------
# Tags.

def cloth(tone, **kw):
    return dict(kind="cloth", tone=tone, **kw)


SKIN = dict(kind="skin", tone=7.0)
FUR = dict(kind="fur", tone=6.4)
METAL = dict(kind="metal", tone=5.6)
GOLD = dict(kind="metal", tone=6.4)
WOOD = dict(kind="wood", tone=4.3)


# ---------------------------------------------------------------------------------------------------------------------
# Body parts.

class Head:
    """A head (22 or 28 texels): a cranium with its back and top edges rounded off, a narrower jaw, eye sockets a texel
    deep, a nose a texel proud, ears. {zf} is the plane of the face; hair styles build on the anchors."""

    def __init__(self, s: K.Statue, cx: int, y0: int, zf: int, face: str, glow: bool = False, jaw: int = 2,
                 ears: bool = True, fx=(), tone=None, size: int = 22):
        self.s = s
        L = HEAD_LAYOUT[size]
        w = h = size
        d = size - 2
        self.cx, self.y0, self.zf = cx, y0, zf
        self.x0, self.x1 = cx - w // 2, cx - w // 2 + w
        self.y1 = y0 + h
        self.zb = zf - d
        self.size = size
        tag = dict(kind="head", face=face, anchor=(self.x0, self.y1), glow_eyes=glow, fx=tuple(fx), cx=cx)
        if tone is not None:
            tag["tone"] = tone
        self.tag = tag
        x0, x1, y1, zb = self.x0, self.x1, self.y1, self.zb
        jh = L["jh"]
        s.box((x0, y0 + jh, zb + 2), (x1, y1 - 2, zf - 1), tag)
        s.box((x0 + 1, y0 + jh, zf - 1), (x1 - 1, y1 - 2, zf), tag)
        s.box((x0 + 1, y0 + jh, zb + 1), (x1 - 1, y1 - 2, zb + 2), tag)
        s.box((x0 + 3, y0 + jh, zb), (x1 - 3, y1 - 2, zb + 1), tag)
        s.box((x0 + 1, y1 - 2, zb + 1), (x1 - 1, y1 - 1, zf), tag)
        s.box((x0 + 3, y1 - 1, zb + 3), (x1 - 3, y1, zf - 1), tag)
        s.box((x0 + jaw, y0, zb + 5), (x1 - jaw, y0 + jh, zf), tag)
        s.box((x0 + jaw + 2, y0 - 1, zf - 9), (x1 - jaw - 2, y0, zf - 1), tag)
        r0, r1 = L["sock_rows"]
        for c0, c1 in L["sock_cols"]:
            s.box((x0 + c0, y1 - r1, zf - 1), (x0 + c1, y1 - r0, zf), VOID)
        n0, n1 = L["nose_rows"]
        s.box((x0 + L["nose_cols"][0], y1 - n1, zf), (x0 + L["nose_cols"][1], y1 - n0, zf + 1), tag)
        if ears:
            e0, e1 = L["ear_rows"]
            ear = dict(SKIN, tone=tag.get("tone", SKIN["tone"]) - 0.4)
            s.box((x0 - 1, y1 - e1, zb + 8), (x0, y1 - e0, zb + 12), ear)
            s.box((x1, y1 - e1, zb + 8), (x1 + 1, y1 - e0, zb + 12), ear)

    def row_y(self, row: int) -> int:
        """The y of a template row."""
        return self.y1 - 1 - row

    def neck(self, tag=None, depth=5) -> None:
        k = self.size // 22
        self.s.box((self.cx - 5 * k, self.y0 - depth, self.zb + 6), (self.cx + 5 * k, self.y0 + 2, self.zf - 6), tag or SKIN)


def hair_shell(s: K.Statue, H: Head, tag, rows: int = 5, side_to: int = 13, back_to: int = 17, top: int = 2,
               fringe: int = 1) -> None:
    """Hair over a head, a texel out: over the top and the forehead's first {rows} rows (standing {fringe} proud),
    down the sides to {side_to} rows and the back to {back_to} rows."""
    x0, x1, y1, zb, zf = H.x0, H.x1, H.y1, H.zb, H.zf
    s.box((x0 - 1, y1 - rows, zb - 1), (x1 + 1, y1, zf + fringe), tag)
    s.box((x0, y1, zb), (x1, y1 + top - 1, zf + fringe), tag)
    s.box((x0 + 2, y1 + top - 1, zb + 2), (x1 - 2, y1 + top, zf - 2), tag)
    s.box((x0 - 1, y1 - side_to, zb), (x0, y1 - rows, zf - 6), tag)
    s.box((x1, y1 - side_to, zb), (x1 + 1, y1 - rows, zf - 6), tag)
    s.box((x0, y1 - back_to, zb - 1), (x1, y1 - rows, zb), tag)


def parting(s: K.Statue, H: Head, rows: int, half: int = 2, fringe: int = 1) -> None:
    """Opens the fringe in the middle so the forehead shows (for an arrow)."""
    s.box((H.cx - half, H.y1 - rows, H.zf - 1), (H.cx + half, H.y1 - 1, H.zf + fringe), VOID)
    s.box((H.cx - half, H.y1 - rows, H.zf - 3), (H.cx + half, H.y1 - 1, H.zf), H.tag)


def beard(s: K.Statue, H: Head, tag, length: int, width: int = 9, point: bool = True) -> None:
    """A beard from the jaw down over the chest, tapering in steps to a point (or square)."""
    zf = H.zf
    y = H.y0 + 4
    w = width
    s.box((H.cx - w, H.y0 - 4, zf - 5), (H.cx + w, y, zf + 1), tag)
    y = H.y0 - 4
    steps = max(1, length // 6)
    for k in range(steps):
        w2 = max(1, round(width - (width - (1 if point else width - 2)) * (k + 1) / steps))
        s.box((H.cx - w2, y - 6, zf - 4), (H.cx + w2, y, zf), tag)
        y -= 6


def moustache(s: K.Statue, H: Head, tag, droop: int = 6, half: int = 6) -> None:
    yr = H.row_y(16)
    s.box((H.cx - half, yr, H.zf), (H.cx + half, yr + 2, H.zf + 1), tag)
    s.box((H.cx - half - 1, yr - droop, H.zf - 1), (H.cx - half + 1, yr + 1, H.zf + 1), tag)
    s.box((H.cx + half - 1, yr - droop, H.zf - 1), (H.cx + half + 1, yr + 1, H.zf + 1), tag)


def fist(s: K.Statue, lo, hi, tag, finger_face: str = "+z", along: str = "y") -> None:
    """A clenched hand: incised lines between the fingers on {finger_face}."""
    lo, hi = np.asarray(lo), np.asarray(hi)
    axis = {"x": 0, "y": 1, "z": 2}[along]
    cuts = [lo[axis] + (hi[axis] - lo[axis]) * k / 4 - 0.5 for k in range(1, 4)]
    s.box(lo, hi, dict(tag, fx=tuple(tag.get("fx", ())) + (fx_lines((finger_face,), along, cuts),)))


def open_hand(s: K.Statue, x0: int, y0: int, z0: int, tag, thumb: int = -1, palm_h: int = 7, depth: int = 4,
              fingers=(5, 7, 7, 6)) -> None:
    """A flat open hand facing +z, fingers up: a palm and four fingers of stepped heights, the thumb on the side
    {thumb} (-1: towards -x)."""
    w = 2 * len(fingers)
    s.box((x0, y0, z0), (x0 + w, y0 + palm_h, z0 + depth), tag)
    grooves = fx_lines(("+z", "-z"), "x", [x0 + 2 * k + 1.5 for k in range(len(fingers) - 1)], lo=y0 + palm_h - 2)
    for k, fh in enumerate(fingers):
        s.box((x0 + 2 * k, y0 + palm_h, z0), (x0 + 2 * k + 2, y0 + palm_h + fh, z0 + depth - 1),
              dict(tag, fx=tuple(tag.get("fx", ())) + (grooves,)))
    tx = x0 - 2 if thumb < 0 else x0 + w
    s.box((tx, y0 + 1, z0 + 1), (tx + 2, y0 + palm_h - 1, z0 + depth), tag)


def boot(s: K.Statue, x0: int, x1: int, tag, z0: int = -5, z1: int = 9, h: int = 8, toe: int = 2) -> None:
    s.box((x0, 0, z0), (x1, h, z1), tag)
    s.box((x0, 0, z1), (x1, 3, z1 + toe), tag)


def beads(s: K.Statue, pts, size: int, tag, z0: int, depth: int = 2) -> None:
    for x, y in pts:
        s.box((round(x - size / 2), round(y - size / 2), z0), (round(x - size / 2) + size, round(y - size / 2) + size, z0 + depth), tag)


def u_chain(x_half: float, y_top: float, y_bottom: float, n: int):
    """Points along a hanging loop from (-x_half, y_top) through (0, y_bottom) to (x_half, y_top)."""
    out = []
    for k in range(n):
        t = -1 + 2 * k / (n - 1)
        out.append((x_half * math.sin(t * math.pi / 2), y_bottom + (y_top - y_bottom) * (1 - math.cos(t * math.pi / 2))))
    return out


def fan_open(s: K.Statue, px: float, py: float, r: float, a0: float, a1: float, z0: int, z1: int, tag) -> None:
    """An open fan in the x-y plane (facing +z): the sector from angle a0 to a1 (degrees, 0 = +x, 90 = up) round
    the pivot (px, py), radius {r}."""
    def inside(x, y, z):
        dx, dy = x - px, y - py
        rr = np.hypot(dx, dy)
        a = np.degrees(np.arctan2(dy, dx)) % 360
        lo, hi = a0 % 360, a1 % 360
        ang = (a >= lo) & (a <= hi) if lo <= hi else (a >= lo) | (a <= hi)
        return (rr <= r) & (ang | (rr < 2.5))
    solid(s, (px - r - 1, py - r - 1, z0), (px + r + 1, py + r + 1, z1), inside, dict(tag, kind="fan", pivot=(px, py), r=r))


def closed_fan(s: K.Statue, lo, hi, tag) -> None:
    """A folded fan: a slat bundle with rib lines along it."""
    lo, hi = np.asarray(lo), np.asarray(hi)
    long_axis = int(np.argmax(hi - lo))
    other = [a for a in range(3) if a != long_axis][0]
    pos = [lo[other] + k + 0.5 for k in range(1, int(hi[other] - lo[other]), 1)]
    s.box(lo, hi, dict(tag, kind="metal", tone=tag.get("tone", 6.0),
                       fx=(fx_lines(("+z", "-z", "+x", "-x"), "xyz"[other], pos, depth=0.4, dark=0.6),)))


def flame_plate(s: K.Statue, x0: int, y0: int, z0: int, z1: int, tag, rows=FLAME) -> None:
    """A carved flame standing in the x-y plane, its bottom-left at (x0, y0)."""
    m = mask(rows)
    plate_z(s, (x0, y0), m, z0, z1, tag)


def flame_plate_x(s: K.Statue, z0: int, y0: int, x0: int, x1: int, tag, rows=FLAME) -> None:
    m = mask(rows)
    plate_x(s, (z0, y0), m, x0, x1, tag)


def pleats(s: K.Statue, xs, y0, y1, zb0, zb1, tag, w=3) -> None:
    """Folds standing a texel proud down the back of a cape (whose back face runs from z = zb0 at y0 to zb1 at y1)."""
    for x in xs:
        limb(s, (x, y0 + 2, zb0 - 0.5), (x, y1 - 2, zb1 - 0.5), (w, 2, 1), tag)


# ---------------------------------------------------------------------------------------------------------------------
# AIR (pale cream sandstone)

def aang() -> K.Statue:
    """Aang: bald with the arrow over his head and down his bare forearms to the backs of his hands, the closed glider
    staff upright in his right hand, a ball of swirling air over his left palm; a shirt with a sash, the mantle
    over his shoulders falling to a cape behind, loose trousers bloused over boots."""
    s = K.Statue("aang", "air")
    plinth(s, "air")
    shirt = cloth(5.6, sp=6.5, amp=0.8)
    mantle = cloth(4.2, sp=8, amp=1.3, ftop=88, fbot=18)
    pants = cloth(4.8, sp=5, amp=0.9)
    sash = cloth(3.8, sp=3.0, amp=0.5)
    leather = cloth(3.4, amp=0.25, sp=4)
    for sx in (-1, 1):
        x0, x1 = (2, 10) if sx > 0 else (-10, -2)
        boot(s, x0, x1, leather)
        s.box((x0 - 1, 8, -6), (x1 + 1, 11, 7), dict(mantle, amp=0.4, sp=3))
        s.box((x0 - 1, 11, -5), (x1 + 1, 18, 6), pants)
        s.box((x0, 18, -4), (x1, 32, 5), pants)
    taper(s, 28, 52, 16, 14, 9, 8, -9, -8, dict(shirt, ftop=52, fbot=28, hems=((28, 30),),
                                                 fx=(fx_lines(("+z",), "x", [-0.5], lo=28, hi=50),)), step=4)
    rounded(s, (-12, 50, -6), (12, 72, 7), 2, shirt)
    rounded(s, (-14, 70, -7), (14, 86, 8), 2, shirt)
    s.box((-13, 50, -7), (13, 57, 8), dict(sash, lines=(53,)))
    s.box((-3, 48, 8), (3, 57, 10), sash)
    s.box((-4, 34, 8), (-1, 48, 9), dict(sash, hems=((34, 36),)))
    s.box((1, 37, 8), (4, 48, 9), dict(sash, hems=((37, 39),)))
    s.box((-22, 81, -8), (22, 88, 8), dict(mantle, hems=((81, 83),)))
    limb(s, (-10, 84, 8.5), (-2, 66, 8.5), (5, 2, 1), mantle)
    limb(s, (10, 84, 8.5), (2, 66, 8.5), (5, 2, 1), mantle)
    taper(s, 18, 86, 18, 16, -7, -7, -11, -9, dict(mantle, hems=((18, 21),)), step=4)
    pleats(s, (-11, -3, 5, 13), 18, 86, -11, -9, mantle)
    rounded(s, (-8, 86, -6), (8, 91, 7), 2, dict(mantle, hems=((89, 91),)))
    h = Head(s, 0, 92, 11, "youth", glow=True, fx=(fx_arrow_head,))
    h.neck()
    # right arm: sleeve to the elbow, the bare forearm forward, the fist round the staff
    s.box((-22, 64, -5), (-13, 84, 5), shirt)
    s.box((-23, 60, -6), (-12, 66, 6), dict(shirt, hems=((60, 62),)))
    s.box((-21, 59, -2), (-14, 66, 12), dict(SKIN, fx=(fx_arrow_line(("+y",), -17.5, -2, 12, along_y=False),)))
    fist(s, (-23, 56, 11), (-12, 67, 19), SKIN, "+z", "y")
    s.box((-21, 0, 13), (-17, 122, 17), WOOD)
    s.box((-22, 0, 12), (-16, 4, 18), METAL)
    s.box((-22, 94, 12), (-16, 120, 18), cloth(5.0, sp=3, amp=0.6, lines=(100, 106, 112)))
    s.box((-22, 120, 12), (-16, 124, 18), METAL)
    s.box((-20, 124, 14), (-18, 127, 16), METAL)
    s.box((-22, 54, 12), (-16, 56, 18), METAL)
    # left arm: the bare forearm forward, the hand palm up under a ball of swirling air
    s.box((13, 64, -5), (22, 84, 5), shirt)
    s.box((12, 60, -6), (23, 66, 6), dict(shirt, hems=((60, 62),)))
    s.box((14, 62, -2), (21, 69, 13), dict(SKIN, fx=(fx_arrow_line(("+x",), 5.5, -2, 12, along_y=False),)))
    s.box((13, 61, 12), (22, 65, 21), dict(SKIN, fx=(fx_lines(("+y",), "x", [15.5, 17.5, 19.5], lo=16, hi=21, other="z"),
                                                     fx_arrow_line(("-y",), 17.5, 12, 18, along_y=False))))
    s.box((22, 62, 13), (24, 65, 18), SKIN)
    ellipsoid(s, (17.5, 71.5, 17.0), (6.5, 6.5, 6.5), dict(kind="swirl"), step=1)
    return s


def yangchen() -> K.Statue:
    """Yangchen: tall and serene, hands pressed together before her chest in wide hanging sleeves, a long mala of
    prayer beads, her long dark hair drawn back and down her back, the arrow on her brow; a floor-length robe
    with a crossed collar and a shawl falling behind to the ground."""
    s = K.Statue("yangchen", "air")
    plinth(s, "air")
    robe = cloth(5.6, sp=7, amp=1.2, ftop=58, fbot=0, hems=((0, 3),))
    shawl = cloth(4.2, sp=8, amp=1.3, ftop=88, fbot=4)
    sash = cloth(3.8, sp=3, amp=0.5)
    hair = dict(kind="hair", tone=3.2)
    s.sym((3, 0, 9), (9, 2, 15), cloth(3.6, amp=0.2))
    taper(s, 0, 58, 20, 13, 12, 8, -13, -8, dict(robe, fx=(fx_trim(("+z", "-z", "+x", "-x"), 4, 8, "wave"),)), step=4)
    rounded(s, (-12, 56, -7), (12, 72, 7), 2, robe)
    rounded(s, (-13, 70, -7), (13, 88, 8), 2, robe)
    s.box((-13, 56, -8), (13, 62, 9), dict(sash, lines=(59,)))
    limb(s, (8, 86, 8.5), (-5, 60, 8.5), (4, 2, 1), shawl)
    limb(s, (-8, 86, 8.5), (-1, 72, 8.5), (4, 2, 1), shawl)
    s.box((-21, 82, -8), (21, 89, 8), dict(shawl, hems=((82, 84),)))
    taper(s, 4, 86, 18, 15, -7, -7, -12, -9, dict(shawl, hems=((4, 7),)), step=4)
    pleats(s, (-12, -4, 4, 12), 4, 86, -12, -9, shawl)
    beads(s, u_chain(9.5, 87, 64, 11), 3, dict(kind="metal", tone=5.4), 9)
    beads(s, [(0, 61)], 4, dict(kind="metal", tone=5.8), 9)
    s.sym((13, 66, -5), (21, 86, 5), robe)
    for sx in (-1, 1):
        limb(s, (sx * 17, 61, 2), (sx * 8, 69, 10), (11, 15, 11), dict(robe, amp=0.8, sp=5, hems=((54, 56),)))
    s.box((-3, 70, 11), (3, 86, 16), dict(SKIN, fx=(fx_lines(("+z",), "x", [-0.5], lo=72),
                                                    fx_lines(("-x", "+x"), "z", [12.5, 14.5], lo=78))))
    h = Head(s, 0, 94, 11, "woman", glow=True, fx=(fx_arrow_head,))
    h.neck(depth=7)
    hair_shell(s, h, hair, rows=5, side_to=15, back_to=21, fringe=0)
    parting(s, h, 5, fringe=0)
    s.box((-6, 64, h.zb - 3), (6, h.y1 - 6, h.zb - 1), hair)
    s.box((-5, 58, h.zb - 3), (5, 64, h.zb - 1), hair)
    s.box((-7, 98, h.zb - 4), (7, 101, h.zb - 1), dict(kind="metal", tone=5.0))
    return s


def dawa() -> K.Statue:
    """Dawa: an old wandering monk, bald with the arrow, a long beard; one robe wrapped over his left shoulder, the
    right arm bare with its arrow, raised with the palm out in blessing; a ringed walking staff in his left hand;
    stepping forward in sandals."""
    s = K.Statue("dawa", "air")
    plinth(s, "air")
    robe = cloth(5.4, sp=7, amp=1.3, ftop=58, fbot=6, hems=((6, 9),))
    drape = cloth(4.0, sp=5, amp=0.9)
    whisker = dict(kind="hair", tone=6.6, strand=2.6)
    sandal = cloth(3.4, amp=0.2)
    s.box((3, 0, -2), (11, 3, 14), sandal)
    s.box((-11, 0, -9), (-3, 3, 6), sandal)
    s.box((4, 3, 2), (10, 7, 12), SKIN)
    s.box((-10, 3, -6), (-4, 7, 4), SKIN)
    taper(s, 6, 58, 17, 13, 11, 8, -11, -8, robe, step=4)
    rounded(s, (-13, 56, -7), (13, 86, 8), 2, robe)
    s.box((-13, 56, -8), (13, 61, 9), dict(drape, lines=(58,)))
    limb(s, (11, 88, 8.5), (-11, 58, 8.5), (7, 3, 1), drape)
    limb(s, (11, 88, -7.5), (-11, 58, -7.5), (7, 3, 1), drape)
    s.box((6, 85, -8), (22, 90, 9), dict(drape, hems=((85, 86),)))
    s.box((-13, 82, -6), (-8, 86, 6), SKIN)
    h = Head(s, 0, 92, 11, "elder", glow=True, fx=(fx_arrow_head,))
    h.neck()
    moustache(s, h, whisker, droop=5)
    beard(s, h, whisker, 24, width=8)
    # right arm bare: the upper arm down, the forearm up, the palm out at the shoulder
    arrow = fx_arrow_line(("-x",), 0.5, 84, 64)
    s.box((-22, 66, -4), (-13, 86, 5), dict(SKIN, fx=(arrow,)))
    limb(s, (-17.5, 66, 1), (-19, 88, 7), (7, 7, 7), dict(SKIN, fx=(fx_arrow_line(("-z",), -18, 70, 86),)))
    open_hand(s, -23, 88, 6, dict(SKIN, fx=(fx_arrow_line(("-z",), -19, 95, 90),)), thumb=1)
    # left arm in the robe: forearm forward, the fist round the staff
    s.box((13, 64, -5), (22, 86, 5), robe)
    s.box((14, 62, -2), (21, 69, 12), dict(robe, hems=((62, 63),)))
    fist(s, (13, 60, 11), (23, 71, 19), SKIN, "+z", "y")
    s.box((16, 0, 13), (20, 112, 17), dict(WOOD, tone=4.0))
    for y in (24, 47, 88):
        s.box((15, y, 12), (21, y + 3, 18), dict(WOOD, tone=3.6))
    ring = np.zeros((16, 16), dtype=bool)
    yy, xx = np.mgrid[0:16, 0:16]
    rr = np.hypot(xx - 7.5, yy - 7.5)
    ring[(rr < 8) & (rr > 5)] = True
    plate_z(s, (10, 111), ring, 14, 16, dict(METAL, tone=5.2))
    for x in (11, 22):
        s.box((x, 104, 13), (x + 3, 110, 17), dict(METAL, tone=5.0))
    return s


def lhamo() -> K.Statue:
    """Lhamo: seated cross-legged in meditation on a carved cloud, hands resting palm up on her knees, eyes closed;
    her hair in a high bun, the arrow on her brow, a shawl over her robe."""
    s = K.Statue("lhamo", "air")
    plinth(s, "air")
    cloud = dict(kind="cloud")
    # the cloud: rounded tiers narrowing to the seat, puffs round them carved with curling scrolls
    for (x0, y0, z0), (x1, y1, z1), r in (((-32, 0, -30), (32, 14, 30), 14), ((-28, 12, -25), (28, 26, 26), 12),
                                          ((-22, 24, -19), (22, 36, 21), 10), ((-24, 34, -14), (24, 44, 20), 8)):
        rounded(s, (x0, y0, z0), (x1, y1, z1), r, cloud, step=2)
    for lo, hi, face in (((-30, 6, 8), (-10, 22, 31), "+z"), ((10, 2, 6), (32, 18, 30), "+z"), ((-6, 18, 14), (16, 34, 28), "+z"),
                         ((-34, 16, -16), (-12, 32, 8), "-x"), ((14, 14, -22), (34, 30, 2), "+x"), ((-14, 4, -32), (10, 20, -14), "-z")):
        rounded(s, lo, hi, 7, dict(cloud, curl=face), step=2)
    robe = cloth(5.6, sp=6, amp=1.0)
    shawl = cloth(4.2, sp=7, amp=1.1)
    hair = dict(kind="hair", tone=3.2)
    rounded(s, (-20, 44, -8), (20, 53, 14), 5, dict(robe, amp=0.7))
    for sx in (-1, 1):
        ellipsoid(s, (sx * 17, 48.5, 7), (7, 4.5, 8), dict(robe, amp=0.5), step=1)
    limb(s, (-17, 49, 14.5), (13, 50, 14.5), (5, 6, 3), dict(robe, amp=0.5))
    s.box((9, 52, 6), (16, 56, 13), SKIN)
    s.box((-16, 52, 3), (-9, 55, 10), SKIN)
    rounded(s, (-12, 52, -7), (12, 70, 7), 2, robe)
    rounded(s, (-13, 68, -7), (13, 84, 8), 2, robe)
    s.box((-13, 52, -8), (13, 57, 9), dict(shawl, lines=(54,)))
    limb(s, (8, 82, 8.5), (-4, 58, 8.5), (4, 2, 1), shawl)
    limb(s, (-8, 82, 8.5), (-1, 70, 8.5), (4, 2, 1), shawl)
    s.box((-20, 78, -8), (20, 85, 8), dict(shawl, hems=((78, 80),)))
    taper(s, 46, 82, 17, 15, -7, -7, -11, -9, shawl, step=4)
    s.sym((12, 62, -5), (20, 82, 5), robe)
    s.sym((12, 56, -3), (20, 63, 13), dict(robe, hems=((56, 57),)))
    for sx in (-1, 1):
        x0 = 12 if sx > 0 else -21
        s.box((x0, 54, 12), (x0 + 9, 57, 21), dict(SKIN, fx=(fx_lines(("+y",), "x", [x0 + 2.5, x0 + 4.5, x0 + 6.5], lo=16, other="z"),)))
    h = Head(s, 0, 88, 11, "calm", glow=True, fx=(fx_arrow_head,))
    h.neck(depth=6)
    hair_shell(s, h, hair, rows=5, side_to=11, back_to=17)
    parting(s, h, 5)
    ellipsoid(s, (0, h.y1 + 6, -1), (6, 6, 6), hair)
    s.box((-6, h.y1 + 1, -7), (6, h.y1 + 3, 5), dict(METAL, tone=5.0))
    return s


# ---------------------------------------------------------------------------------------------------------------------
# WATER (blue-grey stone)

def korra() -> K.Statue:
    """Korra: a strong wide stance, the right fist punching forward, the left chambered at her hip; a parka with fur
    at the collar, cuffs and hem over trousers and fur-topped boots; her hair in a high ponytail with two wrapped
    side tails framing her face."""
    s = K.Statue("korra", "water")
    plinth(s, "water")
    skin = dict(SKIN, tone=6.8)
    parka = cloth(5.2, sp=6, amp=1.0)
    pants = cloth(4.0, sp=5, amp=0.8)
    hair = dict(kind="hair", tone=2.8)
    boots = cloth(3.2, amp=0.3)
    wrap = cloth(5.8, amp=0.2, lines=())
    for sx in (-1, 1):
        x0, x1 = (9, 18) if sx > 0 else (-18, -9)
        boot(s, x0, x1, boots, z0=-5, z1=8, h=12)
        s.box((x0 - 1, 11, -6), (x1 + 1, 16, 7), FUR)
        limb(s, (sx * 13, 18, 0), (sx * 8.5, 38, 0), (9, 4, 9), pants)
    taper(s, 34, 56, 18, 16, 10, 9, -10, -9, dict(parka, fx=(fx_lines(("+z",), "x", [-0.5], lo=34, hi=56),)), step=4)
    s.box((-19, 31, -11), (19, 36, 11), FUR)
    rounded(s, (-15, 54, -8), (15, 88, 9), 2, dict(parka, fx=(fx_vdots(0, 62, 84),)))
    s.box((-16, 54, -9), (16, 59, 10), cloth(3.6, amp=0.3, sp=3))
    s.box((-3, 53, 10), (3, 60, 11), METAL)
    rounded(s, (-12, 84, -10), (12, 92, 10), 3, FUR)
    # right arm punching forward
    s.box((-24, 75, -6), (-14, 87, 6), parka)
    s.box((-24, 76, -4), (-15, 85, 17), parka)
    s.box((-25, 75, 15), (-14, 86, 19), FUR)
    fist(s, (-23, 76, 19), (-16, 85, 27), skin, "+z", "x")
    # left fist chambered at the hip
    s.box((14, 75, -6), (24, 87, 5), parka)
    limb(s, (19, 78, -2), (19.5, 64, -7), (9, 9, 9), parka)
    s.box((15, 59, -11), (24, 68, 5), parka)
    s.box((14, 58, 4), (25, 69, 7), FUR)
    fist(s, (15, 59, 7), (24, 67, 14), skin, "+z", "x")
    h = Head(s, 0, 92, 11, "fierce", tone=6.8)
    h.neck()
    hair_shell(s, h, hair, rows=4, side_to=9, back_to=18)
    s.box((-3, h.y1 - 5, h.zb - 4), (3, h.y1 + 1, h.zb), wrap)
    limb(s, (0, h.y1 - 3, h.zb - 6), (0, 88, h.zb - 8), (6, 4, 4), hair)
    s.box((-2, 80, h.zb - 9), (2, 88, h.zb - 6), hair)
    for sx in (-1, 1):
        xa = h.x0 - 4 if sx < 0 else h.x1
        s.box((xa, 78, 5), (xa + 4, h.y1 - 4, 9), dict(kind="braid", tone=3.0))
        for y in (82, 90, 98):
            s.box((xa - 1, y, 4), (xa + 5, y + 3, 10), wrap)
    return s


def kuruk() -> K.Statue:
    """Kuruk: a big, broad man, his right hand on his hip with the elbow out, a bone-bladed spear upright in his left;
    a fur pelt over his shoulders, a fur-lined vest over his tunic, a short beard, the sides of his head cut close
    and his hair tied up in a warrior's tail."""
    s = K.Statue("kuruk", "water")
    plinth(s, "water")
    skin = dict(SKIN, tone=6.6)
    tunic = cloth(5.0, sp=6, amp=0.9)
    vest = cloth(4.0, sp=7, amp=1.0)
    pants = cloth(4.2, sp=5, amp=0.8)
    hair = dict(kind="hair", tone=2.8)
    whisker = dict(kind="hair", tone=3.4, strand=2.4)
    boots = cloth(3.2, amp=0.3)
    for sx in (-1, 1):
        x0, x1 = (4, 13) if sx > 0 else (-13, -4)
        boot(s, x0, x1, boots, z0=-5, z1=8, h=12)
        s.box((x0 - 1, 11, -6), (x1 + 1, 15, 7), FUR)
        s.box((x0, 15, -4), (x1, 36, 5), pants)
    taper(s, 32, 56, 18, 16, 10, 9, -10, -9, tunic, step=4)
    rounded(s, (-16, 54, -8), (16, 88, 9), 2, tunic)
    s.sym((7, 34, -10), (18, 88, 10), vest)
    s.box((-18, 34, -11), (18, 88, -9), vest)
    s.sym((5, 34, 9), (8, 88, 11), FUR)
    s.sym((7, 31, -11), (19, 35, 11), FUR)
    s.box((-17, 54, -9), (17, 59, 10), cloth(3.4, amp=0.3, sp=3))
    s.box((-3, 53, 10), (3, 60, 11), METAL)
    rounded(s, (-21, 84, -10), (21, 92, 10), 4, FUR)
    # right hand on the hip, elbow out
    limb(s, (-20, 84, 0), (-29, 66, -1), (9, 9, 9), tunic)
    limb(s, (-29, 66, -1), (-20, 58, 2), (8, 8, 8), skin)
    fist(s, (-21, 53, -3), (-14, 62, 6), skin, "-x", "z")
    # left arm: the spear
    s.box((16, 64, -5), (25, 86, 5), tunic)
    s.box((17, 62, -2), (24, 69, 12), skin)
    fist(s, (16, 59, 11), (26, 71, 19), skin, "+z", "y")
    s.box((19, 0, 13), (23, 108, 17), WOOD)
    s.box((18, 104, 12), (24, 110, 18), cloth(4.6, amp=0.2, lines=(105, 107)))
    blade = mask(["...##...", "..####..", "..####..", ".######.", ".######.", ".######.", "########", "########",
                  ".######.", ".######.", "..####..", "..####..", "...##..."])
    plate_z(s, (17, 110), blade, 14, 16, dict(METAL, tone=6.0, fx=(fx_lines(("+z", "-z"), "x", [20.5], lo=111),)))
    h = Head(s, 0, 92, 11, "man", tone=6.6)
    h.neck(depth=6)
    s.box((h.x0 + 4, h.y1 - 3, h.zb + 1), (h.x1 - 4, h.y1 + 2, h.zf + 1), hair)
    s.box((-3, h.y1 - 2, h.zb - 3), (3, h.y1 + 3, h.zb + 2), cloth(5.4, amp=0.2))
    limb(s, (0, h.y1, h.zb - 5), (0, 92, h.zb - 7), (6, 4, 4), hair)
    s.sym((h.x1 - 2, h.y1 - 10, h.zb + 3), (h.x1 + 1, h.y1 - 2, h.zf - 5), dict(hair, tone=3.8))
    s.box((h.x0 + 2, h.y0 - 3, h.zf - 6), (h.x1 - 2, h.y0 + 4, h.zf + 1), whisker)
    s.sym((h.x1 - 3, h.y0 + 3, h.zb + 7), (h.x1 - 1, h.y0 + 12, h.zf - 1), whisker)
    moustache(s, h, whisker, droop=3, half=5)
    return s


def siku() -> K.Statue:
    """Siku: a healer holding a bowl before her in both hands, a swirl of carved water rising from it; two long braids
    over her shoulders, a moon-crescent band across her brow, a long fur-hemmed dress with a beaded belt."""
    s = K.Statue("siku", "water")
    plinth(s, "water")
    robe = cloth(5.4, sp=7, amp=1.1, ftop=58, fbot=6)
    hair = dict(kind="hair", tone=2.8)
    s.sym((3, 0, -4), (10, 6, 11), cloth(3.4, amp=0.3))
    taper(s, 6, 58, 19, 13, 11, 8, -12, -8, dict(robe, fx=(fx_trim(("+z", "-z", "+x", "-x"), 10, 14, "key"),)), step=4)
    s.box((-20, 4, -13), (20, 9, 13), FUR)
    rounded(s, (-12, 56, -7), (12, 72, 7), 2, robe)
    rounded(s, (-13, 70, -7), (13, 88, 8), 2, robe)
    s.box((-13, 56, -8), (13, 61, 9), dict(cloth(3.8, amp=0.3), fx=(fx_trim(("+z", "-z", "+x", "-x"), 57, 60, "dots"),)))
    s.box((-11, 46, 9), (-5, 56, 12), cloth(4.2, amp=0.3, hems=((46, 48),)))
    rounded(s, (-9, 86, -7), (9, 90, 8), 2, FUR)
    s.sym((12, 66, -5), (20, 86, 5), robe)
    s.sym((11, 66, -2), (19, 73, 14), robe)
    s.sym((10, 65, 13), (20, 74, 16), FUR)
    s.sym((8, 63, 15), (12, 74, 23), SKIN)
    bowl = dict(METAL, tone=5.0, fx=(fx_trim(("+z", "-z", "+x", "-x"), 72, 75, "wave"),))
    rounded(s, (-8, 68, 12), (8, 76, 27), 4, bowl)
    rounded(s, (-5, 65, 15), (5, 68, 24), 2, bowl)
    rounded(s, (-6, 72, 14), (6, 76, 25), 3, VOID)
    s.box((-6, 72, 14), (6, 74, 25), dict(kind="swirl", tone=6.0, twist=0.3))
    ellipsoid(s, (0, 81, 19.5), (4.5, 6.5, 4.5), dict(kind="swirl", tone=6.6, twist=0.9))
    h = Head(s, 0, 92, 11, "woman", tone=6.8)
    h.neck(depth=4)
    hair_shell(s, h, hair, rows=5, side_to=12, back_to=20)
    s.box((h.x0 - 1, h.y1 - 6, h.zb), (h.x1 + 1, h.y1 - 4, h.zf + 2), cloth(4.8, amp=0.2))
    moon = ["..##.", ".##..", "##...", "##...", ".##..", "..##."]
    s.box((-3, h.y1 - 8, h.zf + 1), (3, h.y1 - 2, h.zf + 2), dict(METAL, tone=6.2, fx=(fx_emblem(moon, -3, h.y1 - 2),)))
    for sx in (-1, 1):
        xa = 9 if sx > 0 else -13
        s.box((xa, 60, 4), (xa + 4, h.y0 + 9, 8), dict(kind="braid", tone=3.0))
        s.box((xa - 1, 58, 3), (xa + 5, 62, 9), dict(METAL, tone=5.4))
    s.box((-6, 72, h.zb - 3), (6, h.y1 - 6, h.zb - 1), hair)
    return s


def taqqiq() -> K.Statue:
    """Taqqiq: a hunter in a long parka with the hood up, a deep ring of fur round his face; his right hand grips an
    upright harpoon, his left arm points the way ahead."""
    s = K.Statue("taqqiq", "water")
    plinth(s, "water")
    skin = dict(SKIN, tone=6.6)
    parka = cloth(4.8, sp=6, amp=1.0)
    pants = cloth(4.0, sp=5, amp=0.8)
    boots = cloth(3.6, amp=0.4, sp=3)
    for sx in (-1, 1):
        x0, x1 = (4, 13) if sx > 0 else (-13, -4)
        boot(s, x0, x1, boots, z0=-5, z1=8, h=14)
        s.box((x0 - 1, 13, -6), (x1 + 1, 17, 7), FUR)
        s.box((x0, 17, -4), (x1, 30, 5), pants)
    taper(s, 26, 56, 19, 16, 11, 9, -11, -9, dict(parka, fx=(fx_vdots(0, 30, 54),)), step=3)
    s.box((-20, 24, -12), (20, 29, 12), FUR)
    rounded(s, (-16, 54, -8), (16, 88, 9), 2, dict(parka, fx=(fx_vdots(0, 58, 84),)))
    s.box((-17, 52, -9), (17, 57, 10), cloth(3.4, amp=0.3, sp=3))
    s.sym((10, 36, 11), (14, 52, 12), cloth(3.8, amp=0.2))
    # right arm: the harpoon
    s.box((-25, 64, -5), (-16, 86, 5), parka)
    s.box((-24, 62, -2), (-17, 69, 12), parka)
    s.box((-25, 61, 10), (-16, 70, 13), FUR)
    fist(s, (-26, 59, 13), (-15, 71, 20), cloth(3.6, amp=0.2), "+z", "y")
    s.box((-23, 0, 14), (-19, 112, 18), WOOD)
    head = mask(["..##..", ".####.", ".####.", "######", "#.##.#", "..##..", "..##..", ".####.", "#.##.#", "..##..",
                 "..##..", "..##..", "..##..", "..##.."])
    plate_z(s, (-24, 112), head, 15, 17, dict(METAL, tone=6.2))
    s.box((-24, 108, 13), (-18, 112, 19), cloth(4.4, amp=0.2, lines=(109,)))
    # left arm pointing ahead
    s.box((16, 76, -6), (25, 88, 5), parka)
    limb(s, (20.5, 82, 0), (20.5, 86, 22), (8, 8, 8), parka)
    s.box((16, 81, 21), (25, 91, 24), FUR)
    s.box((17, 82, 24), (24, 89, 29), skin)
    s.box((19, 85, 29), (21, 87, 35), skin)
    s.box((24, 84, 25), (26, 87, 28), skin)
    # head inside the hood, an oval ring of fur round the face
    rounded(s, (-14, 86, -13), (14, 117, 11), 5, dict(parka, amp=0.6))
    rounded(s, (-12, 117, -11), (12, 119, 9), 4, dict(parka, amp=0.4))
    rounded(s, (-8, 119, -7), (8, 120, 5), 3, dict(parka, amp=0.3))
    s.box((-11, 89, 0), (11, 116, 13), VOID)
    h = Head(s, 0, 92, 11, "man", tone=6.6)

    def ring(x, y, z):
        outer = (x / 14.5) ** 2 + ((y - 102.5) / 17.0) ** 2 <= 1
        inner = (x / 10.0) ** 2 + ((y - 102.5) / 12.5) ** 2 <= 1
        return outer & ~inner
    solid(s, (-16, 84, 9), (16, 122, 14), ring, FUR, step=(2, 2, 1))
    s.box((h.x0 + 2, h.y0 - 2, h.zf - 6), (h.x1 - 2, h.y0 + 3, h.zf + 1), dict(kind="hair", tone=3.4))
    return s


# ---------------------------------------------------------------------------------------------------------------------
# FIRE (dark red granite)

def roku() -> K.Statue:
    """Roku: his grey hair drawn back into a topknot held by a flame-shaped crown piece, a long pointed beard and a
    drooping moustache, a red gem on his brow; long robes with great pointed shoulder pieces and wide sleeves, his
    hands joined before his chest in the fire salute."""
    s = K.Statue("roku", "fire")
    plinth(s, "fire")
    skin = dict(SKIN, tone=6.8)
    robe = cloth(5.0, sp=8, amp=1.3, ftop=58, fbot=0, hems=((0, 3),))
    inner = cloth(6.0, sp=5, amp=0.6)
    sash = cloth(3.8, sp=3, amp=0.4)
    grey = dict(kind="hair", tone=6.2)
    whisker = dict(kind="hair", tone=6.8, strand=2.6)
    taper(s, 0, 58, 21, 15, 12, 9, -13, -9, dict(robe, fx=(fx_trim(("+z", "-z", "+x", "-x"), 4, 8, "key"),)), step=4)
    limb(s, (0, 2, 12.5), (0, 56, 9.5), (10, 2, 1), dict(inner, hems=((2, 4),)))
    rounded(s, (-14, 56, -8), (14, 88, 9), 2, robe)
    limb(s, (-9, 88, 9.5), (2, 64, 9.5), (4, 2, 1), dict(inner, amp=0.2))
    limb(s, (9, 88, 9.5), (1, 70, 9.5), (4, 2, 1), dict(inner, amp=0.2))
    s.box((-15, 56, -9), (15, 64, 10), dict(sash, fx=(fx_trim(("-z", "+x", "-x"), 57, 63, "key"),)))
    flame_plate(s, -4, 54, 10, 11, dict(GOLD, tone=6.2))
    for sx in (-1, 1):
        a, b = (12, 24) if sx > 0 else (-24, -12)
        s.box((a, 82, -9), (b, 90, 9), dict(robe, hems=((82, 84),)))
        steps = ((22, 27, 84, 91, 9), (26, 30, 87, 92, 8), (29, 32, 90, 94, 6))
        for o0, o1, y0, y1, dz in steps:
            x0, x1 = (o0, o1) if sx > 0 else (-o1, -o0)
            s.box((x0, y0, -dz), (x1, y1, dz), dict(robe, amp=0.4, sp=3))
    s.sym((13, 66, -5), (22, 84, 5), robe)
    for sx in (-1, 1):
        limb(s, (sx * 17, 61, 2), (sx * 8, 70, 11), (11, 15, 11), dict(robe, amp=0.8, sp=5))
    fist(s, (-5, 72, 13), (1, 80, 19), skin, "+z", "x")
    s.box((1, 70, 12), (4, 84, 20), dict(skin, fx=(fx_lines(("+x",), "z", [14.5, 16.5, 18.5], lo=79),)))
    s.box((-1, 80, 13), (1, 82, 16), skin)
    h = Head(s, 0, 90, 11, "elder", tone=6.8)
    h.neck()
    hair_shell(s, h, grey, rows=2, side_to=12, back_to=17, fringe=0)
    s.box((-4, h.y1 + 1, -6), (4, h.y1 + 7, 2), grey)
    s.box((-5, h.y1 + 3, -7), (5, h.y1 + 6, 3), dict(GOLD, fx=(fx_lines(("+z", "-z", "+x", "-x"), "y", [h.y1 + 4.5]),)))
    flame_plate(s, -4, h.y1 + 5, -3, -1, dict(GOLD, tone=6.2))
    s.box((-1, h.row_y(5), h.zf), (1, h.row_y(2) + 1, h.zf + 1), dict(kind="gem", tone=5.0, glow=GEM_GLOW))
    s.sym((h.x1 - 2, h.y0 + 2, h.zb + 7), (h.x1 + 1, h.y1 - 6, h.zf - 2), grey)
    moustache(s, h, whisker, droop=12, half=6)
    beard(s, h, whisker, 30, width=8)
    return s


def szeto() -> K.Statue:
    """Szeto: the royal advisor, in a tall court hat pierced by a long pin, a long thin moustache and goatee; in his
    right hand an unrolled scroll hanging open towards the people, a writing brush raised in his left; high-collared
    robes under an overrobe with deep sleeves."""
    s = K.Statue("szeto", "fire")
    plinth(s, "fire")
    skin = dict(SKIN, tone=6.8)
    robe = cloth(4.6, sp=7, amp=1.2, ftop=58, fbot=0, hems=((0, 3),))
    inner = cloth(5.8, sp=5, amp=0.6)
    hat = cloth(3.4, amp=0.3, sp=4)
    whisker = dict(kind="hair", tone=5.6, strand=2.2)
    taper(s, 0, 58, 20, 14, 11, 8, -12, -8, dict(robe, fx=(fx_trim(("+z", "-z", "+x", "-x"), 4, 7, "dots"),)), step=4)
    limb(s, (0, 2, 11.5), (0, 56, 8.5), (8, 2, 1), inner)
    rounded(s, (-14, 56, -8), (14, 88, 9), 2, robe)
    limb(s, (0, 86, 9.5), (0, 58, 9.5), (8, 2, 1), dict(inner, amp=0.3))
    s.box((-15, 56, -9), (15, 62, 10), cloth(3.6, amp=0.3, lines=(59,)))
    rounded(s, (-9, 86, -7), (9, 93, 8), 2, dict(inner, hems=((91, 93),)))
    s.box((-23, 82, -9), (23, 89, 9), dict(robe, hems=((82, 84),)))
    # right hand holds the scroll's roller; the scroll hangs open
    s.sym((13, 64, -5), (22, 84, 5), robe)
    limb(s, (-17, 61, 2), (-12, 70, 9), (11, 16, 11), dict(robe, amp=0.8, sp=5))
    fist(s, (-14, 72, 12), (-6, 80, 18), skin, "+z", "x")
    s.box((-17, 75, 14), (6, 78, 17), dict(WOOD, tone=4.0))
    s.box((-15, 42, 15), (4, 76, 16), dict(kind="paper"))
    s.box((-17, 39, 14), (6, 42, 17), dict(WOOD, tone=4.0))
    # left: the brush raised
    limb(s, (17, 61, 2), (15, 72, 9), (11, 16, 11), dict(robe, amp=0.8, sp=5))
    fist(s, (11, 74, 10), (19, 82, 17), skin, "+z", "y")
    s.box((14, 70, 12), (16, 100, 14), dict(WOOD, tone=3.8))
    s.box((13, 100, 11), (17, 106, 15), dict(kind="hair", tone=3.4))
    h = Head(s, 0, 92, 11, "elder", tone=6.8)
    h.neck()
    s.box((h.x0 - 1, h.y1 - 4, h.zb - 1), (h.x1 + 1, h.y1 + 1, h.zf + 1), dict(METAL, tone=5.0, lines=()))
    s.box((h.x0 + 1, h.y1 + 1, h.zb + 1), (h.x1 - 1, h.y1 + 9, h.zf - 1), hat)
    s.box((h.x0 + 1, h.y1 + 9, h.zb + 1), (h.x1 - 1, h.y1 + 13, h.zb + 9), hat)
    s.box((-2, h.y1 + 2, h.zf - 1), (2, h.y1 + 8, h.zf), dict(GOLD, tone=6.0))
    s.box((-17, h.y1 + 5, -2), (17, h.y1 + 7, 0), dict(GOLD, tone=6.0))
    s.sym((h.x1 - 2, h.y0 + 3, h.zb + 6), (h.x1 + 1, h.y1 - 4, h.zf - 3), dict(kind="hair", tone=5.4))
    yr = h.row_y(16)
    s.box((-5, yr, h.zf), (5, yr + 2, h.zf + 1), whisker)
    for sx in (-1, 1):
        x0 = 4 if sx > 0 else -6
        s.box((x0, 72, h.zf - 1), (x0 + 2, yr + 1, h.zf + 1), whisker)
    s.box((-1, 76, h.zf - 2), (1, h.y0, h.zf), whisker)
    return s


def hoshen() -> K.Statue:
    """Hoshen: the general who laid down his command, in lamellar armour with stepped shoulder guards and a long
    cape, both hands on the pommel of his sword planted point down before him; topknot, short beard, stern."""
    s = K.Statue("hoshen", "fire")
    plinth(s, "fire")
    skin = dict(SKIN, tone=6.6)
    armour = dict(kind="scales", tone=4.8, rh=4, cw=5)
    tunic = cloth(4.0, sp=5, amp=0.8)
    cape = cloth(3.6, sp=8, amp=1.3, ftop=88, fbot=8)
    hair = dict(kind="hair", tone=2.8)
    s.sym((3, 0, -5), (12, 16, 9), dict(armour, rh=3, cw=4))
    s.sym((3, 0, 9), (12, 4, 12), dict(armour, rh=3, cw=4))
    s.sym((3, 16, -4), (12, 32, 5), tunic)
    taper(s, 28, 58, 18, 15, 11, 9, -11, -9, dict(armour, y0=28), step=5)
    taper(s, 8, 88, 18, 16, -8, -8, -12, -10, dict(cape, hems=((8, 11),)), step=4)
    pleats(s, (-12, -4, 4, 12), 8, 88, -12, -10, cape)
    rounded(s, (-15, 56, -8), (15, 88, 9), 2, dict(armour, y0=56))
    s.box((-12, 68, 9), (12, 86, 10), dict(METAL, tone=5.2, fx=(fx_emblem(["....#....", "...##....", "..###.#..",
                                                                         ".#####...", "#######..", ".#####...",
                                                                         "..###...."], -4, 82),)))
    s.box((-16, 56, -9), (16, 61, 10), cloth(3.2, amp=0.3, lines=(58,)))
    s.box((-3, 55, 10), (3, 62, 11), GOLD)
    for k in range(3):
        s.sym((13 + k, 86 - k * 5, -9), (25 + k, 92 - k * 5, 9), dict(armour, y0=86 - k * 5))
    s.sym((14, 62, -5), (23, 78, 5), tunic)
    for sx in (-1, 1):
        limb(s, (sx * 18, 64, 2), (sx * 7, 72, 14), (8, 8, 8), dict(armour, rh=3, cw=4))
    s.box((-2, 2, 16), (2, 62, 18), dict(METAL, tone=6.0, fx=(fx_lines(("+z", "-z"), "x", [-0.5], lo=8, hi=60),)))
    s.box((-1, 0, 16), (1, 2, 18), dict(METAL, tone=6.0))
    s.box((-8, 62, 14), (8, 66, 20), GOLD)
    s.box((-3, 80, 14), (3, 84, 20), GOLD)
    fist(s, (-6, 66, 13), (6, 80, 21), skin, "+z", "y")
    h = Head(s, 0, 92, 11, "man", tone=6.6)
    h.neck()
    hair_shell(s, h, hair, rows=3, side_to=11, back_to=16, fringe=0)
    s.box((-4, h.y1 + 1, -5), (4, h.y1 + 7, 2), hair)
    s.box((-5, h.y1 + 2, -6), (5, h.y1 + 4, 3), GOLD)
    s.box((h.x0 + 4, h.y0 - 3, h.zf - 5), (h.x1 - 4, h.y0 + 3, h.zf + 1), dict(kind="hair", tone=3.2))
    moustache(s, h, dict(kind="hair", tone=3.2), droop=4, half=5)
    return s


def ryuka() -> K.Statue:
    """Ryuka: a dancer in mid-turn, her right arm raised holding a flame aloft, the left stretched out trailing a long
    ribbon; a wide skirt flaring with a scalloped hem, her hair in a bun with a long braid."""
    s = K.Statue("ryuka", "fire")
    plinth(s, "fire")
    skin = dict(SKIN, tone=6.8)
    dress = cloth(5.2, sp=6, amp=1.2, ftop=56, fbot=4)
    sash = cloth(3.8, sp=3, amp=0.4)
    hair = dict(kind="hair", tone=2.8)
    s.box((2, 0, 6), (8, 3, 20), cloth(3.4, amp=0.2))
    taper(s, 4, 56, 25, 12, 16, 8, -16, -8, dict(dress, fx=(fx_trim(("+z", "-z", "+x", "-x"), 8, 11, "wave"),)), step=3)
    for x in (-21, -9, 3, 15):
        s.box((x, 1, 13), (x + 6, 4, 17), dress)
        s.box((x + 2, 1, -17), (x + 8, 4, -13), dress)
    for z in (-10, 2):
        s.sym((22, 1, z), (26, 4, z + 6), dress)
    rounded(s, (-11, 54, -6), (11, 70, 6), 2, dress)
    rounded(s, (-12, 68, -6), (12, 86, 7), 2, dress)
    s.box((-12, 54, -7), (12, 60, 8), dict(sash, lines=(57,)))
    limb(s, (-8, 56, 8.5), (-18, 30, 10.5), (4, 3, 1), sash)
    limb(s, (8, 84, 7.5), (0, 72, 7.5), (4, 2, 1), dict(sash, amp=0.2))
    limb(s, (-8, 84, 7.5), (0, 72, 7.5), (4, 2, 1), dict(sash, amp=0.2))
    # right arm raised with the flame
    s.box((-22, 80, -4), (-13, 88, 5), dress)
    s.box((-22, 88, -4), (-14, 110, 4), dict(skin, fx=(fx_lines(("+z", "-z", "+x", "-x"), "y", [104.5]),)))
    s.box((-23, 103, -5), (-13, 105, 5), GOLD)
    s.box((-23, 110, -4), (-13, 115, 4), skin)
    flame_plate(s, -23, 115, -1, 1, dict(kind="flame"), rows=FLAME[:-1])
    flame_plate_x(s, -4, 115, -19, -17, dict(kind="flame"), rows=FLAME[:-1])
    # left arm out, trailing a ribbon
    s.box((13, 78, -5), (22, 88, 5), dress)
    s.box((22, 79, -4), (35, 86, 4), skin)
    s.box((30, 78, -5), (32, 87, 5), GOLD)
    s.box((35, 79, -3), (39, 87, 3), skin)
    rib = np.zeros((50, 9), dtype=bool)
    for r in range(50):
        c = int(round(4 + 3 * math.sin(r * 0.22)))
        rib[r, max(0, c - 2):c + 2] = True
    plate_z(s, (27, 30), rib, -1, 1, dict(sash, amp=0.3, tone=4.4))
    h = Head(s, 0, 92, 11, "woman", tone=6.8)
    h.neck(depth=4)
    hair_shell(s, h, hair, rows=5, side_to=12, back_to=18)
    ellipsoid(s, (0, h.y1 - 2, h.zb - 3), (6, 6, 4), hair)
    s.box((-9, h.y1, h.zb - 3), (9, h.y1 + 2, h.zb - 1), dict(GOLD, tone=6.0))
    limb(s, (0, h.y1 - 8, h.zb - 3), (0, 62, h.zb - 3), (5, 4, 3), dict(kind="braid", tone=3.0))
    s.box((-3, 58, h.zb - 5), (3, 62, h.zb - 1), GOLD)
    s.box((5, h.y1 - 2, h.zb - 2), (9, h.y1 + 2, h.zb + 2), dict(kind="flame", tone=5.6))
    return s


# ---------------------------------------------------------------------------------------------------------------------
# EARTH (green-grey jade)

FAN_EMBLEM = ["..#####..", ".#..#..#.", "#..###..#", "#.#.#.#.#", ".#..#..#.", "....#....", "...###..."]
CREST = ["......##......", "....######....", "...##.##.##...", "..##..##..##..", "..#.######.#..", ".##.#.##.#.##.",
         ".#..######..#.", "##....##....##", "#.##########.#", "##############"]
WING = ["#.....", "##....", "###...", "####..", "#####.", "######", "######", ".#####", "..####"]


def kyoshi_headdress(s: K.Statue, h: Head, k: int = 1) -> None:
    """Kyoshi's headdress: a band round the brow, a tall pierced crest at the front, swept wings at the sides and
    plates hanging by the ears."""
    gold = dict(GOLD, fx=(fx_lines(("+z", "-z", "+x", "-x"), "y", [h.y1 - 2.5 * k]),))
    s.box((h.x0 - 1, h.y1 - 4 * k, h.zb - 1), (h.x1 + 1, h.y1 + k, h.zf + 1), gold)
    crest = mask(CREST)
    if k > 1:
        crest = crest.repeat(k, 0).repeat(k, 1)
    plate_z(s, (h.cx - crest.shape[1] // 2, h.y1 + k - 1), crest, h.zf - 3 * k, h.zf - 1, dict(GOLD, tone=6.2))
    wing = mask(WING)
    if k > 1:
        wing = wing.repeat(k, 0).repeat(k, 1)
    plate_x(s, (h.zb + 4 * k, h.y1 - 3 * k), wing[:, ::-1], h.x1 + 1, h.x1 + 3, dict(GOLD, tone=5.8))
    plate_x(s, (h.zb + 4 * k, h.y1 - 3 * k), wing[:, ::-1], h.x0 - 3, h.x0 - 1, dict(GOLD, tone=5.8))
    s.sym((h.x1, h.y0 + 2 * k, h.zf - 9 * k), (h.x1 + 2, h.y1 - 4 * k, h.zf - 4 * k), dict(GOLD, tone=5.6))


def kyoshi() -> K.Statue:
    """Kyoshi: tall, her face painted, in her headdress; a long robe under an armoured skirt, a breastplate and
    layered shoulder guards; an open war fan raised beside her head in her right hand, the other fan folded in her
    left hand at her side."""
    s = K.Statue("kyoshi", "earth")
    plinth(s, "earth")
    skin = dict(SKIN, tone=7.2)
    robe = cloth(5.0, sp=7, amp=1.2, ftop=58, fbot=0, hems=((0, 3),))
    armour = dict(kind="scales", tone=4.4, rh=4, cw=5)
    skirt = dict(kind="scales", tone=4.6, rh=6, cw=7, fx=(fx_trim(("+z", "-z", "+x", "-x"), 28, 31, "dots"),))
    hair = dict(kind="hair", tone=2.6)
    obi = cloth(4.0, amp=0.3, fx=(fx_trim(("+z", "-z", "+x", "-x"), 57, 62, "key"),))
    taper(s, 0, 58, 20, 14, 11, 8, -12, -8, robe, step=4)
    s.sym((3, 0, 9), (9, 2, 14), cloth(3.4, amp=0.2))
    s.box((-13, 28, 9), (13, 58, 11), dict(skirt, y0=28))
    s.sym((13, 30, -9), (17, 58, 9), dict(skirt, y0=28))
    s.box((-13, 30, -11), (13, 58, -9), dict(skirt, y0=28))
    rounded(s, (-13, 56, -7), (13, 72, 7), 2, robe)
    rounded(s, (-14, 70, -8), (14, 88, 8), 2, robe)
    s.box((-11, 68, 8), (11, 86, 10), dict(METAL, tone=5.2, fx=(fx_emblem(FAN_EMBLEM, -4, 83), fx_trim(("+z",), 68, 70, "dots"))))
    s.box((-14, 56, -8), (14, 64, 11), obi)
    limb(s, (-8, 90, 8.5), (0, 84, 9.5), (4, 2, 1), cloth(5.8, amp=0.2))
    limb(s, (8, 90, 8.5), (0, 84, 9.5), (4, 2, 1), cloth(5.8, amp=0.2))
    s.sym((12, 80, -9), (24, 90, 9), dict(armour, y0=80))
    s.sym((13, 75, -8), (23, 80, 8), dict(armour, y0=75))
    # right arm raised: the open fan beside her head
    s.box((-22, 64, -5), (-13, 82, 5), robe)
    limb(s, (-18, 66, 1), (-20, 84, 9), (7, 7, 7), dict(armour, rh=3, cw=4))
    fist(s, (-24, 84, 6), (-16, 92, 13), skin, "+z", "y")
    fan_open(s, -20, 90, 20, 92, 200, 9, 11, dict(tone=5.6))
    # left arm down with the folded fan
    s.box((13, 64, -5), (22, 86, 5), robe)
    s.box((14, 50, -4), (21, 66, 4), dict(armour, rh=3, cw=4))
    fist(s, (13, 42, -4), (22, 51, 5), skin, "+x", "y")
    closed_fan(s, (16, 18, -1), (19, 43, 2), dict(tone=6.0))
    h = Head(s, 0, 94, 11, "kyoshi", tone=7.2)
    h.neck(depth=6)
    hair_shell(s, h, hair, rows=4, side_to=10, back_to=17, fringe=0)
    ellipsoid(s, (0, h.y1 - 6, h.zb - 3), (7, 6, 4), hair)
    kyoshi_headdress(s, h)
    return s


def salai() -> K.Statue:
    """Salai: a traveller of the roads in a wide conical farmer's hat, hands folded patiently into their sleeves, a
    gourd and a bundle at the rope belt, a knee-length tunic over trousers and straw sandals."""
    s = K.Statue("salai", "earth")
    plinth(s, "earth")
    skin = dict(SKIN, tone=6.8)
    tunic = cloth(5.0, sp=6, amp=1.0, ftop=56, fbot=26)
    pants = cloth(4.2, sp=5, amp=0.8)
    rope = cloth(3.8, sp=2, amp=0.7)
    for sx in (-1, 1):
        x0, x1 = (3, 11) if sx > 0 else (-11, -3)
        s.box((x0, 0, -4), (x1, 2, 11), cloth(3.4, amp=0.3, sp=2))
        s.box((x0 + 1, 2, -3), (x1 - 1, 8, 7), skin)
        s.box((x0, 8, -4), (x1, 30, 5), pants)
        s.box((x0 - 1, 8, -5), (x1 + 1, 12, 6), cloth(3.8, amp=0.2, lines=(10,)))
    taper(s, 24, 56, 17, 14, 10, 8, -10, -8, dict(tunic, hems=((24, 26),), fx=(fx_lines(("+x", "-x"), "z", [0.5], lo=24, hi=40),)), step=4)
    rounded(s, (-14, 54, -7), (14, 88, 8), 2, tunic)
    limb(s, (8, 88, 8.5), (-4, 62, 8.5), (4, 2, 1), cloth(4.2, amp=0.2))
    s.box((-15, 54, -8), (15, 58, 9), rope)
    s.box((-4, 46, 9), (-1, 56, 10), rope)
    s.box((1, 48, 9), (4, 56, 10), rope)
    ellipsoid(s, (-17, 46, 3), (4, 5, 4), dict(WOOD, tone=4.6))
    ellipsoid(s, (-17, 53, 3), (3, 3, 3), dict(WOOD, tone=4.6))
    rounded(s, (12, 38, -8), (22, 52, 4), 3, cloth(4.4, amp=0.6, lines=(45,)))
    s.sym((13, 64, -5), (22, 86, 5), tunic)
    for sx in (-1, 1):
        limb(s, (sx * 17.5, 64, 1), (sx * 7, 64, 11), (10, 10, 10), dict(tunic, amp=0.6))
    s.box((-9, 58, 8), (9, 69, 16), dict(tunic, hems=((58, 60),), fx=(fx_lines(("+z",), "x", [-0.5], lo=58, hi=69),)))
    h = Head(s, 0, 92, 11, "gentle", tone=6.8)
    h.neck()
    hair_shell(s, h, dict(kind="hair", tone=3.0), rows=3, side_to=10, back_to=18, fringe=0)

    def cone(x, y, z):
        r = np.hypot(x, z - 0.5)
        return r <= 25 * (1 - (y - 110) / 18.0)
    solid(s, (-26, 110, -25), (26, 128, 26), cone, dict(kind="straw"), step=(2, 2, 2))
    s.box((-1, 104, h.zb - 1), (1, 110, h.zb), rope)
    return s


def bao_shan() -> K.Statue:
    """Bao Shan: a broad quarryman carrying a great boulder on his right shoulder, steadied by his raised hand, his
    left fist on his hip; bare chested under an open vest, a wide sash, rolled trousers, a headband."""
    s = K.Statue("bao_shan", "earth")
    plinth(s, "earth")
    skin = dict(SKIN, tone=6.6)
    vest = cloth(4.2, sp=6, amp=0.9)
    pants = cloth(4.6, sp=5, amp=1.0)
    sash = cloth(3.8, sp=3, amp=0.5)
    for sx in (-1, 1):
        x0, x1 = (5, 14) if sx > 0 else (-14, -5)
        s.box((x0, 0, -5), (x1, 2, 11), cloth(3.4, amp=0.3, sp=2))
        s.box((x0 + 1, 2, -4), (x1 - 1, 12, 6), skin)
        s.box((x0 - 1, 12, -6), (x1 + 1, 17, 7), dict(pants, lines=(14,)))
        s.box((x0, 17, -5), (x1, 38, 6), pants)
    rounded(s, (-17, 34, -9), (17, 44, 10), 2, dict(sash, lines=(39,)))
    s.box((-6, 26, 10), (-2, 38, 11), sash)
    s.box((-1, 28, 10), (3, 38, 11), sash)
    rounded(s, (-16, 42, -8), (16, 88, 9), 3, dict(skin, chest=(0, 88), fx=(fx_muscles,)))
    s.sym((9, 46, -10), (18, 88, 10), vest)
    s.box((-18, 46, -11), (18, 88, -9), vest)
    s.sym((8, 46, 9), (10, 88, 11), dict(vest, tone=3.6))
    # left fist on the hip
    limb(s, (20, 84, 0), (30, 64, -1), (10, 10, 10), skin)
    limb(s, (30, 64, -1), (20, 52, 2), (9, 9, 9), skin)
    fist(s, (18, 46, -3), (26, 56, 6), skin, "+x", "z")
    s.box((25, 70, -6), (34, 73, 4), dict(cloth(3.6, amp=0.2)))
    # right arm raised steadying the boulder
    limb(s, (-20, 86, 0), (-30, 100, 0), (10, 10, 10), skin)
    limb(s, (-30, 100, 0), (-32, 110, 2), (9, 9, 9), skin)
    ellipsoid(s, (-20, 110, -3), (15, 13, 14), dict(kind="rock"), step=2)
    h = Head(s, 0, 92, 11, "man", tone=6.6)
    h.neck(depth=6)
    hair_shell(s, h, dict(kind="hair", tone=3.0), rows=3, side_to=9, back_to=16, fringe=0)
    s.box((h.x0 - 1, h.y1 - 6, h.zb - 1), (h.x1 + 1, h.y1 - 3, h.zf + 1), cloth(4.0, amp=0.2))
    s.box((2, h.y1 - 10, h.zb - 3), (5, h.y1 - 3, h.zb - 1), cloth(4.0, amp=0.2))
    s.box((h.x0 + 2, h.y0 - 2, h.zf - 6), (h.x1 - 2, h.y0 + 3, h.zf + 1), dict(kind="hair", tone=3.4, strand=2.0))
    return s


def lan_yue() -> K.Statue:
    """Lan Yue: the fortress-born earthbender in a deep horse stance, both palms pressed down over the ground to calm
    it; lamellar armour with shoulder plates and a split armoured skirt, her hair in a bun pinned with two long
    hairpins."""
    s = K.Statue("lan_yue", "earth")
    plinth(s, "earth")
    skin = dict(SKIN, tone=6.8)
    armour = dict(kind="scales", tone=4.4, rh=4, cw=5)
    robe = cloth(4.8, sp=6, amp=1.0)
    pants = cloth(4.0, sp=5, amp=0.9)
    hair = dict(kind="hair", tone=2.6)
    for sx in (-1, 1):
        xa = 20.5 * sx
        s.box((xa - 5, 0, -5), (xa + 5, 10, 9), cloth(3.4, amp=0.3))
        s.box((xa - 5, 0, 9), (xa + 5, 3, 11), cloth(3.4, amp=0.3))
        limb(s, (xa, 10, 2), (sx * 19, 30, 5), (9, 4, 9), pants)
        limb(s, (sx * 19, 30, 5), (sx * 8, 40, 1), (10, 9, 10), pants)
        s.box((sx * 19 - 5, 26, 0), (sx * 19 + 5, 34, 11), dict(armour, rh=3, cw=4, y0=26))
    rounded(s, (-14, 38, -8), (14, 56, 8), 2, robe)
    s.sym((2, 24, 8), (14, 50, 10), dict(armour, y0=26))
    s.box((-14, 26, -10), (14, 50, -8), dict(armour, y0=26))
    rounded(s, (-13, 54, -7), (13, 86, 8), 2, dict(armour, y0=54))
    s.box((-14, 50, -8), (14, 56, 9), cloth(3.6, amp=0.3, lines=(53,)))
    s.box((-3, 49, 9), (3, 57, 10), GOLD)
    rounded(s, (-8, 84, -6), (8, 89, 7), 2, robe)
    s.sym((12, 78, -9), (23, 88, 9), dict(armour, y0=78))
    # arms angled down and out, palms pressing down over the ground on both sides
    for sx in (-1, 1):
        limb(s, (sx * 17, 80, 0), (sx * 23, 66, 2), (8, 8, 8), robe)
        limb(s, (sx * 23, 66, 2), (sx * 29, 56, 5), (7, 7, 7), dict(armour, rh=3, cw=4))
        x0 = 27 if sx > 0 else -37
        s.box((x0, 50, 0), (x0 + 10, 53, 11), dict(skin, fx=(fx_lines(("+y", "-y"), "z", [3.5, 5.5, 7.5], lo=x0 + 5 if sx > 0 else x0,
                                                                     hi=x0 + 10 if sx > 0 else x0 + 5, other="x"),)))
        s.box((x0 + (0 if sx > 0 else 7), 51, 9), (x0 + (3 if sx > 0 else 10), 53, 13), skin)
    h = Head(s, 0, 90, 11, "fierce", tone=6.8)
    h.neck(depth=4)
    hair_shell(s, h, hair, rows=4, side_to=10, back_to=17)
    ellipsoid(s, (0, h.y1 + 4, -2), (6, 5, 6), hair)
    s.box((-6, h.y1, -8), (6, h.y1 + 2, 4), dict(GOLD, tone=5.6))
    limb(s, (-12, h.y1 + 9, -1), (12, h.y1 + 1, -3), (2, 2, 2), dict(GOLD, tone=6.0))
    limb(s, (-11, h.y1 + 1, -4), (11, h.y1 + 9, -2), (2, 2, 2), dict(GOLD, tone=6.0))
    return s


def kyoshi_island() -> K.Statue:
    """Kyoshi as the great statue of Kyoshi Island, about ten blocks high: both arms outstretched with her war fans
    spread wide; the painted face (on a larger head), headdress, breastplate, layered shoulder guards and armoured
    skirt over a long robe."""
    s = K.Statue("kyoshi_island", "earth")
    plinth(s, "earth", hw=44, hd=36)
    skin = dict(SKIN, tone=7.2)
    robe = cloth(5.0, sp=8, amp=1.3, ftop=74, fbot=0, hems=((0, 4),))
    armour = dict(kind="scales", tone=4.4, rh=5, cw=6)
    hair = dict(kind="hair", tone=2.6)
    obi = cloth(4.0, amp=0.3, fx=(fx_trim(("+z", "-z", "+x", "-x"), 73, 79, "key"),))
    taper(s, 0, 74, 25, 18, 14, 10, -15, -10, robe, step=4)
    s.sym((4, 0, 12), (11, 3, 17), cloth(3.4, amp=0.2))
    s.box((-16, 36, 11), (16, 74, 13), dict(armour, y0=36))
    s.sym((16, 38, -11), (21, 74, 11), dict(armour, y0=38))
    s.box((-16, 38, -13), (16, 74, -11), dict(armour, y0=38))
    rounded(s, (-16, 72, -9), (16, 92, 9), 3, robe)
    rounded(s, (-18, 90, -10), (18, 114, 10), 3, robe)
    s.box((-14, 88, 10), (14, 112, 12), dict(armour, y0=88, tone=4.8))
    s.box((-18, 72, -10), (18, 82, 13), obi)
    limb(s, (-10, 116, 10.5), (0, 108, 11.5), (5, 2, 1), cloth(5.8, amp=0.2))
    limb(s, (10, 116, 10.5), (0, 108, 11.5), (5, 2, 1), cloth(5.8, amp=0.2))
    s.sym((15, 104, -11), (30, 117, 11), dict(armour, y0=104))
    s.sym((16, 98, -10), (29, 104, 10), dict(armour, y0=98))
    # arms outstretched, a little raised, the fans spread
    for sx in (-1, 1):
        limb(s, (sx * 24, 108, 0), (sx * 40, 113, 2), (11, 11, 11), robe)
        limb(s, (sx * 37, 111, 2), (sx * 47, 116, 4), (9, 9, 9), dict(armour, rh=3, cw=4))
        fist(s, (sx * 50 - 5, 112, 0), (sx * 50 + 5, 123, 9), skin, "+z", "y")
    fan_open(s, -50, 119, 21.5, 95, 215, 7, 9, dict(tone=5.6))
    fan_open(s, 50, 119, 21.5, -35, 85, 7, 9, dict(tone=5.6))
    h = Head(s, 0, 120, 14, "kyoshi28", tone=7.2, size=28)
    h.neck(depth=7)
    hair_shell(s, h, hair, rows=5, side_to=13, back_to=22, fringe=0)
    ellipsoid(s, (0, h.y1 - 8, h.zb - 4), (9, 8, 5), hair)
    kyoshi_headdress(s, h, k=1)
    return s


STATUES = {  # id: (builder, section, glow)
    "aang": (aang, "air", "eyes"), "yangchen": (yangchen, "air", "eyes"), "dawa": (dawa, "air", "eyes"),
    "lhamo": (lhamo, "air", "eyes"),
    "korra": (korra, "water", None), "kuruk": (kuruk, "water", None), "siku": (siku, "water", None),
    "taqqiq": (taqqiq, "water", None),
    "roku": (roku, "fire", "gem"), "szeto": (szeto, "fire", None), "hoshen": (hoshen, "fire", None),
    "ryuka": (ryuka, "fire", None),
    "kyoshi": (kyoshi, "earth", None), "salai": (salai, "earth", None), "bao_shan": (bao_shan, "earth", None),
    "lan_yue": (lan_yue, "earth", None),
    "kyoshi_island": (kyoshi_island, "earth", None),
}
SECTIONS = ("air", "water", "fire", "earth")

# Names and descriptions (the real Avatars' facts, short; the others are original).
META = {
    "aang": ("Avatar Aang", True, "Aang was the last of the Air Nomads, frozen in ice for a century before he woke to end the Hundred Year War. Gentle and playful, he found ways to win without taking a life."),
    "yangchen": ("Avatar Yangchen", True, "Yangchen of the Western Air Temple was a towering spiritual figure who placed the balance of the world above all else. Long after her time, the nations still kept her festivals."),
    "dawa": ("Avatar Dawa", False, "Dawa was an Air Nomad of the Eastern Air Temple who walked the world for ninety years with nothing but his robe. He ended a famine by teaching rival valleys to share one harvest."),
    "lhamo": ("Avatar Lhamo", False, "Lhamo of the Northern Air Temple meditated for forty days on a single cloud to calm a storm that had raged for a year. Monks still sit in silence on the day it broke."),
    "korra": ("Avatar Korra", True, "Korra of the Southern Water Tribe was a fearless fighter who mastered three elements as a child. She opened the spirit portals and brought spirits and people together again."),
    "kuruk": ("Avatar Kuruk", True, "Kuruk of the Northern Water Tribe was a big-hearted wanderer who spent his life hunting dark spirits that preyed on people. He fought those battles alone, so few knew what they cost him."),
    "siku": ("Avatar Siku", False, "Siku was a healer of the Southern Water Tribe who mended the wounded of both sides through a long war at sea. Her bowl of water is said to have never run dry."),
    "taqqiq": ("Avatar Taqqiq", False, "Taqqiq of the Northern Water Tribe was a hunter who led his people across the ice through the longest winter ever told. He bent the sea itself into a road home."),
    "roku": ("Avatar Roku", True, "Roku was born in the Fire Nation and kept the peace for decades beside his friend, Fire Lord Sozin. He died defending his island home when its volcano erupted."),
    "szeto": ("Avatar Szeto", True, "Szeto served the Fire Lord as a royal advisor and spent his life in the work of government. He used that office to bring order and prosperity to the Fire Nation and to aid the poor."),
    "hoshen": ("Avatar Hoshen", False, "Hoshen was a Fire Nation general who laid down his command the day he learned he was the Avatar. He spent the rest of his life guarding the border villages he had once raided."),
    "ryuka": ("Avatar Ryuka", False, "Ryuka was a dancer from the Fire Nation's southern islands who learned firebending from the dragons. Her flames were said to be warm enough to heal and bright enough to guide ships home."),
    "kyoshi": ("Avatar Kyoshi", True, "Kyoshi was an Earth Kingdom Avatar who lived for over two centuries and stood taller than most men. She split her home peninsula from the mainland to protect it, creating Kyoshi Island."),
    "salai": ("Avatar Salai", False, "Salai was an Earth Kingdom Avatar who travelled the kingdom's roads in a farmer's hat. They are remembered for settling a hundred quarrels with patience rather than force."),
    "bao_shan": ("Avatar Bao Shan", False, "Bao Shan was a quarryman from the mountain villages who could lift a house on his shoulder. As Avatar he raised the stone walls that first sheltered the farmlands of the east."),
    "lan_yue": ("Avatar Lan Yue", False, "Lan Yue grew up in a border fortress and was the most feared earthbender of her age. As Avatar she turned that strength to calming the earthquakes that shook the great desert cities."),
    "kyoshi_island": ("Avatar Kyoshi", True, "Kyoshi raised this island from the mainland to protect its people. Her warriors still train in her name with the fans she made famous."),
}


# ---------------------------------------------------------------------------------------------------------------------
# Build, export, previews.

def build_one(sid: str):
    make, element, glow = STATUES[sid]
    s = make()
    glow_png = TEX / f"{sid}_glow.png" if glow else None
    obj, rects, size, (lo, hi) = K.realize(s, TEX / f"{sid}.png", glow_png, PAINTERS)
    tris, verts = bp.export_abm(obj, MESH / f"statue_{sid}.abm", EXPORT_SCALE)
    bp.use_material(obj, bp.textured_material(sid, TEX / f"{sid}.png"))
    if glow_png is not None:
        add_glow(obj.data.materials[0], glow_png)
    info = dict(id=sid, height=hi[1] / 16, verts=verts, tris=tris, parts=len(s.parts), atlas=size,
                x=(lo[0] / 16, hi[0] / 16), z=(lo[2] / 16, hi[2] / 16), y0=lo[1] / 16)
    limit_x, limit_z = (4.5, 2.5) if sid == "kyoshi_island" else (2.5, 2.5)
    assert max(-lo[0], hi[0]) <= limit_x * 16 and max(-lo[2], hi[2]) <= limit_z * 16, f"{sid}: outside its footprint {info}"
    assert lo[1] == -8, f"{sid}: the plinth must start half a block under the feet"
    print(sid, info, flush=True)
    return s, obj, info


def add_glow(mat, png: Path) -> None:
    """The glow mask added as emission, as the game adds it over the stone; its strength is set per view."""
    nt = mat.node_tree
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(str(png), check_existing=True)
    tex.interpolation = "Closest"
    bsdf = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Emission Color"])
    bsdf.inputs["Emission Strength"].default_value = 0.0
    GLOWING.append(bsdf)


GLOWING = []


def set_glow(on: bool) -> None:
    for bsdf in GLOWING:
        bsdf.inputs["Emission Strength"].default_value = 3.0 if on else 0.0


def camera(name, at, target, lens):
    data = bpy.data.cameras.new(name)
    data.lens = lens
    data.sensor_fit = "VERTICAL"
    data.sensor_height = 24
    data.clip_start = 0.05
    cam = abx.link(bpy.data.objects.new(name, data))
    cam.location = bp.bl(*at)
    abx.look_at(cam, bp.bl(*target))
    return cam


PEDESTAL_MAT = None


def stage(slot_x: float, w: float = 5, d: float = 5) -> None:
    """A pedestal of blocks under the plinth, as in the sanctuary."""
    abx.box(f"pedestal_{slot_x}", (w, d, 1), bp.bl(slot_x, -1.0, 0), PEDESTAL_MAT)


def views(slot_x: float, height: float, close=False, wide=False):
    top = height + 0.5
    mid = top / 2 - 0.4
    dist = 17.0 if not wide else 22.0
    out = [
        ("front", (slot_x, mid + 0.6, dist), (slot_x, mid, 0), 40),
        ("3/4", (slot_x + dist * 0.68, mid + 2.5, dist * 0.7), (slot_x, mid, 0), 40),
        ("back", (slot_x, mid + 0.6, -dist), (slot_x, mid, 0), 40),
        ("low, 3 blocks out", (slot_x, 0.12, 5.0), (slot_x, top * 0.62, 0), 15),
    ]
    if close:
        out += [("face", (slot_x + 1.2, height - 0.6, 4.2), (slot_x, height - 1.0, 0), 40),
                ("waist", (slot_x - 2.0, 3.6, 6.0), (slot_x, 3.6, 0), 30)]
    return out


def render_sheet(entries, path: Path, scene, everything, close=False, cols=4, extra=None) -> None:
    """entries: (object, slot x, height, caption) per statue; a row of views each. The glow shows in the front view.
    {extra}: more (object, caption, camera args, glow) shots."""
    shots, labels = [], []
    tmp = abx.PREVIEW_DIR / "statues_tmp"
    jobs = []
    for obj, slot_x, height, caption in entries:
        for k, (label, at, target, lens) in enumerate(views(slot_x, height, close, wide=height > 8.5)):
            jobs.append((obj, f"{caption}: {label}", (at, target, lens), k == 0))
    jobs += extra or []
    for obj, label, (at, target, lens), glow in jobs:
        cam = camera(f"cam_{len(shots)}", at, target, lens)
        for o in everything:
            if o.name.startswith("statue_"):
                o.hide_render = o is not obj
        set_glow(glow)
        shots.append(abx.render(scene, tmp / f"{len(shots)}.png", cam))
        labels.append(label)
    set_glow(False)
    abx.contact_sheet(shots, cols, path, labels)
    for p in shots:
        Path(p).unlink()
    tmp.rmdir()


def setup_scene(w=300, h=400):
    global PEDESTAL_MAT
    scene = abx.reset_scene("statues")
    abx.setup_render(scene, w, h, 20)
    scene.view_settings.view_transform = "Standard"
    abx.sky(scene, top=(0.30, 0.36, 0.48), bottom=(0.62, 0.62, 0.66), strength=0.8)
    sun = abx.sun(energy=2.6)
    d = bp.bl(-0.55, 1.0, 0.85)
    sun.rotation_mode = "QUATERNION"
    sun.rotation_quaternion = (-d).to_track_quat("-Z", "Y")
    PEDESTAL_MAT = abx.material("pedestal", (0.3, 0.29, 0.28), roughness=0.9)
    abx.box("floor", (800, 80, 0.2), bp.bl(150, -1.6, 0), abx.material("floor", (0.11, 0.1, 0.1), roughness=0.95))
    return scene


def write_index(built) -> None:
    out = []
    for sid in STATUES:
        if sid not in built:
            continue
        name, real, desc = META[sid]
        glow = STATUES[sid][2]
        out.append(dict(id=sid, element=STATUES[sid][1], name=name, real=real, description=desc,
                        height=built[sid][2]["height"], glow=glow))
    INDEX.parent.mkdir(parents=True, exist_ok=True)
    INDEX.write_text(json.dumps(out, indent=1) + "\n")


def main(ids=None) -> None:
    scene = setup_scene(360, 480) if ids else setup_scene()
    order = [sid for sid in STATUES if ids is None or sid in ids]
    built = {}
    for i, sid in enumerate(order):
        s, obj, info = build_one(sid)
        slot = i * 18.0
        obj.location = bp.bl(slot, 0, 0)
        stage(slot, 6 if sid == "kyoshi_island" else 5)
        built[sid] = (s, obj, info, slot)
    everything = list(scene.objects)
    if ids is not None:
        entries = [(built[k][1], built[k][3], built[k][2]["height"], k) for k in order]
        render_sheet(entries, abx.PREVIEW_DIR / "statues_test.jpg", scene, everything, close=True, cols=3)
        return
    write_index(built)
    for section in SECTIONS:
        entries = [(b[1], b[3], b[2]["height"], sid) for sid, b in built.items() if STATUES[sid][1] == section and sid != "kyoshi_island"]
        render_sheet(entries, abx.PREVIEW_DIR / f"statues_{section}.jpg", scene, everything)
    ki = built["kyoshi_island"]
    rk = built["roku"]
    extra = [(rk[1], "roku: face and gem, lit", ((rk[3] + 1.1, 6.7, 4.4), (rk[3], 6.45, 0.6), 40), True),
             (rk[1], "roku: face and gem, unlit", ((rk[3] - 1.1, 6.7, 4.4), (rk[3], 6.45, 0.6), 40), False)]
    render_sheet([(ki[1], ki[3], ki[2]["height"], "kyoshi_island")], abx.PREVIEW_DIR / "statues_special.jpg", scene,
                 everything, extra=extra, cols=3)
    for sid, b in built.items():
        print(f"{sid}: {b[2]['verts']} vertices, {b[2]['height']:.2f} blocks, atlas {b[2]['atlas']}, x {b[2]['x']}, z {b[2]['z']}")
    abx.save_blend("statues")


def build() -> None:
    """Every statue, the index, the previews and the .blend (what build_all.py runs)."""
    main()


if __name__ == "__main__":
    main(sys.argv[1:] or None)
