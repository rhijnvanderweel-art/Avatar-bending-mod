"""The body motions of the four elements' own moves (decision 139), choreographed after the martial art behind each element:
air the circling steps, spins and open palms of Ba Gua, water the shifting weight and round arms of Tai Chi, fire the long
punches, kicks and leaps of Northern Shaolin, earth the rooted low stances of Hung Gar. Written with ``choreo.py`` (how to
read a pose is said there); the ticks on which something happens (``events``) are the game's and stay as they are.

    python3 tools/gen_element_anims.py            writes them all
    python3 tools/gen_element_anims.py air/gust   only those whose name begins so

Not from here: Fire Daggers, Stone Fists and the beam clash (``gen_combat_anims.py``), the full-moon tentacles
(``tools/blender/build_tentacle_combo.py``) and the rides of the two waves (by hand).
"""
import math
import sys

from choreo import mirrored, move

MOVES = []
#: Where a move that is over leaves the body: nearly at ease, the rest is the blend back.
REST = {"fr": (2.0, -1.0), "fl": (-2.0, 1.0), "pel": (0, 0), "drop": 0, "lean": 0, "tilt": 0, "twist": 0, "hop": 0, "head": (0, 0, 0),
        "ra": (6.2, -11, 2.4), "la": (-6.2, -11, 2.4), "rr": 0, "lr": 0}


def do(name, says, length, poses, **more):
    MOVES.append((name, says, length, poses, more))


def strike(at, back, *, before=1.6):
    """Arms that follow the look only while the blow is out: from shortly before ``at`` until shortly before ``back``."""
    return [[max(0, at - before), 0], [at, 1], [back - 2, 1], [back, 0]]


def ring(t, period, x, y, r, z=0.0, phase=0.0, flat=1.0):
    """A place on a circle of radius ``r`` round (x, y) after ``t`` ticks (once round in ``period``), ``z`` ahead."""
    a = 2 * math.pi * (t / period + phase)
    return x + r * math.cos(a), y + flat * r * math.sin(a), z


# ================================================================== air

do("air/gust", "Gust: both palms circle back to the right hip while the left foot steps out, then the whole body unwinds "
   "behind a double palm push into a long stance ('release'); the hands part as the wind leaves them and sink.", 13, [
    (0, "flow", {"ra": (6, -9, 4), "la": (-4, -8, 6), "twist": 6}),
    (2.6, "flow", {"fr": (2.7, -4.2), "fl": (-2.0, 1.5), "pel": (0.4, -1.4), "lean": -5, "twist": 46, "tilt": 6,
                   "ra": (8.5, -4.5, -4), "la": (2.5, -4.5, 4.5)}),
    (5, "in", {"fr": (2.8, -5.0), "fl": (-2.2, 6.2), "pel": (0, 0.9), "lean": 13, "twist": -14, "tilt": 0,
               "ra": (2.6, -2.0, 12.5), "la": (-2.8, -3.6, 11.5)}),
    (7, "out", {"pel": (0, 1.3), "lean": 15, "twist": -8, "ra": (5.6, -1.4, 11.5), "la": (-5.8, -2.4, 11)}),
    (10, "flow", {"pel": (0, 0.2), "lean": 6, "twist": 2, "ra": (7.4, -6.5, 7), "la": (-7.2, -7, 7)}),
    (13, "flow", REST),
], blend=(1, 4), events={"release": 5}, aim=strike(5, 11))

SHEATHED = {"fr": (2.6, 4.6), "fl": (-2.8, -4.6), "pel": (0, -2.0), "lean": 12, "tilt": -4, "twist": -50, "ra": (-7.0, -7.6, 3.0), "la": (-8.4, -3.2, 4.6)}
do("air/gale_slash_charge", "Gale Slash charge: the right arm swings out wide and is drawn back across the body to the left hip, "
   "like a sword into its sheath, the left hand over it; the stance sinks and coils tighter the longer it is held.", 20, [
    (0, "flow", {}),
    (3, "flow", {"fr": (2.2, 1.6), "fl": (-2.4, -2.6), "pel": (0.2, -0.6), "twist": 22, "tilt": 4, "ra": (10.5, -3.0, 5), "la": (-6, -6.5, 6)}),
    (8, "flow", {**SHEATHED, "pel": (0, -1.4), "lean": 9, "twist": -43}),
    (14, "flow", {**SHEATHED, "pel": (0, -1.8), "lean": 11, "twist": -48}),
    (20, "flow", SHEATHED),
], blend=(2, 3), hold=True)
do("air/gale_slash_release", "Gale Slash release: a lunge on the right foot, and the hand leaves the hip in one flat cut from left "
   "to right; the blade flies as it passes the middle ('release'), the body unwinds after it and holds the end of the cut.", 13, [
    (0, "flow", SHEATHED),
    (3, "in", {"fr": (2.6, 7.4), "pel": (0, 1.2), "lean": 15, "tilt": 0, "twist": -8, "ra": (3.0, -3.4, 13), "la": (-8.5, -5.5, 1)}),
    (5, "out", {"lean": 13, "twist": 38, "tilt": 3, "ra": (13.5, -2.4, 2.5), "la": (-9, -6, -3.5)}),
    (8, "flow", {"pel": (0, 0.8), "lean": 10, "twist": 44, "ra": (13.4, -3.4, -1.5), "la": (-8.5, -7, -4)}),
    (13, "flow", {**REST, "fr": (2.0, 1.5), "fl": (-2.0, -1.5)}),
], blend=(1, 4), events={"release": 3}, aim=strike(3, 9))

VORTEX = {"fr": (2.8, -4.8), "fl": (-2.4, 5.0), "pel": (0, -1.0), "lean": -5}


def vortex(t):
    a = 2 * math.pi * t / 24
    return {**VORTEX, "pel": (0.5 * math.sin(a), -1.0 + 0.5 * math.cos(a)), "lean": -5 + 1.5 * math.sin(a), "twist": 5 * math.sin(a), "tilt": 2.5 * math.cos(a),
            "ra": ring(t, 12, 3.3, -2.3, 1.8, 11.9), "la": ring(t, 12, -3.3, -2.3, 1.8, 11.9, 0.5)}


do("air/vortex_beam_start", "Vortex Beam start: the arms cross low, sweep a great circle open and close ahead as if taking hold of "
   "the wind, the weight on the back foot ('ready' starts the loop).", 7, [
    (0, "flow", {}),
    (2.4, "flow", {"fr": (2.6, -3.4), "fl": (-2.2, 2.0), "pel": (0.2, -1.4), "lean": 9, "twist": 20, "ra": (-1.6, -8.6, 7), "la": (2.2, -7.4, 8)}),
    (4.8, "flow", {"fl": (-2.4, 5.0), "fr": (2.8, -4.8), "pel": (0, -0.4), "lean": -5, "twist": 0, "ra": (10, 0.8, 6.5), "la": (-10, 0.8, 6.5)}),
    (7, "flow", vortex(0)),
], blend=(2, 4), events={"ready": 7}, aim=[[4, 0], [7, 1]])
do("air/vortex_beam_loop", "Vortex Beam loop: both palms wind circles round the pull, one up as the other goes down, the hips "
   "circling with them, the body leaning back against the wind.", 24, [(t, "flow", vortex(t)) for t in range(0, 23, 2)] + [(24, "flow", {})],
   blend=(3, 6), loop=True, aim=1)
do("air/vortex_beam_end", "Vortex Beam end: the hands close on the wind, then throw it open to both sides and sink.", 10, [
    (0, "flow", vortex(0)),
    (2.6, "flow", {"pel": (0, 0.2), "lean": 6, "twist": 0, "tilt": 0, "ra": (1.6, -4.4, 8), "la": (-1.6, -5.2, 8)}),
    (5, "out", {"lean": -4, "ra": (11, -3, 5), "la": (-11, -3, 5)}),
    (10, "flow", REST),
], blend=(1, 5), aim=[[0, 1], [3, 0]])

do("air/twister", "Twister: wound up to the left, then one whole turn on the ball of the left foot with the arms flung wide, "
   "and out of the turn both palms sweep down to where the storm forms ('release') and draw it up tall.", 18, [
    (0, "flow", {}),
    (2.4, "flow", {"fr": (2.4, -2.4), "fl": (-1.6, 1.0), "pel": (-0.4, 0), "drop": 0.8, "lean": 9, "twist": -40, "tilt": -4, "ra": (-3.5, -8.5, 7), "la": (-9.5, -6.5, -1)}),
    (5.2, "flow", {"turn": 165, "fr": (2.0, 4.6, -4.4), "fl": (-0.6, 0), "pel": (0, 0), "drop": 0, "hop": 0.8, "lean": -3, "twist": 14, "tilt": 0,
                   "ra": (12.5, -0.5, 2), "la": (-12.5, -2.5, 1)}),
    (7.6, "flow", {"turn": 325, "fr": (2.4, 1.6, -4.4), "fl": (-1.6, 2.0), "hop": 0, "twist": 26, "lean": 4, "ra": (9.5, 3.5, 2), "la": (-8, 2.5, 6)}),
    (9, "in", {"turn": 360, "fr": (2.8, -4.8), "fl": (-2.4, 5.8), "pel": (0, 1.0), "lean": 20, "twist": -8, "ra": (3.2, -6.4, 11.6), "la": (-3.2, -5.2, 11.8)}),
    (11, "flow", {"lean": 14, "twist": 0, "ra": (4.4, -3.5, 11.6), "la": (-4.4, -2.0, 11.8)}),
    (14.5, "flow", {"pel": (0, -0.8), "lean": -6, "ra": (4.8, 3.8, 9.8), "la": (-4.8, 5.0, 9.2)}),
    (18, "flow", {**REST, "turn": 360}),
], blend=(2, 4), events={"release": 9}, aim=strike(9, 14))

