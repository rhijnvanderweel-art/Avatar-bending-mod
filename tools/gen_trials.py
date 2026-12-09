#!/usr/bin/env python3
"""
The Avatar trials (decision 135): the rooms a player is taken to by the Potion of Trials, the dimension they float in,
the potion's recipe, and the layout file the game reads to know where things are in each room.

- the hall: an old, holy square room with a gate in each wall (air north, water east, fire south, earth west), a dais
  in the middle where the white orb waits, element glyphs in the floor, worn stone with quartz pilasters and gold;
- the water room: a long hall of prismarine flooded to the ankles (a film of still water over glowing floor), four half
  walls to weave round, a dry ledge at each end and the way out at the far one;
- the earth room: a round cave of rough stone, moss and roots round a great stone column, with a parkour of floating
  blocks climbing round it in a spiral (about 45 seconds without a fall), rest ledges with glowing glyphs, a finish
  ledge at the top;
- the fire room: a dark hall of blackstone with a five by five grid of three by three tiles (lines of blackstone
  between them) and a ledge to start from.

Each room is a template (structure/trials/<room>.nbt) the game places again whenever a player goes in, in their own
instance of the dimension. trials/layout.json holds every position the game needs (template-local, see Trials.java),
so the rooms and the code never disagree. The air trial has no room: its course is built in the overworld by code.

Run from the repository root:  python3 tools/gen_trials.py [--preview]
"""
from __future__ import annotations

import json
import math
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import gen_structures as gs  # noqa: E402
from gen_structures import AIR, DATA, Template, ab, write_json  # noqa: E402

M = "minecraft:"
ELEMENTS = ("air", "water", "earth", "fire")
# the instances: each player's own copy of the rooms, SPACING blocks apart along x; the rooms of one instance lie
# along z at these offsets, every template's floor at BASE_Y
SPACING = 2048
BASE_Y = 64
ROOM_Z = {"hall": 0, "water": 256, "earth": 512, "fire": 768}


def mc(name: str, **props) -> str:
    return M + name + ("[" + ",".join(f"{k}={v}" for k, v in props.items()) + "]" if props else "")


def pick(rng: random.Random, weighted: list[tuple[str, float]]) -> str:
    total = sum(w for _, w in weighted)
    r = rng.random() * total
    for s, w in weighted:
        r -= w
        if r <= 0:
            return s
    return weighted[-1][0]


LANTERN = mc("lantern", hanging="false", waterlogged="false")
HANGING = mc("lantern", hanging="true", waterlogged="false")
CHAIN = mc("iron_chain", axis="y", waterlogged="false")


def candle(color: str, n: int) -> str:
    return mc(f"{color}_candle", candles=str(n), lit="true", waterlogged="false")


def crystal(el: str, facing: str = "up") -> str:
    return ab(f"{el}_crystal", facing=facing)


def veil(kind: str) -> str:
    return ab("trial_veil", kind=kind)


def tile(phase: str = "idle") -> str:
    return ab("trial_tile", phase=phase)


# =============================================================================================== the hall

HALL_N = 29          # outer size along x and z; walls two blocks thick, the floor inside is 25 x 25 (2..26)
HALL_H = 18          # floor at y 0, walls 1..16, ceiling 17
HALL_C = 14          # the middle column
GATE_HALF = 2        # gates are 5 wide (middle +-2) and 7 high (y 1..7)
GATE_TOP = 7
# which wall each element's gate is in: the wall's direction from the middle
GATE_SIDE = {"air": "north", "water": "east", "fire": "south", "earth": "west"}
GATE_STYLE = {
    "air": {"pillar": mc("smooth_sandstone"), "arch": mc("chiseled_sandstone"), "path": mc("cut_sandstone"),
            "trim": mc("smooth_sandstone")},
    "water": {"pillar": mc("prismarine_bricks"), "arch": mc("dark_prismarine"), "path": mc("prismarine_bricks"),
              "trim": mc("packed_ice")},
    "earth": {"pillar": mc("mossy_stone_bricks"), "arch": mc("green_terracotta"), "path": mc("mossy_stone_bricks"),
              "trim": mc("polished_andesite")},
    "fire": {"pillar": mc("red_nether_bricks"), "arch": mc("polished_blackstone_bricks"), "path": mc("red_nether_bricks"),
             "trim": mc("gilded_blackstone")},
}


def wall_coords(side: str, u: int, depth: int) -> tuple[int, int]:
    """(x, z) of a block in a wall: u runs along the wall (0..28, left to right seen from the middle is not
    guaranteed, it is simply x for north/south walls and z for east/west ones); depth 0 is the inner layer, 1 the
    outer."""
    if side == "north":
        return u, 1 - depth
    if side == "south":
        return u, HALL_N - 2 + depth
    if side == "west":
        return 1 - depth, u
    return HALL_N - 2 + depth, u


