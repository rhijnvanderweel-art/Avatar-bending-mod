#!/usr/bin/env python3
"""
Writes the elite mode animations (decision 119) into data/avatarbending/bending_animation/elite/: the four entry
cutscenes' poses and every elite move. Rotations in degrees (x = pitch: negative lifts an arm or leg forward, y = yaw,
z = roll: positive swings the right arm or leg out, negative the left one), times in ticks; the events are the frames
the server acts on. Run from the repository root: python3 tools/gen_elite_anims.py, then check poses with
tools/pose_preview.py elite/<name>.
"""
from __future__ import annotations

import json
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/data/avatarbending/bending_animation/elite"
NOTE = "Rotations in degrees (x = pitch: negative lifts an arm/leg forward, y = yaw, z = roll), t in ticks. Made by tools/gen_elite_anims.py (decision 119). "


def k(t, rot=None, pos=None, ease=None):
    d = {"t": t}
    if rot is not None:
        d["rot"] = list(rot)
    if pos is not None:
        d["pos"] = list(pos)
    if ease:
        d["ease"] = ease
    return d


def both(keys_r):
    """Mirrors right-arm (or right-leg) keys to the left: yaw and roll change sign."""
    out = []
    for key in keys_r:
        m = dict(key)
        if "rot" in m:
            x, y, z = m["rot"]
            m["rot"] = [x, -y, -z]
        out.append(m)
    return out


def anim(name, comment, length, layer, bones, events=None, hold=False, blend_in=2, blend_out=5, first_person=None):
    data = {"_comment": NOTE + comment, "length": length, "layer": layer, "blend_in": blend_in, "blend_out": blend_out}
    if hold:
        data["hold"] = True
    if events:
        data["events"] = events
    data["bones"] = bones
    if first_person:
        data["first_person"] = first_person
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n")


def stomp_legs(t0, t1, length):
    """The right leg lifts and stamps down at t1, the stance widens."""
    lift = max(0, t0 - 8)
    right = [k(0, (0, 0, 0)), k(lift, (0, 0, 0)), k(t0, (-70, 0, 6), ease="ease_out_quad"), k(t1, (4, 0, 10), ease="ease_in_expo"),
             k(length, (0, 0, 0))]
    left = [k(0, (0, 0, 0)), k(lift, (0, 0, 0)), k(t0, (8, 0, -4)), k(t1, (-6, 0, -10)), k(length, (0, 0, 0))]
    if lift == 0:
        right.pop(1)
        left.pop(1)
    return right, left


