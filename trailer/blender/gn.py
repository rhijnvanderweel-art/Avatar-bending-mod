"""A tiny helper to write geometry node trees from Python without drowning in links."""
from __future__ import annotations

import bpy


class G:
    def __init__(self, name, kind="GeometryNodeTree"):
        self.ng = bpy.data.node_groups.new(name, kind)
        self.N = self.ng.nodes
        self.L = self.ng.links
        self.gi = self.N.new("NodeGroupInput")
        self.go = self.N.new("NodeGroupOutput")

    def inp(self, name, typ, default=None, mn=None, mx=None):
        s = self.ng.interface.new_socket(name, in_out="INPUT", socket_type=typ)
        if default is not None:
            s.default_value = default
        if mn is not None:
            s.min_value = mn
        if mx is not None:
            s.max_value = mx
        return self.gi.outputs[name]

    def out(self, name, typ):
        self.ng.interface.new_socket(name, in_out="OUTPUT", socket_type=typ)
        return self.go.inputs[name]

    def node(self, typ, inputs=None, **props):
        n = self.N.new(typ)
        for k, v in props.items():
            setattr(n, k, v)
        if inputs:
            for k, v in inputs.items():
                self.set(n.inputs[k] if not isinstance(k, int) else n.inputs[k], v)
        return n

    def set(self, sock, v):
        if isinstance(v, bpy.types.NodeSocket):
            self.L.new(v, sock)
        elif v is not None:
            sock.default_value = v

    def link(self, a, b):
        self.L.new(a, b)

    # ---- math sugar (float)
    def math(self, op, a, b=None, c=None):
        n = self.N.new("ShaderNodeMath")
        n.operation = op
        self.set(n.inputs[0], a)
        if b is not None:
            self.set(n.inputs[1], b)
        if c is not None:
            self.set(n.inputs[2], c)
        return n.outputs[0]

    def add(self, a, b): return self.math("ADD", a, b)
    def sub(self, a, b): return self.math("SUBTRACT", a, b)
    def mul(self, a, b): return self.math("MULTIPLY", a, b)
    def div(self, a, b): return self.math("DIVIDE", a, b)

    def vmath(self, op, a, b=None, scale=None):
        n = self.N.new("ShaderNodeVectorMath")
        n.operation = op
        self.set(n.inputs[0], a)
        if b is not None:
            self.set(n.inputs[1], b)
        if scale is not None:
            self.set(n.inputs["Scale"], scale)
        out = n.outputs["Value"] if op in ("DOT_PRODUCT", "LENGTH", "DISTANCE") else n.outputs["Vector"]
        return out

    def vadd(self, a, b): return self.vmath("ADD", a, b)
    def vsub(self, a, b): return self.vmath("SUBTRACT", a, b)
    def vscale(self, a, s): return self.vmath("SCALE", a, scale=s)

    def combine(self, x, y, z):
        n = self.N.new("ShaderNodeCombineXYZ")
        self.set(n.inputs[0], x); self.set(n.inputs[1], y); self.set(n.inputs[2], z)
        return n.outputs[0]

    def separate(self, v):
        n = self.N.new("ShaderNodeSeparateXYZ")
        self.set(n.inputs[0], v)
        return n.outputs

    def rand(self, mn, mx, seed, idsock=None, dtype="FLOAT", offset=0):
        n = self.N.new("FunctionNodeRandomValue")
        n.data_type = dtype
        st = {"FLOAT": "VALUE", "FLOAT_VECTOR": "VECTOR", "INT": "INT"}[dtype]

        def sock(lst, name):
            for s in lst:
                if s.name == name and s.type == st:
                    return s
            raise KeyError((name, st, [(x.name, x.type) for x in lst]))
        self.set(sock(n.inputs, "Min"), mn)
        self.set(sock(n.inputs, "Max"), mx)
        out = sock(n.outputs, "Value")
        if idsock is not None:
            self.set(n.inputs["ID"], idsock)
        self.set(n.inputs["Seed"], self.math("ADD", seed, offset) if offset else seed)
        return out

    def compare(self, a, b, op="LESS_THAN"):
        n = self.N.new("FunctionNodeCompare")
        n.data_type = "FLOAT"
        n.operation = op
        self.set(n.inputs[0], a); self.set(n.inputs[1], b)
        return n.outputs[0]

    def bool_and(self, a, b):
        n = self.N.new("FunctionNodeBooleanMath"); n.operation = "AND"
        self.set(n.inputs[0], a); self.set(n.inputs[1], b)
        return n.outputs[0]

    def bool_not(self, a):
        n = self.N.new("FunctionNodeBooleanMath"); n.operation = "NOT"
        self.set(n.inputs[0], a)
        return n.outputs[0]

    def switch(self, typ, cond, a, b):
        n = self.N.new("GeometryNodeSwitch")
        n.input_type = typ
        self.set(n.inputs[0], cond); self.set(n.inputs[1], a); self.set(n.inputs[2], b)
        return n.outputs[0]

    def clamp(self, v, mn=0.0, mx=1.0):
        n = self.N.new("ShaderNodeClamp")
        self.set(n.inputs[0], v); self.set(n.inputs[1], mn); self.set(n.inputs[2], mx)
        return n.outputs[0]

    def mix(self, a, b, f):
        return self.add(a, self.mul(self.sub(b, a), f))
