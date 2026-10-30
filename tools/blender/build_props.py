"""Three textured props modelled in Blender: the sanctuary doors, Comet Fall's comet and the open wind-staff glider.

Each prop is built from code in a Blender scene. Its texture is baked with Cycles, then painted. Data passes are baked
into the prop's UV layout: surface position, normal, part id, ambient occlusion, and a worn-edge mask from the Bevel
node. numpy paints the colours from those passes (wood grain, rust, bronze, basalt, molten cracks, fabric weave),
multiplies the occlusion in, and reduces the result to a small palette, so the textures read as flat, slightly
painterly colour next to Minecraft's pixel art. All shapes and patterns are original.

- **Sanctuary doors**: two leaves of an 8 x 12 round-arched doorway, made of heavy aged planks with iron hinge
  straps, bands and studs. The outside carries a bronze emblem across both leaves, split at x = 0: two great horns
  rise from flared mouths low on the sides, curve up around the emblem and meet under a clasp at the top. Inside them
  are a thinner ring with three short horn spokes and three blue air swirls. The inside face has iron bands, ring
  pulls and a smaller swirl. Exported closed, in door-local coordinates (hinges at x = -4 and x = +4, z = 0; the
  outside faces +z). The .abm format stores positions as shorts that only reach 4 units, so the door is written at
  DOOR_EXPORT_SCALE (1/4). The renderer scales it back up by 4.
- **Comet**: a craggy rock about 1 across. It is built from overlapping faceted chunks, with ridges and two sizes of
  fissure, modelled at 80k triangles and decimated to the export budget. Its texture comes from the detailed version.
  `comet_glow` is the additive shell drawn over it: the faces over the lava cracks, lifted slightly, plus a ragged
  flame mantle about 1.15 across. Its texture glows on black, so black adds nothing.
- **Glider**: the wind staff opened. A wooden staff along +z with metal caps and two leather grips, a two-sided
  red-orange fan wing stretched over wooden ribs above it (span 3.2), and a small tail fan at the back.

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
DOOR_TEX = 512
ROCK_TEX = 512
GLOW_TEX = 256
GLIDER_TEX = 256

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


def frames_along(pts, up=Vector((0, 0, 1))):
    """Rotation-minimising (tangent, normal, binormal) frames along a polyline."""
    n = len(pts)
    tans = [(pts[min(i + 1, n - 1)] - pts[max(i - 1, 0)]).normalized() for i in range(n)]
    ref = up if abs(tans[0].dot(up)) < 0.9 else Vector((0, 1, 0))
    nrm = (ref - tans[0] * tans[0].dot(ref)).normalized()
    out = []
    for i in range(n):
        if i > 0:
            axis = tans[i - 1].cross(tans[i])
            if axis.length > 1e-9:
                nrm = Matrix.Rotation(tans[i - 1].angle(tans[i]), 3, axis.normalized()) @ nrm
        nrm = (nrm - tans[i] * tans[i].dot(nrm)).normalized()
        out.append((tans[i], nrm, tans[i].cross(nrm)))
    return out


def sweep(b: Builder, pts, radii, sides: int, part: int, leaf: int = 0, cap0: bool = True, cap1: bool = True,
          up=Vector((0, 0, 1)), phase: float = 0.0):
    """A tube along pts (Vectors) with a radius per point; returns its rings of vertices."""
    rings = []
    for p, r, (t, nm, bn) in zip(pts, radii, frames_along(pts, up)):
        rings.append([b.vert(p + (nm * math.cos(a) + bn * math.sin(a)) * r)
                      for a in (phase + 2 * math.pi * k / sides for k in range(sides))])
    for i in range(len(rings) - 1):
        for k in range(sides):
            k2 = (k + 1) % sides
            b.face((rings[i][k], rings[i][k2], rings[i + 1][k2], rings[i + 1][k]), part, leaf)
    if cap0:
        b.face(list(reversed(rings[0])), part, leaf)
    if cap1:
        b.face(rings[-1], part, leaf)
    return rings


def prism(b: Builder, outline, z0: float, z1: float, part: int, leaf: int = 0, sides: bool = True):
    """An outline (counter-clockwise (x, y) seen from +z) extruded from z0 to z1 (z1 > z0)."""
    lo = [b.vert((x, y, z0)) for x, y in outline]
    hi = [b.vert((x, y, z1)) for x, y in outline]
    b.face(hi, part, leaf)
    b.face(list(reversed(lo)), part, leaf)
    if sides:
        n = len(outline)
        for i in range(n):
            j = (i + 1) % n
            b.face((lo[i], lo[j], hi[j], hi[i]), part, leaf)
    return lo, hi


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


def cone(b: Builder, base, axis, radius: float, height: float, sides: int, part: int, leaf: int = 0) -> None:
    """A round stud: an open cone standing on base along axis (smooth normals make it read as a dome)."""
    axis = Vector(axis).normalized()
    t, nm, bn = frames_along([Vector(base) - axis, Vector(base) + axis])[0]
    ring = [b.vert(Vector(base) + (nm * math.cos(a) + bn * math.sin(a)) * radius) for a in (2 * math.pi * k / sides for k in range(sides))]
    tip = b.vert(Vector(base) + axis * height)
    for k in range(sides):
        b.face((ring[k], ring[(k + 1) % sides], tip), part, leaf)


def bisect_x(b: Builder, keep_negative: bool) -> None:
    """Cuts a builder's mesh at x = 0, keeps one side and closes the cut tubes."""
    bm = b.bm
    geom = bm.verts[:] + bm.edges[:] + bm.faces[:]
    bmesh.ops.bisect_plane(bm, geom=geom, dist=1e-6, plane_co=(0, 0, 0), plane_no=(1, 0, 0) if keep_negative else (-1, 0, 0), clear_outer=True)
    edges = [e for e in bm.edges if e.is_boundary and all(abs(v.co.x) < 1e-4 for v in e.verts)]
    if not edges:
        return
    made = bmesh.ops.holes_fill(bm, edges=edges, sides=0)["faces"]
    bm.normal_update()
    for f in made:
        near = [g for e in f.edges for g in e.link_faces if g is not f]
        if near:
            f[b.part] = near[0][b.part]
            f[b.leaf] = near[0][b.leaf]
        if (f.normal.x < 0) != keep_negative:
            f.normal_flip()


