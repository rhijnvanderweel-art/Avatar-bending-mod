"""Three textured props modelled in Blender: the sanctuary doors, Comet Fall's comet and the open wind-staff glider.

The doors and the glider are in Minecraft's own style, as the owner asked: only axis-aligned boxes, like vanilla
entity and item models, measured in texels (1/16 block), with pixel-art textures at 16 texels per block. Curves (the
arch, the horns, the swirls, the fan's edge) are pixel steps. Each box face gets its own spot in the atlas and is
painted texel by texel from where it sits in the model, from small palettes, with sides and undersides a little
darker. The relief on the door is cut from pixel-art height maps into boxes.

The comet keeps its smooth sculpted look. It is modelled in detail and decimated, then its texture is baked with
Cycles: data passes (surface position, normal, part id, ambient occlusion, a ridge mask) go into its UV layout, numpy
paints basalt and molten cracks from them and reduces the result to a small palette. All shapes and patterns are
original.

- **Sanctuary doors**: two leaves of an 8 x 12 round-arched doorway, 12 texels thick, the arch in pixel steps. Vertical
  boards with iron hinge straps, bands and studs. The outside carries an emblem across both leaves, split at x = 0:
  two great bronze horns (raised boxes) rise from dark mouths low on the sides, curve up round the emblem and meet
  under an iron clasp at the top, round a bronze ring with three horn spokes and three raised blue air swirls. The
  inside face has iron bands, a ring pull on each leaf and a smaller swirl. Exported closed, in door-local
  coordinates (hinges at x = -4 and x = +4, z = 0; the outside faces +z). The .abm format stores positions as shorts
  that only reach 4 units, so the door is written at DOOR_EXPORT_SCALE (1/4); the renderer scales it back up by 4.
- **Comet**: a craggy rock about 1 across. It is built from overlapping faceted chunks, with ridges and two sizes of
  fissure, modelled at 80k triangles and decimated to the export budget. Its texture comes from the detailed version.
  `comet_glow` is the additive shell drawn over it: the faces over the lava cracks, lifted slightly, plus a ragged
  flame mantle about 1.15 across. Its texture glows on black, so black adds nothing.
- **Glider**: the wind staff opened. A 2 x 2 texel staff 36 texels long with metal caps and leather grips at
  z = +-0.25, red-orange fan wings of 1-texel cloth on 1-texel ribs (stepped outline, a texel of dihedral, span about
  3.3), a dark hem, a pale stripe following the edge, and a small tail fan.

Writes models/mesh/sanctuary_door_left.abm, sanctuary_door_right.abm, comet.abm, comet_glow.abm and glider.abm, the
textures textures/entity/sanctuary/door.png, comet/rock.png, comet/glow.png and glider/glider.png,
tools/blender/blend/props.blend, and tools/blender/previews/props.jpg (each prop from two angles).
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bmesh  # noqa: E402
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402

TEX = abx.ASSETS / "textures/entity"
MESH = abx.ASSETS / "models/mesh"
DOOR_EXPORT_SCALE = 0.25
ROCK_TEX = 512
GLOW_TEX = 256

# Minecraft model space (x east, y up, z south) to Blender (the inverse of abx.to_mc). It is a proper rotation, so
# faces keep their winding both ways.
MC_TO_BL = Matrix(((-1, 0, 0, 0), (0, 0, 1, 0), (0, 1, 0, 0), (0, 0, 0, 1)))


def bl(x: float, y: float, z: float) -> Vector:
    """A point given in Minecraft model coordinates, in Blender's."""
    return Vector((-x, z, y))


# ---------------------------------------------------------------------------------------------------------------------
# Noise in numpy, for displacing meshes and painting textures from baked positions.

_RNG = np.random.RandomState(1979)
_PERM = np.concatenate([_RNG.permutation(256)] * 2)
_VALS = _RNG.rand(256)
_JIT = _RNG.rand(4096, 3)


def vnoise(p: np.ndarray) -> np.ndarray:
    """Smooth value noise in [0, 1] at points p (..., 3)."""
    pi = np.floor(p).astype(np.int64)
    f = p - pi
    w = f * f * (3 - 2 * f)
    x, y, z = pi[..., 0] & 255, pi[..., 1] & 255, pi[..., 2] & 255

    def h(dx, dy, dz):
        return _VALS[_PERM[_PERM[_PERM[(x + dx) & 255] + ((y + dy) & 255)] + ((z + dz) & 255)]]

    wx, wy, wz = w[..., 0], w[..., 1], w[..., 2]
    x00 = h(0, 0, 0) + (h(1, 0, 0) - h(0, 0, 0)) * wx
    x10 = h(0, 1, 0) + (h(1, 1, 0) - h(0, 1, 0)) * wx
    x01 = h(0, 0, 1) + (h(1, 0, 1) - h(0, 0, 1)) * wx
    x11 = h(0, 1, 1) + (h(1, 1, 1) - h(0, 1, 1)) * wx
    y0 = x00 + (x10 - x00) * wy
    y1 = x01 + (x11 - x01) * wy
    return y0 + (y1 - y0) * wz


def fbm(p: np.ndarray, octaves: int = 4, gain: float = 0.5) -> np.ndarray:
    """Fractal noise centred on 0 (roughly -0.5 .. 0.5)."""
    total, amp, norm = 0.0, 1.0, 0.0
    for o in range(octaves):
        total = total + amp * (vnoise(p * (2.0 ** o) + o * 17.31) - 0.5)
        norm += amp
        amp *= gain
    return total / norm * 1.6


def voronoi_edge(p: np.ndarray, seed: int = 0) -> np.ndarray:
    """F2 - F1 of jittered-grid cells at points p (N, 3): 0 on the borders between cells (cracks), larger inside."""
    cell = np.floor(p).astype(np.int64)
    best1 = np.full(p.shape[:-1], 9.0)
    best2 = np.full(p.shape[:-1], 9.0)
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                c = cell + np.array((dx, dy, dz))
                hsh = (c[..., 0] * 73856093 ^ c[..., 1] * 19349663 ^ c[..., 2] * 83492791 ^ (seed * 2654435761)) & 4095
                d = np.linalg.norm(p - (c + _JIT[hsh] * 0.9 + 0.05), axis=-1)
                closer = d < best1
                best2 = np.where(closer, best1, np.minimum(best2, d))
                best1 = np.where(closer, d, best1)
    return best2 - best1


