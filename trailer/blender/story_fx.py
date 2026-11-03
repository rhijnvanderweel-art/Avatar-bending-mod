"""Places every bending effect of the trailer, using the story's event times and the characters' real hand and foot
positions (evaluated from the animated rigs)."""
from __future__ import annotations

import math

import bpy
import numpy as np
from mathutils import Vector

import anim
import particles as P
import text3d
import vfx
from anim import F, K
from common import FPS
from story import TEXT_Y, T_HIT1, T_FB1, Z0, ride_pos

V = Vector


class Rig:
    """Samples bone positions of the animated characters (story time)."""

    OFFS = {"arm_r": (0, -0.56, 0), "arm_l": (0, -0.56, 0), "leg_r": (0, -0.62, 0), "leg_l": (0, -0.62, 0),
            "head": (0, 0.24, 0), "body": (0, 0.4, 0)}

    def __init__(self, chars):
        self.c = chars
        self.cache = {}

    def at(self, name, bone, t, warp=True, offset=None):
        f = F(t, warp)
        fi = int(math.floor(f))
        a = self._sample(name, bone, fi, offset)
        b = self._sample(name, bone, fi + 1, offset)
        return a.lerp(b, f - fi)

    def _sample(self, name, bone, frame, offset):
        key = (name, bone, frame, offset)
        if key not in self.cache:
            sc = bpy.context.scene
            if sc.frame_current != frame:
                sc.frame_set(frame)
            arm = self.c[name].arm
            pb = arm.pose.bones[bone]
            off = V(offset if offset is not None else self.OFFS[bone])
            self.cache[key] = arm.matrix_world @ pb.matrix @ off
        return self.cache[key].copy()

    def sample_range(self, name, bone, t0, t1, warp=True, offset=None):
        n = max(2, int(round((t1 - t0) * FPS)) + 1)
        return [tuple(self.at(name, bone, t0 + i / FPS, warp, offset)) for i in range(n)]


