"""Keyframing for the trailer: a story clock with slow motion, a key accumulator, and Minecraft-style motion helpers.

Everything is authored in *story seconds*. Story time equals real time until the slow-motion moment near the end, where
the world slows down (actors keyed with warp=True slow down with it; Aang's awakening is keyed in real time).
Characters keep the game's rigid limbs; motion is eased so it reads clean but still Minecraft.
"""
from __future__ import annotations

import math
from collections import defaultdict

import bpy
import numpy as np
from mathutils import Vector

from common import FPS

# ------------------------------------------------------------------------------------------------ time

SLOWMO_AT = 60.25      # story second where the world starts slowing down
SLOWMO_RAMP = 0.45     # real seconds to reach the slow rate
SLOW_RATE = 0.10


def real_from_story(ts: float) -> float:
    if ts <= SLOWMO_AT:
        return ts
    # story advanced during the ramp (rate eases linearly from 1 to SLOW_RATE over SLOWMO_RAMP real seconds)
    ramp_story = SLOWMO_RAMP * (1 + SLOW_RATE) / 2
    if ts <= SLOWMO_AT + ramp_story:
        # solve s = r - (1-SLOW)/(2*RAMP) r^2 for r
        a = (1 - SLOW_RATE) / (2 * SLOWMO_RAMP)
        s = ts - SLOWMO_AT
        r = (1 - math.sqrt(max(0.0, 1 - 4 * a * s))) / (2 * a)
        return SLOWMO_AT + r
    return SLOWMO_AT + SLOWMO_RAMP + (ts - SLOWMO_AT - ramp_story) / SLOW_RATE


def story_from_real(tr: float) -> float:
    if tr <= SLOWMO_AT:
        return tr
    r = tr - SLOWMO_AT
    if r <= SLOWMO_RAMP:
        a = (1 - SLOW_RATE) / (2 * SLOWMO_RAMP)
        return SLOWMO_AT + r - a * r * r
    return SLOWMO_AT + SLOWMO_RAMP * (1 + SLOW_RATE) / 2 + (r - SLOWMO_RAMP) * SLOW_RATE


def F(t: float, warp: bool = True) -> float:
    """Frame number of a time (story seconds if warp, else real seconds). Frame 1 is t = 0."""
    tr = real_from_story(t) if warp else t
    return 1.0 + tr * FPS


# ------------------------------------------------------------------------------------------------ keys

class Keys:
    """Collects keys per (datablock, data path, index); later keys at the same frame win. write() makes F-curves."""

    def __init__(self):
        self.ch = defaultdict(dict)
        self.owner = {}

    def key(self, idb, path, idx, frame, value, interp="BEZIER"):
        k = (idb.name_full if hasattr(idb, "name_full") else idb.name, type(idb).__name__, path, idx)
        self.owner[k] = idb
        self.ch[k][round(frame, 3)] = (float(value), interp)

    def clear(self, idb, path, idx, f0, f1):
        k = (idb.name_full if hasattr(idb, "name_full") else idb.name, type(idb).__name__, path, idx)
        if k in self.ch:
            for f in [f for f in self.ch[k] if f0 <= f <= f1]:
                del self.ch[k][f]

    def write(self):
        interp_enum = {"CONSTANT": 0, "LINEAR": 1, "BEZIER": 2}
        for k, frames in self.ch.items():
            if not frames:
                continue
            idb = self.owner[k]
            _, _, path, idx = k
            items = sorted(frames.items())
            # create the F-curve with one key, then bulk-fill it
            f0, (v0, _) = items[0]
            _set_prop(idb, path, idx, v0)
            before = set(id(f) for f in _all_fcurves(idb))
            before_objs = {id(f): f for f in _all_fcurves(idb)}
            try:
                idb.keyframe_insert(path, index=idx, frame=f0)
            except TypeError:
                idb.keyframe_insert(path, frame=f0)
            try:
                fc = _find_fcurve(idb, path, idx)
            except KeyError:
                new = [f for f in _all_fcurves(idb) if f.data_path not in {b.data_path + str(b.array_index) for b in before_objs.values()} or True]
                cands = [f for f in _all_fcurves(idb) if (f.data_path, f.array_index) not in
                         {(b.data_path, b.array_index) for b in before_objs.values()}]
                if not cands:
                    raise
                fc = cands[0]
            fc.keyframe_points.clear()
            fc.keyframe_points.add(len(items))
            co = np.array([(f, v) for f, (v, _) in items], np.float32).ravel()
            fc.keyframe_points.foreach_set("co", co)
            fc.keyframe_points.foreach_set("interpolation", [interp_enum[i] for _, (_, i) in items])
            for kp in fc.keyframe_points:
                kp.handle_left_type = "AUTO_CLAMPED"
                kp.handle_right_type = "AUTO_CLAMPED"
            fc.update()


