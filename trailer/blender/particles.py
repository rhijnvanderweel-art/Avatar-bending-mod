"""Deterministic GPU-free particles: every particle's place is a closed-form function of the story clock.

One geometry-nodes group ("Bending Particles") is shared by every emitter. An emitter is a mesh whose vertices are the
emitter's position at each frame from its start (one vertex = a fixed point), so particles leave from wherever the
source was when they were born. Sprites face the active camera and use the mod's own particle textures as flipbooks.
The story clock is the X location of the empty "Story Clock" (seconds); slow motion just slows that clock.
"""
from __future__ import annotations

import math

import bpy
import numpy as np
from PIL import Image

from common import FPS, MOD_TEX, TEXTURES
from gn import G

_GROUP = None
CLOCK = None

SPRITES = {
    # name: (mod particle base name, frames)
    "flame": ("flame", 6), "smoke": ("smoke", 6), "air_puff": ("air_puff", 6), "air_ring": ("air_ring", 5),
    "ember": ("ember", 4), "spark": ("spark", 3), "ice_shard": ("ice_shard", 3), "water_drop": ("water_drop", 4),
    "wind_streak": ("wind_streak", 4),
}


def clock():
    global CLOCK
    if CLOCK is None or CLOCK.name not in bpy.data.objects:
        CLOCK = bpy.data.objects.new("Story Clock", None)
        CLOCK.empty_display_size = 0.5
        bpy.context.scene.collection.objects.link(CLOCK)
        CLOCK.hide_render = True
    return CLOCK


REAL_CLOCK = None


def real_clock():
    """An empty whose X location is plain real seconds (for effects outside the slow motion)."""
    global REAL_CLOCK
    if REAL_CLOCK is None or REAL_CLOCK.name not in bpy.data.objects:
        REAL_CLOCK = bpy.data.objects.new("Real Clock", None)
        bpy.context.scene.collection.objects.link(REAL_CLOCK)
        REAL_CLOCK.hide_render = True
        for f, t in ((1, 0.0), (1 + 100 * FPS, 100.0)):
            REAL_CLOCK.location.x = t
            REAL_CLOCK.keyframe_insert("location", index=0, frame=f)
        for fc in _fcurves(REAL_CLOCK.animation_data.action):
            for k in fc.keyframe_points:
                k.interpolation = "LINEAR"
    return REAL_CLOCK


def key_clock(frames_to_story):
    """frames_to_story: list of (frame, story seconds) keys; interpolation linear."""
    c = clock()
    for f, t in frames_to_story:
        c.location.x = t
        c.keyframe_insert("location", index=0, frame=f)
    for fc in _fcurves(c.animation_data.action):
        for k in fc.keyframe_points:
            k.interpolation = "LINEAR"
        fc.extrapolation = "LINEAR"


def _fcurves(action):
    if action is None:
        return []
    out = []
    for layer in getattr(action, "layers", []):
        for strip in layer.strips:
            for cb in getattr(strip, "channelbags", []):
                out.extend(cb.fcurves)
    if not out and hasattr(action, "fcurves"):
        out = list(action.fcurves)
    return out


