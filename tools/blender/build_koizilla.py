"""The Koizilla, modelled, rigged and painted (decisions 126, 127).

The Avatar merged with the ocean spirit La: a giant of glowing water about a hundred blocks tall. Round 19 (decision 127)
remodelled it after the owner's reference pictures (visual reference only: the design is our own). A broad koi head sunk
between hunched shoulders, with no neck; an angry brow, slanted white eyes in a dark mask, a diamond on the forehead,
white whiskers sweeping from the upper lip and hanging down like a moustache, a crest of flame-like spikes and a ridge
of fins down the hump of the back; long heavy arms dripping water, three-fingered clawed hands with webbing and a
thumb; light-blue skin covered in darker spots; a hollow in the chest where the avatar floats behind a skin of water;
and below the waist a column of water that breaks into a skirt of curling waves.

How it is made:
- **Shape** (`koizilla_shape.py`): signed-distance primitives blended with a smooth minimum, meshed with marching
  cubes (the hands on a finer grid of their own) and simplified with quadric decimation (pyfqmr). The whiskers, the
  skirt of waves and the skin over the chest's hollow are built directly.
- **Skinning**: up to four bones per vertex, from how near each primitive's surface is, so joints blend smoothly.
- **Texture**: the opaque parts are unwrapped into one atlas (xatlas) and painted texel by texel from the 3D position:
  the spots are cellular noise, the face's markings are drawn in the plane of the face. A second texture, the glow map,
  holds what shines (the eyes, the markings, the whiskers, the crest's edges, the claws, the chest's swirl) and the
  game adds it on top as light.

Unlike the other models this one is a **rig**: one mesh and a skeleton the game poses every frame (client/render/
KoizillaRig, the same sums as `solve` here), so it can punch at whatever the player looks at. Model space: y up, z
forward, +x the giant's left; 3 units tall.

Writes models/rig/koizilla.abr (gzip: "ABR2"), textures/entity/koizilla/{body,glow,core,caustics,rim}.png,
tools/blender/blend/koizilla.blend and tools/blender/previews/koizilla.jpg.
"""
from __future__ import annotations

import gzip
import math
import struct
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
import koizilla_shape as ks  # noqa: E402
from koizilla_shape import B, BONES, HEAD, unit, rot_x, rot_y, rot_z, rot_axis  # noqa: E402

import bpy  # noqa: E402
import pyfqmr  # noqa: E402
import xatlas  # noqa: E402
from mathutils import Vector  # noqa: E402
from PIL import Image  # noqa: E402
from scipy import ndimage  # noqa: E402
from scipy.sparse import coo_matrix  # noqa: E402
from scipy.sparse.csgraph import connected_components  # noqa: E402
from skimage.measure import marching_cubes  # noqa: E402

OUT = abx.ASSETS / "models/rig/koizilla.abr"
TEX = abx.ASSETS / "textures/entity/koizilla"
SIZE = 1024
RNG = np.random.default_rng(127)


def ss(a, b, x):
    """Smoothstep from a (0) to b (1); a may be greater than b."""
    t = np.clip((np.asarray(x, dtype=float) - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


# ------------------------------------------------------------------ meshes

class Part:
    """A piece of the model: vertices, triangles, normals, skinning, tags (what each vertex is), flow (how much its
    surface ripples), and for the translucent pieces their own UVs and colours."""

    def __init__(self, name, V, F, N, bones, wts, tags, flow, opaque=True, uv=None, col=None):
        self.name = name
        self.V, self.F, self.N = np.asarray(V, float), np.asarray(F, np.int64), np.asarray(N, float)
        self.bones, self.wts = np.asarray(bones, np.int32), np.asarray(wts, float)
        self.tags = np.asarray(tags, dtype=object)
        self.flow = np.asarray(flow, float)
        self.opaque = opaque
        self.uv = uv
        self.col = col


def vertex_normals(V, F):
    fn = np.cross(V[F[:, 1]] - V[F[:, 0]], V[F[:, 2]] - V[F[:, 0]])
    N = np.zeros_like(V)
    for k in range(3):
        np.add.at(N, F[:, k], fn)
    return N / np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-12)


def keep_big(V, F, frac=0.004):
    """Drops loose fragments (marching cubes leaves specks where two shapes almost touch)."""
    n = len(V)
    rows = np.concatenate([F[:, 0], F[:, 1], F[:, 2]])
    cols = np.concatenate([F[:, 1], F[:, 2], F[:, 0]])
    g = coo_matrix((np.ones(len(rows)), (rows, cols)), shape=(n, n))
    _, lab = connected_components(g, directed=False)
    face_lab = lab[F[:, 0]]
    counts = np.bincount(face_lab)
    F = F[counts[face_lab] >= frac * len(F)]
    used = np.unique(F)
    remap = -np.ones(n, np.int64)
    remap[used] = np.arange(len(used))
    return V[used], remap[F]


def simplify(V, F, target):
    s = pyfqmr.Simplify()
    s.setMesh(V.astype(np.float64), F.astype(np.int32))
    s.simplify_mesh(target_count=int(target), aggressiveness=5, preserve_border=True, verbose=False, max_iterations=200)
    v, f, _ = s.getMesh()
    return np.asarray(v, float), np.asarray(f, np.int64)


def mesh_sdf(name, prims, subs, lo, hi, h, target, extra=None):
    vol, origin = ks.grid_sdf(prims, subs, lo, hi, h)
    V, F, _, _ = marching_cubes(vol, level=0.0, spacing=(h, h, h), gradient_direction="ascent")
    V = V + origin
    F = F[:, [0, 2, 1]].astype(np.int64)  # outward (counter-clockwise seen from outside)
    V, F = keep_big(V, F)
    raw = len(F)
    V, F = simplify(V, F, target)
    N = vertex_normals(V, F)
    bones, wts, tags, flow = ks.weights(prims, subs, V, extra)
    print(f"  {name}: {raw} -> {len(F)} triangles, {len(V)} vertices")
    return Part(name, V, F, N, bones, wts, tags, flow)


def mirror_part(p: Part, name: str) -> Part:
    """The other side's copy of a part: x mirrored, winding flipped, _l bones swapped for _r."""
    swap = np.arange(len(BONES))
    for i, (nm, _, _) in enumerate(BONES):
        if nm.endswith("_l"):
            swap[i] = B[nm[:-2] + "_r"]
        elif nm.endswith("_r"):
            swap[i] = B[nm[:-2] + "_l"]
        elif nm[-3:-1] == "_l" and nm[-1].isdigit():
            swap[i] = B[nm[:-3] + "_r" + nm[-1]]
        elif nm[-3:-1] == "_r" and nm[-1].isdigit():
            swap[i] = B[nm[:-3] + "_l" + nm[-1]]
    m = np.array([-1.0, 1.0, 1.0])
    return Part(name, p.V * m, p.F[:, [0, 2, 1]], p.N * m, swap[p.bones], p.wts, p.tags, p.flow, p.opaque,
                None if p.uv is None else p.uv.copy(), None if p.col is None else p.col.copy())


def catmull(points, n):
    """n points along a Catmull-Rom spline through points (ends repeated)."""
    P = np.vstack([points[0], points, points[-1]])
    out = []
    segs = len(points) - 1
    for i in range(n):
        u = i / (n - 1) * segs
        k = min(int(u), segs - 1)
        t = u - k
        p0, p1, p2, p3 = P[k], P[k + 1], P[k + 2], P[k + 3]
        out.append(0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t ** 3))
    return np.array(out)


