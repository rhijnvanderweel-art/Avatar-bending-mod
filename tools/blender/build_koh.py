"""Koh the Face Stealer, the Spirit World's boss (decision 128), modelled, rigged, painted and animated in Python.

An original design after the owner's pictures (visual reference only): a giant centipede-like spirit about 14 blocks
long. Thirteen body segments, each under its own armour plate (dark purple-brown, glossy, with pale edges and side
flanges whose rear corners point back), the plates overlapping like shingles so they slide over one another when the
body bends; under them a soft dark body with a paler belly of plates. From every segment a pair of long thin legs
arches up past the plates and comes down to a pale hooked claw. The front of the body rises into the head: a great
shell-like hood with a ridge down its crown and an almond-shaped opening, thick lips round it, a dark cavity inside
where the face sits (a separate mesh, so the face can be swapped); two raptorial forelegs rise above the hood with
scythe claws, two curved fangs under the lower lip, and two long tail feelers trail behind.

Animations (all with the same vertices; frame 0 of strike and lunge is the rest pose):
- crawl, 16 frames, looping: waves of steps run forward along each side (the sides half a cycle apart), every foot
  planted while it is down and lifted in an arc while it swings, the body undulating in a slow wave that runs back to
  the tail, the head held steady, the tail feelers following.
- idle, 16 frames, looping: the plates lift and settle in a wave from the head back (breathing), the body swells a
  little, four legs in turn lift and replant, the head sways and tilts, the forelegs flex, the fangs work.
- strike, 12 frames: rears the front of the body up to vertical (frames 1-5, the forelegs spread, the fangs open),
  then snaps the head forward and down (frame 7: the blow), recoils and settles (8-11).
- lunge, 8 frames: coils the front into an S and gathers (1-3), shoots forward straight (frame 5: the blow), settles.

The face plate (koh_face.abm, one frame) is modelled in its own space (origin at the face's centre, +z out of the face,
+y up); models/mesh/koh_head_track.json gives, for every frame of every animation, where that origin is and how it is
turned in the body's model space, so the game draws the face on the moving head. Four face textures share its UVs:
Koh's own (a white mask), an ape-like spirit's, a fanged monster's and a calm bender's with glowing markings.

Writes models/mesh/koh_{crawl,idle,strike,lunge,face}.abm, models/mesh/koh_head_track.json, the koh entries of
models/mesh/creatures.json, textures/entity/koh/koh.png and koh_face_{own,monkey,monster,bender}.png (and
koh_face_bender_glow.png), tools/blender/blend/koh.blend and tools/blender/previews/koh*.jpg.
"""
from __future__ import annotations

import json
import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
import creature_kit as ck  # noqa: E402
from creature_kit import ease, hexc, mix, rot, rx, ry, rz, ss, unit, M4  # noqa: E402
from koizilla_shape import Prim, cone, ell, sd_ellipsoid  # noqa: E402

import bpy  # noqa: E402
from PIL import Image  # noqa: E402

SCALE = 3.0          # blocks per model unit
TEX_DIR = ck.TEXTURES / "koh"
SIZE = 1024
NSEG = 11
SEG_LEN = [1.16 - 0.032 * i for i in range(NSEG)]
TAIL_LEN = 0.95
S_BOUND = np.r_[0.0, np.cumsum(SEG_LEN)]
L = float(S_BOUND[-1] + TAIL_LEN)
S_MID = (S_BOUND[:-1] + S_BOUND[1:]) / 2
NSAMP = 420
SS = np.linspace(0.0, L, NSAMP)
NSPINE = 30
SPINE_S = np.linspace(0.0, L, NSPINE)
ANCHOR_S = 6.2
LEG_K = [1.0 if i < 6 else 1.0 - 0.3 * (i - 5) / (NSEG - 6) for i in range(NSEG)]
SIDES = (1, -1)
SD = {1: "l", -1: "r"}
FACE_AT = np.array([0.0, 0.40, 1.02])   # the face's centre from the head joint (rest)
FACE_TILT = 0.08                        # radians, the face looks a little down
FACE_W, FACE_H = 0.66, 0.84             # half width and half height of the face plate (blocks)


# ===================================================================== body proportions

def half_width(s):
    s = np.asarray(s, float)
    a = 0.86 + 0.2 * ss(0.0, 2.2, s)
    a = a - 0.28 * ss(7.0, 11.0, s) - 0.42 * ss(10.6, L, s)
    return a


def half_height(s):
    s = np.asarray(s, float)
    b = 0.66 + 0.08 * ss(0.0, 2.0, s)
    return b - 0.2 * ss(7.0, 11.0, s) - 0.3 * ss(10.6, L, s)


def constrict(s):
    s = np.asarray(s, float)
    d = np.min(np.abs(s[..., None] - S_BOUND[1:-1]), axis=-1)
    return 1.0 - 0.07 * np.exp(-(d / 0.13) ** 2)


# ===================================================================== the spine

def rest_pitch(s):
    s = np.asarray(s, float)
    return 0.95 * (1 - ss(0.0, 3.5, s)) - 0.22 * ss(L - 2.4, L, s)


def neutral():
    """The rest pose's parameters (every animation blends between poses like this one)."""
    return {
        "pitch": rest_pitch(SS), "yaw": np.zeros(NSAMP), "roll": np.zeros(NSAMP), "breath": np.zeros(NSAMP),
        "anchor": np.array([0.0, 1.32, 0.0]), "anchor_s": np.array(ANCHOR_S),
        "plate_lift": np.zeros(NSEG),
        "foot": REST_FEET.copy() if "REST_FEET" in globals() else np.zeros((NSEG, 2, 3)),
        "dangle": np.zeros((NSEG, 2)),
        "head": np.zeros(3),           # yaw, pitch (+ looks down), roll
        "fore": np.zeros((2, 4)),      # per side: raise, spread, fold, snap
        "fang": np.array(0.08),
        "cerci": np.zeros((2, 2)),     # per side: yaw, pitch
    }


def blend(a, b, t):
    return {k: a[k] * (1 - t) + b[k] * t for k in a}


def spine(p):
    """Positions and frames along the spine for pose p: the forward direction (towards the head) is
    Ry(yaw) Rx(-pitch) Rz(roll) applied to +z; positions are integrated from the anchor."""
    R = np.stack([ry(y) @ rx(-ph) @ rz(r) for y, ph, r in zip(p["yaw"], p["pitch"], p["roll"])])
    fwd = R[:, :, 2]
    ds = SS[1] - SS[0]
    steps = -fwd * ds        # from sample k to k+1 (towards the tail)
    pos = np.zeros((NSAMP, 3))
    pos[1:] = np.cumsum((steps[:-1] + steps[1:]) * 0.5, axis=0)
    k = float(p["anchor_s"]) / ds
    k0 = int(min(NSAMP - 2, max(0, math.floor(k))))
    at = pos[k0] + (pos[k0 + 1] - pos[k0]) * (k - k0)
    pos = pos - at + p["anchor"]
    return pos, R


def sample(arr, s):
    """arr (NSAMP, ...) at arc length s (linear)."""
    k = min(NSAMP - 1.0001, max(0.0, s / (SS[1] - SS[0])))
    k0 = int(k)
    t = k - k0
    return arr[k0] * (1 - t) + arr[k0 + 1] * t


def frame_at(pos, R, s):
    Rm = sample(R, s)
    u, _, vt = np.linalg.svd(Rm)
    return sample(pos, s), u @ vt


# ===================================================================== skeleton and model

def plate_pivot_local(i):
    s0 = S_BOUND[i] - 0.2
    return np.array([0.0, float(half_height(s0)) * float(constrict(s0)) + 0.07, S_MID[i] - s0])


def leg_dims(i):
    k = LEG_K[i]
    return {"k": k, "coxa": 0.42 * k, "femur": 2.3 * k, "tibia": 2.65 * k, "tarsus": 0.5 * k, "claw": 0.62 * k}


def hip_local(i, sgn):
    a = float(half_width(S_MID[i]))
    return np.array([sgn * a * 0.9, -0.22, 0.0])


def coxa_local(i, sgn):
    d = leg_dims(i)
    fan = 0.35 * (1 - i / 5.5) if i < 6 else -0.3 * (i - 5) / (NSEG - 6)
    return hip_local(i, sgn) + d["coxa"] * unit(np.array([sgn * 1.0, 0.35, fan * 0.6]))


def rest_feet(pos, R):
    feet = np.zeros((NSEG, 2, 3))
    for i in range(NSEG):
        p, Rm = frame_at(pos, R, S_MID[i])
        for j, sgn in enumerate(SIDES):
            d = leg_dims(i)
            hip = p + Rm @ hip_local(i, sgn)
            fan = 1.5 * (1 - i / 5.0) if i < 5 else -1.4 * (i - 4) / (NSEG - 5)
            feet[i, j] = np.array([hip[0] + sgn * (3.05 * d["k"] + 0.2), 0.0, hip[2] + fan])
    return feet


