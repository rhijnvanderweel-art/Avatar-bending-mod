"""Ocean's Wrath's tsunami, modelled in Blender (decision 113).

One sheet of water swept across the wave's width along a cross-section: from the long back slope up over the crest,
out along the lip, back under it and down the hollow face to the front foot. Nine shape keys take it through its life:
a swelling mountain of water, a steep wall, the crest pitching forward, an open barrel, and the lip plunging. Across
the width the middle runs ahead of the ends (which stay lower and curl later), the crest undulates, and a Displace
modifier (UV-mapped clouds) roughens the surface. A rolling tube of whitewater runs along the foot. Vertex colours
hold the water's depth, the foam on the crest and lip, foam streaks down the face and the whitewater; the game adds its
own water texture on top and scrolls it up the face.

Model units: height 1 (the wave's full height), width 1, depth in height units; the renderer scales it by the
entity's width and current height. Decision 121 stretched the water behind the crest three times as far back; decision
122 takes it back to 1.6 times (the owner found it too thick), keeps it at full height over more of its width, makes the
mesh much finer (96 x 180; decision 125: 96 x 300, for a wave 2400 wide instead of 720, with the crest's undulations,
the foam and the whitewater kept the same size in blocks) and gives it its own water texture (tools/gen_textures.py, textures/entity/water/tsunami.png)
with deeper, clearer colours: dark blue in the body, turquoise where the light comes through the lip, lace foam on the
crest. Writes models/mesh/tsunami.abm, tools/blender/blend/tsunami.blend and preview pictures.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bpy  # noqa: E402
from mathutils import Vector, noise  # noqa: E402

# The cross-section through the wave's life, as (forward, up) in height units from the back foot to the front foot.
# Points 9-12 are the lip (top, outer edge, tip, underside); with no lip yet they lie on the front slope.
KEYS = [
    [(-1.70, 0.00), (-1.35, 0.08), (-1.05, 0.22), (-0.78, 0.42), (-0.55, 0.62), (-0.35, 0.80), (-0.18, 0.92), (0.00, 0.97),
     (0.14, 0.93), (0.24, 0.85), (0.30, 0.76), (0.34, 0.67), (0.37, 0.58), (0.39, 0.49), (0.42, 0.37), (0.46, 0.23),
     (0.50, 0.10), (0.56, 0.00)],
    [(-1.65, 0.00), (-1.30, 0.09), (-1.00, 0.24), (-0.74, 0.45), (-0.52, 0.66), (-0.32, 0.84), (-0.15, 0.95), (0.02, 1.00),
     (0.16, 0.97), (0.26, 0.90), (0.31, 0.81), (0.30, 0.72), (0.27, 0.64), (0.24, 0.54), (0.23, 0.40), (0.25, 0.25),
     (0.30, 0.10), (0.36, 0.00)],
    [(-1.60, 0.00), (-1.26, 0.10), (-0.96, 0.26), (-0.70, 0.47), (-0.48, 0.68), (-0.28, 0.86), (-0.10, 0.96), (0.07, 1.00),
     (0.23, 0.98), (0.36, 0.92), (0.45, 0.82), (0.45, 0.73), (0.37, 0.70), (0.27, 0.64), (0.19, 0.50), (0.16, 0.32),
     (0.20, 0.12), (0.27, 0.00)],
    [(-1.55, 0.00), (-1.22, 0.10), (-0.92, 0.27), (-0.66, 0.49), (-0.44, 0.70), (-0.24, 0.87), (-0.06, 0.97), (0.12, 1.00),
     (0.30, 0.97), (0.47, 0.88), (0.60, 0.72), (0.63, 0.56), (0.53, 0.58), (0.38, 0.68), (0.22, 0.62), (0.14, 0.42),
     (0.16, 0.18), (0.24, 0.00)],
    [(-1.50, 0.00), (-1.18, 0.11), (-0.88, 0.28), (-0.62, 0.50), (-0.40, 0.71), (-0.20, 0.88), (-0.02, 0.97), (0.17, 1.00),
     (0.37, 0.96), (0.56, 0.84), (0.71, 0.62), (0.76, 0.38), (0.66, 0.40), (0.50, 0.56), (0.30, 0.62), (0.16, 0.46),
     (0.15, 0.20), (0.22, 0.00)],
]
FRAMES = 9
ROWS = 96
COLS = 300
DEPTH = 0.55
# the body behind the crest runs this much further back than the profile (decision 122: 1.6, it was 3 and too thick)
BACK_STRETCH = 1.6
TUBE_COLS = 150
TUBE_SEG = 10
# the water texture repeats about every 16 blocks at full size (2400 wide, 130 high)
U_TILES = 150.0
V_TILES = 18.0
# how fast the height falls away towards the ends (higher: full height over more of the width)
END_FALL = 14.0
# full width in blocks, for the sizes that should stay the same in blocks however wide the wave is (decision 125)
FULL_WIDTH = 2400.0
WIDER = FULL_WIDTH / 720.0


def smooth(t: float) -> float:
    return t * t * (3 - 2 * t)


def profile_at(phase: float):
    """The control points at a point of the wave's life (0 swell .. 1 plunge)."""
    p = max(0.0, min(1.0, phase)) * (len(KEYS) - 1)
    i = min(len(KEYS) - 2, int(p))
    f = smooth(p - i)
    a, b = KEYS[i], KEYS[i + 1]
    return [(a[k][0] + (b[k][0] - a[k][0]) * f, a[k][1] + (b[k][1] - a[k][1]) * f) for k in range(len(a))]


