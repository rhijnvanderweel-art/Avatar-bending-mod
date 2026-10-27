"""Earthen Moon's ball, modelled in Blender (decision 113).

A moon of torn-up ground 50 blocks across. In Blender it is a lumpy sphere (two Displace modifiers: broad swells and
rocky facets), with great boulders and slabs of ground jutting out of it and a few craters punched into it. The shape
is then turned into blocks: every cell of a 64^3 grid whose centre lies inside it (and outside the craters) becomes one
block of the ball, so in the game it is built from real blocks, one per cell, textured with the blocks the avatar
actually tore out of the ground. Per block the export stores:

- its build order: the ball grows from its heart outwards, a little unevenly, as the blocks fly in;
- a material region: smooth noise, so the different kinds of block form patches instead of salt and pepper;
- its depth below the surface.

Writes models/voxel/earthen_moon.abv, tools/blender/blend/earthen_moon.blend and preview pictures (with stand-in
grass, dirt, stone and gravel colours; in the game the blocks come from the ground).
"""
from __future__ import annotations

import math
import random
import sys
from collections import deque
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bmesh  # noqa: E402
import bpy  # noqa: E402
from mathutils import Euler, Vector, noise  # noqa: E402
from mathutils.bvhtree import BVHTree  # noqa: E402

RADIUS = 25.0
GRID = 64
SEED = 113


def random_direction(rng: random.Random) -> Vector:
    z = rng.uniform(-1, 1)
    a = rng.uniform(0, 2 * math.pi)
    r = math.sqrt(1 - z * z)
    return Vector((r * math.cos(a), r * math.sin(a), z))


def add_object(name: str, mesh_data) -> bpy.types.Object:
    obj = bpy.data.objects.new(name, mesh_data)
    return abx.link(obj)


def sphere(name: str, radius: float, location=(0, 0, 0), segments: int = 48, rings: int = 32) -> bpy.types.Object:
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=segments, v_segments=rings, radius=radius)
    bm.to_mesh(mesh)
    bm.free()
    obj = add_object(name, mesh)
    obj.location = location
    return obj


def model(rng: random.Random):
    """The ball as Blender objects: (solid parts, craters)."""
    core = sphere("core", RADIUS - 1.5)
    for name, kind, scale, strength in (("swells", "CLOUDS", 9.0, 5.0), ("facets", "VORONOI", 4.0, 2.2)):
        tex = bpy.data.textures.new(name, kind)
        tex.noise_scale = scale
        mod = core.modifiers.new(name, "DISPLACE")
        mod.texture = tex
        mod.strength = strength
        mod.mid_level = 0.5
    solids = [core]
    # boulders jutting out of the surface
    for i in range(10):
        d = random_direction(rng)
        size = rng.uniform(6.5, 11.5)
        b = abx.box(f"boulder{i}", (size, size * rng.uniform(0.7, 1.1), size * rng.uniform(0.6, 1.0)),
                    tuple(d * rng.uniform(RADIUS - 3.5, RADIUS + 0.5)))
        b.rotation_euler = Euler((rng.uniform(0, 3.1), rng.uniform(0, 3.1), rng.uniform(0, 3.1)))
        solids.append(b)
    # slabs of torn-up ground standing out like plates
    for i in range(5):
        d = random_direction(rng)
        s = abx.box(f"slab{i}", (rng.uniform(13, 18), rng.uniform(3, 4.5), rng.uniform(8, 12)), tuple(d * rng.uniform(RADIUS - 1, RADIUS + 1.5)))
        s.rotation_euler = d.to_track_quat("Y", "Z").to_euler()
        s.rotation_euler.rotate(Euler((rng.uniform(-0.5, 0.5), rng.uniform(-0.3, 0.3), rng.uniform(-0.6, 0.6))))
        solids.append(s)
    # craters punched into it
    craters = []
    for i in range(4):
        d = random_direction(rng)
        craters.append(sphere(f"crater{i}", rng.uniform(5, 8), tuple(d * rng.uniform(RADIUS + 2.5, RADIUS + 4.5)), 24, 16))
    return solids, craters


