"""The Koizilla, modelled and rigged in Blender (decision 126).

The Avatar merged with the ocean spirit: a giant of glowing water about a hundred blocks tall. An original design (the
show's creature is reference only): a koi's head with barbels, cheek fins and a sail of a crest that runs on down the
back, a deep chest on a narrow waist, long arms ending in webbed three-fingered hands with a thumb, fins along the
forearms, and no legs: below the hips the body is a column of water that flares into a skirt of waves where it meets
the ground or the sea. The avatar floats in the middle of the chest, which glows brightest.

Unlike the other models this one is not a set of frames but a **rig**: one mesh, a skeleton of 20 bones, and for every
vertex the one or two bones that carry it. The game poses the skeleton itself every frame (client/render/KoizillaRig:
the spine bows and twists, each arm reaches for a point with two-bone reach solving, the fingers curl, the jaw opens)
and moves the vertices with the bones, so it can punch at whatever the player looks at, smash the ground where they
look, pick something up and throw it. `solve` and `skin` below are the same sums as the game's, and the preview poses
are made with them, so what the previews show is what the game's rig does.

Model space: y up, z forward, x to the creature's left; 3 units tall (the game scales it to its height in blocks).
Every bone rests unrotated at its head; vertex colours carry the water's colour and opacity (white-blue belly and
chest, deeper blue markings on the head, back and forearms, pale fins, white eyes), and a "flow" value says how much
the surface there ripples (the skirt most, the eyes not at all). Markers name points the game hangs light on (eyes,
the chest's core, the palms, the mouth).

Writes models/rig/koizilla.abr, tools/blender/blend/koizilla.blend and tools/blender/previews/koizilla.jpg.
"""
from __future__ import annotations

import math
import struct
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bpy  # noqa: E402
from mathutils import Vector, noise  # noqa: E402

OUT = abx.ASSETS / "models/rig/koizilla.abr"

# ------------------------------------------------------------------ the skeleton
# name, parent, head (rest position). Keep in step with client/render/KoizillaRig.
SHOULDER = np.array([0.58, 2.12, 0.0])
ELBOW = np.array([0.74, 1.34, 0.0])
WRIST = np.array([0.82, 0.55, 0.06])
KNUCKLE = np.array([0.84, 0.33, 0.08])
FINGERTIP = np.array([0.87, 0.0, 0.12])


def mirror(p):
    return np.array([-p[0], p[1], p[2]])


BONES = [
    ("root", -1, (0.0, 0.0, 0.0)),
    ("hips", 0, (0.0, 1.05, 0.0)),
    ("belly", 1, (0.0, 1.40, 0.0)),
    ("chest", 2, (0.0, 1.78, 0.0)),
    ("neck", 3, (0.0, 2.30, 0.03)),
    ("head", 4, (0.0, 2.45, 0.06)),
    ("jaw", 5, (0.0, 2.50, 0.20)),
    ("upper_l", 3, tuple(SHOULDER)),
    ("fore_l", 7, tuple(ELBOW)),
    ("hand_l", 8, tuple(WRIST)),
    ("fingers_l", 9, tuple(KNUCKLE)),
    ("upper_r", 3, tuple(mirror(SHOULDER))),
    ("fore_r", 11, tuple(mirror(ELBOW))),
    ("hand_r", 12, tuple(mirror(WRIST))),
    ("fingers_r", 13, tuple(mirror(KNUCKLE))),
    ("crest", 5, (0.0, 2.80, -0.05)),
    ("barbel_l", 5, (0.17, 2.47, 0.44)),
    ("barbel_l2", 16, (0.30, 2.24, 0.50)),
    ("barbel_r", 5, (-0.17, 2.47, 0.44)),
    ("barbel_r2", 18, (-0.30, 2.24, 0.50)),
]
B = {name: i for i, (name, _, _) in enumerate(BONES)}
HEAD = {name: np.array(h, dtype=float) for name, _, h in BONES}
L_UPPER = float(np.linalg.norm(ELBOW - SHOULDER))
L_FORE = float(np.linalg.norm(WRIST - ELBOW))
# how far beyond the wrist the middle of the palm lies (where a fist lands and a grip closes)
PALM = 0.2


def smooth(x: float) -> float:
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


def unit(v):
    v = np.asarray(v, dtype=float)
    n = np.linalg.norm(v)
    return v / n if n > 1e-9 else np.array([0.0, 1.0, 0.0])


# ------------------------------------------------------------------ the mesh under construction

