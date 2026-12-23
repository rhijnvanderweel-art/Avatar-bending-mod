"""The tool the element moves are choreographed with (decision 139): a move is written as a few key poses in plain terms (where
the hands go, where the feet stand, how the torso leans and twists), and this turns it into a bending_animation file.

Everything is said from the bender's own side, in model pixels (16 to a block): x to their right, y up, z ahead.

* Hands are given as places: relative to the neck, so (3, -3, 11) is a fist straight ahead at chest height. The player's
  arm has no elbow, so the arm points at the place and the shoulder slides up to a few pixels to reach it.
* Feet are given as places on the ground, relative to where the bender stands (x, z), or in the air (x, y, z). The hips are
  put between the feet that stand (``pel`` moves them) as high as the straight legs reach, so a wide stance is a low one and
  no foot floats or sinks. A foot that goes to another place is lifted on the way.
* ``lean`` ahead, ``tilt`` to the right and ``twist`` to the right (the right shoulder goes back) turn the torso over the hips.
* ``head`` = (down, right, tilt) comes on top of where the bender looks. ``turn`` spins the whole body, ``hop`` lifts it.

A body does not arrive everywhere at once: the feet and hips lead, the torso follows, the arms come last (``LEAD``). The
curves between the poses are baked into keys, as few as still follow them closely.
"""
import json
import math
from pathlib import Path

import numpy as np

ANIMS = Path(__file__).resolve().parent.parent / "src/main/resources/data/avatarbending/bending_animation"
LEG, REACH = 12.0, 10.0
#: How far a shoulder slides back or ahead so that the hand gets where it should.
SLIDE = (-3.0, 3.2)
#: How many ticks before the arms each part of the body gets there.
LEAD = {"feet": 0.7, "hips": 0.7, "torso": 0.45, "arms": 0.0, "head": -0.2}
#: Standing at ease: what a pose does not say is taken from the one before, at first from this one.
EASE_POSE = {
    "fr": (1.9, 0.0, 0.0), "fl": (-1.9, 0.0, 0.0), "pel": (0.0, 0.0), "drop": 0.0, "lean": 0.0, "tilt": 0.0, "twist": 0.0,
    "ra": (5.6, -12.0, 0.6), "la": (-5.6, -12.0, 0.6), "head": (0.0, 0.0, 0.0), "turn": 0.0, "hop": 0.0,
}


# ------------------------------------------------------------------ turns (the model's own axes: x left, y down, z back)

def rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def zyx(x, y, z):
    return rz(z) @ ry(y) @ rx(x)


def angles(m):
    """The x, y and z turns (radians) of a rotation as a model part has them."""
    y = math.asin(max(-1.0, min(1.0, -m[2, 0])))
    if abs(m[2, 0]) > 0.99999:
        return 0.0 if m[2, 0] > 0 else 0.0, y, math.atan2(-m[0, 1], m[1, 1])
    return math.atan2(m[2, 1], m[2, 2]), y, math.atan2(m[1, 0], m[0, 0])


def pointing(d, roll=0.0):
    """The turn that swings a hanging limb (0, 1, 0) straight to direction ``d``, rolled about its own length."""
    d = d / np.linalg.norm(d)
    c = d[1]
    if c < -0.9999:
        m = rx(-math.pi)
    else:
        v = np.array([d[2], 0.0, -d[0]])  # (0,1,0) x d
        k = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
        m = np.eye(3) + k + k @ k / (1 + c)
    return m @ ry(roll)


def carried(m, d):
    """A limb's turn ``m`` swung on by the shortest way until it points to ``d``."""
    a, b = m[:, 1], d / np.linalg.norm(d)
    v, c = np.cross(a, b), float(a @ b)
    if c < -0.9999:
        return pointing(b)
    k = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return (np.eye(3) + k + k @ k / (1 + c)) @ m


def rolled(m, d):
    """How far a limb's turn is rolled about its own length from the plain swing to ``d`` (radians)."""
    q = pointing(d).T @ m
    return math.atan2(q[0, 2], q[0, 0])


