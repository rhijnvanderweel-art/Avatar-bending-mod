"""The trailer, beat by beat: who stands where, what they do and when (story seconds).

ACT 1  forest: the quiet path and the title; Toph surfs her Earth Wave past the camera and through the title.
ACT 2  clearing: Zuko's fireball, Toph's boulder, Katara's water whip combo, Toph's Dust Veil, Aang's air blast,
       Zuko vs Aang, Katara vs Toph (ice spikes, stone wall, boulder, deep freeze), Zuko's sweep kick.
ACT 3  happy: everybody up again, celebrating.
ACT 4  tense: Toph feels something; Azula on the ridge with lightning; the charge, slow motion; Aang's eyes open.
"""
from __future__ import annotations

import math

import bpy
import numpy as np
from mathutils import Vector

import anim
import particles as P
import vfx
from anim import F, K, Actor, heading_to
from common import FPS, PATH_LINE, RIDGE_C

V = Vector

# ------------------------------------------------------------------------------------------------ key places

Z0 = (6.6, 11.2)          # Zuko waits here
TOPH_SPEED = 15.0

T_PASS = 5.4              # Toph passes under the camera tree
CAM_Y = -132.0
T_HIT1 = 14.3             # Zuko's fireball hits Toph
T_FB1 = 13.5

TEXT_Y = -114.0


def build_ride():
    """Toph's ride: arc-length parameterised path and speed profile → s(t)."""
    pts = [p for p in PATH_LINE if p[1] <= -6.0] + [(1.6, -2.0), (1.8, 4.0)]
    P_ = np.array(pts, float)
    seg = np.hypot(*(P_[1:] - P_[:-1]).T)
    cum = np.concatenate([[0], np.cumsum(seg)])

    def at(s):
        i = int(np.clip(np.searchsorted(cum, s, side="right") - 1, 0, len(seg) - 1))
        u = (s - cum[i]) / seg[i]
        p = P_[i] + (P_[i + 1] - P_[i]) * u
        d = (P_[i + 1] - P_[i]) / seg[i]
        return p, d

    # find arc length at the camera
    ss = np.linspace(0, cum[-1], 4000)
    ys = np.array([at(s)[0][1] for s in ss])
    s_cam = ss[np.argmin(abs(ys - CAM_Y))]
    s_clear = ss[np.argmin(abs(ys - (-22.0)))]

    # speed: 15 m/s, easing to 9 m/s through the clearing entrance
    def speed(t):
        return TOPH_SPEED

    ts = np.arange(0.0, 16.0, 1 / 240)
    s = np.zeros_like(ts)
    # integrate from T_PASS backwards and forwards
    i0 = np.argmin(abs(ts - T_PASS))
    s[i0] = s_cam
    for i in range(i0 + 1, len(ts)):
        v = TOPH_SPEED if s[i - 1] < s_clear else max(8.5, TOPH_SPEED - (s[i - 1] - s_clear) * 0.55)
        s[i] = s[i - 1] + v / 240
    for i in range(i0 - 1, -1, -1):
        s[i] = s[i + 1] - TOPH_SPEED / 240

    def s_of_t(t):
        return float(np.interp(t, ts, s))

    def ride(t):
        p, d = at(s_of_t(t))
        return p, d

    return ride


RIDE = build_ride()


def ride_pos(t):
    p, d = RIDE(t)
    return p, d, math.degrees(math.atan2(d[1], d[0])) - 90


# ------------------------------------------------------------------------------------------------ poses

def P_(**kw):
    return kw


STANCE_EARTH = P_(leg_r=(22, 0, 6), leg_l=(-20, 0, -6), hips_loc=(0, -0.08, 0), body=(-6, 12, 0),
                  arm_r=(38, 0, 14), arm_l=(48, 0, -12), head=(4, -12, 0))
SURF = P_(leg_r=(26, 0, 10), leg_l=(-22, 0, -8), hips_loc=(0, -0.1, 0), body=(-16, 30, 0),
          arm_r=(-12, 0, 58), arm_l=(34, 0, -52), head=(12, -30, 0))
SURF_LOW = P_(leg_r=(34, 0, 12), leg_l=(-30, 0, -10), hips_loc=(0, -0.16, 0), body=(-28, 32, 0),
              arm_r=(-20, 0, 70), arm_l=(40, 0, -62), head=(24, -32, 0))
FIRE_STANCE = P_(leg_r=(-22, 0, 5), leg_l=(26, 0, -5), hips_loc=(0, -0.08, 0), body=(-8, -18, 0),
                 arm_r=(55, 0, 22), arm_l=(82, 0, -6), head=(0, 18, 0))
FLAME_GUARD = P_(leg_r=(-26, 0, 6), leg_l=(24, 0, -6), hips_loc=(0, -0.1, 0), body=(-12, 0, 0),
                 arm_r=(88, 32, -28), arm_l=(88, -32, 28), head=(-8, 0, 0))
WATER_STANCE = P_(leg_r=(16, 0, 6), leg_l=(-18, 0, -6), hips_loc=(0, -0.06, 0), body=(-4, 10, 0),
                  arm_r=(42, 0, 34), arm_l=(64, 0, -36), head=(0, -8, 0))
AIR_STANCE = P_(leg_r=(14, 0, 5), leg_l=(-14, 0, -5), hips_loc=(0, -0.05, 0), body=(-4, 0, 0),
                arm_r=(48, 0, 38), arm_l=(48, 0, -38), head=(2, 0, 0))
CROUCH = P_(leg_r=(16, 0, 3), leg_l=(-12, 0, -3), hips_loc=(0, -0.2, 0), body=(-30, 0, 0),
            arm_r=(14, 0, 6), arm_l=(14, 0, -6), head=(26, 0, 0))
STOMP_BURST = P_(leg_r=(48, 0, 22), leg_l=(-34, 0, -22), hips_loc=(0, -0.3, 0), body=(-26, 0, 0),
                 arm_r=(-8, 0, 80), arm_l=(-8, 0, -80), head=(16, 0, 0))
ARMS_UP = P_(arm_r=(172, 0, 14), arm_l=(172, 0, -14), head=(18, 0, 0), body=(4, 0, 0))
MEDITATE = P_(leg_r=(86, 34, -6), leg_l=(86, -34, 6), hips_loc=(0, -0.62, 0), body=(0, 0, 0),
              arm_r=(34, 12, 16), arm_l=(34, -12, -16), head=(-4, 0, 0))
LIGHTNING = P_(leg_r=(-18, 0, 6), leg_l=(22, 0, -6), hips_loc=(0, -0.06, 0), body=(-4, -20, 0),
               arm_r=(84, 14, 2), arm_l=(70, -50, -26), head=(-6, 16, 0))
IDLE = P_()


def merge(*ps):
    d = {}
    for p in ps:
        d.update(p)
    return d


# ------------------------------------------------------------------------------------------------ the beats

