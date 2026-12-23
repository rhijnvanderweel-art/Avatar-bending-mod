#!/usr/bin/env python3
"""
Offline preview of bending animations: draws the Minecraft player model in the poses an animation JSON produces, with
the same pivots, rotation order (Z * Y * X) and blending as the game's pose layer (client/anim/PoseLayer.java), so
keyframes can be checked without starting the game.

    python3 tools/pose_preview.py earth/stone_fists_combo_1 [more ids ...] [--times 0,2,4,6] [--out preview.png]
        [--base earth/stone_fists_loop] [--blade] [--views front,front-left,right] [--size 220]
    python3 tools/pose_preview.py --skin path/to/skin.png[,more.png] [--slim] [--views front,back,...] [--size 400]
        [animation id --times 4]

With --skin the model is drawn textured with that 64x64 player skin (both layers, the outer one inflated like the
game's), standing or in the pose of the given animation; --slim uses the 3-pixel arm model.

Each row is one moment of the animation; the columns show the model from the front, the front-right, its right side
and from above (--views picks others: front-left, left, back). With --base, the animation is drawn over that (looping)
animation, like an overlay over a guard. --blade draws the Fire Daggers blades in the fists the way the game's
DaggerVisuals places them, pointing where the animation's blade tracks say (automatic for fire/fire_daggers_*).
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

# Fire Daggers blade (decision 125): placed the way client/render/DaggerVisuals.place does it (keep in sync). Where it
# points comes from the animation's blade tracks ("right_blade" / "left_blade": rot = [swing, plane, roll] degrees,
# pos = [stretch, flare, 0]); with no track it rests trailing back along the outside of the forearm.
BLADE_REST = ([152.0, 62.0, 0.0], [0.0, 0.0, 0.0])
BLADE_LEN = 0.85 * 16  # abilities.fire.fire_daggers.bladeLength, in pixels
BLADE_COL = (255, 170, 30)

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
            w = EASE[b.get("ease", "ease_in_out_sine")]((t - a["t"]) / span)  # the game's default (AnimationDef)
            ra, pa = rp(a)
            rb, pb = rp(b)
            return [ra[i] + (rb[i] - ra[i]) * w for i in range(3)], [pa[i] + (pb[i] - pa[i]) * w for i in range(3)]
    return rp(keys[-1])


def clamp(bone: str, r):
    r = list(r)
    if bone in ("right_arm", "left_arm"):
        r[0] = max(-200.0, min(100.0, r[0]))  # animation.maxArmPitchDegrees = 200 (see the config)
    elif bone == "body":
        r[1] = max(-75.0, min(75.0, r[1]))  # animation.maxBodyYawDegrees = 75
    return r


def over_hips(anim: dict) -> bool:
    """Whether its torso bends at the hips (AnimationDef.overHips): unless the animation places the legs itself."""
    return anim.get("over_hips", not any(abs(v) > 0.01 for leg in ("right_leg", "left_leg") for k in anim.get("bones", {}).get(leg, []) for v in k.get("pos", ())))


def pose_of(layers: list[tuple[dict, float]]) -> tuple[dict, bool]:
    """Pose from (animation, time) layers, lowest first (like the pose layer's channels)."""
    pose = {}
    attach = False
    for anim, t in layers:
        for bone in anim.get("bones", {}):
            s = sample(anim, bone, t)
            if s:
                pose[bone] = (clamp(bone, s[0]), s[1])
                if bone == "body":
                    pose["bend"] = over_hips(anim)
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


def blade_local(right: bool, track=None):
    """Corners of the blade's boxes in the arm's own frame (pixels from the arm's pivot): a tapering, curved strip."""
    rot, pos = track or BLADE_REST
    o = -1.0 if right else 1.0
    phi, psi, roll = (math.radians(a) for a in rot)
    side = [o * math.sin(psi), 0.0, math.cos(psi)]
    d = [side[0] * math.sin(phi), math.cos(phi), side[2] * math.sin(phi)]
    back = [-side[0] * math.cos(phi), math.sin(phi), -side[2] * math.cos(phi)]
    if roll:
        # Rodrigues: back turns about d (they are perpendicular)
        cr = [d[1] * back[2] - d[2] * back[1], d[2] * back[0] - d[0] * back[2], d[0] * back[1] - d[1] * back[0]]
        back = [back[i] * math.cos(roll) + cr[i] * math.sin(roll) for i in range(3)]
    thin = [back[1] * d[2] - back[2] * d[1], back[2] * d[0] - back[0] * d[2], back[0] * d[1] - back[1] * d[0]]
    w = max(0.0, min(1.0, (rot[0] - 30.0) / 80.0))
    w = w * w * (3 - 2 * w)
    origin = [o + side[0] * 2.3 * w, 10.0 - 0.9 * w, side[2] * 2.3 * w]
    length = BLADE_LEN * (1 + pos[0])
    boxes = []
    segs = 6
    for i in range(segs):
        corners = []
        for dz in (0, 1):
            t = (i + dz) / segs
            half = max(0.25, (0.5 + 2.0 * min(1.0, t * 4)) * (1 - t) ** 0.8)  # half the breadth here, pixels
            cy = 0.15 * t ** 1.8 * length  # the sabre's curve towards its back
            for dx in (-0.6, 0.6):
                for dy in (-half, half):
                    corners.append([origin[k] + thin[k] * dx + back[k] * (cy + dy) + d[k] * t * length for k in range(3)])
        # the order model_boxes' faces expect: x, then y, then z varying fastest last
        c = corners
        boxes.append([c[0], c[4], c[1], c[5], c[2], c[6], c[3], c[7]])
    return boxes


def placers(pose: dict, attach: bool, part_defs=None):
    """{part: (place(v) mapping a point of the part's own frame to model space, origin, size, colour)} after the pose
    (and the shoulder attachment)."""
    parts = {}
    for name, (pivot, origin, size, col) in (part_defs or PARTS).items():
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
    if pose.get("bend"):
        # the torso turns about its lower end: it takes the head and the arms along (PoseLayer.bendAtHips)
        b = parts["body"][1]
        hip = app(rot_zyx(b[2], b[1], b[0]), [0, 12, 0])
        for name in ("head", "body", "right_arm", "left_arm"):
            parts[name][2] = [parts[name][2][i] + (0, 12, 0)[i] - hip[i] for i in range(3)]
    root_rot, root_pos = pose.get("root", ([0, 0, 0], [0, 0, 0]))
    rr = rot_zyx(*[math.radians(a) for a in reversed(root_rot)])

    def make(pivot, rot, pos):
        m = rot_zyx(rot[2], rot[1], rot[0])

        def place(v):
            w = app(m, v)
            w = [w[i] + pivot[i] + pos[i] for i in range(3)]
            w = app(rr, w)
            return [w[i] + root_pos[i] for i in range(3)]
        return place

    return {name: (make(pivot, rot, pos), origin, size, col) for name, (pivot, rot, pos, origin, size, col) in parts.items()}


def model_boxes(pose: dict, attach: bool, blade: bool = False):
    """Each part as (8 corners in model space, colour), after the pose (and the shoulder attachment)."""
    out = []
    for name, (place, origin, size, col) in placers(pose, attach).items():
        corners = []
        for dx in (0, 1):
            for dy in (0, 1):
                for dz in (0, 1):
                    corners.append(place([origin[0] + dx * size[0], origin[1] + dy * size[1], origin[2] + dz * size[2]]))
        out.append((name, corners, col))
        if blade and name in ("right_arm", "left_arm"):
            for box in blade_local(name == "right_arm", pose.get("right_blade" if name == "right_arm" else "left_blade")):
                out.append((name + "_blade", [place(v) for v in box], BLADE_COL))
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


# ---------------------------------------------------------------- textured skins (--skin)
# Where each part's two layers sit in a 64x64 player skin and how far the outer layer is inflated (PlayerModel).
SKIN_UV = {
    "head": ((0, 0), (32, 0), 0.5),
    "body": ((16, 16), (16, 32), 0.25),
    "right_arm": ((40, 16), (40, 32), 0.25),
    "left_arm": ((32, 48), (48, 48), 0.25),
    "right_leg": ((0, 16), (0, 32), 0.25),
    "left_leg": ((16, 48), (0, 48), 0.25),
}
# the slim (3-pixel arm) player model
SLIM_ARMS = {"right_arm": ((-5, 2.5, 0), (-2, -2, -2), (3, 12, 4)), "left_arm": ((5, 2.5, 0), (-1, -2, -2), (3, 12, 4))}


def skin_faces(origin, size, g, u, v):
    """The six faces of a skin cube as (outward normal, [(corner, uv)] * 4), with the UVs ModelPart.Cube gives them
    (corners in order, so corner 0 -> 1 and 0 -> 3 are the two edges)."""
    x0, y0, z0 = origin[0] - g, origin[1] - g, origin[2] - g
    w, h, d = size
    x1, y1, z1 = origin[0] + w + g, origin[1] + h + g, origin[2] + d + g
    f4, f5, f6, f7, f8, f9 = u, u + d, u + d + w, u + d + w + w, u + d + w + d, u + d + w + d + w
    f10, f11, f12 = v, v + d, v + d + h
    return [
        ((0, -1, 0), [((x1, y0, z1), (f6, f10)), ((x0, y0, z1), (f5, f10)), ((x0, y0, z0), (f5, f11)), ((x1, y0, z0), (f6, f11))]),
        ((0, 1, 0), [((x1, y1, z0), (f7, f11)), ((x0, y1, z0), (f6, f11)), ((x0, y1, z1), (f6, f10)), ((x1, y1, z1), (f7, f10))]),
        ((-1, 0, 0), [((x0, y0, z0), (f5, f11)), ((x0, y0, z1), (f4, f11)), ((x0, y1, z1), (f4, f12)), ((x0, y1, z0), (f5, f12))]),
        ((0, 0, -1), [((x1, y0, z0), (f6, f11)), ((x0, y0, z0), (f5, f11)), ((x0, y1, z0), (f5, f12)), ((x1, y1, z0), (f6, f12))]),
        ((1, 0, 0), [((x1, y0, z1), (f8, f11)), ((x1, y0, z0), (f6, f11)), ((x1, y1, z0), (f6, f12)), ((x1, y1, z1), (f8, f12))]),
        ((0, 0, 1), [((x0, y0, z1), (f9, f11)), ((x1, y0, z1), (f8, f11)), ((x1, y1, z1), (f8, f12)), ((x0, y1, z1), (f9, f12))]),
    ]


def render_skin(skin: Image.Image, pose: dict, attach: bool, slim: bool, view_yaw: float, view_pitch: float,
                size=220, bg=(214, 222, 226)) -> Image.Image:
    """The player model with the skin on it (both layers, z-buffered, entity-style lighting), orthographic camera."""
    import numpy as np
    tex = np.asarray(skin.convert("RGBA")).astype(np.float32)
    defs = dict(PARTS)
    if slim:
        for name, (pivot, origin, sz) in SLIM_ARMS.items():
            defs[name] = (pivot, origin, sz, defs[name][3])
    scale = size / 38.0
    cy, sy = math.cos(math.radians(view_yaw)), math.sin(math.radians(view_yaw))
    cp, sp = math.cos(math.radians(view_pitch)), math.sin(math.radians(view_pitch))

    def cam(v):
        x, y, z = v[0], v[1] - 8, v[2]
        x, z = x * cy - z * sy, x * sy + z * cy
        y, z = y * cp - z * sp, y * sp + z * cp
        return x, y, z

    def project(v):
        x, y, z = cam(v)
        return size / 2 + x * scale, size / 2 + y * scale, z

    # two diffuse lights like the game's entity lighting (model space: y down, -z forward)
    lights = [(0.2, -1.0, -0.7), (-0.2, -1.0, 0.7)]
    lights = [tuple(c / math.sqrt(sum(k * k for k in l)) for c in l) for l in lights]
    zbuf = np.full((size, size), np.inf, dtype=np.float32)
    out = np.zeros((size, size, 3), dtype=np.float32)
    out[:, :] = bg
    for name, (place, origin, sz, _) in placers(pose, attach, defs).items():
        (bu, bv), (ou, ov), g = SKIN_UV[name]
        for (u, v), infl in (((bu, bv), 0.0), ((ou, ov), g)):
            for normal, corners in skin_faces(origin, sz, infl, u, v):
                pts = [place(c) for c, _ in corners]
                centre = [sum(p[i] for p in pts) / 4 for i in range(3)]
                tip = [centre[i] + normal[i] for i in range(3)]
                # the normal in model space (place() is rigid, so moving the centre by the normal works)
                local_c = [sum(c[i] for c, _ in corners) / 4 for i in range(3)]
                n_model = [a - b for a, b in zip(place([local_c[i] + normal[i] for i in range(3)]), place(local_c))]
                if cam([centre[i] + n_model[i] for i in range(3)])[2] - cam(centre)[2] >= -1e-6:
                    continue  # faces away from the camera
                light = 0.4 + 0.6 * sum(max(0.0, sum(n_model[i] * l[i] for i in range(3))) for l in lights)
                light = min(1.0, light)
                a, b, d = project(pts[0]), project(pts[1]), project(pts[3])
                e1, e2 = (b[0] - a[0], b[1] - a[1]), (d[0] - a[0], d[1] - a[1])
                det = e1[0] * e2[1] - e1[1] * e2[0]
                if abs(det) < 1e-6:
                    continue
                ps = [project(p) for p in pts]
                xa = max(0, int(math.floor(min(p[0] for p in ps))))
                xb = min(size, int(math.ceil(max(p[0] for p in ps))) + 1)
                ya = max(0, int(math.floor(min(p[1] for p in ps))))
                yb = min(size, int(math.ceil(max(p[1] for p in ps))) + 1)
                if xa >= xb or ya >= yb:
                    continue
                gx, gy = np.meshgrid(np.arange(xa, xb) + 0.5, np.arange(ya, yb) + 0.5)
                rx, ry = gx - a[0], gy - a[1]
                s = (rx * e2[1] - ry * e2[0]) / det
                t = (e1[0] * ry - e1[1] * rx) / det
                inside = (s >= 0) & (s < 1) & (t >= 0) & (t < 1)
                if not inside.any():
                    continue
                uv0, uv1, uv3 = corners[0][1], corners[1][1], corners[3][1]
                tu = uv0[0] + s * (uv1[0] - uv0[0]) + t * (uv3[0] - uv0[0])
                tv = uv0[1] + s * (uv1[1] - uv0[1]) + t * (uv3[1] - uv0[1])
                umin, umax = min(uv0[0], uv1[0], uv3[0]), max(uv0[0], uv1[0], uv3[0])
                vmin, vmax = min(uv0[1], uv1[1], uv3[1]), max(uv0[1], uv1[1], uv3[1])
                iu = np.clip(np.floor(tu), umin, umax - 1).astype(int)
                iv = np.clip(np.floor(tv), vmin, vmax - 1).astype(int)
                texel = tex[iv, iu]
                depth = a[2] + s * (b[2] - a[2]) + t * (d[2] - a[2])
                sub = zbuf[ya:yb, xa:xb]
                m = inside & (texel[..., 3] > 0) & (depth < sub)
                sub[m] = depth[m]
                region = out[ya:yb, xa:xb]
                region[m] = texel[..., :3][m] * light
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGB")


VIEWS = [("front", 0, 8), ("front-right", 40, 12), ("right side", 90, 6), ("above", 0, 70)]
EXTRA_VIEWS = {"front-left": ("front-left", -40, 12), "left": ("left side", -90, 6), "back": ("back", 180, 8),
               "back-right": ("back-right", 140, 10), "back-left": ("back-left", -140, 10),
               "below": ("below", 0, -35), "high": ("from above", 30, 45),
               "front": VIEWS[0], "front-right": VIEWS[1], "right": VIEWS[2], "above": VIEWS[3]}
SKIN_VIEWS = ["front", "front-right", "right", "back-right", "back", "left", "front-left"]


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("ids", nargs="*")
    ap.add_argument("--times", default="")
    ap.add_argument("--base", default="")
    ap.add_argument("--out", default="")
    ap.add_argument("--blade", action="store_true")
    ap.add_argument("--views", default="")
    ap.add_argument("--size", type=int, default=220)
    ap.add_argument("--skin", default="", help="skin PNG(s), comma separated: draw the textured model, one row per "
                                               "skin (in the pose of the first animation id at --times, else standing)")
    ap.add_argument("--slim", action="store_true", help="with --skin: the slim model (3-pixel arms)")
    args = ap.parse_args()
    if not args.ids and not args.skin:
        ap.error("give animation ids and/or --skin")
    if args.skin:
        views = [EXTRA_VIEWS[v] for v in (args.views.split(",") if args.views else SKIN_VIEWS)]
        pose, attach = {}, False
        if args.ids:
            t = float(args.times.split(",")[0]) if args.times else 0.0
            base = load(args.base) if args.base else None
            pose, attach = pose_of(([(base, t)] if base else []) + [(load(args.ids[0]), t)])
        rows = []
        for path in args.skin.split(","):
            skin = Image.open(path)
            rows.append((Path(path).name + (" (slim)" if args.slim else ""),
                         [render_skin(skin, pose, attach, args.slim, yaw, pitch, args.size) for _, yaw, pitch in views]))
        args.ids = []
    else:
        views = [EXTRA_VIEWS[v] for v in args.views.split(",")] if args.views else VIEWS
        rows = []
    for anim_id in args.ids:
        anim = load(anim_id)
        base = load(args.base) if args.base else None
        length = anim.get("length", 20)
        times = [float(x) for x in args.times.split(",")] if args.times else [round(length * k / 5, 1) for k in range(6)]
        for t in times:
            layers = ([(base, t)] if base else []) + [(anim, t)]
            pose, attach = pose_of(layers)
            blade = args.blade or "fire_daggers" in anim_id
            boxes = model_boxes(pose, attach or bool(base and base.get("attach_arms")), blade)
            rows.append((f"{anim_id} t={t}", [render(boxes, yaw, pitch, args.size, args.size * 5.2 / 220) for _, yaw, pitch in views]))
    w, h = args.size, args.size
    sheet = Image.new("RGB", (w * len(views), (h + 14) * len(rows) + 14), (255, 255, 255))
    d = ImageDraw.Draw(sheet)
    for i, (name, _, _) in enumerate(views):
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