class RigMesh:
    def __init__(self):
        self.pos, self.uv, self.col, self.w, self.flow, self.tris = [], [], [], [], [], []

    def vert(self, pos, uv, col, w, flow=0.1) -> int:
        """w: a bone name, or (bone, other bone, weight of the first 0..1)."""
        self.pos.append(tuple(float(c) for c in pos))
        self.uv.append((float(uv[0]), float(uv[1])))
        self.col.append(tuple(int(max(0, min(255, round(c)))) for c in col))
        if isinstance(w, str):
            w = (w, w, 1.0)
        self.w.append((B[w[0]], B[w[1]], float(max(0.0, min(1.0, w[2])))))
        self.flow.append(float(max(0.0, min(1.0, flow))))
        return len(self.pos) - 1

    def tri(self, a, b, c, both=False):
        self.tris.append((a, b, c))
        if both:
            self.tris.append((a, c, b))

    def quad(self, a, b, c, d, both=False):
        self.tri(a, b, c, both)
        self.tri(a, c, d, both)

    def grid(self, rows, wrap=True, both=False):
        """Joins rings of vertex indices (each the same length) into a surface."""
        for r0, r1 in zip(rows, rows[1:]):
            n = len(r0)
            for k in range(n if wrap else n - 1):
                k2 = (k + 1) % n
                self.quad(r0[k], r0[k2], r1[k2], r1[k], both)

    def cap(self, ring, centre, both=False, flip=False):
        for k in range(len(ring)):
            k2 = (k + 1) % len(ring)
            if flip:
                self.tri(ring[k2], ring[k], centre, both)
            else:
                self.tri(ring[k], ring[k2], centre, both)

    def normals(self, pos=None):
        p = np.array(self.pos if pos is None else pos)
        n = np.zeros_like(p)
        for a, b, c in self.tris:
            fn = np.cross(p[b] - p[a], p[c] - p[a])
            n[a] += fn
            n[b] += fn
            n[c] += fn
        ln = np.linalg.norm(n, axis=1, keepdims=True)
        return n / np.maximum(ln, 1e-9)


# colours (r, g, b, a)
WATER = (118, 198, 255, 214)
BRIGHT = (226, 246, 255, 232)
DEEP = (40, 104, 226, 224)
FIN = (150, 232, 255, 150)
FIN_EDGE = (232, 250, 255, 190)
FOAM = (240, 250, 255, 205)
EYE = (255, 255, 255, 255)
MOUTH = (200, 240, 255, 240)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(a[k] + (b[k] - a[k]) * t for k in range(4))


def body_colour(p, back: float, core: float = 0.0, marks: bool = True):
    """The water at a point: brighter towards the chest's core and on the front, with deep-blue markings (patches,
    like a koi's) on whatever faces up or backwards. back: 0 on the front .. 1 on the back or top."""
    c = mix(WATER, BRIGHT, 0.25 + 0.75 * core)
    if marks:
        patch = noise.noise(Vector((p[0] * 2.6, p[1] * 2.0, p[2] * 2.6))) + 0.45 * noise.noise(Vector((p[0] * 6.5 + 3.1, p[1] * 5.0, p[2] * 6.5)))
        k = smooth((patch + 0.1) / 0.2) * smooth((back - 0.25) / 0.35)
        c = mix(c, DEEP, 0.85 * k)
    return c


def spine_weight(y: float):
    """Which bones carry a point of the trunk at height y (they hand over smoothly round each joint)."""
    joints = [("root", "hips", 1.05, 0.2), ("hips", "belly", 1.40, 0.13), ("belly", "chest", 1.78, 0.14), ("chest", "neck", 2.30, 0.07)]
    for low, high, h, half in joints:
        if y < h - half:
            return (low, low, 1.0)
        if y <= h + half:
            return (high, low, smooth((y - (h - half)) / (2 * half)))
    return ("neck", "neck", 1.0)


# ------------------------------------------------------------------ the parts

def trunk(m: RigMesh) -> None:
    """The column of water, the waist, the chest and the neck: one skin from the ground to under the head."""
    # height, half breadth, half depth, how far the middle sits forward
    prof = [(0.0, 0.70, 0.70, 0.0), (0.05, 0.60, 0.60, 0.0), (0.14, 0.47, 0.47, 0.0), (0.3, 0.37, 0.36, 0.0), (0.6, 0.30, 0.29, 0.0),
            (0.9, 0.30, 0.27, 0.0), (1.05, 0.33, 0.27, 0.0), (1.22, 0.37, 0.29, 0.01), (1.40, 0.41, 0.31, 0.02), (1.6, 0.48, 0.34, 0.03),
            (1.78, 0.56, 0.37, 0.03), (1.95, 0.62, 0.38, 0.02), (2.08, 0.62, 0.36, 0.01), (2.18, 0.50, 0.32, 0.01), (2.26, 0.33, 0.25, 0.02),
            (2.33, 0.23, 0.21, 0.03), (2.42, 0.2, 0.19, 0.05)]
    sides = 28
    rows = []
    levels = []
    for (y0, a0, b0, c0), (y1, a1, b1, c1) in zip(prof, prof[1:]):
        steps = max(1, int(round((y1 - y0) / 0.07)))
        for s in range(steps):
            t = s / steps
            levels.append((y0 + (y1 - y0) * t, a0 + (a1 - a0) * smooth(t), b0 + (b1 - b0) * smooth(t), c0 + (c1 - c0) * t))
    levels.append(prof[-1])
    for y, a, b, c in levels:
        ring = []
        skirt = 1.0 - smooth(y / 0.32)  # the skirt of waves at the foot
        for k in range(sides):
            th = 2 * math.pi * k / sides
            lobes = 1.0 + skirt * (0.13 * math.sin(5 * th + 0.6) + 0.06 * math.sin(11 * th))
            x, z = math.sin(th) * a * lobes, math.cos(th) * b * lobes + c
            p = (x, y, z)
            back = 0.5 - 0.5 * math.cos(th)  # th = 0 is the front
            core = math.exp(-((y - 1.82) / 0.42) ** 2) * (1 - back) ** 1.5
            col = body_colour(p, back, core, marks=y > 0.5)
            col = mix(col, FOAM, skirt * 0.8)
            ring.append(m.vert(p, (k / sides * 4, y * 1.6), col, spine_weight(y), flow=0.18 + 0.82 * skirt))
        rows.append(ring)
    m.grid(rows)
    top = m.vert((0, prof[-1][0] + 0.02, prof[-1][3]), (0.5, 4), WATER, "neck")
    m.cap(rows[-1], top)