def trees(objs):
    deps = bpy.context.evaluated_depsgraph_get()
    out = []
    for o in objs:
        ev = o.evaluated_get(deps)
        mesh = ev.to_mesh()
        mesh.transform(o.matrix_world)
        verts = [v.co.copy() for v in mesh.vertices]
        polys = [tuple(p.vertices) for p in mesh.polygons]
        tree = BVHTree.FromPolygons(verts, polys)
        reach = max(v.length for v in verts)
        center = sum(verts, Vector()) / len(verts)
        bound = max((v - center).length for v in verts)
        out.append((tree, center, bound))
        ev.to_mesh_clear()
    return out


def inside(trees_, p: Vector) -> bool:
    for tree, center, bound in trees_:
        if (p - center).length > bound + 0.5:
            continue
        hit = tree.find_nearest(p)
        if hit[0] is not None and (hit[0] - p).dot(hit[1]) > 0:
            return True
    return False


def voxelize(solid_trees, crater_trees):
    half = GRID / 2
    cells = set()
    for x in range(GRID):
        for y in range(GRID):
            for z in range(GRID):
                p = Vector((x + 0.5 - half, y + 0.5 - half, z + 0.5 - half))
                if p.length > RADIUS + 9:
                    continue
                if inside(solid_trees, p) and not inside(crater_trees, p):
                    cells.add((x, y, z))
    return cells


def depths(cells):
    """Distance (in cells, 6-neighbour steps) to the outside, capped at 15."""
    dist = {}
    q = deque()
    for c in cells:
        x, y, z = c
        if any((x + dx, y + dy, z + dz) not in cells for dx, dy, dz in NEIGHBOURS):
            dist[c] = 0
            q.append(c)
    while q:
        c = q.popleft()
        if dist[c] >= 15:
            continue
        for dx, dy, dz in NEIGHBOURS:
            n = (c[0] + dx, c[1] + dy, c[2] + dz)
            if n in cells and n not in dist:
                dist[n] = dist[c] + 1
                q.append(n)
    return {c: dist.get(c, 15) for c in cells}


NEIGHBOURS = [(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)]