def catmull(pts, u: float):
    """A point on the Catmull-Rom curve through {pts} at control parameter u (0 .. len-1)."""
    n = len(pts)
    i = min(n - 2, int(u))
    t = u - i
    p0 = pts[max(0, i - 1)]
    p1, p2 = pts[i], pts[i + 1]
    p3 = pts[min(n - 1, i + 2)]
    t2, t3 = t * t, t * t * t
    return tuple(0.5 * (2 * p1[k] + (-p0[k] + p2[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t2
                        + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t3) for k in range(2))


def row_param(r: int) -> float:
    return r / (ROWS - 1) * (len(KEYS[0]) - 1)


def column(c: int, cols: int = COLS):
    x = c / (cols - 1) - 0.5
    e = abs(x) * 2
    return x, e


def sheet_point(x: float, e: float, u: float, phase: float) -> Vector:
    """Blender position of the sheet at width {x}, control parameter {u}, wave phase {phase}."""
    local = phase * (1 - 0.6 * e * e)  # the ends lag behind: they curl later
    fwd, up = catmull(profile_at(local), u)
    hf = height_factor(e)  # full height over most of the width, sinking into the sea at the ends
    zf = 0.35 + 0.65 * hf
    # the crest undulates along its length: long swells and shorter ones, the same size in blocks as before it was widened
    wobble = (0.03 * math.sin(6 * WIDER * math.pi * x + 1.3) + 0.015 * math.sin(16 * WIDER * math.pi * x + 0.4)
              + 0.012 * math.sin(41 * WIDER * math.pi * x + 2.2))
    up *= 1 + wobble * up
    lip = math.exp(-((u - 10.5) / 1.6) ** 2)
    fwd += 0.03 * math.sin(8 * WIDER * math.pi * x + 2.0) * lip * phase
    ahead = 0.22 * (1 - e * e)  # the middle runs ahead: a crescent seen from above
    if fwd < 0:
        fwd *= BACK_STRETCH
    return Vector((x, fwd * DEPTH * zf + ahead, up * hf))


def height_factor(e: float) -> float:
    return max(0.015, 1 - 0.985 * e ** END_FALL)


def tube_point(x: float, e: float, theta: float, phase: float) -> Vector:
    foot = sheet_point(x, e, len(KEYS[0]) - 1, phase)
    hf = height_factor(e)
    r = 0.032 * hf * (0.85 + 0.3 * noise.noise(Vector((x * 9 * WIDER, 0.5, 0.2))))
    return Vector((x, foot.y + 0.012 + math.cos(theta) * r * 1.4, 0.02 * hf + math.sin(theta) * r + r * 0.6))


def build_positions(phase: float):
    pos = []
    for r in range(ROWS):
        u = row_param(r)
        for c in range(COLS):
            x, e = column(c)
            pos.append(sheet_point(x, e, u, phase))
    for c in range(TUBE_COLS):
        x, e = column(c, TUBE_COLS)
        for s in range(TUBE_SEG):
            pos.append(tube_point(x, e, s / TUBE_SEG * 2 * math.pi, phase))
    return pos


def mix(a, b, t):
    return tuple(a[k] + (b[k] - a[k]) * t for k in range(len(a)))


def sheet_color(x: float, e: float, u: float, height: float):
    """sRGB + alpha (0-255) for a point of the sheet: a deep, nearly opaque body, clearer turquoise where the light
    shines through the thin water of the lip, darker down the hollow face, lace foam on the crest and the lip, streaks
    of foam pulled down the face and whitewater at the foot."""
    deep, mid, face, low = (10, 44, 108), (26, 98, 172), (20, 86, 160), (12, 56, 128)
    foam, lipc = (238, 247, 255), (70, 196, 222)
    if u <= 6.5:
        col, a = mix(deep, mid, smooth(min(1.0, height))), 238
    elif u <= 12.5:
        k = smooth(min(1.0, (u - 6.5) / 3))
        col, a = mix(mid, lipc, k), int(238 - 34 * k)
    elif u <= 16:
        col, a = mix(face, low, (u - 12.5) / 3.5), 240
    else:
        col, a = mix(low, (206, 226, 242), (u - 16) / 1.0), 240
    crest = math.exp(-((u - 8.4) / 1.3) ** 2) + 0.8 * math.exp(-((u - 11.0) / 0.7) ** 2)
    # lace: foam that breaks up into patches and holes rather than an even band
    lace = noise.noise(Vector((x * 70 * WIDER, u * 2.4, 1.7))) * 0.5 + noise.noise(Vector((x * 160 * WIDER, u * 5.0, 4.2))) * 0.3
    streak = max(0.0, noise.noise(Vector((x * 60 * WIDER, u * 0.4, 3.1))) - 0.2) * 1.8 if 12.5 < u < 16.5 else 0.0
    f = min(1.0, max(0.0, crest * (0.65 + lace) + streak * 0.65 + e ** 4 * 0.3))
    col = mix(col, foam, f)
    a = int(a + (248 - a) * f)
    return tuple(int(round(v)) for v in col), a


def argb(col, a) -> int:
    return (a & 255) << 24 | col[0] << 16 | col[1] << 8 | col[2]


def build() -> None:
    scene = abx.reset_scene("tsunami")
    phases = [k / (FRAMES - 1) for k in range(FRAMES)]
    frames = [build_positions(p) for p in phases]

    faces = []
    for r in range(ROWS - 1):
        for c in range(COLS - 1):
            a = r * COLS + c
            faces.append((a, a + 1, a + COLS + 1, a + COLS))
    base = ROWS * COLS
    for c in range(TUBE_COLS - 1):
        for s in range(TUBE_SEG):
            a = base + c * TUBE_SEG + s
            b = base + c * TUBE_SEG + (s + 1) % TUBE_SEG
            faces.append((a, b, b + TUBE_SEG, a + TUBE_SEG))

    mesh = bpy.data.meshes.new("tsunami")
    mesh.from_pydata([tuple(v) for v in frames[0]], [], faces)
    mesh.update()
    obj = bpy.data.objects.new("tsunami", mesh)
    abx.link(obj)

    # per vertex: UV and colour
    uvs, colors = [], []
    for r in range(ROWS):
        u = row_param(r)
        for c in range(COLS):
            x, e = column(c)
            uvs.append(((x + 0.5) * U_TILES, r / (ROWS - 1) * V_TILES))
            col, a = sheet_color(x, e, u, frames[-1][r * COLS + c].z)
            colors.append((col, a))
    for c in range(TUBE_COLS):
        x, e = column(c, TUBE_COLS)
        for s in range(TUBE_SEG):
            uvs.append(((x + 0.5) * U_TILES, s / TUBE_SEG * 2))
            colors.append(((228, 240, 250), 218))
    uv_layer = mesh.uv_layers.new(name="UVMap")
    col_attr = mesh.color_attributes.new("Col", "BYTE_COLOR", "POINT")
    for loop in mesh.loops:
        uv_layer.data[loop.index].uv = uvs[loop.vertex_index]
    for i, (col, a) in enumerate(colors):
        col_attr.data[i].color_srgb = (col[0] / 255, col[1] / 255, col[2] / 255, a / 255)
    for p in mesh.polygons:
        p.use_smooth = True

    # one shape key per frame of the wave's life
    obj.shape_key_add(name="swell", from_mix=False)
    for k in range(1, FRAMES):
        key = obj.shape_key_add(name=f"phase_{k}", from_mix=False)
        for i, v in enumerate(frames[k]):
            key.data[i].co = v

    # surface ripples that stick to the water (UV-mapped, so they do not swim between frames)
    for name, scale, strength in (("swells", 3.2, 0.018), ("ripples", 0.8, 0.008)):
        tex = bpy.data.textures.new(name, "CLOUDS")
        tex.noise_scale = scale
        tex.noise_depth = 2
        mod = obj.modifiers.new(name, "DISPLACE")
        mod.texture = tex
        mod.texture_coords = "UV"
        mod.strength = strength
        mod.mid_level = 0.5

    water = abx.material("water", (0.15, 0.45, 0.75), roughness=0.08, use_vertex_color=True, transmission=0.35)
    mesh.materials.append(water)

    # export every frame from the evaluated mesh (shape key + modifier)
    deps = bpy.context.evaluated_depsgraph_get()
    frames_pos, frames_nrm, tris = [], [], None
    for k in range(FRAMES):
        for i, kb in enumerate(obj.data.shape_keys.key_blocks):
            if i > 0:
                kb.value = 1.0 if i == k else 0.0
        deps.update()
        ev = obj.evaluated_get(deps)
        em = ev.to_mesh()
        em.calc_loop_triangles()
        if tris is None:
            tris = [tuple(lt.vertices) for lt in em.loop_triangles]
        frames_pos.append([abx.to_mc(v.co) for v in em.vertices])
        frames_nrm.append([abx.to_mc(n.vector) for n in em.vertex_normals])
        ev.to_mesh_clear()
    abx.write_abm(abx.ASSETS / "models/mesh/tsunami.abm", uvs, [argb(c, a) for c, a in colors], frames_pos, frames_nrm, tris)
    print(f"tsunami: {len(uvs)} vertices, {len(tris)} triangles, {FRAMES} frames")

    # the scene for looking at it: full size (2400 wide, 130 high), on a beach, with trees for scale
    obj.scale = (FULL_WIDTH, 130, 130)
    abx.setup_render(scene, 480, 270, 20)
    abx.sky(scene)
    abx.sun(rotation=(0.8, 0.25, 2.4), energy=3.5)
    ground = abx.box("ground", (9000, 9000, 2), (0, 0, -1), abx.material("sand", (0.62, 0.56, 0.38)))
    leaves = abx.material("leaves", (0.18, 0.42, 0.14))
    for i in range(14):
        x = -200 + i * 30 + (i % 3) * 7
        abx.box(f"tree{i}", (5, 5, 12), (x, 170 + (i % 4) * 12, 6), leaves)
    previews = []
    labels = []
    views = {
        "front, 300 blocks away": ((40, 300, 12), (0, 0, 50)),
        "front, from far off": ((300, 2100, 260), (0, 0, 40)),
        "along the face": ((1100, 150, 40), (0, 30, 55)),
        "behind": ((-520, -620, 150), (0, 0, 60)),
    }
    for name, (cam_at, target) in views.items():
        cam_data = bpy.data.cameras.new(name)
        cam_data.lens = 22
        cam_data.clip_end = 12000
        cam = abx.link(bpy.data.objects.new("cam_" + name, cam_data))
        cam.location = cam_at
        abx.look_at(cam, Vector(target))
        for k in (0, 4, 8):
            for i, kb in enumerate(obj.data.shape_keys.key_blocks):
                if i > 0:
                    kb.value = 1.0 if i == k else 0.0
            path = abx.render(scene, abx.PREVIEW_DIR / "tsunami" / f"{name.split(',')[0].replace(' ', '_')}{len(previews)}_{k}.png", cam)
            previews.append(path)
            labels.append(f"{name}, phase {k}/{FRAMES - 1}")
    for i, kb in enumerate(obj.data.shape_keys.key_blocks):
        if i > 0:
            kb.value = 0.0
    abx.contact_sheet(previews, 3, abx.PREVIEW_DIR / "tsunami.jpg", labels)
    for p in previews:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "tsunami").rmdir()
    abx.save_blend("tsunami")


if __name__ == "__main__":
    build()
