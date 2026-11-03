"""Bending effects for the trailer, built like the mod draws them: box-model shapes in the Minecraft style with the
mod's own scrolling textures (fire, water, ice, wind, rock, dust, lightning), plus particles and lights.

All effect timing is in story seconds (anim.F converts to frames).
"""
from __future__ import annotations

import math

import bmesh
import bpy
import numpy as np
from mathutils import Euler, Matrix, Vector

import anim
import particles as P
from anim import F, K
from common import FPS, MOD_TEX

_COL = None


def col():
    global _COL
    if _COL is None or _COL.name not in bpy.data.collections:
        _COL = bpy.data.collections.new("FX")
        bpy.context.scene.collection.children.link(_COL)
    return _COL


# ------------------------------------------------------------------------------------------------ time in shaders

_TIME_GROUPS = {}


def time_group(real=False):
    """A shader node group whose output is the story (or real) time in seconds, keyed to follow slow motion."""
    key = "real" if real else "story"
    if key in _TIME_GROUPS:
        return _TIME_GROUPS[key]
    ng = bpy.data.node_groups.new("FX Real Time" if real else "FX Story Time", "ShaderNodeTree")
    ng.interface.new_socket("Seconds", in_out="OUTPUT", socket_type="NodeSocketFloat")
    v = ng.nodes.new("ShaderNodeValue")
    v.name = "T"
    o = ng.nodes.new("NodeGroupOutput")
    ng.links.new(v.outputs[0], o.inputs[0])
    path = 'nodes["T"].outputs[0].default_value'
    last = int(F(80.0, warp=False))
    for f in list(range(1, last, 6)) + [last]:
        t = (f - 1) / FPS
        K.key(ng, path, 0, f, t if real else anim.story_from_real(t), "LINEAR")
    _TIME_GROUPS[key] = ng
    return ng


def _time_node(nt, real=False):
    g = nt.nodes.new("ShaderNodeGroup")
    g.node_tree = time_group(real)
    return g.outputs[0]


def _img(path, colorspace="sRGB"):
    im = bpy.data.images.load(str(path), check_existing=True)
    im.colorspace_settings.name = colorspace
    return im


def _scroll_uv(nt, speed_u=0.0, speed_v=0.0, real=False, scale=(1, 1)):
    N, L = nt.nodes, nt.links
    uv = N.new("ShaderNodeTexCoord")
    mp = N.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = (scale[0], scale[1], 1)
    L.new(uv.outputs["UV"], mp.inputs["Vector"])
    tm = _time_node(nt, real)
    cx = N.new("ShaderNodeCombineXYZ")
    mu = N.new("ShaderNodeMath"); mu.operation = "MULTIPLY"; mu.inputs[1].default_value = speed_u
    mv = N.new("ShaderNodeMath"); mv.operation = "MULTIPLY"; mv.inputs[1].default_value = speed_v
    L.new(tm, mu.inputs[0]); L.new(tm, mv.inputs[0])
    L.new(mu.outputs[0], cx.inputs[0]); L.new(mv.outputs[0], cx.inputs[1])
    L.new(cx.outputs[0], mp.inputs["Location"])
    return mp.outputs[0]


def _new_mat(name):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    for n in list(m.node_tree.nodes):
        m.node_tree.nodes.remove(n)
    return m, m.node_tree


def _finish(m, nt, shader, alpha_sock=None, alpha=1.0, blended=True):
    N, L = nt.nodes, nt.links
    out = N.new("ShaderNodeOutputMaterial")
    if alpha_sock is not None or alpha < 1.0:
        tr = N.new("ShaderNodeBsdfTransparent")
        mx = N.new("ShaderNodeMixShader")
        if alpha_sock is not None:
            am = N.new("ShaderNodeMath"); am.operation = "MULTIPLY"; am.inputs[1].default_value = alpha
            am.name = "Opacity"
            L.new(alpha_sock, am.inputs[0])
            L.new(am.outputs[0], mx.inputs[0])
        else:
            mx.inputs[0].default_value = alpha
        L.new(tr.outputs[0], mx.inputs[1])
        L.new(shader, mx.inputs[2])
        shader = mx.outputs[0]
        m.surface_render_method = "BLENDED" if blended else "DITHERED"
    L.new(shader, out.inputs["Surface"])
    m.use_backface_culling = False
    return m


_MATS = {}


