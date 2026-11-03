"""The "shader pack" look: sky, sun, haze with light shafts, EEVEE settings, block materials and the compositor grade.

Aims at the look of Minecraft with a modern shader pack (warm low sun, soft shadows, god rays through the leaves,
waving foliage, reflective water, bloom, a gentle vignette), without leaving the pixel textures.
"""
from __future__ import annotations

import math

import bpy
from mathutils import Vector

from common import FPS, RES

SUN_DIR = Vector((-0.42, 0.78, 0.46)).normalized()      # direction *towards* the sun
SUN_COLOR = (1.0, 0.80, 0.58)


def nodes_clear(nt):
    for n in list(nt.nodes):
        nt.nodes.remove(n)


def link(nt, a, b):
    nt.links.new(a, b)


def render_settings(scene, preview=False):
    scene.render.engine = "BLENDER_EEVEE"
    scene.render.fps = FPS
    scene.render.resolution_x, scene.render.resolution_y = RES
    scene.render.resolution_percentage = 100
    scene.render.film_transparent = False
    ee = scene.eevee
    ee.taa_render_samples = 8 if preview else 24
    ee.use_raytracing = True
    ee.ray_tracing_method = "SCREEN"
    try:
        ee.ray_tracing_options.resolution_scale = "2"
        ee.ray_tracing_options.trace_max_roughness = 0.4
    except Exception:
        pass
    ee.use_fast_gi = True
    ee.fast_gi_method = "GLOBAL_ILLUMINATION"
    ee.fast_gi_distance = 6.0
    ee.use_shadows = True
    ee.shadow_ray_count = 1
    ee.shadow_step_count = 6
    ee.shadow_resolution_scale = 0.5 if preview else 1.0
    ee.volumetric_start = 0.5
    ee.volumetric_end = 160.0
    ee.volumetric_tile_size = "8" if preview else "4"
    ee.volumetric_samples = 32 if preview else 64
    ee.volumetric_sample_distribution = 0.85
    ee.use_volumetric_shadows = True
    ee.volumetric_shadow_samples = 8 if preview else 16
    ee.volumetric_light_clamp = 0.0
    ee.clamp_surface_indirect = 10.0
    vs = scene.view_settings
    vs.view_transform = "AgX"
    try:
        vs.look = "AgX - Punchy"
    except Exception:
        try:
            vs.look = "Punchy"
        except Exception:
            pass
    vs.exposure = 0.0
    vs.gamma = 1.0
    scene.render.use_motion_blur = False
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGB"


