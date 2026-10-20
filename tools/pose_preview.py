#!/usr/bin/env python3
"""
Offline preview of bending animations: draws the Minecraft player model in the poses an animation JSON produces, with
the same pivots, rotation order (Z * Y * X) and blending as the game's pose layer (client/anim/PoseLayer.java), so
keyframes can be checked without starting the game.

    python3 tools/pose_preview.py earth/stone_fists_combo_1 [more ids ...] [--times 0,2,4,6] [--out preview.png]
        [--base earth/stone_fists_loop]

Each row is one moment of the animation; the columns show the model from the front, the front-right, its right side
and from above. With --base, the animation is drawn over that (looping) animation, like an overlay over a guard.
"""
from __future__ import annotations

import argparse
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ANIMS = ROOT / "src/main/resources/data/avatarbending/bending_animation"

# part: pivot, box origin, box size (model pixels; y down, -z forward, -x = the player's right)
PARTS = {
    "head": ((0, 0, 0), (-4, -8, -4), (8, 8, 8), (226, 186, 150)),
    "body": ((0, 0, 0), (-4, 0, -2), (8, 12, 4), (70, 110, 170)),
    "right_arm": ((-5, 2, 0), (-3, -2, -2), (4, 12, 4), (210, 80, 70)),
    "left_arm": ((5, 2, 0), (-1, -2, -2), (4, 12, 4), (80, 170, 90)),
    "right_leg": ((-1.9, 12, 0), (-2, 0, -2), (4, 12, 4), (60, 60, 120)),
    "left_leg": ((1.9, 12, 0), (-2, 0, -2), (4, 12, 4), (90, 90, 150)),
}

C1 = 1.70158
C3 = C1 + 1
EASE = {
    "linear": lambda x: x,
    "ease_in_sine": lambda x: 1 - math.cos(x * math.pi / 2),
    "ease_out_sine": lambda x: math.sin(x * math.pi / 2),
    "ease_in_out_sine": lambda x: -(math.cos(math.pi * x) - 1) / 2,
    "ease_in_quad": lambda x: x * x,
    "ease_out_quad": lambda x: 1 - (1 - x) ** 2,
    "ease_in_out_quad": lambda x: 2 * x * x if x < 0.5 else 1 - (-2 * x + 2) ** 2 / 2,
    "ease_in_cubic": lambda x: x ** 3,
    "ease_out_cubic": lambda x: 1 - (1 - x) ** 3,
    "ease_in_out_cubic": lambda x: 4 * x ** 3 if x < 0.5 else 1 - (-2 * x + 2) ** 3 / 2,
    "ease_in_quart": lambda x: x ** 4,
    "ease_out_quart": lambda x: 1 - (1 - x) ** 4,
    "ease_in_expo": lambda x: 0 if x == 0 else 2 ** (10 * x - 10),
    "ease_out_expo": lambda x: 1 if x == 1 else 1 - 2 ** (-10 * x),
    "ease_in_back": lambda x: C3 * x ** 3 - C1 * x * x,
    "ease_out_back": lambda x: 1 + C3 * (x - 1) ** 3 + C1 * (x - 1) ** 2,
}


def load(anim_id: str) -> dict:
    return json.loads((ANIMS / f"{anim_id}.json").read_text())


def sample(anim: dict, bone: str, t: float):
    keys = anim.get("bones", {}).get(bone)
    if not keys:
        return None
    length = anim.get("length", 20)
    if anim.get("loop") and length > 0:
        t = t % length

    def rp(k):
        return k.get("rot", [0, 0, 0]), k.get("pos", [0, 0, 0])

    if t <= keys[0]["t"] or len(keys) == 1:
        return rp(keys[0])
    for a, b in zip(keys, keys[1:]):
        if t <= b["t"]:
            span = max(1e-4, b["t"] - a["t"])
            w = EASE[b.get("ease", "linear")]((t - a["t"]) / span)
            ra, pa = rp(a)
            rb, pb = rp(b)
            return [ra[i] + (rb[i] - ra[i]) * w for i in range(3)], [pa[i] + (pb[i] - pa[i]) * w for i in range(3)]
    return rp(keys[-1])


def clamp(bone: str, r):
    r = list(r)
    if bone in ("right_arm", "left_arm"):
        r[0] = max(-200.0, min(100.0, r[0]))  # animation.maxArmPitchDegrees = 200 (see the config)
    elif bone == "body":
        r[1] = max(-60.0, min(60.0, r[1]))
    return r


def pose_of(layers: list[tuple[dict, float]]) -> tuple[dict, bool]:
    """Pose from (animation, time) layers, lowest first (like the pose layer's channels)."""
    pose = {}
    attach = False
    for anim, t in layers:
        for bone in anim.get("bones", {}):
            s = sample(anim, bone, t)
            if s:
                pose[bone] = (clamp(bone, s[0]), s[1])
        attach = attach or anim.get("attach_arms", False)
    return pose, attach