def fire_mat(name="Fire", tint=(1.0, 1.0, 1.0), strength=7.0, alpha=1.0, blue=False, real=False):
    key = (name, real)
    if key in _MATS:
        return _MATS[key]
    m, nt = _new_mat(f"FX {name}")
    N, L = nt.nodes, nt.links
    t = N.new("ShaderNodeTexImage")
    t.image = _img(MOD_TEX / "entity/fire" / ("fire_blue.png" if blue else "fire.png"))
    t.interpolation = "Closest"
    L.new(_scroll_uv(nt, 0.0, -1.4, real), t.inputs["Vector"])
    tn = N.new("ShaderNodeMix"); tn.data_type = "RGBA"; tn.blend_type = "MULTIPLY"; tn.inputs[0].default_value = 1
    L.new(t.outputs["Color"], tn.inputs[6]); tn.inputs[7].default_value = (*tint, 1)
    em = N.new("ShaderNodeEmission"); em.inputs["Strength"].default_value = strength
    em.name = "Emit"
    L.new(tn.outputs[2], em.inputs["Color"])
    bw = N.new("ShaderNodeRGBToBW")
    L.new(t.outputs["Color"], bw.inputs[0])
    pw = N.new("ShaderNodeMath"); pw.operation = "POWER"; pw.inputs[1].default_value = 0.6
    L.new(bw.outputs[0], pw.inputs[0])
    _finish(m, nt, em.outputs[0], pw.outputs[0], alpha)
    m.use_transparent_shadow = True
    _MATS[key] = m
    return m


def glow_mat(name, color, strength=4.0, alpha=0.35):
    if name in _MATS:
        return _MATS[name]
    m, nt = _new_mat(f"FX {name}")
    em = nt.nodes.new("ShaderNodeEmission")
    em.inputs["Color"].default_value = (*color, 1)
    em.inputs["Strength"].default_value = strength
    em.name = "Emit"
    _finish(m, nt, em.outputs[0], None, alpha)
    _MATS[name] = m
    return m


def wind_mat(name="Wind", alpha=0.45, real=False, tint=(0.92, 0.97, 1.0), strength=1.6):
    key = (name, real)
    if key in _MATS:
        return _MATS[key]
    m, nt = _new_mat(f"FX {name}")
    N, L = nt.nodes, nt.links
    t = N.new("ShaderNodeTexImage"); t.image = _img(MOD_TEX / "entity/air/wind.png"); t.interpolation = "Closest"
    L.new(_scroll_uv(nt, 1.8, 0.2, real), t.inputs["Vector"])
    em = N.new("ShaderNodeEmission"); em.inputs["Strength"].default_value = strength
    tn = N.new("ShaderNodeMix"); tn.data_type = "RGBA"; tn.blend_type = "MULTIPLY"; tn.inputs[0].default_value = 1
    L.new(t.outputs["Color"], tn.inputs[6]); tn.inputs[7].default_value = (*tint, 1)
    L.new(tn.outputs[2], em.inputs["Color"])
    bw = N.new("ShaderNodeRGBToBW"); L.new(t.outputs["Color"], bw.inputs[0])
    _finish(m, nt, em.outputs[0], bw.outputs[0], alpha)
    _MATS[key] = m
    return m


def water_mat(name="Water FX", alpha=0.8):
    if name in _MATS:
        return _MATS[name]
    m, nt = _new_mat(f"FX {name}")
    N, L = nt.nodes, nt.links
    t = N.new("ShaderNodeTexImage"); t.image = _img(MOD_TEX / "entity/water/water.png"); t.interpolation = "Closest"
    L.new(_scroll_uv(nt, 0.9, 0.3), t.inputs["Vector"])
    bs = N.new("ShaderNodeBsdfPrincipled")
    bs.inputs["Roughness"].default_value = 0.08
    L.new(t.outputs["Color"], bs.inputs["Base Color"])
    ec = bs.inputs.get("Emission Color")
    if ec:
        L.new(t.outputs["Color"], ec)
        bs.inputs["Emission Strength"].default_value = 0.9
    _finish(m, nt, bs.outputs[0], None, alpha)
    _MATS[name] = m
    return m


def ice_mat(name="Ice FX", alpha=0.88):
    if name in _MATS:
        return _MATS[name]
    m, nt = _new_mat(f"FX {name}")
    N, L = nt.nodes, nt.links
    t = N.new("ShaderNodeTexImage"); t.image = _img(MOD_TEX / "entity/water/ice.png"); t.interpolation = "Closest"
    bs = N.new("ShaderNodeBsdfPrincipled")
    bs.inputs["Roughness"].default_value = 0.12
    L.new(t.outputs["Color"], bs.inputs["Base Color"])
    ec = bs.inputs.get("Emission Color")
    if ec:
        L.new(t.outputs["Color"], ec)
        bs.inputs["Emission Strength"].default_value = 0.35
    _finish(m, nt, bs.outputs[0], None, alpha, blended=True)
    _MATS[name] = m
    return m


def rock_mat(name="Rock", tint=(0.62, 0.56, 0.5)):
    if name in _MATS:
        return _MATS[name]
    m, nt = _new_mat(f"FX {name}")
    N, L = nt.nodes, nt.links
    t = N.new("ShaderNodeTexImage"); t.image = _img(MOD_TEX / "entity/earth/rock.png"); t.interpolation = "Closest"
    tn = N.new("ShaderNodeMix"); tn.data_type = "RGBA"; tn.blend_type = "MULTIPLY"; tn.inputs[0].default_value = 1
    L.new(t.outputs["Color"], tn.inputs[6]); tn.inputs[7].default_value = (*tint, 1)
    d = N.new("ShaderNodeBsdfDiffuse")
    L.new(tn.outputs[2], d.inputs["Color"])
    _finish(m, nt, d.outputs[0])
    _MATS[name] = m
    return m