def smoothstep(a: float, b: float, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def mix(a, b, t):
    """Blends colour arrays/tuples a -> b by t (broadcast over the last axis)."""
    a = np.asarray(a, dtype=np.float64)
    b = np.asarray(b, dtype=np.float64)
    t = np.asarray(t, dtype=np.float64)[..., None] if np.ndim(t) else t
    return a + (b - a) * t


def hexcol(h: str):
    return tuple(int(h[i:i + 2], 16) / 255 for i in (0, 2, 4))


# ---------------------------------------------------------------------------------------------------------------------
# Building geometry in Minecraft coordinates. Faces carry a "part" (what they are made of, for painting) and a "leaf"
# (which door leaf, or which shell of the comet's glow).

class Builder:
    def __init__(self):
        self.bm = bmesh.new()
        self.part = self.bm.faces.layers.float.new("part")
        self.leaf = self.bm.faces.layers.float.new("leaf")

    def vert(self, p) -> bmesh.types.BMVert:
        return self.bm.verts.new(p)

    def face(self, verts, part: int, leaf: int = 0) -> bmesh.types.BMFace:
        f = self.bm.faces.new(verts)
        f[self.part] = part
        f[self.leaf] = leaf
        return f

    def tag(self, part: int | None = None, leaf: int | None = None) -> None:
        for f in self.bm.faces:
            if part is not None:
                f[self.part] = part
            if leaf is not None:
                f[self.leaf] = leaf

    def merge(self, other: "Builder") -> None:
        vmap = {v: self.bm.verts.new(v.co) for v in other.bm.verts}
        for f in other.bm.faces:
            self.face([vmap[v] for v in f.verts], int(round(f[other.part])), int(round(f[other.leaf])))
        other.bm.free()

    def drop_behind(self, z: float, parts=None) -> None:
        """Deletes faces lying wholly behind the plane z (hidden inside the door slab)."""
        dead = [f for f in self.bm.faces if all(v.co.z < z for v in f.verts) and (parts is None or int(round(f[self.part])) in parts)]
        bmesh.ops.delete(self.bm, geom=dead, context="FACES")

    def to_object(self, name: str, flat_parts=(), flat_angle: float = 20.0, smooth_angle: float = 52.0) -> bpy.types.Object:
        """A Blender object (converted to Blender coordinates). Edges are sharp above flat_angle between faces of
        flat parts, above smooth_angle elsewhere, and always between different parts."""
        bm = self.bm
        bm.normal_update()
        for f in bm.faces:
            f.smooth = True
        for e in bm.edges:
            if len(e.link_faces) != 2:
                e.smooth = False
                continue
            a, b = e.link_faces
            pa, pb = int(round(a[self.part])), int(round(b[self.part]))
            limit = flat_angle if (pa in flat_parts or pb in flat_parts) else smooth_angle
            e.smooth = pa == pb and math.degrees(e.calc_face_angle(math.pi)) < limit
        bmesh.ops.transform(bm, matrix=MC_TO_BL, verts=bm.verts[:])
        mesh = bpy.data.meshes.new(name)
        bm.to_mesh(mesh)
        bm.free()
        return abx.link(bpy.data.objects.new(name, mesh))


def band_along(b: Builder, outer, inner, z0: float, z1: float, part: int, leaf: int = 0, keep_under: bool = False) -> None:
    """A flat band on the face between two matching (x, y) polylines, from z0 to z1 (its underside left out unless
    keep_under)."""
    p = Builder()
    o0, o1 = [p.vert((x, y, z0)) for x, y in outer], [p.vert((x, y, z1)) for x, y in outer]
    n0, n1 = [p.vert((x, y, z0)) for x, y in inner], [p.vert((x, y, z1)) for x, y in inner]
    for i in range(len(outer) - 1):
        j = i + 1
        for quad in ((o1[i], o1[j], n1[j], n1[i]), (o0[i], o0[j], o1[j], o1[i]), (n0[i], n1[i], n1[j], n0[j]), (o0[i], n0[i], n0[j], o0[j])):
            p.face(quad, part, leaf)
    p.face((o0[0], o1[0], n1[0], n0[0]), part, leaf)
    p.face((o0[-1], n0[-1], n1[-1], o1[-1]), part, leaf)
    bmesh.ops.recalc_face_normals(p.bm, faces=p.bm.faces[:])
    p.bm.normal_update()
    if not keep_under:
        bmesh.ops.delete(p.bm, geom=[f for f in p.bm.faces if f.normal.z < -0.9], context="FACES")
    b.merge(p)



# ---------------------------------------------------------------------------------------------------------------------
# Baking. One probe material per object emits a data pass, chosen by relinking its output; Cycles bakes it into the UV
# layout (EMIT), or bakes ambient occlusion (AO). Positions are stored as (p - POS_LO) / POS_SPAN.

POS_LO = -8.0
POS_SPAN = 24.0


def probe_material(name: str, bevel_radius: float = 0.03, pointiness: bool = False) -> bpy.types.Material:
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    out.name = "out"
    coord = nt.nodes.new("ShaderNodeTexCoord")
    geo = nt.nodes.new("ShaderNodeNewGeometry")

    def emission(pass_name, socket):
        em = nt.nodes.new("ShaderNodeEmission")
        em.name = "pass_" + pass_name
        nt.links.new(socket, em.inputs["Color"])
        return em

    pos = nt.nodes.new("ShaderNodeVectorMath")
    pos.operation = "MULTIPLY_ADD"
    nt.links.new(coord.outputs["Object"], pos.inputs[0])
    pos.inputs[1].default_value = (1 / POS_SPAN,) * 3
    pos.inputs[2].default_value = (-POS_LO / POS_SPAN,) * 3
    emission("pos", pos.outputs["Vector"])
    nrm = nt.nodes.new("ShaderNodeVectorMath")
    nrm.operation = "MULTIPLY_ADD"
    nt.links.new(geo.outputs["Normal"], nrm.inputs[0])
    nrm.inputs[1].default_value = (0.5, 0.5, 0.5)
    nrm.inputs[2].default_value = (0.5, 0.5, 0.5)
    emission("nrm", nrm.outputs["Vector"])
    attr = nt.nodes.new("ShaderNodeAttribute")
    attr.attribute_name = "part"
    scale = nt.nodes.new("ShaderNodeMath")
    scale.operation = "MULTIPLY"
    nt.links.new(attr.outputs["Fac"], scale.inputs[0])
    scale.inputs[1].default_value = 0.01
    emission("part", scale.outputs[0])
    if pointiness:
        edge_src = geo.outputs["Pointiness"]
    else:
        bevel = nt.nodes.new("ShaderNodeBevel")
        bevel.samples = 8
        bevel.inputs["Radius"].default_value = bevel_radius
        dot = nt.nodes.new("ShaderNodeVectorMath")
        dot.operation = "DOT_PRODUCT"
        nt.links.new(bevel.outputs["Normal"], dot.inputs[0])
        nt.links.new(geo.outputs["Normal"], dot.inputs[1])
        inv = nt.nodes.new("ShaderNodeMath")
        inv.operation = "SUBTRACT"
        inv.inputs[0].default_value = 1.0
        nt.links.new(dot.outputs["Value"], inv.inputs[1])
        gain = nt.nodes.new("ShaderNodeMath")
        gain.operation = "MULTIPLY"
        gain.use_clamp = True
        nt.links.new(inv.outputs[0], gain.inputs[0])
        gain.inputs[1].default_value = 6.0
        edge_src = gain.outputs[0]
    emission("edge", edge_src)
    target = nt.nodes.new("ShaderNodeTexImage")
    target.name = "target"
    nt.nodes.active = target
    set_pass(mat, "pos")
    return mat


def set_pass(mat: bpy.types.Material, name: str) -> None:
    nt = mat.node_tree
    nt.links.new(nt.nodes["pass_" + name].outputs[0], nt.nodes["out"].inputs["Surface"])


def bake(target: bpy.types.Object, size: int, kind: str = "EMIT", samples: int = 1, sources=(), margin: int = 6,
         extrusion: float = 0.04, ray: float = 0.08) -> np.ndarray:
    """Bakes one pass of {target} (from {sources} when given) into a size x size float array (rows top-down)."""
    scene = bpy.context.scene
    img = bpy.data.images.new("bake", size, size, alpha=True, float_buffer=True)
    img.generated_color = (0, 0, 0, 0)
    for slot in target.material_slots:
        node = slot.material.node_tree.nodes["target"]
        node.image = img
        slot.material.node_tree.nodes.active = node
    scene.cycles.samples = samples
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    for s in sources:
        s.select_set(True)
    target.select_set(True)
    bpy.context.view_layer.objects.active = target
    bpy.ops.object.bake(type=kind, margin=margin, margin_type="EXTEND", use_selected_to_active=bool(sources),
                        cage_extrusion=extrusion, max_ray_distance=ray, use_clear=True, target="IMAGE_TEXTURES")
    px = np.empty(size * size * 4, dtype=np.float32)
    img.pixels.foreach_get(px)
    bpy.data.images.remove(img)
    return px.reshape(size, size, 4)[::-1].astype(np.float64)


def bake_all(target, size: int, mats, sources=(), ao_distance: float = 0.5, ao_samples: int = 96, edge_samples: int = 48,
             before_shading=None, after_shading=None, **kw):
    """Position (Minecraft coords), normal (Minecraft coords), part id, coverage, occlusion and edge passes."""
    scene = bpy.context.scene
    scene.world.light_settings.distance = ao_distance
    passes = {}
    for name in ("pos", "nrm", "part"):
        for m in mats:
            set_pass(m, name)
        passes[name] = bake(target, size, samples=1, sources=sources, **kw)
    if before_shading:
        before_shading()
    passes["ao"] = bake(target, size, "AO", samples=ao_samples, sources=sources, **kw)[..., 0]
    for m in mats:
        set_pass(m, "edge")
    passes["edge"] = bake(target, size, samples=edge_samples, sources=sources, **kw)[..., 0]
    if after_shading:
        after_shading()
    for m in mats:
        set_pass(m, "pos")
    p = passes["pos"][..., :3] * POS_SPAN + POS_LO
    n = passes["nrm"][..., :3] * 2 - 1
    return {
        "P": np.stack([-p[..., 0], p[..., 2], p[..., 1]], -1),  # Blender -> Minecraft, as abx.to_mc
        "N": np.stack([-n[..., 0], n[..., 2], n[..., 1]], -1),
        "id": np.round(passes["part"][..., 0] * 100).astype(int),
        "cover": passes["part"][..., 3] > 0.5,
        "ao": np.clip(passes["ao"], 0, 1),
        "edge": np.clip(passes["edge"], 0, 1),
    }


def unwrap(obj: bpy.types.Object, angle: float = 55.0, margin: float = 0.004) -> None:
    """Smart UV projection, islands scaled to one texel density and packed into 0..1."""
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(angle), island_margin=0.0, area_weight=0.0, scale_to_bounds=False)
    bpy.ops.uv.average_islands_scale()
    bpy.ops.uv.pack_islands(margin=margin, rotate=True, shape_method="CONCAVE")
    bpy.ops.object.mode_set(mode="OBJECT")


