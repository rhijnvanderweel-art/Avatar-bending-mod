"""Phoenix Dive's firebird, modelled in Blender (decision 125).

The old bird was a handful of stretched fire balls. This one is a phoenix: a hooked beak on a small head carried on a
long curved neck, a crest of plumes streaming back from the crown, a deep-chested body, two great wings whose flight
feathers are separate blades of flame (long splayed primaries at the tips, a row of secondaries behind the arm), tucked
talons, and a train of nine tail plumes several times the body's length, the longest three ending in a flared "eye"
like a peacock's.

It is one animated mesh (.abm) holding two loops with the same vertices, which the game blends:

- **Flight** (frames 0-23): a full wing beat. The stroke down is quicker than the stroke up; the outer wing lags the
  inner one and droops and folds a little on the way up; every feather bends against the air (its tip trails the
  beat); the body rides up on the down stroke while the head stays level; the tail plumes carry waves that run from the
  root to the tips, each plume out of step with its neighbours.
  The plumes twist along their length, so they show a broad side from wherever they are seen.
- **Stoop** (frames 24-35): the wings half folded and swept back like a diving falcon's, the neck stretched out
  straight, the feathers trembling in the rush of air, the tail streaming straight behind in tight fast ripples.

Phoenix space: x across the span, y up, z forward; the half span is about 1.2 (the game scales it). As with the Fire
Bow, vertex colours are only brightness and opacity (white-hot at the feather roots and along the body, fading out
towards the tips) and the colour comes from the flame texture, so one mesh serves orange and blue fire.

The shape is original: a long-necked firebird with a peacock's train, not any existing design. Writes
models/mesh/phoenix.abm, tools/blender/blend/phoenix.blend and tools/blender/previews/phoenix.jpg.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
from flame_kit import BLUE, ORANGE, flame_texture, save_png, to_blender  # noqa: E402

import bpy  # noqa: E402
from mathutils import Vector, noise  # noqa: E402

FLAP = 24
DIVE = 12
FRAMES = FLAP + DIVE
TEX = abx.ASSETS / "textures/entity/fire"
MESH = abx.ASSETS / "models/mesh"
ARM, HAND = 0.46, 0.62
UP = np.array([0.0, 1.0, 0.0])


def rad(d: float) -> float:
    return math.radians(d)


def smooth(x: float) -> float:
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


def unit(v):
    v = np.asarray(v, dtype=float)
    return v / max(1e-9, np.linalg.norm(v))


def clock(f: int) -> float:
    """Where frame f is in its own loop, 0..1."""
    return f / FLAP if f < FLAP else (f - FLAP) / DIVE


def lnoise(x: float, y: float, f: int, speed: float = 1.0, seed: float = 0.0) -> float:
    """Noise in -1..1 that loops over the frame's own loop (time runs round a circle)."""
    a = 2 * math.pi * clock(f)
    return noise.noise(Vector((x + seed, y + math.cos(a) * speed, math.sin(a) * speed + seed * 0.37 + (0.0 if f < FLAP else 9.1))))


def pose(f: int) -> dict:
    """The bird's skeleton in frame f: wing angles, how folded it is, the body's bob."""
    if f < FLAP:
        th = 2 * math.pi * f / FLAP
        # the stroke down is quicker than the stroke up
        tw = th + 0.4 * math.sin(th)
        up = max(0.0, math.cos(tw))  # 1 in the middle of the up stroke
        return {
            "dive": 0.0,
            "alpha": rad(4) + rad(38) * math.sin(tw),            # the inner wing's lift
            "beta": rad(36) * math.sin(tw - 0.9) - rad(16) * up,  # the outer wing lags, and droops on the way up
            "sweep": rad(-5) + rad(7) * math.cos(tw),
            "fold": 0.16 * up,
            "vel": math.cos(tw),                                 # how fast the wing is going up
            "bob": 0.04 * math.sin(tw + math.pi * 0.85),
            "pitch": rad(3) * math.sin(tw + 1.2),
        }
    ps = 2 * math.pi * (f - FLAP) / DIVE
    return {
        "dive": 1.0,
        "alpha": rad(16) + rad(1.5) * math.sin(ps),
        "beta": rad(-12) + rad(2.5) * math.sin(2 * ps + 1.0),
        "sweep": rad(22),
        "fold": 0.6 + 0.03 * math.sin(ps),
        "vel": 0.0,
        "bob": 0.006 * math.sin(2 * ps),
        "pitch": 0.0,
    }