def dust_mat(name="Dust", alpha=0.45, tint=(0.80, 0.68, 0.50)):
    if name in _MATS:
        return _MATS[name]
    m, nt = _new_mat(f"FX {name}")
    N, L = nt.nodes, nt.links
    t = N.new("ShaderNodeTexImage"); t.image = _img(MOD_TEX / "entity/earth/dust.png"); t.interpolation = "Closest"
    L.new(_scroll_uv(nt, 0.05, 0.02), t.inputs["Vector"])
    tn = N.new("ShaderNodeMix"); tn.data_type = "RGBA"; tn.blend_type = "MULTIPLY"; tn.inputs[0].default_value = 1
    L.new(t.outputs["Color"], tn.inputs[6]); tn.inputs[7].default_value = (*tint, 1)
    d = N.new("ShaderNodeBsdfDiffuse")
    L.new(tn.outputs[2], d.inputs["Color"])
    em = N.new("ShaderNodeEmission"); em.inputs["Strength"].default_value = 0.25
    L.new(tn.outputs[2], em.inputs["Color"])
    ad = N.new("ShaderNodeAddShader"); L.new(d.outputs[0], ad.inputs[0]); L.new(em.outputs[0], ad.inputs[1])
    _finish(m, nt, ad.outputs[0], None, alpha)
    _MATS[name] = m
    return m


def lightning_mat(name="Lightning", color=(0.62, 0.82, 1.0), strength=28.0):
    if name in _MATS:
        return _MATS[name]
    m, nt = _new_mat(f"FX {name}")
    em = nt.nodes.new("ShaderNodeEmission")
    em.inputs["Color"].default_value = (*color, 1)
    em.inputs["Strength"].default_value = strength
    _finish(m, nt, em.outputs[0])
    m.surface_render_method = "DITHERED"
    _MATS[name] = m
    return m


# ------------------------------------------------------------------------------------------------ box models

def box_mesh(name, boxes):
    """boxes: list of (center, size, euler_degrees). Each face gets the full texture (0..1 UVs)."""
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new("UVMap")
    for c, s, r in boxes:
        geom = bmesh.ops.create_cube(bm, size=1.0)
        vs = geom["verts"]
        mat = Matrix.Translation(c) @ Euler([math.radians(a) for a in r]).to_matrix().to_4x4() @ Matrix.Diagonal((*s, 1))
        bmesh.ops.transform(bm, matrix=mat, verts=vs)
    for f in bm.faces:
        for l, cuv in zip(f.loops, [(0, 0), (1, 0), (1, 1), (0, 1)]):
            l[uv].uv = cuv
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    return me


def obj(name, me, mat=None, parent=None, collection=None):
    ob = bpy.data.objects.new(name, me)
    (collection or col()).objects.link(ob)
    if mat is not None:
        if isinstance(mat, (list, tuple)):
            for m in mat:
                ob.data.materials.append(m)
        else:
            ob.data.materials.append(mat)
    if parent is not None:
        ob.parent = parent
    return ob


def ball_boxes(r=0.5):
    return [((0, 0, 0), (r * 1.1, r * 1.1, r * 1.1), (20, 30, 10)),
            ((0, 0, 0), (r * 1.9, r * 1.9, r * 0.45), (0, 0, 45)),
            ((0, 0, 0), (r * 1.5, r * 1.5, r * 1.5), (45, 0, 35)),
            ((0, 0, 0), (r * 0.45, r * 1.9, r * 1.9), (0, 25, 0))]


def ring_boxes(radius=0.5, thick=0.12, height=0.12, n=8):
    out = []
    seg = 2 * radius * math.tan(math.pi / n) * 1.05
    for i in range(n):
        a = 2 * math.pi * i / n
        out.append(((radius * math.cos(a), radius * math.sin(a), 0), (thick, seg, height), (0, 0, math.degrees(a))))
    return out


def crescent_boxes(width=1.08, n=7, depth=0.35):
    out = []
    for i in range(n):
        u = i / (n - 1) - 0.5
        a = u * math.pi * 0.85
        x = width * 0.5 * math.sin(a)
        y = depth * math.cos(a)
        th = 0.16 * (1 - abs(u) * 1.4) + 0.03
        out.append(((x, y, 0), (width / n * 1.25, th, th * 0.6), (0, 0, -math.degrees(a))))
    return out


def spike_boxes():
    """Ice spike pointing along +Y: three stacked tapering boxes, about one block long."""
    return [((0, 0.0, 0), (0.2, 0.42, 0.2), (0, 45, 0)),
            ((0, 0.35, 0), (0.13, 0.32, 0.13), (0, 45, 0)),
            ((0, 0.6, 0), (0.06, 0.22, 0.06), (0, 45, 0))]


