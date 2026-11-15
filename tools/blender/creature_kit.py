"""Shared kit for the rigged creatures of the Spirit World (decision 128): Koh, Wan Shi Tong and the roaming spirits.

Every creature is one mesh with a skeleton, built in Python (no hand modelling) and exported as `.abm` animated meshes
(abx.write_abm): one file per animation, all with the same vertices, UVs and triangles, only the positions and normals
change from frame to frame, so the game can cross-fade between animations of one creature. How it works:

- **Shape**: pieces made directly (tubes along a path with rotation-minimising frames, parametric shells and grids)
  or from signed distances (koizilla_shape's primitives, marching cubes, quadric decimation). Every piece is closed
  and wound counter-clockwise from outside, so it draws right with back-face culling.
- **Skeleton** (`Skeleton`): bones with a rest head position; a pose gives each bone a transform relative to its parent
  (a rotation about its own head, a translation) or a world matrix outright (for spines driven along a curve, legs
  placed by inverse kinematics). Vertices follow up to four bones (linear blend skinning).
- **Texture**: the pieces are unwrapped into one atlas (xatlas) and painted texel by texel from the rest position,
  normal, piece tag and the piece's own coordinates (along a leg, round a tube, across a plate). Ambient occlusion is
  baked by Cycles into the atlas and multiplied in, so the shading is in the texture and the vertex colours stay
  white (alpha only, for pieces that fade).
- **Previews**: Cycles renders of chosen frames from three-quarter views, tiled into tools/blender/previews/.

Coordinates are the mod's model space throughout: x the creature's left, y up, z forward (Blender gets (-x, z, y)).
Creatures are built in blocks; each export divides by its scale (blocks per model unit) so every position stays within
+-3.9 units.
"""
from __future__ import annotations

import json
import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
from build_koizilla import fill, keep_big, rasterize, simplify  # noqa: E402
from koizilla_shape import evaluate, grid_sdf  # noqa: E402

import bpy  # noqa: E402
import xatlas  # noqa: E402
from mathutils import Vector  # noqa: E402
from PIL import Image  # noqa: E402
from skimage.measure import marching_cubes  # noqa: E402

MESH = abx.ASSETS / "models/mesh"
TEXTURES = abx.ASSETS / "textures/entity"
CREATURES_JSON = MESH / "creatures.json"


# ------------------------------------------------------------------ small maths

def unit(v):
    v = np.asarray(v, dtype=float)
    n = np.linalg.norm(v, axis=-1, keepdims=True)
    return v / np.maximum(n, 1e-12)


def ss(a, b, x):
    """Smoothstep from a (0) to b (1); a may be greater than b."""
    t = np.clip((np.asarray(x, dtype=float) - a) / (b - a), 0.0, 1.0)
    return t * t * (3 - 2 * t)


def ease(t):
    t = min(1.0, max(0.0, float(t)))
    return t * t * (3 - 2 * t)


def rot(axis, ang) -> np.ndarray:
    """A rotation by ang radians about axis (right-handed)."""
    x, y, z = unit(axis)
    c, s, t = math.cos(ang), math.sin(ang), 1 - math.cos(ang)
    return np.array([[t * x * x + c, t * x * y - s * z, t * x * z + s * y],
                     [t * x * y + s * z, t * y * y + c, t * y * z - s * x],
                     [t * x * z - s * y, t * y * z + s * x, t * z * z + c]])


def rx(a):
    return rot((1, 0, 0), a)


def ry(a):
    return rot((0, 1, 0), a)


def rz(a):
    return rot((0, 0, 1), a)


def T4(p) -> np.ndarray:
    m = np.eye(4)
    m[:3, 3] = p
    return m


def M4(R, p=None) -> np.ndarray:
    m = np.eye(4)
    m[:3, :3] = R
    if p is not None:
        m[:3, 3] = p
    return m


def frame_to(d0, n0, d1, n1) -> np.ndarray:
    """The rotation taking direction d0 to d1 and the plane normal n0 to n1 (both pairs made orthonormal)."""
    def basis(d, n):
        d = unit(d)
        n = unit(np.asarray(n, float) - d * (np.dot(n, d)))
        return np.stack([d, n, np.cross(d, n)], axis=1)
    return basis(d1, n1) @ basis(d0, n0).T


