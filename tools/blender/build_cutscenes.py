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
    """Air 7-9: the air of the whole world streams into the avatar's cupped hands (60 ticks), then they aim."""
    c = Cutscene("gale_cannon", 60, 8)
    av = c.avatar
    av.pose(0, (45, 0, -20), (55, 0, -35))
    av.pose(60, (40, 0, -25), (50, 0, -40))
    hands = Vector((0.45, 0.1, 0.9))
    air = abx.material("streams", (0.85, 0.93, 1.0), emission=3.0, alpha=0.6)
    rng = random.Random(7)
    for i in range(16):
        a = i / 16 * 2 * math.pi + rng.uniform(-0.15, 0.15)
        start = Vector((math.cos(a) * 22, math.sin(a) * 22, rng.uniform(1, 9)))
        mid = hands + (start - hands) * 0.45 + Vector((math.sin(a) * 4, -math.cos(a) * 4, 1.5))
        curve = bpy.data.curves.new(f"stream{i}", "CURVE")
        curve.dimensions = "3D"
        curve.bevel_depth = 0.05
        spline = curve.splines.new("BEZIER")
        spline.bezier_points.add(2)
        for bp, p in zip(spline.bezier_points, (start, mid, hands)):
            bp.co = p
            bp.handle_left_type = bp.handle_right_type = "AUTO"
        obj = abx.link(bpy.data.objects.new(f"stream{i}", curve))
        curve.materials.append(air)
        curve.bevel_factor_end = 0.0
        curve.keyframe_insert("bevel_factor_end", frame=i % 5)
        curve.bevel_factor_end = 1.0
        curve.keyframe_insert("bevel_factor_end", frame=18 + i % 7)
    glow = abx.material("charge", (0.75, 0.9, 1.0), emission=8.0)
    core = ball("charge", 0.5, hands, glow)
    for f, s in ((0, 0.15), (30, 0.55), (60, 1.0)):
        core.scale = (s, s, s)
        core.keyframe_insert("scale", frame=f)
    # 1: right beside the cupped hands as the first streams arrive
    c.shot("hands", 0, 18, [
        (0, (2.3, 1.9, 1.05), (0.45, 0.1, 0.95), 35, -6, 0.1),
        (18, (1.9, 1.5, 1.0), (0.45, 0.1, 0.92), 40, -3, 0.2)])
    # 2: low in front, wide, the streams converging on them from every side
    c.shot("gather", 18, 40, [
        (18, (-3.2, 5.2, 0.35), (0, 0, 1.3), 18, 0, 0.2),
        (40, (-1.0, 6.0, 0.5), (0, 0, 1.4), 18, 4, 0.35)])
    # 3: close on the blazing eyes, then round behind their head to where the player looks from
    c.shot("eyes", 40, 60, [
        (40, (0.35, 1.35, 1.72), (0, 0, 1.7), 40, 0, 0.3),
        (48, (0.3, 1.05, 1.74), (0, 0, 1.72), 46, 0, 0.35),
        (53, (1.25, 0.4, 1.85), (0, 3, 1.6), 34, 0, 0.3),
        (60, (0.75, -1.9, 2.05), (0, 18, 1.2), 26, 0, 0.1)])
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


# ------------------------------------------------------------------ elite mode (decision 119)
# lengths and climaxes in step with config elite.entry.<element> (ticks, climax) and the elite animations


def _cylinder(name, radius, height, mat, at=(0, 0, 0)):
    obj = lathe(name, [(radius, 0), (radius, height)], 16, mat)
    obj.location = at
    return obj