def boulder_boxes(s=1.0):
    k = s / 0.75
    p = 1 / 16 * k
    return [((0, 0, 0), (12 * p, 12 * p, 12 * p), (11, 23, 6)),
            ((3.5 * p, 2.5 * p, 1 * p), (8 * p, 8 * p, 8 * p), (29, 11, 17)),
            ((-3 * p, -3 * p, 2.5 * p), (7 * p, 7 * p, 7 * p), (-17, 40, 11)),
            ((1 * p, -4 * p, -3.5 * p), (6 * p, 6 * p, 6 * p), (34, -23, 29)),
            ((-3.5 * p, 3.5 * p, -2 * p), (6 * p, 5 * p, 6 * p), (11, 52, -23))]


# ------------------------------------------------------------------------------------------------ keys helpers

def key_vis(ob, t_on, t_off, warp=True, grow=0.06, scale=1.0):
    """Scale 0 → scale at t_on (over `grow`), back to 0 at t_off."""
    for i in range(3):
        sc = scale if not hasattr(scale, "__len__") else scale[i]
        K.key(ob, "scale", i, F(t_on - 0.001, warp) - 0.01, 0.0, "LINEAR")
        K.key(ob, "scale", i, F(t_on + grow, warp), sc, "BEZIER")
        K.key(ob, "scale", i, F(t_off - grow, warp), sc, "BEZIER")
        K.key(ob, "scale", i, F(t_off, warp), 0.0, "LINEAR")
    ob.scale = (0, 0, 0)


def key_path(ob, t0, t1, fn, warp=True, step=1, rot_fn=None):
    """Key location (and rotation) every `step` frames from fn(t)."""
    f0, f1 = F(t0, warp), F(t1, warp)
    n = max(2, int((f1 - f0) / step) + 1)
    for k in range(n + 1):
        f = f0 + (f1 - f0) * k / n
        t = anim.story_from_real((f - 1) / FPS) if warp else (f - 1) / FPS
        p = fn(t)
        for i in range(3):
            K.key(ob, "location", i, f, p[i], "LINEAR")
        if rot_fn:
            r = rot_fn(t)
            for i in range(3):
                K.key(ob, "rotation_euler", i, f, r[i], "LINEAR")


def point_light(name, color, energy, radius=0.3, parent=None):
    ld = bpy.data.lights.new(name, "POINT")
    ld.color = color
    ld.energy = energy
    ld.shadow_soft_size = radius
    ld.use_shadow = False
    try:
        ld.volume_factor = 0.6
    except Exception:
        pass
    ob = bpy.data.objects.new(name, ld)
    col().objects.link(ob)
    if parent:
        ob.parent = parent
    return ob


def key_energy(light_ob, pts, warp=True, interp="BEZIER"):
    for t, e in pts:
        K.key(light_ob.data, "energy", 0, F(t, warp), e, interp)
    light_ob.data.energy = 0.0


# ------------------------------------------------------------------------------------------------ sprites

def sprites():
    """The shared particle sprites (mod particle textures, tinted per effect)."""
    S = {}
    S["flame"] = P.sprite("flame", "flame", [(0, (1, 0.95, 0.7), 1.0), (0.25, (1, 0.62, 0.18), 0.9),
                                              (0.65, (0.95, 0.28, 0.06), 0.45), (1, (0.25, 0.12, 0.08), 0.0)], emission=16)
    S["flame_blue"] = P.sprite("flame_blue", "flame", [(0, (0.85, 0.95, 1), 1.0), (0.3, (0.35, 0.6, 1), 0.9),
                                                        (1, (0.1, 0.2, 0.6), 0.0)], emission=16)
    S["ember"] = P.sprite("ember", "ember", [(0, (1, 0.8, 0.4), 1), (1, (1, 0.35, 0.05), 0.2)], emission=24, random_frame=True)
    S["smoke"] = P.sprite("smoke", "smoke", [(0, (0.72, 0.70, 0.68), 1), (1, (0.45, 0.44, 0.43), 1)], lit=True, alpha=0.55, fade_in=0.15)
    S["steam"] = P.sprite("steam", "smoke", [(0, (1, 1, 1), 1), (1, (0.85, 0.88, 0.92), 1)], lit=True, emission=0.6, alpha=0.6, fade_in=0.1)
    S["dust"] = P.sprite("dust", "smoke", [(0, (0.80, 0.68, 0.50), 1), (1, (0.66, 0.56, 0.42), 1)], lit=True, emission=0.15, alpha=0.6, fade_in=0.12)
    S["air"] = P.sprite("air", "air_puff", [(0, (1, 1, 1), 1), (1, (0.85, 0.92, 1), 0.5)], lit=True, emission=0.8, alpha=0.55)
    S["air_ring"] = P.sprite("air_ring", "air_ring", [(0, (1, 1, 1), 1), (1, (0.85, 0.92, 1), 0.4)], emission=1.5, alpha=0.6)
    S["streak"] = P.sprite("streak", "wind_streak", [(0, (1, 1, 1), 1), (1, (0.9, 0.95, 1), 0.4)], emission=1.4, alpha=0.7, random_frame=True)
    S["water"] = P.sprite("water", "water_drop", [(0, (0.75, 0.88, 1), 1), (1, (0.45, 0.65, 1), 1)], lit=True, emission=0.8, random_frame=True)
    S["ice"] = P.sprite("ice", "ice_shard", [(0, (0.9, 0.97, 1), 1), (1, (0.6, 0.8, 1), 0.6)], lit=True, emission=1.2, random_frame=True)
    S["spark"] = P.sprite("spark", "spark", [(0, (0.9, 0.97, 1), 1), (1, (0.4, 0.7, 1), 0.3)], emission=30, random_frame=True)
    S["mote"] = P.sprite("mote", "ember", [(0, (1, 0.93, 0.75), 1), (1, (1, 0.9, 0.7), 1)], emission=3, random_frame=True, fade_in=0.3)
    S["glint"] = P.sprite("glint", "spark", [(0, (0.8, 0.95, 1), 1), (1, (0.5, 0.85, 1), 0.2)], emission=12, random_frame=True)
    S["rock"] = P.cube_sprite("rock", rock_mat("Debris", (0.55, 0.47, 0.38)))
    S["turf"] = P.cube_sprite("turf", rock_mat("Turf", (0.45, 0.62, 0.3)))
    S["stone"] = P.cube_sprite("stone", rock_mat("Stone Chips", (0.62, 0.62, 0.62)))
    S["icecube"] = P.cube_sprite("icecube", ice_mat())
    return S


