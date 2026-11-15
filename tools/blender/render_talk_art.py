"""Renders the spirit wilds' talk portraits and Koh's jumpscare faces (decision 128) from the Blender models that
build_koh.py and build_wan_shi_tong.py made (tools/blender/blend/koh.blend, wan_shi_tong.blend).

- textures/gui/koh/jumpscare_<face>.png (512 x 512): Koh's face right in front of the camera, a wide lens close up,
  lit from below in the dark with a red rim behind, for each of his four faces (own, monkey, monster, bender: the
  bender face's marks glow);
- textures/gui/sprites/talk/portrait_koh_<face>.png and portrait_wan_shi_tong.png (48 x 48, transparent): the
  speakers' heads for the talk screen.

Run with Blender as a Python module (see tools/requirements-blender.txt):  python tools/blender/render_talk_art.py
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import bpy
from mathutils import Vector
from PIL import Image, ImageFilter
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
BLEND = ROOT / "tools/blender/blend"
TEX = ROOT / "src/main/resources/assets/avatarbending/textures"
TMP = ROOT / "tools/blender/previews/_talk_tmp"
FACES = ("own", "monkey", "monster", "bender")


def look_at(cam, target: Vector):
    d = target - cam.location
    cam.rotation_mode = "QUATERNION"
    cam.rotation_quaternion = d.to_track_quat("-Z", "Y")


def light(name, kind, loc, energy, color, size=1.0, target=None):
    data = bpy.data.lights.new(name, kind)
    data.energy = energy
    data.color = color
    if kind == "AREA":
        data.size = size
    if kind == "SPOT":
        data.spot_size = math.radians(60)
        data.spot_blend = 0.6
    obj = bpy.data.objects.new(name, data)
    bpy.context.scene.collection.objects.link(obj)
    obj.location = loc
    if target is not None:
        look_at(obj, target)
    return obj


def setup(scene, samples, size, transparent):
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.render.resolution_x = size
    scene.render.resolution_y = size
    scene.render.resolution_percentage = 100
    scene.render.film_transparent = transparent
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGBA"
    world = scene.world
    if world is not None and world.node_tree is not None:
        for n in world.node_tree.nodes:
            if n.type == "BACKGROUND":
                n.inputs["Color"].default_value = (0, 0, 0, 1)
                n.inputs["Strength"].default_value = 0.0
    for name in ("ground", "key", "fill"):
        if name in bpy.data.objects:
            bpy.data.objects[name].hide_render = True


def render(scene, path: Path):
    path.parent.mkdir(parents=True, exist_ok=True)
    scene.render.filepath = str(path)
    bpy.ops.render.render(write_still=True)


def koh_face(face: str):
    """Paints the face plate with one of Koh's faces; the bender face also glows."""
    mat = bpy.data.objects["koh_face"].active_material
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    tex = next(n for n in nodes if n.type == "TEX_IMAGE" and n.name == "Image Texture")
    tex.image = bpy.data.images[f"koh_face_{face}.png"]
    out = next(n for n in nodes if n.type == "OUTPUT_MATERIAL")
    bsdf = next(n for n in nodes if n.type == "BSDF_PRINCIPLED")
    for n in [n for n in nodes if n.name.startswith("glow_")]:
        nodes.remove(n)
    if face == "bender":
        g = nodes.new("ShaderNodeTexImage")
        g.name = "glow_tex"
        g.image = bpy.data.images["koh_face_bender_glow.png"]
        e = nodes.new("ShaderNodeEmission")
        e.name = "glow_emit"
        e.inputs["Strength"].default_value = 6.0
        add = nodes.new("ShaderNodeAddShader")
        add.name = "glow_add"
        links.new(g.outputs["Color"], e.inputs["Color"])
        links.new(bsdf.outputs["BSDF"], add.inputs[0])
        links.new(e.outputs["Emission"], add.inputs[1])
        links.new(add.outputs["Shader"], out.inputs["Surface"])
    else:
        links.new(bsdf.outputs["BSDF"], out.inputs["Surface"])


