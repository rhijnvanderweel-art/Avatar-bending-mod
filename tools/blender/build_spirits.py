"""The roaming spirits of the Spirit World (decision 128), modelled, rigged, painted and animated in Python.

Five original designs, each one mesh and one texture (plus a glow map for the ones that shine), two animations with
the same vertices (see creature_kit.py for how they are made):

- lantern_wisp (0.8 blocks): a floating ball of pale cyan light round a white-hot core, four ribbons of light trailing
  from it. idle (16, looping): it bobs and pulses, the ribbons wave in travelling ripples. attack (8): it shrinks,
  then flares: eight spikes of light shoot out of the core (they wait inside it, folded to nothing), the ribbons whip
  out (the blast on frame 4), and it settles.
- hollow_stag (2.6 blocks): a gaunt deer of dark bark with ribs showing, a bone-white skull mask with hollow eyes,
  branching antlers hung with moss. walk (16, looping: a four-beat walk, the head nodding, the moss swinging), attack
  (10: rears, lowers its antlers and charges; the blow on frame 5).
- ink_serpent (6 blocks): a black-blue serpent of ink with fins of paper, glowing eyes, swimming through the air.
  swim (16, looping: a wave runs down the body, the fins row), attack (10: coils back, strikes with its jaws wide and
  snaps them shut on frame 5).
- mask_watcher (3 blocks): a tall, thin, floating cloaked figure with a long white mask and long bony fingers, a
  ragged hem. idle (16, looping: it sways, the fingers twitch, the hem stirs), attack (10: reaches out with both hands
  (frame 4: the touch), closes them and draws back as it drains).
- stone_crab (1.8 blocks): a crab under a boulder shell grown with glowing crystals, eyes on stalks, two heavy claws.
  walk (16, looping: alternating tripods of legs, the body rocking), attack (10: raises both claws and slams them into
  the ground on frame 5).

Decision 129 added two more:

- bog_lurker (2.5 blocks): a hunched thing of weed and mud rising out of the Lantern Marsh, long arms with three hooked
  fingers, a narrow skull with a wide mouth, two small glowing eyes and a lure of light hanging from its brow. idle
  (16, looping: it breathes and sways, the lure swings, the weeds stir), attack (10: rears up, lunges, grabs on frame 5
  and drags back).
- root_warden (3.4 blocks): a walking tree of the Elder Grove: a thick trunk on four root legs, a carved bark face with
  glowing knots for eyes, heavy branch arms with twig fingers, a crown of leaf clumps with glowing buds. walk (16,
  looping: a heavy four-root walk), attack (10: raises both arms high and slams them down on frame 5).

Run `python tools/blender/build_spirits.py [names...]` (all seven without names). Writes models/mesh/<name>_<anim>.abm,
textures/entity/<name>/<name>.png (and <name>_glow.png), the entries in models/mesh/creatures.json,
tools/blender/blend/<name>.blend and tools/blender/previews/<name>.jpg.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
import creature_kit as ck  # noqa: E402
from creature_kit import M4, hexc, mix, rx, ry, rz, ss, unit  # noqa: E402
from koizilla_shape import Prim, cone, ell, sd_ellipsoid  # noqa: E402

SIZE = 512


# ===================================================================== shared pieces

def sphere(c, r, rings=10, segs=12, squash=(1.0, 1.0, 1.0)):
    th = np.linspace(math.pi - 0.04, 0.04, rings)
    c = np.asarray(c, float)
    path = np.array([c + np.array([0.0, r * math.cos(t) * squash[1], 0.0]) for t in th])
    rad = np.array([[r * math.sin(t) * squash[0], r * math.sin(t) * squash[2]] for t in th])
    return ck.tube(path, rad, segs, up=(0, 0, 1))


def strip(pts, width, normal, thick=0.02, nv=3):
    """A thin closed ribbon along pts; width per point; its flat side faces normal. Returns V, F, along, across."""
    pts = np.asarray(pts, float)
    n = len(pts)
    T = unit(np.gradient(pts, axis=0))
    N = np.broadcast_to(np.asarray(normal, float), pts.shape)
    A = unit(np.cross(T, N))
    N2 = unit(np.cross(A, T))
    outer = np.zeros((n, nv, 3))
    inner = np.zeros((n, nv, 3))
    w = np.asarray(width, float) * np.ones(n)
    for i in range(n):
        for j in range(nv):
            u = j / (nv - 1) * 2 - 1
            p = pts[i] + A[i] * u * w[i] * 0.5
            h = thick * 0.5 * (1 - 0.6 * u * u)
            outer[i, j] = p + N2[i] * h
            inner[i, j] = p - N2[i] * h
    V, F = ck.shell(outer, inner, n, nv)
    along = np.repeat(np.linspace(0, 1, n), nv)
    across = np.tile(np.linspace(-1, 1, nv), n)
    return V, F, np.r_[along, along], np.r_[across, across]


def scale_along(d, s):
    d = unit(d)
    return np.eye(3) + (s - 1) * np.outer(d, d)


def keys(frame, table):
    """table: frame -> (pose a, pose b or None, t); returns the blended pose (dicts of floats/arrays)."""
    a, b, t = table[frame]
    if b is None:
        return dict(a)
    return {k: a[k] * (1 - t) + b[k] * t for k in a}


def spine_world(n_bones, s_bones, L, yaw, pitch, anchor_s, anchor_p, rest_p):
    """World frames for bones along a swimming spine: yaw/pitch (radians) sampled on 200 points over 0..L (the front
    at s = 0), integrated from the anchor; rest_p(s) gives a bone's rest head."""
    ns = len(yaw)
    S = np.linspace(0, L, ns)
    R = np.stack([ry(y) @ rx(-p) for y, p in zip(yaw, pitch)])
    fwd = R[:, :, 2]
    ds = S[1] - S[0]
    pos = np.zeros((ns, 3))
    pos[1:] = np.cumsum(-(fwd[:-1] + fwd[1:]) * 0.5 * ds, axis=0)
    k = anchor_s / ds
    k0 = int(min(ns - 2, k))
    at = pos[k0] + (pos[k0 + 1] - pos[k0]) * (k - k0)
    pos = pos - at + anchor_p
    out = []
    for s in s_bones:
        k = min(ns - 1.001, s / ds)
        k0 = int(k)
        t = k - k0
        Rm = R[k0] * (1 - t) + R[k0 + 1] * t
        u, _, vt = np.linalg.svd(Rm)
        out.append(M4(u @ vt, pos[k0] * (1 - t) + pos[k0 + 1] * t))
    return out


# ===================================================================== lantern wisp

def lantern_wisp():
    C = np.array([0.0, 1.2, 0.0])
    sk = ck.Skeleton()
    sk.add("root", None, (0, 0, 0))
    sk.add("core", "root", C)
    sk.add("shell", "core", C)
    m = ck.Model(sk)
    V, F, t, a = sphere(C, 0.22, 9, 12)
    m.add(V, F, "core", "core", {"t": t})
    V, F, t, a = sphere(C, 0.4, 12, 16)
    m.add(V, F, "shell", "shell", {"t": t, "a": a}, alpha=np.full(len(V), 140.0))
    dirs = []
    for k in range(8):
        y = 1 - 2 * (k + 0.5) / 8
        r = math.sqrt(1 - y * y)
        th = k * 2.39996
        dirs.append(np.array([r * math.cos(th), y * 0.8, r * math.sin(th)]))
    for k, d in enumerate(dirs):
        d = unit(d)
        sk.add(f"spike{k}", "core", C)
        path = np.array([C + d * l for l in np.linspace(0.05, 0.62, 5)])
        V, F, t, a = ck.tube(path, np.linspace(0.07, 0.006, 5), 5, tip=True)
        m.add(V, F, f"spike{k}", "spike", {"t": t}, alpha=np.full(len(V), 230.0))
    ribbons = []
    for k in range(4):
        ang = math.pi / 4 + k * math.pi / 2
        radial = np.array([math.cos(ang), 0.0, math.sin(ang)])
        s0 = C + radial * 0.2 + np.array([0, -0.33, 0])
        pts = np.array([s0 + radial * 0.28 * u + np.array([0, -1.0 * u, -0.35 * u * u]) for u in np.linspace(0, 1, 11)])
        names = []
        for j in range(4):
            nm = f"rib{k}_{j}"
            sk.add(nm, "core" if j == 0 else f"rib{k}_{j - 1}", pts[int(j * 10 / 4)])
            names.append(nm)
        V, F, al, ac = strip(pts, 0.15 * (1 - 0.65 * np.linspace(0, 1, 11)), radial, 0.025)
        w = ck.chain_weights(al, [0.0, 0.25, 0.5, 0.75], names, 0.08)
        m.add_weighted(V, F, names, w, "ribbon", {"t": al, "a": ac}, alpha=230 - 190 * al ** 1.5)
        ribbons.append(names)
    m.build()

    def pose(bob=0.0, pulse=0.0, spike=0.12, wave=0.0, whip=0.0, f=0, period=16):
        w = 2 * math.pi * f / period
        loc = {"root": M4(np.eye(3), (0, bob, 0)), "shell": np.diag([1 + pulse] * 3), "core": np.diag([1 + pulse * 0.6] * 3)}
        for k, d in enumerate(dirs):
            loc[f"spike{k}"] = scale_along(d, spike)
        for k, names in enumerate(ribbons):
            ph = k * 1.7
            ang = math.pi / 4 + k * math.pi / 2
            out = np.array([math.cos(ang), 0, math.sin(ang)])
            for j, nm in enumerate(names):
                a1 = wave * math.sin(w - 0.9 * j + ph)
                a2 = wave * math.cos(w - 0.9 * j + ph * 0.7)
                R = rx(a1) @ rz(a2)
                if whip:
                    R = ck.rot(np.cross([0, 1, 0], out), -whip * (0.6 if j == 0 else 0.35)) @ R
                loc[nm] = R
        return loc

    idle = []
    for f in range(16):
        w = 2 * math.pi * f / 16
        idle.append(sk.solve(pose(bob=0.08 * math.sin(w), pulse=0.04 * math.sin(2 * w), wave=0.22, f=f))[0])
    att = []
    table = [(0.0, 0.0, 0.12, 0.0), (-0.12, 0.0, 0.08, 0.2), (0.25, 0.4, 0.15, 0.3), (0.45, 1.15, 0.5, 0.7),
             (0.55, 1.35, 0.9, 1.0), (0.3, 1.0, 0.6, 0.5), (0.12, 0.45, 0.2, 0.2), (0.0, 0.12, 0.05, 0.0)]
    for f, (pulse, spike, whip, wave) in enumerate(table):
        att.append(sk.solve(pose(pulse=pulse, spike=max(0.12, spike), whip=whip, wave=0.22 + 0.2 * wave, f=f, period=8))[0])

    def paint(P, N, tag, A):
        n = len(P)
        col = np.zeros((n, 3))
        g = ck.fbm(P, 0.2, 3, 3)
        q = P - C
        sw = 0.5 + 0.5 * np.sin(np.arctan2(q[:, 2], q[:, 0]) * 3 + q[:, 1] * 14 + g * 3)
        col[tag == "core"] = mix(hexc("#ffffff"), hexc("#d8fbff"), 0.4 * sw[tag == "core"])
        s = tag == "shell"
        col[s] = mix(hexc("#8fe6f7"), hexc("#d6fbff"), 0.25 + 0.6 * sw[s] ** 2)
        s = tag == "spike"
        col[s] = mix(hexc("#ffffff"), hexc("#9ff0ff"), A["t"][s])
        s = tag == "ribbon"
        t = A["t"][s]
        c = mix(hexc("#c8f8ff"), hexc("#3fb8d8"), t ** 0.8)
        c = mix(c, hexc("#ffffff"), 0.5 * ss(0.4, 0.0, np.abs(A["a"][s])) * (1 - t))
        col[s] = c
        glow = col * np.where(tag == "shell", 0.6, 1.0)[:, None]
        alpha = np.where(tag == "ribbon", 1 - 0.7 * A["t"] ** 2, 1.0)
        return col, glow, alpha

    views = [("idle 0", "idle", 0, (2.4, 2.0, 3.2), (0, 0.9, 0)), ("idle 6", "idle", 6, (2.4, 2.0, 3.2), (0, 0.9, 0)),
             ("idle 11, side", "idle", 11, (3.8, 1.2, 0.3), (0, 0.9, 0)), ("attack 1 (gathering)", "attack", 1, (2.4, 2.0, 3.2), (0, 0.9, 0)),
             ("attack 3", "attack", 3, (2.4, 2.0, 3.2), (0, 1.0, 0)), ("attack 4 (the blast)", "attack", 4, (2.4, 2.0, 3.2), (0, 1.0, 0)),
             ("attack 6", "attack", 6, (2.4, 2.0, 3.2), (0, 0.9, 0)), ("attack 4, from above", "attack", 4, (0.5, 4.2, 1.2), (0, 1.0, 0))]
    return dict(model=m, scale=0.75, glow=True, ao=0.25, ao_strength=0.2, ground=None, bake=("attack", 4),
                anims={"idle": (idle, True, 2.0, {}, "Bobbing and pulsing, ribbons waving."),
                       "attack": (att, False, 1.0, {"hit": 4}, "Shrinks (1), flares: spikes of light shoot out of the core; the blast on frame 4.")},
                paint=paint, views=views, dark=True, mat=dict(roughness=0.3, specular=0.2, alpha_blend=True, emission_strength=2.5),
                notes="Draw translucent and emissive (the shell's vertex alpha is 140, the ribbons fade); the glow map is the "
                      "whole wisp. Its core is 1.2 blocks above the model's origin, the ribbons reach down to about 0.")