def tube(name, path, radius, sides, bone_at, tag, flow=0.0) -> Part:
    """A closed tapering tube along path; radius(t) and bone_at(t) -> [(bone, weight)] for t from 0 to 1."""
    n = len(path)
    V, N, bones, wts = [], [], [], []
    tang = np.gradient(path, axis=0)
    ref = np.array([0.0, 0.0, 1.0])
    for i in range(n):
        t = i / (n - 1)
        x = unit(tang[i])
        side = unit(np.cross(x, ref)) if abs(x @ ref) < 0.95 else unit(np.cross(x, [1.0, 0.0, 0.0]))
        up = np.cross(side, x)
        r = radius(t)
        bw = bone_at(t)
        for j in range(sides):
            a = 2 * math.pi * j / sides
            nrm = side * math.cos(a) + up * math.sin(a)
            V.append(path[i] + nrm * r)
            N.append(nrm)
            bones.append([b for b, _ in bw] + [0] * (4 - len(bw)))
            wts.append([w for _, w in bw] + [0.0] * (4 - len(bw)))
    F = []
    for i in range(n - 1):
        for j in range(sides):
            a, b = i * sides + j, i * sides + (j + 1) % sides
            c, d = a + sides, b + sides
            F += [(a, c, b), (b, c, d)]
    # caps: the root closed, the tip drawn to a point
    for end, base in ((0, 0), (n - 1, (n - 1) * sides)):
        ci = len(V)
        V.append(path[end])
        N.append(-unit(tang[0]) if end == 0 else unit(tang[-1]))
        bw = bone_at(0.0 if end == 0 else 1.0)
        bones.append([b for b, _ in bw] + [0] * (4 - len(bw)))
        wts.append([w for _, w in bw] + [0.0] * (4 - len(bw)))
        for j in range(sides):
            a, b = base + j, base + (j + 1) % sides
            F.append((ci, b, a) if end == 0 else (ci, a, b))
    V, F = np.array(V), np.array(F)
    # the tube's winding: outward like the rest (the side faces checked against their own ring's centre)
    side_faces = F[: (n - 1) * sides * 2]
    fn = np.cross(V[side_faces[:, 1]] - V[side_faces[:, 0]], V[side_faces[:, 2]] - V[side_faces[:, 0]])
    ring = np.minimum(side_faces[:, 0] // sides, n - 1)
    out = V[side_faces].mean(axis=1) - path[ring]
    if np.mean(np.einsum("ij,ij->i", fn, out) > 0) < 0.5:
        F = F[:, [0, 2, 1]]
    Nv = vertex_normals(V, F)
    return Part(name, V, F, Nv, bones, wts, [tag] * len(V), [flow] * len(V))


def whiskers() -> list[Part]:
    """The long whiskers from the corners of the mouth (three bones each) and two short ones under the chin."""
    parts = []
    for s in (1, -1):
        pts = ks.WHISKER * [s, 1, 1]
        path = catmull(pts, 60)
        seg = np.cumsum(np.r_[0.0, np.linalg.norm(np.diff(path, axis=0), axis=1)])
        seg /= seg[-1]
        # where the second and third bones start along the whisker
        knots = []
        for k in (2, 4):
            knots.append(seg[np.argmin(np.linalg.norm(path - pts[k], axis=1))])
        sd = "l" if s > 0 else "r"
        ids = [B["barbel_" + sd], B["barbel_" + sd + "2"], B["barbel_" + sd + "3"]]

        def bone_at(t, knots=knots, ids=ids):
            w = np.array([1.0, 0.0, 0.0])
            for i, k in enumerate(knots):
                f = float(ss(k - 0.04, k + 0.04, t))
                w = w * (1 - f) + np.eye(3)[i + 1] * f
            return [(ids[i], float(w[i])) for i in range(3) if w[i] > 1e-3]

        def radius(t):
            return 0.019 * (1 - t) ** 0.8 + 0.0035

        parts.append(tube("whisker", catmull(pts, 60), radius, 10, bone_at, "whisker"))
    # one thin barbel hanging from the middle of the chin
    chin = np.array([(0.0, 2.235, 0.50), (0.006, 2.17, 0.515), (-0.004, 2.09, 0.52), (0.004, 2.02, 0.518)])
    parts.append(tube("whisker", catmull(chin, 18), lambda t: 0.012 * (1 - t) ** 0.8 + 0.0025, 8,
                      lambda t: [(B["jaw"], 1.0)], "whisker"))
    return parts


def skirt() -> Part:
    """The skirt of curling waves the column of water breaks into where it meets the ground (translucent)."""
    NA, NT = 144, 18
    V, UV, col, flow = [], [], [], []
    for i in range(NA + 1):
        a = 2 * math.pi * i / NA
        tongue = 0.5 + 0.5 * math.sin(11 * a + 0.9 * math.sin(4 * a + 1.0))
        tall = 0.75 + 0.25 * math.sin(3 * a + 0.4) * math.sin(7 * a + 2.0)
        for j in range(NT):
            t = j / (NT - 1)
            lip = 0.11 * tongue * tall * math.exp(-((t - 0.78) / 0.10) ** 2)
            r = 0.40 + (0.38 + 0.16 * tongue) * t ** 0.8 - 0.05 * lip
            y = 0.52 * tall * (1 - t) ** 1.5 - 0.015 + lip
            V.append((math.cos(a) * r, y, math.sin(a) * r))
            UV.append((a / (2 * math.pi) * 8.0, t * 1.6))
            foam = min(1.0, lip / 0.06)
            alpha = 150 + 70 * foam if t < 0.9 else (150 + 70 * foam) * (1 - (t - 0.9) / 0.1) + 30
            c = np.array([150, 215, 255]) * (1 - foam) + np.array([235, 250, 255]) * foam
            col.append((int(c[0]), int(c[1]), int(c[2]), int(min(255, alpha))))
            flow.append(1.0)
    F = []
    for i in range(NA):
        for j in range(NT - 1):
            a, b = i * NT + j, (i + 1) * NT + j
            F += [(a, a + 1, b), (b, a + 1, b + 1)]
    V, F = np.array(V), np.array(F)
    N = vertex_normals(V, F)
    n = len(V)
    return Part("skirt", V, F, N, np.zeros((n, 4)), np.c_[np.ones(n), np.zeros((n, 3))], ["skirt"] * n, flow, opaque=False,
                uv=np.array(UV), col=np.array(col))


def membrane() -> Part:
    """The skin of water over the hollow in the chest, bulging out a little (translucent)."""
    NR, NA = 10, 56
    r0, zc, bulge = 0.172, 0.432, 0.022
    V, UV, col = [], [], []
    for i in range(NR + 1):
        rr = r0 * i / NR
        for j in range(NA):
            a = 2 * math.pi * j / NA
            x, y = math.cos(a) * rr, math.sin(a) * rr
            z = zc + bulge * (1 - (rr / r0) ** 2)
            V.append((x, ks.CHEST_Y + y, z))
            UV.append((0.5 + x / r0 * 0.5, 0.5 - y / r0 * 0.5))
            edge = rr / r0
            col.append((205, 240, 255, int(70 + 70 * edge)))
    F = []
    for i in range(NR):
        for j in range(NA):
            a, b = i * NA + j, i * NA + (j + 1) % NA
            c, d = a + NA, b + NA
            if i == 0:
                F.append((a, d, c))
            else:
                F += [(a, c, b), (b, c, d)]
    V, F = np.array(V), np.array(F)
    N = vertex_normals(V, F)
    if N[:, 2].mean() < 0:
        F = F[:, [0, 2, 1]]
        N = -N
    n = len(V)
    return Part("membrane", V, F, N, np.full((n, 4), B["chest"]), np.c_[np.ones(n), np.zeros((n, 3))], ["membrane"] * n,
                np.zeros(n), opaque=False, uv=np.array(UV), col=np.array(col))


# ------------------------------------------------------------------ ambient occlusion (from the distance field)

def occlusion(prims, subs, V, N):
    ao = np.zeros(len(V))
    for delta, w in ((0.02, 0.9), (0.05, 0.6), (0.1, 0.35), (0.18, 0.2)):
        d = ks.evaluate(prims, subs, V + N * delta)
        ao += w * np.clip((delta - d) / delta, 0.0, 1.0)
    return np.clip(1.0 - ao * 0.42, 0.45, 1.0)


# ------------------------------------------------------------------ painting

def hexc(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], dtype=float) / 255.0


