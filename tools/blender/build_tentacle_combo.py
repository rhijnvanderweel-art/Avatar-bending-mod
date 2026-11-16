"""Builds the full-moon Water Whip tentacle animations in Blender (decision 115): a four-strike combo that uses both arms
and a resting sway, as the mod's animation JSON files (data/avatarbending/bending_animation/water/tentacle_*.json).

The poses are keyed on a rig whose bones sit in Minecraft's model space (pixels, y down, -z forward, -x = the player's
right; the root empty turns that upright for Blender), one bone per model part, Euler mode XYZ so a pose bone's
rotation is exactly the part's rotation in the game (Z*Y*X). Blender's F-curves do the timing: Bezier arcs between
poses, an exponential ease into each impact and a "back" overshoot out of it. Every tick of every action is then sampled
into the JSON. The rig, its actions and their curves are saved in tools/blender/blend/tentacle_combo.blend, so the
motion can be reworked in Blender's graph editor and exported again with `--from-blend`.

Run with Blender's Python (see build_all.py): `python tools/blender/build_tentacle_combo.py [--from-blend]`.
The preview strip is drawn with tools/pose_preview.py, which uses the game's own pose math.
"""
from __future__ import annotations

import json
import math
import subprocess
import sys
from pathlib import Path

import bpy

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "src/main/resources/data/avatarbending/bending_animation/water"
BLEND = ROOT / "tools/blender/blend/tentacle_combo.blend"
PREVIEW = ROOT / "tools/blender/previews/tentacle_combo.png"

# part pivots in model pixels (HumanoidModel)
PIVOTS = {
    "head": (0, 0, 0), "body": (0, 0, 0), "right_arm": (-5, 2, 0), "left_arm": (5, 2, 0),
    "right_leg": (-1.9, 12, 0), "left_leg": (1.9, 12, 0), "root": (0, 24, 0),
}

C = ("Rotations in degrees (x = pitch: negative lifts an arm/leg forward, y = yaw: positive turns towards the player's "
     "right, z = roll), t in ticks. Made in Blender (tools/blender/build_tentacle_combo.py; do not edit by hand). "
     "attach_arms: the shoulders follow the torso's twist. ")