def make_sky(scene):
    w = bpy.data.worlds.new("Shader Sky")
    scene.world = w
    nt = w.node_tree if w.node_tree else None
    if nt is None:
        w.use_nodes = True
        nt = w.node_tree
    nodes_clear(nt)
    N = nt.nodes
    tc = N.new("ShaderNodeTexCoord")
    sep = N.new("ShaderNodeSeparateXYZ")
    link(nt, tc.outputs["Generated"], sep.inputs[0])
    # sky gradient by elevation
    ramp = N.new("ShaderNodeValToRGB")
    cr = ramp.color_ramp
    cr.elements[0].position = 0.0
    cr.elements[0].color = (0.98, 0.78, 0.56, 1)       # warm horizon haze
    cr.elements[1].position = 0.55
    cr.elements[1].color = (0.20, 0.42, 0.85, 1)       # deep blue zenith
    e = cr.elements.new(0.12)
    e.color = (0.72, 0.74, 0.80, 1)
    e = cr.elements.new(0.28)
    e.color = (0.42, 0.60, 0.92, 1)
    mr = N.new("ShaderNodeMapRange")
    mr.inputs["From Min"].default_value = -0.02
    mr.inputs["From Max"].default_value = 1.0
    link(nt, sep.outputs["Z"], mr.inputs["Value"])
    link(nt, mr.outputs["Result"], ramp.inputs["Fac"])
    # sun glow
    dot = N.new("ShaderNodeVectorMath")
    dot.operation = "DOT_PRODUCT"
    link(nt, tc.outputs["Generated"], dot.inputs[0])
    dot.inputs[1].default_value = tuple(SUN_DIR)
    clamp = N.new("ShaderNodeClamp")
    link(nt, dot.outputs["Value"], clamp.inputs["Value"])
    p1 = N.new("ShaderNodeMath"); p1.operation = "POWER"; p1.inputs[1].default_value = 6.0
    p2 = N.new("ShaderNodeMath"); p2.operation = "POWER"; p2.inputs[1].default_value = 90.0
    p3 = N.new("ShaderNodeMath"); p3.operation = "POWER"; p3.inputs[1].default_value = 3500.0
    for p in (p1, p2, p3):
        link(nt, clamp.outputs[0], p.inputs[0])
    g1 = N.new("ShaderNodeMath"); g1.operation = "MULTIPLY"; g1.inputs[1].default_value = 0.55
    g2 = N.new("ShaderNodeMath"); g2.operation = "MULTIPLY"; g2.inputs[1].default_value = 2.5
    g3 = N.new("ShaderNodeMath"); g3.operation = "MULTIPLY"; g3.inputs[1].default_value = 60.0
    link(nt, p1.outputs[0], g1.inputs[0]); link(nt, p2.outputs[0], g2.inputs[0]); link(nt, p3.outputs[0], g3.inputs[0])
    a1 = N.new("ShaderNodeMath"); a1.operation = "ADD"
    a2 = N.new("ShaderNodeMath"); a2.operation = "ADD"
    link(nt, g1.outputs[0], a1.inputs[0]); link(nt, g2.outputs[0], a1.inputs[1])
    link(nt, a1.outputs[0], a2.inputs[0]); link(nt, g3.outputs[0], a2.inputs[1])
    sunc = N.new("ShaderNodeMix"); sunc.data_type = "RGBA"; sunc.blend_type = "ADD"
    sunc.inputs[0].default_value = 1.0
    link(nt, ramp.outputs["Color"], sunc.inputs[6])
    glowcol = N.new("ShaderNodeMix"); glowcol.data_type = "RGBA"; glowcol.blend_type = "MULTIPLY"
    glowcol.inputs[0].default_value = 1.0
    glowcol.inputs[6].default_value = (1.0, 0.72, 0.42, 1)
    link(nt, a2.outputs[0], glowcol.inputs[7])
    link(nt, glowcol.outputs[2], sunc.inputs[7])
    # below the horizon: dim greenish ground bounce
    below = N.new("ShaderNodeMath"); below.operation = "LESS_THAN"; below.inputs[1].default_value = -0.02
    link(nt, sep.outputs["Z"], below.inputs[0])
    gnd = N.new("ShaderNodeMix"); gnd.data_type = "RGBA"
    link(nt, below.outputs[0], gnd.inputs[0])
    link(nt, sunc.outputs[2], gnd.inputs[6])
    gnd.inputs[7].default_value = (0.16, 0.20, 0.13, 1)
    bg = N.new("ShaderNodeBackground")
    bg.inputs["Strength"].default_value = 1.0
    link(nt, gnd.outputs[2], bg.inputs["Color"])
    # lighting gets a softer, bluer sky than what the camera sees
    lp = N.new("ShaderNodeLightPath")
    bg2 = N.new("ShaderNodeBackground")
    bg2.inputs["Color"].default_value = (0.42, 0.55, 0.78, 1)
    bg2.inputs["Strength"].default_value = 0.55
    mix = N.new("ShaderNodeMixShader")
    link(nt, lp.outputs["Is Camera Ray"], mix.inputs[0])
    link(nt, bg2.outputs[0], mix.inputs[1])
    link(nt, bg.outputs[0], mix.inputs[2])
    out = N.new("ShaderNodeOutputWorld")
    link(nt, mix.outputs[0], out.inputs["Surface"])
    return w


def make_haze(scene, density=0.0028):
    """A big volume box over the whole map: aerial perspective and light shafts through the leaves."""
    me = bpy.data.meshes.new("Haze")
    import bmesh
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    bm.to_mesh(me)
    bm.free()
    ob = bpy.data.objects.new("Haze", me)
    scene.collection.objects.link(ob)
    ob.location = (0, -50, 40)
    ob.scale = (420, 640, 100)
    m = bpy.data.materials.new("Haze")
    m.use_nodes = True
    nt = m.node_tree
    nodes_clear(nt)
    v = nt.nodes.new("ShaderNodeVolumePrincipled")
    v.name = "HazeVolume"
    v.inputs["Color"].default_value = (0.96, 0.90, 0.80, 1)
    v.inputs["Density"].default_value = density
    v.inputs["Anisotropy"].default_value = 0.75
    o = nt.nodes.new("ShaderNodeOutputMaterial")
    link(nt, v.outputs[0], o.inputs["Volume"])
    ob.data.materials.append(m)
    ob.visible_shadow = False
    return ob


