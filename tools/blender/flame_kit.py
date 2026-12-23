"""Fire for Blender-made meshes: the flame textures (orange and blue) and the preview material.

The meshes' vertex colours are only brightness and opacity; the colour comes from these textures, so one mesh serves
orange and blue fire. Written for the Fire Bow of decision 121; since decision 139 the bow, its arrow and the daggers
are drawn in code (client/look/fire), and the Phoenix Dive's firebird (build_phoenix.py) is what still uses this.
"""
from __future__ import annotations

import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bpy  # noqa: E402


# ===================================================================== textures

def periodic_noise(h: int, w: int, rng, sv: float, su: float) -> np.ndarray:
    """Tileable noise: white noise filtered in frequency space (stretched along v by sv/su)."""
    white = rng.standard_normal((h, w))
    fy = np.fft.fftfreq(h)[:, None] * h
    fx = np.fft.fftfreq(w)[None, :] * w
    k = np.sqrt((fy / sv) ** 2 + (fx / su) ** 2)
    filt = 1.0 / np.maximum(k, 0.6) ** 1.6
    n = np.real(np.fft.ifft2(np.fft.fft2(white) * filt))
    return (n - n.mean()) / n.std()


def flame_texture(palette) -> np.ndarray:
    """32 x 64 flame streaks running along v (the length of the mesh), from a small palette."""
    rng = np.random.default_rng(121)
    h, w = 64, 32
    n = 0.65 * periodic_noise(h, w, rng, 2.0, 5.0) + 0.35 * periodic_noise(h, w, rng, 6.0, 12.0)
    # the core half (u < 0.5) stays hot, the flame half (u >= 0.5) is patchy, with see-through gaps
    heat = np.clip(0.5 + 0.34 * n, 0, 1)
    heat[:, : w // 2] = np.clip(0.72 + 0.16 * n[:, : w // 2], 0, 1)
    steps = np.array([p[0] for p in palette])
    cols = np.array([p[1] for p in palette], dtype=np.float64)
    idx = np.clip(np.searchsorted(steps, heat, side="right") - 1, 0, len(palette) - 1)
    rgba = np.zeros((h, w, 4), dtype=np.uint8)
    rgba[..., :3] = cols[idx][..., :3].astype(np.uint8)
    rgba[..., 3] = cols[idx][..., 3].astype(np.uint8)
    # transparent pixels are black, so the added glow pass adds nothing there
    rgba[..., :3] = (rgba[..., :3].astype(np.float64) * (rgba[..., 3:4] / 255.0)).astype(np.uint8)
    return rgba


ORANGE = [(0.0, (0, 0, 0, 0)), (0.28, (110, 18, 6, 120)), (0.4, (190, 44, 10, 200)), (0.52, (238, 96, 20, 235)),
          (0.64, (255, 150, 40, 250)), (0.76, (255, 204, 90, 255)), (0.88, (255, 240, 180, 255)), (0.96, (255, 255, 236, 255))]
BLUE = [(0.0, (0, 0, 0, 0)), (0.28, (10, 22, 110, 120)), (0.4, (18, 52, 190, 200)), (0.52, (32, 104, 240, 235)),
        (0.64, (60, 150, 255, 250)), (0.76, (120, 200, 255, 255)), (0.88, (200, 236, 255, 255)), (0.96, (240, 250, 255, 255))]


def save_png(rgba: np.ndarray, path: Path) -> None:
    from PIL import Image
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(rgba, "RGBA").save(path)


# ===================================================================== preview

def to_blender(m, name: str, frame: int, png: Path) -> bpy.types.Object:
    mesh = bpy.data.meshes.new(name)
    verts = [(-x, z, y) for x, y, z in m.frames[frame]]
    mesh.from_pydata(verts, [], [list(t) for t in m.tris])
    uvl = mesh.uv_layers.new(name="uv")
    col = mesh.color_attributes.new("bright", "FLOAT_COLOR", "POINT")
    for poly in mesh.polygons:
        for li in poly.loop_indices:
            vi = mesh.loops[li].vertex_index
            u, v = m.uv[vi]
            uvl.data[li].uv = (u, 1 - v % 1.0)
    for i, (b, a) in enumerate(m.bright):
        col.data[i].color = (b / 255, b / 255, b / 255, a / 255)
    obj = abx.link(bpy.data.objects.new(name, mesh))
    mat = bpy.data.materials.new(name + "_fire")
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(str(png), check_existing=True)
    tex.interpolation = "Closest"
    attr = nt.nodes.new("ShaderNodeVertexColor")
    attr.layer_name = "bright"
    mul = nt.nodes.new("ShaderNodeMix")
    mul.data_type = "RGBA"
    mul.blend_type = "MULTIPLY"
    mul.inputs["Factor"].default_value = 1.0
    emit = nt.nodes.new("ShaderNodeEmission")
    emit.inputs["Strength"].default_value = 3.0
    transp = nt.nodes.new("ShaderNodeBsdfTransparent")
    mix = nt.nodes.new("ShaderNodeMixShader")
    nt.links.new(tex.outputs["Color"], mul.inputs[6])
    nt.links.new(attr.outputs["Color"], mul.inputs[7])
    nt.links.new(mul.outputs[2], emit.inputs["Color"])
    amul = nt.nodes.new("ShaderNodeMath")
    amul.operation = "MULTIPLY"
    nt.links.new(tex.outputs["Alpha"], amul.inputs[0])
    nt.links.new(attr.outputs["Alpha"], amul.inputs[1])
    nt.links.new(amul.outputs[0], mix.inputs["Fac"])
    nt.links.new(transp.outputs[0], mix.inputs[1])
    nt.links.new(emit.outputs[0], mix.inputs[2])
    nt.links.new(mix.outputs[0], out.inputs[0])
    mesh.materials.append(mat)
    return obj