def jumpscare_post(src: Path, dst: Path):
    """Crushed blacks, a cold-red grade, a vignette and film grain: the frame that fills the screen."""
    img = Image.open(src).convert("RGB")
    a = np.asarray(img).astype(np.float32) / 255.0
    a = np.clip((a - 0.04) * 1.25, 0, 1) ** 1.15
    a[..., 0] = np.clip(a[..., 0] * 1.08 + 0.02, 0, 1)
    a[..., 2] = np.clip(a[..., 2] * 0.92, 0, 1)
    h, w = a.shape[:2]
    yy, xx = np.mgrid[0:h, 0:w]
    r = np.sqrt(((xx - w / 2) / (w / 2)) ** 2 + ((yy - h / 2) / (h / 2)) ** 2)
    a *= np.clip(1.25 - 0.75 * r ** 1.6, 0, 1)[..., None]
    rng = np.random.default_rng(1280)
    a = np.clip(a + rng.normal(0, 0.035, a.shape[:2])[..., None], 0, 1)
    out = Image.fromarray((a * 255).astype(np.uint8)).filter(ImageFilter.UnsharpMask(2, 80, 2))
    dst.parent.mkdir(parents=True, exist_ok=True)
    out.save(dst)


def portrait_post(src: Path, dst: Path):
    img = Image.open(src).convert("RGBA").resize((48, 48), Image.LANCZOS)
    dst.parent.mkdir(parents=True, exist_ok=True)
    img.save(dst)


def koh():
    bpy.ops.wm.open_mainfile(filepath=str(BLEND / "koh.blend"))
    scene = bpy.context.scene
    face = bpy.data.objects["koh_face"]
    centre = face.matrix_world.translation.copy()
    cam = bpy.data.objects["cam"]
    # the jumpscare: a wide lens right in front of the face, a little below it, looking up into it
    setup(scene, 64, 512, False)
    cam.data.lens = 24
    cam.location = centre + Vector((0.04, 1.3, -0.28))
    look_at(cam, centre + Vector((0, 0, 0.02)))
    light("under", "SPOT", centre + Vector((0.2, 1.6, -1.6)), 700, (0.75, 0.85, 1.0), target=centre)
    light("rim", "AREA", centre + Vector((0, -2.5, 1.6)), 900, (1.0, 0.12, 0.08), size=2.0, target=centre)
    light("side", "AREA", centre + Vector((-2.2, 1.2, 0.4)), 120, (0.6, 0.7, 0.9), size=1.0, target=centre)
    for f in FACES:
        koh_face(f)
        raw = TMP / f"jumpscare_{f}.png"
        render(scene, raw)
        jumpscare_post(raw, TEX / f"gui/koh/jumpscare_{f}.png")
    # the portraits: the head in three-quarter view, in the dark, transparent round it
    setup(scene, 48, 192, True)
    cam.data.lens = 50
    cam.location = centre + Vector((0.9, 2.1, 0.25))
    look_at(cam, centre + Vector((0, -0.15, -0.05)))
    for f in FACES:
        koh_face(f)
        raw = TMP / f"portrait_koh_{f}.png"
        render(scene, raw)
        portrait_post(raw, TEX / f"gui/sprites/talk/portrait_koh_{f}.png")


def wan_shi_tong():
    bpy.ops.wm.open_mainfile(filepath=str(BLEND / "wan_shi_tong.blend"))
    scene = bpy.context.scene
    owl = bpy.data.objects["owl"]
    # his head is the top of the model
    bb = [owl.matrix_world @ Vector(c) for c in owl.bound_box]
    top = max(v.z for v in bb)
    head = Vector((0, 0, top - 0.9))
    front = max(v.y for v in bb)
    setup(scene, 48, 192, True)
    cam = bpy.data.objects["cam"]
    cam.data.lens = 55
    cam.location = Vector((1.6, front + 4.2, head.z + 0.4))
    look_at(cam, Vector((0, front - 0.9, head.z - 0.15)))
    light("key2", "AREA", Vector((2.5, front + 3, head.z + 2.5)), 500, (1.0, 0.9, 0.75), size=2.5, target=head)
    light("fill2", "AREA", Vector((-3, front + 2, head.z)), 160, (0.55, 0.75, 0.7), size=2.0, target=head)
    light("rim2", "AREA", Vector((0, front - 4, head.z + 1.5)), 300, (0.9, 0.8, 0.5), size=2.0, target=head)
    raw = TMP / "portrait_wan_shi_tong.png"
    render(scene, raw)
    portrait_post(raw, TEX / "gui/sprites/talk/portrait_wan_shi_tong.png")


def main():
    which = sys.argv[1:] or ["koh", "wan_shi_tong"]
    if "koh" in which:
        koh()
    if "wan_shi_tong" in which:
        wan_shi_tong()
    for p in TMP.glob("*.png"):
        p.unlink()
    if TMP.exists():
        TMP.rmdir()


if __name__ == "__main__":
    main()