def ik2(hip, target, l1, l2, pole):
    """Two-bone inverse kinematics: the knee for a limb from hip to target, bending towards pole."""
    hip, target, pole = (np.asarray(v, float) for v in (hip, target, pole))
    d = target - hip
    dist = float(np.linalg.norm(d))
    dist = min(max(dist, abs(l1 - l2) + 1e-4), l1 + l2 - 1e-4)
    u = unit(d)
    a = (l1 * l1 - l2 * l2 + dist * dist) / (2 * dist)
    h = math.sqrt(max(l1 * l1 - a * a, 0.0))
    v = unit(pole - u * np.dot(pole, u))
    knee = hip + u * a + v * h
    end = hip + u * dist
    return knee, end


def slerp_mat(A, B, t):
    """Blends two rotation matrices (via quaternions)."""
    from mathutils import Matrix
    qa = Matrix(A.tolist()).to_quaternion()
    qb = Matrix(B.tolist()).to_quaternion()
    return np.array(qa.slerp(qb, t).to_matrix())


# ------------------------------------------------------------------ skeleton

class Skeleton:
    """Bones with rest heads (blocks, model space). Parents come before their children."""

    def __init__(self):
        self.names, self.parent, self.head = [], [], []
        self.index = {}

    def add(self, name, parent, head) -> int:
        assert name not in self.index, name
        self.index[name] = len(self.names)
        self.names.append(name)
        self.parent.append(-1 if parent is None else self.index[parent])
        self.head.append(np.asarray(head, dtype=float))
        return self.index[name]

    def __getitem__(self, name) -> int:
        return self.index[name]

    def __len__(self):
        return len(self.names)

    def solve(self, local=None, world=None):
        """Skin matrices (rest -> posed) for a pose: local[name] = 3x3 rotation about the bone's head or a 4x4
        (rotation and translation in the parent's rest axes); world[name] = the bone's posed frame as a 4x4 (its
        origin is where its head goes). Returns (skin matrices, world matrices)."""
        local, world = local or {}, world or {}
        nb = len(self.names)
        M = np.zeros((nb, 4, 4))
        for i, n in enumerate(self.names):
            if n in world:
                M[i] = world[n]
                continue
            L = local.get(n)
            L = np.eye(4) if L is None else (M4(L) if np.shape(L) == (3, 3) else np.asarray(L))
            p = self.parent[i]
            M[i] = (T4(self.head[i]) if p < 0 else M[p] @ T4(self.head[i] - self.head[p])) @ L
        S = M @ np.stack([T4(-h) for h in self.head])
        return S, M


def skin(V, BI, W, S):
    Vh = np.c_[V, np.ones(len(V))]
    out = np.zeros((len(V), 3))
    for k in range(BI.shape[1]):
        out += W[:, k, None] * np.einsum("nij,nj->ni", S[BI[:, k]], Vh)[:, :3]
    return out


# ------------------------------------------------------------------ geometry pieces

def grid_faces(nu, nv, wrap_u=False, wrap_v=False) -> np.ndarray:
    idx = np.arange(nu * nv).reshape(nu, nv)
    iu = np.arange(nu if wrap_u else nu - 1)
    jv = np.arange(nv if wrap_v else nv - 1)
    I, J = np.meshgrid(iu, jv, indexing="ij")
    a = idx[I, J]
    b = idx[(I + 1) % nu, J]
    c = idx[(I + 1) % nu, (J + 1) % nv]
    d = idx[I, (J + 1) % nv]
    return np.concatenate([np.stack([a, b, c], -1).reshape(-1, 3), np.stack([a, c, d], -1).reshape(-1, 3)])


def signed_volume(V, F) -> float:
    a, b, c = V[F[:, 0]], V[F[:, 1]], V[F[:, 2]]
    return float(np.einsum("ij,ij->i", a, np.cross(b, c)).sum() / 6.0)


def outward(V, F) -> np.ndarray:
    """F wound counter-clockwise from outside (a closed piece has positive volume)."""
    return F if signed_volume(V, F) >= 0 else F[:, [0, 2, 1]]


def check_closed(V, F, name="") -> None:
    """Every edge used once in each direction: a closed piece wound consistently."""
    from collections import Counter
    e = Counter((int(a), int(b)) for t in F for a, b in ((t[0], t[1]), (t[1], t[2]), (t[2], t[0])))
    bad = sum(1 for (a, b), c in e.items() if c != 1 or e.get((b, a), 0) != 1)
    if bad:
        print(f"  warning: {name} has {bad} edges that are open or wound inconsistently")