#: The turns the pose layer takes: an arm's pitch is held between these (animation.maxArmPitchDegrees), the rest is any half turn.
PITCH = (math.radians(-196), math.radians(96))
HALF = math.radians(184)


def near(a, before, arm, yaw=0.0):
    """The same turn as ``a`` (x, y, z) in the numbers closest to the ones before that the pose layer takes; ``yaw`` is what the
    torso adds to y. Also whether they jump, so the two are not to be drawn as a movement."""
    best = None
    low, high = PITCH if arm else (-HALF, HALF)
    for alt in (a, (a[0] + math.pi, math.pi - a[1], a[2] + math.pi)):
        alt = (alt[0], alt[1] - yaw, alt[2])
        for kx in (-1, 0, 1):
            x = math.remainder(alt[0], 2 * math.pi) + 2 * math.pi * kx
            if not low <= x <= high:
                continue
            for ky in (-1, 0, 1):
                y = math.remainder(alt[1], 2 * math.pi) + 2 * math.pi * ky
                for kz in (-1, 0, 1):
                    z = math.remainder(alt[2], 2 * math.pi) + 2 * math.pi * kz
                    if abs(y) > HALF or abs(z) > HALF:
                        continue
                    cost = abs(x - before[0]) + abs(y - before[1]) + abs(z - before[2])
                    if best is None or cost < best[0] - 1e-9:
                        best = (cost, (x, y, z))
    return best[1], max(abs(v - b) for v, b in zip(best[1], before)) > math.radians(75)


def model(v):
    """From the bender's own side to the model's axes."""
    return np.array([-v[0], -v[1], -v[2]], float)


# ------------------------------------------------------------------ curves

def ease(name, u):
    if name == "lin":
        return u
    if name == "soft":
        return u * u * (3 - 2 * u)
    if name == "in":  # gathers speed: a blow
        return u ** 2.6
    if name == "snap":  # hangs back, then all at once
        return u ** 4
    if name == "out":  # brakes: settling
        return 1 - (1 - u) ** 2.4
    if name == "over":  # shoots past and comes back
        c = 1.9
        return 1 + (c + 1) * (u - 1) ** 3 + c * (u - 1) ** 2
    raise ValueError(name)


class Track:
    """One quantity over time: keys (t, value, how it arrives there), ``flow`` meaning a smooth curve through the keys."""

    def __init__(self, keys, loop=None, sphere=False):
        self.k, self.loop, self.sphere = keys, loop, sphere

    def at(self, t):
        k = self.k
        if len(k) == 1:
            return k[0][1].copy()
        if self.loop:
            t = (t - k[0][0]) % self.loop + k[0][0]
        if t <= k[0][0]:
            return k[0][1].copy()
        if t >= k[-1][0]:
            return k[-1][1].copy()
        i = next(i for i in range(1, len(k)) if t <= k[i][0])
        (ta, a, _), (tb, b, how) = k[i - 1], k[i]
        u = (t - ta) / max(1e-6, tb - ta)
        if how != "flow":
            s = ease(how, u)
            return self.unit(a, b, s)
        # a cubic curve; at an end or beside an eased stretch it starts and stops from rest
        va, vb = self.speed(i - 1), self.speed(i)
        h = tb - ta
        u2, u3 = u * u, u * u * u
        v = (2 * u3 - 3 * u2 + 1) * a + (u3 - 2 * u2 + u) * h * va + (-2 * u3 + 3 * u2) * b + (u3 - u2) * h * vb
        return v / np.linalg.norm(v) if self.sphere else v

    def step(self, t):
        """How far a foot is lifted on its way from one place on the ground to the next (px)."""
        k = self.k
        if self.loop:
            t = (t - k[0][0]) % self.loop + k[0][0]
        for (ta, a, _), (tb, b, _) in zip(k, k[1:]):
            far = float(np.linalg.norm(b - a))
            if ta < t < tb and far > 1.4 and max(a[1], b[1]) <= 0.3:
                s = max(0.0, min(1.0, float((self.at(t) - a) @ (b - a)) / far ** 2))
                return min(1.9, 0.42 * far) * math.sin(math.pi * s)
        return 0.0

    def unit(self, a, b, s):
        if not self.sphere:
            return a + (b - a) * s
        dot = max(-1.0, min(1.0, float(a @ b)))
        w = math.acos(dot)
        if w < 1e-4:
            return b.copy()
        return (a * math.sin((1 - s) * w) + b * math.sin(s * w)) / math.sin(w)

    def speed(self, i):
        k, n = self.k, len(self.k)
        if self.loop and i in (0, n - 1):
            before, after = (k[-2][0] - self.loop, k[-2][1]), (k[1][0], k[1][1])
            if i == n - 1:
                before, after = (k[-2][0], k[-2][1]), (k[1][0] + self.loop, k[1][1])
            return (after[1] - before[1]) / (after[0] - before[0])
        if i in (0, n - 1) or k[i][2] != "flow" or k[i + 1][2] != "flow":
            return np.zeros_like(k[i][1])
        return (k[i + 1][1] - k[i - 1][1]) / (k[i + 1][0] - k[i - 1][0])