def build(story, chars, world):
    S = vfx.sprites()
    rig = Rig(chars)
    ev = story.events
    out = {}

    # ------------------------------------------------------------------ forest: motes in the light, the title
    P.emitter("forest motes", (0.5, -121.0, 3.5), S["mote"], start=-2.0, duration=16.0, count=520, life=5.0,
              life_random=0.3, speed=0.15, spread=1.0, gravity=-0.02, drag=0.5, radius=10.0, size=0.045, size_end=0.03,
              seed=11)
    # when does Toph reach the title?
    ts = np.arange(5.0, 9.0, 1 / 240)
    ys = np.array([ride_pos(t)[0][1] for t in ts])
    t_text = float(ts[np.argmin(abs(ys - TEXT_Y))])
    story.ev("title_smash", t_text)
    tp, td, th = ride_pos(t_text)
    fwd = V((td[0], td[1], 0)).normalized()
    title_mat = text3d.text_material("Title", (1.0, 0.93, 0.78), (1.0, 0.62, 0.22), strength=1.6)
    origin = (tp[0], TEXT_Y, 1.35)

    def appear(li, frac, r):
        return 1.0 + li * 0.55 + frac * 0.9 + r * 0.08

    def brk(p):
        dx = abs(p.x - tp[0])
        if dx > 9:
            return None
        return t_text + dx * 0.045 + max(0, p.z - 3.2) * 0.02

    def vel(p, r):
        side = 1 if p.x > tp[0] else -1
        rng = np.random.default_rng(int(r * 1e6))
        return fwd * (6 + rng.uniform(0, 7)) + V((side * rng.uniform(2, 6), 0, rng.uniform(2, 7)))

    text3d.build("Title", ["AVATAR BENDING", "MINECRAFT ATLA MOD"], origin, 0.0, [0.17, 0.105], title_mat,
                 appear, brk, vel, collection=vfx.col())
    P.emitter("title dust", (tp[0], TEXT_Y, 2.0), S["dust"], start=t_text, duration=0.2, count=24, life=1.6,
              speed=3.0, direction=tuple(fwd), spread=0.9, drag=1.6, radius=1.5, size=0.8, size_end=2.0, seed=12)
    P.emitter("title sparkle", (tp[0], TEXT_Y, 2.4), S["ember"], start=t_text, duration=0.15, count=40, life=1.0,
              speed=6.0, direction=tuple(fwd), spread=0.8, gravity=4, drag=1.2, radius=1.2, size=0.08, size_end=0.04,
              seed=13)

    # ------------------------------------------------------------------ earth wave
    root_fn = story.wave_root
    vfx.earth_wave("Earth Wave", S, root_fn, -0.5, T_HIT1 + 0.6, t_collapse=T_HIT1 + 0.05)

    # ------------------------------------------------------------------ fireball 1
    hand = rig.at("zuko", "arm_r", T_FB1)
    chest = rig.at("toph", "body", T_HIT1)
    vfx.fireball("Fireball 1", S, T_FB1, T_HIT1, tuple(hand + V((0, 0, 0.05))), tuple(chest), arc=0.5, size=0.7)
    P.emitter("toph burning", rig.sample_range("toph", "body", T_HIT1, T_HIT1 + 0.6), S["flame"], start=T_HIT1,
              duration=0.6, count=50, life=0.4, speed=0.8, spread=1.0, gravity=-3, drag=3, radius=0.3, size=0.5,
              size_end=0.15, seed=21)
    P.emitter("toph smoke", rig.sample_range("toph", "body", T_HIT1 + 0.2, T_HIT1 + 1.4), S["smoke"],
              start=T_HIT1 + 0.2, duration=1.2, count=24, life=1.4, speed=0.6, spread=1.0, gravity=-1, drag=1.5,
              radius=0.3, size=0.6, size_end=1.6, seed=22)
    land = rig.at("toph", "body", ev["toph_land"]["t"])
    P.emitter("toph land dust", (land.x, land.y, 0.2), S["dust"], start=ev["toph_land"]["t"], duration=0.2, count=20,
              life=1.4, speed=2.5, direction=(0, 0, 0.3), spread=1.0, drag=2, radius=0.6, size=0.7, size_end=1.8, seed=23)

    # ------------------------------------------------------------------ boulder 1: near miss
    b1 = story.boulder1
    hover_h = 1.55
    hover = V(b1["p_ground"]) + V((0, 0, hover_h))
    zhead = V((*Z0, 0)) + V((0, 0, 1.75))
    to_z = (zhead - hover)
    side = V((-to_z.y, to_z.x, 0)).normalized()          # Zuko's right as seen from the boulder → passes on his left
    miss_pt = zhead + side * 0.85 + V((0, 0, 0.1))
    d = (miss_pt - hover)
    T_MISS = ev["boulder1_miss"]["t"]
    speed = d.length / (T_MISS - b1["t_throw"])
    target = hover + d.normalized() * (d.length + 10.0)
    target.z = world.ground_z(target.x, target.y) + 0.4
    t_hit = b1["t_throw"] + (target - hover).length / speed
    vfx.boulder("Boulder 1", S, b1["t_rise"], b1["p_ground"], hover_h, b1["t_throw"], tuple(target), t_hit, size=1.25)
    story.ev("boulder1_crash", t_hit, pos=tuple(target))
    out["boulder1_target"] = target

    # ------------------------------------------------------------------ water whip: splash + combo
    water = vfx.water_mat()
    whip = vfx.whip_curve("Water Whip", 16, 0.13, water)
    lashes = story.whip_lashes
    zt = [ev["whip_splash"]["t"]] + [l["t"] + 0.22 for l in lashes[1:]]
    shapes = []
    t_start, t_end = 20.05, 24.3
    nf = int((t_end - t_start) * FPS)
    for i in range(nf + 1):
        t = t_start + i / FPS
        shapes.append((t, *whip_shape(rig, story, lashes, t)))
    vfx.key_whip(whip, shapes)
    vfx.key_vis(whip, t_start, t_end, grow=0.12)
    for i, (l, th) in enumerate(zip(lashes, zt)):
        zc = rig.at("zuko", "body", th)
        P.emitter(f"whip splash {i}", tuple(zc), S["water"], start=th, duration=0.06, count=46, life=0.7, speed=4.5,
                  direction=tuple((zc - rig.at("katara", "body", th)).normalized() + V((0, 0, 0.5))), spread=0.75,
                  gravity=14, drag=0.6, radius=0.25, size=0.2, size_end=0.12, seed=30 + i)
        if i > 0:
            # Zuko's flame guard meets the water: fire flare and steam
            ring = vfx.ring_obj(f"Flame Guard {i}", vfx.fire_mat(), radius=0.55, thick=0.16, height=0.5, n=8)
            ring.location = zc + (rig.at("katara", "body", th) - zc).normalized() * 0.45
            ring.rotation_euler = (math.radians(90), 0, math.atan2(*(V(story.KAT_POS1) - V(Z0)).yx) - math.pi / 2)
            vfx.key_scale_uniform(ring, [(th - 0.1, 0.0), (th, 1.0), (th + 0.25, 1.5), (th + 0.32, 0.0)])
            ring.visible_shadow = False
            P.emitter(f"guard flames {i}", tuple(ring.location), S["flame"], start=th - 0.04, duration=0.12, count=40,
                      life=0.4, speed=2.5, spread=1.0, gravity=-3, drag=3, radius=0.4, size=0.55, size_end=0.15, seed=40 + i)
            P.emitter(f"steam {i}", tuple(ring.location), S["steam"], start=th, duration=0.3, count=22, life=1.4,
                      speed=1.2, direction=(0, 0, 1), spread=0.8, gravity=-1.2, drag=1.4, radius=0.4, size=0.6,
                      size_end=1.6, seed=50 + i)
            L = vfx.point_light(f"guard light {i}", (1, 0.55, 0.2), 0.0)
            L.location = ring.location
            vfx.key_energy(L, [(th - 0.1, 0), (th, 1500), (th + 0.35, 0)])
    P.emitter("whip drips", [tuple(p) for p in [s[1][-1] for s in shapes]], S["water"], start=t_start,
              duration=t_end - t_start, count=90, life=0.5, speed=0.5, spread=1.0, gravity=10, drag=1.0, radius=0.08,
              size=0.12, size_end=0.08, seed=60)

    # ------------------------------------------------------------------ dust veil → blown away by Aang
    dust_veil(story, S, rig)

    # ------------------------------------------------------------------ Zuko vs Aang
    for i, (tf, ta) in enumerate(zip(story.fb_times, story.defl_times)):
        hand = rig.at("zuko", "arm_r" if i % 2 == 0 else "arm_l", tf)
        aang = rig.at("aang", "body", ta)
        zpos = rig.at("zuko", "body", tf)
        meet = aang + (zpos - aang).normalized() * 0.9
        side = V((-(zpos - aang).y, (zpos - aang).x, 0)).normalized() * (1 if i % 2 == 0 else -1)
        vfx.fireball(f"Fireball {i + 2}", S, tf, ta, tuple(hand), tuple(meet), arc=0.15, size=0.55,
                     deflect_dir=tuple(side + V((0, 0, 0.35))))
        gust(f"Gust {i + 1}", S, ta - 0.04, aang, (zpos - aang).normalized(), side)

    # Aang's air jump: rings under his feet, streaks along the arc, puff when he lands
    tj = ev["aang_jump"]["t"]
    feet = rig.at("aang", "root", tj, offset=(0, 0, 0)) if False else V((*story.AANG_C, world.ground_z(*story.AANG_C)))
    air_burst("jump", S, tj, feet + V((0, 0, 0.1)), radius=2.2, rings=2)
    P.emitter("jump streaks", rig.sample_range("aang", "body", tj, tj + 1.05), S["streak"], start=tj, duration=1.0,
              count=60, life=0.35, speed=0.5, spread=1.0, drag=2, radius=0.4, size=0.6, size_end=0.3, seed=70)
    tl = ev["aang_land"]["t"]
    lp = V((*story.aang_land, world.ground_z(*story.aang_land)))
    P.emitter("land puff", tuple(lp + V((0, 0, 0.1))), S["air"], start=tl, duration=0.08, count=18, life=0.6, speed=3.0,
              direction=(0, 0, 0.1), spread=1.0, drag=3, radius=0.3, size=0.5, size_end=1.2, seed=71)
    P.emitter("land dust", tuple(lp + V((0, 0, 0.1))), S["dust"], start=tl, duration=0.1, count=12, life=1.2, speed=2.0,
              direction=(0, 0, 0.1), spread=1.0, drag=2, radius=0.4, size=0.6, size_end=1.5, seed=72)

    # ------------------------------------------------------------------ Katara vs Toph
    katara_vs_toph(story, S, rig, world)

    # ------------------------------------------------------------------ Zuko's burning sweep kick
    zk = story.zuko_kick
    tk = zk["t"]
    foot = rig.sample_range("zuko", "leg_r", tk - 0.3, tk + 0.35)
    P.emitter("burning foot", foot, S["flame"], start=tk - 0.3, duration=0.65, count=90, life=0.35, speed=0.6,
              spread=1.0, gravity=-2.5, drag=3, radius=0.12, size=0.42, size_end=0.12, seed=80)
    zp = V((*zk["pos"], world.ground_z(*zk["pos"])))
    cres = vfx.obj("Crescent Kick", vfx.box_mesh("crescent mesh", vfx.crescent_boxes(2.4, 9, 1.1)), vfx.fire_mat())
    cres.location = zp + V((0, 0, 0.3))
    cres.visible_shadow = False
    h0 = math.radians(zk["h0"])
    sweep = math.radians(((zk["h1"] - zk["h0"] + 180) % 360) - 180)
    for k_ in range(9):
        u = k_ / 8
        tt = tk - 0.18 + 0.4 * u
        K.key(cres, "rotation_euler", 2, F(tt), h0 + sweep * u, "LINEAR")
    vfx.key_scale_uniform(cres, [(tk - 0.2, 0.0), (tk - 0.08, 0.9), (tk + 0.15, 1.15), (tk + 0.32, 0.0)])
    L = vfx.point_light("kick light", (1, 0.55, 0.2), 0.0)
    L.location = zp + V((0, 0, 0.4))
    vfx.key_energy(L, [(tk - 0.25, 0), (tk, 1600), (tk + 0.4, 0)])
    fa = ev["aang_fall"]["t"]
    afp = V((*story.aang_fallen, world.ground_z(*story.aang_fallen)))
    P.emitter("aang fall dust", tuple(afp + V((0, 0, 0.1))), S["dust"], start=fa, duration=0.15, count=22, life=1.6,
              speed=2.5, direction=(0, 0, 0.2), spread=1.0, drag=2, radius=0.7, size=0.7, size_end=1.9, seed=81)

    # ------------------------------------------------------------------ happy bits
    sp = story.group_spots["aang"]
    P.emitter("aang spin air", (sp[0], sp[1], world.ground_z(*sp) + 0.3), S["air"], start=50.2, duration=0.7, count=40,
              life=0.6, speed=2.5, direction=(0, 0, 0.2), spread=1.0, drag=2.5, radius=0.5, size=0.5, size_end=1.2,
              seed=90)

    # ------------------------------------------------------------------ tension: seismic sense, Azula, the text
    t_seis = ev["seismic"]["t"]
    tp_ = story.group_spots["toph"]
    rmat = vfx.glow_mat("Seismic", (0.85, 0.75, 0.6), 2.5, 0.5)
    for i in range(3):
        rr = vfx.flat_ring(f"Seismic Ring {i}", rmat, 0.9, 1.0)
        rr.location = (tp_[0], tp_[1], world.ground_z(*tp_) + 0.04 + i * 0.002)
        t0 = t_seis + i * 0.35
        vfx.key_scale_uniform(rr, [(t0 - 0.01, 0.0), (t0, 0.5), (t0 + 1.2, 16.0)], interp="LINEAR")
        vfx.key_scale_uniform(rr, [(t0 + 1.21, 0.0)], interp="CONSTANT")
        rr.visible_shadow = False
    azula_fx(story, S, rig, world)
    charge_fx(story, S, rig, world)
    awakening_fx(story, S, rig, world)
    return out