class Story:
    def __init__(self, world, chars):
        self.w = world
        self.c = chars
        g = world.ground_z
        self.A = {n: Actor(ch, g) for n, ch in chars.items()}
        self.events = {}        # named story times for the sound design / effects
        self.toph_rest = None

    def ev(self, name, t, **info):
        self.events[name] = dict(t=t, **info)
        return t

    # ---------------------------------------------------------------------------------- toph ride
    def toph_ride(self):
        a = self.A["toph"]
        t_end = T_HIT1
        for k, t in enumerate(np.arange(0.0, t_end + 1e-6, 2 / FPS)):
            p, d, h = ride_pos(t)
            a.place(t, p[0], p[1], h, dz=1.05, interp="LINEAR")
        # riding poses (eager, leaning in)
        a.full(0.0, SURF)
        a.full(5.6, SURF_LOW)
        a.full(6.6, SURF)
        a.full(7.6, merge(SURF, dict(head=(16, -22, 0))))
        a.full(8.6, SURF_LOW)
        a.full(9.8, SURF)
        # excited fist pump in the side shot
        a.full(10.5, merge(SURF, dict(arm_r=(150, 0, 30), head=(20, -20, 0))))
        a.full(10.75, merge(SURF, dict(arm_r=(172, 0, 18), head=(24, -18, 0))))
        a.full(11.0, merge(SURF, dict(arm_r=(150, 0, 30))))
        a.full(11.4, SURF)
        a.full(12.4, SURF_LOW)
        a.full(13.2, merge(SURF, dict(body=(-8, 20, 0), head=(6, -20, 0))))
        a.full(14.05, merge(SURF, dict(body=(-6, 18, 0), head=(4, -14, 0))))
        self.ev("toph_rumble", 4.4)
        self.ev("toph_pass", T_PASS)

        def root_fn(t):
            p, d, h = ride_pos(t)
            z = self.w.ground_z(p[0], p[1])
            return p[0], p[1], z, math.radians(h)
        return root_fn

    # ---------------------------------------------------------------------------------- toph hit & boulder
    def toph_fight1(self):
        a = self.A["toph"]
        p, d, h = ride_pos(T_HIT1)
        hit = V((p[0], p[1], 0))
        away = (hit - V((*Z0, 0))).normalized()
        land = hit + away * 3.0
        rest = hit + away * 3.6
        self.toph_rest = (rest.x, rest.y)
        face_z = heading_to((rest.x, rest.y), Z0)
        g = self.w.ground_z
        # knocked off the wave: arcs back, tumbling onto her back
        n = 10
        for k in range(n + 1):
            u = k / n
            t = T_HIT1 + 0.5 * u
            pos = hit.lerp(land, u)
            z = g(pos.x, pos.y) + 1.05 * (1 - u) + 1.2 * 4 * u * (1 - u) * 0.6
            a.place_xyz(t, pos.x, pos.y, z, h, interp="LINEAR")
            anim.K.key(a.arm, "rotation_euler", 0, F(t), math.radians(-95 * anim.ease(u)), "LINEAR")
        a.full(T_HIT1, merge(SURF, dict(arm_r=(60, 0, 80), arm_l=(60, 0, -80), head=(30, 0, 0))))
        a.full(T_HIT1 + 0.25, merge(IDLE, dict(arm_r=(150, 0, 40), arm_l=(150, 0, -40), leg_r=(40, 0, 0), leg_l=(20, 0, 0))))
        a.full(T_HIT1 + 0.55, merge(IDLE, dict(arm_r=(160, 0, 30), arm_l=(160, 0, -30), leg_r=(10, 0, 0), leg_l=(-5, 0, 0))))
        # slide a little and lie there
        a.place_xyz(T_HIT1 + 0.8, rest.x, rest.y, g(rest.x, rest.y), h, interp="BEZIER")
        anim.K.key(a.arm, "rotation_euler", 0, F(T_HIT1 + 0.8), math.radians(-95), "BEZIER")
        a.place_xyz(15.55, rest.x, rest.y, g(rest.x, rest.y), h)
        anim.K.key(a.arm, "rotation_euler", 0, F(15.55), math.radians(-95), "BEZIER")
        a.full(15.4, merge(IDLE, dict(arm_r=(165, 0, 25), arm_l=(165, 0, -25), head=(-20, 10, 0))))
        # kip up: springs back to her feet, turning to face Zuko
        a.full(15.75, merge(IDLE, dict(arm_r=(190, 0, 10), arm_l=(190, 0, -10), leg_r=(70, 0, 0), leg_l=(70, 0, 0), head=(-30, 0, 0))))
        a.place_xyz(15.95, rest.x, rest.y, g(rest.x, rest.y) + 0.55, h + 0.5 * (face_z - h))
        anim.K.key(a.arm, "rotation_euler", 0, F(15.95), math.radians(-25), "BEZIER")
        a.place(16.3, rest.x, rest.y, face_z)
        anim.K.key(a.arm, "rotation_euler", 0, F(16.3), 0.0, "BEZIER")
        a.full(16.25, merge(STANCE_EARTH, dict(hips_loc=(0, -0.16, 0))))
        # shakes it off: head shake, brushes her arm
        a.full(16.45, merge(STANCE_EARTH, dict(head=(-6, -20, 0))))
        a.full(16.6, merge(STANCE_EARTH, dict(head=(-6, 18, 0))))
        a.full(16.75, merge(STANCE_EARTH, dict(head=(-4, -10, 0), arm_l=(70, 0, 30))))
        a.full(16.9, merge(STANCE_EARTH, dict(head=(0, 0, 0))))
        self.ev("toph_hit", T_HIT1)
        self.ev("toph_land", T_HIT1 + 0.5)
        self.ev("toph_kipup", 15.75)
        # stomp → boulder
        T_STOMP = 17.1
        a.full(16.95, merge(STANCE_EARTH, dict(leg_r=(72, 0, 8), body=(-2, 8, 0), arm_r=(80, 0, 40), arm_l=(80, 0, -40), hips_loc=(0, 0.0, 0))))
        a.full(T_STOMP, merge(STANCE_EARTH, dict(leg_r=(18, 0, 8), body=(-12, 6, 0), arm_r=(20, 0, 30), arm_l=(20, 0, -30), hips_loc=(0, -0.14, 0))))
        a.full(17.55, STANCE_EARTH)
        a.full(17.75, merge(STANCE_EARTH, dict(arm_r=(70, -30, 50), body=(-4, -14, 0), head=(0, 14, 0))))   # wind up
        T_PUNCH = 17.92
        a.full(T_PUNCH, merge(STANCE_EARTH, dict(arm_r=(92, 6, -2), arm_l=(30, 0, -24), body=(-12, 28, 0), head=(0, -20, 0),
                                                leg_r=(30, 0, 6), leg_l=(-26, 0, -6))))
        a.full(18.4, merge(STANCE_EARTH, dict(arm_r=(88, 4, 0), body=(-10, 24, 0), head=(0, -16, 0))))
        a.full(18.9, STANCE_EARTH)
        bp = V((rest.x, rest.y, 0)) + (V((*Z0, 0)) - V((rest.x, rest.y, 0))).normalized() * 1.5
        self.boulder1 = dict(t_rise=T_STOMP + 0.05, p_ground=(bp.x, bp.y, g(bp.x, bp.y)), t_throw=T_PUNCH + 0.04)
        self.ev("toph_stomp1", T_STOMP)
        self.ev("boulder1_throw", T_PUNCH + 0.04)
        # laughs at the splash
        a.full(20.7, STANCE_EARTH)
        a.full(20.85, merge(STANCE_EARTH, dict(body=(10, 0, 0), head=(20, 0, 0), arm_r=(20, 0, 10), arm_l=(20, 0, -10))))
        a.full(21.0, merge(STANCE_EARTH, dict(body=(-6, 0, 0), head=(4, 0, 0))))
        a.full(21.15, merge(STANCE_EARTH, dict(body=(10, 0, 0), head=(20, 0, 0))))
        a.full(21.35, STANCE_EARTH)

    # ---------------------------------------------------------------------------------- zuko
    def zuko_fight1(self):
        a = self.A["zuko"]
        tp, _, _ = ride_pos(T_FB1 + 0.8)
        face = heading_to(Z0, (tp[0], tp[1]))
        a.place(0.0, Z0[0], Z0[1], face)
        a.place(12.6, Z0[0], Z0[1], face)
        a.full(0.0, FIRE_STANCE)
        a.full(12.8, FIRE_STANCE)
        # fireball punch (right)
        a.full(13.25, merge(FIRE_STANCE, dict(arm_r=(40, -40, 40), body=(-4, -30, 0))))
        a.full(T_FB1, merge(FIRE_STANCE, dict(arm_r=(94, 4, -2), arm_l=(20, 0, -20), body=(-12, 24, 0), head=(0, -18, 0),
                                              leg_r=(-30, 0, 5), leg_l=(32, 0, -5))))
        a.full(13.9, merge(FIRE_STANCE, dict(arm_r=(90, 4, 0), body=(-10, 20, 0), head=(0, -14, 0))))
        a.full(14.6, FIRE_STANCE)
        self.ev("zuko_fireball1", T_FB1)
        # taunts a little (arms crossed), then the boulder comes
        a.full(15.4, merge(FIRE_STANCE, dict(arm_r=(78, 40, -30), arm_l=(78, -40, 30), body=(4, 0, 0), head=(6, 0, 0), hips_loc=(0, 0, 0))))
        a.full(17.6, merge(FIRE_STANCE, dict(arm_r=(78, 40, -30), arm_l=(78, -40, 30), body=(4, 0, 0), head=(6, 0, 0), hips_loc=(0, 0, 0))))
        a.full(18.05, FIRE_STANCE)
        # dodge: leans back and to the side as it whooshes past
        T_MISS = 18.7
        a.full(T_MISS - 0.18, merge(FIRE_STANCE, dict(body=(22, -10, -18), head=(30, 0, -10), arm_r=(40, 0, 60), arm_l=(60, 0, -40), hips_loc=(0, -0.12, 0))))
        a.full(T_MISS + 0.15, merge(FIRE_STANCE, dict(body=(26, -14, -24), head=(26, 30, -10), arm_r=(30, 0, 70), arm_l=(50, 0, -50), hips_loc=(0, -0.16, 0))))
        a.full(19.3, merge(FIRE_STANCE, dict(head=(0, 120, 0), body=(0, 30, 0))))   # looks back at the crash
        a.full(20.1, merge(FIRE_STANCE, dict(head=(0, 90, 0), body=(0, 26, 0))))
        self.ev("boulder1_miss", T_MISS)
        # splash! from the west (Katara)
        T_SPLASH = 20.62
        kat = self.KAT_POS1
        a.place(T_SPLASH, Z0[0], Z0[1], face)
        hz = heading_to(Z0, kat)
        pushed = (Z0[0] + 0.6, Z0[1] - 0.15)
        a.place(T_SPLASH + 0.35, pushed[0], pushed[1], face + 25)
        a.full(T_SPLASH, merge(FIRE_STANCE, dict(head=(0, 60, 0), body=(0, 20, 0))))
        a.full(T_SPLASH + 0.12, merge(FIRE_STANCE, dict(head=(-20, -30, 20), body=(-20, -30, 20), arm_r=(80, 0, 80), arm_l=(80, 0, -60), hips_loc=(0, -0.12, 0))))
        a.full(T_SPLASH + 0.5, merge(FIRE_STANCE, dict(head=(-10, -10, 0), body=(-10, -10, 0))))
        a.place(21.3, pushed[0], pushed[1], heading_to(pushed, kat))
        a.full(21.3, FLAME_GUARD)
        self.zuko_pos2 = pushed
        self.ev("whip_splash", T_SPLASH)

    def zuko_blocks(self, hits):
        a = self.A["zuko"]
        pos = self.zuko_pos2
        kat = self.KAT_POS1
        for i, th in enumerate(hits):
            back = V((pos[0] - kat[0], pos[1] - kat[1], 0)).normalized() * 0.28
            a.full(th - 0.12, merge(FLAME_GUARD, dict(arm_r=(95, 20, -10), arm_l=(95, -20, 10))))
            a.full(th + 0.02, merge(FLAME_GUARD, dict(body=(-4, 0, 0), hips_loc=(0, -0.14, 0))))
            npos = (pos[0] + back.x, pos[1] + back.y)
            a.place(th - 0.02, pos[0], pos[1], heading_to(pos, kat))
            a.place(th + 0.22, npos[0], npos[1], heading_to(npos, kat))
            pos = npos
            a.full(th + 0.3, FLAME_GUARD)
        self.zuko_pos3 = pos

    # ---------------------------------------------------------------------------------- katara
    KAT_START = (-20.5, 15.5)
    KAT_POS1 = (0.4, 12.4)

    def katara_fight1(self):
        a = self.A["katara"]
        far = (-60.0, 60.0)
        a.place(0.0, far[0], far[1], 0, dz=-30, ground=False)
        a.place(17.6, far[0], far[1], 0, dz=-30, ground=False, interp="CONSTANT")
        a.place(17.65, *self.KAT_START, -90, interp="CONSTANT")
        a.travel(17.65, 20.2, [self.KAT_START, (-10, 14.6), self.KAT_POS1], gait="run",
                 speed_profile=lambda u: 1.0 if u < 0.85 else max(0.25, 1 - (u - 0.85) * 5))
        a.place(20.25, *self.KAT_POS1, heading_to(self.KAT_POS1, Z0))
        a.full(20.22, WATER_STANCE)
        # first lash (right) — the splash
        T_L1 = 20.42
        a.full(T_L1 - 0.1, merge(WATER_STANCE, dict(arm_r=(150, 0, 60), body=(4, -20, 0))))
        a.full(T_L1 + 0.08, merge(WATER_STANCE, dict(arm_r=(80, 20, -14), body=(-10, 24, 0), head=(0, -14, 0))))
        a.full(T_L1 + 0.5, WATER_STANCE)
        self.whip_lashes = [dict(t=T_L1, hand="arm_r", side=1, reach=None)]
        # the combo
        hits = []
        seq = [(21.55, "arm_l", -1), (22.15, "arm_r", 1), (22.75, "arm_l", -1), (23.5, "arm_r", 1)]
        pos = self.KAT_POS1
        for i, (tl, hand, side) in enumerate(seq):
            if hand == "arm_r":
                wind = dict(arm_r=(150, 0, 60), body=(4, -20, 0))
                strike = dict(arm_r=(82, 20, -14), body=(-10, 26, 0), head=(0, -14, 0))
            else:
                wind = dict(arm_l=(150, 0, -60), body=(4, 20, 0))
                strike = dict(arm_l=(82, -20, 14), body=(-10, -26, 0), head=(0, 14, 0))
            if i == 3:
                strike.update(arm_l=(82, -20, 14) if hand == "arm_r" else strike.get("arm_l"))
            a.full(tl - 0.14, merge(WATER_STANCE, wind))
            a.full(tl + 0.06, merge(WATER_STANCE, strike, dict(leg_r=(28, 0, 6), leg_l=(-24, 0, -6))))
            a.full(tl + 0.4, WATER_STANCE)
            npos = (pos[0] + 0.25, pos[1] - 0.02)
            a.place(tl, *pos, heading_to(pos, Z0))
            a.place(tl + 0.2, *npos, heading_to(npos, Z0))
            pos = npos
            self.whip_lashes.append(dict(t=tl, hand=hand, side=side))
            hits.append(tl + 0.22)
        self.kat_pos2 = pos
        self.ev("whip_combo", 21.55)
        return hits

    # ---------------------------------------------------------------------------------- toph runs in & dust
    T_DUST = 24.6

    def toph_dust(self):
        a = self.A["toph"]
        mid = (3.0, 11.6)
        a.travel(21.5, 24.3, [self.toph_rest, (2.0, 2.0), mid], gait="sprint",
                 speed_profile=lambda u: min(1.0, 0.3 + u * 4) if u < 0.9 else max(0.2, 1 - (u - 0.9) * 8))
        a.place(24.32, *mid, -90 + 0)       # facing east-ish? face south toward camera
        a.full(24.32, merge(STANCE_EARTH, dict(body=(-10, 0, 0))))
        a.full(24.45, merge(STANCE_EARTH, dict(leg_r=(70, 0, 20), leg_l=(-10, 0, -10), arm_r=(120, 0, 70), arm_l=(120, 0, -70), hips_loc=(0, 0.05, 0))))
        a.full(self.T_DUST, merge(STANCE_EARTH, dict(leg_r=(24, 0, 20), leg_l=(-24, 0, -20), arm_r=(-10, 0, 40), arm_l=(-10, 0, -40),
                                                    body=(-18, 0, 0), head=(14, 0, 0), hips_loc=(0, -0.22, 0))))
        a.full(25.2, merge(STANCE_EARTH, dict(leg_r=(24, 0, 20), leg_l=(-24, 0, -20), hips_loc=(0, -0.18, 0))))
        self.ev("toph_dust", self.T_DUST)
        return mid

    # ---------------------------------------------------------------------------------- inside the dust
    T_AIR = 29.2
    AANG_C = (3.2, 8.4)
    TOPH_2 = (-1.2, 4.6)
    KAT_2 = (-6.2, 13.6)
    ZUKO_2 = (8.6, 11.6)

    def regroup(self, toph_mid):
        g = self.w.ground_z
        k, t, z = self.A["katara"], self.A["toph"], self.A["zuko"]
        k.travel(25.4, 27.0, [self.kat_pos2, self.KAT_2], gait="walk")
        t.travel(25.6, 27.4, [toph_mid, self.TOPH_2], gait="walk")
        z.travel(25.5, 26.8, [self.zuko_pos3, self.ZUKO_2], gait="walk")
        k.place(27.1, *self.KAT_2, heading_to(self.KAT_2, self.TOPH_2))
        t.place(27.5, *self.TOPH_2, heading_to(self.TOPH_2, self.KAT_2))
        z.place(26.9, *self.ZUKO_2, heading_to(self.ZUKO_2, self.AANG_C))
        k.full(27.2, WATER_STANCE)
        t.full(27.6, STANCE_EARTH)
        z.full(27.0, FIRE_STANCE)
        # they hold, blind in the dust, then the blast staggers them away from Aang
        for name, pos in (("katara", self.KAT_2), ("toph", self.TOPH_2), ("zuko", self.ZUKO_2)):
            act = self.A[name]
            away = (V((*pos, 0)) - V((*self.AANG_C, 0))).normalized()
            h = heading_to(pos, self.KAT_2 if name == "toph" else (self.TOPH_2 if name == "katara" else self.AANG_C))
            act.place(self.T_AIR + 0.05, *pos, h)
            np_ = (pos[0] + away.x * 0.9, pos[1] + away.y * 0.9)
            act.place(self.T_AIR + 0.45, *np_, h)
            act.full(self.T_AIR + 0.05, merge(CROUCH, dict(arm_r=(90, 30, -30), arm_l=(90, -30, 30), head=(-10, 0, 0))))
            act.full(self.T_AIR + 0.5, merge(CROUCH, dict(arm_r=(70, 30, -20), arm_l=(70, -30, 20))))
            setattr(self, f"{name}_after_blast", np_)
        self.A["katara"].full(30.2, WATER_STANCE)
        self.A["toph"].full(30.3, STANCE_EARTH)
        self.A["zuko"].full(30.1, FIRE_STANCE)

    # ---------------------------------------------------------------------------------- aang
    def aang(self):
        a = self.A["aang"]
        far = (-60.0, 64.0)
        a.place(0.0, far[0], far[1], 0, dz=-30, ground=False)
        a.place(28.3, far[0], far[1], 0, dz=-30, ground=False, interp="CONSTANT")
        zpos = self.zuko_after_blast
        h = heading_to(self.AANG_C, zpos)
        a.place(28.35, *self.AANG_C, h, interp="CONSTANT")
        a.full(28.35, merge(CROUCH, dict(hips_loc=(0, -0.25, 0))))
        a.full(29.0, merge(STOMP_BURST, dict(leg_r=(70, 0, 22), hips_loc=(0, -0.05, 0), arm_r=(150, 0, 40), arm_l=(150, 0, -40))))
        a.full(self.T_AIR, STOMP_BURST)
        a.full(self.T_AIR + 0.6, STOMP_BURST)
        a.full(30.6, AIR_STANCE)
        self.ev("aang_blast", self.T_AIR)
        # deflections (fireballs arrive at these times)
        defl = []
        fb_times = [31.6, 32.3, 33.0]
        for i, tf in enumerate(fb_times):
            ta = tf + 0.24
            if i % 2 == 0:
                a.full(ta - 0.16, merge(AIR_STANCE, dict(arm_r=(70, 0, 80), body=(-4, 30, 0))))
                a.full(ta + 0.04, merge(AIR_STANCE, dict(arm_r=(80, 0, -40), body=(-8, -30, 0), arm_l=(40, 0, -60))))
            else:
                a.full(ta - 0.16, merge(AIR_STANCE, dict(arm_l=(70, 0, -80), body=(-4, -30, 0))))
                a.full(ta + 0.04, merge(AIR_STANCE, dict(arm_l=(80, 0, 40), body=(-8, 30, 0), arm_r=(40, 0, 60))))
            a.full(ta + 0.3, AIR_STANCE)
            defl.append(ta)
        self.fb_times = fb_times
        self.defl_times = defl
        # launches himself over Zuko
        T_JUMP = 33.8
        land = (11.6, 13.2)
        self.aang_land = land
        a.full(T_JUMP - 0.2, merge(CROUCH, dict(hips_loc=(0, -0.28, 0), arm_r=(-30, 0, 30), arm_l=(-30, 0, -30))))
        a.place(T_JUMP - 0.02, *self.AANG_C, heading_to(self.AANG_C, land))
        a.jump(T_JUMP, T_JUMP + 1.05, self.AANG_C, land, 4.6, heading_to(self.AANG_C, land), flip=360)
        a.full(T_JUMP + 0.1, merge(AIR_STANCE, dict(arm_r=(170, 0, 20), arm_l=(170, 0, -20), leg_r=(40, 0, 0), leg_l=(40, 0, 0))))
        a.full(T_JUMP + 0.5, merge(IDLE, dict(arm_r=(60, 0, 60), arm_l=(60, 0, -60), leg_r=(90, 0, 0), leg_l=(90, 0, 0), hips_loc=(0, 0.1, 0), body=(-30, 0, 0))))
        a.full(T_JUMP + 0.95, merge(AIR_STANCE, dict(arm_r=(60, 0, 70), arm_l=(60, 0, -70))))
        zp = self.zuko_after_blast
        a.place(T_JUMP + 1.06, *land, heading_to(land, zp))
        a.tilt(T_JUMP + 1.04, 0, 0)
        anim.K.key(a.arm, "rotation_euler", 0, F(T_JUMP + 1.06), math.radians(-360), "LINEAR")
        anim.K.key(a.arm, "rotation_euler", 0, F(T_JUMP + 1.08), 0.0, "CONSTANT")
        a.full(T_JUMP + 1.1, merge(CROUCH, dict(hips_loc=(0, -0.25, 0), arm_r=(60, 0, 50), arm_l=(60, 0, -50))))
        a.full(T_JUMP + 1.5, merge(AIR_STANCE, dict(hips_loc=(0, -0.12, 0))))
        a.place(43.0, *land, heading_to(land, zp))
        self.ev("aang_jump", T_JUMP)
        self.ev("aang_land", T_JUMP + 1.06)
        return fb_times

    def zuko_vs_aang(self):
        z = self.A["zuko"]
        zp = self.zuko_after_blast
        h = heading_to(zp, self.AANG_C)
        z.place(31.0, *zp, h)
        for i, tf in enumerate(self.fb_times):
            if i % 2 == 0:
                z.full(tf - 0.2, merge(FIRE_STANCE, dict(arm_r=(40, -40, 40), body=(-4, -30, 0))))
                z.full(tf, merge(FIRE_STANCE, dict(arm_r=(94, 4, -2), arm_l=(20, 0, -20), body=(-12, 24, 0), head=(0, -18, 0))))
            else:
                z.full(tf - 0.2, merge(FIRE_STANCE, dict(arm_l=(40, 40, -40), body=(-4, 10, 0))))
                z.full(tf, merge(FIRE_STANCE, dict(arm_l=(96, -4, 2), arm_r=(20, 0, 20), body=(-12, -24, 0), head=(0, 18, 0))))
            z.full(tf + 0.3, FIRE_STANCE)
        # watches Aang fly over him, then loses him behind
        z.full(33.9, merge(FIRE_STANCE, dict(head=(30, 0, 0))))
        z.full(34.4, merge(FIRE_STANCE, dict(head=(50, 0, 0), body=(10, 0, 0))))
        z.full(35.0, merge(FIRE_STANCE, dict(head=(10, 40, 0))))
        z.full(35.5, merge(FIRE_STANCE, dict(head=(0, -30, 0))))
        z.full(36.0, FIRE_STANCE)
        z.place(43.4, *zp, h)
        # Aang winds up behind him; Zuko spins low into a 180 sweep with a burning foot
        a = self.A["aang"]
        land = self.aang_land
        a.full(43.3, merge(AIR_STANCE, dict(hips_loc=(0, -0.12, 0))))
        a.full(43.95, merge(STOMP_BURST, dict(arm_r=(60, -40, 80), arm_l=(60, 40, -80), body=(-6, 0, 0), hips_loc=(0, -0.18, 0),
                                              leg_r=(20, 0, 12), leg_l=(-20, 0, -12))))
        T_KICK = 44.15
        z.full(43.75, merge(FIRE_STANCE, dict(head=(0, 50, 0))))
        z.full(43.9, merge(CROUCH, dict(hips_loc=(0, -0.42, 0), body=(-20, 0, 0), leg_l=(60, 0, -10), leg_r=(-60, 0, 30),
                                       arm_r=(40, 0, 60), arm_l=(40, 0, -60))))
        back = heading_to(zp, land)
        # spin: heading sweeps 180 while he's low, right leg extended
        n = 6
        for k in range(n + 1):
            u = k / n
            hh = h + (back - h + (360 if back - h < -180 else 0)) * anim.ease(u)
            z.place(43.92 + 0.36 * u, *zp, hh, interp="LINEAR")
        z.full(T_KICK, merge(CROUCH, dict(hips_loc=(0, -0.48, 0), body=(-18, 0, 0), leg_r=(80, 0, 40), leg_l=(40, 0, -30),
                                         arm_r=(30, 0, 80), arm_l=(30, 0, -80), head=(10, 0, 0))))
        z.full(44.35, merge(CROUCH, dict(hips_loc=(0, -0.44, 0), leg_r=(85, 0, 45), leg_l=(40, 0, -30), arm_r=(20, 0, 80), arm_l=(20, 0, -80))))
        z.full(44.8, merge(FIRE_STANCE, dict(hips_loc=(0, -0.05, 0))))
        self.zuko_kick = dict(t=T_KICK, pos=zp, h0=h, h1=back)
        self.ev("zuko_kick", T_KICK)
        # Aang's feet swept: falls on his back
        T_FALL = 44.28
        fall_to = (land[0] + (land[0] - zp[0]) * 0.1, land[1] + (land[1] - zp[1]) * 0.1)
        ha = heading_to(land, zp)
        a.full(T_FALL, merge(IDLE, dict(leg_r=(60, 0, 0), leg_l=(70, 0, 0), arm_r=(140, 0, 40), arm_l=(140, 0, -40), head=(20, 0, 0))))
        n = 6
        for k in range(n + 1):
            u = k / n
            tt = T_FALL + 0.45 * u
            x = land[0] + (fall_to[0] - land[0]) * u
            y = land[1] + (fall_to[1] - land[1]) * u
            zz = self.w.ground_z(x, y) + 0.5 * 4 * u * (1 - u)
            a.place_xyz(tt, x, y, zz, ha, interp="LINEAR")
            anim.K.key(a.arm, "rotation_euler", 0, F(tt), math.radians(-92 * anim.ease(u)), "LINEAR")
        a.full(T_FALL + 0.5, merge(IDLE, dict(arm_r=(150, 0, 50), arm_l=(150, 0, -50), leg_r=(10, 0, 4), leg_l=(16, 0, -4), head=(-30, 0, 0))))
        a.full(45.4, merge(IDLE, dict(arm_r=(160, 0, 60), arm_l=(160, 0, -60), leg_r=(6, 0, 6), leg_l=(10, 0, -6), head=(-36, 0, 0))))
        self.ev("aang_fall", T_FALL + 0.45)
        self.aang_fallen = fall_to
        a.place_xyz(46.25, fall_to[0], fall_to[1], self.w.ground_z(*fall_to), ha)
        anim.K.key(a.arm, "rotation_euler", 0, F(46.25), math.radians(-92), "BEZIER")
        # Zuko stands over him, offers a hand, pulls him up
        zs = (fall_to[0] + (zp[0] - fall_to[0]) * 0.0 - 0.9 * math.cos(math.radians(ha + 90)), fall_to[1] - 0.9 * math.sin(math.radians(ha + 90)))
        zs = (zp[0] + (fall_to[0] - zp[0]) * 0.45, zp[1] + (fall_to[1] - zp[1]) * 0.45)
        z.travel(45.0, 45.6, [zp, zs], gait="walk")
        z.place(45.65, *zs, heading_to(zs, fall_to))
        z.full(45.7, merge(IDLE, dict(body=(-6, 0, 0), head=(-20, 0, 0))))
        z.full(46.0, merge(IDLE, dict(arm_r=(55, 0, 0), body=(-14, 0, 0), head=(-26, 0, 0))))
        z.full(46.6, merge(IDLE, dict(arm_r=(80, 0, 0), body=(6, 0, 0), head=(-6, 0, 0), leg_r=(-10, 0, 0), leg_l=(10, 0, 0))))
        z.full(47.0, merge(IDLE, dict(arm_r=(30, 0, 0))))
        a.full(46.1, merge(IDLE, dict(arm_r=(160, 0, 10), head=(-20, 0, 0))))
        a.place_xyz(46.65, fall_to[0], fall_to[1], self.w.ground_z(*fall_to) + 0.25, ha)
        anim.K.key(a.arm, "rotation_euler", 0, F(46.65), math.radians(-20), "BEZIER")
        a.place(46.9, *fall_to, ha)
        anim.K.key(a.arm, "rotation_euler", 0, F(46.9), 0.0, "BEZIER")
        a.full(46.9, merge(IDLE, dict(arm_r=(80, 0, 0))))
        a.full(47.2, IDLE)
        self.ev("help_up", 46.5)
        self.zuko_after_help = zs

    # ---------------------------------------------------------------------------------- katara vs toph
    def katara_vs_toph(self):
        k, t = self.A["katara"], self.A["toph"]
        kp, tp = self.katara_after_blast, self.toph_after_blast
        hk, ht = heading_to(kp, tp), heading_to(tp, kp)
        k.place(31.0, *kp, hk)
        t.place(31.0, *tp, ht)
        k.place(36.0, *kp, hk)
        t.place(36.0, *tp, ht)
        # ice spikes form around Katara
        T_FORM = 36.4
        k.full(T_FORM, merge(WATER_STANCE, dict(arm_r=(60, 0, 70), arm_l=(60, 0, -70))))
        k.full(T_FORM + 0.5, merge(WATER_STANCE, dict(arm_r=(120, 0, 50), arm_l=(120, 0, -50), head=(6, 0, 0))))
        spikes = [37.3, 37.6, 37.9, 38.2]
        for i, ts in enumerate(spikes):
            hand = "arm_r" if i % 2 == 0 else "arm_l"
            sgn = 1 if hand == "arm_r" else -1
            k.full(ts - 0.08, merge(WATER_STANCE, {hand: (110, 0, 40 * sgn)}))
            k.full(ts + 0.04, merge(WATER_STANCE, {hand: (88, -10 * sgn, -6 * sgn), "body": (-8, 20 * sgn, 0)}))
        k.full(38.6, WATER_STANCE)
        self.spike_times = spikes
        self.ev("ice_form", T_FORM)
        # Toph's wall
        T_WALL = 37.05
        t.full(36.8, STANCE_EARTH)
        t.full(T_WALL - 0.08, merge(STANCE_EARTH, dict(arm_r=(-20, 0, 20), arm_l=(-20, 0, -20), hips_loc=(0, -0.14, 0), body=(-14, 0, 0))))
        t.full(T_WALL + 0.25, merge(STANCE_EARTH, dict(arm_r=(150, 0, 20), arm_l=(150, 0, -20), hips_loc=(0, 0.0, 0), body=(4, 0, 0), head=(10, 0, 0))))
        t.full(38.8, merge(STANCE_EARTH, dict(arm_r=(140, 0, 20), arm_l=(140, 0, -20))))
        # retracts the wall, stomps a boulder up and punches it
        T_DOWN = 39.0
        t.full(T_DOWN + 0.25, merge(STANCE_EARTH, dict(arm_r=(-15, 0, 25), arm_l=(-15, 0, -25), hips_loc=(0, -0.16, 0), body=(-16, 0, 0))))
        T_STOMP2 = 39.25
        t.full(T_STOMP2 + 0.1, merge(STANCE_EARTH, dict(leg_r=(70, 0, 8), arm_r=(80, 0, 40), arm_l=(80, 0, -40))))
        t.full(T_STOMP2 + 0.25, merge(STANCE_EARTH, dict(leg_r=(18, 0, 8), hips_loc=(0, -0.14, 0), body=(-12, 6, 0))))
        t.full(39.75, merge(STANCE_EARTH, dict(arm_r=(70, -30, 50), body=(-4, -14, 0), head=(0, 14, 0))))
        T_PUNCH2 = 39.92
        t.full(T_PUNCH2, merge(STANCE_EARTH, dict(arm_r=(92, 6, -2), arm_l=(30, 0, -24), body=(-12, 28, 0), head=(0, -20, 0))))
        t.full(40.6, STANCE_EARTH)
        tw = V((*tp, 0)) + (V((*kp, 0)) - V((*tp, 0))).normalized() * 1.7
        self.wall = dict(t_up=T_WALL, t_down=T_DOWN, center=(tw.x, tw.y), facing=ht)
        bp = V((*tp, 0)) + (V((*kp, 0)) - V((*tp, 0))).normalized() * 1.4
        self.boulder2 = dict(t_rise=T_STOMP2 + 0.28, p_ground=(bp.x, bp.y, self.w.ground_z(bp.x, bp.y)), t_throw=T_PUNCH2 + 0.04)
        self.ev("wall_up", T_WALL)
        self.ev("wall_down", T_DOWN)
        self.ev("toph_stomp2", T_STOMP2 + 0.25)
        self.ev("boulder2_throw", T_PUNCH2 + 0.04)
        # Katara dives to her left, the boulder misses by a hair
        T_DIVE = 40.1
        left = V((-math.cos(math.radians(hk)), -math.sin(math.radians(hk)), 0))
        kd = (kp[0] + left.x * 1.9, kp[1] + left.y * 1.9)
        self.kat_dodge = kd
        k.full(T_DIVE - 0.05, merge(WATER_STANCE, dict(hips_loc=(0, -0.15, 0))))
        n = 6
        for i in range(n + 1):
            u = i / n
            tt = T_DIVE + 0.42 * u
            x = kp[0] + (kd[0] - kp[0]) * anim.ease(u)
            y = kp[1] + (kd[1] - kp[1]) * anim.ease(u)
            zz = self.w.ground_z(x, y) + 0.6 * 4 * u * (1 - u)
            k.place_xyz(tt, x, y, zz, hk, interp="LINEAR")
            anim.K.key(k.arm, "rotation_euler", 1, F(tt), math.radians(-80 * math.sin(math.pi * u)), "LINEAR")
        k.full(T_DIVE + 0.2, merge(IDLE, dict(arm_r=(160, 0, 30), arm_l=(160, 0, -30), leg_r=(30, 0, 0), leg_l=(-20, 0, 0))))
        k.full(T_DIVE + 0.5, merge(CROUCH, dict(hips_loc=(0, -0.3, 0), arm_r=(40, 0, 50), arm_l=(40, 0, -50))))
        k.full(41.1, merge(WATER_STANCE, dict(hips_loc=(0, -0.1, 0))))
        self.ev("katara_dive", T_DIVE)
        # deep freeze: a low whip along the ground to Toph's feet
        T_FREEZE = 41.5
        hk2 = heading_to(kd, tp)
        k.place(41.3, *kd, hk2)
        k.full(T_FREEZE - 0.15, merge(WATER_STANCE, dict(arm_r=(140, 0, 50), body=(4, -20, 0))))
        k.full(T_FREEZE + 0.05, merge(WATER_STANCE, dict(arm_r=(40, 10, -10), body=(-22, 24, 0), hips_loc=(0, -0.2, 0), head=(-6, -10, 0))))
        k.full(42.1, merge(WATER_STANCE, dict(arm_r=(150, 0, 20), head=(10, 0, 0))))
        k.full(42.4, merge(WATER_STANCE, dict(arm_r=(172, 0, 14), head=(16, 0, 0))))
        k.full(42.8, WATER_STANCE)
        self.freeze = dict(t=T_FREEZE, t_ice=T_FREEZE + 0.32, toph=tp, from_=kd)
        self.ev("freeze_whip", T_FREEZE)
        self.ev("freeze_ice", T_FREEZE + 0.32)
        # Toph stuck: tugs her legs, then throws her arms up
        t.full(41.8, STANCE_EARTH)
        t.full(42.15, merge(STANCE_EARTH, dict(body=(-20, 0, 0), arm_r=(20, 0, 40), arm_l=(20, 0, -40))))
        t.full(42.35, merge(STANCE_EARTH, dict(body=(6, 0, 10), leg_r=(28, 0, 6))))
        t.full(42.55, merge(STANCE_EARTH, dict(body=(-14, 0, -10), leg_l=(-26, 0, -6))))
        t.full(42.75, merge(STANCE_EARTH, dict(body=(4, 0, 0))))
        t.full(43.0, merge(STANCE_EARTH, ARMS_UP, dict(head=(30, 0, 0))))
        t.full(43.6, merge(STANCE_EARTH, dict(arm_r=(78, 40, -30), arm_l=(78, -40, 30), head=(0, 10, 0))))   # arms crossed, sulking
        t.place(46.5, *tp, ht)

    # ---------------------------------------------------------------------------------- happy
    def happy(self):
        k, t, z, a = self.A["katara"], self.A["toph"], self.A["zuko"], self.A["aang"]
        tp = self.toph_after_blast
        kd = self.kat_dodge
        # Katara walks over and shatters the ice
        near = (tp[0] + (kd[0] - tp[0]) * 0.28, tp[1] + (kd[1] - tp[1]) * 0.28)
        k.travel(44.0, 45.8, [kd, near], gait="walk")
        k.place(45.85, *near, heading_to(near, tp))
        k.full(45.9, WATER_STANCE)
        k.full(46.3, merge(WATER_STANCE, dict(arm_r=(120, 0, 60))))
        T_THAW = 46.5
        k.full(T_THAW, merge(WATER_STANCE, dict(arm_r=(60, 0, -30), body=(-6, 20, 0))))
        k.full(46.9, IDLE)
        self.thaw_t = T_THAW
        self.ev("thaw", T_THAW)
        # Toph steps out and punches Katara's shoulder, Katara staggers and laughs
        t.full(46.6, STANCE_EARTH)
        t.place(46.8, *tp, heading_to(tp, near))
        t.full(47.05, merge(STANCE_EARTH, dict(arm_r=(60, -30, 50))))
        t.full(47.25, merge(STANCE_EARTH, dict(arm_r=(90, 0, -6), body=(-6, 20, 0))))
        t.full(47.6, IDLE)
        k.place(47.25, *near, heading_to(near, tp))
        nn = (near[0] + (near[0] - tp[0]) * 0.25, near[1] + (near[1] - tp[1]) * 0.25)
        k.place(47.55, *nn, heading_to(nn, tp) + 20)
        k.full(47.3, merge(IDLE, dict(body=(8, -20, -12), arm_l=(40, 0, -60), head=(10, -20, 0))))
        k.full(47.7, merge(IDLE, dict(body=(6, 0, 0), head=(16, 0, 0))))
        self.ev("toph_punch_shoulder", 47.25)
        # everybody comes together in the middle
        C = (3.4, 8.0)
        spots = {"aang": (C[0] - 0.4, C[1] + 1.2), "zuko": (C[0] + 1.3, C[1] + 0.4), "katara": (C[0] - 1.6, C[1] - 0.2),
                 "toph": (C[0] + 0.2, C[1] - 1.0)}
        self.group_spots = spots
        starts = {"aang": self.aang_fallen, "zuko": self.zuko_after_help, "katara": nn, "toph": tp}
        t0s = {"aang": 47.3, "zuko": 47.3, "katara": 47.8, "toph": 47.7}
        for n, act in self.A.items():
            if n == "azula":
                continue
            act.travel(t0s[n], 49.0, [starts[n], spots[n]], gait="walk")
            act.place(49.05, *spots[n], heading_to(spots[n], C))
            act.full(49.05, IDLE)
        # celebration: hops, arms up, fist bumps, Aang spins on a puff of air
        def hop(act, t, h=0.45, dur=0.42, pose=ARMS_UP):
            spot = spots[act.c.name]
            hd = heading_to(spot, C)
            gz = self.w.ground_z(*spot)
            act.place_xyz(t, spot[0], spot[1], gz, hd)
            act.place_xyz(t + dur / 2, spot[0], spot[1], gz + h, hd)
            act.place_xyz(t + dur, spot[0], spot[1], gz, hd)
            act.full(t, IDLE)
            act.full(t + dur / 2, merge(IDLE, pose))
            act.full(t + dur, IDLE)
        hop(a, 49.3, 0.6)
        hop(k, 49.5, 0.4)
        hop(t, 49.6, 0.45, pose=dict(arm_r=(172, 0, 14), head=(16, 0, 0)))
        hop(z, 49.9, 0.3, pose=dict(arm_r=(150, 0, 20), arm_l=(40, 0, -10)))
        # Aang air-spin
        sp = spots["aang"]
        hd = heading_to(sp, C)
        gz = self.w.ground_z(*sp)
        for i in range(9):
            u = i / 8
            a.place_xyz(50.2 + 0.7 * u, sp[0], sp[1], gz + 0.9 * math.sin(math.pi * u), hd + 360 * anim.ease(u), interp="LINEAR")
        a.full(50.2, merge(IDLE, dict(arm_r=(90, 0, 80), arm_l=(90, 0, -80))))
        a.full(50.9, IDLE)
        self.ev("aang_spin", 50.2)
        # Toph & Zuko fist bump, Katara claps (arms together)
        z.full(50.4, merge(IDLE, dict(arm_r=(80, 30, -10))))
        t.full(50.4, merge(IDLE, dict(arm_r=(80, -10, -10))))
        z.full(50.65, merge(IDLE, dict(arm_r=(90, 20, -16))))
        t.full(50.65, merge(IDLE, dict(arm_r=(90, -16, -10))))
        z.full(51.0, IDLE)
        t.full(51.0, IDLE)
        for i in range(4):
            tt = 50.3 + i * 0.2
            k.full(tt, merge(IDLE, dict(arm_r=(80, 30, -10), arm_l=(80, -30, 10), head=(10, 0, 0))))
            k.full(tt + 0.1, merge(IDLE, dict(arm_r=(80, 10, 10), arm_l=(80, -10, -10), head=(14, 0, 0))))
        k.full(51.2, IDLE)
        hop(a, 51.05, 0.4)
        self.ev("fist_bump", 50.65)
        self.ev("happy_start", 48.4)

    # ---------------------------------------------------------------------------------- tension
    def tension(self):
        k, t, z, a = self.A["katara"], self.A["toph"], self.A["zuko"], self.A["aang"]
        spots = self.group_spots
        C = (3.4, 8.0)
        T_STOP = 51.6
        tp = spots["toph"]
        # Toph freezes, raises her hand: everybody stop
        t.full(T_STOP, merge(IDLE, dict(head=(0, 0, 0))))
        t.full(T_STOP + 0.18, merge(IDLE, dict(arm_r=(176, 0, 4), head=(-10, -20, 8), hips_loc=(0, -0.04, 0))))
        t.full(53.7, merge(IDLE, dict(arm_r=(176, 0, 4), head=(-16, -24, 10), hips_loc=(0, -0.06, 0))))
        self.ev("toph_stop", T_STOP)
        self.ev("seismic", T_STOP + 0.3)
        # the others freeze, crouch (sneak) and look at her
        for n, act in (("katara", k), ("zuko", z), ("aang", a)):
            sp = spots[n]
            act.full(T_STOP + 0.25, IDLE)
            act.place(T_STOP + 0.3, *sp, heading_to(sp, C))
            act.place(T_STOP + 0.75, *sp, heading_to(sp, tp))
            act.full(T_STOP + 0.75, merge(CROUCH, dict(head=(20, 0, 0))))
            act.full(55.4, merge(CROUCH, dict(head=(22, 0, 0))))
        # she turns and points at the ridge
        AZ = (RIDGE_C[0], RIDGE_C[1] - 0.5)
        T_POINT = 54.2
        hz = heading_to(tp, AZ)
        t.place(53.8, *tp, heading_to(tp, C))
        t.place(54.15, *tp, hz)
        t.full(54.0, merge(IDLE, dict(arm_r=(120, 0, 10))))
        t.full(T_POINT, merge(IDLE, dict(arm_r=(96, 0, 0), body=(-4, 0, 0), head=(4, 0, 0), leg_r=(16, 0, 0), leg_l=(-12, 0, 0))))
        t.full(58.7, merge(IDLE, dict(arm_r=(98, 0, 0), body=(-4, 0, 0), head=(4, 0, 0), leg_r=(16, 0, 0), leg_l=(-12, 0, 0))))
        self.ev("toph_point", T_POINT)
        for n, act in (("katara", k), ("zuko", z), ("aang", a)):
            sp = spots[n]
            act.place(54.5, *sp, heading_to(sp, tp))
            act.place(54.9, *sp, heading_to(sp, AZ))
            act.full(54.9, merge(CROUCH, dict(head=(28, 0, 0))))
            act.full(58.6, merge(CROUCH, dict(head=(30, 0, 0))))
        # Azula on the ridge
        az = self.A["azula"]
        far = (60.0, 64.0)
        az.place(0.0, *far, 0, dz=-30, ground=False)
        az.place(53.0, *far, 0, dz=-30, ground=False, interp="CONSTANT")
        hz_az = heading_to(AZ, C)
        az.place(53.05, *AZ, hz_az, interp="CONSTANT")
        az.full(53.05, LIGHTNING)
        az.full(56.0, merge(LIGHTNING, dict(head=(-4, 10, 0))))
        az.full(58.8, merge(LIGHTNING, dict(arm_r=(90, 10, 0), head=(-2, 4, 0))))
        az.full(60.3, merge(LIGHTNING, dict(arm_r=(96, 6, 0), arm_l=(60, -60, -40), body=(-8, 10, 0))))
        az.full(62.0, merge(LIGHTNING, dict(arm_r=(100, 0, 0), arm_l=(40, -70, -50), body=(-12, 26, 0))))
        self.azula_pos = AZ
        self.ev("azula_reveal", 55.7)
        self.ev("sub_text", 56.6)
        # the charge: Toph, Katara and Zuko sprint at her; Aang sits down
        T_RUN = 58.9
        self.charge = {}
        for n, act, side in (("katara", k, -1.6), ("toph", t, 0.0), ("zuko", z, 1.6)):
            sp = spots[n]
            goal = (AZ[0] + side * 1.2, AZ[1] - 11.0)
            act.travel(T_RUN, 60.15, [sp, goal], gait="sprint",
                       speed_profile=lambda u: min(1.0, 0.35 + 3 * u))
            self.charge[n] = (sp, goal)
        # leap into the attack (slow motion starts while they're in the air)
        for n, act in (("katara", k), ("toph", t), ("zuko", z)):
            sp, goal = self.charge[n]
            hh = heading_to(goal, AZ)
            end = (goal[0] + (AZ[0] - goal[0]) * 0.22, goal[1] + (AZ[1] - goal[1]) * 0.22)
            act.jump(60.15, 61.6, goal, end, 1.6, hh)
        k.full(60.15, merge(IDLE, dict(arm_r=(150, 0, 50), arm_l=(150, 0, -50), leg_r=(50, 0, 0), leg_l=(-30, 0, 0), body=(-10, 0, 0))))
        k.full(60.6, merge(IDLE, dict(arm_r=(110, 0, -10), arm_l=(110, 0, 10), leg_r=(40, 0, 0), leg_l=(-40, 0, 0), body=(-20, 0, 0))))
        t.full(60.15, merge(IDLE, dict(arm_r=(-40, 0, 30), arm_l=(-40, 0, -30), leg_r=(60, 0, 0), leg_l=(-20, 0, 0), body=(-10, 0, 0))))
        t.full(60.6, merge(IDLE, dict(arm_r=(160, 0, 20), arm_l=(160, 0, -20), leg_r=(50, 0, 0), leg_l=(-30, 0, 0), body=(6, 0, 0), head=(14, 0, 0))))
        z.full(60.15, merge(IDLE, dict(arm_r=(40, -40, 50), arm_l=(80, 0, -10), leg_r=(60, 0, 0), leg_l=(-30, 0, 0), body=(-14, -20, 0))))
        z.full(60.6, merge(IDLE, dict(arm_r=(94, 4, -2), arm_l=(20, 0, -20), leg_r=(30, 0, 0), leg_l=(-50, 0, 0), body=(-20, 24, 0))))
        self.ev("charge", T_RUN)
        # Aang sits down to meditate (real time from here for him)
        sp = spots["aang"]
        a.place(58.9, *sp, heading_to(sp, AZ))
        a.full(58.95, merge(CROUCH, dict(head=(30, 0, 0))))
        a.full(59.6, merge(MEDITATE, dict(head=(10, 0, 0))))
        a.full(60.1, MEDITATE)
        mat = a.c.mat
        K.key(mat.node_tree, 'nodes["EyesClosed"].outputs[0].default_value', 0, F(59.7), 0.0, "CONSTANT")
        K.key(mat.node_tree, 'nodes["EyesClosed"].outputs[0].default_value', 0, F(59.85), 1.0, "CONSTANT")
        self.aang_seat = sp
        self.ev("aang_sits", 59.6)

    def awakening(self, t_open_real=66.4):
        """Aang, in real time, while the world is frozen: eyes open, glowing."""
        a = self.A["aang"]
        a.warp = False
        r0 = anim.real_from_story(60.15)
        a.full(r0, MEDITATE)
        a.full(65.6, merge(MEDITATE, dict(head=(-2, 0, 0))))
        a.full(t_open_real, merge(MEDITATE, dict(head=(4, 0, 0), body=(2, 0, 0))))
        a.full(t_open_real + 0.6, merge(MEDITATE, dict(head=(8, 0, 0), body=(4, 0, 0), arm_r=(40, 12, 30), arm_l=(40, -12, -30))))
        sp = self.aang_seat
        hz = heading_to(sp, self.azula_pos)
        g = self.w.ground_z(*sp)
        a.place_xyz(r0, sp[0], sp[1], g, hz, warp=False)
        a.place_xyz(t_open_real + 0.1, sp[0], sp[1], g, hz, warp=False)
        a.place_xyz(t_open_real + 1.6, sp[0], sp[1], g + 0.45, hz, warp=False)     # starts to rise
        mat = a.c.mat
        K.key(mat.node_tree, 'nodes["EyesClosed"].outputs[0].default_value', 0, F(t_open_real, False), 1.0, "CONSTANT")
        K.key(mat.node_tree, 'nodes["EyesClosed"].outputs[0].default_value', 0, F(t_open_real + 0.04, False), 0.0, "CONSTANT")
        for tt, v in ((t_open_real - 0.01, 0.0), (t_open_real + 0.08, 30.0), (t_open_real + 0.5, 16.0), (t_open_real + 2.0, 22.0)):
            K.key(mat.node_tree, 'nodes["Glow"].outputs[0].default_value', 0, F(tt, False), v, "BEZIER")
        self.ev("eyes_open", anim.story_from_real(t_open_real), real=t_open_real)
        a.warp = True