def leg_joints(p, Rm, i, sgn, foot, dangle):
    """Hip, coxa end, knee, ankle, claw base and claw tip of a leg, for a segment at p turned by Rm."""
    d = leg_dims(i)
    k = d["k"]
    hip = p + Rm @ hip_local(i, sgn)
    cox = p + Rm @ coxa_local(i, sgn)
    up_w = np.array([0.0, 1.0, 0.0])
    # a dangling leg hangs from its segment, curled in under the body
    hang = p + Rm @ (hip_local(i, sgn) + np.array([sgn * 2.1 * k, -1.7 * k, 0.5 * k]))
    tip = foot * (1 - dangle) + hang * dangle
    up = unit(up_w * (1 - dangle) + (Rm @ np.array([0.0, 1.0, 0.0])) * dangle)
    out = tip - cox
    out = unit(out - up * np.dot(out, up))
    base = tip + up * (0.42 * k) + out * (0.22 * k)
    ankle = base + up * (d["tarsus"]) + out * (0.12 * k)
    pole = up * 1.0 + out * (0.15 + 0.03 * i)
    knee, ankle2 = ik2(cox, ankle, d["femur"], d["tibia"], pole)
    return hip, cox, knee, ankle2, base + (ankle2 - ankle), tip + (ankle2 - ankle)


def ik2(*a):
    return ck.ik2(*a)