def arc_sweep(b: Builder, pts, radii, segments: int, part: int, leaf: int = 0, up=Vector((0, 0, 1)), half: float = 95.0):
    """A ridge along pts: the upper part of a tube (from -half to +half degrees around {up}), open underneath."""
    angles = [math.radians(-half + 2 * half * k / segments) for k in range(segments + 1)]
    rings = []
    for p, r, (t, nm, bn) in zip(pts, radii, frames_along(pts, up)):
        rings.append([b.vert(p + (nm * math.cos(a) + bn * math.sin(a)) * r) for a in angles])
    for i in range(len(rings) - 1):
        for k in range(segments):
            b.face((rings[i][k], rings[i][k + 1], rings[i + 1][k + 1], rings[i + 1][k]), part, leaf)
    b.face(list(reversed(rings[0])), part, leaf)
    b.face(rings[-1], part, leaf)


def bezier(p0, p1, p2, p3, n: int):
    return [p0 * (1 - t) ** 3 + p1 * 3 * t * (1 - t) ** 2 + p2 * 3 * t * t * (1 - t) + p3 * t ** 3 for t in (i / (n - 1) for i in range(n))]


def torus(b: Builder, centre, radius: float, tube: float, segments: int, sides: int, part: int, leaf: int = 0,
          axis=(0, 0, 1)) -> None:
    """A closed ring of tube around axis (only (0, 0, 1) and (0, 1, 0) are needed)."""
    c = Vector(centre)
    ax = Vector(axis).normalized()
    u = Vector((1, 0, 0))
    w = ax.cross(u)
    ring_c = [c + (u * math.cos(a) + w * math.sin(a)) * radius for a in (2 * math.pi * k / segments for k in range(segments))]
    rings = []
    for k, p in enumerate(ring_c):
        t = (ring_c[(k + 1) % segments] - ring_c[k - 1]).normalized()
        nm = (p - c).normalized()
        bn = t.cross(nm)
        rings.append([b.vert(p + (nm * math.cos(a) + bn * math.sin(a)) * tube) for a in (2 * math.pi * s / sides for s in range(sides))])
    for k in range(segments):
        k2 = (k + 1) % segments
        for s in range(sides):
            s2 = (s + 1) % sides
            b.face((rings[k][s], rings[k][s2], rings[k2][s2], rings[k2][s]), part, leaf)


def ring_at(b: Builder, centre, nm, bn, r: float, sides: int, phase: float = 0.0):
    return [b.vert(centre + (nm * math.cos(a) + bn * math.sin(a)) * r) for a in (phase + 2 * math.pi * k / sides for k in range(sides))]


def bridge(b: Builder, ra, rb, part: int, leaf: int = 0) -> None:
    n = len(ra)
    for k in range(n):
        k2 = (k + 1) % n
        b.face((ra[k], ra[k2], rb[k2], rb[k]), part, leaf)


def mirror_z(b: Builder) -> None:
    """Mirrors a builder's mesh through z = 0 (keeping faces outward)."""
    for v in b.bm.verts:
        v.co.z = -v.co.z
    bmesh.ops.reverse_faces(b.bm, faces=b.bm.faces[:])


def ccw(outline):
    area = sum(outline[i][0] * outline[(i + 1) % len(outline)][1] - outline[(i + 1) % len(outline)][0] * outline[i][1] for i in range(len(outline)))
    return list(outline) if area > 0 else list(reversed(outline))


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
# The sanctuary doors. Door-local Minecraft coordinates: x across (-4 .. 4), y up (0 .. 12), z out of the doorway
# (the outside face at z = +T). Parts 1-8 are the planks (each its own tint), then the metals and the swirls.

T = 0.375
CENTRE = (0.0, 6.5)  # the emblem's middle
HORN_R = 2.65
INNER_R = 2.2
SWIRLS = ((-1.0, 7.2, 1), (1.0, 7.2, -1), (0.0, 5.45, 1))  # x, y, turning direction
PLANKS = ((1.04, 0.96, 1.1, 0.9), (0.92, 1.08, 0.97, 1.03))  # widths from the hinge to the middle
STRAPS = ((1.55, 1.15), (4.75, 1.0), (7.35, 1.1))  # height, length of each hinge strap
P_IRON, P_BRONZE, P_DISC, P_SPIRAL, P_THROAT, P_CLAMP, P_STUD = 20, 21, 22, 23, 24, 25, 26
FLAT_PARTS = set(range(1, 9)) | {P_IRON}


