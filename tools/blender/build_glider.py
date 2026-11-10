"""The wind staff's glider, modelled in Blender (decision 121, replacing the box glider of build_props.py).

Smooth this time, not boxes: a round wooden staff with metal caps, two leather grips where the hands hold it and a
carved band near each end; two broad wings fanned out from the staff's nose on wooden ribs, and a small V of tail fins
at the back. Glider space: x across the span, y up, z forward along the staff, the grips at the origin.

- **Wings**: each is a fan from the nose. Its outline runs from the nose out along a swept leading edge to a rounded
  tip and back along a trailing edge that scallops in between the ribs to the staff. Five ribs radiate from the nose;
  between them the cloth bellies upwards with the air under it. The cloth is red-orange with a slightly lighter bay
  between every other pair of ribs, a pale band following the edge and a dark hem on it.
- **Tail**: two small fins fanned back from the staff's tail, tilted up into a V, in the same cloth on three ribs.
- **Animation**: two meshes of the same shape. `glider_unfold.abm` (12 frames): the ribs fan out from along the staff
  as the glider opens on the flyer's back. `glider.abm` (16 frames, a loop): the open glider in flight, the cloth
  rippling from the leading edge back to the trailing edge and the wing tips flexing.

The design is original: a fan-winged glider on a staff, not a copy of any drawn one. Writes models/mesh/glider.abm,
glider_unfold.abm, textures/entity/glider/glider.png, tools/blender/blend/glider.blend and
tools/blender/previews/glider.jpg.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bpy  # noqa: E402
from mathutils import Vector  # noqa: E402

LOOP = 16
UNFOLD = 12
TEX_SIZE = 128
PNG = abx.ASSETS / "textures/entity/glider/glider.png"
MESH = abx.ASSETS / "models/mesh"

# the main wing: a fan from the nose, angle (degrees from the span axis towards the back) -> reach
NOSE_Z = 1.0
WING_A0, WING_A1 = 16.0, 90.0
WING_RIBS = [16.0, 34.0, 52.0, 70.0, 90.0]
WING_REACH = [(16, 1.66), (24, 1.66), (34, 1.55), (46, 1.38), (58, 1.2), (70, 1.05), (80, 0.97), (90, 0.92)]
DIHEDRAL = math.radians(7)
# the tail fins: a fan from the tail, angle (degrees from straight back towards the side) -> reach
TAIL_Z = -0.66
TAIL_A0, TAIL_A1 = 0.0, 78.0
TAIL_RIBS = [0.0, 40.0, 78.0]
TAIL_REACH = [(0, 0.5), (20, 0.6), (40, 0.62), (60, 0.55), (78, 0.4)]
TAIL_V = math.radians(26)
STAFF_Y = -0.045
STAFF_R = 0.03
STAFF_Z = (-1.18, 1.16)


def smooth(x):
    x = min(1.0, max(0.0, x))
    return x * x * (3 - 2 * x)


def reach(table, a):
    xs, ys = zip(*table)
    return float(np.interp(a, xs, ys))


def bay(ribs, a):
    """Which bay between ribs the angle is in, and how far across it (0..1)."""
    for i in range(len(ribs) - 1):
        if ribs[i] <= a <= ribs[i + 1]:
            return i, (a - ribs[i]) / (ribs[i + 1] - ribs[i])
    return len(ribs) - 2, 1.0


class Mesh:
    """Per-frame positions, UVs and triangles (two-sided parts get their own vertices for the underside)."""

    def __init__(self, frames: int):
        self.n = frames
        self.frames = [[] for _ in range(frames)]
        self.uv = []
        self.tris = []

    def vert(self, per, uv) -> int:
        i = len(self.uv)
        for f in range(self.n):
            self.frames[f].append(tuple(per[f]))
        self.uv.append(uv)
        return i

    def quad(self, a, b, c, d):
        self.tris.append((a, b, c))
        self.tris.append((a, c, d))

    def normals(self, f):
        p = np.array(self.frames[f])
        n = np.zeros_like(p)
        for a, b, c in self.tris:
            fn = np.cross(p[b] - p[a], p[c] - p[a])
            n[a] += fn
            n[b] += fn
            n[c] += fn
        return n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)

    def write(self, path: Path):
        pos = [[tuple(v) for v in fr] for fr in self.frames]
        nrm = [[tuple(v) for v in self.normals(f)] for f in range(self.n)]
        worst = max(abs(c) for fr in pos for v in fr for c in v)
        assert worst < 4.0, worst
        abx.write_abm(path, [(u, v) for u, v in self.uv], [0xFFFFFFFF] * len(self.uv), pos, nrm, self.tris)
        print(f"{path.name}: {len(self.uv)} vertices, {len(self.tris)} triangles, {self.n} frames")


# ===================================================================== the surface

def wing_point(side, a_open, rho, open_, phase, amp):
    """A point on a main wing: side +-1, open angle a (degrees), rho 0..1 from the nose to the edge, how open (0..1)."""
    a = 90.0 - (90.0 - a_open) * open_  # folded, every rib lies back along the staff
    r = reach(WING_REACH, a_open)
    i, t = bay(WING_RIBS, a_open)
    # the edge scallops in between the ribs
    r *= 1.0 - 0.07 * math.sin(math.pi * t) * (1.0 if i < len(WING_RIBS) - 2 or t < 1 else 0.0)
    d = r * rho
    x = side * math.cos(math.radians(a)) * d
    z = NOSE_Z - math.sin(math.radians(a)) * d
    span = abs(x)
    y = span * math.tan(DIHEDRAL)
    # the cloth bellies up between the ribs (none at the ribs, none at the nose or the edge)
    y += 0.06 * math.sin(math.pi * t) * math.sin(math.pi * min(1.0, rho)) * open_
    # in flight it ripples back from the leading edge, the tips flexing
    lead = 1.0 - (a_open - WING_A0) / (WING_A1 - WING_A0)
    y += amp * rho * rho * math.sin(phase - rho * 4.0 - (1 - lead) * 2.5) * (0.4 + 0.6 * lead)
    return (x, y, z)


def tail_point(side, a_open, rho, open_, phase, amp):
    a = a_open * open_
    r = reach(TAIL_REACH, a_open)
    i, t = bay(TAIL_RIBS, a_open)
    r *= 1.0 - 0.08 * math.sin(math.pi * t)
    d = r * rho
    span = math.sin(math.radians(a)) * d
    x = side * span * math.cos(TAIL_V)
    y = span * math.sin(TAIL_V) + 0.035 * math.sin(math.pi * t) * math.sin(math.pi * rho) * open_
    z = TAIL_Z - math.cos(math.radians(a)) * d
    y += amp * 0.7 * rho * rho * math.sin(phase - rho * 3.0 - 1.4)
    return (x, y, z)


def frame_params(kind, f):
    """(how open, flutter phase, flutter amplitude) of a frame of the unfold or the loop."""
    if kind == "unfold":
        return smooth(f / (UNFOLD - 1)), 0.0, 0.0
    return 1.0, 2 * math.pi * f / LOOP, 0.022


def cloth(m: Mesh, kind, point, a0, a1, na, nr, u_box, side, flip=False):
    """A fan of cloth, two-sided: point(side, a, rho, open, phase, amp); u_box = (u0, v0, u1, v1) in the atlas. The
    angle turns the other way round the tail's fan than round the wing's (flip), so the winding follows it."""
    for face in (1, -1):
        grid = []
        for j in range(nr + 1):
            rho = j / nr
            row = []
            for i in range(na + 1):
                a = a0 + (a1 - a0) * i / na
                per = []
                for f in range(m.n):
                    o, ph, amp = frame_params(kind, f)
                    x, y, z = point(side, a, rho, o, ph, amp)
                    per.append((x, y + (0.0 if face > 0 else -0.004), z))
                u0, v0, u1, v1 = u_box
                row.append(m.vert(per, (u0 + (u1 - u0) * i / na, v0 + (v1 - v0) * rho)))
            grid.append(row)
        for j in range(nr):
            for i in range(na):
                a, b, c, d = grid[j][i], grid[j][i + 1], grid[j + 1][i + 1], grid[j + 1][i]
                # the winding faces up for the top face, down for the underside, on either wing
                if ((face > 0) == (side > 0)) != flip:
                    m.quad(a, d, c, b)
                else:
                    m.quad(a, b, c, d)


def tube(m: Mesh, kind, path, radius, sides, u_box, rings):
    """A round rod along path(f, s) for s in 0..1 (s = ring / (rings - 1)), capped at both ends."""
    idx = []
    for k in range(rings):
        s = k / (rings - 1)
        ring = []
        for q in range(sides + 1):
            th = 2 * math.pi * q / sides
            per = []
            for f in range(m.n):
                c = np.array(path(f, s))
                c2 = np.array(path(f, min(1.0, s + 0.02)))
                c1 = np.array(path(f, max(0.0, s - 0.02)))
                t = c2 - c1
                t /= max(1e-9, np.linalg.norm(t))
                up = np.array([0.0, 1.0, 0.0]) if abs(t[1]) < 0.9 else np.array([1.0, 0.0, 0.0])
                b = np.cross(t, up)
                b /= np.linalg.norm(b)
                n = np.cross(b, t)
                per.append(c + (b * math.cos(th) + n * math.sin(th)) * radius(s))
            u0, v0, u1, v1 = u_box
            ring.append(m.vert(per, (u0 + (u1 - u0) * q / sides, v0 + (v1 - v0) * s)))
        idx.append(ring)
    for k in range(rings - 1):
        for q in range(sides):
            m.quad(idx[k][q], idx[k + 1][q], idx[k + 1][q + 1], idx[k][q + 1])
    for end, sign in ((0, -1), (rings - 1, 1)):
        per = [np.array(path(f, end / (rings - 1))) for f in range(m.n)]
        u0, v0, u1, v1 = u_box
        centre = m.vert(per, ((u0 + u1) / 2, v0 if end == 0 else v1))
        for q in range(sides):
            a, b = idx[end][q], idx[end][q + 1]
            # outward: the start cap faces back along the rod, the end cap forward
            m.tris.append((centre, a, b) if sign < 0 else (centre, b, a))


# atlas (u0, v0, u1, v1), in 0..1
UV_WING = (0.0, 0.0, 0.75, 0.5)
UV_TAIL = (0.0, 0.5, 0.5, 0.75)
UV_STAFF = (0.78, 0.0, 0.86, 1.0)
UV_RIB = (0.88, 0.0, 0.92, 0.5)
UV_GRIP = (0.94, 0.0, 1.0, 0.25)
UV_CAP = (0.94, 0.3, 1.0, 0.4)


def build_mesh(kind) -> Mesh:
    m = Mesh(UNFOLD if kind == "unfold" else LOOP)
    for side in (1, -1):
        cloth(m, kind, wing_point, WING_A0, WING_A1, 28, 9, UV_WING, side)
        cloth(m, kind, tail_point, TAIL_A0, TAIL_A1, 10, 5, UV_TAIL, side, flip=True)
        # ribs under the cloth, from the nose (tail) out to the edge
        for a in WING_RIBS[:-1]:
            def rib(f, s, a=a, side=side):
                o, ph, amp = frame_params(kind, f)
                x, y, z = wing_point(side, a, 0.02 + 0.95 * s, o, ph, amp)
                return (x, y - 0.014, z)
            tube(m, kind, rib, lambda s: 0.011 * (1 - 0.5 * s), 4, UV_RIB, 8)
        for a in TAIL_RIBS[1:]:
            def trib(f, s, a=a, side=side):
                o, ph, amp = frame_params(kind, f)
                x, y, z = tail_point(side, a, 0.05 + 0.9 * s, o, ph, amp)
                return (x, y - 0.012, z)
            tube(m, kind, trib, lambda s: 0.009, 4, UV_RIB, 5)
    # the staff, its caps, grips and carved bands
    z0, z1 = STAFF_Z
    tube(m, kind, lambda f, s: (0.0, STAFF_Y, z0 + (z1 - z0) * s), lambda s: STAFF_R, 8, UV_STAFF, 12)
    for c0, c1 in ((z0 - 0.02, z0 + 0.06), (z1 - 0.06, z1 + 0.02)):
        tube(m, kind, lambda f, s, c0=c0, c1=c1: (0.0, STAFF_Y, c0 + (c1 - c0) * s), lambda s: STAFF_R * 1.3, 8, UV_CAP, 2)
    for g0, g1 in ((0.05, 0.27), (-0.27, -0.05)):
        tube(m, kind, lambda f, s, g0=g0, g1=g1: (0.0, STAFF_Y, g0 + (g1 - g0) * s), lambda s: STAFF_R * 1.22, 8, UV_GRIP, 4)
    for b in (0.62, -0.5):
        tube(m, kind, lambda f, s, b=b: (0.0, STAFF_Y, b - 0.025 + 0.05 * s), lambda s: STAFF_R * 1.15, 8, UV_CAP, 2)
    return m


# ===================================================================== the texture

def hexrgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], dtype=float)


CLOTH = {"hem": hexrgb("7e2210"), "seam": hexrgb("a5321a"), "cloth": hexrgb("cf4f22"), "light": hexrgb("e06a2c"),
         "band": hexrgb("f2cf86"), "band_dark": hexrgb("d8a95e"), "hub": hexrgb("5a3a20")}
WOOD = [hexrgb(h) for h in ("5a391c", "73492a", "8d5c33", "a8743f")]
LEATHER = [hexrgb(h) for h in ("2c180c", "452815", "5e391f")]
METAL = [hexrgb(h) for h in ("4c5260", "7c8494", "aeb6c6", "dde2ea")]


def paint_fan(img, box, ribs, a0, a1, band=(0.8, 0.9), hem=0.93):
    """Paints a fan of cloth into its atlas box: u = angle across the fan, v = distance out from the hub."""
    rng = np.random.default_rng(7)
    x0, y0, x1, y1 = [int(round(c * TEX_SIZE)) for c in box]
    w, h = x1 - x0, y1 - y0
    for py in range(h):
        rho = (py + 0.5) / h
        for px in range(w):
            a = a0 + (a1 - a0) * (px + 0.5) / w
            i, t = bay(ribs, a)
            near_rib = min(t, 1 - t) * (ribs[i + 1] - ribs[i]) < (a1 - a0) / w * 1.0
            if rho > hem:
                c = CLOTH["hem"]
            elif band[0] < rho < band[1]:
                c = CLOTH["band"] if (px + py) % 7 else CLOTH["band_dark"]
            elif rho < 0.07:
                c = CLOTH["hub"]
            else:
                c = CLOTH["light"] if i % 2 == 0 else CLOTH["cloth"]
                # a little weave, and the seams over the ribs
                if near_rib:
                    c = CLOTH["seam"]
                elif rng.random() < 0.12:
                    c = c * 0.93
            # a soft darkening towards the hub, as if the cloth were taut there
            c = c * (0.9 + 0.1 * min(1.0, rho * 3))
            img[y0 + py, x0 + px, :3] = np.clip(c, 0, 255)
            img[y0 + py, x0 + px, 3] = 255


def paint_strip(img, box, palette, grain=True, wraps=0):
    rng = np.random.default_rng(11)
    x0, y0, x1, y1 = [int(round(c * TEX_SIZE)) for c in box]
    for py in range(y0, y1):
        for px in range(x0, x1):
            k = 1 + (px - x0) % 2
            if grain and rng.random() < 0.25:
                k = max(0, k - 1)
            if wraps and (py - y0) % wraps == 0:
                k = 0
            img[py, px, :3] = palette[min(k, len(palette) - 1)]
            img[py, px, 3] = 255


def build_texture():
    img = np.zeros((TEX_SIZE, TEX_SIZE, 4), dtype=np.uint8)
    paint_fan(img, UV_WING, WING_RIBS, WING_A0, WING_A1)
    paint_fan(img, UV_TAIL, TAIL_RIBS, TAIL_A0, TAIL_A1, band=(0.72, 0.86), hem=0.9)
    paint_strip(img, UV_STAFF, WOOD)
    paint_strip(img, UV_RIB, WOOD)
    paint_strip(img, UV_GRIP, LEATHER, grain=False, wraps=3)
    paint_strip(img, UV_CAP, METAL, grain=False)
    from PIL import Image
    PNG.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(img, "RGBA").save(PNG)


# ===================================================================== preview

def to_blender(m: Mesh, name: str, frame: int) -> bpy.types.Object:
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata([(-x, z, y) for x, y, z in m.frames[frame]], [], [list(t) for t in m.tris])
    uvl = mesh.uv_layers.new(name="uv")
    for poly in mesh.polygons:
        poly.use_smooth = True
        for li in poly.loop_indices:
            u, v = m.uv[mesh.loops[li].vertex_index]
            uvl.data[li].uv = (u, 1 - v)
    obj = abx.link(bpy.data.objects.new(name, mesh))
    mat = bpy.data.materials.new(name + "_mat")
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(str(PNG), check_existing=True)
    tex.interpolation = "Closest"
    nt.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Roughness"].default_value = 0.85
    mesh.materials.append(mat)
    return obj


def build() -> None:
    build_texture()
    loop = build_mesh("loop")
    unfold = build_mesh("unfold")
    loop.write(MESH / "glider.abm")
    unfold.write(MESH / "glider_unfold.abm")

    scene = abx.reset_scene("glider")
    abx.setup_render(scene, 360, 300, 24)
    scene.view_settings.view_transform = "Standard"
    abx.sky(scene, strength=0.8)
    abx.sun(rotation=(0.8, 0.2, 0.6), energy=2.4)
    cam_data = bpy.data.cameras.new("cam")
    cam_data.lens = 40
    cam = abx.link(bpy.data.objects.new("cam", cam_data))
    shots = [
        (loop, 0, (0.6, -3.6, 4.2), "open, from above and behind"),
        (loop, 8, (0.5, 1.2, -4.4), "open, from below (the flyer's view)"),
        (loop, 4, (4.2, 0.4, 0.6), "open, from the side"),
        (unfold, 0, (0.6, -3.6, 4.2), "unfolding: closed"),
        (unfold, 5, (0.6, -3.6, 4.2), "unfolding: half open"),
        (unfold, UNFOLD - 1, (0.6, -3.6, 4.2), "unfolding: open"),
    ]
    previews, labels = [], []
    for i, (mesh, frame, at, label) in enumerate(shots):
        obj = to_blender(mesh, f"glider_{i}", frame)
        cam.location = at
        abx.look_at(cam, Vector((0, -0.05, 0)))
        previews.append(abx.render(scene, abx.PREVIEW_DIR / "glider" / f"{i}.png", cam))
        labels.append(label)
        obj.hide_render = True
    abx.contact_sheet(previews, 3, abx.PREVIEW_DIR / "glider.jpg", labels)
    for p in previews:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "glider").rmdir()
    abx.save_blend("glider")


if __name__ == "__main__":
    build()