def inward(side: str) -> tuple[int, int]:
    return {"north": (0, 1), "south": (0, -1), "west": (1, 0), "east": (-1, 0)}[side]


def hall() -> tuple[Template, dict]:
    t = Template(HALL_N, HALL_H, HALL_N)
    rng = random.Random(1351)
    c = HALL_C
    # ---- the floor: white stone worn in places, a gold ring round the dais, the four glyphs, paths to the gates
    for x in range(HALL_N):
        for z in range(HALL_N):
            t.set(x, -0 + 0, z, mc("polished_deepslate"))
    for x in range(2, HALL_N - 2):
        for z in range(2, HALL_N - 2):
            r = math.hypot(x - c, z - c)
            if r <= 2.6:
                s = mc("chiseled_quartz_block") if (x + z) % 2 == 0 else mc("smooth_quartz")
            elif r <= 3.6:
                s = mc("gold_block")
            elif r <= 4.6:
                s = mc("quartz_bricks")
            else:
                s = pick(rng, [(mc("calcite"), 6), (mc("polished_diorite"), 2.5), (mc("smooth_quartz"), 1.2),
                               (mc("cracked_stone_bricks"), 0.35), (mc("diorite"), 0.6)])
            t.set(x, 0, z, s)
    # paths from the ring to each gate, three wide, of the gate's own stone
    for el in ELEMENTS:
        side = GATE_SIDE[el]
        dx, dz = inward(side)
        for k in range(2, 10):
            for w in (-1, 0, 1):
                # walk from the wall inwards
                if side in ("north", "south"):
                    x, z = c + w, (2 + k - 2 if side == "north" else HALL_N - 3 - (k - 2))
                else:
                    x, z = (2 + k - 2 if side == "west" else HALL_N - 3 - (k - 2)), c + w
                t.set(x, 0, z, GATE_STYLE[el]["path"] if w == 0 or rng.random() > 0.15 else mc("cracked_stone_bricks"))
    # the four glyphs in the floor round the ring, each facing its gate
    glyph_at = {"air": (c, c - 5), "fire": (c, c + 5), "water": (c + 5, c), "earth": (c - 5, c)}
    for el, (x, z) in glyph_at.items():
        t.set(x, 0, z, ab(f"{el}_glyph"))
    # ---- the walls: two thick, worn stone bricks (moss low down), quartz pilasters, a chiseled band, gold trim
    for y in range(1, HALL_H - 1):
        for side in ("north", "south", "west", "east"):
            for u in range(HALL_N):
                xo, zo = wall_coords(side, u, 1)
                t.set(xo, y, zo, mc("polished_deepslate"))
                xi, zi = wall_coords(side, u, 0)
                if y in (1, 12):
                    s = mc("chiseled_stone_bricks") if y == 1 else mc("chiseled_quartz_block")
                elif y == 13:
                    s = mc("gold_block") if u % 2 == 0 else mc("smooth_quartz")
                elif u in (2, 6, 22, 26) or u in (0, 1, HALL_N - 2, HALL_N - 1):
                    s = mc("quartz_pillar", axis="y")
                else:
                    s = pick(rng, [(mc("stone_bricks"), 5), (mc("cracked_stone_bricks"), 2.2),
                                   (mc("mossy_stone_bricks"), 1.6 if y <= 4 else 0.15), (mc("chiseled_stone_bricks"), 0.3)])
                t.set(xi, y, zi, s)
    # ---- the ceiling: smooth quartz with a ring of chiseled quartz and a disc of pale light in the middle
    for x in range(HALL_N):
        for z in range(HALL_N):
            r = math.hypot(x - c, z - c)
            if r <= 2.5:
                s = mc("pearlescent_froglight", axis="y")
            elif r <= 3.5:
                s = mc("chiseled_quartz_block")
            elif (x - c) % 6 == 0 or (z - c) % 6 == 0:
                s = mc("quartz_bricks")
            else:
                s = mc("smooth_quartz")
            t.set(x, HALL_H - 1, z, s)
    # ---- the gates
    gates = {}
    for el in ELEMENTS:
        side = GATE_SIDE[el]
        st = GATE_STYLE[el]
        for y in range(1, GATE_TOP + 4):
            for u in range(c - GATE_HALF - 1, c + GATE_HALF + 2):
                xi, zi = wall_coords(side, u, 0)
                xo, zo = wall_coords(side, u, 1)
                edge = u in (c - GATE_HALF - 1, c + GATE_HALF + 1)
                if y <= GATE_TOP and not edge:
                    t.set(xi, y, zi, veil(el))
                    t.set(xo, y, zo, ab("passage_stone"))
                elif y <= GATE_TOP:
                    t.set(xi, y, zi, ab(f"{el}_rune") if y in (3, 6) else st["pillar"])
                elif y == GATE_TOP + 1:
                    t.set(xi, y, zi, st["arch"])
                elif y == GATE_TOP + 2 and abs(u - c) <= GATE_HALF:
                    t.set(xi, y, zi, ab(f"{el}_glyph") if u == c else st["arch"])
                elif y == GATE_TOP + 3 and abs(u - c) <= 1:
                    t.set(xi, y, zi, st["trim"])
        # crystals on the floor before the pillars, candles beside them
        dx, dz = inward(side)
        for u in (c - GATE_HALF - 2, c + GATE_HALF + 2):
            xi, zi = wall_coords(side, u, 0)
            t.set(xi + dx, 1, zi + dz, crystal(el))
        for u in (c - GATE_HALF - 3, c + GATE_HALF + 3):
            xi, zi = wall_coords(side, u, 0)
            t.set(xi + dx, 1, zi + dz, candle("white", 3))
        # the gate's trigger: the veil's plane and one block in front of it
        u0, u1 = c - GATE_HALF, c + GATE_HALF
        a = wall_coords(side, u0, 0)
        b = wall_coords(side, u1, 0)
        x0, x1 = min(a[0], b[0]), max(a[0], b[0])
        z0, z1 = min(a[1], b[1]), max(a[1], b[1])
        # one block into the room too, so a running player is caught before the veil
        if dx:
            x0, x1 = (x0, x1 + 1) if dx > 0 else (x0 - 1, x1)
        else:
            z0, z1 = (z0, z1 + 1) if dz > 0 else (z0 - 1, z1)
        gates[el] = {"box": [[x0, 1, z0], [x1 + 1, GATE_TOP + 1, z1 + 1]],
                     "plane": [[min(a[0], b[0]), 1, min(a[1], b[1])], [max(a[0], b[0]), GATE_TOP, max(a[1], b[1])]],
                     "seal": [wall_coords(side, c, 0)[0], 4, wall_coords(side, c, 0)[1]]}
    # ---- light: lanterns on chains in four places, lanterns on the pilasters
    for (x, z) in ((7, 7), (21, 7), (7, 21), (21, 21)):
        for y in range(10, HALL_H - 1):
            t.set(x, y, z, CHAIN)
        t.set(x, 9, z, HANGING)
    for side in ("north", "south", "west", "east"):
        dx, dz = inward(side)
        for u in (6, 22):
            xi, zi = wall_coords(side, u, 0)
            t.set(xi + dx, 5, zi + dz, mc("end_rod", facing=side if False else {"north": "south", "south": "north",
                                                                                     "west": "east", "east": "west"}[side]))
    # candles round the dais
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        x, z = round(c + 4.4 * math.cos(a)), round(c + 4.4 * math.sin(a))
        t.set(x, 1, z, candle("white", 1 + k % 3))
    layout = {
        "size": [HALL_N, HALL_H, HALL_N],
        # where a player arrives: south of the dais, facing the orb (yaw 180 looks north)
        "start": [c + 0.5, 1.0, c + 4.5, 180.0],
        "orb": [c + 0.5, 2.3, c + 0.5],
        "gates": gates,
        "gate_side": GATE_SIDE,
        # anyone this far below the floor has left the room somehow: back to the start
        "floor_y": 1,
    }
    return t, layout