class Koh:
    """The skeleton, the rest geometry and the pose solver."""

    def __init__(self):
        global REST_FEET
        pos, R = spine(neutral())
        REST_FEET = rest_feet(pos, R)
        self.rest = neutral()
        self.pos0, self.R0 = spine(self.rest)
        # centre the body along z (the head's front to the tail feelers' tips)
        shift = -0.5 * (self.pos0[0, 2] + 2.4 + self.pos0[-1, 2] - 2.4)
        self.rest["anchor"] = self.rest["anchor"] + np.array([0.0, 0.0, shift])
        REST_FEET[:, :, 2] += shift
        self.rest["foot"] = REST_FEET.copy()
        self.pos0, self.R0 = spine(self.rest)
        sk = self.skel = ck.Skeleton()
        sk.add("root", None, (0, 0, 0))
        for k, s in enumerate(SPINE_S):
            sk.add(f"spine{k}", "root", sample(self.pos0, s))
        for i in range(NSEG):
            p, Rm = frame_at(self.pos0, self.R0, S_MID[i])
            sk.add(f"plate{i}", "root", p + Rm @ plate_pivot_local(i))
            for sgn in SIDES:
                for b in ("coxa", "femur", "tibia", "tarsus", "claw"):
                    sk.add(f"leg{i}{SD[sgn]}_{b}", "root", (0, 0, 0))
        self.J = self.pos0[0].copy()
        sk.add("head", "root", self.J)
        for sgn in SIDES:
            base = self.J + np.array([sgn * 1.25, -0.05, 0.45])
            elbow = self.J + np.array([sgn * 2.75, 2.65, -0.1])
            wrist = self.J + np.array([sgn * 2.55, 2.0, 1.55])
            sk.add(f"fore{SD[sgn]}_femur", "head", base)
            sk.add(f"fore{SD[sgn]}_tibia", f"fore{SD[sgn]}_femur", elbow)
            sk.add(f"fore{SD[sgn]}_claw", f"fore{SD[sgn]}_tibia", wrist)
            sk.add(f"fang{SD[sgn]}", "head", self.J + np.array([sgn * 0.45, -0.75, 1.3]))
        self.tail_p = sample(self.pos0, L - 0.25)
        sk.add("tail", "root", self.tail_p)
        for sgn in SIDES:
            sk.add(f"cerc{SD[sgn]}", "tail", self.tail_p + np.array([sgn * 0.12, 0.02, -0.05]))
            sk.add(f"cerc{SD[sgn]}2", f"cerc{SD[sgn]}", self.tail_p + np.array([sgn * 0.75, 0.32, -1.35]))
        # rest joints of every leg
        self.legs0 = {}
        for i in range(NSEG):
            p, Rm = frame_at(self.pos0, self.R0, S_MID[i])
            for j, sgn in enumerate(SIDES):
                js = leg_joints(p, Rm, i, sgn, REST_FEET[i, j], 0.0)
                self.legs0[(i, sgn)] = js
                for b, h in zip(("coxa", "femur", "tibia", "tarsus", "claw"), js[:5]):
                    sk.head[sk[f"leg{i}{SD[sgn]}_{b}"]] = np.asarray(h, float)

    # ----------------------------------------------------------------- posing

    def solve(self, p):
        sk = self.skel
        pos, R = spine(p)
        world = {}
        for k, s in enumerate(SPINE_S):
            q, Rm = frame_at(pos, R, s)
            q0, R0 = frame_at(self.pos0, self.R0, s)
            b = 1.0 + float(sample(p["breath"], s))
            world[f"spine{k}"] = M4(Rm @ np.diag([b, b, 1.0]) @ R0.T, q)
        for i in range(NSEG):
            q, Rm = frame_at(pos, R, S_MID[i])
            q0, R0 = frame_at(self.pos0, self.R0, S_MID[i])
            piv = plate_pivot_local(i)
            b = 1.0 + float(sample(p["breath"], S_MID[i]))
            lift = rx(float(p["plate_lift"][i]))
            world[f"plate{i}"] = M4(Rm @ lift @ np.diag([b, b, 1.0]) @ R0.T, q + Rm @ (piv * np.array([b, b, 1.0])))
            for j, sgn in enumerate(SIDES):
                js = leg_joints(q, Rm, i, sgn, p["foot"][i, j], float(p["dangle"][i, j]))
                js0 = self.legs0[(i, sgn)]
                n0 = unit(np.cross(js0[2] - js0[1], js0[3] - js0[2]))
                n1 = unit(np.cross(js[2] - js[1], js[3] - js[2]))
                world[f"leg{i}{SD[sgn]}_coxa"] = M4(Rm @ R0.T, js[0])
                for b_name, a_, b_ in (("femur", 1, 2), ("tibia", 2, 3), ("tarsus", 3, 4), ("claw", 4, 5)):
                    Rb = ck.frame_to(js0[b_] - js0[a_], n0, js[b_] - js[a_], n1)
                    world[f"leg{i}{SD[sgn]}_{b_name}"] = M4(Rb, js[a_])
        q, Rm = frame_at(pos, R, 0.0)
        hy, hp, hr = p["head"]
        world["head"] = M4(Rm @ self.R0[0].T @ ry(hy) @ rx(hp) @ rz(hr), q)
        q, Rm = frame_at(pos, R, L - 0.25)
        _, R0 = frame_at(self.pos0, self.R0, L - 0.25)
        world["tail"] = M4(Rm @ R0.T, q)
        local = {}
        for j, sgn in enumerate(SIDES):
            rai, spr, fold, snap = p["fore"][j]
            local[f"fore{SD[sgn]}_femur"] = rz(-sgn * spr) @ rx(-rai)
            local[f"fore{SD[sgn]}_tibia"] = rx(fold)
            local[f"fore{SD[sgn]}_claw"] = rx(snap)
            local[f"fang{SD[sgn]}"] = ry(sgn * float(p["fang"]))
            cy, cp = p["cerci"][j]
            local[f"cerc{SD[sgn]}"] = ry(cy) @ rx(cp)
            local[f"cerc{SD[sgn]}2"] = ry(cy * 0.8) @ rx(cp * 0.6)
        S, M = sk.solve(local, world)
        return S, M

    # ----------------------------------------------------------------- geometry

    def build(self) -> ck.Model:
        sk = self.skel
        m = ck.Model(sk)
        self.core(m)
        for i in range(NSEG):
            self.plate(m, i)
        for i in range(NSEG):
            for sgn in SIDES:
                self.leg(m, i, sgn)
        self.head(m)
        for sgn in SIDES:
            self.foreleg(m, sgn)
            self.fang(m, sgn)
            self.cercus(m, sgn)
        return m.build()

    def core(self, m):
        """The soft body under the plates: rings along the spine, a flattened section, a waist at every joint."""
        n_r, sides = 62, 12
        s_r = np.linspace(0.05, L, n_r)
        pts = []
        sv, av = [], []
        for s in s_r:
            p, Rm = frame_at(self.pos0, self.R0, s)
            a = float(half_width(s)) * float(constrict(s)) * 0.97
            b = float(half_height(s)) * float(constrict(s)) * 0.97
            ring = []
            for j in range(sides):
                th = 2 * math.pi * j / sides
                x, y = math.cos(th), math.sin(th)
                # flatter belly, rounder back
                yy = y * (0.82 if y < 0 else 1.0) - 0.06
                ring.append(p + Rm @ np.array([x * a, yy * b, 0.0]))
                av.append(j / sides)
                sv.append(s)
            pts.append(ring)
        V = np.array(pts).reshape(-1, 3)
        F = ck.grid_faces(n_r, sides, wrap_v=True)
        p0, R0 = frame_at(self.pos0, self.R0, 0.0)
        c0 = len(V)
        V = np.vstack([V, p0 + R0 @ np.array([0.0, 0.0, 0.25]), sample(self.pos0, L) + np.array([0.0, 0.05, 0.0])])
        sv += [0.0, L]
        av += [0.0, 0.0]
        caps = [[c0, j, (j + 1) % sides] for j in range(sides)]
        base = (n_r - 1) * sides
        caps += [[c0 + 1, base + (j + 1) % sides, base + j] for j in range(sides)]
        F = ck.outward(V, np.vstack([F, caps]))
        sv = np.array(sv)
        names, w = self.spine_weights(sv)
        m.add_weighted(V, F, names, w, "core", {"s": sv / L, "around": np.array(av)})

    def spine_weights(self, s):
        k = np.clip(s / (SPINE_S[1] - SPINE_S[0]), 0, NSPINE - 1.0001)
        k0 = np.floor(k).astype(int)
        t = k - k0
        w = np.zeros((len(s), NSPINE))
        w[np.arange(len(s)), k0] = 1 - t
        w[np.arange(len(s)), k0 + 1] += t
        return [f"spine{k}" for k in range(NSPINE)], w

    def plate(self, m, i):
        """A shingle of armour: an arch over the back and down the sides, flanges at its edges whose rear corners
        point back, the rear edge raised to lie over the next plate, a low ridge down the middle."""
        nt, nw = 13, 5
        thm = 1.98
        s_a, s_p = S_BOUND[i] - 0.2, S_BOUND[i + 1] + 0.14
        th = np.linspace(-thm, thm, nt)
        ws = np.linspace(0.0, 1.0, nw)
        outer = np.zeros((nt, nw, 3))
        inner = np.zeros((nt, nw, 3))
        attrs = {"pt": [], "pw": []}
        for a_i, t in enumerate(th):
            at = abs(t) / thm
            for b_i, w in enumerate(ws):
                corner = 0.38 * ss(0.55, 1.0, at) ** 2 * (1.0 if i < NSEG - 1 else 0.6)
                s = s_a + (s_p - s_a) * w + corner * w
                p, Rm = frame_at(self.pos0, self.R0, min(s, L - 0.05))
                a = float(half_width(s)) * float(constrict(min(s, L)))
                b = float(half_height(s)) * float(constrict(min(s, L)))
                rise = 0.07 + 0.17 * w ** 1.6 + 0.05 * math.sin(math.pi * w)
                fl = ss(0.62, 1.0, at)
                for surf, off in ((outer, 0.0), (inner, -0.1 - 0.03 * w)):
                    r = rise + off
                    x = math.sin(t) * (a + r) * (1 + 0.12 * fl) + math.copysign(0.55, t) * fl ** 1.5
                    y = math.cos(t) * (b + r) - 0.16 * fl ** 2 + 0.07 * math.exp(-(t / 0.2) ** 2) * (1 if off == 0 else 0.6)
                    # the plate is laid along the spine's rest curve: its local z is 0 at its own place
                    surf[a_i, b_i] = p + Rm @ np.array([x, y, 0.0])
        V, F = ck.shell(outer, inner, nt, nw)
        pt = np.r_[np.repeat(th / thm, nw), np.repeat(th / thm, nw)]
        pw = np.r_[np.tile(ws, nt), np.tile(ws, nt)]
        side = np.r_[np.ones(nt * nw), np.zeros(nt * nw)]
        m.add(V, F, f"plate{i}", "plate", {"pt": pt, "pw": pw, "pside": side, "pi": np.full(len(V), i / (NSEG - 1))})

    def leg(self, m, i, sgn):
        js = self.legs0[(i, sgn)]
        hip, cox, knee, ankle, base, tip = js
        k = LEG_K[i]
        # the hooked claw: a curve from the claw base out and down, turning in at its tip
        out = unit(np.array([tip[0] - cox[0], 0.0, tip[2] - cox[2]]))
        claw = [base + (tip - base) * t + out * 0.3 * k * math.sin(math.pi * t ** 0.8) * (1 - 0.2 * t) for t in np.linspace(0, 1, 5)]
        knots = [hip, cox, knee, ankle, base]
        path, rad, bone, tt = [], [], [], []
        prof = [(0.2, 0.17), (0.17, 0.125), (0.13, 0.085), (0.085, 0.072)]
        nseg = [1, 4, 5, 2]
        for kk in range(4):
            a, b = knots[kk], knots[kk + 1]
            for q in range(nseg[kk]):
                t = q / nseg[kk]
                bow = out * 0.28 * k * math.sin(math.pi * t) if kk == 2 else (np.array([0.0, 0.12 * k * math.sin(math.pi * t), 0.0]) if kk == 1 else 0.0)
                path.append(a + (b - a) * t + bow)
                r0, r1 = prof[kk]
                bulge = 0.025 * math.exp(-(t / 0.12) ** 2) if kk in (2, 3) else 0.0
                rad.append((r0 + (r1 - r0) * t + bulge) * k)
                bone.append(kk + t)
                tt.append(kk + t)
        for q, c in enumerate(claw):
            t = q / (len(claw) - 1)
            path.append(c)
            rad.append(max(0.004, 0.08 * k * (1 - t) ** 0.85))
            bone.append(4 + t)
            tt.append(4 + t)
        path = np.array(path)
        V, F, t_attr, a_attr = ck.tube(path, np.array(rad), 6, up=(0, 1, 0), tip=True)
        # per ring: its place along the leg (0 hip .. 5 claw tip)
        ring_b = np.r_[np.repeat(np.array(bone), 6), [0.0, 5.0]]
        names = [f"leg{i}{SD[sgn]}_{b}" for b in ("coxa", "femur", "tibia", "tarsus", "claw")]
        w = ck.chain_weights(ring_b, [0, 1, 2, 3, 4], names, width=0.12)
        m.add_weighted(V, F, names, w, "leg", {"along": ring_b / 5.0, "around": a_attr})

    def head(self, m):
        J = self.J
        W, H = 1.32, 0.8  # the opening is an almond: two arcs meeting at its corners
        rr = (W * W + H * H) / (2 * H)
        yc = J[1] + 0.42

        def lens(P):
            d1 = np.linalg.norm((P[:, :2] - np.array([J[0], yc - (rr - H)])), axis=1) - rr
            d2 = np.linalg.norm((P[:, :2] - np.array([J[0], yc + (rr - H)])), axis=1) - rr
            depth = (J[2] + 0.86) - P[:, 2]
            return np.maximum(np.maximum(d1, d2), depth)

        prims = [
            ell(J + np.array([0.0, 0.95, -0.1]), (2.25, 1.45, 1.95), "head", k=0.0, blend=0.1, tag="hood"),
            ell(J + np.array([1.6, 0.22, 0.3]), (0.95, 0.72, 1.25), "head", k=0.32, blend=0.1, tag="cheek"),
            ell(J + np.array([-1.6, 0.22, 0.3]), (0.95, 0.72, 1.25), "head", k=0.32, blend=0.1, tag="cheek"),
            ell(J + np.array([0.0, -0.22, 0.72]), (1.45, 0.56, 1.12), "head", k=0.3, blend=0.1, tag="lip"),
            ell(J + np.array([0.0, -0.3, 1.33]), (1.18, 0.29, 0.52), "head", k=0.2, blend=0.1, tag="lip"),
            ell(J + np.array([0.0, 1.2, 1.22]), (1.8, 0.36, 0.66), "head", k=0.22, blend=0.1, tag="brow"),
            ell(J + np.array([0.0, 2.28, -0.25]), (0.17, 0.36, 1.65), "head", k=0.18, blend=0.1, tag="keel"),
            ell(J + np.array([0.95, 2.0, -0.35]), (0.12, 0.26, 1.35), "head", k=0.16, blend=0.1, tag="keel"),
            ell(J + np.array([-0.95, 2.0, -0.35]), (0.12, 0.26, 1.35), "head", k=0.16, blend=0.1, tag="keel"),
            cone(J + np.array([1.85, 0.5, -0.7]), J + np.array([2.7, -0.25, -1.75]), 0.4, 0.05, "head", k=0.25, blend=0.1, tag="cheek"),
            cone(J + np.array([-1.85, 0.5, -0.7]), J + np.array([-2.7, -0.25, -1.75]), 0.4, 0.05, "head", k=0.25, blend=0.1, tag="cheek"),
        ]
        cav = Prim(lens, J + np.array([-2.0, -1.0, 0.8]), J + np.array([2.0, 1.6, 3.2]), "head", k=0.12, tag="inner")
        V, F = ck.sdf_mesh(prims, [cav], J + np.array([-3.1, -1.4, -2.4]), J + np.array([3.1, 2.9, 2.5]), 0.03, 3000)
        self.head_prims = (prims, [cav])
        tags = np.array([prims[j].tag for j in np.stack([p(V) for p in prims], 1).argmin(1)], dtype=object)
        tags[np.abs(lens(V)) < 0.06] = "inner"
        m.add(V, F, "head", tags, {"hx": V[:, 0] - J[0], "hy": V[:, 1] - J[1], "hz": V[:, 2] - J[2]})

    def foreleg(self, m, sgn):
        sk = self.skel
        sd = SD[sgn]
        base = sk.head[sk[f"fore{sd}_femur"]]
        elbow = sk.head[sk[f"fore{sd}_tibia"]]
        wrist = sk.head[sk[f"fore{sd}_claw"]]
        tipd = self.J + np.array([sgn * 1.75, 0.35, 2.55])
        ctrl = wrist + np.array([sgn * 0.1, 0.5, 0.9])
        claw = [(1 - t) ** 2 * wrist + 2 * (1 - t) * t * ctrl + t * t * tipd for t in np.linspace(0, 1, 9)]
        path, rad, ring_b = [], [], []
        for a, b, n, r0, r1, kb in ((base, elbow, 8, 0.24, 0.17, 0), (elbow, wrist, 6, 0.19, 0.13, 1)):
            for q in range(n):
                t = q / n
                path.append(a + (b - a) * t)
                rad.append(r0 + (r1 - r0) * t + 0.035 * math.exp(-(t / 0.15) ** 2) * (kb == 1))
                ring_b.append(kb + t)
        for q, c in enumerate(claw):
            t = q / (len(claw) - 1)
            path.append(c)
            # a scythe: broad at its root, flattened, to a fine point
            rad.append(max(0.006, 0.16 * (1 - t) ** 0.85))
            ring_b.append(2 + t)
        V, F, t_attr, a_attr = ck.tube(np.array(path), np.array(rad), 7, up=(0, 1, 0), tip=True)
        rb = np.r_[np.repeat(np.array(ring_b), 7), [0.0, 3.0]]
        names = [f"fore{sd}_femur", f"fore{sd}_tibia", f"fore{sd}_claw"]
        w = ck.chain_weights(rb, [0, 1, 2], names, width=0.1)
        m.add_weighted(V, F, names, w, "fore", {"along": rb / 3.0, "around": a_attr})

    def fang(self, m, sgn):
        sk = self.skel
        root = sk.head[sk[f"fang{SD[sgn]}"]]
        pts = [root + np.array([sgn * (0.15 * math.sin(math.pi * t * 0.9) - 0.38 * t ** 2), -0.62 * math.sin(t * 1.25) + 0.1 * t * t,
                                1.05 * t]) for t in np.linspace(0, 1, 9)]
        rad = [max(0.005, 0.13 * (1 - t) ** 0.8) for t in np.linspace(0, 1, 9)]
        V, F, t_attr, a_attr = ck.tube(np.array(pts), np.array(rad), 7, tip=True)
        m.add(V, F, f"fang{SD[sgn]}", "fang", {"along": t_attr, "around": a_attr})

    def cercus(self, m, sgn):
        sk = self.skel
        sd = SD[sgn]
        a = sk.head[sk[f"cerc{sd}"]]
        b = sk.head[sk[f"cerc{sd}2"]]
        c = b + np.array([sgn * 0.55, 0.55, -1.25])
        pts = []
        for t in np.linspace(0, 1, 16):
            pts.append((1 - t) ** 2 * a + 2 * (1 - t) * t * b + t * t * c if True else None)
        pts = np.array(pts)
        rad = np.array([max(0.006, 0.11 * (1 - t) ** 0.7 + 0.015 * math.cos(t * 40) ** 2) for t in np.linspace(0, 1, 16)])
        V, F, t_attr, a_attr = ck.tube(pts, rad, 6, tip=True)
        ring_t = np.r_[np.repeat(np.linspace(0, 1, 16), 6), [0.0, 1.0]]
        w = ck.chain_weights(ring_t, [0.0, 0.45], [f"cerc{sd}", f"cerc{sd}2"], width=0.08)
        m.add_weighted(V, F, [f"cerc{sd}", f"cerc{sd}2"], w, "cerc", {"along": ring_t, "around": a_attr})