# ------------------------------------------------------------------ a pose worked out

def three(f):
    return (f[0], 0.0, f[1]) if len(f) == 2 else tuple(float(v) for v in f)


def between(p):
    """The middle of the feet that stand on the ground (x, z)."""
    on = [f for f in (three(p["fr"]), three(p["fl"])) if f[1] <= 0.3]
    return [sum(f[i] for f in on) / len(on) for i in (0, 2)] if on else [0.0, 0.0]


def hips(fr, fl, pel, drop, yaw):
    """Where the middle of the hips is: over the feet, as high as the legs on the ground reach."""
    px, pz = pel
    c, s = math.cos(yaw), math.sin(yaw)
    highs = []
    for f, side in ((fr, 1.9), (fl, -1.9)):
        if f[1] > 0.3:
            continue
        # the hip of a body turned to the right goes back on the right
        dx, dz = f[0] - (px + side * c), f[2] - (pz - side * s)
        highs.append(math.sqrt(max(16.0, LEG * LEG - dx * dx - dz * dz)) + f[1])
    if not highs:
        return LEG - drop
    low, high = min(highs), max(highs)
    return low + 0.3 * (high - low) - drop


def work_out(v):
    """All parts' turns (as matrices) and shifts for one moment's values."""
    lean, tilt, twist = (math.radians(a) for a in v["torso"])
    body = zyx(lean, twist, -tilt)
    fr, fl = v["fr"], v["fl"]
    px, pz, drop = v["hips"][0], v["hips"][1], v["hips"][2]
    h = hips(fr, fl, (px, pz), drop, twist)
    out = {"root": (ry(math.radians(v["turn"][0])), np.array([-px, LEG - h - v["turn"][1], -pz])), "body": (body, np.zeros(3))}
    for name, f, side in (("right_leg", fr, 1.9), ("left_leg", fl, -1.9)):
        hip = np.array([side * math.cos(twist), 0.0, -side * math.sin(twist)])
        d = np.array([f[0] - px, f[1] - h, f[2] - pz]) - hip
        out[name] = (pointing(model(d), 0.6 * twist), model(hip) - model((side, 0, 0)) - np.array([0, v[name], 0]))
    for name in ("right_arm", "left_arm"):
        out[name] = (v[name][:3], v[name][:3] * v[name][3])
    out["head"] = tuple(v["head"])
    return out


def shoulder(torso, side):
    lean, tilt, twist = (math.radians(a) for a in torso)
    return zyx(lean, twist, -tilt) @ np.array([-5.0 * side, 2.0, 0.0])


# ------------------------------------------------------------------ writing a move

PARTS = ("root", "body", "right_arm", "left_arm", "right_leg", "left_leg")