# ------------------------------------------------------------------------------------------------ whip shape

def whip_shape(rig, story, lashes, t, n=16):
    """Points and radii of the water whip at story time t: coiled around the active arm between lashes,
    uncoiling along an arc to the target on each lash, then pulled back."""
    # which lash is current
    cur = lashes[0]
    for l in lashes:
        if t >= l["t"] - 0.25:
            cur = l
    hand = rig.at("katara", cur["hand"], t)
    body = rig.at("katara", "body", t)
    tgt = rig.at("zuko", "body", min(t, cur["t"] + 0.22))
    to = tgt - hand
    dist = to.length
    fwd = to.normalized()
    sidev = V((-fwd.y, fwd.x, 0)).normalized() * cur["side"]
    up = V((0, 0, 1))
    dt = t - cur["t"]
    if dt < -0.05:
        ext = 0.0
    elif dt < 0.2:
        ext = anim.ease((dt + 0.05) / 0.25)
    elif dt < 0.42:
        ext = 1.0 - 0.75 * anim.ease((dt - 0.2) / 0.22)
    else:
        ext = 0.25 * max(0.0, 1 - (dt - 0.42) / 0.3)
    pts, rad = [], []
    for i in range(n):
        u = i / (n - 1)
        # coil: a loop around the hand
        ang = u * 5.5 + t * 7.0
        coil = hand + (sidev * math.cos(ang) + up * math.sin(ang)) * (0.22 + 0.1 * u) + fwd * (0.15 * u) - up * 0.1
        # lash: an arc from the hand to the target, bulging sideways and up, with a travelling wave
        reach = u * dist * (0.15 + 0.85 * ext)
        bulge = math.sin(math.pi * u) * (0.9 * (1 - ext) + 0.35)
        wave = math.sin(u * 9 - t * 18) * 0.12 * (1 - u * 0.5)
        lash = hand + fwd * reach + sidev * (bulge + wave) + up * (0.35 * math.sin(math.pi * u) * (1 - ext * 0.6))
        k = min(1.0, ext * 1.6)
        p = coil.lerp(lash, k)
        pts.append((p.x, p.y, p.z, 1.0))
        rad.append(1.1 - 0.65 * u)
    return pts, rad


