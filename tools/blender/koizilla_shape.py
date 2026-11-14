"""The Koizilla's shape (decision 127): signed-distance primitives, one per part of the body, each carried by a bone.

Round 19 remodelled the giant after the owner's reference pictures (visual reference only: the design is our own). The
body is no longer a set of tubes but one smooth mass: every part (the chest, the hump of the back, the shoulders, the
arms, the head, the snout and jaw, the crest's spikes, the drips of water on the arms, the column of water it stands
on) is a signed-distance shape, and the shapes are blended into each other with a smooth minimum, so the head grows
out of the hunched shoulders without a neck and the arms flow out of the shoulders like in the pictures. The mouth and
the hollow in the chest where the rider floats are carved out of it. The surface is found with marching cubes and then
thinned by Blender's decimation.

The same primitives give the skinning: every vertex is carried by the bones of the primitives whose surfaces are
nearest to it (`weights`), so a joint blends between its bones as smoothly as the shapes blend into each other.

Model space: y up, z forward, +x the giant's left; 3 units tall. This module is shared by build_koizilla.py (the model)
and needs only numpy.
"""
from __future__ import annotations

import math

import numpy as np

# ------------------------------------------------------------------ the skeleton (keep in step with client/render/KoizillaRig)

SHOULDER = np.array([0.76, 2.16, 0.0])
ELBOW = np.array([0.99, 1.42, 0.07])
WRIST = np.array([1.04, 0.72, 0.15])
KNUCKLE = np.array([1.06, 0.50, 0.19])
# the hanging hand: d runs from the wrist to the knuckles, the palm faces the body (-x for the left hand), "front" is the
# thumb's edge
HAND_D = (KNUCKLE - WRIST) / np.linalg.norm(KNUCKLE - WRIST)
PALM_N = np.array([-1.0, 0.0, 0.0])
_across = np.cross(HAND_D, PALM_N)
HAND_FRONT = -_across / np.linalg.norm(_across)
THUMB = WRIST + HAND_D * 0.07 + HAND_FRONT * 0.085 + PALM_N * 0.025
THUMB_D = HAND_D * 0.55 + HAND_FRONT * 0.55 + PALM_N * 0.45
THUMB_D = THUMB_D / np.linalg.norm(THUMB_D)
# the long whiskers that hang from the corners of the mouth (control points; the bones sit at 0, 2 and 4)
WHISKER = np.array([(0.245, 2.345, 0.43), (0.33, 2.33, 0.44), (0.40, 2.25, 0.45), (0.43, 2.12, 0.47), (0.41, 1.98, 0.485),
                    (0.37, 1.86, 0.49), (0.36, 1.74, 0.488), (0.39, 1.64, 0.48)])
CHEST_Y = 1.86
# the rider floats in the hollow in the chest, this far in front of the body's axis
RIDER_Z = 0.29
PALM = 0.16


def mirror(p) -> np.ndarray:
    return np.array([-p[0], p[1], p[2]])


BONES = [
    ("root", -1, (0.0, 0.0, 0.0)),
    ("hips", 0, (0.0, 1.00, 0.0)),
    ("belly", 1, (0.0, 1.38, 0.02)),
    ("chest", 2, (0.0, 1.78, 0.0)),
    ("neck", 3, (0.0, 2.22, 0.02)),
    ("head", 4, (0.0, 2.42, 0.14)),
    ("jaw", 5, (0.0, 2.36, 0.24)),
    ("crest", 5, (0.0, 2.86, 0.10)),
    ("upper_l", 3, tuple(SHOULDER)),
    ("fore_l", 8, tuple(ELBOW)),
    ("hand_l", 9, tuple(WRIST)),
    ("fingers_l", 10, tuple(KNUCKLE)),
    ("thumb_l", 10, tuple(THUMB)),
    ("upper_r", 3, tuple(mirror(SHOULDER))),
    ("fore_r", 13, tuple(mirror(ELBOW))),
    ("hand_r", 14, tuple(mirror(WRIST))),
    ("fingers_r", 15, tuple(mirror(KNUCKLE))),
    ("thumb_r", 15, tuple(mirror(THUMB))),
    ("barbel_l", 5, tuple(WHISKER[0])),
    ("barbel_l2", 18, tuple(WHISKER[2])),
    ("barbel_l3", 19, tuple(WHISKER[4])),
    ("barbel_r", 5, tuple(mirror(WHISKER[0]))),
    ("barbel_r2", 21, tuple(mirror(WHISKER[2]))),
    ("barbel_r3", 22, tuple(mirror(WHISKER[4]))),
]
B = {name: i for i, (name, _, _) in enumerate(BONES)}
HEAD = {name: np.array(h, dtype=float) for name, _, h in BONES}
L_UPPER = float(np.linalg.norm(ELBOW - SHOULDER))
L_FORE = float(np.linalg.norm(WRIST - ELBOW))