# ===================================================================== animation

def leg_phase_target(koh, i, j, ph, stride=1.25, duty=0.62, lift=0.55):
    k = LEG_K[i]
    foot = koh.rest["foot"][i, j].copy()
    if ph < duty:
        foot[2] += stride * (0.5 - ph / duty)
    else:
        u = (ph - duty) / (1 - duty)
        foot[2] += stride * (-0.5 + ease(u) * 1.0)
        foot[1] += lift * k * math.sin(math.pi * u)
        foot[0] += (1 if j == 0 else -1) * 0.12 * math.sin(math.pi * u)
    return foot


def crawl(koh, f):
    tau = f / 16
    p = {k: np.array(v, dtype=float, copy=True) for k, v in koh.rest.items()}
    amp = 0.085 * ss(1.4, 4.5, SS)
    p["yaw"] = amp * np.sin(2 * math.pi * (SS / 9.5 - tau))
    p["pitch"] = p["pitch"] + 0.02 * math.sin(4 * math.pi * tau) * (1 - ss(0, 3, SS))
    p["anchor"] = p["anchor"] + np.array([0.0, 0.035 * math.sin(4 * math.pi * tau + 0.6), 0.0])
    for i in range(NSEG):
        p["plate_lift"][i] = 0.025 * (0.5 + 0.5 * math.sin(2 * math.pi * (tau + i / 6.5)))
        for j in range(2):
            ph = (tau + i / 6.5 + (0.5 if j else 0.0)) % 1.0
            p["foot"][i, j] = leg_phase_target(koh, i, j, ph)
    p["head"] = np.array([0.03 * math.sin(2 * math.pi * tau - 0.4), 0.03 * math.sin(4 * math.pi * tau + 0.2), 0.035 * math.sin(2 * math.pi * tau)])
    for j in range(2):
        sgn = SIDES[j]
        p["fore"][j] = [0.06 * math.sin(2 * math.pi * tau + j * math.pi), 0.03 * math.sin(2 * math.pi * tau + 1 + j * math.pi),
                        0.07 * math.sin(2 * math.pi * tau + 1.8 + j * math.pi), 0.08 * math.sin(4 * math.pi * tau + j)]
        lag = 2 * math.pi * (L / 9.5 - tau) - 0.9
        p["cerci"][j] = [-0.28 * math.sin(lag), 0.06 * math.sin(lag * 2 + sgn)]
    p["fang"] = np.array(0.1 + 0.06 * math.sin(4 * math.pi * tau))
    return p


IDLE_STEPS = [(3, 0, 1), (7, 1, 5), (10, 0, 9), (1, 1, 12)]   # (segment, side, first frame): four legs replant


def idle(koh, f):
    tau = f / 16
    p = {k: np.array(v, dtype=float, copy=True) for k, v in koh.rest.items()}
    w = 2 * math.pi * tau
    p["breath"] = 0.03 * np.sin(w - SS * 0.3)
    p["anchor"] = p["anchor"] + np.array([0.0, 0.03 * math.sin(w), 0.0])
    p["yaw"] = 0.035 * math.sin(w) * ss(2, 5, SS) * (1 - ss(8, 10, SS)) + 0.07 * math.sin(w - 1.2) * ss(8.5, L, SS)
    p["pitch"] = p["pitch"] + 0.025 * math.sin(w + 0.5) * (1 - ss(0, 3.5, SS))
    for i in range(NSEG):
        p["plate_lift"][i] = 0.07 * (0.5 + 0.5 * math.sin(w - i * 0.42))
    for (i, j, f0) in IDLE_STEPS:
        u = ((f - f0) % 16) / 4.0
        if u < 1.0:
            p["foot"][i, j, 1] += 0.45 * LEG_K[i] * math.sin(math.pi * u)
            p["foot"][i, j, 2] += 0.12 * math.sin(2 * math.pi * u)
    p["head"] = np.array([0.11 * math.sin(w), 0.035 * math.sin(2 * w + 0.4), 0.07 * math.sin(w + 1.3)])
    for j in range(2):
        p["fore"][j] = [0.07 * math.sin(w + 0.6 + j * 0.8), 0.04 * math.sin(w + j), 0.1 * math.sin(w + 2.1 + j * 0.8),
                        0.12 * math.sin(2 * w + j * 1.7)]
        p["cerci"][j] = [0.18 * math.sin(w - 2.0 + j * 0.5), 0.07 * math.sin(w + j)]
    p["fang"] = np.array(0.12 + 0.12 * (0.5 + 0.5 * math.sin(w + 2.6)))
    return p


def reared(koh, extra=0.0):
    p = {k: np.array(v, dtype=float, copy=True) for k, v in koh.rest.items()}
    up = 1.68 + extra
    p["pitch"] = np.where(SS < 5.8, up * (1 - ss(0.0, 5.8, SS)) + rest_pitch(SS) * ss(0.0, 5.8, SS) * 0.4, rest_pitch(SS))
    p["anchor_s"] = np.array(8.6)
    p["anchor"] = np.array(spine(koh.rest)[0][int(8.6 / (SS[1] - SS[0]))]) + np.array([0.0, 0.0, -0.45 - 0.2 * extra])
    p["head"] = np.array([0.0, 0.95 + 0.4 * extra, 0.0])
    p["fore"][:] = [[0.55 + 0.2 * extra, 0.55 + 0.15 * extra, -0.45, -0.35]] * 2
    p["fang"] = np.array(0.55)
    p["cerci"][:] = [[0.2, -0.25], [-0.2, -0.25]]
    return p


def struck(koh, follow=0.0):
    p = {k: np.array(v, dtype=float, copy=True) for k, v in koh.rest.items()}
    arch = 0.7 * np.exp(-((SS - 4.2) / 1.5) ** 2)
    dive = -0.85 * (1 - ss(0.0, 2.4, SS))
    p["pitch"] = rest_pitch(SS) * ss(3.0, 6.5, SS) + arch + dive - 0.2 * follow * (1 - ss(0, 3, SS))
    p["anchor"] = p["anchor"] + np.array([0.0, 0.0, 1.9])
    p["head"] = np.array([0.0, -1.3 + 0.15 * follow, 0.0])
    p["fore"][:] = [[-0.6, -0.25, 0.75, 0.55]] * 2
    p["fang"] = np.array(-0.04)
    p["foot"][:, :, 2] += 0.55
    p["cerci"][:] = [[-0.25, 0.2], [0.25, 0.2]]
    return p