# Each action: length, layer, events, comment, keys {bone: [(tick, (x, y, z), interpolation into the next key)]}.
# Interpolations: "bez" smooth Bezier, "in" exponential ease into the next key (the strike), "back" overshoot out of it.
ACTIONS = {
    "tentacle_combo_1": dict(length=12, layer="upper", events={"hit": 5}, comment=(
        "Tentacle combo 1 (full moon Water Whip): right diagonal slap. The right arm winds up high behind the shoulder "
        "with the torso turned away, then whips down across the body to the lower left ('hit'), the tentacles on it "
        "slapping where the bender looks, and settles back."), keys={
        "body": [(0, (0, 0, 0), "bez"), (3, (-6, 32, 0), "in"), (5, (8, -30, 0), "back"), (8, (4, -22, 0), "bez"), (12, (0, 0, 0), "bez")],
        "right_arm": [(0, (-25, 0, 20), "bez"), (3, (-168, 18, -12), "in"), (5, (-55, -48, 28), "back"), (8, (-30, -40, 30), "bez"),
                      (12, (-25, 0, 20), "bez")],
        "left_arm": [(0, (-25, 0, -20), "bez"), (3, (-10, 0, -34), "bez"), (5, (-40, 10, -18), "bez"), (12, (-25, 0, -20), "bez")],
        "head": [(0, (0, 0, 0), "bez"), (3, (-4, -12, 0), "bez"), (5, (6, 10, 0), "bez"), (12, (0, 0, 0), "bez")],
    }),
    "tentacle_combo_2": dict(length=12, layer="upper", events={"hit": 5}, comment=(
        "Tentacle combo 2: left backhand. The left arm folds across the chest to the right shoulder, the torso coiled "
        "right, then the arm flings out flat to the left ('hit'), its tentacles lashing sideways through the target."), keys={
        "body": [(0, (0, 0, 0), "bez"), (3, (0, 30, 0), "in"), (5, (4, -34, 0), "back"), (8, (2, -26, 0), "bez"), (12, (0, 0, 0), "bez")],
        "left_arm": [(0, (-25, 0, -20), "bez"), (3, (-85, 62, 18), "in"), (5, (-92, -52, -40), "back"), (8, (-80, -44, -38), "bez"),
                     (12, (-25, 0, -20), "bez")],
        "right_arm": [(0, (-25, 0, 20), "bez"), (3, (-35, -10, 30), "bez"), (5, (-20, 10, 36), "bez"), (12, (-25, 0, 20), "bez")],
        "head": [(0, (0, 0, 0), "bez"), (3, (0, 10, 0), "bez"), (5, (2, -10, 0), "bez"), (12, (0, 0, 0), "bez")],
    }),
    "tentacle_combo_3": dict(length=14, layer="upper", events={"hit": 7}, comment=(
        "Tentacle combo 3: double slam. Both arms rise high overhead as the bender arches back, then both come crashing "
        "down together ('hit'), every tentacle slamming the ground in front, the torso folding forward over them."), keys={
        "body": [(0, (0, 0, 0), "bez"), (4, (-16, 0, 0), "in"), (7, (24, 0, 0), "back"), (10, (16, 0, 0), "bez"), (14, (0, 0, 0), "bez")],
        "right_arm": [(0, (-25, 0, 20), "bez"), (4, (-176, -8, 14), "in"), (7, (-48, 6, 10), "back"), (10, (-40, 4, 12), "bez"),
                      (14, (-25, 0, 20), "bez")],
        "left_arm": [(0, (-25, 0, -20), "bez"), (4, (-176, 8, -14), "in"), (7, (-48, -6, -10), "back"), (10, (-40, -4, -12), "bez"),
                     (14, (-25, 0, -20), "bez")],
        "head": [(0, (0, 0, 0), "bez"), (4, (-14, 0, 0), "bez"), (7, (14, 0, 0), "bez"), (14, (0, 0, 0), "bez")],
    }),
    "tentacle_combo_4": dict(length=16, layer="full", events={"hit": 8}, comment=(
        "Tentacle combo 4 (finisher): spinning sweep. Arms flung out level at the sides, the bender spins a full turn "
        "on the spot, the tentacles sweeping a wide circle that knocks everyone around away ('hit' halfway round)."), keys={
        "root": [(0, (0, 0, 0), "bez"), (2, (0, -20, 0), "in"), (8, (0, 200, 0), "bez"), (12, (0, 340, 0), "bez"), (16, (0, 360, 0), "bez")],
        "body": [(0, (0, 0, 0), "bez"), (2, (-4, -14, 0), "bez"), (8, (6, 8, 0), "bez"), (16, (0, 0, 0), "bez")],
        "right_arm": [(0, (-25, 0, 20), "bez"), (2, (-20, 0, 70), "in"), (6, (-12, 0, 98), "bez"), (12, (-14, 0, 96), "bez"),
                      (16, (-25, 0, 20), "bez")],
        "left_arm": [(0, (-25, 0, -20), "bez"), (2, (-20, 0, -70), "in"), (6, (-12, 0, -98), "bez"), (12, (-14, 0, -96), "bez"),
                     (16, (-25, 0, -20), "bez")],
        "right_leg": [(0, (0, 0, 0), "bez"), (2, (-14, 0, 8), "bez"), (8, (-8, 0, 12), "bez"), (16, (0, 0, 0), "bez")],
        "left_leg": [(0, (0, 0, 0), "bez"), (2, (10, 0, -8), "bez"), (8, (6, 0, -12), "bez"), (16, (0, 0, 0), "bez")],
    }),
    "tentacle_loop": dict(length=40, layer="upper", loop=True, events={}, comment=(
        "Tentacle stance (loop, full moon Water Whip): arms held a little out and forward, slowly rising and falling as "
        "the tentacles on them sway."), keys={
        "right_arm": [(0, (-25, 0, 20), "bez"), (10, (-32, -4, 26), "bez"), (20, (-22, 2, 18), "bez"), (30, (-30, -2, 24), "bez"),
                      (40, (-25, 0, 20), "bez")],
        "left_arm": [(0, (-25, 0, -20), "bez"), (10, (-22, 4, -18), "bez"), (20, (-32, -2, -26), "bez"), (30, (-24, 2, -20), "bez"),
                     (40, (-25, 0, -20), "bez")],
    }),
}

INTERP = {"bez": ("BEZIER", "AUTO"), "in": ("EXPO", "EASE_IN"), "back": ("BACK", "EASE_OUT")}