def move(name, says, length, poses, layer="upper", stance=True, blend=(3, 4), loop=False, hold=False, events=None, cues=None,
         lead=None, legs=True, head=False, turn=False, aim=None, extra=None, tight=1.0, longer=False):
    """Writes ``<name>.json``: ``poses`` are (tick, how it is reached, {what changes}). ``legs=False`` leaves the legs alone,
    ``stance=False`` makes them pose even while the bender walks or flies, ``aim`` is how far the arms follow the look (a
    weight or [tick, weight] pairs)."""
    lead = {**LEAD, **(lead or {})}
    full, now = [], dict(EASE_POSE)
    for t, how, change in poses:
        unknown = set(change) - set(EASE_POSE) - {"rr", "lr"}
        if unknown:
            raise ValueError(f"{name}: {unknown}")
        now = {**now, **change}
        full.append((float(t), how, now))
    if loop:
        if full[0][0] != 0 or full[-1][0] != length:
            raise ValueError(f"{name}: a loop goes from 0 to its length")
        full[-1] = (full[-1][0], full[-1][1], full[0][2])

    def track(part, value, sphere=False):
        keys = []
        for t, how, p in full:
            at = t if loop or t in (0.0, float(length)) else max(0.0, t - lead[part])
            keys.append((at, np.array(value(p), float), how))
        # a loop's parts run ahead of each other all the same: its curve is shifted when it is read
        return Track(keys, float(length) if loop else None, sphere)

    def arm(p, side):
        to = p["ra" if side > 0 else "la"]
        d = model(to) - shoulder((p["lean"], p["tilt"], p["twist"]), side)
        n = float(np.linalg.norm(d))
        return d / n, max(SLIDE[0], min(SLIDE[1], n - REACH))

    tracks = {
        "fr": track("feet", lambda p: three(p["fr"])), "fl": track("feet", lambda p: three(p["fl"])),
        "hips": track("hips", lambda p: (p["pel"][0] + between(p)[0], p["pel"][1] + between(p)[1], p["drop"])),
        "torso": track("torso", lambda p: (p["lean"], p["tilt"], p["twist"])),
        "turn": track("hips", lambda p: (p["turn"], p["hop"])), "head": track("head", lambda p: p["head"]),
    }
    for part, side in (("right_arm", 1.0), ("left_arm", -1.0)):
        tracks[part] = track("arms", lambda p, s=side: arm(p, s)[0], True)
        tracks[part + "_slide"] = track("arms", lambda p, s=side: (arm(p, s)[1],))
        tracks[part + "_roll"] = track("arms", lambda p, s=side: (math.radians(p.get("rr" if s > 0 else "lr", 0.0)),))
    group = {"fr": "feet", "fl": "feet", "hips": "hips", "torso": "torso", "turn": "hips", "head": "head"}

    def values(t):
        v = {}
        for k, tr in tracks.items():
            v[k] = tr.at(t + lead[group.get(k, "arms")] if loop else t)
        for part in ("right_arm", "left_arm"):
            v[part] = np.append(v[part], v.pop(part + "_slide"))
        for foot, leg in (("fr", "right_leg"), ("fl", "left_leg")):
            v[leg] = tracks[foot].step(t + lead["feet"] if loop else t)
        return v

    # bake finely, then keep the keys that matter
    step = 0.25
    n = int(round(length / step))
    times = [i * step for i in range(n + 1)]
    moments = [work_out(values(t)) for t in times]
    # an arm keeps its roll while it swings, so it never spins about itself when it passes straight up
    arms = {}
    for p in ("right_arm", "left_arm"):
        m, turns = pointing(moments[0][p][0]), []
        for _ in range(2 if loop else 1):
            turns = []
            for w in moments:
                m = carried(m, w[p][0])
                high = max(0.0, min(1.0, (-w[p][0][1] - 0.3) * 2.5))
                turns.append((m := m @ ry(-0.10 * (1 - high) * rolled(m, w[p][0]))))
        off = rolled(turns[0], moments[0][p][0]) - rolled(turns[-1], moments[-1][p][0]) if loop else 0.0
        arms[p] = [t @ ry(math.remainder(off, 2 * math.pi) * i / n + tracks[p + "_roll"].at(times[i] + lead["arms"] if loop else times[i])[0]) for i, t in enumerate(turns)]
    rows, jumps, before = {p: [] for p in PARTS}, {p: set() for p in PARTS}, {p: (0.0, 0.0, 0.0) for p in PARTS}
    heads = []
    for i, (t, w) in enumerate(zip(times, moments)):
        b = [math.radians(x) for x in tracks["torso"].at(t + lead["torso"] if loop else t)]
        for p in PARTS:
            m, pos = w[p]
            jump = False
            if p == "root":
                a = (0.0, math.remainder(math.radians(tracks["turn"].at(t + lead["hips"] if loop else t)[0]), 2 * math.pi), 0.0)
                jump = abs(a[1] - before[p][1]) > math.pi / 2
            elif p == "body":
                a = (b[0], b[2], -b[1])
            elif p.endswith("arm"):
                a, jump = near(angles(arms[p][i]), before[p], True, b[2])
            else:
                a, jump = near(angles(m), before[p], False)
            if jump and i > 0:
                jumps[p].add(i)
            before[p] = a
            rows[p].append([math.degrees(x) for x in a] + [float(x) for x in pos])
        heads.append(list(w["head"]) + [0.0, 0.0, 0.0])
    # the numbers a move ends with are the plainest for that turn, so what is blended with them next takes the short way
    yaws = [math.radians(tracks["torso"].at(t + lead["torso"] if loop else t)[2]) for t in times]
    for p in ("right_arm", "left_arm", "right_leg", "left_leg"):
        arm_ = p.endswith("arm")
        turn_of = lambda i: angles(arms[p][i] if arm_ else moments[i][p][0])
        back = [None] * len(times)
        now = (0.0, 0.0, 0.0)
        for i in range(len(times) - 1, -1, -1):
            now = near(turn_of(i), now, arm_, yaws[i] if arm_ else 0.0)[0]
            back[i] = [math.degrees(x) for x in now]
        apart = [max(abs(a - b) for a, b in zip(back[i], rows[p][i])) for i in range(len(times))]
        if apart[-1] > 1:
            m = min(range(1, len(times)), key=lambda i: (round(apart[i], 1), -i))
            for i in range(m, len(times)):
                rows[p][i][:3] = back[i]
            jumps[p] = {j for j in jumps[p] if j < m} | {m} | {i for i in range(m + 1, len(times)) if max(abs(a - b) for a, b in zip(back[i], back[i - 1])) > 75}
            if apart[m] < 4:
                jumps[p].discard(m)
    bones = {}
    for p in PARTS:
        if p.endswith("leg") and not legs or p == "root" and not legs and not turn:
            continue
        keep = 2.0 * tight if p.endswith(("arm", "leg")) else 1.2 * tight
        keys = thin(times, rows[p], keep, 0.22 * tight, events or {}, jumps[p])
        if p == "root" and all(abs(v) < 0.05 for _, r, _ in keys for v in r):
            continue
        bones[p] = [written(*k) for k in keys]
    if head:
        bones["head"] = [written(*k) for k in thin(times, heads, 1.5, 1.0, events or {}, set())]
    d = {"_comment": says, "length": length, "layer": layer}
    if loop:
        d["loop"] = True
    if hold:
        d["hold"] = True
    d["blend_in"], d["blend_out"] = blend
    d["attach_arms"] = True
    d["over_hips"] = True
    if stance and legs:
        d["stance"] = True
    if aim:
        d["aim_arms"] = True if aim == 1 else aim
    if head:
        d["additive"] = ["head"]
    if events:
        d["events"] = events
    if cues:
        d["cues"] = cues
    d.update(extra or {})
    d["bones"] = bones
    path = ANIMS / f"{name}.json"
    old = json.loads(path.read_text()) if path.exists() else {}
    if old and old.get("events", {}) != d.get("events", {}):
        raise ValueError(f"{name}: its events were {old.get('events')}, not {d.get('events')}")
    if old and old.get("length") != length and not longer:
        raise ValueError(f"{name}: it was {old.get('length')} ticks long, not {length}")
    for k, v in old.get("cues", {}).items():
        d.setdefault("cues", {}).setdefault(k, v)
    path.write_text(render(d))
    return sum(len(v) for v in bones.values())


