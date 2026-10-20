#!/usr/bin/env python3
"""
Builds the structure templates (.nbt) and their worldgen JSON from code:

  - fire_temple:          a Fire Nation temple (three tiers, red and black with gold trim) at the foot of a big active
                          volcano (crater lake of lava, lava running down channels, smoke from hidden signal fires).
                          The main room holds the meditation mat (firebending scroll at noon, see MeditationTracker).
  - northern_water_tribe: a ring of ice walls with a gate, ice domes for houses, a canal, and the great ice palace whose
                          main room holds the spirit oasis: an indestructible island and pond with Tui and La.
  - hamas_village:        a few timber houses, and Hama's darker house up on a terrace, with her chest.
  - irohs_tea_camp:       a tent, a low tea table with cushions, a teapot and a fire, and a chest.
  - spirit_island:        the island of the Spirit World (placed by code, not by worldgen): spirit grass over a stone
                          underside, a pond with the spirit Tui and La, glowing pale trees.

Run from the repository root:  python3 tools/gen_structures.py
All buildings are original; the pictures in reference/ were only looked at for the general idea.
"""
from __future__ import annotations

import json
import math
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from nbt import Byte, Double, Int, List, INT, DOUBLE, COMPOUND, write  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src/main/resources/data/avatarbending"
ASSETS = ROOT / "src/main/resources/assets/avatarbending"
DATA_VERSION = 5023  # Minecraft 26.3 (version.json world_version)
AIR = "minecraft:air"


def parse_state(s: str) -> dict:
    """A palette entry in the 26.3 block state NBT format: {"id": ..., "properties": {...}} (older versions used
    "Name" / "Properties", which 26.3 reads as air)."""
    if "[" not in s:
        return {"id": s}
    name, rest = s.split("[", 1)
    props = {}
    for kv in rest.rstrip("]").split(","):
        k, v = kv.split("=")
        props[k] = v
    return {"id": name, "properties": props}