# ===================================================================== hollow stag

def hollow_stag():
    sk = ck.Skeleton()
    sk.add("root", None, (0, 0, 0))
    sk.add("body", "root", (0, 1.42, 0))
    sk.add("neck", "body", (0, 1.62, 0.55))
    sk.add("head", "neck", (0, 2.02, 0.95))
    sk.add("tail", "body", (0, 1.5, -0.82))
    prims = [ell((0, 1.42, -0.05), (0.3, 0.34, 0.78), "body", k=0.0, blend=0.12, tag="hide"),
             ell((0, 1.38, 0.42), (0.31, 0.39, 0.36), "body", k=0.2, blend=0.12, tag="hide"),
             ell((0, 1.45, -0.62), (0.28, 0.3, 0.3), "body", k=0.2, blend=0.12, tag="hide"),
             cone((0, 1.52, 0.5), (0, 2.02, 0.95), 0.18, 0.11, "neck", k=0.12, blend=0.1, tag="hide"),
             ell((0, 2.08, 1.06), (0.14, 0.16, 0.24), "head", k=0.08, blend=0.06, tag="mask"),
             cone((0, 2.07, 1.18), (0, 1.95, 1.5), 0.115, 0.06, "head", k=0.06, blend=0.06, tag="mask"),
             cone((0, 1.98, 1.1), (0, 1.9, 1.42), 0.07, 0.04, "head", k=0.04, blend=0.06, tag="mask"),
             cone((0, 1.52, -0.82), (0, 1.32, -0.98), 0.07, 0.025, "tail", k=0.05, blend=0.05, tag="hide")]
    for sgn in (1, -1):
        prims.append(cone((sgn * 0.1, 2.18, 0.98), (sgn * 0.26, 2.32, 0.9), 0.05, 0.012, "head", k=0.03, blend=0.05, tag="hide"))
        for k in range(4):
            z = 0.32 - 0.17 * k
            prims.append(cone((sgn * 0.24, 1.66, z), (sgn * 0.3, 1.22, z - 0.06), 0.045, 0.035, "body", k=0.05, blend=0.08, tag="rib"))
    for k in range(6):
        prims.append(ell((0, 1.76 - 0.01 * k, 0.45 - 0.22 * k), (0.05, 0.05, 0.08), "body", k=0.06, blend=0.08, tag="rib"))
    subs = [ell((sgn * 0.1, 2.13, 1.2), (0.06, 0.055, 0.07), "head", k=0.02, tag="socket") for sgn in (1, -1)]
    V, F = ck.sdf_mesh(prims, subs, (-0.5, 0.85, -1.15), (0.5, 2.5, 1.62), 0.018, 3000)
    BI, W, tags = ck.prim_weights(prims, subs, V, sk)
    m = ck.Model(sk)
    m.add(V, F, (BI, W), tags)
    legs = {}
    for name, sgn, pts, rads in (("fl", 1, [(0.17, 1.32, 0.48), (0.18, 0.86, 0.52), (0.18, 0.2, 0.55), (0.18, 0.0, 0.6)], (0.09, 0.06, 0.045, 0.06)),
                                  ("fr", -1, [(0.17, 1.32, 0.48), (0.18, 0.86, 0.52), (0.18, 0.2, 0.55), (0.18, 0.0, 0.6)], (0.09, 0.06, 0.045, 0.06)),
                                  ("bl", 1, [(0.17, 1.38, -0.62), (0.19, 0.95, -0.46), (0.19, 0.58, -0.8), (0.19, 0.0, -0.68)], (0.11, 0.07, 0.05, 0.06)),
                                  ("br", -1, [(0.17, 1.38, -0.62), (0.19, 0.95, -0.46), (0.19, 0.58, -0.8), (0.19, 0.0, -0.68)], (0.11, 0.07, 0.05, 0.06))):
        J = [np.array([p[0] * sgn, p[1], p[2]]) for p in pts]
        names = [f"{name}0", f"{name}1", f"{name}2"]
        sk.add(names[0], "body", J[0])
        sk.add(names[1], names[0], J[1])
        sk.add(names[2], names[1], J[2])
        path, rb, rr = [], [], []
        for kk in range(3):
            n = 5 if kk < 2 else 3
            for q in range(n):
                t = q / n
                path.append(J[kk] + (J[kk + 1] - J[kk]) * t)
                rb.append(kk + t)
                rr.append(rads[kk] + (rads[kk + 1] - rads[kk]) * t + 0.02 * math.exp(-(t / 0.15) ** 2) * (kk > 0))
        path.append(J[3] + np.array([0, -0.0, 0.04]))
        rb.append(3.0)
        rr.append(0.055)
        V, F, t, a = ck.tube(np.array(path), np.array(rr), 6, tip=False)
        ring = np.r_[np.repeat(np.array(rb), 6), [0.0, 3.0]]
        m.add_weighted(V, F, names, ck.chain_weights(ring, [0, 1, 2], names, 0.1), "leg", {"t": ring / 3.0})
        legs[name] = names
    for sgn in (1, -1):
        base = np.array([sgn * 0.08, 2.2, 1.0])
        beam = [base, base + np.array([sgn * 0.13, 0.17, -0.03]), base + np.array([sgn * 0.25, 0.33, -0.1]),
                base + np.array([sgn * 0.33, 0.45, -0.25]), base + np.array([sgn * 0.42, 0.5, -0.36])]
        V, F, t, a = ck.tube(np.array(beam), np.linspace(0.04, 0.015, 5), 5, tip=True)
        m.add(V, F, "head", "antler", {"t": t})
        for at, d, ln in ((1, (0.03, 0.6, 0.8), 0.17), (2, (0.15, 0.85, 0.5), 0.2), (3, (0.4, 0.8, -0.1), 0.16), (2, (0.6, 0.5, -0.6), 0.12)):
            dd = unit(np.array([sgn * d[0], d[1], d[2]]))
            p0 = beam[at]
            path = np.array([p0 + dd * ln * u + np.array([0, 0.03 * u * u, 0]) for u in np.linspace(0, 1, 4)])
            V, F, t, a = ck.tube(path, np.linspace(0.022, 0.005, 4), 5, tip=True)
            m.add(V, F, "head", "antler", {"t": 0.5 + 0.5 * t})
    moss = []
    hangs = [(np.array([s * 0.2, 2.5, 0.93]), 0.3, "head") for s in (1, -1)] + \
            [(np.array([s * 0.33, 2.62, 0.78]), 0.38, "head") for s in (1, -1)] + \
            [(np.array([s * 0.1, 1.82, 0.72]), 0.32, "neck") for s in (1, -1)] + \
            [(np.array([s * 0.12, 1.1, z]), 0.26, "body") for s in (1, -1) for z in (0.2, -0.25)]
    for k, (p0, ln, parent) in enumerate(hangs):
        nm = f"moss{k}"
        sk.add(nm, parent, p0)
        pts = np.array([p0 + np.array([0.02 * math.sin(u * 7 + k), -ln * u, 0.03 * math.sin(u * 5)]) for u in np.linspace(0, 1, 6)])
        V, F, al, ac = strip(pts, 0.06 * (1 - 0.5 * np.linspace(0, 1, 6)), np.array([0, 0, 1.0]), 0.02)
        m.add(V, F, nm, "moss", {"t": al})
        moss.append(nm)
    m.build()

    def pose(f, period, legs_ph=None, body_rx=0.0, neck=0.0, head=0.0, lift=0.0, fwd=0.0, front=0.0, back=0.0, knee=0.0):
        loc = {"root": M4(np.eye(3), (0, lift, fwd)), "body": rx(body_rx), "neck": rx(neck), "head": rx(head)}
        w = 2 * math.pi * f / period
        for name, names in legs.items():
            front_leg = name[0] == "f"
            if legs_ph is not None:
                ph = 2 * math.pi * (f / period + legs_ph[name])
                top = -0.3 * math.sin(ph)
                flex = 0.6 * max(0.0, math.cos(ph))
            else:
                top = front if front_leg else back
                flex = knee if front_leg else 0.0
            loc[names[0]] = rx(top)
            loc[names[1]] = rx(flex if front_leg else -flex * 0.6)
            loc[names[2]] = rx(-flex * 0.5 if front_leg else flex * 0.7)
        for k, nm in enumerate(moss):
            loc[nm] = rz(0.16 * math.sin(w + k * 1.3)) @ rx(0.1 * math.sin(w + k))
        loc["tail"] = rx(0.15 * math.sin(2 * w))
        return loc

    ph = {"bl": 0.0, "fl": 0.25, "br": 0.5, "fr": 0.75}
    walk = [sk.solve(pose(f, 16, ph, neck=0.05 * math.sin(4 * math.pi * f / 16), lift=0.025 * math.cos(4 * math.pi * f / 16)))[0]
            for f in range(16)]
    N = dict(body_rx=0.0, neck=0.0, head=0.0, lift=0.0, fwd=0.0, front=0.0, back=0.0, knee=0.0)
    R = dict(body_rx=-0.16, neck=-0.3, head=-0.1, lift=0.06, fwd=-0.12, front=-0.45, back=0.08, knee=0.9)
    R2 = dict(R, body_rx=-0.2, neck=-0.38, front=-0.55)
    D = dict(body_rx=0.12, neck=0.62, head=0.35, lift=-0.04, fwd=0.65, front=-0.35, back=0.42, knee=0.1)
    D2 = dict(D, fwd=0.78, neck=0.7)
    table = {0: (N, None, 0), 1: (N, R, 0.5), 2: (R, None, 0), 3: (R2, None, 0), 4: (R2, D, 0.55), 5: (D, None, 0),
             6: (D2, None, 0), 7: (D2, N, 0.45), 8: (D2, N, 0.78), 9: (N, None, 0)}
    att = [sk.solve(pose(f, 10, None, **keys(f, table)))[0] for f in range(10)]

    def paint(P, N_, tag, A):
        n = len(P)
        col = np.zeros((n, 3))
        g = ck.fbm(P, 0.25, 4, 4)
        bark = 0.5 + 0.5 * np.sin(P[:, 1] * 50 + g * 8 + P[:, 0] * 10)
        s = np.isin(tag, ["hide", "rib", "leg"])
        c = mix(hexc("#1f1a17"), hexc("#3b322b"), 0.3 + 0.4 * g + 0.25 * bark)
        mossy = ss(0.15, 0.45, ck.fbm(P, 0.3, 9, 3) + 0.3 * N_[:, 1])
        c = mix(c, mix(hexc("#3d4a24"), hexc("#5c6b30"), g), 0.75 * mossy * (P[:, 1] > 0.9))
        c = np.where((tag == "rib")[:, None], mix(c, hexc("#8a8275"), 0.55), c)
        lt = A.get("t", np.zeros(n))
        c = np.where(((tag == "leg") & (lt > 0.92))[:, None], hexc("#0e0c0b"), c)
        col[s] = c[s]
        s = tag == "mask"
        cr = ck.cells(P[s], 0.08, 5)
        m_ = mix(hexc("#e9e3d4"), hexc("#cfc6b2"), 0.4 * g[s] + 0.3 * ss(1.3, 1.5, P[s, 2]))
        m_ = mix(m_, hexc("#6b6152"), ss(0.012, 0.0, cr[1] - cr[0]) * 0.7)
        col[s] = m_
        s = tag == "socket"
        col[s] = hexc("#050404")
        s = tag == "antler"
        col[s] = mix(hexc("#d9d0bf"), hexc("#8a8070"), A["t"][s] ** 1.5 * 0.6 + 0.2 * g[s])
        s = tag == "moss"
        col[s] = mix(hexc("#6b7d36"), hexc("#2f3b18"), A["t"][s] * 0.8 + 0.2 * g[s])
        return col, None, None

    views = [("walk 0", "walk", 0, (3.2, 2.4, 4.2), (0, 1.3, 0.2)), ("walk 4", "walk", 4, (3.2, 2.4, 4.2), (0, 1.3, 0.2)),
             ("walk 8, side", "walk", 8, (5.2, 1.6, 0.4), (0, 1.3, 0.2)), ("the mask", "walk", 0, (0.9, 2.3, 2.6), (0, 2.1, 1.1)),
             ("attack 2 (rearing)", "attack", 2, (4.4, 2.0, 2.6), (0, 1.4, 0.4)), ("attack 4", "attack", 4, (4.4, 2.0, 2.6), (0, 1.3, 0.6)),
             ("attack 5 (the blow)", "attack", 5, (4.4, 2.0, 2.6), (0, 1.2, 0.8)), ("attack 8", "attack", 8, (4.4, 2.0, 2.6), (0, 1.3, 0.5))]
    return dict(model=m, scale=1.0, glow=False, ao=0.35, ao_strength=0.7, ground=0.0, bake=("walk", 0),
                anims={"walk": (walk, True, 1.5, {}, "Four-beat walk; a stride is about 0.8 blocks per loop."),
                       "attack": (att, False, 1.0, {"hit": 5}, "Rears (1-3), lowers the antlers and charges 0.65 blocks forward: the blow on frame 5.")},
                paint=paint, views=views, mat=dict(roughness=0.75, specular=0.2))