def shade(albedo, data, ao_floor: float = 0.4, ao_gamma: float = 0.9, highlight=None, edge_gain: float = 0.35):
    """Multiplies the occlusion into a colour and lightens worn edges towards {highlight}."""
    ao = data["ao"] ** ao_gamma
    col = albedo * (ao_floor + (1 - ao_floor) * ao)[..., None]
    if highlight is not None:
        col = mix(col, highlight, np.clip(data["edge"] * edge_gain, 0, 1))
    return col


def save_texture(rgb: np.ndarray, path: Path, colors: int = 64) -> None:
    """Writes an sRGB float image as a PNG with a small palette (flat, pixel-art-like colour areas)."""
    from PIL import Image, ImageFilter
    img = Image.fromarray((np.clip(rgb, 0, 1) * 255 + 0.5).astype(np.uint8), "RGB")
    img = img.filter(ImageFilter.ModeFilter(3)) if colors else img
    img = img.quantize(colors=colors, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).convert("RGB")
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, optimize=True)


def export_abm(obj: bpy.types.Object, path: Path, scale: float = 1.0, leaf: int | None = None):
    """Writes one static frame of a mesh (optionally only the faces of one leaf); per vertex its UV (v flipped to
    texture rows from the top), white, and its corner normal. Returns (triangles, vertices)."""
    mesh = obj.data
    mesh.calc_loop_triangles()
    uvl = mesh.uv_layers.active.data
    cn = mesh.corner_normals
    leaves = mesh.attributes["leaf"].data if leaf is not None else None
    index, uvs, pos, nrm, tris = {}, [], [], [], []
    for lt in mesh.loop_triangles:
        if leaves is not None and round(leaves[lt.polygon_index].value) != leaf:
            continue
        tri = []
        for v, lp in zip(lt.vertices, lt.loops):
            uv = uvl[lp].uv
            n = cn[lp].vector
            key = (v, round(uv[0], 5), round(uv[1], 5), round(n[0], 3), round(n[1], 3), round(n[2], 3))
            i = index.get(key)
            if i is None:
                i = index[key] = len(uvs)
                uvs.append((uv[0], 1 - uv[1]))
                pos.append(tuple(c * scale for c in abx.to_mc(mesh.vertices[v].co)))
                nrm.append(abx.to_mc(n))
            tri.append(i)
        tris.append(tuple(tri))
    worst = max(abs(c) for p in pos for c in p)
    assert worst < 4.0, f"{path.name}: a position reaches {worst:.2f}, past the format's 4 units"
    abx.write_abm(path, uvs, [0xFFFFFFFF] * len(uvs), [pos], [nrm], tris)
    print(f"{path.name}: {len(tris)} triangles, {len(uvs)} vertices")
    return len(tris), len(uvs)


def textured_material(name: str, png: Path, additive: bool = False, strength: float = 1.0) -> bpy.types.Material:
    """The look in the game: the texture, nearest-filtered, lit by the scene (or added on top, for glow)."""
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(str(png), check_existing=True)
    tex.interpolation = "Closest"
    if additive:
        em = nt.nodes.new("ShaderNodeEmission")
        em.inputs["Strength"].default_value = strength
        nt.links.new(tex.outputs["Color"], em.inputs["Color"])
        clear = nt.nodes.new("ShaderNodeBsdfTransparent")
        add = nt.nodes.new("ShaderNodeAddShader")
        nt.links.new(clear.outputs[0], add.inputs[0])
        nt.links.new(em.outputs[0], add.inputs[1])
        nt.links.new(add.outputs[0], out.inputs["Surface"])
    else:
        bsdf = nt.nodes.new("ShaderNodeBsdfPrincipled")
        bsdf.inputs["Roughness"].default_value = 0.85
        bsdf.inputs["Specular IOR Level"].default_value = 0.15
        nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
        nt.links.new(bsdf.outputs[0], out.inputs["Surface"])
    return mat


def use_material(obj: bpy.types.Object, mat: bpy.types.Material) -> None:
    obj.data.materials.clear()
    obj.data.materials.append(mat)


def select_only(obj: bpy.types.Object) -> None:
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj


# ---------------------------------------------------------------------------------------------------------------------
# Minecraft-style models (the doors and the glider): only axis-aligned boxes, measured in texels (1/16 block), every
# face textured at 16 texels per block. Each face gets its own spot in the atlas and is painted texel by texel from
# where that texel sits in the model, so patterns run on across neighbouring faces. Faces wholly hidden against other
# boxes are left out.

NORMALS = {"+x": (1, 0, 0), "-x": (-1, 0, 0), "+y": (0, 1, 0), "-y": (0, -1, 0), "+z": (0, 0, 1), "-z": (0, 0, -1)}


def face_corners(lo, hi, d: str):
    """A box face's corners, counter-clockwise seen from outside, starting bottom-left (top faces: north is up)."""
    x0, y0, z0 = lo
    x1, y1, z1 = hi
    return {
        "+z": ((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)),
        "-z": ((x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)),
        "+x": ((x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)),
        "-x": ((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)),
        "+y": ((x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)),
        "-y": ((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)),
    }[d]


def texel_points(c: np.ndarray) -> np.ndarray:
    """The centres of a face's texels (rows from its top edge down), in model texels."""
    w = int(round(np.linalg.norm(c[1] - c[0])))
    h = int(round(np.linalg.norm(c[3] - c[0])))
    i = (np.arange(w) + 0.5) / w
    j = (np.arange(h) + 0.5) / h
    return c[3] + (c[2] - c[3]) * i[None, :, None] + (c[0] - c[3]) * j[:, None, None]


class BoxModel:
    """Boxes in texel coordinates, each with a tag its painter reads."""

    def __init__(self, name: str):
        self.name = name
        self.boxes = []

    def box(self, lo, hi, tag) -> None:
        lo, hi = tuple(int(v) for v in lo), tuple(int(v) for v in hi)
        assert all(a < b for a, b in zip(lo, hi)), (lo, hi)
        self.boxes.append((lo, hi, tag))

    def faces(self):
        """(corners, direction, box) of every face not wholly covered by other boxes. A face partly covered, whose
        open part is a rectangle, is cut down to that rectangle (the surface is the same, minus hidden texels)."""
        lo = np.min([b[0] for b in self.boxes], axis=0) - 1
        hi = np.max([b[1] for b in self.boxes], axis=0) + 1
        occ = np.zeros(hi - lo, dtype=bool)
        for a, b, _ in self.boxes:
            occ[a[0] - lo[0]:b[0] - lo[0], a[1] - lo[1]:b[1] - lo[1], a[2] - lo[2]:b[2] - lo[2]] = True
        out = []
        for box in self.boxes:
            for d, n in NORMALS.items():
                c = np.array(face_corners(box[0], box[1], d), dtype=float)
                cell = np.floor(texel_points(c) + np.array(n) * 0.5).astype(int) - lo
                visible = ~occ[cell[..., 0], cell[..., 1], cell[..., 2]]
                if not visible.any():
                    continue
                rows, cols = np.nonzero(visible.any(axis=1))[0], np.nonzero(visible.any(axis=0))[0]
                r0, r1, c0, c1 = rows[0], rows[-1] + 1, cols[0], cols[-1] + 1
                if visible[r0:r1, c0:c1].all() and (r1 - r0, c1 - c0) != visible.shape:
                    h, w = visible.shape
                    across, down = (c[2] - c[3]) / w, (c[0] - c[3]) / h
                    top_left = c[3] + across * c0 + down * r0
                    c = np.array([top_left + down * (r1 - r0), top_left + down * (r1 - r0) + across * (c1 - c0),
                                  top_left + across * (c1 - c0), top_left])
                out.append((c, d, box))
        return out


def rectangles(mask: np.ndarray):
    """Covers a boolean (rows, columns) mask with few rectangles (r0, c0, r1, c1), half-open: greedy runs grown
    downwards, read along rows or along columns, whichever needs fewer."""
    def greedy(m):
        m = m.copy()
        out = []
        rows, cols = m.shape
        for r in range(rows):
            c = 0
            while c < cols:
                if not m[r, c]:
                    c += 1
                    continue
                c1 = c
                while c1 < cols and m[r, c1]:
                    c1 += 1
                r1 = r + 1
                while r1 < rows and m[r1, c:c1].all():
                    r1 += 1
                m[r:r1, c:c1] = False
                out.append((r, c, r1, c1))
                c = c1
        return out
    a = greedy(mask)
    b = [(c0, r0, c1, r1) for r0, c0, r1, c1 in greedy(mask.T)]
    return a if len(a) <= len(b) else b