# ------------------------------------------------------------------------------------------------ air helpers

def air_burst(name, S, t, center, radius=4.0, rings=3, real=False, warp=True):
    wm = vfx.wind_mat("Wind" if not real else "Wind Real", real=real)
    for i in range(rings):
        r = vfx.ring_obj(f"{name} ring {i}", wm, radius=0.5, thick=0.08, height=0.18 + 0.06 * i, n=12)
        r.location = V(center) + V((0, 0, 0.15 + i * 0.25))
        r.visible_shadow = False
        t0 = t + i * 0.06
        pts = [(t0 - 0.01, 0.0), (t0, 0.4), (t0 + 0.55, radius * (1 + 0.25 * i))]
        for tt, s in pts:
            for ax in range(3):
                K.key(r, "scale", ax, F(tt, warp), s if ax < 2 else 1.0 + s * 0.15, "BEZIER" if tt > t0 else "LINEAR")
        for ax in range(3):
            K.key(r, "scale", ax, F(t0 + 0.6, warp), 0.0, "LINEAR")
        r.scale = (0, 0, 0)
    P.emitter(f"{name} puffs", tuple(center), S["air"], real=real, start=t, duration=0.08, count=36, life=0.7, speed=radius * 2.2,
              direction=(0, 0, 0.05), spread=1.0, drag=3.0, radius=0.4, size=0.6, size_end=1.4, seed=abs(hash(name)) % 900)
    P.emitter(f"{name} streaks", tuple(V(center) + V((0, 0, 0.6))), S["streak"], real=real, start=t, duration=0.08, count=40,
              life=0.45, speed=radius * 3.0, direction=(0, 0, 0.1), spread=1.0, drag=2.5, radius=0.4, size=0.8,
              size_end=0.4, seed=abs(hash(name)) % 900 + 1)


def gust(name, S, t, at, fwd, side):
    """Aang's deflecting gust: a crescent of wind sweeping across in front of him."""
    wm = vfx.wind_mat()
    c = vfx.obj(name, vfx.box_mesh(f"{name} mesh", vfx.crescent_boxes(1.6, 7, 0.5)), wm)
    c.location = at + fwd * 0.8
    c.rotation_euler = (0, 0, math.atan2(fwd.y, fwd.x) - math.pi / 2)
    c.visible_shadow = False
    vfx.key_scale_uniform(c, [(t - 0.08, 0.0), (t, 1.0), (t + 0.25, 1.6), (t + 0.3, 0.0)])
    P.emitter(f"{name} puff", tuple(at + fwd * 0.9), S["air"], start=t, duration=0.06, count=14, life=0.5, speed=3.0,
              direction=tuple(fwd + side * 0.6), spread=0.6, drag=3, radius=0.3, size=0.5, size_end=1.2,
              seed=abs(hash(name)) % 900)
    P.emitter(f"{name} streaks", tuple(at + fwd * 0.9), S["streak"], start=t, duration=0.06, count=16, life=0.35,
              speed=5.0, direction=tuple(fwd + side), spread=0.4, drag=2, radius=0.3, size=0.7, size_end=0.3,
              seed=abs(hash(name)) % 900 + 1)


# ------------------------------------------------------------------------------------------------ dust veil