# ===================================================================== ink serpent

def ink_serpent():
    L, Y0, ZH = 6.0, 0.7, 3.0
    NB = 20
    sb = np.linspace(0.0, L, NB)
    sk = ck.Skeleton()
    sk.add("root", None, (0, 0, 0))
    for k, s in enumerate(sb):
        sk.add(f"sp{k}", "root", (0, Y0, ZH - s))
    sk.add("jaw", "sp1", (0, Y0 - 0.02, ZH - 0.66))
    fins = []
    for k, (s, sgn) in enumerate(((1.25, 1), (1.25, -1), (2.55, 1), (2.55, -1))):
        kb = int(round(s / (L / (NB - 1))))
        nm = f"fin{k}"
        sk.add(nm, f"sp{kb}", (sgn * 0.22, Y0, ZH - s))
        fins.append((nm, sgn, s))
    m = ck.Model(sk)

    def radius(s):
        r = 0.075 + 0.135 * ss(0.0, 0.45, s) - 0.03 * np.exp(-((s - 0.95) / 0.2) ** 2) + 0.06 * ss(0.9, 1.9, s)
        return r * (1 - ss(2.2, L, s) ** 1.2 * 0.93)

    def sw(s):
        k = np.clip(np.asarray(s) / (L / (NB - 1)), 0, NB - 1.001)
        k0 = np.floor(k).astype(int)
        t = k - k0
        w = np.zeros((len(k), NB))
        w[np.arange(len(k)), k0] = 1 - t
        w[np.arange(len(k)), k0 + 1] += t
        return w

    names = [f"sp{k}" for k in range(NB)]
    ss_ = np.linspace(0.0, L, 64)
    path = np.array([(0.0, Y0 + 0.03 * math.exp(-((s - 0.3) / 0.3) ** 2), ZH - s) for s in ss_])
    r = radius(ss_)
    V, F, t, a = ck.tube(path, np.stack([r, r * 0.88], 1), 10, tip=True)
    s_v = np.r_[np.repeat(ss_, 10), [0.0, L]]
    m.add_weighted(V, F, names, sw(s_v), "ink", {"s": s_v / L, "a": a})
    jp = np.array([(0.0, Y0 - 0.1 - 0.02 * u, ZH - 0.66 + 0.58 * u) for u in np.linspace(0, 1, 8)])
    V, F, t, a = ck.tube(jp, np.stack([np.linspace(0.13, 0.04, 8), np.linspace(0.07, 0.025, 8)], 1), 8, tip=True)
    m.add(V, F, "jaw", "jaw", {"s": t * 0.1})
    for sgn in (1, -1):
        V, F, t, a = sphere(np.array([sgn * 0.135, Y0 + 0.075, ZH - 0.42]), 0.05, 6, 8)
        m.add(V, F, "sp1", "eye")
    ds = np.linspace(0.9, 5.3, 30)
    h = 0.42 * np.sin(np.pi * (ds - 0.9) / 4.4) ** 0.7 + 0.03
    top = np.array([(0.0, Y0 + radius(s) * 0.88 + hh * 0.5 - 0.03, ZH - s) for s, hh in zip(ds, h)])
    V, F, al, ac = strip(top, h, np.array([1.0, 0, 0]), 0.025, nv=4)
    sv = np.r_[np.repeat(ds, 4), np.repeat(ds, 4)]
    m.add_weighted(V, F, names, sw(sv), "paper", {"s": sv / L, "a": ac, "fin": np.full(len(V), 0.0)})
    ts = np.linspace(5.1, 6.45, 10)
    tp = np.array([(0.0, Y0 + 0.02, ZH - s) for s in ts])
    V, F, al, ac = strip(tp, 0.08 + 0.85 * ((ts - 5.1) / 1.35) ** 0.8, np.array([1.0, 0, 0]), 0.025, nv=4)
    sv = np.r_[np.repeat(np.minimum(ts, L), 4), np.repeat(np.minimum(ts, L), 4)]
    m.add_weighted(V, F, names, sw(sv), "paper", {"s": sv / L, "a": ac, "fin": np.full(len(V), 1.0)})
    for nm, sgn, s in fins:
        big = 1.0 if s < 2 else 0.75
        p0 = np.array([sgn * 0.19, Y0 - 0.04, ZH - s])
        pts = np.array([p0 + np.array([sgn * 0.75 * big * u, -0.12 * u, -0.45 * big * u]) for u in np.linspace(0, 1, 7)])
        V, F, al, ac = strip(pts, (0.18 + 0.5 * np.linspace(0, 1, 7) ** 0.7) * big, np.array([0, 1.0, 0]), 0.025, nv=4)
        m.add(V, F, nm, "paper", {"s": np.full(len(V), s / L), "a": ac, "fin": 0.5 + 0.5 * al})
    m.build()

    def solve(yaw, pitch, anchor_s, anchor_p, jaw, fin_amp, f, period, head_p=0.0):
        rest = lambda s: np.array([0, Y0, ZH - s])  # noqa: E731
        world = {}
        for k, Mw in enumerate(spine_world(NB, sb, L, yaw, pitch, anchor_s, anchor_p, rest)):
            world[f"sp{k}"] = Mw
        if head_p:
            world["sp0"] = world["sp0"] @ M4(rx(head_p))
        w = 2 * math.pi * f / period
        loc = {"jaw": rx(jaw)}
        for k, (nm, sgn, s) in enumerate(fins):
            loc[nm] = rz(sgn * fin_amp * math.sin(w + k * 0.9)) @ ry(sgn * 0.15 * fin_amp * math.cos(w + k))
        return sk.solve(loc, world)[0]

    S = np.linspace(0, L, 200)
    swim = []
    for f in range(16):
        tau = f / 16
        amp = 0.08 + 0.32 * ss(0.8, L, S)
        yaw = amp * np.sin(2 * math.pi * (S / 4.2 - tau))
        pitch = 0.06 * np.sin(2 * math.pi * (S / 4.2 - tau) + 1.2) * ss(0.5, 3, S)
        swim.append(solve(yaw, pitch, 1.4, np.array([0, Y0 + 0.08 * math.sin(2 * math.pi * tau), ZH - 1.4]), 0.08 + 0.05 * math.sin(2 * math.pi * tau),
                          0.45, f, 16))
    env = ss(0.2, 1.4, S) * (1 - ss(3.4, 5.2, S))
    keyp = {"N": (np.zeros(200), np.zeros(200), 0.0, 0.0, 0.08, 0.0),
            "C": (0.85 * np.sin(2 * math.pi * S / 3.2) * env, -0.12 * (1 - ss(0, 1.5, S)), -0.85, 0.1, 0.35, 0.25),
            "C2": (1.0 * np.sin(2 * math.pi * S / 3.2) * env, -0.18 * (1 - ss(0, 1.5, S)), -1.0, 0.12, 0.6, 0.3),
            "O": (np.zeros(200), 0.1 * (1 - ss(0, 2, S)), 1.2, -0.05, 0.95, -0.1),
            "E": (np.zeros(200), 0.12 * (1 - ss(0, 2, S)), 1.6, -0.08, 0.0, -0.15)}
    table = {0: ("N", None, 0), 1: ("N", "C", 0.5), 2: ("C", None, 0), 3: ("C2", None, 0), 4: ("C2", "O", 0.75), 5: ("E", None, 0),
             6: ("E", "N", 0.3), 7: ("E", "N", 0.6), 8: ("E", "N", 0.85), 9: ("N", None, 0)}
    att = []
    for f in range(10):
        a, b, t = table[f]
        A = keyp[a]
        B = keyp[b] if b else A
        yaw, pitch, dz, dy, jaw, hp = (A[i] * (1 - t) + B[i] * t for i in range(6))
        att.append(solve(yaw, pitch, 1.4, np.array([0, Y0 + dy, ZH - 1.4 + dz]), jaw, 0.3, f, 10, head_p=hp))

    def paint(P, N_, tag, A):
        n = len(P)
        col = np.zeros((n, 3))
        glow = np.zeros((n, 3))
        g = ck.fbm(P, 0.3, 21, 4)
        streak = ck.value_noise(P * np.array([6.0, 6.0, 0.6]), 0.5, 22)
        s = np.isin(tag, ["ink", "jaw"])
        belly = ss(0.0, -0.6, N_[:, 1])
        c = mix(hexc("#070a14"), hexc("#16264a"), 0.35 + 0.35 * g + 0.3 * streak)
        c = mix(c, hexc("#2c4170"), 0.6 * belly)
        wash = ss(0.2, 0.9, ck.fbm(P, 0.8, 23, 2) + 0.4)
        c = mix(c, hexc("#0a1a3a"), 0.4 * wash)
        col[s] = c[s]
        s = tag == "paper"
        a = A["a"][s]
        fin = A["fin"][s]
        fibres = 0.5 + 0.5 * ck.value_noise(P[s] * 9, 0.4, 24)
        c = mix(hexc("#efe6cf"), hexc("#d7cbae"), 0.4 * fibres + 0.2 * g[s])
        strokes = ss(0.55, 0.75, np.abs(np.sin(P[s, 2] * 9 + a * 2.4 + g[s] * 4)))
        c = mix(c, hexc("#141a2c"), 0.75 * strokes * ss(0.3, -0.6, a + 0.2 * g[s]))
        c = mix(c, hexc("#1b2440"), 0.55 * ss(0.6, 1.0, np.abs(a)) * (fin < 0.75))
        col[s] = c
        s = tag == "eye"
        col[s] = hexc("#bff6ff")
        glow[s] = hexc("#7fefff")
        return col, glow, None

    views = [("swim 0", "swim", 0, (7.0, 2.6, 2.6), (0, 0.6, 0.0)), ("swim 4", "swim", 4, (7.0, 2.6, 2.6), (0, 0.6, 0.0)),
             ("swim 8, from above", "swim", 8, (1.0, 7.0, 1.5), (0, 0.6, 0)), ("the head", "swim", 12, (1.8, 1.4, 5.2), (0, 0.7, 2.4)),
             ("attack 2 (coiled)", "attack", 2, (4.5, 6.0, 4.0), (0, 0.6, 0)), ("attack 4 (jaws open)", "attack", 4, (5.5, 1.8, 6.5), (0, 0.6, 1.5)),
             ("attack 5 (the bite)", "attack", 5, (5.5, 1.8, 6.5), (0, 0.6, 1.5)), ("attack 7", "attack", 7, (7.0, 2.6, 2.6), (0, 0.6, 0.3))]
    return dict(model=m, scale=2.0, glow=True, ao=0.3, ao_strength=0.5, ground=None, bake=("swim", 0),
                anims={"swim": (swim, True, 1.0, {}, "A wave runs down the body; swims forward through the air."),
                       "attack": (att, False, 1.0, {"hit": 5}, "Coils back (1-3), strikes 1.6 blocks forward with the jaws wide (4) and snaps them shut on frame 5.")},
                paint=paint, views=views, dark=True, mat=dict(roughness=0.45, specular=0.4, emission_strength=6.0),
                notes="Floats: its body is about 0.7 blocks above the model's origin. The glow map holds the eyes.")