class Mesh:
    """Vertices (per frame), UVs, brightness and triangles, written straight to the .abm format."""

    def __init__(self):
        self.frames = [[] for _ in range(FRAMES)]
        self.uv = []
        self.bright = []
        self.tris = []

    def vert(self, at, uv, bright) -> int:
        """at(f) -> position in frame f; bright: grey 0..255, or (grey, alpha)."""
        i = len(self.uv)
        for f in range(FRAMES):
            self.frames[f].append(tuple(float(c) for c in at(f)))
        self.uv.append(uv)
        self.bright.append(bright if isinstance(bright, tuple) else (bright, 255))
        return i

    def tri(self, a, b, c, both=True):
        self.tris.append((a, b, c))
        if both:
            self.tris.append((a, c, b))

    def quad(self, a, b, c, d, both=True):
        self.tri(a, b, c, both)
        self.tri(a, c, d, both)

    def normals(self, f):
        p = np.array(self.frames[f])
        n = np.zeros_like(p)
        for a, b, c in self.tris[::2]:
            fn = np.cross(p[b] - p[a], p[c] - p[a])
            n[a] += fn
            n[b] += fn
            n[c] += fn
        ln = np.linalg.norm(n, axis=1, keepdims=True)
        return n / np.maximum(ln, 1e-9)

    def write(self, path: Path):
        colors = [(int(a) << 24) | (int(b) << 16) | (int(b) << 8) | int(b) for b, a in self.bright]
        frames_pos = [[tuple(v) for v in fr] for fr in self.frames]
        frames_nrm = [[tuple(v) for v in self.normals(f)] for f in range(FRAMES)]
        worst = max(abs(c) for fr in frames_pos for v in fr for c in v)
        assert worst < 3.9, f"{path.name}: a position reaches {worst:.2f}"
        abx.write_abm(path, self.uv, colors, frames_pos, frames_nrm, self.tris)
        print(f"{path.name}: {len(self.uv)} vertices, {len(self.tris)} triangles, {FRAMES} frames")


def catmull(pts, u: float):
    n = len(pts)
    i = min(n - 2, int(u))
    t = u - i
    p0, p1, p2, p3 = pts[max(0, i - 1)], pts[i], pts[i + 1], pts[min(n - 1, i + 2)]
    t2, t3 = t * t, t * t * t
    return 0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3)


def tube(m: Mesh, centre, radius, rings: int, sides: int, u0: float, u1: float, v_len: float, bright, wobble=0.0, seed=0.0, cap=True):
    """A tube along centre(f, t) (t 0..1) with radius(t) -> (across, up); bright(t) -> grey or (grey, alpha)."""
    idx = []
    for i in range(rings):
        t = i / (rings - 1)
        ring = []
        for k in range(sides):
            th = 2 * math.pi * k / sides

            def at(f, t=t, th=th, i=i, k=k):
                c = np.asarray(centre(f, t))
                tan = unit(np.asarray(centre(f, min(1.0, t + 0.02))) - np.asarray(centre(f, max(0.0, t - 0.02))))
                side = unit(np.cross(UP, tan)) if abs(tan[1]) < 0.95 else np.array([1.0, 0.0, 0.0])
                up = np.cross(tan, side)
                rx, ry = radius(t)
                w = 1.0 + wobble * lnoise(i * 0.6, k * 0.9, f, 1.3, seed)
                return c + side * math.cos(th) * rx * w + up * math.sin(th) * ry * w

            ring.append(m.vert(at, (u0 + (u1 - u0) * k / sides, t * v_len), bright(t)))
        idx.append(ring)
    for i in range(rings - 1):
        for k in range(sides):
            k2 = (k + 1) % sides
            m.quad(idx[i][k], idx[i][k2], idx[i + 1][k2], idx[i + 1][k], both=False)
    if cap:
        b = bright(1.0)
        b = b if isinstance(b, tuple) else (b, 255)
        tip = m.vert(lambda f: centre(f, 1.0), ((u0 + u1) / 2, v_len), (int(b[0] * 0.8), int(b[1] * 0.7)))
        for k in range(sides):
            m.tri(idx[-1][k], idx[-1][(k + 1) % sides], tip, both=False)
    return idx