def lift_front(koh, p):
    """Legs whose hips are too high to reach the ground hang from their segments instead."""
    pos, R = spine(p)
    for i in range(NSEG):
        q, Rm = frame_at(pos, R, S_MID[i])
        h = q[1]
        k = LEG_K[i]
        g = float(ss(3.3 * k, 4.4 * k, h))
        p["dangle"][i, :] = g
    return p


def strike(koh, f):
    N = koh.rest
    R1, R2 = reared(koh), reared(koh, 0.12)
    S1, S2 = struck(koh), struck(koh, 1.0)
    keys = {0: (N, None, 0), 1: (N, R1, 0.3), 2: (N, R1, 0.68), 3: (N, R1, 0.92), 4: (R1, None, 0), 5: (R2, None, 0),
            6: (R2, S1, 0.55), 7: (S1, None, 0), 8: (S2, None, 0), 9: (S2, N, 0.42), 10: (S2, N, 0.76), 11: (N, None, 0)}
    a, b, t = keys[f]
    p = {k: np.array(v, dtype=float, copy=True) for k, v in (a if b is None else blend(a, b, t)).items()}
    return lift_front(koh, p)


def coiled(koh, extra=0.0):
    p = {k: np.array(v, dtype=float, copy=True) for k, v in koh.rest.items()}
    env = ss(0.3, 2.0, SS) * (1 - ss(6.5, 9.5, SS))
    p["yaw"] = (0.78 + 0.15 * extra) * np.sin(2 * math.pi * SS / 6.0) * env
    p["pitch"] = rest_pitch(SS) * (0.45 - 0.1 * extra) + 0.0
    p["anchor"] = p["anchor"] + np.array([0.0, -0.12, -0.75 - 0.3 * extra])
    p["head"] = np.array([0.18, -0.42, 0.08])
    p["fore"][:] = [[0.2, 0.3, -0.55, -0.4]] * 2
    p["fang"] = np.array(0.6)
    p["foot"][:, :, 2] -= 0.35
    p["breath"] = -0.02 * np.ones(NSAMP)
    for i in range(NSEG):
        p["plate_lift"][i] = 0.05
    return p


def extended(koh):
    p = {k: np.array(v, dtype=float, copy=True) for k, v in koh.rest.items()}
    p["pitch"] = rest_pitch(SS) * 0.55
    p["anchor"] = p["anchor"] + np.array([0.0, 0.1, 1.6])
    p["head"] = np.array([0.0, -0.32, 0.0])
    p["fore"][:] = [[-0.45, -0.15, 0.95, 0.6]] * 2
    p["fang"] = np.array(0.0)
    for i in range(NSEG):
        for j in range(2):
            p["foot"][i, j, 2] += 1.1 + 0.6 * (1 - i / NSEG)
            if i < 4:
                p["foot"][i, j, 1] += 0.5 * (1 - i / 4)
    p["cerci"][:] = [[0.3, -0.15], [-0.3, -0.15]]
    return p


def lunge(koh, f):
    N = koh.rest
    C1, C2 = coiled(koh), coiled(koh, 1.0)
    E = extended(koh)
    keys = {0: (N, None, 0), 1: (N, C1, 0.55), 2: (C1, None, 0), 3: (C2, None, 0), 4: (C2, E, 0.55), 5: (E, None, 0),
            6: (E, N, 0.5), 7: (N, None, 0)}
    a, b, t = keys[f]
    p = {k: np.array(v, dtype=float, copy=True) for k, v in (a if b is None else blend(a, b, t)).items()}
    return lift_front(koh, p)


ANIMS = {
    "crawl": (crawl, 16, True, 1.5, {}, "Steps run forward along each side; a planted foot slides back 1.25 blocks per "
              "loop, so move Koh about 1.25 blocks per loop (0.052 blocks a tick at 1.5 ticks a frame) for still feet."),
    "idle": (idle, 16, True, 3.0, {}, "Breathing plates, legs replanting, the head swaying."),
    "strike": (strike, 12, False, 1.0, {"hit": 7}, "Rears up (1-5), snaps the head forward and down: the blow lands on "
               "frame 7, about 3.5 blocks in front of the head's rest place and 2 blocks up; settles by frame 11."),
    "lunge": (lunge, 8, False, 1.0, {"hit": 5}, "Coils (1-3), shoots forward (the blow on frame 5, the head about 3 "
              "blocks ahead of its rest place), back to rest by frame 7."),
}


# ===================================================================== painting

PLUM_DEEP, PLUM, PLUM_LIGHT = hexc("#1d1118"), hexc("#3b2431"), hexc("#5e3c4c")
SHEEN = hexc("#9c7f92")
EDGE, EDGE_LIGHT = hexc("#8f7a76"), hexc("#c9b8a8")
MEMBRANE, BELLY, BELLY_LIGHT = hexc("#160d12"), hexc("#3c2a33"), hexc("#5d4651")
BONE_DARK, BONE, BONE_LIGHT = hexc("#6a5634"), hexc("#b59c63"), hexc("#dccb94")
IVORY, IVORY_TIP = hexc("#efe6cc"), hexc("#8a7b62")
INNER, INNER_FOLD = hexc("#0b0609"), hexc("#2c1320")


def paint(P, N, tag, A):
    n = len(P)
    col = np.zeros((n, 3))
    up = np.clip(N[:, 1], -1, 1)
    grain = ck.fbm(P, 0.35, 3, 3)
    fine = ck.value_noise(P, 0.07, 11)
    light = unit(np.array([0.35, 0.9, 0.45]))
    hv = unit(light + np.array([0.0, 0.2, 1.0]))
    spec = ss(0.6, 0.97, N @ hv) ** 2

    # ---- plates
    sel = tag == "plate"
    if sel.any():
        pw, pt, side, pi = A["pw"][sel], A["pt"][sel], A["pside"][sel], A["pi"][sel]
        g = grain[sel]
        base = mix(PLUM_DEEP, PLUM, 0.55 + 0.35 * g + 0.15 * np.sin(pi * 9.0))
        base = mix(base, PLUM_LIGHT, 0.45 * ss(0.2, 0.95, up[sel]) * (1 - np.abs(pt)))
        # growth lines parallel to the rear edge, finer towards it
        lines = 0.5 + 0.5 * np.sin(pw * 46 + g * 3.0)
        base = base * (0.9 + 0.1 * lines[:, None])
        # pits and scratches
        d1, d2, _ = ck.cells(P[sel], 0.16, 5)
        pits = ss(0.035, 0.0, d1)
        base = mix(base, PLUM_DEEP * 0.6, 0.55 * pits)
        scratch = ss(0.82, 0.95, np.abs(ck.value_noise(P[sel] * np.array([1.0, 1.0, 6.0]), 0.5, 21)))
        base = mix(base, EDGE, 0.25 * scratch)
        # the pale edges: the raised rear rim, the flanges' rims, the edge itself
        rim = np.maximum(ss(0.74, 0.98, pw), ss(0.8, 1.0, np.abs(pt)))
        base = mix(base, mix(EDGE, EDGE_LIGHT, 0.5 + 0.4 * g), 0.85 * rim)
        base = mix(base, PLUM_DEEP * 0.7, 0.7 * ss(0.18, 0.0, pw))     # the front edge, tucked under
        # gloss: a soft highlight down the ridge and a sharper one where the light glances
        base = base + SHEEN * (0.22 * spec[sel] + 0.08 * np.exp(-(pt / 0.12) ** 2) * ss(0.3, 0.8, pw))[:, None]
        base = np.where(side[:, None] > 0.5, base, mix(PLUM_DEEP, MEMBRANE, 0.5) * (0.8 + 0.2 * g[:, None]))
        col[sel] = base

    # ---- the soft body: dark membrane, the belly's plates paler
    sel = tag == "core"
    if sel.any():
        g = grain[sel]
        s = A["s"][sel] * L
        belly = ss(-0.15, -0.6, up[sel])
        d = np.min(np.abs(s[:, None] - S_BOUND[None, 1:-1]), axis=1)
        seam = ss(0.1, 0.02, d)
        wrinkle = 0.5 + 0.5 * np.sin(s * 70 + 4 * g)
        c = mix(MEMBRANE, BELLY * 0.7, 0.25 + 0.2 * wrinkle)
        sternite = mix(BELLY, BELLY_LIGHT, 0.3 + 0.4 * ss(0.1, 0.4, d) + 0.2 * g)
        c = mix(c, sternite, belly)
        c = mix(c, MEMBRANE * 0.5, seam * 0.8)
        col[sel] = c

    # ---- legs, forelegs, fangs, feelers: pale bone-gold, dark at the joints, ivory claws
    for t_name, joints, claw_from in (("leg", (1, 2, 3, 4), 4.0), ("fore", (1, 2), 2.0), ("cerc", (), 9.0)):
        sel = tag == t_name
        if not sel.any():
            continue
        span = {"leg": 5.0, "fore": 3.0, "cerc": 1.0}[t_name]
        along = A["along"][sel] * span
        g = grain[sel]
        c = mix(BONE, BONE_LIGHT, 0.35 + 0.35 * g + 0.25 * ss(0.0, 0.7, up[sel]))
        stri = 0.5 + 0.5 * np.sin(A["around"][sel] * 2 * math.pi * 3 + fine[sel] * 2.0)
        c = c * (0.93 + 0.07 * stri[:, None])
        for jn in joints:
            band = np.exp(-((along - jn) / 0.06) ** 2)
            c = mix(c, BONE_DARK, 0.8 * band)
        if t_name == "cerc":
            rings = 0.5 + 0.5 * np.cos(along * 2 * math.pi * 9)
            c = mix(c, BONE_DARK, 0.35 * ss(0.6, 1.0, rings))
        claw = ss(claw_from - 0.05, claw_from + 0.1, along)
        cc = mix(IVORY, IVORY_TIP, ss(claw_from + 0.55, claw_from + 1.0, along) ** 1.5)
        c = mix(c, cc, claw)
        c = c + 0.18 * spec[sel][:, None] * hexc("#fff4d8")
        col[sel] = c
    sel = tag == "fang"
    if sel.any():
        t = A["along"][sel]
        col[sel] = mix(mix(IVORY, BONE_LIGHT, 0.3 + 0.3 * grain[sel]), hexc("#2a1c16"), ss(0.65, 1.0, t))

    # ---- the hood: the plates' carapace, ridged, with pale lips round the opening; the cavity dark
    for t_name in ("hood", "keel", "brow", "lip", "cheek"):
        sel = tag == t_name
        if not sel.any():
            continue
        g = grain[sel]
        hx, hy, hz = A["hx"][sel], A["hy"][sel], A["hz"][sel]
        c = mix(PLUM_DEEP, PLUM, 0.55 + 0.35 * g)
        c = mix(c, PLUM_LIGHT, 0.5 * ss(0.25, 0.95, up[sel]))
        growth = 0.5 + 0.5 * np.sin(np.hypot(hx * 0.75, (hy - 0.42) * 1.2) * 16 + hz * 3 + g * 2.5)
        c = c * (0.88 + 0.12 * growth[:, None])
        d1, _, _ = ck.cells(P[sel], 0.18, 9)
        c = mix(c, PLUM_DEEP * 0.55, 0.55 * ss(0.035, 0.0, d1))
        scratch = ss(0.85, 0.96, np.abs(ck.value_noise(P[sel] * np.array([1.0, 4.0, 1.0]), 0.6, 23)))
        c = mix(c, EDGE, 0.25 * scratch)
        rim = {"lip": 0.75, "brow": 0.7, "keel": 0.45, "cheek": 0.3, "hood": 0.0}[t_name]
        c = mix(c, mix(EDGE, EDGE_LIGHT, 0.35 + 0.5 * g), rim * (0.6 + 0.4 * ss(0.0, 0.8, up[sel] + 0.5)))
        c = c + SHEEN * (0.28 * spec[sel])[:, None]
        col[sel] = c
    sel = tag == "inner"
    if sel.any():
        g = grain[sel]
        folds = 0.5 + 0.5 * np.sin(A["hx"][sel] * 9 + ck.fbm(P[sel], 0.25, 41, 2) * 4)
        col[sel] = mix(INNER, INNER_FOLD, 0.25 * folds + 0.2 * g)
    return np.clip(col, 0, 1), None, None