do("air/wind_sphere_start", "Wind Sphere: the bender sinks with the arms wound round the body, then rises onto the toes and both "
   "palms spiral up and wide open as the wind closes round them ('release').", 12, [
    (0, "flow", {}),
    (3.4, "flow", {"fr": (2.6, 1.4), "fl": (-2.6, -1.4), "pel": (0, 0), "drop": 1.4, "lean": 24, "twist": -24, "ra": (-4.0, -8.5, 6.5), "la": (3.6, -10, 5.5)}),
    (7, "in", {"drop": 0, "hop": 1.2, "lean": -8, "twist": 8, "ra": (10.5, 4.0, 4.5), "la": (-10.5, 4.0, 4.5), "head": (-6, 0, 0)}),
    (9.5, "out", {"hop": 0, "lean": -4, "twist": 0, "ra": (12.8, -2.4, 2.5), "la": (-12.8, -2.4, 2.5), "head": (0, 0, 0)}),
    (12, "flow", {**REST, "ra": (8.5, -9.5, 2.4), "la": (-8.5, -9.5, 2.4)}),
], blend=(2, 4), events={"release": 7}, head=True)
do("air/wind_sphere_give", "Wind Sphere for another: the wind is rolled into a ball between the palms at the right hip, then "
   "handed over with a long soft push ('release').", 12, [
    (0, "flow", {"ra": (5, -8, 6), "la": (-4, -8, 6)}),
    (3, "flow", {"fr": (2.8, -4.0), "fl": (-2.0, 1.6), "pel": (0.4, -1.6), "lean": -2, "twist": 38, "tilt": 5, "ra": (6.6, -1.8, 4.6), "la": (4.8, -8.6, 5.6)}),
    (6, "soft", {"fr": (2.8, -4.8), "fl": (-2.2, 5.8), "pel": (0, 1.0), "lean": 12, "twist": -6, "tilt": 0, "ra": (3.0, -1.4, 12.4), "la": (-3.0, -4.2, 12.0)}),
    (8.5, "out", {"lean": 13, "ra": (4.2, -1.8, 12.4), "la": (-4.2, -3.4, 12.2)}),
    (12, "flow", REST),
], blend=(2, 4), events={"release": 6}, aim=strike(6, 11))
do("air/wind_sphere_end", "Wind Sphere let go: the arms cross before the chest and fling open, the sphere bursts, the hands sink.", 10, [
    (0, "flow", {"ra": (7, -7, 6), "la": (-7, -7, 6)}),
    (2.6, "flow", {"fr": (2.4, -1.4), "fl": (-2.4, 1.4), "drop": 0.7, "lean": 12, "ra": (-2.2, -4.4, 7.6), "la": (2.2, -5.4, 7.4)}),
    (4.6, "in", {"drop": 0, "lean": -8, "ra": (12, -1.0, 4), "la": (-12, -1.0, 4)}),
    (10, "flow", REST),
], blend=(1, 4))

CRANE = {"fl": (-0.9, 0.0), "fr": (1.9, 8.2, 10.8), "pel": (0.2, -0.3), "lean": -7, "ra": (10.8, 2.6, 1.8), "la": (-10.8, 2.6, 1.8)}
do("air/stomp_burst_charge", "Stomp Burst charge: the crane. On the left leg, the right one raised high before the body, both "
   "arms lifted like wings; the wind gathers under the foot and the body sways to keep its balance.", 20, [
    (0, "flow", {}),
    (2.5, "flow", {"fr": (2.0, 3.0, 4), "fl": (-1.3, 0), "pel": (0, 0), "lean": 4, "ra": (8, -10, 4), "la": (-8, -10, 4)}),
    (6, "flow", CRANE),
    (11, "flow", {**CRANE, "tilt": 3, "ra": (11.0, 1.4, 1.5), "la": (-10.6, 3.6, 1.8)}),
    (16, "flow", {**CRANE, "tilt": -3, "fr": (1.9, 8.8, 10.4), "ra": (10.4, 4.0, 1.5), "la": (-11, 2.0, 1.8)}),
    (20, "flow", {**CRANE, "tilt": 0, "fr": (1.9, 9.4, 10.0), "lean": -9, "ra": (10.0, 4.4, 0.8), "la": (-10.0, 4.4, 0.8)}),
], layer="lower", blend=(2, 3), hold=True, stance=False)
do("air/stomp_burst_release", "Stomp Burst release: a last lift onto the toes, then the raised foot comes down with the whole body "
   "behind it ('release': the blast) into a wide low stance, the arms driven down and out; it holds the shock and rises.", 15, [
    (0, "flow", {**CRANE, "fr": (1.9, 9.4, 10.0), "lean": -9, "ra": (10.0, 4.4, 0.8), "la": (-10.0, 4.4, 0.8)}),
    (1.2, "flow", {"fr": (1.9, 10.5, 9.0), "hop": 1.4, "lean": -13, "ra": (8.5, 7, 0), "la": (-8.5, 7, 0)}),
    (3, "in", {"fr": (3.2, 5.4), "fl": (-3.0, -4.6), "pel": (0, 0.8), "hop": 0, "drop": 0.7, "lean": 26, "ra": (9.0, -10.0, 3.5), "la": (-9.0, -10.0, 3.5)}),
    (5, "out", {"drop": 1.1, "lean": 30, "ra": (11.5, -8.0, -0.5), "la": (-11.5, -8.0, -0.5)}),
    (9, "flow", {"drop": 0.6, "lean": 22, "ra": (11.0, -8.4, 0.5), "la": (-11.0, -8.4, 0.5)}),
    (15, "flow", REST),
], layer="lower", blend=(1, 5), stance=False, events={"release": 3})

ALOFT = {"fr": (2.2, 4.4, 4.6), "fl": (-1.8, 0.8, -2.6), "lean": 7, "ra": (12.2, -0.8, 2.6), "la": (-12.2, -0.8, 2.6)}
do("air/sky_tempest_launch", "Sky Tempest launch: a deep coil with the arms wound round the body, then straight up into the air "
   "('release') in one whole turn, the arms overhead and opening into wings, one knee drawn up.", 12, [
    (0, "flow", {}),
    (1.7, "flow", {"fr": (2.4, -0.6), "fl": (-2.4, 0.6), "drop": 1.8, "lean": 26, "twist": -30, "ra": (-4.0, -9.0, 5.5), "la": (3.0, -10, 5)}),
    (3, "in", {"fr": (1.6, 0.5, -1.2), "fl": (-1.6, 0.5, -2.0), "drop": 0, "hop": 1.0, "lean": -6, "twist": 0, "turn": 40, "ra": (3.4, 9.4, 2), "la": (-3.4, 9.4, 2)}),
    (6.5, "flow", {"turn": 230, "hop": 0.5, "fr": (2.0, 2.6, 2.6), "fl": (-1.6, 0.6, -2.4), "lean": -2, "ra": (9.0, 6.4, 1.5), "la": (-9.0, 6.4, 1.5)}),
    (12, "out", {**ALOFT, "turn": 360, "hop": 0}),
], layer="lower", blend=(1, 4), stance=False, events={"release": 3})


def aloft(t):
    a = 2 * math.pi * t / 24
    return {**ALOFT, "hop": 0.6 * math.sin(a), "lean": 7 + 2 * math.sin(a), "twist": 9 * math.sin(a + 0.6), "tilt": 5 * math.cos(a),
            "fr": (2.2, 4.0 + 1.0 * math.sin(a + 1), 4.4 + 0.8 * math.sin(a + 1)), "fl": (-1.8, 1.2 - 0.6 * math.sin(a + 1), -2.6 - 0.8 * math.sin(a + 1)),
            "ra": ring(t, 24, 11.6, -0.4, 1.9, 2.8, 0.0, 1.5), "la": ring(24 - t, 24, -11.6, -0.4, 1.9, 2.8, 0.25, 1.5)}


do("air/sky_tempest_loop", "Sky Tempest hover: one knee up, the other leg trailing, the arms wide and tracing slow circles that "
   "hold the bender in the air (the slices play over them).", 24, [(t, "flow", aloft(t)) for t in range(0, 23, 3)] + [(24, "flow", {})],
   layer="lower", blend=(2, 6), loop=True, stance=False)
do("air/sky_tempest_end", "Sky Tempest end: the arms rise and fold in, the legs come together, and the bender drops.", 10, [
    (0, "flow", aloft(0)),
    (4, "flow", {"hop": 0, "lean": -4, "twist": 0, "tilt": 0, "fr": (1.8, 1.0, 1.0), "fl": (-1.8, 0.8, -0.6), "ra": (9.0, 6.0, 1), "la": (-9.0, 6.0, 1)}),
    (10, "flow", {**REST, "fr": (1.9, 0.0), "fl": (-1.9, 0.0), "ra": (8.5, -9, 2), "la": (-8.5, -9, 2)}),
], layer="lower", blend=(1, 6), stance=False)
SLICE = [
    (0, "flow", {"ra": (11.5, 0, 3), "la": (-12, -0.8, 2.5), "lean": 7}),
    (1.3, "flow", {"twist": -32, "tilt": -8, "ra": (-5.0, 4.2, 7.5), "la": (-11.5, -4, -3)}),
    (3, "in", {"twist": 2, "tilt": 0, "lean": 16, "ra": (4.2, -2.8, 13), "la": (-12, 1.5, -1)}),
    (5, "out", {"twist": 36, "tilt": 8, "lean": 12, "ra": (12.6, -6.4, 1.5), "la": (-11, 3.5, 3)}),
    (8, "flow", {"twist": 0, "tilt": 0, "lean": 7, "ra": (11.5, 0, 3), "la": (-12, -0.8, 2.5)}),
]
do("air/sky_tempest_slice_r", "Sky Tempest slice, right hand: drawn up across the left shoulder and cut down to the right through the "
   "middle ('release': the slice flies), the whole torso in it, and back to the wings.", 8, SLICE, legs=False, blend=(1, 2),
   events={"release": 3}, aim=strike(3, 7))
do("air/sky_tempest_slice_l", "Sky Tempest slice, left hand: the mirror of the right one.", 8, mirrored(SLICE), legs=False, blend=(1, 2),
   events={"release": 3}, aim=strike(3, 7))

do("air/staff_slash_r", "Wind staff: a wide flat sweep of the staff with the whole body, from behind the right shoulder to the left; "
   "the blade of air leaves as it passes the middle ('release').", 12, [
    (0, "flow", {"ra": (7, -7, 6), "la": (-4, -7, 7)}),
    (2.2, "flow", {"fr": (2.8, -5.0), "fl": (-2.2, 2.4), "pel": (0.3, -1.6), "lean": -4, "twist": 58, "tilt": 6, "ra": (10.5, 0.5, -5), "la": (3.5, -3.5, 6.5)}),
    (4, "in", {"fl": (-2.4, 6.2), "pel": (0, 0.9), "lean": 14, "twist": 4, "tilt": 0, "ra": (3.4, -3.6, 12.8), "la": (-2.5, -6, 9.5)}),
    (6, "out", {"lean": 12, "twist": -42, "tilt": -4, "ra": (-6.5, -4.4, 9.8), "la": (-10.5, -6, 1)}),
    (8, "flow", {"twist": -46, "ra": (-7.5, -5.4, 8.6)}),
    (12, "flow", REST),
], blend=(1, 4), events={"release": 4}, aim=strike(4, 9))
do("air/staff_slash_l", "Wind staff: the sweep back, from behind the left shoulder to the right, stepping through on the right foot; the "
   "blade of air leaves as it passes the middle ('release').", 12, [
    (0, "flow", {"ra": (3, -6, 8), "la": (-6, -7, 6)}),
    (2.2, "flow", {"fl": (-2.8, -5.0), "fr": (2.2, 2.4), "pel": (-0.3, -1.6), "lean": -4, "twist": -58, "tilt": -6, "ra": (-8.5, -1.0, 6.5), "la": (-10.5, -4, -4)}),
    (4, "in", {"fr": (2.4, 6.2), "pel": (0, 0.9), "lean": 14, "twist": 0, "tilt": 0, "ra": (3.4, -3.6, 13), "la": (-8, -6, 3)}),
    (6, "out", {"lean": 12, "twist": 44, "tilt": 4, "ra": (13.4, -4.0, 1.5), "la": (-7, -6.5, 5)}),
    (8, "flow", {"twist": 48, "ra": (13.0, -5.0, -1.5)}),
    (12, "flow", {**REST, "fr": (2.0, 1.4), "fl": (-2.0, -1.4)}),
], blend=(1, 4), events={"release": 4}, aim=strike(4, 9))