def ranks(values: dict) -> dict:
    """Each key's place in the sorted values, scaled to 0-255 (so the bytes are evenly spread)."""
    order = sorted(values, key=values.get)
    n = len(order)
    return {k: min(255, i * 256 // n) for i, k in enumerate(order)}


DEMO = [((0.30, 0.55, 0.20), (0.42, 0.31, 0.20)), ((0.42, 0.31, 0.20), None), ((0.47, 0.47, 0.47), None), ((0.40, 0.38, 0.36), None)]


def demo_colour(region: int, face: int):
    """Stand-in materials for the preview: grass (green top), dirt, stone, gravel."""
    kind = 0 if region < 110 else 1 if region < 175 else 2 if region < 235 else 3
    top, side = DEMO[kind]
    if kind == 0 and face != 2:  # only the face pointing up (+Z) is green
        return side
    return top


def preview_mesh(cells, order, region, threshold: int, name: str) -> bpy.types.Object:
    shown = {c for c in cells if order[c] <= threshold}
    half = GRID / 2
    bm = bmesh.new()
    col = bm.loops.layers.color.new("Col")
    corners = {
        0: [(1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)], 1: [(0, 0, 0), (0, 0, 1), (0, 1, 1), (0, 1, 0)],
        2: [(0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)], 3: [(0, 0, 0), (0, 1, 0), (1, 1, 0), (1, 0, 0)],
        4: [(0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)], 5: [(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)],
    }
    dirs = {0: (1, 0, 0), 1: (-1, 0, 0), 2: (0, 0, 1), 3: (0, 0, -1), 4: (0, 1, 0), 5: (0, -1, 0)}
    for c in shown:
        for f, (dx, dy, dz) in dirs.items():
            if (c[0] + dx, c[1] + dy, c[2] + dz) in shown:
                continue
            vs = [bm.verts.new((c[0] + a - half, c[1] + b - half, c[2] + d - half)) for a, b, d in corners[f]]
            face = bm.faces.new(vs)
            shade = 0.88 + 0.12 * ((hash(c) >> 3) % 7) / 6
            rgb = demo_colour(region[c], f)
            for loop in face.loops:
                loop[col] = (rgb[0] * shade, rgb[1] * shade, rgb[2] * shade, 1)
    mesh = bpy.data.meshes.new(name)
    bm.to_mesh(mesh)
    bm.free()
    obj = add_object(name, mesh)
    mat = abx.material(name + "_mat", (1, 1, 1), roughness=0.9)
    nt = mat.node_tree
    attr = nt.nodes.new("ShaderNodeVertexColor")
    attr.layer_name = "Col"
    nt.links.new(attr.outputs["Color"], nt.nodes["Principled BSDF"].inputs["Base Color"])
    mesh.materials.append(mat)
    return obj


def build() -> None:
    scene = abx.reset_scene("earthen_moon")
    rng = random.Random(SEED)
    solids, craters = model(rng)
    cells = voxelize(trees(solids), trees(craters))
    # keep only the main body (anything floating loose after the craters is dropped)
    start = min(cells, key=lambda c: (c[0] - 32) ** 2 + (c[1] - 32) ** 2 + (c[2] - 32) ** 2)
    body, q = {start}, deque([start])
    while q:
        c = q.popleft()
        for dx, dy, dz in NEIGHBOURS:
            n = (c[0] + dx, c[1] + dy, c[2] + dz)
            if n in cells and n not in body:
                body.add(n)
                q.append(n)
    cells = body
    depth = depths(cells)
    nrng = random.Random(SEED + 1)
    grow = {c: math.dist(c, (31.5, 31.5, 31.5)) + 3.5 * noise.noise(Vector(c) * 0.13) + nrng.uniform(0, 1.2) for c in cells}
    order = ranks(grow)
    region = ranks({c: noise.noise(Vector(c) * 0.085 + Vector((7.1, 3.3, 1.9))) + 0.35 * noise.noise(Vector(c) * 0.21) for c in cells})
    out = sorted(cells, key=lambda c: order[c])
    # Blender (x, y, z) cells to the mod's (x, y up, z): the same swap as abx.to_mc
    rows = [(GRID - 1 - c[0], c[2], c[1], order[c], region[c], min(255, depth[c])) for c in out]
    abx.write_abv(abx.ASSETS / "models/voxel/earthen_moon.abv", GRID, RADIUS, rows)
    surface = sum(1 for c in cells if depth[c] == 0)
    print(f"earthen moon: {len(cells)} blocks, {surface} on the surface")

    # hide the modelling objects in renders; show the block version, growing
    for o in solids + craters:
        o.hide_render = True
        o.display_type = "WIRE"
    abx.setup_render(scene, 400, 400, 16)
    abx.sky(scene, top=(0.25, 0.45, 0.8), bottom=(0.7, 0.8, 0.92))
    abx.sun(rotation=(0.7, 0.3, 0.8), energy=3.2)
    cam_data = bpy.data.cameras.new("cam")
    cam_data.lens = 50
    cam = abx.link(bpy.data.objects.new("cam", cam_data))
    previews, labels = [], []
    stages = [(70, "a quarter built"), (160, "two thirds"), (255, "complete")]
    for threshold, label in stages:
        ball = preview_mesh(cells, order, region, threshold, f"blocks_{threshold}")
        for view, (pos, roll) in {"side": ((0, -150, 30), 0), "below": ((60, -110, -70), 0)}.items():
            cam.location = pos
            abx.look_at(cam, Vector((0, 0, 0)), roll)
            previews.append(abx.render(scene, abx.PREVIEW_DIR / "earthen_moon" / f"{threshold}_{view}.png", cam))
            labels.append(f"{label}, {view}")
        if threshold != 255:
            ball.hide_render = True
    abx.contact_sheet(previews, 3 if len(previews) == 3 else 2, abx.PREVIEW_DIR / "earthen_moon.jpg", labels)
    for p in previews:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "earthen_moon").rmdir()
    abx.save_blend("earthen_moon")


if __name__ == "__main__":
    build()