def side_bone(name: str, s: int) -> str:
    return name + ("_l" if s > 0 else "_r")


# ------------------------------------------------------------------ distance functions (vectorised over points P: (N, 3))

def rot_x(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]], dtype=float)


def rot_y(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]], dtype=float)


def rot_z(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]], dtype=float)


def rot_axis(axis, a):
    axis = np.asarray(axis, dtype=float)
    axis = axis / np.linalg.norm(axis)
    x, y, z = axis
    c, s, t = math.cos(a), math.sin(a), 1 - math.cos(a)
    return np.array([[t * x * x + c, t * x * y - s * z, t * x * z + s * y],
                     [t * x * y + s * z, t * y * y + c, t * y * z - s * x],
                     [t * x * z - s * y, t * y * z + s * x, t * z * z + c]], dtype=float)


def unit(v):
    v = np.asarray(v, dtype=float)
    n = np.linalg.norm(v)
    return v / n if n > 1e-12 else np.array([0.0, 1.0, 0.0])


def sd_ellipsoid(P, c, r, R=None):
    q = P - c
    if R is not None:
        q = q @ R
    k0 = np.linalg.norm(q / r, axis=-1)
    k1 = np.linalg.norm(q / (r * r), axis=-1)
    return k0 * (k0 - 1.0) / np.maximum(k1, 1e-9)


def sd_round_cone(P, a, b, r1, r2):
    """A capsule whose radius goes from r1 at a to r2 at b (exact; after Inigo Quilez)."""
    ba = b - a
    l2 = float(ba @ ba)
    rr = r1 - r2
    a2 = l2 - rr * rr
    il2 = 1.0 / l2
    pa = P - a
    y = pa @ ba
    z = y - l2
    w = pa * l2 - np.outer(y, ba)
    x2 = np.einsum("ij,ij->i", w, w)
    y2 = y * y * l2
    z2 = z * z * l2
    k = math.copysign(1.0, rr) * rr * rr * x2 if rr != 0 else np.zeros_like(x2)
    d_b = np.sqrt(x2 + z2) * il2 - r2
    d_a = np.sqrt(x2 + y2) * il2 - r1
    d_m = (np.sqrt(np.maximum(x2 * a2 * il2, 0.0)) + y * rr) * il2 - r1
    return np.where(np.sign(z) * a2 * z2 > k, d_b, np.where(np.sign(y) * a2 * y2 < k, d_a, d_m))


def smin(a, b, k):
    if k <= 0:
        return np.minimum(a, b)
    h = np.clip(0.5 + 0.5 * (b - a) / k, 0.0, 1.0)
    return b * (1 - h) + a * h - k * h * (1 - h)


def smax(a, b, k):
    return -smin(-a, -b, k)