SURF = {"fr": (1.5, -1.3), "fl": (-1.3, 1.4), "drop": 0.6, "lean": 11, "twist": 30, "ra": (11.5, -4.6, -1.5), "la": (-9.5, -3.4, 6.5)}


def surf(t):
    a = 2 * math.pi * t / 24
    return {**SURF, "pel": (0.7 * math.sin(a), 0.3 * math.cos(a)), "lean": 11 + 3 * math.cos(2 * a), "tilt": 7 * math.sin(a), "twist": 30 + 6 * math.cos(a),
            "ra": (11.5, -4.6 + 2.8 * math.sin(a + 0.5), -1.5 + math.cos(a)), "la": (-9.8, -3.4 - 2.8 * math.sin(a + 0.5), 6.4 + math.cos(a))}


do("air/air_scooter_start", "Air Scooter start: a hop with both knees drawn up, and down onto the ball sideways with the arms "
   "thrown out for balance ('ready').", 8, [
    (0, "flow", {}),
    (1.6, "flow", {"drop": 1.6, "lean": 22, "ra": (8, -10, -4), "la": (-8, -10, -4)}),
    (4.4, "flow", {"fr": (1.7, 4.4, 1.5), "fl": (-1.7, 5.2, 3.5), "drop": 0, "hop": 2.4, "lean": 6, "twist": 18, "ra": (11.5, 2.0, 1), "la": (-11.0, 2.6, 4)}),
    (8, "in", {**surf(0), "hop": 0}),
], layer="lower", blend=(1, 4), stance=False, events={"ready": 8})
do("air/air_scooter_loop", "Air Scooter ride: sideways on the spinning ball like a surfer, knees soft, leaning into the ride, the "
   "arms and hips forever trading weight to stay on top.", 24, [(t, "flow", surf(t)) for t in range(0, 23, 3)] + [(24, "flow", {})],
   layer="lower", blend=(2, 6), loop=True, stance=False)
do("air/air_scooter_end", "Air Scooter end: the ball is gone, a light hop off it, the arms coming in.", 8, [
    (0, "flow", surf(0)),
    (3, "flow", {"fr": (1.8, 3.4, 2.5), "fl": (-1.8, 2.0, 1.0), "hop": 1.6, "pel": (0, 0), "drop": 0, "lean": 2, "tilt": 0, "twist": 10, "ra": (11, 0, 2), "la": (-11, 0, 3)}),
    (8, "in", REST),
], layer="lower", blend=(1, 4), stance=False)

# ================================================================== water

WHIP = {"fr": (2.8, -3.6), "fl": (-1.9, 3.4), "pel": (0.4, -1.0), "lean": 3, "tilt": 2, "twist": 16, "ra": (7.0, -4.8, 9.2), "la": (-4.2, -3.2, 8.8)}
do("water/water_whip_on", "Water Whip out: the right hand scoops the water up low across the body, the hips roll after it and the arm "
   "winds it up and round in one long curve to a loose guard, the left hand guiding ('ready').", 12, [
    (0, "flow", {}),
    (4, "flow", {"fr": (2.8, -2.4), "fl": (-2.4, 2.6), "pel": (-0.9, 0.3), "drop": 0.8, "lean": 18, "tilt": -8, "twist": -30, "ra": (-4.0, -10.6, 6.5), "la": (-8.5, -7, 2.5)}),
    (8, "flow", {"pel": (1.0, -0.8), "drop": 0, "lean": -2, "tilt": 7, "twist": 30, "ra": (10.0, 3.0, 5), "la": (-2, -6.4, 8.5)}),
    (12, "flow", WHIP),
], blend=(2, 3), hold=True, events={"ready": 12})
do("water/water_whip_loop", "Water Whip guard (loop): a cat stance with the weight behind, the two hands drawing slow eights one after "
   "the other like clouds, so the whip ripples.", 30, [
    (0, "flow", WHIP),
    (7.5, "flow", {"pel": (0.8, -0.4), "tilt": 4, "twist": 9, "ra": (5.2, -2.8, 10.2), "la": (-5.6, -4.8, 8)}),
    (15, "flow", {"pel": (0.1, -0.1), "tilt": -1, "twist": 3, "ra": (4.6, -5.4, 10.4), "la": (-5.2, -2.2, 8.8)}),
    (22.5, "flow", {"pel": (-0.3, -0.7), "tilt": -2, "twist": 10, "ra": (7.6, -6.6, 8.8), "la": (-3.2, -1.8, 9.4)}),
    (30, "flow", {}),
], blend=(2, 4), loop=True)
do("water/water_whip_off", "Water Whip away: the arm swings the whip out and flicks it off to the side, the water falls from the hand.", 10, [
    (0, "flow", WHIP),
    (2.4, "flow", {"pel": (0.2, -0.2), "twist": -16, "tilt": -3, "lean": 8, "ra": (0.5, -6.0, 10.5), "la": (-6.5, -7, 5)}),
    (4.6, "in", {"twist": 24, "tilt": 5, "lean": 6, "ra": (12, -8.4, 1.0), "la": (-6.5, -9, 3)}),
    (10, "flow", REST),
], blend=(1, 4))
LASH = [
    (0, "flow", WHIP),
    (2.4, "flow", {"fr": (2.8, -4.6), "pel": (0.5, -1.8), "lean": -9, "tilt": 8, "twist": 48, "ra": (9.5, 6.0, -4.5), "la": (-1.6, -2.8, 11)}),
    (5, "in", {"fl": (-2.2, 5.8), "pel": (0, 1.0), "lean": 17, "tilt": -5, "twist": -34, "ra": (1.6, -3.0, 13.4), "la": (-8, -7.2, -1)}),
    (7, "out", {"lean": 20, "twist": -44, "ra": (-3.0, -7.0, 11.4), "la": (-8.4, -7, -2.5)}),
    (10, "flow", WHIP),
]
do("water/water_whip_strike_r", "Water Whip lash: the weight sinks back and the arm coils behind the shoulder, then hips, shoulder and "
   "arm uncurl one after the other into a long step, and the hand cracks down ahead ('crack', when the tip lands).", 10, LASH,
   layer="overlay", blend=(1, 3), events={"crack": 5}, aim=strike(5, 10))
do("water/water_whip_strike_l", "Water Whip lash, left arm: the mirror of the right one.", 10, mirrored(LASH), layer="overlay", blend=(1, 3),
   events={"crack": 5}, aim=strike(5, 10))

SHIELD = {"fr": (2.9, -4.8), "fl": (-2.5, 5.0), "pel": (0, 0.6), "lean": 6, "ra": (3.8, -2.0, 12.2), "la": (-3.8, -2.0, 12.2)}
do("water/tide_shield_start", "Tide Shield start: the arms sink back at the sides, sweep up in one wide round arc and close ahead with both "
   "palms out as the water spreads between them ('release'), the weight rolling from the back foot to the front.", 8, [
    (0, "flow", {}),
    (2.4, "flow", {"fr": (2.8, -4.2), "fl": (-2.2, 2.0), "pel": (0.2, -1.6), "drop": 0.4, "lean": 8, "ra": (9.5, -9.6, -1.5), "la": (-9.5, -9.6, -1.5)}),
    (4.4, "flow", {"fl": (-2.5, 5.0), "fr": (2.9, -4.8), "pel": (0, -0.4), "drop": 0, "lean": -4, "ra": (11, 1.4, 5), "la": (-11, 1.4, 5)}),
    (6, "in", {**SHIELD, "lean": 10, "pel": (0, 1.2)}),
    (8, "out", SHIELD),
], blend=(2, 3), hold=True, events={"release": 6}, aim=[[4, 0], [6, 1]])


def shield(t):
    a = 2 * math.pi * t / 24
    return {**SHIELD, "pel": (0.4 * math.sin(a), 0.6 * math.cos(a)), "lean": 6 + 2 * math.cos(a), "twist": 4 * math.sin(a),
            "ra": ring(t, 24, 3.6, -2.4, 1.3, 12.1, 0.0), "la": ring(24 - t, 24, -3.6, -2.4, 1.3, 12.1, 0.5)}


do("water/tide_shield_loop", "Tide Shield held: both palms smooth the water in slow circles, the weight rocking between the feet like "
   "the tide.", 24, [(t, "flow", shield(t)) for t in range(0, 23, 3)] + [(24, "flow", {})], blend=(2, 4), loop=True, aim=1)
do("water/tide_shield_end", "Tide Shield released: the palms part, press the water down and let it fall.", 8, [
    (0, "flow", shield(0)),
    (3, "flow", {"pel": (0, -0.4), "lean": 4, "twist": 0, "ra": (8.5, -4.0, 9), "la": (-8.5, -4.0, 9)}),
    (8, "flow", {**REST, "ra": (7.5, -10.4, 3), "la": (-7.5, -10.4, 3)}),
], blend=(1, 4), aim=[[0, 1], [3, 0]])

do("water/deep_freeze", "Deep Freeze: both arms float up and out as if to take hold of the air round the target, then snap in: the fists "
   "close crossed before the chest and the whole body drops into the stance as the ice shuts ('release').", 14, [
    (0, "flow", {}),
    (3, "flow", {"fr": (2.8, -3.8), "fl": (-2.2, 2.0), "pel": (0.2, -1.4), "lean": -3, "twist": 14, "ra": (8.5, -6.5, 6), "la": (-7.5, -7.5, 5)}),
    (6.2, "flow", {"fl": (-2.4, 5.0), "pel": (0, 0.8), "lean": 12, "twist": 0, "hop": 0.5, "ra": (8.6, 1.2, 10), "la": (-8.6, 1.2, 10)}),
    (8, "snap", {"pel": (0, -0.4), "hop": 0, "drop": 0.8, "lean": 8, "ra": (-2.6, -3.4, 8.6), "la": (2.6, -4.8, 8.4)}),
    (10.5, "out", {"drop": 0.6, "lean": 6, "ra": (-2.2, -4.0, 8.0), "la": (2.2, -5.4, 7.8)}),
    (14, "flow", REST),
], blend=(2, 4), events={"release": 8}, aim=[[3, 0], [6, 1], [8, 0.6], [11, 0]])