# ===================================================================== the face

def face_relief(X, Y):
    """Height (blocks, out of the face) of the face plate at normalised (X, Y) in -1..1 (Y up)."""
    r2 = X ** 2 + (Y * 0.92) ** 2
    z = 0.26 * np.sqrt(np.clip(1.0 - 0.75 * r2, 0, 1))
    z += 0.13 * np.exp(-(X / 0.13) ** 2) * np.exp(-((Y + 0.05) / 0.3) ** 2) * ss(-0.45, -0.1, Y)   # nose
    z += 0.035 * np.exp(-(X / 0.09) ** 2 - ((Y + 0.33) / 0.08) ** 2)                               # nose tip
    z += 0.045 * np.exp(-((Y - 0.3) / 0.09) ** 2) * np.exp(-(np.abs(X) - 0.36) ** 2 / 0.08)        # brows
    z -= 0.05 * np.exp(-((np.abs(X) - 0.37) / 0.17) ** 2 - ((Y - 0.12) / 0.11) ** 2)               # eye sockets
    z += 0.035 * np.exp(-((np.abs(X) - 0.5) / 0.16) ** 2 - ((Y + 0.15) / 0.14) ** 2)              # cheekbones
    z += 0.03 * np.exp(-(X / 0.2) ** 2 - ((Y + 0.56) / 0.07) ** 2)                                   # lips
    z += 0.025 * np.exp(-(X / 0.18) ** 2 - ((Y + 0.85) / 0.1) ** 2)                                  # chin
    return z


def face_outline(a):
    """The mask's outline (normalised radius) at angle a: an egg, broad at the brow, narrowing to the chin."""
    c, s = np.cos(a), np.sin(a)
    return 1.0 / np.sqrt(c ** 2 / (1.0 + 0.1 * s) ** 2 + s ** 2)


def face_mesh():
    nr, na = 15, 44
    V, UV = [], []
    V.append((0.0, 0.0, float(face_relief(np.array(0.0), np.array(0.0)))))
    UV.append((0.5, 0.5))
    for i in range(1, nr + 1):
        r = (i / nr) ** 0.85
        for j in range(na):
            a = 2 * math.pi * j / na
            ro = float(face_outline(np.array(a))) * r
            X, Y = ro * math.cos(a), ro * math.sin(a)
            z = float(face_relief(np.array(X), np.array(Y))) - 0.3 * ss(0.78, 1.0, r) ** 1.5
            V.append((X * FACE_W, Y * FACE_H, z))
            UV.append((0.5 + X * 0.5 * 0.96, 0.5 - Y * 0.5 * 0.96))
    F = []
    for j in range(na):
        F.append((0, 1 + j, 1 + (j + 1) % na))
    for i in range(nr - 1):
        for j in range(na):
            a, b = 1 + i * na + j, 1 + i * na + (j + 1) % na
            c, d = a + na, b + na
            F += [(a, c, d), (a, d, b)]
    # the back: a shallow cap over the rim, painted from the texture's dark corner
    rim0 = 1 + (nr - 1) * na
    back_c = len(V)
    V.append((0.0, 0.0, -0.2))
    UV.append((0.02, 0.02))
    ring = []
    for j in range(na):
        x, y, z = V[rim0 + j]
        ring.append(len(V))
        V.append((x, y, z))
        UV.append((0.02, 0.02))
    for j in range(na):
        F.append((back_c, ring[(j + 1) % na], ring[j]))
    V, F = np.array(V), np.array(F)
    # the face looks along +z
    fn = np.cross(V[F[:, 1]] - V[F[:, 0]], V[F[:, 2]] - V[F[:, 0]])
    if fn[: na, 2].mean() < 0:
        F = F[:, [0, 2, 1]]
    return V, F, np.array(UV)