class Template:
    def __init__(self, sx: int, sy: int, sz: int):
        self.size = (sx, sy, sz)
        self.blocks: dict[tuple[int, int, int], tuple[str, dict | None]] = {}
        self.entities: list[tuple[tuple[float, float, float], dict]] = []

    def inside(self, x, y, z):
        return 0 <= x < self.size[0] and 0 <= y < self.size[1] and 0 <= z < self.size[2]

    def set(self, x, y, z, state: str, nbt: dict | None = None):
        if self.inside(x, y, z):
            self.blocks[(x, y, z)] = (state, nbt)

    def get(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return b[0] if b else None

    def fill(self, x0, y0, z0, x1, y1, z1, state: str):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.set(x, y, z, state)

    def walls(self, x0, y0, z0, x1, y1, z1, state: str):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    if x in (x0, x1) or z in (z0, z1):
                        self.set(x, y, z, state)

    def entity(self, x: float, y: float, z: float, nbt: dict):
        self.entities.append(((x, y, z), nbt))

    def save(self, name: str):
        palette: list[str] = []
        index: dict[str, int] = {}
        blocks = []
        for (x, y, z), (state, nbt) in sorted(self.blocks.items()):
            if state not in index:
                index[state] = len(palette)
                palette.append(state)
            b = {"pos": List(INT, [Int(x), Int(y), Int(z)]), "state": Int(index[state])}
            if nbt is not None:
                b["nbt"] = nbt
            blocks.append(b)
        entities = []
        for (x, y, z), nbt in self.entities:
            entities.append({
                "pos": List(DOUBLE, [Double(x), Double(y), Double(z)]),
                "blockPos": List(INT, [Int(int(math.floor(x))), Int(int(math.floor(y))), Int(int(math.floor(z)))]),
                "nbt": nbt,
            })
        root = {
            "DataVersion": Int(DATA_VERSION),
            "size": List(INT, [Int(v) for v in self.size]),
            "palette": List(COMPOUND, [parse_state(s) for s in palette]),
            "blocks": List(COMPOUND, blocks),
            "entities": List(COMPOUND, entities),
        }
        write(DATA / f"structure/{name}.nbt", root)
        print(f"{name}: {self.size}, {len(blocks)} blocks, {len(palette)} block states, {len(entities)} entities")


def chest(loot: str, facing: str = "north") -> tuple[str, dict]:
    return f"minecraft:chest[facing={facing},type=single]", {"id": "minecraft:chest", "LootTable": f"avatarbending:{loot}"}


def fish(variant: int, spirit: bool) -> dict:
    return {"id": "avatarbending:spirit_fish", "Variant": Int(variant), "Spirit": Byte(1 if spirit else 0),
            "PersistenceRequired": Byte(1)}


# =============================================================================================== fire temple

def fire_temple() -> Template:
    rnd = random.Random(14)
    t = Template(80, 42, 52)
    # ---- the volcano: a broad cone with a crater lake of lava, centred at (25, 0, 25)
    cx, cz, R0, H = 25, 25, 23, 36
    rock = ["minecraft:basalt[axis=y]", "minecraft:blackstone", "minecraft:smooth_basalt", "minecraft:tuff", "minecraft:blackstone"]
    for y in range(H):
        f = y / H
        r = R0 * (1 - f) ** 1.15 + 3.5
        crater = 7.5 if y >= H - 9 else 0
        for x in range(int(cx - r - 1), int(cx + r + 2)):
            for z in range(int(cz - r - 1), int(cz + r + 2)):
                d = math.hypot(x - cx, z - cz) + rnd.uniform(-0.6, 0.6)
                if d > r:
                    continue
                if crater and d < crater - (H - y) * 0.15:
                    # inside the crater: lava lake at the bottom, air above
                    if y <= H - 6:
                        t.set(x, y, z, "minecraft:lava")
                    else:
                        t.set(x, y, z, AIR)
                    continue
                if d < r - 4 and y > 0:
                    continue  # the inside of the cone is left as it is (no one sees it)
                state = rnd.choice(rock)
                if rnd.random() < 0.06 + 0.25 * f:
                    state = "minecraft:magma_block"
                t.set(x, y, z, state)
    # glowing cracks and lava running down three channels from the rim
    for ang in (0.6, 2.4, 4.3):
        for step in range(0, 18):
            y = H - 6 - step
            r = R0 * (1 - y / H) ** 1.15 + 3.5
            x = int(round(cx + math.cos(ang) * (r - 0.5)))
            z = int(round(cz + math.sin(ang) * (r - 0.5)))
            t.set(x, y, z, "minecraft:magma_block")
            t.set(x, y + 1, z, "minecraft:lava" if step < 12 else "minecraft:magma_block")
            for side in (-1, 1):
                sx = int(round(x - math.sin(ang) * side))
                sz = int(round(z + math.cos(ang) * side))
                t.set(sx, y + 1, sz, "minecraft:polished_basalt[axis=y]")
    # smoke: signal fires hidden in the crater rim
    for ang in range(0, 360, 60):
        a = math.radians(ang)
        x = int(round(cx + math.cos(a) * 6))
        z = int(round(cz + math.sin(a) * 6))
        t.set(x, H - 6, z, "minecraft:hay_block[axis=y]")
        t.set(x, H - 5, z, "minecraft:campfire[facing=north,lit=true,signal_fire=true,waterlogged=false]")

    # ---- the temple, at the foot of the volcano (x 52..78)
    ox, oz = 52, 13
    base = "minecraft:polished_blackstone_bricks"
    red = "minecraft:red_nether_bricks"
    black = "minecraft:polished_blackstone"
    gold = "minecraft:yellow_terracotta"
    # stepped plinth
    t.fill(ox, 0, oz, ox + 24, 0, oz + 24, base)
    t.fill(ox + 1, 1, oz + 1, ox + 23, 1, oz + 23, base)
    # stairs up on the west side (towards the volcano)
    for k in range(5):
        t.set(ox - 1, 0, oz + 10 + k, "minecraft:polished_blackstone_brick_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]")
    # ---- tier 1: the main room (17x17 inside, 6 high)
    x0, z0, x1, z1 = ox + 3, oz + 3, ox + 21, oz + 21
    t.walls(x0, 2, z0, x1, 7, z1, red)
    for (px, pz) in ((x0, z0), (x1, z0), (x0, z1), (x1, z1), (x0, oz + 12), (x1, oz + 12), (ox + 12, z0), (ox + 12, z1)):
        t.fill(px, 2, pz, px, 8, pz, black)  # pillars
    t.fill(x0 + 1, 2, z0 + 1, x1 - 1, 7, z1 - 1, AIR)
    t.fill(x0 + 1, 1, z0 + 1, x1 - 1, 1, z1 - 1, black)  # floor
    t.fill(x0, 8, z0, x1, 8, z1, black)  # ceiling
    # gold band under the roof
    for x in range(x0, x1 + 1):
        for z in (z0, z1):
            t.set(x, 7, z, gold)
    for z in range(z0, z1 + 1):
        for x in (x0, x1):
            t.set(x, 7, z, gold)
    # doorway facing the volcano (west), 3 wide, 4 high
    t.fill(x0, 2, oz + 11, x0, 5, oz + 13, AIR)
    # windows
    for z in (oz + 6, oz + 18):
        t.fill(x0, 4, z, x0, 5, z, "minecraft:red_stained_glass")
        t.fill(x1, 4, z, x1, 5, z, "minecraft:red_stained_glass")
    for x in (ox + 6, ox + 18):
        t.fill(x, 4, z0, x, 5, z0, "minecraft:red_stained_glass")
        t.fill(x, 4, z1, x, 5, z1, "minecraft:red_stained_glass")
    # the meditation spot: a mat in the centre, a red carpet path to the door, four braziers
    mc = (ox + 12, oz + 12)
    for x in range(x0 + 1, mc[0] - 1):
        t.set(x, 2, mc[1], "minecraft:red_carpet")
    t.fill(mc[0] - 1, 2, mc[1] - 1, mc[0] + 1, 2, mc[1] + 1, "avatarbending:meditation_mat")
    for dx, dz in ((-4, -4), (4, -4), (-4, 4), (4, 4)):
        t.set(mc[0] + dx, 2, mc[1] + dz, black)
        t.set(mc[0] + dx, 3, mc[1] + dz, "minecraft:campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]")
    # a sun emblem on the back wall: gold around a glowing core
    for dy in range(-1, 2):
        for dz in range(-1, 2):
            t.set(x1 - 1, 5 + dy, mc[1] + dz, gold)
    t.set(x1 - 1, 5, mc[1], "minecraft:shroomlight")
    # hanging lanterns
    for (lx, lz) in ((mc[0] - 5, mc[1]), (mc[0] + 5, mc[1]), (mc[0], mc[1] - 5), (mc[0], mc[1] + 5)):
        t.set(lx, 7, lz, "minecraft:lantern[hanging=true,waterlogged=false]")
    # ---- roofs: overhanging dark eaves with upturned corners, then two smaller tiers and a spire
    def roof(y, ax0, az0, ax1, az1):
        for x in range(ax0, ax1 + 1):
            t.set(x, y, az0, "minecraft:nether_brick_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]")
            t.set(x, y, az1, "minecraft:nether_brick_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]")
        for z in range(az0 + 1, az1):
            t.set(ax0, y, z, "minecraft:nether_brick_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]")
            t.set(ax1, y, z, "minecraft:nether_brick_stairs[facing=west,half=bottom,shape=straight,waterlogged=false]")
        for (cxr, czr) in ((ax0, az0), (ax1, az0), (ax0, az1), (ax1, az1)):
            t.set(cxr, y + 1, czr, "minecraft:nether_brick_slab[type=bottom,waterlogged=false]")  # upturned corners
        t.fill(ax0 + 1, y, az0 + 1, ax1 - 1, y, az1 - 1, "minecraft:nether_bricks")

    roof(9, x0 - 2, z0 - 2, x1 + 2, z1 + 2)
    # tier 2
    a0, b0, a1, b1 = ox + 7, oz + 7, ox + 17, oz + 17
    t.walls(a0, 10, b0, a1, 13, b1, red)
    for (px, pz) in ((a0, b0), (a1, b0), (a0, b1), (a1, b1)):
        t.fill(px, 10, pz, px, 14, pz, black)
    for x in range(a0, a1 + 1):
        for z in (b0, b1):
            t.set(x, 13, z, gold)
    for z in range(b0, b1 + 1):
        for x in (a0, a1):
            t.set(x, 13, z, gold)
    t.fill(a0 + 1, 14, b0 + 1, a1 - 1, 14, b1 - 1, black)
    roof(15, a0 - 2, b0 - 2, a1 + 2, b1 + 2)
    # tier 3
    c0, d0, c1, d1 = ox + 10, oz + 10, ox + 14, oz + 14
    t.walls(c0, 16, d0, c1, 18, d1, red)
    t.fill(c0, 19, d0, c1, 19, d1, black)
    roof(20, c0 - 1, d0 - 1, c1 + 1, d1 + 1)
    # spire with a flame at the top
    t.fill(ox + 12, 21, oz + 12, ox + 12, 24, oz + 12, black)
    t.set(ox + 12, 25, oz + 12, gold)
    t.set(ox + 12, 26, oz + 12, "minecraft:campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]")
    # a path of black stone from the temple door to the volcano's foot, with braziers
    for x in range(40, ox - 1):
        for z in range(oz + 11, oz + 14):
            t.set(x, 0, z, "minecraft:polished_blackstone_bricks" if (x + z) % 3 else "minecraft:cracked_polished_blackstone_bricks")
    for x in range(42, ox - 1, 5):
        for z in (oz + 10, oz + 14):
            t.set(x, 1, z, black)
            t.set(x, 2, z, "minecraft:campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]")
    # a chest of Fire Nation supplies in the main room
    state, nbt = chest("chests/fire_temple", "west")
    t.set(x1 - 1, 2, z0 + 1, state, nbt)
    return t


# =============================================================================================== northern water tribe

def water_tribe() -> Template:
    rnd = random.Random(15)
    S = 70
    t = Template(S, 30, S)
    c = S // 2
    R = 32
    ice, blue, snow, white = "minecraft:packed_ice", "minecraft:blue_ice", "minecraft:snow_block", "minecraft:white_concrete"
    # ---- the ice wall ring, 2 thick, 8 high, with crenellations and a gate to the south
    for x in range(S):
        for z in range(S):
            d = math.hypot(x - c, z - c)
            if R - 1.5 <= d <= R + 0.5:
                gate = z > c and abs(x - c) <= 3
                for y in range(0, 9):
                    if gate and 1 <= y <= 6:
                        t.set(x, y, z, AIR)
                        continue
                    if y == 8 and (int(math.degrees(math.atan2(z - c, x - c))) // 6) % 2:
                        continue
                    t.set(x, y, z, blue if y in (0, 7) else ice)
            elif d < R - 1.5:
                t.set(x, 0, z, snow)
    # the gate arch
    for y in (7, 8):
        for x in range(c - 4, c + 5):
            for z in range(c + R - 2, c + R + 1):
                if t.inside(x, y, z) and math.hypot(x - c, z - c) <= R + 0.5:
                    t.set(x, y, z, white)
    # ---- a canal across the town, east-west, with ice bridges
    for x in range(c - R + 3, c + R - 2):
        for z in (c + 6, c + 7, c + 8):
            if math.hypot(x - c, z - c) < R - 2:
                t.set(x, 0, z, "minecraft:water")
    for bx in (c - 14, c - 1, c + 14):
        for z in (c + 5, c + 6, c + 7, c + 8, c + 9):
            t.set(bx, 1, z, ice)
            t.set(bx + 1, 1, z, ice)
    # ---- ice domes (houses)
    def dome(hx, hz, r):
        for x in range(hx - r, hx + r + 1):
            for z in range(hz - r, hz + r + 1):
                for y in range(1, r + 2):
                    d = math.sqrt((x - hx) ** 2 + (z - hz) ** 2 + ((y - 1) * 1.15) ** 2)
                    if d <= r + 0.5:
                        t.set(x, y, z, ice if d > r - 0.6 else AIR)
        # the door faces the centre of town
        ang = math.atan2(c - hz, c - hx)
        dx, dz = round(math.cos(ang)), round(math.sin(ang))
        for k in range(r - 1, r + 1):
            for y in (1, 2):
                t.set(hx + dx * k, y, hz + dz * k, AIR)
        t.set(hx, 1, hz, "minecraft:lantern[hanging=false,waterlogged=false]")
        t.set(hx + 1, 1, hz, "minecraft:white_carpet")
        t.set(hx - 1, 1, hz, "minecraft:light_blue_carpet")
        t.set(hx, r + 1, hz, blue)

    for (hx, hz, r) in ((c - 18, c + 16, 4), (c - 8, c + 20, 3), (c + 9, c + 19, 4), (c + 19, c + 14, 3), (c - 22, c - 2, 4),
                        (c + 22, c - 1, 4), (c - 24, c + 8, 3)):
        dome(hx, hz, r)
    # ---- the great ice palace in the north (z small): 23x23 base, tiered, with the oasis room inside
    px0, pz0 = c - 11, c - 26
    px1, pz1 = px0 + 22, pz0 + 22
    # steps up to the palace
    t.fill(px0 - 1, 0, pz0 - 1, px1 + 1, 0, pz1 + 1, white)
    # ground floor: walls of packed ice with blue ice pillars and white trim
    t.walls(px0, 1, pz0, px1, 10, pz1, ice)
    for (x, z) in ((px0, pz0), (px1, pz0), (px0, pz1), (px1, pz1), (px0, pz0 + 11), (px1, pz0 + 11), (px0 + 11, pz0)):
        t.fill(x, 1, z, x, 12, z, blue)
    t.fill(px0 + 1, 1, pz0 + 1, px1 - 1, 10, pz1 - 1, AIR)
    for y in (5, 10):
        for x in range(px0, px1 + 1):
            for z in (pz0, pz1):
                t.set(x, y, z, white)
        for z in range(pz0, pz1 + 1):
            for x in (px0, px1):
                t.set(x, y, z, white)
    # the entrance (south side, facing town), 5 wide, 6 high
    t.fill(px0 + 9, 1, pz1, px1 - 9, 6, pz1, AIR)
    # tall windows of ice
    for x in (px0 + 4, px0 + 8, px1 - 8, px1 - 4):
        t.fill(x, 3, pz0, x, 8, pz0, "minecraft:ice")
    for z in (pz0 + 5, pz0 + 17):
        t.fill(px0, 3, z, px0, 8, z, "minecraft:ice")
        t.fill(px1, 3, z, px1, 8, z, "minecraft:ice")
    # ceiling and upper tiers
    t.fill(px0, 11, pz0, px1, 11, pz1, white)
    t.walls(px0 + 3, 12, pz0 + 3, px1 - 3, 17, pz1 - 3, ice)
    for y in (12, 17):
        t.walls(px0 + 3, y, pz0 + 3, px1 - 3, y, pz1 - 3, white)
    t.fill(px0 + 3, 18, pz0 + 3, px1 - 3, 18, pz1 - 3, white)
    t.walls(px0 + 6, 19, pz0 + 6, px1 - 6, 22, pz1 - 6, blue)
    t.fill(px0 + 6, 23, pz0 + 6, px1 - 6, 23, pz1 - 6, white)
    # a dome on top
    ccx, ccz = px0 + 11, pz0 + 11
    for x in range(ccx - 5, ccx + 6):
        for z in range(ccz - 5, ccz + 6):
            for y in range(24, 30):
                d = math.sqrt((x - ccx) ** 2 + (z - ccz) ** 2 + ((y - 24) * 1.3) ** 2)
                if d <= 5.2:
                    t.set(x, y, z, blue if d > 4.2 else AIR)
    # ---- the spirit oasis room (the ground floor): floor of white, an island of oasis grass with a pond in the middle
    t.fill(px0 + 1, 0, pz0 + 1, px1 - 1, 0, pz1 - 1, "minecraft:quartz_block")
    ox, oz = px0 + 11, pz0 + 11
    for x in range(ox - 6, ox + 7):
        for z in range(oz - 6, oz + 7):
            d = math.hypot(x - ox, z - oz)
            if d <= 6.3:
                t.set(x, 0, z, "avatarbending:spirit_oasis_stone")
                t.set(x, 1, z, "avatarbending:spirit_oasis_grass")
            if d <= 3.6:
                t.set(x, 0, z, "avatarbending:spirit_oasis_stone")
                t.set(x, 1, z, "avatarbending:spirit_water")
    # the rim of the island
    for x in range(ox - 7, ox + 8):
        for z in range(oz - 7, oz + 8):
            d = math.hypot(x - ox, z - oz)
            if 6.3 < d <= 7.3:
                t.set(x, 1, z, "avatarbending:spirit_oasis_stone")
    # flowers and soft light on the island
    for (fx, fz) in ((ox - 5, oz), (ox + 5, oz + 1), (ox, oz - 5), (ox + 1, oz + 5), (ox - 4, oz - 3), (ox + 4, oz + 3)):
        t.set(fx, 2, fz, "minecraft:lily_of_the_valley")
    for (lx, lz) in ((ox - 6, oz - 6), (ox + 6, oz - 6), (ox - 6, oz + 6), (ox + 6, oz + 6)):
        t.set(lx, 1, lz, "avatarbending:spirit_oasis_stone")
        t.set(lx, 2, lz, "minecraft:sea_lantern")
    # moonlight from the ceiling
    t.set(ox, 10, oz, "minecraft:sea_lantern")
    t.set(ox, 11, oz, "minecraft:sea_lantern")
    # Tui and La in the pond
    t.entity(ox - 1.5 + 0.5, 1.4, oz + 0.5, fish(0, False))
    t.entity(ox + 1.5 + 0.5, 1.4, oz + 0.5, fish(1, False))
    return t


# =============================================================================================== hama's village

def hamas_village() -> Template:
    rnd = random.Random(16)
    t = Template(48, 18, 40)
    planks, log, cobble = "minecraft:spruce_planks", "minecraft:spruce_log[axis=y]", "minecraft:cobblestone"

    def house(hx, hz, w, d, wall=planks, roofmat="spruce", door_side="south"):
        t.fill(hx, 0, hz, hx + w, 0, hz + d, cobble)
        t.walls(hx, 1, hz, hx + w, 4, hz + d, wall)
        for (x, z) in ((hx, hz), (hx + w, hz), (hx, hz + d), (hx + w, hz + d)):
            t.fill(x, 1, z, x, 4, z, log)
        t.fill(hx + 1, 1, hz + 1, hx + w - 1, 4, hz + d - 1, AIR)
        t.fill(hx + 1, 0, hz + 1, hx + w - 1, 0, hz + d - 1, planks)
        # pitched roof along x
        for k in range(0, d // 2 + 2):
            for x in range(hx - 1, hx + w + 2):
                t.set(x, 5 + k, hz - 1 + k, f"minecraft:{roofmat}_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]")
                t.set(x, 5 + k, hz + d + 1 - k, f"minecraft:{roofmat}_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]")
            if hz - 1 + k >= hz + d + 1 - k:
                break
        for k in range(0, d // 2 + 1):
            for z in range(hz + k, hz + d + 1 - k):
                t.set(hx, 5 + k, z, wall)
                t.set(hx + w, 5 + k, z, wall)
        # door and windows
        if door_side == "south":
            t.fill(hx + w // 2, 1, hz + d, hx + w // 2, 2, hz + d, AIR)
        else:
            t.fill(hx + w // 2, 1, hz, hx + w // 2, 2, hz, AIR)
        t.set(hx, 2, hz + d // 2, "minecraft:glass")
        t.set(hx + w, 2, hz + d // 2, "minecraft:glass")
        t.set(hx + 1, 1, hz + 1, "minecraft:barrel[facing=up,open=false]")
        t.set(hx + w - 1, 1, hz + 1, "minecraft:crafting_table")
        t.set(hx + w - 1, 3, hz + d - 1, "minecraft:lantern[hanging=false,waterlogged=false]")

    # the village: four small houses around a well
    house(2, 22, 6, 6)
    house(12, 26, 6, 5)
    house(22, 23, 7, 6, wall="minecraft:oak_planks", roofmat="oak")
    house(4, 10, 5, 5, door_side="south")
    # the well
    t.walls(14, 0, 16, 18, 1, 20, cobble)
    t.fill(15, 0, 17, 17, 0, 19, "minecraft:water")
    for (x, z) in ((14, 16), (18, 16), (14, 20), (18, 20)):
        t.fill(x, 2, z, x, 3, z, "minecraft:spruce_fence")
    t.fill(14, 4, 16, 18, 4, 20, "minecraft:spruce_slab[type=bottom,waterlogged=false]")
    # a path through the village
    for x in range(1, 32):
        for z in (20, 21):
            if t.get(x, 0, z) is None:
                t.set(x, 0, z, "minecraft:dirt_path" if rnd.random() < 0.8 else "minecraft:coarse_dirt")
    # ---- Hama's house, set apart up a terrace to the east: dark wood, stone base, a lonely look
    hx, hz = 34, 6
    for k in range(6):
        t.fill(hx - 2 + k, k, hz - 2, 47, k, hz + 12, "minecraft:dirt")
        t.fill(hx - 2 + k, k, hz - 2, hx - 2 + k, k, hz + 12, "minecraft:grass_block[snowy=false]")  # the edge of each step
    t.fill(hx + 3, 5, hz - 2, 47, 5, hz + 12, "minecraft:grass_block[snowy=false]")
    t.fill(hx - 3, 0, hz + 3, hx + 3, 0, hz + 5, "minecraft:dirt_path")
    for k in range(5):
        t.set(hx - 2 + k, k + 1, hz + 4, "minecraft:cobblestone_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]")
    by = 6
    dark, dlog = "minecraft:dark_oak_planks", "minecraft:dark_oak_log[axis=y]"
    t.fill(hx + 3, by - 1, hz, hx + 11, by - 1, hz + 8, "minecraft:mossy_cobblestone")
    t.walls(hx + 3, by, hz, hx + 11, by + 4, hz + 8, dark)
    for (x, z) in ((hx + 3, hz), (hx + 11, hz), (hx + 3, hz + 8), (hx + 11, hz + 8)):
        t.fill(x, by, z, x, by + 5, z, dlog)
    t.fill(hx + 4, by, hz + 1, hx + 10, by + 4, hz + 7, AIR)
    t.fill(hx + 4, by - 1, hz + 1, hx + 10, by - 1, hz + 7, dark)
    for k in range(0, 6):
        for x in range(hx + 2, hx + 13):
            t.set(x, by + 5 + k, hz - 1 + k, "minecraft:dark_oak_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]")
            t.set(x, by + 5 + k, hz + 9 - k, "minecraft:dark_oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]")
        if hz - 1 + k >= hz + 9 - k:
            break
    for k in range(0, 5):
        for z in range(hz + k, hz + 9 - k):
            t.set(hx + 3, by + 5 + k, z, dark)
            t.set(hx + 11, by + 5 + k, z, dark)
    # door towards the steps (west) and small dark windows
    t.fill(hx + 3, by, hz + 4, hx + 3, by + 1, hz + 4, AIR)
    t.set(hx + 7, by + 2, hz, "minecraft:black_stained_glass")
    t.set(hx + 7, by + 2, hz + 8, "minecraft:black_stained_glass")
    # inside: cobwebs, candles, dried herbs, a red rug, and her chest
    for (x, y, z) in ((hx + 4, by + 4, hz + 1), (hx + 10, by + 4, hz + 7), (hx + 10, by + 4, hz + 1)):
        t.set(x, y, z, "minecraft:cobweb")
    t.fill(hx + 6, by, hz + 3, hx + 8, by, hz + 5, "minecraft:red_carpet")
    t.set(hx + 10, by, hz + 4, "minecraft:candle[candles=3,lit=true,waterlogged=false]")
    t.set(hx + 4, by, hz + 7, "minecraft:candle[candles=2,lit=true,waterlogged=false]")
    t.set(hx + 9, by, hz + 7, "minecraft:cauldron")
    t.set(hx + 10, by + 3, hz + 6, "minecraft:dried_kelp_block")
    state, nbt = chest("chests/hama_house", "west")
    t.set(hx + 10, by, hz + 2, state, nbt)
    return t


# =============================================================================================== iroh's tea camp

def irohs_camp() -> Template:
    t = Template(15, 8, 15)
    # a soft clearing
    for x in range(15):
        for z in range(15):
            if math.hypot(x - 7, z - 7) < 7:
                t.set(x, 0, z, "minecraft:grass_block[snowy=false]" if (x * 7 + z) % 5 else "minecraft:coarse_dirt")
    # the tent: an A-frame of beige wool on spruce poles, open to the south
    for z in range(2, 7):
        for k in range(4):
            t.set(3 + k, 1 + k, z, "minecraft:white_wool" if (z + k) % 4 else "minecraft:light_gray_wool")
            t.set(11 - k, 1 + k, z, "minecraft:white_wool" if (z + k) % 4 else "minecraft:light_gray_wool")
        t.set(7, 5, z, "minecraft:spruce_log[axis=z]")
    for z in (1, 7):
        t.fill(7, 1, z, 7, 5, z, "minecraft:spruce_fence")
    t.fill(4, 1, 2, 10, 1, 6, "minecraft:brown_carpet")
    state, nbt = chest("chests/irohs_tea_camp", "south")
    t.set(9, 1, 2, state, nbt)
    t.set(5, 1, 2, "minecraft:barrel[facing=up,open=false]")
    # the tea table with cushions, and the teapot
    t.set(7, 1, 10, "minecraft:spruce_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]")
    t.set(7, 2, 10, "minecraft:decorated_pot[cracked=false,facing=north,waterlogged=false]")
    for (x, z) in ((6, 10), (8, 10), (7, 11), (7, 9)):
        t.set(x, 1, z, "minecraft:red_carpet" if (x + z) % 2 else "minecraft:yellow_carpet")
    # the fire with a kettle
    t.set(11, 1, 11, "minecraft:campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]")
    t.set(12, 1, 11, "minecraft:cauldron")
    t.set(3, 1, 11, "minecraft:potted_red_tulip")
    t.set(2, 1, 9, "minecraft:lantern[hanging=false,waterlogged=false]")
    return t


# =============================================================================================== spirit island

def spirit_island() -> Template:
    rnd = random.Random(17)
    S = 31
    t = Template(S, 22, S)
    c = S // 2
    top = 14
    # a floating island: grass on top, stone underneath tapering into points
    for x in range(S):
        for z in range(S):
            d = math.hypot(x - c, z - c) + rnd.uniform(-0.8, 0.8)
            if d > 13:
                continue
            depth = int((13 - d) * 0.9 + rnd.uniform(0, 3))
            for y in range(top - depth, top):
                t.set(x, y, z, "avatarbending:spirit_stone")
            t.set(x, top, z, "avatarbending:spirit_grass")
    # the pond with the spirit Tui and La
    for x in range(c - 4, c + 5):
        for z in range(c - 3, c + 4):
            if ((x - c) / 4.6) ** 2 + ((z - c) / 3.6) ** 2 <= 1:
                t.set(x, top - 1, z, "avatarbending:spirit_stone")
                t.set(x, top, z, "avatarbending:spirit_water")
    t.entity(c - 1.5 + 0.5, top + 0.4, c + 0.5, fish(0, True))
    t.entity(c + 1.5 + 0.5, top + 0.4, c + 0.5, fish(1, True))
    # pale glowing trees
    def tree(tx, tz, h):
        for y in range(top + 1, top + 1 + h):
            t.set(tx, y, tz, "minecraft:birch_log[axis=y]")
        for x in range(tx - 2, tx + 3):
            for z in range(tz - 2, tz + 3):
                for y in range(top + h - 1, top + h + 2):
                    if abs(x - tx) + abs(z - tz) + abs(y - (top + h)) <= 3 and not (x == tx and z == tz and y < top + h + 1):
                        t.set(x, y, z, "minecraft:cherry_leaves[distance=1,persistent=true,waterlogged=false]")
        t.set(tx, top + h + 1, tz, "minecraft:cherry_leaves[distance=1,persistent=true,waterlogged=false]")
        t.set(tx + 1, top + h - 2, tz, "minecraft:shroomlight")

    tree(c - 8, c - 6, 5)
    tree(c + 8, c + 5, 6)
    tree(c + 6, c - 8, 4)
    # glowing stones and flowers in the grass
    for _ in range(14):
        x, z = c + rnd.randint(-11, 11), c + rnd.randint(-11, 11)
        if math.hypot(x - c, z - c) < 11 and t.get(x, top, z) == "avatarbending:spirit_grass" and t.get(x, top + 1, z) is None:
            t.set(x, top + 1, z, rnd.choice(["minecraft:lily_of_the_valley", "minecraft:azure_bluet", "minecraft:white_tulip"]))
    for (x, z) in ((c - 10, c + 3), (c + 3, c + 10), (c + 10, c - 2), (c - 3, c - 10)):
        t.set(x, top, z, "minecraft:sea_lantern")
    return t


# =============================================================================================== worldgen JSON

STRUCTURES = {
    # name: (biomes, spacing, separation, salt, max distance, spawn overrides)
    "fire_temple": (["minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands", "minecraft:savanna_plateau",
                     "minecraft:windswept_savanna", "minecraft:desert"], 44, 16, 7731201, 80,
                    {"monster": {"bounding_box": "full", "spawns": [
                        {"type": "avatarbending:fire_nation_soldier", "weight": 10,
                         "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 2}}]}}),
    "northern_water_tribe": (["minecraft:ice_spikes", "minecraft:snowy_plains", "minecraft:snowy_taiga"], 40, 14, 7731202, 80, {}),
    "hamas_village": (["minecraft:swamp", "minecraft:plains", "minecraft:taiga"], 36, 12, 7731203, 64, {}),
    "irohs_tea_camp": (["minecraft:cherry_grove"], 24, 8, 7731204, 32, {}),
}


def worldgen():
    for name, (biomes, spacing, separation, salt, maxd, overrides) in STRUCTURES.items():
        def w(rel, obj):
            p = DATA / rel
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(json.dumps(obj, indent=2) + "\n")
        w(f"worldgen/structure/{name}.json", {
            "type": "minecraft:jigsaw",
            "biomes": f"#avatarbending:has_structure/{name}",
            "max_distance_from_center": maxd,
            "project_start_to_heightmap": "WORLD_SURFACE_WG",
            "size": 1,
            "spawn_overrides": overrides,
            "start_height": {"absolute": 0},
            "start_pool": f"avatarbending:{name}/start",
            "step": "surface_structures",
            "terrain_adaptation": "beard_thin",
            "use_expansion_hack": False,
        })
        w(f"worldgen/template_pool/{name}/start.json", {
            "elements": [{"element": {"element_type": "minecraft:single_pool_element", "location": f"avatarbending:{name}",
                                      "processors": "minecraft:empty", "projection": "rigid"}, "weight": 1}],
            "fallback": "minecraft:empty",
        })
        w(f"worldgen/structure_set/{name}.json", {
            "placement": {"type": "minecraft:random_spread", "salt": salt, "separation": separation, "spacing": spacing},
            "structures": [{"structure": f"avatarbending:{name}", "weight": 1}],
        })
        w(f"tags/worldgen/biome/has_structure/{name}.json", {"replace": False, "values": [{"id": b, "required": False} for b in biomes]})


# =============================================================================================== loot, dimension, blocks

def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def item(name: str, weight: int = 1, count: tuple[int, int] | None = None) -> dict:
    e = {"type": "minecraft:item", "name": name, "weight": weight}
    if count:
        e["functions"] = [{"function": "minecraft:set_count",
                           "count": {"type": "minecraft:uniform", "min": count[0], "max": count[1]}, "add": False}]
    return e


def pool(rolls, entries, conditions=None) -> dict:
    p = {"rolls": rolls if isinstance(rolls, (int, float)) else {"type": "minecraft:uniform", "min": rolls[0], "max": rolls[1]},
         "bonus_rolls": 0.0, "entries": entries}
    if conditions:
        p["conditions"] = conditions
    return p


def loot_tables():
    """Chest loot of the structures. The scrolls: Hama's chest always holds the bloodbending scroll, Iroh's tea camp
    has a 30% chance of the lightning scroll (the firebending scroll is not in any chest: it appears when an avatar
    meditates in the Fire Temple)."""
    tables = {
        "fire_temple": [pool((3, 6), [
            item("minecraft:blaze_powder", 4, (1, 3)), item("minecraft:fire_charge", 5, (1, 4)), item("minecraft:gold_ingot", 4, (1, 3)),
            item("minecraft:iron_ingot", 5, (1, 4)), item("minecraft:red_candle", 4, (1, 3)), item("minecraft:cooked_beef", 5, (2, 5)),
            item("minecraft:red_dye", 3, (2, 6)), item("minecraft:coal", 6, (2, 8)), item("minecraft:flint_and_steel", 2),
            item("minecraft:magma_cream", 2, (1, 2)), item("minecraft:gold_nugget", 4, (3, 9))])],
        "hama_house": [
            pool(1, [item("avatarbending:bloodbending_scroll")]),
            pool((2, 4), [item("minecraft:dried_kelp", 5, (2, 6)), item("minecraft:string", 4, (1, 4)), item("minecraft:candle", 3, (1, 2)),
                          item("minecraft:bone", 3, (1, 3)), item("minecraft:spider_eye", 2), item("minecraft:paper", 4, (1, 4)),
                          item("minecraft:bread", 4, (1, 3)), item("minecraft:red_wool", 1)])],
        "irohs_tea_camp": [
            pool(1, [item("avatarbending:lightning_scroll")], [{"condition": "minecraft:random_chance", "chance": 0.3}]),
            pool((3, 5), [item("minecraft:sweet_berries", 5, (2, 6)), item("minecraft:cookie", 4, (2, 5)), item("minecraft:honey_bottle", 3),
                          item("minecraft:glass_bottle", 4, (1, 3)), item("minecraft:bread", 4, (1, 3)), item("minecraft:pink_petals", 4, (1, 4)),
                          item("minecraft:cherry_sapling", 2), item("minecraft:flower_pot", 2), item("minecraft:sugar", 4, (1, 4))])],
    }
    for name, pools in tables.items():
        write_json(DATA / f"loot_table/chests/{name}.json",
                   {"type": "minecraft:chest", "pools": pools, "random_sequence": f"avatarbending:chests/{name}"})


def spirit_world():
    """The Spirit World: a void dimension with one biome, a hazy pale sky and no mobs. Its island is placed by code."""
    write_json(DATA / "dimension/spirit_world.json", {
        "type": "avatarbending:spirit_world",
        "generator": {"type": "minecraft:flat", "settings": {
            "biome": "avatarbending:spirit_meadow", "features": False, "lakes": False,
            "layers": [{"block": "minecraft:air", "height": 1}], "structure_overrides": []}},
    })
    write_json(DATA / "dimension_type/spirit_world.json", {
        "ambient_light": 0.45,
        "attributes": {
            "minecraft:gameplay/respawn_anchor_works": False,
            "minecraft:visual/ambient_light_color": "#5a6a8c",
            "minecraft:visual/fog_color": "#c4d2ff",
            "minecraft:visual/fog_start_distance": 18.0,
            "minecraft:visual/fog_end_distance": 140.0,
            "minecraft:visual/sky_color": "#d6c8ff",
            "minecraft:visual/sky_light_color": "#d0dcff",
        },
        "coordinate_scale": 1.0,
        "has_ceiling": False,
        "has_ender_dragon_fight": False,
        "has_fixed_time": True,
        "has_skylight": True,
        "height": 256,
        "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 256,
        "min_y": 0,
        "monster_spawn_block_light_limit": 0,
        "monster_spawn_light_level": 0,
        "skybox": "none",
        "timelines": "#avatarbending:in_spirit_world",
    })
    write_json(DATA / "tags/timeline/in_spirit_world.json", {"values": []})
    write_json(DATA / "worldgen/biome/spirit_meadow.json", {
        "attributes": {
            "minecraft:audio/ambient_sounds": {
                "additions": {"sound": "avatarbending:spirit.chime", "tick_chance": 0.004},
                "loop": "avatarbending:spirit.ambience",
            },
            "minecraft:gameplay/natural_mob_spawns": {
                "argument": {"spawn_costs": {}, "spawns_by_category": {k: [] for k in (
                    "ambient", "axolotls", "creature", "misc", "monster", "underground_water_creature", "water_ambient", "water_creature")}},
                "modifier": "overlay",
            },
            "minecraft:visual/ambient_particles": {
                "argument": [{"particle": {"type": "minecraft:glow"}, "probability": 0.0035},
                             {"particle": {"type": "minecraft:white_ash"}, "probability": 0.006}],
                "modifier": "append",
            },
            "minecraft:visual/fog_color": "#c4d2ff",
            "minecraft:visual/sky_color": "#d6c8ff",
        },
        "carvers": [],
        "downfall": 0.4,
        "effects": {"water_color": "#7fd6ff", "grass_color": "#9fe8d0", "foliage_color": "#f0b8e8"},
        "features": [[] for _ in range(11)],
        "has_precipitation": False,
        "temperature": 0.7,
    })


BLOCKS = {
    # name: model json (textures relative to avatarbending:block/)
    "spirit_oasis_stone": {"parent": "minecraft:block/cube_all", "textures": {"all": "avatarbending:block/spirit_oasis_stone"}},
    "spirit_oasis_grass": {"parent": "minecraft:block/cube_bottom_top", "textures": {
        "top": "avatarbending:block/spirit_oasis_grass_top", "side": "avatarbending:block/spirit_oasis_grass_side",
        "bottom": "avatarbending:block/spirit_oasis_stone"}},
    "spirit_grass": {"parent": "minecraft:block/cube_bottom_top", "textures": {
        "top": "avatarbending:block/spirit_grass_top", "side": "avatarbending:block/spirit_grass_side",
        "bottom": "avatarbending:block/spirit_stone"}},
    "spirit_stone": {"parent": "minecraft:block/cube_all", "textures": {"all": "avatarbending:block/spirit_stone"}},
    "meditation_mat": {"parent": "minecraft:block/carpet", "textures": {"wool": "avatarbending:block/meditation_mat"}},
    # a still-water look: 14 high, faces culled against neighbours, translucent animated texture
    "spirit_water": {
        "textures": {"water": {"force_translucent": True, "sprite": "avatarbending:block/spirit_water"},
                     "particle": "avatarbending:block/spirit_water"},
        "elements": [{"from": [0, 0, 0], "to": [16, 14, 16], "shade": False, "faces": {
            "up": {"uv": [0, 0, 16, 16], "texture": "#water"},
            "down": {"uv": [0, 0, 16, 16], "texture": "#water", "cullface": "down"},
            "north": {"uv": [0, 2, 16, 16], "texture": "#water", "cullface": "north"},
            "south": {"uv": [0, 2, 16, 16], "texture": "#water", "cullface": "south"},
            "east": {"uv": [0, 2, 16, 16], "texture": "#water", "cullface": "east"},
            "west": {"uv": [0, 2, 16, 16], "texture": "#water", "cullface": "west"}}}],
    },
}


def block_assets():
    for name, model in BLOCKS.items():
        write_json(ASSETS / f"blockstates/{name}.json", {"variants": {"": {"model": f"avatarbending:block/{name}"}}})
        write_json(ASSETS / f"models/block/{name}.json", model)
        write_json(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"avatarbending:block/{name}"}})


def main():
    fire_temple().save("fire_temple")
    water_tribe().save("northern_water_tribe")
    hamas_village().save("hamas_village")
    irohs_camp().save("irohs_tea_camp")
    spirit_island().save("spirit_island")
    worldgen()
    loot_tables()
    spirit_world()
    block_assets()


if __name__ == "__main__":
    main()