# =============================================================================================== the water room

W_X = 13   # walls x 0,1 and 11,12; water 2..10
W_Z = 47   # ledge z 2..6, pool 7..40, ledge 41..44, end wall 45 (veil) and 46
W_H = 12
POOL = (7, 40)
HALF_WALLS = [(12, "left"), (19, "right"), (26, "left"), (33, "right")]


def water_room() -> tuple[Template, dict]:
    t = Template(W_X, W_H, W_Z)
    rng = random.Random(2351)
    for x in range(W_X):
        for z in range(W_Z):
            # the floor: glowing tiles under the water, prismarine on the ledges
            if POOL[0] <= z <= POOL[1] and 2 <= x <= 10:
                lamp = (x + z) % 4 == 0 and (x - z) % 8 == 0
                t.set(x, 0, z, mc("sea_lantern") if lamp else pick(rng, [(mc("dark_prismarine"), 4), (mc("prismarine"), 1)]))
                t.set(x, 1, z, ab("trial_water"))
            else:
                t.set(x, 0, z, mc("prismarine_bricks"))
            t.set(x, W_H - 1, z, mc("sea_lantern") if (x == 6 and z % 6 == 3) else mc("dark_prismarine"))
    for y in range(1, W_H - 1):
        for z in range(W_Z):
            for x in (0, 1, W_X - 2, W_X - 1):
                inner = x in (1, W_X - 2)
                if inner and y == 4 and z % 6 == 0:
                    s = ab("water_rune")
                elif inner and y in (1, 8):
                    s = mc("dark_prismarine")
                elif inner:
                    s = pick(rng, [(mc("prismarine_bricks"), 5), (mc("prismarine"), 1.5), (mc("blue_ice"), 0.3)])
                else:
                    s = mc("polished_deepslate")
                t.set(x, y, z, s)
        for x in range(W_X):
            for z in (0, 1, W_Z - 2, W_Z - 1):
                inner = z in (1, W_Z - 2)
                t.set(x, y, z, mc("prismarine_bricks") if inner else mc("polished_deepslate"))
    # the half walls to weave round: full height, five wide, two thick, from one side wall
    for z0, side in HALF_WALLS:
        xs = range(2, 7) if side == "left" else range(6, 11)
        for z in (z0, z0 + 1):
            for x in xs:
                t.set(x, 1, z, mc("dark_prismarine"))
                for y in range(2, W_H - 1):
                    t.set(x, y, z, mc("sea_lantern") if y == 5 and x in (4, 8) else mc("prismarine_bricks"))
        # a crystal on the wall's end facing the open side
        x_end = 6 if side == "left" else 6
        t.set(x_end + (1 if side == "left" else -1), 1, z0, crystal("water"))
    # the way out: a veil in the far wall over the end ledge, the water glyph above it
    for x in range(4, 9):
        for y in range(1, 6):
            t.set(x, y, W_Z - 2, veil("water"))
            t.set(x, y, W_Z - 1, ab("passage_stone"))
    t.set(6, 7, W_Z - 2, ab("water_glyph"))
    for x in (3, 9):
        for y in range(1, 6):
            t.set(x, y, W_Z - 2, ab("water_rune") if y == 3 else mc("dark_prismarine"))
    for x in range(3, 10):
        t.set(x, 6, W_Z - 2, mc("dark_prismarine"))
    # light on the ledges
    for x, z in ((2, 2), (10, 2), (2, 44), (10, 44)):
        t.set(x, 1, z, crystal("water"))
    layout = {
        "size": [W_X, W_H, W_Z],
        "start": [6.5, 1.0, 4.0, 0.0],
        # ahead of the start on the ledge's edge, a little to the right: in sight when you arrive
        "orb": [4.5, 2.3, 6.5],
        "pool": [[2, 1, POOL[0]], [11, 3, POOL[1] + 1]],
        "exit": [[4, 1, W_Z - 3], [9, 6, W_Z - 1]],
        "floor_y": 1,
    }
    return t, layout