def vertex_normals(V, F):
    fn = np.cross(V[F[:, 1]] - V[F[:, 0]], V[F[:, 2]] - V[F[:, 0]])
    N = np.zeros_like(V)
    for k in range(3):
        np.add.at(N, F[:, k], fn)
    return N / np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-12)


def rmf(path, up=(0.0, 1.0, 0.0)):
    """Rotation-minimising frames along a polyline: tangent, up and side (x = up x tangent)."""
    path = np.asarray(path, float)
    n = len(path)
    T = unit(np.gradient(path, axis=0))
    U = np.zeros_like(path)
    up = np.asarray(up, float)
    u0 = up - T[0] * np.dot(up, T[0])
    if np.linalg.norm(u0) < 1e-6:
        u0 = np.array([0.0, 0.0, 1.0]) - T[0] * T[0, 2]
    U[0] = unit(u0)
    for i in range(n - 1):
        v1 = path[i + 1] - path[i]
        c1 = float(v1 @ v1)
        if c1 < 1e-14:
            U[i + 1] = U[i]
            continue
        rL = U[i] - (2 / c1) * (v1 @ U[i]) * v1
        tL = T[i] - (2 / c1) * (v1 @ T[i]) * v1
        v2 = T[i + 1] - tL
        c2 = float(v2 @ v2)
        U[i + 1] = rL - (2 / c2) * (v2 @ rL) * v2 if c2 > 1e-14 else rL
        U[i + 1] = unit(U[i + 1] - T[i + 1] * np.dot(U[i + 1], T[i + 1]))
    X = np.cross(U, T)
    return T, U, X


def tube(path, radius, sides, up=(0.0, 1.0, 0.0), twist=None, tip=True, cap=True):
    """A closed tube along path; radius per ring, (n,) or (n, 2) for (side, up) radii. The start is capped flat (a
    centre vertex), the end closes to a point when tip. Returns V, F and per-vertex (t along 0..1, angle round 0..1)."""
    path = np.asarray(path, float)
    n = len(path)
    rad = np.asarray(radius, float)
    if rad.ndim == 1:
        rad = np.stack([rad, rad], axis=1)
    T, U, X = rmf(path, up)
    ang = 2 * np.pi * np.arange(sides) / sides
    tw = np.zeros(n) if twist is None else np.asarray(twist, float)
    a = ang[None, :] + tw[:, None]
    V = path[:, None, :] + X[:, None, :] * (np.cos(a) * rad[:, 0:1])[..., None] + U[:, None, :] * (np.sin(a) * rad[:, 1:2])[..., None]
    V = V.reshape(-1, 3)
    seg = np.r_[0.0, np.cumsum(np.linalg.norm(np.diff(path, axis=0), axis=1))]
    tt = seg / max(seg[-1], 1e-9)
    t_attr = np.repeat(tt, sides)
    a_attr = np.tile(np.arange(sides) / sides, n)
    F = grid_faces(n, sides, wrap_v=True).tolist()
    extra_t, extra_a = [], []
    V = list(V)
    if cap:
        c0 = len(V)
        V.append(path[0] - T[0] * rad[0].mean() * 0.35)
        extra_t.append(0.0)
        extra_a.append(0.0)
        for j in range(sides):
            F.append([c0, j, (j + 1) % sides])
    c1 = len(V)
    V.append(path[-1] + T[-1] * (rad[-1].mean() * (0.35 if not tip else 0.0)))
    extra_t.append(1.0)
    extra_a.append(0.0)
    base = (n - 1) * sides
    for j in range(sides):
        F.append([c1, base + (j + 1) % sides, base + j])
    V = np.array(V)
    F = outward(V, np.array(F))
    return V, F, np.r_[t_attr, extra_t], np.r_[a_attr, extra_a]