def rot_zyx(z, y, x):
    cz, sz, cy, sy, cx, sx = math.cos(z), math.sin(z), math.cos(y), math.sin(y), math.cos(x), math.sin(x)
    rz = [[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]
    ry = [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]
    rx = [[1, 0, 0], [0, cx, -sx], [0, sx, cx]]
    return mul(mul(rz, ry), rx)


def mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def app(m, v):
    return [sum(m[i][k] * v[k] for k in range(3)) for i in range(3)]


def model_boxes(pose: dict, attach: bool):
    """Each part as (8 corners in model space, colour), after the pose (and the shoulder attachment)."""
    parts = {}
    for name, (pivot, origin, size, col) in PARTS.items():
        rot, pos = pose.get(name, ([0, 0, 0], [0, 0, 0]))
        parts[name] = [list(pivot), [math.radians(a) for a in rot], list(pos), origin, size, col]
    if attach:
        by = parts["body"][1][1]
        parts["right_arm"][0][0] = -math.cos(by) * 5
        parts["right_arm"][0][2] = math.sin(by) * 5
        parts["left_arm"][0][0] = math.cos(by) * 5
        parts["left_arm"][0][2] = -math.sin(by) * 5
        parts["right_arm"][1][1] += by
        parts["left_arm"][1][1] += by
    root_rot, root_pos = pose.get("root", ([0, 0, 0], [0, 0, 0]))
    rr = rot_zyx(*[math.radians(a) for a in reversed(root_rot)])
    out = []
    for name, (pivot, rot, pos, origin, size, col) in parts.items():
        m = rot_zyx(rot[2], rot[1], rot[0])
        corners = []
        for dx in (0, 1):
            for dy in (0, 1):
                for dz in (0, 1):
                    v = [origin[0] + dx * size[0], origin[1] + dy * size[1], origin[2] + dz * size[2]]
                    w = app(m, v)
                    w = [w[i] + pivot[i] + pos[i] for i in range(3)]
                    w = app(rr, w)
                    w = [w[i] + root_pos[i] for i in range(3)]
                    corners.append(w)
        out.append((name, corners, col))
    return out


FACES = [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)]


def render(boxes, view_yaw: float, view_pitch: float, size=220, scale=5.2) -> Image.Image:
    img = Image.new("RGB", (size, size), (238, 238, 232))
    d = ImageDraw.Draw(img)
    # camera: looks at the player's front at yaw 0 (from -z towards +z); world up = -y
    cy, sy = math.cos(math.radians(view_yaw)), math.sin(math.radians(view_yaw))
    cp, sp = math.cos(math.radians(view_pitch)), math.sin(math.radians(view_pitch))

    def project(v):
        x, y, z = v
        x, z = x * cy - z * sy, x * sy + z * cy  # orbit around the vertical axis
        y, z = y * cp - z * sp, y * sp + z * cp  # tilt
        return size / 2 + x * scale, size * 0.22 + (y + 8) * scale * 0.82, z

    # ground line and a forward arrow
    polys = []
    for name, corners, col in boxes:
        pc = [project(c) for c in corners]
        for f in FACES:
            pts = [pc[i] for i in f]
            depth = sum(p[2] for p in pts) / 4
            a, b, c = corners[f[0]], corners[f[1]], corners[f[2]]
            n = [(b[1] - a[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (c[1] - a[1]),
                 (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2]),
                 (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])]
            ln = math.sqrt(sum(k * k for k in n)) or 1
            shade = 0.55 + 0.45 * abs((n[0] * 0.3 - n[1] * 0.8 - n[2] * 0.5) / ln)
            polys.append((depth, [(p[0], p[1]) for p in pts], tuple(int(ch * shade) for ch in col)))
    for _, pts, col in sorted(polys, key=lambda p: -p[0]):
        d.polygon(pts, fill=col, outline=(30, 30, 30))
    return img


VIEWS = [("front", 0, 8), ("front-right", 40, 12), ("right side", 90, 6), ("above", 0, 70)]


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("ids", nargs="+")
    ap.add_argument("--times", default="")
    ap.add_argument("--base", default="")
    ap.add_argument("--out", default="")
    args = ap.parse_args()
    rows = []
    for anim_id in args.ids:
        anim = load(anim_id)
        base = load(args.base) if args.base else None
        length = anim.get("length", 20)
        times = [float(x) for x in args.times.split(",")] if args.times else [round(length * k / 5, 1) for k in range(6)]
        for t in times:
            layers = ([(base, t)] if base else []) + [(anim, t)]
            pose, attach = pose_of(layers)
            boxes = model_boxes(pose, attach or bool(base and base.get("attach_arms")))
            rows.append((f"{anim_id} t={t}", [render(boxes, yaw, pitch) for _, yaw, pitch in VIEWS]))
    w, h = 220, 220
    sheet = Image.new("RGB", (w * len(VIEWS), (h + 14) * len(rows) + 14), (255, 255, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, _, _) in enumerate(VIEWS):
        d.text((i * w + 4, 2), name, fill=(0, 0, 0))
    for r, (label, imgs) in enumerate(rows):
        y = 14 + r * (h + 14)
        d.text((4, y), label, fill=(0, 0, 160))
        for c, im in enumerate(imgs):
            sheet.paste(im, (c * w, y + 12))
    out = Path(args.out) if args.out else Path("pose_preview.png")
    sheet.save(out)
    print(out)


if __name__ == "__main__":
    main()
