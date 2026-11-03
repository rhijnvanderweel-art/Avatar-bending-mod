"""Blocky 3D titles: an original 5x7 pixel font built from cubes, with a darker shadow layer like in-game text.

Each pixel is a point with its own appear time, break time and fling velocity; a geometry-nodes group turns them into
cubes that pop in, and fly apart when something smashes through them. Times are story seconds (the Story Clock).
"""
from __future__ import annotations

import math

import bpy
import numpy as np
from mathutils import Vector

import particles as P
from gn import G

FONT = {
    "A": ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    "B": ["11110", "10001", "10001", "11110", "10001", "10001", "11110"],
    "C": ["01110", "10001", "10000", "10000", "10000", "10001", "01110"],
    "D": ["11110", "10001", "10001", "10001", "10001", "10001", "11110"],
    "E": ["11111", "10000", "10000", "11110", "10000", "10000", "11111"],
    "F": ["11111", "10000", "10000", "11110", "10000", "10000", "10000"],
    "G": ["01111", "10000", "10000", "10011", "10001", "10001", "01111"],
    "H": ["10001", "10001", "10001", "11111", "10001", "10001", "10001"],
    "I": ["111", "010", "010", "010", "010", "010", "111"],
    "J": ["00111", "00010", "00010", "00010", "00010", "10010", "01100"],
    "K": ["10001", "10010", "10100", "11000", "10100", "10010", "10001"],
    "L": ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
    "M": ["10001", "11011", "10101", "10101", "10001", "10001", "10001"],
    "N": ["10001", "11001", "10101", "10011", "10001", "10001", "10001"],
    "O": ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    "P": ["11110", "10001", "10001", "11110", "10000", "10000", "10000"],
    "Q": ["01110", "10001", "10001", "10001", "10101", "10010", "01101"],
    "R": ["11110", "10001", "10001", "11110", "10100", "10010", "10001"],
    "S": ["01111", "10000", "10000", "01110", "00001", "00001", "11110"],
    "T": ["11111", "00100", "00100", "00100", "00100", "00100", "00100"],
    "U": ["10001", "10001", "10001", "10001", "10001", "10001", "01110"],
    "V": ["10001", "10001", "10001", "10001", "10001", "01010", "00100"],
    "W": ["10001", "10001", "10001", "10101", "10101", "11011", "10001"],
    "X": ["10001", "10001", "01010", "00100", "01010", "10001", "10001"],
    "Y": ["10001", "10001", "01010", "00100", "00100", "00100", "00100"],
    "Z": ["11111", "00001", "00010", "00100", "01000", "10000", "11111"],
    ":": ["0", "1", "1", "0", "1", "1", "0"],
    "-": ["000", "000", "000", "111", "000", "000", "000"],
    " ": ["000", "000", "000", "000", "000", "000", "000"],
}


def layout(text):
    """Pixel coordinates (col, row) of a line; row 0 is the top."""
    pts = []
    x = 0
    for ch in text.upper():
        g = FONT[ch]
        for r, row in enumerate(g):
            for c, v in enumerate(row):
                if v == "1":
                    pts.append((x + c, r))
        x += len(g[0]) + 1
    return pts, x - 1


_GROUP = None