def strip_texture(name):
    """Pack a mod particle flipbook into one horizontal strip PNG."""
    base, n = SPRITES[name]
    frames = [Image.open(MOD_TEX / "particle" / f"{base}_{i}.png").convert("RGBA") for i in range(n)]
    w, h = frames[0].size
    strip = Image.new("RGBA", (w * n, h), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        strip.paste(f.resize((w, h), Image.NEAREST), (i * w, 0))
    p = TEXTURES / f"fx_{name}.png"
    strip.save(p)
    return p, n


def group():
    global _GROUP
    if _GROUP is not None:
        return _GROUP
    g = G("Bending Particles")
    geo = g.inp("Geometry", "NodeSocketGeometry")
    g.out("Geometry", "NodeSocketGeometry")
    clk = g.inp("Clock", "NodeSocketObject")
    start = g.inp("Start", "NodeSocketFloat", 0.0)
    dur = g.inp("Duration", "NodeSocketFloat", 0.0)
    count = g.inp("Count", "NodeSocketInt", 50)
    life = g.inp("Life", "NodeSocketFloat", 1.0)
    life_r = g.inp("Life Random", "NodeSocketFloat", 0.4)
    speed = g.inp("Speed", "NodeSocketFloat", 3.0)
    speed_r = g.inp("Speed Random", "NodeSocketFloat", 0.5)
    direction = g.inp("Direction", "NodeSocketVector", (0.0, 0.0, 1.0))
    spread = g.inp("Spread", "NodeSocketFloat", 0.5)
    inherit = g.inp("Inherit", "NodeSocketFloat", 0.0)
    gravity = g.inp("Gravity", "NodeSocketFloat", 0.0)
    drag = g.inp("Drag", "NodeSocketFloat", 1.0)
    radius = g.inp("Emit Radius", "NodeSocketFloat", 0.1)
    s0 = g.inp("Size Start", "NodeSocketFloat", 0.3)
    s1 = g.inp("Size End", "NodeSocketFloat", 0.1)
    s_r = g.inp("Size Random", "NodeSocketFloat", 0.4)
    seed = g.inp("Seed", "NodeSocketInt", 0)
    spin = g.inp("Spin", "NodeSocketFloat", 1.0)
    billboard = g.inp("Billboard", "NodeSocketBool", True)
    sprite = g.inp("Sprite", "NodeSocketObject")
    ground = g.inp("Ground", "NodeSocketFloat", -100.0)

    clk_info = g.node("GeometryNodeObjectInfo")
    g.link(clk, clk_info.inputs["Object"])
    T = g.separate(clk_info.outputs["Location"])[0]

    pts = g.node("GeometryNodePoints")
    g.link(count, pts.inputs["Count"])
    idx = g.node("GeometryNodeInputIndex").outputs[0]
    cntf = g.math("MAXIMUM", count, 1.0)
    u = g.div(idx, cntf)
    jit = g.rand(0.0, 1.0, seed, idx, offset=11)
    ts = g.add(start, g.mul(dur, g.add(u, g.div(jit, cntf))))
    age = g.sub(T, ts)
    r0 = g.rand(0.0, 1.0, seed, idx, offset=1)
    lf = g.mul(life, g.sub(1.0, g.mul(life_r, r0)))
    alive = g.bool_and(g.compare(age, 0.0, "GREATER_EQUAL"), g.compare(age, lf, "LESS_THAN"))
    frac = g.clamp(g.div(age, g.math("MAXIMUM", lf, 0.001)))

    # emitter position at birth: vertex (ts - start) * fps of the trajectory
    dsize = g.node("GeometryNodeAttributeDomainSize")
    g.link(geo, dsize.inputs["Geometry"])
    nlast = g.math("MAXIMUM", g.sub(dsize.outputs["Point Count"], 1.0), 0.0)
    fi = g.math("MINIMUM", g.math("MAXIMUM", g.mul(g.sub(ts, start), float(FPS)), 0.0), nlast)
    i0 = g.math("FLOOR", fi)
    i1 = g.math("MINIMUM", g.add(i0, 1.0), nlast)
    w = g.sub(fi, i0)
    pos_field = g.node("GeometryNodeInputPosition").outputs[0]

    def sample(index):
        n = g.node("GeometryNodeSampleIndex")
        n.data_type = "FLOAT_VECTOR"
        n.domain = "POINT"
        g.link(geo, n.inputs["Geometry"])
        g.link(pos_field, n.inputs["Value"])
        g.link(index, n.inputs["Index"])
        return n.outputs[0]

    P0, P1 = sample(i0), sample(i1)
    origin = g.vadd(P0, g.vscale(g.vsub(P1, P0), w))
    vel = g.vscale(g.vsub(P1, P0), float(FPS))

    D = g.vmath("NORMALIZE", direction)
    rv = g.vmath("NORMALIZE", g.rand((-1, -1, -1), (1, 1, 1), seed, idx, "FLOAT_VECTOR", offset=2))
    d = g.vmath("NORMALIZE", g.vadd(D, g.vscale(g.vsub(rv, D), spread)))
    spd = g.mul(speed, g.sub(1.0, g.mul(speed_r, g.rand(0.0, 1.0, seed, idx, offset=3))))
    v0 = g.vadd(g.vscale(d, spd), g.vscale(vel, inherit))
    k = g.math("MAXIMUM", drag, 0.0001)
    sdist = g.div(g.sub(1.0, g.math("EXPONENT", g.mul(g.mul(k, -1.0), age))), k)
    off = g.vscale(g.vmath("NORMALIZE", g.rand((-1, -1, -1), (1, 1, 1), seed, idx, "FLOAT_VECTOR", offset=4)),
                   g.mul(radius, g.math("POWER", g.rand(0.0, 1.0, seed, idx, offset=5), 0.333)))
    fall = g.combine(0.0, 0.0, g.mul(g.mul(-0.5, gravity), g.mul(age, age)))
    pos = g.vadd(g.vadd(g.vadd(origin, off), g.vscale(v0, sdist)), fall)
    px, py, pz = g.separate(pos)
    pos = g.combine(px, py, g.math("MAXIMUM", pz, ground))

    size = g.mul(g.add(s0, g.mul(g.sub(s1, s0), frac)), g.sub(1.0, g.mul(s_r, g.rand(0.0, 1.0, seed, idx, offset=6))))

    setp = g.node("GeometryNodeSetPosition")
    g.link(pts.outputs[0], setp.inputs["Geometry"])
    g.link(pos, setp.inputs["Position"])

    def store(geom, name, val):
        n = g.node("GeometryNodeStoreNamedAttribute")
        n.data_type = "FLOAT"
        n.domain = "POINT"
        g.link(geom, n.inputs["Geometry"])
        n.inputs["Name"].default_value = name
        g.link(val, n.inputs["Value"])
        return n.outputs[0]

    geom = store(setp.outputs[0], "age", frac)
    geom = store(geom, "rnd", g.rand(0.0, 1.0, seed, idx, offset=7))
    dele = g.node("GeometryNodeDeleteGeometry")
    dele.domain = "POINT"
    g.link(geom, dele.inputs["Geometry"])
    g.link(g.bool_not(alive), dele.inputs["Selection"])

    # rotation: face the camera (spinning) or tumble
    cam = g.node("GeometryNodeInputActiveCamera")
    cami = g.node("GeometryNodeObjectInfo")
    g.link(cam.outputs[0], cami.inputs["Object"])
    to_cam = g.vsub(cami.outputs["Location"], pos)
    al = g.node("FunctionNodeAlignRotationToVector")
    al.axis = "Z"
    g.link(to_cam, al.inputs["Vector"])
    ang = g.add(g.mul(g.rand(0.0, 1.0, seed, idx, offset=8), 6.2832), g.mul(spin, age))
    e2r = g.node("FunctionNodeEulerToRotation")
    g.link(g.combine(0.0, 0.0, ang), e2r.inputs[0])
    rr = g.node("FunctionNodeRotateRotation")
    rr.rotation_space = "LOCAL"
    g.link(al.outputs[0], rr.inputs["Rotation"])
    g.link(e2r.outputs[0], rr.inputs["Rotate By"])
    tumble_e = g.vadd(g.rand((0, 0, 0), (6.2832, 6.2832, 6.2832), seed, idx, "FLOAT_VECTOR", offset=9),
                      g.vscale(g.rand((-1, -1, -1), (1, 1, 1), seed, idx, "FLOAT_VECTOR", offset=10), g.mul(spin, age)))
    e2r2 = g.node("FunctionNodeEulerToRotation")
    g.link(tumble_e, e2r2.inputs[0])
    rot = g.switch("ROTATION", billboard, e2r2.outputs[0], rr.outputs[0])

    spr = g.node("GeometryNodeObjectInfo")
    g.link(sprite, spr.inputs["Object"])
    inst = g.node("GeometryNodeInstanceOnPoints")
    g.link(dele.outputs[0], inst.inputs["Points"])
    g.link(spr.outputs["Geometry"], inst.inputs["Instance"])
    g.link(rot, inst.inputs["Rotation"])
    g.link(g.combine(size, size, size), inst.inputs["Scale"])
    g.link(inst.outputs[0], g.go.inputs["Geometry"])
    _GROUP = g.ng
    return _GROUP


# ------------------------------------------------------------------------------------------------ sprites

_SPRITE_OBJS = {}


def _sprite_collection():
    name = "FX Sprites"
    if name in bpy.data.collections:
        return bpy.data.collections[name]
    c = bpy.data.collections.new(name)
    bpy.context.scene.collection.children.link(c)
    c.hide_render = True
    c.hide_viewport = True
    return c


def sprite_material(name, tex, frames, ramp, emission=0.0, alpha=1.0, lit=False, random_frame=False, fade_in=0.08):
    """ramp: list of (pos, (r,g,b), strength_multiplier) over the particle's life."""
    m = bpy.data.materials.new(f"FX {name}")
    m.use_nodes = True
    nt = m.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    N, L = nt.nodes, nt.links
    age = N.new("ShaderNodeAttribute"); age.attribute_type = "INSTANCER"; age.attribute_name = "age"
    rnd = N.new("ShaderNodeAttribute"); rnd.attribute_type = "INSTANCER"; rnd.attribute_name = "rnd"
    uv = N.new("ShaderNodeTexCoord")
    sep = N.new("ShaderNodeSeparateXYZ")
    L.new(uv.outputs["UV"], sep.inputs[0])
    fr = N.new("ShaderNodeMath"); fr.operation = "MULTIPLY"; fr.inputs[1].default_value = frames
    L.new((rnd if random_frame else age).outputs["Fac"], fr.inputs[0])
    fl = N.new("ShaderNodeMath"); fl.operation = "FLOOR"
    L.new(fr.outputs[0], fl.inputs[0])
    mn = N.new("ShaderNodeMath"); mn.operation = "MINIMUM"; mn.inputs[1].default_value = frames - 1
    L.new(fl.outputs[0], mn.inputs[0])
    ad = N.new("ShaderNodeMath"); ad.operation = "ADD"
    L.new(sep.outputs[0], ad.inputs[0]); L.new(mn.outputs[0], ad.inputs[1])
    dv = N.new("ShaderNodeMath"); dv.operation = "DIVIDE"; dv.inputs[1].default_value = frames
    L.new(ad.outputs[0], dv.inputs[0])
    cmb = N.new("ShaderNodeCombineXYZ")
    L.new(dv.outputs[0], cmb.inputs[0]); L.new(sep.outputs[1], cmb.inputs[1])
    img = bpy.data.images.load(str(tex), check_existing=True)
    t = N.new("ShaderNodeTexImage"); t.image = img; t.interpolation = "Closest"; t.extension = "CLIP"
    L.new(cmb.outputs[0], t.inputs["Vector"])
    # colour over life
    cr = N.new("ShaderNodeValToRGB")
    els = cr.color_ramp.elements
    els[0].position = ramp[0][0]; els[0].color = (*ramp[0][1], 1)
    els[1].position = ramp[-1][0]; els[1].color = (*ramp[-1][1], 1)
    for pos, col, _ in ramp[1:-1]:
        e = els.new(pos); e.color = (*col, 1)
    L.new(age.outputs["Fac"], cr.inputs[0])
    tint = N.new("ShaderNodeMix"); tint.data_type = "RGBA"; tint.blend_type = "MULTIPLY"; tint.inputs[0].default_value = 1.0
    L.new(t.outputs["Color"], tint.inputs[6]); L.new(cr.outputs["Color"], tint.inputs[7])
    # strength over life
    sr = N.new("ShaderNodeFloatCurve")
    curve = sr.mapping.curves[0]
    curve.points[0].location = (0.0, ramp[0][2])
    curve.points[1].location = (1.0, ramp[-1][2])
    for pos, _, s in ramp[1:-1]:
        curve.points.new(pos, s)
    sr.mapping.update()
    L.new(age.outputs["Fac"], sr.inputs["Value"])
    # alpha: texture alpha * fade in/out
    fade = N.new("ShaderNodeFloatCurve")
    c2 = fade.mapping.curves[0]
    c2.points[0].location = (0.0, 0.0)
    c2.points[1].location = (1.0, 0.0)
    c2.points.new(fade_in, 1.0)
    c2.points.new(0.55, 0.85)
    fade.mapping.update()
    L.new(age.outputs["Fac"], fade.inputs["Value"])
    am = N.new("ShaderNodeMath"); am.operation = "MULTIPLY"
    L.new(t.outputs["Alpha"], am.inputs[0]); L.new(fade.outputs[0], am.inputs[1])
    am2 = N.new("ShaderNodeMath"); am2.operation = "MULTIPLY"; am2.inputs[1].default_value = alpha
    L.new(am.outputs[0], am2.inputs[0])
    if lit:
        sh = N.new("ShaderNodeBsdfDiffuse")
        L.new(tint.outputs[2], sh.inputs["Color"])
        if emission > 0:
            em = N.new("ShaderNodeEmission")
            L.new(tint.outputs[2], em.inputs["Color"])
            es = N.new("ShaderNodeMath"); es.operation = "MULTIPLY"; es.inputs[1].default_value = emission
            L.new(sr.outputs[0], es.inputs[0]); L.new(es.outputs[0], em.inputs["Strength"])
            add = N.new("ShaderNodeAddShader")
            L.new(sh.outputs[0], add.inputs[0]); L.new(em.outputs[0], add.inputs[1])
            sh = add
    else:
        sh = N.new("ShaderNodeEmission")
        L.new(tint.outputs[2], sh.inputs["Color"])
        es = N.new("ShaderNodeMath"); es.operation = "MULTIPLY"; es.inputs[1].default_value = emission
        L.new(sr.outputs[0], es.inputs[0]); L.new(es.outputs[0], sh.inputs["Strength"])
    tr = N.new("ShaderNodeBsdfTransparent")
    mx = N.new("ShaderNodeMixShader")
    L.new(am2.outputs[0], mx.inputs[0]); L.new(tr.outputs[0], mx.inputs[1]); L.new(sh.outputs[0], mx.inputs[2])
    out = N.new("ShaderNodeOutputMaterial")
    L.new(mx.outputs[0], out.inputs["Surface"])
    m.surface_render_method = "BLENDED"
    m.use_backface_culling = False
    try:
        m.use_transparent_shadow = True
    except Exception:
        pass
    return m


def sprite(name, kind, ramp, emission=0.0, alpha=1.0, lit=False, random_frame=False, fade_in=0.08):
    """A unit quad (facing +Z) with a flipbook material, used as a particle instance."""
    key = name
    if key in _SPRITE_OBJS:
        return _SPRITE_OBJS[key]
    tex, frames = strip_texture(kind)
    me = bpy.data.meshes.new(f"sprite {name}")
    me.from_pydata([(-0.5, -0.5, 0), (0.5, -0.5, 0), (0.5, 0.5, 0), (-0.5, 0.5, 0)], [], [(0, 1, 2, 3)])
    uvl = me.uv_layers.new(name="UVMap")
    for i, uvv in enumerate([(0, 0), (1, 0), (1, 1), (0, 1)]):
        uvl.data[i].uv = uvv
    ob = bpy.data.objects.new(f"Sprite {name}", me)
    _sprite_collection().objects.link(ob)
    ob.data.materials.append(sprite_material(name, tex, frames, ramp, emission, alpha, lit, random_frame, fade_in))
    ob.visible_shadow = False
    _SPRITE_OBJS[key] = ob
    return ob


def cube_sprite(name, material, size=1.0):
    if name in _SPRITE_OBJS:
        return _SPRITE_OBJS[name]
    import bmesh
    me = bpy.data.meshes.new(f"cube {name}")
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=size)
    uv = bm.loops.layers.uv.new("UVMap")
    for f in bm.faces:
        for l, c in zip(f.loops, [(0, 0), (1, 0), (1, 1), (0, 1)]):
            l[uv].uv = c
    bm.to_mesh(me)
    bm.free()
    ob = bpy.data.objects.new(f"Sprite {name}", me)
    _sprite_collection().objects.link(ob)
    ob.data.materials.append(material)
    _SPRITE_OBJS[name] = ob
    return ob