class Prim:
    """One part of a shape: its distance function, a box it lies in, the bone that carries it and how softly it joins
    (k: the smooth minimum's width; blend: how far its bone's weight reaches into its neighbours)."""

    def __init__(self, fn, lo, hi, bone, k=0.06, blend=0.05, tag="skin", sub=False, flow=0.15):
        self.fn = fn
        self.lo = np.asarray(lo, dtype=float)
        self.hi = np.asarray(hi, dtype=float)
        self.bone = bone
        self.k = k
        self.blend = blend
        self.tag = tag
        self.sub = sub
        self.flow = flow

    def __call__(self, P):
        return self.fn(P)


def ell(c, r, bone, R=None, **kw) -> Prim:
    c = np.asarray(c, dtype=float)
    r = np.asarray(r, dtype=float)
    e = float(r.max())
    return Prim(lambda P, c=c, r=r, R=R: sd_ellipsoid(P, c, r, R), c - e, c + e, bone, **kw)


def cone(a, b, ra, rb, bone, **kw) -> Prim:
    a = np.asarray(a, dtype=float)
    b = np.asarray(b, dtype=float)
    lo = np.minimum(a - ra, b - rb)
    hi = np.maximum(a + ra, b + rb)
    if abs(ra - rb) < 1e-6:
        rb = ra * 0.9999
    return Prim(lambda P, a=a, b=b, ra=ra, rb=rb: sd_round_cone(P, a, b, ra, rb), lo, hi, bone, **kw)


def chain(points, radii, bone, thin=None, flatten=1.0, **kw) -> Prim:
    """A tapering tube along a polyline. With {thin} (an axis) and {flatten} > 1 it is squeezed along that axis into a
    blade (the crest's spikes, the fins)."""
    pts = np.asarray(points, dtype=float)
    rad = np.asarray(radii, dtype=float)
    o = pts[0].copy()
    t = None if thin is None else unit(thin)

    def stretch(P):
        if t is None or flatten == 1.0:
            return P
        return P + (flatten - 1.0) * np.outer((P - o) @ t, t)

    spts = stretch(pts)

    def fn(P):
        Q = stretch(P)
        d = None
        for i in range(len(spts) - 1):
            r1, r2 = rad[i], rad[i + 1]
            if abs(r1 - r2) < 1e-6:
                r2 = r1 * 0.9999
            di = sd_round_cone(Q, spts[i], spts[i + 1], r1, r2)
            d = di if d is None else np.minimum(d, di)
        return d

    lo = (pts - rad[:, None]).min(axis=0)
    hi = (pts + rad[:, None]).max(axis=0)
    return Prim(fn, lo, hi, bone, **kw)


# ------------------------------------------------------------------ the body

def _curve(root, direction, back, height, n=7, curl=0.35):
    """Points of a spike: from root along direction, bending towards back as it rises."""
    pts = []
    for i in range(n):
        t = i / (n - 1)
        pts.append(root + direction * height * t + back * height * curl * t * t)
    return np.array(pts)


def ell_along(a, b, t, r_across, r_along, bone, **kw) -> Prim:
    """An ellipsoid lying along the segment a-b at fraction t, long in that direction."""
    a = np.asarray(a, dtype=float)
    b = np.asarray(b, dtype=float)
    y = unit(b - a)
    x = unit(np.cross(y, [0.0, 0.0, 1.0])) if abs(y[2]) < 0.9 else unit(np.cross(y, [1.0, 0.0, 0.0]))
    z = np.cross(x, y)
    return ell(a + (b - a) * t, (r_across, r_along, r_across), bone, R=np.stack([x, y, z], axis=1), **kw)