def head(m: RigMesh) -> None:
    """A koi's head: broad and flat on top, a blunt snout, a lower jaw that swings open, round eyes set high and wide."""
    # along z: centre height, half breadth, half height
    prof = [(-0.30, 2.60, 0.05, 0.05), (-0.24, 2.61, 0.24, 0.24), (-0.10, 2.63, 0.35, 0.32), (0.06, 2.63, 0.39, 0.33), (0.20, 2.61, 0.37, 0.31),
            (0.34, 2.58, 0.31, 0.26), (0.46, 2.55, 0.24, 0.2), (0.55, 2.53, 0.16, 0.13), (0.60, 2.52, 0.07, 0.06)]
    sides = 18
    rows = []
    for z, cy, a, b in prof:
        ring = []
        for k in range(sides):
            th = 2 * math.pi * k / sides  # 0 on top, pi underneath
            up = math.cos(th)
            # flat on top, and cut off flat underneath along the mouth from the cheeks forward
            y = cy + b * (up if up > 0 else up * (0.55 if z > 0.0 else 1.0)) * (0.92 if up > 0.6 else 1.0)
            p = (math.sin(th) * a, y, z)
            back = max(0.5 + 0.5 * up, smooth((-z - 0.05) / 0.2))
            col = body_colour(p, back, 0.25 * (1 - back))
            ring.append(m.vert(p, (k / sides * 3, (z + 0.3) * 2.2), col, "head", flow=0.08))
        rows.append(ring)
    m.grid(rows)
    m.cap(rows[0], m.vert((0, 2.60, -0.32), (0.5, 0), DEEP, "head"), flip=True)
    m.cap(rows[-1], m.vert((0, 2.52, 0.62), (0.5, 2.2), BRIGHT, "head"))

    # the lower jaw: a scoop under the mouth line, hinged at the back of the cheeks
    jrows = []
    jprof = [(0.02, 2.47, 0.30, 0.14), (0.16, 2.46, 0.31, 0.15), (0.30, 2.45, 0.27, 0.13), (0.42, 2.45, 0.21, 0.1), (0.52, 2.45, 0.13, 0.07)]
    for z, cy, a, b in jprof:
        ring = []
        for k in range(11):
            th = math.pi * (0.5 + k / 10)  # from the left edge down round to the right edge
            p = (math.sin(th) * a, cy + math.cos(th) * b, z)
            w = ("jaw", "head", smooth((z - 0.02) / 0.14))
            ring.append(m.vert(p, (k / 10 * 2, z * 2.2), mix(BRIGHT, WATER, 0.4), w, flow=0.08))
        jrows.append(ring)
    m.grid(jrows, wrap=False, both=True)
    chin = m.vert((0, 2.45, 0.56), (1, 1.3), BRIGHT, "jaw")
    for k in range(10):
        m.tri(jrows[-1][k], jrows[-1][k + 1], chin, both=True)
    # the mouth's floor: it glows when the jaw drops
    floor = [m.vert((x, 2.455, z), (0.5, 0.5), MOUTH, "jaw", flow=0.0) for x, z in ((-0.24, 0.06), (0.24, 0.06), (0.16, 0.44), (-0.16, 0.44))]
    m.quad(*floor, both=True)

    # the eyes
    for s in (1, -1):
        centre = np.array([s * 0.285, 2.74, 0.17])
        rings = []
        for i in range(1, 5):
            lat = math.pi * i / 5
            ring = []
            for k in range(8):
                lon = 2 * math.pi * k / 8
                d = np.array([math.sin(lat) * math.cos(lon), math.cos(lat), math.sin(lat) * math.sin(lon)])
                ring.append(m.vert(centre + d * 0.085, (0.1, 0.1), EYE, "head", flow=0.0))
            rings.append(ring)
        m.grid(rings)
        m.cap(rings[0], m.vert(centre + np.array([0, 0.085, 0]), (0.1, 0.1), EYE, "head", flow=0.0), flip=True)
        m.cap(rings[-1], m.vert(centre - np.array([0, 0.085, 0]), (0.1, 0.1), EYE, "head", flow=0.0))


def fin(m: RigMesh, points, weights, col=FIN, edge=FIN_EDGE, flow=0.6) -> None:
    """A thin fin: a fan of triangles between a row of root points and a row of tip points (seen from both sides)."""
    roots, tips = points
    a = [m.vert(p, (0.75, i / max(1, len(roots) - 1)), col, w, flow * 0.3) for i, (p, w) in enumerate(zip(roots, weights[0]))]
    b = [m.vert(p, (0.95, i / max(1, len(tips) - 1)), edge, w, flow) for i, (p, w) in enumerate(zip(tips, weights[1]))]
    for i in range(len(a) - 1):
        m.quad(a[i], a[i + 1], b[i + 1], b[i], both=True)