# ------------------------------------------------------------------------------------------------ fireball

def fireball(name, S, t0, t_hit, p_from, p_to, arc=0.4, blue=False, size=0.62, impact=True, trail=True, light=True,
             deflect_dir=None, warp=True):
    """A fireball from p_from (launch at t0) to p_to (arrives at t_hit). Returns the object.
    deflect_dir: if given, the fireball bursts apart sideways at p_to (blown away by air) instead of exploding."""
    a, b = Vector(p_from), Vector(p_to)

    def pos(t):
        u = min(1.0, max(0.0, (t - t0) / (t_hit - t0)))
        p = a.lerp(b, u)
        p.z += arc * 4 * u * (1 - u)
        return p

    fm = fire_mat("Fire Blue" if blue else "Fire", blue=blue, strength=8.0)
    gm = glow_mat("Fire Glow Blue" if blue else "Fire Glow", (0.3, 0.55, 1.0) if blue else (1.0, 0.45, 0.12), 5.0, 0.22)
    core = obj(f"{name}", box_mesh(f"{name} mesh", ball_boxes(size * 0.5)), fm)
    shell = obj(f"{name} glow", box_mesh(f"{name} glow mesh", [((0, 0, 0), (size * 1.25,) * 3, (10, 20, 30))]), gm, parent=core)
    key_path(core, t0, t_hit, pos, warp, step=1,
             rot_fn=lambda t: (t * 9.0, t * 7.0, t * 11.0))
    key_vis(core, t0, t_hit + 0.02, warp, grow=0.07)
    core.visible_shadow = False
    shell.visible_shadow = False
    if light:
        L = point_light(f"{name} light", (1.0, 0.55, 0.2) if not blue else (0.4, 0.6, 1.0), 0.0, parent=core)
        key_energy(L, [(t0 - 0.01, 0), (t0 + 0.05, 900), (t_hit - 0.02, 800), (t_hit + 0.03, 0)], warp)
    frames = []
    f0, f1 = F(t0, warp), F(t_hit, warp)
    n = max(2, int(round((t_hit - t0) * FPS)) + 1)
    traj = [tuple(pos(t0 + i / FPS)) for i in range(n)]
    seed = abs(hash(name)) % 1000
    fl = S["flame_blue"] if blue else S["flame"]
    if trail:
        P.emitter(f"{name} trail", traj, fl, start=t0, duration=t_hit - t0, count=int(110 * (t_hit - t0) + 20),
                  life=0.35, speed=0.6, spread=1.0, gravity=-3.0, drag=3.0, radius=size * 0.35, size=size * 0.9,
                  size_end=size * 0.25, seed=seed)
        P.emitter(f"{name} embers", traj, S["ember"], start=t0, duration=t_hit - t0, count=int(40 * (t_hit - t0) + 6),
                  life=0.6, speed=1.2, spread=1.0, gravity=-1.0, drag=2.0, radius=size * 0.3, size=0.09, size_end=0.04,
                  seed=seed + 1)
        P.emitter(f"{name} muzzle", tuple(a), fl, start=t0, duration=0.05, count=18, life=0.3, speed=2.5,
                  direction=tuple((b - a).normalized()), spread=0.6, drag=4, radius=0.1, size=0.5, size_end=0.15,
                  seed=seed + 2)
    if impact:
        if deflect_dir is None:
            P.emitter(f"{name} blast", tuple(b), fl, start=t_hit, duration=0.06, count=70, life=0.55, speed=5.5,
                      spread=1.0, gravity=-2.5, drag=3.5, radius=0.25, size=1.0, size_end=0.35, seed=seed + 3)
            P.emitter(f"{name} blast smoke", tuple(b), S["smoke"], start=t_hit + 0.08, duration=0.25, count=26, life=1.6,
                      speed=1.6, spread=1.0, gravity=-1.2, drag=1.5, radius=0.4, size=0.9, size_end=2.0, seed=seed + 4)
            P.emitter(f"{name} blast embers", tuple(b), S["ember"], start=t_hit, duration=0.05, count=40, life=0.9,
                      speed=7.0, spread=1.0, gravity=6.0, drag=1.5, radius=0.2, size=0.1, size_end=0.05, seed=seed + 5)
            fl_l = point_light(f"{name} flash", (1.0, 0.6, 0.25), 0.0)
            fl_l.location = b
            key_energy(fl_l, [(t_hit - 0.01, 0), (t_hit + 0.03, 4000), (t_hit + 0.5, 0)], warp)
        else:
            d = Vector(deflect_dir).normalized()
            P.emitter(f"{name} scatter", tuple(b), fl, start=t_hit, duration=0.08, count=55, life=0.5, speed=7.5,
                      direction=tuple(d), spread=0.45, gravity=-1.0, drag=3.0, radius=0.2, size=0.8, size_end=0.2,
                      seed=seed + 6)
            P.emitter(f"{name} scatter2", tuple(b), fl, start=t_hit, duration=0.08, count=40, life=0.45, speed=6.0,
                      direction=tuple(-d + Vector((0, 0, 0.6))), spread=0.6, gravity=-1.0, drag=3.0, radius=0.2, size=0.7,
                      size_end=0.2, seed=seed + 7)
            P.emitter(f"{name} poof", tuple(b), S["air"], start=t_hit, duration=0.05, count=16, life=0.5, speed=3.0,
                      spread=1.0, drag=3.0, radius=0.3, size=0.8, size_end=1.6, seed=seed + 8)
            fl_l = point_light(f"{name} flash", (1.0, 0.6, 0.25), 0.0)
            fl_l.location = b
            key_energy(fl_l, [(t_hit - 0.01, 0), (t_hit + 0.03, 1800), (t_hit + 0.3, 0)], warp)
    return core


