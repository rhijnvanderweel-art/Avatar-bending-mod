"""Fire Bow's bow and arrow of living fire, modelled in Blender (decision 121).

Both are animated meshes (.abm): every frame is the same mesh with its flames moved, and the game blends the frames in
a loop, so the fire never stands still. They are drawn twice in the game: once as see-through emissive fire, once
added on top as glow. The vertex colours are only brightness (white-hot core, dimmer sheath, fading tongue tips); the
colour comes from the texture, so one mesh serves orange and blue fire.

- **Bow** (bow space: y up along the bow, z towards the target, 1.5 long): a recurve. From the grip the limbs sweep
  back towards the archer and the tips curl forward again; the string (drawn by the game, so it can be pulled) runs
  between the tips about 0.18 behind the grip. Each limb is a white-hot tapered core inside a ragged sheath of flame
  whose surface boils, with tongues of fire licking off the back and sides of the limb towards the tips. Each tip ends
  in a flare of three flame horns, the middle one carrying the curl on and the outer two splaying to the sides and
  curling back in, so the silhouette reads as a bow of fire rather than a stick.
- **Arrow** (arrow space: z along the arrow, the nock at 0, the point at 0.92): a thin white-hot shaft in a flickering
  sheath, a leaf-shaped head of fire with a hot edge, three vanes of flame at the back that ripple, and small tongues
  streaming backwards off the shaft as if it were already flying.

The shapes are original: a recurve of flame with horned tips, not any existing design. The noise that moves the flames
loops over the frames. The textures are pixel-art flame streaks in a fire palette and a blue-fire palette.

Writes models/mesh/fire_bow.abm and fire_arrow.abm, textures/entity/fire/bow_flame.png and bow_flame_blue.png,
tools/blender/blend/fire_bow.blend and tools/blender/previews/fire_bow.jpg.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bpy  # noqa: E402
from mathutils import Vector, noise  # noqa: E402

FRAMES = 16
HALF = 0.75
TEX = abx.ASSETS / "textures/entity/fire"
MESH = abx.ASSETS / "models/mesh"


def smoothstep(a: float, b: float, x: float) -> float:
    t = min(1.0, max(0.0, (x - a) / (b - a)))
    return t * t * (3 - 2 * t)


def loop_noise(x: float, y: float, frame: int, speed: float = 1.0, seed: float = 0.0) -> float:
    """Noise in -1..1 that loops over the frames (time runs round a circle)."""
    a = 2 * math.pi * frame / FRAMES
    return noise.noise(Vector((x + seed, y + math.cos(a) * speed, math.sin(a) * speed + seed * 0.37)))


class Mesh:
    """Vertices (per frame), UVs, brightness and triangles, written straight to the .abm format."""

    def __init__(self):
        self.frames = [[] for _ in range(FRAMES)]
        self.uv = []
        self.bright = []
        self.tris = []

    def vert(self, per_frame, uv, bright) -> int:
        """bright: grey 0..255, or (grey, alpha) for a vertex that fades out."""
        i = len(self.uv)
        for f in range(FRAMES):
            self.frames[f].append(tuple(per_frame[f]))
        self.uv.append(uv)
        self.bright.append(bright if isinstance(bright, tuple) else (bright, 255))
        return i

    def tri(self, a, b, c, both=False):
        self.tris.append((a, b, c))
        if both:
            self.tris.append((a, c, b))

    def quad(self, a, b, c, d, both=False):
        self.tri(a, b, c, both)
        self.tri(a, c, d, both)

    def normals(self, f):
        p = np.array(self.frames[f])
        n = np.zeros_like(p)
        for a, b, c in self.tris:
            fn = np.cross(p[b] - p[a], p[c] - p[a])
            n[a] += fn
            n[b] += fn
            n[c] += fn
        ln = np.linalg.norm(n, axis=1, keepdims=True)
        return n / np.maximum(ln, 1e-9)

    def write(self, path: Path):
        colors = [(int(a) << 24) | (int(b) << 16) | (int(b) << 8) | int(b) for b, a in self.bright]
        frames_pos = [[tuple(v) for v in fr] for fr in self.frames]
        frames_nrm = [[tuple(v) for v in self.normals(f)] for f in range(FRAMES)]
        worst = max(abs(c) for fr in frames_pos for v in fr for c in v)
        assert worst < 4.0, f"{path.name}: a position reaches {worst:.2f}"
        abx.write_abm(path, self.uv, colors, frames_pos, frames_nrm, self.tris)
        print(f"{path.name}: {len(self.uv)} vertices, {len(self.tris)} triangles, {FRAMES} frames")


def frame_basis(t: np.ndarray):
    """Two unit vectors across a curve's tangent t: the side (x) and the one in the curve's own plane."""
    side = np.array([1.0, 0.0, 0.0])
    if abs(np.dot(side, t)) > 0.9:
        side = np.array([0.0, 1.0, 0.0])
    n = np.cross(t, side)
    n /= np.linalg.norm(n)
    b = np.cross(n, t)
    return b / np.linalg.norm(b), n


def tube(m: Mesh, centre, radius, sides: int, u0: float, u1: float, v_scale: float, bright, wobble=0.0, seed=0.0,
         cap_end=True, drift=None):
    """A tube along the frames' centre points. centre(f, i) -> point, radius(i) -> (rx, rz), bright(i, k) -> 0..255.
    The surface boils by {wobble} (loop noise); drift(f, i, k) adds an offset (flames streaming off)."""
    rings = len(radius)
    idx = []
    for i in range(rings):
        ring = []
        for k in range(sides):
            th = 2 * math.pi * k / sides
            per = []
            for f in range(FRAMES):
                c = np.array(centre(f, i))
                c2 = np.array(centre(f, min(rings - 1, i + 1)))
                c1 = np.array(centre(f, max(0, i - 1)))
                t = c2 - c1
                t /= max(1e-9, np.linalg.norm(t))
                bx, nz = frame_basis(t)
                rx, rz = radius[i]
                w = 1.0 + wobble * loop_noise(i * 0.55, k * 0.9, f, 1.3, seed)
                p = c + bx * math.cos(th) * rx * w + nz * math.sin(th) * rz * w
                if drift is not None:
                    p = p + np.array(drift(f, i, k))
                per.append(p)
            ring.append(m.vert(per, (u0 + (u1 - u0) * k / sides, i * v_scale), bright(i, k)))
        idx.append(ring)
    for i in range(rings - 1):
        for k in range(sides):
            k2 = (k + 1) % sides
            m.quad(idx[i][k], idx[i][k2], idx[i + 1][k2], idx[i + 1][k])
    if cap_end:
        # a point closing the far end
        per = [np.array(centre(f, rings - 1)) for f in range(FRAMES)]
        last = bright(rings - 1, 0)
        last = last if isinstance(last, tuple) else (last, 255)
        tip = m.vert(per, ((u0 + u1) / 2, rings * v_scale), (last[0] * 0.6, last[1] * 0.5))
        for k in range(sides):
            m.tri(idx[-1][k], idx[-1][(k + 1) % sides], tip)
    return idx


def tongue(m: Mesh, path, length, radius, bright, u, seed, sides=4):
    """A tongue of flame that flows: path(f, life) -> (base point, direction, sideways bend) for its life 0..1 in that
    frame; it is born at the surface, licks out to {length} and dies away, then starts again (the cycle loops over the
    frames). Bright at the base, fading to nothing at the tip."""
    segs = 4
    rings = []
    for r in range(segs + 1):
        h = r / segs
        ring = []
        for k in range(sides if r < segs else 1):
            th = 2 * math.pi * k / sides
            per = []
            for f in range(FRAMES):
                life = (f / FRAMES + seed) % 1.0
                base, d, bend = path(f, life)
                d = np.array(d, dtype=float)
                d /= np.linalg.norm(d)
                bx, nz = frame_basis(d)
                size = math.sin(math.pi * life) ** 0.7
                L = length * size
                # a curl: the tongue bends sideways more towards its tip, and flickers
                curl = np.array(bend) * (h * h) * L
                c = np.array(base) + d * L * h + curl
                # a teardrop: thin where it leaves the surface, fullest a quarter of the way out, then a point
                rad = radius * (0.3 + 0.7 * size) * (0.45 + 2.2 * h) * (1 - h) ** 1.3
                per.append(c + bx * math.cos(th) * rad + nz * math.sin(th) * rad)
            alpha = int(230 * (1 - h) ** 1.4)
            ring.append(m.vert(per, (u + 0.03 * k, h * 0.5), (int(bright * (1 - 0.5 * h)), alpha)))
        rings.append(ring)
    for r in range(segs):
        a, b = rings[r], rings[r + 1]
        for k in range(sides):
            k2 = (k + 1) % sides
            if len(b) == 1:
                m.tri(a[k], a[k2], b[0], True)
            else:
                m.quad(a[k], a[k2], b[k2], b[k], True)


# ===================================================================== the bow

def limb_z(s: float) -> float:
    """The limb's sweep: back towards the archer, then the tip curls forward (recurve)."""
    return -0.29 * s * s + 2.2 * max(0.0, s - 0.78) ** 2