def blade(m: Mesh, root, direction, normal, length, width, segs: int, u0: float, u1: float, bright_root=255, alpha_tip=40,
          bend=None, eye: float = 0.0, twist: float = 0.0):
    """A feather or plume: a flat tapering strip from root(f) along direction(f, s), {length} long and {width} broad
    at its broadest, cambered a little; bend(f, s) -> offset. With {eye}, it swells into a flare near its end; with
    {twist} (radians at the tip) it turns about its own length, so it shows its broad side from every direction."""
    rows = []
    for i in range(segs + 1):
        s = i / segs
        # a leaf: quickly to full breadth, then a long taper to a point
        w = (0.3 + 0.7 * smooth(s / 0.22)) * (1 - s ** 2.6) ** 0.9
        if eye > 0:
            w += eye * math.exp(-((s - 0.86) / 0.07) ** 2)
        w *= width
        row = []
        for j, off in enumerate((-1.0, 0.0, 1.0)):

            def at(f, s=s, w=w, off=off):
                d = unit(direction(f, s))
                n = unit(normal(f))
                across = unit(np.cross(d, n))
                if twist:
                    n2 = unit(np.cross(across, d))
                    across = across * math.cos(twist * s) + n2 * math.sin(twist * s)
                    n = unit(np.cross(across, d))
                p = np.asarray(root(f)) + path_point(direction, f, s) * length
                if bend is not None:
                    p = p + np.asarray(bend(f, s))
                # the shaft stands a little proud of the vane
                return p + across * off * w + n * (0.18 * w if off == 0.0 else 0.0)

            grey = int(bright_root - (bright_root - 150) * s)
            alpha = int(255 - (255 - alpha_tip) * s ** 1.6)
            u = u0 + (u1 - u0) * (0.5 + 0.5 * off)
            row.append(m.vert(at, (u, s * length * 2.2), (grey if off == 0.0 else int(grey * 0.86), alpha)))
        rows.append(row)
    for i in range(segs):
        a, b = rows[i], rows[i + 1]
        m.quad(a[0], a[1], b[1], b[0])
        m.quad(a[1], a[2], b[2], b[1])


def path_point(direction, f: int, s: float, steps: int = 6):
    """Where a curve that follows direction(f, s) has got to at s (unit length at s = 1)."""
    p = np.zeros(3)
    n = max(1, int(round(s * steps)))
    for k in range(n):
        p += unit(direction(f, (k + 0.5) * s / n)) * (s / n)
    return p


# ===================================================================== the skeleton

def body_lift(f: int) -> float:
    return pose(f)["bob"]


def spine(f: int, t: float):
    """The body's centre line from the tail root (t = 0) through the chest and up the neck to the head (t = 1)."""
    p = pose(f)
    d = p["dive"]
    b = p["bob"]
    fly = [(0.0, 0.0, -0.38), (0.0, -0.01, -0.2), (0.0, -0.02, 0.0), (0.0, 0.005, 0.18), (0.0, 0.085, 0.31), (0.0, 0.2, 0.39),
           (0.0, 0.285, 0.5), (0.0, 0.29, 0.63)]
    stoop = [(0.0, 0.01, -0.38), (0.0, 0.0, -0.2), (0.0, -0.015, 0.0), (0.0, 0.0, 0.18), (0.0, 0.015, 0.33), (0.0, 0.03, 0.49),
             (0.0, 0.035, 0.64), (0.0, 0.03, 0.78)]
    pts = []
    for i, (a, s) in enumerate(zip(fly, stoop)):
        q = np.array(a) * (1 - d) + np.array(s) * d
        # the body rides the wing beat; the head hardly moves
        q[1] += b * (1.0 - 0.85 * smooth((i - 3) / 4))
        pts.append(q)
    return catmull(pts, t * (len(pts) - 1))


