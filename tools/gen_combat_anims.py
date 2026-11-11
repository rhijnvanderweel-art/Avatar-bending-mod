"""Generates the Stone Fists and Fire Daggers animations (guard, strikes, block) with attached shoulders, and the beam clash's struggle."""
import json, math, sys
from pathlib import Path
OUT = Path(__file__).resolve().parent.parent / "src/main/resources/data/avatarbending/bending_animation"
HEAD = "Rotations in degrees (x = pitch: negative lifts an arm/leg forward, y = yaw: positive turns towards the player's right, z = roll), pos in model pixels (z negative = forward), t in ticks. attach_arms: the shoulders follow the torso's twist and arm yaw is relative to the torso."

def k(t, rot, pos=None, ease=None):
    d = {"t": t, "rot": rot}
    if pos: d["pos"] = pos
    if ease: d["ease"] = ease
    return d

def write(path, comment, length, layer, bones, **extra):
    d = {"_comment": HEAD + " " + comment, "length": length, "layer": layer, "attach_arms": True}
    d.update(extra)
    d["bones"] = bones
    p = OUT / f"{path}.json"
    old = json.loads(p.read_text()) if p.exists() else {}
    for key in ("events", "cues"):
        if key in old and key not in d: d[key] = old[key]
    p.write_text(json.dumps(d, indent=2) + "\n")

# ---------------------------------------------------------------- Stone Fists
# orthodox boxer's guard: left side forward, both fists up in front of the chin, a slow heavy bounce
G_BODY = [6, 14, 0]
G_R = [-130, -30, 8]     # rear (right) fist up at the chin
G_L = [-118, 12, -8]    # lead (left) fist a little further out
G_RL = [10, 6, 3]        # right leg back
G_LL = [-14, 6, -3]      # left leg forward

def guard_bones(bob=0.0):
    return {
        "body": G_BODY, "right_arm": G_R, "left_arm": G_L, "right_leg": G_RL, "left_leg": G_LL, "bob": bob}