def plank(b: Builder, x0: float, x1: float, part: int, leaf: int, dz: float) -> None:
    """One board from x0 to x1, its top following the round arch, its faces chamfered."""
    p = Builder()
    phi0 = math.acos(max(-1.0, min(1.0, x1 / 4)))
    phi1 = math.acos(max(-1.0, min(1.0, x0 / 4)))
    n = max(2, math.ceil((phi1 - phi0) / math.radians(6)) + 1)
    top = [(4 * math.cos(phi0 + (phi1 - phi0) * i / (n - 1)), 8 + 4 * math.sin(phi0 + (phi1 - phi0) * i / (n - 1))) for i in range(n)]
    lo, hi = prism(p, [(x0, 0.0), (x1, 0.0)] + top, -T + dz, T + dz, part, leaf)
    ring = len(lo)
    edges = [p.bm.edges.get((r[i], r[(i + 1) % ring])) for r in (lo, hi) for i in range(ring)]
    bmesh.ops.bevel(p.bm, geom=edges, offset=0.045, segments=1, affect="EDGES", profile=0.5, clamp_overlap=True)
    p.tag(part, leaf)
    b.merge(p)


def horn(b: Builder, s: int, leaf: int) -> None:
    """One great horn (s = -1 left, +1 right): from the clasp at the top it follows the emblem's rim down the side,
    leaves it, and opens into a flared mouth low on the side, pointing down and out."""
    cx, cy = CENTRE
    pts, radii = [], []
    for k in range(23):
        th = math.radians(90 + 110 * k / 22)
        pts.append(Vector((cx - s * HORN_R * math.cos(th), cy + HORN_R * math.sin(th), T + 0.08)))
        radii.append(0.16 + 0.07 * k / 22)
    p0 = pts[-1]
    th = math.radians(200)
    tan0 = Vector((s * math.sin(th), math.cos(th), 0.0))
    p3 = Vector((s * 3.15, 3.05, T + 0.30))
    axis = Vector((s * 0.45, -0.89, 0.0)).normalized()
    curve = bezier(p0, p0 + tan0 * 0.8, p3 - axis * 0.9 + Vector((0, 0, -0.1)), p3, 13)
    for i, c in enumerate(curve[1:], 1):
        t = i / 12
        lift = T + 0.08 + 0.24 * t * t
        pts.append(Vector((c.x, c.y, lift)))
        radii.append(0.23 + 0.05 * min(1.0, t / 0.6) + 0.26 * max(0.0, (t - 0.6) / 0.4) ** 2.2)
    rings = sweep(b, pts, radii, 10, P_BRONZE, leaf, cap0=True, cap1=False)
    tn, nm, bn = frames_along(pts)[-1]
    end, r = pts[-1], radii[-1]
    lip1 = ring_at(b, end + tn * 0.05, nm, bn, r + 0.03, 10)
    lip2 = ring_at(b, end + tn * 0.07, nm, bn, r - 0.06, 10)
    deep1 = ring_at(b, end - tn * 0.12, nm, bn, r - 0.16, 10)
    deep2 = ring_at(b, end - tn * 0.45, nm, bn, r * 0.35, 10)
    bridge(b, rings[-1], lip1, P_BRONZE, leaf)
    bridge(b, lip1, lip2, P_BRONZE, leaf)
    bridge(b, lip2, deep1, P_THROAT, leaf)
    bridge(b, deep1, deep2, P_THROAT, leaf)
    b.face(deep2, P_THROAT, leaf)
    # iron clamps around the horn
    for idx in (7, 16, 28):
        q, rr = pts[idx], radii[idx]
        tq = (pts[idx + 1] - pts[idx - 1]).normalized()
        sweep(b, [q - tq * 0.08, q - tq * 0.05, q + tq * 0.05, q + tq * 0.08], [rr + 0.01, rr + 0.04, rr + 0.04, rr + 0.01], 10, P_CLAMP, leaf)


def spoke(b: Builder, angle: float, leaf: int = 0) -> None:
    """A short horn from the inner ring towards the middle, ending in a small dark mouth."""
    cx, cy = CENTRE
    d = Vector((math.cos(math.radians(angle)), math.sin(math.radians(angle)), 0.0))
    pts = [Vector((cx, cy, 0.0)) + d * (INNER_R - 0.02 - 0.72 * k / 9) + Vector((0, 0, T + 0.02 + 0.035 * (k / 9) ** 2)) for k in range(10)]
    radii = [0.06 + 0.075 * max(0.0, (k / 9 - 0.55) / 0.45) ** 1.8 for k in range(10)]
    rings = sweep(b, pts, radii, 8, P_BRONZE, leaf, cap0=True, cap1=False)
    tn, nm, bn = frames_along(pts)[-1]
    lip = ring_at(b, pts[-1] + tn * 0.02, nm, bn, radii[-1] - 0.035, 8)
    bridge(b, rings[-1], lip, P_BRONZE, leaf)
    b.face(lip, P_THROAT, leaf)