def main():
    # ---------------------------------------------------------------- entries
    r_leg, l_leg = stomp_legs(44, 50, 70)
    arm = [k(0, (0, 0, 0)), k(10, (-60, 20, 40), ease="ease_out_quad"), k(30, (-95, 30, 55)), k(44, (-150, 10, 25)),
           k(50, (-30, 0, 70), ease="ease_in_expo"), k(58, (-20, 0, 60)), k(70, (0, 0, 0))]
    anim("water_enter", "Elite water entry: both hands rise and circle as the drops gather, then lift high over the head; "
         "the right foot stamps ('climax' at 50) and the arms fling out as every drop shatters.", 70, "full",
         {"right_arm": arm, "left_arm": both(arm), "right_leg": r_leg, "left_leg": l_leg,
          "body": [k(0, (0, 0, 0)), k(44, (-8, 0, 0)), k(50, (12, 0, 0), ease="ease_in_expo"), k(70, (0, 0, 0))],
          "head": [k(0, (0, 0, 0)), k(30, (-20, 0, 0)), k(50, (10, 0, 0)), k(70, (0, 0, 0))]}, events={"climax": 50})
    r_leg, l_leg = stomp_legs(46, 52, 70)
    arm = [k(0, (0, 0, 0)), k(6, (-170, 0, 10), ease="ease_out_quad"), k(40, (-175, 0, 12)), k(46, (-120, 0, 20)),
           k(52, (-20, 0, 50), ease="ease_in_expo"), k(70, (0, 0, 0))]
    anim("air_enter", "Elite air entry: both arms reach straight up into the beam of wind striking down, held there as it "
         "roars, then the right foot stamps ('climax' at 52), arms snapping down and out, and the wind stops dead.", 70, "full",
         {"right_arm": arm, "left_arm": both(arm), "right_leg": r_leg, "left_leg": l_leg,
          "head": [k(0, (0, 0, 0)), k(6, (-40, 0, 0)), k(46, (-40, 0, 0)), k(52, (10, 0, 0)), k(70, (0, 0, 0))]}, events={"climax": 52})
    arm = [k(0, (0, 0, 0)), k(20, (-30, 0, 30)), k(50, (-60, -40, 20), ease="ease_in_quad"), k(58, (-100, 60, 80), ease="ease_out_expo"),
           k(66, (-60, 30, 60)), k(80, (0, 0, 0))]
    anim("fire_enter", "Elite fire entry: the fire climbs while the bender breathes in, arms drawn in and crossed before the "
         "chest; at 'climax' (58) both arms sweep out wide and the fire is torn away.", 80, "full",
         {"right_arm": arm, "left_arm": both(arm),
          "body": [k(0, (0, 0, 0)), k(50, (8, 0, 0)), k(58, (-10, 0, 0), ease="ease_out_expo"), k(80, (0, 0, 0))],
          "head": [k(0, (0, 0, 0)), k(50, (12, 0, 0)), k(58, (-15, 0, 0)), k(80, (0, 0, 0))],
          "root": [k(0, pos=(0, 0, 0)), k(50, pos=(0, 1.2, 0)), k(58, pos=(0, 0, 0)), k(80, pos=(0, 0, 0))]}, events={"climax": 58})
    arm = [k(0, (0, 0, 0)), k(20, (-40, 0, 20)), k(70, (-20, 0, 10)), k(76, (40, 0, 20), ease="ease_in_quad"),
           k(80, (-110, 0, 80), ease="ease_out_expo"), k(90, (-60, 0, 60)), k(100, (0, 0, 0))]
    r_leg = [k(0, (0, 0, 0)), k(20, (-10, 0, 14)), k(76, (-12, 0, 16)), k(80, (-6, 0, 22)), k(100, (0, 0, 0))]
    anim("earth_enter", "Elite earth entry: a wide, low stance while the spikes and boulders close in; at 'climax' (80) the "
         "arms drive back, then burst up and out with the whole body and the mound flies apart.", 100, "full",
         {"right_arm": arm, "left_arm": both(arm), "right_leg": r_leg, "left_leg": both(r_leg),
          "body": [k(0, (0, 0, 0)), k(20, (10, 0, 0)), k(76, (14, 0, 0)), k(80, (-12, 0, 0), ease="ease_out_expo"), k(100, (0, 0, 0))],
          "root": [k(0, pos=(0, 0, 0)), k(20, pos=(0, 1.8, 0)), k(76, pos=(0, 2.2, 0)), k(80, pos=(0, -0.5, 0)), k(100, pos=(0, 0, 0))]},
         events={"climax": 80})

    # ---------------------------------------------------------------- water
    arm = [k(0, (0, 0, 0)), k(5, (-80, 30, 50), ease="ease_out_quad"), k(10, (-50, 10, 70)), k(14, (-20, 0, 30))]
    anim("water_bubble", "Tide Bubble: both hands sweep round and out, drawing the water closed round the body.", 14, "upper",
         {"right_arm": arm, "left_arm": both(arm)}, events={"release": 6})
    arm = [k(0, (-40, 20, 20)), k(4, (-60, 40, 10), ease="ease_in_quad"), k(7, (-90, -10, 100), ease="ease_out_expo"), k(14, (0, 0, 0))]
    anim("water_bubble_burst", "Tide Bubble let go: the arms pull in, then fling out wide as the bubble bursts.", 14, "upper",
         {"right_arm": arm, "left_arm": both(arm)}, events={"release": 7})
    arm = [k(0, (0, 0, 0)), k(6, (-170, 0, 20), ease="ease_out_quad"), k(10, (-10, 0, 60), ease="ease_in_expo"), k(18, (0, 0, 10))]
    anim("water_ring", "Ring Tide: both arms rise high, then come down hard and out to the sides ('release' at 10) and the "
         "wave rolls out all round; a dip of the knees.", 18, "full",
         {"right_arm": arm, "left_arm": both(arm),
          "root": [k(0, pos=(0, 0, 0)), k(10, pos=(0, 2.0, 0), ease="ease_in_expo"), k(18, pos=(0, 0, 0))],
          "right_leg": [k(0, (0, 0, 0)), k(10, (-20, 0, 12)), k(18, (0, 0, 0))], "left_leg": [k(0, (0, 0, 0)), k(10, (-20, 0, -12)), k(18, (0, 0, 0))]},
         events={"release": 10})
    r_leg, l_leg = stomp_legs(4, 7, 16)
    anim("water_stamp", "Glacier Path: the right foot lifts and stamps forward ('release' at 7), the right hand thrusts down "
         "and forward along the line of ice.", 16, "full",
         {"right_leg": r_leg, "left_leg": l_leg,
          "right_arm": [k(0, (0, 0, 0)), k(4, (-120, 0, 10)), k(7, (-40, 0, 5), ease="ease_in_expo"), k(16, (0, 0, 0))],
          "left_arm": [k(0, (0, 0, 0)), k(4, (20, 0, -20)), k(16, (0, 0, 0))],
          "body": [k(0, (0, 0, 0)), k(7, (14, 0, 0)), k(16, (0, 0, 0))]}, events={"release": 7})
    arm = [k(0, (0, 0, 0)), k(8, (-175, 0, 25), ease="ease_out_quad"), k(14, (-165, 0, 35)), k(18, (-150, 0, 15), ease="ease_out_back"),
           k(26, (0, 0, 0))]
    anim("water_hail", "Hailstorm: both hands rise to the sky ('release' at 14, the rain begins) and the fists close to freeze it.",
         26, "upper", {"right_arm": arm, "left_arm": both(arm), "head": [k(0, (0, 0, 0)), k(10, (-35, 0, 0)), k(26, (0, 0, 0))]},
         events={"release": 14})

    # ---------------------------------------------------------------- air
    anim("air_lance", "Sky Lance: the right arm points up to the sky, then sweeps down at the target ('release' at 9).", 16, "upper",
         {"right_arm": [k(0, (0, 0, 0)), k(5, (-175, 0, 5), ease="ease_out_quad"), k(9, (-75, 0, 0), ease="ease_in_expo"), k(16, (-10, 0, 5))],
          "head": [k(0, (0, 0, 0)), k(5, (-30, 0, 0)), k(9, (10, 0, 0)), k(16, (0, 0, 0))]}, events={"release": 9})
    # decision 120: the Hand Cannon's cutscene is 96 ticks; the palm is laid on slowly, held through the slow motion,
    # the blast ('blast' at 52) goes into the back, and the wind bursts out of the chest ('exit' at 58)
    tremble = [k(30 + 2 * n, (-88 + (1.5 if n % 2 else -1.5), -10, 0)) for n in range(11)]
    anim("air_hand_cannon", "Hand Cannon: the bender lands low behind the target out of the gust, then slowly raises the "
         "right palm and lays it flat on the target's back ('palm' at 26), the left hand bracing the wrist; held, "
         "trembling, through the slow motion; the blast ('blast' at 52) jolts the arm back and the wind leaves the "
         "target's chest ('exit' at 58); the arm stays out, then is let go.", 96, "full",
         {"right_arm": [k(0, (20, 0, 10)), k(10, (10, 0, 8)), k(26, (-88, -10, 0), ease="ease_in_out_quad")] + tremble +
                       [k(52, (-88, -10, 0)), k(54, (-66, -4, 12), ease="ease_out_expo"), k(60, (-72, -5, 10)), k(80, (-78, -6, 6)), k(96, (0, 0, 0))],
          "left_arm": [k(0, (-20, 0, -12)), k(14, (-10, 0, -10)), k(28, (-80, 30, -10), ease="ease_in_out_quad"), k(50, (-82, 32, -8)),
                       k(54, (-58, 18, -16), ease="ease_out_expo"), k(80, (-50, 10, -14)), k(96, (0, 0, 0))],
          "body": [k(0, (14, 0, 0)), k(10, (8, 0, 0)), k(26, (6, 0, 0)), k(50, (12, 0, 0)), k(53, (-9, 0, 0), ease="ease_out_expo"),
                   k(70, (-4, 0, 0)), k(96, (0, 0, 0))],
          "head": [k(0, (10, 0, 0)), k(26, (14, 0, 0)), k(50, (18, 0, 0)), k(54, (-6, 0, 0), ease="ease_out_expo"), k(96, (0, 0, 0))],
          "right_leg": [k(0, (-35, 0, 8)), k(10, (-25, 0, 6)), k(80, (-25, 0, 4)), k(96, (0, 0, 0))],
          "left_leg": [k(0, (25, 0, -8)), k(10, (20, 0, -4)), k(80, (20, 0, -4)), k(96, (0, 0, 0))]},
         events={"palm": 26, "blast": 52, "exit": 58}, blend_in=1)
    arm = [k(0, (0, 0, 0)), k(8, (-90, -25, 0), ease="ease_out_quad"), k(20, (-92, -26, 2)), k(30, (-88, -24, -2)), k(40, (-91, -25, 0))]
    anim("air_tempest_charge", "Tempest Wall charge: both hands come together and push forward, palms pressed, and the bender "
         "stands steady, legs apart, leaning a little into it while the wind gathers (held until let go).", 40, "full",
         {"right_arm": arm, "left_arm": both(arm),
          "right_leg": [k(0, (0, 0, 0)), k(8, (-18, 0, 12)), k(40, (-18, 0, 12))], "left_leg": [k(0, (0, 0, 0)), k(8, (14, 0, -12)), k(40, (14, 0, -12))],
          "body": [k(0, (0, 0, 0)), k(8, (8, 0, 0)), k(40, (8, 0, 0))]}, hold=True)
    arm = [k(0, (-91, -25, 0)), k(3, (-95, -10, 6), ease="ease_out_expo"), k(14, (-92, -12, 4)), k(22, (0, 0, 0))]
    anim("air_tempest_release", "Tempest Wall release: the joined hands thrust out and the wall of wind roars away; the body "
         "is pushed back by it, then recovers.", 22, "full",
         {"right_arm": arm, "left_arm": both(arm), "body": [k(0, (8, 0, 0)), k(3, (-10, 0, 0), ease="ease_out_expo"), k(22, (0, 0, 0))],
          "right_leg": [k(0, (-18, 0, 12)), k(22, (0, 0, 0))], "left_leg": [k(0, (14, 0, -12)), k(22, (0, 0, 0))]})
    # decision 120: the Undertow Strike's cutscene is 90 ticks: reach and grab ('grab' at 12), rip ('pull' at 24), the
    # target crawls in through the slow motion while the fist draws back, then the punch ('punch' at 60)
    anim("air_undertow", "Undertow Strike: the left hand reaches out towards the far target, fingers spread, and the wind "
         "takes hold of it ('grab' at 12); it rips back ('pull' at 24) and the target is dragged in, the right fist cocked "
         "at the hip and the body twisted; through the slow motion the fist draws back further and further; then it drives "
         "straight forward ('punch' at 60) and stays out before the bender lets go.", 90, "full",
         {"left_arm": [k(0, (0, 0, 0)), k(10, (-96, 10, -6), ease="ease_out_quad"), k(22, (-94, 12, -6)), k(26, (-40, 20, -20), ease="ease_in_expo"),
                       k(40, (-20, 15, -25)), k(58, (-10, 12, -28)), k(62, (12, 0, -20), ease="ease_out_expo"), k(90, (0, 0, 0))],
          "right_arm": [k(0, (0, 0, 0)), k(26, (25, 0, 12)), k(40, (35, 0, 15)), k(58, (48, 0, 22), ease="ease_in_out_quad"),
                        k(60, (-94, -8, 0), ease="ease_out_expo"), k(76, (-88, -6, 0)), k(90, (0, 0, 0))],
          "body": [k(0, (0, 0, 0)), k(26, (0, 20, 0)), k(58, (4, 38, 0), ease="ease_in_out_quad"), k(60, (-8, -28, 0), ease="ease_out_expo"),
                   k(76, (-4, -20, 0)), k(90, (0, 0, 0))],
          "head": [k(0, (0, 0, 0)), k(40, (6, -15, 0)), k(58, (8, -30, 0)), k(61, (0, 20, 0), ease="ease_out_expo"), k(90, (0, 0, 0))],
          "right_leg": [k(0, (0, 0, 0)), k(40, (-15, 0, 6)), k(60, (-30, 0, 8), ease="ease_out_expo"), k(90, (0, 0, 0))],
          "left_leg": [k(0, (0, 0, 0)), k(40, (14, 0, -6)), k(60, (24, 0, -8), ease="ease_out_expo"), k(90, (0, 0, 0))]},
         events={"grab": 12, "pull": 24, "punch": 60}, blend_in=2)

    # ---------------------------------------------------------------- fire
    anim("fire_geyser", "Fire Geyser: the right palm presses down towards the ground, then sweeps up hard ('release' at 9) "
         "as the fire roars out.", 16, "upper",
         {"right_arm": [k(0, (0, 0, 0)), k(5, (-40, 0, 20), ease="ease_out_quad"), k(9, (-170, 0, 10), ease="ease_out_expo"), k(16, (-20, 0, 10))],
          "left_arm": [k(0, (0, 0, 0)), k(5, (10, 0, -20)), k(16, (0, 0, 0))],
          "body": [k(0, (0, 0, 0)), k(5, (12, 0, 0)), k(9, (-8, 0, 0)), k(16, (0, 0, 0))]}, events={"release": 9})

    # ---------------------------------------------------------------- earth
    r_leg, l_leg = stomp_legs(4, 8, 18)
    arm = [k(0, (0, 0, 0)), k(4, (20, 0, 30)), k(8, (-80, 0, 45), ease="ease_out_expo"), k(12, (-120, 0, 30)), k(18, (-40, 0, 20))]
    anim("earth_boulders", "Boulder Storm: a stamp ('release' at 8) and both arms heave up and out, raising the four boulders.",
         18, "full", {"right_leg": r_leg, "left_leg": l_leg, "right_arm": arm, "left_arm": both(arm)}, events={"release": 8})
    r_leg, l_leg = stomp_legs(3, 6, 14)
    anim("earth_spikes", "Earth Spikes: a quick stamp ('release' at 6), the right fist punching up from low to high.", 14, "full",
         {"right_leg": r_leg, "left_leg": l_leg,
          "right_arm": [k(0, (0, 0, 0)), k(3, (30, 0, 20)), k(6, (-150, 0, 10), ease="ease_out_expo"), k(14, (-30, 0, 10))]},
         events={"release": 6})
    r_leg, l_leg = stomp_legs(5, 8, 18)
    arm = [k(0, (0, 0, 0)), k(5, (-60, 0, 20)), k(8, (-140, 0, 20), ease="ease_out_expo"), k(18, (-20, 0, 10))]
    anim("earth_duel", "Fair Duel: the right arm points at the opponent, a stamp ('release' at 8), and both arms rise as the "
         "platform carries them up.", 18, "full",
         {"right_leg": r_leg, "left_leg": l_leg, "right_arm": arm, "left_arm": both(arm)}, events={"release": 8})
    arm = [k(0, (0, 0, 0)), k(6, (-15, 0, 85), ease="ease_out_quad"), k(18, (-20, 0, 90)), k(22, (-90, -35, 0), ease="ease_in_expo"),
           k(26, (-88, -32, 2)), k(32, (0, 0, 0))]
    anim("earth_walls", "Crushing Walls: both arms swing out wide to the sides as the walls tear up ('rise' at 6), held, then "
         "clap together in front ('release' at 22) and the walls slam.", 32, "full",
         {"right_arm": arm, "left_arm": both(arm),
          "body": [k(0, (0, 0, 0)), k(6, (-4, 0, 0)), k(22, (10, 0, 0), ease="ease_in_expo"), k(32, (0, 0, 0))],
          "right_leg": [k(0, (0, 0, 0)), k(6, (-12, 0, 14)), k(26, (-12, 0, 14)), k(32, (0, 0, 0))],
          "left_leg": [k(0, (0, 0, 0)), k(6, (10, 0, -14)), k(26, (10, 0, -14)), k(32, (0, 0, 0))]},
         events={"rise": 6, "release": 22})
    print(f"wrote {len(list(OUT.glob('*.json')))} elite animations")


if __name__ == "__main__":
    main()