def make_sun(scene):
    ld = bpy.data.lights.new("Sun", "SUN")
    ld.energy = 4.2
    ld.color = SUN_COLOR
    ld.angle = math.radians(1.6)
    try:
        ld.volume_factor = 1.0
        ld.use_shadow = True
        ld.use_shadow_jitter = False
        ld.shadow_filter_radius = 3.0
    except Exception:
        pass
    ob = bpy.data.objects.new("Sun", ld)
    scene.collection.objects.link(ob)
    ob.rotation_euler = SUN_DIR.to_track_quat("Z", "Y").to_euler()
    return ob


# ------------------------------------------------------------------------------------------------ materials

def image(path, name=None, colorspace="sRGB"):
    img = bpy.data.images.load(str(path), check_existing=True)
    if name:
        img.name = name
    img.colorspace_settings.name = colorspace
    return img


def tex_node(nt, img, interp="Closest", uv=None):
    t = nt.nodes.new("ShaderNodeTexImage")
    t.image = img
    t.interpolation = interp
    t.extension = "CLIP" if interp == "Closest" else "REPEAT"
    if uv is not None:
        link(nt, uv, t.inputs["Vector"])
    return t


def block_material(name, atlas, cutout=False, leaves=False):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    nodes_clear(nt)
    N = nt.nodes
    t = tex_node(nt, atlas)
    t.extension = "REPEAT"
    ao = N.new("ShaderNodeAttribute"); ao.attribute_name = "ao"; ao.attribute_type = "GEOMETRY"
    aom = N.new("ShaderNodeMath"); aom.operation = "MULTIPLY_ADD"
    aom.inputs[1].default_value = 0.85
    aom.inputs[2].default_value = 0.15
    link(nt, ao.outputs["Fac"], aom.inputs[0])
    mul = N.new("ShaderNodeMix"); mul.data_type = "RGBA"; mul.blend_type = "MULTIPLY"
    mul.inputs[0].default_value = 1.0
    link(nt, t.outputs["Color"], mul.inputs[6])
    link(nt, aom.outputs[0], mul.inputs[7])
    bs = N.new("ShaderNodeBsdfDiffuse")
    link(nt, mul.outputs[2], bs.inputs["Color"])
    out = N.new("ShaderNodeOutputMaterial")
    shader = bs.outputs[0]
    if leaves:
        tr = N.new("ShaderNodeBsdfTranslucent")
        hue = N.new("ShaderNodeHueSaturation")
        hue.inputs["Saturation"].default_value = 1.25
        hue.inputs["Value"].default_value = 1.15
        link(nt, t.outputs["Color"], hue.inputs["Color"])
        link(nt, hue.outputs[0], tr.inputs["Color"])
        mx = N.new("ShaderNodeMixShader")
        mx.inputs[0].default_value = 0.32
        link(nt, bs.outputs[0], mx.inputs[1])
        link(nt, tr.outputs[0], mx.inputs[2])
        shader = mx.outputs[0]
    if cutout:
        gt = N.new("ShaderNodeMath"); gt.operation = "GREATER_THAN"; gt.inputs[1].default_value = 0.5
        link(nt, t.outputs["Alpha"], gt.inputs[0])
        trn = N.new("ShaderNodeBsdfTransparent")
        mx2 = N.new("ShaderNodeMixShader")
        link(nt, gt.outputs[0], mx2.inputs[0])
        link(nt, trn.outputs[0], mx2.inputs[1])
        link(nt, shader, mx2.inputs[2])
        shader = mx2.outputs[0]
        m.use_backface_culling = False
        try:
            m.use_transparent_shadow = True
        except Exception:
            pass
        m.surface_render_method = "DITHERED"
    link(nt, shader, out.inputs["Surface"])
    return m