def swirl(b: Builder, cx: float, cy: float, r: float, turn: int, z: float, leaf: int = 0, segs: int = 20, ridge_pts: int = 30) -> None:
    """A blue air swirl on the face z (looking +z): a chamfered round boss with a spiral ridge winding into it."""
    def ring(rad, h, phase=0.0):
        return [b.vert((cx + rad * math.cos(a), cy + rad * math.sin(a), z + h)) for a in (phase + 2 * math.pi * k / segs for k in range(segs))]
    base, side, top = ring(r + 0.02, -0.012), ring(r, 0.045), ring(r - 0.045, 0.07)
    bridge(b, base, side, P_DISC, leaf)
    bridge(b, side, top, P_DISC, leaf)
    b.face(top, P_DISC, leaf)
    pts, radii = [], []
    for k in range(ridge_pts):
        t = k / (ridge_pts - 1)
        a = 0.6 + turn * 2.3 * 2 * math.pi * t
        rr = r * (0.08 + 0.78 * t)
        pts.append(Vector((cx + rr * math.cos(a), cy + rr * math.sin(a), z + 0.068)))
        radii.append(r * (0.035 + 0.035 * min(1.0, t * 1.6)))
    arc_sweep(b, pts, radii, 3, P_SPIRAL, leaf)


def door_leaf(leaf: int) -> Builder:
    """Planks, iron, and the leaf's own horn (left leaf 0 at x < 0, right leaf 1)."""
    s = -1 if leaf == 0 else 1
    hx = 4.0 * s
    b = Builder()
    x = hx
    for i, w in enumerate(PLANKS[leaf]):
        nx = 0.0 if i == len(PLANKS[leaf]) - 1 else x - s * w
        plank(b, min(x, nx), max(x, nx), 1 + leaf * 4 + i, leaf, (0.011, -0.008, 0.006, -0.012)[(i + leaf) % 4])
        x = nx
    # hinge straps: a spear-tipped strap on the outside, wrapped round the hinge edge into a band on the inside
    for y, length in STRAPS:
        w = 0.4
        out = [(hx + s * 0.06, y - w / 2), (hx - s * (length - 0.4), y - w / 2), (hx - s * (length - 0.27), y - w / 2 - 0.08),
               (hx - s * length, y), (hx - s * (length - 0.27), y + w / 2 + 0.08), (hx - s * (length - 0.4), y + w / 2), (hx + s * 0.06, y + w / 2)]
        prism(b, ccw(out), T - 0.01, T + 0.05, P_IRON, leaf)
        prism(b, ccw([(hx, y - w / 2), (hx + s * 0.06, y - w / 2), (hx + s * 0.06, y + w / 2), (hx, y + w / 2)]), -T - 0.05, T + 0.05, P_IRON, leaf)
        prism(b, ccw([(hx + s * 0.06, y - w / 2), (-s * 0.005, y - w / 2), (-s * 0.005, y + w / 2), (hx + s * 0.06, y + w / 2)]), -T - 0.05, -T + 0.01, P_IRON, leaf)
        for d in (0.25, 0.55, length - 0.2):
            cone(b, (hx - s * d, y, T + 0.05), (0, 0, 1), 0.065, 0.06, 6, P_STUD, leaf)
        for d in (0.3, 1.25, 2.2, 3.15):
            cone(b, (hx - s * d, y, -T - 0.05), (0, 0, -1), 0.065, 0.06, 6, P_STUD, leaf)
    # a low band across the outside
    prism(b, ccw([(hx + s * 0.06, 0.72), (-s * 0.005, 0.72), (-s * 0.005, 1.08), (hx + s * 0.06, 1.08)]), T - 0.01, T + 0.045, P_IRON, leaf)
    prism(b, ccw([(hx, 0.72), (hx + s * 0.06, 0.72), (hx + s * 0.06, 1.08), (hx, 1.08)]), -T + 0.01, T + 0.045, P_IRON, leaf)
    for k in range(7):
        cone(b, (hx - s * (0.3 + 0.55 * k), 0.9, T + 0.045), (0, 0, 1), 0.06, 0.055, 6, P_STUD, leaf)
    # an iron edging round the arched top of the outside, studded
    outer, inner = [(hx + s * 0.02, 7.75)], [(hx - s * 0.3, 7.75)]
    n = 18
    for k in range(n + 1):
        phi = math.pi / 2 - s * (math.pi / 2) * (1 - k / n)
        outer.append((4.02 * math.cos(phi), 8 + 4.02 * math.sin(phi)))
        inner.append((3.7 * math.cos(phi), 8 + 3.7 * math.sin(phi)))
        if k in (3, 7, 11, 15):
            cone(b, (3.86 * math.cos(phi), 8 + 3.86 * math.sin(phi), T + 0.045), (0, 0, 1), 0.06, 0.055, 6, P_STUD, leaf)
    band_along(b, outer, inner, T - 0.01, T + 0.045, P_IRON, leaf)
    # a ring pull on the inside, by the middle
    px, py = s * 0.55, 5.9
    prism(b, ccw([(px, py + 0.2), (px - 0.2, py), (px, py - 0.2), (px + 0.2, py)]), -T - 0.03, -T + 0.01, P_IRON, leaf)
    torus(b, (px, py - 0.24, -T - 0.075), 0.22, 0.034, 16, 5, P_STUD, leaf)
    # the leaf's horn, with the parts of the emblem hidden in the slab cut away
    e = Builder()
    horn(e, s, leaf)
    e.drop_behind(T - 0.004)
    b.merge(e)
    return b