def elite_water() -> None:
    """Elite water entry (70 ticks): drops gather round the bender and circle, a stamp at 50 and they shatter."""
    c = Cutscene("elite_water", 70, 14)
    av = c.avatar
    av.pose(0, (0, 0, 0), (0, 0, 0))
    av.pose(30, (95, -30, 0), (95, 30, 0))
    av.pose(44, (150, -10, 0), (150, 10, 0))
    av.pose(50, (30, -70, 0), (30, 70, 0))
    av.pose(70, (0, 0, 0), (0, 0, 0))
    water = abx.material("drops", (0.25, 0.55, 0.95), emission=0.6, alpha=0.8)
    rng = random.Random(119)
    for k in range(14):
        a0, r, z = rng.uniform(0, math.tau), rng.uniform(1.4, 2.5), rng.uniform(0.3, 2.4)
        drop = ball(f"drop{k}", 0.3, (0, 0, 0), water)
        for f in range(0, 71, 5):
            grow = min(1.0, f / 44)
            burst = max(0.0, (f - 50) / 8)
            a = a0 + f * (0.05 + 0.08 * grow)
            rr = r * (1 + burst * 3)
            drop.location = (math.cos(a) * rr, math.sin(a) * rr, z)
            sc = max(0.01, (0.25 + 0.75 * grow) * (1 - min(1.0, burst)))
            drop.scale = (sc, sc, sc)
            drop.keyframe_insert("location", frame=f)
            drop.keyframe_insert("scale", frame=f)
    # 1: circling at chest height as the drops gather
    keys = [(f, (math.cos(math.radians(-60 + f * 2.4)) * 4.5, math.sin(math.radians(-60 + f * 2.4)) * 4.5, 1.5), (0, 0, 1.2), 22, 0, 0)
            for f in range(0, 31, 6)]
    c.shot("gather", 0, 30, keys)
    # 2: low in front looking up at the hands lifted over the head, the drops all round
    c.shot("rise", 30, 48, [(30, (0.8, 3.0, 0.4), (0, 0, 1.9), 18, 0, 0.05), (48, (0.7, 2.7, 0.4), (0, 0, 2.1), 18, 0, 0.1)])
    # 3: wide in front as the foot stamps and every drop shatters
    c.shot("shatter", 48, 70, [(48, (2.5, 6.5, 2.6), (0, 0, 1.0), 18, 0, 0), (50, (2.5, 6.5, 2.6), (0, 0, 1.0), 18, 0, 0.6),
                                (70, (2.8, 7.2, 2.8), (0, 0, 1.0), 18, 0, 0)])
    c.finish()


def elite_air() -> None:
    """Elite air entry (70 ticks): a beam of wind strikes down on the bender and roars on; the stamp at 52 stops it dead."""
    c = Cutscene("elite_air", 70, 14)
    av = c.avatar
    av.pose(0, (0, 0, 0), (0, 0, 0))
    av.pose(6, (170, 0, 0), (170, 0, 0))
    av.pose(46, (175, 0, 0), (175, 0, 0))
    av.pose(52, (20, -60, 0), (20, 60, 0))
    av.pose(70, (0, 0, 0), (0, 0, 0))
    wind = abx.material("beam", (0.9, 0.95, 1.0), emission=3.0, alpha=0.55)
    beam = _cylinder("sky_beam", 1.5, 70, wind)
    for f, sc in ((0, 0.01), (3, 0.01), (6, 1.0), (51, 1.0), (52, 0.01)):
        beam.scale = (sc, sc, 1)
        beam.keyframe_insert("scale", frame=f)
    # 1: from the ground beside, looking straight up the beam striking down
    c.shot("sky", 0, 20, [(0, (2.2, -2.5, 0.3), (0, 0, 12), 14, 0, 0.1), (20, (2.0, -2.3, 0.3), (0, 0, 9), 14, 0, 0.3)])
    # 2: in front, the arms raised into the roaring wind
    c.shot("roar", 20, 46, [(20, (0.6, 4.0, 1.4), (0, 0, 1.6), 20, 0, 0.25), (46, (0.5, 3.4, 1.5), (0, 0, 1.8), 20, 0, 0.3)])
    # 3: low and wide from the side as the foot stamps and the wind stops
    c.shot("stamp", 46, 70, [(46, (5.0, 1.5, 0.4), (0, 0, 0.9), 18, 0, 0.1), (52, (5.0, 1.5, 0.4), (0, 0, 0.9), 18, 0, 0.7),
                              (70, (5.5, 1.8, 0.5), (0, 0, 1.0), 18, 0, 0)])
    c.finish()