def water_material():
    m = bpy.data.materials.new("Water")
    m.use_nodes = True
    nt = m.node_tree
    nodes_clear(nt)
    N = nt.nodes
    tc = N.new("ShaderNodeTexCoord")
    noise = N.new("ShaderNodeTexNoise")
    noise.noise_dimensions = "4D"
    noise.inputs["Scale"].default_value = 1.6
    noise.inputs["Detail"].default_value = 3.0
    val = N.new("ShaderNodeValue")
    val.label = "time"
    fc = val.outputs[0].driver_add("default_value") if False else None
    link(nt, tc.outputs["Object"], noise.inputs["Vector"])
    link(nt, val.outputs[0], noise.inputs["W"])
    bump = N.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.12
    link(nt, noise.outputs["Fac"], bump.inputs["Height"])
    bs = N.new("ShaderNodeBsdfPrincipled")
    bs.inputs["Base Color"].default_value = (0.05, 0.18, 0.32, 1)
    bs.inputs["Roughness"].default_value = 0.03
    bs.inputs["IOR"].default_value = 1.33
    bs.inputs["Alpha"].default_value = 0.82
    link(nt, bump.outputs[0], bs.inputs["Normal"])
    out = N.new("ShaderNodeOutputMaterial")
    link(nt, bs.outputs[0], out.inputs["Surface"])
    m.surface_render_method = "BLENDED"
    m.use_backface_culling = False
    # animate ripples
    val.outputs[0].default_value = 0.0
    val.outputs[0].keyframe_insert("default_value", frame=1)
    val.outputs[0].default_value = 30.0
    val.outputs[0].keyframe_insert("default_value", frame=3000)
    act = m.node_tree.animation_data.action
    for fc in _fcurves(act):
        for k in fc.keyframe_points:
            k.interpolation = "LINEAR"
    return m


def _fcurves(action):
    """All F-curves of an action (Blender 5 keeps them in layers/strips/channelbags)."""
    if action is None:
        return []
    if hasattr(action, "fcurves") and len(getattr(action, "fcurves", [])):
        return list(action.fcurves)
    out = []
    for layer in getattr(action, "layers", []):
        for strip in layer.strips:
            for cb in getattr(strip, "channelbags", []):
                out.extend(cb.fcurves)
    return out


# ------------------------------------------------------------------------------------------------ waving foliage

def sway_nodes(amp_leaves=0.035, amp_plants=0.09):
    """Geometry nodes that make leaves and plants wave in the wind (attribute "sway" weights the motion)."""
    ng = bpy.data.node_groups.new("Waving Foliage", "GeometryNodeTree")
    ng.interface.new_socket("Geometry", in_out="INPUT", socket_type="NodeSocketGeometry")
    ng.interface.new_socket("Geometry", in_out="OUTPUT", socket_type="NodeSocketGeometry")
    s_amp = ng.interface.new_socket("Amplitude", in_out="INPUT", socket_type="NodeSocketFloat")
    s_amp.default_value = amp_leaves
    N = ng.nodes
    gi = N.new("NodeGroupInput")
    go = N.new("NodeGroupOutput")
    pos = N.new("GeometryNodeInputPosition")
    t = N.new("GeometryNodeInputSceneTime")
    noise = N.new("ShaderNodeTexNoise")
    noise.noise_dimensions = "4D"
    noise.inputs["Scale"].default_value = 0.35
    noise.inputs["Detail"].default_value = 1.0
    sp = N.new("ShaderNodeMath"); sp.operation = "MULTIPLY"; sp.inputs[1].default_value = 0.9
    link(ng, t.outputs["Seconds"], sp.inputs[0])
    link(ng, pos.outputs[0], noise.inputs["Vector"])
    link(ng, sp.outputs[0], noise.inputs["W"])
    sub = N.new("ShaderNodeVectorMath"); sub.operation = "SUBTRACT"
    sub.inputs[1].default_value = (0.5, 0.5, 0.5)
    link(ng, noise.outputs["Color"], sub.inputs[0])
    attr = N.new("GeometryNodeInputNamedAttribute"); attr.data_type = "FLOAT"
    attr.inputs["Name"].default_value = "sway"
    m1 = N.new("ShaderNodeMath"); m1.operation = "MULTIPLY"
    link(ng, attr.outputs["Attribute"], m1.inputs[0])
    link(ng, gi.outputs["Amplitude"], m1.inputs[1])
    sc = N.new("ShaderNodeVectorMath"); sc.operation = "SCALE"
    link(ng, sub.outputs[0], sc.inputs[0])
    link(ng, m1.outputs[0], sc.inputs["Scale"])
    mz = N.new("ShaderNodeVectorMath"); mz.operation = "MULTIPLY"
    mz.inputs[1].default_value = (2.0, 2.0, 0.6)
    link(ng, sc.outputs[0], mz.inputs[0])
    setp = N.new("GeometryNodeSetPosition")
    link(ng, gi.outputs["Geometry"], setp.inputs["Geometry"])
    link(ng, mz.outputs[0], setp.inputs["Offset"])
    link(ng, setp.outputs[0], go.inputs["Geometry"])
    return ng


