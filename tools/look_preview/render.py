#!/usr/bin/env python3
"""
The camera of the look preview (decision 139): reads what preview.Main wrote and draws it with the mod's own shaders in a
small blocky world, one picture per shot with its moments side by side.

    LIBGL_ALWAYS_SOFTWARE=1 python3 render.py <dir> <shot> ... [--cols 4] [--size 480x270] [--video]

The world around the move (grass, stone, a tree, the sky) is made here from noise and is only for the preview. The order
is the game's: opaque things, then the cut-out layers, then what is seen through, then light.
"""
from __future__ import annotations

import math
import os
import re
import struct
import subprocess
import sys
from pathlib import Path

import moderngl
import numpy as np
from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
SHADERS = ROOT / "src/client/resources/assets/avatarbending/shaders"
SKINS = ROOT / "src/main/resources/assets/avatarbending/textures/entity/npc"
LAYERS = ["flame", "ice", "dust", "mark", "block", "water", "wind", "glow"]
BLENDED = {"water", "wind", "glow"}
SKIN_FILES = ["fire_0.png", "water_0.png", "earth_0.png", "air_nomad_0.png", "fire_1.png"]


def include(text: str) -> str:
    def sub(m):
        ns, name = m.group(1), m.group(2)
        p = SHADERS / "include" / name if ns == "avatarbending" else HERE / "shim" / name
        return include(p.read_text())
    return re.sub(r"#include <(\w+):([\w.]+)>", sub, text)


def source(path: Path) -> str:
    return include(path.read_text())