def elite_fire() -> None:
    """Elite fire entry (80 ticks): fire climbs from the feet until it wraps the bender five blocks high; at 58 the arms
    sweep it away."""
    c = Cutscene("elite_fire", 80, 14)
    av = c.avatar
    av.pose(0, (0, 0, 0), (0, 0, 0))
    av.pose(50, (60, -40, 0), (60, 40, 0))
    av.pose(58, (100, 0, -80), (100, 0, 80))
    av.pose(80, (0, 0, 0), (0, 0, 0))
    fire = abx.material("fire_wrap", (1.0, 0.45, 0.1), emission=12.0, alpha=0.7)
    column = _cylinder("fire_wrap", 1.0, 5.2, fire)
    for f, h in ((0, 0.02), (50, 1.0), (58, 1.0), (62, 0.01)):
        column.scale = (1, 1, h)
        column.keyframe_insert("scale", frame=f)
    # 1: close on the feet as the fire catches
    c.shot("feet", 0, 24, [(0, (0.9, 1.6, 0.25), (0, 0, 0.3), 24, 0, 0), (24, (0.8, 1.5, 0.3), (0, 0, 0.5), 24, 0, 0.05)])
    # 2: rising in front with the flames up to five blocks
    c.shot("climb", 24, 50, [(24, (0.5, 3.5, 0.5), (0, 0, 1.0), 18, 0, 0.05), (50, (0.5, 4.5, 4.5), (0, 0, 2.5), 18, 0, 0.15)])
    # 3: wide in front as the arms sweep the fire away
    c.shot("sweep", 50, 80, [(50, (1.5, 7.0, 2.2), (0, 0, 1.6), 18, 0, 0), (58, (1.5, 7.0, 2.2), (0, 0, 1.6), 18, 0, 0.5),
                              (80, (1.8, 7.6, 2.3), (0, 0, 1.5), 18, 0, 0)])
    c.finish()


def elite_earth() -> None:
    """Elite earth entry (100 ticks): spikes close in round the bender, boulders bury them, at 80 it is blasted apart."""
    c = Cutscene("elite_earth", 100, 16)
    av = c.avatar
    av.pose(0, (0, 0, 0), (0, 0, 0))
    av.pose(20, (40, -20, 0), (40, 20, 0))
    av.pose(76, (-40, -20, 0), (-40, 20, 0))
    av.pose(80, (110, -80, 0), (110, 80, 0))
    av.pose(100, (0, 0, 0), (0, 0, 0))
    rock = abx.material("entry_rock", (0.45, 0.4, 0.33))
    for k in range(10):
        a = k * math.tau / 10
        pivot = abx.empty(f"spike_pivot{k}", (math.cos(a) * 2, math.sin(a) * 2, 0))
        pivot.rotation_euler = (0, 0, a)
        spike = abx.box(f"spike{k}", (0.8, 0.8, 3.6), (0, 0, 1.8), rock, pivot)
        for f, sc in ((0, 0.01), (2 + k, 0.01), (20 + k, 1.0)):
            pivot.scale = (1, 1, sc)
            pivot.keyframe_insert("scale", frame=f)
        pivot.rotation_euler = (0, math.radians(-24), a)
        pivot.keyframe_insert("rotation_euler", frame=20 + k)
        pivot.keyframe_insert("rotation_euler", frame=80)
        pivot.keyframe_insert("location", frame=80)
        pivot.location = (math.cos(a) * 9, math.sin(a) * 9, 4)
        pivot.rotation_euler = (0, math.radians(-90), a)
        pivot.keyframe_insert("location", frame=96)
        pivot.keyframe_insert("rotation_euler", frame=96)
    rng = random.Random(1190)
    for k in range(9):
        start = 30 + k * 3.5
        a, r = rng.uniform(0, math.tau), rng.uniform(0, 1.4)
        rest = (math.cos(a) * r, math.sin(a) * r, 3.0 + rng.uniform(0, 1.2))
        b = abx.box(f"boulder{k}", (1.4, 1.4, 1.3), (rest[0], rest[1], rest[2] + 16), rock)
        b.keyframe_insert("location", frame=int(start))
        b.location = rest
        b.keyframe_insert("location", frame=int(start + 8))
        b.keyframe_insert("location", frame=80)
        b.location = (rest[0] + math.cos(a) * 10, rest[1] + math.sin(a) * 10, rest[2] + 5)
        b.keyframe_insert("location", frame=96)
    # 1: low and circling as the spikes close in
    c.shot("spikes", 0, 30, [(0, (3.5, -3.5, 0.5), (0, 0, 1.2), 16, 0, 0.1), (30, (4.5, 2.0, 0.6), (0, 0, 1.4), 16, 0, 0.2)])
    # 2: high and wide as the boulders bury it all
    c.shot("burial", 30, 74, [(30, (6, 8, 7), (0, 0, 2), 18, 0, 0.1), (74, (5, 7, 6), (0, 0, 2.5), 18, 0, 0.2)])
    # 3: low in front as the mound is blasted apart
    c.shot("blast", 74, 100, [(74, (1.5, 6.5, 1.0), (0, 0, 1.8), 16, 0, 0.1), (80, (1.5, 6.5, 1.0), (0, 0, 1.8), 16, 0, 1.0),
                               (100, (2.0, 8.0, 1.4), (0, 0, 1.6), 16, 0, 0)])
    c.finish()