# ------------------------------------------------------------------------------------------------ boulder

def boulder(name, S, t_rise, p_ground, hover_h, t_throw, p_target, t_hit, size=1.3, crash=True, warp=True,
            near=None):
    """Raised from the ground at p_ground (t_rise), floats, thrown at t_throw, lands/crashes at p_target at t_hit."""
    g = Vector(p_ground)
    tgt = Vector(p_target)
    rm = rock_mat("Boulder Rock", (0.66, 0.6, 0.52))
    ob = obj(name, box_mesh(f"{name} mesh", boulder_boxes(size)), rm)
    hover = g + Vector((0, 0, hover_h))
    rise_d = 0.45

    def pos(t):
        if t < t_rise:
            return g + Vector((0, 0, -size))
        if t < t_rise + rise_d:
            u = (t - t_rise) / rise_d
            u = 1 - (1 - u) ** 3
            return g + Vector((0, 0, -size + (hover_h + size) * u))
        if t < t_throw:
            return hover + Vector((0, 0, 0.06 * math.sin((t - t_rise) * 5)))
        u = min(1.0, (t - t_throw) / (t_hit - t_throw))
        p = hover.lerp(tgt, u)
        p.z += 0.5 * 4 * u * (1 - u)
        return p

    def rot(t):
        if t < t_throw:
            return (0.2 * math.sin(t * 1.3), 0.15 * t, 0.3 * t)
        k = t - t_throw
        return (k * 9.0, k * 4.0, k * 2.0)

    key_path(ob, t_rise - 0.05, t_hit, pos, warp, step=1, rot_fn=rot)
    key_vis(ob, t_rise - 0.02, t_hit + (0.02 if crash else 5.0), warp, grow=0.02)
    seed = abs(hash(name)) % 1000
    # dirt bursting where it rises
    P.emitter(f"{name} rise dirt", tuple(g), S["rock"], start=t_rise, duration=0.15, count=22, life=1.0, speed=4.0,
              direction=(0, 0, 1), spread=0.6, gravity=18, drag=0.5, radius=0.5, size=0.2, size_end=0.18, seed=seed,
              billboard=False, spin=8, ground=g.z + 0.05)
    P.emitter(f"{name} rise dust", tuple(g + Vector((0, 0, 0.2))), S["dust"], start=t_rise, duration=0.2, count=18,
              life=1.2, speed=2.0, direction=(0, 0, 0.3), spread=1.0, gravity=-0.3, drag=2.0, radius=0.6, size=0.8,
              size_end=1.8, seed=seed + 1)
    # a dust trail while it flies
    n = max(2, int(round((t_hit - t_throw) * FPS)) + 1)
    traj = [tuple(pos(t_throw + i / FPS)) for i in range(n)]
    P.emitter(f"{name} trail", traj, S["dust"], start=t_throw, duration=t_hit - t_throw, count=30, life=0.7, speed=0.4,
              spread=1.0, drag=2.0, radius=0.4, size=0.5, size_end=1.1, seed=seed + 2)
    if crash:
        P.emitter(f"{name} crash rocks", tuple(tgt), S["rock"], start=t_hit, duration=0.05, count=40, life=1.4, speed=6.5,
                  direction=(0, 0, 1), spread=0.8, gravity=20, drag=0.4, radius=0.5, size=0.32, size_end=0.28,
                  seed=seed + 3, billboard=False, spin=10, ground=tgt.z - 0.4)
        P.emitter(f"{name} crash dust", tuple(tgt), S["dust"], start=t_hit, duration=0.25, count=40, life=1.8, speed=3.5,
                  direction=(0, 0, 0.4), spread=1.0, gravity=-0.2, drag=1.8, radius=0.7, size=1.0, size_end=2.8,
                  seed=seed + 4)
    return ob