SKIN_LIGHT, SKIN_MID, SKIN_DEEP = hexc("#6FCBFF"), hexc("#3E9FEE"), hexc("#2468D2")
SPOT, MASK, NAVY = hexc("#1A47B8"), hexc("#16399E"), hexc("#0C1E5C")
WHITE, FOAM, CREST = hexc("#F2FCFF"), hexc("#CFEFFF"), hexc("#7FCBFF")


def cells(P, size, seed, density=1.0):
    """Cellular noise: for each point the distance to the nearest of one jittered feature point per cell, and that
    point's random radius (0..1)."""
    rng = np.random.default_rng(seed)
    table = rng.random((64, 64, 64, 4))
    q = P / size
    base = np.floor(q).astype(int)
    best = np.full(len(P), 1e9)
    rad = np.zeros(len(P))
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                c = base + [dx, dy, dz]
                h = table[c[:, 0] % 64, c[:, 1] % 64, c[:, 2] % 64]
                present = h[:, 3] < density
                f = c + h[:, :3] * 0.8 + 0.1
                d = np.linalg.norm(q - f, axis=1)
                better = present & (d < best)
                best = np.where(better, d, best)
                rad = np.where(better, h[:, 0], rad)
    return best * size, rad


def value_noise(P, scale, seed):
    """Smooth 3D value noise in -1..1."""
    rng = np.random.default_rng(seed)
    table = rng.random((32, 32, 32)) * 2 - 1
    q = P / scale
    b = np.floor(q).astype(int)
    f = q - b
    f = f * f * (3 - 2 * f)
    out = np.zeros(len(P))
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (f[:, 0] if dx else 1 - f[:, 0]) * (f[:, 1] if dy else 1 - f[:, 1]) * (f[:, 2] if dz else 1 - f[:, 2])
                out += w * table[(b[:, 0] + dx) % 32, (b[:, 1] + dy) % 32, (b[:, 2] + dz) % 32]
    return out


def ellipse2(u, v, cu, cv, ru, rv, ang):
    """Signed distance-ish (in units) to a rotated ellipse in the face's plane (negative inside)."""
    c, s = math.cos(ang), math.sin(ang)
    du, dv = u - cu, v - cv
    x = du * c + dv * s
    y = -du * s + dv * c
    k = np.sqrt((x / ru) ** 2 + (y / rv) ** 2)
    return (k - 1) * min(ru, rv)


def seg_dist(u, v, pts):
    """Distance in the face's plane to a polyline."""
    d = np.full(len(u), 1e9)
    for (au, av), (bu, bv) in zip(pts, pts[1:]):
        pu, pv = u - au, v - av
        eu, ev = bu - au, bv - av
        t = np.clip((pu * eu + pv * ev) / (eu * eu + ev * ev), 0, 1)
        d = np.minimum(d, np.hypot(pu - eu * t, pv - ev * t))
    return d


def face_marks(P, N, color, glow, w):
    """The markings of the face, drawn in the face's plane where the head faces forward: the dark mask round the
    eyes, the slanted white eyes, the forehead's diamond, the light stripe down the nose, the dark lips and the white
    moustache lines on the upper lip that run into the whiskers."""
    front = w * ss(0.05, 0.35, N[:, 2]) * ss(0.20, 0.30, P[:, 2]) * ss(2.18, 2.26, P[:, 1])
    on = front > 0.01
    if not on.any():
        return
    u, v = np.abs(P[on, 0]), P[on, 1]
    f = front[on][:, None]
    col, glo = color[on], glow[on]
    aa = 0.0035
    # the mask: a dark band over and round the eyes, sweeping down the cheeks, the bridge of the nose left light
    m = np.minimum(ellipse2(u, v, 0.175, 2.640, 0.165, 0.088, 0.32), ellipse2(u, v, 0.31, 2.53, 0.09, 0.14, -0.45))
    m = np.minimum(m, ellipse2(u, v, 0.12, 2.735, 0.10, 0.035, 0.30))
    nose = u - (0.045 + 0.06 * np.clip((2.70 - v) / 0.3, 0, 1))
    m = np.maximum(m, -nose)
    mask = ss(aa, -aa, m)
    col[:] = col * (1 - mask[:, None] * f) + MASK * (mask[:, None] * f)
    edge = ss(0.006, 0.0, np.abs(m)) * f[:, 0]
    col[:] = col * (1 - 0.35 * edge[:, None]) + SKIN_LIGHT * (0.35 * edge[:, None])
    glo[:] += SKIN_LIGHT * (0.22 * edge[:, None])
    # the eyes: slanted almonds of white light (inner corners low), with a dark rim
    e = ellipse2(u, v, 0.172, 2.628, 0.092, 0.030, 0.30)
    almond = ss(aa, -aa, e)
    rim = ss(0.012, 0.004, e) * (1 - almond)
    col[:] = col * (1 - rim[:, None] * f) + NAVY * (rim[:, None] * f)
    col[:] = col * (1 - almond[:, None] * f) + WHITE * (almond[:, None] * f)
    glo[:] += WHITE * (almond[:, None] * f) * 1.0
    # the diamond on the forehead: a white outline, a dark diamond inside, a small light one in the middle
    dmd = np.abs(u) / 0.085 + np.abs(v - 2.80) / 0.115 - 1
    dd = dmd * 0.07
    outline = ss(0.008, 0.003, np.abs(dd))
    inner = ss(aa, -aa, dd + 0.010)
    core = ss(aa, -aa, (np.abs(u) / 0.085 + np.abs(v - 2.80) / 0.115 - 0.35) * 0.07)
    col[:] = col * (1 - inner[:, None] * f) + MASK * (inner[:, None] * f)
    col[:] = col * (1 - core[:, None] * f) + SKIN_LIGHT * (core[:, None] * f)
    col[:] = col * (1 - outline[:, None] * f) + WHITE * (outline[:, None] * f)
    glo[:] += WHITE * ((outline * 0.9 + core * 0.4)[:, None] * f)
    # a light stripe down the nose
    stripe = ss(0.035, 0.02, u) * ss(2.42, 2.46, v) * ss(2.70, 2.66, v)
    col[:] = col * (1 - 0.5 * stripe[:, None] * f) + SKIN_LIGHT * (0.5 * stripe[:, None] * f)
    # the lips, dark along the mouth
    lips = ss(0.03, 0.018, np.abs(v - 2.338)) * ss(0.27, 0.25, u)
    col[:] = col * (1 - lips[:, None] * f) + NAVY * (lips[:, None] * f)
    # the moustache: two white lines on the upper lip sweeping out to the corners of the mouth, where the whiskers grow
    m1 = seg_dist(u, v, [(0.0, 2.372), (0.10, 2.374), (0.19, 2.364), (0.245, 2.347)])
    m2 = seg_dist(u, v, [(0.03, 2.405), (0.13, 2.41), (0.22, 2.395), (0.27, 2.37)])
    line = np.maximum(ss(0.011, 0.006, m1), 0.7 * ss(0.007, 0.003, m2))
    col[:] = col * (1 - line[:, None] * f) + WHITE * (line[:, None] * f)
    glo[:] += WHITE * (line[:, None] * f) * 0.9
    color[on], glow[on] = col, glo