def limb_point(s: float, sign: int, f: int, sway: float = 0.0):
    y = sign * HALF * s
    z = limb_z(s)
    # the whole limb breathes a little (the fire is never still)
    x = sway * loop_noise(s * 1.7, sign * 3.0, f, 0.6, 11.0) * s
    return (x, y, z)


def build_bow() -> Mesh:
    m = Mesh()
    rings = 34
    for sign in (1, -1):
        ss = [i / (rings - 1) for i in range(rings)]

        def centre(f, i, sign=sign, ss=ss):
            return limb_point(ss[i], sign, f, 0.012)

        core_r = [(0.034 * (1 - 0.55 * s) + 0.012 * (1 - smoothstep(0.0, 0.1, s)), 0.024 * (1 - 0.5 * s) + 0.01 * (1 - smoothstep(0.0, 0.1, s)))
                  for s in ss]
        tube(m, centre, core_r, 6, 0.0, 0.5, 0.12, lambda i, k: 255, wobble=0.12, seed=sign * 3.0)

        # a thin translucent sheath round the core
        sheath_r = [(rx * 1.8 + 0.008, rz * 2.0 + 0.008) for rx, rz in core_r]
        tube(m, centre, sheath_r, 8, 0.5, 1.0, 0.12, lambda i, k: (170, 150), wobble=0.18, seed=sign * 7.0)

        # tongues of flame flowing off the limb: each is born at the surface, licks out towards the tip and off the
        # back and sides, and dies while the next one rises; they move along the limb as they live
        rng = np.random.default_rng(42 if sign > 0 else 43)
        count = 34
        for j in range(count):
            s0 = rng.uniform(0.05, 0.93)
            th = rng.normal(0.0, 1.1)  # mostly off the back (+z), some to the sides
            seed = rng.uniform(0, 1)
            length = rng.uniform(0.06, 0.26) * (1.15 - 0.45 * s0)
            bend = rng.uniform(-0.9, 0.9)

            def path(f, life, s0=s0, th=th, sign=sign, seed=seed, bend=bend):
                s = min(1.0, s0 + 0.08 * life)
                c = np.array(limb_point(s, sign, f, 0.012))
                base = c + np.array([math.sin(th) * 0.02, 0.0, math.cos(th) * 0.02])
                lean = 0.75 + 0.35 * loop_noise(seed * 9, 0.0, f, 1.0, seed * 9)
                d = (math.sin(th) * 0.8, sign * lean, math.cos(th) * 0.8 + 0.15)
                return base, d, (bend * 0.6, sign * 0.3, 0.2)

            tongue(m, path, length, 0.042, 220, 0.6 + 0.3 * (j % 3) / 3, seed)

        # the flare of three horns at the tip
        tip = limb_point(1.0, sign, 0)
        tan = np.array(limb_point(1.0, sign, 0)) - np.array(limb_point(0.97, sign, 0))
        tan /= np.linalg.norm(tan)
        for h, (side, length) in enumerate(((0.0, 0.2), (1.0, 0.13), (-1.0, 0.13))):
            segs = 7

            def hcentre(f, i, side=side, length=length, h=h, sign=sign, tan=tan):
                t = i / (segs - 1)
                sway = 0.02 * loop_noise(t * 2 + h, sign, f, 1.2, 20.0 + h)
                # out along the tip's direction, splayed to the side, curling back in
                d = tan * t * length
                spread = side * (0.12 * t - 0.08 * t * t) * length / 0.13
                back = 0.05 * t * t * (1.0 if side == 0 else 0.6)
                return np.array(tip) + d + np.array([spread + sway, 0.0, back])

            radius = [(0.03 * (1 - i / segs) + 0.004, 0.022 * (1 - i / segs) + 0.004) for i in range(segs)]
            tube(m, hcentre, radius, 5, 0.0, 0.5, 0.2, lambda i, k: (240 - 20 * i, 255 - 30 * i), wobble=0.25, seed=30.0 + h + sign)

    # the grip: a knot of white heat where the hand holds it
    def gcentre(f, i):
        return (0.0, -0.07 + 0.14 * i / 5, 0.0)

    tube(m, gcentre, [(0.05, 0.04)] * 6, 8, 0.0, 0.5, 0.1, lambda i, k: 255, wobble=0.1, seed=50.0, cap_end=False)
    return m


