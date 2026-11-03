"""The five characters, built from the repository's Blockbench glTF models (trailer/models/*.gltf).

The glTF files hold a standard player model (head, body, arms, legs, each with its outer layer) and the skin. The head
and arms were exported slightly posed, so each cuboid is straightened around its joint, keeping its exact UVs. Each
character becomes one mesh with rigid vertex groups on a clean armature:

    root (feet) → hips → body → head, arm_r, arm_l ;  hips → leg_r, leg_l

Every bone points straight up with no roll, so a pose bone's Euler XYZ reads as:
    x: pitch (+ swings an arm/leg forward, + tilts the head up, - leans the body forward)
    y: yaw   (+ turns to the character's left)
    z: side  (+ lifts the right arm outward; the left arm goes outward with -)
Characters face +Y at rotation 0. Model scale is the game's (15/16 of a 2-unit model: 1.875 blocks tall).
"""
from __future__ import annotations

import base64
import json
import math
from pathlib import Path

import bpy
import numpy as np
from mathutils import Matrix, Vector

from common import MODELS, OUT

S = 0.9375
BONES = {
    # name: (head, tail, parent)
    "root": ((0, 0, 0), (0, 0, 0.35), None),
    "hips": ((0, 0, 0.75), (0, 0, 0.95), "root"),
    "body": ((0, 0, 0.75), (0, 0, 1.5), "hips"),
    "head": ((0, 0, 1.5), (0, 0, 2.0), "body"),
    "arm_r": ((0.3125, 0, 1.375), (0.3125, 0, 1.55), "body"),
    "arm_l": ((-0.3125, 0, 1.375), (-0.3125, 0, 1.55), "body"),
    "leg_r": ((0.11875, 0, 0.75), (0.11875, 0, 0.95), "hips"),
    "leg_l": ((-0.11875, 0, 0.75), (-0.11875, 0, 0.95), "hips"),
}

CT = {5126: np.float32, 5123: np.uint16, 5121: np.uint8, 5125: np.uint32}
NC = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}


def _acc(d, buf, i):
    a = d["accessors"][i]
    bv = d["bufferViews"][a["bufferView"]]
    off = bv.get("byteOffset", 0) + a.get("byteOffset", 0)
    n = a["count"] * NC[a["type"]]
    return np.frombuffer(buf, dtype=CT[a["componentType"]], count=n, offset=off).reshape(a["count"], NC[a["type"]])


def load_gltf(name):
    """Returns (cuboids, skin_png_bytes). Each cuboid: dict(bone, layer, verts(24x3 Blender coords), uvs, tris)."""
    d = json.load(open(MODELS / f"{name}.gltf"))
    buf = base64.b64decode(d["buffers"][0]["uri"].split(",", 1)[1])
    png = base64.b64decode(d["images"][0]["uri"].split(",", 1)[1])
    nodes = d["nodes"]
    # which scene node holds which mesh, and where it sits
    mesh_nodes = []
    for ni, n in enumerate(nodes):
        if "mesh" in n:
            mesh_nodes.append((n["mesh"], n))
    # world translation of a node (only translations matter at the scene root level here)
    parents = {}
    for ni, n in enumerate(nodes):
        for c in n.get("children", []):
            parents[c] = ni

    def node_world_t(ni):
        t = np.zeros(3)
        while ni is not None:
            t += np.array(nodes[ni].get("translation", [0, 0, 0]))
            ni = parents.get(ni)
        return t

    cuboids = []
    for mi, mesh in enumerate(d["meshes"]):
        ni = next(i for i, n in enumerate(nodes) if n.get("mesh") == mi)
        base_t = node_world_t(ni)
        prim = mesh["primitives"][0]
        P = _acc(d, buf, prim["attributes"]["POSITION"]).astype(float)
        UV = _acc(d, buf, prim["attributes"]["TEXCOORD_0"]).astype(float)
        J = _acc(d, buf, prim["attributes"]["JOINTS_0"])
        Wt = _acc(d, buf, prim["attributes"]["WEIGHTS_0"])
        IDX = _acc(d, buf, prim["indices"]).ravel()
        skin = d["skins"][nodes[ni]["skin"]] if "skin" in nodes[ni] else None
        joint_names = [nodes[j]["name"] for j in skin["joints"]] if skin else []
        ncub = len(P) // 24
        for c in range(ncub):
            sl = slice(c * 24, (c + 1) * 24)
            V = P[sl].copy()
            jn = joint_names[int(J[c * 24][int(np.argmax(Wt[c * 24]))])] if joint_names else nodes[ni]["name"]
            # triangles of this cuboid
            tri = IDX.reshape(-1, 3)
            tri = tri[(tri[:, 0] >= c * 24) & (tri[:, 0] < (c + 1) * 24)] - c * 24
            bone = {"Head": "head", "Body": "body", "Waist": "body", "Right Arm": "arm_r", "Left Arm": "arm_l",
                    "Right Leg": "leg_r", "Left Leg": "leg_l"}[jn]
            # straighten around the joint pivot (in the mesh's own space, glTF axes)
            pivot = {"head": (0, 0.75, 0), "arm_r": (0.3125, 0.625, 0), "arm_l": (-0.3125, 0.625, 0)}.get(bone)
            if pivot is not None:
                pivot = np.array(pivot)
                normals = []
                for a, b, cc in tri:
                    n = np.cross(V[b] - V[a], V[cc] - V[a])
                    nn = np.linalg.norm(n)
                    if nn > 1e-9:
                        normals.append(n / nn)
                normals = np.array(normals)
                R = np.zeros((3, 3))
                for k in range(3):
                    e = np.zeros(3)
                    e[k] = 1
                    R[:, k] = normals[np.argmax(normals @ e)]
                U, _, Vt = np.linalg.svd(R)
                R = U @ Vt
                V = pivot + (V - pivot) @ R      # R^T (v - p) for row vectors
            V = V + base_t
            # glTF (x, y, z) → Blender (x, -z, y)
            Vb = np.stack([V[:, 0], -V[:, 2], V[:, 1]], 1) * S
            ext = np.ptp(Vb, 0)
            cuboids.append(dict(bone=bone, verts=Vb, uvs=UV[sl].copy(), tris=tri, size=ext.prod()))
    # mark outer layers: the larger of two cuboids on the same bone (for the body bone: head excluded)
    by_bone = {}
    for cb in cuboids:
        by_bone.setdefault(cb["bone"], []).append(cb)
    for b, lst in by_bone.items():
        lst.sort(key=lambda c: c["size"])
        for i, cb in enumerate(lst):
            cb["layer"] = "outer" if i == len(lst) - 1 and len(lst) > 1 else "inner"
    return cuboids, png


