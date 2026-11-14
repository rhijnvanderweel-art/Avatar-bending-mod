"""The Avatar State cutscenes and the sanctuary doors' cutscene, staged and shot in Blender (decisions 113, 118).

Each cutscene is a Blender scene at 20 frames per second (one frame per game tick) with stand-ins that move on the
same timing as the game: a blocky avatar (posed roughly like the move's animation), and the tornado, the streams of
air, the summoned comet, the Titan Wall or the Earthen Moon. Every shot is a camera on a rig that tracks a target, keyframed for
position, target, focal length, roll and an extra shake value; timeline markers switch between the shots (the cuts).
A shot can follow the avatar (its rig is parented to the avatar, for when they fly up) or stay where the avatar
stood at the start.

Writes one cutscene/<id>.json per scene (per tick: the camera position and look direction in the avatar's frame, roll,
vertical field of view, shake; plus props such as the comet star, which only the caster's client draws), a .blend per
cutscene in tools/blender/blend/ and a storyboard picture per cutscene (three frames of every shot).
"""
from __future__ import annotations

import math
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bmesh  # noqa: E402
import bpy  # noqa: E402
from mathutils import Vector  # noqa: E402

FPS = 20
# where Comet Fall's comet appears, in the avatar's frame (right, forward, up); config abilities.fire.comet_fall
# spawnSide, spawnAhead, spawnHeight hold the same numbers
COMET_AT = (8, 45, 170)


# ------------------------------------------------------------------ stand-ins

def ground(scene_name: str) -> None:
    grass = abx.material("grass", (0.25, 0.45, 0.17), roughness=0.95)
    abx.box("ground", (1600, 1600, 4), (0, 0, -2), grass)
    rng = random.Random(len(scene_name))
    trunk = abx.material("trunk", (0.33, 0.22, 0.12))
    leaves = abx.material("leaves", (0.14, 0.36, 0.12))
    for i in range(60):
        a = rng.uniform(0, 2 * math.pi)
        d = rng.uniform(18, 260)
        x, y = math.cos(a) * d, math.sin(a) * d
        if abs(x) < 24 and -8 < y < 215:  # keep the wall's footprint and the avatar's spot clear
            continue
        h = rng.uniform(5, 8)
        abx.box(f"trunk{i}", (1, 1, h), (x, y, h / 2), trunk)
        abx.box(f"crown{i}", (5, 5, 4), (x, y, h + 1), leaves)
    rock = abx.material("hill", (0.36, 0.40, 0.30), roughness=1.0)
    for i in range(8):
        a = rng.uniform(0, 2 * math.pi)
        d = rng.uniform(320, 600)
        s = rng.uniform(80, 160)
        abx.box(f"hill{i}", (s, s, s * 0.45), (math.cos(a) * d, math.sin(a) * d, s * 0.1), rock)


class Avatar:
    """A blocky player 1.8 tall at the origin facing +Y, with arms on shoulder pivots and glowing eyes."""

    def __init__(self):
        skin = abx.material("skin", (0.78, 0.58, 0.42))
        robe = abx.material("robe", (0.85, 0.52, 0.12))
        pants = abx.material("pants", (0.75, 0.62, 0.30))
        eyes = abx.material("eyes", (0.55, 0.85, 1.0), emission=12.0)
        self.root = abx.empty("avatar")
        abx.box("leg_r", (0.25, 0.25, 0.75), (0.125, 0, 0.375), pants, self.root)
        abx.box("leg_l", (0.25, 0.25, 0.75), (-0.125, 0, 0.375), pants, self.root)
        abx.box("body", (0.5, 0.25, 0.75), (0, 0, 1.125), robe, self.root)
        abx.box("head", (0.5, 0.5, 0.5), (0, 0, 1.75), skin, self.root)
        abx.box("eye_r", (0.12, 0.02, 0.06), (0.125, 0.255, 1.78), eyes, self.root)
        abx.box("eye_l", (0.12, 0.02, 0.06), (-0.125, 0.255, 1.78), eyes, self.root)
        self.arm_r = abx.empty("shoulder_r", (0.375, 0, 1.375), self.root)
        self.arm_l = abx.empty("shoulder_l", (-0.375, 0, 1.375), self.root)
        abx.box("arm_r", (0.25, 0.25, 0.75), (0.0, 0, -0.25), skin, self.arm_r)
        abx.box("arm_l", (0.25, 0.25, 0.75), (0.0, 0, -0.25), skin, self.arm_l)

    def pose(self, frame: int, right, left) -> None:
        """Arm rotations in degrees (x lifts forward, y swings sideways: negative right arm out)."""
        for arm, rot in ((self.arm_r, right), (self.arm_l, left)):
            arm.rotation_euler = tuple(math.radians(v) for v in rot)
            arm.keyframe_insert("rotation_euler", frame=frame)

    def rise(self, ticks: int, height_at) -> None:
        for f in range(0, ticks + 1, 4):
            self.root.location = (0, 0, height_at(f))
            self.root.keyframe_insert("location", frame=f)
        linear(self.root)


def linear(obj) -> None:
    ad = obj.animation_data
    if ad and ad.action:
        for fc in fcurves(ad.action):
            for kp in fc.keyframe_points:
                kp.interpolation = "LINEAR"


def fcurves(action):
    """F-curves of an action (Blender 4.4+ keeps them in layers and channelbags)."""
    if hasattr(action, "fcurves") and action.fcurves:
        return list(action.fcurves)
    out = []
    for layer in getattr(action, "layers", []):
        for strip in layer.strips:
            for bag in strip.channelbags:
                out.extend(bag.fcurves)
    return out