ROW = {"fr": (5.6, -2.6), "fl": (-5.6, 2.4)}
DRAWN = {**ROW, "pel": (0.4, -2.0), "drop": 0.6, "lean": -8, "ra": (10.0, -7.6, -3.5), "la": (-10.0, -7.6, -3.5)}


def rolling(t, big):
    """One stroke of the tide: the arms scoop low, rise ahead and are drawn back, wider every time."""
    return [(t + 3.4, "flow", {"pel": (0, 0.8), "drop": 0.5, "lean": 12 + 4 * big, "twist": 0, "ra": (7.0, -10.4, 7), "la": (-7.0, -10.4, 7)}),
            (t + 6.6, "flow", {"pel": (0.2, 0.2), "drop": 0, "lean": 0, "ra": (6.6, -3 + 5 * big, 10.5), "la": (-6.6, -3 + 5 * big, 10.5)}),
            (t + 11, "flow", {**DRAWN, "drop": 0.3 + 0.3 * big})]


do("water/crashing_wave_charge", "Crashing Wave charging (held): a deep wide stance, and the whole body rolls with the tide: the arms scoop "
   "the water up from low ahead, lift it and draw it back past the hips, three strokes, each one wider, then it waits, coiled.", 40, [
    (0, "flow", {}),
    (3, "flow", {**ROW, "pel": (0.2, -1.4), "lean": -4, "ra": (9.5, -9.4, -2), "la": (-9.5, -9.4, -2)}),
    *rolling(3, 0.4), *rolling(14, 0.7), *rolling(25, 1.0),
    (40, "flow", {**DRAWN, "pel": (0.4, -2.4), "lean": -10, "drop": 0.8, "ra": (10.2, -6.6, -4.5), "la": (-10.2, -6.6, -4.5)}),
], layer="full", blend=(2, 3), hold=True)
do("water/crashing_wave_release", "Crashing Wave release: the arms swing up over the head with the wave and throw it forward, the bender "
   "stepping up onto it with the push ('release').", 12, [
    (0, "flow", {**DRAWN, "pel": (0.4, -2.4), "lean": -10, "drop": 0.8, "ra": (10.2, -6.6, -4.5), "la": (-10.2, -6.6, -4.5)}),
    (2.6, "flow", {"fr": (3.0, -4.6), "fl": (-3.0, 3.0), "pel": (0, -0.6), "drop": 0, "lean": -12, "ra": (6.5, 9.0, 1.0), "la": (-6.5, 9.0, 1.0)}),
    (5, "in", {"fl": (-2.6, 6.2), "fr": (2.8, -5.0), "pel": (0, 1.2), "lean": 24, "ra": (4.4, -3.4, 12.4), "la": (-4.4, -3.4, 12.4)}),
    (7, "out", {"lean": 26, "ra": (5.0, -6.0, 11.2), "la": (-5.0, -6.0, 11.2)}),
    (12, "flow", REST),
], layer="full", blend=(1, 4), events={"release": 5}, aim=strike(5, 10))

do("water/icefall", "Icefall: the hands scoop into the water and heave it up ('lift': it starts to rise) until both arms stand straight "
   "over the head; the body arches back under the weight while it freezes, and on the fall of the ice both arms hammer down.", 34, [
    (0, "flow", {}),
    (3, "flow", {"fr": (4.4, -1.4), "fl": (-4.4, 1.4), "drop": 1.2, "lean": 32, "ra": (4.6, -12.0, 8), "la": (-4.6, -12.0, 8), "head": (6, 0, 0)}),
    (6, "in", {"drop": 0.4, "lean": 6, "ra": (5.4, -4.4, 11), "la": (-5.4, -4.4, 11), "head": (0, 0, 0)}),
    (10.5, "flow", {"pel": (0, -0.4), "drop": 0, "hop": 0.6, "lean": -9, "ra": (6.4, 9.4, 3), "la": (-6.4, 9.4, 3), "head": (-12, 0, 0)}),
    (16, "flow", {"pel": (0, -0.8), "hop": 0, "lean": -11, "ra": (3.6, 10.2, 1.5), "la": (-3.6, 10.2, 1.5)}),
    (22, "flow", {"pel": (0, -1.2), "lean": -14, "ra": (2.6, 10.0, 0), "la": (-2.6, 10.0, 0), "head": (-8, 0, 0)}),
    (26, "flow", {"pel": (0, -1.6), "drop": 0.4, "lean": -18, "ra": (2.6, 9.6, -2.5), "la": (-2.6, 9.6, -2.5), "head": (0, 0, 0)}),
    (28.6, "in", {"fr": (4.0, -3.0), "fl": (-4.0, 4.0), "pel": (0, 0.8), "drop": 1.2, "lean": 34, "ra": (2.6, -8.4, 11), "la": (-2.6, -8.4, 11), "head": (4, 0, 0)}),
    (30.6, "out", {"lean": 36, "ra": (3.0, -9.4, 10), "la": (-3.0, -9.4, 10)}),
    (34, "flow", {**REST, "lean": 8}),
], layer="full", blend=(2, 6), events={"lift": 6}, longer=True, head=True)

FROST = {"fr": (2.8, -3.4), "fl": (-2.0, 3.2), "pel": (0.2, -0.9), "lean": 2, "ra": (7.4, -4.4, 8.6), "la": (-7.4, -4.4, 8.6)}
do("water/frost_barrage_on", "Frost Barrage: the two hands wind round each other before the chest, drawing the water in, then open "
   "wide with the palms down as it freezes into spikes ('ready').", 12, [
    (0, "flow", {}),
    (3, "flow", {"fr": (2.8, -3.4), "fl": (-2.0, 1.6), "pel": (0.2, -0.8), "lean": 8, "twist": 16, "ra": (3.0, -9.4, 7.6), "la": (-0.5, -2.6, 9.4)}),
    (5.5, "flow", {"twist": -8, "ra": (0.6, -2.4, 9.6), "la": (-3.2, -8.4, 8)}),
    (8, "flow", {"fl": (-2.0, 3.2), "twist": 6, "lean": 5, "ra": (2.4, -7.0, 8.6), "la": (-1.0, -3.0, 9.6)}),
    (10, "flow", {"twist": 0, "lean": -3, "ra": (9.0, -1.6, 8), "la": (-9.0, -1.6, 8)}),
    (12, "flow", FROST),
], blend=(2, 3), hold=True, events={"ready": 12})
do("water/frost_barrage_loop", "Frost Barrage held (loop): the open hands ride slowly up and down with the floating spikes, one after the "
   "other, the weight behind.", 30, [
    (0, "flow", FROST),
    (7.5, "flow", {"pel": (0.6, -0.6), "twist": 5, "ra": (7.8, -3.0, 8.6), "la": (-7.0, -5.4, 8.4)}),
    (15, "flow", {"pel": (0.2, -0.3), "twist": 0, "ra": (7.2, -4.2, 8.9), "la": (-7.2, -4.2, 8.9)}),
    (22.5, "flow", {"pel": (-0.3, -0.7), "twist": -5, "ra": (7.0, -5.4, 8.4), "la": (-7.8, -3.0, 8.6)}),
    (30, "flow", {}),
], blend=(2, 4), loop=True)
FLICK = [
    (0, "flow", {**FROST, "twist": 18, "ra": (6.5, -3.4, 7)}),
    (1.4, "lin", {"pel": (0, 0.6), "lean": 10, "twist": -30, "ra": (2.4, -2.2, 13.2), "la": (-8.4, -6, 3.5)}),
    (3.4, "out", {"lean": 11, "twist": -34, "ra": (2.8, -1.6, 13.0), "la": (-8.4, -6.4, 2.5)}),
    (8, "flow", FROST),
]
do("water/frost_barrage_fire_r", "Frost Barrage shot, right hand: the palm snaps out from the shoulder with a turn of the hips and a spike "
   "flies.", 8, FLICK, layer="overlay", blend=(1, 3), aim=[[0, 1], [5, 1], [8, 0]])
do("water/frost_barrage_fire_l", "Frost Barrage shot, left hand: the mirror of the right one.", 8, mirrored(FLICK), layer="overlay", blend=(1, 3),
   aim=[[0, 1], [5, 1], [8, 0]])
do("water/frost_barrage_off", "Frost Barrage away: the hands turn over and fall, the spikes with them.", 8, [
    (0, "flow", FROST),
    (3, "flow", {"lean": 10, "drop": 0.4, "ra": (7.6, -9, 7), "la": (-7.6, -9, 7)}),
    (8, "flow", REST),
], blend=(1, 4))

CANNON = {"fr": (3.4, -5.4), "fl": (-3.0, 4.6), "pel": (0.2, -1.6), "drop": 0.6, "lean": 4, "ra": (3.2, -6.2, 8.8), "la": (-3.2, -6.2, 8.8)}


def squeeze(t, deep):
    """Pressing a ball of water smaller, trembling harder the longer it goes on."""
    j = 0.28 * deep * (1 if int(t) % 4 < 2 else -1)
    return (t, "flow", {**CANNON, "pel": (0.2, -1.6 - 0.8 * deep), "drop": 0.6 + 0.5 * deep, "lean": 4 + 4 * deep, "twist": 2 * j,
                        "ra": (3.3 - 0.5 * deep + j, -6.2 + 0.4 * j, 8.8 - 0.8 * deep), "la": (-3.3 + 0.5 * deep + j, -6.2 - 0.4 * j, 8.8 - 0.8 * deep)})


do("water/water_cannon_charge", "Water Cannon charging (held): both arms sweep the water in from far out at the sides and press it "
   "together low before the body; the stance sinks lower and the arms tremble harder the longer it is held.", 40, [
    (0, "flow", {}),
    (3.5, "flow", {"fr": (3.2, -4.6), "fl": (-2.8, 2.6), "pel": (0.2, -0.8), "lean": -6, "ra": (12.5, -2.4, 1), "la": (-12.5, -2.4, 1)}),
    (7.5, "flow", {**CANNON, "lean": 10, "ra": (5.4, -7.2, 9.4), "la": (-5.4, -7.2, 9.4)}),
    *[squeeze(t, (t - 10) / 30) for t in range(10, 41, 2)],
], layer="full", blend=(3, 3), hold=True, tight=0.8)
SHOT = {"fr": (3.2, -6.4), "fl": (-2.8, 6.0), "pel": (0, 1.0), "drop": 0.3, "lean": 16, "ra": (2.9, -2.6, 12.8), "la": (-2.9, -2.6, 12.8)}
do("water/water_cannon_release", "Water Cannon release: the front foot slams ahead and both palms are thrown out with everything behind "
   "them; the jet bursts from between them ('release').", 6, [
    (0, "flow", {**CANNON, "pel": (0.2, -2.4), "drop": 1.1, "lean": 8, "ra": (2.8, -6.2, 8), "la": (-2.8, -6.2, 8)}),
    (2, "in", {**SHOT, "lean": 18, "pel": (0, 1.4)}),
    (6, "out", SHOT),
], layer="full", blend=(1, 1), events={"release": 2}, aim=[[0, 0], [2, 1]])


