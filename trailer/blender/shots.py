"""The camera work: one camera per shot, bound to the timeline with markers. Times here are real seconds.

Each shot is a function of real time giving the camera position, what it looks at, the focal length and (optionally)
the focus point. Impacts add a short decaying shake. The compositor grade (warm and playful, cold and tense, the blue
flash of the Avatar State, the fade out) is keyed here too.
"""
from __future__ import annotations

import math

import bpy
import numpy as np
from mathutils import Vector

import anim
from anim import F, K
from common import FPS
from story import T_HIT1, T_FB1, TEXT_Y, Z0, ride_pos

V = Vector
END = 71.0


def _rot(v, deg):
    a = math.radians(deg)
    return V((v.x * math.cos(a) - v.y * math.sin(a), v.x * math.sin(a) + v.y * math.cos(a), v.z))


def flat(v):
    return V((v.x, v.y, 0)).normalized()


class Shots:
    def __init__(self, story, rig, world, events):
        self.s = story
        self.r = rig
        self.w = world
        self.ev = events
        self.list = []
        self.shakes = []      # (real time, strength)

    def add(self, name, t0, t1, fn, lens=30, fstop=None, step=2):
        self.list.append(dict(name=name, t0=t0, t1=t1, fn=fn, lens=lens, fstop=fstop, step=step))

    def shake(self, t_story, strength):
        self.shakes.append((anim.real_from_story(t_story), strength))

    def shake_at(self, tr):
        x = y = z = 0.0
        for ts, s in self.shakes:
            d = tr - ts
            if 0 <= d < 1.2:
                a = s * math.exp(-d / 0.22)
                x += a * math.sin(d * 71.0 + ts) + a * 0.5 * math.sin(d * 113.0)
                y += a * math.sin(d * 89.0 + 1.3 * ts)
                z += a * 0.7 * math.sin(d * 97.0 + 2.1)
        return V((x, y, z))

    # ------------------------------------------------------------------------------------------- build
    def build(self, collection):
        sc = bpy.context.scene
        for sh in self.list:
            cd = bpy.data.cameras.new(sh["name"])
            cd.lens = sh["lens"]
            cd.clip_start = 0.05
            cd.clip_end = 600
            cd.sensor_width = 36
            cam = bpy.data.objects.new(sh["name"], cd)
            collection.objects.link(cam)
            cam.rotation_mode = "XYZ"
            t0, t1 = sh["t0"], sh["t1"]
            f0, f1 = int(round(1 + t0 * FPS)), int(round(1 + t1 * FPS))
            prev = None
            frames = list(range(f0 - 1, f1 + 2, 1))
            sh["cams"] = []
            for f in frames:
                tr = (f - 1) / FPS
                tt = min(max(tr, t0), t1)
                res = sh["fn"](tt)
                loc, tgt = V(res[0]), V(res[1])
                lens = res[2] if len(res) > 2 and res[2] else sh["lens"]
                focus = V(res[3]) if len(res) > 3 and res[3] is not None else tgt
                sk = self.shake_at(tr)
                loc = loc + sk * 0.6
                sh["cams"].append(tuple(loc))
                d = (tgt - loc)
                q = d.to_track_quat("-Z", "Y")
                e = q.to_euler("XYZ", prev) if prev is not None else q.to_euler("XYZ")
                e.x += sk.x * 0.25
                e.z += sk.y * 0.25
                prev = e
                for i in range(3):
                    K.key(cam, "location", i, f, loc[i], "LINEAR")
                    K.key(cam, "rotation_euler", i, f, e[i], "LINEAR")
                K.key(cd, "lens", 0, f, lens, "LINEAR")
                if sh["fstop"]:
                    K.key(cd, "dof.focus_distance", 0, f, max(0.2, (focus - loc).length), "LINEAR")
            if sh["fstop"]:
                cd.dof.use_dof = True
                cd.dof.aperture_fstop = sh["fstop"]
                cd.dof.aperture_blades = 6
            m = sc.timeline_markers.new(sh["name"], frame=f0)
            m.camera = cam
            if sh is self.list[0]:
                sc.camera = cam

    # ------------------------------------------------------------------------------------------- the shot list
    def plan(self):
        s, r, w, ev = self.s, self.r, self.w, self.ev
        R = anim.story_from_real

        def toph(t, bone="body"):
            return r.at("toph", bone, R(t))

        def who(n, t, bone="body"):
            return r.at(n, bone, R(t))

        # S1 — in the tree, looking down the path at the title
        t_txt = ev["title_smash"]["t"]
        tp, _, _ = ride_pos(t_txt)
        txt = V((tp[0], TEXT_Y, 2.35))
        self.add("S01 Tree", 0.0, 7.25, lambda t: (V((2.45, -132.25, 5.95)).lerp(V((2.25, -131.5, 5.78)), t / 7.25), txt, 26,
                                                   txt), lens=26, fstop=2.2)
        self.shake(ev["toph_pass"]["t"], 0.05)
        self.shake(t_txt, 0.03)

        # S2 — in front of her, tracking backwards, low
        def s2(t):
            p, d, h = ride_pos(t)
            fwd = V((d[0], d[1], 0)).normalized()
            side = V((-fwd.y, fwd.x, 0))
            base = V((p[0], p[1], w.ground_z(p[0], p[1])))
            tg = toph(t) + V((0, 0, 0.25))
            return base + fwd * 6.2 + side * 0.9 + V((0, 0, 1.35)), tg, 30, tg
        self.add("S02 Ride Front", 7.25, 9.6, s2, lens=30, fstop=4.0)

        # S3 — alongside, trees whipping past
        def s3(t):
            p, d, h = ride_pos(t)
            fwd = V((d[0], d[1], 0)).normalized()
            left = V((-fwd.y, fwd.x, 0))
            base = V((p[0], p[1], w.ground_z(p[0], p[1])))
            tg = toph(t) + V((0, 0, 0.1))
            return base + left * 2.3 + fwd * 4.2 + V((0, 0, 1.75)), tg, 24, tg
        self.add("S03 Ride Side", 9.6, 11.9, s3, lens=24, fstop=4.0)

        # S4 — behind her as she bursts out into the clearing
        def s4(t):
            p, d, h = ride_pos(t)
            fwd = V((d[0], d[1], 0)).normalized()
            base = V((p[0], p[1], w.ground_z(p[0], p[1])))
            return base - fwd * 4.3 + V((0, 0, 2.35)), base + fwd * 12 + V((0, 0, 1.5)), 22
        self.add("S04 Ride Behind", 11.9, 13.4, s4, lens=22)

        # S5 — over Zuko's shoulder: the fireball
        tp_hit, _, _ = ride_pos(T_HIT1)
        zv = V((*Z0, w.ground_z(*Z0)))
        to_t = flat(V((tp_hit[0], tp_hit[1], 0)) - zv)
        right = V((to_t.y, -to_t.x, 0))
        self.add("S05 Zuko Fires", 13.4, 14.2,
                 lambda t: (zv - to_t * 3.4 + right * 1.35 + V((0, 0, 2.15)), toph(t) + V((0, 0, 0.3)), 34), lens=34)

        # S6 — the hit, from the side
        hitp = V((tp_hit[0], tp_hit[1], w.ground_z(*tp_hit)))
        _, dh, _ = ride_pos(T_HIT1)
        fwd = V((dh[0], dh[1], 0)).normalized()
        left = V((-fwd.y, fwd.x, 0))
        cam6 = hitp + left * 6.8 - fwd * 1.8 + V((0, 0, 2.1))
        self.add("S06 Toph Hit", 14.2, 15.9, lambda t: (cam6, hitp.lerp(toph(t), 0.65) + V((0, 0, 0.5)), 28), lens=28)
        self.shake(T_HIT1, 0.09)

        # S7 — she gets up, stomps a boulder out of the ground, punches it away
        rest = V((*s.toph_rest, w.ground_z(*s.toph_rest)))
        to_z = flat(zv - rest)
        cam7 = rest + _rot(to_z, -52) * 4.6 + V((0, 0, 1.3))
        b1 = V(s.boulder1["p_ground"])

        def s7(t):
            k = anim.ease(min(1.0, max(0.0, (t - 17.0) / 0.7)))
            tg = (toph(t) + V((0, 0, 0.15))).lerp(b1 + V((0, 0, 1.0)) * 0.5 + toph(t) * 0.5, k * 0.6)
            return cam7, tg, 30, toph(t)
        self.add("S07 Toph Boulder", 15.9, 18.15, s7, lens=30, fstop=3.5)
        self.shake(17.1, 0.05)

        # S8 — the boulder whooshes past Zuko's head
        hover = b1 + V((0, 0, 1.55))
        to_z2 = (zv + V((0, 0, 1.75)) - hover)
        side = V((-to_z2.y, to_z2.x, 0)).normalized()
        cam8 = zv + side * 3.1 - flat(to_z2) * 0.4 + V((0, 0, 1.25))
        crash = ev.get("boulder1_crash", {}).get("pos", tuple(zv + flat(to_z2) * 9))

        def s8(t):
            k = anim.ease(min(1.0, max(0.0, (t - 18.75) / 0.55)))
            tg = (who("zuko", t, "head")).lerp(V(crash) + V((0, 0, 0.8)), k * 0.75)
            return cam8, tg, 26
        self.add("S08 Near Miss", 18.15, 19.9, s8, lens=26)
        self.shake(18.7, 0.07)
        self.shake(ev.get("boulder1_crash", {}).get("t", 19.3), 0.04)

        # S9 — wide: Katara runs in and splashes Zuko
        self.add("S09 Katara Arrives", 19.9, 21.5,
                 lambda t: (V((-4.0, 1.6, 2.2)), V((1.6, 12.0, 1.2)).lerp(V((3.2, 12.0, 1.2)), (t - 19.9) / 1.6), 26), lens=26)

        # S10 — over Katara's shoulder, then close on Zuko's flame guard
        kp1 = V((*s.KAT_POS1, w.ground_z(*s.KAT_POS1)))
        zp2 = V((*s.zuko_pos2, 0))
        to_zk = flat(zp2 - kp1)
        leftk = V((-to_zk.y, to_zk.x, 0))
        self.add("S10 Over Katara", 21.5, 23.0,
                 lambda t: (who("katara", t) * 0.0 + kp1 - to_zk * 2.3 + leftk * 0.8 + V((0, 0, 1.85)), who("zuko", t) + V((0, 0, 0.2)), 34),
                 lens=34)
        zp3 = V((*s.zuko_pos3, w.ground_z(*s.zuko_pos3)))
        cam10b = zp3 + _rot(to_zk, 70) * 3.4 + V((0, 0, 1.4))
        self.add("S11 Flame Guard", 23.0, 24.2, lambda t: (cam10b, who("zuko", t) + V((0, 0, 0.3)), 40, who("zuko", t)),
                 lens=40, fstop=2.8)
        for l in s.whip_lashes[1:]:
            self.shake(l["t"] + 0.22, 0.02)

        # S12 — Toph slides in between, the dust veil
        self.add("S12 Dust Veil", 24.2, 26.0,
                 lambda t: (V((3.1, 3.2, 1.05)).lerp(V((3.1, 1.6, 1.3)), (t - 24.2) / 1.8), V((3.0, 11.6, 1.25)), 24), lens=24)
        self.shake(ev["toph_dust"]["t"], 0.06)

        # S13 — high above: a quiet sea of dust, then the blast
        self.add("S13 Overhead", 26.0, 29.6,
                 lambda t: (V((3.0, 7.4, 46.0)).lerp(V((3.0, 7.9, 40.0)), anim.ease((t - 26.0) / 3.6)), V((3.0, 9.6, 0.0)), 32), lens=32)

        # S14 — Aang in the middle, hero angle
        ac = V((*s.AANG_C, w.ground_z(*s.AANG_C)))
        zab = V((*s.zuko_after_blast, 0))
        base_dir = flat(zab - ac)

        def s14(t):
            u = (t - 29.6) / 1.7
            d = _rot(base_dir, -150 + 45 * anim.ease(u))
            return ac + d * 3.3 + V((0, 0, 0.55)), who("aang", t) + V((0, 0, 0.35)), 22
        self.add("S14 Aang", 29.6, 31.3, s14, lens=22)
        self.shake(s.T_AIR, 0.08)

        # S15 — Zuko vs Aang, in profile
        mid = (ac + zab) / 2
        perp = V((-base_dir.y, base_dir.x, 0))
        if perp.y > 0:
            perp = -perp
        self.add("S15 Fire vs Air", 31.3, 33.65, lambda t: (mid + perp * 7.2 + V((0, 0, 1.6)), mid + V((0, 0, 1.0)), 30), lens=30)

        # S16 — the air jump over Zuko
        land = V((*s.aang_land, 0))
        jd = flat(land - ac)
        cam16 = ac + perp * 3.4 - jd * 1.8 + V((0, 0, 0.5))
        self.add("S16 Air Jump", 33.65, 35.3, lambda t: (cam16, who("aang", t) + V((0, 0, 0.3)), 22), lens=22)

        # S17/S18 — fly over to Katara vs Toph, then their exchange in profile
        kp = V((*s.katara_after_blast, w.ground_z(*s.katara_after_blast)))
        tpp = V((*s.toph_after_blast, w.ground_z(*s.toph_after_blast)))
        mid2 = (kp + tpp) / 2
        kt = flat(kp - tpp)
        perp2 = V((-kt.y, kt.x, 0))
        if perp2.y > 0:
            perp2 = -perp2
        sidek = V((-kt.y, kt.x, 0))
        cam18 = kp + kt * 3.0 + sidek * 1.3 + V((0, 0, 2.1))

        def s17(t):
            u = anim.ease((t - 35.3) / 1.3)
            a = cam16 + V((0, 0, 0.3))
            b = cam18
            p = a.lerp(b, u) + V((0, 0, 3.0 * math.sin(math.pi * u)))
            tg = (who("aang", t) + V((0, 0, 0.3))).lerp(mid2 + V((0, 0, 1.1)), anim.ease(min(1.0, u * 1.3)))
            return p, tg, 26
        self.add("S17 Fly Over", 35.3, 36.6, s17, lens=26)
        self.add("S18 Ice vs Stone", 36.6, 38.9, lambda t: (cam18, tpp + V((0, 0, 1.2)), 30), lens=30)
        for ts in s.spike_times:
            self.shake(ts + 0.18, 0.015)

        # S19 — behind Toph: the wall sinks, the boulder rises and flies
        rightt = V((kt.y, -kt.x, 0))
        self.add("S19 Behind Toph", 38.9, 40.0,
                 lambda t: (tpp - kt * 3.6 + rightt * 1.35 + V((0, 0, 1.95)), kp + V((0, 0, 1.0)), 30), lens=30)

        # S20 — Katara dives
        cam20 = kp + _rot(-kt, -62) * 3.6 + V((0, 0, 0.8))
        self.add("S20 Katara Dodge", 40.0, 41.4, lambda t: (cam20, who("katara", t) + V((0, 0, 0.1)), 26), lens=26)
        self.shake(ev.get("boulder2_crash", {}).get("t", 40.7), 0.05)

        # S21 — the freeze, low at Toph's feet, tilting up to her sulking
        kd = V((*s.kat_dodge, 0))
        tf = flat(kd - tpp)
        cam21 = tpp + _rot(tf, 38) * 2.3 + V((0, 0, 0.45))

        def s21(t):
            k = anim.ease(min(1.0, max(0.0, (t - 42.0) / 0.9)))
            tg = (tpp + V((0, 0, 0.35))).lerp(toph(t) + V((0, 0, 0.3)), k)
            return cam21 + V((0, 0, 0.5 * k)), tg, 30
        self.add("S21 Freeze", 41.4, 43.25, s21, lens=30)

        # S22 — Aang winds up, Zuko is faster
        zk = V((*s.zuko_kick["pos"], 0))
        dza = flat(land - zk)
        perp3 = V((-dza.y, dza.x, 0))
        if perp3.y > 0:
            perp3 = -perp3
        mid3 = (zk + land) / 2
        self.add("S22 Sweep Kick", 43.25, 44.65, lambda t: (mid3 + perp3 * 5.0 + V((0, 0, 0.7)), mid3 + V((0, 0, 0.8)), 28), lens=28)
        self.shake(s.zuko_kick["t"], 0.04)
        self.shake(ev["aang_fall"]["t"], 0.06)

        # S23 — from the ground: Zuko over Aang, offering a hand
        af = V((*s.aang_fallen, w.ground_z(*s.aang_fallen)))
        dz_a = flat(af - zk)
        self.add("S23 Hand", 44.65, 46.4,
                 lambda t: (af + dz_a * 1.3 + perp3 * 0.5 + V((0, 0, 0.5)), who("zuko", t, "head"), 26), lens=26)

        # S24/S25 — everybody up, together, happy
        self.add("S24 Help Up", 46.4, 48.4, lambda t: (V((-5.0, -2.0, 2.8)), V((3.5, 8.5, 0.9)), 22), lens=22)
        self.add("S25 Together", 48.4, 51.6,
                 lambda t: (V((3.4, 2.4, 1.5)).lerp(V((3.4, 3.4, 1.45)), (t - 48.4) / 3.2), V((3.4, 8.3, 1.15)), 30), lens=30)

        # S26 — Toph: hush
        C = V((3.4, 8.0, 0))
        tsp = V((*s.group_spots["toph"], w.ground_z(*s.group_spots["toph"])))
        front = flat(C - tsp)
        self.add("S26 Toph Hush", 51.6, 52.9,
                 lambda t: (tsp + front * 1.95 + V((0, 0, 1.55)), toph(t, "head"), 50, toph(t, "head")), lens=50, fstop=2.0)
        rt = V((front.y, -front.x, 0))
        self.add("S27 They Freeze", 52.9, 54.0,
                 lambda t: (tsp - front * 1.9 + rt * 0.55 + V((0, 0, 1.6)), C + front * 1.0 + V((0, 0, 0.9)), 35), lens=35)

        # S28 — she points; focus racks from her hand to the ridge
        AZ = V((*s.azula_pos, w.ground_z(*s.azula_pos)))
        dz_ = flat(AZ - tsp)
        rt2 = V((dz_.y, -dz_.x, 0))
        cam28 = tsp - dz_ * 2.3 + rt2 * 1.15 + V((0, 0, 1.9))

        def s28(t):
            k = anim.ease(min(1.0, max(0.0, (t - 54.5) / 0.9)))
            focus = who("toph", t, "arm_r").lerp(AZ + V((0, 0, 1.5)), k)
            return cam28, AZ + V((0, 0, 1.2)), 50, focus
        self.add("S28 Point", 54.0, 55.7, s28, lens=50, fstop=2.0)

        # S29 — Azula, lightning on her fingers, the words behind her
        da = flat(C - AZ)

        def s29(t):
            u = (t - 55.7) / 3.1
            return AZ + da * (8.6 - 1.6 * anim.ease(u)) + V((0, 0, 0.35)), AZ + V((0, 0, 2.4)), 30
        self.add("S29 Azula", 55.7, 58.8, s29, lens=30)

        # S30 — the charge; slow motion while they leap
        def s30(t):
            u = anim.ease((t - 58.8) / 1.4)
            return V((3.6, 3.2, 1.25)).lerp(V((3.6, 9.0, 1.5)), u), AZ + V((0, 0, 1.0)), 24
        self.add("S30 Charge", 58.8, 60.2, s30, lens=24)
        p_mid = (who("zuko", 60.2) + who("katara", 60.2) + who("toph", 60.2)) / 3
        dr = flat(AZ - p_mid)
        pr = V((dr.y, -dr.x, 0))

        def s31(t):
            u = (t - 60.2) / 2.4
            tg = (who("zuko", t) + who("katara", t) + who("toph", t)) / 3 + V((0, 0, 0.3))
            return p_mid + pr * (5.6 - 0.6 * u) - dr * (1.2 - 0.9 * u) + V((0, 0, 1.4)), tg, 30
        self.add("S31 Slow Motion", 60.2, 62.6, s31, lens=30)

        # S32 — Aang. Eyes closed... and open.
        te = ev["eyes_open"]["real"]
        seat = V((*s.aang_seat, w.ground_z(*s.aang_seat)))
        fa = flat(AZ - seat)

        def s32(t):
            hd = r.at("aang", "head", t, warp=False)
            u = anim.ease(min(1.0, (t - 62.6) / (te - 0.1 - 62.6)))
            dist = 2.7 - 1.45 * u - 0.08 * max(0.0, t - te)
            p = hd + fa * dist + V((0, 0, 0.05 - 0.25 * (1 - u)))
            return p, hd + V((0, 0, -0.02)), 45, hd
        self.add("S32 Avatar", 62.6, END, s32, lens=45, fstop=2.0)
        self.shakes.append((te + 0.02, 0.025))

    # ------------------------------------------------------------------------------------------- the grade
    def grade(self, scene, te):
        ng = scene.compositing_node_group
        tint = ng.nodes["Tint"]
        sat = ng.nodes["Saturation"]
        vig = ng.nodes["VignetteStrength"]
        fade = ng.nodes["Fade"]
        bloom = ng.nodes["Bloom"]

        def key(t, col, s, v, b=None):
            f = 1 + t * FPS
            for i, c in enumerate(col):
                K.key(ng, 'nodes["Tint"].inputs[7].default_value', i, f, c, "BEZIER")
            K.key(ng, 'nodes["Saturation"].inputs[2].default_value', 0, f, s, "BEZIER")
            K.key(ng, 'nodes["VignetteStrength"].inputs[1].default_value', 0, f, v, "BEZIER")
            if b is not None:
                K.key(ng, 'nodes["Bloom"].inputs["Strength"].default_value', 0, f, b, "BEZIER")
        warm = (1.05, 1.0, 0.92, 1)
        play = (1.03, 1.0, 0.95, 1)
        happy = (1.07, 1.01, 0.9, 1)
        tense = (0.86, 0.92, 1.0, 1)
        cold = (0.8, 0.88, 1.0, 1)
        key(0.0, warm, 1.12, 0.55, 0.5)
        key(13.3, warm, 1.12, 0.5)
        key(13.6, play, 1.08, 0.5)
        key(26.0, play, 1.02, 0.6)
        key(29.4, play, 1.08, 0.5)
        key(48.2, play, 1.1, 0.5)
        key(48.9, happy, 1.16, 0.45)
        key(51.45, happy, 1.16, 0.45, 0.5)
        key(51.75, tense, 0.82, 0.75)
        key(55.6, tense, 0.8, 0.8)
        key(56.0, cold, 0.76, 0.85, 0.6)
        key(60.1, cold, 0.76, 0.85)
        key(60.6, (0.82, 0.88, 1.0, 1), 0.55, 0.9)
        key(62.55, (0.82, 0.88, 1.0, 1), 0.55, 0.9)
        key(62.65, (0.78, 0.84, 0.95, 1), 0.62, 0.95, 0.6)
        key(te - 0.05, (0.78, 0.84, 0.95, 1), 0.62, 0.95, 0.6)
        key(te + 0.08, (1.04, 1.1, 1.2, 1), 1.0, 0.7, 0.95)
        key(te + 1.0, (0.92, 0.98, 1.08, 1), 0.92, 0.85, 0.75)
        # flash to white, then black
        for t, v, col in [(0, 0.0, (1, 1, 1, 1)), (te + 1.75, 0.0, (1, 1, 1, 1)), (te + 2.15, 1.0, (1, 1, 1, 1))]:
            K.key(ng, 'nodes["Fade"].inputs[0].default_value', 0, 1 + t * FPS, v, "BEZIER")
            for i in range(4):
                K.key(ng, 'nodes["Fade"].inputs[7].default_value', i, 1 + t * FPS, col[i], "CONSTANT")
        tb = te + 2.25
        for i, c in enumerate((0, 0, 0, 1)):
            K.key(ng, 'nodes["Fade"].inputs[7].default_value', i, 1 + tb * FPS, c, "CONSTANT")
        # a tiny breath of white on the title smash and the hit
        for t in (anim.real_from_story(self.ev["title_smash"]["t"]), T_HIT1):
            K.key(ng, 'nodes["Fade"].inputs[0].default_value', 0, 1 + (t - 0.02) * FPS, 0.0, "LINEAR")
            K.key(ng, 'nodes["Fade"].inputs[0].default_value', 0, 1 + (t + 0.04) * FPS, 0.12, "LINEAR")
            K.key(ng, 'nodes["Fade"].inputs[0].default_value', 0, 1 + (t + 0.2) * FPS, 0.0, "BEZIER")