def group():
    global _GROUP
    if _GROUP is not None:
        return _GROUP
    g = G("Voxel Text")
    geo = g.inp("Geometry", "NodeSocketGeometry")
    g.out("Geometry", "NodeSocketGeometry")
    clk = g.inp("Clock", "NodeSocketObject")
    cube = g.inp("Cube", "NodeSocketObject")
    gravity = g.inp("Gravity", "NodeSocketFloat", 14.0)
    life = g.inp("Life", "NodeSocketFloat", 1.4)
    pop = g.inp("Pop", "NodeSocketFloat", 0.22)
    ci = g.node("GeometryNodeObjectInfo")
    g.link(clk, ci.inputs["Object"])
    T = g.separate(ci.outputs["Location"])[0]

    def attr(name, dtype="FLOAT"):
        n = g.node("GeometryNodeInputNamedAttribute")
        n.data_type = dtype
        n.inputs["Name"].default_value = name
        return n.outputs["Attribute"]

    appear, brk, rnd = attr("appear"), attr("break"), attr("rnd")
    vel = attr("vel", "FLOAT_VECTOR")
    pos = g.node("GeometryNodeInputPosition").outputs[0]
    a = g.clamp(g.div(g.sub(T, appear), pop))
    # ease-out-back pop
    a2 = g.sub(1.0, a)
    pop_s = g.add(g.sub(1.0, g.mul(a2, g.mul(a2, a2))), g.mul(g.mul(1.7, a), g.mul(a2, a2)))
    dt = g.math("MAXIMUM", g.sub(T, brk), 0.0)
    fall = g.combine(0.0, 0.0, g.mul(g.mul(-0.5, gravity), g.mul(dt, dt)))
    newpos = g.vadd(g.vadd(pos, g.vscale(vel, dt)), fall)
    fade = g.clamp(g.sub(1.0, g.div(dt, life)))
    scale = g.mul(pop_s, fade)
    setp = g.node("GeometryNodeSetPosition")
    g.link(geo, setp.inputs["Geometry"])
    g.link(newpos, setp.inputs["Position"])
    dele = g.node("GeometryNodeDeleteGeometry")
    dele.domain = "POINT"
    g.link(setp.outputs[0], dele.inputs["Geometry"])
    g.link(g.compare(scale, 0.002, "LESS_THAN"), dele.inputs["Selection"])
    rot = g.vscale(g.vmath("MULTIPLY", g.rand((-1, -1, -1), (1, 1, 1), 3, g.node("GeometryNodeInputIndex").outputs[0],
                                              "FLOAT_VECTOR"), (9.0, 9.0, 9.0)), dt)
    e2r = g.node("FunctionNodeEulerToRotation")
    g.link(rot, e2r.inputs[0])
    co = g.node("GeometryNodeObjectInfo")
    g.link(cube, co.inputs["Object"])
    inst = g.node("GeometryNodeInstanceOnPoints")
    g.link(dele.outputs[0], inst.inputs["Points"])
    g.link(co.outputs["Geometry"], inst.inputs["Instance"])
    g.link(e2r.outputs[0], inst.inputs["Rotation"])
    psz = attr("psize")
    sc = g.mul(scale, psz)
    g.link(g.combine(sc, sc, sc), inst.inputs["Scale"])
    g.link(inst.outputs[0], g.go.inputs["Geometry"])
    _GROUP = g.ng
    return _GROUP


def text_material(name, face, edge, strength=1.2, shade_dark=0.25, flicker=False):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    N, L = nt.nodes, nt.links
    shade = N.new("ShaderNodeAttribute"); shade.attribute_type = "INSTANCER"; shade.attribute_name = "shade"
    grad = N.new("ShaderNodeAttribute"); grad.attribute_type = "INSTANCER"; grad.attribute_name = "grad"
    cr = N.new("ShaderNodeMix"); cr.data_type = "RGBA"
    L.new(grad.outputs["Fac"], cr.inputs[0])
    cr.inputs[6].default_value = (*face, 1)
    cr.inputs[7].default_value = (*edge, 1)
    dk = N.new("ShaderNodeMix"); dk.data_type = "RGBA"
    L.new(shade.outputs["Fac"], dk.inputs[0])
    L.new(cr.outputs[2], dk.inputs[6])
    dk.inputs[7].default_value = (shade_dark * 0.25, shade_dark * 0.22, shade_dark * 0.2, 1)
    bs = N.new("ShaderNodeBsdfPrincipled")
    bs.inputs["Roughness"].default_value = 0.4
    L.new(dk.outputs[2], bs.inputs["Base Color"])
    ec = bs.inputs.get("Emission Color")
    L.new(dk.outputs[2], ec)
    st = N.new("ShaderNodeValue"); st.name = "Glow"; st.outputs[0].default_value = strength
    inv = N.new("ShaderNodeMath"); inv.operation = "SUBTRACT"; inv.inputs[0].default_value = 1.0
    L.new(shade.outputs["Fac"], inv.inputs[1])
    mul = N.new("ShaderNodeMath"); mul.operation = "MULTIPLY"
    L.new(inv.outputs[0], mul.inputs[0]); L.new(st.outputs[0], mul.inputs[1])
    L.new(mul.outputs[0], bs.inputs["Emission Strength"])
    out = N.new("ShaderNodeOutputMaterial")
    L.new(bs.outputs[0], out.inputs["Surface"])
    return m