# =============================================================================================== the earth room

E_R = 11            # inner radius of the round room
E_N = 2 * E_R + 5   # 27: the room's middle at 13, walls two thick
E_H = 40            # floor 0, ceiling 39
E_C = E_N // 2      # 13
COLUMN_R = 2.6


def edge_gap(a: tuple[int, int], b: tuple[int, int], wa: int = 1, wb: int = 1) -> float:
    """Horizontal distance between the top faces of two square blocks (or platforms of width wa, wb centred on a, b)."""
    dx = abs(a[0] - b[0]) - (wa + wb) / 2
    dz = abs(a[1] - b[1]) - (wa + wb) / 2
    return math.hypot(max(0.0, dx), max(0.0, dz))


def spiral_course(seed: int = 7) -> tuple[list[dict], dict]:
    """The parkour: a list of steps {x, z, y, w (1 or 3), kind} climbing round the column, every jump checked against
    what a player can do: a flat jump at most 3 blocks across (edge to edge), up one block at most 2, so it is hard but
    fair (no four-block or three-up-one jumps). Returns the steps and some numbers about them."""
    rng = random.Random(seed)
    steps: list[dict] = []
    # the first step: one block up from the floor
    ang = 0.0
    r = 8.0
    y = 1
    pos = (round(E_C + r * math.cos(ang)), round(E_C + r * math.sin(ang)))
    steps.append({"x": pos[0], "z": pos[1], "y": y, "w": 1, "kind": "first"})
    plan = []
    # a pattern of jumps: u = up one, f = flat (gap 2 or 3), F = flat long (gap 3), R = rest ledge (3 x 3, flat)
    pattern = "uufuFuuRufuuFufRuufuuFuRufuuFuuRufuFuuu"
    for ch in pattern:
        plan.append(ch)
    times = []
    for ch in plan:
        w_next = 3 if ch == "R" else 1
        w_prev = steps[-1]["w"]
        if ch == "u":
            target, dy = (1.4, 2.0), 1
        elif ch == "f":
            target, dy = (2.0, 2.6), 0
        elif ch == "F":
            target, dy = (2.7, 3.0), 0
        else:  # rest ledge, reached by an easy flat jump
            target, dy = (1.5, 2.2), 0
        best = None
        for _ in range(400):
            da = rng.uniform(0.15, 0.75)
            rr = min(9.3, max(6.2, r + rng.uniform(-1.0, 1.0)))
            a2 = ang + da
            p2 = (round(E_C + rr * math.cos(a2)), round(E_C + rr * math.sin(a2)))
            g = edge_gap(pos, p2, w_prev, w_next)
            if not (target[0] <= g <= target[1]):
                continue
            # keep clear of the column and the wall
            dist = math.hypot(p2[0] - E_C, p2[1] - E_C)
            if dist - w_next / 2 < COLUMN_R + 1.2 or dist + w_next / 2 > E_R - 0.6:
                continue
            # never back over the steps just taken
            if any(abs(s["y"] - (y + dy)) < 4 and edge_gap((s["x"], s["z"]), p2, s["w"], w_next) < 0.5 for s in steps[-6:]):
                continue
            score = abs(g - sum(target) / 2) + abs(da - 0.4) * 0.5
            if best is None or score < best[0]:
                best = (score, a2, rr, p2, g)
        if best is None:
            raise SystemExit(f"earth parkour: no place for a '{ch}' jump after step {len(steps)}")
        _, ang, r, pos, g = best
        y += dy
        steps.append({"x": pos[0], "z": pos[1], "y": y, "w": w_next, "kind": {"u": "up", "f": "flat", "F": "long", "R": "rest"}[ch],
                      "gap": round(g, 2)})
        # seconds for this jump done without falling: run-up, the jump, the landing
        times.append({"u": 0.95, "f": 1.0, "F": 1.25, "R": 1.6}[ch])
    # the finish: a rest-sized ledge one easy jump on
    w_prev = steps[-1]["w"]
    best = None
    for _ in range(400):
        da = rng.uniform(0.2, 0.7)
        rr = min(8.6, max(6.6, r))
        a2 = ang + da
        p2 = (round(E_C + rr * math.cos(a2)), round(E_C + rr * math.sin(a2)))
        g = edge_gap(pos, p2, w_prev, 3)
        if 1.4 <= g <= 2.0:
            best = (a2, rr, p2, g)
            break
    if best is None:
        raise SystemExit("earth parkour: no place for the finish")
    ang, r, pos, g = best
    y += 1
    steps.append({"x": pos[0], "z": pos[1], "y": y, "w": 3, "kind": "finish", "gap": round(g, 2)})
    times.append(1.0)
    turns = (ang) / (2 * math.pi)
    info = {"jumps": len(steps) - 1, "climb": y - 1, "turns": round(turns, 2), "seconds": round(sum(times) + 2.0, 1),
            "longest_flat": max(s.get("gap", 0) for s in steps if s["kind"] in ("flat", "long", "rest")),
            "longest_up": max(s.get("gap", 0) for s in steps if s["kind"] == "up")}
    return steps, info