# ===================================================================== mask watcher

def mask_watcher():
    sk = ck.Skeleton()
    sk.add("root", None, (0, 0, 0))
    sk.add("body", "root", (0, 1.0, 0))
    sk.add("chest", "body", (0, 1.9, 0))
    sk.add("head", "chest", (0, 2.32, 0))
    m = ck.Model(sk)
    ys = np.linspace(0.3, 2.88, 26)
    prof = np.interp(ys, [0.3, 1.0, 1.8, 2.2, 2.42, 2.6, 2.8, 2.88], [0.62, 0.5, 0.38, 0.43, 0.25, 0.27, 0.16, 0.02])
    zoff = np.interp(ys, [0.3, 2.3, 2.6, 2.88], [0.0, 0.0, 0.05, -0.06])
    path = np.array([(0.0, y, z) for y, z in zip(ys, zoff)])
    V, F, t, a = ck.tube(path, np.stack([prof, prof * 0.78], 1), 16, up=(0, 0, 1), tip=True)
    yv = V[:, 1]
    w = ck.chain_weights(yv, [0.0, 1.75, 2.3], ["body", "chest", "head"], 0.12)
    m.add_weighted(V, F, ["body", "chest", "head"], w, "cloak", {"y": yv, "ang": np.r_[a]})
    # the mask: a long, gently curved white plate in the hood
    nu, nv = 9, 7
    outer = np.zeros((nu, nv, 3))
    inner = np.zeros((nu, nv, 3))
    for i in range(nu):
        v = i / (nu - 1) * 2 - 1
        for j in range(nv):
            u = j / (nv - 1) * 2 - 1
            wdt = 0.17 * math.sqrt(max(0.05, 1 - (v * 0.92) ** 2)) * (1 + 0.15 * v)
            x = u * wdt
            y = 2.4 + v * 0.36
            z = 0.25 + 0.06 * (1 - u * u) + 0.02 * (1 - v * v)
            outer[i, j] = (x, y, z)
            inner[i, j] = (x * 0.96, y, z - 0.035)
    V, F = ck.shell(outer, inner, nu, nv)
    mu = np.r_[np.tile(np.linspace(-1, 1, nv), nu)] ; mv = np.repeat(np.linspace(-1, 1, nu), nv)
    m.add(V, F, "head", "mask", {"mu": np.r_[mu, mu], "mv": np.r_[mv, mv], "front": np.r_[np.ones(nu * nv), np.zeros(nu * nv)]})
    arms = {}
    for sgn in (1, -1):
        sd = "l" if sgn > 0 else "r"
        S = np.array([sgn * 0.38, 2.12, 0.04])
        E = np.array([sgn * 0.47, 1.58, 0.12])
        Wr = np.array([sgn * 0.45, 1.04, 0.2])
        sk.add(f"sh_{sd}", "chest", S)
        sk.add(f"el_{sd}", f"sh_{sd}", E)
        sk.add(f"wr_{sd}", f"el_{sd}", Wr)
        path = [S + (E - S) * u for u in np.linspace(0, 1, 6)[:-1]] + [E + (Wr - E) * u for u in np.linspace(0, 1, 6)]
        rb = list(np.linspace(0, 1, 6)[:-1]) + list(1 + np.linspace(0, 1, 6))
        rr = list(np.linspace(0.12, 0.1, 5)) + list(np.linspace(0.075, 0.04, 6))
        V, F, t, a = ck.tube(np.array(path), np.array(rr), 7, tip=False)
        ring = np.r_[np.repeat(np.array(rb), 7), [0.0, 2.0]]
        names = [f"sh_{sd}", f"el_{sd}", f"wr_{sd}"]
        tagv = np.where(ring < 1.3, "sleeve", "skin")
        m.add_weighted(V, F, names, ck.chain_weights(ring, [0, 1, 2], names, 0.08), tagv, {"t": ring / 2})
        V, F, t, a = sphere(Wr + np.array([0, -0.08, 0.02]), 0.075, 6, 8, squash=(0.7, 1.3, 1.0))
        m.add(V, F, f"wr_{sd}", "skin")
        fingers = []
        for k in range(4):
            spread = (k - 1.5) * 0.09
            base = Wr + np.array([sgn * spread * 0.4, -0.16, 0.03 + 0.03 * (1.5 - abs(k - 1.5))])
            d = unit(np.array([sgn * spread, -1.0, 0.12]))
            ln = 0.44 - 0.06 * abs(k - 1.5)
            j1 = base + d * ln * 0.5
            tip = base + d * ln + np.array([0, 0, 0.05])
            sk.add(f"f_{sd}{k}a", f"wr_{sd}", base)
            sk.add(f"f_{sd}{k}b", f"f_{sd}{k}a", j1)
            pts = [base + (j1 - base) * u for u in np.linspace(0, 1, 4)[:-1]] + [j1 + (tip - j1) * u for u in np.linspace(0, 1, 4)]
            rbf = list(np.linspace(0, 0.5, 4)[:-1]) + list(0.5 + 0.5 * np.linspace(0, 1, 4))
            V, F, t, a = ck.tube(np.array(pts), np.array([0.026, 0.024, 0.03, 0.022, 0.02, 0.014, 0.004]), 5, tip=True)
            ring = np.r_[np.repeat(np.array(rbf), 5), [0.0, 1.0]]
            nm = [f"f_{sd}{k}a", f"f_{sd}{k}b"]
            m.add_weighted(V, F, nm, ck.chain_weights(ring, [0, 0.5], nm, 0.05), "skin", {"t": 1.0 + ring})
            fingers.append(nm)
        arms[sd] = (sgn, fingers)
    hem = []
    for k in range(14):
        ang = 2 * math.pi * k / 14
        rad = np.array([math.sin(ang), 0, math.cos(ang) * 0.78])
        p0 = np.array([0.0, 0.42, 0.0]) + rad * 0.6
        ln = 0.32 + 0.16 * ((k * 7) % 5) / 4
        nm = f"hem{k}"
        sk.add(nm, "body", p0)
        pts = np.array([p0 + rad * 0.06 * u + np.array([0, -ln * u, 0]) for u in np.linspace(0, 1, 5)])
        V, F, al, ac = strip(pts, 0.2 * (1 - 0.6 * np.linspace(0, 1, 5)), rad, 0.03)
        m.add(V, F, nm, "cloak", {"y": pts[0, 1] - al * ln, "ang": np.full(len(V), k / 14)})
        hem.append(nm)
    m.build()

    def pose(f, period, sway=1.0, reach=0.0, lean=0.0, curl=0.15, spread=0.0, pull=0.0, fwd=0.0):
        w = 2 * math.pi * f / period
        loc = {"root": M4(np.eye(3), (0, 0.05 * math.sin(w) * sway, fwd)),
               "body": rz(0.05 * math.sin(w) * sway) @ rx(0.03 * math.sin(w + 1) * sway + lean * 0.5),
               "chest": rz(-0.03 * math.sin(w) * sway) @ rx(lean * 0.5),
               "head": rz(0.09 * math.sin(w + 0.8) * sway) @ ry(0.08 * math.sin(w * 0.5 + 0.3) * sway) @ rx(lean * 0.6)}
        for sd, (sgn, fingers) in arms.items():
            loc[f"sh_{sd}"] = rx(-1.35 * reach + 0.5 * pull + 0.06 * math.sin(w + sgn) * sway) @ rz(sgn * (0.12 * reach - 0.05 * pull))
            loc[f"el_{sd}"] = rx(-0.25 * reach + 0.9 * pull)
            loc[f"wr_{sd}"] = rx(-0.25 * reach)
            for k, (fa, fb) in enumerate(fingers):
                c = curl + 0.12 * math.sin(2 * w + k * 0.7) * sway
                loc[fa] = rx(c) @ rz(sgn * spread * (k - 1.5) * 0.25)
                loc[fb] = rx(c * 1.3)
        for k, nm in enumerate(hem):
            loc[nm] = rx(0.16 * math.sin(w + k * 0.6) * sway + 0.3 * lean) @ rz(0.1 * math.cos(w + k * 0.9) * sway)
        return loc

    idle = [sk.solve(pose(f, 16))[0] for f in range(16)]
    N = dict(sway=1.0, reach=0.0, lean=0.0, curl=0.15, spread=0.0, pull=0.0, fwd=0.0)
    U = dict(sway=0.4, reach=0.55, lean=0.05, curl=-0.1, spread=0.6, pull=0.0, fwd=0.0)
    Rc = dict(sway=0.2, reach=1.0, lean=0.22, curl=-0.2, spread=1.0, pull=0.0, fwd=0.35)
    G = dict(sway=0.2, reach=0.95, lean=0.2, curl=1.1, spread=0.2, pull=0.0, fwd=0.35)
    P_ = dict(sway=0.3, reach=0.5, lean=0.05, curl=1.0, spread=0.0, pull=0.6, fwd=0.1)
    table = {0: (N, None, 0), 1: (N, U, 0.5), 2: (U, None, 0), 3: (U, Rc, 0.6), 4: (Rc, None, 0), 5: (G, None, 0),
             6: (G, P_, 0.5), 7: (P_, None, 0), 8: (P_, N, 0.55), 9: (N, None, 0)}
    att = [sk.solve(pose(f, 10, **keys(f, table)))[0] for f in range(10)]

    def paint(P, N_, tag, A):
        n = len(P)
        col = np.zeros((n, 3))
        g = ck.fbm(P, 0.3, 31, 4)
        s = tag == "cloak"
        ang = np.arctan2(P[:, 0], P[:, 2])
        folds = 0.5 + 0.5 * np.sin(ang * 9 + g * 3 + P[:, 1] * 1.5)
        c = mix(hexc("#120f17"), hexc("#2c2536"), 0.25 + 0.45 * folds + 0.2 * g)
        c = mix(c, hexc("#05040a"), ss(2.3, 2.5, P[:, 1]) * ss(0.0, 0.2, P[:, 2]) * 0.8)
        frayed = ss(0.55, 0.3, P[:, 1])
        c = mix(c, hexc("#3a3242"), 0.35 * frayed * (0.5 + 0.5 * np.sin(ang * 31)))
        col[s] = c[s]
        s = tag == "sleeve"
        col[s] = mix(hexc("#16121c"), hexc("#2a2332"), 0.5 + 0.4 * g[s])
        s = tag == "skin"
        t = A.get("t", np.zeros(n))[s]
        c = mix(hexc("#b9b3aa"), hexc("#d7d2c8"), 0.4 + 0.4 * g[s])
        knuckle = np.exp(-((t - 1.5) / 0.04) ** 2) + np.exp(-((t - 1.0) / 0.04) ** 2)
        c = mix(c, hexc("#6e675e"), 0.5 * knuckle)
        c = mix(c, hexc("#1b1717"), ss(1.88, 1.97, t))
        col[s] = c
        s = tag == "mask"
        u, v, front = A["mu"][s], A["mv"][s], A["front"][s]
        c = mix(hexc("#f1ede5"), hexc("#d8d2c6"), 0.25 * g[s] + 0.25 * np.abs(u))
        eye = np.hypot((np.abs(u) - 0.42) / 0.09, (v - 0.32) / 0.28) - 1
        c = mix(c, hexc("#050405"), ss(0.15, -0.1, eye))
        tear = np.hypot((np.abs(u) - 0.42) / 0.035, (v + 0.05) / 0.25) - 1
        c = mix(c, hexc("#7a1420"), 0.8 * ss(0.2, -0.2, tear))
        mouth = np.abs(v + 0.62 + 0.05 * u * u) - 0.025
        c = mix(c, hexc("#1a1214"), ss(0.02, -0.01, mouth) * (np.abs(u) < 0.32))
        c = np.where(front[:, None] > 0.5, c, hexc("#0c0a0e"))
        col[s] = c
        return col, None, None

    views = [("idle 0", "idle", 0, (2.8, 2.6, 4.2), (0, 1.6, 0)), ("idle 8", "idle", 8, (-2.8, 2.4, 4.0), (0, 1.6, 0)),
             ("the mask", "idle", 0, (0.5, 2.5, 1.9), (0, 2.35, 0.2)), ("from behind", "idle", 4, (-2.0, 2.4, -4.0), (0, 1.5, 0)),
             ("attack 2 (hands up)", "attack", 2, (3.2, 2.4, 3.8), (0, 1.7, 0.4)), ("attack 4 (the touch)", "attack", 4, (3.2, 2.4, 3.8), (0, 1.7, 0.6)),
             ("attack 5 (gripping)", "attack", 5, (3.2, 2.4, 3.8), (0, 1.7, 0.6)), ("attack 7 (drawing back)", "attack", 7, (3.2, 2.4, 3.8), (0, 1.7, 0.3))]
    return dict(model=m, scale=1.0, glow=False, ao=0.3, ao_strength=0.65, ground=0.0, bake=("idle", 0),
                anims={"idle": (idle, True, 2.0, {}, "Floating and swaying, fingers twitching, the hem stirring."),
                       "attack": (att, False, 1.0, {"hit": 4, "drain": 6}, "Reaches out (1-3), touches on frame 4, grips (5) and draws back as it drains (6-7).")},
                paint=paint, views=views, mat=dict(roughness=0.7, specular=0.2),
                notes="Floats: its hem's tips are about 0.05 blocks above the model's origin.")