# ------------------------------------------------------------------------------------------------ earth wave

def earth_wave(name, S, root_fn, t0, t_end, t_collapse=None, warp=True, height=1.0):
    """The rolling mound of torn-up earth under the rider. root_fn(t) → (x, y, z_ground, heading_rad)."""
    root = bpy.data.objects.new(f"{name} root", None)
    col().objects.link(root)
    f0, f1 = F(t0, warp), F(t_end, warp)
    n = int(f1 - f0) + 1
    for k in range(n + 1):
        f = f0 + (f1 - f0) * k / n
        t = anim.story_from_real((f - 1) / FPS) if warp else (f - 1) / FPS
        x, y, z, h = root_fn(t)
        for i, v in enumerate((x, y, z)):
            K.key(root, "location", i, f, v, "LINEAR")
        K.key(root, "rotation_euler", 2, f, h, "LINEAR")
    top = rock_mat("Wave Turf", (0.55, 0.72, 0.38))
    body = rock_mat("Wave Earth", (0.62, 0.48, 0.34))
    rng = np.random.default_rng(5)

    def profile(zz, xx):
        if zz >= 1.0:
            f = (zz - 1.0) / 0.95
            g = 1.35 * max(0.0, 1 - f * f)
        elif zz > 0.3:
            g = 1 + 0.35 * (zz - 0.3) / 0.7
        elif zz > -0.8:
            g = 1.0
        else:
            f = (zz + 0.8) / 1.5
            g = math.exp(-f * f)
        return g * (1 - 0.5 * (xx / 2) ** 2)

    blocks = []
    step = 0.62
    for zi in np.arange(-3.0, 2.0, step):
        for xi in np.arange(-1.55, 1.56, step):
            hgt = profile(zi, xi) * height
            if hgt < 0.12:
                continue
            j = rng.uniform(-0.08, 0.08, 3)
            # Blender: along = +Y (front), across = X
            c = Vector((xi + j[0], zi + j[1], hgt * 0.5 - 0.15))
            s = Vector((step * 1.08, step * 1.08, hgt + 0.3))
            r = rng.uniform(-9, 9, 3)
            blocks.append((c, s, r, hgt))
    parts = []
    for i, (c, s, r, hgt) in enumerate(blocks):
        me = box_mesh(f"{name} slab {i}", [((0, 0, 0), tuple(s), (0, 0, 0)),
                                           ((rng.uniform(-0.15, 0.15), rng.uniform(-0.15, 0.15), s.z / 2),
                                            (s.x * 0.45, s.y * 0.45, 0.22), tuple(rng.uniform(-20, 20, 3)))])
        ob = obj(f"{name} slab {i}", me, [body, top], parent=root)
        # top faces get the turf colour
        for p in ob.data.polygons:
            if p.normal.z > 0.7:
                p.material_index = 1
        ob.location = c
        ob.rotation_euler = [math.radians(a) for a in r]
        # churning: noise on height and tilt
        ob.keyframe_insert("location", index=2, frame=1)
        fc = anim._find_fcurve(ob, "location", 2)
        mod = fc.modifiers.new("NOISE")
        mod.scale = 3.0
        mod.strength = 0.22
        mod.phase = rng.uniform(0, 100)
        for ax in (0, 1):
            ob.keyframe_insert("rotation_euler", index=ax, frame=1)
            fc = anim._find_fcurve(ob, "rotation_euler", ax)
            mod = fc.modifiers.new("NOISE")
            mod.scale = 4.0
            mod.strength = 0.12
            mod.phase = rng.uniform(0, 100)
        parts.append(ob)
    # appear / collapse via the root's scale
    tc = t_collapse if t_collapse is not None else t_end
    K.key(root, "scale", 2, F(t0 - 0.2, warp), 1.0, "BEZIER")
    for i in range(3):
        K.key(root, "scale", i, F(tc, warp), 1.0, "BEZIER")
        K.key(root, "scale", i, F(tc + 0.45, warp), 1.0 if i < 2 else 0.0, "BEZIER")
    # rocks tumbling off the front and dust behind (follow the root)
    traj_front, traj_tail = [], []
    nn = int(round((tc - t0) * FPS)) + 1
    for i in range(nn):
        t = t0 + i / FPS
        x, y, z, h = root_fn(t)
        fwd = Vector((-math.sin(h), math.cos(h), 0))
        traj_front.append(tuple(Vector((x, y, z)) + fwd * 2.0 + Vector((0, 0, 0.9 * height))))
        traj_tail.append(tuple(Vector((x, y, z)) - fwd * 2.4 + Vector((0, 0, 0.3))))
    seed = abs(hash(name)) % 1000
    P.emitter(f"{name} tumbling rocks", traj_front, S["rock"], start=t0, duration=tc - t0, count=int(30 * (tc - t0)),
              life=0.9, speed=3.0, direction=(0, 0, 1), spread=0.9, inherit=0.6, gravity=16, drag=0.6, radius=0.6,
              size=0.22, size_end=0.18, seed=seed, billboard=False, spin=9, ground=0.05)
    P.emitter(f"{name} turf", traj_front, S["turf"], start=t0, duration=tc - t0, count=int(16 * (tc - t0)),
              life=0.8, speed=3.5, direction=(0, 0, 1), spread=0.9, inherit=0.5, gravity=16, drag=0.6, radius=0.6,
              size=0.17, size_end=0.15, seed=seed + 1, billboard=False, spin=9, ground=0.05)
    P.emitter(f"{name} dust", traj_tail, S["dust"], start=t0, duration=tc - t0, count=int(34 * (tc - t0)),
              life=1.6, speed=1.2, direction=(0, 0, 1), spread=1.0, inherit=0.1, gravity=-0.25, drag=1.5, radius=1.1,
              size=0.9, size_end=2.4, seed=seed + 2)
    if t_collapse is not None:
        x, y, z, h = root_fn(t_collapse)
        P.emitter(f"{name} collapse", (x, y, z + 0.4), S["rock"], start=t_collapse, duration=0.1, count=36, life=1.2,
                  speed=4.0, direction=(0, 0, 1), spread=1.0, gravity=18, drag=0.6, radius=1.2, size=0.3,
                  size_end=0.26, seed=seed + 3, billboard=False, spin=8, ground=z + 0.05)
        P.emitter(f"{name} collapse dust", (x, y, z + 0.4), S["dust"], start=t_collapse, duration=0.3, count=30, life=2.0,
                  speed=2.2, direction=(0, 0, 0.3), spread=1.0, gravity=-0.2, drag=1.6, radius=1.2, size=1.0,
                  size_end=2.6, seed=seed + 4)
    return root