def recoil(t):
    j = 1 if t % 4 < 2 else -1
    return {**SHOT, "pel": (0, 0.7 - 0.35 * j), "lean": 15 + 1.5 * j, "twist": 1.5 * math.sin(2 * math.pi * t / 12),
            "ra": (2.9 + 0.25 * j, -2.6 + 0.4 * j, 12.6 - 0.4 * j), "la": (-2.9 + 0.25 * j, -2.6 - 0.4 * j, 12.6 - 0.4 * j)}


do("water/water_cannon_fire", "Water Cannon firing (held while the jet lasts): the arms locked straight out, the body thrown against the "
   "recoil in a long low stance, shaking with it.", 12, [(t, "flow", recoil(t)) for t in range(0, 13, 1)], layer="full", blend=(1, 3), hold=True,
   aim=1, tight=0.6)
do("water/water_cannon_end", "Water Cannon ends: the push runs out, the bender comes up out of it and shakes the water off both hands.", 10, [
    (0, "flow", SHOT),
    (3, "flow", {"pel": (0, -0.8), "drop": 0, "lean": 0, "ra": (6.5, -5.0, 9), "la": (-6.5, -5.0, 9)}),
    (5.4, "in", {"lean": 6, "ra": (9.5, -9.0, 3), "la": (-9.5, -9.0, 3)}),
    (10, "flow", REST),
], layer="full", blend=(1, 3), aim=[[0, 1], [3, 0]])

SPOUT = {"fr": (2.4, 1.6, 2.4), "fl": (-1.6, 0.0, -0.8), "ra": (12.0, -3.0, 4.0), "la": (-12.0, -3.0, 4.0)}


def spout(t):
    a = 2 * math.pi * t / 40
    return {**SPOUT, "fr": (2.4, 1.8 + 0.8 * math.sin(a), 2.4 + 0.6 * math.sin(a)), "pel": (0.9 * math.sin(a), 0), "hop": 0.5 * math.sin(2 * a), "lean": 4 + 2 * math.sin(2 * a),
            "twist": 13 * math.sin(a), "tilt": 5 * math.cos(a), "ra": ring(t, 40, 11.2, -2.2, 2.8, 4.4, 0.0, 1.1), "la": ring(40 - t, 40, -11.2, -2.2, 2.8, 4.4, 0.0, 1.1)}


do("water/water_spout_start", "Water Spout start: a deep coil with the hands low at the water, then it lifts the bender and both arms "
   "float out and up to ride it, one knee drawn up ('ready').", 10, [
    (0, "flow", {}),
    (3.4, "flow", {"fr": (2.4, -0.8), "fl": (-2.4, 0.8), "drop": 1.8, "lean": 28, "ra": (6.5, -11.6, 5), "la": (-6.5, -11.6, 5)}),
    (6.5, "flow", {"fr": (2.2, 0.8, 1.6), "fl": (-1.8, 0.0, -0.6), "drop": 0, "hop": 1.0, "lean": -8, "ra": (9.5, 5.0, 3), "la": (-9.5, 5.0, 3)}),
    (10, "flow", spout(0)),
], layer="full", blend=(2, 3), hold=True, stance=False, events={"ready": 10})
do("water/water_spout_loop", "Water Spout riding (loop): upright on the column, one knee a little up, the arms wide and tracing great slow "
   "circles that steer the water, hips and shoulders swaying with its swell.", 40, [(t, "flow", spout(t)) for t in range(0, 38, 4)] + [(40, "flow", {})],
   layer="full", blend=(3, 4), loop=True, stance=False)
do("water/water_spout_end", "Water Spout end: the arms press the water down and the bender sinks with it, knees soft for the landing.", 10, [
    (0, "flow", spout(0)),
    (4, "flow", {"fr": (2.2, 0.0), "fl": (-2.2, 0.0), "pel": (0, 0), "hop": 0, "tilt": 0, "twist": 0, "lean": 10, "drop": 0.6, "ra": (8.5, -8.0, 5), "la": (-8.5, -8.0, 5)}),
    (10, "flow", REST),
], layer="full", blend=(1, 4), stance=False)

# ================================================================== fire

FIREBALL = [
    (0, "flow", {"ra": (6, -8, 4), "la": (-4, -6, 8), "twist": 8}),
    (2, "flow", {"fr": (2.8, -5.2), "fl": (-2.0, 2.5), "pel": (0.3, -1.4), "lean": -4, "twist": 42, "tilt": 4,
                 "ra": (7.5, -7.5, -3), "la": (-3, -2.5, 11)}),
    (4, "snap", {"fr": (2.6, -6.0), "fl": (-2.2, 6.6), "pel": (0, 1.4), "lean": 12, "twist": -40, "tilt": -2,
                 "ra": (0.8, -1.6, 14), "la": (-7, -8.5, -2)}),
    (6.5, "out", {"pel": (0, 1.6), "lean": 13, "twist": -44, "ra": (1.4, -1.0, 13.2)}),
    (9, "flow", {"pel": (0, 0.4), "lean": 5, "twist": -14, "ra": (5, -6, 8.5), "la": (-6.4, -8.5, 3)}),
    (12, "flow", REST),
]
do("fire/fireball_r", "Fireball, right fist: chambered at the hip behind the reaching left hand, then a straight reverse punch "
   "with the whole body in it: hips, shoulders, fist, in a long bow stance ('release').", 12, FIREBALL, blend=(1, 4), events={"release": 4},
   aim=strike(4, 10))
do("fire/fireball_l", "Fireball, left fist: the mirror of the right one, so a volley goes left, right, left.", 12, mirrored(FIREBALL),
   blend=(1, 4), events={"release": 4}, aim=strike(4, 10))

STREAM = {"fr": (3.0, -5.8), "fl": (-2.6, 5.6), "pel": (0, 0.9), "lean": 14, "ra": (2.6, -1.8, 12.8), "la": (-2.6, -2.8, 12.6)}


def streaming(t):
    j = 1 if t % 4 < 2 else -1
    a = 2 * math.pi * t / 16
    return {**STREAM, "pel": (0.5 * math.sin(a), 0.7 - 0.3 * j), "lean": 14 + 1.4 * j, "twist": 6 * math.sin(a), "tilt": 2 * math.cos(a),
            "ra": (2.7 + 0.5 * math.sin(a), -2.1 + 0.6 * math.cos(a) + 0.25 * j, 12.6 - 0.35 * j), "la": (-2.7 + 0.5 * math.sin(a), -2.5 + 0.6 * math.cos(a) - 0.25 * j, 12.5 - 0.35 * j)}


do("fire/flame_stream_start", "Flame Stream start: both fists tear back to the hips as the front foot lifts, then drive ahead together "
   "into a long stance; the fire pours from them on 'release'.", 6, [
    (0, "flow", {}),
    (1.9, "flow", {"fr": (2.9, -4.8), "fl": (-2.4, 1.8), "pel": (0.2, -1.6), "lean": -7, "ra": (7.0, -8.0, -3.5), "la": (-7.0, -8.0, -3.5)}),
    (4, "snap", {**STREAM, "pel": (0, 1.3), "lean": 17}),
    (6, "out", streaming(0)),
], blend=(1, 3), hold=True, events={"release": 4}, aim=[[2, 0], [4, 1]])
do("fire/flame_stream_loop", "Flame Stream loop: both fists out, shaking with the push of the fire, the body leaning hard into it and "
   "weaving slowly from side to side.", 16, [(t, "flow", streaming(t)) for t in range(0, 16)] + [(16, "flow", {})], blend=(3, 5), loop=True,
   aim=1, tight=0.6)
do("fire/flame_stream_end", "Flame Stream end: the fists are torn back to the hips, a long breath out, and the arms sink.", 10, [
    (0, "flow", streaming(0)),
    (3, "out", {"pel": (0, -1.0), "lean": -3, "twist": 0, "tilt": 0, "ra": (7.2, -7.4, -1.5), "la": (-7.2, -7.4, -1.5)}),
    (6, "flow", {"pel": (0, -0.4), "lean": 3, "ra": (7.2, -8.4, 1), "la": (-7.2, -8.4, 1)}),
    (10, "flow", REST),
], blend=(1, 5), aim=[[0, 1], [2.5, 0]])

do("fire/flame_guard", "Flame Guard: a stamp down into a wide stance and the forearms slam crossed before the chest (the guard is up from "
   "'guard'); it presses against the blow, then both arms burst open and throw it off.", 16, [
    (0, "flow", {}),
    (2, "in", {"fr": (4.6, -2.6), "fl": (-4.6, 2.2), "pel": (0, -0.4), "drop": 0.8, "lean": 7, "ra": (-2.4, -2.4, 8.4), "la": (2.4, -3.6, 8.2)}),
    (6, "flow", {"pel": (0, -1.0), "lean": 4, "ra": (-2.2, -2.8, 8.0), "la": (2.2, -4.0, 7.8)}),
    (10, "flow", {"pel": (0, -0.2), "lean": 9, "ra": (-2.4, -2.6, 8.4), "la": (2.4, -3.8, 8.2)}),
    (12, "in", {"pel": (0, 0.6), "drop": 0.2, "lean": -5, "ra": (11.6, -2.0, 5.5), "la": (-11.6, -2.0, 5.5)}),
    (16, "flow", {**REST, "fr": (3.0, -1.6), "fl": (-3.0, 1.4)}),
], blend=(1, 4), events={"guard": 2})

do("fire/fire_slam", "Fire Slam: the arms sweep up from both sides and gather the fire overhead ('gather'), the bender coils and leaps "
   "with it, hurls it down from the top of the leap ('release') and lands behind it, both fists hammering the ground in a deep lunge "
   "as it strikes.", 25, [
    (0, "flow", {}),
    (2.6, "flow", {"fr": (3.0, -1.4), "fl": (-3.0, 1.4), "drop": 0.8, "lean": 14, "ra": (11, -8, 2), "la": (-11, -8, 2)}),
    (6, "flow", {"drop": 0, "hop": 0.4, "lean": -10, "ra": (3.2, 9.8, 1.5), "la": (-3.2, 9.8, 1.5), "head": (-8, 0, 0)}),
    (8.8, "flow", {"fr": (3.0, -2.2), "fl": (-3.0, 2.0), "pel": (0, -0.6), "drop": 1.8, "hop": 0, "lean": 6, "ra": (2.8, 8.6, 2.5), "la": (-2.8, 8.6, 2.5), "head": (0, 0, 0)}),
    (12, "out", {"fr": (2.6, 3.4, -4.6), "fl": (-2.4, 5.6, 3.8), "pel": (0, 0), "drop": 0, "hop": 6.0, "lean": -20, "ra": (2.6, 9.4, -3.2), "la": (-2.6, 9.4, -3.2)}),
    (14, "soft", {"fr": (2.8, 2.4, -5.2), "fl": (-2.6, 4.0, 5.2), "hop": 4.6, "lean": 2, "ra": (2.5, 7.6, 8.0), "la": (-2.5, 7.6, 8.0)}),
    (16.8, "in", {"fr": (3.0, -6.0), "fl": (-2.8, 6.4), "pel": (0, 1.6), "hop": 0, "drop": 1.5, "lean": 43, "ra": (2.4, -9.8, 11), "la": (-2.4, -9.8, 11)}),
    (19.6, "out", {"lean": 45, "drop": 1.6, "ra": (2.8, -10.4, 10), "la": (-2.8, -10.4, 10)}),
    (25, "flow", {**REST, "lean": 10, "fr": (2.4, -2.6), "fl": (-2.4, 2.6)}),
], layer="full", blend=(2, 5), stance=False, events={"gather": 6, "release": 14}, head=True, longer=True)

