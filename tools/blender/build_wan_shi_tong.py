"""Wan Shi Tong, the guardian owl of the spirit library (decision 128), modelled, rigged, painted and animated in Python.

An original design after the owner's picture (visual reference only): a huge black owl about 5 blocks tall, a bell of
dark feathers with no neck to speak of, a white heart-shaped face disc with a raised rim, dark eyes with a faint
glint, a pale hooked beak and dark talons gripping the ground. At rest the great wings are folded round the body like a
cloak; in flight they open to about 13 blocks.

How the wings work: every feather is a rigid piece on its own bone, modelled with the wings spread as a heraldic bird
holds them (span outwards, the feathers hanging down, their upper sides facing back), so flight is plain forward
kinematics once the body pitches forward. To fold them, the shoulders swing the wings round the front of the body,
the elbows and wrists close and every feather turns back to hang down; then each feather is laid onto a layer just
outside the body's distance field ("draping": secondaries, primaries and coverts on layers 0.09, 0.16 and 0.23 blocks
out), so the folded cloak follows the body's shape and never cuts into it.

Animations (same vertices): idle (16, looping: breathing, the head turning and tilting, the cloak stirring), talk (12:
the head turns away, then round to the one it speaks to and tilts, the beak moves, the wings lift a little; it starts
and ends at the rest pose, so it can repeat), fly (12, looping: the body pitched forward, a quick down-stroke and a
slower up-stroke with the hands flexed, the primaries spreading, the tail fanned, the talons tucked).

Writes models/mesh/wan_shi_tong_{idle,talk,fly}.abm, textures/entity/wan_shi_tong/wan_shi_tong.png, the entries in
models/mesh/creatures.json, tools/blender/blend/wan_shi_tong.blend and tools/blender/previews/wan_shi_tong.jpg.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
import creature_kit as ck  # noqa: E402
from creature_kit import M4, T4, ease, hexc, mix, rx, ry, rz, ss, unit  # noqa: E402
from koizilla_shape import cone, ell, evaluate, grid_sdf, smin  # noqa: E402

SCALE = 2.2
SIZE = 1024
TEX_DIR = ck.TEXTURES / "wan_shi_tong"
SD = {1: "l", -1: "r"}
FACE_C = np.array([0.0, 4.0])          # the face disc's centre (x, y)
S0 = np.array([1.12, 3.3, -0.2])       # left shoulder
ARM, FORE, HAND = 1.55, 1.65, 0.95
LAYER = {"ter": 0.08, "sec": 0.08, "pri": 0.15, "cov": 0.22}
EYES = [np.array([s * 0.31, 4.1, 0.83]) for s in (1, -1)]
BEAK = [np.array(p) for p in ((0, 4.02, 0.78), (0, 3.92, 0.98), (0, 3.78, 1.03), (0, 3.68, 0.99))]


def heart(n=40):
    """The face disc's outline in the face's plane (x, y from its centre): lobes at the top, a point at the chin."""
    t = np.linspace(0, 2 * math.pi, n, endpoint=False)
    x = 16 * np.sin(t) ** 3
    y = 13 * np.cos(t) - 5 * np.cos(2 * t) - 2 * np.cos(3 * t) - np.cos(4 * t)
    return np.stack([x / 16 * 0.84, (y + 17) / 28.9 * 1.68 - 0.98], axis=1)


def in_heart(u, v):
    """Signed-ish distance to the heart outline (negative inside), by angle from its centre."""
    h = heart(400)
    ang_h = np.arctan2(h[:, 1] + 0.1, h[:, 0])
    r_h = np.hypot(h[:, 0], h[:, 1] + 0.1)
    order = np.argsort(ang_h)
    ang_h, r_h = ang_h[order], r_h[order]
    a = np.arctan2(v + 0.1, u)
    r = np.hypot(u, v + 0.1)
    rh = np.interp(a, ang_h, r_h, period=2 * math.pi)
    return r - rh


class Owl:
    def __init__(self):
        sk = self.skel = ck.Skeleton()
        sk.add("root", None, (0, 0, 0))
        sk.add("body", "root", (0, 1.9, 0))
        sk.add("head", "body", (0, 3.45, 0.0))
        sk.add("beak_lo", "head", (0, 3.92, 0.86))
        sk.add("tail", "body", (0, 1.05, -0.95))
        self.tail = []
        for k in range(7):
            a = math.radians(-27 + 9 * k)
            d = unit(np.array([math.sin(a) * 0.55, -0.42, -0.9]))
            root = np.array([math.sin(a) * 0.35, 1.05, -0.95 + 0.06 * math.cos(a)])
            sk.add(f"t{k}", "tail", root)
            self.tail.append((f"t{k}", root, d, 1.45 - 0.12 * abs(k - 3), 0.42))
        for sgn in (1, -1):
            sd = SD[sgn]
            sk.add(f"leg_{sd}", "body", (sgn * 0.5, 0.8, 0.25))
            sk.add(f"foot_{sd}", f"leg_{sd}", (sgn * 0.46, 0.26, 0.52))
        self.feathers = []
        for sgn in (1, -1):
            sd = SD[sgn]
            S = S0 * np.array([sgn, 1, 1])
            E = S + np.array([sgn * ARM, -0.05, 0.0])
            W = E + np.array([sgn * FORE, 0.1, 0.0])
            T = W + np.array([sgn * HAND, 0.05, 0.0])
            self.joints = getattr(self, "joints", {})
            self.joints[sd] = (S, E, W, T)
            sk.add(f"sh_{sd}", "body", S)
            sk.add(f"el_{sd}", f"sh_{sd}", E)
            sk.add(f"wr_{sd}", f"el_{sd}", W)
            n_dorsal = np.array([0.0, 0.0, -1.0])
            for k, t in enumerate((0.25, 0.55, 0.85)):
                r = S + (E - S) * t + np.array([0, -0.1, 0.02])
                self.add_feather(f"ter_{sd}{k}", f"sh_{sd}", r, unit(np.array([-sgn * 0.12, -1, 0])), n_dorsal, 1.6, 0.72, "ter", sgn, k)
            for k in range(9):
                t = (k + 0.5) / 9
                r = E + (W - E) * t + np.array([0, -0.1, 0.0])
                self.add_feather(f"sec_{sd}{k}", f"el_{sd}", r, unit(np.array([sgn * 0.09 * t, -1, 0])), n_dorsal, 2.1 - 0.15 * t, 0.68, "sec", sgn, k)
            for k in range(8):
                t = k / 7
                r = W + (T - W) * t + np.array([0, -0.06, 0.0])
                a = math.radians(14 + 58 * t ** 1.1)
                L = 2.05 + 0.45 * math.sin(math.pi * (0.25 + 0.6 * t))
                self.add_feather(f"pri_{sd}{k}", f"wr_{sd}", r, np.array([sgn * math.sin(a), -math.cos(a), 0.0]), n_dorsal, L, 0.62 - 0.1 * t, "pri", sgn, k)
            for k in range(9):
                t = (k + 0.5) / 9
                r = S + (W - S) * t * 1.08 + np.array([0, 0.02, -0.07])
                parent = f"sh_{sd}" if t < ARM / (ARM + FORE) else f"el_{sd}"
                self.add_feather(f"cov_{sd}{k}", parent, r, unit(np.array([sgn * 0.05, -1, 0])), n_dorsal, 1.0 + 0.3 * math.sin(math.pi * t), 0.82, "cov", sgn, k)
        self.build_body()

    def add_feather(self, name, parent, root, d, n, length, width, kind, sgn, k):
        self.skel.add(name, parent, root)
        self.feathers.append(dict(name=name, root=np.asarray(root, float), d=unit(d), n=unit(n), L=length, w=width, kind=kind, sgn=sgn, k=k))

    # ----------------------------------------------------------------- the body's shape

    def build_body(self):
        P = []
        P.append(ell((0, 1.5, -0.05), (1.44, 1.5, 1.26), "body", k=0.0, blend=0.25, tag="feather"))
        P.append(ell((0, 2.75, -0.08), (1.14, 1.2, 1.04), "body", k=0.5, blend=0.25, tag="feather"))
        P.append(ell((0, 2.15, 0.35), (1.06, 1.25, 0.86), "body", k=0.4, blend=0.25, tag="feather"))
        P.append(ell((0, 4.1, 0.1), (1.04, 0.96, 0.96), "head", k=0.55, blend=0.22, tag="head"))
        P.append(ell((0, 3.98, 0.58), (0.92, 0.86, 0.52), "head", k=0.18, blend=0.22, tag="head"))
        for sgn in (1, -1):
            P.append(cone((sgn * 0.52, 0.82, 0.22), (sgn * 0.46, 0.3, 0.48), 0.34, 0.2, f"leg_{SD[sgn]}", k=0.28, blend=0.12, tag="feather"))
        self.body_prims = list(P)
        # the face disc's rim: a ridge along the heart, laid on the head's surface
        h = heart(36)
        pts = []
        for u, v in h:
            z = self.surface_z(u, FACE_C[1] + v)
            pts.append(np.array([u, FACE_C[1] + v, z - 0.01]))
        self.top_prims = []
        P = self.top_prims
        for a, b in zip(pts, pts[1:] + pts[:1]):
            P.append(cone(a, b, 0.075, 0.075, "head", k=0.05, blend=0.05, tag="rim"))
        for c in EYES:
            P.append(ell(c, (0.15, 0.15, 0.12), "head", k=0.03, blend=0.04, tag="eye"))
        beak = BEAK
        for (a, b), (ra, rb) in zip(zip(beak, beak[1:]), ((0.12, 0.085), (0.085, 0.05), (0.05, 0.016))):
            P.append(cone(a, b, ra, rb, "head", k=0.04, blend=0.04, tag="beak"))
        P.append(cone((0, 3.88, 0.84), (0, 3.8, 0.95), 0.07, 0.03, "beak_lo", k=0.03, blend=0.03, tag="beak"))
        self.prims = self.body_prims + self.top_prims
        self.dish = ell((0, 4.0, 1.97), (1.12, 1.12, 1.12), "head", k=0.12, tag="face")
        self.subs = [self.dish]

    def surface_z(self, x, y):
        zs = np.linspace(2.5, -0.5, 600)
        d = evaluate(self.body_prims, [], np.stack([np.full_like(zs, x), np.full_like(zs, y), zs], axis=1))
        return float(zs[int(np.argmax(d < 0))])

    def sdf(self, P):
        return evaluate(self.body_prims, [], np.atleast_2d(P))

    def push(self, p, off, hug=False):
        """p moved along the body's distance gradient until it is off blocks outside the surface (out only, or onto
        that layer when hug)."""
        p = np.array(p, float)
        e = 0.02
        for _ in range(5):
            d = float(self.sdf(p)[0])
            if d >= off and not hug:
                break
            if abs(d - off) < 1e-3:
                break
            g = np.array([(self.sdf(p + dv)[0] - self.sdf(p - dv)[0]) for dv in np.eye(3) * e]) / (2 * e)
            p = p + unit(g) * (off - d)
        return p

    def grad(self, p):
        e = 0.03
        return unit(np.array([(self.sdf(p + dv)[0] - self.sdf(p - dv)[0]) for dv in np.eye(3) * e]))

    # ----------------------------------------------------------------- geometry

    def build(self) -> ck.Model:
        sk = self.skel
        m = ck.Model(sk)
        lo, hi, h = (-1.7, -0.1, -1.55), (1.7, 5.2, 1.6), 0.024
        vol1, origin = grid_sdf(self.body_prims, self.subs, lo, hi, h)
        vol2, _ = grid_sdf(self.top_prims, [], lo, hi, h)
        V, F = ck.volume_mesh(smin(vol1.astype(float), vol2.astype(float), 0.03).astype(np.float32), origin, h, 6200)
        BI, W, tags = ck.prim_weights(self.prims, [], V, sk)
        on_dish = (np.abs(self.dish(V)) < 0.035) & ~np.isin(tags, ["eye", "beak", "rim"])
        tags[on_dish] = "face"
        m.add(V, F, (BI, W), tags, {"bx": V[:, 0], "by": V[:, 1], "bz": V[:, 2]})
        for f in self.feathers + [dict(name=n, root=r, d=d, n=unit(np.cross([1.0, 0.0, 0.0], d)), L=L, w=w, kind="tail", sgn=1, k=0)
                                  for n, r, d, L, w in self.tail]:
            self.feather_mesh(m, f)
        for sgn in (1, -1):
            sd = SD[sgn]
            S, E, Wr, T = self.joints[sd]
            path, rb = [], []
            for a, b, n, kb in ((S, E, 5, 0), (E, Wr, 5, 1), (Wr, T, 4, 2)):
                for q in range(n):
                    path.append(a + (b - a) * q / n)
                    rb.append(kb + q / n)
            path.append(T)
            rb.append(3.0)
            rad = np.array([0.26 - 0.05 * r for r in rb])
            V, F, t_attr, a_attr = ck.tube(np.array(path), rad, 8, up=(0, 0, -1), tip=False)
            ring = np.r_[np.repeat(np.array(rb), 8), [0.0, 3.0]]
            names = [f"sh_{sd}", f"el_{sd}", f"wr_{sd}"]
            m.add_weighted(V, F, names, ck.chain_weights(ring, [0, 1, 2], names, 0.15), "arm", {"fs": ring / 3.0})
            self.talons(m, sgn)
        return m.build()

    def feather_mesh(self, m, f):
        nu, nv = 6, 3
        d, n = f["d"], f["n"]
        a = unit(np.cross(d, n))
        L, w = f["L"], f["w"]
        outer = np.zeros((nu, nv, 3))
        inner = np.zeros((nu, nv, 3))
        fs, fa = [], []
        for i in range(nu):
            s = i / (nu - 1)
            width = w * (0.55 + 0.45 * math.sin(math.pi * min(1.0, 0.35 + 0.75 * s))) * (1 - 0.65 * s ** 3)
            if f["kind"] == "pri":
                width *= 1 - 0.35 * s
            camber = 0.06 * L * s * s
            for j in range(nv):
                u = j / (nv - 1) * 2 - 1
                arch = 0.035 * (1 - u * u)
                p = f["root"] + d * s * L + a * u * width * 0.5 + n * (camber + arch)
                th = 0.045 * (1 - 0.6 * s) * (1 - 0.5 * u * u)
                outer[i, j] = p
                inner[i, j] = p - n * th
        V, F = ck.shell(outer, inner, nu, nv)
        fs = np.r_[np.repeat(np.linspace(0, 1, nu), nv)] ; fs = np.r_[fs, fs]
        fa = np.tile(np.linspace(-1, 1, nv), nu) ; fa = np.r_[fa, fa]
        kind = {"ter": 0.2, "sec": 0.4, "pri": 0.6, "cov": 0.8, "tail": 1.0}[f["kind"]]
        m.add(V, F, f["name"], "plume", {"fs": fs, "fa": fa, "fk": np.full(len(V), kind), "flen": np.full(len(V), L),
                                         "fside": np.r_[np.ones(nu * nv), np.zeros(nu * nv)]})

    def talons(self, m, sgn):
        sd = SD[sgn]
        foot = np.array([sgn * 0.46, 0.2, 0.55])
        for k, a in enumerate((-32, 0, 32, 180)):
            ang = math.radians(a + sgn * 6)
            dirv = np.array([math.sin(ang), 0.0, math.cos(ang)])
            back = a == 180
            toe_len = 0.45 if back else 0.62
            pts = [foot + dirv * toe_len * t + np.array([0, 0.06 * math.sin(math.pi * t) - 0.1 * t, 0]) for t in np.linspace(0, 1, 5)]
            end = pts[-1]
            for t in np.linspace(0.2, 1, 5):
                pts.append(end + dirv * 0.3 * math.sin(t * 1.4) + np.array([0, -0.2 * t * t + 0.06 * t, 0]))
            pts = np.array(pts)
            pts[:, 1] = np.maximum(pts[:, 1], 0.03)
            rad = np.r_[np.linspace(0.11, 0.075, 5), np.linspace(0.07, 0.008, 5)]
            V, F, t_attr, a_attr = ck.tube(pts, rad, 7, tip=True)
            ring = np.r_[np.repeat(np.linspace(0, 1, 10), 7), [0.0, 1.0]]
            m.add(V, F, f"foot_{sd}", "talon", {"fs": ring})

    # ----------------------------------------------------------------- posing

    def fk_folded(self, wrap=1.95, tilt=0.42, el=2.62, wr=2.45, lift=0.0):
        local = {}
        for sgn in (1, -1):
            sd = SD[sgn]
            local[f"sh_{sd}"] = rz(sgn * tilt) @ ry(-sgn * wrap) @ rx(-lift)
            local[f"el_{sd}"] = rz(-sgn * el)
            local[f"wr_{sd}"] = rz(sgn * wr)
            for f in self.feathers:
                if f["sgn"] != sgn:
                    continue
                if f["kind"] == "sec":
                    local[f["name"]] = rz(sgn * (el - 0.05 * f["k"]))
                elif f["kind"] == "pri":
                    a_k = math.radians(14 + 58 * (f["k"] / 7) ** 1.1)
                    local[f["name"]] = rz(sgn * (el - wr) - sgn * a_k * 0.85)
                elif f["kind"] == "cov" and f["k"] >= 4:
                    local[f["name"]] = rz(sgn * el * 0.98)
        return local

    def drape(self, local, extra=0.0):
        """World frames of the wing bones for a folded pose: forward kinematics, then every feather laid on its layer."""
        _, M = self.skel.solve(local)
        sk = self.skel
        world = {}
        for sgn in (1, -1):
            sd = SD[sgn]
            for b in ("sh", "el", "wr"):
                i = sk[f"{b}_{sd}"]
                world[f"{b}_{sd}"] = M4(M[i][:3, :3], self.push(M[i][:3, 3], 0.3 + extra, hug=True))
        for f in self.feathers:
            i = sk[f["name"]]
            R = M[i][:3, :3]
            r1 = M[i][:3, 3]
            d1 = R @ f["d"]
            off = LAYER[f["kind"]] + extra
            r2 = self.push(r1, off, hug=True)
            tip = self.push(r2 + d1 * f["L"], off, hug=True)
            mid = (r2 + tip) * 0.5
            dm = float(self.sdf(mid)[0])
            if dm < off:
                shift = self.grad(mid) * (off - dm)
                r2, tip = r2 + shift, tip + shift
            dn = unit(tip - r2)
            nn = self.grad(mid)
            world[f["name"]] = M4(ck.frame_to(f["d"], f["n"], dn, nn), r2)
        return world

    def wings_spread(self, flap, flex, spread, twist=0.0):
        local = {}
        for sgn in (1, -1):
            sd = SD[sgn]
            local[f"sh_{sd}"] = ry(sgn * flap) @ rx(twist)
            local[f"el_{sd}"] = rz(-sgn * flex * 0.55)
            local[f"wr_{sd}"] = rz(sgn * flex * 0.75)
            for f in self.feathers:
                if f["sgn"] != sgn:
                    continue
                if f["kind"] == "pri":
                    local[f["name"]] = rz(sgn * (flex * 0.2 + spread * (f["k"] - 3.5) * 0.04))
                elif f["kind"] == "sec":
                    local[f["name"]] = rz(sgn * flex * 0.5 * 0.55)
        return local

    def solve(self, body_local, wing_world=None, wing_local=None):
        """Skin matrices for a pose: body_local (FK rotations of the body, head, legs, tail) and either folded wing
        frames (wing_world, in the body's rest space) or spread wing rotations (wing_local)."""
        local = dict(body_local)
        if wing_local:
            local.update(wing_local)
        S, M = self.skel.solve(local)
        if wing_world is None:
            return S
        Sb = S[self.skel["body"]]
        world = {k: Sb @ v for k, v in wing_world.items()}
        S, _ = self.skel.solve(local, world)
        return S


def blend_world(a, b, t):
    out = {}
    for k in a:
        A, B = a[k], b[k]
        out[k] = M4(ck.slerp_mat(A[:3, :3], B[:3, :3], t), A[:3, 3] * (1 - t) + B[:3, 3] * t)
    return out


# ===================================================================== animation

def body_pose(breath=0.0, head=(0, 0, 0), beak=0.0, lean=0.0, pitch=0.0, lift=0.0, legs=0.0, tail_fan=0.0, tail_pitch=0.0):
    hy, hp, hr = head
    pose = {"body": M4(rx(pitch + lean) @ np.diag([1 + breath, 1 + breath * 0.3, 1 + breath]), np.array([0.0, lift, 0.0])),
            "head": ry(hy) @ rx(hp) @ rz(hr), "beak_lo": rx(-beak), "tail": rx(tail_pitch)}
    for k in range(7):
        pose[f"t{k}"] = ry((k - 3) * tail_fan)
    for sgn in (1, -1):
        pose[f"leg_{SD[sgn]}"] = rx(-legs)
        pose[f"foot_{SD[sgn]}"] = rx(-legs * 0.8)
    return pose


def ruffle(owl, world, f, amp):
    out = {}
    for k, v in world.items():
        ph = hash(k) % 97 / 97 * 6.283
        a = amp * math.sin(2 * math.pi * f / 16 + ph)
        out[k] = v
        if k.startswith(("sec", "pri", "ter", "cov")):
            R = v[:3, :3] @ rx(a)
            out[k] = M4(R, v[:3, 3])
    return out


def build_anims(owl):
    folded = owl.drape(owl.fk_folded())
    lifted = owl.drape(owl.fk_folded(wrap=1.7, tilt=0.6, el=2.4, wr=2.2, lift=0.2), extra=0.45)
    anims = {}
    frames = []
    for f in range(16):
        w = 2 * math.pi * f / 16
        bp = body_pose(breath=0.016 * math.sin(w), head=(0.14 * math.sin(w), 0.04 * math.sin(2 * w + 0.5), 0.09 * math.sin(w + 1.1)),
                       lift=0.03 * math.sin(w))
        frames.append(owl.solve(bp, ruffle(owl, folded, f, 0.012)))
    anims["idle"] = frames
    frames = []
    yaw = [0, -0.18, -0.34, -0.3, -0.08, 0.04, 0.02, 0.0, 0.0, 0.0, 0.0, 0.0]
    roll = [0, 0, 0.02, 0.1, 0.24, 0.3, 0.3, 0.27, 0.22, 0.14, 0.05, 0]
    beak = [0, 0, 0, 0, 0.22, 0.12, 0.0, 0.2, 0.08, 0, 0, 0]
    wing = [0, 0, 0.05, 0.15, 0.28, 0.34, 0.34, 0.3, 0.22, 0.12, 0.04, 0]
    lean = [0, 0, 0, 0.02, 0.05, 0.06, 0.06, 0.05, 0.04, 0.02, 0.01, 0]
    for f in range(12):
        bp = body_pose(head=(yaw[f], 0.06 * ss(2, 5, f) * (1 - ss(8, 11, f)), roll[f]), beak=beak[f], lean=lean[f])
        frames.append(owl.solve(bp, blend_world(folded, lifted, wing[f])))
    anims["talk"] = frames
    frames = []
    for f in range(12):
        t = f / 12
        if t < 0.42:
            u = ease(t / 0.42)
            flap = 0.95 - 1.75 * u
            flex = 0.15 * (1 - u)
            spread = 1.0
            lift = 0.18 * math.sin(math.pi * t / 0.42)
        else:
            u = ease((t - 0.42) / 0.58)
            flap = -0.8 + 1.75 * u
            flex = 0.75 * math.sin(math.pi * u)
            spread = 1.0 - 0.8 * math.sin(math.pi * u)
            lift = -0.1 * math.sin(math.pi * u)
        bp = body_pose(pitch=1.32, head=(0.0, -1.2 + 0.04 * math.sin(2 * math.pi * t), 0.0), lift=lift - 0.6, legs=-1.0,
                       tail_fan=0.13, tail_pitch=-0.3 + 0.08 * math.sin(2 * math.pi * t + 1))
        frames.append(owl.solve(bp, wing_local=owl.wings_spread(flap, flex, spread, twist=0.12 * math.sin(2 * math.pi * t))))
    anims["fly"] = frames
    return anims


ANIMS = {"idle": (True, 3.0, {}, "Breathing, the head turning and tilting, the folded wings stirring."),
         "talk": (False, 1.5, {"facing": 5}, "Turns its head away, then round to the listener and tilts it (facing on "
                  "frame 5), the beak moves on frames 4 and 7, the wings lift a little; starts and ends at rest, so it "
                  "can be repeated while it speaks."),
         "fly": (True, 1.0, {"downstroke": 0}, "Wing beat with the body pitched forward; the down-stroke is frames 0-4. "
                 "The body hangs 0.6 blocks lower than at rest (its middle at about 1.3 blocks), wings about 13 blocks across.")}


# ===================================================================== painting

INK, INK2, INK3 = hexc("#0f0f13"), hexc("#1a1a21"), hexc("#2b2b35")
SHEEN = hexc("#3a4a66")
WHITE, WHITE2, GREY = hexc("#efece6"), hexc("#d9d5cd"), hexc("#a19b92")
RIM = hexc("#4a4038")
BEAK_COL, BEAK_TIP = hexc("#d6cfbf"), hexc("#7a705f")
TALON = hexc("#100e0d")


def scallops(P, N, size, seed):
    """Rows of rounded feather tips over a surface (overlapping downwards): 1 on a tip's edge, and the place within it."""
    ang = np.arctan2(P[:, 0], P[:, 2] + 0.2)
    rad = np.hypot(P[:, 0], P[:, 2] + 0.2)
    x = ang * np.maximum(rad, 0.6) / size
    y = P[:, 1] / (size * 0.8)
    row = np.floor(y)
    x = x + 0.5 * (row % 2) + 0.3 * ck.value_noise(P, 0.9, seed)
    u = x - np.floor(x) - 0.5
    v = y - row
    d = np.hypot(u * 1.1, v * 1.25) - 0.55
    return ss(0.08, 0.0, np.abs(d)) * (v < 0.6), v


def paint(P, N, tag, A):
    n = len(P)
    col = np.zeros((n, 3))
    up = N[:, 1]
    g = ck.fbm(P, 0.4, 7, 3)
    light = unit(np.array([0.3, 0.8, 0.6]))
    spec = ss(0.55, 0.95, N @ unit(light + np.array([0, 0, 1.0]))) ** 2
    for t_name in ("feather", "head"):
        sel = tag == t_name
        if not sel.any():
            continue
        size = 0.3 if t_name == "feather" else 0.17
        edge, v = scallops(P[sel], N[sel], size, 3)
        c = mix(INK, INK2, 0.4 + 0.4 * g[sel])
        c = mix(c, INK3, 0.55 * edge)
        c = c * (0.9 + 0.12 * v[:, None])
        barbs = 0.5 + 0.5 * np.sin((P[sel, 0] * 3 + P[sel, 1] * 40) + g[sel] * 6)
        c = c * (0.94 + 0.06 * barbs[:, None])
        c = c + SHEEN * (0.25 * spec[sel] + 0.04 * ss(0.3, 0.9, up[sel]))[:, None]
        col[sel] = c
    # the face disc: white inside the heart, fine lines radiating from the eyes, a soft grey towards its rim; the rim,
    # the eyes and the beak are found by distance (not by the mesh's tags), so their edges are smooth
    sel = np.isin(tag, ["face", "head", "rim", "feather", "eye", "beak"]) & (N[:, 2] > -0.3) & (P[:, 1] > 2.85) & (P[:, 2] > 0.1)
    if sel.any():
        Ps = P[sel]
        u, v = Ps[:, 0], Ps[:, 1] - FACE_C[1]
        h = in_heart(u, v)
        inside = ss(0.025, -0.025, h)
        ex = np.abs(u) - 0.31
        ey = v - 0.1
        rays = 0.5 + 0.5 * np.sin(np.arctan2(ey, ex) * 26 + g[sel] * 3)
        face = mix(WHITE, WHITE2, 0.3 * rays + 0.3 * ss(-0.2, 0.0, h))
        face = mix(face, GREY, 0.5 * ss(-0.1, 0.0, h))
        face = mix(face, GREY, 0.3 * np.exp(-((np.abs(u) - 0.31) ** 2 + (v - 0.1) ** 2) / 0.04))
        face = mix(face, hexc("#9a9389"), 0.5 * np.exp(-(u ** 2) / 0.003) * (v < 0.3) * (v > -0.55))
        c = mix(col[sel], face, inside)
        c = mix(c, mix(RIM, hexc("#2a231e"), 0.5 + 0.3 * g[sel]), ss(0.06, 0.025, np.abs(h)))
        de = np.min(np.stack([np.linalg.norm((Ps - e) / np.array([0.15, 0.15, 0.12]), axis=1) for e in EYES]), axis=0)
        eye_on = ss(1.08, 0.98, de)
        ec = np.array([e[0] for e in EYES])
        eu = u - np.where(u > 0, ec[0], ec[1])
        r = np.hypot(eu, v - 0.1)
        eyec = mix(hexc("#060608"), hexc("#1d1b25"), ss(0.07, 0.13, r))
        glint = ss(0.03, 0.012, np.hypot(eu - 0.045, v - 0.1 - 0.05))
        eyec = eyec + hexc("#d8deec") * (0.9 * glint)[:, None]
        c = mix(c, eyec, eye_on)
        c = mix(c, hexc("#08080a"), 0.6 * ss(1.25, 1.02, de) * (1 - eye_on))
        db = np.full(len(Ps), 9.0)
        for (a, b), (ra, rb) in zip(zip(BEAK, BEAK[1:]), ((0.12, 0.085), (0.085, 0.05), (0.05, 0.016))):
            ab = b - a
            t = np.clip(((Ps - a) @ ab) / (ab @ ab), 0, 1)
            db = np.minimum(db, np.linalg.norm(Ps - (a + t[:, None] * ab), axis=1) - (ra + (rb - ra) * t))
        beak_on = ss(0.03, 0.005, db)
        bc = mix(mix(BEAK_COL, hexc("#efe9dc"), 0.3 + 0.3 * g[sel]), BEAK_TIP, ss(3.86, 3.68, Ps[:, 1]))
        c = mix(c, bc, beak_on)
        col[sel] = c
    sel = tag == "talon"
    if sel.any():
        fs = A["fs"][sel]
        c = mix(hexc("#2a2622"), hexc("#3a342e"), 0.5 + 0.5 * np.sin(fs * 60))
        c = mix(c, TALON, ss(0.42, 0.55, fs)) + hexc("#8a8a96") * (0.35 * spec[sel] * ss(0.5, 0.6, fs))[:, None]
        col[sel] = c
    sel = tag == "arm"
    if sel.any():
        edge, v = scallops(P[sel], N[sel], 0.2, 5)
        col[sel] = mix(mix(INK, INK2, 0.5 + 0.4 * g[sel]), INK3, 0.5 * edge)
    sel = tag == "plume"
    if sel.any():
        fs, fa, fk, fl, side = A["fs"][sel], A["fa"][sel], A["fk"][sel], A["flen"][sel], A["fside"][sel]
        c = mix(INK, INK2, 0.35 + 0.35 * g[sel])
        shaft = ss(0.12, 0.0, np.abs(fa)) * (1 - 0.5 * fs)
        c = mix(c, hexc("#4a4a54"), 0.55 * shaft)
        barbs = 0.5 + 0.5 * np.sin(fs * fl * 34 - np.abs(fa) * 9 + g[sel] * 2)
        c = c * (0.88 + 0.12 * barbs[:, None])
        bars = 0.5 + 0.5 * np.cos(fs * fl * 4.2 * math.pi)
        c = mix(c, INK3, 0.22 * ss(0.6, 1.0, bars) * (fk > 0.3))
        c = mix(c, INK3 * 1.2, 0.5 * ss(0.75, 1.0, np.abs(fa)))
        c = mix(c, INK * 0.6, 0.35 * ss(0.8, 1.0, fs))
        c = np.where(side[:, None] > 0.5, c + SHEEN * (0.2 * spec[sel])[:, None], c * 0.8)
        col[sel] = c
    return np.clip(col, 0, 1), None, None


# ===================================================================== build

def build() -> None:
    print("Wan Shi Tong: rig and shape")
    owl = Owl()
    model = owl.build()
    atlas = ck.Atlas(model, SIZE)
    print("Wan Shi Tong: animation")
    anims = build_anims(owl)
    folded_V = ck.skin(model.V, model.BI, model.W, anims["idle"][0])
    print("Wan Shi Tong: occlusion and paint")
    ao = ck.bake_ao(folded_V[atlas.vmap], atlas, distance=0.8, samples=48, ground=0.0)
    rgb, _, _, covered = ck.paint_atlas(model, atlas, paint, ao=ao, ao_strength=0.75)
    tex = TEX_DIR / "wan_shi_tong.png"
    ck.save_texture(tex, rgb, covered=covered)
    ex = ck.Export(model, atlas, SCALE, "avatarbending:textures/entity/wan_shi_tong/wan_shi_tong.png")
    frames_of = {}
    for name, (loop, ticks, events, notes) in ANIMS.items():
        frames = [ck.skin(model.V, model.BI, model.W, S) for S in anims[name]]
        ex.write(f"wan_shi_tong_{name}", frames, loop, ticks, notes, events)
        frames_of[name] = frames
    ck.record(ex.entries, "wan_shi_tong", {"scale": SCALE, "height_blocks": 5.0, "meshes": list(f"wan_shi_tong_{k}" for k in ANIMS),
                                           "texture": "avatarbending:textures/entity/wan_shi_tong/wan_shi_tong.png"})
    previews(model, atlas, frames_of, tex)


def previews(model, atlas, frames_of, tex):
    scene, cam = ck.stage("wan_shi_tong", ground_color=(0.1, 0.11, 0.1), sky_top=(0.12, 0.16, 0.14), sky_bottom=(0.55, 0.55, 0.45))
    mat = ck.preview_material("owl", tex, roughness=0.6, specular=0.3)
    pv = ck.Preview("owl", model, atlas, mat)

    def one(anim, f, at, target, lens=40):
        return lambda: (pv.set(frames_of[anim][f]), ck.shoot(scene, cam, at, target, lens))

    shots = [
        ("idle 0", one("idle", 0, (6.5, 4.0, 10.0), (0, 2.6, 0))),
        ("idle 8, the other side", one("idle", 8, (-8.0, 3.5, 8.5), (0, 2.6, 0))),
        ("the face", one("idle", 0, (1.0, 4.2, 5.2), (0, 3.95, 0.6), 50)),
        ("from behind", one("idle", 4, (-5.0, 4.5, -10.0), (0, 2.4, 0))),
        ("talk 3", one("talk", 3, (5.0, 4.2, 9.0), (0, 3.0, 0))),
        ("talk 5 (facing)", one("talk", 5, (2.0, 4.0, 9.5), (0, 3.2, 0))),
        ("talk 8", one("talk", 8, (5.0, 4.2, 9.0), (0, 3.0, 0))),
        ("talk 10", one("talk", 10, (5.0, 4.2, 9.0), (0, 3.0, 0))),
        ("fly 0 (wings up)", one("fly", 0, (9.0, 7.0, 12.0), (0, 2.2, 0.5), 32)),
        ("fly 3 (down-stroke)", one("fly", 3, (9.0, 7.0, 12.0), (0, 2.0, 0.5), 32)),
        ("fly 6", one("fly", 6, (9.0, 7.0, 12.0), (0, 2.0, 0.5), 32)),
        ("fly 9, from below", one("fly", 9, (6.0, 0.4, 13.0), (0, 2.6, 0.5), 32)),
    ]
    ck.sheet("wan_shi_tong", shots, lambda p: abx.render(scene, p, cam), cols=4)
    pv.set(frames_of["idle"][0])
    abx.save_blend("wan_shi_tong")


if __name__ == "__main__":
    build()