def _set_prop(idb, path, idx, v):
    try:
        prop = idb.path_resolve(path)
        if hasattr(prop, "__len__") and not isinstance(prop, str):
            prop[idx] = v
        else:
            base, _, attr = path.rpartition(".")
            tgt = idb.path_resolve(base) if base else idb
            setattr(tgt, attr, v)
    except Exception:
        pass


def _all_fcurves(idb):
    ad = idb.animation_data
    if ad is None or ad.action is None:
        return []
    out = []
    for layer in getattr(ad.action, "layers", []):
        for strip in layer.strips:
            for cb in getattr(strip, "channelbags", []):
                out.extend(cb.fcurves)
    return out


def _find_fcurve(idb, path, idx):
    ad = idb.animation_data
    act = ad.action
    for layer in getattr(act, "layers", []):
        for strip in layer.strips:
            for cb in getattr(strip, "channelbags", []):
                for fc in cb.fcurves:
                    if fc.data_path == path and fc.array_index == idx:
                        return fc
    for fc in getattr(act, "fcurves", []):
        if fc.data_path == path and fc.array_index == idx:
            return fc
    raise KeyError((idb.name, path, idx))


K = Keys()

# ------------------------------------------------------------------------------------------------ actors

BONE_NAMES = ("hips", "body", "head", "arm_r", "arm_l", "leg_r", "leg_l")