ROOTED = {"fr": (5.0, -3.4), "fl": (-4.6, 4.2)}
CHAMBER = {**ROOTED, "pel": (0.2, -1.8), "drop": 0.6, "lean": -9, "ra": (7.2, -7.0, -4.5), "la": (-7.2, -7.0, -4.5)}
BLAST = {**ROOTED, "pel": (0, 1.0), "drop": 0.8, "lean": 18, "ra": (2.9, -2.2, 12.8), "la": (-2.9, -2.2, 12.8)}


def blasting(t):
    j = 1 if t % 2 < 1 else -1
    a = 2 * math.pi * t / 12
    return {**BLAST, "pel": (0.3 * math.sin(a), 0.8 - 0.4 * j), "drop": 0.8 + 0.2 * j, "lean": 17 + 1.6 * j, "twist": 3 * math.sin(a),
            "ra": (3.0 + 0.3 * j, -2.2 + 0.5 * math.sin(a) + 0.3 * j, 12.7 - 0.5 * j), "la": (-3.0 + 0.3 * j, -2.2 + 0.5 * math.sin(a) - 0.3 * j, 12.7 - 0.5 * j)}


do("fire/inferno_blast_start", "Inferno Blast start: a stamp to each side into a deep wide stance while both fists are wound back to the "
   "hips and the fire builds; the chest opens, then both palms drive ahead and the blast erupts ('release').", 10, [
    (0, "flow", {}),
    (2.4, "flow", {"fr": (5.0, -3.4), "fl": (-2.4, 1.0), "pel": (0.4, -0.4), "lean": 8, "ra": (9.5, -3.0, 6), "la": (-9.5, -3.0, 6)}),
    (5.2, "flow", {**CHAMBER, "lean": -5, "pel": (0.2, -1.2)}),
    (8, "flow", CHAMBER),
    (10, "snap", BLAST),
], layer="full", blend=(2, 3), hold=True, events={"release": 10}, aim=[[8, 0], [10, 1]])
do("fire/inferno_blast_noon_start", "Inferno Blast (Noon) start: both arms rise to the sun overhead, the face turned up to it; its heat is "
   "drawn down in two wide arcs to the hips, the stance sinking under it, and then all of it is unleashed ('release').", 18, [
    (0, "flow", {}),
    (2.4, "flow", {"fr": (3.2, -1.4), "fl": (-3.0, 1.4), "lean": -2, "ra": (12.6, -3.0, 2.5), "la": (-12.6, -3.0, 2.5), "head": (-8, 0, 0)}),
    (5, "flow", {"fr": (4.4, -2.4), "fl": (-4.2, 2.6), "hop": 0.5, "lean": -12, "ra": (4.6, 10.0, 1.5), "la": (-4.6, 10.0, 1.5), "head": (-26, 0, 0)}),
    (8, "flow", {"hop": 0, "lean": -14, "ra": (3.0, 10.2, 0.5), "la": (-3.0, 10.2, 0.5), "head": (-30, 0, 0)}),
    (11.5, "flow", {**ROOTED, "pel": (0, -0.8), "drop": 0.4, "lean": -6, "ra": (12.8, -0.5, 1), "la": (-12.8, -0.5, 1), "head": (-6, 0, 0)}),
    (15.6, "flow", {**CHAMBER, "drop": 1.4, "pel": (0.2, -2.4), "lean": -10, "head": (0, 0, 0)}),
    (18, "snap", {**BLAST, "lean": 21}),
], layer="full", blend=(2, 3), hold=True, events={"release": 18}, aim=[[15.5, 0], [18, 1]], head=True)
do("fire/inferno_blast_loop", "Inferno Blast loop: rooted in the wide stance, both palms ahead, the whole body shuddering with the force of "
   "the blast.", 12, [(t / 2, "lin", blasting(t / 2)) for t in range(0, 24)] + [(12, "lin", {})], layer="full", blend=(3, 5), loop=True, aim=1, tight=0.6)
do("fire/inferno_blast_end", "Inferno Blast end: the push dies, the bender rocks back, draws the hands down before the body and breathes "
   "out.", 12, [
    (0, "flow", BLAST),
    (3.5, "flow", {"pel": (0, -1.6), "drop": 0, "lean": -5, "ra": (5.0, 0.0, 9.5), "la": (-5.0, 0.0, 9.5)}),
    (7.5, "flow", {"pel": (0, -0.4), "lean": 5, "ra": (4.6, -8.4, 6.5), "la": (-4.6, -8.4, 6.5)}),
    (12, "flow", {**REST, "fr": (2.8, -1.4), "fl": (-2.8, 1.4)}),
], layer="full", blend=(1, 5), aim=[[0, 1], [3, 0]])

HOVER = {"fr": (2.2, 0.5, 0.6), "fl": (-1.8, 1.8, -2.4), "lean": 12, "ra": (9.4, -8.6, -2.8), "la": (-9.4, -8.6, -2.8)}


def hovering(t):
    a = 2 * math.pi * t / 20
    return {**HOVER, "hop": 0.4 * math.sin(a), "lean": 12 + 2 * math.sin(a), "tilt": 4 * math.cos(a), "twist": 4 * math.sin(a),
            "fr": (2.2, 0.8 + 0.4 * math.sin(a), 0.8 + 0.8 * math.sin(a)), "fl": (-1.8, 1.8 - 0.4 * math.sin(a), -2.4 - 0.8 * math.sin(a)),
            "ra": (9.6, -8.4 + 1.0 * math.cos(a), -2.6 + 1.0 * math.sin(a)), "la": (-9.6, -8.4 - 1.0 * math.cos(a), -2.6 - 1.0 * math.sin(a))}


do("fire/fire_jet_start", "Fire Jet take-off: a deep crouch with the fists drawn back, then the legs drive down straight as the fire bursts "
   "from the feet and the right fist is thrown up along the flight.", 8, [
    (0, "flow", {}),
    (2.6, "flow", {"fr": (2.6, -1.6), "fl": (-2.6, 1.2), "drop": 2.2, "lean": 30, "ra": (7.5, -9.6, -5), "la": (-7.5, -9.6, -5)}),
    (3.9, "flow", {"drop": 1.0, "lean": 18, "twist": -8, "ra": (6.4, -3.4, 10), "la": (-7.5, -9.4, -4.5)}),
    (5.2, "out", {"fr": (1.8, 0.5, -1.2), "fl": (-1.8, 0.5, -1.8), "drop": 0, "hop": 1.5, "lean": 4, "twist": -16, "ra": (3.4, 9.6, 3), "la": (-7.5, -9.4, -4)}),
    (6.7, "flow", {"hop": 0.8, "lean": 8, "twist": -4, "ra": (12.4, 0.5, 2), "la": (-8.6, -9.0, -3.5)}),
    (8, "flow", {**hovering(0), "twist": 0}),
], layer="full", blend=(1, 3), stance=False)
do("fire/fire_jet_loop", "Fire Jet hovering (the flight itself is laid along the look by FireJetPose): upright on the fire, one leg trailing, "
   "the palms held down at the sides and forever correcting the balance.", 20, [(t, "flow", hovering(t)) for t in range(0, 19, 2)] + [(20, "flow", {})],
   layer="full", blend=(3, 5), loop=True, stance=False)