def lathe(name: str, profile, segments: int = 32, mat=None) -> bpy.types.Object:
    """A surface of revolution about Z through (radius, z) points."""
    bm = bmesh.new()
    rings = []
    for r, z in profile:
        rings.append([bm.verts.new((r * math.cos(2 * math.pi * s / segments), r * math.sin(2 * math.pi * s / segments), z))
                      for s in range(segments)])
    for a, b in zip(rings, rings[1:]):
        for s in range(segments):
            bm.faces.new((a[s], a[(s + 1) % segments], b[(s + 1) % segments], b[s]))
    mesh = bpy.data.meshes.new(name)
    bm.to_mesh(mesh)
    bm.free()
    obj = abx.link(bpy.data.objects.new(name, mesh))
    if mat:
        mesh.materials.append(mat)
    return obj


def ball(name: str, radius: float, location, mat) -> bpy.types.Object:
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=24, v_segments=16, radius=radius)
    mesh = bpy.data.meshes.new(name)
    bm.to_mesh(mesh)
    bm.free()
    obj = abx.link(bpy.data.objects.new(name, mesh))
    obj.location = location
    mesh.materials.append(mat)
    return obj


# ------------------------------------------------------------------ shots

class Cutscene:
    def __init__(self, cut_id: str, ticks: int, blend_out: int):
        self.id = cut_id
        self.ticks = ticks
        self.blend_out = blend_out
        self.scene = abx.reset_scene(cut_id)
        self.scene.render.fps = FPS
        self.scene.frame_start = 0
        self.scene.frame_end = ticks
        abx.setup_render(self.scene, 480, 270, 12)
        abx.sky(self.scene)
        abx.sun(rotation=(0.85, 0.15, 2.2), energy=3.0)
        ground(cut_id)
        self.avatar = Avatar()
        self.shots = []
        self.props = {}

    def shot(self, name: str, start: int, end: int, keys, follow: bool = False, target_follows: bool = False) -> None:
        """keys: (frame, camera position, target position, focal length mm, roll degrees, shake)."""
        rig = abx.empty(name + "_rig", parent=self.avatar.root if follow else None)
        target = abx.empty(name + "_target", parent=self.avatar.root if (follow or target_follows) else None)
        con = rig.constraints.new("TRACK_TO")
        con.target = target
        con.track_axis = "TRACK_NEGATIVE_Z"
        con.up_axis = "UP_Y"
        data = bpy.data.cameras.new(name)
        data.clip_end = 3000
        cam = abx.link(bpy.data.objects.new(name, data))
        cam.parent = rig
        cam["follow"] = 1 if follow else 0
        cam["shake"] = 0.0
        for frame, pos, tgt, lens, roll, shake in keys:
            rig.location = pos
            rig.keyframe_insert("location", frame=frame)
            target.location = tgt
            target.keyframe_insert("location", frame=frame)
            data.lens = lens
            data.keyframe_insert("lens", frame=frame)
            cam.rotation_euler = (0, 0, math.radians(roll))
            cam.keyframe_insert("rotation_euler", frame=frame)
            cam["shake"] = float(shake)
            cam.keyframe_insert('["shake"]', frame=frame)
        marker = self.scene.timeline_markers.new(name, frame=start)
        marker.camera = cam
        self.shots.append((name, start, end, cam))

    def prop(self, name: str, obj, radius: float) -> None:
        self.props[name] = (obj, radius)

    def camera_at(self, frame: int):
        cam = None
        for name, start, end, c in self.shots:
            if start <= frame:
                cam = c
        return cam

    def export(self) -> None:
        frames, props = [], {k: [] for k in self.props}
        for f in range(self.ticks + 1):
            self.scene.frame_set(f)
            cam = self.camera_at(f)
            mw = cam.matrix_world
            pos = mw.translation.copy()
            if cam["follow"]:
                pos -= self.avatar.root.matrix_world.translation
            rot = mw.to_3x3()
            fwd = (rot @ Vector((0, 0, -1))).normalized()
            up = (rot @ Vector((0, 1, 0))).normalized()
            level_up = (Vector((0, 0, 1)) - fwd * fwd.z)
            level_up = level_up.normalized() if level_up.length > 1e-6 else Vector((0, 1, 0))
            level_right = fwd.cross(level_up).normalized()
            roll = math.degrees(math.atan2(-up.dot(level_right), up.dot(level_up)))
            vfov = math.degrees(2 * math.atan(18.0 / cam.data.lens * 9 / 16))
            frames.append([round(v, 3) for v in (pos.x, pos.z, pos.y, fwd.x, fwd.z, fwd.y, roll, vfov, float(cam["shake"]))])
            for name, (obj, radius) in self.props.items():
                p = obj.matrix_world.translation
                props[name].append([round(p.x, 2), round(p.z, 2), round(p.y, 2), round(radius * obj.scale.x, 3)])
        data = {
            "_comment": f"Generated by tools/blender/build_cutscenes.py (tools/blender/blend/cutscene_{self.id}.blend); do not edit. "
                        "Per tick: camera x right, y up, z forward of where the avatar faced at the start (relative to the "
                        "avatar's current position in follow shots, else to where they stood), the look direction in the "
                        "same frame, roll and vertical field of view in degrees, extra shake. shots: [first tick, follow].",
            "ticks": self.ticks,
            "blendOut": self.blend_out,
            "shots": [[start, int(cam["follow"])] for name, start, end, cam in self.shots],
            "frames": frames,
        }
        if props:
            data["props"] = props
        abx.write_json(abx.ASSETS / f"cutscene/{self.id}.json", data)

    def storyboard(self) -> None:
        images, labels = [], []
        for name, start, end, cam in self.shots:
            for f in (start + 1, (start + end) // 2, end - 1):
                self.scene.frame_set(f)
                images.append(abx.render(self.scene, abx.PREVIEW_DIR / "cut" / f"{self.id}_{f:03d}.png", cam))
                labels.append(f"{self.id}: {name}, tick {f}")
        abx.contact_sheet(images, 3, abx.PREVIEW_DIR / f"cutscene_{self.id}.jpg", labels)
        for p in images:
            Path(p).unlink()

    def finish(self) -> None:
        self.export()
        self.storyboard()
        abx.save_blend(f"cutscene_{self.id}")


# ------------------------------------------------------------------ the cutscenes

def titan_wall() -> None:
    """Earth 1-3: the wall tears out of the ground in front of the avatar, towers over them, then topples away and slams
    down. Rise 80 ticks, hold 20, fall 40 (tilt = 90 f^2), then the dust settles."""
    c = Cutscene("titan_wall", 155, 10)
    av = c.avatar
    av.pose(0, (20, 0, 0), (20, 0, 0))
    av.pose(30, (150, 0, -10), (150, 0, 10))
    av.pose(80, (160, 0, -15), (160, 0, 15))
    av.pose(90, (95, 0, 0), (95, 0, 0))
    av.pose(140, (90, 0, 0), (90, 0, 0))
    hinge = abx.empty("hinge", (0, 5.4, 0))
    wall = abx.empty("wall", (0, -2.4, -100), hinge)
    rng = random.Random(42)
    shades = [abx.material(f"wall_rock{k}", (0.40 + 0.04 * k, 0.35 + 0.035 * k, 0.29 + 0.03 * k), roughness=1.0) for k in range(4)]
    for row in range(25):
        for col in range(5):
            j = rng.random()
            abx.box(f"wall_{row}_{col}", (8.3, 4.8 * (0.85 + 0.3 * j), 8.3), (-16 + col * 8 + (j - 0.5) * 0.6, (j - 0.5) * 1.2, -96 + row * 8),
                    shades[int(j * 4)], wall)
    for f in range(0, 81, 4):
        raised = 200 * (1 - (1 - f / 80) ** 2)
        wall.location = (0, -2.4, raised - 100)
        wall.keyframe_insert("location", frame=f)
    for f in range(100, 141, 4):
        t = (f - 100) / 40
        hinge.rotation_euler = (-math.radians(90 * t * t), 0, 0)
        hinge.keyframe_insert("rotation_euler", frame=f)
    linear(wall)
    linear(hinge)
    # 1: right behind the avatar at knee height, the rock bursting up out of the ground in front of them
    c.shot("burst", 0, 28, [
        (0, (6.0, -14, 0.6), (0, 4, 2.5), 20, -4, 0.35),
        (10, (6.4, -15, 0.7), (0, 4, 24), 20, -3, 0.3),
        (28, (7.0, -17, 1.0), (0, 4, 62), 18, 0, 0.15)])
    # 2: far out to the side, low, craning up with it: the size of it next to the tiny avatar
    c.shot("scale", 28, 76, [
        (28, (95, -125, 5), (0, 3, 62), 20, 0, 0),
        (76, (82, -108, 30), (0, 3, 100), 20, 0, 0)])
    # 3: at the avatar's feet, staring straight up the face of the wall into the sky
    c.shot("tower", 76, 100, [
        (76, (0.7, -1.0, 0.15), (0, 3.0, 30), 16, 0, 0.1),
        (100, (0.6, -0.9, 0.15), (-0.3, 3.2, 30), 16, 10, 0.1)])
    # 4: high behind the avatar as it tips away from them, faster and faster, and slams down
    c.shot("fall", 100, 155, [
        (100, (-62, -92, 34), (0, 30, 80), 20, 0, 0),
        (128, (-58, -84, 32), (0, 80, 30), 20, 0, 0.1),
        (140, (-56, -80, 31), (0, 100, 4), 20, 0, 1.0),
        (155, (-55, -78, 30), (0, 100, 2), 20, 0, 0)])
    c.finish()


def sky_maelstrom() -> None:
    """Air 1-6: the avatar spins up 24 blocks while the tornado grows from the ground (100 ticks)."""
    c = Cutscene("sky_maelstrom", 100, 10)
    av = c.avatar
    av.rise(100, lambda f: 24 * (0.6 * f / 100 + 0.4 * (f / 100) ** 2))
    av.pose(0, (0, -40, 0), (0, 40, 0))
    av.pose(30, (0, -95, 0), (0, 95, 0))
    av.pose(100, (0, -130, 0), (0, 130, 0))
    wind = abx.material("tornado", (0.86, 0.9, 0.95), emission=0.4, alpha=0.38, roughness=0.9)
    funnel = lathe("tornado", [(6 + 13 * (z / 100) ** 2, z) for z in range(0, 101, 5)], 36, wind)
    for f in range(0, 101, 4):
        funnel.scale = (1, 1, max(0.01, f / 100))
        funnel.rotation_euler = (0, 0, f * 0.35)
        funnel.keyframe_insert("scale", frame=f)
        funnel.keyframe_insert("rotation_euler", frame=f)
    linear(funnel)
    # 1: the glowing eyes, close, as the wind takes them (follows them up)
    c.shot("eyes", 0, 22, [
        (0, (0.45, 2.4, 1.45), (0, 0, 1.7), 40, 0, 0.1),
        (22, (0.3, 1.7, 1.55), (0, 0, 1.72), 40, 3, 0.2)], follow=True)
    # 2: from the ground inside the funnel, looking up as they shoot away, the walls of wind wheeling round
    c.shot("launch", 22, 56, [
        (22, (3.0, 2.5, 0.6), (0, 0, 6), 16, 0, 0.2),
        (56, (3.0, 2.5, 0.6), (0, 0, 15), 16, 35, 0.3)], target_follows=True)
    # 3: up alongside them, circling fast as they spin
    keys = []
    for i, f in enumerate(range(56, 83, 3)):
        a = math.radians(30 + i * 42)
        keys.append((f, (math.cos(a) * 5.5, math.sin(a) * 5.5, 0.9 + i * 0.12), (0, 0, 1.2), 26, -8, 0.25))
    c.shot("spin", 56, 83, keys, follow=True)
    # 4: far away, the whole tornado standing a hundred blocks tall with the avatar high in it
    c.shot("reveal", 83, 100, [
        (83, (30, -118, 12), (0, 0, 44), 18, 0, 0),
        (100, (26, -106, 16), (0, 0, 48), 18, 0, 0)])
    c.finish()


def gale_cannon() -> None:
    """Air 7-9 (decision 121): all the air around is dragged into the avatar's cupped hands (90 ticks): streams spiralling
    in over the land from 30 blocks out, past the ground, round the avatar, into a knot of air in the hands; then the
    camera swings behind them to aim (two seconds, then it fires by itself)."""
    c = Cutscene("gale_cannon", 90, 8)
    av = c.avatar
    av.pose(0, (45, 0, -20), (55, 0, -35))
    av.pose(90, (40, 0, -25), (50, 0, -40))
    hands = Vector((0.45, 0.1, 0.9))
    air = abx.material("streams", (0.85, 0.93, 1.0), emission=3.0, alpha=0.6)
    rng = random.Random(7)
    for i in range(24):
        a = i / 24 * 2 * math.pi + rng.uniform(-0.12, 0.12)
        h = rng.uniform(0.5, 9)
        curve = bpy.data.curves.new(f"stream{i}", "CURVE")
        curve.dimensions = "3D"
        curve.bevel_depth = 0.07
        spline = curve.splines.new("POLY")
        pts = []
        for k in range(13):
            u = k / 12
            r = 30 * (1 - u) * (1 - u * 0.15)
            ang = a + u * 2.6
            pts.append(hands + Vector((math.cos(ang) * r, math.sin(ang) * r, h * (1 - u) * (1 - u))))
        spline.points.add(len(pts) - 1)
        for sp, p in zip(spline.points, pts):
            sp.co = (p.x, p.y, p.z, 1.0)
        obj = abx.link(bpy.data.objects.new(f"stream{i}", curve))
        curve.materials.append(air)
        curve.bevel_factor_end = 0.0
        curve.keyframe_insert("bevel_factor_end", frame=(i % 6) * 3)
        curve.bevel_factor_end = 1.0
        curve.keyframe_insert("bevel_factor_end", frame=30 + (i % 7) * 3)
    glow = abx.material("charge", (0.75, 0.9, 1.0), emission=8.0)
    core = ball("charge", 0.5, hands, glow)
    for f, sc in ((0, 0.1), (45, 0.3), (78, 0.55), (90, 0.6)):
        core.scale = (sc, sc, sc)
        core.keyframe_insert("scale", frame=f)
    # 1: high and far, the streams of wind spiralling in over the land
    c.shot("sky", 0, 22, [(0, (20, -28, 24), (0, 0, 2), 22, 0, 0.05), (22, (15, -22, 17), (0, 0, 1.6), 24, 0, 0.1)])
    # 2: down at the ground, debris and dust dragged past towards the avatar
    c.shot("ground", 22, 42, [(22, (5.5, -3.6, 0.3), (0, 0, 1.0), 24, 0, 0.15), (42, (4.2, -2.8, 0.35), (0, 0, 1.1), 26, 2, 0.2)])
    # 3: round the avatar as the streams close in from every side
    c.shot("orbit", 42, 66, [(42, (4.6, 0.8, 1.6), (0, 0, 1.3), 26, 0, 0.2), (50, (2.3, 4.0, 1.7), (0, 0, 1.3), 27, 0, 0.25),
                             (58, (-2.6, 3.8, 1.8), (0, 0, 1.3), 28, 0, 0.3), (66, (-4.3, 0.6, 1.8), (0, 0, 1.3), 30, 0, 0.3)])
    # 4: right on the hands, the knot of air growing and straining
    c.shot("hands", 66, 80, [(66, (2.6, 2.3, 1.35), (0.45, 0.1, 0.92), 42, -6, 0.3), (80, (2.1, 1.85, 1.25), (0.45, 0.1, 0.92), 50, -3, 0.45)])
    # 5: round behind the head to where the player looks from: two seconds to aim
    c.shot("behind", 80, 90, [(80, (1.25, 0.4, 1.85), (0, 3, 1.6), 34, 0, 0.3), (90, (0.75, -1.9, 2.05), (0, 18, 1.2), 26, 0, 0.1)])
    c.finish()


def comet_fall() -> None:
    """Fire 5-8: a burning hand raised to the sky calls a comet; the avatar drags it down (80 ticks)."""
    c = Cutscene("comet_fall", 80, 10)
    av = c.avatar
    av.pose(0, (0, 0, 0), (0, 0, 0))
    av.pose(14, (180, 0, -8), (20, 0, 10))
    av.pose(50, (175, 0, -5), (25, 0, 10))
    av.pose(66, (120, 0, 0), (30, 0, 5))
    av.pose(80, (70, 0, 0), (35, 0, 5))
    fire = abx.material("comet", (1.0, 0.45, 0.12), emission=25.0)
    star = ball("comet_star", 1.0, COMET_AT, fire)
    for f, s in ((0, 0.01), (24, 0.01), (32, 2.0), (55, 9.0), (80, 22.0)):
        star.scale = (s, s, s)
        star.keyframe_insert("scale", frame=f)
    c.prop("comet", star, 1.0)
    hand_fire = abx.material("hand_fire", (1.0, 0.5, 0.15), emission=10.0)
    flame = ball("hand_flame", 0.22, (0, 0, -0.68), hand_fire)
    flame.parent = av.arm_r
    # 1: low in front, the hand going up to the sky
    c.shot("call", 0, 24, [
        (0, (1.8, 2.5, 0.35), (0, 0, 1.6), 20, 0, 0),
        (24, (1.5, 2.1, 0.4), (0, 0, 2.5), 20, 0, 0.05)])
    # 2: over the shoulder into the sky past the burning hand: a star appears and swells
    c.shot("sky", 24, 52, [
        (24, (0.8, -2.0, 1.0), (2.2, 13, 19), 18, 0, 0.05),
        (52, (0.75, -1.8, 1.0), (2.6, 14, 24), 20, 0, 0.15)])
    # 3: from the side, low: the strain of dragging it down, the ground trembling
    c.shot("pull", 52, 80, [
        (52, (3.2, 0.9, 1.1), (0, 0, 1.5), 28, 0, 0.2),
        (80, (2.8, 0.6, 1.0), (0, 0, 1.3), 28, -4, 0.6)])
    c.finish()


def earthen_moon() -> None:
    """Earth 4-8 (decision 115): a stomp tears the ground open, rock streams up into a moon forming high overhead, the
    camera circles the avatar under it, then looks past their shoulder to where it will be thrown (200 ticks, the move's
    formTicks; the ball forms height 60 above, radius 25)."""
    ticks = 200
    c = Cutscene("earthen_moon", ticks, 12)
    av = c.avatar
    av.pose(0, (0, 0, 0), (0, 0, 0))
    av.pose(8, (-20, 0, -10), (-20, 0, 10))
    av.pose(14, (0, 0, -25), (0, 0, 25))
    av.pose(40, (165, 0, -12), (165, 0, 12))
    av.pose(160, (175, 0, -8), (175, 0, 8))
    av.pose(185, (140, 0, -5), (140, 0, 5))
    av.pose(200, (130, 0, -5), (130, 0, 5))
    rock = abx.material("moon_rock", (0.42, 0.36, 0.28))
    moon = ball("earthen_moon", 1.0, (0, 0, 60), rock)
    for f in range(0, ticks + 1, 10):
        s = max(0.5, 25 * (f / ticks) ** (1 / 3))
        moon.scale = (s, s, s)
        moon.keyframe_insert("scale", frame=f)
    # chunks of ground streaming up into it from all round
    rng = random.Random(115)
    dirt = abx.material("chunk", (0.38, 0.30, 0.22))
    for k in range(48):
        a = rng.random() * math.tau
        d = 4 + math.sqrt(rng.random()) * 36
        start = rng.randint(14, ticks - 30)
        size = 0.6 + rng.random() * 1.2
        chunk = abx.box(f"chunk_{k}", (size, size, size), (math.cos(a) * d, math.sin(a) * d, 0.3), dirt)
        chunk.keyframe_insert("location", frame=start)
        chunk.location = (math.cos(a) * 3, math.sin(a) * 3, 60 - 25 * (start / ticks) ** (1 / 3))
        chunk.keyframe_insert("location", frame=start + 28)
        chunk.scale = (0.01, 0.01, 0.01)
        chunk.keyframe_insert("scale", frame=start + 29)
        chunk.scale = (1, 1, 1)
        chunk.keyframe_insert("scale", frame=start + 27)
        chunk.keyframe_insert("scale", frame=start)
    # 1: low in front: the stomp that tears the ground open
    c.shot("stomp", 0, 32, [
        (0, (1.6, 3.2, 0.45), (0, 0, 1.0), 22, 0, 0),
        (12, (1.5, 3.0, 0.4), (0, 0, 0.9), 22, 0, 0.5),
        (32, (1.4, 2.8, 0.4), (0, 0, 1.3), 22, 0, 0.25)])
    # 2: down on the ground beside the avatar, looking up at the moon forming as the rock streams into it
    c.shot("rise", 32, 96, [
        (32, (5.0, -7.0, 0.8), (0, 4, 20), 14, 0, 0.2),
        (96, (6.5, -9.0, 0.8), (0, 2, 48), 14, 6, 0.3)])
    # 3: circling far out, just above the treetops, so the tiny avatar and the whole moon above them are both in the frame
    keys = []
    for i, f in enumerate(range(96, 168, 12)):
        a = math.radians(-60 + i * 38)
        keys.append((f, (math.cos(a) * 62, math.sin(a) * 62, 13 + i * 1.5), (0, 0, 30), 13, 0, 0.25))
    c.shot("orbit", 96, 168, keys)
    # 4: from the ground right behind the avatar, looking up past their raised arms at the finished moon
    c.shot("aim", 168, ticks, [
        (168, (0.55, -1.1, 0.35), (0, 4, 40), 12, 0, 0.15),
        (ticks, (0.5, -0.9, 0.3), (0, 3, 44), 13, -4, 0.3)])
    c.finish()


# the sanctuary doors' cutscene (decision 118): where the bender stands in front of the doors, and the timing, in step
# with config world.sanctuary (doorStand, doorBeamTick, doorBeamEndTick, doorFlowTick, doorFlowTicks, doorUnlockTick,
# doorOpenTick, doorSwingTicks) and the animation air/door_blast
DOOR_STAND = 5.0
DOOR_BEAM = (12, 54)
DOOR_FLOW = (20, 42)
DOOR_UNLOCK = 66
DOOR_OPEN = 74
DOOR_SWING = 30


def door_horns_json() -> dict:
    """The two great horns of the doors in door-local blocks (x the visitor's right, y up from the floor, z out from
    the hinge line), each from its mouth round the emblem to the clasp, for the client's wind effect; the swirls and
    the clasp too. Read from the door model in build_props."""
    import build_props as bp
    horns = []
    for s in (-1, 1):
        pts, (p3, axis, rm) = bp.horn_samples(s)
        mouth = p3 - axis * 1.5
        path = [[round(float(mouth[0]) / 16, 3), round(float(mouth[1]) / 16, 3)]]
        for x, y, _ in pts[::-1][2::3]:
            path.append([round(float(x) / 16, 3), round(float(y) / 16, 3)])
        path.append([0.0, round(146 / 16, 3)])
        horns.append(path)
    return {
        "_comment": "Generated by tools/blender/build_cutscenes.py from the door model (build_props.horn_samples); do not edit. "
                    "Door-local blocks: x the visitor's right, y up from the doorway's floor, z out of the sanctuary from the "
                    "hinge line. horns: left and right, each from its mouth to the clasp. swirls: x, y, radius.",
        "face": round((bp.DOOR_T + 2) / 16, 3),
        "horns": horns,
        "clasp": [0.0, round(146 / 16, 3)],
        "swirls": [[round(x / 16, 3), round(y / 16, 3), round(12.5 / 16, 3)] for x, y, _ in bp.SWIRL_AT],
    }


def sanctuary_door() -> None:
    """The sanctuary doors open to wind (decision 118, 124 ticks): the bender sinks into a stance and blasts a beam of
    air from each hand into the mouths of the two great horns; the wind runs up through the horns round the emblem to
    the clasp, which springs, and the doors swing in. The real door model (from props.blend) stands DOOR_STAND in
    front of the bender, its outside towards them."""
    ticks = 124
    horns = door_horns_json()
    abx.write_json(abx.ASSETS / "models/mesh/sanctuary_door_horns.json", horns)
    c = Cutscene("sanctuary_door", ticks, 16)
    av = c.avatar
    av.pose(0, (0, 0, 0), (0, 0, 0))
    av.pose(8, (-34, -18, 0), (-34, 18, 0))
    av.pose(12, (112, 0, -30), (112, 0, 30))
    av.pose(DOOR_BEAM[1], (110, 0, -29), (110, 0, 29))
    av.pose(64, (30, -10, 0), (30, 10, 0))
    av.pose(76, (0, -4, 0), (0, 4, 0))
    # the doorway: the door leaves and their wall from the props scene, turned to face the bender
    doorway = abx.empty("doorway", (0, DOOR_STAND, 0))
    doorway.rotation_euler = (0, 0, math.pi)
    with bpy.data.libraries.load(str(abx.BLEND_DIR / "props.blend"), link=False) as (src, dst):
        dst.objects = [n for n in src.objects if n in ("sanctuary_door_left", "sanctuary_door_right", "wall")]
    leaves = {}
    for obj in dst.objects:
        abx.link(obj)
        obj.parent = doorway
        leaves[obj.name] = obj
    for name, sign in (("sanctuary_door_left", 1), ("sanctuary_door_right", -1)):
        leaf = leaves.get(name)
        if leaf is None:
            continue
        for f, a in ((0, 0.0), (DOOR_OPEN, 0.0), (DOOR_OPEN + DOOR_SWING, 90.0)):
            leaf.rotation_euler = (0, 0, math.radians(a * sign))
            leaf.keyframe_insert("rotation_euler", frame=f)
    floor = abx.material("paving", (0.62, 0.58, 0.5), roughness=0.9)
    abx.box("hall_floor", (30, 40, 0.4), (0, 10, -0.2), floor)
    # stand-ins for the effects: two beams, the wind's head running up each horn, the burst at the clasp
    face = horns["face"]

    def door_point(x, y, z=face + 0.1):
        # door-local (x right, y up, z out towards the bender) in this scene, where the doors face -Y
        return Vector((x, DOOR_STAND - z, y))

    air = abx.material("beam", (0.85, 0.94, 1.0), emission=4.0, alpha=0.7)
    for side, path in enumerate(horns["horns"]):
        sign = -1 if path[0][0] < 0 else 1
        mouth = door_point(*path[0])
        shoulder = Vector((0.32 * sign, 0, 1.3))
        hand = shoulder + (mouth - shoulder).normalized() * 0.68
        curve = bpy.data.curves.new(f"door_beam{side}", "CURVE")
        curve.dimensions = "3D"
        curve.bevel_depth = 0.09
        spline = curve.splines.new("POLY")
        spline.points.add(1)
        spline.points[0].co = (*hand, 1)
        spline.points[1].co = (*mouth, 1)
        abx.link(bpy.data.objects.new(f"door_beam{side}", curve))
        curve.materials.append(air)
        for f, e in ((0, 0.0), (DOOR_BEAM[0], 0.0), (DOOR_BEAM[0] + 2, 1.0), (DOOR_BEAM[1], 1.0), (DOOR_BEAM[1] + 3, 0.0)):
            curve.bevel_factor_end = e
            curve.keyframe_insert("bevel_factor_end", frame=f)
        head = ball(f"horn_wind{side}", 0.35, mouth, air)
        n = len(path) - 1
        for k in range(0, 11):
            u = k / 10
            f = DOOR_FLOW[0] + round(DOOR_FLOW[1] * u)
            i = min(n, round(u * n))
            head.location = door_point(*path[i], z=face + 0.15)
            head.keyframe_insert("location", frame=f)
        head.scale = (0.01, 0.01, 0.01)
        head.keyframe_insert("scale", frame=DOOR_FLOW[0] - 1)
        head.keyframe_insert("scale", frame=DOOR_FLOW[0] + DOOR_FLOW[1] + 1)
        head.scale = (1, 1, 1)
        head.keyframe_insert("scale", frame=DOOR_FLOW[0])
        head.keyframe_insert("scale", frame=DOOR_FLOW[0] + DOOR_FLOW[1])
    burst = ball("clasp_burst", 1.0, door_point(*horns["clasp"], z=face + 0.3), air)
    for f, sc in ((0, 0.01), (DOOR_UNLOCK - 1, 0.01), (DOOR_UNLOCK + 2, 0.45), (DOOR_UNLOCK + 10, 0.01)):
        burst.scale = (sc, sc, sc)
        burst.keyframe_insert("scale", frame=f)
    # 1: low behind the bender, over the shoulder: the great doors tower over them as they sink into the stance
    c.shot("stance", 0, 14, [
        (0, (1.25, -2.4, 0.75), (0, DOOR_STAND, 5.2), 16, 0, 0),
        (14, (1.05, -2.0, 0.8), (0, DOOR_STAND, 5.0), 17, 0, 0.1)])
    # 2: high behind them: the two beams spread from their hands into the horns' mouths, the wind starts up the horns
    c.shot("beams", 14, 36, [
        (14, (0.7, -4.6, 3.9), (0, 4.5, 3.0), 18, 0, 0.15),
        (36, (0.5, -3.8, 3.7), (0, 4.5, 3.4), 19, 0, 0.1)])
    # 3: in front of the doors above the bender's head, the whole emblem: the wind races up both horns to the top
    c.shot("horns", 36, 64, [
        (36, (0.0, 0.9, 5.6), (0, DOOR_STAND, 6.2), 14, 0, 0.05),
        (64, (0.0, 1.3, 6.0), (0, DOOR_STAND, 6.8), 15, 0, 0.1)])
    # 4: close on the iron clasp at the top as the two winds meet and it springs
    c.shot("clasp", 64, 76, [
        (64, (1.0, 2.4, 8.2), (0, 4.5, 9.1), 28, 0, 0),
        (DOOR_UNLOCK, (0.95, 2.5, 8.25), (0, 4.5, 9.1), 29, 0, 0.4),
        (76, (0.8, 2.7, 8.4), (0, 4.5, 9.1), 30, 0, 0.05)])
    # 5: low behind the bender as the doors swing in on the sanctuary, then back to their own eyes
    c.shot("open", 76, ticks, [
        (76, (1.7, -4.2, 0.9), (0, 7, 4.8), 16, 0, 0.1),
        (ticks, (2.0, -5.4, 1.15), (0, 8, 4.6), 16, 0, 0)])
    c.finish()


def avatar_state() -> None:
    """The Avatar State's entrance (decision 121, 50 ticks): close on the face as the eyes ignite, low and looking up as
    the light gathers round the avatar, then at 26 the burst: the camera is flung back and up as the shockwave races
    out and a column of light shoots into the sky."""
    c = Cutscene("avatar_state", 50, 10)
    av = c.avatar
    av.pose(0, (10, 0, -10), (10, 0, -10))
    av.pose(24, (-20, 0, -40), (-20, 0, -40))
    av.pose(28, (-10, 0, -70), (-10, 0, -70))
    av.pose(50, (0, 0, -45), (0, 0, -45))
    light = abx.material("state_light", (0.75, 0.9, 1.0), emission=9.0, alpha=0.7)
    aura = ball("state_aura", 1.0, Vector((0, 0, 1.0)), light)
    for f, sc in ((0, 0.05), (24, 0.9), (26, 1.6), (30, 0.01)):
        aura.scale = (sc, sc, sc)
        aura.keyframe_insert("scale", frame=f)
    pillar = abx.box("state_pillar", (1.2, 1.2, 120), (0, 0, 60), light)
    for f, sc in ((0, 0.0), (26, 0.0), (29, 1.0), (50, 0.6)):
        pillar.scale = (max(0.01, sc), max(0.01, sc), max(0.01, sc))
        pillar.keyframe_insert("scale", frame=f)
    ring = abx.box("state_ring", (1.0, 1.0, 0.1), (0, 0, 0.1), light)
    for f, sc in ((0, 0.01), (26, 0.01), (40, 30.0), (50, 40.0)):
        ring.scale = (sc, sc, 1)
        ring.keyframe_insert("scale", frame=f)
    # 1: right on the face as the eyes ignite
    c.shot("eyes", 0, 14, [(0, (0.3, 1.9, 1.75), (0, 0, 1.7), 40, 0, 0.05), (14, (0.22, 1.35, 1.73), (0, 0, 1.71), 44, 0, 0.15)])
    # 2: low, looking up as the light gathers and the ground starts to shake
    c.shot("gather", 14, 26, [(14, (1.6, 2.4, 0.4), (0, 0, 1.6), 24, -4, 0.15), (26, (1.3, 2.0, 0.5), (0, 0, 1.7), 26, -2, 0.5)])
    # 3: the burst: flung back and up as the shockwave races out and the light shoots into the sky
    c.shot("burst", 26, 50, [(26, (2.0, 3.4, 1.6), (0, 0, 1.6), 26, 0, 1.4), (34, (5.5, 9, 4.5), (0, 0, 4), 24, 0, 0.6),
                             (50, (7, 11.5, 5.5), (0, 0, 7), 22, 0, 0.1)])
    c.finish()


def giant(height: float = 100.0):
    """A stand-in for the Koizilla (decision 126): a column of pale water with a chest, a head and two arms, its foot at
    the origin. Returns its root, to be scaled and moved."""
    water = abx.material("koi_water", (0.45, 0.75, 1.0), emission=1.5, alpha=0.75)
    root = abx.empty("koizilla")
    h = height
    abx.box("koi_column", (0.2 * h, 0.2 * h, 0.5 * h), (0, 0, 0.25 * h), water, root)
    abx.box("koi_chest", (0.36 * h, 0.22 * h, 0.3 * h), (0, 0, 0.64 * h), water, root)
    abx.box("koi_head", (0.2 * h, 0.22 * h, 0.18 * h), (0, 0.02 * h, 0.88 * h), water, root)
    for s in (1, -1):
        abx.box(f"koi_arm{s}", (0.08 * h, 0.08 * h, 0.5 * h), (s * 0.24 * h, 0, 0.5 * h), water, root)
    return root


def koizilla_transform() -> None:
    """The Koizilla's transformation (decision 126, 150 ticks; the times are koizilla.transformTicks 72, flashTicks 14,
    growTicks 34): La circles the avatar twice, climbs and dives into their head at 72; the light swells until 86, and
    out of it the giant rises to its hundred blocks by 120, the avatar carried up in its chest. The camera circles the
    avatar close against La's turn, looks up from the ground as the fish climbs and dives, is thrown back by the light,
    and ends far off and low, tilting up the whole height of the giant."""
    c = Cutscene("koizilla_transform", 150, 16)
    av = c.avatar
    av.pose(0, (0, 0, -8), (0, 0, 8))
    av.pose(50, (-10, 0, -35), (-10, 0, 35))
    av.pose(70, (-25, 0, -80), (-25, 0, 80))
    av.pose(150, (-15, 0, -60), (-15, 0, 60))
    grown = lambda f: 0.0 if f < 86 else 1 - (1 - min(1.0, (f - 86) / 34)) ** 3  # noqa: E731
    av.rise(150, lambda f: 62.0 * grown(f))
    # La: a small dark fish on the path the game draws (client/render/KoizillaVisuals.path)
    la = abx.box("la", (0.5, 1.3, 0.5), (2.3, 0, 0.35), abx.material("la", (0.05, 0.05, 0.12), emission=0.6))
    for f in range(0, 73, 2):
        circle, climb = 72 * 0.69, 72 * 0.89
        if f < circle:
            q = f / circle
            a = (q * q * (3 - 2 * q)) * math.pi * 4
            r = 2.3 - 0.6 * q
            pos = (math.cos(a) * r, math.sin(a) * r, 0.35 + 1.6 * q)
        elif f < climb:
            q = (f - circle) / (climb - circle)
            a = math.pi * 4 + q * math.pi * 1.5
            r = 1.7 * (1 - q * q)
            pos = (math.cos(a) * r, math.sin(a) * r, 1.95 + 4.6 * q * (2 - q))
        else:
            q = min(1.0, (f - climb) / (72 - climb))
            pos = (0, 0, 6.55 - 4.85 * q * q)
        la.location = pos
        la.keyframe_insert("location", frame=f)
    for f, sc in ((0, 1.0), (72, 1.0), (73, 0.01)):
        la.scale = (sc, sc, sc)
        la.keyframe_insert("scale", frame=f)
    light = ball("koi_light", 1.0, Vector((0, 0, 1.7)), abx.material("koi_light", (0.85, 0.95, 1.0), emission=14.0, alpha=0.8))
    for f, sc in ((0, 0.01), (72, 0.01), (86, 22.0), (112, 30.0), (114, 0.01)):
        light.scale = (sc, sc, sc)
        light.keyframe_insert("scale", frame=f)
    body = giant()
    for f in range(84, 151, 2):
        g = max(0.01, grown(f))
        body.scale = (g, g, g)
        body.keyframe_insert("scale", frame=f)
    body.scale = (0.01, 0.01, 0.01)
    body.keyframe_insert("scale", frame=0)
    linear(body)
    # 1: close, circling the avatar against La's turn
    c.shot("circle", 0, 50, [(0, (2.8, 3.6, 1.2), (0, 0, 1.2), 28, 0, 0.0), (25, (-3.2, 3.0, 1.6), (0, 0, 1.4), 28, 0, 0.0),
                             (50, (-3.6, -1.5, 2.2), (0, 0, 1.7), 26, 0, 0.05)])
    # 2: from the ground, looking up as La climbs, then down with its dive
    c.shot("dive", 50, 72, [(50, (1.6, 2.6, 0.5), (0, 0, 3.5), 22, 0, 0.05), (64, (1.8, 2.9, 0.5), (0, 0, 6.0), 20, 0, 0.1),
                            (72, (1.5, 2.4, 0.9), (0, 0, 1.9), 24, 0, 0.4)])
    # 3: thrown back by the light
    c.shot("light", 72, 92, [(72, (4, 7, 2), (0, 0, 2), 26, 0, 1.2), (92, (12, 22, 4), (0, 0, 8), 24, 0, 0.8)])
    # 4: far off and low, tilting up the giant as it rises
    c.shot("rise", 92, 150, [(92, (40, 95, 5), (0, 0, 14), 20, 0, 0.6), (120, (55, 130, 8), (0, 0, 52), 20, 0, 0.3),
                             (150, (60, 140, 12), (0, 0, 60), 20, 0, 0.05)])
    c.finish()


def koizilla_domain() -> None:
    """Koizilla's Domain (decision 126, 110 ticks; castTicks 40, riseTicks 60): the giant raises its hands, and at 40
    walls of water begin to rise in a ring 200 blocks out, 150 high by 100. The avatar sits in the giant's chest, 62
    blocks up, and every shot is measured from there: first from below and in front, looking up at the giant as its
    arms go up, then from high behind it as the ring rises round the whole land."""
    c = Cutscene("koizilla_domain", 110, 16)
    av = c.avatar
    av.root.location = (0, 0, 62)
    av.pose(0, (0, 0, -10), (0, 0, 10))
    av.pose(40, (-170, 0, -25), (-170, 0, 25))
    av.pose(110, (-170, 0, -25), (-170, 0, 25))
    body = giant()
    wall_mat = abx.material("koi_wall", (0.4, 0.75, 1.0), emission=2.0, alpha=0.6)
    wall = abx.empty("koi_ring")
    for k in range(48):
        a = k * math.pi * 2 / 48
        seg = abx.box(f"koi_wall{k}", (27, 4, 150), (math.cos(a) * 200, math.sin(a) * 200, 75), wall_mat, wall)
        seg.rotation_euler = (0, 0, a + math.pi / 2)
    for f in range(0, 111, 4):
        up = 0.0 if f < 40 else 1 - (1 - min(1.0, (f - 40) / 60)) ** 2
        wall.scale = (1, 1, max(0.001, up))
        wall.keyframe_insert("scale", frame=f)
    linear(wall)
    # 1: below and in front, looking up as the arms go up
    c.shot("hands", 0, 40, [(0, (25, 110, -30), (0, 0, 5), 24, 0, 0.0), (40, (30, 120, -22), (0, 0, 18), 22, 0, 0.3)], follow=True)
    # 2: high behind the giant: the ring rises round everything
    c.shot("walls", 40, 110, [(40, (-60, -150, 60), (0, 60, -40), 16, 0, 0.8), (80, (-80, -190, 110), (0, 80, -20), 14, 0, 0.5),
                              (110, (-70, -170, 90), (0, 40, 0), 16, 0, 0.1)], follow=True)
    c.finish()


SCENES = (titan_wall, sky_maelstrom, gale_cannon, comet_fall, earthen_moon, sanctuary_door, avatar_state, koizilla_transform, koizilla_domain)


def build(only=()) -> None:
    """Builds every cutscene, or only those named in {only} (e.g. `python build_cutscenes.py sanctuary_door`)."""
    (abx.PREVIEW_DIR / "cut").mkdir(parents=True, exist_ok=True)
    for make in SCENES:
        if not only or make.__name__ in only:
            make()
    (abx.PREVIEW_DIR / "cut").rmdir()


if __name__ == "__main__":
    build(tuple(sys.argv[1:]))