def body_prims() -> tuple[list[Prim], list[Prim]]:
    """The giant without its hands and whiskers: (unions, subtractions)."""
    U: list[Prim] = []
    S: list[Prim] = []
    # the trunk: a deep chest, a hump of a back rising behind the head, a belly and a narrow waist on a column of water
    U.append(ell((0, 1.90, 0.02), (0.58, 0.52, 0.40), "chest", k=0.12, blend=0.10))
    U.append(ell((0, 2.34, -0.16), (0.55, 0.42, 0.38), "chest", k=0.16, blend=0.10))
    U.append(ell((0, 1.50, 0.06), (0.46, 0.40, 0.36), "belly", k=0.16, blend=0.12))
    U.append(ell((0, 1.18, 0.02), (0.36, 0.28, 0.31), "hips", k=0.16, blend=0.12))
    U.append(cone((0, 1.00, 0.0), (0, 0.26, 0.0), 0.34, 0.46, "root", k=0.20, blend=0.14, tag="column", flow=0.55))
    U.append(ell((0, 0.14, 0.0), (0.56, 0.13, 0.50), "root", k=0.18, blend=0.10, tag="column", flow=0.7))
    # neck (hidden in the hump) and head: a broad koi head sunk between the shoulders, its snout and jaw, cheeks, an angry brow
    U.append(ell((0, 2.40, 0.06), (0.38, 0.26, 0.32), "neck", k=0.16, blend=0.10))
    U.append(ell((0, 2.56, 0.18), (0.42, 0.36, 0.36), "head", k=0.12, blend=0.06, tag="head", flow=0.0))
    U.append(ell((0, 2.74, 0.40), (0.20, 0.13, 0.13), "head", k=0.07, blend=0.04, tag="head", flow=0.0))
    U.append(ell((0, 2.40, 0.40), (0.30, 0.08, 0.17), "head", k=0.06, blend=0.03, tag="head", flow=0.0))
    U.append(ell((0, 2.29, 0.33), (0.28, 0.065, 0.20), "jaw", k=0.05, blend=0.03, tag="jaw", flow=0.0))
    U.append(ell((0, 2.23, 0.21), (0.30, 0.10, 0.22), "jaw", k=0.09, blend=0.05, tag="jaw", flow=0.0))
    for s in (1, -1):
        U.append(ell((s * 0.30, 2.46, 0.32), (0.15, 0.15, 0.15), "head", k=0.08, blend=0.04, tag="head", flow=0.0))
        U.append(ell((s * 0.165, 2.695, 0.45), (0.14, 0.038, 0.06), "head", R=rot_z(s * 0.35), k=0.07, blend=0.03, tag="head",
                     flow=0.0))
    # shoulders hunched up to the sides of the head, and long heavy arms
    for s in (1, -1):
        sh, el, wr = SHOULDER * [s, 1, 1], ELBOW * [s, 1, 1], WRIST * [s, 1, 1]
        d = unit(wr - el)
        upper, fore = side_bone("upper", s), side_bone("fore", s)
        U.append(ell((s * 0.42, 2.34, -0.04), (0.36, 0.28, 0.32), "chest", R=rot_z(-s * 0.45), k=0.16, blend=0.12))
        U.append(ell(sh + [s * 0.02, 0.0, 0.0], (0.25, 0.25, 0.25), upper, k=0.14, blend=0.12))
        U.append(ell((s * 0.26, 2.00, 0.22), (0.28, 0.22, 0.20), "chest", k=0.12, blend=0.08))
        U.append(cone(sh, el, 0.22, 0.165, upper, k=0.12, blend=0.07))
        U.append(ell_along(sh, el, 0.42, 0.20, 0.30, upper, k=0.10, blend=0.06))
        U.append(cone(el, wr - d * 0.03, 0.175, 0.115, fore, k=0.10, blend=0.06))
        U.append(ell_along(el, wr, 0.30, 0.19, 0.30, fore, k=0.12, blend=0.07))
        U.append(ell(el, (0.16, 0.16, 0.16), fore, k=0.06, blend=0.06))
        # water dripping off the arm: rounded drops hanging from the elbow and the back of the forearm
        for t, out, ln in ((0.0, 0.15, 0.17), (0.3, 0.16, 0.13), (0.55, 0.14, 0.11), (0.78, 0.115, 0.09)):
            base = el + (wr - el) * t + np.array([s * out * 0.55, 0.0, -out * 0.8])
            tip = base + np.array([s * 0.015, -ln, -0.03])
            U.append(cone(base, tip, 0.045, 0.009, fore, k=0.04, blend=0.03, tag="drip", flow=0.8))
        base = sh + (el - sh) * 0.75 + np.array([s * 0.14, 0.0, -0.11])
        U.append(cone(base, base + np.array([s * 0.01, -0.13, -0.03]), 0.045, 0.009, upper, k=0.04, blend=0.03, tag="drip",
                      flow=0.8))
    # the crest: flame-like spikes along the top of the head, the middle ones the tallest, curving back; two smaller horns
    # leaning out at the front
    for z0, h, lean, curl in ((0.40, 0.18, 0.25, 0.30), (0.30, 0.29, 0.05, 0.40), (0.18, 0.37, -0.15, 0.45),
                              (0.06, 0.33, -0.35, 0.50), (-0.06, 0.24, -0.55, 0.50)):
        y0 = 2.56 + 0.36 * math.sqrt(max(0.0, 1 - ((z0 - 0.18) / 0.36) ** 2)) - 0.04
        if z0 > 0.34:
            y0 = max(y0, 2.83)
        direction = unit([0.0, 1.0, lean])
        pts = _curve(np.array([0.0, y0, z0]), direction, np.array([0.0, -0.15, -1.0]), h, curl=curl)
        rad = np.array([0.058, 0.052, 0.045, 0.036, 0.026, 0.014, 0.004]) * (0.75 + h)
        U.append(chain(pts, rad, "crest", thin=(1, 0, 0), flatten=2.7, k=0.05, blend=0.05, tag="crest", flow=0.3))
    for s in (1, -1):
        root = np.array([s * 0.15, 2.80, 0.33])
        direction = unit([s * 0.55, 1.0, -0.1])
        pts = _curve(root, direction, np.array([s * 0.4, -0.2, -1.0]), 0.16, curl=0.4)
        rad = np.array([0.042, 0.038, 0.032, 0.024, 0.017, 0.009, 0.003])
        U.append(chain(pts, rad, "crest", thin=np.cross(direction, [0, 0, 1]), flatten=2.4, k=0.04, blend=0.04, tag="crest",
                       flow=0.3))
    # the ridge of fins running down the hump of the back
    for y, h in ((2.62, 0.15), (2.48, 0.14), (2.33, 0.13), (2.17, 0.11), (2.01, 0.09), (1.86, 0.07)):
        if y > 2.1:
            z = -0.16 - 0.38 * math.sqrt(max(0.0, 1 - ((y - 2.34) / 0.42) ** 2)) + 0.03
        else:
            z = 0.02 - 0.40 * math.sqrt(max(0.0, 1 - ((y - 1.90) / 0.52) ** 2)) + 0.03
        z = min(z, -0.32)
        root = np.array([0.0, y, z])
        direction = unit([0.0, 0.55, -1.0])
        pts = _curve(root, direction, np.array([0.0, -1.0, -0.2]), h, curl=0.35)
        rad = np.array([0.04, 0.036, 0.03, 0.023, 0.016, 0.009, 0.003]) * (0.6 + h * 3)
        U.append(chain(pts, rad, "neck" if y > 2.25 else "chest", thin=(1, 0, 0), flatten=2.6, k=0.04, blend=0.04, tag="fin",
                       flow=0.3))
    # carved out: the mouth (a slit between the upper lip and the jaw) and the hollow in the chest where the rider floats
    S.append(ell((0, 2.338, 0.43), (0.26, 0.016, 0.19), "head", k=0.008, tag="mouth", sub=True, flow=0.0))
    S.append(ell((0, CHEST_Y, 0.49), (0.19, 0.19, 0.19), "chest", k=0.05, tag="recess", sub=True, flow=0.0))
    return U, S