def crest(m: RigMesh) -> None:
    """The sail: from the brow over the top of the head and on down the back to the waist, tallest behind the head."""
    # the back's midline: (y, z of the skin there)
    line = [(2.86, 0.30), (2.93, 0.16), (2.95, 0.0), (2.91, -0.16), (2.80, -0.28), (2.62, -0.33), (2.42, -0.24), (2.24, -0.31), (2.05, -0.37),
            (1.85, -0.34), (1.62, -0.31), (1.42, -0.28), (1.22, -0.27)]
    high = [0.05, 0.18, 0.3, 0.4, 0.44, 0.36, 0.22, 0.3, 0.36, 0.3, 0.22, 0.14, 0.03]
    roots, tips, wr, wt = [], [], [], []
    for i, ((y, z), h) in enumerate(zip(line, high)):
        on_head = i <= 5
        # the fin stands out from the skin: up on the head, backwards down the back
        out = unit((0, 1.0, -0.25)) if i <= 2 else unit((0, 0.55, -0.85)) if on_head else unit((0, 0.25, -1.0))
        ray = 1.0 + 0.22 * math.sin(i * 2.4)  # the rays make the edge ragged
        roots.append((0, y - (0.03 if on_head else 0), z + (0.0 if on_head else 0.02)))
        tips.append(tuple(np.array([0, y, z]) + out * h * ray))
        wr.append("head" if on_head else spine_weight(y))
        wt.append(("crest", "head", 0.75) if on_head else spine_weight(y))
    fin(m, (roots, tips), (wr, wt))


def cheek_fins(m: RigMesh) -> None:
    """A fan of a fin behind each cheek, like a gill cover flared."""
    for s in (1, -1):
        roots, tips = [], []
        for i in range(6):
            a = math.radians(-50 + i * 25)
            roots.append((s * 0.34, 2.60 + 0.1 * math.sin(a), -0.08 - 0.03 * i * 0.2))
            reach = 0.3 + 0.12 * math.sin(i * 1.3 + 0.5)
            tips.append((s * (0.36 + reach * 0.75), 2.60 + reach * math.sin(a) * 0.9, -0.12 - reach * 0.55))
        fin(m, (roots, tips), (["head"] * 6, [("crest", "head", 0.35)] * 6))


def barbels(m: RigMesh) -> None:
    """Two long whiskers from the corners of the mouth."""
    for s, side in ((1, "l"), (-1, "r")):
        a, b, tip = HEAD["barbel_" + side], HEAD["barbel_" + side + "2"], np.array([s * 0.36, 1.93, 0.47])
        rows = []
        segs = 9
        for i in range(segs):
            t = i / (segs - 1)
            p = a + (b - a) * (t * 2) if t <= 0.5 else b + (tip - b) * ((t - 0.5) * 2)
            p = p + np.array([s * 0.05 * math.sin(math.pi * t), 0, 0.03 * math.sin(math.pi * t)])
            r = 0.03 * (1 - t) + 0.007
            w = ("barbel_" + side, "head", smooth(t * 5)) if t < 0.45 else ("barbel_" + side + "2", "barbel_" + side, smooth((t - 0.45) * 4))
            ring = [m.vert(p + np.array([math.cos(2 * math.pi * k / 5) * r, 0, math.sin(2 * math.pi * k / 5) * r]), (0.3 + k * 0.02, t), mix(BRIGHT, FIN, t), w, 0.3)
                    for k in range(5)]
            rows.append(ring)
        m.grid(rows)
        m.cap(rows[-1], m.vert(tip + np.array([0, -0.04, 0]), (0.3, 1), FIN_EDGE, "barbel_" + side + "2", 0.5))


def frame(direction, pole):
    """Three axes for a ring round a limb: the limb's direction, the pole's side of it, and across."""
    x = unit(direction)
    y = pole - x * np.dot(pole, x)
    y = unit(y)
    return x, y, np.cross(x, y)