# the Fire Bow: an archer's stance, side-on, the bow arm to the target. The hands keep the places the bow is drawn between.
ARCHER = {"fr": (2.6, -5.0), "fl": (-1.8, 4.6)}
REST_BOW = {**ARCHER, "pel": (0.2, -0.8), "lean": 2, "twist": 42, "ra": (-0.1, -6.4, 4.9), "la": (-2.8, -5.0, 12.8)}
FULL_DRAW = {**ARCHER, "pel": (0, -1.2), "lean": -5, "twist": 70, "ra": (-1.0, -1.8, 3.6), "la": (-1.7, -1.8, 14.6)}
EMPTY = {**ARCHER, "pel": (0.2, -0.6), "lean": 4, "twist": 36, "la": (-3.1, -5.1, 12.3)}
do("fire/fire_bow_form", "Fire Bow forms: the palms meet before the chest round a flame and tear it apart: the left hand drives ahead with "
   "the grip, the right sweeps up the length of the bow to its tip and down again, drawing the limbs out of the fire, as the body "
   "turns side-on into an archer's stance; then it sets the arrow on the string.", 16, [
    (0, "flow", {}),
    (2.7, "flow", {"fr": (2.4, -1.6), "fl": (-2.0, 1.0), "drop": 0.6, "lean": 10, "twist": 10, "ra": (1.4, -7.6, 7), "la": (-1.4, -7.6, 7.6)}),
    (5.4, "flow", {"fr": (2.6, -5.0), "fl": (-1.8, 3.4), "drop": 0, "pel": (0, -0.4), "lean": -5, "twist": 22, "ra": (2.6, 5.2, 7.5), "la": (-3.0, -3.6, 11.6)}),
    (8.6, "flow", {"fl": (-1.8, 4.6), "pel": (0, 0.2), "lean": 4, "twist": 28, "ra": (3.2, -6.6, 8.4), "la": (-3.0, -4.2, 12.0)}),
    (11, "flow", {"twist": 36, "lean": 3, "ra": (1.4, -8.4, 5.4), "la": (-3.0, -4.8, 12.5)}),
    (13.4, "flow", {"twist": 40, "ra": (0.4, -6.2, 5.3), "la": (-2.9, -5.0, 12.7)}),
    (16, "flow", REST_BOW),
], blend=(2, 4), aim=[[4, 0], [10, 1]])
do("fire/fire_bow_hold", "Fire Bow at rest (loop): side-on, the bow held low ahead with an arrow on the string, breathing slowly.", 40, [
    (0, "flow", REST_BOW),
    (20, "flow", {**REST_BOW, "pel": (0.2, -1.2), "twist": 45, "lean": 0, "ra": (-0.1, -6.0, 4.9), "la": (-2.8, -4.7, 12.9)}),
    (40, "flow", {}),
], blend=(4, 4), loop=True, aim=1)
do("fire/fire_bow_nock", "Fire Bow nock: the right hand brings the new arrow up from the hip and sets it on the string ('nock').", 8, [
    (0, "flow", {**EMPTY, "ra": (0.9, -9.3, 3.1)}),
    (3.4, "flow", {"twist": 38, "ra": (1.4, -7.2, 5.4), "la": (-3.0, -5.1, 12.5)}),
    (6, "in", {"twist": 42, "lean": 2, "ra": (-0.4, -6.0, 4.9), "la": (-2.8, -5.0, 12.8)}),
    (8, "flow", REST_BOW),
], blend=(1, 4), events={"nock": 6}, aim=1)
do("fire/fire_bow_draw", "Fire Bow draw (held): the bow arm comes up level at the target as the torso turns fully side-on, and the right hand "
   "pulls the string back past the chin, the weight settling onto the back foot; it holds there, the arm shaking a little.", 12, [
    (0, "flow", REST_BOW),
    (3, "flow", {"twist": 58, "lean": -1, "pel": (0, -0.6), "ra": (-1.2, -3.4, 5.4), "la": (-2.3, -2.6, 14.2)}),
    (7.5, "out", {**FULL_DRAW, "ra": (-1.0, -1.6, 3.8)}),
    (10, "flow", {**FULL_DRAW, "twist": 69}),
    (12, "flow", FULL_DRAW),
], blend=(2, 4), hold=True, aim=1)
do("fire/fire_bow_release", "Fire Bow release: the string slips and the beam leaves ('release'); the right hand flies back in line behind "
   "the shoulder, the bow arm kicks up with the recoil and the weight rocks back; then both settle and the right hand drops to the "
   "hip for the next arrow ('recover').", 12, [
    (0, "flow", FULL_DRAW),
    (1.8, "lin", {"pel": (0, -2.0), "lean": -8, "twist": 74, "ra": (4.4, -0.6, -13.0), "la": (-1.5, -0.6, 14.4)}),
    (4, "out", {"pel": (0, -2.2), "lean": -9, "ra": (5.4, -1.4, -13.0), "la": (-1.6, 0.4, 14.2)}),
    (8, "flow", {"pel": (0.1, -1.2), "lean": -2, "twist": 56, "ra": (7.4, -8.0, -8), "la": (-2.4, -3.0, 13.9)}),
    (12, "flow", {**EMPTY, "twist": 42, "ra": (2.6, -11.2, 0.6), "la": (-2.9, -4.4, 13.0)}),
], blend=(1, 4), events={"release": 1, "recover": 12}, aim=[[0, 1], [6, 1], [12, 0.7]])
do("fire/fire_bow_reload", "Fire Bow reload (held): the right hand turns palm up at the hip and a flame gathers in it; it is rolled and kneaded "
   "into a new arrow before the stomach, the hand turning slowly, and waits there for the string.", 56, [
    (0, "flow", {**EMPTY, "twist": 42, "ra": (2.6, -11.2, 0.6), "la": (-2.9, -4.4, 13.0)}),
    (9, "flow", {**EMPTY, "ra": (3.4, -11.0, -1.6)}),
    (18, "flow", {"pel": (0.3, -0.9), "ra": (0.9, -9.6, 2.8)}),
    (27, "flow", {"pel": (0.2, -0.5), "twist": 38, "ra": (2.6, -9.6, 3.4), "la": (-3.0, -4.9, 12.4)}),
    (36, "flow", {"pel": (0.3, -0.8), "twist": 35, "ra": (0.0, -9.0, 3.0), "la": (-3.1, -5.1, 12.3)}),
    (45, "flow", {"pel": (0.2, -0.5), "ra": (1.6, -9.5, 3.4)}),
    (56, "flow", {**EMPTY, "ra": (0.9, -9.3, 3.1)}),
], blend=(2, 4), hold=True, aim=0.7)
do("fire/fire_bow_off", "Fire Bow put away: both hands are flung out and down, scattering the bow into sparks, and the body turns back.", 10, [
    (0, "flow", REST_BOW),
    (2, "in", {"fr": (2.6, -3.4), "fl": (-2.2, 2.8), "lean": 6, "twist": 8, "ra": (11, -6.0, 4), "la": (-11, -6.0, 5)}),
    (4.5, "out", {"lean": 3, "ra": (10.6, -8.4, 1.5), "la": (-10.6, -8.4, 2.5)}),
    (10, "flow", REST),
], blend=(1, 4), aim=[[0, 1], [2, 0]])

# ================================================================== earth

HORSE = {"fr": (6.4, -0.6), "fl": (-6.4, 0.6)}
WALL = {**HORSE, "pel": (0, 0), "drop": 0.6, "lean": 7, "ra": (5.4, -0.6, 11.4), "la": (-5.4, -0.6, 11.4)}
do("earth/stone_wall_start", "Stone Wall start: the right foot stamps out into the horse stance with both hands low and palms up ('release': the "
   "stone answers), and they lift it, slow and heavy, to the height of the shoulders.", 8, [
    (0, "flow", {}),
    (2, "flow", {"fl": (-4.0, 0.4), "fr": (4.4, 3.0, 1.0), "drop": 0.2, "lean": 12, "ra": (7.0, -10.4, 6), "la": (-7.0, -10.4, 6)}),
    (4, "in", {**HORSE, "drop": 1.2, "lean": 16, "ra": (6.4, -9.8, 8), "la": (-6.4, -9.8, 8)}),
    (8, "out", WALL),
], blend=(2, 3), hold=True, events={"release": 4})


def holding(t):
    a = 2 * math.pi * t / 20
    j = 1 if t % 4 < 2 else -1
    return {**WALL, "pel": (0.2 * j, 0.3 * math.sin(a)), "drop": 0.7 + 0.25 * math.sin(a), "lean": 7 + 1.5 * math.sin(a),
            "ra": (5.4, -0.6 + 0.35 * j + 0.4 * math.sin(a), 11.4), "la": (-5.4, -0.6 - 0.35 * j + 0.4 * math.sin(a), 11.4)}


do("earth/stone_wall_loop", "Stone Wall held: rooted in the horse stance, both palms up against the weight of the wall, the arms straining.", 20,
   [(t, "flow", holding(t)) for t in range(0, 19, 2)] + [(20, "flow", {})], blend=(2, 4), loop=True, tight=0.7)
do("earth/stone_wall_end", "Stone Wall released: the palms turn over and press down, and the wall goes to rubble with them.", 10, [
    (0, "flow", holding(0)),
    (3.4, "in", {"drop": 1.3, "lean": 15, "ra": (6.6, -9.6, 7), "la": (-6.6, -9.6, 7)}),
    (5.4, "out", {"drop": 1.1, "lean": 12, "ra": (7.4, -10.4, 5), "la": (-7.4, -10.4, 5)}),
    (10, "flow", {**REST, "fr": (3.2, -0.6), "fl": (-3.2, 0.6)}),
], blend=(1, 4))

do("earth/boulder_raise", "Boulder Throw, the lift: the right knee is pulled up and stamped down into the horse stance ('release': the boulder "
   "bursts from the ground); both hands go under it and heave it up, palms to the sky.", 16, [
    (0, "flow", {}),
    (4, "flow", {"fl": (-2.6, 0.4), "fr": (3.0, 7.4, 6.0), "pel": (0.3, -0.4), "lean": -6, "ra": (7.6, -6.6, -2), "la": (-7.6, -6.6, -2)}),
    (7, "in", {"fr": (6.2, 1.6), "fl": (-4.8, -1.2), "pel": (0, 0), "drop": 1.3, "lean": 20, "ra": (6.4, -10.6, 6.5), "la": (-6.4, -10.6, 6.5)}),
    (9, "flow", {"drop": 1.0, "lean": 16, "ra": (5.6, -9.0, 9), "la": (-5.6, -9.0, 9)}),
    (12.6, "flow", {"drop": 0, "lean": -5, "ra": (5.6, 1.6, 10.6), "la": (-5.6, 1.6, 10.6)}),
    (16, "flow", {"fr": (4.0, 1.0), "fl": (-3.6, -0.8), "lean": 0, "ra": (6.4, -4.4, 9), "la": (-6.4, -4.4, 9)}),
], layer="full", blend=(2, 5), stance=False, events={"release": 7})
def weighing(t):
    a = 2 * math.pi * t / 40
    return {"fr": (4.0, 1.0), "fl": (-3.6, -0.8), "pel": (0.4 * math.sin(a), 0), "drop": 0.3 + 0.2 * math.sin(a), "lean": 1 - 1.5 * math.sin(a), "twist": 4 * math.sin(a),
            "ra": (5.8, -4.0 + 0.9 * math.sin(a), 9.6), "la": (-5.8, -4.0 + 0.9 * math.sin(a - 0.7), 9.6)}


do("earth/boulder_hold", "Boulder Throw, the boulder borne (loop): both hands stay out under its weight, palms up, rising and sinking with it, "
   "while the bender may walk about.", 40, [(t, "flow", weighing(t)) for t in range(0, 40, 5)] + [(40, "flow", {})], blend=(5, 5), loop=True)
do("earth/boulder_throw", "Boulder Throw: the right palm is driven straight ahead out of the hip with the whole weight behind it, the left "
   "torn back, and the stone flies.", 12, [
    (0, "flow", {"fr": (3.0, -4.6), "fl": (-3.0, 2.6), "pel": (0.2, -0.8), "drop": 0.4, "lean": 2, "twist": 34, "ra": (7.6, -6.0, 1), "la": (-3, -2.6, 11)}),
    (1.8, "in", {"fr": (3.0, -5.8), "fl": (-3.0, 6.0), "pel": (0, 1.2), "drop": 0.8, "lean": 15, "twist": -38, "ra": (1.0, -1.8, 13.8), "la": (-7.6, -7.4, -2.5)}),
    (5, "out", {"lean": 17, "twist": -42, "ra": (1.4, -1.4, 13.4)}),
    (12, "flow", REST),
], blend=(1, 4), aim=[[0, 0.5], [1.8, 1], [6, 1], [9, 0]])

SKY = {**HORSE, "drop": 0.6, "lean": -6, "ra": (6.2, 8.4, 3.4), "la": (-6.2, 8.4, 3.4)}


def bearing(t):
    a = 2 * math.pi * t / 12
    j = 1 if t % 2 < 1 else -1
    return {**SKY, "drop": 0.7 + 0.3 * math.sin(a), "lean": -6 + 1.2 * math.sin(a), "tilt": 1.2 * math.sin(a),
            "ra": (6.2, 8.4 + 0.5 * math.sin(a) + 0.2 * j, 3.4), "la": (-6.2, 8.4 - 0.5 * math.sin(a) - 0.2 * j, 3.4)}