# ===================================================================== stone crab

def stone_crab():
    sk = ck.Skeleton()
    sk.add("root", None, (0, 0, 0))
    sk.add("body", "root", (0, 0.8, 0))
    m = ck.Model(sk)

    def rock(P):
        d = sd_ellipsoid(P, np.array([0, 0.92, -0.05]), np.array([0.92, 0.6, 0.82]))
        d = d + 0.07 * ck.value_noise(P, 0.32, 41) + 0.03 * ck.value_noise(P, 0.13, 42)
        return np.maximum(d, 0.6 - P[:, 1])

    prims = [Prim(rock, (-1.1, 0.5, -1.0), (1.1, 1.65, 1.0), "body", k=0.0, blend=0.1, tag="rock"),
             ell((0, 0.62, 0.0), (0.72, 0.22, 0.62), "body", k=0.12, blend=0.1, tag="under"),
             ell((0, 0.68, 0.55), (0.36, 0.16, 0.2), "body", k=0.08, blend=0.1, tag="under")]
    V, F = ck.sdf_mesh(prims, [], (-1.15, 0.3, -1.05), (1.15, 1.75, 1.05), 0.022, 2600)
    BI, W, tags = ck.prim_weights(prims, [], V, sk)
    m.add(V, F, (BI, W), tags)
    for c, d, ln, r in (((0.25, 1.38, -0.1), (0.2, 1, -0.1), 0.55, 0.11), ((-0.3, 1.33, 0.12), (-0.35, 1, 0.2), 0.45, 0.09),
                        ((0.05, 1.45, -0.35), (0.0, 1, -0.3), 0.6, 0.1), ((0.5, 1.15, 0.25), (0.7, 0.8, 0.2), 0.38, 0.08),
                        ((-0.52, 1.12, -0.32), (-0.7, 0.8, -0.3), 0.42, 0.085), ((-0.05, 1.36, 0.35), (-0.1, 1, 0.45), 0.32, 0.07),
                        ((0.4, 1.25, -0.45), (0.4, 0.9, -0.5), 0.36, 0.07)):
        d = unit(d)
        c = np.array(c) - d * 0.12
        path = np.array([c + d * ln * u for u in (0.0, 0.3, 0.7, 0.86, 1.0)])
        V, F, t, a = ck.tube(path, np.array([r, r, r * 0.96, r * 0.7, 0.004]), 6, tip=True)
        m.add(V, F, "body", "crystal", {"t": t})
    for sgn in (1, -1):
        sd = "l" if sgn > 0 else "r"
        base = np.array([sgn * 0.17, 0.74, 0.6])
        sk.add(f"eye_{sd}", "body", base)
        top = base + np.array([sgn * 0.07, 0.3, 0.1])
        V, F, t, a = ck.tube(np.array([base + (top - base) * u for u in np.linspace(0, 1, 4)]), np.linspace(0.05, 0.035, 4), 6, tip=False)
        m.add(V, F, f"eye_{sd}", "stalk")
        V, F, t, a = sphere(top + np.array([0, 0.04, 0.01]), 0.065, 7, 9)
        m.add(V, F, f"eye_{sd}", "eye")
    legs = {}
    for sgn in (1, -1):
        sd = "l" if sgn > 0 else "r"
        for k, z in enumerate((0.25, -0.08, -0.4)):
            hip = np.array([sgn * 0.55, 0.62, z])
            knee = np.array([sgn * 0.98, 0.88, z * 1.15])
            tip = np.array([sgn * 1.28, 0.0, z * 1.35 + 0.05 * (1 - k)])
            n0, n1 = f"leg{k}{sd}0", f"leg{k}{sd}1"
            sk.add(n0, "body", hip)
            sk.add(n1, n0, knee)
            path = [hip + (knee - hip) * u for u in np.linspace(0, 1, 5)[:-1]] + [knee + (tip - knee) * u for u in np.linspace(0, 1, 6)]
            rb = list(np.linspace(0, 1, 5)[:-1]) + list(1 + np.linspace(0, 1, 6))
            rr = [0.09, 0.1, 0.095, 0.085, 0.095, 0.08, 0.07, 0.055, 0.035, 0.008]
            V, F, t, a = ck.tube(np.array(path), np.array(rr), 6, tip=True)
            ring = np.r_[np.repeat(np.array(rb), 6), [0.0, 2.0]]
            m.add_weighted(V, F, [n0, n1], ck.chain_weights(ring, [0, 1], [n0, n1], 0.08), "stone", {"t": ring / 2})
            legs[(k, sgn)] = (n0, n1)
        S = np.array([sgn * 0.42, 0.68, 0.48])
        E = np.array([sgn * 0.74, 0.86, 0.82])
        Wr = np.array([sgn * 0.52, 0.8, 1.16])
        names = [f"arm{sd}0", f"arm{sd}1", f"arm{sd}2"]
        sk.add(names[0], "body", S)
        sk.add(names[1], names[0], E)
        sk.add(names[2], names[1], Wr)
        sk.add(f"pinch_{sd}", names[2], Wr + np.array([0, -0.06, 0.05]))
        path = [S + (E - S) * u for u in np.linspace(0, 1, 4)[:-1]] + [E + (Wr - E) * u for u in np.linspace(0, 1, 4)]
        rb = list(np.linspace(0, 1, 4)[:-1]) + list(1 + np.linspace(0, 1, 4))
        V, F, t, a = ck.tube(np.array(path), np.array([0.1, 0.11, 0.1, 0.1, 0.11, 0.105, 0.1]), 7, tip=False)
        ring = np.r_[np.repeat(np.array(rb), 7), [0.0, 2.0]]
        m.add_weighted(V, F, names[:2] + [names[2]], ck.chain_weights(ring, [0, 1, 2], names, 0.08), "stone", {"t": ring / 2})
        hand = [Wr + np.array([sgn * (-0.02 * u - 0.12 * u * u), 0.04 * math.sin(math.pi * u), 0.5 * u]) for u in np.linspace(0, 1, 7)]
        V, F, t, a = ck.tube(np.array(hand), np.array([0.16, 0.19, 0.18, 0.14, 0.1, 0.06, 0.006]), 8, tip=True)
        m.add(V, F, names[2], "claw", {"t": t})
        pb = Wr + np.array([0, -0.06, 0.05])
        pinch = [pb + np.array([sgn * (-0.1 * u * u), -0.12 * math.sin(math.pi * u * 0.8), 0.42 * u]) for u in np.linspace(0, 1, 6)]
        V, F, t, a = ck.tube(np.array(pinch), np.array([0.08, 0.085, 0.07, 0.05, 0.03, 0.005]), 6, tip=True)
        m.add(V, F, f"pinch_{sd}", "claw", {"t": t})
    m.build()

    def pose(f, period, walk=True, body_rx=0.0, raise_=0.0, slam=0.0, pinch=0.2, lift=0.0):
        w = 2 * math.pi * f / period
        loc = {"root": M4(np.eye(3), (0, lift + (0.03 * abs(math.cos(2 * w)) if walk else 0.0), 0)),
               "body": rx(body_rx) @ rz((0.04 * math.sin(2 * w)) if walk else 0.0)}
        for (k, sgn), (n0, n1) in legs.items():
            if walk:
                group = (k + (0 if sgn > 0 else 1)) % 2
                ph = 2 * math.pi * (f / period + 0.5 * group)
                up = 0.42 * max(0.0, math.cos(ph))
                loc[n0] = ry(sgn * 0.32 * math.sin(ph)) @ rz(sgn * up)
                loc[n1] = rz(-sgn * up * 0.6)
            else:
                loc[n0] = rz(sgn * 0.1 * raise_)
                loc[n1] = rz(-sgn * 0.08 * raise_)
        for sd, sgn in (("l", 1), ("r", -1)):
            sway = 0.06 * math.sin(w + sgn) if walk else 0.0
            loc[f"arm{sd}0"] = rx(-0.95 * raise_ + 0.55 * slam + sway) @ rz(sgn * 0.15 * raise_)
            loc[f"arm{sd}1"] = rx(-0.35 * raise_ + 0.3 * slam)
            loc[f"arm{sd}2"] = rx(-0.2 * raise_ + 0.25 * slam)
            loc[f"pinch_{sd}"] = rx(pinch + (0.12 * math.sin(w * 2 + sgn) if walk else 0.0))
            loc[f"eye_{sd}"] = rz(sgn * 0.12 * math.sin(w + 2 * sgn)) if walk else rx(-0.2 * raise_)
        return loc

    walk = [sk.solve(pose(f, 16))[0] for f in range(16)]
    N = dict(body_rx=0.0, raise_=0.0, slam=0.0, pinch=0.2, lift=0.0)
    R = dict(body_rx=-0.18, raise_=1.0, slam=0.0, pinch=0.55, lift=0.08)
    R2 = dict(R, raise_=1.15, body_rx=-0.22)
    D = dict(body_rx=0.14, raise_=0.0, slam=1.0, pinch=0.0, lift=-0.06)
    table = {0: (N, None, 0), 1: (N, R, 0.5), 2: (R, None, 0), 3: (R2, None, 0), 4: (R2, D, 0.55), 5: (D, None, 0),
             6: (D, R, 0.15), 7: (D, N, 0.5), 8: (D, N, 0.8), 9: (N, None, 0)}
    att = [sk.solve(pose(f, 10, walk=False, **keys(f, table)))[0] for f in range(10)]

    def paint(P, N_, tag, A):
        n = len(P)
        col = np.zeros((n, 3))
        glow = np.zeros((n, 3))
        g = ck.fbm(P, 0.25, 51, 4)
        d1, d2, idn = ck.cells(P, 0.22, 52)
        crack = ss(0.03, 0.0, d2 - d1)
        s = np.isin(tag, ["rock", "stone", "claw"])
        c = mix(hexc("#4f4a44"), hexc("#7d766b"), 0.3 + 0.4 * g + 0.25 * idn)
        c = mix(c, hexc("#2a2724"), 0.75 * crack)
        lichen = ss(0.25, 0.5, ck.fbm(P, 0.18, 53, 3) + 0.25 * N_[:, 1])
        c = mix(c, hexc("#7b8a4a"), 0.5 * lichen * (tag == "rock"))
        tt = A.get("t", np.zeros(n))
        c = np.where(((tag == "claw") & (tt > 0.75))[:, None], mix(c, hexc("#2e2b28"), 0.6), c)
        col[s] = c[s]
        s = tag == "under"
        col[s] = mix(hexc("#2b2724"), hexc("#3f3a35"), 0.5 + 0.4 * g[s])
        s = tag == "stalk"
        col[s] = hexc("#3a3632")
        s = tag == "crystal"
        cc = mix(hexc("#7fe6ff"), hexc("#b79cff"), 0.5 + 0.5 * np.sin(P[s, 1] * 9 + P[s, 0] * 4))
        cc = mix(cc, hexc("#ffffff"), 0.35 * ss(0.6, 1.0, A["t"][s]))
        col[s] = cc
        glow[s] = cc * 0.9
        s = tag == "eye"
        col[s] = hexc("#d9fbff")
        glow[s] = hexc("#8ff3ff")
        return col, glow, None

    views = [("walk 0", "walk", 0, (2.6, 2.2, 3.4), (0, 0.7, 0.2)), ("walk 4", "walk", 4, (2.6, 2.2, 3.4), (0, 0.7, 0.2)),
             ("walk 8, side", "walk", 8, (3.8, 1.0, 0.6), (0, 0.7, 0.2)), ("from behind", "walk", 12, (-2.2, 2.4, -3.2), (0, 0.7, 0)),
             ("attack 2 (claws up)", "attack", 2, (3.0, 1.8, 3.2), (0, 0.9, 0.5)), ("attack 3", "attack", 3, (3.0, 1.8, 3.2), (0, 0.9, 0.5)),
             ("attack 5 (the slam)", "attack", 5, (3.0, 1.8, 3.2), (0, 0.6, 0.6)), ("attack 7", "attack", 7, (3.0, 1.8, 3.2), (0, 0.7, 0.4))]
    return dict(model=m, scale=1.0, glow=True, ao=0.3, ao_strength=0.7, ground=0.0, bake=("walk", 0),
                anims={"walk": (walk, True, 1.0, {}, "Alternating tripods; a stride is about 0.6 blocks per loop."),
                       "attack": (att, False, 1.0, {"hit": 5}, "Raises both claws (1-3) and slams them down in front on frame 5.")},
                paint=paint, views=views, mat=dict(roughness=0.8, specular=0.25, emission_strength=4.0),
                notes="The glow map holds the crystals and the eyes.")