class Character:
    def __init__(self, name, arm, mesh, mat, skin_img):
        self.name = name
        self.arm = arm
        self.mesh = mesh
        self.mat = mat
        self.skin = skin_img

    def pb(self, bone):
        return self.arm.pose.bones[bone]


def build_armature(name, collection):
    ad = bpy.data.armatures.new(f"{name} Rig")
    arm = bpy.data.objects.new(f"{name}", ad)
    collection.objects.link(arm)
    bpy.context.view_layer.objects.active = arm
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    arm.select_set(True)
    bpy.ops.object.mode_set(mode="EDIT")
    for bn, (h, t, p) in BONES.items():
        eb = ad.edit_bones.new(bn)
        eb.head = Vector(h) * S
        eb.tail = Vector(t) * S
        eb.roll = 0.0
        if p:
            eb.parent = ad.edit_bones[p]
            eb.use_connect = False
    bpy.ops.object.mode_set(mode="OBJECT")
    for pb in arm.pose.bones:
        pb.rotation_mode = "XYZ"
    ad.display_type = "STICK"
    return arm


def skin_material(name, png_path, glow_mask=None, closed_eyes=None):
    """Pixel skin (nearest filtering, cut-out outer layer). Optional glow mask (Avatar State) and closed-eyes skin."""
    m = bpy.data.materials.new(f"{name} Skin")
    m.use_nodes = True
    nt = m.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    N = nt.nodes
    img = bpy.data.images.load(str(png_path), check_existing=True)
    t = N.new("ShaderNodeTexImage"); t.image = img; t.interpolation = "Closest"; t.extension = "CLIP"
    col_out, alpha_out = t.outputs["Color"], t.outputs["Alpha"]
    if closed_eyes is not None:
        img2 = bpy.data.images.load(str(closed_eyes), check_existing=True)
        t2 = N.new("ShaderNodeTexImage"); t2.image = img2; t2.interpolation = "Closest"; t2.extension = "CLIP"
        eyes = N.new("ShaderNodeValue"); eyes.name = "EyesClosed"; eyes.label = "Eyes closed (0/1)"
        eyes.outputs[0].default_value = 0.0
        mx = N.new("ShaderNodeMix"); mx.data_type = "RGBA"
        nt.links.new(eyes.outputs[0], mx.inputs[0])
        nt.links.new(t.outputs["Color"], mx.inputs[6])
        nt.links.new(t2.outputs["Color"], mx.inputs[7])
        col_out = mx.outputs[2]
    bs = N.new("ShaderNodeBsdfPrincipled")
    bs.inputs["Roughness"].default_value = 0.75
    bs.inputs["Specular IOR Level"].default_value = 0.3
    nt.links.new(col_out, bs.inputs["Base Color"])
    shader = bs.outputs[0]
    if glow_mask is not None:
        gm = bpy.data.images.load(str(glow_mask), check_existing=True)
        gm.colorspace_settings.name = "Non-Color"
        tg = N.new("ShaderNodeTexImage"); tg.image = gm; tg.interpolation = "Closest"; tg.extension = "CLIP"
        gv = N.new("ShaderNodeValue"); gv.name = "Glow"; gv.label = "Avatar glow strength"
        gv.outputs[0].default_value = 0.0
        mul = N.new("ShaderNodeMath"); mul.operation = "MULTIPLY"
        nt.links.new(tg.outputs["Color"], mul.inputs[0])
        nt.links.new(gv.outputs[0], mul.inputs[1])
        em = N.new("ShaderNodeEmission")
        em.inputs["Color"].default_value = (0.55, 0.85, 1.0, 1)
        nt.links.new(mul.outputs[0], em.inputs["Strength"])
        add = N.new("ShaderNodeAddShader")
        nt.links.new(shader, add.inputs[0])
        nt.links.new(em.outputs[0], add.inputs[1])
        shader = add.outputs[0]
    gt = N.new("ShaderNodeMath"); gt.operation = "GREATER_THAN"; gt.inputs[1].default_value = 0.5
    nt.links.new(alpha_out, gt.inputs[0])
    tr = N.new("ShaderNodeBsdfTransparent")
    mx2 = N.new("ShaderNodeMixShader")
    nt.links.new(gt.outputs[0], mx2.inputs[0])
    nt.links.new(tr.outputs[0], mx2.inputs[1])
    nt.links.new(shader, mx2.inputs[2])
    out = N.new("ShaderNodeOutputMaterial")
    nt.links.new(mx2.outputs[0], out.inputs["Surface"])
    m.surface_render_method = "DITHERED"
    m.use_backface_culling = False
    return m


