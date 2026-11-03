"""Puts the generated voxel world into the Blender scene: terrain, leaves, plants, water and clouds."""
from __future__ import annotations

import math

import bpy
import numpy as np

import look
import world as W
from common import OUT, TEXTURES


def collection(name, parent=None):
    c = bpy.data.collections.new(name)
    (parent or bpy.context.scene.collection).children.link(c)
    return c


def build(w: W.World, scene):
    col = collection("World")
    OUT.mkdir(parents=True, exist_ok=True)
    atlas_path = W.build_atlas(TEXTURES / "atlas.png")
    atlas = look.image(atlas_path, "Block Atlas")
    m_solid = look.block_material("Blocks", atlas)
    m_leaves = look.block_material("Leaves", atlas, cutout=True, leaves=True)
    m_plants = look.block_material("Plants", atlas, cutout=True, leaves=True)
    m_water = look.water_material()
    sway = look.sway_nodes()

    c_t = collection("Terrain", col)
    c_l = collection("Leaves", col)
    c_p = collection("Plants", col)
    solid = W.mesh_blocks(w, lambda B: (B != W.AIR) & (B != W.WATER) & (B != W.OAK_LEAVES) & (B != W.BIRCH_LEAVES))
    v, uv, ao = solid
    for key, (cv, cuv, cao, _) in chunks(v, uv, ao, None).items():
        ob = W.quads_to_object(f"Terrain {key}", cv, cuv, loop_float={"ao": cao}, collection=c_t)
        ob.data.materials.append(m_solid)

    v, uv, ao = W.mesh_blocks(w, lambda B: (B == W.OAK_LEAVES) | (B == W.BIRCH_LEAVES))
    for key, (cv, cuv, cao, _) in chunks(v, uv, ao, None).items():
        ob = W.quads_to_object(f"Leaves {key}", cv, cuv, loop_float={"ao": cao}, point_float={"sway": np.ones(len(cv))}, collection=c_l)
        ob.data.materials.append(m_leaves)
        md = ob.modifiers.new("Waving", "NODES")
        md.node_group = sway
        _set_mod_input(md, "Amplitude", 0.035)

    v, uv, sw = W.mesh_plants(w)
    for key, (cv, cuv, _, csw) in chunks(v, uv, np.ones(len(v)), sw).items():
        ob = W.quads_to_object(f"Plants {key}", cv, cuv, loop_float={"ao": np.ones(len(cv))}, point_float={"sway": csw}, collection=c_p)
        ob.data.materials.append(m_plants)
        md = ob.modifiers.new("Waving", "NODES")
        md.node_group = sway
        _set_mod_input(md, "Amplitude", 0.10)

    v = W.mesh_water(w)
    if len(v):
        ob = W.quads_to_object("Pond", v, None, collection=col)
        ob.data.materials.append(m_water)

    clouds(col)
    return col


CHUNK = 24


def chunks(v, uv, ao, sw):
    """Split quads (groups of 4 vertices) into square chunks so EEVEE can cull what the camera does not see."""
    q = v.reshape(-1, 4, 3)
    cen = q.mean(1)
    kx = np.floor(cen[:, 0] / CHUNK).astype(int)
    ky = np.floor(cen[:, 1] / CHUNK).astype(int)
    out = {}
    keys = kx * 10007 + ky
    for key in np.unique(keys):
        m = keys == key
        mv = np.repeat(m, 4)
        name = f"{kx[m][0]}_{ky[m][0]}"
        out[name] = (v[mv], uv[mv], ao[mv], None if sw is None else sw[mv])
    return out


def _set_mod_input(md, name, value):
    set_mod_input(md, name, value)


def set_mod_input(md, name, value):
    """Set a geometry nodes modifier input by its interface name (Blender 5 keeps them in md.properties.inputs)."""
    for item in md.node_group.interface.items_tree:
        if getattr(item, "name", None) == name and getattr(item, "in_out", None) == "INPUT":
            getattr(md.properties.inputs, item.identifier).value = value
            return item.identifier
    raise KeyError(name)


def clouds(col):
    """Blocky clouds high up, like the game's, slightly translucent and lit by the sun."""
    rng = np.random.default_rng(3)
    verts = []
    z0 = 70.0
    th = 4.0
    for _ in range(60):
        cx, cy = rng.uniform(-260, 260), rng.uniform(-300, 300)
        for _k in range(int(rng.integers(3, 9))):
            w_, h_ = rng.integers(8, 28) * 1.0, rng.integers(8, 24) * 1.0
            x0 = cx + rng.integers(-16, 16) * 2.0
            y0 = cy + rng.integers(-16, 16) * 2.0
            x1, y1 = x0 + w_, y0 + h_
            z1 = z0 + th
            P = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]
            for f in [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)]:
                verts.extend(P[i] for i in f)
    ob = W.quads_to_object("Clouds", np.array(verts, float), None, collection=col)
    m = bpy.data.materials.new("Clouds")
    m.use_nodes = True
    nt = m.node_tree
    look.nodes_clear(nt)
    bs = nt.nodes.new("ShaderNodeBsdfPrincipled")
    bs.inputs["Base Color"].default_value = (1.0, 0.97, 0.94, 1)
    bs.inputs["Roughness"].default_value = 1.0
    bs.inputs["Alpha"].default_value = 0.85
    em = bs.inputs.get("Emission Color")
    if em:
        em.default_value = (1.0, 0.86, 0.72, 1)
        bs.inputs["Emission Strength"].default_value = 0.35
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    nt.links.new(bs.outputs[0], out.inputs["Surface"])
    m.surface_render_method = "BLENDED"
    ob.data.materials.append(m)
    ob.visible_shadow = False
    return ob