class Actor:
    """Keys an armature: root placement (object) and Euler poses (degrees) per bone."""

    def __init__(self, char, ground_fn, warp=True):
        self.c = char
        self.arm = char.arm
        self.ground = ground_fn
        self.warp = warp
        self.last_pose = {}

    # placement -------------------------------------------------------------------------------
    def place(self, t, x, y, heading_deg, dz=0.0, interp="BEZIER", ground=True, warp=None):
        w = self.warp if warp is None else warp
        z = (self.ground(x, y) if ground else 0.0) + dz
        f = F(t, w)
        for i, v in enumerate((x, y, z)):
            K.key(self.arm, "location", i, f, v, interp)
        K.key(self.arm, "rotation_euler", 2, f, math.radians(heading_deg), interp)

    def place_xyz(self, t, x, y, z, heading_deg, interp="BEZIER", warp=None):
        w = self.warp if warp is None else warp
        f = F(t, w)
        for i, v in enumerate((x, y, z)):
            K.key(self.arm, "location", i, f, v, interp)
        K.key(self.arm, "rotation_euler", 2, f, math.radians(heading_deg), interp)

    def tilt(self, t, pitch=0.0, roll=0.0, interp="BEZIER", warp=None):
        """Whole-body tilt about the feet (for tumbles and lying down)."""
        w = self.warp if warp is None else warp
        f = F(t, w)
        K.key(self.arm, "rotation_euler", 0, f, math.radians(pitch), interp)
        K.key(self.arm, "rotation_euler", 1, f, math.radians(roll), interp)

    # poses --------------------------------------------------------------------------------------
    def pose(self, t, interp="BEZIER", warp=None, **bones):
        """bones: name=(x, y, z) degrees; hips_loc=(x, up, back) offset. Missing bones are not keyed."""
        w = self.warp if warp is None else warp
        f = F(t, w)
        for b, v in bones.items():
            if b == "hips_loc":
                for i, val in enumerate(v):
                    K.key(self.arm, 'pose.bones["hips"].location', i, f, val, interp)
                continue
            for i, val in enumerate(v):
                K.key(self.arm, f'pose.bones["{b}"].rotation_euler', i, f, math.radians(val), interp)
            self.last_pose[b] = v

    def full(self, t, p, interp="BEZIER", warp=None):
        """Key a complete pose dict (every bone; missing ones go to rest)."""
        d = {b: p.get(b, (0, 0, 0)) for b in BONE_NAMES}
        d["hips_loc"] = p.get("hips_loc", (0, 0, 0))
        self.pose(t, interp=interp, warp=warp, **d)

    def hold(self, t0, t1, p, warp=None):
        self.full(t0, p, warp=warp)
        self.full(t1, p, warp=warp)

    def clear(self, t0, t1, bones=BONE_NAMES, warp=None):
        w = self.warp if warp is None else warp
        f0, f1 = F(t0, w) - 0.01, F(t1, w) + 0.01
        for b in bones:
            for i in range(3):
                K.clear(self.arm, f'pose.bones["{b}"].rotation_euler', i, f0, f1)
        for i in range(3):
            K.clear(self.arm, 'pose.bones["hips"].location', i, f0, f1)

    # locomotion ---------------------------------------------------------------------------------
    def travel(self, t0, t1, pts, speed_profile=None, gait="run", face=None, dz_fn=None, step=2, upper=True,
               amp=None, stride=None):
        """Move along a polyline from t0 to t1 with a run or walk cycle. pts: [(x, y), ...].
        speed_profile(u) → relative speed (integrated and normalised over the whole move).
        face: None (along motion) or a function t → heading degrees."""
        w = self.warp
        P = np.array(pts, float)
        seg = np.hypot(*(P[1:] - P[:-1]).T)
        cum = np.concatenate([[0], np.cumsum(seg)])
        total = cum[-1]
        n = max(2, int((t1 - t0) * FPS / step) + 1)
        us = np.linspace(0, 1, n)
        sp = np.array([speed_profile(u) if speed_profile else 1.0 for u in us])
        dist = np.concatenate([[0], np.cumsum((sp[1:] + sp[:-1]) / 2)])
        dist = dist / dist[-1] * total if dist[-1] > 0 else dist
        if stride is None:
            stride = {"run": 2.4, "walk": 1.6, "sprint": 2.8}.get(gait, 2.4)
        if amp is None:
            amp = {"run": 52, "walk": 30, "sprint": 62}.get(gait, 50)
        lean = {"run": -10, "walk": -2, "sprint": -16}.get(gait, -8)
        prev_head = None
        for k, (u, d) in enumerate(zip(us, dist)):
            t = t0 + u * (t1 - t0)
            i = min(len(seg) - 1, int(np.searchsorted(cum, d, side="right") - 1))
            i = max(0, i)
            fr = (d - cum[i]) / seg[i] if seg[i] > 0 else 0
            x, y = P[i] + (P[i + 1] - P[i]) * fr
            dx, dy = P[i + 1] - P[i]
            head = math.degrees(math.atan2(dy, dx)) - 90 if face is None else face(t)
            if prev_head is not None:
                while head - prev_head > 180:
                    head -= 360
                while head - prev_head < -180:
                    head += 360
            prev_head = head
            dz = dz_fn(t) if dz_fn else 0.0
            self.place(t, x, y, head, dz=dz, interp="LINEAR")
            # limb swing from distance travelled (fades in/out with speed)
            ph = d / stride * 2 * math.pi
            vel = sp[k] / max(1e-6, sp.max())
            a = amp * min(1.0, vel * 1.4)
            s = math.sin(ph)
            bob = abs(math.cos(ph)) * 0.06 * min(1.0, vel * 1.4) if gait != "walk" else 0.0
            p = dict(leg_r=(a * s, 0, 0), leg_l=(-a * s, 0, 0), hips_loc=(0, bob - 0.02 * vel, 0))
            if upper:
                p.update(arm_r=(-a * 0.85 * s, 0, 4), arm_l=(a * 0.85 * s, 0, -4), body=(lean * vel, -4 * s * vel, 0),
                         head=(-lean * vel * 0.7, 0, 0))
            self.pose(t, interp="LINEAR", **p)

    def jump(self, t0, t1, a, b, height, heading, flip=0.0, n=None):
        """Ballistic hop from a=(x,y) to b=(x,y). flip: degrees of forward somersault over the jump."""
        n = n or max(3, int((t1 - t0) * FPS / 2))
        za = self.ground(*a)
        zb = self.ground(*b)
        for k in range(n + 1):
            u = k / n
            t = t0 + u * (t1 - t0)
            x = a[0] + (b[0] - a[0]) * u
            y = a[1] + (b[1] - a[1]) * u
            z = za + (zb - za) * u + 4 * height * u * (1 - u)
            self.place_xyz(t, x, y, z, heading, interp="LINEAR")
            if flip:
                K.key(self.arm, "rotation_euler", 0, F(t, self.warp), math.radians(-flip * u), "LINEAR")


def heading_to(a, b):
    return math.degrees(math.atan2(b[1] - a[1], b[0] - a[0])) - 90


def ease(u):
    return u * u * (3 - 2 * u)