def dust_veil(story, S, rig):
    td = story.events["toph_dust"]["t"]
    ta = story.T_AIR
    c = V((3.0, 10.4, 0.0))
    # the volume
    me = bpy.data.meshes.new("Dust Veil")
    import bmesh
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=2, radius=1.0)
    bm.to_mesh(me)
    bm.free()
    ob = vfx.obj("Dust Veil", me)
    ob.location = c + V((0, 0, 1.0))
    m = bpy.data.materials.new("FX Dust Veil")
    m.use_nodes = True
    nt = m.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    N, L = nt.nodes, nt.links
    tc = N.new("ShaderNodeTexCoord")
    noise = N.new("ShaderNodeTexNoise"); noise.noise_dimensions = "4D"
    noise.inputs["Scale"].default_value = 2.2
    noise.inputs["Detail"].default_value = 2.0
    L.new(tc.outputs["Object"], noise.inputs["Vector"])
    tg = N.new("ShaderNodeGroup"); tg.node_tree = vfx.time_group()
    tm = N.new("ShaderNodeMath"); tm.operation = "MULTIPLY"; tm.inputs[1].default_value = 0.15
    L.new(tg.outputs[0], tm.inputs[0]); L.new(tm.outputs[0], noise.inputs["W"])
    # fade towards the edge of the sphere
    ln = N.new("ShaderNodeVectorMath"); ln.operation = "LENGTH"
    L.new(tc.outputs["Object"], ln.inputs[0])
    edge = N.new("ShaderNodeMapRange")
    edge.inputs["From Min"].default_value = 0.55
    edge.inputs["From Max"].default_value = 1.0
    edge.inputs["To Min"].default_value = 1.0
    edge.inputs["To Max"].default_value = 0.0
    L.new(ln.outputs["Value"], edge.inputs["Value"])
    mul = N.new("ShaderNodeMath"); mul.operation = "MULTIPLY"
    L.new(noise.outputs["Fac"], mul.inputs[0]); L.new(edge.outputs["Result"], mul.inputs[1])
    dens = N.new("ShaderNodeValue"); dens.name = "Density"
    mul2 = N.new("ShaderNodeMath"); mul2.operation = "MULTIPLY"
    L.new(mul.outputs[0], mul2.inputs[0]); L.new(dens.outputs[0], mul2.inputs[1])
    vol = N.new("ShaderNodeVolumePrincipled")
    vol.inputs["Color"].default_value = (0.78, 0.66, 0.48, 1)
    vol.inputs["Anisotropy"].default_value = 0.3
    L.new(mul2.outputs[0], vol.inputs["Density"])
    out = N.new("ShaderNodeOutputMaterial")
    L.new(vol.outputs[0], out.inputs["Volume"])
    ob.data.materials.append(m)
    ob.visible_shadow = False
    # grow, hold, get blown apart
    sx = [(td - 0.01, 0.3), (td + 0.5, 11.0), (td + 1.2, 13.0), (ta, 13.5), (ta + 0.6, 26.0)]
    for t, s in sx:
        K.key(ob, "scale", 0, F(t), s, "BEZIER")
        K.key(ob, "scale", 1, F(t), s, "BEZIER")
        K.key(ob, "scale", 2, F(t), max(0.3, s * 0.32), "BEZIER")
    for t, d in [(td - 0.01, 0.0), (td + 0.3, 2.6), (ta, 2.4), (ta + 0.45, 0.25), (ta + 0.75, 0.0)]:
        K.key(nt, 'nodes["Density"].outputs[0].default_value', 0, F(t), d, "BEZIER")
    dens.outputs[0].default_value = 0.0
    # churning dust blobs (the mod's dust boxes)
    dm = vfx.dust_mat()
    rng = np.random.default_rng(9)
    for i in range(16):
        ang = rng.uniform(0, 2 * math.pi)
        rad = rng.uniform(1.0, 9.5)
        p = c + V((math.cos(ang) * rad, math.sin(ang) * rad, rng.uniform(0.6, 3.2)))
        s = rng.uniform(2.0, 3.6)
        b = vfx.obj(f"Dust Blob {i}", vfx.box_mesh(f"dust blob {i}", [((0, 0, 0), (s, s, s * 0.7), tuple(rng.uniform(-25, 25, 3)))]), dm)
        b.visible_shadow = False
        outdir = (p - c).normalized()
        vfx.key_path(b, td, ta + 0.8, lambda t, p=p, outdir=outdir, i=i: (
            c.lerp(p, anim.ease(min(1.0, (t - td) / 0.5))) + V((0, 0, 0.15 * math.sin(t * 0.8 + i)))
            + (outdir * 18 * anim.ease(min(1.0, max(0.0, (t - ta) / 0.7))))), step=3,
            rot_fn=lambda t, i=i: (0.1 * math.sin(t * 0.5 + i), 0.1 * math.cos(t * 0.4 + i), 0.08 * t + i))
        vfx.key_vis(b, td + 0.05, ta + 0.7, grow=0.3)
    P.emitter("veil burst", tuple(c + V((0, 0, 0.4))), S["dust"], start=td, duration=0.35, count=90, life=2.4,
              speed=9.0, direction=(0, 0, 0.12), spread=1.0, drag=1.6, radius=0.6, size=1.5, size_end=4.2, seed=100)
    P.emitter("veil drift", tuple(c + V((0, 0, 1.2))), S["dust"], start=td + 0.4, duration=ta - td - 0.4, count=120,
              life=2.6, speed=0.5, spread=1.0, drag=1.0, radius=9.0, size=2.6, size_end=3.6, seed=101)
    # Aang's blast clears it
    air_burst("Aang Blast", S, ta, V((*story.AANG_C, 0.1)), radius=14.0, rings=3)
    P.emitter("blast dust", (story.AANG_C[0], story.AANG_C[1], 0.8), S["dust"], start=ta, duration=0.25, count=140,
              life=1.3, speed=20.0, direction=(0, 0, 0.08), spread=1.0, drag=1.4, radius=3.0, size=2.4, size_end=3.6,
              seed=102)


# ------------------------------------------------------------------------------------------------ katara vs toph

