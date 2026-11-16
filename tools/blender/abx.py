"""Shared helpers for the Blender build scripts in tools/blender (decision 113).

The scripts run inside Blender's Python: either the `bpy` module from PyPI (see tools/requirements-blender.txt,
`python tools/blender/build_all.py`) or a Blender install (`blender -b -P tools/blender/build_all.py`). Each one models
its subject in a Blender scene, saves that scene as a .blend in tools/blender/blend/ (open it in Blender to look at or
change the model), renders preview pictures with Cycles into tools/blender/previews/, and exports what the mod reads:

- `.abm` animated meshes (assets/avatarbending/models/mesh/): frames of one mesh with the same topology, read by
  `client/render/model/MeshAsset`.
- `.abv` voxel shapes (assets/avatarbending/models/voxel/): the cells of a shape modelled in Blender, read by
  `client/render/model/VoxelAsset`.
- cutscene JSON (assets/avatarbending/cutscene/): the camera of a Blender cutscene, one sample per game tick, read by
  `client/fx/CutsceneTrack`.

All binary files are big-endian (Java's DataInputStream). Coordinates: Blender X right, Y forward, Z up. A model's
Minecraft coordinates are (-X, Z, Y): forward is +z, as in the mod's entity renderers.
"""
from __future__ import annotations

import json
import math
import struct
from pathlib import Path

import bpy
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/avatarbending"
BLEND_DIR = ROOT / "tools/blender/blend"
PREVIEW_DIR = ROOT / "tools/blender/previews"


def reset_scene(name: str) -> bpy.types.Scene:
    """An empty file with one scene called {name}."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = name
    return scene


def setup_render(scene: bpy.types.Scene, width: int = 480, height: int = 270, samples: int = 24) -> None:
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = samples
    scene.cycles.use_denoising = True
    scene.render.resolution_x = width
    scene.render.resolution_y = height
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = "PNG"
    scene.view_settings.view_transform = "AgX"


def sky(scene: bpy.types.Scene, top=(0.32, 0.52, 0.85), bottom=(0.75, 0.84, 0.95), strength: float = 1.0) -> None:
    """A plain gradient sky that also lights the scene."""
    world = bpy.data.worlds.new(scene.name + "_sky")
    scene.world = world
    world.use_nodes = True
    nt = world.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputWorld")
    bg = nt.nodes.new("ShaderNodeBackground")
    grad = nt.nodes.new("ShaderNodeValToRGB")
    sep = nt.nodes.new("ShaderNodeSeparateXYZ")
    tex = nt.nodes.new("ShaderNodeTexCoord")
    grad.color_ramp.elements[0].color = (*bottom, 1)
    grad.color_ramp.elements[1].color = (*top, 1)
    nt.links.new(tex.outputs["Generated"], sep.inputs[0])
    nt.links.new(sep.outputs["Z"], grad.inputs["Fac"])
    nt.links.new(grad.outputs["Color"], bg.inputs["Color"])
    bg.inputs["Strength"].default_value = strength
    nt.links.new(bg.outputs[0], out.inputs[0])


def sun(name: str = "sun", rotation=(0.9, 0.2, 0.6), energy: float = 3.0) -> bpy.types.Object:
    light = bpy.data.lights.new(name, "SUN")
    light.energy = energy
    obj = bpy.data.objects.new(name, light)
    obj.rotation_euler = rotation
    bpy.context.scene.collection.objects.link(obj)
    return obj


def material(name: str, color, emission: float = 0.0, alpha: float = 1.0, roughness: float = 0.6,
        use_vertex_color: bool = False, transmission: float = 0.0) -> bpy.types.Material:
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (*color, 1)
    bsdf.inputs["Roughness"].default_value = roughness
    bsdf.inputs["Alpha"].default_value = alpha
    if transmission > 0:
        bsdf.inputs["Transmission Weight"].default_value = transmission
    if emission > 0:
        bsdf.inputs["Emission Color"].default_value = (*color, 1)
        bsdf.inputs["Emission Strength"].default_value = emission
    if use_vertex_color:
        attr = nt.nodes.new("ShaderNodeVertexColor")
        attr.layer_name = "Col"
        nt.links.new(attr.outputs["Color"], bsdf.inputs["Base Color"])
        nt.links.new(attr.outputs["Alpha"], bsdf.inputs["Alpha"])
    return mat


def link(obj: bpy.types.Object, scene: bpy.types.Scene | None = None) -> bpy.types.Object:
    (scene or bpy.context.scene).collection.objects.link(obj)
    return obj


def box(name: str, size, location=(0, 0, 0), mat: bpy.types.Material | None = None, parent=None) -> bpy.types.Object:
    """An axis-aligned box {size} = (x, y, z) centred on {location}."""
    sx, sy, sz = (s * 0.5 for s in size)
    verts = [(-sx, -sy, -sz), (sx, -sy, -sz), (sx, sy, -sz), (-sx, sy, -sz), (-sx, -sy, sz), (sx, -sy, sz), (sx, sy, sz), (-sx, sy, sz)]
    faces = [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)]
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(verts, [], faces)
    obj = bpy.data.objects.new(name, mesh)
    obj.location = location
    if mat:
        mesh.materials.append(mat)
    if parent:
        obj.parent = parent
    return link(obj)


def empty(name: str, location=(0, 0, 0), parent=None) -> bpy.types.Object:
    obj = bpy.data.objects.new(name, None)
    obj.location = location
    if parent:
        obj.parent = parent
    return link(obj)


def to_mc(v) -> tuple[float, float, float]:
    """Blender (X right, Y forward, Z up) to a model's Minecraft coordinates (forward +z)."""
    return (-v[0], v[2], v[1])