def shared_emblem(leaf: int) -> Builder:
    """The parts of the emblem that cross the middle, cut down to one leaf's half: the inner ring, three spokes, the
    three swirls and the clasp joining the horns at the top; and the small swirl on the inside face."""
    e = Builder()
    cx, cy = CENTRE
    torus(e, (cx, cy, T + 0.025), INNER_R, 0.1, 56, 6, P_BRONZE)
    for a in (90, 210, 330):
        spoke(e, a)
    for x, y, turn in SWIRLS:
        swirl(e, x, y, 0.78, turn, T)
    top = Vector((0.0, cy + HORN_R, T + 0.08))
    sweep(e, [top + Vector((x, 0, 0)) for x in (-0.3, -0.24, 0.24, 0.3)], [0.2, 0.25, 0.25, 0.2], 10, P_CLAMP)
    cone(e, top + Vector((0, 0, 0.235)), (0, 0, 1), 0.08, 0.08, 8, P_BRONZE)
    e.drop_behind(T - 0.004)
    inner = Builder()
    swirl(inner, 0.0, 9.7, 0.6, -1, T, segs=18, ridge_pts=24)
    torus(inner, (0.0, 9.7, T), 0.74, 0.04, 28, 4, P_STUD)
    inner.drop_behind(T - 0.004)
    mirror_z(inner)
    e.merge(inner)
    bisect_x(e, keep_negative=leaf == 0)
    e.tag(leaf=leaf)
    return e


def build_door():
    door = Builder()
    for leaf in (0, 1):
        b = door_leaf(leaf)
        b.merge(shared_emblem(leaf))
        door.merge(b)
    return door.to_object("sanctuary_door", flat_parts=FLAT_PARTS)


def paint_door(d) -> np.ndarray:
    """Aged planks, iron, bronze and blue enamel, painted from the baked passes."""
    P, N, ids, ao = d["P"], d["N"], d["id"], d["ao"]
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    plank = np.clip(ids - 1, 0, 7)
    # wood: fibres running up the planks, wavy grain, grey weathering, darker towards the ground, knots
    warp = fbm(P * (0.7, 0.09, 0.7) + plank[..., None] * 3.7, 2)
    wave = np.sin(2 * np.pi * ((x + z) * 3.1 + warp * 1.7 + plank * 0.37))
    fibre = fbm(P * (12, 0.7, 12), 1)
    wood = mix(hexcol("82603f"), hexcol("614329"), np.clip(0.5 + 0.3 * wave + fibre * 0.35, 0, 1))
    wood = mix(wood, hexcol("3f2a1a"), smoothstep(0.72, 0.95, 0.5 + 0.5 * wave) * 0.55)
    weather = smoothstep(0.05, 0.35, fbm(P * (0.45, 0.22, 0.45) + 9.0, 2))
    wood = mix(wood, hexcol("857868"), weather * 0.3)
    knot_field = vnoise(P * (1.1, 0.35, 1.1) + plank[..., None] * 11.0)
    wood = mix(wood, hexcol("3a2416"), smoothstep(0.84, 0.88, knot_field) * 0.85)
    endgrain = smoothstep(0.55, 0.8, np.abs(N[..., 1]))
    rings = 0.5 + 0.5 * np.sin(2 * np.pi * 7 * np.hypot(x % 1.0 - 0.5, z + 0.9))
    wood = mix(wood, mix(hexcol("7a5a3c"), hexcol("4c3322"), rings), endgrain * 0.7)
    tint = np.array([0.96, 1.05, 0.9, 1.0, 1.06, 0.93, 1.02, 0.97])[plank]
    wood = wood * (tint * (0.74 + 0.26 * smoothstep(0.0, 1.8, y)))[..., None]
    wood = shade(wood, d, 0.42, 1.0, hexcol("b08a5e"), 0.45)
    # iron: dark, mottled, rusty in the hollows
    iron = hexcol("37363c") * (1 + 0.3 * fbm(P * 9, 3))[..., None]
    rust = smoothstep(0.2, 0.55, fbm(P * 2.6 + 4.0, 3) + (1 - ao) * 0.6)
    iron = mix(iron, hexcol("74401f"), rust * 0.6)
    iron = shade(iron, d, 0.45, 1.0, hexcol("9a9aa2"), 0.6)
    clamp = shade(mix(hexcol("29252a"), hexcol("5e3018"), rust * 0.4), d, 0.45, 1.0, hexcol("8a7c70"), 0.6)
    # bronze: warm, hammered, green verdigris settling in the hollows
    bronze = mix(hexcol("8a5a2a"), hexcol("bd8a48"), smoothstep(-0.3, 0.3, fbm(P * 2.2, 2)))
    verd = smoothstep(0.55, 0.9, (1 - ao) * 1.4 + fbm(P * 3.0 + 2.0, 2) * 0.45)
    bronze = mix(bronze, hexcol("4f8a72"), verd * 0.6)
    bronze = shade(bronze, d, 0.4, 1.0, hexcol("f6cf86"), 0.7)
    throat = shade(np.zeros_like(P) + hexcol("1c120b"), d, 0.3)
    # the swirls: deep blue enamel with a sky-blue ridge, its crest catching the light
    disc = hexcol("1f4f8f") * (1 + 0.15 * fbm(P * 7, 3))[..., None]
    disc = shade(disc, d, 0.45, 1.0, hexcol("5a8cc8"), 0.5)
    crest = smoothstep(0.75, 0.98, np.abs(N[..., 2]))
    ridge = mix(hexcol("4f8fd6"), hexcol("a9d6f6"), crest * 0.7)
    ridge = shade(ridge, d, 0.5, 1.0, hexcol("e2f4ff"), 0.6)
    out = np.zeros_like(P) + hexcol("3b2a1c")
    for mask, colour in (((ids >= 1) & (ids <= 8), wood), (ids == P_IRON, iron), (ids == P_STUD, iron), (ids == P_CLAMP, clamp),
                         (ids == P_BRONZE, bronze), (ids == P_THROAT, throat), (ids == P_DISC, disc), (ids == P_SPIRAL, ridge)):
        out[mask] = colour[mask]
    return out