def arm(m: RigMesh, s: int) -> None:
    """A long arm: a heavy shoulder, a forearm that swells towards the wrist, a fin along the outside of the forearm."""
    side = "l" if s > 0 else "r"
    sh, el, wr = (SHOULDER, ELBOW, WRIST) if s > 0 else (mirror(SHOULDER), mirror(ELBOW), mirror(WRIST))
    upper, fore, hand = "upper_" + side, "fore_" + side, "hand_" + side
    sides = 12
    rows = []
    stations = []
    for i in range(9):
        t = i / 8
        r = 0.225 - 0.06 * t + 0.035 * math.sin(math.pi * min(1.0, t * 2.2))
        w = ("chest", upper, 0.5 * (1 - smooth(t / 0.18))) if t < 0.18 else (fore, upper, 0.5 * smooth((t - 0.8) / 0.2)) if t > 0.8 else upper
        stations.append((sh + (el - sh) * t, el - sh, r, w, t * 1.6))
    for i in range(1, 9):
        t = i / 8
        r = 0.165 + 0.045 * math.sin(math.pi * t ** 0.8) - 0.04 * t
        w = (upper, fore, 0.5 * (1 - smooth(t / 0.2))) if t < 0.2 else (hand, fore, 0.5 * smooth((t - 0.82) / 0.18)) if t > 0.82 else fore
        stations.append((el + (wr - el) * t, wr - el, r, w, 1.6 + t * 1.6))
    for centre, direction, r, w, v in stations:
        _, y, z = frame(direction, np.array([0.0, 0.0, -1.0]))
        ring = []
        for k in range(sides):
            th = 2 * math.pi * k / sides
            p = centre + (y * math.cos(th) + z * math.sin(th)) * r
            back = 0.5 + 0.5 * math.cos(th)  # the pole (the back of the arm) is th = 0
            ring.append(m.vert(p, (k / sides * 2, v), body_colour(p, back * 0.9, 0.05), w, flow=0.12))
        rows.append(ring)
    m.grid(rows)
    m.cap(rows[0], m.vert(sh + (sh - el) * 0.1, (0.5, 0), WATER, ("chest", upper, 0.5)), flip=True)
    # the forearm's fin
    roots, tips = [], []
    for i in range(6):
        t = 0.08 + 0.8 * i / 5
        p = el + (wr - el) * t
        out = unit(np.array([s * 0.75, 0.0, -0.65]))
        roots.append(tuple(p + out * 0.1))
        tips.append(tuple(p + out * (0.12 + 0.24 * math.sin(math.pi * (0.25 + 0.7 * i / 5))) + np.array([0, 0.06, 0])))
    fin(m, (roots, tips), ([fore] * 6, [fore] * 6))

    # the hand: a broad palm whose back faces out, three long fingers and a thumb, webbed
    fingers = "fingers_" + side
    kn = KNUCKLE if s > 0 else mirror(KNUCKLE)
    tip = FINGERTIP if s > 0 else mirror(FINGERTIP)
    down = unit(kn - wr)
    out = np.array([float(s), 0.0, 0.0])
    fwd = unit(np.cross(out, down)) * s  # towards the creature's front
    prows = []
    for i, (t, half, thick) in enumerate(((0.0, 0.13, 0.11), (0.4, 0.2, 0.095), (0.8, 0.23, 0.085), (1.0, 0.225, 0.075))):
        c = wr + (kn - wr) * t
        ring = []
        for k in range(10):
            th = 2 * math.pi * k / 10
            p = c + fwd * math.cos(th) * half + out * math.sin(th) * thick
            ring.append(m.vert(p, (k / 10, 3.2 + t * 0.4), body_colour(p, 0.5 + 0.5 * math.sin(th), 0.1), hand, flow=0.1))
        prows.append(ring)
    m.grid(prows)
    m.cap(prows[-1], m.vert(kn + down * 0.02, (0.5, 3.7), BRIGHT, hand))
    ends = []
    for f, off in enumerate((-0.16, 0.0, 0.16)):
        base = kn + fwd * off
        end = tip + fwd * off * 1.8 + (np.array([0, 0.06, 0]) if f != 1 else np.zeros(3))
        rows = []
        for i in range(5):
            t = i / 4
            c = base + (end - base) * t
            r = 0.068 * (1 - t) + 0.014
            w = (fingers, hand, smooth(t * 3)) if i == 0 else fingers
            rows.append([m.vert(c + fwd * math.cos(2 * math.pi * k / 6) * r + out * math.sin(2 * math.pi * k / 6) * r * 0.85, (0.2 + f * 0.2, 3.7 + t),
                                mix(WATER, BRIGHT, 0.3 + 0.6 * t), w, flow=0.1) for k in range(6)])
        m.grid(rows)
        m.cap(rows[-1], m.vert(end + down * 0.04, (0.3, 4.8), EYE, fingers, flow=0.0))
        ends.append((base, end))
    # webs between the fingers
    for (b0, e0), (b1, e1) in zip(ends, ends[1:]):
        q = [m.vert(b0, (0.8, 0.1), FIN, hand, 0.3), m.vert(b1, (0.8, 0.3), FIN, hand, 0.3),
             m.vert(b1 + (e1 - b1) * 0.72, (0.95, 0.3), FIN_EDGE, fingers, 0.6), m.vert(b0 + (e0 - b0) * 0.72, (0.95, 0.1), FIN_EDGE, fingers, 0.6)]
        m.quad(*q, both=True)
    # the thumb, off the front edge of the palm
    tb = wr + (kn - wr) * 0.45 + fwd * 0.2
    te = tb + fwd * 0.17 + down * 0.2
    rows = []
    for i in range(4):
        t = i / 3
        c = tb + (te - tb) * t
        r = 0.06 * (1 - t) + 0.014
        rows.append([m.vert(c + down * math.cos(2 * math.pi * k / 6) * r + out * math.sin(2 * math.pi * k / 6) * r, (0.9, 3.7 + t * 0.6), mix(WATER, BRIGHT, 0.4),
                            (hand, fingers, 1.0 - 0.5 * t), flow=0.1) for k in range(6)])
    m.grid(rows)
    m.cap(rows[-1], m.vert(te + (te - tb) * 0.25, (0.9, 4.4), EYE, (hand, fingers, 0.5), flow=0.0))


MARKERS = [
    ("eye_l", "head", (0.285, 2.74, 0.2)), ("eye_r", "head", (-0.285, 2.74, 0.2)), ("core", "chest", (0.0, 1.86, 0.04)),
    ("palm_l", "hand_l", tuple(WRIST + unit(KNUCKLE - WRIST) * PALM)), ("palm_r", "hand_r", tuple(mirror(WRIST + unit(KNUCKLE - WRIST) * PALM))),
    ("mouth", "jaw", (0.0, 2.47, 0.36)), ("crown", "head", (0.0, 2.95, 0.0)),
]