# ===================================================================== bog lurker (decision 129)

def bog_lurker():
    """A hunched thing of weed and mud rising out of the marsh: long arms with three hooked fingers, a narrow skull with
    a wide mouth and two small glowing eyes, and a lure of light dangling from its brow on a thin stalk."""
    sk = ck.Skeleton()
    sk.add("root", None, (0, 0, 0))
    sk.add("body", "root", (0, 0.9, 0))
    sk.add("chest", "body", (0, 1.55, 0.1))
    sk.add("head", "chest", (0, 1.98, 0.36))
    sk.add("jaw", "head", (0, 1.95, 0.42))
    sk.add("lure0", "head", (0, 2.2, 0.42))
    sk.add("lure1", "lure0", (0, 2.55, 0.6))
    m = ck.Model(sk)
    # the body: a hunched column of weed and mud, wide where it rises out of the water
    ys = np.linspace(0.0, 1.95, 22)
    prof = np.interp(ys, [0.0, 0.25, 0.7, 1.2, 1.6, 1.85, 1.95], [0.62, 0.46, 0.36, 0.4, 0.36, 0.2, 0.12])
    zoff = np.interp(ys, [0.0, 1.0, 1.5, 1.95], [-0.05, 0.0, 0.12, 0.32])
    path = np.array([(0.0, y, z) for y, z in zip(ys, zoff)])
    V, F, t, a = ck.tube(path, np.stack([prof, prof * 0.82], 1), 14, up=(0, 0, 1), tip=False)
    yv = V[:, 1]
    w = ck.chain_weights(yv, [0.0, 1.2, 1.9], ["body", "chest", "head"], 0.15)
    m.add_weighted(V, F, ["body", "chest", "head"], w, "weedbody", {"y": yv})
    # the skull and the jaw
    prims = [ell((0, 2.04, 0.5), (0.14, 0.13, 0.34), "head", k=0.06, blend=0.05, tag="skull"),
             ell((0, 2.13, 0.4), (0.13, 0.08, 0.2), "head", k=0.06, blend=0.05, tag="skull"),
             ell((0, 2.12, 0.66), (0.16, 0.045, 0.08), "head", k=0.03, blend=0.05, tag="skull")]  # the brow over the eyes
    V, F = ck.sdf_mesh(prims, [], (-0.3, 1.8, 0.1), (0.3, 2.3, 0.85), 0.018, 1400)
    BI, W, tags = ck.prim_weights(prims, [], V, sk)
    m.add(V, F, (BI, W), tags)
    prims = [ell((0, 1.9, 0.52), (0.12, 0.05, 0.3), "jaw", k=0.04, blend=0.05, tag="jaw")]
    V, F = ck.sdf_mesh(prims, [], (-0.25, 1.8, 0.2), (0.25, 2.05, 0.85), 0.016, 700)
    BI, W, tags = ck.prim_weights(prims, [], V, sk)
    m.add(V, F, (BI, W), tags)
    for sgn in (1, -1):
        V, F, t, a = sphere((sgn * 0.075, 2.08, 0.72), 0.03, 6, 8)
        m.add(V, F, "head", "eye")
    # the lure: a thin stalk over the brow, its bulb hanging in front of the face
    pts = np.array([(0, 2.18, 0.42), (0, 2.38, 0.46), (0, 2.52, 0.58), (0, 2.56, 0.7), (0, 2.5, 0.82), (0, 2.38, 0.9)])
    V, F, t, a = ck.tube(pts, np.linspace(0.03, 0.015, len(pts)), 5, tip=False)
    ring = np.r_[np.repeat(np.linspace(0, 1, len(pts)), 5), [0.0, 1.0]]
    m.add_weighted(V, F, ["lure0", "lure1"], ck.chain_weights(ring, [0.0, 0.5], ["lure0", "lure1"], 0.1), "stalk")
    V, F, t, a = sphere((0, 2.31, 0.9), 0.075, 7, 9, squash=(1.0, 1.15, 1.0))
    m.add(V, F, "lure1", "lure")
    # the arms: long, thin, three hooked fingers each
    arms = {}
    for sgn in (1, -1):
        sd = "l" if sgn > 0 else "r"
        S = np.array([sgn * 0.36, 1.72, 0.16])
        E = np.array([sgn * 0.6, 1.2, 0.3])
        Wr = np.array([sgn * 0.58, 0.68, 0.46])
        sk.add(f"sh_{sd}", "chest", S)
        sk.add(f"el_{sd}", f"sh_{sd}", E)
        sk.add(f"wr_{sd}", f"el_{sd}", Wr)
        path = [S + (E - S) * u for u in np.linspace(0, 1, 6)[:-1]] + [E + (Wr - E) * u for u in np.linspace(0, 1, 6)]
        rb = list(np.linspace(0, 1, 6)[:-1]) + list(1 + np.linspace(0, 1, 6))
        rr = list(np.linspace(0.11, 0.075, 5)) + list(np.linspace(0.07, 0.045, 6))
        V, F, t, a = ck.tube(np.array(path), np.array(rr), 7, tip=False)
        ring = np.r_[np.repeat(np.array(rb), 7), [0.0, 2.0]]
        names = [f"sh_{sd}", f"el_{sd}", f"wr_{sd}"]
        m.add_weighted(V, F, names, ck.chain_weights(ring, [0, 1, 2], names, 0.08), "arm", {"t": ring / 2})
        fingers = []
        for k in range(3):
            spread = (k - 1) * 0.12
            base = Wr + np.array([sgn * spread * 0.4, -0.06, 0.04])
            d = unit(np.array([sgn * spread, -1.0, 0.35]))
            j1 = base + d * 0.2
            tip = j1 + unit(d + np.array([0, 0.3, 0.6])) * 0.2
            sk.add(f"f_{sd}{k}a", f"wr_{sd}", base)
            sk.add(f"f_{sd}{k}b", f"f_{sd}{k}a", j1)
            pts = [base + (j1 - base) * u for u in np.linspace(0, 1, 4)[:-1]] + [j1 + (tip - j1) * u for u in np.linspace(0, 1, 4)]
            rbf = list(np.linspace(0, 0.5, 4)[:-1]) + list(0.5 + 0.5 * np.linspace(0, 1, 4))
            V, F, t, a = ck.tube(np.array(pts), np.array([0.032, 0.03, 0.03, 0.026, 0.02, 0.012, 0.003]), 5, tip=True)
            ring = np.r_[np.repeat(np.array(rbf), 5), [0.0, 1.0]]
            nm = [f"f_{sd}{k}a", f"f_{sd}{k}b"]
            m.add_weighted(V, F, nm, ck.chain_weights(ring, [0, 0.5], nm, 0.05), "claw", {"t": ring})
            fingers.append(nm)
        arms[sd] = (sgn, fingers)
    # weeds hanging from the shoulders and the back
    weeds = []
    for k in range(12):
        ang = 2 * math.pi * k / 12 + 0.2
        rad = np.array([math.sin(ang), 0, math.cos(ang) * 0.8])
        p0 = np.array([0.0, 1.62 + 0.12 * math.cos(ang), 0.1]) + rad * 0.34
        ln = 0.45 + 0.35 * ((k * 5) % 7) / 6
        nm = f"weed{k}"
        sk.add(nm, "chest", p0)
        pts = np.array([p0 + rad * 0.08 * u + np.array([0, -ln * u, 0]) for u in np.linspace(0, 1, 6)])
        V, F, al, ac = strip(pts, 0.12 * (1 - 0.7 * np.linspace(0, 1, 6)), rad, 0.025)
        m.add(V, F, nm, "weed", {"y": pts[0, 1] - al * ln})
        weeds.append(nm)
    m.build()

    def pose(f, period, sway=1.0, rear=0.0, reach=0.0, grip=0.0, pull=0.0, fwd=0.0, jaw=0.3, rise=0.0):
        w = 2 * math.pi * f / period
        loc = {"root": M4(np.eye(3), (0, rise + 0.04 * math.sin(w) * sway, fwd)),
               "body": rz(0.05 * math.sin(w) * sway) @ rx(-0.25 * rear + 0.35 * reach - 0.1 * pull),
               "chest": rx(0.04 * math.sin(w + 0.5) * sway - 0.3 * rear + 0.3 * reach - 0.15 * pull),
               "head": rz(0.08 * math.sin(w + 1.1) * sway) @ rx(0.2 * rear - 0.2 * reach),
               "jaw": rx(jaw + 0.06 * math.sin(2 * w) * sway),
               "lure0": rx(0.12 * math.sin(w + 0.4) * sway - 0.3 * rear) @ rz(0.1 * math.sin(w * 0.5) * sway),
               "lure1": rx(0.25 * math.sin(w + 1.6) * sway + 0.4 * reach) @ rz(0.15 * math.cos(w) * sway)}
        for sd, (sgn, fingers) in arms.items():
            loc[f"sh_{sd}"] = rx(-1.0 * rear - 1.45 * reach + 0.6 * pull + 0.08 * math.sin(w + sgn) * sway) @ rz(sgn * (0.5 * rear + 0.1 * reach))
            loc[f"el_{sd}"] = rx(-0.4 * rear - 0.3 * reach + 1.1 * pull)
            loc[f"wr_{sd}"] = rx(-0.2 * reach)
            for k, (fa, fb) in enumerate(fingers):
                c = 0.2 + 1.0 * grip + 0.1 * math.sin(2 * w + k) * sway
                loc[fa] = rx(c)
                loc[fb] = rx(c * 1.2)
        for k, nm in enumerate(weeds):
            loc[nm] = rx(0.14 * math.sin(w + k * 0.7) * sway + 0.3 * reach) @ rz(0.1 * math.cos(w + k) * sway)
        return loc

    idle = [sk.solve(pose(f, 16))[0] for f in range(16)]
    N = dict(sway=1.0, rear=0.0, reach=0.0, grip=0.0, pull=0.0, fwd=0.0, jaw=0.3, rise=0.0)
    U = dict(sway=0.3, rear=1.0, reach=0.0, grip=0.0, pull=0.0, fwd=-0.1, jaw=0.75, rise=0.25)
    L = dict(sway=0.2, rear=0.0, reach=1.0, grip=0.0, pull=0.0, fwd=0.7, jaw=0.7, rise=0.1)
    G = dict(sway=0.1, rear=0.0, reach=0.95, grip=1.0, pull=0.0, fwd=0.7, jaw=0.3, rise=0.05)
    P_ = dict(sway=0.2, rear=0.1, reach=0.4, grip=1.0, pull=1.0, fwd=0.2, jaw=0.2, rise=-0.1)
    table = {0: (N, None, 0), 1: (N, U, 0.5), 2: (U, None, 0), 3: (U, L, 0.6), 4: (L, None, 0), 5: (G, None, 0),
             6: (G, P_, 0.5), 7: (P_, None, 0), 8: (P_, N, 0.5), 9: (N, None, 0)}
    att = [sk.solve(pose(f, 10, **keys(f, table)))[0] for f in range(10)]

    def paint(P, N_, tag, A):
        n = len(P)
        col = np.zeros((n, 3))
        glow = np.zeros((n, 3))
        g = ck.fbm(P, 0.22, 61, 4)
        streak = 0.5 + 0.5 * np.sin(np.arctan2(P[:, 0], P[:, 2]) * 13 + g * 4)
        s = np.isin(tag, ["weedbody", "weed"])
        c = mix(hexc("#1d2d24"), hexc("#3d5a3f"), 0.3 + 0.4 * streak + 0.2 * g)
        c = mix(c, hexc("#2a231c"), ss(0.6, 0.0, P[:, 1]) * 0.8)  # mud at the foot
        c = mix(c, hexc("#5f8a4a"), 0.3 * ss(0.55, 0.9, ck.fbm(P, 0.12, 62, 3)))  # pale weed
        col[s] = c[s]
        s = np.isin(tag, ["arm", "claw"])
        c = mix(hexc("#25332a"), hexc("#3a4c3c"), 0.5 + 0.4 * g)
        tt = A.get("t", np.zeros(n))
        c = np.where(((tag == "claw") & (tt > 0.6))[:, None], mix(c, hexc("#141814"), 0.7), c)
        col[s] = c[s]
        s = np.isin(tag, ["skull", "jaw"])
        c = mix(hexc("#2f362c"), hexc("#4c5444"), 0.4 + 0.4 * g)
        c = mix(c, hexc("#070806"), ss(0.0, -0.06, P[:, 1] - 1.97) * (tag == "skull"))  # the mouth's shadow
        c = mix(c, hexc("#070806"), ss(0.02, -0.02, N_[:, 1]) * (tag == "jaw"))  # the inside of the jaw
        sock = np.hypot(np.abs(P[:, 0]) - 0.075, (P[:, 1] - 2.08) * 1.2)
        c = mix(c, hexc("#0a0c09"), ss(0.075, 0.04, sock) * (P[:, 2] > 0.55))  # sunken sockets round the eyes
        col[s] = c[s]
        s = tag == "stalk"
        col[s] = hexc("#2f3d2d")
        s = tag == "eye"
        col[s] = hexc("#e8fff0")
        glow[s] = hexc("#a8ffc8")
        s = tag == "lure"
        col[s] = hexc("#fff6c8")
        glow[s] = hexc("#ffe58a")
        return col, glow, None

    views = [("idle 0", "idle", 0, (2.8, 2.4, 4.0), (0, 1.4, 0.2)), ("idle 8", "idle", 8, (-2.8, 2.2, 3.8), (0, 1.4, 0.2)),
             ("the face", "idle", 0, (0.6, 2.2, 2.0), (0, 2.05, 0.5)), ("from behind", "idle", 4, (-2.0, 2.4, -3.6), (0, 1.3, 0)),
             ("attack 2 (rearing)", "attack", 2, (3.4, 2.4, 3.6), (0, 1.5, 0.4)), ("attack 4 (the lunge)", "attack", 4, (3.4, 2.2, 3.6), (0, 1.3, 0.8)),
             ("attack 5 (the grab)", "attack", 5, (3.4, 2.2, 3.6), (0, 1.2, 0.8)), ("attack 7 (dragging)", "attack", 7, (3.4, 2.2, 3.6), (0, 1.2, 0.4))]
    return dict(model=m, scale=1.0, glow=True, ao=0.3, ao_strength=0.7, ground=0.0, bake=("idle", 0),
                anims={"idle": (idle, True, 2.0, {}, "Breathing and swaying, the lure swinging, the weeds stirring."),
                       "attack": (att, False, 1.0, {"hit": 5}, "Rears up (1-2), lunges with both arms (3-4), grabs on frame 5 and drags back (6-8).")},
                paint=paint, views=views, mat=dict(roughness=0.6, specular=0.4, emission_strength=5.0),
                notes="Its foot is a mass of weed and mud; in the game it rises out of the water. The glow map holds the eyes and the lure.")