def paint_texels(P, N, T, part):
    """Colour and glow of texels at points P with normals N; T: tag weights per texel (dict tag -> array)."""
    n = len(P)
    up = N[:, 1]
    front = N[:, 2]
    # the skin: light at the front and on top, deeper on the back and underneath, flowing streaks of water down it
    tone = 0.5 + 0.28 * front + 0.22 * up + 0.08 * value_noise(P, 0.25, 1)
    col = SKIN_DEEP + (SKIN_LIGHT - SKIN_DEEP) * np.clip(tone, 0, 1)[:, None]
    col = col * 0.55 + SKIN_MID * 0.45 * np.clip(1.15 - 0.3 * np.clip(tone, 0, 1), 0, 1)[:, None]
    streak = value_noise(P * [1.0, 0.12, 1.0], 0.035, 2)
    col += (SKIN_LIGHT - col) * (0.25 * ss(0.35, 0.75, streak))[:, None]
    glow = col * 0.10
    # spots, big and small, irregular (a warped cellular noise)
    warp = np.stack([value_noise(P, 0.09, s) for s in (3, 4, 5)], axis=1) * 0.03
    d1, r1 = cells(P + warp, 0.13, 6)
    d2, r2 = cells(P + warp * 0.7, 0.07, 7, density=0.7)
    s1 = ss(0.004, -0.004, d1 - (0.026 + 0.030 * r1))
    s2 = ss(0.003, -0.003, d2 - (0.012 + 0.015 * r2))
    spots = np.maximum(s1, s2)
    # no spots on the face's front, the fins, the whiskers, the claws, the palms
    spotted = T.get("skin", 0) + T.get("jaw", 0) * 0.5 + T.get("head", 0) * (1 - ss(0.05, 0.4, front)) + T.get("column", 0) * 0.4 \
        + T.get("drip", 0) * 0.3
    if part == "hand":
        spotted = spotted * ss(-0.2, 0.3, -(N @ ks.PALM_N) * np.sign(P[:, 0]))
    spots = spots * np.clip(spotted, 0, 1)
    col = col * (1 - spots[:, None]) + SPOT * spots[:, None]
    # the column of water below the waist: paler, streaming, foaming at the bottom
    colw = T.get("column", 0) * ss(1.05, 0.85, P[:, 1])
    water = SKIN_LIGHT * 0.8 + (FOAM - SKIN_LIGHT * 0.8) * ss(0.3, 0.05, P[:, 1])[:, None]
    stream = ss(0.2, 0.7, value_noise(P * [1.0, 0.08, 1.0], 0.025, 8))
    water = water * (0.85 + 0.15 * stream[:, None])
    col = col * (1 - colw[:, None]) + water * colw[:, None]
    glow += water * (0.25 * colw)[:, None]
    face_marks(P, N, col, glow, T.get("head", 0) + T.get("jaw", 0))
    # the crest and the fins: pale, with darker rays and white shining edges
    fin = np.clip(T.get("crest", 0) + T.get("fin", 0), 0, 1)
    if fin.any():
        edge = ss(0.55, 0.92, 1 - np.abs(N[:, 0]))
        rays = 0.5 + 0.5 * np.sin(P[:, 2] * 140 + P[:, 1] * 30)
        fc = CREST * (0.85 + 0.15 * rays[:, None])
        fc = fc * (1 - edge[:, None]) + WHITE * edge[:, None]
        col = col * (1 - fin[:, None]) + fc * fin[:, None]
        glow += WHITE * ((0.25 + 0.75 * edge) * fin * (1.0 - 0.3 * T.get("fin", 0)))[:, None]
    # drips: paler towards their tips
    drip = T.get("drip", 0)
    col += (FOAM - col) * (0.45 * drip)[:, None]
    glow += FOAM * (0.25 * drip)[:, None]
    # the mouth's inside: dark, with a faint light deep in it
    mouth = T.get("mouth", 0)
    col = col * (1 - mouth[:, None]) + NAVY * mouth[:, None]
    glow += hexc("#3F7FFF") * (0.25 * mouth)[:, None]
    # the hollow in the chest: a swirl of light round the one who floats in it
    rec = T.get("recess", 0)
    if rec.any():
        du, dv = P[:, 0], P[:, 1] - ks.CHEST_Y
        rr = np.hypot(du, dv)
        ang = np.arctan2(dv, du)
        sw = 0.5 + 0.5 * np.sin(rr * 120 + ang * 3)
        swirl = SKIN_LIGHT * (1 - sw[:, None]) + WHITE * sw[:, None]
        col = col * (1 - rec[:, None]) + swirl * rec[:, None]
        glow += swirl * ((0.55 + 0.45 * sw) * rec)[:, None]
    # claws: white, shining at their tips; webbing: pale
    claw = T.get("claw", 0)
    col = col * (1 - claw[:, None]) + WHITE * claw[:, None]
    glow += WHITE * (0.8 * claw)[:, None]
    web = T.get("web", 0)
    col += (SKIN_LIGHT - col) * (0.6 * web)[:, None]
    glow += SKIN_LIGHT * (0.15 * web)[:, None]
    # whiskers: white light
    wh = T.get("whisker", 0)
    col = col * (1 - wh[:, None]) + WHITE * wh[:, None]
    glow += WHITE * (1.0 * wh)[:, None]
    return np.clip(col, 0, 1), np.clip(glow, 0, 1)


TAGS = ["skin", "head", "jaw", "column", "crest", "fin", "drip", "mouth", "recess", "claw", "web", "whisker"]


def rasterize(UV, F, size):
    """Every texel inside a triangle: (pixel index, triangle, barycentric weights)."""
    px = UV * size - 0.5
    idx, tri, bary = [], [], []
    for t, (a, b, c) in enumerate(F):
        pa, pb, pc = px[a], px[b], px[c]
        lo = np.floor(np.minimum(np.minimum(pa, pb), pc)).astype(int)
        hi = np.ceil(np.maximum(np.maximum(pa, pb), pc)).astype(int)
        lo = np.clip(lo, 0, size - 1)
        hi = np.clip(hi, 0, size - 1)
        xs, ys = np.meshgrid(np.arange(lo[0], hi[0] + 1), np.arange(lo[1], hi[1] + 1))
        xs, ys = xs.ravel(), ys.ravel()
        v0, v1 = pb - pa, pc - pa
        den = v0[0] * v1[1] - v1[0] * v0[1]
        if abs(den) < 1e-12:
            continue
        qx, qy = xs - pa[0], ys - pa[1]
        l1 = (qx * v1[1] - v1[0] * qy) / den
        l2 = (v0[0] * qy - qx * v0[1]) / den
        l0 = 1 - l1 - l2
        inside = (l0 >= -0.02) & (l1 >= -0.02) & (l2 >= -0.02)
        if not inside.any():
            continue
        idx.append(ys[inside] * size + xs[inside])
        tri.append(np.full(inside.sum(), t))
        bary.append(np.stack([l0[inside], l1[inside], l2[inside]], axis=1))
    return np.concatenate(idx), np.concatenate(tri), np.concatenate(bary)


def fill(img, covered):
    """Texels outside every triangle take the colour of the nearest painted texel (no seams under filtering)."""
    _, ind = ndimage.distance_transform_edt(~covered, return_indices=True)
    return img[ind[0], ind[1]]