def written(t, r, how):
    out = {"t": round(t, 3) if t % 1 else int(t), "rot": [tidy(v) for v in r[:3]]}
    if any(abs(v) >= 0.05 for v in r[3:]):
        out["pos"] = [round(v, 2) + 0.0 for v in r[3:]]
    if t > 0:
        out["ease"] = how
    return out


def tidy(v):
    v = round(v, 1) + 0.0
    return int(v) if v == int(v) else v


def thin(times, rows, turn, shift, events, jumps):
    """The fewest of the keys that keep the straight lines between them within ``turn`` degrees and ``shift`` pixels: (tick,
    values, ease). Where the numbers jump to others for the same turn, a second key right behind the last one takes over."""
    r = np.array(rows)
    cuts = [0] + sorted(jumps) + [len(times)]
    out = []
    for a0, b0 in zip(cuts, cuts[1:]):
        if a0:
            # the turn of the frame before, in the new numbers
            out.append((times[a0 - 1] + 0.001, r[a0], "step"))
        must = {a0, b0 - 1} | {i for e in events.values() if e <= times[-1] for i in [min(range(len(times)), key=lambda j: abs(times[j] - e))] if a0 <= i < b0}
        keep = set(must)

        def split(a, b):
            if b - a < 2:
                return
            u = ((np.array(times[a + 1:b]) - times[a]) / (times[b] - times[a]))[:, None]
            off = np.abs(r[a + 1:b] - (r[a] + (r[b] - r[a]) * u))
            cost = np.maximum(off[:, :3].max(axis=1) / turn, off[:, 3:].max(axis=1) / shift)
            i = int(cost.argmax())
            if cost[i] > 1:
                keep.add(a + 1 + i)
                split(a, a + 1 + i)
                split(a + 1 + i, b)

        order = sorted(must)
        for a, b in zip(order, order[1:]):
            split(a, b)
        out += [(times[i], r[i], "linear") for i in sorted(keep)]
    if len(out) == 2 and np.allclose(out[0][1], out[1][1], atol=0.05):
        out = out[:1]
    return out