def body_radius(t: float):
    keys = [(0.0, 0.024), (0.14, 0.066), (0.3, 0.094), (0.44, 0.098), (0.56, 0.062), (0.68, 0.038), (0.82, 0.03), (0.92, 0.038),
            (1.0, 0.05)]
    for (ta, ra), (tb, rb) in zip(keys, keys[1:]):
        if t <= tb:
            r = ra + (rb - ra) * smooth((t - ta) / (tb - ta))
            return r, r * (1.12 if t < 0.6 else 1.0)
    return keys[-1][1], keys[-1][1]


def wing(f: int, sgn: float):
    """Shoulder, wrist and tip of a wing, and the directions of its two bones."""
    p = pose(f)
    shoulder = np.array([sgn * 0.07, 0.03 + p["bob"], 0.14])
    sw_in = p["sweep"] + rad(34) * p["fold"]
    sw_out = p["sweep"] + rad(74) * p["fold"]
    a, b = p["alpha"], p["beta"]
    d_in = np.array([sgn * math.cos(a) * math.cos(sw_in), math.sin(a), -math.sin(sw_in) * math.cos(a)])
    d_out = np.array([sgn * math.cos(b) * math.cos(sw_out), math.sin(b), -math.sin(sw_out) * math.cos(b)])
    wrist = shoulder + d_in * ARM
    tip = wrist + d_out * HAND * (1 - 0.12 * p["fold"])
    return shoulder, wrist, tip, d_in, d_out


def wing_frame(d, elev: float, sgn: float):
    """Across a wing bone: its trailing direction (back, or in towards the body when folded) and the wing's normal."""
    up0 = np.array([-sgn * math.sin(elev), math.cos(elev), 0.0])
    back = unit(-sgn * np.cross(d, up0))
    return back, unit(np.cross(back, d)) * sgn


# ===================================================================== building