def _target(name, at):
    mat = abx.material(name + "_cloth", (0.7, 0.15, 0.12))
    skin = abx.material(name + "_skin", (0.78, 0.58, 0.42))
    root = abx.empty(name, at)
    abx.box(name + "_legs", (0.5, 0.25, 0.75), (0, 0, 0.375), mat, root)
    abx.box(name + "_body", (0.5, 0.25, 0.75), (0, 0, 1.125), mat, root)
    abx.box(name + "_head", (0.5, 0.5, 0.5), (0, 0, 1.75), skin, root)
    return root


def elite_hand_cannon() -> None:
    """Hand Cannon (96 ticks, decision 120): the bender lands behind the target out of a gust, lays the palm on its back
    (26), a slow-motion close-up from the side while the wind gathers under the palm, the blast into the back (52,
    impact frames), the wind bursting out of the chest seen from the front (58, impact frames again), then the
    target thrown away."""
    c = Cutscene("elite_hand_cannon", 96, 12)
    av = c.avatar
    av.pose(0, (-20, 0, 0), (0, 0, 0))
    av.pose(10, (-10, 0, 0), (0, 0, 0))
    av.pose(26, (88, 0, 0), (80, 0, 0))
    av.pose(52, (88, 0, 0), (82, 0, 0))
    av.pose(54, (66, 0, 0), (58, 0, 0))
    av.pose(80, (78, 0, 0), (50, 0, 0))
    av.pose(96, (0, 0, 0), (0, 0, 0))
    tgt = _target("target", (0, 0.9, 0))
    tgt.keyframe_insert("location", frame=58)
    tgt.location = (0, 3.0, 0.4)
    tgt.keyframe_insert("location", frame=64)
    tgt.location = (0, 11.0, 1.6)
    tgt.keyframe_insert("location", frame=80)
    tgt.location = (0, 15.0, 0.2)
    tgt.keyframe_insert("location", frame=96)
    wind = abx.material("blast", (1.0, 1.0, 1.0), emission=8.0, alpha=0.8)
    knot = abx.box("knot", (0.3, 0.3, 0.3), (0.0, 0.72, 1.3), wind)
    for f, sc in ((0, 0.01), (26, 0.01), (51, 1.6), (53, 0.01)):
        knot.scale = (sc, sc, sc)
        knot.keyframe_insert("scale", frame=f)
    blast = abx.box("blast", (0.6, 7.0, 0.6), (0.0, 4.6, 1.3), wind)
    for f, sc in ((0, 0.01), (57, 0.01), (66, 1.0), (82, 0.01)):
        blast.scale = (sc, sc, sc)
        blast.keyframe_insert("scale", frame=f)
    # 1: wide from the side as the bender lands behind the target out of the gust
    c.shot("arrive", 0, 12, [(0, (5.5, 0.2, 1.6), (0, 0.5, 1.2), 24, 0, 0.2), (12, (5.2, 0.3, 1.6), (0, 0.5, 1.2), 26, 0, 0)])
    # 2: over the bender's shoulder, pushing in slowly as the palm is laid on the back
    c.shot("lay", 12, 30, [(12, (0.8, -1.4, 1.9), (0, 0.9, 1.3), 28, 0, 0), (30, (0.6, -0.8, 1.75), (0, 0.9, 1.3), 36, 0, 0)])
    # 3: slow motion: close from the side on the palm while the wind gathers under it, creeping in
    c.shot("slowmo", 30, 52, [(30, (2.2, 0.2, 1.45), (0.1, 0.6, 1.3), 40, 0, 0), (52, (1.75, 0.45, 1.4), (0.1, 0.65, 1.3), 50, -4, 0.05)])
    # 4: the blast into the back, the same view shaking
    c.shot("blast", 52, 56, [(52, (1.75, 0.45, 1.4), (0.1, 0.65, 1.3), 50, -4, 1.5), (56, (1.9, 0.4, 1.42), (0.1, 0.65, 1.3), 46, 0, 0.6)])
    # 5: in front of the target, off to the side, as the wind bursts out of its chest, still slow
    c.shot("chest", 56, 72, [(56, (1.6, 3.2, 1.35), (0, 1.1, 1.3), 34, 3, 1.0), (60, (1.7, 3.4, 1.35), (0, 1.3, 1.3), 34, 0, 0.6),
                              (72, (2.6, 4.4, 1.5), (0, 3.0, 1.2), 28, 0, 0.1)])
    # 6: wide behind and to the side, following the target as it is thrown
    c.shot("launch", 72, 96, [(72, (4.6, 0.5, 2.0), (0, 5, 1.3), 24, 0, 0.2), (84, (4.8, 5.0, 2.2), (0, 11, 1.4), 28, 0, 0),
                               (96, (4.6, 8.5, 2.0), (0, 14.5, 0.6), 30, 0, 0)])
    c.finish()