def render(d):
    """The file as it is written by hand: one line for every key."""
    lines = ["{"]
    items = [(k, v) for k, v in d.items() if k != "bones"]
    for k, v in items:
        lines.append(f"  {json.dumps(k)}: {json.dumps(v, ensure_ascii=False)},")
    lines.append('  "bones": {')
    bones = list(d["bones"].items())
    for i, (b, keys) in enumerate(bones):
        lines.append(f"    {json.dumps(b)}: [")
        for j, key in enumerate(keys):
            lines.append("      " + json.dumps(key) + ("," if j < len(keys) - 1 else ""))
        lines.append("    ]" + ("," if i < len(bones) - 1 else ""))
    lines += ["  }", "}"]
    return "\n".join(lines) + "\n"


def mirrored(poses):
    """The same poses done with the other side."""
    swap = {"fr": "fl", "fl": "fr", "ra": "la", "la": "ra", "rr": "lr", "lr": "rr"}
    out = []
    for t, how, p in poses:
        q = {}
        for k, v in p.items():
            if k in ("fr", "fl", "ra", "la"):
                v = (-v[0],) + tuple(v[1:])
            elif k == "pel":
                v = (-v[0], v[1])
            elif k in ("tilt", "twist", "turn", "rr", "lr"):
                v = -v
            elif k == "head":
                v = (v[0], -v[1], -v[2])
            q[swap.get(k, k)] = v
        out.append((t, how, q))
    return out