def katara_vs_toph(story, S, rig, world):
    ev = story.events
    tf = ev["ice_form"]["t"]
    ice = vfx.ice_mat()
    wall = story.wall
    wc = V((*wall["center"], world.ground_z(*wall["center"])))
    kp = V((*story.katara_after_blast, 0))
    tpos = V((*story.toph_after_blast, 0))
    face = (kp - tpos).normalized()
    wall_face = wc + face * 0.55
    # the stone wall: three columns of three blocks rising staggered (real stone, from the block atlas)
    stone = vfx.rock_mat("Wall Stone", (0.78, 0.78, 0.78))
    across = V((-face.y, face.x, 0))
    cols = []
    for j, off in enumerate((-1.0, 0.0, 1.0)):
        boxes = [((0, 0, 0.5 + k), (1.0, 1.0, 1.0), (0, 0, 0)) for k in range(3)]
        ob = vfx.obj(f"Stone Wall {j}", vfx.box_mesh(f"wall col {j}", boxes), stone)
        base = wc + across * off
        ob.rotation_euler = (0, 0, math.atan2(face.y, face.x))
        t_up = wall["t_up"] + 0.05 * abs(off) + 0.02
        t_dn = wall["t_down"] + 0.04 * j
        for t, z in [(t_up - 0.01, -3.3), (t_up + 0.28, 0.0), (t_dn, 0.0), (t_dn + 0.32, -3.3)]:
            K.key(ob, "location", 0, F(t), base.x, "BEZIER")
            K.key(ob, "location", 1, F(t), base.y, "BEZIER")
            K.key(ob, "location", 2, F(t), base.z + z, "BEZIER")
        ob.location = (base.x, base.y, base.z - 3.3)
        cols.append(ob)
    for nm, t in (("rise", wall["t_up"]), ("sink", wall["t_down"])):
        P.emitter(f"wall {nm} rocks", tuple(wc), S["stone"], start=t, duration=0.25, count=26, life=0.9, speed=3.5,
                  direction=(0, 0, 1), spread=0.8, gravity=16, drag=0.6, radius=1.4, size=0.18, size_end=0.15,
                  seed=110 if nm == "rise" else 111, billboard=False, spin=8, ground=wc.z + 0.05)
        P.emitter(f"wall {nm} dust", tuple(wc + V((0, 0, 0.2))), S["dust"], start=t, duration=0.3, count=26, life=1.5,
                  speed=2.0, direction=(0, 0, 0.3), spread=1.0, drag=2, radius=1.5, size=0.8, size_end=2.0,
                  seed=112 if nm == "rise" else 113)
    # ice spikes: form around Katara, hover pointing at Toph, fired one by one, shatter on the wall
    kc = rig.at("katara", "body", tf + 0.5)
    for i, ts in enumerate(story.spike_times):
        sp = vfx.obj(f"Ice Spike {i}", vfx.box_mesh(f"spike {i}", vfx.spike_boxes()), ice)
        sp.visible_shadow = True
        ang = math.radians(-60 + 40 * i)
        hov_off = across * (math.sin(ang) * 0.9) + V((0, 0, 0.5 + 0.35 * math.cos(ang)))
        imp = wall_face + across * (0.6 - 0.4 * i) + V((0, 0, 1.2 + 0.25 * (i % 2)))
        aim = math.atan2(-face.y, -face.x) - math.pi / 2

        def pos(t, i=i, hov_off=hov_off, ts=ts, imp=imp):
            k = rig.at("katara", "body", min(t, ts))
            hov = k + hov_off + V((0, 0, 0.06 * math.sin(t * 6 + i)))
            if t < ts:
                return hov
            u = min(1.0, (t - ts) / 0.18)
            return hov.lerp(imp, u)
        vfx.key_path(sp, tf + 0.1 * i, ts + 0.18, pos, step=1, rot_fn=lambda t: (0, 0, aim))
        vfx.key_vis(sp, tf + 0.1 * i, ts + 0.19, grow=0.25)
        P.emitter(f"spike shatter {i}", tuple(imp), S["ice"], start=ts + 0.18, duration=0.05, count=34, life=0.8,
                  speed=4.5, direction=tuple(face + V((0, 0, 0.4))), spread=0.8, gravity=12, drag=0.8, radius=0.2,
                  size=0.2, size_end=0.14, seed=120 + i)
        P.emitter(f"spike glint {i}", tuple(imp), S["glint"], start=ts + 0.18, duration=0.05, count=10, life=0.4,
                  speed=2.5, spread=1.0, drag=2, radius=0.2, size=0.18, size_end=0.05, seed=130 + i)
        P.emitter(f"spike mist {i}", tuple(imp), S["steam"], start=ts + 0.18, duration=0.1, count=6, life=1.0, speed=1.0,
                  spread=1.0, drag=2, radius=0.3, size=0.5, size_end=1.1, seed=135 + i)
        P.emitter(f"spike form {i}", tuple(pos(tf + 0.1 * i + 0.1)), S["water"], start=tf + 0.1 * i, duration=0.2,
                  count=12, life=0.5, speed=1.2, spread=1.0, gravity=4, drag=2, radius=0.2, size=0.12, size_end=0.08,
                  seed=140 + i)
    # boulder 2: at Katara, she dives, it misses and crashes behind her
    b2 = story.boulder2
    hover_h = 1.45
    hover = V(b2["p_ground"]) + V((0, 0, hover_h))
    kpos = V((*story.katara_after_blast, 1.2))
    d = (kpos - hover)
    target = hover + d.normalized() * (d.length + 7.0)
    target.z = world.ground_z(target.x, target.y) + 0.4
    speed = 22.0
    t_hit = b2["t_throw"] + (target - hover).length / speed
    vfx.boulder("Boulder 2", S, b2["t_rise"], b2["p_ground"], hover_h, b2["t_throw"], tuple(target), t_hit, size=1.15)
    story.ev("boulder2_crash", t_hit, pos=tuple(target))
    dv = ev["katara_dive"]["t"]
    kd = V((*story.kat_dodge, world.ground_z(*story.kat_dodge)))
    P.emitter("dive dust", tuple(kd + V((0, 0, 0.1))), S["dust"], start=dv + 0.4, duration=0.1, count=14, life=1.2,
              speed=1.8, spread=1.0, drag=2, radius=0.4, size=0.6, size_end=1.4, seed=150)
    # deep freeze: a low stream of water snaking along the ground to Toph's feet, then ice around her legs
    fr = story.freeze
    t0 = fr["t"]
    t_ice = fr["t_ice"]
    frz = vfx.whip_curve("Freeze Stream", 14, 0.11, vfx.water_mat())
    shapes = []
    feet = V((*fr["toph"], world.ground_z(*fr["toph"]) + 0.15))
    for i in range(int((t_ice + 0.1 - t0) * FPS) + 1):
        t = t0 + i / FPS
        hand = rig.at("katara", "arm_r", t)
        u_ext = min(1.0, max(0.0, (t - t0) / (t_ice - t0)))
        pts, rad = [], []
        for j in range(14):
            u = j / 13
            if u <= u_ext:
                start = hand
                mid = start.lerp(feet, 0.25)
                mid.z = 0.25
                if u < 0.25:
                    p = start.lerp(mid, u / 0.25)
                else:
                    p = mid.lerp(feet, (u - 0.25) / 0.75)
                    p += V((-(feet - mid).normalized().y, (feet - mid).normalized().x, 0)) * math.sin(u * 10 - t * 20) * 0.18
            else:
                p = pts[-1] if pts else hand
                p = V(p[:3]) if not isinstance(p, V) else p
            pts.append((p.x, p.y, p.z, 1.0))
            rad.append(1.0 - 0.4 * u)
        shapes.append((t, pts, rad))
    vfx.key_whip(frz, shapes)
    vfx.key_vis(frz, t0, t_ice + 0.12, grow=0.06)
    blocks = [((0.18, 0.1, 0.32), 0.62), ((-0.2, -0.05, 0.3), 0.6), ((0.0, 0.2, 0.62), 0.5), ((0.05, -0.22, 0.55), 0.48),
              ((-0.05, 0.0, 0.85), 0.42)]
    ice_objs = []
    tf2 = story.thaw_t
    for i, (o, s) in enumerate(blocks):
        b = vfx.obj(f"Freeze Ice {i}", vfx.box_mesh(f"freeze ice {i}", [((0, 0, 0), (s, s, s), (0, 0, 17 * i))]), ice)
        b.location = feet + V(o) - V((0, 0, 0.15))
        vfx.key_vis(b, t_ice + 0.03 * i, tf2 + 0.02, grow=0.12)
        ice_objs.append(b)
    P.emitter("freeze frost", tuple(feet + V((0, 0, 0.3))), S["ice"], start=t_ice, duration=0.15, count=30, life=0.8,
              speed=2.2, spread=1.0, gravity=3, drag=2, radius=0.5, size=0.16, size_end=0.1, seed=160)
    P.emitter("freeze mist", tuple(feet + V((0, 0, 0.3))), S["steam"], start=t_ice, duration=0.4, count=14, life=1.4,
              speed=0.8, spread=1.0, gravity=0.5, drag=2, radius=0.5, size=0.5, size_end=1.2, seed=161)
    P.emitter("thaw shards", tuple(feet + V((0, 0, 0.4))), S["icecube"], start=tf2, duration=0.05, count=26, life=1.0,
              speed=4.0, direction=(0, 0, 1), spread=0.9, gravity=16, drag=0.6, radius=0.4, size=0.16, size_end=0.12,
              seed=162, billboard=False, spin=8, ground=feet.z - 0.1)
    P.emitter("thaw drops", tuple(feet + V((0, 0, 0.4))), S["water"], start=tf2, duration=0.1, count=30, life=0.7,
              speed=3.0, spread=1.0, gravity=12, drag=1, radius=0.4, size=0.14, size_end=0.1, seed=163)