# ===================================================================== the arrow

ARROW_LEN = 0.92


def build_arrow() -> Mesh:
    m = Mesh()
    rings = 14
    zs = [0.72 * i / (rings - 1) for i in range(rings)]

    def centre(f, i):
        z = zs[i]
        return (0.003 * loop_noise(z * 6, 0, f, 1.0, 60.0), 0.003 * loop_noise(z * 6, 1, f, 1.0, 61.0), z)

    tube(m, centre, [(0.011, 0.011)] * rings, 6, 0.0, 0.5, 0.15, lambda i, k: 255, wobble=0.1, seed=62.0, cap_end=False)

    def drift(f, i, k):
        n = loop_noise(zs[i] * 5, k, f, 1.6, 63.0)
        return (0.0, 0.0, -0.02 * (0.5 + 0.5 * n))

    tube(m, centre, [(0.024, 0.024)] * rings, 8, 0.5, 1.0, 0.15, lambda i, k: (160, 150), wobble=0.3, seed=64.0, cap_end=False,
         drift=drift)

    # the head: a leaf of fire, flat across, with a white-hot edge
    hz = [0.64 + (ARROW_LEN - 0.64) * i / 9 for i in range(10)]

    def hcentre(f, i):
        return (0.0, 0.0, hz[i])

    def hw(i):
        t = i / 9
        return 0.075 * math.sin(math.pi * min(1.0, t * 1.15)) ** 0.7 * (1 - t) ** 0.35 + 0.004

    tube(m, hcentre, [(hw(i), hw(i) * 0.35) for i in range(10)], 6, 0.0, 0.5, 0.12, lambda i, k: 255 if k in (0, 3) else 210,
         wobble=0.08, seed=65.0)
    tube(m, hcentre, [(hw(i) * 1.6 + 0.01, hw(i) * 0.9 + 0.01) for i in range(10)], 8, 0.5, 1.0, 0.12,
         lambda i, k: (150, 140), wobble=0.35, seed=66.0, drift=lambda f, i, k: (0.0, 0.0, -0.03 * (0.5 + 0.5 * loop_noise(i, k, f, 1.5, 67.0))))

    # three vanes of flame at the back, rippling
    for v in range(3):
        a = math.radians(90 + 120 * v)
        ox, oy = math.cos(a), math.sin(a)
        cols = 6
        rows = 3
        grid = []
        for r in range(rows):
            row = []
            for c in range(cols):
                t = c / (cols - 1)
                out = 0.012 + 0.065 * (r / (rows - 1)) * (0.4 + 0.6 * math.sin(math.pi * (0.15 + 0.85 * t)))
                per = []
                for f in range(FRAMES):
                    ripple = 0.012 * loop_noise(t * 3 + v, r, f, 1.4, 70.0 + v) * (r / (rows - 1))
                    z = 0.02 + 0.2 * t - 0.03 * (r / (rows - 1)) + ripple
                    side = 0.01 * loop_noise(t * 2, r + v, f, 1.2, 75.0) * (r / (rows - 1))
                    per.append((ox * out - oy * side, oy * out + ox * side, z))
                row.append(m.vert(per, (0.75 + 0.05 * r, t), (220 - 60 * r, 240 - 100 * r)))
            grid.append(row)
        for r in range(rows - 1):
            for c in range(cols - 1):
                m.quad(grid[r][c], grid[r][c + 1], grid[r + 1][c + 1], grid[r + 1][c], both=True)

    # small tongues streaming backwards off the shaft, as if it were flying
    rng = np.random.default_rng(80)
    for j in range(14):
        z0 = 0.12 + 0.6 * j / 13
        a = rng.uniform(0, 2 * math.pi)
        seed = rng.uniform(0, 1)

        def path(f, life, z0=z0, a=a, seed=seed):
            base = (math.cos(a) * 0.012, math.sin(a) * 0.012, z0 - 0.06 * life)
            w = 0.25 * loop_noise(seed * 9, 1.0, f, 1.0, seed * 9)
            return base, (math.cos(a) * 0.4 + w, math.sin(a) * 0.4, -1.0), (0.0, 0.2, 0.0)

        tongue(m, path, rng.uniform(0.08, 0.16), 0.016, 200, 0.8, seed)
    return m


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
    """32 x 64 flame streaks running along v (the length of the bow), from a small palette."""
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