# ===================================================================== root warden (decision 129)

def root_warden():
    """A tree that walks: a thick trunk on four root legs, a carved bark face with two glowing knots for eyes, heavy
    branch arms ending in twig fingers, a crown of branches with clumps of glowing leaves, moss on the shoulders."""
    sk = ck.Skeleton()
    sk.add("root", None, (0, 0, 0))
    sk.add("body", "root", (0, 1.1, 0))
    sk.add("chest", "body", (0, 1.9, 0))
    sk.add("head", "chest", (0, 2.55, 0.05))
    m = ck.Model(sk)
    ys = np.linspace(0.75, 3.0, 24)
    prof = np.interp(ys, [0.75, 1.0, 1.6, 2.2, 2.6, 2.9, 3.0], [0.46, 0.56, 0.6, 0.55, 0.45, 0.32, 0.18])
    path = np.array([(0.0, y, 0.0) for y in ys])
    V, F, t, a = ck.tube(path, np.stack([prof, prof * 0.85], 1), 18, up=(0, 0, 1), tip=False)
    yv = V[:, 1]
    w = ck.chain_weights(yv, [0.9, 1.8, 2.6], ["body", "chest", "head"], 0.18)
    m.add_weighted(V, F, ["body", "chest", "head"], w, "bark", {"y": yv})
    # the brow over the face and the moss on the shoulders
    prims = [ell((0, 2.48, 0.34), (0.36, 0.08, 0.16), "head", k=0.05, blend=0.05, tag="bark"),
             ell((0.42, 2.22, 0.0), (0.3, 0.14, 0.32), "chest", k=0.08, blend=0.05, tag="moss"),
             ell((-0.42, 2.25, 0.0), (0.3, 0.14, 0.3), "chest", k=0.08, blend=0.05, tag="moss")]
    V, F = ck.sdf_mesh(prims, [], (-0.8, 2.0, -0.4), (0.8, 2.65, 0.6), 0.02, 1400)
    BI, W, tags = ck.prim_weights(prims, [], V, sk)
    m.add(V, F, (BI, W), tags)
    for sgn in (1, -1):
        V, F, t, a = sphere((sgn * 0.17, 2.36, 0.47), 0.07, 6, 8, squash=(1.0, 0.8, 0.6))
        m.add(V, F, "head", "eye")
    # four root legs splaying out
    legs = []
    for k, (lx, lz) in enumerate(((0.32, 0.3), (-0.32, 0.3), (0.32, -0.3), (-0.32, -0.3))):
        hip = np.array([lx, 0.95, lz])
        out = unit(np.array([lx, 0, lz]))
        knee = hip + out * 0.45 + np.array([0, -0.35, 0])
        tip = knee + out * 0.45 + np.array([0, -0.6, 0])
        n0, n1 = f"leg{k}a", f"leg{k}b"
        sk.add(n0, "body", hip)
        sk.add(n1, n0, knee)
        pts = [hip + (knee - hip) * u for u in np.linspace(0, 1, 5)[:-1]] + [knee + (tip - knee) * u for u in np.linspace(0, 1, 6)]
        rb = list(np.linspace(0, 1, 5)[:-1]) + list(1 + np.linspace(0, 1, 6))
        rr = [0.24, 0.22, 0.2, 0.19, 0.18, 0.16, 0.13, 0.1, 0.07, 0.02]
        V, F, t, a = ck.tube(np.array(pts), np.array(rr), 8, tip=True)
        ring = np.r_[np.repeat(np.array(rb), 8), [0.0, 2.0]]
        m.add_weighted(V, F, [n0, n1], ck.chain_weights(ring, [0, 1], [n0, n1], 0.1), "rootleg", {"t": ring / 2})
        legs.append((n0, n1, lx, lz))
    # branch arms with twig fingers
    arms = {}
    for sgn in (1, -1):
        sd = "l" if sgn > 0 else "r"
        S = np.array([sgn * 0.55, 2.2, 0.0])
        E = np.array([sgn * 0.98, 1.68, 0.12])
        Wr = np.array([sgn * 1.04, 1.08, 0.3])
        sk.add(f"sh_{sd}", "chest", S)
        sk.add(f"el_{sd}", f"sh_{sd}", E)
        sk.add(f"wr_{sd}", f"el_{sd}", Wr)
        path = [S + (E - S) * u for u in np.linspace(0, 1, 6)[:-1]] + [E + (Wr - E) * u for u in np.linspace(0, 1, 6)]
        rb = list(np.linspace(0, 1, 6)[:-1]) + list(1 + np.linspace(0, 1, 6))
        rr = list(np.linspace(0.2, 0.15, 5)) + list(np.linspace(0.15, 0.1, 6))
        V, F, t, a = ck.tube(np.array(path), np.array(rr), 8, tip=False)
        ring = np.r_[np.repeat(np.array(rb), 8), [0.0, 2.0]]
        names = [f"sh_{sd}", f"el_{sd}", f"wr_{sd}"]
        m.add_weighted(V, F, names, ck.chain_weights(ring, [0, 1, 2], names, 0.1), "branch", {"t": ring / 2})
        fingers = []
        for k in range(3):
            spread = (k - 1) * 0.35
            base = Wr + np.array([0, -0.05, 0.02])
            d = unit(np.array([sgn * spread * 0.6, -1.0, 0.3 + 0.2 * abs(k - 1)]))
            j1 = base + d * 0.28
            tip = j1 + unit(d + np.array([sgn * spread * 0.4, 0.1, 0.25])) * 0.3
            sk.add(f"f_{sd}{k}a", f"wr_{sd}", base)
            sk.add(f"f_{sd}{k}b", f"f_{sd}{k}a", j1)
            pts = [base + (j1 - base) * u for u in np.linspace(0, 1, 4)[:-1]] + [j1 + (tip - j1) * u for u in np.linspace(0, 1, 4)]
            rbf = list(np.linspace(0, 0.5, 4)[:-1]) + list(0.5 + 0.5 * np.linspace(0, 1, 4))
            V, F, t, a = ck.tube(np.array(pts), np.array([0.07, 0.065, 0.06, 0.05, 0.04, 0.025, 0.006]), 6, tip=True)
            ring = np.r_[np.repeat(np.array(rbf), 6), [0.0, 1.0]]
            nm = [f"f_{sd}{k}a", f"f_{sd}{k}b"]
            m.add_weighted(V, F, nm, ck.chain_weights(ring, [0, 0.5], nm, 0.05), "branch", {"t": 1.0 + ring})
            fingers.append(nm)
        arms[sd] = (sgn, fingers)
    # the crown: short branches with clumps of leaves
    crown = []
    for k, (cx, cy, cz) in enumerate(((0.35, 3.25, 0.1), (-0.4, 3.2, -0.05), (0.05, 3.45, -0.25), (0.0, 3.3, 0.3), (-0.15, 3.05, -0.4))):
        base = np.array([cx * 0.4, 2.9, cz * 0.4])
        tipp = np.array([cx, cy, cz])
        nm = f"crown{k}"
        sk.add(nm, "head", base)
        V, F, t, a = ck.tube(np.array([base + (tipp - base) * u for u in np.linspace(0, 1, 5)]), np.linspace(0.08, 0.03, 5), 6, tip=True)
        m.add(V, F, nm, "branch")
        prims = [ell(tipp + np.array([0, 0.08, 0]), (0.32, 0.24, 0.3), nm, k=0.05, blend=0.05, tag="leaves")]
        lo = tipp - 0.45
        hi = tipp + 0.45
        V, F = ck.sdf_mesh(prims, [], lo, hi, 0.03, 260)
        BI, W, tags = ck.prim_weights(prims, [], V, sk)
        m.add(V, F, (BI, W), tags)
        crown.append(nm)
    m.build()

    def pose(f, period, walk=True, raise_=0.0, slam=0.0, lean=0.0, lift=0.0):
        w = 2 * math.pi * f / period
        loc = {"root": M4(np.eye(3), (0, lift + (0.05 * abs(math.sin(w)) if walk else 0.0), 0)),
               "body": rz((0.07 * math.sin(w)) if walk else 0.0) @ rx(lean * 0.4),
               "chest": rx(-0.25 * raise_ + 0.3 * slam + lean * 0.3) @ rz((-0.04 * math.sin(w)) if walk else 0.0),
               "head": rx(0.1 * raise_ - 0.15 * slam) @ rz((0.05 * math.sin(w + 0.6)) if walk else 0.0)}
        for i, (n0, n1, lx, lz) in enumerate(legs):
            if walk:
                group = 0 if (lx > 0) == (lz > 0) else 1
                ph = w + math.pi * group
                up = 0.35 * max(0.0, math.sin(ph))
                loc[n0] = rx(-0.3 * math.cos(ph) * (1 if lz > 0 else -1) * 0.5) @ rz(-up * (1 if lx > 0 else -1) * 0.6)
                loc[n1] = rz(up * (1 if lx > 0 else -1) * 0.4)
            else:
                loc[n0] = rz(0.1 * slam * (1 if lx > 0 else -1))
                loc[n1] = np.eye(3)
        for sd, (sgn, fingers) in arms.items():
            swing = 0.25 * math.sin(w + (0 if sgn > 0 else math.pi)) if walk else 0.0
            loc[f"sh_{sd}"] = rx(-2.4 * raise_ - 0.9 * slam + swing) @ rz(sgn * (0.35 * raise_ - 0.1 * slam))
            loc[f"el_{sd}"] = rx(-0.5 * raise_ - 0.2 * slam)
            loc[f"wr_{sd}"] = rx(-0.3 * raise_ + 0.4 * slam)
            for k, (fa, fb) in enumerate(fingers):
                c = 0.2 + 0.4 * slam + (0.08 * math.sin(2 * w + k) if walk else 0.0)
                loc[fa] = rx(c)
                loc[fb] = rx(c)
        for k, nm in enumerate(crown):
            loc[nm] = rx(0.06 * math.sin(w + k) + 0.2 * slam) @ rz(0.06 * math.cos(w + k * 1.3))
        return loc

    walk = [sk.solve(pose(f, 16))[0] for f in range(16)]
    N = dict(raise_=0.0, slam=0.0, lean=0.0, lift=0.0)
    U = dict(raise_=1.0, slam=0.0, lean=-0.35, lift=0.1)
    U2 = dict(raise_=1.1, slam=0.0, lean=-0.45, lift=0.15)
    D = dict(raise_=0.0, slam=1.0, lean=0.5, lift=-0.08)
    table = {0: (N, None, 0), 1: (N, U, 0.5), 2: (U, None, 0), 3: (U2, None, 0), 4: (U2, D, 0.5), 5: (D, None, 0),
             6: (D, None, 0), 7: (D, N, 0.4), 8: (D, N, 0.75), 9: (N, None, 0)}
    att = [sk.solve(pose(f, 10, walk=False, **keys(f, table)))[0] for f in range(10)]

    def paint(P, N_, tag, A):
        n = len(P)
        col = np.zeros((n, 3))
        glow = np.zeros((n, 3))
        g = ck.fbm(P, 0.25, 71, 4)
        ang = np.arctan2(P[:, 0], P[:, 2])
        furrow = 0.5 + 0.5 * np.sin(ang * 11 + g * 3 + P[:, 1] * 0.8)
        s = np.isin(tag, ["bark", "rootleg", "branch"])
        c = mix(hexc("#2a221d"), hexc("#5a4a3c"), 0.25 + 0.5 * furrow + 0.15 * g)
        c = mix(c, hexc("#4f7a62"), 0.45 * ss(0.5, 0.8, ck.fbm(P, 0.14, 72, 3)) * ss(0.2, 0.7, N_[:, 1]))  # moss on top faces
        # the face: hollows round the eyes and a gash of a mouth on the front of the trunk
        face = (P[:, 2] > 0.2) & (P[:, 1] > 1.9) & (P[:, 1] < 2.55) & (tag == "bark")
        mouth = face & (np.abs(P[:, 1] - 2.05 - 0.04 * np.cos(P[:, 0] * 6)) < 0.045) & (np.abs(P[:, 0]) < 0.24)
        hollow = face & (np.hypot(np.abs(P[:, 0]) - 0.17, (P[:, 1] - 2.36) * 1.3) < 0.14)
        c = np.where(mouth[:, None], hexc("#0b0806"), c)
        c = np.where(hollow[:, None], mix(c, hexc("#120d09"), 0.85), c)
        glow = np.where(mouth[:, None], hexc("#3a2a10") * 0.6, glow)
        col[s] = c[s]
        s = tag == "moss"
        col[s] = mix(hexc("#3c6b52"), hexc("#6aa57e"), 0.4 + 0.5 * g[s])
        s = tag == "leaves"
        cl = mix(hexc("#2f6f62"), hexc("#5fb39a"), 0.4 + 0.5 * g[s])
        bud = ss(0.72, 0.85, ck.fbm(P[s], 0.06, 73, 2))
        cl = mix(cl, hexc("#c8fff0"), bud)
        col[s] = cl
        glow[s] = hexc("#8ff0d8") * bud[:, None]
        s = tag == "eye"
        col[s] = hexc("#ffe09a")
        glow[s] = hexc("#ffc860")
        return col, glow, None

    views = [("walk 0", "walk", 0, (3.4, 2.8, 4.6), (0, 1.7, 0)), ("walk 4", "walk", 4, (3.4, 2.8, 4.6), (0, 1.7, 0)),
             ("the face", "walk", 0, (0.8, 2.5, 2.4), (0, 2.3, 0.3)), ("from behind", "walk", 8, (-2.6, 2.8, -4.2), (0, 1.7, 0)),
             ("attack 2 (arms up)", "attack", 2, (3.8, 2.6, 4.2), (0, 2.0, 0.3)), ("attack 3", "attack", 3, (3.8, 2.6, 4.2), (0, 2.0, 0.3)),
             ("attack 5 (the slam)", "attack", 5, (3.8, 2.4, 4.2), (0, 1.4, 0.6)), ("attack 7", "attack", 7, (3.8, 2.4, 4.2), (0, 1.6, 0.4))]
    return dict(model=m, scale=1.0, glow=True, ao=0.35, ao_strength=0.75, ground=0.0, bake=("walk", 0),
                anims={"walk": (walk, True, 1.5, {}, "A heavy walk on four roots; about 1.2 blocks a loop."),
                       "attack": (att, False, 1.0, {"hit": 5}, "Raises both branch arms high (1-3) and slams them into the ground on frame 5.")},
                paint=paint, views=views, mat=dict(roughness=0.85, specular=0.2, emission_strength=4.0),
                notes="The glow map holds the eyes, the mouth's ember and the buds in the leaves.")