def shell(outer, inner, nu, nv):
    """A closed shell from two (nu, nv, 3) grids of points (outer and inner surface) joined round their borders."""
    O = np.asarray(outer, float).reshape(-1, 3)
    I = np.asarray(inner, float).reshape(-1, 3)
    V = np.vstack([O, I])
    off = nu * nv
    Fo = grid_faces(nu, nv)
    Fi = grid_faces(nu, nv)[:, [0, 2, 1]] + off
    directed = {(int(a), int(b)) for t in Fo for a, b in ((t[0], t[1]), (t[1], t[2]), (t[2], t[0]))}
    rim = []
    border = [(i, 0) for i in range(nu - 1)] + [(nu - 1, j) for j in range(nv - 1)] + \
             [(i, nv - 1) for i in range(nu - 1, 0, -1)] + [(0, j) for j in range(nv - 1, 0, -1)]
    for k in range(len(border)):
        (i0, j0), (i1, j1) = border[k], border[(k + 1) % len(border)]
        a, b = i0 * nv + j0, i1 * nv + j1
        if (a, b) in directed:
            a, b = b, a
        # the rim runs each border edge against the outer surface (and with the flipped inner one)
        rim += [(a, b, b + off), (a, b + off, a + off)]
    F = np.vstack([Fo, Fi, np.array(rim)])
    # the rim's winding follows the surfaces': make the whole piece face outwards
    return V, outward(V, F)


def sdf_mesh(prims, subs, lo, hi, h, target):
    """Marching cubes over the blended distance of prims (minus subs), loose specks dropped, decimated to target
    triangles, wound outwards."""
    vol, origin = grid_sdf(prims, subs, lo, hi, h)
    return volume_mesh(vol, origin, h, target)


def volume_mesh(vol, origin, h, target):
    V, F, _, _ = marching_cubes(vol, level=0.0, spacing=(h, h, h), gradient_direction="ascent")
    V = V + origin
    F = F[:, [0, 2, 1]].astype(np.int64)
    V, F = keep_big(V, F)
    V, F = simplify(V, F, target)
    return V, outward(V, F)


def prim_weights(prims, subs, V, skel: Skeleton, extra=None):
    """Up to four bones per vertex from how near each primitive's surface is (as koizilla_shape.weights), and the tag of
    the nearest primitive (a carved surface takes its carving's tag)."""
    D = np.stack([p(V) for p in prims], axis=1)
    dmin = D.min(axis=1, keepdims=True)
    blends = np.array([p.blend for p in prims])[None, :]
    Wp = np.exp(-np.maximum(D - dmin, 0.0) / blends)
    per = np.zeros((len(V), len(skel)))
    for j, p in enumerate(prims):
        per[:, skel[p.bone]] += Wp[:, j]
    if extra is not None:
        per = extra(V, per)
    BI, W = top4(per)
    tags = np.array([prims[j].tag for j in D.argmin(axis=1)], dtype=object)
    for p in subs:
        tags[np.abs(p(V)) < 0.03] = p.tag
    return BI, W, tags


def top4(per):
    order = np.argsort(-per, axis=1)[:, :4]
    top = np.take_along_axis(per, order, axis=1)
    top[top < 0.02 * top[:, :1]] = 0.0
    top = top / np.maximum(top.sum(axis=1, keepdims=True), 1e-12)
    return order.astype(np.int32), top


def chain_weights(t, knots, bones, width=0.06):
    """Weights along a chain: bones[i] carries t in [knots[i], knots[i+1]], blending over width at each knot."""
    t = np.asarray(t, float)
    w = np.zeros((len(t), len(bones)))
    w[:, 0] = 1.0
    for i, k in enumerate(knots[1:len(bones)], start=1):
        f = ss(k - width, k + width, t)
        w[:, i] = f
        w[:, :i] *= (1 - f)[:, None]
    return w