def write_abm(path: Path, uvs, colors, frames_pos, frames_nrm, tris) -> None:
    """An animated mesh: per vertex a UV and an ARGB colour, per frame positions (in model units, |x| < 4) and
    normals, and the triangles. Positions are stored as shorts (1/8192 unit), normals as bytes."""
    path.parent.mkdir(parents=True, exist_ok=True)
    v = len(uvs)
    assert v < 65536, "too many vertices for 16-bit indices"
    out = bytearray()
    out += b"ABM1"
    out += struct.pack(">iii", len(frames_pos), v, len(tris))
    for (u, w), c in zip(uvs, colors):
        out += struct.pack(">ffI", u, w, c)
    for pos, nrm in zip(frames_pos, frames_nrm):
        for p, n in zip(pos, nrm):
            q = [max(-32767, min(32767, round(c * 8192))) for c in p]
            m = [max(-127, min(127, round(c * 127))) for c in n]
            out += struct.pack(">hhhbbb", *q, *m)
    for a, b, c in tris:
        out += struct.pack(">HHH", a, b, c)
    path.write_bytes(bytes(out))


def write_abv(path: Path, size: int, radius: float, cells) -> None:
    """A voxel shape in a {size}^3 grid (centre at size/2), modelled at {radius} cells; per cell x, y, z, the build
    order (0-255), a material region (0-255) and its depth below the surface (cells, 0 = on the surface)."""
    path.parent.mkdir(parents=True, exist_ok=True)
    out = bytearray()
    out += b"ABV1"
    out += struct.pack(">ifi", size, radius, len(cells))
    for c in cells:
        out += struct.pack(">BBBBBB", *c)
    path.write_bytes(bytes(out))


def write_json(path: Path, data) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n")


def save_blend(name: str) -> Path:
    BLEND_DIR.mkdir(parents=True, exist_ok=True)
    path = BLEND_DIR / f"{name}.blend"
    bpy.context.preferences.filepaths.save_version = 0  # no .blend1 backups
    bpy.ops.wm.save_as_mainfile(filepath=str(path), compress=True)
    return path


def render(scene: bpy.types.Scene, path: Path, camera: bpy.types.Object | None = None) -> Path:
    path.parent.mkdir(parents=True, exist_ok=True)
    if camera is not None:
        scene.camera = camera
    scene.render.filepath = str(path)
    bpy.ops.render.render(write_still=True)
    return path


def contact_sheet(images, cols: int, out: Path, labels=None) -> None:
    """Tiles rendered previews into one picture (with an optional caption under each)."""
    from PIL import Image, ImageDraw
    tiles = [Image.open(p).convert("RGB") for p in images]
    w, h = tiles[0].size
    cap = 16 if labels else 0
    rows = math.ceil(len(tiles) / cols)
    sheet = Image.new("RGB", (cols * w, rows * (h + cap)), (16, 16, 20))
    draw = ImageDraw.Draw(sheet)
    for i, t in enumerate(tiles):
        x, y = (i % cols) * w, (i // cols) * (h + cap)
        sheet.paste(t, (x, y))
        if labels:
            draw.text((x + 4, y + h + 2), labels[i], fill=(230, 230, 230))
    out.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(out, quality=84)


def look_at(obj: bpy.types.Object, target: Vector, roll: float = 0.0) -> None:
    """Points a camera (its -Z) at {target} with Z up, then rolls it by {roll} degrees."""
    d = Vector(target) - obj.location
    quat = d.to_track_quat("-Z", "Y")
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = quat
    if roll:
        from mathutils import Quaternion
        obj.rotation_quaternion = quat @ Quaternion((0, 0, 1), math.radians(roll))
