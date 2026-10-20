"""Generates the Stone Fists and Fire Daggers animations (guard, strikes, block) with attached shoulders."""
import json, sys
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
# a lighter, lower guard than Stone Fists (img. 9): fists up, the blades along the forearms, on the balls of the feet
D_BODY = [4, 12, 0]
D_R = [-118, -26, 10]
D_L = [-106, 14, -10]
D_RL = [8, 6, 3]
D_LL = [-10, 6, -3]

def fire_daggers():
    write("fire/fire_daggers_loop", "Fire Daggers guard (loop): a light boxer's guard with a fire blade along each forearm, bouncing on the balls of the feet.", 16, "upper", {
        "body": [k(0, D_BODY), k(8, [6, 10, 0], ease="ease_in_out_sine"), k(16, D_BODY, ease="ease_in_out_sine")],
        "right_arm": [k(0, D_R), k(8, [-114, -24, 12], ease="ease_in_out_sine"), k(16, D_R, ease="ease_in_out_sine")],
        "left_arm": [k(0, D_L), k(8, [-102, 16, -12], ease="ease_in_out_sine"), k(16, D_L, ease="ease_in_out_sine")],
        "right_leg": [k(0, D_RL)], "left_leg": [k(0, D_LL)],
        "root": [k(0, [0, 0, 0]), k(8, [0, 0, 0], [0, 0.6, 0], "ease_in_out_sine"), k(16, [0, 0, 0], ease="ease_in_out_sine")],
    }, loop=True, blend_in=3, blend_out=4)
    write("fire/fire_daggers_start", "Fire Daggers on: hands flick down and out as the blades ignite, then up into the guard ('ready').", 8, "upper", {
        "right_arm": [k(0, [0, 0, 0]), k(3, [20, 0, 26], ease="ease_out_quad"), k(8, D_R, ease="ease_out_back")],
        "left_arm": [k(0, [0, 0, 0]), k(3, [20, 0, -26], ease="ease_out_quad"), k(8, D_L, ease="ease_out_back")],
        "body": [k(0, [0, 0, 0]), k(8, D_BODY, ease="ease_in_out_quad")],
        "right_leg": [k(0, [0, 0, 0]), k(8, D_RL, ease="ease_in_out_quad")],
        "left_leg": [k(0, [0, 0, 0]), k(8, D_LL, ease="ease_in_out_quad")],
    }, hold=True, blend_in=2, blend_out=3)
    write("fire/fire_daggers_end", "Fire Daggers off: the arms flick out and down, snuffing the blades.", 8, "upper", {
        "right_arm": [k(0, D_R), k(3, [-30, 0, 40], ease="ease_out_quad"), k(8, [0, 0, 0], ease="ease_in_out_quad")],
        "left_arm": [k(0, D_L), k(3, [-30, 0, -40], ease="ease_out_quad"), k(8, [0, 0, 0], ease="ease_in_out_quad")],
        "body": [k(0, D_BODY), k(8, [0, 0, 0], ease="ease_in_out_quad")],
        "right_leg": [k(0, D_RL), k(6, [0, 0, 0], ease="ease_in_out_quad")],
        "left_leg": [k(0, D_LL), k(6, [0, 0, 0], ease="ease_in_out_quad")],
    }, blend_in=1, blend_out=3)
    # 1: right slash: the blade goes high and out, then cuts down and across the body
    write("fire/fire_daggers_combo_1", "Fire Daggers 1: right slash. The right blade rises high and out, then cuts diagonally down across the body as the torso turns ('hit').", 9, "overlay", {
        "body": [k(0, D_BODY), k(2, [0, 30, 0], ease="ease_out_quad"), k(4, [12, -26, 0], ease="ease_out_expo"), k(5, [12, -28, 0]), k(9, D_BODY, ease="ease_in_out_quad")],
        "right_arm": [k(0, D_R), k(2, [-160, 30, 30], ease="ease_out_quad"), k(4, [-70, -44, -10], ease="ease_out_expo"), k(5, [-66, -46, -12]), k(9, D_R, ease="ease_in_out_quad")],
        "root": [k(0, [0, 0, 0]), k(4, [0, 0, 0], [0, 0, -1], "ease_out_expo"), k(9, [0, 0, 0], ease="ease_in_out_quad")],
    }, blend_in=1, blend_out=3)
    # 2: left slash: the mirror image with the lead blade
    write("fire/fire_daggers_combo_2", "Fire Daggers 2: left slash. The left blade rises high and out, then cuts diagonally down across the other way ('hit').", 9, "overlay", {
        "body": [k(0, D_BODY), k(2, [0, -14, 0], ease="ease_out_quad"), k(4, [12, 40, 0], ease="ease_out_expo"), k(5, [12, 42, 0]), k(9, D_BODY, ease="ease_in_out_quad")],
        "left_arm": [k(0, D_L), k(2, [-160, -30, -30], ease="ease_out_quad"), k(4, [-70, 44, 10], ease="ease_out_expo"), k(5, [-66, 46, 12]), k(9, D_L, ease="ease_in_out_quad")],
        "root": [k(0, [0, 0, 0]), k(4, [0, 0, 0], [0, 0, -1], "ease_out_expo"), k(9, [0, 0, 0], ease="ease_in_out_quad")],
    }, blend_in=1, blend_out=3)
    # 3: double thrust: both blades drawn back to the hips, then a lunge driving both straight forward
    write("fire/fire_daggers_combo_3", "Fire Daggers 3: double thrust (finisher). Both blades are drawn back to the hips, then the bender lunges and drives both straight forward ('hit').", 13, "overlay", {
        "body": [k(0, D_BODY), k(4, [-6, 0, 0], ease="ease_out_quad"), k(6, [16, 0, 0], ease="ease_out_expo"), k(8, [16, 0, 0]), k(13, D_BODY, ease="ease_in_out_quad")],
        "right_arm": [k(0, D_R), k(4, [-30, 10, 6], [0, 0, 2], "ease_out_quad"), k(6, [-96, -12, 0], [0, 0, -3], "ease_out_expo"), k(8, [-96, -12, 0], [0, 0, -3]), k(13, D_R, ease="ease_in_out_quad")],
        "left_arm": [k(0, D_L), k(4, [-30, -10, -6], [0, 0, 2], "ease_out_quad"), k(6, [-96, 12, 0], [0, 0, -3], "ease_out_expo"), k(8, [-96, 12, 0], [0, 0, -3]), k(13, D_L, ease="ease_in_out_quad")],
        "root": [k(0, [0, 0, 0]), k(4, [0, 0, 0], [0, 0, 1], "ease_out_quad"), k(6, [0, 0, 0], [0, 0.5, -3], "ease_out_expo"), k(8, [0, 0, 0], [0, 0.5, -3]), k(13, [0, 0, 0], ease="ease_in_out_quad")],
        "right_leg": [k(0, D_RL), k(6, [22, 0, 3], ease="ease_out_expo"), k(13, D_RL, ease="ease_in_out_quad")],
        "left_leg": [k(0, D_LL), k(6, [-30, 0, -3], ease="ease_out_expo"), k(13, D_LL, ease="ease_in_out_quad")],
    }, blend_in=1, blend_out=3)

if __name__ == "__main__":
    stone_fists_on_off()
    fire_daggers()