def to_blender(m: Mesh, name: str, frame: int, png: Path) -> bpy.types.Object:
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


def build() -> None:
    bow = build_bow()
    arrow = build_arrow()
    bow.write(MESH / "fire_bow.abm")
    arrow.write(MESH / "fire_arrow.abm")
    save_png(flame_texture(ORANGE), TEX / "bow_flame.png")
    save_png(flame_texture(BLUE), TEX / "bow_flame_blue.png")

    scene = abx.reset_scene("fire_bow")
    abx.setup_render(scene, 360, 360, 24)
    abx.sky(scene, top=(0.04, 0.04, 0.06), bottom=(0.12, 0.1, 0.1), strength=0.6)
    previews, labels = [], []
    cam_data = bpy.data.cameras.new("cam")
    cam_data.lens = 50
    cam = abx.link(bpy.data.objects.new("cam", cam_data))
    views = {
        "side": ((3.6, 0.2, 0.0), (0.0, 0.05, 0.0)),
        "three-quarter": ((2.4, -2.4, 0.8), (0.0, 0.1, 0.0)),
        "archer's view": ((-0.25, -2.2, 0.2), (0.0, 0.6, 0.0)),
    }
    for variant, png in (("orange", TEX / "bow_flame.png"), ("blue", TEX / "bow_flame_blue.png")):
        for frame in (0, 8):
            objs = [to_blender(bow, f"bow_{variant}_{frame}", frame, png)]
            a = to_blender(arrow, f"arrow_{variant}_{frame}", frame, png)
            # the arrow on the string: nocked at the string (z = -0.18), running forward past the grip
            a.location = (-0.03, -0.18, 0.0)
            objs.append(a)
            for name, (at, target) in views.items():
                if variant == "blue" and name != "three-quarter":
                    continue
                cam.location = at
                abx.look_at(cam, Vector(target))
                path = abx.render(scene, abx.PREVIEW_DIR / "fire_bow" / f"{variant}_{frame}_{name}.png", cam)
                previews.append(path)
                labels.append(f"{variant}, frame {frame}, {name}")
            for o in objs:
                o.hide_render = True
    abx.contact_sheet(previews, 4, abx.PREVIEW_DIR / "fire_bow.jpg", labels)
    for p in previews:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "fire_bow").rmdir()
    abx.save_blend("fire_bow")


if __name__ == "__main__":
    build()