def face_textures():
    """Four faces painted in the plate's own plane (512 px, kept at 256)."""
    n = 512
    y, x = np.mgrid[0:n, 0:n]
    X = (x + 0.5) / n * 2 - 1
    Y = 1 - (y + 0.5) / n * 2
    X, Y = X / 0.96, Y / 0.96
    Z = face_relief(X, Y)
    gx = np.gradient(Z, axis=1) * n / 2 / FACE_W
    gy = -np.gradient(Z, axis=0) * n / 2 / FACE_H
    Nn = unit(np.stack([-gx, -gy, np.ones_like(Z)], axis=-1))
    lit = np.clip(Nn @ unit(np.array([-0.25, 0.55, 0.8])), 0, 1)
    ang = np.arctan2(Y, X)
    rr = np.hypot(X, Y) / face_outline(ang)
    inside = rr <= 1.0
    edge = ss(0.72, 1.0, rr)
    P3 = np.stack([X.ravel(), Y.ravel(), np.zeros(n * n)], axis=1)
    noise = ck.fbm(P3, 0.25, 77, 4).reshape(n, n)
    fine = ck.value_noise(P3, 0.03, 78).reshape(n, n)
    ax = np.abs(X)

    def ell2(cx, cy, rx_, ry_, rot_=0.0, xx=None):
        xx = ax if xx is None else xx
        c, s = math.cos(rot_), math.sin(rot_)
        u, v = xx - cx, Y - cy
        q = (u * c + v * s) / rx_, (-u * s + v * c) / ry_
        return np.hypot(*q) - 1.0

    def blendc(img, color, a):
        a = np.clip(a, 0, 1)[..., None]
        return img * (1 - a) + np.asarray(color) * a

    def shade(img, k=0.45):
        return img * (1 - k + k * lit[..., None] * 1.25) * (1 - 0.55 * edge[..., None] ** 1.5)

    dark_bg = np.zeros((n, n, 3)) + INNER
    out = {}

    # ---- Koh's own: a white mask, black markings round the eyes running down like tears, pale eyes, thin red lips
    img = np.zeros((n, n, 3)) + hexc("#ece7df")
    img = img * (0.96 + 0.04 * noise[..., None])
    img = blendc(img, hexc("#cfc6c4"), 0.5 * ss(-0.02, -0.06, Z - 0.22) * (ax < 0.7))
    mark = np.minimum(ell2(0.37, 0.12, 0.23, 0.16, -0.25), ell2(0.36, -0.12, 0.08, 0.3, -0.12))
    tear = ell2(0.33, -0.36, 0.035, 0.2, -0.08)
    mark = np.minimum(mark, tear)
    img = blendc(img, hexc("#121014"), ss(0.04, -0.04, mark))
    brow = np.abs(Y - (0.36 + 0.12 * np.exp(-((ax - 0.36) / 0.2) ** 2) - 0.1 * ax)) - 0.012
    img = blendc(img, hexc("#1a1418"), ss(0.012, -0.004, brow) * (ax > 0.14) * (ax < 0.62))
    stripe = np.maximum(np.abs(X) - 0.012, np.abs(Y - 0.55) - 0.14)
    img = blendc(img, hexc("#1a1418"), ss(0.01, -0.005, stripe))
    eye = ell2(0.36, 0.12, 0.11, 0.045, -0.12)
    img = blendc(img, hexc("#c9c6bd"), ss(0.06, -0.06, eye))
    iris = np.hypot(ax - 0.355, Y - 0.115) - 0.03
    img = blendc(img, hexc("#6d6a66"), ss(0.012, -0.012, iris))
    img = blendc(img, hexc("#050405"), ss(0.008, -0.008, np.hypot(ax - 0.355, Y - 0.115) - 0.012))
    lips = ell2(0.0, -0.56, 0.17, 0.035, 0.0, X) + 0.6 * np.exp(-(X / 0.05) ** 2) * (Y > -0.56) * 0.05
    img = blendc(img, hexc("#7e1220"), ss(0.05, -0.05, lips))
    img = blendc(img, hexc("#3a060c"), ss(0.006, 0.0, np.abs(Y + 0.56 + 0.012 * np.cos(X * 12)) - 0.004) * (np.abs(X) < 0.15))
    img = blendc(img, hexc("#b9b0aa"), 0.5 * np.exp(-((ax - 0.08) / 0.03) ** 2 - ((Y + 0.33) / 0.03) ** 2))
    out["own"] = shade(img)

    # ---- an ape-like spirit: a ruff of dark fur, a pale bare face, heavy brows, a broad flat nose, amber eyes
    fur_ang = np.arctan2(Y, X)
    strands = 0.5 + 0.5 * np.sin(fur_ang * 70 + noise * 9)
    img = np.zeros((n, n, 3)) + mix(hexc("#3a2c24"), hexc("#6e5848"), (0.3 + 0.5 * strands).ravel()).reshape(n, n, 3)
    bare = np.minimum(ell2(0.2, 0.08, 0.32, 0.3, 0.3), ell2(0.0, -0.42, 0.42, 0.38, 0.0, X))
    skin = mix(hexc("#a88c76"), hexc("#c9ae94"), (0.4 + 0.4 * noise).ravel()).reshape(n, n, 3)
    img = blendc(img, skin, ss(0.05, -0.05, bare))
    img = blendc(img, hexc("#5a4436"), 0.6 * ss(0.12, 0.0, np.abs(Y - 0.26 - 0.05 * np.cos(X * 5)) - 0.03) * (ax < 0.62))
    wr = 0.5 + 0.5 * np.sin(Y * 90 + noise * 4)
    img = blendc(img, hexc("#7a6050"), 0.18 * wr * ss(0.0, -0.1, bare))
    eye = ell2(0.27, 0.1, 0.085, 0.06, 0.15)
    img = blendc(img, hexc("#2b1a10"), ss(0.05, -0.02, eye))
    img = blendc(img, hexc("#c58a2a"), ss(0.02, -0.02, np.hypot(ax - 0.27, Y - 0.1) - 0.045))
    img = blendc(img, hexc("#0d0705"), ss(0.01, -0.01, np.hypot(ax - 0.27, Y - 0.1) - 0.02))
    img = blendc(img, hexc("#fff2d0"), ss(0.01, -0.01, np.hypot(ax - 0.255, Y - 0.12) - 0.008))
    nose = ell2(0.0, -0.22, 0.2, 0.12, 0.0, X)
    img = blendc(img, hexc("#7c6050"), 0.7 * ss(0.03, -0.03, nose))
    nostril = ell2(0.08, -0.25, 0.05, 0.03, 0.5)
    img = blendc(img, hexc("#1d120c"), ss(0.02, -0.02, nostril))
    mouth = np.abs(Y + 0.55 - 0.06 * X ** 2) - 0.008
    img = blendc(img, hexc("#2a1810"), ss(0.012, -0.004, mouth) * (np.abs(X) < 0.3))
    out["monkey"] = shade(img, 0.55)

    # ---- a fanged monster: dark crimson hide in ridges, burning slit eyes, a wide mouth of fangs
    ridges = 0.5 + 0.5 * np.sin(Y * 30 + np.abs(X) * 12 + noise * 3)
    img = mix(hexc("#3d0c18"), hexc("#7a1f2c"), (0.35 + 0.4 * ridges + 0.2 * noise).ravel()).reshape(n, n, 3)
    scales_ = 0.5 + 0.5 * np.sin(X * 60) * np.sin(Y * 60)
    img = img * (0.88 + 0.12 * scales_[..., None])
    brow = ell2(0.3, 0.3, 0.36, 0.1, 0.35)
    img = blendc(img, hexc("#25060d"), 0.8 * ss(0.05, -0.05, brow))
    eye = ell2(0.3, 0.12, 0.13, 0.07, 0.35)
    img = blendc(img, hexc("#ffb21f"), ss(0.03, -0.03, eye))
    img = blendc(img, hexc("#fff3a0"), 0.6 * ss(0.0, -0.08, eye))
    img = blendc(img, hexc("#120205"), ss(0.012, -0.012, np.abs(ax - 0.3 - 0.15 * (Y - 0.12)) - 0.014) * (eye < 0))
    mouth = ell2(0.0, -0.5, 0.52, 0.2, 0.0, X)
    img = blendc(img, hexc("#160307"), ss(0.03, -0.03, mouth))
    teeth_u = (np.abs(((X + 1) * 9) % 1.0 - 0.5) * 2) - (1 - (Y - (-0.36)) / 0.17)
    upper = (Y < -0.33) & (Y > -0.52) & (teeth_u < 0) & (mouth < 0)
    img = blendc(img, hexc("#e8dfc6"), upper.astype(float))
    teeth_l = (np.abs(((X + 1) * 7 + 0.5) % 1.0 - 0.5) * 2) - (1 - (-0.66 - Y) / 0.15) * 1.0
    lower = (Y > -0.68) & (Y < -0.5) & (teeth_l < 0) & (mouth < 0)
    img = blendc(img, hexc("#d8ccb0"), lower.astype(float))
    fangs = np.minimum(ell2(0.3, -0.5, 0.035, 0.17, 0.12), ell2(0.12, -0.5, 0.025, 0.12, 0.0))
    img = blendc(img, hexc("#f2ead6"), ss(0.01, -0.01, fangs) * (Y < -0.36))
    out["monster"] = shade(img, 0.5)

    # ---- a calm bender: warm skin, closed eyes, a quiet smile, glowing marks of the four elements
    img = np.zeros((n, n, 3)) + mix(hexc("#c08f6c"), hexc("#d9a988"), (0.5 + 0.3 * noise).ravel()).reshape(n, n, 3)
    hair = Y - (0.66 - 0.3 * X ** 2)
    img = blendc(img, hexc("#1f1510"), ss(-0.02, 0.02, hair))
    lid = np.abs(Y - 0.1 + 0.05 * np.cos((ax - 0.36) * 8)) - 0.008
    img = blendc(img, hexc("#3a2018"), ss(0.012, -0.004, lid) * (np.abs(ax - 0.36) < 0.12))
    browb = np.abs(Y - 0.27 - 0.03 * np.cos((ax - 0.36) * 6)) - 0.012
    img = blendc(img, hexc("#3a261c"), ss(0.012, -0.004, browb) * (np.abs(ax - 0.36) < 0.15))
    smile = np.abs(Y + 0.55 - 0.15 * X ** 2) - 0.007
    img = blendc(img, hexc("#7a3a30"), ss(0.012, -0.004, smile) * (np.abs(X) < 0.2))
    glow = np.zeros((n, n))
    ring = np.abs(np.hypot(X, Y - 0.47) - 0.1) - 0.01
    glow = np.maximum(glow, ss(0.014, -0.004, ring))
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        dot = np.hypot(X - 0.17 * math.cos(a), Y - 0.47 - 0.17 * math.sin(a)) - 0.018
        glow = np.maximum(glow, ss(0.01, -0.006, dot))
    for sgn in (1, -1):
        line = np.abs(X - sgn * (0.34 + 0.1 * (-0.05 - Y))) - 0.009
        glow = np.maximum(glow, ss(0.012, -0.004, line) * (Y < -0.02) * (Y > -0.38))
        wave = np.abs(Y + 0.2 + 0.03 * np.sin((X - sgn * 0.5) * 30)) - 0.008
        glow = np.maximum(glow, ss(0.01, -0.004, wave) * (np.abs(X - sgn * 0.52) < 0.08))
    halo = np.clip(ndi_blur(glow, 6) * 1.6, 0, 1)
    gcol = hexc("#8ff3ff")
    img = blendc(img, gcol * 0.8 + 0.2, np.clip(glow + 0.35 * halo, 0, 1))
    out["bender"] = shade(img, 0.4)
    bender_glow = (np.clip(glow + 0.5 * halo, 0, 1)[..., None] * gcol)

    for name, img in out.items():
        img = np.where(inside[..., None], img, dark_bg)
        img[:16, :16] = INNER
        save_small(img, TEX_DIR / f"koh_face_{name}.png")
    g = np.where(inside[..., None], bender_glow, 0.0)
    save_small(g, TEX_DIR / "koh_face_bender_glow.png")