def stone_fists():
    write("earth/stone_fists_loop", "Stone Fists guard (loop): an orthodox boxer's guard, heavy stone fists up in front of the chin, a slow bounce.", 24, "upper", {
        "body": [k(0, G_BODY), k(12, [8, 12, 0], ease="ease_in_out_sine"), k(24, G_BODY, ease="ease_in_out_sine")],
        "right_arm": [k(0, G_R), k(12, [-126, -28, 10], ease="ease_in_out_sine"), k(24, G_R, ease="ease_in_out_sine")],
        "left_arm": [k(0, G_L), k(12, [-114, 14, -10], ease="ease_in_out_sine"), k(24, G_L, ease="ease_in_out_sine")],
        "right_leg": [k(0, G_RL)], "left_leg": [k(0, G_LL)],
    }, loop=True, blend_in=3, blend_out=4)
    # 1: right cross: load the rear hip (torso turns right), then the torso snaps left and the right fist drives straight out
    write("earth/stone_fists_combo_1", "Stone Fists 1: right cross. The torso loads back, then snaps round as the right fist drives straight out ('hit'), and returns to the guard.", 9, "overlay", {
        "body": [k(0, G_BODY), k(2, [4, 22, 0], ease="ease_out_quad"), k(4, [10, -24, 0], ease="ease_out_expo"), k(5, [10, -26, 0]), k(9, G_BODY, ease="ease_in_out_quad")],
        "right_arm": [k(0, G_R), k(2, [-124, -34, 10], [0, 0, 1.5], "ease_out_quad"), k(4, [-94, 14, 0], [0, 0, -2.5], "ease_out_expo"), k(5, [-94, 14, 0], [0, 0, -2.5]), k(9, G_R, ease="ease_in_out_quad")],
        "root": [k(0, [0, 0, 0]), k(4, [0, 0, 0], [0, 0, -1.5], "ease_out_expo"), k(9, [0, 0, 0], ease="ease_in_out_quad")],
        "right_leg": [k(0, G_RL), k(4, [16, 2, 3], ease="ease_out_expo"), k(9, G_RL, ease="ease_in_out_quad")],
    }, blend_in=1, blend_out=3)
    # 2: left hook: the torso turns right, the lead arm sweeps round level at head height
    write("earth/stone_fists_combo_2", "Stone Fists 2: left hook. The lead arm swings out wide, then the torso whips round and the fist sweeps across at head height ('hit').", 9, "overlay", {
        "body": [k(0, G_BODY), k(2, [6, -10, 0], ease="ease_out_quad"), k(4, [8, 40, 0], ease="ease_out_expo"), k(5, [8, 42, 0]), k(9, G_BODY, ease="ease_in_out_quad")],
        "left_arm": [k(0, G_L), k(2, [-92, -48, -40], ease="ease_out_quad"), k(4, [-96, 6, -16], [0, 0, -1], "ease_out_expo"), k(5, [-96, 8, -14], [0, 0, -1]), k(9, G_L, ease="ease_in_out_quad")],
        "left_leg": [k(0, G_LL), k(4, [-10, 18, -3], ease="ease_out_expo"), k(9, G_LL, ease="ease_in_out_quad")],
    }, blend_in=1, blend_out=3)
    # 3: right uppercut: dip low, then drive up through the target, rising onto the toes
    write("earth/stone_fists_combo_3", "Stone Fists 3: right uppercut (finisher). A deep dip with the fist low, then the whole body drives up and the fist rises through the target ('hit'), lifting it.", 13, "overlay", {
        "body": [k(0, G_BODY), k(3, [22, 24, 0], ease="ease_out_quad"), k(6, [-10, -22, 0], ease="ease_out_expo"), k(8, [-12, -24, 0]), k(13, G_BODY, ease="ease_in_out_quad")],
        "right_arm": [k(0, G_R), k(3, [-24, -4, 12], [0, 1, 0], "ease_out_quad"), k(6, [-150, -8, 4], [0, -1.5, -1], "ease_out_expo"), k(8, [-158, -6, 2], [0, -1.5, -1]), k(13, G_R, ease="ease_in_out_quad")],
        "root": [k(0, [0, 0, 0]), k(3, [0, 0, 0], [0, 2.5, 0], "ease_out_quad"), k(6, [0, 0, 0], [0, -1.5, -1], "ease_out_expo"), k(8, [0, 0, 0], [0, -1.5, -1]), k(13, [0, 0, 0], ease="ease_in_out_quad")],
        "right_leg": [k(0, G_RL), k(3, [-20, 2, 3], ease="ease_out_quad"), k(6, [14, 2, 3], ease="ease_out_expo"), k(13, G_RL, ease="ease_in_out_quad")],
        "left_leg": [k(0, G_LL), k(3, [-30, 6, -3], ease="ease_out_quad"), k(6, [-6, 6, -3], ease="ease_out_expo"), k(13, G_LL, ease="ease_in_out_quad")],
    }, blend_in=1, blend_out=3)
    write("earth/stone_fists_block", "Stone Fists block (held): both stone forearms raised in front of the face, the torso hunched behind them, the head tucked.", 6, "overlay", {
        "body": [k(0, G_BODY), k(3, [16, 0, 0], ease="ease_out_quad")],
        "right_arm": [k(0, G_R), k(3, [-150, -22, 22], ease="ease_out_quad")],
        "left_arm": [k(0, G_L), k(3, [-150, 22, -22], ease="ease_out_quad")],
        "head": [k(0, [0, 0, 0]), k(3, [14, 0, 0], ease="ease_out_quad")],
    }, hold=True, blend_in=1, blend_out=3)

if __name__ == "__main__":
    stone_fists()