def build_phoenix() -> Mesh:
    m = Mesh()

    # ---- body and neck: a white-hot core ...
    tube(m, spine, body_radius, 26, 8, 0.0, 0.5, 1.2, lambda t: 255, wobble=0.05, seed=1.0, cap=False)
    # ... inside a sheath of flame
    tube(m, spine, lambda t: tuple(r * 1.32 + 0.012 for r in body_radius(t)), 22, 8, 0.5, 1.0, 1.2, lambda t: (190, 150), wobble=0.2,
         seed=4.0, cap=False)

    # ---- head: the hooked beak
    def beak(f, t):
        head = spine(f, 1.0)
        fwd = unit(spine(f, 1.0) - spine(f, 0.97))
        down = np.array([0.0, -1.0, 0.0])
        return head + fwd * (0.02 + 0.13 * t) + down * (0.012 + 0.05 * t * t * t)

    tube(m, beak, lambda t: (0.036 * (1 - t) ** 0.8 + 0.002, 0.03 * (1 - t) ** 0.8 + 0.002), 6, 6, 0.0, 0.5, 0.3, lambda t: 255, cap=True)

    # ---- the crest: plumes streaming back from the crown
    for j, (side, lift, length) in enumerate(((0.0, 0.7, 0.46), (-0.3, 0.56, 0.38), (0.3, 0.56, 0.38), (-0.6, 0.38, 0.28), (0.6, 0.38, 0.28))):

        def croot(f, side=side):
            return spine(f, 0.97) + np.array([side * 0.03, 0.045, -0.01])

        def cdir(f, s, side=side, lift=lift, j=j):
            d = pose(f)["dive"]
            sway = 0.25 * lnoise(s * 1.5, j * 2.0, f, 1.0, 30.0)
            # up and back off the crown, laid flat along the neck in a stoop
            return np.array([side * 0.7 + sway * s, lift * (1 - 0.8 * d) * (1 - 0.7 * s) + 0.05, -(0.8 + 0.6 * d + s)])

        blade(m, croot, cdir, lambda f: np.array([0.0, 1.0, 0.3]), length, 0.026, 6, 0.5, 1.0, 250, 30, twist=0.9 * (1 if j % 2 else -1))

    # ---- the wings
    for sgn in (1.0, -1.0):
        # the arm: the wing's leading edge
        def arm(f, t, sgn=sgn):
            shoulder, wrist, tip, _, _ = wing(f, sgn)
            k = ARM / (ARM + HAND)
            # the wrist stands a little forward of the straight line, as a bird's does
            bulge = np.array([0.0, 0.0, 0.035 * math.sin(math.pi * min(1.0, t / k) * 0.5) * (1 - smooth((t - k) / (1 - k)))])
            if t <= k:
                return shoulder + (wrist - shoulder) * (t / k) + bulge
            return wrist + (tip - wrist) * ((t - k) / (1 - k)) + bulge

        tube(m, arm, lambda t: (0.04 * (1 - 0.75 * t) + 0.006, 0.034 * (1 - 0.75 * t) + 0.005), 12, 6, 0.0, 0.5, 1.0, lambda t: 255,
             wobble=0.08, seed=10.0 + sgn)

        # the flight feathers, from the innermost secondary out to the leading primary
        count = 17
        feathers = []
        for j in range(count):
            q = j / (count - 1)           # 0 at the body .. 1 at the wing tip
            on_hand = q > 0.44
            if on_hand:
                h = (q - 0.44) / 0.56     # along the hand
                fan = rad(84) - rad(74) * h ** 1.15   # from across the wing round to nearly along it
                length = 0.46 + 0.3 * math.sin(math.pi * (0.25 + 0.6 * h))
                width = 0.07 - 0.014 * h
            else:
                h = q / 0.44              # along the arm
                fan = rad(104) - rad(20) * h
                length = 0.34 + 0.12 * h
                width = 0.08
            feathers.append((q, on_hand, h, fan, length, width))

        def feather_root(f, q, on_hand, h, sgn=sgn):
            shoulder, wrist, tip, _, _ = wing(f, sgn)
            return wrist + (tip - wrist) * h if on_hand else shoulder + (wrist - shoulder) * h

        def feather_dir(f, s, on_hand, fan, q, sgn=sgn):
            p = pose(f)
            _, _, _, d_in, d_out = wing(f, sgn)
            d = d_out if on_hand else d_in
            back, _ = wing_frame(d, p["beta"] if on_hand else p["alpha"], sgn)
            # folded, the primaries close up like a fan
            ang = fan + (rad(96) - fan) * 0.75 * p["fold"] if on_hand else fan
            flutter = 0.05 * lnoise(q * 9.0, s * 2.0, f, 1.4, 50.0 + sgn) * s * (1.0 + 2.0 * p["dive"])
            return math.cos(ang) * d + math.sin(ang) * back + np.array([0.0, flutter, 0.0])

        def feather_normal(f, on_hand, sgn=sgn):
            p = pose(f)
            _, _, _, d_in, d_out = wing(f, sgn)
            _, n = wing_frame(d_out if on_hand else d_in, p["beta"] if on_hand else p["alpha"], sgn)
            return n

        def feather_bend(f, s, q, length, on_hand, sgn=sgn):
            # the feather gives against the air: its tip trails the beat, the more the further out it sits
            p = pose(f)
            n = feather_normal(f, on_hand)
            return -n * p["vel"] * 0.16 * length * s * s * (0.4 + 0.6 * q)

        for q, on_hand, h, fan, length, width in feathers:
            blade(m, lambda f, q=q, on_hand=on_hand, h=h: feather_root(f, q, on_hand, h),
                  lambda f, s, on_hand=on_hand, fan=fan, q=q: feather_dir(f, s, on_hand, fan, q),
                  lambda f, on_hand=on_hand: feather_normal(f, on_hand), length, width, 7,
                  0.5 if int(q * 16) % 2 else 0.0, 1.0 if int(q * 16) % 2 else 0.5, 255, 30,
                  bend=lambda f, s, q=q, length=length, on_hand=on_hand: feather_bend(f, s, q, length, on_hand))

        # the coverts: a solid sheet of white heat over the feather roots, so the wing is a surface and the feathers
        # only separate towards their tips
        cols = []
        for q, on_hand, h, fan, length, width in feathers:
            col = []
            for r, reach in enumerate((0.0, 0.2, 0.42)):

                def at(f, q=q, on_hand=on_hand, h=h, fan=fan, length=length, reach=reach):
                    root = feather_root(f, q, on_hand, h)
                    if reach == 0.0:
                        return root
                    n = feather_normal(f, on_hand)
                    return (root + path_point(lambda ff, s: feather_dir(ff, s, on_hand, fan, q), f, reach) * length
                            + feather_bend(f, reach, q, length, on_hand) + n * 0.004)

                col.append(m.vert(at, (0.05 + 0.4 * q, reach * 0.8), (255 - 30 * r, 255 - 45 * r)))
            cols.append(col)
        for a, b in zip(cols, cols[1:]):
            for r in range(2):
                m.quad(a[r], b[r], b[r + 1], a[r + 1])

    # ---- the tail: nine plumes, the middle three the longest and ending in a flare
    plumes = [(-44, 0.75, 0.0), (-32, 1.0, 0.0), (-21, 1.28, 0.0), (-10, 1.52, 0.05), (0, 1.72, 0.06), (10, 1.52, 0.05), (21, 1.28, 0.0),
              (32, 1.0, 0.0), (44, 0.75, 0.0)]
    for j, (ang, length, eye) in enumerate(plumes):
        a = rad(ang)

        def troot(f, a=a):
            return spine(f, 0.03) + np.array([math.sin(a) * 0.03, 0.0, 0.0])

        def tdir(f, s, a=a, j=j):
            d = pose(f)["dive"]
            c = clock(f)
            # waves that run from the root to the tip; each plume out of step with the next
            if d < 0.5:
                wy = 0.5 * s ** 0.8 * math.cos(2 * math.pi * (1.35 * s - c) + j * 0.9)
                wx = 0.26 * s ** 0.8 * math.cos(2 * math.pi * (0.9 * s - c) + j * 1.7 + 1.0)
                spread = a
                droop = -0.1 - 0.12 * s
            else:
                wy = 0.16 * s ** 0.6 * math.cos(2 * math.pi * (3.0 * s - 2 * c) + j * 1.3)
                wx = 0.1 * s ** 0.6 * math.cos(2 * math.pi * (2.4 * s - c) + j * 2.1)
                spread = a * 0.45
                droop = 0.02
            return np.array([math.sin(spread) + wx, droop + wy, -math.cos(spread)])

        blade(m, troot, tdir, lambda f: np.array([0.0, 1.0, 0.0]), length, 0.034 + 0.008 * (length - 0.7), 16,
              0.5 if j % 2 else 0.0, 1.0 if j % 2 else 0.5, 255, 24, eye=eye * 14, twist=(1.5 if j % 2 else -1.5) + 0.2 * (j - 4))

    # ---- the legs: tucked back under the body, three talons each
    for sgn in (1.0, -1.0):
        def leg(f, t, sgn=sgn):
            hip = spine(f, 0.2) + np.array([sgn * 0.045, -0.055, 0.02])
            return hip + np.array([sgn * 0.01 * t, -0.05 * t, -0.17 * t])

        tube(m, leg, lambda t: (0.024 * (1 - 0.5 * t), 0.024 * (1 - 0.5 * t)), 5, 5, 0.0, 0.5, 0.3, lambda t: 240, cap=False)
        for c, (cx, cy) in enumerate(((0.0, -0.05), (-0.035, -0.02), (0.035, -0.02))):
            def claw(f, t, sgn=sgn, cx=cx, cy=cy):
                foot = leg(f, 1.0)
                return foot + np.array([cx * t, cy * t - 0.02 * t * t, -0.07 * t])

            tube(m, claw, lambda t: (0.012 * (1 - t) + 0.002, 0.012 * (1 - t) + 0.002), 4, 4, 0.5, 1.0, 0.2, lambda t: (230, 230), cap=True)

    # ---- flames licking off the back and the shoulders: each is born, streams back, and dies while the next rises
    rng = np.random.default_rng(125)
    for j in range(22):
        t0 = rng.uniform(0.08, 0.72)
        th = rng.normal(0.0, 0.9)
        seed = rng.uniform(0, 1)
        length = rng.uniform(0.1, 0.24)
        segs, sides = 4, 4
        rings = []
        for r in range(segs + 1):
            hh = r / segs
            ring = []
            for k in range(sides if r < segs else 1):
                ang = 2 * math.pi * k / sides

                def at(f, t0=t0, th=th, seed=seed, length=length, hh=hh, ang=ang):
                    life = (clock(f) + seed) % 1.0
                    size = math.sin(math.pi * life) ** 0.7
                    rx, ry = body_radius(t0)
                    base = spine(f, t0) + np.array([math.sin(th) * rx, math.cos(th) * ry, 0.0])
                    d = unit(np.array([math.sin(th) * 0.5, math.cos(th) * 0.55 + 0.1, -1.0]))
                    side = unit(np.cross(UP, d))
                    up = np.cross(d, side)
                    L = length * size
                    radius = 0.028 * (0.3 + 0.7 * size) * (0.45 + 2.2 * hh) * (1 - hh) ** 1.3
                    curl = np.array([0.0, 0.3 * hh * hh * L, 0.0])
                    return base + d * L * hh + curl + side * math.cos(ang) * radius + up * math.sin(ang) * radius

                ring.append(m.vert(at, (0.6 + 0.03 * k + 0.3 * (j % 3) / 3, hh * 0.5), (int(225 * (1 - 0.5 * hh)), int(230 * (1 - hh) ** 1.4))))
            rings.append(ring)
        for r in range(segs):
            a, b = rings[r], rings[r + 1]
            for k in range(sides):
                k2 = (k + 1) % sides
                if len(b) == 1:
                    m.tri(a[k], a[k2], b[0])
                else:
                    m.quad(a[k], a[k2], b[k2], b[k])
    return m