def make_door():
    """Builds, bakes, paints and exports the two door leaves; returns the door object (both leaves) for previews."""
    door = build_door()
    unwrap(door, angle=66, margin=0.003)
    probe = probe_material("door_probe", bevel_radius=0.035)
    door.data.materials.append(probe)
    # bake the occlusion with the right leaf moved away, so the leaves do not darken each other's meeting edges
    leaf = door.data.attributes["leaf"].data
    right = sorted({v for p in door.data.polygons if round(leaf[p.index].value) == 1 for v in p.vertices})
    home = [door.data.vertices[i].co.copy() for i in right]

    def apart():
        for i in right:
            door.data.vertices[i].co.z += 40
        door.data.update()

    def together():
        for i, co in zip(right, home):
            door.data.vertices[i].co = co
        door.data.update()

    d = bake_all(door, DOOR_TEX, [probe], ao_distance=0.7, before_shading=apart, after_shading=together, margin=4)
    save_texture(paint_door(d), TEX / "sanctuary/door.png", colors=72)
    counts = [export_abm(door, MESH / f"sanctuary_door_{side}.abm", DOOR_EXPORT_SCALE, leaf=i) for i, side in enumerate(("left", "right"))]
    use_material(door, textured_material("door", TEX / "sanctuary/door.png"))
    bpy.data.materials.remove(probe)
    return door, counts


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
# The open glider. Minecraft coordinates: the staff along z (forward +z), the wings spreading along x, up +y.

G_STAFF, G_LEATHER, G_METAL, G_TOP, G_UNDER, G_RIB = 1, 2, 3, 4, 5, 6
HUB = Vector((0.0, 0.055, 0.12))
TAIL_HUB = Vector((0.0, 0.05, -0.7))
# rib directions (degrees from +z towards +x) and lengths: the main fan of each wing, and the tail fan
WING_RIBS = ((16, 0.72), (40, 1.12), (64, 1.46), (90, 1.6), (114, 1.38), (138, 1.0), (162, 0.66))
TAIL_RIBS = ((118, 0.42), (145, 0.5), (180, 0.53), (215, 0.5), (242, 0.42))
SCALLOP = 0.09
FABRIC_GAP = 0.006


def fan_point(hub: Vector, ribs, i: int, u: float, s: float, rise: float, billow: float = 0.025) -> Vector:
    """A point of a fan's cloth: panel i (between ribs i and i+1), u across it, s out from the hub (1 = the scalloped
    edge). The cloth rises towards its edge (rise per unit) and bulges up between the ribs."""
    (a0, l0), (a1, l1) = ribs[i], ribs[i + 1]
    a = math.radians(a0 + (a1 - a0) * u)
    reach = (l0 + (l1 - l0) * u) * (1 - SCALLOP * math.sin(math.pi * u))
    r = s * reach
    lift = rise * r + billow * math.sin(math.pi * u) * s
    return hub + Vector((math.sin(a) * r, lift, math.cos(a) * r))


def fan(b: Builder, hub: Vector, ribs, mirror: bool, rise: float, cols: int = 4, rows=(0.03, 0.36, 0.7, 1.0), rib_r: float = 0.012) -> None:
    """A two-sided cloth fan over thin ribs (mirror: the left wing)."""
    sx = -1 if mirror else 1
    grid = []
    for s in rows:
        row = []
        for i in range(len(ribs) - 1):
            for c in range(cols if i < len(ribs) - 2 else cols + 1):
                p = fan_point(hub, ribs, i, c / cols, s, rise)
                row.append(Vector((p.x * sx, p.y, p.z)))
        grid.append(row)
    top = [[b.vert(p) for p in row] for row in grid]
    under = [[b.vert(p - Vector((0, FABRIC_GAP, 0))) for p in row] for row in grid]
    for r in range(len(rows) - 1):
        for c in range(len(grid[0]) - 1):
            # columns turn from +z towards +x and rows run outwards, so this order faces up (mirrored: the other)
            corners = [(r, c), (r + 1, c), (r + 1, c + 1), (r, c + 1)]
            if mirror:
                corners.reverse()
            b.face([top[i][j] for i, j in corners], G_TOP)
            b.face([under[i][j] for i, j in reversed(corners)], G_UNDER)
    for k, (a, length) in enumerate(ribs):
        d = Vector((math.sin(math.radians(a)) * sx, 0, math.cos(math.radians(a))))
        start = hub + d * 0.03 + Vector((0, rise * 0.03 - FABRIC_GAP - rib_r, 0))
        end = hub + d * (length + 0.035) + Vector((0, rise * (length + 0.035) - FABRIC_GAP - rib_r, 0))
        sweep(b, [start, end], [rib_r * (1.35 if k == 0 else 1.0)] * 2, 3, G_RIB, up=Vector((0, 1, 0)), phase=-math.pi / 3)