def stone_fists_on_off():
    write("earth/stone_fists_on", "Stone Fists on: fists punched down at the ground, the rock climbs the forearms, then up into the boxer's guard ('ready').", 10, "upper", {
        "right_arm": [k(0, [0, 0, 0]), k(3, [-10, 0, 10], ease="ease_out_quad"), k(5, [24, 0, 8], ease="ease_in_quad"), k(10, G_R, ease="ease_out_back")],
        "left_arm": [k(0, [0, 0, 0]), k(3, [-10, 0, -10], ease="ease_out_quad"), k(5, [24, 0, -8], ease="ease_in_quad"), k(10, G_L, ease="ease_out_back")],
        "body": [k(0, [0, 0, 0]), k(5, [16, 0, 0], ease="ease_out_quad"), k(10, G_BODY, ease="ease_in_out_quad")],
        "right_leg": [k(0, [0, 0, 0]), k(10, G_RL, ease="ease_in_out_quad")],
        "left_leg": [k(0, [0, 0, 0]), k(10, G_LL, ease="ease_in_out_quad")],
    }, hold=True, blend_in=2, blend_out=3)
    write("earth/stone_fists_off", "Stone Fists off: the guard drops, the arms hang and shake the rock off.", 12, "upper", {
        "right_arm": [k(0, G_R), k(3, [6, 0, 14], ease="ease_in_quad"), k(6, [-6, 0, 8]), k(9, [4, 0, 10]), k(12, [0, 0, 0])],
        "left_arm": [k(0, G_L), k(3, [6, 0, -14], ease="ease_in_quad"), k(6, [-6, 0, -8]), k(9, [4, 0, -10]), k(12, [0, 0, 0])],
        "body": [k(0, G_BODY), k(3, [10, 0, 0], ease="ease_out_quad"), k(12, [0, 0, 0], ease="ease_in_out_quad")],
        "right_leg": [k(0, G_RL), k(6, [0, 0, 0], ease="ease_in_out_quad")],
        "left_leg": [k(0, G_LL), k(6, [0, 0, 0], ease="ease_in_out_quad")],
    }, blend_in=1, blend_out=3)

# ---------------------------------------------------------------- Fire Daggers
# Decision 125: knives, not fists. The blades are not fixed in the fists: every pose also says where each blade points
# (the pose layer's blade tracks, drawn by client/render/DaggerVisuals):
#   swing   0 = the blade runs on along the arm, 90 = straight out of the fist, towards 180 = back along the forearm
#   plane   which side of the fist it swings to: 0 the little-finger side (a reverse, ice-pick grip), 90 the outside of
#           the arm, 180 the thumb side (a forward grip)
#   stretch, flare   how much longer and hotter than at rest
# In the guard the blades trail back along the outside of the forearms, like in the owner's reference picture. For a
# stab the blade whips round to point at the target and *stays* on it while the arm comes round behind it: a Minecraft
# arm cannot bend, so a thrust is the arm swinging up from the hip; with the blade held level in a forward grip
# (swing = 90 minus the arm's lift) the point travels straight into the target instead of sweeping like a punch.
# The combo is four stabs: a quick lead-hand stab, a deep lunge off the rear hand, an overhand plunge in a reverse
# grip, and a finisher that drives both blades in and tears them apart sideways.
# Every pose is a whole-body pose and all bones share the keyframe times, so the torso twist, the arms, the step and the
# blades move together. The torso and the legs are additive: on a standing player that is the same as setting them, but
# a walking (or sneaking, riding) bender keeps vanilla's leg motion under the stance instead of sliding along with
# frozen legs. The legs move with the hips when the torso leans, so the torso never comes away from them. Poses were
# checked with tools/pose_preview.py (it draws the blades the way DaggerVisuals places them).

TRAIL = (152, 62, 0, 0, 0)   # at rest: back along the outside of the forearm (DaggerVisuals.REST)

def level(arm_pitch, stretch=0.0, flare=0.0, tilt=0.0):
    """A forward-grip blade held level (pointing where the bender faces) whatever the arm's lift; tilt raises its point."""
    return (90 + arm_pitch + tilt, 180, 0, stretch, flare)

def dpose(body, r, l, rl, ll, root=(0, 0, 0), rp=(0, 0, 0), lp=(0, 0, 0), rb=TRAIL, lb=TRAIL):
    return {"body": body, "right_arm": r, "left_arm": l, "right_leg": rl, "left_leg": ll, "root": root, "rp": rp, "lp": lp,
            "right_blade": rb, "left_blade": lb}

def hips(body):
    """Leg offset that keeps the hips under the torso's bottom when it leans (the torso turns about the neck)."""
    p, y = math.radians(body[0]), math.radians(body[1])
    return [round(12 * math.sin(p) * math.sin(y), 2), round(12 * (math.cos(p) - 1), 2), round(12 * math.sin(p) * math.cos(y), 2)]

D_BONES = ("body", "right_arm", "left_arm", "right_leg", "left_leg", "root", "right_blade", "left_blade")