def hand_prims(s: int = 1) -> list[Prim]:
    """One hand (left for s = 1): a palm, three clawed fingers, a clawed thumb and webbing, joined to the wrist."""
    sv = np.array([s, 1, 1])
    W, K = WRIST * sv, KNUCKLE * sv
    d = HAND_D * sv
    n_p = PALM_N * sv
    front = HAND_FRONT * sv
    fore, hand, fingers, thumb = side_bone("fore", s), side_bone("hand", s), side_bone("fingers", s), side_bone("thumb", s)
    U: list[Prim] = []
    # the cuff reaches back into the forearm (and follows it), the palm is broad and flat
    U.append(cone(W - d * 0.07, W + d * 0.05, 0.098, 0.088, fore, k=0.03, blend=0.05))
    frame = np.stack([d, front, -n_p], axis=1)  # local x along the hand, y across, z out of the back
    U.append(ell(W + d * 0.13 - n_p * 0.004, (0.135, 0.105, 0.052), hand, R=frame, k=0.05, blend=0.04))
    # knuckle ridge on the back of the hand
    U.append(ell(K - d * 0.02 - n_p * 0.02, (0.04, 0.10, 0.04), hand, R=frame, k=0.04, blend=0.03))
    # three fingers, curled a little towards the palm at rest, each ending in a claw
    tips = []
    for j, off in enumerate((-0.068, 0.0, 0.068)):
        base = K + front * off + n_p * 0.005
        bend = unit(d + n_p * 0.22)
        mid = base + d * 0.12 + front * off * 0.15
        tip = mid + bend * 0.105
        claw_end = tip + unit(bend + n_p * 0.55) * 0.075
        r = 0.043 if j == 1 else 0.039
        U.append(cone(base, mid, r, r * 0.86, fingers, k=0.025, blend=0.03))
        U.append(cone(mid, tip, r * 0.86, r * 0.66, fingers, k=0.02, blend=0.03))
        U.append(cone(tip - bend * 0.01, claw_end, r * 0.62, 0.004, fingers, k=0.012, blend=0.02, tag="claw"))
        tips.append((base, mid, tip))
    # webbing between the fingers, a thin membrane down to their middle joints
    for (b1, m1, _), (b2, m2, _) in zip(tips, tips[1:]):
        c = (b1 + b2 + m1 + m2) / 4 - d * 0.015
        across = unit(b2 - b1)
        R = np.stack([d, across, np.cross(d, across)], axis=1)
        U.append(ell(c, (0.075, 0.05, 0.013), fingers, R=R, k=0.02, blend=0.02, tag="web"))
    # the thumb, opposite the fingers
    t_mid = THUMB * sv + THUMB_D * sv * 0.10
    t_tip = t_mid + unit(THUMB_D * sv + n_p * 0.3) * 0.08
    U.append(cone(THUMB * sv - THUMB_D * sv * 0.04, t_mid, 0.048, 0.04, thumb, k=0.04, blend=0.04))
    U.append(cone(t_mid, t_tip, 0.04, 0.03, thumb, k=0.02, blend=0.03))
    U.append(cone(t_tip - THUMB_D * sv * 0.01, t_tip + unit(THUMB_D * sv + n_p * 0.8) * 0.065, 0.028, 0.004, thumb, k=0.012,
                  blend=0.02, tag="claw"))
    return U