def build_mesh() -> RigMesh:
    m = RigMesh()
    trunk(m)
    head(m)
    crest(m)
    cheek_fins(m)
    barbels(m)
    arm(m, 1)
    arm(m, -1)
    return m


def write_abr(m: RigMesh, path: Path) -> None:
    """A rigged mesh (big-endian): bones, markers, then per vertex a position, a normal, a UV, a colour, two bones, the
    first bone's weight and the flow, then the triangles. Read by client/render/model/RigAsset."""
    def utf(s: str) -> bytes:
        b = s.encode("ascii")
        return struct.pack(">H", len(b)) + b

    out = bytearray(b"ABR1")
    out += struct.pack(">i", len(BONES))
    for name, parent, h in BONES:
        out += utf(name) + struct.pack(">hfff", parent, *h)
    out += struct.pack(">i", len(MARKERS))
    for name, bone, p in MARKERS:
        out += utf(name) + struct.pack(">hfff", B[bone], *p)
    nrm = m.normals()
    assert len(m.pos) < 65536
    out += struct.pack(">ii", len(m.pos), len(m.tris))
    for i, p in enumerate(m.pos):
        r, g, b, a = m.col[i]
        b0, b1, w0 = m.w[i]
        n = [max(-127, min(127, round(c * 127))) for c in nrm[i]]
        out += struct.pack(">fffbbbffIBBBB", *p, *n, *m.uv[i], (a << 24) | (r << 16) | (g << 8) | b, b0, b1, round(w0 * 255), round(m.flow[i] * 255))
    for t in m.tris:
        out += struct.pack(">HHH", *t)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(bytes(out))
    print(f"{path.name}: {len(BONES)} bones, {len(m.pos)} vertices, {len(m.tris)} triangles, {len(out) // 1024} KB")


# ------------------------------------------------------------------ posing (the same sums as client/render/KoizillaRig)

def rot_x(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]], dtype=float)


def rot_y(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]], dtype=float)


def rot_z(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]], dtype=float)


def mat(rot, at):
    m = np.eye(4)
    m[:3, :3] = rot
    m[:3, 3] = at
    return m


def basis(direction, pole):
    x, y, z = frame(direction, np.asarray(pole, dtype=float))
    return np.stack([x, y, z], axis=1)


REST_POLE = np.array([0.0, 0.0, -1.0])  # at rest the elbows point backwards


def default_arm(s: int) -> dict:
    """An arm hanging loose: a little forward, the elbow out and back, the fingers half curled."""
    return {"target": np.array([s * 0.86, 0.72, 0.2]), "pole": np.array([s * 0.5, -0.1, -1.0]), "hand": np.array([s * 0.05, -1.0, 0.25]),
            "back": np.array([float(s), 0.0, 0.0]), "curl": 0.35}


def solve(pose: dict | None = None) -> list:
    """The world matrix of every bone for a pose: sink, bow, twist, side (the trunk), head_yaw, head_pitch, jaw, and per
    arm (+1 left, -1 right) the wrist's target, the elbow's pole, the hand's direction, where its back faces and how far
    the fingers curl."""
    pose = pose or {}
    g = lambda k, d=0.0: pose.get(k, d)  # noqa: E731
    bow, twist, side = g("bow"), g("twist"), g("side")
    ms = [None] * len(BONES)
    ms[B["root"]] = mat(np.eye(3), np.array([0.0, -g("sink"), 0.0]))

    def child(name, rot):
        parent = BONES[B[name]][1]
        local = mat(rot, HEAD[name] - HEAD[BONES[parent][0]])
        ms[B[name]] = ms[parent] @ local

    child("hips", rot_x(bow * 0.5))
    child("belly", rot_y(twist * 0.4) @ rot_x(bow * 0.3))
    child("chest", rot_y(twist * 0.6) @ rot_x(bow * 0.2) @ rot_z(side))
    child("neck", rot_x(-bow * 0.55 + g("head_pitch") * 0.4))
    child("head", rot_y(g("head_yaw")) @ rot_x(g("head_pitch") * 0.6))
    child("jaw", rot_x(g("jaw")))
    sway = g("sway")
    child("crest", rot_z(0.12 * sway))
    for sd, sgn in (("l", 1), ("r", -1)):
        child("barbel_" + sd, rot_z(sgn * 0.15 * sway) @ rot_x(0.1 * sway))
        child("barbel_" + sd + "2", rot_z(sgn * 0.25 * sway) @ rot_x(-0.2 * sway))
    for sd, sgn in (("l", 1), ("r", -1)):
        a = pose.get("arm_" + sd) or default_arm(sgn)
        sh0, el0, wr0, kn0 = HEAD["upper_" + sd], HEAD["fore_" + sd], HEAD["hand_" + sd], HEAD["fingers_" + sd]
        shoulder = (ms[B["chest"]] @ np.append(sh0 - HEAD["chest"], 1.0))[:3]
        to = np.asarray(a["target"], dtype=float) - shoulder
        dist = min(max(np.linalg.norm(to), 0.25), L_UPPER + L_FORE - 0.01)
        d = unit(to)
        wrist = shoulder + d * dist
        cosa = (L_UPPER ** 2 + dist ** 2 - L_FORE ** 2) / (2 * L_UPPER * dist)
        ang = math.acos(max(-1.0, min(1.0, cosa)))
        pole = np.asarray(a["pole"], dtype=float)
        perp = unit(pole - d * np.dot(pole, d))
        elbow = shoulder + d * (L_UPPER * math.cos(ang)) + perp * (L_UPPER * math.sin(ang))
        ru = basis(elbow - shoulder, perp) @ basis(el0 - sh0, REST_POLE).T
        rf = basis(wrist - elbow, perp) @ basis(wr0 - el0, REST_POLE).T
        rh = basis(a["hand"], a["back"]) @ basis(kn0 - wr0, np.array([float(sgn), 0.0, 0.0])).T
        ms[B["upper_" + sd]] = mat(ru, shoulder)
        ms[B["fore_" + sd]] = mat(rf, elbow)
        ms[B["hand_" + sd]] = mat(rh, wrist)
        ms[B["fingers_" + sd]] = ms[B["hand_" + sd]] @ mat(rot_z(-sgn * a.get("curl", 0.0)), kn0 - wr0)
    return ms