# ------------------------------------------------------------------------------------------------ water whip

def whip_curve(name, n_pts=14, radius=0.14, mat=None):
    cd = bpy.data.curves.new(name, "CURVE")
    cd.dimensions = "3D"
    cd.bevel_depth = radius
    cd.bevel_resolution = 0
    cd.use_fill_caps = True
    sp = cd.splines.new("POLY")
    sp.points.add(n_pts - 1)
    ob = bpy.data.objects.new(name, cd)
    col().objects.link(ob)
    if mat:
        cd.materials.append(mat)
    ob.visible_shadow = True
    return ob


def key_whip(ob, shapes, warp=True):
    """shapes: list of (t, [points], [radii]). Keys every spline point's co and radius."""
    sp = ob.data.splines[0]
    for t, pts, rad in shapes:
        f = F(t, warp)
        for i, (p, r) in enumerate(zip(pts, rad)):
            for j in range(3):
                K.key(ob.data, f"splines[0].points[{i}].co", j, f, p[j], "LINEAR")
            K.key(ob.data, f"splines[0].points[{i}].radius", 0, f, r, "LINEAR")


# ------------------------------------------------------------------------------------------------ misc shapes

def ring_obj(name, mat, radius=0.5, thick=0.12, height=0.12, n=8, parent=None):
    return obj(name, box_mesh(f"{name} mesh", ring_boxes(radius, thick, height, n)), mat, parent=parent)


def flat_ring(name, mat, r_in=0.85, r_out=1.0, seg=64):
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new("UVMap")
    vs_in, vs_out = [], []
    for i in range(seg):
        a = 2 * math.pi * i / seg
        vs_in.append(bm.verts.new((r_in * math.cos(a), r_in * math.sin(a), 0)))
        vs_out.append(bm.verts.new((r_out * math.cos(a), r_out * math.sin(a), 0)))
    for i in range(seg):
        j = (i + 1) % seg
        f = bm.faces.new((vs_in[i], vs_out[i], vs_out[j], vs_in[j]))
        for l, c in zip(f.loops, [(i / seg, 0), (i / seg, 1), ((i + 1) / seg, 1), ((i + 1) / seg, 0)]):
            l[uv].uv = c
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    return obj(name, me, mat)


def key_scale_uniform(ob, pts, warp=True, interp="BEZIER"):
    for t, s in pts:
        for i in range(3):
            K.key(ob, "scale", i, F(t, warp), s, interp)


def key_mat_value(mat, node_name, sock, pts, warp=True, interp="BEZIER"):
    path = f'nodes["{node_name}"].inputs[{sock}].default_value' if isinstance(sock, int) else \
        f'nodes["{node_name}"].{sock}'
    for t, v in pts:
        K.key(mat.node_tree, path, 0, F(t, warp), v, interp)


def opacity_keys(mat, pts, warp=True):
    """Key the 'Opacity' multiplier of a material made by _finish (alpha_sock path)."""
    for t, v in pts:
        K.key(mat.node_tree, 'nodes["Opacity"].inputs[1].default_value', 0, F(t, warp), v, "BEZIER")