def timeline(frames, bones=D_BONES):
    """frames: (t, pose, ease) -> bone tracks with a key per frame."""
    out = {b: [] for b in bones}
    for t, ps, ease in frames:
        for b in bones:
            if b == "root":
                rot, pos = [0, 0, 0], list(ps["root"])
            elif b in ("right_leg", "left_leg"):
                rot, pos = ps[b], hips(ps["body"])
            elif b in ("right_arm", "left_arm"):
                rot, pos = ps[b], list(ps["rp" if b == "right_arm" else "lp"])
            elif b in ("right_blade", "left_blade"):
                rot, pos = ps[b][:3], [ps[b][3], ps[b][4], 0]
            else:
                rot, pos = ps[b], None
            out[b].append(k(t, list(rot), pos if pos and any(pos) else None, ease))
    return out

D_ADD = ["body", "right_leg", "left_leg"]
D_RL = [9, 8, 4]       # rear (right) leg back, toes out
D_LL = [-12, 4, -3]    # lead (left) leg forward
G_RA, G_LA = [-108, -28, 8], [-98, -4, -6]
GUARD = dpose([6, 18, 0], G_RA, G_LA, D_RL, D_LL)
# the guard breathes: a light bounce, and the blades sway a little on the forearms
GUARD_B = dpose([8, 16, 0], [-105, -26, 10], [-95, -3, -8], D_RL, D_LL, root=(0, 0.5, 0),
                rb=(146, 66, 0, 0.04, 0.15), lb=(157, 58, 0, 0.04, 0.15))
REST = dpose([0, 0, 0], [0, 0, 0], [0, 0, 0], [0, 0, 0], [0, 0, 0], rb=(40, 90, 0, 0, 0), lb=(40, 90, 0, 0, 0))

