"""Generates the Air Scooter animations: standing balanced on the ball (reference img. 2), arms out, a gentle sway."""
import json
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/data/avatarbending/bending_animation/air"
HEAD = "Rotations in degrees (x = pitch: negative lifts an arm/leg forward, y = yaw, z = roll), t in ticks."


def k(t, rot, ease=None):
    d = {"t": t, "rot": rot}
    if ease:
        d["ease"] = ease
    return d


def write(name, comment, length, bones, **extra):
    p = OUT / f"{name}.json"
    old = json.loads(p.read_text())
    d = {"_comment": HEAD + " " + comment, "length": length, "layer": "lower"}
    d.update(extra)
    for key in ("events", "cues"):
        if key in old:
            d[key] = old[key]
    d["bones"] = bones
    p.write_text(json.dumps(d, indent=2) + "\n")


# standing on the ball: feet a little apart, knees soft, leaning into the ride, arms out for balance
BODY = [10, 0, 0]
RL = [-6, 0, 5]
LL = [4, 0, -5]
RA = [-24, 0, 48]
LA = [-24, 0, -48]

write("air_scooter_start", "Air Scooter start: a little hop up onto the ball, the arms swinging out for balance ('ready').", 8, {
    "right_leg": [k(0, [0, 0, 0]), k(3, [-40, 0, 6], "ease_out_quad"), k(8, RL, "ease_out_back")],
    "left_leg": [k(0, [0, 0, 0]), k(3, [-30, 0, -6], "ease_out_quad"), k(8, LL, "ease_out_back")],
    "body": [k(0, [0, 0, 0]), k(3, [16, 0, 0], "ease_out_quad"), k(8, BODY, "ease_in_out_quad")],
    "right_arm": [k(0, [0, 0, 0]), k(4, [-30, 0, 62], "ease_out_quad"), k(8, RA, "ease_in_out_quad")],
    "left_arm": [k(0, [0, 0, 0]), k(4, [-30, 0, -62], "ease_out_quad"), k(8, LA, "ease_in_out_quad")],
}, blend_in=1, blend_out=4)
write("air_scooter_loop", "Air Scooter (loop): standing on the spinning ball, leaning into the ride, arms out, swaying to keep balance.", 24, {
    "body": [k(0, BODY), k(6, [11, 0, 4], "ease_in_out_sine"), k(12, BODY, "ease_in_out_sine"), k(18, [11, 0, -4], "ease_in_out_sine"), k(24, BODY, "ease_in_out_sine")],
    "right_arm": [k(0, RA), k(6, [-20, 0, 40], "ease_in_out_sine"), k(12, RA, "ease_in_out_sine"), k(18, [-28, 0, 58], "ease_in_out_sine"), k(24, RA, "ease_in_out_sine")],
    "left_arm": [k(0, LA), k(6, [-28, 0, -58], "ease_in_out_sine"), k(12, LA, "ease_in_out_sine"), k(18, [-20, 0, -40], "ease_in_out_sine"), k(24, LA, "ease_in_out_sine")],
    "right_leg": [k(0, RL), k(12, [-8, 0, 6], "ease_in_out_sine"), k(24, RL, "ease_in_out_sine")],
    "left_leg": [k(0, LL), k(12, [6, 0, -6], "ease_in_out_sine"), k(24, LL, "ease_in_out_sine")],
}, loop=True, blend_in=2, blend_out=6)
write("air_scooter_end", "Air Scooter end: the ball vanishes, a small hop down with the arms coming in.", 8, {
    "right_leg": [k(0, RL), k(4, [-30, 0, 4], "ease_out_quad"), k(8, [0, 0, 0], "ease_in_quad")],
    "left_leg": [k(0, LL), k(4, [-24, 0, -4], "ease_out_quad"), k(8, [0, 0, 0], "ease_in_quad")],
    "body": [k(0, BODY), k(8, [0, 0, 0], "ease_in_out_quad")],
    "right_arm": [k(0, RA), k(8, [0, 0, 0], "ease_in_out_quad")],
    "left_arm": [k(0, LA), k(8, [0, 0, 0], "ease_in_out_quad")],
}, blend_in=1, blend_out=4)
