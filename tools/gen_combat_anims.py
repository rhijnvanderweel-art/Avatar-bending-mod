"""Generates the Stone Fists and Fire Daggers animations (guard, strikes, block) with attached shoulders."""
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
# In third person the blade comes out of the end of the fist and runs on along the arm, leaning 10 degrees towards the
# thumb (client/render/DaggerLayer), so it points where the arm points: the guard holds the fists up like Stone Fists
# (lead fist out in front, rear fist under the chin) and both blades point forward at the opponent, the slashes sweep
# the blade with the arm from high over the shoulder down through the centre, and the thrust drives the arms (and
# blades) straight forward. Arm angles were aimed at fist positions and checked for arms or blades through the head or
# torso with tools/pose_preview.py (--blade draws the blades the way DaggerLayer does). Every pose is a whole-body pose
# and all bones share the keyframe times, so the torso twist, the arms and the step move together. The torso and the
# legs are additive: on a standing player that is the same as setting them, but a walking (or sneaking, riding) bender
# keeps vanilla's leg motion under the stance instead of sliding along with frozen legs. The legs move with the hips
# when the torso leans, so the torso never comes away from them.

def dpose(body, r, l, rl, ll, root=(0, 0, 0), rp=(0, 0, 0), lp=(0, 0, 0)):
    return {"body": body, "right_arm": r, "left_arm": l, "right_leg": rl, "left_leg": ll, "root": root, "rp": rp, "lp": lp}

def hips(body):
    """Leg offset that keeps the hips under the torso's bottom when it leans (the torso turns about the neck)."""
    p, y = math.radians(body[0]), math.radians(body[1])
    return [round(12 * math.sin(p) * math.sin(y), 2), round(12 * (math.cos(p) - 1), 2), round(12 * math.sin(p) * math.cos(y), 2)]

def timeline(frames, bones=("body", "right_arm", "left_arm", "right_leg", "left_leg", "root")):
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
            else:
                rot, pos = ps[b], None
            out[b].append(k(t, list(rot), pos if pos and any(pos) else None, ease))
    return out

D_ADD = ["body", "right_leg", "left_leg"]
D_RL = [9, 8, 4]       # rear (right) leg back, toes out
D_LL = [-12, 4, -3]    # lead (left) leg forward
GUARD = dpose([5, 16, 0], [-102, -27, 8], [-100, -3, -6], D_RL, D_LL)
GUARD_B = dpose([7, 14, 0], [-99, -25, 10], [-97, -2, -8], D_RL, D_LL, root=(0, 0.5, 0))
REST = dpose([0, 0, 0], [0, 0, 0], [0, 0, 0], [0, 0, 0], [0, 0, 0])