def ndi_blur(a, r):
    from scipy import ndimage
    return ndimage.gaussian_filter(a, r)


def save_small(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    im = Image.fromarray((np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8), "RGB").resize((256, 256), Image.LANCZOS)
    im.convert("RGBA").save(path, optimize=True)


# ===================================================================== build

def head_track(koh, frames_of):
    """Where the face plate sits on the head in every frame: position (model units) and rotation."""
    from mathutils import Matrix
    sk = koh.skel
    rest = M4(rx(FACE_TILT), koh.J + FACE_AT)
    track = {"_comment": "Koh's face plate (koh_face.abm, built in its own space: origin at the face's centre, +z out of "
             "the face, +y up) on the animated head. Per animation and frame: pos = where that origin is in the body "
             "mesh's model space (units; multiply by the scale like the body), rot = the face's turn as a quaternion "
             "[x, y, z, w] in model space (pose.translate(pos); pose.mulPose(new Quaternionf(x, y, z, w)); then draw "
             "the face mesh with the same scale). Blend between frames as the body does (lerp pos, slerp rot).",
             "scale": SCALE, "rest": None, "animations": {}}
    for name, mats in frames_of.items():
        out = []
        for S in mats:
            Mf = S[sk["head"]] @ rest
            q = Matrix(Mf[:3, :3].tolist()).to_quaternion()
            out.append({"pos": [round(float(c) / SCALE, 5) for c in Mf[:3, 3]],
                        "rot": [round(q.x, 5), round(q.y, 5), round(q.z, 5), round(q.w, 5)]})
        track["animations"][name] = out
    q = Matrix(rest[:3, :3].tolist()).to_quaternion()
    track["rest"] = {"pos": [round(float(c) / SCALE, 5) for c in rest[:3, 3]], "rot": [round(q.x, 5), round(q.y, 5), round(q.z, 5), round(q.w, 5)]}
    return track, rest


def build() -> None:
    print("Koh: rig and shape")
    koh = Koh()
    model = koh.build()
    atlas = ck.Atlas(model, SIZE)
    print("Koh: occlusion and paint")
    ao = ck.bake_ao(model.V[atlas.vmap], atlas, distance=1.1, samples=48, ground=0.0)
    rgb, _, _, covered = ck.paint_atlas(model, atlas, paint, ao=ao, ao_strength=0.85)
    tex_path = TEX_DIR / "koh.png"
    ck.save_texture(tex_path, rgb, covered=covered)
    face_textures()
    print("Koh: animations")
    ex = ck.Export(model, atlas, SCALE, "avatarbending:textures/entity/koh/koh.png")
    mats_of, frames_of = {}, {}
    for name, (fn, count, loop, ticks, events, notes) in ANIMS.items():
        frames, mats = [], []
        for f in range(count):
            S, _ = koh.solve(fn(koh, f))
            frames.append(ck.skin(model.V, model.BI, model.W, S))
            mats.append(S)
        ex.write(f"koh_{name}", frames, loop, ticks, notes, events)
        mats_of[name], frames_of[name] = mats, frames
    track, face_rest = head_track(koh, mats_of)
    (ck.MESH / "koh_head_track.json").write_text(json.dumps(track, indent=None, separators=(",", ":")) + "\n")
    FV, FF, FUV = face_mesh()
    abx.write_abm(ck.MESH / "koh_face.abm", [tuple(u) for u in FUV], [0xFFFFFFFF] * len(FV), [[tuple(v / SCALE) for v in FV]],
                  [[tuple(nv) for nv in ck.vertex_normals(FV, FF)]], [tuple(map(int, t)) for t in FF])
    ex.entries["koh_face"] = {"frames": 1, "loop": False, "ticksPerFrame": 1, "scale": SCALE, "vertices": len(FV),
                              "triangles": len(FF), "texture": "avatarbending:textures/entity/koh/koh_face_own.png",
                              "textures": {k: f"avatarbending:textures/entity/koh/koh_face_{k}.png" for k in ("own", "monkey", "monster", "bender")},
                              "glow": {"bender": "avatarbending:textures/entity/koh/koh_face_bender_glow.png"},
                              "attach": "avatarbending:models/mesh/koh_head_track.json",
                              "notes": "The face in its own space; place it per frame with koh_head_track.json."}
    ck.record(ex.entries, "koh", {"scale": SCALE, "length_blocks": 14, "meshes": ["koh_crawl", "koh_idle", "koh_strike", "koh_lunge"],
                                  "face": "koh_face", "texture": "avatarbending:textures/entity/koh/koh.png"})
    print(f"  koh_face.abm: {len(FV)} vertices, {len(FF)} triangles")
    previews(koh, model, atlas, frames_of, tex_path, track, (FV, FF, FUV))


def previews(koh, model, atlas, frames_of, tex_path, track, face):
    scene, cam = ck.stage("koh", ground_color=(0.06, 0.05, 0.05), sky_top=(0.05, 0.05, 0.08), sky_bottom=(0.32, 0.28, 0.3))
    mat = ck.preview_material("koh", tex_path, roughness=0.42, specular=0.45, coat=0.25)
    pv = ck.Preview("koh", model, atlas, mat)
    FV, FF, FUV = face
    fmats = {k: ck.preview_material(f"face_{k}", TEX_DIR / f"koh_face_{k}.png", roughness=0.35, specular=0.4,
                                    glow=(TEX_DIR / "koh_face_bender_glow.png" if k == "bender" else None), emission_strength=4.0)
             for k in ("own", "monkey", "monster", "bender")}
    face_obj = ck.blender_mesh("koh_face", FV, FF, FUV)
    face_obj.data.materials.append(fmats["own"])
    face_obj.rotation_mode = "QUATERNION"

    def place(anim, f, kind="own"):
        pv.set(frames_of[anim][f])
        t = track["animations"][anim][f]
        x, y, z = (c * SCALE for c in t["pos"])
        qx, qy, qz, qw = t["rot"]
        from mathutils import Quaternion, Matrix
        Rm = np.array(Quaternion((qw, qx, qy, qz)).to_matrix())
        Cb = np.array([[-1, 0, 0], [0, 0, 1], [0, 1, 0]], float)
        Mb = Cb @ Rm @ Cb.T
        face_obj.matrix_world = Matrix(M4(Mb, (-x, z, y)).tolist())
        face_obj.data.materials[0] = fmats[kind]

    def one(anim, f, at, target, lens=35, kind="own"):
        return lambda: (place(anim, f, kind), ck.shoot(scene, cam, at, target, lens))

    tq = (15.0, 9.0, 15.0)
    shots = [
        ("idle 0: three-quarter front", one("idle", 0, tq, (0, 2.2, 0.5))),
        ("idle 8: the other side", one("idle", 8, (-16, 7, 11), (0, 2.0, 0.5))),
        ("the face (own)", one("idle", 0, (2.5, 3.6, 13.0), koh.J + np.array([0, 0.6, 1.0]), 45)),
        ("from behind", one("idle", 4, (-9, 10, -17), (0, 1.5, 0))),
        ("crawl 0", one("crawl", 0, tq, (0, 2.0, 0.5))),
        ("crawl 4", one("crawl", 4, tq, (0, 2.0, 0.5))),
        ("crawl 8 (side)", one("crawl", 8, (20, 4, 1), (0, 1.8, 0))),
        ("crawl 12 (low)", one("crawl", 12, (9, 1.6, 15), (0, 1.8, 1.0))),
        ("strike 3 (rearing)", one("strike", 3, (20, 6, 9), (0, 4.0, 1.0))),
        ("strike 5 (reared)", one("strike", 5, (20, 6, 9), (0, 4.5, 1.0))),
        ("strike 7 (the blow)", one("strike", 7, (20, 6, 9), (0, 3.0, 2.0))),
        ("strike 9", one("strike", 9, (20, 6, 9), (0, 3.0, 1.0))),
        ("lunge 2 (coiled)", one("lunge", 2, tq, (0, 2.0, 0.0))),
        ("lunge 3", one("lunge", 3, tq, (0, 2.0, 0.0))),
        ("lunge 5 (the blow)", one("lunge", 5, tq, (0, 2.0, 2.0))),
        ("lunge 6", one("lunge", 6, tq, (0, 2.0, 1.0))),
    ]
    ck.sheet("koh", shots, lambda p: abx.render(scene, p, cam), cols=4)
    faces = [(f"face: {k}", one("idle", 0, (1.2, 3.4, 12.0), koh.J + np.array([0, 0.45, 1.0]), 70, k)) for k in ("own", "monkey", "monster", "bender")]
    scene.render.resolution_x, scene.render.resolution_y = 360, 360
    ck.sheet("koh_faces", faces, lambda p: abx.render(scene, p, cam), cols=4)
    place("idle", 0)
    abx.save_blend("koh")


if __name__ == "__main__":
    build()