class Model:
    """The pieces of one creature: positions (blocks, rest pose), triangles, bones and weights, a tag per vertex
    (what it is, for painting), named attributes (the piece's own coordinates) and an alpha per vertex."""

    def __init__(self, skel: Skeleton):
        self.skel = skel
        self.pieces = []

    def add(self, V, F, bones, tag, attrs=None, alpha=None, name=""):
        V = np.asarray(V, float)
        F = np.asarray(F, np.int64)
        n = len(V)
        if isinstance(bones, (str, int, np.integer)):
            b = self.skel[bones] if isinstance(bones, str) else int(bones)
            BI = np.zeros((n, 4), np.int32)
            BI[:, 0] = b
            W = np.zeros((n, 4))
            W[:, 0] = 1.0
        else:
            BI, W = bones
            BI = np.asarray(BI, np.int32)
            W = np.asarray(W, float)
            if BI.shape[1] < 4:
                BI = np.c_[BI, np.zeros((n, 4 - BI.shape[1]), np.int32)]
                W = np.c_[W, np.zeros((n, 4 - W.shape[1]))]
        tags = np.asarray([tag] * n if isinstance(tag, str) else tag, dtype=object)
        self.pieces.append(dict(V=V, F=F, BI=BI, W=W, tag=tags, attrs=dict(attrs or {}),
                                alpha=np.full(n, 255.0) if alpha is None else np.asarray(alpha, float), name=name or str(tag)))

    def add_weighted(self, V, F, per_bone_names, weights, tag, attrs=None, alpha=None):
        """A piece whose weights are given per named bone: weights (n, k) for per_bone_names (k)."""
        per = np.zeros((len(V), len(self.skel)))
        for j, nm in enumerate(per_bone_names):
            per[:, self.skel[nm]] += weights[:, j]
        self.add(V, F, top4(per), tag, attrs, alpha)

    def build(self):
        offs = np.cumsum([0] + [len(p["V"]) for p in self.pieces])
        self.V = np.vstack([p["V"] for p in self.pieces])
        self.F = np.vstack([p["F"] + o for p, o in zip(self.pieces, offs)])
        self.BI = np.vstack([p["BI"] for p in self.pieces])
        self.W = np.vstack([p["W"] for p in self.pieces])
        self.tag = np.concatenate([p["tag"] for p in self.pieces])
        self.alpha = np.concatenate([p["alpha"] for p in self.pieces])
        names = sorted({k for p in self.pieces for k in p["attrs"]})
        self.attrs = {k: np.concatenate([np.asarray(p["attrs"].get(k, np.zeros(len(p["V"]))), float) for p in self.pieces])
                      for k in names}
        self.piece_of = np.concatenate([np.full(len(p["V"]), i) for i, p in enumerate(self.pieces)])
        print(f"  {len(self.pieces)} pieces, {len(self.V)} vertices, {len(self.F)} triangles")
        return self

    def pose(self, local=None, world=None):
        S, _ = self.skel.solve(local, world)
        return skin(self.V, self.BI, self.W, S)


# ------------------------------------------------------------------ atlas, painting, baking

class Atlas:
    """The model unwrapped: vmap (atlas vertex -> model vertex), triangles in atlas indices, UVs (v down, as the game
    reads them)."""

    def __init__(self, model: Model, size: int, padding: int = 4):
        at = xatlas.Atlas()
        N = vertex_normals(model.V, model.F)
        at.add_mesh(model.V.astype(np.float32), model.F.astype(np.uint32), N.astype(np.float32))
        co = xatlas.ChartOptions()
        co.max_iterations = 2
        co.max_cost = 8.0
        co.normal_deviation_weight = 1.0
        co.roundness_weight = 0.005
        co.straightness_weight = 3.0
        po = xatlas.PackOptions()
        po.resolution = size
        po.padding = padding
        po.bilinear = True
        po.bruteForce = False
        at.generate(co, po)
        vmap, ind, uvs = at[0]
        self.vmap = vmap.astype(np.int64)
        self.F = ind.astype(np.int64)
        self.UV = uvs.astype(float)
        self.size = size
        print(f"  atlas {size}: {len(self.vmap)} vertices after seams, utilisation {float(at.utilization):.2f}")


def texels(model: Model, atlas: Atlas, V=None):
    """Every texel the atlas covers: its pixel index and the interpolated position, normal, tag and attributes."""
    V = model.V if V is None else V
    Va = V[atlas.vmap]
    Na = vertex_normals(V, model.F)[atlas.vmap]
    idx, tri, bary = rasterize(atlas.UV, atlas.F, atlas.size)
    Fv = atlas.F[tri]
    P = np.einsum("nk,nkj->nj", bary, Va[Fv])
    N = unit(np.einsum("nk,nkj->nj", bary, Na[Fv]))
    tag = model.tag[atlas.vmap][Fv[:, 0]]
    A = {k: np.einsum("nk,nk->n", bary, a[atlas.vmap][Fv]) for k, a in model.attrs.items()}
    A["piece"] = model.piece_of[atlas.vmap][Fv[:, 0]]
    return idx, P, N, tag, A