# ------------------------------------------------------------------ evaluation

def evaluate(prims: list[Prim], subs: list[Prim], P: np.ndarray) -> np.ndarray:
    """The blended distance at points P (unions in order, then the subtractions)."""
    d = np.full(len(P), 1e3)
    for p in prims:
        d = smin(d, p(P), p.k)
    for p in subs:
        d = smax(d, -p(P), p.k)
    return d


def grid_sdf(prims: list[Prim], subs: list[Prim], lo, hi, h: float):
    """The blended distance on a grid from lo to hi with spacing h. Each primitive is only evaluated in its own box."""
    lo = np.asarray(lo, dtype=float)
    shape = tuple(int(math.ceil((hi[i] - lo[i]) / h)) + 1 for i in range(3))
    vol = np.full(shape, 1.0, dtype=np.float32)

    def block(p: Prim):
        a = np.maximum(np.floor((p.lo - p.k - 0.02 - lo) / h).astype(int), 0)
        b = np.minimum(np.ceil((p.hi + p.k + 0.02 - lo) / h).astype(int) + 1, shape)
        if np.any(b <= a):
            return None, None
        axes = [lo[i] + np.arange(a[i], b[i]) * h for i in range(3)]
        X, Y, Z = np.meshgrid(*axes, indexing="ij")
        P = np.stack([X.ravel(), Y.ravel(), Z.ravel()], axis=1)
        return (slice(a[0], b[0]), slice(a[1], b[1]), slice(a[2], b[2])), P

    for p in prims:
        sl, P = block(p)
        if sl is None:
            continue
        cur = vol[sl].ravel().astype(np.float64)
        vol[sl] = smin(cur, p(P), p.k).reshape(vol[sl].shape).astype(np.float32)
    for p in subs:
        sl, P = block(p)
        if sl is None:
            continue
        cur = vol[sl].ravel().astype(np.float64)
        vol[sl] = smax(cur, -p(P), p.k).reshape(vol[sl].shape).astype(np.float32)
    return vol, lo