def build(name, lines, origin, facing_deg, pixel_sizes, mat, appear_fn, break_fn=None, vel_fn=None, depth=1.0,
          shadow=True, line_gap=2.5, collection=None):
    """lines: list of strings; pixel_sizes: size per line. Text stands upright at origin (bottom centre of the block),
    facing direction facing_deg (0 = facing -Y, towards a camera south of it).
    appear_fn(i_line, col_frac, rnd) → story time; break_fn(world_pos) → story time or None; vel_fn(world_pos, rnd) → vector."""
    rng = np.random.default_rng(abs(hash(name)) % 10000)
    a = math.radians(facing_deg)
    right = Vector((math.cos(a), math.sin(a), 0))
    back = Vector((-math.sin(a), math.cos(a), 0))     # away from the viewer
    up = Vector((0, 0, 1))
    pts, attrs = [], {"appear": [], "break": [], "rnd": [], "shade": [], "grad": [], "vel": []}
    # vertical layout: first line on top
    heights = [7 * s for s in pixel_sizes]
    total_h = sum(heights) + sum(pixel_sizes[:-1]) * line_gap
    ytop = total_h
    for li, (text, ps) in enumerate(zip(lines, pixel_sizes)):
        pix, width = layout(text)
        for (cx, ry) in pix:
            for sh in ((0, 1) if shadow else (0,)):
                off_x = cx - width / 2 + 0.5 + (0.22 if sh else 0)
                off_y = ytop - (ry + 0.5) * ps - (0.22 * ps if sh else 0)
                p = Vector(origin) + right * (off_x * ps) + up * off_y + back * (ps * (0.6 if sh else 0.0))
                r = rng.random()
                pts.append(p)
                attrs["appear"].append(appear_fn(li, (cx + 0.5) / width, r))
                tb = break_fn(p) if break_fn else None
                attrs["break"].append(1e6 if tb is None else tb + r * 0.05)
                attrs["rnd"].append(r)
                attrs["shade"].append(float(sh))
                attrs["grad"].append(ry / 6.0)
                v = vel_fn(p, r) if (vel_fn and tb is not None) else Vector((0, 0, 0))
                attrs["vel"].append(tuple(v))
        ytop -= 7 * ps + ps * line_gap
    me = bpy.data.meshes.new(name)
    me.vertices.add(len(pts))
    me.vertices.foreach_set("co", np.array([tuple(p) for p in pts], np.float32).ravel())
    for k in ("appear", "break", "rnd", "shade", "grad"):
        at = me.attributes.new(k, "FLOAT", "POINT")
        at.data.foreach_set("value", np.array(attrs[k], np.float32))
    at = me.attributes.new("vel", "FLOAT_VECTOR", "POINT")
    at.data.foreach_set("vector", np.array(attrs["vel"], np.float32).ravel())
    ob = bpy.data.objects.new(name, me)
    (collection or bpy.context.scene.collection).objects.link(ob)
    # one cube per pixel size (the instance is scaled by the pop/fade, so make it the pixel size)
    ps = pixel_sizes[0]
    cube = P.cube_sprite(f"{name} pixel", mat, size=1.0)
    md = ob.modifiers.new("Voxel Text", "NODES")
    md.node_group = group()
    ids = {it.name: it.identifier for it in md.node_group.interface.items_tree if getattr(it, "in_out", "") == "INPUT"}
    getattr(md.properties.inputs, ids["Clock"]).value = P.clock()
    getattr(md.properties.inputs, ids["Cube"]).value = cube
    # pixel size per line: store as an object scale on the instance? simpler: scale points' cube via a size attribute
    sizes = []
    for li, (text, ps_) in enumerate(zip(lines, pixel_sizes)):
        pix, _ = layout(text)
        sizes.extend([ps_] * len(pix) * (2 if shadow else 1))
    at = me.attributes.new("psize", "FLOAT", "POINT")
    at.data.foreach_set("value", np.array(sizes, np.float32))
    return ob