SPIRITS = {"lantern_wisp": lantern_wisp, "hollow_stag": hollow_stag, "ink_serpent": ink_serpent, "mask_watcher": mask_watcher,
           "stone_crab": stone_crab, "bog_lurker": bog_lurker, "root_warden": root_warden}


# ===================================================================== the runner

def build_one(name: str) -> None:
    print(f"{name}:")
    sp = SPIRITS[name]()
    model = sp["model"]
    atlas = ck.Atlas(model, SIZE, padding=3)
    frames_of = {a: [ck.skin(model.V, model.BI, model.W, S) for S in v[0]] for a, v in sp["anims"].items()}
    bake_V = frames_of[sp["bake"][0]][sp["bake"][1]]
    ao = ck.bake_ao(bake_V[atlas.vmap], atlas, distance=sp["ao"], samples=32, ground=sp["ground"])
    rgb, glow, alpha, covered = ck.paint_atlas(model, atlas, sp["paint"], ao=ao, ao_strength=sp["ao_strength"])
    tex_dir = ck.TEXTURES / name
    tex = tex_dir / f"{name}.png"
    ck.save_texture(tex, rgb, alpha if name == "lantern_wisp" else None, covered)
    gpath = None
    if sp["glow"]:
        gpath = tex_dir / f"{name}_glow.png"
        ck.save_texture(gpath, glow, None, covered)
    ex = ck.Export(model, atlas, sp["scale"], f"avatarbending:textures/entity/{name}/{name}.png",
                   f"avatarbending:textures/entity/{name}/{name}_glow.png" if sp["glow"] else None)
    for anim, (_, loop, ticks, events, notes) in sp["anims"].items():
        ex.write(f"{name}_{anim}", frames_of[anim], loop, ticks, notes, events)
    info = {"scale": sp["scale"], "meshes": [f"{name}_{a}" for a in sp["anims"]], "texture": ex.texture}
    if sp.get("notes"):
        info["notes"] = sp["notes"]
    ck.record(ex.entries, name, info)
    dark = sp.get("dark", False)
    scene, cam = ck.stage(name, ground_color=(0.07, 0.07, 0.08), sky_top=(0.02, 0.025, 0.04) if dark else (0.1, 0.11, 0.14),
                          sky_bottom=(0.08, 0.09, 0.12) if dark else (0.45, 0.45, 0.48), ground=sp["ground"] is not None or not dark)
    mat = ck.preview_material(name, tex, glow=gpath, **sp["mat"])
    pv = ck.Preview(name, model, atlas, mat)
    shots = [(lbl, (lambda a=a, f=f, at=at, tg=tg: (pv.set(frames_of[a][f]), ck.shoot(scene, cam, at, tg, 40))))
             for lbl, a, f, at, tg in sp["views"]]
    ck.sheet(name, shots, lambda p: abx.render(scene, p, cam), cols=4)
    abx.save_blend(name)


if __name__ == "__main__":
    for nm in (sys.argv[1:] or list(SPIRITS)):
        build_one(nm)