# ------------------------------------------------------------------------------------------------ emitters

_EMIT_COL = None


def _emit_collection():
    global _EMIT_COL
    if _EMIT_COL is None or _EMIT_COL.name not in bpy.data.collections:
        _EMIT_COL = bpy.data.collections.new("FX Particles")
        bpy.context.scene.collection.children.link(_EMIT_COL)
    return _EMIT_COL


def emitter(name, traj, sprite_obj, real=False, **params):
    """traj: one (x,y,z) or a list of positions, one per story frame from params['start']."""
    pts = np.array(traj if hasattr(traj[0], "__len__") else [traj], float)
    me = bpy.data.meshes.new(f"emit {name}")
    me.vertices.add(len(pts))
    me.vertices.foreach_set("co", pts.astype(np.float32).ravel())
    ob = bpy.data.objects.new(f"FX {name}", me)
    _emit_collection().objects.link(ob)
    md = ob.modifiers.new("Particles", "NODES")
    md.node_group = group()
    ins = md.properties.inputs
    ids = {it.name: it.identifier for it in md.node_group.interface.items_tree if getattr(it, "in_out", "") == "INPUT"}
    getattr(ins, ids["Clock"]).value = real_clock() if real else clock()
    getattr(ins, ids["Sprite"]).value = sprite_obj
    names = {"start": "Start", "duration": "Duration", "count": "Count", "life": "Life", "life_random": "Life Random",
             "speed": "Speed", "speed_random": "Speed Random", "direction": "Direction", "spread": "Spread",
             "inherit": "Inherit", "gravity": "Gravity", "drag": "Drag", "radius": "Emit Radius",
             "size": "Size Start", "size_end": "Size End", "size_random": "Size Random", "seed": "Seed",
             "spin": "Spin", "billboard": "Billboard", "ground": "Ground"}
    for k, v in params.items():
        sock = getattr(ins, ids[names[k]])
        if isinstance(v, (tuple, list)):
            sock.value = tuple(v)
        elif names[k] in ("Count", "Seed"):
            sock.value = int(v)
        elif names[k] == "Billboard":
            sock.value = bool(v)
        else:
            sock.value = float(v)
    ob.visible_shadow = False
    return ob