# ------------------------------------------------------------------------------------------------ azula, the text

def azula_fx(story, S, rig, world):
    ev = story.events
    t0, t1 = 53.05, 63.0
    lm = vfx.lightning_mat()
    rng = np.random.default_rng(77)
    # bolt variants: jagged chains of thin boxes around each hand, each shown on random frames
    for hand in ("arm_r", "arm_l"):
        for v in range(7):
            boxes = []
            p = V((0, 0, 0))
            dirv = V(rng.uniform(-1, 1, 3)).normalized()
            for s in range(int(rng.integers(3, 6))):
                step = (dirv + V(rng.uniform(-0.9, 0.9, 3))).normalized() * rng.uniform(0.08, 0.2)
                q = p + step
                mid = (p + q) / 2
                L_ = step.length
                rot = step.to_track_quat("Y", "Z").to_euler()
                boxes.append((tuple(mid), (0.018, L_, 0.018), tuple(math.degrees(a) for a in rot)))
                p = q
            ob = vfx.obj(f"Azula Bolt {hand} {v}", vfx.box_mesh(f"bolt {hand} {v}", boxes), lm)
            ob.parent = story.A["azula"].arm
            ob.parent_type = "BONE"
            ob.parent_bone = hand
            ob.location = (0, -0.7, 0)        # at the hand, relative to the bone tail
            ob.visible_shadow = False
            f0, f1 = int(F(t0)), int(F(t1))
            for f in range(f0, f1 + 1, 1):
                on = rng.random() < (0.22 if f < F(55.6) else 0.38)
                for ax in range(3):
                    K.key(ob, "scale", ax, f, (1.0 + rng.random() * 0.6) if on else 0.0, "CONSTANT")
            ob.scale = (0, 0, 0)
        L = vfx.point_light(f"Azula light {hand}", (0.55, 0.75, 1.0), 0.0)
        L.parent = story.A["azula"].arm
        L.parent_type = "BONE"
        L.parent_bone = hand
        L.location = (0, -0.7, 0.0)
        for f in range(int(F(t0)), int(F(t1)) + 1):
            K.key(L.data, "energy", 0, f, float(rng.uniform(80, 420) if f > F(55.6) else rng.uniform(20, 160)), "CONSTANT")
        P.emitter(f"Azula sparks {hand}", rig.sample_range("azula", hand, t0, t1), S["spark"], start=t0, duration=t1 - t0,
                  count=int(26 * (t1 - t0)), life=0.25, speed=1.6, spread=1.0, gravity=2, drag=2, radius=0.12, size=0.14,
                  size_end=0.05, seed=170 if hand == "arm_r" else 171)
    # the text behind her
    az = story.azula_pos
    gz = world.ground_z(*az)
    tm = text3d.text_material("Sub-bending Text", (0.75, 0.9, 1.0), (0.35, 0.6, 1.0), strength=6.0)
    ts = ev["sub_text"]["t"]
    rng2 = np.random.default_rng(5)

    def appear(li, frac, r):
        return ts + li * 0.35 + frac * 0.5 + r * 0.25

    text3d.build("Sub-bending Text", ["FIRST MINECRAFT ATLA MOD", "FEATURING SUB-BENDING"], (az[0], az[1] + 9.0, gz + 3.2),
                 0.0, [0.3, 0.3], tm, appear, collection=vfx.col())
    for t, v in [(ts - 0.1, 0.0), (ts, 9.0), (ts + 0.08, 2.0), (ts + 0.16, 8.0), (ts + 0.3, 5.0)]:
        K.key(tm.node_tree, 'nodes["Glow"].outputs[0].default_value', 0, F(t), v, "LINEAR")