do("earth/rising_pillar_start", "Rising Pillar start: the bender drops into the horse stance with both fists driven down at the ground, then "
   "thrusts them up overhead and the stone rises under the feet ('release').", 8, [
    (0, "flow", {}),
    (3, "in", {**HORSE, "drop": 1.8, "lean": 26, "ra": (5.0, -11.6, 6), "la": (-5.0, -11.6, 6)}),
    (6, "in", {**SKY, "drop": 0.2, "ra": (5.6, 8.8, 3.0), "la": (-5.6, 8.8, 3.0)}),
    (8, "out", bearing(0)),
], layer="full", blend=(2, 3), hold=True, stance=False, events={"release": 6})
do("earth/rising_pillar_loop", "Rising Pillar held: legs braced wide on the rising stone, both arms bearing the sky, straining.", 12,
   [(t, "flow", bearing(t)) for t in range(0, 12)] + [(12, "flow", {})], layer="full", blend=(2, 5), loop=True, stance=False, tight=0.7)
do("earth/rising_pillar_end", "Rising Pillar stops: both fists are pulled down to the hips and the stone stands; the stance comes up.", 10, [
    (0, "flow", bearing(0)),
    (3.4, "in", {"drop": 1.2, "lean": 8, "tilt": 0, "ra": (7.4, -7.6, 1.5), "la": (-7.4, -7.6, 1.5)}),
    (6, "out", {"drop": 0.9, "lean": 5, "ra": (7.6, -8.2, 1), "la": (-7.6, -8.2, 1)}),
    (10, "flow", {**REST, "fr": (3.0, -0.6), "fl": (-3.0, 0.6)}),
], layer="full", blend=(1, 5), stance=False)

do("earth/stone_armor_on", "Stone Armor on: a stamp left, a stamp right into the horse stance, and the arms sweep up from the ground along the "
   "body as the rock climbs it; the fists crash together before the chest and the last plates close.", 16, [
    (0, "flow", {}),
    (2, "flow", {"fr": (3.4, 0.0), "fl": (-3.4, 4.0, 2.0), "pel": (-0.2, 0), "lean": 4, "tilt": 5, "ra": (8, -8, 3), "la": (-8, -8, 3)}),
    (4, "in", {"fl": (-5.6, 0.6), "fr": (3.4, -0.4), "tilt": -4, "drop": 0.8, "lean": 14, "ra": (7.4, -10.8, 4), "la": (-7.4, -10.8, 4)}),
    (6, "flow", {"fr": (4.4, 4.2, 1.6), "fl": (-5.4, 0.6), "pel": (1.2, 0), "drop": 0.2, "lean": 8, "tilt": -5}),
    (8, "in", {**HORSE, "pel": (0, 0), "drop": 1.5, "tilt": 0, "lean": 24, "ra": (5.6, -11.6, 6), "la": (-5.6, -11.6, 6)}),
    (11, "flow", {"drop": 0.4, "lean": -6, "ra": (9.6, 0.4, 6), "la": (-9.6, 0.4, 6)}),
    (12.8, "in", {"drop": 1.0, "lean": 7, "ra": (1.7, -4.6, 9.0), "la": (-1.7, -4.6, 9.0)}),
    (16, "out", {"drop": 0.7, "lean": 3, "ra": (3.6, -6.8, 8), "la": (-3.6, -6.8, 8)}),
], layer="full", blend=(2, 5), stance=False)
do("earth/stone_armor_off", "Stone Armor off: the arms cross and burst open, the chest thrown out, and the rock flies off in every direction.", 10, [
    (0, "flow", {}),
    (2.4, "flow", {"fr": (4.4, -0.6), "fl": (-4.4, 0.6), "drop": 0.8, "lean": 18, "ra": (-2.4, -6.4, 7.4), "la": (2.4, -7.4, 7.2)}),
    (4.4, "in", {"drop": 0, "lean": -13, "ra": (12.4, 0.4, -1), "la": (-12.4, 0.4, -1)}),
    (6.4, "out", {"lean": -9, "ra": (12.0, -3.0, -1), "la": (-12.0, -3.0, -1)}),
    (10, "flow", {**REST, "fr": (2.8, -0.6), "fl": (-2.8, 0.6)}),
], blend=(1, 4))

do("earth/dust_veil_on", "Dust Veil: the bender drops low and turns once round on the left foot, the right leg stretched out and sweeping the "
   "ground, and stamps out of the turn with both arms flung wide as the dust bursts up ('release').", 16, [
    (0, "flow", {}),
    (2, "flow", {"fr": (3.0, 1.0), "fl": (-1.6, 0.0), "pel": (-0.8, 0), "drop": 1.6, "lean": 18, "twist": -34, "ra": (-3.0, -8.6, 7), "la": (-9.5, -7.0, -1)}),
    (4.6, "flow", {"turn": 170, "fr": (7.6, 0.6, 1.0), "fl": (-0.6, 0.0), "pel": (-0.6, 0), "drop": 2.4, "lean": 20, "tilt": -10, "twist": 10, "ra": (12, -5.4, 2), "la": (-11, -6.0, 3)}),
    (6.8, "flow", {"turn": 325, "fr": (6.8, 0.6, 1.4), "drop": 1.8, "lean": 14, "tilt": -5, "ra": (9.0, -8, 4), "la": (-9.0, -8, 4)}),
    (8, "in", {"turn": 360, **HORSE, "pel": (0, 0), "drop": 1.4, "tilt": 0, "twist": 0, "lean": 22, "ra": (8.0, -10.0, 4.5), "la": (-8.0, -10.0, 4.5)}),
    (10.6, "out", {"drop": 0.4, "lean": -8, "ra": (12.4, 1.8, 2), "la": (-12.4, 1.8, 2)}),
    (16, "flow", {**REST, "turn": 360, "fr": (3.0, -0.6), "fl": (-3.0, 0.6)}),
], layer="full", blend=(2, 5), stance=False, events={"release": 8})
do("earth/dust_veil_off", "Dust Veil off: both hands reach together into the dust and tear it apart to the sides.", 12, [
    (0, "flow", {}),
    (3.4, "flow", {"fr": (3.0, -3.4), "fl": (-2.8, 3.0), "pel": (0, 0.6), "drop": 0.4, "lean": 14, "ra": (0.8, -3.2, 10.6), "la": (-0.8, -4.4, 10.6)}),
    (6, "in", {"pel": (0, -1.0), "drop": 0.6, "lean": -6, "ra": (12.6, -2.0, 1), "la": (-12.6, -2.0, 1)}),
    (8, "out", {"lean": -4, "ra": (12.0, -5.0, -1), "la": (-12.0, -5.0, -1)}),
    (12, "flow", REST),
], blend=(1, 4))

GRIP = {"fr": (6.8, 0.6), "fl": (-6.8, 0.2), "drop": 1.6, "lean": 36, "ra": (6.8, -10.4, 8.6), "la": (-6.8, -10.4, 8.6)}


def gripping(t):
    a = 2 * math.pi * t / 16
    j = 1 if t % 2 < 1 else -1
    return {**GRIP, "drop": 1.7 + 0.3 * math.sin(a), "lean": 36 + 1.6 * math.sin(a), "tilt": 1.5 * math.cos(a),
            "ra": (6.8, -10.4 + 0.35 * j + 0.5 * math.sin(a), 8.6), "la": (-6.8, -10.4 - 0.35 * j + 0.5 * math.sin(a), 8.6)}


HEAVED = {"fr": (6.0, -1.4), "fl": (-5.6, 1.6), "drop": 0.5, "lean": -9, "ra": (4.4, 8.2, 5.0), "la": (-4.4, 8.2, 5.0)}
do("earth/earth_lift_gather", "Earth Lift held: bent deep over the ground in the horse stance, both hands dug in and gripping the earth, "
   "shaking with the pull while the circle grows.", 16, [(t, "flow", gripping(t)) for t in range(0, 16)] + [(16, "flow", {})],
   layer="full", blend=(3, 5), loop=True, stance=False, tight=0.7)
do("earth/earth_lift_rip", "Earth Lift torn loose: the legs drive up and the whole back heaves; the arms come up last, dragging the ground out "
   "of the earth until it hangs overhead.", 12, [
    (0, "flow", GRIP),
    (2.4, "flow", {"drop": 2.2, "lean": 41, "ra": (6.4, -11.0, 8), "la": (-6.4, -11.0, 8)}),
    (6.5, "in", {**HEAVED, "drop": 0.8, "lean": 6, "ra": (5.6, -2.0, 11), "la": (-5.6, -2.0, 11)}),
    (9.6, "out", {**HEAVED, "lean": -13, "hop": 0.4, "ra": (4.4, 8.8, 3.6), "la": (-4.4, 8.8, 3.6)}),
    (12, "flow", {**HEAVED, "hop": 0}),
], layer="full", blend=(2, 5), stance=False)


def carrying(t):
    a = 2 * math.pi * t / 20
    j = 1 if t % 4 < 2 else -1
    return {**HEAVED, "pel": (0.5 * math.sin(a), 0), "drop": 0.6 + 0.3 * math.sin(2 * a), "lean": -9 + 1.5 * math.sin(2 * a), "tilt": 3 * math.sin(a),
            "ra": (4.4, 8.2 + 0.7 * math.sin(a) + 0.2 * j, 5.0), "la": (-4.4, 8.2 - 0.7 * math.sin(a) - 0.2 * j, 5.0)}


do("earth/earth_lift_hold", "Earth Lift carried: the arms up under the mass that hangs overhead, the legs wide, the weight rolling slowly from "
   "one foot to the other.", 20, [(t, "flow", carrying(t)) for t in range(0, 19, 2)] + [(20, "flow", {})], layer="full", blend=(3, 5), loop=True)
do("earth/earth_lift_drop", "Earth Lift let go: both arms are thrown down ahead with the whole body after them ('release': the mass drops), "
   "deep into the stance, and up again.", 12, [
    (0, "flow", {**HEAVED, "lean": -13, "ra": (4.4, 8.8, 2.0), "la": (-4.4, 8.8, 2.0)}),
    (3, "in", {"fr": (5.4, -3.4), "fl": (-5.0, 3.6), "pel": (0, 0.8), "drop": 1.4, "lean": 32, "ra": (4.0, -8.4, 11), "la": (-4.0, -8.4, 11)}),
    (5.4, "out", {"drop": 1.6, "lean": 35, "ra": (5.0, -9.8, 9.5), "la": (-5.0, -9.8, 9.5)}),
    (12, "flow", {**REST, "fr": (3.0, -1.4), "fl": (-3.0, 1.4)}),
], layer="full", blend=(2, 5), events={"release": 3})


if __name__ == "__main__":
    want, n, keys = sys.argv[1:], 0, 0
    for name, says, length, poses, more in MOVES:
        if want and not name.startswith(tuple(want)):
            continue
        keys += move(name, says, length, poses, **more)
        n += 1
    print(f"{n} moves, {keys} keys")