def build_glider() -> bpy.types.Object:
    b = Builder()
    z = Vector((0, 0, 1))
    # the staff, its capped ends, the two grips and the collars holding the fans
    sweep(b, [z * -0.97, z * 0.97], [0.033, 0.033], 8, G_STAFF)
    for sign in (1, -1):
        cap = [(0.955, 0.036), (0.97, 0.041), (1.05, 0.041), (1.085, 0.033), (1.1, 0.018)]
        sweep(b, [z * (sign * zz) for zz, _ in cap], [r for _, r in cap], 8, G_METAL, cap0=True, cap1=True)
        grip = [(-0.13, 0.034), (-0.11, 0.043), (-0.04, 0.046), (0.04, 0.046), (0.11, 0.043), (0.13, 0.034)]
        sweep(b, [z * (sign * 0.25 + zz) for zz, _ in grip], [r for _, r in grip], 8, G_LEATHER)
    for centre in (HUB.z, TAIL_HUB.z):
        sweep(b, [z * (centre - 0.05), z * (centre - 0.04), z * (centre + 0.04), z * (centre + 0.05)], [0.034, 0.042, 0.042, 0.034], 8, G_METAL)
    for hub in (HUB, TAIL_HUB):
        base = Vector((0, 0.03, hub.z))
        sweep(b, [base, base + Vector((0, 0.035, 0))], [0.05, 0.045], 8, G_METAL, up=Vector((0, 0, 1)))
    for mirror in (False, True):
        fan(b, HUB, WING_RIBS, mirror, rise=0.12)
    fan(b, TAIL_HUB, TAIL_RIBS, False, rise=0.06, cols=2, rows=(0.08, 0.5, 1.0), rib_r=0.009)
    return b.to_object("glider", flat_parts={G_RIB})


def fan_coords(P: np.ndarray):
    """For cloth pixels: (panel index, u across the panel, s out to the scalloped edge); tail panels count from 10."""
    x, z = P[..., 0], P[..., 2]
    tail = (z < TAIL_HUB.z + 0.03) & (np.abs(x) < 0.6)
    panel = np.full(x.shape, -1)
    u = np.zeros(x.shape)
    s = np.zeros(x.shape)
    for is_tail, hub, ribs in ((False, HUB, WING_RIBS), (True, TAIL_HUB, TAIL_RIBS)):
        dx, dz = x - hub.x, z - hub.z
        ang = np.degrees(np.arctan2(dx, dz)) % 360 if is_tail else np.degrees(np.arctan2(np.abs(dx), dz))
        r = np.hypot(dx, dz)
        for i in range(len(ribs) - 1):
            (a0, l0), (a1, l1) = ribs[i], ribs[i + 1]
            uu = (ang - a0) / (a1 - a0)
            sel = (tail == is_tail) & (uu >= 0) & (uu <= 1) & (panel < 0)
            reach = (l0 + (l1 - l0) * uu) * (1 - SCALLOP * np.sin(np.pi * np.clip(uu, 0, 1)))
            panel = np.where(sel, i + (10 if is_tail else 0), panel)
            u = np.where(sel, uu, u)
            s = np.where(sel, r / np.maximum(reach, 1e-6), s)
    return panel, u, s


def paint_glider(d) -> np.ndarray:
    P, N, ids = d["P"], d["N"], d["id"]
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    # cloth: red-orange, a faint weave, each panel its own shade, a gold band and a dark hem, darker seams at the ribs
    panel, u, s = fan_coords(P)
    cloth = mix(hexcol("c4441a"), hexcol("e2662a"), 0.5 + 0.5 * np.sin(panel * 2.3))
    cloth = cloth * (1 + 0.06 * fbm(P * 40, 1) + 0.08 * fbm(P * 3, 2))[..., None]
    band = smoothstep(0.6, 0.62, s) * (1 - smoothstep(0.69, 0.71, s))
    cloth = mix(cloth, hexcol("f0b443"), band * 0.85)
    cloth = mix(cloth, hexcol("7c1d0e"), smoothstep(0.9, 0.94, s))
    seam = 1 - smoothstep(0.0, 0.06, np.minimum(u, 1 - u))
    cloth = mix(cloth, hexcol("8e2a12"), seam * 0.55)
    cloth = mix(cloth, hexcol("f7a35c"), smoothstep(0.75, 1.0, 1 - np.abs(s - 0.35) * 3) * 0.12)
    under = cloth * 0.78
    cloth = shade(cloth, d, 0.6, 1.0)
    under = shade(under, d, 0.6, 1.0)
    # wood: lengthwise grain round the staff, lighter ribs
    ang = np.arctan2(y, x)
    grain = 0.5 + 0.5 * np.sin(ang * 5 + fbm(P * (3, 3, 0.6), 2) * 4 + z * 1.5)
    staff = mix(hexcol("9a6a3c"), hexcol("6a4426"), grain * 0.7 + 0.15 * fbm(P * (8, 8, 1.5), 2))
    staff = shade(staff, d, 0.5, 1.0, hexcol("c39466"), 0.4)
    rib = shade(mix(hexcol("b08654"), hexcol("7a5530"), 0.5 + 0.5 * fbm(P * 6, 2)), d, 0.5, 1.0, hexcol("d8b07a"), 0.4)
    # leather wound round the grips
    wrap = 0.5 + 0.5 * np.sin(2 * np.pi * (z * 26 + ang / (2 * np.pi) * 2))
    leather = mix(hexcol("6b4128"), hexcol("3f2416"), smoothstep(0.55, 0.85, wrap))
    leather = shade(leather, d, 0.45, 1.0, hexcol("94603a"), 0.4)
    metal = shade(mix(hexcol("8c6a34"), hexcol("c39a52"), 0.5 + 0.5 * fbm(P * 10, 2)), d, 0.45, 1.0, hexcol("f2d898"), 0.7)
    out = np.zeros_like(P) + hexcol("5a3a22")
    for part, colour in ((G_TOP, cloth), (G_UNDER, under), (G_STAFF, staff), (G_RIB, rib), (G_LEATHER, leather), (G_METAL, metal)):
        out[ids == part] = colour[ids == part]
    return out