def build(name, collection, glow=False):
    cuboids, png = load_gltf(name)
    skin_dir = OUT / "skins"
    skin_dir.mkdir(parents=True, exist_ok=True)
    png_path = skin_dir / f"{name}.png"
    png_path.write_bytes(png)
    glow_path = closed_path = None
    if glow:
        glow_path, closed_path = avatar_textures(png_path)
    arm = build_armature(name.capitalize(), collection)
    verts, faces, uvs, groups = [], [], [], []
    for cb in cuboids:
        o = len(verts)
        verts.extend(cb["verts"].tolist())
        for tri in cb["tris"]:
            faces.append([o + int(i) for i in tri])
        uvs.extend(cb["uvs"].tolist())
        groups.extend([cb["bone"]] * 24)
    me = bpy.data.meshes.new(f"{name} body")
    me.from_pydata(verts, [], faces)
    uvl = me.uv_layers.new(name="UVMap")
    for poly in me.polygons:
        for li in poly.loop_indices:
            vi = me.loops[li].vertex_index
            u, v = uvs[vi]
            uvl.data[li].uv = (u, 1.0 - v)
    me.update()
    ob = bpy.data.objects.new(f"{name.capitalize()} Body", me)
    collection.objects.link(ob)
    for bn in BONES:
        ob.vertex_groups.new(name=bn)
    for vi, g in enumerate(groups):
        ob.vertex_groups[g].add([vi], 1.0, "REPLACE")
    ob.parent = arm
    md = ob.modifiers.new("Rig", "ARMATURE")
    md.object = arm
    mat = skin_material(name.capitalize(), png_path, glow_path, closed_path)
    me.materials.append(mat)
    return Character(name, arm, ob, mat, png_path)


def avatar_textures(png_path):
    """Aang's glow mask (arrow tattoos and eyes) and a closed-eyes copy of his skin."""
    from PIL import Image
    im = np.array(Image.open(png_path).convert("RGBA")).astype(int)
    r, g, b, a = im[..., 0], im[..., 1], im[..., 2], im[..., 3]
    mask = np.zeros(im.shape[:2], np.uint8)
    blue = (b > r + 25) & (a > 0)
    mask[blue] = 255
    # eyes: whites and pupils on the face row
    for x in (9, 10, 13, 14):
        mask[14, x] = 255
    glow = Image.fromarray(np.stack([mask] * 3 + [np.full_like(mask, 255)], -1).astype(np.uint8), "RGBA")
    glow_path = png_path.with_name("aang_glow.png")
    glow.save(glow_path)
    closed = im.copy()
    lid = np.array([0xC9, 0x8C, 0x82, 255])
    for x in (9, 10, 13, 14):
        closed[14, x] = lid
    for x in (8, 15):
        closed[14, x] = np.array([0xE4, 0xA6, 0x9A, 255])
    closed_path = png_path.with_name("aang_closed.png")
    Image.fromarray(closed.astype(np.uint8), "RGBA").save(closed_path)
    return glow_path, closed_path