# ------------------------------------------------------------------------------------------------ compositor

def compositor(scene):
    """Bloom, a warm/cool grade (keyframable via the 'Grade' node), a soft vignette."""
    ng = bpy.data.node_groups.new("Shader Grade", "CompositorNodeTree")
    scene.compositing_node_group = ng
    ng.interface.new_socket("Image", in_out="OUTPUT", socket_type="NodeSocketColor")
    N = ng.nodes
    rl = N.new("CompositorNodeRLayers")
    rl.scene = scene
    glare = N.new("CompositorNodeGlare")
    glare.name = "Bloom"
    _set_enum_input(glare, "Type", "Bloom")
    glare.inputs["Threshold"].default_value = 0.9
    glare.inputs["Strength"].default_value = 0.55
    try:
        glare.inputs["Size"].default_value = 0.85
    except Exception:
        pass
    try:
        _set_enum_input(glare, "Quality", "Medium")
    except Exception:
        pass
    link(ng, rl.outputs["Image"], glare.inputs["Image"])
    tint = N.new("ShaderNodeMix"); tint.data_type = "RGBA"; tint.blend_type = "MULTIPLY"
    tint.name = "Tint"
    tint.inputs[0].default_value = 1.0
    tint.inputs[7].default_value = (1.0, 1.0, 1.0, 1)
    link(ng, glare.outputs["Image"], tint.inputs[6])
    hs = N.new("CompositorNodeHueSat")
    hs.name = "Saturation"
    hs.inputs["Saturation"].default_value = 1.06
    link(ng, tint.outputs[2], hs.inputs["Image"])
    # vignette
    em = N.new("CompositorNodeEllipseMask")
    try:
        em.inputs["Size"].default_value = (1.15, 1.05)
    except Exception:
        pass
    bl = N.new("CompositorNodeBlur")
    try:
        bl.inputs["Size"].default_value = (int(scene.render.resolution_x * 0.16), int(scene.render.resolution_y * 0.16))
        _set_enum_input(bl, "Type", "Fast Gaussian")
    except Exception as e:
        print("blur setup:", e)
    link(ng, em.outputs[0], bl.inputs["Image"])
    vg = N.new("ShaderNodeMix"); vg.data_type = "RGBA"; vg.blend_type = "MULTIPLY"
    vg.name = "Vignette"
    vg.inputs[0].default_value = 0.30
    # mix factor: strength where the mask is dark (edges)
    one_minus = N.new("ShaderNodeMath"); one_minus.operation = "SUBTRACT"
    one_minus.inputs[0].default_value = 1.0
    link(ng, bl.outputs[0], one_minus.inputs[1])
    fac = N.new("ShaderNodeMath"); fac.operation = "MULTIPLY"; fac.name = "VignetteStrength"
    fac.inputs[1].default_value = 0.55
    link(ng, one_minus.outputs[0], fac.inputs[0])
    link(ng, fac.outputs[0], vg.inputs[0])
    link(ng, hs.outputs["Image"], vg.inputs[6])
    vg.inputs[7].default_value = (0.0, 0.0, 0.0, 1)
    # fade to black / white for transitions
    fade = N.new("ShaderNodeMix"); fade.data_type = "RGBA"; fade.name = "Fade"
    fade.inputs[0].default_value = 0.0
    link(ng, vg.outputs[2], fade.inputs[6])
    fade.inputs[7].default_value = (0.0, 0.0, 0.0, 1)
    go = N.new("NodeGroupOutput")
    link(ng, fade.outputs[2], go.inputs[0])
    return ng


def _set_enum_input(node, name, value):
    sock = node.inputs.get(name)
    if sock is not None:
        sock.default_value = value
    else:
        setattr(node, name.lower().replace(" ", "_"), value.upper().replace(" ", "_"))