def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def rig():
    """An armature in model space (pixels) under an empty that stands it upright for Blender."""
    root = bpy.data.objects.new("model_space", None)
    root.rotation_euler = (math.radians(-90), 0, 0)
    root.scale = (1 / 16, 1 / 16, 1 / 16)
    bpy.context.scene.collection.objects.link(root)
    arm_data = bpy.data.armatures.new("player")
    arm = bpy.data.objects.new("player", arm_data)
    arm.parent = root
    bpy.context.scene.collection.objects.link(arm)
    bpy.context.view_layer.objects.active = arm
    bpy.ops.object.mode_set(mode="EDIT")
    for name, (x, y, z) in PIVOTS.items():
        b = arm_data.edit_bones.new(name)
        # pointing along +y (down the part) with no roll: the bone's rest frame is the model frame itself
        b.head = (x, y, z)
        b.tail = (x, y + 6, z)
        b.roll = 0
    bpy.ops.object.mode_set(mode="POSE")
    for pb in arm.pose.bones:
        pb.rotation_mode = "XYZ"
    return arm


def key_actions(arm):
    for name, spec in ACTIONS.items():
        action = bpy.data.actions.new(name)
        action.use_fake_user = True
        arm.animation_data_create()
        arm.animation_data.action = action
        for bone, keys in spec["keys"].items():
            pb = arm.pose.bones[bone]
            for t, rot, _ in keys:
                pb.rotation_euler = tuple(math.radians(a) for a in rot)
                pb.keyframe_insert("rotation_euler", frame=t)
        for fc in fcurves(action):
            bone = fc.data_path.split('"')[1]
            keys = spec["keys"][bone]
            for kp, (_, _, how) in zip(fc.keyframe_points, keys):
                kp.interpolation, mode = INTERP[how]
                if kp.interpolation == "BEZIER":
                    kp.handle_left_type = kp.handle_right_type = "AUTO_CLAMPED"
                else:
                    kp.easing = mode
            fc.update()


def fcurves(action):
    """The action's F-curves (Blender 4.4+ keeps them in layered slots)."""
    if hasattr(action, "fcurves") and len(action.fcurves):
        return list(action.fcurves)
    out = []
    for layer in getattr(action, "layers", []):
        for strip in layer.strips:
            for bag in strip.channelbags:
                out.extend(bag.fcurves)
    return out


def sample(action, length):
    """{bone: [(t, [x, y, z])...]} at every tick, in degrees."""
    curves = {}
    for fc in fcurves(action):
        bone = fc.data_path.split('"')[1]
        curves.setdefault(bone, [None, None, None])[fc.array_index] = fc
    out = {}
    for bone, fcs in curves.items():
        rows = []
        for t in range(length + 1):
            rows.append((t, [round(math.degrees(fc.evaluate(t)), 1) if fc else 0.0 for fc in fcs]))
        out[bone] = rows
    return out


def export(name, spec, samples):
    anim = {"_comment": C + spec["comment"], "length": spec["length"], "layer": spec["layer"], "attach_arms": True,
            "blend_in": 1, "blend_out": 3}
    if spec.get("loop"):
        anim["loop"] = True
    if spec["events"]:
        anim["events"] = spec["events"]
        anim["cues"] = {"hit": "water.tentacle_swing"}
    bones = {}
    for bone, rows in samples.items():
        bones[bone] = [{"t": t, "rot": rot, "ease": "linear"} for t, rot in rows]
    anim["bones"] = bones
    # the first-person arm swings with a third of the motion, so the slaps show without filling the screen
    fp = {}
    for bone in ("right_arm", "left_arm"):
        if bone in samples:
            fp[bone] = [{"t": t, "rot": [round(a * 0.33, 1) for a in rot], "ease": "linear"} for t, rot in samples[bone]]
    if fp:
        anim["first_person"] = fp
    (OUT / f"{name}.json").write_text(json.dumps(anim, indent=2) + "\n")


def build(from_blend: bool = False):
    if from_blend and BLEND.exists():
        bpy.ops.wm.open_mainfile(filepath=str(BLEND))
    else:
        reset()
        arm = rig()
        key_actions(arm)
        BLEND.parent.mkdir(parents=True, exist_ok=True)
        bpy.ops.wm.save_as_mainfile(filepath=str(BLEND))
    for name, spec in ACTIONS.items():
        export(name, spec, sample(bpy.data.actions[name], spec["length"]))
    PREVIEW.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["python3", str(ROOT / "tools/pose_preview.py"), "water/tentacle_combo_1", "water/tentacle_combo_2",
                    "water/tentacle_combo_3", "water/tentacle_combo_4", "--times", "0,3,5,7,10", "--out", str(PREVIEW)], check=True)
    print("tentacle animations:", ", ".join(ACTIONS))


if __name__ == "__main__":
    build("--from-blend" in sys.argv)