def blender_mesh(name, V, F, UV=None, colors=None):
    """A Blender mesh object from model-space positions (blocks) and triangles; UVs as the game reads them."""
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata([(-x, z, y) for x, y, z in V], [], F.tolist())
    if UV is not None:
        uv = mesh.uv_layers.new(name="UV")
        loops = np.array([lp.vertex_index for lp in mesh.loops])
        uvv = UV[loops]
        uv.data.foreach_set("uv", np.c_[uvv[:, 0], 1 - uvv[:, 1]].ravel())
    if colors is not None:
        col = mesh.color_attributes.new("Col", "FLOAT_COLOR", "POINT")
        col.data.foreach_set("color", np.asarray(colors, float).ravel())
    mesh.polygons.foreach_set("use_smooth", [True] * len(mesh.polygons))
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    return obj


def bake_ao(V, atlas: Atlas, distance: float, samples: int = 64, ground: float | None = None) -> np.ndarray:
    """Ambient occlusion of the mesh at positions V (atlas vertices), baked by Cycles into the atlas (rows as the game
    reads them). With ground, a floor at that height occludes too."""
    scene = abx.reset_scene("ao_bake")
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = samples
    scene.world = bpy.data.worlds.new("ao_world")
    scene.world.light_settings.distance = distance
    obj = blender_mesh("bake", V, atlas.F, atlas.UV)
    if ground is not None:
        g = 400.0
        mesh = bpy.data.meshes.new("ground")
        mesh.from_pydata([(-g, -g, ground), (g, -g, ground), (g, g, ground), (-g, g, ground)], [], [(0, 1, 2, 3)])
        bpy.context.scene.collection.objects.link(bpy.data.objects.new("ground", mesh))
    img = bpy.data.images.new("ao", atlas.size, atlas.size, float_buffer=True)
    mat = bpy.data.materials.new("bake")
    mat.use_nodes = True
    node = mat.node_tree.nodes.new("ShaderNodeTexImage")
    node.image = img
    mat.node_tree.nodes.active = node
    obj.data.materials.append(mat)
    for o in bpy.context.view_layer.objects:
        o.select_set(False)
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.bake(type="AO", margin=6, use_clear=True)
    ao = np.array(img.pixels[:], dtype=np.float32).reshape(atlas.size, atlas.size, 4)[..., 0]
    return np.flipud(ao)


def save_texture(path: Path, rgb, alpha=None, covered=None):
    """An RGBA PNG from (size, size, 3) floats 0..1; texels outside every chart take the nearest painted colour."""
    path.parent.mkdir(parents=True, exist_ok=True)
    rgb = np.clip(rgb, 0, 1)
    a = np.ones(rgb.shape[:2]) if alpha is None else np.clip(alpha, 0, 1)
    img = np.concatenate([rgb, a[..., None]], axis=2)
    if covered is not None:
        img = fill(img, covered)
    Image.fromarray((img * 255 + 0.5).astype(np.uint8), "RGBA").save(path, optimize=True)


def paint_atlas(model: Model, atlas: Atlas, painter, ao=None, ao_strength=1.0, V=None):
    """Runs painter(P, N, tag, attrs) -> (rgb, glow rgb or None, alpha or None) over every texel; returns full-size
    arrays (rgb, glow, alpha, covered) with the baked occlusion multiplied into the colour."""
    size = atlas.size
    idx, P, N, tag, A = texels(model, atlas, V)
    rgb, glow, alpha = painter(P, N, tag, A)
    base = np.zeros((size * size, 3))
    base[idx] = rgb
    covered = np.zeros(size * size, bool)
    covered[idx] = True
    g = np.zeros((size * size, 3))
    if glow is not None:
        g[idx] = glow
    al = np.ones(size * size)
    if alpha is not None:
        al[idx] = alpha
    base = base.reshape(size, size, 3)
    if ao is not None:
        occ = np.clip(ao, 0, 1) ** 0.9
        base = base * (1 - ao_strength + ao_strength * occ)[..., None]
    return base, g.reshape(size, size, 3), al.reshape(size, size), covered.reshape(size, size)


# ------------------------------------------------------------------ noise