def skin(m: RigMesh, ms: list) -> np.ndarray:
    """Every vertex moved by its bones."""
    sk = [ms[i] @ mat(np.eye(3), -HEAD[name]) for i, (name, _, _) in enumerate(BONES)]
    out = np.zeros((len(m.pos), 3))
    for i, p in enumerate(m.pos):
        b0, b1, w0 = m.w[i]
        v = np.append(p, 1.0)
        out[i] = (sk[b0] @ v)[:3] * w0 + (sk[b1] @ v)[:3] * (1 - w0)
    return out


def reach_pose(target, s: int, strike: np.ndarray | None = None) -> dict:
    """A pose whose arm on side s puts its palm on a point: the trunk bows and turns as far as the reach needs."""
    target = np.asarray(target, dtype=float)
    pose = {}
    for bow in np.linspace(0.0, math.radians(64), 33):
        pose = {"bow": float(bow), "twist": float(np.clip(math.atan2(target[0], max(0.2, target[2])) * 0.7, -0.7, 0.7))}
        shoulder = (solve(pose)[B["chest"]] @ np.append(HEAD["upper_l" if s > 0 else "upper_r"] - HEAD["chest"], 1.0))[:3]
        if np.linalg.norm(target - shoulder) <= L_UPPER + L_FORE + PALM - 0.06:
            break
    hand = unit(target - shoulder) if strike is None else unit(strike)
    pose["arm_l" if s > 0 else "arm_r"] = {"target": target - hand * PALM, "pole": np.array([s * 1.0, 0.3, -0.6]), "hand": hand,
                                           "back": np.array([0.0, 1.0, -0.2]), "curl": 1.5}
    return pose


# ------------------------------------------------------------------ previews

def to_blender(m: RigMesh, name: str, pos) -> bpy.types.Object:
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata([(-x, z, y) for x, y, z in pos], [], [list(t) for t in m.tris])
    col = mesh.color_attributes.new("Col", "FLOAT_COLOR", "POINT")
    for i, (r, g, b, a) in enumerate(m.col):
        col.data[i].color = ((r / 255) ** 2.2, (g / 255) ** 2.2, (b / 255) ** 2.2, a / 255)
    for p in mesh.polygons:
        p.use_smooth = True
    obj = abx.link(bpy.data.objects.new(name, mesh))
    mat_ = bpy.data.materials.get("koizilla_water")
    if mat_ is None:
        mat_ = bpy.data.materials.new("koizilla_water")
        mat_.use_nodes = True
        nt = mat_.node_tree
        nt.nodes.clear()
        out = nt.nodes.new("ShaderNodeOutputMaterial")
        attr = nt.nodes.new("ShaderNodeVertexColor")
        attr.layer_name = "Col"
        emit = nt.nodes.new("ShaderNodeEmission")
        emit.inputs["Strength"].default_value = 0.85
        glossy = nt.nodes.new("ShaderNodeBsdfGlossy")
        glossy.inputs["Roughness"].default_value = 0.15
        add = nt.nodes.new("ShaderNodeAddShader")
        transp = nt.nodes.new("ShaderNodeBsdfTransparent")
        mixn = nt.nodes.new("ShaderNodeMixShader")
        scale = nt.nodes.new("ShaderNodeMath")
        scale.operation = "MULTIPLY"
        scale.inputs[1].default_value = 0.8
        nt.links.new(attr.outputs["Color"], emit.inputs["Color"])
        nt.links.new(emit.outputs[0], add.inputs[0])
        nt.links.new(glossy.outputs[0], add.inputs[1])
        nt.links.new(attr.outputs["Alpha"], scale.inputs[0])
        nt.links.new(scale.outputs[0], mixn.inputs["Fac"])
        nt.links.new(transp.outputs[0], mixn.inputs[1])
        nt.links.new(add.outputs[0], mixn.inputs[2])
        nt.links.new(mixn.outputs[0], out.inputs[0])
    mesh.materials.append(mat_)
    return obj