def build() -> None:
    bird = build_phoenix()
    bird.write(MESH / "phoenix.abm")
    save_png(flame_texture(ORANGE), TEX / "phoenix_flame.png")
    save_png(flame_texture(BLUE), TEX / "phoenix_flame_blue.png")

    scene = abx.reset_scene("phoenix")
    abx.setup_render(scene, 480, 360, 24)
    abx.sky(scene, top=(0.01, 0.01, 0.015), bottom=(0.03, 0.025, 0.025), strength=0.3)
    cam_data = bpy.data.cameras.new("cam")
    cam_data.lens = 42
    cam = abx.link(bpy.data.objects.new("cam", cam_data))
    # phoenix space (x across, y up, z forward) becomes Blender (-x, z, y): it flies along Blender's +y
    views = {
        "three-quarter": ((2.5, 2.2, 1.2), (0.0, -0.45, 0.05)),
        "from above": ((0.0, -0.6, 4.3), (0.0, -0.6, 0.0)),
        "side": ((3.9, -0.55, 0.15), (0.0, -0.55, 0.05)),
        "head on": ((0.0, 3.3, 0.4), (0.0, 0.0, 0.12)),
        "from behind (the flyer's view)": ((0.0, -3.6, 1.2), (0.0, 0.2, 0.0)),
    }
    shots = [("orange", 3, "three-quarter"), ("orange", 6, "head on"), ("orange", 9, "three-quarter"), ("orange", 15, "three-quarter"),
             ("orange", 0, "from above"), ("orange", 18, "head on"), ("orange", 12, "side"), ("orange", 21, "from behind (the flyer's view)"),
             ("orange", FLAP + 3, "three-quarter"), ("orange", FLAP + 3, "from above"), ("orange", FLAP + 6, "side"), ("blue", 5, "three-quarter")]
    previews, labels = [], []
    built = {}
    for n, (variant, frame, view) in enumerate(shots):
        key = (variant, frame)
        if key not in built:
            built[key] = to_blender(bird, f"phoenix_{variant}_{frame}", frame, TEX / ("phoenix_flame.png" if variant == "orange" else "phoenix_flame_blue.png"))
        for k, o in built.items():
            o.hide_render = k != key
        at, target = views[view]
        cam.location = at
        abx.look_at(cam, Vector(target))
        path = abx.render(scene, abx.PREVIEW_DIR / "phoenix" / f"{n:02d}.png", cam)
        previews.append(path)
        stage = f"flight {frame}/{FLAP}" if frame < FLAP else f"stoop {frame - FLAP}/{DIVE}"
        labels.append(f"{variant}, {stage}, {view}")
    abx.contact_sheet(previews, 4, abx.PREVIEW_DIR / "phoenix.jpg", labels)
    for p in previews:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "phoenix").rmdir()
    for k, o in built.items():
        o.hide_render = k != ("orange", 3)
    abx.save_blend("phoenix")


if __name__ == "__main__":
    build()