def earth_room() -> tuple[Template, dict]:
    t = Template(E_N, E_H, E_N)
    rng = random.Random(3351)
    steps, info = spiral_course()
    if info["climb"] + 9 > E_H - 2:
        raise SystemExit(f"earth parkour climbs {info['climb']}: too high for the room")
    rock = [(mc("stone"), 5), (mc("andesite"), 2), (mc("tuff"), 2), (mc("deepslate"), 1.5), (mc("cobbled_deepslate"), 1),
            (mc("mossy_cobblestone"), 0.8), (mc("coarse_dirt"), 0.6), (mc("packed_mud"), 0.6), (mc("dirt"), 0.4),
            (mc("copper_ore"), 0.12), (mc("iron_ore"), 0.1)]
    for x in range(E_N):
        for z in range(E_N):
            d = math.hypot(x - E_C, z - E_C)
            if d > E_R + 2.5:
                continue
            # the floor
            t.set(x, 0, z, pick(rng, [(mc("moss_block"), 3), (mc("coarse_dirt"), 2), (mc("rooted_dirt"), 1), (mc("gravel"), 0.5)])
                  if d <= E_R + 0.5 else mc("stone"))
            # the ceiling
            t.set(x, E_H - 1, z, pick(rng, rock))
            for y in range(1, E_H - 1):
                if d > E_R + 0.5:
                    # the wall: rough rock with a band of runes every eight blocks up, glowing as the path climbs
                    on_face = d <= E_R + 1.5
                    if on_face and y % 8 == 4 and (round(math.degrees(math.atan2(z - E_C, x - E_C))) // 30) % 2 == 0:
                        t.set(x, y, z, ab("earth_rune"))
                    else:
                        t.set(x, y, z, pick(rng, rock))
                elif d <= COLUMN_R:
                    # the great column in the middle
                    band = y % 6 == 3
                    t.set(x, y, z, mc("verdant_froglight", axis="y") if band and (x + z) % 2 == 0 else
                          pick(rng, [(mc("polished_deepslate"), 3), (mc("deepslate_bricks"), 3), (mc("cracked_deepslate_bricks"), 1),
                                     (mc("chiseled_deepslate"), 0.4)]))
    # crystals and roots on the inner face of the wall, moss on the floor
    for k in range(70):
        a = rng.uniform(0, 2 * math.pi)
        y = rng.randint(2, E_H - 4)
        x, z = round(E_C + (E_R + 0.2) * math.cos(a)), round(E_C + (E_R + 0.2) * math.sin(a))
        if t.get(x, y, z) in (None, AIR) and math.hypot(x - E_C, z - E_C) <= E_R + 0.5:
            nx, nz = E_C - x, E_C - z
            facing = ("east" if nx > 0 else "west") if abs(nx) > abs(nz) else ("south" if nz > 0 else "north")
            t.set(x, y, z, crystal("earth", facing))
    for x in range(E_N):
        for z in range(E_N):
            d = math.hypot(x - E_C, z - E_C)
            if COLUMN_R < d <= E_R and rng.random() < 0.12:
                t.set(x, E_H - 2, z, mc("hanging_roots", waterlogged="false"))
            elif COLUMN_R + 1 < d <= E_R - 1 and rng.random() < 0.05:
                t.set(x, E_H - 2, z, mc("pointed_dripstone", thickness="tip", vertical_direction="down", waterlogged="false"))
            if COLUMN_R + 0.5 < d <= E_R and rng.random() < 0.18 and t.get(x, 1, z) in (None, AIR):
                t.set(x, 1, z, mc("moss_carpet"))
    # the course
    stones = [(mc("mossy_stone_bricks"), 4), (mc("polished_andesite"), 2), (mc("stone_bricks"), 2), (mc("mud_bricks"), 1.2),
              (mc("polished_tuff"), 1.2)]
    for i, s in enumerate(steps):
        if s["w"] == 1:
            t.set(s["x"], s["y"], s["z"], ab("earth_rune") if i % 5 == 4 else pick(rng, stones))
            t.clear(s["x"], s["y"] + 1, s["z"])
        else:
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    centre = dx == 0 and dz == 0
                    t.set(s["x"] + dx, s["y"], s["z"] + dz, ab("earth_glyph") if centre else mc("mud_bricks"))
                    for up in (1, 2, 3):
                        t.clear(s["x"] + dx, s["y"] + up, s["z"] + dz)
    # nothing hangs into the course: the space above each step stays open
    for s in steps:
        for dx in range(-1 - s["w"] // 2, 2 + s["w"] // 2):
            for dz in range(-1 - s["w"] // 2, 2 + s["w"] // 2):
                for up in (1, 2, 3):
                    st = t.get(s["x"] + dx, s["y"] + up, s["z"] + dz)
                    if st and ("dripstone" in st or "roots" in st):
                        t.clear(s["x"] + dx, s["y"] + up, s["z"] + dz)
    first = steps[0]
    fin = steps[-1]
    # start on the floor a little before the first step (back along the spiral), facing it; the orb inwards of the start
    # and a little along the way, so it is in sight when you arrive
    a0 = math.atan2(first["z"] - E_C, first["x"] - E_C) - 0.4
    sx, sz = E_C + 0.5 + 8.0 * math.cos(a0), E_C + 0.5 + 8.0 * math.sin(a0)
    dx, dz = first["x"] + 0.5 - sx, first["z"] + 0.5 - sz
    start_yaw = round(-math.degrees(math.atan2(dx, dz)), 1)
    a_orb = a0 + 0.22
    ox_, oz_ = E_C + 0.5 + 6.3 * math.cos(a_orb), E_C + 0.5 + 6.3 * math.sin(a_orb)
    layout = {
        "size": [E_N, E_H, E_N],
        "start": [round(sx, 2), 1.0, round(sz, 2), start_yaw],
        "orb": [round(ox_, 2), 2.3, round(oz_, 2)],
        "finish": [[fin["x"] - 1, fin["y"] + 1, fin["z"] - 1], [fin["x"] + 2, fin["y"] + 4, fin["z"] + 2]],
        "floor_y": 1,
        "course": info,
    }
    # the start must be on the floor, clear of the column and the first step
    sxi, szi = int(layout["start"][0]), int(math.floor(layout["start"][2]))
    for up in (1, 2):
        if t.get(sxi, up, szi) not in (None, AIR, mc("moss_carpet")):
            t.clear(sxi, up, szi)
    ox, oz = int(math.floor(layout["orb"][0])), int(math.floor(layout["orb"][2]))
    for up in (1, 2, 3):
        st = t.get(ox, up, oz)
        if st is not None and st != AIR:
            t.clear(ox, up, oz)
    return t, layout


# =============================================================================================== the fire room

F_SQ = 5            # squares along each side
F_TILE = 3          # each square is 3 x 3 tiles
F_GRID = F_SQ * F_TILE + (F_SQ - 1)   # 19
F_X = F_GRID + 4    # walls two thick on each side: 23
F_LEDGE = 4
F_Z = F_GRID + F_LEDGE + 4   # 27: wall, ledge z 2..5, grid z 6..24, wall
F_H = 12
GRID_X0, GRID_Z0 = 2, 2 + F_LEDGE


def fire_room() -> tuple[Template, dict]:
    t = Template(F_X, F_H, F_Z)
    rng = random.Random(4351)
    for x in range(F_X):
        for z in range(F_Z):
            t.set(x, 0, z, mc("polished_blackstone"))
            t.set(x, F_H - 1, z, mc("magma_block") if (x * 7 + z * 3) % 11 == 0 else
                  pick(rng, [(mc("polished_blackstone_bricks"), 3), (mc("blackstone"), 2), (mc("cracked_polished_blackstone_bricks"), 1)]))
    # the grid: squares of trial tiles, lines of dark stone between them
    for gx in range(F_GRID):
        for gz in range(F_GRID):
            line = gx % (F_TILE + 1) == F_TILE or gz % (F_TILE + 1) == F_TILE
            t.set(GRID_X0 + gx, 0, GRID_Z0 + gz, mc("polished_blackstone_bricks") if line else tile())
    # the ledge: a lip of gilded stone along the grid's edge
    for x in range(2, F_X - 2):
        t.set(x, 0, GRID_Z0 - 1, mc("gilded_blackstone") if x % 2 == 0 else mc("chiseled_polished_blackstone"))
    for y in range(1, F_H - 1):
        for x in range(F_X):
            for z in range(F_Z):
                outer = x in (0, F_X - 1) or z in (0, F_Z - 1)
                inner = (x in (1, F_X - 2) and 1 <= z <= F_Z - 2) or (z in (1, F_Z - 2) and 1 <= x <= F_X - 2)
                if outer:
                    t.set(x, y, z, mc("polished_deepslate"))
                elif inner:
                    if y in (1, 7):
                        s = mc("red_nether_bricks")
                    elif y == 4 and (x + z) % 5 == 0:
                        s = ab("fire_rune")
                    elif y == 3 and (x + z) % 7 == 0:
                        s = mc("shroomlight")
                    else:
                        s = pick(rng, [(mc("polished_blackstone_bricks"), 4), (mc("nether_bricks"), 2),
                                       (mc("cracked_polished_blackstone_bricks"), 1), (mc("gilded_blackstone"), 0.25)])
                    t.set(x, y, z, s)
    # the fire glyph over the far side, flanked by runes
    t.set(F_X // 2, 5, F_Z - 2, ab("fire_glyph"))
    for dx in (-2, 2):
        t.set(F_X // 2 + dx, 5, F_Z - 2, ab("fire_rune"))
    # braziers of shroomlight in the corners of the ledge, crystals
    for x in (2, F_X - 3):
        t.set(x, 1, 2, mc("shroomlight"))
        t.set(x, 2, 2, crystal("fire"))
    t.set(F_X // 2 - 4, 1, 2, crystal("fire"))
    t.set(F_X // 2 + 4, 1, 2, crystal("fire"))
    layout = {
        "size": [F_X, F_H, F_Z],
        "start": [F_X / 2, 1.0, 3.5, 0.0],
        # ahead of the start at the ledge's edge, a little to the right: in sight when you arrive, never over the squares
        "orb": [F_X / 2 - 1.5, 2.3, 5.5],
        "grid": {"x": GRID_X0, "z": GRID_Z0, "y": 0, "squares": F_SQ, "tile": F_TILE},
        "floor_y": 1,
    }
    return t, layout


# =============================================================================================== dimension, recipe

def dimension():
    """A dark void with one biome and no mobs; the rooms are placed by the game."""
    write_json(DATA / "dimension/trials.json", {
        "type": "avatarbending:trials",
        "generator": {"type": "minecraft:flat", "settings": {
            "biome": "avatarbending:trials", "features": False, "lakes": False,
            "layers": [{"block": "minecraft:air", "height": 1}], "structure_overrides": []}},
    })
    write_json(DATA / "dimension_type/trials.json", {
        "ambient_light": 0.22,
        "attributes": {
            "minecraft:gameplay/respawn_anchor_works": False,
            "minecraft:visual/ambient_light_color": "#6a5a44",
            "minecraft:visual/fog_color": "#1a1610",
            "minecraft:visual/fog_start_distance": 48.0,
            "minecraft:visual/fog_end_distance": 200.0,
            "minecraft:visual/sky_color": "#0b0a08",
            "minecraft:visual/sky_light_color": "#3a3226",
        },
        "coordinate_scale": 1.0,
        "has_ceiling": False,
        "has_ender_dragon_fight": False,
        "has_fixed_time": True,
        "has_skylight": False,
        "height": 256,
        "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 256,
        "min_y": 0,
        "monster_spawn_block_light_limit": 0,
        "monster_spawn_light_level": 0,
        "skybox": "none",
        "timelines": "#avatarbending:in_trials",
    })
    write_json(DATA / "tags/timeline/in_trials.json", {"values": []})
    write_json(DATA / "worldgen/biome/trials.json", {
        "attributes": {
            "minecraft:gameplay/natural_mob_spawns": {
                "argument": {"spawn_costs": {}, "spawns_by_category": {k: [] for k in (
                    "ambient", "axolotls", "creature", "misc", "monster", "underground_water_creature", "water_ambient", "water_creature")}},
                "modifier": "overlay",
            },
            "minecraft:visual/ambient_particles": {
                "argument": [{"particle": {"type": "minecraft:white_ash"}, "probability": 0.004}],
                "modifier": "append",
            },
            "minecraft:visual/fog_color": "#1a1610",
            "minecraft:visual/sky_color": "#0b0a08",
        },
        "carvers": [],
        "downfall": 0.0,
        "effects": {"water_color": "#3f9fe0", "grass_color": "#7fb05a", "foliage_color": "#6f9f4a"},
        "features": [[] for _ in range(11)],
        "has_precipitation": False,
        "temperature": 0.6,
    })


def recipe():
    """The Potion of Trials: the dragon egg in the middle of a crafting table, a diamond above, below, left and right."""
    write_json(DATA / "recipe/potion_of_trials.json", {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "key": {"D": "minecraft:diamond", "E": "minecraft:dragon_egg"},
        "pattern": [" D ", "DED", " D "],
        "result": {"id": "avatarbending:potion_of_trials", "count": 1},
    })


def main():
    preview = "--preview" in sys.argv
    rooms = {"hall": hall(), "water": water_room(), "earth": earth_room(), "fire": fire_room()}
    layout = {"spacing": SPACING, "base_y": BASE_Y, "room_z": ROOM_Z, "rooms": {}}
    for name, (t, lay) in rooms.items():
        t.save(f"trials/{name}")
        # each room's template is placed with its middle (x) on the instance's line and its south edge... simply:
        # its origin is offset so the room is centred on x 0 of the instance and starts at the room's z
        lay["template"] = f"avatarbending:trials/{name}"
        lay["offset"] = [-(lay["size"][0] // 2), 0, -(lay["size"][2] // 2)]
        layout["rooms"][name] = lay
    write_json(DATA / "trials/layout.json", layout)
    dimension()
    recipe()
    info = layout["rooms"]["earth"]["course"]
    print(f"earth parkour: {info['jumps']} jumps, {info['climb']} blocks up in {info['turns']} turns, "
          f"about {info['seconds']} s without a fall; longest flat gap {info['longest_flat']}, longest up {info['longest_up']}")
    if preview:
        import structure_preview as sp
        out = Path(__file__).resolve().parent / "previews"
        out.mkdir(exist_ok=True)
        for name, (t, lay) in rooms.items():
            sc = sp.template_scene(t)
            sp.save(sp.render(sc, k=6, title=f"trials/{name}"), out / f"trials_{name}.png")
            cut = {"hall": {"cut_y": 9}, "water": {"cut_y": 6}, "earth": {"cut_z": E_C}, "fire": {"cut_y": 6}}[name]
            sc = sp.template_scene(t)
            sp.cut_scene(sc, **cut)
            sp.save(sp.render(sc, k=6, title=f"trials/{name} (cut)"), out / f"trials_{name}_cut.png")


if __name__ == "__main__":
    main()