def charge_fx(story, S, rig, world):
    """The three attacks frozen in slow motion: Zuko's fire fist, Katara's water arcs, Toph's rising rocks."""
    t0, t1 = 59.9, 62.0
    P.emitter("zuko fire fist", rig.sample_range("zuko", "arm_r", t0, t1), S["flame"], start=t0, duration=t1 - t0,
              count=160, life=0.45, speed=0.7, spread=1.0, gravity=-3, drag=3, radius=0.15, size=0.5, size_end=0.15, seed=180)
    L = vfx.point_light("fist light", (1, 0.55, 0.2), 0.0)
    for f in range(int(F(t0)), int(F(t1)) + 1, 2):
        t = anim.story_from_real((f - 1) / FPS)
        p = rig.at("zuko", "arm_r", t)
        for i in range(3):
            K.key(L, "location", i, f, p[i], "LINEAR")
    vfx.key_energy(L, [(t0, 0), (t0 + 0.2, 900), (t1, 900)])
    water = vfx.water_mat()
    for hand, side in (("arm_r", 1), ("arm_l", -1)):
        w = vfx.whip_curve(f"Katara Arc {hand}", 12, 0.1, water)
        shapes = []
        for f in range(int(F(t0)), int(F(t1)) + 1):
            t = anim.story_from_real((f - 1) / FPS)
            h = rig.at("katara", hand, t)
            b = rig.at("katara", "body", t)
            fwd = V((story.azula_pos[0], story.azula_pos[1], 5)) - b
            fwd.z = 0
            fwd.normalize()
            sv = V((-fwd.y, fwd.x, 0)) * side
            g = min(1.0, max(0.0, (t - t0) / 0.5))
            pts = []
            for j in range(12):
                u = j / 11
                p = h + fwd * (u * 1.6 * g) + sv * math.sin(u * math.pi) * 0.6 * g + V((0, 0, math.sin(u * 3 + t * 4) * 0.25 * u))
                pts.append((p.x, p.y, p.z, 1.0))
            shapes.append((t, pts, [1.0 - 0.6 * j / 11 for j in range(12)]))
        vfx.key_whip(w, shapes)
        vfx.key_vis(w, t0, t1, grow=0.2)
    rm = vfx.rock_mat("Boulder Rock", (0.66, 0.6, 0.52))
    for i in range(3):
        r = vfx.obj(f"Toph Rock {i}", vfx.box_mesh(f"toph rock {i}", vfx.boulder_boxes(0.55)), rm)

        def pos(t, i=i):
            b = rig.at("toph", "body", t)
            ang = i * 2.1
            return b + V((math.cos(ang) * 0.9, math.sin(ang) * 0.9, -0.4 + min(1.2, (t - t0) * 2.0) + 0.2 * i))
        vfx.key_path(r, t0, t1, pos, step=2, rot_fn=lambda t, i=i: (t * 2 + i, t * 1.5, i))
        vfx.key_vis(r, t0, t1, grow=0.2)


def awakening_fx(story, S, rig, world):
    """Aang's eyes open in real time: eye glows, light, wind swirling up, a burst."""
    te = story.events["eyes_open"]["real"]
    a = story.A["aang"]
    em = bpy.data.materials.new("FX Eye Glow")
    em.use_nodes = True
    nt = em.node_tree
    for n in list(nt.nodes):
        nt.nodes.remove(n)
    N, L = nt.nodes, nt.links
    t = N.new("ShaderNodeTexImage")
    t.image = bpy.data.images.load(str(vfx.MOD_TEX / "entity/avatar/eye_glow.png"), check_existing=True)
    t.interpolation = "Linear"
    e = N.new("ShaderNodeEmission")
    e.inputs["Color"].default_value = (0.55, 0.85, 1.0, 1)
    e.inputs["Strength"].default_value = 0.0
    e.name = "Emit"
    L.new(t.outputs["Color"], e.inputs["Color"])
    tr = N.new("ShaderNodeBsdfTransparent")
    ad = N.new("ShaderNodeAddShader")
    L.new(e.outputs[0], ad.inputs[0]); L.new(tr.outputs[0], ad.inputs[1])
    o = N.new("ShaderNodeOutputMaterial")
    L.new(ad.outputs[0], o.inputs["Surface"])
    em.surface_render_method = "BLENDED"
    for tt, v in [(te - 0.01, 0.0), (te + 0.06, 40.0), (te + 0.5, 14.0), (te + 2.0, 20.0)]:
        K.key(nt, 'nodes["Emit"].inputs[1].default_value', 0, F(tt, False), v, "BEZIER")
    # two quads in front of the eyes (head bone space: x right, y up from the neck, z = backwards)
    for side, x in (("r", 0.117), ("l", -0.117)):
        me = bpy.data.meshes.new(f"eye glow {side}")
        s = 0.18
        me.from_pydata([(-s, 0, -s), (s, 0, -s), (s, 0, s), (-s, 0, s)], [], [(0, 1, 2, 3)])
        uvl = me.uv_layers.new(name="UVMap")
        for i, uvv in enumerate([(0, 0), (1, 0), (1, 1), (0, 1)]):
            uvl.data[i].uv = uvv
        ob = bpy.data.objects.new(f"Aang Eye Glow {side}", me)
        vfx.col().objects.link(ob)
        ob.data.materials.append(em)
        ob.parent = a.arm
        ob.parent_type = "BONE"
        ob.parent_bone = "head"
        # eyes: 1.5 px below the face's middle, on the front face (+Y world = -Z bone)
        ob.location = (x, -0.381, -0.275)
        ob.rotation_euler = (math.radians(90), 0, 0)
        ob.visible_shadow = False
    head = rig.at("aang", "head", te, warp=False)
    Lg = vfx.point_light("Avatar light", (0.5, 0.8, 1.0), 0.0)
    Lg.location = head + V((0, 0, 0.3))
    vfx.key_energy(Lg, [(te - 0.01, 0), (te + 0.08, 3500), (te + 0.6, 1200), (te + 2.0, 1800)], warp=False)
    seat = V((*story.aang_seat, world.ground_z(*story.aang_seat)))
    air_burst("Avatar Burst", S, te + 0.05, seat + V((0, 0, 0.2)), radius=7.0, rings=3, real=True, warp=False)
    # swirl of wind rings rising around him (real time)
    wm = vfx.wind_mat("Wind Real", real=True)
    for i in range(3):
        r = vfx.ring_obj(f"Avatar Swirl {i}", wm, radius=1.0 + 0.25 * i, thick=0.08, height=0.25, n=12)
        r.location = seat + V((0, 0, 0.4 + 0.5 * i))
        r.visible_shadow = False
        for tt, s in [(te - 0.01, 0.0), (te + 0.15, 1.0), (te + 2.2, 1.15)]:
            for ax in range(3):
                K.key(r, "scale", ax, F(tt, False), s, "BEZIER")
        for k_ in range(0, 25):
            tt = te + k_ * 0.1
            K.key(r, "rotation_euler", 2, F(tt, False), (k_ * 0.1) * (5 + i) * (1 if i % 2 == 0 else -1), "LINEAR")
        r.scale = (0, 0, 0)
    # dust and pebbles lifting slowly (they live in story time, nearly frozen)
    P.emitter("avatar lift", tuple(seat), S["rock"], start=anim.story_from_real(te), duration=0.2, count=30, life=4.0,
              speed=0.6, direction=(0, 0, 1), spread=0.6, gravity=-0.4, drag=0.2, radius=2.5, size=0.12, size_end=0.1,
              seed=190, billboard=False, spin=2)