def elite_undertow() -> None:
    """Undertow Strike (90 ticks, decision 120): the hand reaches out and the wind grabs the far target (12), rips it
    in (24-40), then slow motion while it crawls the last stretch and the fist draws back (40-60), the punch (60,
    impact frames) and the target thrown away."""
    c = Cutscene("elite_undertow", 90, 12)
    av = c.avatar
    av.pose(0, (0, 0, 0), (0, 0, 0))
    av.pose(10, (0, 0, 0), (96, 0, 0))
    av.pose(22, (0, 0, 0), (94, 0, 0))
    av.pose(26, (-25, 0, 0), (40, 0, 0))
    av.pose(58, (-48, 0, 0), (10, 0, 0))
    av.pose(60, (94, 0, 0), (-12, 0, 0))
    av.pose(76, (88, 0, 0), (0, 0, 0))
    av.pose(90, (0, 0, 0), (0, 0, 0))
    tgt = _target("target", (0, 14, 0))
    tgt.keyframe_insert("location", frame=24)
    for f in range(24, 41, 2):
        t = (f - 24) / 16
        tgt.location = (0, 14 + (2.8 - 14) * t * t, math.sin(t * math.pi) * 0.8)
        tgt.keyframe_insert("location", frame=f)
    tgt.location = (0, 1.3, 0.0)
    tgt.keyframe_insert("location", frame=60)
    tgt.location = (0, 10, 1.5)
    tgt.keyframe_insert("location", frame=76)
    tgt.location = (0, 15, 0.4)
    tgt.keyframe_insert("location", frame=90)
    # 1: in front, close, the hand reaching out
    c.shot("reach", 0, 12, [(0, (0.8, 2.2, 1.6), (0, 0, 1.5), 24, 0, 0), (12, (0.7, 2.0, 1.6), (0, 0, 1.5), 26, 0, 0)])
    # 2: at the far target as the wind wraps round it
    c.shot("grab", 12, 24, [(12, (1.8, 11.2, 1.7), (0, 14, 1.1), 30, 0, 0.1), (24, (1.6, 11.6, 1.6), (0, 14, 1.1), 34, 0, 0.2)])
    # 3: over the bender's shoulder down the pull line as the target rushes in
    c.shot("pull", 24, 40, [(24, (0.7, -1.5, 1.8), (0, 12, 1.3), 22, 0, 0.1), (40, (0.6, -1.3, 1.7), (0, 3, 1.3), 26, 0, 0.3)])
    # 4: slow motion, close from the side: the target crawls in, the fist draws back
    c.shot("slowmo", 40, 60, [(40, (3.8, 1.1, 1.5), (0, 1.1, 1.3), 32, 0, 0), (60, (3.2, 0.9, 1.4), (0, 0.8, 1.3), 40, 3, 0.05)])
    # 5: the punch, shaking, pulling back to follow the target
    c.shot("punch", 60, 68, [(60, (3.2, 0.9, 1.4), (0, 0.8, 1.3), 40, 3, 1.5), (68, (3.6, 0.4, 1.5), (0, 3.5, 1.3), 30, 0, 0.4)])
    # 6: wide as the target flies away
    c.shot("launch", 68, 90, [(68, (4.5, -2, 2), (0, 5, 1.2), 22, 0, 0), (90, (5, -2.5, 2.2), (0, 12, 1.2), 22, 0, 0)])
    c.finish()


SCENES = (titan_wall, sky_maelstrom, gale_cannon, comet_fall, earthen_moon, sanctuary_door, elite_water, elite_air, elite_fire,
          elite_earth, elite_hand_cannon, elite_undertow)


def build(only=()) -> None:
    """Builds every cutscene, or only those named in {only} (e.g. `python build_cutscenes.py sanctuary_door`)."""
    (abx.PREVIEW_DIR / "cut").mkdir(parents=True, exist_ok=True)
    for make in SCENES:
        if not only or make.__name__ in only:
            make()
    (abx.PREVIEW_DIR / "cut").rmdir()


if __name__ == "__main__":
    build(tuple(sys.argv[1:]))