def fire_daggers():
    write("fire/fire_daggers_loop", "Fire Daggers guard (loop): a knife fighter's guard, left side forward, the lead fist out in front and the rear fist by the chin, a blade of fire trailing back along the outside of each forearm, bouncing lightly on the balls of the feet while the blades sway.", 16, "upper",
        timeline([(0, GUARD, None), (8, GUARD_B, "ease_in_out_sine"), (16, GUARD, "ease_in_out_sine")]),
        loop=True, blend_in=3, blend_out=4, additive=D_ADD)
    flick = dpose([0, 0, 0], [14, 0, 26], [14, 0, -26], [0, 0, 0], [0, 0, 0], rb=(20, 90, 0, 0.3, 1.0), lb=(20, 90, 0, 0.3, 1.0))
    write("fire/fire_daggers_start", "Fire Daggers on: the hands flick down and out and the blades shoot out of the fists, then the fists come up into the guard as the blades swing back along the forearms ('ready').", 8, "upper",
        timeline([(0, REST, None), (3, flick, "ease_out_quad"), (8, GUARD, "ease_out_quart")]),
        hold=True, blend_in=2, blend_out=3, additive=D_ADD, events={"ready": 8}, cues={"start": "fire.daggers_on"})
    snuff = dpose([2, 6, 0], [-20, 0, 38], [-20, 0, -38], [4, 4, 2], [-6, 2, -2], rb=(30, 90, 0, 0.2, 0.6), lb=(30, 90, 0, 0.2, 0.6))
    write("fire/fire_daggers_end", "Fire Daggers off: the arms flick out and down and the blades whip forward and go out.", 8, "upper",
        timeline([(0, GUARD, None), (3, snuff, "ease_out_quad"), (8, REST, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, cues={"start": "fire.daggers_off"})

    # 1: lead stab (left hand). The lead shoulder dips back as the blade whips round to point forward, then the
    # shoulder drives through and the point goes straight into the target ('hit'); a fast in-and-out.
    wind = dpose([4, 6, 0], G_RA, [-64, 4, -6], [10, 8, 4], [-10, 4, -3], root=(0, 0.3, 0.5), lp=(0, 0, 1.8),
                 lb=level(-64, 0.0, 0.5))
    stab = dpose([11, 38, 0], [-112, -34, 8], [-90, -20, 0], [15, 8, 4], [-22, 4, -3], root=(0, 0.5, -1.8), lp=(0, 0, -2.6),
                 lb=level(-90, 0.32, 1.0))
    back = dpose([9, 32, 0], [-110, -32, 8], [-89, -18, 0], [14, 8, 4], [-20, 4, -3], root=(0, 0.5, -1.4), lp=(0, 0, -1.4),
                 lb=level(-89, 0.1, 0.5))
    write("fire/fire_daggers_combo_1", "Fire Daggers 1: lead stab. The lead blade whips round to point forward, then the lead shoulder drives through and the point goes straight in ('hit'); a fast in-and-out.", 8, "overlay",
        timeline([(0, GUARD, None), (1.5, wind, "ease_out_quad"), (3, stab, "ease_out_expo"), (4.5, back, "linear"), (8, GUARD, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, events={"hit": 3}, cues={"hit": "fire.dagger_stab"})

    # 2: lunge (right hand). The rear hand drops to the hip with its blade level in a forward grip while the hips coil,
    # then the whole body lunges off the rear leg and the hips whip round: the blade goes in low, to the hilt ('hit').
    coil = dpose([2, 36, 0], [12, -6, 6], [-106, -14, -8], [4, 8, 4], [-16, 4, -3], root=(0, 0.9, 0.8), rp=(0, 0, 1.0),
                 rb=level(12, 0.0, 0.5))
    lunge = dpose([15, -26, 0], [-80, 5, 0], [-110, 22, -8], [28, 8, 4], [-32, 4, -3], root=(0, 1.4, -3.2), rp=(0, 0, -2.6),
                  rb=level(-80, 0.38, 1.0))
    sink = dpose([16, -29, 0], [-82, 5, 0], [-110, 24, -8], [28, 8, 4], [-32, 4, -3], root=(0, 1.5, -3.3), rp=(0, 0, -2.2),
                 rb=level(-82, 0.2, 0.7))
    write("fire/fire_daggers_combo_2", "Fire Daggers 2: lunge. The rear hand drops to the hip, its blade level, the hips coil; then a lunge off the rear leg drives the blade in low and deep ('hit').", 10, "overlay",
        timeline([(0, GUARD, None), (2, coil, "ease_out_quad"), (4, lunge, "ease_out_expo"), (5.5, sink, "linear"), (10, GUARD, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, events={"lunge": 2, "hit": 4}, cues={"hit": "fire.dagger_stab"})

    # 3: plunge (left hand). The lead hand goes up over the head and the blade flips into a reverse grip, the body
    # rising onto the toes; then the weight drops and the blade comes down point first, over the target's guard ('hit').
    rise = dpose([-7, 6, 0], [-96, -24, 8], [-170, -4, -8], [4, 8, 4], [-6, 4, -3], root=(0, -0.9, 0.6),
                 lb=(96, 0, 0, 0.1, 0.6))
    down = dpose([21, 36, 0], [-104, -34, 8], [-74, -18, 0], [20, 8, 4], [-26, 4, -3], root=(0, 1.7, -2.0), lp=(0, 0.6, -2.2),
                 lb=(70, 0, 0, 0.34, 1.0))
    bury = dpose([24, 40, 0], [-104, -34, 8], [-64, -18, 0], [20, 8, 4], [-26, 4, -3], root=(0, 1.9, -2.1), lp=(0, 0.8, -2.0),
                 lb=(80, 0, 0, 0.2, 0.7))
    write("fire/fire_daggers_combo_3", "Fire Daggers 3: plunge. The lead hand goes up over the head as its blade flips into a reverse grip; then the weight drops and the blade comes down point first ('hit').", 11, "overlay",
        timeline([(0, GUARD, None), (2.5, rise, "ease_out_quad"), (5, down, "ease_in_quad"), (6.5, bury, "ease_out_quad"), (11, GUARD, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, events={"hit": 5}, cues={"hit": "fire.dagger_plunge"})

    # 4: the finisher. The bender squares up and sinks, both blades drawn back to the hips and flaring; then a long
    # lunge drives both in side by side ('hit'), and the arms tear apart, ripping the blades out to the sides.
    gather = dpose([-6, 0, 0], [16, 5, 8], [16, -5, -8], [12, 10, 6], [-22, 4, -5], root=(0, 2.3, 1.4), rp=(0, 0, 1.0), lp=(0, 0, 1.0),
                   rb=level(16, 0.15, 0.7), lb=level(16, 0.15, 0.7))
    drive = dpose([18, 0, 0], [-84, -13, 0], [-84, 13, 0], [31, 8, 4], [-35, 4, -3], root=(0, 1.7, -3.8), rp=(0, 0, -3.0), lp=(0, 0, -3.0),
                  rb=level(-84, 0.6, 1.0), lb=level(-84, 0.6, 1.0))
    hold = dpose([19, 0, 0], [-85, -13, 0], [-85, 13, 0], [31, 8, 4], [-35, 4, -3], root=(0, 1.7, -3.9), rp=(0, 0, -3.0), lp=(0, 0, -3.0),
                 rb=level(-85, 0.5, 1.0), lb=level(-85, 0.5, 1.0))
    rip = dpose([10, 0, 0], [-82, 54, -6], [-82, -54, 6], [26, 8, 4], [-30, 4, -3], root=(0, 1.3, -3.0), rp=(0, 0, -1.0), lp=(0, 0, -1.0),
                rb=(64, 100, 0, 0.4, 0.9), lb=(64, 100, 0, 0.4, 0.9))
    spent = dpose([5, 8, 0], [-70, 40, 8], [-70, -36, -8], [16, 8, 4], [-20, 4, -3], root=(0, 0.8, -1.6),
                  rb=(112, 82, 0, 0.1, 0.4), lb=(112, 82, 0, 0.1, 0.4))
    write("fire/fire_daggers_combo_4", "Fire Daggers 4: the finisher. The bender squares up and sinks with both blades drawn back to the hips and flaring, then a long lunge drives both in side by side ('hit') and the arms tear apart, ripping the blades out sideways.", 17, "overlay",
        timeline([(0, GUARD, None), (3.5, gather, "ease_out_quad"), (7, drive, "ease_out_expo"), (8.5, hold, "linear"), (10.5, rip, "ease_out_quart"),
                  (13, spent, "ease_in_out_sine"), (17, GUARD, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, events={"lunge": 4, "hit": 7, "rip": 9}, cues={"hit": "fire.dagger_finisher", "rip": "fire.dagger_rip"})

# ---------------------------------------------------------------- beam clash
# Decision 125: the two benders in a beam clash play the struggle (combat/BeamClash picks the animation from how the
# clash stands). All of them are overlays over the beam's own animation and pose the whole body; the arms follow the
# look (aim_arms), so the hands stay on the beam whether the other bender stands higher or lower.

def cpose(body, r, l, rl, ll, root=(0, 0, 0), rp=(0, 0, 0), lp=(0, 0, 0), head=(0, 0, 0)):
    return {"body": body, "right_arm": r, "left_arm": l, "right_leg": rl, "left_leg": ll, "root": root, "rp": rp, "lp": lp, "head": head}

C_BONES = ("head", "body", "right_arm", "left_arm", "right_leg", "left_leg", "root")

def ctimeline(frames):
    out = {b: [] for b in C_BONES}
    for t, ps, ease in frames:
        for b in C_BONES:
            if b == "root":
                rot, pos = [0, 0, 0], list(ps["root"])
            elif b in ("right_leg", "left_leg"):
                rot, pos = ps[b], hips(ps["body"])
            elif b in ("right_arm", "left_arm"):
                rot, pos = ps[b], list(ps["rp" if b == "right_arm" else "lp"])
            else:
                rot, pos = ps[b], None
            out[b].append(k(t, list(rot), pos if pos and any(pos) else None, ease))
    return out

def clash():
    C_ADD = ["head"]
    # braced: feet apart, leaning into the beam, both palms on it, the whole body trembling with the strain
    hold_a = cpose([10, 0, 0], [-86, -10, 2], [-86, 10, -2], [22, 6, 3], [-20, -4, -3], root=(0, 1.0, 0))
    hold_b = cpose([11.5, 1.5, 0], [-88.5, -11, 2], [-83.5, 11, -2], [22, 6, 3], [-20, -4, -3], root=(0.2, 1.15, 0.25))
    write("common/clash_hold", "Beam clash, even (loop): braced with the feet apart, leaning into the beam with both palms on it, the whole body trembling with the strain.", 6, "overlay",
        ctimeline([(0, hold_a, None), (3, hold_b, "ease_in_out_sine"), (6, hold_a, "ease_in_out_sine")]),
        loop=True, blend_in=4, blend_out=4, aim_arms=True, additive=C_ADD)
    # ahead: leaning far in and walking the beam forward, a shove with every step
    drive_a = cpose([18, 0, 0], [-90, -7, 0], [-90, 7, 0], [30, 6, 3], [-28, -4, -3], root=(0, 0.8, -1.6), rp=(0, 0, -1.2), lp=(0, 0, -1.2), head=(-6, 0, 0))
    drive_b = cpose([22, 0, 0], [-91, -6, 0], [-91, 6, 0], [33, 6, 3], [-31, -4, -3], root=(0, 1.05, -2.5), rp=(0, 0, -2.3), lp=(0, 0, -2.3), head=(-9, 0, 0))
    write("common/clash_drive", "Beam clash, ahead (loop): leaning far in with the arms locked out, driving the beam forward with a shove every half second.", 10, "overlay",
        ctimeline([(0, drive_a, None), (4, drive_b, "ease_out_quad"), (10, drive_a, "ease_in_out_sine")]),
        loop=True, blend_in=5, blend_out=4, aim_arms=True, additive=C_ADD)
    # behind: bent backwards under the other beam, the front leg braced far out, the arms shaking, the head ducked aside
    buckle_a = cpose([-14, 4, 0], [-100, -16, 6], [-104, 14, -6], [8, 8, 5], [-34, -4, -3], root=(0, 1.9, 1.6), rp=(0, 0, 1.0), lp=(0, 0, 1.0), head=(12, 10, 0))
    buckle_b = cpose([-17.5, -3, 0], [-95, -12, 9], [-109, 18, -9], [10, 8, 5], [-36, -4, -3], root=(0.35, 2.15, 1.95), rp=(0, 0, 1.3), lp=(0, 0, 0.8), head=(16, 15, 0))
    write("common/clash_buckle", "Beam clash, behind (loop): bent backwards under the other beam, the front leg braced far out, the arms shaking hard and the head ducked aside.", 5, "overlay",
        ctimeline([(0, buckle_a, None), (2.5, buckle_b, "ease_in_out_sine"), (5, buckle_a, "ease_in_out_sine")]),
        loop=True, blend_in=5, blend_out=4, aim_arms=True, additive=C_ADD)
    # won: one last thrust with the whole body behind it, held while the blast goes through, then straightening up
    thrust = cpose([26, 0, 0], [-92, -4, 0], [-92, 4, 0], [36, 6, 3], [-34, -4, -3], root=(0, 1.2, -3.4), rp=(0, 0, -3.2), lp=(0, 0, -3.2), head=(-12, 0, 0))
    thrust_b = cpose([27, 0, 0], [-93, -4, 0], [-93, 4, 0], [36, 6, 3], [-34, -4, -3], root=(0, 1.25, -3.5), rp=(0, 0, -3.2), lp=(0, 0, -3.2), head=(-12, 0, 0))
    ease_up = cpose([6, 0, 0], [-58, -14, 6], [-58, 14, -6], [12, 4, 2], [-12, -2, -2], root=(0, 0.3, -1.2))
    rest = cpose([0, 0, 0], [0, 0, 0], [0, 0, 0], [0, 0, 0], [0, 0, 0])
    write("common/clash_win", "Beam clash won: one last thrust with the whole body behind it, held while the blast goes through, then straightening up as the arms come down.", 26, "overlay",
        ctimeline([(0, drive_a, None), (3, thrust, "ease_out_expo"), (11, thrust_b, "linear"), (19, ease_up, "ease_in_out_sine"), (26, rest, "ease_in_out_quad")]),
        blend_in=2, blend_out=4, aim_arms=True, additive=C_ADD)
    # lost: the blast takes them off their feet, arms flung up and out, the body arched back
    blown = cpose([-32, 0, 0], [-150, 34, 24], [-150, -34, -24], [-30, 8, 6], [-44, -6, -5], root=(0, -1.5, 3.5), head=(-22, 0, 0))
    flail = cpose([-24, 6, 0], [-70, 50, 30], [-82, -50, -30], [-16, 8, 6], [-28, -6, -5], root=(0, -0.5, 4.5), head=(-12, 6, 0))
    write("common/clash_lose", "Beam clash lost: the blast takes them off their feet, the arms flung up and out and the body arched back, then flailing as they are thrown.", 20, "overlay",
        ctimeline([(0, buckle_a, None), (3, blown, "ease_out_expo"), (10, flail, "ease_in_out_sine"), (20, rest, "ease_in_out_quad")]),
        blend_in=1, blend_out=4, additive=C_ADD)

if __name__ == "__main__":
    stone_fists_on_off()
    fire_daggers()
    clash()