def to_png(arr, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    a = np.clip(arr, 0, 1)
    srgb = (a * 255 + 0.5).astype(np.uint8)
    rgba = np.concatenate([srgb, np.full(srgb.shape[:2] + (1,), 255, np.uint8)], axis=2)
    Image.fromarray(rgba, "RGBA").save(path, optimize=True)


def extra_textures():
    """The small textures beside the atlas: the swirl of the chest's skin of water, the caustic shimmer that runs over
    the body, and a plain white one for the glowing rim."""
    n = 256
    y, x = np.mgrid[0:n, 0:n] / n * 2 - 1
    r = np.hypot(x, y)
    a = np.arctan2(y, x)
    sw = 0.5 + 0.5 * np.sin(r * 22 - a * 3)
    alpha = np.clip(1.15 - r, 0, 1) * (0.45 + 0.55 * sw)
    rgb = np.stack([0.8 + 0.2 * sw, 0.93 + 0.07 * sw, np.ones_like(sw)], axis=2)
    img = np.concatenate([(rgb * 255).astype(np.uint8), (alpha[..., None] * 255).astype(np.uint8)], axis=2)
    Image.fromarray(img, "RGBA").save(TEX / "core.png", optimize=True)
    # caustics: bright wavy lines, tileable (sums of whole-period waves)
    m = 128
    yy, xx = np.mgrid[0:m, 0:m] / m * 2 * math.pi
    c = np.zeros((m, m))
    for k, (fx, fy, ph) in enumerate(((1, 2, 0.3), (2, -1, 1.7), (3, 1, 2.9), (-1, 3, 0.8))):
        c += np.sin(fx * xx + fy * yy + ph + 1.3 * np.sin(fy * xx - fx * yy + k))
    lines = np.clip(1 - np.abs(c) / 0.9, 0, 1) ** 3
    rgb = np.stack([lines * 0.75, lines * 0.92, lines], axis=2)
    img = np.concatenate([(rgb * 255).astype(np.uint8), np.full((m, m, 1), 255, np.uint8)], axis=2)
    Image.fromarray(img, "RGBA").save(TEX / "caustics.png", optimize=True)
    Image.fromarray(np.full((4, 4, 4), 255, np.uint8), "RGBA").save(TEX / "rim.png")


# ------------------------------------------------------------------ the whole model

MARKERS = []  # filled in build_mesh: (name, bone, position)


def surface_z(prims, subs, x, y, z0=0.9):
    """How far forward the body's surface is at (x, y) (searching back from z0)."""
    zs = np.linspace(z0, -0.2, 400)
    d = ks.evaluate(prims, subs, np.stack([np.full_like(zs, x), np.full_like(zs, y), zs], axis=1))
    k = int(np.argmax(d < 0))
    return float(zs[k])


def build_mesh():
    print("Koizilla: shapes")
    U, S = ks.body_prims()
    body = mesh_sdf("body", U, S, (-1.30, -0.04, -0.75), (1.30, 3.34, 0.84), 0.01, 26000, extra=ks.jaw_split)
    H = ks.hand_prims(1)
    lo = np.min([p.lo for p in H], axis=0) - 0.06
    hi = np.max([p.hi for p in H], axis=0) + 0.06
    hand_l = mesh_sdf("hand", H, [], lo, hi, 0.005, 3600)
    hand_r = mirror_part(hand_l, "hand")
    parts = [body, hand_l, hand_r] + whiskers()
    # occlusion, from the shapes that make each part
    body.ao = occlusion(U, S, body.V, body.N)
    hand_l.ao = occlusion(H, [], hand_l.V, hand_l.N)
    hand_r.ao = hand_l.ao.copy()
    for p in parts[3:]:
        p.ao = np.full(len(p.V), 0.95)
    # markers the game hangs light and effects on
    MARKERS.clear()
    for s, nm in ((1, "eye_l"), (-1, "eye_r")):
        MARKERS.append((nm, "head", (s * 0.172, 2.628, surface_z(U, S, s * 0.172, 2.628) + 0.005)))
    MARKERS.append(("core", "chest", (0.0, ks.CHEST_Y, ks.RIDER_Z)))
    for s, nm in ((1, "_l"), (-1, "_r")):
        sv = np.array([s, 1, 1])
        MARKERS.append(("palm" + nm, "hand" + nm, tuple(ks.WRIST * sv + ks.HAND_D * sv * 0.14 + ks.PALM_N * sv * 0.06)))
        MARKERS.append(("fist" + nm, "hand" + nm, tuple(ks.KNUCKLE * sv + ks.HAND_D * sv * 0.06)))
        # where the thumb points at rest (the game curls it about the axis between this and the palm)
        MARKERS.append(("thumb_dir" + nm, "thumb" + nm, tuple(ks.THUMB * sv + ks.THUMB_D * sv * 0.1)))
    MARKERS.append(("mouth", "jaw", (0.0, 2.33, surface_z(U, S, 0.0, 2.30) + 0.01)))
    MARKERS.append(("crown", "crest", (0.0, 3.18, 0.05)))
    MARKERS.append(("chest_front", "chest", (0.0, ks.CHEST_Y, 0.44)))
    return U, S, parts, [skirt(), membrane()]


def atlas(parts):
    """One UV atlas for the opaque parts: returns the parts joined, split along the atlas's seams, with UVs."""
    offs = np.cumsum([0] + [len(p.V) for p in parts])
    V = np.vstack([p.V for p in parts])
    N = np.vstack([p.N for p in parts])
    F = np.vstack([p.F + o for p, o in zip(parts, offs)])
    part_of = np.concatenate([np.full(len(p.V), i) for i, p in enumerate(parts)])
    at = xatlas.Atlas()
    at.add_mesh(V.astype(np.float32), F.astype(np.uint32), N.astype(np.float32))
    co = xatlas.ChartOptions()
    co.max_iterations = 2
    po = xatlas.PackOptions()
    po.resolution = SIZE
    po.padding = 4
    po.bilinear = True
    po.bruteForce = False
    at.generate(co, po)
    vmap, ind, uvs = at[0]
    print(f"  atlas: {len(vmap)} vertices after seams, utilisation {float(at.utilization):.2f}")
    for p in parts:
        fn = np.cross(p.V[p.F[:, 1]] - p.V[p.F[:, 0]], p.V[p.F[:, 2]] - p.V[p.F[:, 0]])
        agree = np.mean(np.einsum("ij,ij->i", fn, p.N[p.F].mean(axis=1)) > 0)
        print(f"    {p.name}: {agree:.3f} of triangles wound outward")
    return vmap.astype(np.int64), ind.astype(np.int64), uvs.astype(float), V, N, part_of


def paint(V, N, F, UV, part_of, parts, tagw):
    idx, tri, bary = rasterize(UV, F, SIZE)
    P = np.einsum("nk,nkj->nj", bary, V[F[tri]])
    Nn = np.einsum("nk,nkj->nj", bary, N[F[tri]])
    Nn /= np.maximum(np.linalg.norm(Nn, axis=1, keepdims=True), 1e-9)
    T = {t: np.einsum("nk,nk->n", bary, tagw[t][F[tri]]) for t in TAGS}
    col = np.zeros((len(P), 3))
    glow = np.zeros((len(P), 3))
    pt = part_of[F[tri, 0]]
    for i, p in enumerate(parts):
        sel = pt == i
        if not sel.any():
            continue
        c, g = paint_texels(P[sel], Nn[sel], {k: v[sel] for k, v in T.items()}, p.name)
        col[sel], glow[sel] = c, g
    base = np.zeros((SIZE * SIZE, 3))
    gl = np.zeros((SIZE * SIZE, 3))
    covered = np.zeros(SIZE * SIZE, bool)
    base[idx], gl[idx], covered[idx] = col, glow, True
    base = fill(base.reshape(SIZE, SIZE, 3), covered.reshape(SIZE, SIZE))
    gl = fill(gl.reshape(SIZE, SIZE, 3), covered.reshape(SIZE, SIZE))
    return base, gl


def write_abr(path, V, N, UV, COL, BONEI, WTS, FLOW, groups):
    """ABR2, gzipped (read by client/render/model/RigAsset): bones, markers, vertices (position, normal, UV, colour,
    four bones and their weights, flow), then named groups of triangles."""
    def utf(s: str) -> bytes:
        b = s.encode("ascii")
        return struct.pack(">H", len(b)) + b

    out = bytearray(b"ABR2")
    out += struct.pack(">i", len(BONES))
    for name, parent, h in BONES:
        out += utf(name) + struct.pack(">hfff", parent, *h)
    out += struct.pack(">i", len(MARKERS))
    for name, bone, p in MARKERS:
        out += utf(name) + struct.pack(">hfff", B[bone], *p)
    out += struct.pack(">i", len(V))
    n8 = np.clip(np.round(N * 127), -127, 127).astype(int)
    w8 = np.round(WTS * 255).astype(int)
    w8[:, 0] += 255 - w8.sum(axis=1)
    for i in range(len(V)):
        r, g, b, a = (int(c) for c in COL[i])
        out += struct.pack(">fffbbbffI4B4BB", *V[i], *n8[i], *UV[i], (a << 24) | (r << 16) | (g << 8) | b,
                           *(int(x) for x in BONEI[i]), *(int(x) for x in w8[i]), int(round(FLOW[i] * 255)))
    out += struct.pack(">i", len(groups))
    for name, tris in groups:
        out += utf(name) + struct.pack(">i", len(tris) * 3)
        out += np.asarray(tris, dtype=">i4").ravel().tobytes()
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(gzip.compress(bytes(out), 9, mtime=0))  # no time stamp: a rebuild gives the same bytes
    print(f"{path.name}: {len(BONES)} bones, {len(MARKERS)} markers, {len(V)} vertices, "
          + ", ".join(f"{n} {len(t)}" for n, t in groups) + f" triangles, {path.stat().st_size // 1024} KB")


def build_model():
    U, S, parts, clear = build_mesh()
    vmap, ind, uvs, V0, N0, part_of0 = atlas(parts)
    bones0 = np.vstack([p.bones for p in parts])
    wts0 = np.vstack([p.wts for p in parts])
    flow0 = np.concatenate([p.flow for p in parts])
    ao0 = np.concatenate([p.ao for p in parts])
    tags0 = np.concatenate([p.tags for p in parts])
    V, N, part_of = V0[vmap], N0[vmap], part_of0[vmap]
    F = ind.reshape(-1, 3)
    tagw = {t: (tags0[vmap] == t).astype(float) for t in TAGS}
    print("  painting")
    base, gl = paint(V, N, F, uvs, part_of, parts, tagw)
    TEX.mkdir(parents=True, exist_ok=True)
    to_png(base, TEX / "body.png")
    to_png(gl, TEX / "glow.png")
    extra_textures()
    # the triangles worth drawing again as light: those touching a bright texel of the glow map
    lum = gl.max(axis=2)
    px = np.clip((uvs * SIZE).astype(int), 0, SIZE - 1)
    vlum = lum[px[:, 1], px[:, 0]]
    cen = np.clip((uvs[F].mean(axis=1) * SIZE).astype(int), 0, SIZE - 1)
    tlum = np.maximum(vlum[F].max(axis=1), lum[cen[:, 1], cen[:, 0]])
    glow_tris = F[tlum > 0.18]
    # vertex colour: occlusion (the texture holds the colour)
    ao = ao0[vmap]
    col = np.stack([ao * 255, ao * 255, ao * 255, np.full(len(V), 255)], axis=1)
    # the translucent parts follow, with their own UVs and colours
    allV, allN, allUV, allC = [V], [N], [uvs], [col]
    allB, allW, allFl = [bones0[vmap]], [wts0[vmap]], [flow0[vmap]]
    groups = [("body", F), ("glow", glow_tris)]
    off = len(V)
    for p in clear:
        allV.append(p.V)
        allN.append(p.N)
        allUV.append(p.uv)
        allC.append(p.col)
        allB.append(p.bones)
        allW.append(p.wts)
        allFl.append(p.flow)
        groups.append((p.name, p.F + off))
        off += len(p.V)
    write_abr(OUT, np.vstack(allV), np.vstack(allN), np.vstack(allUV), np.vstack(allC), np.vstack(allB).astype(int),
              np.vstack(allW), np.concatenate(allFl), groups)
    return dict(V=np.vstack(allV), N=np.vstack(allN), UV=np.vstack(allUV), C=np.vstack(allC), BI=np.vstack(allB).astype(int),
                W=np.vstack(allW), groups=dict(groups))


# ------------------------------------------------------------------ posing (the same sums as client/render/KoizillaRig)

def mat(rot, at):
    m = np.eye(4)
    m[:3, :3] = rot
    m[:3, 3] = at
    return m


def basis(direction, pole):
    x = unit(direction)
    y = unit(np.asarray(pole, dtype=float) - x * (np.asarray(pole, dtype=float) @ x))
    return np.stack([x, y, np.cross(x, y)], axis=1)


REST_POLE = np.array([0.0, 0.0, -1.0])


def default_arm(s: int) -> dict:
    """An arm hanging loose: a little forward, the elbow out and back, the fingers half curled."""
    return {"target": np.array([s * 0.98, 0.80, 0.27]), "pole": np.array([s * 0.5, -0.1, -1.0]), "hand": np.array([s * 0.06, -1.0, 0.24]),
            "back": np.array([float(s), 0.0, 0.0]), "curl": 0.35, "thumb": 0.25}


def solve(pose: dict | None = None) -> list:
    """The matrix of every bone for a pose: sink, crouch, bow, twist, side (the trunk), head_yaw, head_pitch, head_roll, jaw,
    crest_x, crest_z, the whiskers' bends (barbel_l / barbel_r: three (x, z) angles), and per arm (+1 left, -1 right)
    the wrist's target, the elbow's pole, the hand's direction, where its back faces, the fingers' and thumb's curl."""
    pose = pose or {}
    g = lambda k, d=0.0: pose.get(k, d)  # noqa: E731
    bow, twist, side = g("bow"), g("twist"), g("side")
    ms = [None] * len(BONES)
    # a crouch squashes the root's column and lowers the hips as far, so both meet at the hips (decision 127)
    off = HEAD["hips"] - HEAD["root"]
    squash = max(0.3, 1.0 - max(0.0, g("crouch")) / off[1]) if off[1] > 0.05 else 1.0
    foot = mat(np.eye(3), HEAD["root"] - np.array([0.0, g("sink"), 0.0]))
    ms[B["root"]] = foot @ np.diag([1.0, squash, 1.0, 1.0])

    def child(name, rot):
        parent = BONES[B[name]][1]
        ms[B[name]] = ms[parent] @ mat(rot, HEAD[name] - HEAD[BONES[parent][0]])

    ms[B["hips"]] = foot @ mat(rot_x(bow * 0.5) @ rot_z(side * 0.3), off * np.array([1.0, squash, 1.0]))
    child("belly", rot_y(twist * 0.4) @ rot_x(bow * 0.3))
    child("chest", rot_y(twist * 0.6) @ rot_x(bow * 0.2) @ rot_z(side))
    child("neck", rot_y(g("head_yaw") * 0.35) @ rot_x(-bow * 0.45 + g("head_pitch") * 0.35))
    child("head", rot_y(g("head_yaw") * 0.65) @ rot_x(g("head_pitch") * 0.65) @ rot_z(g("head_roll")))
    child("jaw", rot_x(g("jaw")))
    child("crest", rot_x(g("crest_x")) @ rot_z(g("crest_z")))
    for sd in ("l", "r"):
        bends = pose.get("barbel_" + sd) or [(0.0, 0.0)] * 3
        for nm, (ax, az) in zip(("barbel_" + sd, "barbel_" + sd + "2", "barbel_" + sd + "3"), bends):
            child(nm, rot_x(ax) @ rot_z(az))
    for sd, sgn in (("l", 1), ("r", -1)):
        a = pose.get("arm_" + sd) or default_arm(sgn)
        sh0, el0, wr0, kn0, th0 = HEAD["upper_" + sd], HEAD["fore_" + sd], HEAD["hand_" + sd], HEAD["fingers_" + sd], HEAD["thumb_" + sd]
        shoulder = (ms[B["chest"]] @ np.append(sh0 - HEAD["chest"], 1.0))[:3]
        to = np.asarray(a["target"], dtype=float) - shoulder
        dist = min(max(np.linalg.norm(to), 0.25), ks.L_UPPER + ks.L_FORE - 0.01)
        d = unit(to)
        wrist = shoulder + d * dist
        cosa = (ks.L_UPPER ** 2 + dist ** 2 - ks.L_FORE ** 2) / (2 * ks.L_UPPER * dist)
        ang = math.acos(max(-1.0, min(1.0, cosa)))
        pole = np.asarray(a["pole"], dtype=float)
        perp = unit(pole - d * np.dot(pole, d))
        elbow = shoulder + d * (ks.L_UPPER * math.cos(ang)) + perp * (ks.L_UPPER * math.sin(ang))
        ru = basis(elbow - shoulder, perp) @ basis(el0 - sh0, REST_POLE).T
        rf = basis(wrist - elbow, perp) @ basis(wr0 - el0, REST_POLE).T
        rh = basis(a["hand"], a["back"]) @ basis(kn0 - wr0, np.array([float(sgn), 0.0, 0.0])).T
        ms[B["upper_" + sd]] = mat(ru, shoulder)
        ms[B["fore_" + sd]] = mat(rf, elbow)
        ms[B["hand_" + sd]] = mat(rh, wrist)
        n_p = np.array([-float(sgn), 0.0, 0.0])
        ms[B["fingers_" + sd]] = ms[B["hand_" + sd]] @ mat(rot_axis(np.cross(unit(kn0 - wr0), n_p), a.get("curl", 0.0)), kn0 - wr0)
        tdir = ks.THUMB_D * [sgn, 1, 1]
        ms[B["thumb_" + sd]] = ms[B["hand_" + sd]] @ mat(rot_axis(np.cross(tdir, n_p), a.get("thumb", 0.0)), th0 - wr0)
    return ms


def skin(V, BI, W, ms):
    sk = np.stack([ms[i] @ mat(np.eye(3), -HEAD[name]) for i, (name, _, _) in enumerate(BONES)])
    Vh = np.c_[V, np.ones(len(V))]
    out = np.zeros_like(V)
    for k in range(4):
        out += W[:, k, None] * np.einsum("nij,nj->ni", sk[BI[:, k]], Vh)[:, :3]
    return out


def reach_pose(target, s: int, strike=None, pose=None) -> dict:
    """A pose whose arm on side s puts its palm on a point: the trunk bows and turns as far as the reach needs."""
    target = np.asarray(target, dtype=float)
    pose = dict(pose or {})
    sd = "l" if s > 0 else "r"
    shoulder = None
    pose["twist"] = float(np.clip(math.atan2(target[0], max(0.2, target[2])) * 0.7, -0.7, 0.7))
    # bow first; if bowing is not enough, crouch into the column as little as possible (as KoizillaRig.reach)
    done = False
    for crouch in np.linspace(0.0, 0.42, 15):
        for bow in np.linspace(0.0, math.radians(64), 33):
            pose["bow"], pose["crouch"] = float(bow), float(crouch)
            shoulder = (solve(pose)[B["chest"]] @ np.append(HEAD["upper_" + sd] - HEAD["chest"], 1.0))[:3]
            if np.linalg.norm(target - shoulder) <= ks.L_UPPER + ks.L_FORE + ks.PALM - 0.06:
                done = True
                break
        if done:
            break
    hand = unit(target - shoulder) if strike is None else unit(strike)
    pose["arm_" + sd] = {"target": target - hand * ks.PALM, "pole": np.array([s * 1.0, 0.3, -0.6]), "hand": hand,
                         "back": np.array([0.0, 1.0, -0.2]), "curl": 1.5, "thumb": 1.2}
    return pose


# ------------------------------------------------------------------ previews

def to_blender(model, name, pos, groups=("body",)):
    V = pos
    F = np.vstack([model["groups"][gname] for gname in groups])
    used = np.unique(F)
    remap = -np.ones(len(V), int)
    remap[used] = np.arange(len(used))
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata([(-x, z, y) for x, y, z in V[used]], [], remap[F].tolist())
    uv = mesh.uv_layers.new(name="UV")
    loops = np.array([lp.vertex_index for lp in mesh.loops])
    uvv = model["UV"][used][loops]
    uv.data.foreach_set("uv", np.c_[uvv[:, 0], 1 - uvv[:, 1]].ravel())
    ao = mesh.color_attributes.new("AO", "FLOAT_COLOR", "POINT")
    C = model["C"][used] / 255.0
    for i, c in enumerate(C):
        ao.data[i].color = (c[0], c[1], c[2], c[3])
    for p in mesh.polygons:
        p.use_smooth = True
    obj = abx.link(bpy.data.objects.new(name, mesh))
    mesh.materials.append(preview_material(groups[0]))
    return obj


def preview_material(kind):
    name = "koizilla_" + kind
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    if kind != "body":
        # the game draws these see-through with the water texture (skirt) or the swirl (the chest's skin)
        tex = nt.nodes.new("ShaderNodeTexImage")
        tex.image = bpy.data.images.load(str(abx.ASSETS / ("textures/entity/water/tsunami.png" if kind == "skirt" else
                                                           "textures/entity/koizilla/core.png")))
        attr = nt.nodes.new("ShaderNodeVertexColor")
        attr.layer_name = "AO"
        mul = nt.nodes.new("ShaderNodeMixRGB")
        mul.blend_type = "MULTIPLY"
        mul.inputs["Fac"].default_value = 1.0
        nt.links.new(tex.outputs["Color"], mul.inputs[1])
        nt.links.new(attr.outputs["Color"], mul.inputs[2])
        tr = nt.nodes.new("ShaderNodeBsdfTransparent")
        em = nt.nodes.new("ShaderNodeEmission")
        em.inputs["Strength"].default_value = 1.1
        nt.links.new(mul.outputs[0], em.inputs["Color"])
        a = nt.nodes.new("ShaderNodeMath")
        a.operation = "MULTIPLY"
        nt.links.new(attr.outputs["Alpha"], a.inputs[0])
        nt.links.new(tex.outputs["Alpha"], a.inputs[1])
        mix = nt.nodes.new("ShaderNodeMixShader")
        nt.links.new(a.outputs[0], mix.inputs["Fac"])
        nt.links.new(tr.outputs[0], mix.inputs[1])
        nt.links.new(em.outputs[0], mix.inputs[2])
        nt.links.new(mix.outputs[0], out.inputs[0])
        return m
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(str(TEX / "body.png"))
    glow = nt.nodes.new("ShaderNodeTexImage")
    glow.image = bpy.data.images.load(str(TEX / "glow.png"))
    attr = nt.nodes.new("ShaderNodeVertexColor")
    attr.layer_name = "AO"
    mul = nt.nodes.new("ShaderNodeMixRGB")
    mul.blend_type = "MULTIPLY"
    mul.inputs["Fac"].default_value = 1.0
    nt.links.new(tex.outputs["Color"], mul.inputs[1])
    nt.links.new(attr.outputs["Color"], mul.inputs[2])
    # the game draws the body full bright, adds the glow map, then a light-blue rim where the surface turns away
    base = nt.nodes.new("ShaderNodeEmission")
    base.inputs["Strength"].default_value = 0.9
    nt.links.new(mul.outputs[0], base.inputs["Color"])
    gem = nt.nodes.new("ShaderNodeEmission")
    gem.inputs["Strength"].default_value = 1.6
    nt.links.new(glow.outputs["Color"], gem.inputs["Color"])
    lw = nt.nodes.new("ShaderNodeLayerWeight")
    lw.inputs["Blend"].default_value = 0.35
    pw = nt.nodes.new("ShaderNodeMath")
    pw.operation = "POWER"
    pw.inputs[1].default_value = 2.2
    nt.links.new(lw.outputs["Facing"], pw.inputs[0])
    rim = nt.nodes.new("ShaderNodeEmission")
    rim.inputs["Color"].default_value = (0.45, 0.8, 1.0, 1)
    nt.links.new(pw.outputs[0], rim.inputs["Strength"])
    a1 = nt.nodes.new("ShaderNodeAddShader")
    a2 = nt.nodes.new("ShaderNodeAddShader")
    nt.links.new(base.outputs[0], a1.inputs[0])
    nt.links.new(gem.outputs[0], a1.inputs[1])
    nt.links.new(a1.outputs[0], a2.inputs[0])
    nt.links.new(rim.outputs[0], a2.inputs[1])
    nt.links.new(a2.outputs[0], out.inputs[0])
    return m


def build() -> None:
    model = build_model()
    scene = abx.reset_scene("koizilla")
    abx.setup_render(scene, 420, 520, 20)
    abx.sky(scene, top=(0.005, 0.01, 0.03), bottom=(0.02, 0.035, 0.07), strength=0.6)
    unit_block = 3.0 / 100.0
    sea = abx.box("sea", (60, 60, 0.02), (0, 0, -0.01), abx.material("sea", (0.01, 0.03, 0.08), roughness=0.2))
    rider = abx.box("rider", (0.6 * unit_block, 0.3 * unit_block, 1.8 * unit_block), (0, 0, 1.86),
                    abx.material("rider", (1.0, 0.85, 0.6), emission=6.0))
    cam = abx.link(bpy.data.objects.new("cam", bpy.data.cameras.new("cam")))
    cam.data.lens = 40
    smash = reach_pose(np.array([0.48, 0.0, 1.5]), 1, np.array([0.0, -1.0, 0.3]))
    other = reach_pose(np.array([-0.48, 0.0, 1.5]), -1, np.array([0.0, -1.0, 0.3]))
    smash["arm_r"] = other["arm_r"]
    smash.update({"twist": 0.0, "jaw": 0.55, "head_pitch": 0.2, "bow": max(smash["bow"], other["bow"]) + 0.06,
                  "crouch": max(smash["crouch"], other["crouch"])})
    punch = reach_pose(np.array([-0.35, 1.75, 1.75]), -1, np.array([0.0, 0.0, 1.0]), {"jaw": 0.35})
    punch["arm_l"] = {"target": np.array([0.55, 1.75, 0.55]), "pole": np.array([1.0, -0.3, -0.8]), "hand": np.array([0.0, 0.6, 1.0]),
                      "back": np.array([1.0, 0.3, 0.0]), "curl": 1.5, "thumb": 1.2}
    raised = {"bow": -0.12, "jaw": 0.6, "head_pitch": -0.35, "crest_x": -0.15,
              "arm_l": {"target": np.array([1.30, 3.05, 0.2]), "pole": np.array([1.0, -0.6, -0.5]), "hand": np.array([0.3, 1.0, 0.1]),
                        "back": np.array([0.0, 0.0, -1.0]), "curl": 0.15, "thumb": 0.1},
              "arm_r": {"target": np.array([-1.30, 3.05, 0.2]), "pole": np.array([-1.0, -0.6, -0.5]), "hand": np.array([-0.3, 1.0, 0.1]),
                        "back": np.array([0.0, 0.0, -1.0]), "curl": 0.15, "thumb": 0.1}}
    hold = {"bow": 0.1, "arm_r": {"target": np.array([-0.24, 1.72, 0.95]), "pole": np.array([-1.0, -0.5, -0.4]),
                                  "hand": np.array([0.1, 0.35, 0.93]), "back": np.array([0.0, -1.0, 0.3]), "curl": 0.8, "thumb": 0.6}}
    poses = {
        "at rest": ({}, ((0.0, 7.2, 1.9), (0, 0, 1.75))),
        "three quarters": ({"head_yaw": 0.2}, ((4.6, 5.4, 2.4), (0, 0, 1.75))),
        "the player's view, from behind": ({}, ((-1.2, -6.4, 3.3), (0, 0, 1.9))),
        "the face": ({"jaw": 0.15}, ((0.7, 2.4, 2.65), (0, 0.3, 2.52))),
        "a punch": (punch, ((4.2, 4.8, 2.1), (0, 0.6, 1.7))),
        "both fists into the ground": (smash, ((4.4, 4.9, 1.5), (0, 0.9, 1.0))),
        "arms raised (the domain)": (raised, ((0.7, 7.0, 1.6), (0, 0, 1.95))),
        "holding": (hold, ((-3.6, 5.0, 2.0), (0, 0.4, 1.65))),
        "swimming, waist deep": ({"bow": 0.3, "sink": 0.0}, ((3.5, 5.5, 2.4), (0, 0, 1.6))),
    }
    images, labels, objs = [], [], []
    for n, (label, (pose, (at, target))) in enumerate(poses.items()):
        ms = solve(pose)
        pos = skin(model["V"], model["BI"], model["W"], ms)
        obj = to_blender(model, f"koizilla_{n}", pos)
        extra = [to_blender(model, f"koizilla_{n}_skirt", pos, groups=("skirt",)), to_blender(model, f"koizilla_{n}_core", pos, groups=("membrane",))]
        water = None
        if label.startswith("swimming"):
            water = abx.box("water", (60, 60, 0.02), (0, 0, 1.06), abx.material("water", (0.02, 0.1, 0.25), roughness=0.05, alpha=0.92))
        core = (ms[B["chest"]] @ np.array([0.0, ks.CHEST_Y - 1.78, ks.RIDER_Z, 1.0]))[:3]
        rider.location = (-core[0], core[2], core[1])
        for o in objs:
            o.hide_render = True
        objs += [obj] + extra
        cam.location = at
        abx.look_at(cam, Vector(target))
        images.append(abx.render(scene, abx.PREVIEW_DIR / "koizilla" / f"{n:02d}.png", cam))
        labels.append(label)
        if water is not None:
            bpy.data.objects.remove(water)
    abx.contact_sheet(images, 3, abx.PREVIEW_DIR / "koizilla.jpg", labels)
    for p in images:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "koizilla").rmdir()
    for o in objs:
        o.hide_render = o is not objs[0]
        o.hide_viewport = o is not objs[0]
    abx.save_blend("koizilla")


if __name__ == "__main__":
    build()