def rng_tex(seed, base, spread, n=16, clumps=0.5):
    r = np.random.default_rng(seed)
    a = r.random((n, n))
    b = np.kron(r.random((n // 2, n // 2)), np.ones((2, 2)))
    v = (a * (1 - clumps) + b * clumps)[..., None]
    v = np.floor(v * 5) / 4 - 0.5
    return np.clip(np.array(base)[None, None, :] + v * np.array(spread), 0, 255)


def world_atlas() -> np.ndarray:
    """Tiles of 16x16: grass top, dirt, grass side, stone, log, leaves, sand, snow, water."""
    grass = rng_tex(1, (104, 158, 72), (34, 44, 26))
    dirt = rng_tex(2, (134, 96, 67), (40, 32, 26))
    side = dirt.copy()
    side[:3] = grass[:3]
    r = np.random.default_rng(3)
    for x in range(16):
        if r.random() < 0.55:
            side[3, x] = grass[3, x]
    stone = rng_tex(4, (126, 126, 126), (26, 26, 26))
    log = rng_tex(5, (103, 82, 49), (30, 24, 16))
    log[:, ::4] *= 0.8
    leaves = rng_tex(6, (62, 112, 42), (40, 54, 26))
    sand = rng_tex(7, (219, 207, 163), (18, 18, 20))
    snow = rng_tex(8, (240, 250, 252), (10, 8, 6))
    water = rng_tex(9, (52, 90, 190), (16, 20, 26))
    return np.concatenate([grass, dirt, side, stone, log, leaves, sand, snow, water], axis=1).astype("u1")


TILE = {"grass": 0, "dirt": 1, "side": 2, "stone": 3, "log": 4, "leaves": 5, "sand": 6, "snow": 7, "water": 8}
# materials of moving boxes: top, side, bottom
MATERIAL = [("grass", "side", "dirt"), ("dirt",) * 3, ("stone",) * 3, ("sand",) * 3, ("log",) * 3, ("leaves",) * 3, ("snow",) * 3]

WORLD_VS = """#version 330
in vec3 pos; in vec2 uv; in float shade; in float tile;
uniform mat4 mvp; uniform vec3 eye;
out vec2 vuv; out float vshade; flat out int vtile; out vec3 rel;
void main() { rel = pos - eye; gl_Position = mvp * vec4(rel, 1.0); vuv = uv; vshade = shade; vtile = int(tile + 0.5); }
"""
WORLD_FS = """#version 330
in vec2 vuv; in float vshade; flat in int vtile; in vec3 rel;
uniform sampler2D atlas; uniform vec3 fog; uniform float day;
out vec4 color;
void main() {
    vec2 f = fract(vuv);
    ivec2 t = ivec2(vtile * 16, 0) + ivec2(clamp(f * 16.0, 0.0, 15.0));
    vec3 c = texelFetch(atlas, t, 0).rgb * vshade * mix(vec3(0.16, 0.19, 0.30), vec3(1.0), day);
    color = vec4(mix(c, fog, clamp((length(rel) - 60.0) / 50.0, 0.0, 1.0)), 1.0);
}
"""
SKY_VS = """#version 330
in vec2 p; out vec2 v; void main() { gl_Position = vec4(p, 0.9999, 1.0); v = p; }
"""
SKY_FS = """#version 330
in vec2 v; uniform mat4 inv; uniform vec3 top; uniform vec3 low; out vec4 color;
void main() {
    vec4 d = inv * vec4(v, 1.0, 1.0); float y = normalize(d.xyz / d.w).y;
    color = vec4(mix(low, top, clamp(y * 2.2, 0.0, 1.0)), 1.0);
}
"""
SKIN_VS = """#version 330
in vec3 pos; in vec2 uv; in vec3 normal;
uniform mat4 mvp; uniform mat4 model; uniform vec3 eye;
out vec2 vuv; out float shade;
void main() {
    vec4 w = model * vec4(pos, 1.0); gl_Position = mvp * vec4(w.xyz - eye, 1.0); vuv = uv;
    vec3 n = normalize(mat3(model) * normal);
    shade = min(1.0, 0.4 + 0.6 * (max(0.0, dot(n, normalize(vec3(0.2, 1.0, -0.7)))) + max(0.0, dot(n, normalize(vec3(-0.2, 1.0, 0.7))))));
}
"""
SKIN_FS = """#version 330
in vec2 vuv; in float shade; uniform sampler2D skin; uniform float day; out vec4 color;
void main() { vec4 c = texture(skin, vuv); if (c.a < 0.1) discard; color = vec4(c.rgb * shade * mix(vec3(0.2, 0.22, 0.34), vec3(1.0), day), 1.0); }
"""

FACES = [  # normal, right, up
    ((0, 1, 0), (1, 0, 0), (0, 0, -1)), ((0, -1, 0), (1, 0, 0), (0, 0, 1)), ((0, 0, 1), (1, 0, 0), (0, 1, 0)),
    ((0, 0, -1), (-1, 0, 0), (0, 1, 0)), ((1, 0, 0), (0, 0, -1), (0, 1, 0)), ((-1, 0, 0), (0, 0, 1), (0, 1, 0))]
SHADE = [1.0, 0.5, 0.8, 0.8, 0.6, 0.6]


def cube(m, material):
    """A unit cube (centre, side 1) through matrix m, as world vertices."""
    out = []
    names = MATERIAL[material]
    for k, (n, r, u) in enumerate(FACES):
        n, r, u = (np.array(v, float) for v in (n, r, u))
        tile = TILE[names[0 if k == 0 else 2 if k == 1 else 1]]
        c = [(n - r - u) / 2, (n + r - u) / 2, (n + r + u) / 2, (n - r + u) / 2]
        q = [(m @ np.append(p, 1))[:3] for p in c]
        nn = m[:3, :3] @ n
        nn /= max(1e-9, np.linalg.norm(nn))
        sh = 0.5 + 0.5 * max(0, nn[1]) if abs(nn[1]) > 0.5 else 0.6 + 0.2 * abs(nn[2])
        uv = [(0, 1), (1, 1), (1, 0), (0, 0)]
        for i in (0, 1, 2, 0, 2, 3):
            out.append((*q[i], *uv[i], sh, tile))
    return out


def scenery():
    v = []

    def quad(a, b, c, d, w, h, sh, tile):
        uv = [(0, h), (w, h), (w, 0), (0, 0)]
        p = [a, b, c, d]
        for i in (0, 1, 2, 0, 2, 3):
            v.append((*p[i], *uv[i], sh, tile))

    n = 96
    quad((-n, 0, n), (n, 0, n), (n, 0, -n), (-n, 0, -n), 2 * n, 2 * n, 1.0, TILE["grass"])
    r = np.random.default_rng(11)

    def block(x, y, z, mat):
        m = np.eye(4)
        m[:3, 3] = (x + 0.5, y + 0.5, z + 0.5)
        v.extend(cube(m, mat))

    for tx, tz in [(-9, 13), (11, 19), (-15, 2), (17, 5), (-6, 26), (5, 31), (-12, -12), (12, -11)]:
        for y in range(5):
            block(tx, y, tz, 4)
        for x in range(-2, 3):
            for z in range(-2, 3):
                for y in range(3, 7):
                    if abs(x) + abs(z) < 4 - (y > 4) - (y > 5) and (x or z or y > 4):
                        block(tx + x, y, tz + z, 5)
    for x, z, h in [(8, 9, 2), (9, 9, 1), (8, 10, 1), (-8, 7, 1), (-9, 7, 2), (-9, 8, 1), (14, 24, 3), (13, 24, 2), (14, 25, 2)]:
        for y in range(h):
            block(x, y, z, 2)
    return np.array(v, "f4")


def body_mesh():
    """The player's six parts, both skin layers, in blocks round each part's pivot."""
    parts = [((-4, -8, -4), (8, 8, 8), (0, 0), (32, 0)), ((-4, 0, -2), (8, 12, 4), (16, 16), (16, 32)),
             ((-3, -2, -2), (4, 12, 4), (40, 16), (40, 32)), ((-1, -2, -2), (4, 12, 4), (32, 48), (48, 48)),
             ((-2, 0, -2), (4, 12, 4), (0, 16), (0, 32)), ((-2, 0, -2), (4, 12, 4), (16, 48), (0, 48))]
    out = []
    for origin, size, base, over in parts:
        v = []
        for (tu, tv), grow in ((base, 0.0), (over, 0.25 if size[1] != 8 else 0.5)):
            x0, y0, z0 = (o - grow for o in origin)
            x1, y1, z1 = (o + s + grow for o, s in zip(origin, size))
            w, h, d = size
            faces = [  # corners (top-left, top-right, bottom-right, bottom-left) seen from outside, uv rect, normal
                (((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)), (tu + d, tv + d, w, h), (0, 0, -1)),
                (((x1, y0, z1), (x0, y0, z1), (x0, y1, z1), (x1, y1, z1)), (tu + 2 * d + w, tv + d, w, h), (0, 0, 1)),
                (((x0, y0, z1), (x0, y0, z0), (x0, y1, z0), (x0, y1, z1)), (tu, tv + d, d, h), (-1, 0, 0)),
                (((x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)), (tu + d + w, tv + d, d, h), (1, 0, 0)),
                (((x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)), (tu + d, tv, w, d), (0, -1, 0)),
                (((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)), (tu + d + w, tv, w, d), (0, 1, 0))]
            for c, (u, t, uw, th), n in faces:
                uv = [(u, t), (u + uw, t), (u + uw, t + th), (u, t + th)]
                for i in (0, 1, 2, 0, 2, 3):
                    v.append((c[i][0] / 16, c[i][1] / 16, c[i][2] / 16, uv[i][0] / 64, uv[i][1] / 64, *n))
        out.append(np.array(v, "f4"))
    return out


def perspective(fov, aspect, near=0.05, far=400.0):
    f = 1 / math.tan(math.radians(fov) / 2)
    m = np.zeros((4, 4))
    m[0, 0] = f / aspect
    m[1, 1] = f
    m[2, 2] = (far + near) / (near - far)
    m[2, 3] = 2 * far * near / (near - far)
    m[3, 2] = -1
    return m


def look_at(eye, aim):
    f = np.array(aim, float) - np.array(eye, float)
    f /= np.linalg.norm(f)
    s = np.cross(f, (0, 1, 0))
    s /= max(1e-6, np.linalg.norm(s))
    u = np.cross(s, f)
    m = np.eye(4)
    m[0, :3], m[1, :3], m[2, :3] = s, u, -f
    return m


class Reader:
    def __init__(self, data):
        self.d, self.o = data, 0

    def i(self):
        v = struct.unpack_from("<i", self.d, self.o)[0]
        self.o += 4
        return v

    def f(self, n=1):
        v = struct.unpack_from(f"<{n}f", self.d, self.o)
        self.o += 4 * n
        return v if n > 1 else v[0]

    def arr(self, dtype, n):
        v = np.frombuffer(self.d, dtype, n, self.o)
        self.o += 4 * n
        return v

    def mat(self):
        return self.arr("<f4", 16).reshape(4, 4).T.astype(float)


class Renderer:
    def __init__(self, size):
        self.w, self.h = size
        c = self.ctx = moderngl.create_context(standalone=True, backend="egl", require=330)
        self.color = c.texture(size, 4)
        self.fbo = c.framebuffer([self.color], c.depth_renderbuffer(size))
        self.world = c.program(WORLD_VS, WORLD_FS)
        self.sky = c.program(SKY_VS, SKY_FS)
        self.skin = c.program(SKIN_VS, SKIN_FS)
        atlas = world_atlas()
        self.atlas = c.texture((atlas.shape[1], 16), 3, atlas.tobytes())
        self.ground = c.vertex_array(self.world, [(c.buffer(scenery().tobytes()), "3f 2f 1f 1f", "pos", "uv", "shade", "tile")])
        self.skyva = c.vertex_array(self.sky, [(c.buffer(np.array([-1, -1, 3, -1, -1, 3], "f4").tobytes()), "2f", "p")])
        self.parts = [c.vertex_array(self.skin, [(c.buffer(v.tobytes()), "3f 2f 3f", "pos", "uv", "normal")]) for v in body_mesh()]
        self.skins = []
        for f in SKIN_FILES:
            p = SKINS / f
            im = Image.open(p if p.exists() else next(SKINS.glob("*.png"))).convert("RGBA")
            t = c.texture(im.size, 4, im.tobytes())
            t.filter = (moderngl.NEAREST, moderngl.NEAREST)
            self.skins.append(t)
        self.looks = {}
        vs = source(SHADERS / "core/look.vsh")
        for name in LAYERS:
            p = SHADERS / f"core/look_{name}.fsh"
            if p.exists():
                self.looks[name] = c.program(vs, source(p))
                if "Sampler1" in self.looks[name]:
                    self.looks[name]["Sampler1"].value = 1
        self.ubo = {n: c.buffer(reserve=s) for n, s in (("Fog", 48), ("DynamicTransforms", 80), ("Projection", 64), ("Globals", 48))}
        for k, prog in self.looks.items():
            for n, (name, buf) in enumerate(self.ubo.items()):
                if name in prog:
                    prog[name].binding = n
                buf.bind_to_uniform_block(n)

    def inks(self, path):
        a = np.frombuffer(path.read_bytes(), "<u4").reshape(-1, 8)
        rgba = np.stack([a >> 16 & 255, a >> 8 & 255, a & 255, a >> 24], -1).astype("u1")
        self.ink = self.ctx.texture((8, len(a)), 4, rgba.tobytes())
        self.ink.filter = (moderngl.NEAREST, moderngl.NEAREST)

    def frame(self, r: Reader):
        c = self.ctx
        t, cam, aim, fov, day = r.f(), np.array(r.f(3)), np.array(r.f(3)), r.f(), r.f()
        proj, view = perspective(fov, self.w / self.h), look_at(cam, aim)
        mvp = proj @ view
        top = np.array((0.47, 0.66, 1.0)) * day + np.array((0.01, 0.015, 0.04)) * (1 - day)
        low = np.array((0.72, 0.83, 1.0)) * day + np.array((0.03, 0.05, 0.11)) * (1 - day)
        self.fbo.use()
        self.fbo.clear(0, 0, 0, 1)
        c.disable(moderngl.BLEND)
        c.disable(moderngl.DEPTH_TEST)
        self.sky["inv"].write(np.linalg.inv(mvp).T.astype("f4").tobytes())
        self.sky["top"] = tuple(top)
        self.sky["low"] = tuple(low)
        self.skyva.render()
        c.enable(moderngl.DEPTH_TEST)
        c.depth_func = "<="
        c.disable(moderngl.CULL_FACE)
        self.atlas.use(0)
        self.world["mvp"].write(mvp.T.astype("f4").tobytes())
        self.world["eye"] = tuple(cam)
        self.world["fog"] = tuple(low)
        self.world["day"] = day
        self.ground.render()
        c.disable(moderngl.CULL_FACE)
        for _ in range(r.i()):
            self.skins[r.i()].use(0)
            for part in self.parts:
                m = r.mat()
                self.skin["mvp"].write(mvp.T.astype("f4").tobytes())
                self.skin["model"].write(m.T.astype("f4").tobytes())
                self.skin["eye"] = tuple(cam)
                self.skin["day"] = day
                part.render()
        boxes = []
        for _ in range(r.i()):
            mat = r.i()
            boxes += cube(r.mat(), mat)
        if boxes:
            self.atlas.use(0)
            b = c.buffer(np.array(boxes, "f4").tobytes())
            va = c.vertex_array(self.world, [(b, "3f 2f 1f 1f", "pos", "uv", "shade", "tile")])
            va.render()
            va.release()
            b.release()
        self.ubo["Fog"].write(struct.pack("<4f6f2f", *low, 1.0, 1e6, 1e7, 60.0, 110.0, 200.0, 200.0, 0, 0))
        self.ubo["DynamicTransforms"].write(view.T.astype("f4").tobytes() + struct.pack("<4f", 1, 1, 1, 1))
        self.ubo["Projection"].write(proj.T.astype("f4").tobytes())
        self.ubo["Globals"].write(struct.pack("<3if3ff2f2i", 0, 0, 0, 0.0, 0, 0, 0, ((t + 1000) % 24000) / 24000.0, self.w, self.h, 0, 0))
        self.layers(r)
        if r.i():
            # the own arms: over everything, with the hands' own field of view
            self.fbo.color_mask = (False,) * 4
            self.fbo.clear()
            self.fbo.color_mask = (True,) * 4
            self.fbo.use()
            self.skins[r.i()].use(0)
            hands = perspective(70, self.w / self.h)
            for part in self.parts[2:4]:
                self.skin["mvp"].write(hands.T.astype("f4").tobytes())
                self.skin["model"].write(r.mat().T.astype("f4").tobytes())
                self.skin["eye"] = (0.0, 0.0, 0.0)
                self.skin["day"] = day
                part.render()
            # and what they carry
            self.ubo["DynamicTransforms"].write(np.eye(4).astype("f4").tobytes() + struct.pack("<4f", 1, 1, 1, 1))
            self.ubo["Projection"].write(hands.T.astype("f4").tobytes())
            self.layers(r)
        data = np.frombuffer(self.fbo.read(components=3), "u1").reshape(self.h, self.w, 3)[::-1]
        return t, data

    def layers(self, r):
        self.ink.use(0)
        self.atlas.use(1)
        for name in LAYERS:
            n = r.i()
            f = r.arr("<f4", n * 8).reshape(-1, 8)
            k = r.arr("<u4", n * 3).reshape(-1, 3)
            if n == 0:
                continue
            if name not in self.looks:
                print("no shader for", name)
                continue
            self.layer(name, f, k)

    def layer(self, name, f, k):
        c, n = self.ctx, len(f)
        v = np.zeros(n, np.dtype([("Position", "<f4", 3), ("Color", "u1", 4), ("UV0", "<f4", 2), ("UV1", "<i4", 2), ("UV2", "<i4", 2), ("Normal", "<f4", 3)]))
        v["Position"], v["UV0"] = f[:, :3], f[:, 3:5]
        v["Color"] = np.stack([k[:, 0] >> 16 & 255, k[:, 0] >> 8 & 255, k[:, 0] & 255, k[:, 0] >> 24], -1)
        v["UV1"] = np.stack([k[:, 1] & 0xFFFF, k[:, 1] >> 16], -1).astype("u2").view("i2")
        v["UV2"] = np.stack([k[:, 2] & 0xFFFF, k[:, 2] >> 16], -1).astype("u2").view("i2")
        v["Normal"] = np.clip(np.round(f[:, 5:8] * 127), -127, 127) / 127  # as coarse as the game's own
        quads = np.arange(n // 4)
        if name in ("water", "wind"):
            mid = f[:, :3].reshape(-1, 4, 3).mean(1)
            quads = np.argsort(-(mid ** 2).sum(1), kind="stable")
        idx = (quads[:, None] * 4 + np.array([0, 1, 2, 2, 3, 0])).astype("<u4")
        if name in BLENDED:
            c.enable(moderngl.BLEND)
            c.blend_func = (moderngl.ONE, moderngl.ONE_MINUS_SRC_ALPHA) if name == "glow" else (moderngl.SRC_ALPHA, moderngl.ONE_MINUS_SRC_ALPHA, moderngl.ONE, moderngl.ONE_MINUS_SRC_ALPHA)
        else:
            c.disable(moderngl.BLEND)
        self.fbo.depth_mask = name not in ("wind", "glow")
        (c.enable if name == "water" else c.disable)(moderngl.CULL_FACE)
        prog = self.looks[name]
        vb, ib = c.buffer(v.tobytes()), c.buffer(idx.tobytes())
        spec = [("3f", "Position"), ("4f1", "Color"), ("2f", "UV0"), ("2i", "UV1"), ("2i", "UV2"), ("3f", "Normal")]
        size = {"3f": 12, "4f1": 4, "2f": 8, "2i": 8}
        fmt = [s if a in prog else f"{size[s]}x" for s, a in spec]
        names = [a for _, a in spec if a in prog]
        va = c.vertex_array(prog, [(vb, " ".join(fmt), *names)], ib)
        va.render()
        va.release()
        vb.release()
        ib.release()
        self.fbo.depth_mask = True
        c.disable(moderngl.BLEND)


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    opt = {}
    it = iter(sys.argv[1:])
    for a in it:
        if a in ("--cols", "--size", "--ss"):
            opt[a] = next(it)
            args.remove(opt[a])
        elif a.startswith("--"):
            opt[a] = True
    out, shots = Path(args[0]), args[1:]
    size = tuple(int(x) for x in str(opt.get("--size", os.environ.get("LOOK_SIZE", "480x270"))).split("x"))
    ss = int(opt.get("--ss", 2))
    ren = Renderer((size[0] * ss, size[1] * ss))
    ren.inks(out / "inks.bin")
    for shot in shots:
        name = shot.replace("/", "_")
        r = Reader((out / f"{name}.look").read_bytes())
        frames = [ren.frame(r) for _ in range(r.i())]
        if "--video" in opt or os.environ.get("LOOK_VIDEO"):
            p = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{ren.w}x{ren.h}", "-r",
                                  os.environ.get("LOOK_FPS", "20"), "-i", "-", "-pix_fmt", "yuv420p", "-crf", "18", str(out / f"{name}.mp4")], stdin=subprocess.PIPE)
            for _, a in frames:
                p.stdin.write(a.tobytes())
            p.stdin.close()
            p.wait()
            continue
        cols = int(opt.get("--cols", os.environ.get("LOOK_COLS", min(4, len(frames)))))
        rows = -(-len(frames) // cols)
        sheet = Image.new("RGB", (cols * size[0], rows * size[1]))
        for i, (t, a) in enumerate(frames):
            im = Image.fromarray(a).resize(size, Image.BOX) if ss > 1 else Image.fromarray(a)
            ImageDraw.Draw(im).text((4, 3), f"{t:g}", fill=(255, 255, 255), stroke_width=1, stroke_fill=(0, 0, 0))
            sheet.paste(im, (i % cols * size[0], i // cols * size[1]))
        sheet.save(out / f"{name}.png")


if __name__ == "__main__":
    main()