def skyline_pack(sizes, width: int):
    """Packs rectangles (w, h) into a strip {width} wide, tallest first, each where its top ends lowest (a skyline
    packer). Returns the positions and the height used."""
    order = sorted(range(len(sizes)), key=lambda k: (-sizes[k][1], -sizes[k][0]))
    sky = [(0, 0, width)]  # segments (x, y, w) of the skyline, left to right
    pos = [None] * len(sizes)
    top = 0
    for k in order:
        w, h = sizes[k]
        best = None
        for i in range(len(sky)):
            x = sky[i][0]
            if x + w > width:
                break
            y, j, right = 0, i, x
            while right < x + w:
                y = max(y, sky[j][1])
                right = sky[j][0] + sky[j][2]
                j += 1
            if best is None or y + h < best[0]:
                best = (y + h, y, x)
        if best is None:
            return pos, 10 ** 9
        _, y, x = best
        pos[k] = (x, y)
        cut = []
        for sx, sy, sw in sky:
            if sx + sw <= x or sx >= x + w:
                cut.append((sx, sy, sw))
                continue
            if sx < x:
                cut.append((sx, sy, x - sx))
            if sx + sw > x + w:
                cut.append((x + w, sy, sx + sw - x - w))
        cut.append((x, y + h, w))
        sky = []
        for seg in sorted(cut):
            if sky and sky[-1][1] == seg[1] and sky[-1][0] + sky[-1][2] == seg[0]:
                sky[-1] = (sky[-1][0], seg[1], sky[-1][2] + seg[2])
            else:
                sky.append(seg)
        top = max(top, y + h)
    return pos, top


def realize(models, painter, shade, png: Path, filler=(0.1, 0.08, 0.07)):
    """Paints every visible face of {models} into one atlas (16 texels per block, the smallest power-of-two size that
    holds them) and builds one flat-shaded Blender object per model, in blocks. Returns the objects."""
    faces = [(m, f) for m in models for f in m.faces()]
    sizes = [(int(round(np.linalg.norm(c[1] - c[0]))), int(round(np.linalg.norm(c[3] - c[0])))) for _, (c, _, _) in faces]
    for w, h in ((64, 64), (128, 64), (128, 128), (256, 128), (256, 256), (512, 256), (512, 512), (1024, 512)):
        pos, used = skyline_pack(sizes, w)
        if used <= h and max(s[0] for s in sizes) <= w:
            break
    img = np.zeros((h, w, 3)) + filler
    meshes = {m.name: ([], [], []) for m in models}
    for (m, (c, d, box)), (u, v), (fw, fh) in zip(faces, pos, sizes):
        img[v:v + fh, u:u + fw] = np.clip(painter(box[2], d, texel_points(c), box) * shade[d], 0, 1)
        verts, quads, uvs = meshes[m.name]
        base = len(verts)
        verts.extend(bl(*(corner / 16)) for corner in c)
        quads.append((base, base + 1, base + 2, base + 3))
        uvs.extend(((u / w, 1 - (v + fh) / h), ((u + fw) / w, 1 - (v + fh) / h), ((u + fw) / w, 1 - v / h), (u / w, 1 - v / h)))
    from PIL import Image
    png.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray((img * 255 + 0.5).astype(np.uint8), "RGB").save(png, optimize=True)
    objs = []
    for m in models:
        verts, quads, uvs = meshes[m.name]
        mesh = bpy.data.meshes.new(m.name)
        mesh.from_pydata(verts, [], quads)
        layer = mesh.uv_layers.new(name="UVMap")
        for poly in mesh.polygons:
            poly.use_smooth = False
            for li in poly.loop_indices:
                layer.data[li].uv = uvs[mesh.loops[li].vertex_index]
        objs.append(abx.link(bpy.data.objects.new(m.name, mesh)))
    print(f"{png.name}: {w} x {h} texels, {len(faces)} faces")
    return objs


def hexes(*codes):
    return np.array([hexcol(c) for c in codes])


# ---------------------------------------------------------------------------------------------------------------------
# The sanctuary doors. Door-local texels: x across (-64 .. 64), y up (0 .. 192), z out of the doorway (the outside
# face at z = +6). Each leaf is a slab stepped along the round arch, with pixel-art relief on both faces: iron bands
# 1 texel proud, the emblem's swirl bosses 1, the horns 2 (at 2-texel steps) and their clamps and the clasp 3.

DOOR_T = 6
EMBLEM = (0.0, 104.0)
STRAP_Y = (25, 76, 118)
STRAP_LEN = (18, 16, 17)
SWIRL_AT = ((-16.0, 115.0, 1), (16.0, 115.0, -1), (0.0, 87.0, 1))
WOOD = hexes("3d2716", "553820", "6b4a2b", "815a34", "966c3f")
WOOD_GAP = hexcol("2a190c")
IRON = hexes("222227", "393941", "53535d", "787884", "a3a3ad")
RUST = hexcol("6b3c20")
BRONZE = hexes("5a3612", "7f5220", "a46c2c", "c99242", "e9c06d")
VERDIGRIS = hexcol("4f8a6c")
BLUE = hexes("132a58", "1e438c", "3366bd", "5e96db", "b0dbf7")
MOUTH = hexcol("170e08")
DOOR_SHADE = {"+z": 1.0, "-z": 1.0, "+y": 1.0, "-y": 0.7, "+x": 0.84, "-x": 0.84}


def arch_heights() -> np.ndarray:
    """The leaf height (texels) of each texel column, x = -64 .. 63: the round arch as pixel steps."""
    xc = (np.arange(128) - 64 + 0.5) / 16
    return np.round(16 * (8 + np.sqrt(np.maximum(0.0, 16 - xc * xc)))).astype(int)