def fire_daggers():
    write("fire/fire_daggers_loop", "Fire Daggers guard (loop): a fighter's guard, left side forward, the lead fist out in front and the rear fist under the chin, both fire blades pointing forward at the opponent, bouncing lightly on the balls of the feet.", 16, "upper",
        timeline([(0, GUARD, None), (8, GUARD_B, "ease_in_out_sine"), (16, GUARD, "ease_in_out_sine")]),
        loop=True, blend_in=3, blend_out=4, additive=D_ADD)
    flick = dpose([0, 0, 0], [14, 0, 26], [14, 0, -26], [0, 0, 0], [0, 0, 0])
    write("fire/fire_daggers_start", "Fire Daggers on: the hands flick down and out as the blades ignite, then come up into the guard ('ready').", 8, "upper",
        timeline([(0, REST, None), (3, flick, "ease_out_quad"), (8, GUARD, "ease_out_quart")]),
        hold=True, blend_in=2, blend_out=3, additive=D_ADD, events={"ready": 8}, cues={"start": "fire.daggers_on"})
    snuff = dpose([2, 6, 0], [-20, 0, 38], [-20, 0, -38], [4, 4, 2], [-6, 2, -2])
    write("fire/fire_daggers_end", "Fire Daggers off: the arms flick out and down, snuffing the blades.", 8, "upper",
        timeline([(0, GUARD, None), (3, snuff, "ease_out_quad"), (8, REST, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, cues={"start": "fire.daggers_off"})
    # 1: right slash (rear hand): the rear hip loads with the right blade cocked high over the shoulder and the lead fist
    # pulled in to the chin, then the torso whips round to the left and the blade cuts diagonally down through the centre
    # line ('hit'), following through low on the left
    wind = dpose([2, 36, 0], [-141, 55, 15], [-104, -18, -8], [12, 8, 4], [-8, 4, -3], root=(0, 0, 0.6))
    cut = dpose([8, -14, 0], [-87, -5, 0], [-99, 29, -10], [16, 6, 4], [-14, 4, -3], root=(0, 0.3, -1.2))
    follow = dpose([12, -32, 0], [-50, -25, -10], [-97, 44, -10], [16, 6, 4], [-14, 4, -3], root=(0, 0.3, -1.2))
    write("fire/fire_daggers_combo_1", "Fire Daggers 1: right slash. The rear hip loads with the right blade cocked high over the shoulder, then the torso whips round and the blade cuts diagonally down through the centre ('hit'), following through low on the left.", 9, "overlay",
        timeline([(0, GUARD, None), (2.5, wind, "ease_out_quad"), (4, cut, "ease_in_quad"), (5.5, follow, "ease_out_quad"), (9, GUARD, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, events={"hit": 4}, cues={"hit": "fire.dagger_swing"})
    # 2: left slash (lead hand): the mirror image, the torso turning back to the right into the cut
    wind = dpose([2, -10, 0], [-101, -10, 8], [-144, -102, -15], [8, 8, 4], [-6, 4, -3], root=(0, 0, 0.6))
    cut = dpose([8, 36, 0], [-97, -44, 10], [-87, -18, 0], [12, 8, 4], [-16, 8, -3], root=(0, 0.3, -1.2))
    follow = dpose([12, 50, 0], [-95, -56, 10], [-45, 11, 10], [12, 8, 4], [-16, 8, -3], root=(0, 0.3, -1.2))
    write("fire/fire_daggers_combo_2", "Fire Daggers 2: left slash. The left blade is cocked high over the shoulder, then the torso turns back and the blade cuts diagonally down the other way ('hit'), following through low on the right.", 9, "overlay",
        timeline([(0, GUARD, None), (2.5, wind, "ease_out_quad"), (4, cut, "ease_in_quad"), (5.5, follow, "ease_out_quad"), (9, GUARD, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, events={"hit": 4}, cues={"hit": "fire.dagger_swing"})
    # 3: double thrust: square up and draw both blades back past the hips with the weight on the rear leg, then a lunge
    # off the rear leg drives both blades straight forward ('hit'), held for a moment before the guard comes back
    chamber = dpose([-4, 2, 0], [35, -5, 12], [37, 1, -12], [6, 8, 4], [-22, 4, -3], root=(0, 0.5, 1.2))
    thrust = dpose([14, 0, 0], [-85, -12, 0], [-85, 12, 0], [24, 8, 4], [-30, 4, -3], root=(0, 1.4, -3), rp=(0, 0, -1.5), lp=(0, 0, -1.5))
    hold = dpose([15, 0, 0], [-87, -12, 0], [-87, 12, 0], [24, 8, 4], [-30, 4, -3], root=(0, 1.4, -3), rp=(0, 0, -1.5), lp=(0, 0, -1.5))
    write("fire/fire_daggers_combo_3", "Fire Daggers 3: double thrust (finisher). The bender squares up and draws both blades back past the hips, then lunges off the rear leg and drives both straight forward ('hit').", 13, "overlay",
        timeline([(0, GUARD, None), (3.5, chamber, "ease_out_quad"), (6, thrust, "ease_out_expo"), (8, hold, "linear"), (13, GUARD, "ease_in_out_quad")]),
        blend_in=1, blend_out=3, additive=D_ADD, events={"hit": 6}, cues={"hit": "fire.dagger_finisher"})

if __name__ == "__main__":
    stone_fists_on_off()
    fire_daggers()