def value_noise(P, scale, seed):
    """Smooth 3D value noise in -1..1."""
    rng = np.random.default_rng(seed)
    table = rng.random((32, 32, 32)) * 2 - 1
    q = np.asarray(P, float) / scale
    b = np.floor(q).astype(int)
    f = q - b
    f = f * f * (3 - 2 * f)
    out = np.zeros(len(q))
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (f[:, 0] if dx else 1 - f[:, 0]) * (f[:, 1] if dy else 1 - f[:, 1]) * (f[:, 2] if dz else 1 - f[:, 2])
                out += w * table[(b[:, 0] + dx) % 32, (b[:, 1] + dy) % 32, (b[:, 2] + dz) % 32]
    return out


def fbm(P, scale, seed, octaves=4, gain=0.5):
    out, amp, tot = np.zeros(len(P)), 1.0, 0.0
    for o in range(octaves):
        out += amp * value_noise(P, scale / (2 ** o), seed + 17 * o)
        tot += amp
        amp *= gain
    return out / tot


def cells(P, size, seed):
    """Cellular noise: distance to the nearest and second nearest jittered feature point, and the nearest's id."""
    rng = np.random.default_rng(seed)
    table = rng.random((48, 48, 48, 4))
    q = np.asarray(P, float) / size
    base = np.floor(q).astype(int)
    d1 = np.full(len(q), 1e9)
    d2 = np.full(len(q), 1e9)
    ident = np.zeros(len(q))
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                c = base + [dx, dy, dz]
                h = table[c[:, 0] % 48, c[:, 1] % 48, c[:, 2] % 48]
                d = np.linalg.norm(q - (c + h[:, :3] * 0.85 + 0.075), axis=1)
                closer = d < d1
                d2 = np.where(closer, d1, np.minimum(d2, d))
                ident = np.where(closer, h[:, 3], ident)
                d1 = np.where(closer, d, d1)
    return d1 * size, d2 * size, ident


def hexc(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], dtype=float) / 255.0


def mix(a, b, t):
    t = np.asarray(t, float)
    if t.ndim == 1:
        t = t[:, None]
    return a * (1 - t) + b * t


# ------------------------------------------------------------------ export

class Export:
    """Writes a creature's animations as .abm files with the atlas's vertices (normals from the welded model, so the
    shading is smooth across the atlas's seams) and records them for creatures.json."""

    def __init__(self, model: Model, atlas: Atlas, scale: float, texture: str, glow: str | None = None):
        self.model, self.atlas, self.scale = model, atlas, scale
        self.texture, self.glow = texture, glow
        self.entries = {}
        self.extent = 0.0

    def write(self, name, frames, loop, ticks, notes="", events=None):
        """frames: list of (n, 3) model positions in blocks."""
        vm = self.atlas.vmap
        uvs = [tuple(map(float, uv)) for uv in self.atlas.UV]
        alpha = np.clip(self.model.alpha[vm], 0, 255).astype(int)
        colors = [int(a) << 24 | 0xFFFFFF for a in alpha]
        fp, fn = [], []
        for V in frames:
            N = vertex_normals(V, self.model.F)
            P = V[vm] / self.scale
            self.extent = max(self.extent, float(np.abs(P).max()))
            fp.append([tuple(p) for p in P])
            fn.append([tuple(n) for n in N[vm]])
        worst = max(abs(c) for fr in fp for v in fr for c in v)
        assert worst < 3.9, f"{name}: a position reaches {worst:.2f} units"
        path = MESH / f"{name}.abm"
        abx.write_abm(path, uvs, colors, fp, fn, [tuple(map(int, t)) for t in self.atlas.F])
        entry = {"frames": len(frames), "loop": loop, "ticksPerFrame": ticks, "scale": self.scale, "texture": self.texture,
                 "vertices": len(vm), "triangles": len(self.atlas.F)}
        if self.glow:
            entry["glow"] = self.glow
        if events:
            entry["events"] = events
        if notes:
            entry["notes"] = notes
        self.entries[name] = entry
        print(f"  {name}.abm: {len(frames)} frames, {len(vm)} vertices, {len(self.atlas.F)} triangles, "
              f"{path.stat().st_size // 1024} KiB, max |p| {worst:.2f}")