def boards(seed: int):
    """Shade indices of vertical boards: streaky grain, a dark joint between boards, a few knots, grime at the foot."""
    rng = np.random.RandomState(seed)
    idx = np.zeros((192, 128), dtype=int)
    tones = rng.choice([1, 2, 2, 3], size=8)
    for cx in range(128):
        y = 0
        while y < 192:
            run = rng.randint(3, 12)
            idx[y:y + run, cx] = tones[cx // 16] + rng.choice([-1, 0, 0, 0, 1])
            y += run
    for board in range(8):
        for _ in range(2):
            kx, ky = board * 16 + rng.randint(4, 11), rng.randint(20, 170)
            idx[ky:ky + 2, kx:kx + 2] = 0
            idx[ky + 2, kx] = idx[ky - 1, kx + 1] = 1
    idx[:4] -= (rng.rand(4, 128) < 0.6)
    col = WOOD[np.clip(idx, 0, 4)]
    for cx in range(128):
        if (cx < 64 and cx % 16 == 15) or (cx >= 64 and cx % 16 == 0):
            col[:, cx] = WOOD_GAP
    return col


def stud(col, x: int, y: int) -> None:
    col[y + 1, x + 64], col[y + 1, x + 65] = IRON[4], IRON[3]
    col[y, x + 64], col[y, x + 65] = IRON[3], IRON[0]


def iron_band(col, lvl, x0: int, x1: int, y0: int, y1: int, studs=(), level: int = 1, rng=None) -> None:
    """An iron strap, a texel proud: lit along its top, shadowed along its foot, a few rust pixels, round studs."""
    col[y0:y1, x0 + 64:x1 + 64] = IRON[2]
    col[y1 - 1, x0 + 64:x1 + 64] = IRON[3]
    col[y0, x0 + 64:x1 + 64] = IRON[1]
    if rng is not None:
        for _ in range((x1 - x0) // 10):
            col[rng.randint(y0 + 1, y1 - 1), rng.randint(x0, x1) + 64] = RUST
    lvl[y0:y1, x0 + 64:x1 + 64] = np.maximum(lvl[y0:y1, x0 + 64:x1 + 64], level)
    for sx in studs:
        stud(col, sx, (y0 + y1) // 2 - 1)


def shade_edges(col, mask, palette) -> None:
    """Pixel-art shading of a shape: base inside, lit where it meets the outside above or to the left, dark below or
    to the right."""
    up = np.zeros_like(mask)
    up[:-1] = mask[1:]
    down = np.zeros_like(mask)
    down[1:] = mask[:-1]
    left = np.zeros_like(mask)
    left[:, 1:] = mask[:, :-1]
    right = np.zeros_like(mask)
    right[:, :-1] = mask[:, 1:]
    col[mask] = palette[2]
    col[mask & (~down | ~right)] = palette[1]
    col[mask & (~up | ~left)] = palette[3]


def texel_grid():
    y, x = np.mgrid[0:192, 0:128]
    return x - 64 + 0.5, y + 0.5


def swirl_disc(col, lvl, cx: float, cy: float, r: float, turn: int, level: int = 1) -> None:
    """A blue boss with a pale spiral winding into its heart."""
    x, y = texel_grid()
    disc = np.hypot(x - cx, y - cy) < r
    shade_edges(col, disc, BLUE[[0, 0, 1, 1, 1]])
    lvl[disc] = np.maximum(lvl[disc], level)
    spiral = np.zeros_like(disc)
    for t in np.linspace(0, 1, 400):
        a = 0.6 + turn * 2.25 * 2 * math.pi * t
        rr = 1.2 + (r - 3.0) * t
        spiral |= np.hypot(x - (cx + rr * math.cos(a)), y - (cy + rr * math.sin(a))) < 0.85
    spiral &= disc
    col[spiral] = BLUE[3]
    top = spiral.copy()
    top[:-1] &= ~spiral[1:]
    col[top] = BLUE[4]
    col[(np.abs(x - cx) < 1) & (np.abs(y - cy) < 1)] = BLUE[4]


def horn_samples(s: int):
    """Points (x, y, half width) along one great horn (s = -1 left, +1 right), from the clasp at the top round the rim
    and out to its mouth; and the mouth (centre, axis, radius)."""
    cx, cy = EMBLEM
    pts = []
    for k in range(70):
        th = math.radians(90 + 110 * k / 69)
        pts.append((cx - s * 42 * math.cos(th), cy + 42 * math.sin(th), 3.3 + 1.1 * k / 69))
    th = math.radians(200)
    p0 = np.array(pts[-1][:2])
    tan0 = np.array((s * math.sin(th), math.cos(th)))
    p3 = np.array((s * 50.0, 49.0))
    axis = np.array((s * 0.45, -0.89)) / math.hypot(0.45, 0.89)
    p1, p2 = p0 + tan0 * 13, p3 - axis * 14
    for t in np.linspace(0, 1, 50)[1:]:
        p = p0 * (1 - t) ** 3 + p1 * 3 * t * (1 - t) ** 2 + p2 * 3 * t * t * (1 - t) + p3 * t ** 3
        pts.append((p[0], p[1], 4.4 + 0.6 * min(1.0, t / 0.6) + 3.8 * max(0.0, (t - 0.6) / 0.4) ** 2.2))
    return np.array(pts), (p3, axis, pts[-1][2])


def emblem(col, lvl) -> None:
    """The bronze emblem across both leaves: the inner ring with three horn spokes and three swirls drawn on the
    boards, the two great horns raised (at 2-texel steps) with dark mouths, iron clamps, the clasp at the top."""
    x, y = texel_grid()
    cx, cy = EMBLEM
    d = np.hypot(x - cx, y - cy)
    ring = (d >= 33.5) & (d < 36.0)
    col[ring] = BRONZE[2]
    col[ring & (d >= 35.0) & (y > cy)] = BRONZE[3]
    col[ring & (d < 34.5) & (y < cy)] = BRONZE[1]
    for ang in (90, 210, 330):
        u = np.array((math.cos(math.radians(ang)), math.sin(math.radians(ang))))
        along = (x - cx) * u[0] + (y - cy) * u[1]
        across = np.abs(-(x - cx) * u[1] + (y - cy) * u[0])
        flare = 1.1 + np.clip((27.5 - along) / 3.0, 0, 1) * 1.2
        spoke = (along > 23.5) & (along < 34) & (across < flare)
        col[spoke] = BRONZE[2]
        col[spoke & (across < 0.6) & (along > 26)] = BRONZE[3]
        col[spoke & (along < 25) & (across < 1.1)] = MOUTH
    for sx, sy, turn in SWIRL_AT:
        swirl_disc(col, lvl, sx, sy, 12.5, turn)
    # the horns, on a grid of 2 x 2 texel cells
    gx, gy = x[::2, ::2] + 0.5, y[::2, ::2] + 0.5
    horn = np.zeros(gx.shape, dtype=bool)
    mouth = np.zeros(gx.shape, dtype=bool)
    clamps = np.zeros(gx.shape, dtype=bool)
    for s in (-1, 1):
        pts, (p3, axis, rm) = horn_samples(s)
        side = (gx * s) > 0
        dist = np.min(np.hypot(gx[..., None] - pts[:, 0], gy[..., None] - pts[:, 1]) - pts[:, 2], axis=-1)
        horn |= side & (dist <= 0.3)
        mc = p3 - axis * 1.5
        mouth |= side & (np.hypot(gx - mc[0], gy - mc[1]) < rm * 0.62)
        for k in (22, 48, 92):
            px, py, hw = pts[k]
            tx, ty = pts[k + 1][0] - pts[k - 1][0], pts[k + 1][1] - pts[k - 1][1]
            tl = math.hypot(tx, ty)
            along = np.abs(((gx - px) * tx + (gy - py) * ty) / tl)
            clamps |= side & (along < 1.6) & (np.hypot(gx - px, gy - py) < hw + 1.6)
    clamps &= horn
    cells = lambda m: np.repeat(np.repeat(m, 2, axis=0), 2, axis=1)  # noqa: E731
    horn_t, mouth_t, clamp_t = cells(horn), cells(mouth), cells(clamps)
    shade_edges(col, horn_t, BRONZE)
    rng = np.random.RandomState(7)
    speck = horn_t & (rng.rand(*horn_t.shape) < 0.012)
    col[speck] = VERDIGRIS
    lvl[horn_t] = np.maximum(lvl[horn_t], 2)
    col[mouth_t] = MOUTH
    lvl[mouth_t] = 1
    shade_edges(col, clamp_t, IRON)
    lvl[clamp_t] = 3
    clasp = (np.abs(x) < 6) & (y > 141) & (y < 151)
    shade_edges(col, clasp, IRON)
    col[clasp & (np.abs(x) < 1) & (np.abs(y - 146) < 1)] = IRON[4]
    lvl[clasp] = 3


def door_canvases():
    """The pixel art of both faces: colours (192, 128, 3) and relief levels (192, 128), row 0 at the foot."""
    heights = arch_heights()
    rng = np.random.RandomState(31)
    front, back = boards(115), boards(116)
    flv, blv = np.zeros((192, 128), dtype=int), np.zeros((192, 128), dtype=int)
    for col in (front, back):
        for cx, h in enumerate(heights):
            col[h - 3, cx], col[h - 2, cx], col[h - 1, cx] = IRON[1], IRON[2], IRON[3]
            if cx % 11 == 5:
                col[h - 2, cx] = IRON[4]
    # outside: hinge straps with spear tips, a low band, the emblem
    for s in (-1, 1):
        for yc, length in zip(STRAP_Y, STRAP_LEN):
            hinge = -64 if s < 0 else 64
            reach = length - 4
            x0, x1 = (hinge, hinge + reach) if s < 0 else (hinge - reach, hinge)
            iron_band(front, flv, x0, x1, yc - 3, yc + 3, rng=rng)
            for k in range(4):  # the spear tip narrows a texel a side per column
                tx = hinge + s * -(reach + k) - (1 if s > 0 else 0)
                y0, y1 = yc - 3 + (k + 1) // 2, yc + 3 - (k + 1) // 2
                front[y0:y1, tx + 64] = IRON[2]
                front[y1 - 1, tx + 64] = IRON[3]
                flv[y0:y1, tx + 64] = 1
            for sxo in (3, 8, reach):
                stud(front, hinge - s * sxo - (2 if s > 0 else 0), yc - 1)
    iron_band(front, flv, -64, 64, 11, 17, studs=range(-60, 60, 12), rng=rng)
    emblem(front, flv)
    # inside: three bands, a ring pull on each leaf, a small swirl
    for yc in STRAP_Y:
        iron_band(back, blv, -64, 64, yc - 3, yc + 3, studs=[x for x in range(-60, 61, 14) if abs(x) > 3], rng=rng)
    x, y = texel_grid()
    for s in (-1, 1):
        plate = (np.abs(x - s * 11) < 2) & (np.abs(y - 94) < 2)
        shade_edges(back, plate, IRON)
        blv[plate] = 1
        d = np.hypot(x - s * 11, y - 87.5)
        ring = (d > 2.4) & (d < 4.4) & ~plate
        shade_edges(back, ring, IRON[[0, 1, 3, 4, 4]])
        blv[ring] = 2
    swirl_disc(back, blv, 0.0, 158.0, 9.5, -1)
    for col, lvl in ((front, flv), (back, blv)):
        above = np.arange(192)[:, None] >= heights[None, :]
        col[above] = 0
        lvl[above] = 0
    return heights, front, flv, back, blv


def door_leaf_model(leaf: int, heights, flv, blv) -> BoxModel:
    """One leaf: the slab in steps under the arch, and the relief of both faces cut to this leaf's half."""
    m = BoxModel(("sanctuary_door_left", "sanctuary_door_right")[leaf])
    cols = np.arange(64) if leaf == 0 else np.arange(64, 128)
    hs = heights[cols]
    levels = sorted(set(hs.tolist()))
    x_lo, x_hi = (-64, 0) if leaf == 0 else (0, 64)
    m.box((x_lo, 0, -DOOR_T), (x_hi, levels[0], DOOR_T), "slab")
    for below, level in zip(levels, levels[1:]):
        inside = cols[hs >= level] - 64
        m.box((inside.min(), below, -DOOR_T), (inside.max() + 1, level, DOOR_T), "slab")
    # relief: one box per rectangle of equal height, standing on the face
    for lvl, z0, step in ((flv, DOOR_T, 1), (blv, -DOOR_T, -1)):
        half = lvl[:, cols]
        for level in range(1, half.max() + 1):
            for r0, c0, r1, c1 in rectangles(half == level):
                za, zb = z0, z0 + step * level
                m.box((cols[c0] - 64, r0, min(za, zb)), (cols[c1 - 1] - 63, r1, max(za, zb)), "front" if step > 0 else "back")
    return m


def door_painter(front, back, heights):
    rng = np.random.RandomState(5)
    edge_grain = WOOD[np.clip(2 + rng.choice([-1, 0, 0, 1], size=(16, 192)), 0, 4)]
    straps = np.zeros(192, dtype=bool)
    for yc in STRAP_Y:
        straps[yc - 3:yc + 3] = True

    def paint(tag, d, pts, box):
        n = np.array(NORMALS[d])
        q = np.floor(pts - n * 0.5).astype(int)
        x, y, z = q[..., 0], np.clip(q[..., 1], 0, 191), q[..., 2]
        if tag == "front" or (tag == "slab" and d == "+z"):
            return front[y, x + 64]
        if tag == "back" or (tag == "slab" and d == "-z"):
            return back[y, x + 64]
        if d == "+y":  # the iron capping the arch's steps
            out = np.zeros(pts.shape) + IRON[2]
            out[np.abs(z + 0.5) > DOOR_T - 1.5] = IRON[3]
            return out
        if d == "-y":  # the foot: end grain
            out = WOOD[np.clip(1 + (np.abs(z) + x) % 3 // 2, 0, 4)]
            return out
        meeting = np.all(np.abs(pts[..., 0]) < 1e-6)
        if not meeting and box[0][1] >= heights.min():  # a riser of the stepped arch
            return np.zeros(pts.shape) + IRON[2]
        out = edge_grain[np.clip(z + 8, 0, 15), y]
        if not meeting:
            out[straps[y]] = IRON[2]
        return out
    return paint


def make_door():
    """Builds, paints and exports the two door leaves; returns them (origins on their hinges) for the previews."""
    heights, front, flv, back, blv = door_canvases()
    models = [door_leaf_model(leaf, heights, flv, blv) for leaf in (0, 1)]
    leaves = realize(models, door_painter(front, back, heights), DOOR_SHADE, TEX / "sanctuary/door.png")
    counts = []
    for leaf, (obj, model) in enumerate(zip(leaves, models)):
        counts.append(export_abm(obj, MESH / f"{obj.name}.abm", DOOR_EXPORT_SCALE) + (len(model.boxes),))
        hinge = bl(-4 if leaf == 0 else 4, 0, 0)
        for v in obj.data.vertices:
            v.co -= hinge
        obj.location = hinge
        use_material(obj, textured_material(obj.name, TEX / "sanctuary/door.png"))
    return leaves, counts


# ---------------------------------------------------------------------------------------------------------------------
# The comet. The rock is star-shaped around its middle: along each direction its surface lies where the furthest of a
# few overlapping faceted chunks ends (each chunk the inside of a set of random planes), roughened, with fissures cut
# in along the borders of two sizes of Voronoi cell. The glow and the textures read the same fields.

ROCK_TRIS = 2990
GLOW_TRIS = 2990
MANTLE_R = 0.575


def rock_chunks():
    rng = np.random.RandomState(115)
    chunks = []
    for centre, h_lo, h_hi, n in (((0.0, 0.0, 0.0), 0.37, 0.45, 22), ((0.15, 0.05, -0.08), 0.24, 0.31, 16),
                                  ((-0.12, -0.1, 0.09), 0.23, 0.3, 16), ((0.03, 0.15, 0.12), 0.2, 0.26, 14)):
        # plane normals spread over the sphere (a Fibonacci spiral), shaken so the facets are uneven
        k = np.arange(n) + 0.5
        z = 1 - 2 * k / n
        a = np.pi * (1 + 5 ** 0.5) * k
        nrm = np.stack([np.sqrt(1 - z * z) * np.cos(a), np.sqrt(1 - z * z) * np.sin(a), z], -1) + rng.normal(scale=0.28, size=(n, 3))
        nrm /= np.linalg.norm(nrm, axis=1, keepdims=True)
        chunks.append((np.array(centre), nrm, rng.uniform(h_lo, h_hi, n)))
    return chunks


def crack_fields(d: np.ndarray):
    """(big, fine) crack strength 0..1 along unit directions d (N, 3), 1 in the middle of a crack."""
    e1 = voronoi_edge(d * 2.6, 1)
    e2 = voronoi_edge(d * 6.0 + 5.0, 2)
    return 1 - smoothstep(0.0, 0.07, e1), 1 - smoothstep(0.0, 0.045, e2)


def rock_radius(d: np.ndarray, chunks) -> np.ndarray:
    r = np.zeros(len(d))
    for c, nrm, h in chunks:
        nd = d @ nrm.T
        t = np.where(nd > 1e-6, (h + nrm @ c)[None, :] / np.maximum(nd, 1e-6), np.inf).min(axis=1)
        r = np.maximum(r, np.minimum(t, 1.3 * h.max() + np.linalg.norm(c)))
    r = r * (1 + 0.07 * fbm(d * 2.2 + 3.0, 3) + 0.022 * fbm(d * 8.0 + 1.0, 2))
    big, fine = crack_fields(d)
    return r - 0.045 * big - 0.014 * fine


def flame_field(d: np.ndarray) -> np.ndarray:
    """Where the flame mantle burns (higher = hotter), along unit directions d."""
    return 0.5 + 0.9 * fbm(d * (2.0, 3.4, 2.0) + 7.0, 3) + 0.3 * (vnoise(d * 6.0 + 3.0) - 0.5)


def unit(a: np.ndarray) -> np.ndarray:
    return a / np.maximum(np.linalg.norm(a, axis=-1, keepdims=True), 1e-9)


def build_rock():
    """The detailed rock (80k triangles, for baking) and the export rock decimated from it."""
    b = Builder()
    bmesh.ops.create_icosphere(b.bm, subdivisions=7, radius=1.0)
    b.tag(1, 0)
    verts = list(b.bm.verts)
    d = unit(np.array([v.co[:] for v in verts]))
    r = rock_radius(d, rock_chunks())
    r *= 0.5 / np.percentile(r, 97)
    for v, dd, rr in zip(verts, d, r):
        v.co = Vector(dd * rr)
    detail = b.to_object("comet_detail", smooth_angle=180)
    low = detail.copy()
    low.data = detail.data.copy()
    low.name = low.data.name = "comet"
    abx.link(low)
    select_only(low)
    mod = low.modifiers.new("decimate", "DECIMATE")
    mod.ratio = ROCK_TRIS / len(detail.data.polygons)
    mod.use_collapse_triangulate = True
    bpy.ops.object.modifier_apply(modifier=mod.name)
    low.data.set_sharp_from_angle(angle=math.radians(46))
    return detail, low


def build_glow(low: bpy.types.Object) -> bpy.types.Object:
    """The additive shell: the rock's faces over the lava cracks lifted off it (leaf 0), and a ragged flame mantle
    (leaf 1), only where the flames burn."""
    b = Builder()
    mesh = low.data
    co = np.array([abx.to_mc(v.co) for v in mesh.vertices])
    vn = np.array([abx.to_mc(v.normal) for v in mesh.vertices])
    big, fine = crack_fields(unit(co))
    vheat = np.maximum(big, fine * 0.6)
    polys = [list(p.vertices) for p in mesh.polygons]
    cbig, cfine = crack_fields(unit(np.array([co[idx].mean(axis=0) for idx in polys])))
    score = np.maximum(np.array([vheat[idx].max() for idx in polys]), np.maximum(cbig, cfine * 0.6))
    keep = np.argsort(-score)[: min(1400, int((score > 0.04).sum()))]
    vmap = {}
    for fi in keep:
        vs = []
        for i in polys[int(fi)]:
            if i not in vmap:
                vmap[i] = b.vert(Vector(co[i] + vn[i] * 0.012))
            vs.append(vmap[i])
        b.face(vs, 1, 0)
    cracks = len(keep)
    m = Builder()
    bmesh.ops.create_icosphere(m.bm, subdivisions=5, radius=1.0)
    mverts = list(m.bm.verts)
    d = unit(np.array([v.co[:] for v in mverts]))
    f = flame_field(d)
    for v, dd, ff in zip(mverts, d, f):
        v.co = Vector(dd * MANTLE_R * (1 + 0.1 * (ff - 0.5)))
    m.bm.verts.index_update()
    fmax = np.array([max(f[v.index] for v in face.verts) for face in m.bm.faces])
    budget = GLOW_TRIS - cracks
    threshold = np.sort(fmax)[::-1][min(budget, len(fmax)) - 1]
    bmesh.ops.delete(m.bm, geom=[face for face, fm in zip(m.bm.faces[:], fmax) if fm < threshold], context="FACES")
    m.tag(2, 1)
    b.merge(m)
    print(f"comet glow: {cracks} crack faces, flame threshold {threshold:.3f}")
    return b.to_object("comet_glow", smooth_angle=180), threshold


def paint_rock(d) -> np.ndarray:
    P, ao, edge = d["P"], d["ao"], d["edge"]
    dirs = unit(P)
    big, fine = crack_fields(dirs)
    rock = mix(hexcol("1b191a"), hexcol("3b3633"), smoothstep(-0.3, 0.4, fbm(P * 3.0, 3)))
    rock = mix(rock, hexcol("5c544d"), smoothstep(0.52, 0.62, edge) * 0.55)  # the crags' ridges
    rock = mix(rock, hexcol("0f0d0e"), smoothstep(0.48, 0.38, edge) * 0.5)  # the hollows
    halo = np.maximum(1 - smoothstep(0.0, 0.2, voronoi_edge(dirs * 2.6, 1)), (1 - smoothstep(0.0, 0.1, voronoi_edge(dirs * 6.0 + 5.0, 2))) * 0.6)
    rock = mix(rock, hexcol("2c140b"), halo * 0.7)
    rock = shade(rock, d, 0.35, 1.0)
    heat = 0.65 + 0.35 * vnoise(dirs * 5.0)
    lava = np.maximum(big, fine * 0.5) * heat
    glow = mix(mix(hexcol("8c1e05"), hexcol("ff7a12"), smoothstep(0.15, 0.6, lava)), hexcol("ffe9a0"), smoothstep(0.65, 0.95, lava))
    return mix(rock, glow, smoothstep(0.05, 0.35, lava))


def paint_glow(d) -> np.ndarray:
    P, ids = d["P"], d["id"]
    dirs = unit(P)
    big, fine = crack_fields(dirs)
    heat = 0.65 + 0.35 * vnoise(dirs * 5.0)
    lava = np.maximum(big, fine * 0.5) * heat
    crack = mix(mix(hexcol("000000"), hexcol("e0560c"), smoothstep(0.05, 0.45, lava)), hexcol("fff2c0"), smoothstep(0.6, 0.95, lava))
    f = flame_field(dirs)
    th = d["threshold"]
    flame = smoothstep(th, th + 0.28, f) * (0.55 + 0.45 * vnoise(dirs * (7.0, 12.0, 7.0) + 1.0))
    mantle = mix(mix(hexcol("000000"), hexcol("a3260a"), smoothstep(0.0, 0.3, flame)), hexcol("ff8a1c"), smoothstep(0.3, 0.7, flame))
    mantle = mix(mantle, hexcol("ffd98a"), smoothstep(0.75, 1.0, flame))
    out = np.zeros_like(P)
    out[ids == 1] = crack[ids == 1]
    out[ids == 2] = mantle[ids == 2]
    return out


def make_comet():
    detail, rock = build_rock()
    unwrap(rock, angle=80, margin=0.004)
    probe = probe_material("rock_probe", pointiness=True)
    detail.data.materials.append(probe)
    rock.data.materials.clear()
    rock.data.materials.append(probe)
    for flag in ("visible_camera", "visible_diffuse", "visible_glossy", "visible_transmission", "visible_shadow"):
        setattr(rock, flag, False)
    d = bake_all(rock, ROCK_TEX, [probe], sources=[detail], ao_distance=0.25, margin=4, extrusion=0.05, ray=0.12)
    for flag in ("visible_camera", "visible_diffuse", "visible_glossy", "visible_transmission", "visible_shadow"):
        setattr(rock, flag, True)
    save_texture(paint_rock(d), TEX / "comet/rock.png", colors=56)
    rock_count = export_abm(rock, MESH / "comet.abm")
    glow, threshold = build_glow(rock)
    unwrap(glow, angle=60, margin=0.005)
    gprobe = probe_material("glow_probe")
    glow.data.materials.append(gprobe)
    g = bake_all(glow, GLOW_TEX, [gprobe], ao_samples=1, edge_samples=1, margin=3)
    g["threshold"] = threshold
    save_texture(paint_glow(g), TEX / "comet/glow.png", colors=40)
    glow_count = export_abm(glow, MESH / "comet_glow.abm")
    use_material(rock, textured_material("rock", TEX / "comet/rock.png"))
    use_material(glow, textured_material("glow", TEX / "comet/glow.png", additive=True, strength=1.3))
    bpy.data.objects.remove(detail)
    for m in (probe, gprobe):
        bpy.data.materials.remove(m)
    return rock, glow, rock_count, glow_count


# ---------------------------------------------------------------------------------------------------------------------
# The open glider, in boxes. Texels: the staff along z (forward +z, 36 long, 2 x 2 thick), the wings along x, up +y.
# Each wing is a stepped fan of 1-texel cloth over 1-texel ribs, rising a texel past x = 12 (the dihedral).

STAFF_HALF = 18
WING_RIBS = ((14, 10), (8, 19), (2, 26), (-4, 23), (-10, 13))  # (z row, half span) from front to back
TAIL_RIBS = ((-14, 4), (-17, 7), (-20, 5))
DIHEDRAL_X = 12
CLOTH = hexes("8a2410", "b23a16", "d2521e", "e56f2b", "f4d48e")  # hem, seam, cloth, light cloth, pale stripe
GLIDER_WOOD = hexes("5c3a1d", "7a4f28", "936233", "ad7a44")
LEATHER = hexes("2e1a0e", "472a17", "5e3a21")
METAL = hexes("5f5f6b", "8d8d99", "babac4", "dcdce4")
GLIDER_SHADE = {"+y": 1.0, "-y": 0.72, "+x": 0.86, "-x": 0.86, "+z": 0.92, "-z": 0.92}


def fan_rows(ribs, scallop: float) -> dict:
    """Half span of each z row of a fan: straight out to each rib, dipping between them."""
    rows = {}
    for (za, la), (zb, lb) in zip(ribs, ribs[1:]):
        for z in range(zb, za + 1):
            t = (za - z) / (za - zb)
            rows[z] = int(round(la + (lb - la) * t - scallop * math.sin(math.pi * t)))
    return rows


GLIDER_X0, GLIDER_Z0 = -28, -22  # the cloth canvas: x -28 .. 27, z -22 .. 15


def cloth_canvas():
    """The cloth seen from above, (z, x): dark hem at the edge, a pale stripe two texels in following it, panels
    alternating in shade between the ribs, darker seams over the ribs."""
    mask = np.zeros((38, 56), dtype=bool)
    panel = np.zeros((38, 56), dtype=int)
    seam = np.zeros((38, 56), dtype=bool)
    for ribs, scallop in ((WING_RIBS, 2.0), (TAIL_RIBS, 1.0)):
        rows = fan_rows(ribs, scallop)
        for z, half in rows.items():
            mask[z - GLIDER_Z0, -half - GLIDER_X0:half - GLIDER_X0] = True
            panel[z - GLIDER_Z0] = sum(1 for rz, _ in ribs if rz > z)
        for rz, _ in ribs:
            seam[rz - GLIDER_Z0] = True
    depth = np.zeros(mask.shape, dtype=int)
    inner = mask.copy()
    for k in range(1, 6):
        depth[inner] = k
        shrunk = inner.copy()
        shrunk[1:] &= inner[:-1]
        shrunk[:-1] &= inner[1:]
        shrunk[:, 1:] &= inner[:, :-1]
        shrunk[:, :-1] &= inner[:, 1:]
        inner = shrunk
    top = np.where((panel % 2 == 0)[..., None], CLOTH[2], CLOTH[3])
    top[seam] = CLOTH[1]
    top[(depth == 3) | (depth == 4)] = CLOTH[4]
    top[depth == 1] = CLOTH[0]
    top[~mask] = 0
    return mask, top


def glider_model(mask) -> BoxModel:
    m = BoxModel("glider")
    m.box((-1, -1, -STAFF_HALF), (1, 1, STAFF_HALF), "staff")
    xs = np.arange(mask.shape[1]) + GLIDER_X0
    tail = (np.arange(mask.shape[0]) + GLIDER_Z0 < -12)[:, None]
    near = (np.abs(xs + 0.5) < DIHEDRAL_X)[None, :]
    for region, y0 in ((mask & (near | tail), 1), (mask & ~near & ~tail, 2)):
        for r0, c0, r1, c1 in rectangles(region):
            m.box((xs[c0], y0, r0 + GLIDER_Z0), (xs[c1 - 1] + 1, y0 + 1, r1 + GLIDER_Z0), "cloth")
    for ribs in (WING_RIBS, TAIL_RIBS):
        for z, half in ribs:
            reach = half + 1
            m.box((-min(reach, DIHEDRAL_X), 0, z), (min(reach, DIHEDRAL_X), 1, z + 1), "rib")
            if reach > DIHEDRAL_X and ribs is WING_RIBS:
                m.box((DIHEDRAL_X, 1, z), (reach, 2, z + 1), "rib")
                m.box((-reach, 1, z), (-DIHEDRAL_X, 2, z + 1), "rib")
    return m


def glider_painter(top):
    rng = np.random.RandomState(9)
    grain = rng.choice([1, 2, 2, 3], size=(4, 40))

    def paint(tag, d, pts, box):
        n = np.array(NORMALS[d])
        q = np.floor(pts - n * 0.5).astype(int)
        x, y, z = q[..., 0], q[..., 1], q[..., 2]
        if tag == "cloth":
            canvas = top[np.clip(z - GLIDER_Z0, 0, 37), np.clip(x - GLIDER_X0, 0, 55)]
            if d == "+y":
                return canvas
            if d == "-y":
                return canvas * 0.82
            return np.zeros(pts.shape) + CLOTH[0]
        if tag == "rib":
            return GLIDER_WOOD[2 + (x // 5) % 2]
        across = np.where(np.abs(n[0]) > 0, y, x) + 1  # 0 or 1 round the staff
        out = GLIDER_WOOD[grain[across % 4, (z + 20) % 40]]
        az = np.abs(z + 0.5)
        grip = (az > 2) & (az < 6)
        wrap = (z + across) % 3 == 0
        out[grip] = LEATHER[2]
        out[grip & wrap] = LEATHER[0]
        cap = az > STAFF_HALF - 2.5
        out[cap] = METAL[2]
        out[cap & (np.abs(az - (STAFF_HALF - 2)) < 0.6)] = METAL[0]
        if d in ("+z", "-z"):
            out[:] = METAL[3]
        return out
    return paint


def make_glider():
    mask, top = cloth_canvas()
    model = glider_model(mask)
    glider, = realize([model], glider_painter(top), GLIDER_SHADE, TEX / "glider/glider.png")
    count = export_abm(glider, MESH / "glider.abm") + (len(model.boxes),)
    use_material(glider, textured_material("glider", TEX / "glider/glider.png"))
    return glider, count


# ---------------------------------------------------------------------------------------------------------------------
# Previews: each prop with its finished texture (nearest-filtered, so the doors' and the glider's pixels show), from
# two angles, plus close-ups of the door's emblem and the glider's grips.

def stone_wall() -> bpy.types.Object:
    """A wall of stone blocks round the doorway, for scale in the door previews."""
    b = Builder()
    inner, outer = [(4.03, -0.2)], [(7.5, -0.2)]
    n = 24
    for k in range(n + 1):
        phi = math.pi * k / n
        c, s = math.cos(phi), math.sin(phi)
        reach = min(7.5 / max(abs(c), 1e-6), 6.5 / max(s, 1e-6))  # the arch's point pushed out to the wall's edge
        inner.append((4.03 * c, 8 + 4.03 * s))
        outer.append((reach * c, 8 + reach * s))
    inner.append((-4.03, -0.2))
    outer.append((-7.5, -0.2))
    band_along(b, outer, inner, -0.65, 0.65, 0, keep_under=True)
    obj = b.to_object("wall", smooth_angle=10)
    mat = bpy.data.materials.new("stone")
    mat.use_nodes = True
    nt = mat.node_tree
    bricks = nt.nodes.new("ShaderNodeTexBrick")
    bricks.inputs["Color1"].default_value = (0.2, 0.19, 0.18, 1)
    bricks.inputs["Color2"].default_value = (0.15, 0.145, 0.14, 1)
    bricks.inputs["Mortar"].default_value = (0.08, 0.075, 0.07, 1)
    bricks.inputs["Scale"].default_value = 0.6
    coord = nt.nodes.new("ShaderNodeTexCoord")
    split = nt.nodes.new("ShaderNodeSeparateXYZ")
    join = nt.nodes.new("ShaderNodeCombineXYZ")
    nt.links.new(coord.outputs["Object"], split.inputs[0])
    nt.links.new(split.outputs["X"], join.inputs["X"])
    nt.links.new(split.outputs["Z"], join.inputs["Y"])  # the wall stands in Blender's XZ plane
    nt.links.new(split.outputs["Y"], join.inputs["Z"])
    nt.links.new(join.outputs[0], bricks.inputs["Vector"])
    nt.links.new(bricks.outputs["Color"], nt.nodes["Principled BSDF"].inputs["Base Color"])
    obj.data.materials.append(mat)
    return obj


def camera(name: str, at, target, lens: float = 50) -> bpy.types.Object:
    data = bpy.data.cameras.new(name)
    data.lens = lens
    data.clip_start = 0.05
    cam = abx.link(bpy.data.objects.new(name, data))
    cam.location = bl(*at)
    abx.look_at(cam, bl(*target))
    return cam


def show_only(objs, everything) -> None:
    for o in everything:
        o.hide_render = o not in objs


def build() -> None:
    scene = abx.reset_scene("props")
    abx.setup_render(scene, 380, 380, 32)
    scene.view_settings.view_transform = "Standard"  # the textures' own colours, as the game shows them
    abx.sky(scene, strength=0.75)
    day = scene.world
    abx.sun(rotation=(0.85, 0.15, 0.55), energy=2.2)
    # the comet first, while the scene is empty: its occlusion bake must not see the other props at the origin
    rock, glow, rock_count, glow_count = make_comet()
    (left, right), door_counts = make_door()
    glider, glider_count = make_glider()

    wall = stone_wall()
    ground = abx.box("ground", (40, 40, 0.4), (0, 0, -0.2), abx.material("paving", (0.2, 0.18, 0.16), roughness=0.95))
    abx.sky(scene, top=(0.04, 0.05, 0.12), bottom=(0.32, 0.2, 0.22), strength=0.7)
    dusk, scene.world = scene.world, day
    everything = [left, right, wall, ground, rock, glow, glider]
    for o in (rock, glow):
        o.location = bl(0, 30, 0)
    glider.location = bl(0, 60, 0)
    door_set, comet_set, glider_set = {left, right, wall, ground}, {rock, glow}, {glider}

    shots = [  # (camera, caption, objects, world, door opening in degrees)
        (camera("door_out", (6.5, 6.0, 19.0), (0, 6.0, 0), 38), "sanctuary doors, outside", door_set, day, 0),
        (camera("door_in", (-5.5, 6.5, -17.0), (0.0, 5.6, 0), 38), "doors, inside, swung open", door_set, day, 38),
        (camera("door_emblem", (2.2, 6.8, 7.2), (-0.2, 6.3, 0), 50), "door emblem, close", door_set, day, 0),
        (camera("comet_a", (1.7, 31.0, 2.6), (0, 30, 0), 50), "comet + glow", comet_set, dusk, 0),
        (camera("comet_b", (-2.5, 28.9, -1.7), (0, 30, 0), 50), "comet, other side", comet_set, dusk, 0),
        (camera("glider_grip", (0.55, 59.5, 0.95), (0, 60.0, 0.22), 50), "glider, staff and grips from below", glider_set, day, 0),
        (camera("glider_above", (2.4, 63.2, 3.3), (0, 60.1, -0.15), 46), "glider, from above", glider_set, day, 0),
        (camera("glider_below", (-1.8, 57.6, 2.6), (0, 60.1, 0.0), 46), "glider, from below (the flyer's view)", glider_set, day, 0),
        (camera("door_edge", (1.5, 6.2, -4.5), (-3.0, 5.6, -1.7), 32), "door swung in: the relief from the side", door_set, day, 70),
    ]
    previews, labels = [], []
    for i, (cam, label, objs, world, opening) in enumerate(shots):
        show_only(objs, everything)
        left.rotation_euler = (0, 0, math.radians(opening))
        right.rotation_euler = (0, 0, -math.radians(opening))
        scene.world = world
        previews.append(abx.render(scene, abx.PREVIEW_DIR / "props" / f"{i}.png", cam))
        labels.append(label)
    abx.contact_sheet(previews, 3, abx.PREVIEW_DIR / "props.jpg", labels)
    for p in previews:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "props").rmdir()
    scene.world = day
    left.rotation_euler = right.rotation_euler = (0, 0, 0)
    for o in everything:
        o.hide_render = False
    print("door (triangles, vertices, boxes)", door_counts, "comet", rock_count, "glow", glow_count, "glider", glider_count)
    abx.save_blend("props")


if __name__ == "__main__":
    build()