def build() -> None:
    m = build_mesh()
    write_abr(m, OUT)

    scene = abx.reset_scene("koizilla")
    abx.setup_render(scene, 420, 520, 20)
    abx.sky(scene, top=(0.02, 0.04, 0.1), bottom=(0.08, 0.12, 0.2), strength=0.5)
    abx.sun(rotation=(0.9, 0.2, 2.3), energy=1.5)
    # the ground, with trees six blocks tall and the avatar in the chest for scale (the model is 3 units = 100 blocks)
    unit_block = 3.0 / 100.0
    abx.box("ground", (40, 40, 0.2), (0, 0, -0.1), abx.material("sand", (0.16, 0.2, 0.16)))
    for i in range(9):
        a = i * 0.7 + 0.3
        d = 1.2 + 0.25 * (i % 3)
        abx.box(f"tree{i}", (5 * unit_block, 5 * unit_block, 7 * unit_block), (math.cos(a) * d, math.sin(a) * d + 0.3, 3.5 * unit_block),
                abx.material(f"leaf{i}", (0.1, 0.3, 0.1)))
    avatar = abx.box("avatar", (0.6 * unit_block, 0.3 * unit_block, 1.8 * unit_block), (0, 0.0, 1.86), abx.material("avatar", (1.0, 0.75, 0.4), emission=4.0))
    cam_data = bpy.data.cameras.new("cam")
    cam_data.lens = 35
    cam = abx.link(bpy.data.objects.new("cam", cam_data))

    left, right = np.array([0.55, 1.75, 1.5]), np.array([-0.55, 1.75, 1.5])
    poses = {
        "at rest": ({}, ((0.0, 6.3, 1.7), (0, 0, 1.55))),
        "at rest, from its left": ({}, ((6.0, 1.6, 1.8), (0, 0, 1.55))),
        "at rest, from behind": ({}, ((2.4, -5.6, 2.3), (0, 0, 1.55))),
        "a punch with the right": ({**reach_pose(right + np.array([0.1, 0.1, 0.25]), -1, np.array([0.0, 0.0, 1.0])), "jaw": 0.5,
                                    "arm_l": {"target": np.array([0.7, 1.5, 0.35]), "pole": np.array([1.0, -0.3, -0.8]), "hand": np.array([0.0, 0.6, 1.0]),
                                              "back": np.array([1.0, 0.3, 0.0]), "curl": 1.5}}, ((3.6, 5.0, 1.9), (0, 0.4, 1.6))),
        "both fists into the ground": (None, ((4.3, 4.6, 1.3), (0, 0.9, 0.9))),
        "arms raised (the domain)": ({"bow": -0.12, "jaw": 0.7, "head_pitch": -0.35,
                                      "arm_l": {"target": np.array([1.25, 3.0, 0.15]), "pole": np.array([1.0, -0.6, -0.5]), "hand": np.array([0.3, 1.0, 0.1]),
                                                "back": np.array([0.0, 0.0, -1.0]), "curl": 0.1},
                                      "arm_r": {"target": np.array([-1.25, 3.0, 0.15]), "pole": np.array([-1.0, -0.6, -0.5]), "hand": np.array([-0.3, 1.0, 0.1]),
                                                "back": np.array([0.0, 0.0, -1.0]), "curl": 0.1}}, ((0.6, 6.6, 1.4), (0, 0, 1.85))),
        "holding a piece of the ground": ({"bow": 0.1, "arm_r": {"target": np.array([-0.3, 1.55, 0.95]), "pole": np.array([-1.0, -0.5, -0.4]),
                                                                  "hand": np.array([0.3, 0.2, 1.0]), "back": np.array([0.0, -1.0, 0.0]), "curl": 0.9}},
                                          ((-3.4, 5.2, 1.9), (0, 0.3, 1.5))),
        "the face": ({"jaw": 0.55}, ((1.1, 2.4, 2.75), (0, 0.1, 2.6))),
    }
    smash = reach_pose(np.array([0.5, 0.0, 1.45]), 1, np.array([0.0, -1.0, 0.25]))
    other = reach_pose(np.array([-0.5, 0.0, 1.45]), -1, np.array([0.0, -1.0, 0.25]))
    smash["arm_r"] = other["arm_r"]
    smash["twist"] = 0.0
    smash["jaw"] = 0.6
    poses["both fists into the ground"] = (smash, poses["both fists into the ground"][1])

    images, labels, objs = [], [], []
    for n, (label, (pose, (at, target))) in enumerate(poses.items()):
        ms = solve(pose)
        obj = to_blender(m, f"koizilla_{n}", skin(m, ms))
        objs.append(obj)
        for o in objs:
            o.hide_render = o is not obj
        chest = ms[B["chest"]] @ np.array([0.0, 0.08, 0.04, 1.0])
        avatar.location = (-chest[0], chest[2], chest[1])
        cam.location = at
        abx.look_at(cam, Vector(target))
        images.append(abx.render(scene, abx.PREVIEW_DIR / "koizilla" / f"{n:02d}.png", cam))
        labels.append(label)
    abx.contact_sheet(images, 4, abx.PREVIEW_DIR / "koizilla.jpg", labels)
    for p in images:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "koizilla").rmdir()
    for o in objs:
        o.hide_render = o is not objs[0]
        o.hide_viewport = o is not objs[0]
    abx.save_blend("koizilla")


if __name__ == "__main__":
    build()