def record(entries: dict, creature: str, info: dict | None = None) -> None:
    """Merges a creature's meshes into models/mesh/creatures.json (each build script owns its own entries)."""
    data = json.loads(CREATURES_JSON.read_text()) if CREATURES_JSON.exists() else {}
    data.setdefault("_comment", "Rigged creature meshes made by tools/blender/build_koh.py, build_wan_shi_tong.py and "
                    "build_spirits.py (decision 128). Per mesh: frames, whether it loops, suggested game ticks per frame, "
                    "scale (blocks per model unit: draw with pose.scale(scale)), its texture and optional glow map "
                    "(drawn additively on top), and named event frames (where a blow lands).")
    data.setdefault("meshes", {})
    data.setdefault("creatures", {})
    data["meshes"].update(entries)
    if info:
        data["creatures"][creature] = info
    CREATURES_JSON.parent.mkdir(parents=True, exist_ok=True)
    CREATURES_JSON.write_text(json.dumps(data, indent=1, sort_keys=True) + "\n")


# ------------------------------------------------------------------ previews

def preview_material(name, tex: Path, glow: Path | None = None, roughness=0.55, specular=0.35, alpha_blend=False,
                     emission_strength=2.5, coat=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image = bpy.data.images.load(str(tex), check_existing=True)
    t.interpolation = "Linear"
    nt.links.new(t.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Roughness"].default_value = roughness
    bsdf.inputs["Specular IOR Level"].default_value = specular
    if coat:
        bsdf.inputs["Coat Weight"].default_value = coat
    if alpha_blend:
        va = nt.nodes.new("ShaderNodeVertexColor")
        va.layer_name = "Col"
        mul = nt.nodes.new("ShaderNodeMath")
        mul.operation = "MULTIPLY"
        nt.links.new(t.outputs["Alpha"], mul.inputs[0])
        nt.links.new(va.outputs["Alpha"], mul.inputs[1])
        nt.links.new(mul.outputs[0], bsdf.inputs["Alpha"])
    if glow is not None:
        g = nt.nodes.new("ShaderNodeTexImage")
        g.image = bpy.data.images.load(str(glow), check_existing=True)
        nt.links.new(g.outputs["Color"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = emission_strength
    return m


def stage(scene_name, ground_color=(0.05, 0.05, 0.06), sky_top=(0.07, 0.08, 0.12), sky_bottom=(0.3, 0.3, 0.34),
          size=(480, 360), samples=24, sun_energy=3.2, ground=True):
    scene = abx.reset_scene(scene_name)
    abx.setup_render(scene, size[0], size[1], samples)
    abx.sky(scene, top=sky_top, bottom=sky_bottom, strength=0.9)
    abx.sun("key", rotation=(0.75, 0.25, 0.9), energy=sun_energy)
    abx.sun("fill", rotation=(1.2, -0.3, -2.3), energy=sun_energy * 0.25)
    if ground:
        abx.box("ground", (200, 200, 0.02), (0, 0, -0.011), abx.material("ground", ground_color, roughness=0.9))
    cam = abx.link(bpy.data.objects.new("cam", bpy.data.cameras.new("cam")))
    return scene, cam


class Preview:
    """One Blender object showing the creature; set() moves its vertices to a frame."""

    def __init__(self, name, model: Model, atlas: Atlas, mat):
        self.model, self.atlas = model, atlas
        cols = np.ones((len(atlas.vmap), 4))
        cols[:, 3] = model.alpha[atlas.vmap] / 255.0
        self.obj = blender_mesh(name, model.V[atlas.vmap], atlas.F, atlas.UV, cols)
        self.obj.data.materials.append(mat)

    def set(self, V):
        P = V[self.atlas.vmap]
        co = np.c_[-P[:, 0], P[:, 2], P[:, 1]]
        self.obj.data.vertices.foreach_set("co", co.ravel())
        self.obj.data.update()


def shoot(scene, cam, at, target, lens=40):
    cam.data.lens = lens
    cam.location = (-at[0], at[2], at[1])
    abx.look_at(cam, Vector((-target[0], target[2], target[1])))


def sheet(name, shots, render_one, cols=4):
    """Renders shots (label, callable that sets the scene) and tiles them into tools/blender/previews/<name>.jpg."""
    out_dir = abx.PREVIEW_DIR / name
    images, labels = [], []
    for n, (label, setup) in enumerate(shots):
        setup()
        images.append(render_one(out_dir / f"{n:02d}.png"))
        labels.append(label)
    abx.contact_sheet(images, cols, abx.PREVIEW_DIR / f"{name}.jpg", labels)
    for p in images:
        Path(p).unlink()
    out_dir.rmdir()
    print(f"  preview: tools/blender/previews/{name}.jpg")