def weights(prims: list[Prim], subs: list[Prim], P: np.ndarray, extra=None):
    """Up to four bones per point with weights summing to 1, from how near each primitive's surface is (the nearest
    carries most, neighbours within their blend width share), and the tag and flow of the nearest primitive."""
    n = len(P)
    D = np.stack([p(P) for p in prims], axis=1)
    dmin = D.min(axis=1, keepdims=True)
    blends = np.array([p.blend for p in prims])[None, :]
    W = np.exp(-np.maximum(D - dmin, 0.0) / blends)
    bone_ids = np.array([B[p.bone] for p in prims])
    per_bone = np.zeros((n, len(BONES)))
    for j, b in enumerate(bone_ids):
        per_bone[:, b] += W[:, j]
    if extra is not None:
        per_bone = extra(P, per_bone)
    order = np.argsort(-per_bone, axis=1)[:, :4]
    top = np.take_along_axis(per_bone, order, axis=1)
    top[top < 0.02 * top[:, :1]] = 0.0
    top = top / top.sum(axis=1, keepdims=True)
    nearest = D.argmin(axis=1)
    tags = np.array([prims[j].tag for j in nearest], dtype=object)
    flow = np.array([prims[j].flow for j in nearest])
    # a point on a carved surface takes the carving's tag (the mouth, the hollow)
    for p in subs:
        ds = np.abs(p(P))
        on = ds < 0.012
        tags[on] = p.tag
        flow[on] = p.flow
    return order.astype(np.int32), top, tags, flow


def jaw_split(P: np.ndarray, per_bone: np.ndarray) -> np.ndarray:
    """Below the mouth's slit the head belongs to the jaw, above it to the head: a clean split, so the jaw opens."""
    y, z, ax = P[:, 1], P[:, 2], np.abs(P[:, 0])

    def ss(a, b, x):
        t = np.clip((x - a) / (b - a), 0.0, 1.0)
        return t * t * (3 - 2 * t)

    region = ss(0.16, 0.24, z) * ss(0.36, 0.30, ax) * ss(2.18, 2.24, y) * ss(2.46, 2.40, y)
    jaw = ss(2.342, 2.330, y)
    total = per_bone.sum(axis=1)
    hj = per_bone[:, B["head"]] + per_bone[:, B["jaw"]]
    out = per_bone.copy()
    out[:, B["jaw"]] = per_bone[:, B["jaw"]] * (1 - region) + region * hj * jaw
    out[:, B["head"]] = per_bone[:, B["head"]] * (1 - region) + region * hj * (1 - jaw)
    out = np.maximum(out, 0.0)
    out *= (total / np.maximum(out.sum(axis=1), 1e-9))[:, None]
    return out