def make_glider():
    glider = build_glider()
    unwrap(glider, angle=60, margin=0.006)
    probe = probe_material("glider_probe", bevel_radius=0.008)
    glider.data.materials.append(probe)
    d = bake_all(glider, GLIDER_TEX, [probe], ao_distance=0.25, margin=3)
    save_texture(paint_glider(d), TEX / "glider/glider.png", colors=48)
    count = export_abm(glider, MESH / "glider.abm")
    use_material(glider, textured_material("glider", TEX / "glider/glider.png"))
    bpy.data.materials.remove(probe)
    return glider, count


# ---------------------------------------------------------------------------------------------------------------------
# Previews: each prop with its finished texture, from two angles.

def leaf_object(door: bpy.types.Object, leaf: int) -> bpy.types.Object:
    """One leaf as its own object, its origin on the hinge (so it can swing open in the previews)."""
    mesh = door.data.copy()
    mesh.name = ("sanctuary_door_left", "sanctuary_door_right")[leaf]
    bm = bmesh.new()
    bm.from_mesh(mesh)
    layer = bm.faces.layers.float.get("leaf")
    bmesh.ops.delete(bm, geom=[f for f in bm.faces if round(f[layer]) != leaf], context="FACES")
    hinge = bl(-4 if leaf == 0 else 4, 0, 0)
    bmesh.ops.translate(bm, vec=-hinge, verts=bm.verts[:])
    bm.to_mesh(mesh)
    bm.free()
    obj = abx.link(bpy.data.objects.new(mesh.name, mesh))
    obj.location = hinge
    return obj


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
    bricks.inputs["Color1"].default_value = (0.24, 0.22, 0.2, 1)
    bricks.inputs["Color2"].default_value = (0.18, 0.17, 0.16, 1)
    bricks.inputs["Mortar"].default_value = (0.1, 0.095, 0.09, 1)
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
    cam = abx.link(bpy.data.objects.new(name, data))
    cam.location = bl(*at)
    abx.look_at(cam, bl(*target))
    return cam


def show_only(objs, everything) -> None:
    for o in everything:
        o.hide_render = o not in objs


def build() -> None:
    scene = abx.reset_scene("props")
    abx.setup_render(scene, 420, 420, 32)
    abx.sky(scene)
    day = scene.world
    abx.sun(rotation=(0.85, 0.15, 0.55), energy=3.2)
    door, door_counts = make_door()
    rock, glow, rock_count, glow_count = make_comet()
    glider, glider_count = make_glider()

    left, right = leaf_object(door, 0), leaf_object(door, 1)
    bpy.data.objects.remove(door)
    wall = stone_wall()
    ground = abx.box("ground", (40, 40, 0.4), (0, 0, -0.2), abx.material("paving", (0.36, 0.33, 0.29), roughness=0.95))
    abx.sky(scene, top=(0.04, 0.05, 0.12), bottom=(0.32, 0.2, 0.22), strength=0.9)
    dusk, scene.world = scene.world, day
    everything = [left, right, wall, ground, rock, glow, glider]
    for o in (rock, glow):
        o.location = bl(0, 30, 0)
    glider.location = bl(0, 60, 0)

    shots = []
    show_only({left, right, wall, ground}, everything)
    shots.append((camera("door_out", (6.5, 6.0, 19.0), (0, 6.0, 0), 38), "sanctuary doors, outside", None))
    shots.append((camera("comet_a", (1.7, 31.0, 2.6), (0, 30, 0), 50), "comet + glow", dusk))
    shots.append((camera("glider_above", (2.4, 63.2, 3.3), (0, 60.1, -0.15), 46), "glider, from above", None))
    shots.append((camera("door_in", (-5.5, 6.5, -17.0), (0.0, 5.6, 0), 38), "doors, inside, swung open", None))
    shots.append((camera("comet_b", (-2.5, 28.9, -1.7), (0, 30, 0), 50), "comet, other side", dusk))
    shots.append((camera("glider_below", (-1.8, 57.6, 2.6), (0, 60.1, 0.0), 46), "glider, from below (the flyer's view)", None))
    previews, labels = [], []
    for i, (cam, label, world) in enumerate(shots):
        if cam.name.startswith("door"):
            show_only({left, right, wall, ground}, everything)
            opening = math.radians(38) if cam.name == "door_in" else 0.0
            left.rotation_euler = (0, 0, opening)
            right.rotation_euler = (0, 0, -opening)
        elif cam.name.startswith("comet"):
            show_only({rock, glow}, everything)
        else:
            show_only({glider}, everything)
        scene.world = world or day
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
    print("triangles: door", door_counts, "comet", rock_count, "glow", glow_count, "glider", glider_count)
    abx.save_blend("props")


if __name__ == "__main__":
    build()
