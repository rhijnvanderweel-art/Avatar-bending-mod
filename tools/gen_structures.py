#!/usr/bin/env python3
"""
Builds the structure templates (.nbt) and their worldgen JSON from code.

The world structures are `avatarbending:parts` structures (worldgen/structure/<name>.json): each is laid out as
several template PARTS (structure/<name>/<part>.nbt) that the game places one by one, each at its own ground height:
  - "building" parts are placed rigidly at the median ground height of their footprint; their layer `ground` replaces
    the top surface block (the floor / foundation layer); the game fills soil under the pad, cuts the terrain above it
    and blends both back into the hills around it. Water and entities only go into building parts.
  - "ground" parts follow the terrain column by column (paths, plazas, the town wall, lamp posts, gardens).
  - "natural" parts are rigid with the gap under each column filled with one block (the volcano, with a skirt that
    continues its cone below the ground layer).
  - "sea" parts (an island) put their layer `ground` at sea level and fill every column down to the sea floor; a sea
    part is its structure's only part. "seabed" parts (a wreck) sit at the median height of the sea floor minus
    `ground`, sunk into it, with nothing filled.
The whole layout turns randomly in game, and each part can also turn on its own (houses with their doors towards the
town centre). Every rigid part may hold entities.

  - fire_temple:          a big active volcano (natural; crater lake of lava, lava channels, smoke) and the Fire Nation
                          temple at its foot (building): a black-and-red pagoda with three roof tiers, gold trim and a
                          hidden sun shaft: a straight 3x3 shaft from the main room's ceiling up through every tier, closed
                          at the top by stained glass inside a golden crown (invisible from outside), with nine sun lenses
                          in the ceiling right above the meditation mat in the middle of the main room (the firebending
                          scroll at noon, see Meditation). A black stone path with braziers runs to the volcano (ground).
  - northern_water_tribe: the ice town: a wall ring with crenellations and towers following the hills (ground), a
                          rigid gatehouse with an arch, ice-dome houses with their doors towards the centre, a level canal
                          with ice bridges, paths and a plaza of packed ice and snow (ground), six peaceful water tribe
                          benders, and the great tiered ice palace: a raised platform with a broad staircase, waterfalls into
                          pools, colonnaded wings and whalebone tusks, five stepped tiers with cornices, pilasters, arched
                          windows and wave friezes, the moon emblem on top, and inside an atrium hall rising through every
                          tier with the spirit oasis (an indestructible island and pond with Tui and La) under a hanging moon.
  - hamas_village:        timber houses on stone footings around a well, a garden and paths, and Hama's darker, lonely
                          house apart from the village, with Hama herself and her locked chest (avatarbending:hamas_chest).
  - irohs_tea_camp:       a small clearing with a tent, a low tea table with cushions, a teapot, a fire with a kettle and a
                          chest, and Iroh standing by his tea table.
  - fire_temple_roku:     3 in 10 fire temples (the two share one structure set): the same volcano and path, and a temple
                          whose second tier is a full floor, reached by a stair from the main room, where Roku's statue
                          looks east through a round window in line with the gem in its forehead (the sun shaft crosses
                          the hall as an open well behind a railing).
  - air_temple:           a terraced mountain peak (natural) with the temple on its masonry summit (a tall round tower
                          with a bell balcony and a teal cone, a prayer hall, corner towers, a courtyard with a bell
                          pavilion, the sky bison stable, an orchard), six Air Nomad houses on its terraces, a grand
                          staircase to a gateway (building) and a path to the holy cave (natural): an arch in a rock
                          knoll, a spiral stair down, a vestibule, the sanctuary doors and the sealed sanctuary of the
                          Avatars with its four sections of four statues.
  - kyoshi_island:        an island (sea) with a beach, a wooded hill with a lookout, a harbour cove with a quay, pier
                          and boats, and a village: plaza with Kyoshi's statue on a stepped pedestal, streets with
                          lanterns, nine timber houses with curved tiled roofs, the warriors' dojo and training yard,
                          fields, and Kyoshi warriors.
  - fn_wreck:             a Fire Nation steel ship broken in two on the sea floor (seabed): black plates with a red band,
                          deckhouse, bridge and smokestack, cabins with chests, and a barred strongroom with the two
                          chests that hold maps to the mod's structures.
  - spirit_island:        the island of the Spirit World (placed by code, not by worldgen): spirit grass over a stone
                          underside, a pond with the spirit Tui and La, glowing pale trees.
  The Spirit Wilds (the dimension avatarbending:spirit_wilds; its own blocks; marker blocks the mod reads):
  - wan_shi_tongs_library: a domed sandstone palace half buried in spirit sand dunes (natural part): minarets, corner
                          towers, pavilions with great pointed niches, the golden-ribbed onion dome; inside, a great hall
                          over four 22-deep wells of tall shelf stacks round a cross of walkways, tall corridors and a
                          crypt at the bottom, an owl statue and the guardian's place in the central hall, four hidden
                          library chests, and a spiral stair up to the dome room. Sealed (three blocks thick at least)
                          but for its 3 x 4 doorway (library_entrance) and the dome room's one opening.
  - kohs_lair:            a dark mound with a cave mouth; a winding tunnel down into a vast cavern near the bottom of the
                          world with a huge twisted dead tree lit through cracks in the roof (koh_lair_center).
  - fog_horn_1 .. 4:      great curled horns of horn stone in the Fog of Lost Souls (seabed mode: rigid, nothing filled).
  - spirit_ruin_1 .. 3:   small overgrown ruins of wild stone on the spirit plains.

Building also checks the rules of the parts format (no overlapping pads, ground parts off the pads and without water,
lava or entities, rigid parts off each other), the sun shafts (glass on top, only air down to the lenses, only air from
the lenses to the mat), Roku's window (clear air from the window to the gem), the sanctuary (sealed by its shell, 16
statues, no dark floor) and the wreck's chests, and removes templates that are no longer built (the old single
templates and jigsaw pools included).

Run from the repository root:  python3 tools/gen_structures.py
Preview pictures (isometric, on synthetic hills):  python3 tools/structure_preview.py   (see its docstring)
All buildings are original; the pictures in reference/ were only looked at for the general idea.
"""
from __future__ import annotations

import json
import math
import random
import shutil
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


# blocks that are not full cubes (fences, panes and walls do not connect to them)
_THIN_SUFFIXES = ("_stairs", "_slab", "_carpet", "_trapdoor", "_door", "_button", "_pressure_plate", "_banner", "_sign", "_bed",
                  "candle", "lantern", "torch", "campfire", "chest", "_pot", "flower_pot", "_sapling", "_tulip", "end_rod", "rod",
                  "_petals", "snow", "water", "lava", "air", "cobweb", "_fence_gate", "ladder", "lily_of_the_valley", "poppy",
                  "dandelion", "azure_bluet", "cornflower", "allium", "oxeye_daisy", "fern", "short_grass", "bush", "wheat",
                  "carrots", "potatoes", "beetroots", "meditation_mat", "lily_pad", "bell", "skeleton_skull", "lever",
                  "statue", "_barrier")
_POSTS = ("_fence", "_pane", "_wall")


def _name(state: str) -> str:
    return state.split("[", 1)[0]


def _is_post(state: str) -> bool:
    n = _name(state)
    return (n.endswith(_POSTS) and not n.endswith("_wall_banner") and not n.endswith("_wall_sign")
            and not n.endswith("_wall_torch")) or n == "minecraft:iron_bars"


def _is_full(state: str) -> bool:
    n = _name(state)
    return not (n.endswith(_THIN_SUFFIXES) or _is_post(state))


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

    def clear(self, x, y, z):
        self.blocks.pop((x, y, z), None)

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

    def connect(self):
        """Fences, panes, bars and walls get their side connections from their neighbours (the game keeps the shapes
        a template was saved with)."""
        for (x, y, z), (state, nbt) in list(self.blocks.items()):
            if not _is_post(state):
                continue
            name = _name(state)
            wall = name.endswith("_wall")
            sides = {}
            for d, (dx, dz) in (("north", (0, -1)), ("east", (1, 0)), ("south", (0, 1)), ("west", (-1, 0))):
                nb = self.get(x + dx, y, z + dz)
                ok = False
                if nb is not None and nb != AIR:
                    nn = _name(nb)
                    if _is_full(nb):
                        ok = True
                    elif name.endswith("_fence"):
                        ok = nn.endswith("_fence") and (("nether" in nn) == ("nether" in name)) or nn.endswith("_fence_gate")
                    else:
                        ok = _is_post(nb) and not nn.endswith("_fence")
                sides[d] = ok
            if wall:
                up = not ((sides["north"] and sides["south"] and not sides["east"] and not sides["west"])
                          or (sides["east"] and sides["west"] and not sides["north"] and not sides["south"]))
                above = self.get(x, y + 1, z)
                if above is not None and above != AIR:
                    up = True
                props = {d: ("low" if v else "none") for d, v in sides.items()}
                props["up"] = "true" if up else "false"
            else:
                props = {d: ("true" if v else "false") for d, v in sides.items()}
            props["waterlogged"] = "false"
            self.blocks[(x, y, z)] = (name + "[" + ",".join(f"{k}={v}" for k, v in props.items()) + "]", nbt)

    def save(self, name: str):
        self.connect()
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


# ---- block state helpers

def stairs(mat: str, facing: str, half: str = "bottom") -> str:
    return f"minecraft:{mat}_stairs[facing={facing},half={half},shape=straight,waterlogged=false]"


def slab(mat: str, typ: str = "bottom") -> str:
    return f"minecraft:{mat}_slab[type={typ},waterlogged=false]"


LANTERN = "minecraft:lantern[hanging=false,waterlogged=false]"
HANGING_LANTERN = "minecraft:lantern[hanging=true,waterlogged=false]"
SOUL_LANTERN = "minecraft:soul_lantern[hanging=false,waterlogged=false]"
SOUL_HANGING = "minecraft:soul_lantern[hanging=true,waterlogged=false]"
CAMPFIRE = "minecraft:campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]"
FALLING_WATER = "minecraft:water[level=8]"
OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east"}


def chest(loot: str, facing: str = "north") -> tuple[str, dict]:
    return f"minecraft:chest[facing={facing},type=single,waterlogged=false]", {"id": "minecraft:chest", "LootTable": f"avatarbending:{loot}"}


def fish(variant: int, spirit: bool) -> dict:
    return {"id": "avatarbending:spirit_fish", "Variant": Int(variant), "Spirit": Byte(1 if spirit else 0),
            "PersistenceRequired": Byte(1)}


def npc(kind: str) -> dict:
    return {"id": f"avatarbending:{kind}", "PersistenceRequired": Byte(1)}


FACINGS = ["north", "east", "south", "west"]
FACING_VEC = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}


def rotate_state(state: str, r: int) -> str:
    """The block state turned r quarter turns clockwise seen from above (the game's Rotation.CLOCKWISE_90 r times)."""
    r %= 4
    if r == 0 or "[" not in state:
        return state
    name, rest = state.split("[", 1)
    out = []
    for kv in rest.rstrip("]").split(","):
        k, v = kv.split("=")
        if k == "facing" and v in FACINGS:
            v = FACINGS[(FACINGS.index(v) + r) % 4]
        elif k == "axis" and r % 2 and v in ("x", "z"):
            v = "z" if v == "x" else "x"
        elif k == "rotation":
            v = str((int(v) + 4 * r) % 16)
        elif k in FACINGS:
            k = FACINGS[(FACINGS.index(k) + r) % 4]
        out.append(f"{k}={v}")
    return name + "[" + ",".join(out) + "]"


def stamp(t: "Template", sub: "Template", x: int, y: int, z: int, r: int = 0, skip_air: bool = False):
    """Copies a small template into a bigger one, turned r quarter turns clockwise, with the low corner of its turned
    box at (x, y, z). Block entities and entities come along."""
    r %= 4
    sx, _, sz = sub.size

    def turn(lx, lz):
        w, d = sx, sz
        for _ in range(r):
            lx, lz = d - 1 - lz, lx
            w, d = d, w
        return lx, lz

    for (lx, ly, lz), (state, nbt) in sub.blocks.items():
        if skip_air and state == AIR:
            continue
        a, b = turn(lx, lz)
        t.set(x + a, y + ly, z + b, rotate_state(state, r), nbt)
    for (ex, ey, ez), nbt in sub.entities:
        w, d = sx, sz
        for _ in range(r):
            ex, ez = d - ez, ex
            w, d = d, w
        t.entity(x + ex, y + ey, z + ez, nbt)


def turned_size(sub: "Template", r: int) -> tuple[int, int]:
    """The (x, z) size of a template turned r quarter turns."""
    return (sub.size[2], sub.size[0]) if r % 2 else (sub.size[0], sub.size[2])


def facing_turns(want: str, have: str = "south") -> int:
    """The quarter turns clockwise that bring a door facing `have` round to face `want`."""
    return (FACINGS.index(want) - FACINGS.index(have)) % 4


# ---- statues and the sanctuary doors (block entities read by the mod's renderers)

STATUE_BARRIER = "avatarbending:statue_barrier"


def statue(t: "Template", x: int, y: int, z: int, statue_id: str, facing: str, height: int, across: int = 1, along: int = 1):
    """A statue block at (x, y, z) standing on its plaque pedestal at y - 1 (the plaque on the `facing` side), looking
    towards `facing`. The statue block only collides in its lower half, so invisible statue barriers fill a column of
    (2 * across + 1) blocks across the statue's front by (2 * along + 1) deep, from the statue block's layer up to
    y + height - 1 (the statue block itself excepted)."""
    t.set(x, y - 1, z, f"avatarbending:statue_pedestal[facing={facing}]", {"id": "avatarbending:statue_pedestal", "Statue": statue_id})
    t.set(x, y, z, f"avatarbending:statue[facing={facing}]", {"id": "avatarbending:statue", "Statue": statue_id})
    fx, fz = FACING_VEC[facing]
    for dy in range(height):
        for a in range(-across, across + 1):
            for b in range(-along, along + 1):
                if dy == 0 and a == 0 and b == 0:
                    continue
                # a runs across the front (perpendicular to facing), b along the facing
                dx, dz = (a, b) if fx == 0 else (b, a)
                t.set(x + dx, y + dy, z + dz, STATUE_BARRIER)


# from the left hinge to the right one, for a visitor outside looking against the door's facing
DOOR_RIGHT = {"south": (1, 0), "north": (-1, 0), "east": (0, -1), "west": (0, 1)}


def sanctuary_doorway(t: "Template", lx: int, y: int, lz: int, facing: str) -> list[tuple[int, int, int]]:
    """The sanctuary doors: two leaves of 4 x 12 in one wall plane. `facing` points out of the sanctuary; (lx, y, lz)
    is the bottom outer corner (hinge) of the leaf on a visitor's left, the visitor standing outside and looking
    against `facing`. The two hinge blocks carry the leaves; the rest of the 8 x 12 opening is invisible door barrier.
    Returns the opening's cells."""
    rx, rz = DOOR_RIGHT[facing]
    cells = []
    for i in range(8):
        for dy in range(12):
            p = (lx + i * rx, y + dy, lz + i * rz)
            cells.append(p)
            t.set(*p, "avatarbending:door_barrier[open=false]")
    t.set(lx, y, lz, f"avatarbending:sanctuary_door[facing={facing},side=left]", {"id": "avatarbending:sanctuary_door"})
    t.set(lx + 7 * rx, y, lz + 7 * rz, f"avatarbending:sanctuary_door[facing={facing},side=right]", {"id": "avatarbending:sanctuary_door"})
    return cells


# ---- parts layouts

ROTATIONS = {"none": 0, "clockwise_90": 1, "180": 2, "counterclockwise_90": 3}


def rot_offset(dx, dz, r):
    """(dx, dz) turned r quarter turns clockwise, like the game's Rotation.CLOCKWISE_90: (x, z) -> (-z, x)."""
    r %= 4
    if r == 0:
        return dx, dz
    if r == 1:
        return -dz, dx
    if r == 2:
        return -dx, -dz
    return dz, -dx


def door_rotation(door_dir: tuple[int, int], want: tuple[int, int]) -> str:
    """The part rotation that turns a door facing door_dir (local, e.g. (0, 1) = south) towards want."""
    for name, r in ROTATIONS.items():
        if rot_offset(door_dir[0], door_dir[1], r) == want:
            return name
    raise ValueError(want)


def towards(x: int, z: int, tx: int = 0, tz: int = 0) -> tuple[int, int]:
    """The main compass direction from (x, z) towards (tx, tz)."""
    dx, dz = tx - x, tz - z
    if abs(dx) >= abs(dz):
        return (1 if dx > 0 else -1), 0
    return 0, (1 if dz > 0 else -1)


class Part:
    def __init__(self, template: str, x: int, z: int, rotation: str = "none", mode: str = "building", ground: int = 0,
                 blend: int | None = None, max_slope: int | None = None, fill: str | None = None, home: str | None = None):
        self.template, self.x, self.z, self.rotation, self.mode, self.ground = template, x, z, rotation, mode, ground
        self.blend, self.max_slope, self.fill = blend, max_slope, fill
        self.home = home  # another structure whose template folder holds this part (shared, not written twice)

    def json(self, structure: str) -> dict:
        d = {"template": f"avatarbending:{self.home or structure}/{self.template}", "x": self.x, "z": self.z, "rotation": self.rotation,
             "mode": self.mode, "ground": self.ground}
        if self.mode == "building":
            d["blend"] = 6 if self.blend is None else self.blend
            d["max_slope"] = 6 if self.max_slope is None else self.max_slope
        if self.mode == "natural":
            d["fill"] = self.fill or "minecraft:blackstone"
        if self.mode == "mound":
            d["fill"] = self.fill or "minecraft:sand"
            d["blend"] = 16 if self.blend is None else self.blend
        if self.mode == "sea":
            d["fill"] = self.fill or "minecraft:stone"
        return d

    def layout_xz(self, t: Template, lx: int, lz: int) -> tuple[int, int]:
        dx, dz = rot_offset(lx - t.size[0] // 2, lz - t.size[2] // 2, ROTATIONS[self.rotation])
        return self.x + dx, self.z + dz

    def pad(self, t: Template) -> set[tuple[int, int]]:
        """The layout columns where the template has a block at its ground layer."""
        return {self.layout_xz(t, x, z) for (x, y, z), (s, _n) in t.blocks.items() if y == self.ground and s != AIR}

    def columns(self, t: Template) -> set[tuple[int, int]]:
        return {self.layout_xz(t, x, z) for (x, y, z), (s, _n) in t.blocks.items() if s != AIR}


MODES = ("building", "ground", "natural", "sea", "seabed", "mound")
RIGID = ("natural", "sea", "seabed", "mound")  # placed whole (a mound bends only its skin into the ground round it)


def check_layout(name: str, parts: list[Part], templates: dict[str, Template]):
    """The rules of the parts structure: pads do not overlap, ground parts stay off the pads and hold no water, lava or
    entities (every rigid part may hold entities: they land where the template puts them), rigid parts keep off the
    pads and each other, a sea part is the only part of its structure."""
    owner: dict = {}
    for p in parts:
        if p.mode not in MODES:
            raise SystemExit(f"{name}/{p.template}: unknown mode {p.mode}")
        if p.mode == "sea" and len(parts) > 1:
            raise SystemExit(f"{name}: a sea part must be the structure's only part")
    for p in parts:
        t = templates[p.template]
        if p.mode == "ground" and t.entities:
            raise SystemExit(f"{name}/{p.template}: entities in a {p.mode} part")
        if p.mode == "ground":
            bad = {s for (s, _n) in t.blocks.values() if _name(s) in ("minecraft:water", "minecraft:lava", "avatarbending:spirit_water")}
            if bad:
                raise SystemExit(f"{name}/{p.template}: {bad} in a ground part")
        if p.mode == "building":
            for c in p.pad(t):
                if c in owner:
                    raise SystemExit(f"{name}: the pads of {p.template} and {owner[c]} overlap at {c}")
                owner[c] = p.template
    for p in parts:
        if p.mode == "ground":
            hit = p.columns(templates[p.template]) & set(owner)
            if hit:
                raise SystemExit(f"{name}/{p.template}: ground part on the pad of {owner[next(iter(hit))]} at {sorted(hit)[:5]}")
    rigid_cols: dict = {}
    for p in parts:
        if p.mode in RIGID:
            cols = p.columns(templates[p.template])
            hit = cols & (set(owner) | set(rigid_cols))
            if hit:
                c = next(iter(hit))
                raise SystemExit(f"{name}/{p.template}: rigid part over {owner.get(c) or rigid_cols.get(c)} at {sorted(hit)[:5]}")
            for c in cols:
                rigid_cols[c] = p.template


def structure_json(name: str, parts: list[Part], max_slope: int, spawn_overrides: dict, biomes: str | None = None) -> dict:
    return {
        "type": "avatarbending:parts",
        "biomes": biomes or f"#avatarbending:has_structure/{name}",
        "step": "surface_structures",
        "terrain_adaptation": "none",
        "spawn_overrides": spawn_overrides,
        "max_slope": max_slope,
        "parts": [p.json(name) for p in parts],
    }


def disc(r: float):
    """The (dx, dz) offsets of a disc of radius r around a block."""
    n = int(math.ceil(r))
    return [(dx, dz) for dx in range(-n, n + 1) for dz in range(-n, n + 1) if math.hypot(dx, dz) <= r]


# =============================================================================================== northern water tribe

PI, BI, SNOW, ICE = "minecraft:packed_ice", "minecraft:blue_ice", "minecraft:snow_block", "minecraft:ice"
QZ, SQZ, CQZ, QBR = "minecraft:quartz_block", "minecraft:smooth_quartz", "minecraft:chiseled_quartz_block", "minecraft:quartz_bricks"
QPIL = "minecraft:quartz_pillar[axis=y]"
LB_PANE = "minecraft:light_blue_stained_glass_pane"
SEA = "minecraft:sea_lantern"
BONE = "minecraft:bone_block[axis=y]"
DIRS = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}


def rect_faces(x0, z0, x1, z1):
    """The four faces of a rectangle: (outward normal, left direction seen from outside, columns from left to right)."""
    return [
        ((0, 1), "west", [(x, z1) for x in range(x0, x1 + 1)]),
        ((0, -1), "east", [(x, z0) for x in range(x1, x0 - 1, -1)]),
        ((1, 0), "south", [(x1, z) for z in range(z1, z0 - 1, -1)]),
        ((-1, 0), "north", [(x0, z) for z in range(z0, z1 + 1)]),
    ]


def wave(i: int, row: int) -> bool:
    """A running wave of blue ice in a two-row frieze (row 1 is the upper row): up for two, across, down for two."""
    k = i % 6
    return k in (2, 3, 4, 5) if row else k in (5, 0, 1, 2)


def crescent(r_out: float, r_in: float, shift: tuple[float, float]):
    """Cells (a, b) of a crescent moon: a disc of radius r_out minus a disc of radius r_in moved by shift."""
    n = int(math.ceil(r_out))
    out = []
    for a in range(-n, n + 1):
        for b in range(-n, n + 1):
            if math.hypot(a, b) <= r_out and math.hypot(a - shift[0], b - shift[1]) > r_in:
                out.append((a, b))
    return out


def palace_tier(t: Template, x0, z0, x1, z1, y0, y1, step: int, windows: str, frieze2: bool, atrium: bool, door=None,
                proud: bool = True):
    """One tier of the ice palace: packed ice walls on a blue ice base course, quartz pilasters standing out from the
    wall every `step` blocks and carrying a quartz cornice, a wave frieze, windows in the bays, a battlement with ice
    pinnacles on the corners, and a roof that is open in the middle (the atrium) unless `atrium` is False."""
    t.fill(x0 + 1, y0, z0 + 1, x1 - 1, y1, z1 - 1, AIR)
    frieze = (y1 - 1, y1) if frieze2 else (y1,)
    for normal, left, cols in rect_faces(x0, z0, x1, z1):
        right = OPPOSITE[left]
        nx, nz = normal
        last = len(cols) - 1
        for i, (x, z) in enumerate(cols):
            pil = i % step == 0
            b = i % step
            for y in range(y0, y1 + 1):
                if y == y0:
                    s = BI
                elif y in frieze:
                    s = BI if (wave(i, frieze.index(y)) if frieze2 else i % 2 == 1) else SQZ
                elif pil:
                    s = QPIL
                else:
                    s = PI
                t.set(x, y, z, s)
            if door and door(x, z):
                continue
            if pil and proud:  # the pilaster standing out from the wall
                t.set(x + nx, y0, z + nz, SQZ)
                t.fill(x + nx, y0 + 1, z + nz, x + nx, y1 - 1, z + nz, QPIL)
                t.set(x + nx, y1, z + nz, CQZ)
                continue
            if pil:
                continue
            mid = step // 2
            if windows == "arched" and 2 <= b <= step - 2:  # 3 wide, arched, with a sill
                for y in range(y0 + 2, y0 + 5):
                    t.set(x, y, z, LB_PANE)
                t.set(x, y0 + 5, z, stairs("quartz", left, "top") if b == mid - 1 else stairs("quartz", right, "top") if b == mid + 1 else LB_PANE)
                if b == mid:
                    t.set(x, y0 + 6, z, CQZ)
                t.set(x + nx, y0 + 1, z + nz, slab("smooth_quartz", "top"))
            elif windows == "tall" and b == mid:
                t.fill(x, y0 + 1, z, x, y1 - 2, z, LB_PANE)
                t.set(x, y1 - 1, z, CQZ)
            elif windows == "small" and b == mid:
                t.fill(x, y0 + 1, z, x, y1 - 1, z, LB_PANE)
            elif windows == "wide" and 1 <= b <= step - 1 and abs(b - mid) <= 1:
                t.set(x, y0 + 1, z, LB_PANE)
                t.set(x, y0 + 2, z, stairs("quartz", left, "top") if b == mid - 1 else stairs("quartz", right, "top") if b == mid + 1 else LB_PANE)
    # corner piers
    for (cx_, cz_) in ((x0 - 1, z0 - 1), (x1 + 1, z0 - 1), (x0 - 1, z1 + 1), (x1 + 1, z1 + 1)):
        t.set(cx_, y0, cz_, SQZ)
        t.fill(cx_, y0 + 1, cz_, cx_, y1, cz_, QPIL)
    # the cornice (one block out, on the pilasters), the roof, the battlement and the pinnacles
    ry = y1 + 1
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            ring = x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1)
            if ring:
                if x in (x0 - 1, x1 + 1) and z in (z0 - 1, z1 + 1):
                    t.set(x, ry, z, CQZ)
                    t.set(x, ry + 1, z, CQZ)
                    t.set(x, ry + 2, z, QPIL)
                    t.set(x, ry + 3, z, "minecraft:end_rod[facing=up]")
                    continue
                face = "south" if z == z0 - 1 else "north" if z == z1 + 1 else "east" if x == x0 - 1 else "west"
                t.set(x, ry, z, stairs("quartz", face, "top"))
                i = (x - x0) if z in (z0 - 1, z1 + 1) else (z - z0)
                t.set(x, ry + 1, z, CQZ if i % step == 0 else slab("quartz"))
            elif not atrium or not (x0 + 3 <= x <= x1 - 3 and z0 + 3 <= z <= z1 - 3):
                t.set(x, ry, z, SNOW if (x in (x0, x1) or z in (z0, z1)) else QBR)
                if x in (x0, x1) or z in (z0, z1):
                    t.set(x, ry + 1, z, "minecraft:snow[layers=2]")
    if atrium:  # sea lanterns round the rim of the opening, shining down into the atrium
        for x in range(x0 + 2, x1 - 1):
            for z in range(z0 + 2, z1 - 1):
                on_rim = x in (x0 + 2, x1 - 2) or z in (z0 + 2, z1 - 2)
                if on_rim and ((x - x0) % 4 == 0 if z in (z0 + 2, z1 - 2) else (z - z0) % 4 == 0):
                    t.set(x, ry, z, SEA)


def nwt_palace() -> Template:
    g = 1
    P = g + 4  # the terrace floor layer (people stand at P + 1)
    W, D = 45, 39
    t = Template(W, P + 44, D)
    cx, cz = 22, 14  # the tower's axis (and the oasis)

    # ---------------------------------------------------------------- the platform, with chamfered back corners
    X0, X1, Z0, Z1 = 2, 42, 0, 31

    def plat(x, z):
        return X0 <= x <= X1 and Z0 <= z <= Z1 and (z - Z0) + min(x - X0, X1 - x) >= 4

    def edge(x, z):
        return plat(x, z) and not all(plat(x + dx, z + dz) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))

    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            if not plat(x, z):
                continue
            if edge(x, z):
                t.set(x, g - 1, z, PI)
                t.set(x, g, z, BI)
                k = (x - 2) % 4 if z in (Z0, Z1) else (z - 3) % 4 if x in (X0, X1) else 0
                if k == 0:  # pilaster
                    t.fill(x, g + 1, z, x, P - 1, z, QPIL)
                else:  # a blind arch over a panel of packed ice
                    t.fill(x, g + 1, z, x, P - 2, z, PI)
                    left = {(0, 1): "west", (0, -1): "east", (1, 0): "south", (-1, 0): "north"}
                    nrm = (0, 1) if z == Z1 else (0, -1) if z == Z0 else (1, 0) if x == X1 else (-1, 0)
                    lft = left.get(nrm, "west")
                    if nrm in ((0, -1), (1, 0)):
                        k = 4 - k
                    t.set(x, P - 1, z, stairs("quartz", lft, "top") if k == 1 else stairs("quartz", OPPOSITE[lft], "top") if k == 3 else QBR)
                t.set(x, P, z, SQZ)
            else:
                t.fill(x, g, z, x, P - 1, z, SNOW)
                t.set(x, P, z, QBR)
    # the terrace floor: a border of smooth quartz, a blue walk from the stairs to the door
    for x in range(X0 + 1, X1):
        for z in range(Z0 + 1, Z1):
            if plat(x, z) and not edge(x, z) and (edge(x - 1, z) or edge(x + 1, z) or edge(x, z - 1) or edge(x, z + 1)):
                t.set(x, P, z, SQZ)
    for z in range(27, Z1 + 1):
        for x in range(19, 26):
            t.set(x, P, z, BI if x in (19, 25) else PI)
    # the parapet on the platform's edge: posts over the pilasters, slabs between, open at the stairs
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            if not edge(x, z) or (z == Z1 and 15 <= x <= 29):
                continue
            k = (x - 2) % 4 if z in (Z0, Z1) else (z - 3) % 4 if x in (X0, X1) else 1
            t.set(x, P + 1, z, CQZ if k == 0 else slab("smooth_quartz"))

    # ---------------------------------------------------------------- the broad staircase, pools and waterfalls
    for i, z in enumerate(range(32, 36)):
        y = P - i
        for x in range(16, 29):
            t.fill(x, g, z, x, y - 1, z, QBR)
            t.set(x, y, z, stairs("quartz", "north"))
        for x in (15, 29):  # the stair cheeks with a sloping coping
            t.fill(x, g, z, x, y, z, QBR if i % 2 else PI)
            t.set(x, y + 1, z, stairs("smooth_quartz", "north"))
    for x in (15, 29):
        t.set(x, P + 1, Z1, CQZ)
        t.set(x, P + 2, Z1, SOUL_LANTERN)
    for z in range(36, 39):  # the landing at the foot
        for x in range(14, 31):
            t.set(x, g, z, BI if (z == 37 and x % 2 == 0) else QBR)
    for z in range(32, 36):
        t.set(14, g, z, QBR)
        t.set(30, g, z, QBR)
    # totems at the foot of the stairs
    for x in (15, 29):
        for k, s in enumerate((CQZ, BI, PI, CQZ, BI, QPIL, SQZ, SOUL_LANTERN)):
            t.set(x, g + 1 + k, 36, s)
        for side in (-1, 1):
            t.set(x + side, g + 6, 36, stairs("quartz", "east" if side < 0 else "west", "top"))
    # the pools under the waterfalls, the waterfalls out of the platform
    for (a0, a1, fall) in ((3, 13, 8), (31, 41, 36)):
        for x in range(a0, a1 + 1):
            for z in range(32, 37):
                rim = x in (a0, a1) or z == 36
                t.set(x, g - 1, z, PI if rim else BI)
                t.set(x, g, z, PI if rim else "minecraft:water")
                if rim:
                    t.set(x, g + 1, z, CQZ if (x in (a0, a1) and z == 36) else slab("smooth_quartz"))
        t.set(a0, g + 2, 36, SOUL_LANTERN)
        t.set(a1, g + 2, 36, SOUL_LANTERN)
        for x in range(fall - 1, fall + 2):
            t.set(x, P - 1, Z1, "minecraft:water")
            for y in range(g + 1, P):
                t.set(x, y, Z1 + 1, FALLING_WATER)
            t.set(x, P, Z1 + 1, stairs("smooth_quartz", "north", "top"))
            t.set(x, P - 2, Z1, BI)
        for x in (fall - 2, fall + 2):
            t.fill(x, g + 1, Z1, x, P - 1, Z1, CQZ)

    # ---------------------------------------------------------------- the tower: five stepped tiers round an atrium
    tiers = [  # (x0, z0, x1, z1), y0, y1, pilaster step, windows, two-row frieze
        ((10, 2, 34, 26), P + 1, P + 9, 6, "arched", True),
        ((12, 4, 32, 24), P + 11, P + 15, 4, "tall", False),
        ((14, 6, 30, 22), P + 17, P + 20, 4, "small", False),
        ((16, 8, 28, 20), P + 22, P + 25, 6, "wide", False),
        ((18, 10, 26, 18), P + 27, P + 29, 4, "small", False),
    ]
    door_cols = {(x, 26) for x in range(19, 26)}
    for n, ((x0, z0, x1, z1), y0, y1, step, win, f2) in enumerate(tiers):
        palace_tier(t, x0, z0, x1, z1, y0, y1, step, win, f2, atrium=n < len(tiers) - 1,
                    door=(lambda x, z: (x, z) in door_cols) if n == 0 else None, proud=n < 2)

    # ---------------------------------------------------------------- the main portal
    z1 = 26
    for x in range(19, 26):
        for y in range(P + 1, P + 8):
            t.set(x, y, z1, PI)
    t.fill(20, P + 1, z1, 24, P + 5, z1, AIR)
    t.set(20, P + 6, z1, stairs("quartz", "west", "top"))
    t.set(24, P + 6, z1, stairs("quartz", "east", "top"))
    t.fill(21, P + 6, z1, 23, P + 6, z1, AIR)
    t.set(21, P + 7, z1, stairs("quartz", "west", "top"))
    t.set(23, P + 7, z1, stairs("quartz", "east", "top"))
    t.set(22, P + 7, z1, AIR)
    t.set(22, P + 8, z1, CQZ)
    for x in (19, 25):  # jambs
        t.fill(x, P + 1, z1, x, P + 7, z1, QPIL)
    for x in (18, 26):  # columns in front of the portal
        t.set(x, P + 1, z1 + 1, SQZ)
        t.fill(x, P + 2, z1 + 1, x, P + 8, z1 + 1, QPIL)
        t.set(x, P + 9, z1 + 1, CQZ)
    # a stepped pediment over the portal with the full moon in it
    for k in range(4):
        for x in range(18 + k, 27 - k):
            edge = x in (18 + k, 26 - k)
            if k == 0:
                t.set(x, P + 10, z1 + 1, CQZ if edge else stairs("quartz", "north", "top"))
                continue
            t.set(x, P + 10 + k, z1 + 1, (stairs("quartz", "east", "bottom") if x == 18 + k else stairs("quartz", "west", "bottom"))
                  if edge else (BI if k < 3 else QZ))
            t.set(x, P + 10 + k, z1, QZ)
    t.set(cx, P + 11, z1 + 1, SEA)
    t.set(cx, P + 12, z1 + 1, SEA)
    t.set(cx, P + 14, z1 + 1, "minecraft:end_rod[facing=up]")

    # ---------------------------------------------------------------- the wings: colonnades on both sides of the tower
    for side in (-1, 1):
        xo = cx + side * 19  # the outer column line (x 3 or 41)
        xi = cx + side * 13  # next to the tower's pilasters (x 9 or 35)
        xs = range(min(xo, xi), max(xo, xi) + 1)
        inward = "east" if side < 0 else "west"
        for z in range(6, 27):
            for x in xs:
                t.set(x, P + 6, z, SNOW)
            t.set(xo, P + 5, z, BI if z % 2 else SQZ)
            t.set(xo - side, P + 6, z, stairs("quartz", inward, "top"))
            col = (z - 6) % 4 == 0 or z == 26
            if col:
                t.set(xo, P + 1, z, SQZ)
                t.fill(xo, P + 2, z, xo, P + 4, z, QPIL)
                t.set(xo, P + 5, z, CQZ)
            t.set(xo, P + 7, z, CQZ if col else slab("quartz"))
        for x in xs:
            for z in (5, 27):
                t.set(x, P + 6, z, stairs("quartz", "south" if z == 5 else "north", "top"))
            t.set(x, P + 5, 26, BI if x % 2 else SQZ)
            t.set(x, P + 7, 26, CQZ if (x - xo) % 3 == 0 else slab("quartz"))
            if (x - xo) % 3 == 0:
                t.set(x, P + 1, 26, SQZ)
                t.fill(x, P + 2, 26, x, P + 4, 26, QPIL)
                t.set(x, P + 5, 26, CQZ)
        t.set(xo, P + 8, 26, SOUL_LANTERN)
        t.set(xo, P + 8, 6, SOUL_LANTERN)
        # whalebone tusks before the wing, curving together into a pointed arch
        mid = (xo + xi) // 2
        for k, (dx, dy) in enumerate(((3, 1), (3, 2), (3, 3), (3, 4), (2, 5), (2, 6), (1, 7))):
            t.set(mid - dx, P + dy, 28, BONE)
            t.set(mid + dx, P + dy, 28, BONE)
        t.set(mid, P + 8, 28, BONE)
        t.set(mid, P + 7, 28, AIR)

    # ---------------------------------------------------------------- the moon emblem on top
    top_y = tiers[-1][2] + 1  # the top roof layer
    my = top_y + 7
    t.fill(19, top_y + 1, 12, 25, top_y + 1, 16, SQZ)
    for x in (19, 25):
        for z in (12, 16):
            t.set(x, top_y + 2, z, CQZ)
            t.set(x, top_y + 3, z, SOUL_LANTERN)
    for (a, b) in disc(5.4):
        x, y = cx + a, my + b
        d = math.hypot(a, b)
        for z in (13, 14, 15):
            if d > 4.4:
                t.set(x, y, z, CQZ if z == 14 else QZ)
            else:
                t.set(x, y, z, BI if z != 14 else QZ)
    for (a, b) in crescent(3.7, 2.9, (1.7, 1.0)):
        for z in (13, 15):
            t.set(cx + a, my + b, z, SEA)
    for z in (13, 15):  # waves under the moon
        for a in range(-3, 4):
            t.set(cx + a, my - 3 - (1 if a % 3 == 0 else 0), z, PI)
    t.set(cx, my + 6, 14, "minecraft:end_rod[facing=up]")

    # ---------------------------------------------------------------- inside: the hall over the oasis (decision 118)
    # the spirit oasis lies deep under the hall now: in the middle of the floor a round window of moon ice looks down on
    # it, and the way down starts in the shrine by the west wall (nwt_oasis_way)
    x0, z0, x1, z1 = tiers[0][0]
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            d = math.hypot(x - cx, z - cz)
            s = QBR
            if d <= OASIS_WINDOW:
                s = MOON_ICE
            elif d <= OASIS_WINDOW + 1.0 or 7.3 < d <= 8.3:
                s = BI
            elif d > 8.3 and (abs(x - cx) == abs(z - cz)):
                s = PI
            t.set(x, P, z, s)
    for z in range(22, z1):
        for x in (21, 22, 23):
            t.set(x, P + 1, z, "minecraft:light_blue_carpet" if x == 22 else "minecraft:white_carpet")
    for (lx, lz) in ((-6, -6), (6, -6), (-6, 6), (6, 6)):  # lamps round the window
        t.set(cx + lx, P + 1, cz + lz, SQZ)
        t.set(cx + lx, P + 2, cz + lz, SEA)
    # columns round the oasis with soul lanterns on top
    for (px, pz) in ((cx - 9, cz - 9), (cx + 9, cz - 9), (cx - 9, cz + 9), (cx + 9, cz + 9)):
        t.set(px, P + 1, pz, SQZ)
        t.fill(px, P + 2, pz, px, P + 6, pz, QPIL)
        t.set(px, P + 7, pz, CQZ)
        t.set(px, P + 8, pz, SOUL_LANTERN)
    # a dais with the chief's seat at the back of the hall
    for x in range(18, 27):
        for z in (3, 4):
            t.set(x, P + 1, z, slab("smooth_quartz") if z == 4 or x in (18, 26) else SQZ)
    t.set(cx, P + 2, 3, stairs("quartz", "north"))
    t.set(cx - 1, P + 2, 3, stairs("quartz", "east"))
    t.set(cx + 1, P + 2, 3, stairs("quartz", "west"))
    t.fill(cx, P + 3, 3, cx, P + 4, 3, BI)
    t.set(cx, P + 5, 3, CQZ)
    for x in (19, 25):
        t.set(x, P + 2, 3, SOUL_LANTERN)
    for (lx, lz) in ((x0 + 2, cz - 6), (x0 + 2, cz + 6), (x1 - 2, cz - 6), (x1 - 2, cz + 6), (cx - 6, z0 + 2), (cx + 6, z0 + 2)):
        t.set(lx, P + 9, lz, SOUL_HANGING)
    # blue banners between the windows
    for z in (8, 20):
        t.set(x0 + 1, P + 6, z, "minecraft:light_blue_wall_banner[facing=east]")
        t.set(x1 - 1, P + 6, z, "minecraft:light_blue_wall_banner[facing=west]")
    for x in (16, 28):
        t.set(x, P + 6, z0 + 1, "minecraft:light_blue_wall_banner[facing=south]")
    # the moon hanging over the pond on a beam of end rods from the top of the atrium
    top_in = tiers[-1][2]
    moon_y = P + 19
    for y in range(moon_y + 2, top_in + 1):
        t.set(cx, y, cz, "minecraft:end_rod[facing=down]")
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if abs(dx) + abs(dy) + abs(dz) <= 2:
                    t.set(cx + dx, moon_y + dy, cz + dz, SEA)
    t.set(cx, top_in + 1, cz, SEA)
    # two benders by the door
    t.entity(18.5, P + 1, 24.5, npc("water_tribe_bender"))
    t.entity(26.5, P + 1, 24.5, npc("water_tribe_bender"))
    # everything so far moves up OASIS_DEPTH layers, and the oasis is dug in under it
    deep = Template(W, t.size[1] + OASIS_DEPTH, D)
    for (x, y, z), b in t.blocks.items():
        deep.blocks[(x, y + OASIS_DEPTH, z)] = b
    for (x, y, z), nbt in t.entities:
        deep.entities.append(((x, y + OASIS_DEPTH, z), nbt))
    nwt_oasis_way(deep, P + OASIS_DEPTH, cx, cz)
    return deep


# The way down to the spirit oasis (decision 118). The palace template is OASIS_DEPTH layers deeper than it used to be
# (its ground layer is PALACE_GROUND): under the hall lies a domed cavern with the oasis, reached through a shrine by
# the hall's west wall. Its moon seal (oasis_seal, key in the middle of the bottom row) opens when the four moon dials
# beside it show the moon's waking from left to right (world.oasis.solution); behind it a stair leads down west under
# the wing, turns south, goes on down, and a level tunnel runs east into the cavern. The cavern, the tunnel and the
# shrine are wrapped in indestructible spirit oasis stone, so the only way in is through the seal.
OASIS_DEPTH = 12
PALACE_GROUND = 1 + OASIS_DEPTH
OASIS_WINDOW = 5.5
MOON_ICE = "avatarbending:moon_ice"
OASIS_STONE = "avatarbending:spirit_oasis_stone"
OASIS_SACRED = {OASIS_STONE, "avatarbending:spirit_oasis_grass", "avatarbending:spirit_water", MOON_ICE}
OASIS_DIAL_PHASES = {17: 5, 16: 0, 12: 7, 11: 2}  # the dials' faces as built (z: phase), not the answer


def nwt_oasis_way(t: Template, P: int, cx: int, cz: int) -> None:
    """The shrine, the tunnel and the oasis cavern, in the deepened palace template (P = the hall's floor layer)."""
    inner: dict[tuple[int, int, int], str] = {}

    def keep(x, y, z, state=AIR):
        inner[(x, y, z)] = state

    def column(x, z, floor, state, height=3):
        keep(x, floor, z, state)
        for y in range(floor + 1, floor + 1 + height):
            keep(x, y, z)

    # ---- the shrine by the west wall: x 11..15, z 11..17, its face (x = 15) towards the hall's middle
    sx0, sx1, sz0, sz1 = 11, 15, 11, 17
    for x in range(sx0, sx1 + 1):
        for z in range(sz0, sz1 + 1):
            for y in range(P + 1, P + 6):
                t.set(x, y, z, OASIS_STONE)
            t.set(x, P + 6, z, OASIS_STONE)
    for z in range(sz0, sz1 + 1):  # a cornice of quartz stairs round the roof, a crescent on top
        t.set(sx1 + 1, P + 6, z, stairs("quartz", "west", "top"))
    for x in range(sx0, sx1 + 1):
        t.set(x, P + 6, sz0 - 1, stairs("quartz", "south", "top"))
        t.set(x, P + 6, sz1 + 1, stairs("quartz", "north", "top"))
    for (a, b) in crescent(2.6, 2.0, (1.1, 0.7)):
        t.set(sx0 + 2, P + 9 + b, cz + a, SEA)
    t.set(sx0 + 2, P + 7, cz, CQZ)
    # the seal: three wide, three high in the face; the four dials beside it at eye height
    for z in (13, 14, 15):
        for y in range(P + 1, P + 4):
            key = "true" if (z == 14 and y == P + 1) else "false"
            t.set(sx1, y, z, f"avatarbending:oasis_seal[facing=east,key={key},open=false]")
    for z, phase in OASIS_DIAL_PHASES.items():
        t.set(sx1, P + 2, z, f"avatarbending:moon_dial[facing=east,phase={phase}]")
    for z in (sz0, sz1):  # soul lanterns on the corners of the face
        t.set(sx1 + 1, P + 1, z, SQZ)
        t.set(sx1 + 1, P + 2, z, SOUL_LANTERN)
    # behind the seal: a landing, then the stair down west under the shrine's back and the hall's west wall
    for z in (13, 14, 15):
        keep(14, P, z, OASIS_STONE)
        for y in range(P + 1, P + 6):
            keep(14, y, z)
        for x in (12, 13):
            for y in range(P + 1, P + 6):
                keep(x, y, z)
    for x in range(13, 5, -1):  # x 13 .. 6: one step down per block (floor P-1 .. P-8)
        for z in (13, 14, 15):
            column(x, z, P - (14 - x), stairs("quartz", "east"), height=3 if x < 13 else 5)
    for x in (5, 4, 3):  # the corner landing
        for z in (13, 14, 15):
            column(x, z, P - 9, stairs("quartz", "east") if x == 5 else PI)
    # south under the wing, down to the cavern's floor
    floor_y = P - 14
    for z in range(16, 21):  # z 16 .. 20: floor P-10 .. P-14
        for x in (3, 4, 5):
            column(x, z, P - 10 - (z - 16), stairs("quartz", "north"))
    for z in (21, 22):
        for x in (3, 4, 5):
            column(x, z, floor_y, PI)
    # east, level, into the cavern
    for x in range(6, 18):
        for z in (20, 21, 22):
            column(x, z, floor_y, BI if z == 21 else PI)
    lanterns = [(9, P - 5 + 3, 14), (4, P - 9 + 3, 14), (4, P - 12 + 3, 18), (4, floor_y + 3, 21), (9, floor_y + 3, 21), (13, floor_y + 3, 21)]
    for x, y, z in lanterns:
        keep(x, y, z, SOUL_HANGING)

    # ---- the cavern: a dome over the oasis, its top flat under the window
    R = 9.5
    for (a, b) in disc(R):
        x, z = cx + a, cz + b
        d = math.hypot(a, b)
        if d <= OASIS_WINDOW:
            top = P - 1
        else:
            top = int(floor_y + 4 + (P - 1 - floor_y - 4) * math.sqrt(max(0.0, 1 - ((d - OASIS_WINDOW) / (R - OASIS_WINDOW)) ** 2)))
        for y in range(floor_y + 1, top + 1):
            keep(x, y, z)
        if d <= 3.6:  # the pond
            keep(x, floor_y - 1, z, OASIS_STONE)
            keep(x, floor_y, z, "avatarbending:spirit_water")
            keep(x, floor_y + 1, z, "avatarbending:spirit_water")
        elif d <= 6.3:  # the island's grass
            keep(x, floor_y, z, OASIS_STONE)
            keep(x, floor_y + 1, z, "avatarbending:spirit_oasis_grass")
        elif d <= 7.3:  # its rim
            keep(x, floor_y, z, OASIS_STONE)
            keep(x, floor_y + 1, z, OASIS_STONE)
        else:  # the walk round it
            keep(x, floor_y, z, BI if d <= 8.3 else (PI if abs(a) == abs(b) else QBR))
    for (fx, fz) in ((-5, 0), (5, 1), (0, -5), (1, 5), (-4, -3), (4, 3), (-3, 4), (3, -4), (-5, 2), (5, -2)):
        keep(cx + fx, floor_y + 2, cz + fz, "minecraft:lily_of_the_valley")
    for (lx, lz) in ((-6, -6), (6, -6), (-6, 6), (6, 6)):
        keep(cx + lx, floor_y + 1, cz + lz, OASIS_STONE)
        keep(cx + lx, floor_y + 2, cz + lz, SEA)
    for (lx, lz) in ((-7, 0), (7, 0), (0, -7), (0, 7)):  # soul lanterns hanging from the dome
        d = 7.0
        top = int(floor_y + 4 + (P - 1 - floor_y - 4) * math.sqrt(max(0.0, 1 - ((d - OASIS_WINDOW) / (R - OASIS_WINDOW)) ** 2)))
        keep(cx + lx, top, cz + lz, SOUL_HANGING)

    # ---- write it, then wrap everything in the indestructible shell
    for (x, y, z), state in inner.items():
        t.set(x, y, z, state)
    for (x, y, z) in list(inner):
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            n = (x + dx, y + dy, z + dz)
            if n in inner:
                continue
            have = t.get(*n)
            if have in OASIS_SACRED or (have or "").startswith(("avatarbending:oasis_seal", "avatarbending:moon_dial")):
                continue
            t.set(*n, OASIS_STONE)
    # Tui and La circle in the pond
    t.entity(cx - 1.0, floor_y + 1.4, cz + 0.5, fish(0, False))
    t.entity(cx + 2.0, floor_y + 1.4, cz + 0.5, fish(1, False))
    check_oasis(t, P, cx, cz, inner)


def check_oasis(t: Template, P: int, cx: int, cz: int, inner) -> None:
    """The way down works: walking from the hall in front of the seal (open) reaches the oasis island's grass; with the
    seal shut nothing in the hall reaches the tunnel; every cell of the way is wrapped in sacred blocks."""
    def passable(st, seal_open):
        if st is None:
            return False
        name = _name(st)
        if name == "avatarbending:oasis_seal":
            return seal_open
        return name in (AIR, "avatarbending:spirit_water", "minecraft:lily_of_the_valley", "minecraft:soul_lantern",
                        "minecraft:light_blue_carpet", "minecraft:white_carpet")

    def ground(st):
        return st is not None and not passable(st, True) or (st is not None and _name(st).endswith("_carpet"))

    def walk(start, seal_open):
        seen, todo = {start}, [start]
        while todo:
            x, y, z = todo.pop()
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                for dy in (0, 1, -1):
                    n = (x + dx, y + dy, z + dz)
                    if n in seen or not t.inside(*n):
                        continue
                    if not (passable(t.get(*n), seal_open) and passable(t.get(n[0], n[1] + 1, n[2]), seal_open)):
                        continue
                    if not ground(t.get(n[0], n[1] - 1, n[2])):
                        continue
                    if dy == 1 and not passable(t.get(x, y + 2, z), seal_open):
                        continue
                    seen.add(n)
                    todo.append(n)
        return seen

    start = (17, P + 1, 14)
    assert passable(t.get(*start), False), "the hall in front of the seal is not free"
    grass = {(x, y + 1, z) for (x, y, z), b in t.blocks.items() if _name(b[0]) == "avatarbending:spirit_oasis_grass"}
    reach = walk(start, True)
    assert grass & reach, "the oasis cannot be walked to from the hall through the open seal"
    shut = walk(start, False)
    assert not any(c in inner for c in shut), "with the seal shut the hall still leads into the tunnel"
    for (x, y, z) in inner:
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            n = (x + dx, y + dy, z + dz)
            st = t.get(*n)
            assert n in inner or (st is not None and (_name(st) in OASIS_SACRED or _name(st).startswith("avatarbending:oasis_seal")
                                                     or _name(st).startswith("avatarbending:moon_dial"))), f"the way down is open at {n}: {st}"
    print(f"palace: the oasis is {len(reach)} standing spots of walk from the hall, the way sealed")


def nwt_gate() -> Template:
    """The gatehouse: two towers and an arched passage, rigid so the arch stays true. Outside is +z."""
    g = 1
    t = Template(17, 18, 9)
    t.fill(0, g, 0, 16, g, 8, PI)
    for z in range(9):
        t.set(8, g, z, BI)
    # the gatehouse block
    for x in range(0, 17):
        tower = x <= 4 or x >= 12
        top = g + 14 if tower else g + 11
        z0, z1 = (1, 7) if tower else (2, 6)
        for z in range(z0, z1 + 1):
            for y in range(g + 1, top + 1):
                s = PI
                if y in (g + 1, g + 6) or (tower and y == g + 12):
                    s = BI
                if tower and x in (0, 4, 12, 16) and z in (1, 7):
                    s = SNOW if y % 2 else QZ
                t.set(x, y, z, s)
            # crenellations
            edge = z in (z0, z1) or x in (0, 16) or (tower and x in (4, 12))
            if edge and (x + z) % 2 == 0:
                t.set(x, top + 1, z, PI)
                t.set(x, top + 2, z, slab("smooth_quartz"))
    # the passage and its vault
    for z in range(0, 9):
        t.fill(6, g + 1, z, 10, g + 7, z, AIR)
        if 2 <= z <= 6:
            t.set(6, g + 7, z, stairs("quartz", "west", "top"))
            t.set(10, g + 7, z, stairs("quartz", "east", "top"))
            t.set(7, g + 8, z, stairs("quartz", "west", "top"))
            t.set(9, g + 8, z, stairs("quartz", "east", "top"))
            t.set(8, g + 8, z, AIR)
    for z in (1, 7):
        t.fill(5, g + 1, z, 5, g + 9, z, QPIL)
        t.fill(11, g + 1, z, 11, g + 9, z, QPIL)
    t.set(8, g + 7, 4, SOUL_HANGING)
    # the moon above the arch, outside and inside: a disc of sea lanterns in a quartz ring
    for z in (6, 2):
        for (a, b) in disc(1.9):
            t.set(8 + a, g + 11 + b, z, SEA if math.hypot(a, b) < 1.2 else QZ)
        t.set(8, g + 9, z, CQZ)
    for x in (2, 14):
        t.set(x, g + 15, 4, SOUL_LANTERN)
        for z in (0, 8):
            t.set(x, g + 1, z, CQZ)
            t.set(x, g + 2, z, SOUL_LANTERN)
    return t


def nwt_ring(R: int, gate_half: int) -> Template:
    """The town wall: a ring of packed ice with blue ice bands, a walkway, crenellations and round towers, every
    column following the hills (a ground part). Open where the gatehouse stands (south)."""
    g = 2
    S = 2 * R + 5
    c = S // 2
    t = Template(S, g + 14, S)
    tower_angles = [a for a in range(0, 360, 45) if a != 90]
    towers = [(c + (R - 0.5) * math.cos(math.radians(a)), c + (R - 0.5) * math.sin(math.radians(a))) for a in tower_angles]
    for x in range(S):
        for z in range(S):
            lx, lz = x - c, z - c
            if lz > 0 and abs(lx) <= gate_half:
                continue
            d = math.hypot(lx, lz)
            tw = min(math.hypot(x - tx, z - tz) for tx, tz in towers)
            in_wall = R - 1.5 <= d <= R + 0.5
            in_tower = tw <= 3.4
            if not (in_wall or in_tower):
                continue
            ang = math.degrees(math.atan2(lz, lx)) % 360
            top = g + 8 if not in_tower else g + 11
            for y in range(0, top + 1):
                s = PI
                if y in (g, g + 5) or (in_tower and y == g + 9):
                    s = BI
                if y == top:
                    s = SNOW
                t.set(x, y, z, s)
            if in_tower:
                if tw > 2.4 and (x + z) % 2 == 0:
                    t.set(x, top + 1, z, PI)
                    t.set(x, top + 2, z, slab("smooth_quartz"))
                if tw <= 0.5:
                    t.set(x, top + 1, z, SOUL_LANTERN)
            else:
                if d > R - 0.5 and int(ang * R * math.pi / 180) % 3 != 0:
                    t.set(x, top + 1, z, PI)
                    t.set(x, top + 2, z, slab("smooth_quartz"))
    return t


def ice_dome(big: bool) -> Template:
    """An ice house: a snow dome with a blue ice cap, an entrance tunnel to the south (+z), lanterns, a fur rack and a
    fur carpet at the door; inside furs, a bed (big house) or a barrel and a fishing hole (hut)."""
    r = 5 if big else 4
    S = 2 * r + 3
    c = S // 2
    Dz = c + r + 6
    t = Template(S, r + 4, Dz)
    # floor (the pad): the round floor, the tunnel and a doorstep
    for (a, b) in disc(r + 0.5):
        t.set(c + a, 0, c + b, SNOW if (a + b) % 3 else PI)
    for z in range(c + r - 1, c + r + 3):
        for x in range(c - 2, c + 3):
            t.set(x, 0, z, PI)
    for z in range(c + r + 3, c + r + 5):
        for x in range(c - 3, c + 4):
            t.set(x, 0, z, PI if abs(x - c) < 3 else SNOW)
    # the dome
    for x in range(S):
        for z in range(S):
            for y in range(1, r + 3):
                d = math.sqrt((x - c) ** 2 + (z - c) ** 2 + ((y - 1) * 1.15) ** 2)
                if d <= r + 0.5:
                    if d > r - 0.6:
                        s = SNOW
                        if y == 1:
                            s = PI
                        elif y == 3:
                            s = BI if (x + z) % 2 == 0 else PI
                        if y >= r:
                            s = BI
                        t.set(x, y, z, s)
                    else:
                        t.set(x, y, z, AIR)
    # windows of clear ice to the sides
    for x in (c - r, c + r):
        t.set(x, 2, c, ICE)
    # the entrance tunnel
    for z in range(c + r - 2, c + r + 3):
        for y in (1, 2):
            t.set(c - 1, y, z, SNOW if z % 2 else PI)
            t.set(c + 1, y, z, SNOW if z % 2 else PI)
            t.set(c, y, z, AIR)
        t.set(c - 1, 3, z, PI)
        t.set(c + 1, 3, z, PI)
        t.set(c, 3, z, BI)
    t.set(c, 4, c + r + 1, slab("smooth_quartz"))
    # at the door: lantern posts, a fur carpet, a rack of furs
    zd = c + r + 3
    for x in (c - 2, c + 2):
        t.set(x, 1, zd, "minecraft:spruce_fence")
        t.set(x, 2, zd, LANTERN)
    for x in (c - 1, c, c + 1):
        t.set(x, 1, zd, "minecraft:white_carpet" if x == c else "minecraft:light_gray_carpet")
        t.set(x, 1, zd + 1, "minecraft:brown_carpet" if x == c else "minecraft:white_carpet")
    if big:
        for x in (c + 3, c + 5):
            t.set(x, 1, zd - 1, "minecraft:spruce_fence")
            t.set(x, 2, zd - 1, "minecraft:spruce_fence")
        t.set(c + 4, 2, zd - 1, "minecraft:spruce_fence")
        t.set(c + 4, 3, zd - 1, "minecraft:brown_carpet")
        t.set(c + 3, 3, zd - 1, "minecraft:white_carpet")
        t.set(c + 5, 3, zd - 1, "minecraft:light_gray_carpet")
        t.set(c - 3, 1, zd, "minecraft:barrel[facing=up,open=false]")
    else:
        t.set(c - 3, 1, zd, "minecraft:barrel[facing=up,open=false]")
        t.set(c + 3, 1, zd - 1, "minecraft:spruce_fence")
        t.set(c + 3, 2, zd - 1, "minecraft:spruce_trapdoor[facing=south,half=bottom,open=false,powered=false,waterlogged=false]")
    # inside
    for (a, b) in disc(r - 2.2):
        t.set(c + a, 1, c + b, "minecraft:white_carpet" if (a * 3 + b) % 4 else "minecraft:light_gray_carpet")
    t.set(c, 1, c, "minecraft:brown_carpet")
    if big:
        t.set(c, 1, c - r + 1, "minecraft:light_blue_bed[facing=north,occupied=false,part=head]")
        t.set(c, 1, c - r + 2, "minecraft:light_blue_bed[facing=north,occupied=false,part=foot]")
        # decision 128: a chest of the household's things (the Potion of Peaceful is among them now and then)
        st, nbt = chest("chests/water_tribe_house", "east")
        t.set(c - 3, 1, c - 1, st, nbt)
        t.set(c + 3, 1, c - 1, LANTERN)
        t.set(c - 3, 1, c + 1, "minecraft:light_blue_carpet")
    else:
        t.set(c - 2, 0, c - 1, "minecraft:water")
        t.set(c - 2, 1, c - 1, AIR)
        t.set(c + 2, 1, c - 1, LANTERN)
    t.set(c, r + 1, c, SEA if big else BI)
    if big:
        t.entity(c + 2.5, 1, zd + 1.5, npc("water_tribe_bender"))
    return t


def nwt_canal(length: int, bridges: list[tuple[int, int]]) -> Template:
    """A level canal (east-west) with real water two deep, rims and curbs of ice and quartz, and arched ice bridges
    (north-south) at the given (x, width) spots. Ground layer 2 = the rim / water surface."""
    g = 2
    t = Template(length, g + 5, 9)
    for x in range(length):
        for z in range(1, 8):
            rim = z in (1, 7) or x in (0, length - 1)
            t.set(x, 0, z, PI if rim else BI)
            t.set(x, 1, z, PI if rim else "minecraft:water")
            t.set(x, g, z, PI if rim else "minecraft:water")
            if rim:
                t.set(x, g + 1, z, BI if x % 4 == 0 else slab("smooth_quartz"))
    for (bx, w) in bridges:
        for x in range(bx - 1, bx + w + 1):
            rail = x in (bx - 1, bx + w)
            for z in range(2, 7):
                t.set(x, g + 1, z, AIR)
            if not rail:
                t.set(x, g, 0, PI)
                t.set(x, g, 8, PI)
                t.set(x, g + 1, 0, stairs("quartz", "south"))
                t.set(x, g + 1, 8, stairs("quartz", "north"))
                t.set(x, g + 1, 1, QBR)
                t.set(x, g + 1, 7, QBR)
                t.set(x, g + 2, 1, stairs("quartz", "south"))
                t.set(x, g + 2, 7, stairs("quartz", "north"))
            else:
                t.set(x, g + 1, 1, QBR)
                t.set(x, g + 1, 7, QBR)
                t.set(x, g + 2, 1, CQZ)
                t.set(x, g + 2, 7, CQZ)
                t.set(x, g + 3, 1, SOUL_LANTERN)
                t.set(x, g + 3, 7, SOUL_LANTERN)
            t.set(x, g + 1, 2, stairs("quartz", "north", "top"))
            t.set(x, g + 1, 6, stairs("quartz", "south", "top"))
            for z in range(2, 7):
                t.set(x, g + 2, z, PI if not rail else SQZ)
                if rail and 2 <= z <= 6:
                    t.set(x, g + 3, z, slab("smooth_quartz"))
    return t


NWT_R = 46
# part position, big house (with a bender at the door) or hut; every door faces the town centre
NWT_HOUSES = [(-32, -12, True), (32, -12, True), (-33, 8, True), (33, 8, True),
              (-22, 26, False), (22, 26, False), (-11, 33, False), (11, 33, False)]


def northern_water_tribe():
    templates = {
        "palace": nwt_palace(),
        "gate": nwt_gate(),
        "wall": nwt_ring(NWT_R, 8),
        "ice_house": ice_dome(True),
        "ice_hut": ice_dome(False),
        "canal": nwt_canal(33, [(4, 3), (14, 5), (26, 3)]),
    }
    parts = [
        Part("palace", 0, -18, ground=PALACE_GROUND, blend=8, max_slope=10),
        Part("gate", 0, NWT_R - 1, ground=1, max_slope=6),
        Part("canal", 0, 14, ground=2, max_slope=7),
    ]
    for (x, z, big) in NWT_HOUSES:
        parts.append(Part("ice_house" if big else "ice_hut", x, z, door_rotation((0, 1), towards(x, z)), ground=0, max_slope=6))
    templates["streets"] = nwt_streets(parts, templates)
    parts.append(Part("wall", 0, 0, mode="ground", ground=2))
    parts.append(Part("streets", 0, 0, mode="ground", ground=0))
    return templates, parts, 14, {}


def nwt_streets(parts: list[Part], templates: dict[str, Template]) -> Template:
    """Paths of packed ice and snow, the plaza before the palace and lamp posts: a ground part over the whole town,
    kept off every building's pad."""
    S = 2 * (NWT_R - 2) + 1
    c = S // 2
    t = Template(S, 6, S)
    taken: set = set()
    for p in parts:
        taken |= p.pad(templates[p.template])
    rnd = random.Random(31)

    def pave(x, z, s=None):
        if (x, z) in taken or math.hypot(x, z) > NWT_R - 3:
            return
        if s is None:
            s = PI if rnd.random() < 0.88 else SNOW
        t.set(x + c, 0, z + c, s)

    def lamp(x, z):
        if any((x + dx, z + dz) in taken for dx in (-1, 0, 1) for dz in (-1, 0, 1)) or math.hypot(x, z) > NWT_R - 4:
            return
        t.set(x + c, 0, z + c, BI)
        t.set(x + c, 1, z + c, BONE)
        t.set(x + c, 2, z + c, BONE)
        t.set(x + c, 3, z + c, SOUL_LANTERN)

    def road(x0, z0, x1, z1, w):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                for k in range(-(w // 2), w // 2 + 1):
                    if x0 == x1:
                        pave(x + k, z)
                    else:
                        pave(x, z + k)

    # the avenue from the gate to the canal bridge
    road(0, 19, 0, NWT_R - 5, 5)
    # lanes round the canal to the plaza, and to every door
    for sx in (-1, 1):
        road(sx * 22, 3, sx * 22, 18, 3)
        road(sx * 22, 3, sx * 15, 3, 3)
        road(sx * 23, -12, sx * 23, 3, 3)
        road(sx * 25, 8, sx * 22, 8, 3)
        road(sx * 11, 19, sx * 11, 25, 3)
        road(sx * 11, 22, sx * 3, 22, 3)
    # the plaza before the palace: snow and packed ice with a ring and a crescent of blue ice
    for x in range(-14, 15):
        for z in range(2, 10):
            d = math.hypot(x, z - 6)
            s = None
            if 3.5 <= d <= 4.5:
                s = BI
            elif d < 3.5:
                s = SNOW
            elif abs(x) == 14 or z == 2:
                s = SNOW
            pave(x, z, s)
    for (a, b) in crescent(2.6, 2.1, (1.0, -0.6)):
        pave(a, 6 + b, BI)
    for z in range(21, NWT_R - 6, 6):
        lamp(-4, z)
        lamp(4, z)
    for (x, z) in ((-15, 1), (15, 1), (-15, 10), (15, 10), (-20, 1), (20, 1), (-24, 12), (24, 12), (-13, 26), (13, 26)):
        lamp(x, z)
    return t


# =============================================================================================== fire temple

RNB, NB, PB, PBB = "minecraft:red_nether_bricks", "minecraft:nether_bricks", "minecraft:polished_blackstone", "minecraft:polished_blackstone_bricks"
GOLD, OCHRE = "minecraft:gold_block", "minecraft:yellow_terracotta"
SUN_LENS = "avatarbending:sun_lens"
MAT = "avatarbending:meditation_mat"
VOLCANO_H, VOLCANO_SKIRT = 44, 10


def volcano() -> Template:
    """The volcano: a broad cone rising to a crater rim, a lava lake down in the crater, glowing cracks, lava running
    down three channels and smoke from signal fires hidden in the crater. A natural part: its layer VOLCANO_SKIRT is
    the ground layer, and the cone continues below it as a skirt, so that on a slope the flanks run down into the
    terrain. Only the shell is built; the game fills the gap under it down to the ground."""
    rnd = random.Random(14)
    H, K = VOLCANO_H, VOLCANO_SKIRT
    R0, RT = 27.0, 7.5  # radius at the ground and at the rim

    def radius(y, ang):  # y above the ground layer (negative in the skirt)
        f = min(1.0, y / H)
        base = RT + (R0 - RT) * (1 - f) ** 1.2 if f >= 0 else R0 + (R0 - RT) * 1.2 * (-y / H)
        return base * (1 + 0.07 * math.sin(5 * ang + 1.3) + 0.04 * math.sin(11 * ang + 0.4) + 0.03 * math.sin(17 * ang))

    def crater(y):  # the crater's inner radius at height y (0 below it)
        return 0.0 if y < H - 8 else 3.6 + (y - (H - 8)) * 0.4

    lava_y = H - 5
    S = 2 * int(radius(-K, 0) * 1.15) + 3
    c = S // 2
    t = Template(S, H + K + 2, S)
    rock = ["minecraft:basalt[axis=y]", "minecraft:blackstone", "minecraft:smooth_basalt", "minecraft:tuff", "minecraft:blackstone",
            "minecraft:blackstone"]
    for ly in range(H + K + 1):
        y = ly - K
        f = max(0.0, y / H)
        for x in range(S):
            for z in range(S):
                ang = math.atan2(z - c, x - c)
                r = radius(y, ang)
                d = math.hypot(x - c, z - c) + rnd.uniform(-0.6, 0.6)
                if d > r:
                    continue
                ci = crater(y)
                if d < ci:
                    if y <= lava_y:
                        t.set(x, ly, z, "minecraft:lava")
                    else:
                        t.set(x, ly, z, AIR)
                    continue
                if d < r - 4 and not (ci and d < ci + 2.5):
                    continue  # inside the shell: the game fills the gap under it down to the ground
                state = rnd.choice(rock)
                if y > 0 and rnd.random() < 0.04 + 0.22 * f:
                    state = "minecraft:magma_block"
                if ci and d < ci + 1.2 and y > lava_y - 2:
                    state = "minecraft:magma_block" if rnd.random() < 0.5 else "minecraft:basalt[axis=y]"
                t.set(x, ly, z, state)
    # glowing cracks and lava running down three channels from the rim
    for ang in (0.6, 2.4, 4.3):
        for step in range(0, 24):
            y = H - 3 - step
            r = radius(y, ang)
            x = int(round(c + math.cos(ang) * (r - 0.5)))
            z = int(round(c + math.sin(ang) * (r - 0.5)))
            t.set(x, y + K, z, "minecraft:magma_block")
            t.set(x, y + K + 1, z, "minecraft:lava" if step < 16 else "minecraft:magma_block")
            for side in (-1, 1):
                sx = int(round(x - math.sin(ang) * side))
                sz = int(round(z + math.cos(ang) * side))
                t.set(sx, y + K + 1, sz, "minecraft:polished_basalt[axis=y]")
    # smoke: signal fires hidden in the crater wall above the lava
    for ang in range(0, 360, 60):
        a = math.radians(ang)
        x = int(round(c + math.cos(a) * (crater(lava_y + 1) + 0.6)))
        z = int(round(c + math.sin(a) * (crater(lava_y + 1) + 0.6)))
        t.set(x, lava_y + K, z, "minecraft:hay_block[axis=y]")
        t.set(x, lava_y + K + 1, z, "minecraft:campfire[facing=north,lit=true,signal_fire=true,waterlogged=false]")
    return t


def pagoda_roof(t: Template, x0, z0, x1, z1, y, rings, keep: set):
    """A hipped roof of nether brick stairs: ring k one layer up and one block in, solid inside, upturned corners with
    gold tips on the lowest ring. `keep` holds (x, z) columns to leave open (the sun shaft)."""
    for k in range(rings):
        a0, b0, a1, b1 = x0 + k, z0 + k, x1 - k, z1 - k
        for x in range(a0, a1 + 1):
            for z in range(b0, b1 + 1):
                if (x, z) in keep:
                    continue
                if x in (a0, a1) or z in (b0, b1):
                    if x in (a0, a1) and z in (b0, b1):
                        t.set(x, y + k, z, NB)
                        continue
                    face = "south" if z == b0 else "north" if z == b1 else "east" if x == a0 else "west"
                    t.set(x, y + k, z, stairs("nether_brick", face))
                else:
                    t.set(x, y + k, z, NB)
    # upturned corners: the tip rises one block outwards with a gold point, a lantern hangs below
    for (cx_, cz_, fx, fz) in ((x0, z0, "east", "south"), (x1, z0, "west", "south"), (x0, z1, "east", "north"), (x1, z1, "west", "north")):
        t.set(cx_, y + 1, cz_, stairs("nether_brick", fx))
        t.set(cx_, y + 2, cz_, OCHRE)
        t.set(cx_, y - 1, cz_, HANGING_LANTERN)


ROKU_HALL = 7  # how much taller the temple with Roku's hall is


def fire_temple_building(roku: bool = False) -> Template:
    """The temple at the foot of the volcano, its door facing west (-x). Ground layer 1. With `roku`, the second tier
    is a full second floor (stairs up from the main room) holding Roku's statue, which looks east through a round
    window in the east wall, the side away from the volcano (see roku_hall)."""
    g = 1
    W, D = 38, 29
    t = Template(W, g + 31 + (ROKU_HALL if roku else 0), D)
    cx, cz = 19, 14
    shaft = {(cx + a, cz + b) for a in (-1, 0, 1) for b in (-1, 0, 1)}
    # ---- the stepped plinth (three steps) and a forecourt with a gateway on the west
    for k, h in enumerate((14, 13, 12)):
        for x in range(cx - h, cx + h + 1):
            for z in range(cz - h, cz + h + 1):
                edge = x in (cx - h, cx + h) or z in (cz - h, cz + h)
                corner = x in (cx - h, cx + h) and z in (cz - h, cz + h)
                t.set(x, g + k, z, "minecraft:chiseled_polished_blackstone" if corner else (PBB if edge or k < 2 else PB))
        if k == 0:
            for x in range(cx - h, cx + h + 1):
                for z in range(cz - h, cz + h + 1):
                    if x in (cx - h, cx + h) or z in (cz - h, cz + h):
                        t.set(x, g - 1, z, "minecraft:blackstone")
    for z in range(cz - 3, cz + 4):  # the steps up on the west side
        t.set(cx - 14, g + 1, z, stairs("polished_blackstone_brick", "east"))
        t.set(cx - 13, g + 2, z, stairs("polished_blackstone_brick", "east"))
    for x in range(0, cx - 14):  # the forecourt
        for z in range(cz - 5, cz + 6):
            t.set(x, g, z, PBB if (x + z) % 3 else "minecraft:cracked_polished_blackstone_bricks")
    # the gateway: two red pillars, a beam with a gold plaque, an upturned lintel
    gx = 2
    for z in (cz - 4, cz + 4):
        t.set(gx, g + 1, z, "minecraft:chiseled_polished_blackstone")
        t.fill(gx, g + 2, z, gx, g + 6, z, RNB)
        t.set(gx, g + 1 + 6, z, PB)
    t.fill(gx, g + 6, cz - 3, gx, g + 6, cz + 3, RNB)
    for z in range(cz - 1, cz + 2):
        t.set(gx, g + 6, z, GOLD)
    for z in range(cz - 6, cz + 7):
        t.set(gx, g + 8, z, NB if abs(z - cz) < 6 else stairs("nether_brick", "south" if z < cz else "north", "top"))
        t.set(gx, g + 7, z, NB if abs(z - cz) <= 4 else AIR)
    t.set(gx, g + 9, cz - 6, OCHRE)
    t.set(gx, g + 9, cz + 6, OCHRE)
    for z in (cz - 5, cz + 5):  # braziers on the forecourt
        t.set(gx + 3, g + 1, z, PB)
        t.set(gx + 3, g + 2, z, CAMPFIRE)
    fy = g + 2  # the floor layer of the temple
    # ---- railing round the top step, braziers on its corners
    h = 12
    for x in range(cx - h, cx + h + 1):
        for z in range(cz - h, cz + h + 1):
            if (x in (cx - h, cx + h) or z in (cz - h, cz + h)) and not (x == cx - h and abs(z - cz) <= 3):
                corner = x in (cx - h, cx + h) and z in (cz - h, cz + h)
                if corner:
                    t.set(x, fy + 1, z, PB)
                    t.set(x, fy + 2, z, CAMPFIRE)
                else:
                    t.set(x, fy + 1, z, "minecraft:nether_brick_fence")
    # ---- tier 1: the main room, walls from fy+1 to fy+7
    x0, z0, x1, z1 = cx - 10, cz - 10, cx + 10, cz + 10
    top = fy + 7
    for (normal, left, cols) in [((0, 1), None, [(x, z1) for x in range(x0, x1 + 1)]), ((0, -1), None, [(x, z0) for x in range(x0, x1 + 1)]),
                                 ((1, 0), None, [(x1, z) for z in range(z0, z1 + 1)]), ((-1, 0), None, [(x0, z) for z in range(z0, z1 + 1)])]:
        for i, (x, z) in enumerate(cols):
            pil = i % 5 == 0
            for y in range(fy + 1, top + 1):
                s = RNB
                if y == fy + 1:
                    s = PBB
                if pil:
                    s = "minecraft:polished_basalt[axis=y]" if y < top else PB
                if y == top and not pil:
                    s = OCHRE
                t.set(x, y, z, s)
            if not pil and i % 5 in (2, 3):
                t.set(x, fy + 4, z, "minecraft:red_stained_glass_pane")
                t.set(x, fy + 5, z, "minecraft:red_stained_glass_pane")
                t.set(x + normal[0], fy + 3, z + normal[1], stairs("polished_blackstone", OPPOSITE[DIRS[normal]], "top"))
    t.fill(x0 + 1, fy + 1, z0 + 1, x1 - 1, top, z1 - 1, AIR)
    # the doorway (west), framed in black with a gold lintel and a flame above
    t.fill(x0, fy + 1, cz - 1, x0, fy + 4, cz + 1, AIR)
    for z in (cz - 2, cz + 2):
        t.fill(x0, fy + 1, z, x0, fy + 5, z, PB)
    for z in range(cz - 2, cz + 3):
        t.set(x0, fy + 5, z, OCHRE)
    for (dz, dy, s) in ((-1, 6, GOLD), (0, 6, "minecraft:shroomlight"), (1, 6, GOLD), (0, 7, GOLD)):
        t.set(x0, fy + dy, cz + dz, s)
    for z in (cz - 4, cz + 4):  # banners beside the door
        t.set(x0 - 1, fy + 5, z, "minecraft:red_wall_banner[facing=west]")
    # ---- the main room: a sun of gold in the floor around the mat, braziers, the sun on the back wall, the chest
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            d = math.hypot(x - cx, z - cz)
            s = PB
            if 3.2 <= d <= 4.1:
                s = RNB
            elif 2 <= d <= 6.5 and (x == cx or z == cz or abs(x - cx) == abs(z - cz)):
                s = OCHRE
            elif d <= 2:
                s = "minecraft:gilded_blackstone"
            t.set(x, fy, z, s)
    for x in range(x0 + 1, cx - 2):
        for z in (cz - 1, cz, cz + 1):
            t.set(x, fy + 1, z, "minecraft:red_carpet")
    t.fill(cx - 1, fy + 1, cz - 1, cx + 1, fy + 1, cz + 1, MAT)
    for dx, dz in ((-4, -4), (4, -4), (-4, 4), (4, 4)):
        t.set(cx + dx, fy + 1, cz + dz, PB)
        t.set(cx + dx, fy + 2, cz + dz, CAMPFIRE)
    # the sun on the back (east) wall: a gold disc with a glowing core and rays
    for dz in range(-4, 5):
        for dy in range(-4, 5):
            d = math.hypot(dz, dy)
            y = fy + 4 + dy
            if y <= fy or y >= top:
                continue
            if d <= 1.5:
                t.set(x1 - 1, y, cz + dz, "minecraft:shroomlight" if d < 0.5 else GOLD)
            elif d <= 2.3:
                t.set(x1 - 1, y, cz + dz, GOLD)
            elif d <= 4.2 and (dz == 0 or dy == 0 or abs(dz) == abs(dy)):
                t.set(x1 - 1, y, cz + dz, OCHRE)
    state, nbt = chest("chests/fire_temple", "west")
    t.set(x1 - 1, fy + 1, z0 + 1, state, nbt)
    t.set(x1 - 1, fy + 1, z1 - 1, "minecraft:barrel[facing=up,open=false]")
    for x in (x0 + 4, x1 - 4):  # banners on the side walls
        t.set(x, fy + 6, z0 + 1, "minecraft:red_wall_banner[facing=south]")
        t.set(x, fy + 6, z1 - 1, "minecraft:red_wall_banner[facing=north]")
    # the ceiling: dark beams, lanterns, the gold frame round the nine sun lenses right above the mat
    cy = top + 1
    pagoda_roof(t, x0 - 3, z0 - 3, x1 + 3, z1 + 3, cy, 3, shaft)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, cy, z, PB)
    for k in (-5, 5):
        for i in range(-9, 10):
            t.set(cx + k, top, cz + i, NB)
            t.set(cx + i, top, cz + k, NB)
    for (lx, lz) in ((cx - 5, cz), (cx + 5, cz), (cx, cz - 5), (cx, cz + 5)):
        t.set(lx, top - 1, lz, HANGING_LANTERN)
    for a in range(-2, 3):
        for b in range(-2, 3):
            t.set(cx + a, cy, cz + b, GOLD if max(abs(a), abs(b)) == 2 else SUN_LENS)
    # ---- tier 2, roof 2, tier 3, roof 3 (with Roku's hall: the hall as wide as the main room, everything above it higher)
    if roku:
        e = ROKU_HALL
        tiers = [(x0, z0, x1, z1, cy + 3, cy + 6 + e), (cx - 4, cz - 4, cx + 4, cz + 4, cy + 10 + e, cy + 12 + e)]
        roofs = [(x0 - 2, z0 - 2, x1 + 2, z1 + 2, cy + 7 + e, 3), (cx - 6, cz - 6, cx + 6, cz + 6, cy + 13 + e, 3)]
    else:
        tiers = [(cx - 7, cz - 7, cx + 7, cz + 7, cy + 3, cy + 6), (cx - 4, cz - 4, cx + 4, cz + 4, cy + 10, cy + 12)]
        roofs = [(cx - 9, cz - 9, cx + 9, cz + 9, cy + 7, 3), (cx - 6, cz - 6, cx + 6, cz + 6, cy + 13, 3)]
    for n, ((a0, b0, a1, b1, y0, y1), (r0, s0, r1, s1, ry, rings)) in enumerate(zip(tiers, roofs)):
        if roku and n == 0:
            pagoda_roof(t, r0, s0, r1, s1, ry, rings, shaft)
            continue  # the hall's walls: roku_hall, after the shaft
        for x in range(a0, a1 + 1):
            for z in range(b0, b1 + 1):
                edge = x in (a0, a1) or z in (b0, b1)
                for y in range(y0, y1 + 1):
                    if not edge:
                        t.set(x, y, z, AIR)
                        continue
                    corner = x in (a0, a1) and z in (b0, b1)
                    s = RNB
                    if corner or (x - a0) % 4 == 0 and z in (b0, b1) or (z - b0) % 4 == 0 and x in (a0, a1):
                        s = "minecraft:polished_basalt[axis=y]"
                    if y == y1:
                        s = OCHRE if not corner else PB
                    t.set(x, y, z, s)
                    k = (x - a0) if z in (b0, b1) else (z - b0)
                    if not corner and k % 4 == 2 and y0 < y < y1:
                        t.set(x, y, z, "minecraft:red_stained_glass_pane")
        pagoda_roof(t, r0, s0, r1, s1, ry, rings, shaft)
    # ---- the sun shaft: lined with red nether bricks and gold bands, open from the lenses to the crown
    crown_y = roofs[-1][4] + roofs[-1][5]  # the layer just above the last roof
    for y in range(cy + 1, crown_y):
        for a in range(-2, 3):
            for b in range(-2, 3):
                if max(abs(a), abs(b)) == 2:
                    t.set(cx + a, y, cz + b, GOLD if (y - cy) % 4 == 0 else RNB)
                else:
                    t.set(cx + a, y, cz + b, AIR)
    # ---- the golden crown on the top: it hides the glass that closes the shaft
    gy = crown_y
    for a in range(-1, 2):
        for b in range(-1, 2):
            t.set(cx + a, gy, cz + b, "minecraft:orange_stained_glass")
    for a in range(-2, 3):
        for b in range(-2, 3):
            if max(abs(a), abs(b)) == 2:
                t.set(cx + a, gy, cz + b, GOLD)
                t.set(cx + a, gy + 1, cz + b, GOLD if (a + b) % 2 == 0 else OCHRE)
                t.set(cx + a, gy + 2, cz + b, GOLD)
                if abs(a) == 2 and abs(b) == 2 or a == 0 or b == 0:
                    t.set(cx + a, gy + 3, cz + b, GOLD)
                if abs(a) == 2 and abs(b) == 2:
                    t.set(cx + a, gy + 4, cz + b, "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]")
    for a in range(-3, 4):
        for b in range(-3, 4):
            if max(abs(a), abs(b)) == 3:
                face = "south" if b == -3 else "north" if b == 3 else "east" if a == -3 else "west"
                if abs(a) == 3 and abs(b) == 3:
                    t.set(cx + a, gy, cz + b, NB)
                else:
                    t.set(cx + a, gy, cz + b, stairs("nether_brick", face))
    if roku:
        roku_hall(t, x0, z0, x1, z1, fy, cy, cx, cz)
    return t


# Roku's hall (temple_roku): the statue block, the gem's row and the round window. The statue looks east (+x), at the
# window in the east wall: the side away from the volcano, so a low sun can reach it (decision in the report: the
# layout turned 180 degrees puts this window towards the real sunset).
ROKU_STATUE = (13, 16, 14)
ROKU_GEM_Y = ROKU_STATUE[1] + 4  # the gem sits about 4.2 above the statue block's bottom
ROKU_WINDOW = [(29, y, z) for y in (ROKU_GEM_Y - 1, ROKU_GEM_Y, ROKU_GEM_Y + 1) for z in (13, 14, 15)]


def roku_hall(t: Template, x0, z0, x1, z1, fy, cy, cx, cz):
    """The second floor of temple_roku: a red hall as wide as the main room on top of the first roof, the sun shaft
    passing through it as an open well behind a railing, a straight stair up from the main room along its north wall,
    and Roku's statue on a dais at the west end, looking east down the hall at a round window that lines up with the
    gem in its forehead (clear air from the window to the gem, over the well's railing)."""
    F = cy + 2  # the hall's floor: the top layer of the first roof (people stand at F + 1)
    y0, y1 = F + 1, cy + 6 + ROKU_HALL
    sx, sy, sz = ROKU_STATUE
    t.fill(x0 + 1, y0, z0 + 1, x1 - 1, y1, z1 - 1, AIR)
    # the walls: a black base course, red brick between basalt pilasters every 4, an ochre band on top, tall windows
    for (normal, cols) in (((0, -1), [(x, z0) for x in range(x0, x1 + 1)]), ((0, 1), [(x, z1) for x in range(x0, x1 + 1)]),
                           ((-1, 0), [(x0, z) for z in range(z0, z1 + 1)]), ((1, 0), [(x1, z) for z in range(z0, z1 + 1)])):
        for i, (x, z) in enumerate(cols):
            pil = i % 4 == 0
            corner = i in (0, len(cols) - 1)
            for y in range(y0, y1 + 1):
                s = "minecraft:polished_basalt[axis=y]" if pil else RNB
                if y == y0:
                    s = PBB
                if y == y1:
                    s = PB if corner else OCHRE
                t.set(x, y, z, s)
            gem_bay = normal == (1, 0) and abs(z - cz) <= 1
            if not pil and i % 4 == 2 and not gem_bay:
                for y in range(y0 + 2, y0 + 7):
                    t.set(x, y, z, "minecraft:red_stained_glass_pane")
                t.set(x + normal[0], y0 + 1, z + normal[1], stairs("polished_blackstone", OPPOSITE[DIRS[normal]], "top"))
    # the round window in line with the gem: open, framed in gold, a sill outside
    for p in ROKU_WINDOW:
        t.set(*p, AIR)
    for z in range(cz - 1, cz + 2):
        t.set(x1, ROKU_GEM_Y - 2, z, GOLD)
        t.set(x1, ROKU_GEM_Y + 2, z, GOLD)
        t.set(x1 + 1, ROKU_GEM_Y - 2, z, stairs("nether_brick", "west", "top"))
    for y in range(ROKU_GEM_Y - 1, ROKU_GEM_Y + 2):
        t.set(x1, y, cz - 2, GOLD)
        t.set(x1, y, cz + 2, GOLD)
    # the floor: black with a red border, gold-veined under the dais
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            if max(abs(x - cx), abs(z - cz)) <= 2:
                continue  # the shaft's lining and well
            border = x in (x0 + 1, x1 - 1) or z in (z0 + 1, z1 - 1)
            t.set(x, F, z, RNB if border else (PBB if (x + z) % 2 else PB))
    # the sun shaft crosses the hall as an open well: its lining stops at the floor, a railing round it
    for y in range(y0, y1 + 1):
        for a in range(-2, 3):
            for b in range(-2, 3):
                if max(abs(a), abs(b)) == 2:
                    t.set(cx + a, y, cz + b, "minecraft:nether_brick_fence" if y == y0 else AIR)
    # the stair from the main room up along the north wall, through the ceiling (rises east)
    for i in range(10):
        x, y = x0 + 3 + i, fy + 1 + i
        for z in (z0 + 1, z0 + 2):
            for yy in range(fy + 1, y):
                t.set(x, yy, z, PBB)
            t.set(x, y, z, stairs("polished_blackstone_brick", "east"))
            for yy in range(y + 1, y + 4):
                if yy <= F:
                    t.set(x, yy, z, AIR)
    for z in (z0 + 1, z0 + 2):  # a railing round the stairwell in the hall
        t.set(x0 + 8, y0, z, "minecraft:nether_brick_fence")
    for x in range(x0 + 8, x0 + 12):
        t.set(x, y0, z0 + 3, "minecraft:nether_brick_fence")
    # Roku's dais: a 5 x 5 step of black stone with gold, red candles on its corners
    for a in range(-2, 3):
        for b in range(-2, 3):
            x, z = sx + a, sz + b
            if abs(a) == 2 and abs(b) == 2:
                t.set(x, sy - 2, z, PB)
            elif abs(a) == 2 or abs(b) == 2:
                face = "east" if a == -2 else "west" if a == 2 else "south" if b == -2 else "north"
                t.set(x, sy - 2, z, stairs("polished_blackstone", face))
            else:
                t.set(x, sy - 2, z, "minecraft:gilded_blackstone" if (a, b) != (0, 0) else PB)
    for (a, b) in ((-1, -1), (-1, 1), (1, -1), (1, 1)):
        t.set(sx + a, sy - 1, sz + b, "minecraft:red_candle[candles=3,lit=true,waterlogged=false]")
    statue(t, sx, sy, sz, "roku_temple", "east", height=6, across=0, along=0)
    # the sun on the wall behind him
    for dz in range(-4, 5):
        for dy in range(-3, 4):
            d = math.hypot(dz, dy)
            y = ROKU_GEM_Y + dy
            if d <= 1.5:
                t.set(x0 + 1, y, cz + dz, GOLD)
            elif d <= 3.6 and (dz == 0 or dy == 0 or abs(dz) == abs(dy)):
                t.set(x0 + 1, y, cz + dz, OCHRE)
    # braziers in the corners, lanterns from the ceiling, banners (all clear of the window-to-gem line)
    for (x, z) in ((x0 + 1, z1 - 1), (x1 - 1, z0 + 1), (x1 - 1, z1 - 1), (x0 + 1, z0 + 1)):
        t.set(x, y0, z, PB)
        t.set(x, y0 + 1, z, CAMPFIRE)
    for (x, z) in ((x0 + 4, z0 + 4), (x1 - 4, z0 + 4), (x0 + 4, z1 - 4), (x1 - 4, z1 - 4)):
        t.set(x, y1, z, HANGING_LANTERN)
    for x in (x0 + 6, x1 - 6):
        t.set(x, y0 + 7, z0 + 1, "minecraft:red_wall_banner[facing=south]")
        t.set(x, y0 + 7, z1 - 1, "minecraft:red_wall_banner[facing=north]")
    for z in range(cz - 1, cz + 2):  # a red runner from the well to the dais
        t.set(sx + 3, y0, z, "minecraft:red_carpet")
    for x in range(cx + 3, x1):
        t.set(x, y0, cz, "minecraft:red_carpet")


def check_roku(t: Template):
    """Roku's statue looks east at the round window, and the gem's row is clear air all the way to it."""
    sx, sy, sz = ROKU_STATUE
    assert t.get(sx, sy, sz) == "avatarbending:statue[facing=east]", t.get(sx, sy, sz)
    assert t.get(sx, sy - 1, sz).startswith("avatarbending:statue_pedestal[facing=east]")
    for p in ROKU_WINDOW:
        assert t.get(*p) == AIR, (p, t.get(*p))
    for x in range(sx + 1, ROKU_WINDOW[0][0] + 1):
        for y in (ROKU_GEM_Y - 1, ROKU_GEM_Y, ROKU_GEM_Y + 1):
            assert t.get(x, y, sz) == AIR, f"the window-to-gem line is blocked at {(x, y, sz)}: {t.get(x, y, sz)}"
    for x in range(ROKU_WINDOW[0][0] + 1, t.size[0]):
        for y in range(ROKU_GEM_Y - 1, ROKU_GEM_Y + 2):
            s = t.get(x, y, sz)
            assert s in (None, AIR), f"something outside the window at {(x, y, sz)}: {s}"


def fire_path() -> Template:
    """The black stone path from the temple's forecourt to the volcano, braziers on posts beside it (a ground part,
    running along x; the temple end is +x)."""
    L = 16
    t = Template(L, 4, 7)
    for x in range(L):
        for z in range(2, 5):
            t.set(x, 0, z, PBB if (x * 7 + z * 3) % 5 else "minecraft:cracked_polished_blackstone_bricks")
        for z in (1, 5):
            if x % 3 != 1:
                t.set(x, 0, z, "minecraft:blackstone" if x % 2 else "minecraft:basalt[axis=y]")
    for x in range(1, L, 5):
        for z in (0, 6):
            t.set(x, 0, z, PB)
            t.set(x, 1, z, "minecraft:polished_blackstone_wall")
            t.set(x, 2, z, CAMPFIRE)
    return t


def fire_temple():
    templates = {"volcano": volcano(), "temple": fire_temple_building(), "path": fire_path()}
    vr = templates["volcano"].size[0] // 2
    parts = [
        Part("volcano", -vr + 2, 0, mode="natural", ground=VOLCANO_SKIRT, fill="minecraft:blackstone"),
        Part("temple", 21, 0, ground=1, blend=8, max_slope=8),
        Part("path", -6, 0, mode="ground", ground=0),
    ]
    overrides = {"monster": {"bounding_box": "full", "spawns": [
        {"type": "avatarbending:fire_nation_soldier", "weight": 10,
         "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 2}}]}}
    return templates, parts, 14, overrides


def fire_temple_roku():
    """The same layout as fire_temple, with Roku's hall on the temple (3 in 10 fire temples: see STRUCTURE_SETS)."""
    templates, parts, max_slope, overrides = fire_temple()
    del templates["temple"]
    templates["temple_roku"] = fire_temple_building(roku=True)
    for p in parts:
        if p.template == "temple":
            p.template = "temple_roku"
        else:
            p.home = "fire_temple"  # the volcano and the path are fire_temple's own templates
    return templates, parts, max_slope, overrides


def check_sun_shaft(t: Template):
    """The sun shaft must be clear: glass on top, nothing above it, only air down to the nine lenses, only air from
    the lenses down to the mat, and the mat in the middle of the main room."""
    mats = [(x, y, z) for (x, y, z), (s, _n) in t.blocks.items() if s == MAT]
    lenses = [(x, y, z) for (x, y, z), (s, _n) in t.blocks.items() if s == SUN_LENS]
    assert len(mats) == 9 and len(lenses) == 9, (len(mats), len(lenses))
    my, ly = mats[0][1], lenses[0][1]
    cols = {(x, z) for x, _, z in mats}
    assert cols == {(x, z) for x, _, z in lenses}, "the lenses must be right above the mat"
    for (x, z) in cols:
        col = {y: t.get(x, y, z) for y in range(t.size[1]) if t.get(x, y, z) is not None}
        glass = [y for y, s in col.items() if "stained_glass" in s]
        assert len(glass) == 1, (x, z, glass)
        gy = glass[0]
        for y in range(my + 1, ly):
            assert col.get(y, AIR) == AIR, f"not air between mat and lens at {(x, y, z)}: {col.get(y)}"
        for y in range(ly + 1, gy):
            assert col.get(y) == AIR, f"not air in the shaft at {(x, y, z)}: {col.get(y)}"
        assert all(y <= gy for y in col), f"something above the glass at {(x, z)}"
    return mats, lenses


# =============================================================================================== hama's village

def timber_house(w: int, d: int, *, planks: str, log: str, roof: str, footing: str, trim: str, chimney: bool,
                 dark: bool = False, seed: int = 0) -> Template:
    """A timber house on a stone footing (ground layer 2: two footing layers under the floor show on a slope), door in
    the middle of the south wall (+z), a gable roof along x with an overhang, windows, a doorstep."""
    rnd = random.Random(seed)
    g = 2
    W, D = w + 4, d + 5
    ox, oz = 2, 1  # the walls' corner
    x0, z0, x1, z1 = ox, oz, ox + w - 1, oz + d - 1
    half = d // 2 + 1
    t = Template(W, g + 4 + half + 3, D)
    wall_top = g + 3
    # footing and floor
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            for y in range(0, g):
                if edge:
                    t.set(x, y, z, footing if rnd.random() < 0.75 else "minecraft:mossy_cobblestone")
            t.set(x, g, z, footing if edge else planks)
    # walls: logs at the corners and posts, planks between, windows
    mid = (x0 + x1) // 2
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)):
                t.fill(x, g + 1, z, x, wall_top, z, AIR)
                continue
            post = (x in (x0, x1) and z in (z0, z1)) or (z in (z0, z1) and (x - x0) % 4 == 0) or (x in (x0, x1) and (z - z0) % 4 == 0)
            for y in range(g + 1, wall_top + 1):
                t.set(x, y, z, log if post else planks)
            if not post:
                t.set(x, wall_top, z, trim)
    for x in range(x0, x1 + 1):  # a beam under the eaves
        t.set(x, wall_top + 1, z0, log.replace("axis=y", "axis=x"))
        t.set(x, wall_top + 1, z1, log.replace("axis=y", "axis=x"))
    glass = "minecraft:black_stained_glass_pane" if dark else "minecraft:glass_pane"
    for x in range(x0 + 1, x1):
        if t.get(x, g + 2, z0) == planks and x != mid and (x - x0) % 2 == 0:
            t.set(x, g + 2, z0, glass)
    for z in range(z0 + 1, z1):
        if t.get(x0, g + 2, z) == planks and (z - z0) % 2 == 0:
            t.set(x0, g + 2, z, glass)
            t.set(x1, g + 2, z, glass)
            if not dark:
                for xx, f in ((x0 - 1, "west"), (x1 + 1, "east")):
                    t.set(xx, g + 1, z, f"minecraft:spruce_trapdoor[facing={f},half=top,open=false,powered=false,waterlogged=false]")
                    t.set(xx, g + 2, z, rnd.choice(["minecraft:potted_red_tulip", "minecraft:potted_dandelion", "minecraft:potted_poppy",
                                                    "minecraft:potted_azure_bluet"]))
    for x in range(x0 + 1, x1):
        if (x - x0) % 2 == 0 and x not in (mid - 1, mid, mid + 1) and t.get(x, g + 2, z1) == planks:
            t.set(x, g + 2, z1, glass)
    # the door and the doorstep
    door = "minecraft:dark_oak_door" if dark else "minecraft:spruce_door"
    t.set(mid, g + 1, z1, f"{door}[facing=north,half=lower,hinge=left,open=false,powered=false]")
    t.set(mid, g + 2, z1, f"{door}[facing=north,half=upper,hinge=left,open=false,powered=false]")
    for x in (mid - 1, mid, mid + 1):
        t.set(x, g, z1 + 1, footing)
        t.set(x, g, z1 + 2, footing if x == mid else "minecraft:coarse_dirt")
    # the gable roof (ridge along x) with an overhang
    for k in range(half + 1):
        za, zb = z0 - 1 + k, z1 + 1 - k
        y = wall_top + 1 + k
        for x in range(x0 - 1, x1 + 2):
            if za < zb:
                t.set(x, y, za, stairs(roof, "south"))
                t.set(x, y, zb, stairs(roof, "north"))
            elif za == zb:
                t.set(x, y, za, slab(roof))
        for z in range(za + 1, zb):
            for x in (x0, x1):
                t.set(x, y, z, planks)
        if za >= zb:
            break
    # the eave ends upside down (a lighter look)
    for x in (x0 - 1, x1 + 1):
        for k in range(half + 1):
            za, zb = z0 - 1 + k, z1 + 1 - k
            y = wall_top + 1 + k
            if za < zb and k:
                t.set(x, y - 1, za + 1, stairs(roof, "north", "top"))
                t.set(x, y - 1, zb - 1, stairs(roof, "south", "top"))
    if chimney:
        cxm = x1 - 1
        for y in range(g, wall_top + half + 3):
            t.set(cxm, y, z0 + 1, footing)
        t.set(cxm, wall_top + half + 3, z0 + 1, CAMPFIRE)
        t.set(cxm, g + 1, z0 + 1, "minecraft:campfire[facing=south,lit=true,signal_fire=false,waterlogged=false]")
        t.set(cxm, g + 2, z0 + 1, AIR)
    return t


def village_house(kind: int) -> Template:
    if kind == 0:
        t = timber_house(7, 7, planks="minecraft:spruce_planks", log="minecraft:spruce_log[axis=y]", roof="spruce",
                         footing="minecraft:cobblestone", trim="minecraft:stripped_spruce_log[axis=x]", chimney=True, seed=1)
    elif kind == 1:
        t = timber_house(9, 7, planks="minecraft:oak_planks", log="minecraft:oak_log[axis=y]", roof="dark_oak",
                         footing="minecraft:stone_bricks", trim="minecraft:stripped_oak_log[axis=x]", chimney=False, seed=2)
    else:
        t = timber_house(7, 6, planks="minecraft:spruce_planks", log="minecraft:stripped_spruce_log[axis=y]", roof="oak",
                         footing="minecraft:cobblestone", trim="minecraft:spruce_planks", chimney=False, seed=3)
    # furniture (the walls start at x 2, z 1; the door in the middle of the south wall)
    g = 2
    w = t.size[0] - 4
    d = t.size[2] - 5
    x0, z0, x1, z1 = 2, 1, 1 + w, d
    t.set(x0 + 1, g + 1, z0 + 1, "minecraft:red_bed[facing=north,occupied=false,part=head]" if kind != 1 else
          "minecraft:blue_bed[facing=north,occupied=false,part=head]")
    t.set(x0 + 1, g + 1, z0 + 2, "minecraft:red_bed[facing=north,occupied=false,part=foot]" if kind != 1 else
          "minecraft:blue_bed[facing=north,occupied=false,part=foot]")
    t.set(x1 - 1, g + 1, z0 + 1, "minecraft:barrel[facing=up,open=false]")
    t.set(x1 - 1, g + 2, z0 + 1, LANTERN)
    t.set(x1 - 1, g + 1, z1 - 1, "minecraft:crafting_table")
    t.set(x0 + 1, g + 1, z1 - 1, stairs("spruce", "east"))
    t.set(x0 + 2, g + 1, z1 - 1, "minecraft:spruce_fence")
    t.set(x0 + 2, g + 2, z1 - 1, "minecraft:potted_red_tulip" if kind else "minecraft:potted_dandelion")
    t.set((x0 + x1) // 2, g + 1, z0 + 2, "minecraft:brown_carpet")
    if kind == 1:
        t.set(x1 - 2, g + 1, z0 + 1, "minecraft:smoker[facing=south,lit=false]")
        t.set(x0 + 4, g + 1, z0 + 1, "minecraft:bookshelf")
    return t


def hama_house() -> Template:
    """Hama's house: dark wood on a mossy footing, black windows, cobwebs and candles, a red rug, a cauldron and dried
    herbs, her locked chest, and Hama herself. Door to the south (+z), a withered garden by the porch."""
    g = 2
    t = timber_house(9, 7, planks="minecraft:dark_oak_planks", log="minecraft:dark_oak_log[axis=y]", roof="deepslate_tile",
                     footing="minecraft:mossy_cobblestone", trim="minecraft:dark_oak_planks", chimney=True, dark=True, seed=4)
    x0, z0, x1, z1 = 2, 1, 10, 7
    for (x, y, z) in ((x0 + 1, g + 3, z0 + 1), (x1 - 1, g + 3, z1 - 1), (x1 - 1, g + 3, z0 + 1), (x0 + 1, g + 3, z1 - 1)):
        t.set(x, y, z, "minecraft:cobweb")
    t.fill(x0 + 3, g + 1, z0 + 2, x0 + 5, g + 1, z0 + 4, "minecraft:red_carpet")
    t.set(x0 + 4, g + 1, z0 + 3, "minecraft:black_carpet")
    t.set(x1 - 1, g + 1, z0 + 3, "minecraft:candle[candles=3,lit=true,waterlogged=false]")
    t.set(x0 + 1, g + 1, z1 - 1, "minecraft:candle[candles=2,lit=true,waterlogged=false]")
    t.set(x1 - 2, g + 1, z1 - 1, "minecraft:cauldron")
    t.set(x1 - 1, g + 3, z0 + 4, "minecraft:dried_kelp_block")
    t.set(x0 + 1, g + 3, z0 + 3, "minecraft:dried_kelp_block")
    t.set(x0 + 1, g + 1, z0 + 1, "minecraft:black_bed[facing=north,occupied=false,part=head]")
    t.set(x0 + 1, g + 1, z0 + 2, "minecraft:black_bed[facing=north,occupied=false,part=foot]")
    t.set(x0 + 2, g + 1, z1 - 1, stairs("dark_oak", "east"))
    t.set(x0 + 3, g + 1, z1 - 1, "minecraft:dark_oak_fence")
    t.set(x0 + 3, g + 2, z1 - 1, "minecraft:candle[candles=1,lit=true,waterlogged=false]")
    # her chest against the north wall, its front to the room
    t.set(x1 - 2, g + 1, z0 + 1, "avatarbending:hamas_chest[facing=south]")
    t.set(x1 - 1, g + 1, z0 + 1, "minecraft:barrel[facing=up,open=false]")
    # remove the chimney's fire inside (a cold hearth) but keep the smoke on top
    t.set(x1 - 1, g + 1, z0 + 1, "minecraft:barrel[facing=up,open=false]")
    # a porch with a rocking chair and a withered garden
    for x in range(x0 - 1, x0 + 3):
        t.set(x, g, z1 + 1, "minecraft:dark_oak_planks")
        t.set(x, g, z1 + 2, "minecraft:coarse_dirt")
    t.set(x0, g + 1, z1 + 1, stairs("dark_oak", "north"))
    for x in range(x1 - 1, x1 + 2):
        for z in (z1 + 1, z1 + 2):
            t.set(x, g, z, "minecraft:coarse_dirt" if (x + z) % 2 else "minecraft:podzol[snowy=false]")
            t.set(x, g + 1, z, "minecraft:dead_bush" if (x + z) % 3 == 0 else AIR)
    t.set(x1 + 1, g + 1, z1 + 2, "minecraft:dark_oak_fence")
    t.set(x1 + 1, g + 2, z1 + 2, SOUL_LANTERN)
    t.entity(x0 + 6.5, g + 1, z0 + 3.5, npc("hama"))
    return t


def village_well() -> Template:
    g = 1
    t = Template(7, 7, 7)
    for x in range(7):
        for z in range(7):
            t.set(x, g, z, "minecraft:cobblestone" if (x in (0, 6) or z in (0, 6)) else "minecraft:stone_bricks")
    t.walls(1, g, 1, 5, g + 1, 5, "minecraft:cobblestone")
    t.fill(2, g - 1, 2, 4, g - 1, 4, "minecraft:stone_bricks")
    t.fill(2, g, 2, 4, g, 4, "minecraft:water")
    t.fill(2, g + 1, 2, 4, g + 1, 4, AIR)
    for (x, z) in ((1, 1), (5, 1), (1, 5), (5, 5)):
        t.fill(x, g + 2, z, x, g + 3, z, "minecraft:spruce_fence")
    for x in range(0, 7):
        for z in range(0, 7):
            if 1 <= x <= 5 and 1 <= z <= 5:
                edge = x in (1, 5) or z in (1, 5)
                t.set(x, g + 4, z, stairs("spruce", "south" if z == 1 else "north" if z == 5 else "east" if x == 1 else "west")
                      if edge and not (x in (1, 5) and z in (1, 5)) else "minecraft:spruce_planks")
    t.set(3, g + 5, 3, slab("spruce"))
    t.set(3, g + 3, 3, "minecraft:spruce_fence")
    t.set(3, g + 2, 3, LANTERN.replace("hanging=false", "hanging=true"))
    t.set(0, g + 1, 0, "minecraft:barrel[facing=up,open=false]")
    t.set(6, g + 1, 6, "minecraft:composter[level=0]")
    return t


def village_garden() -> Template:
    """A fenced vegetable garden with a scarecrow (a ground part)."""
    t = Template(9, 5, 7)
    crops = ["minecraft:wheat[age=5]", "minecraft:carrots[age=7]", "minecraft:potatoes[age=6]", "minecraft:beetroots[age=3]"]
    for x in range(9):
        for z in range(7):
            if x in (0, 8) or z in (0, 6):
                t.set(x, 0, z, "minecraft:coarse_dirt")
                if not (z == 6 and x == 4):
                    t.set(x, 1, z, "minecraft:oak_fence")
            else:
                t.set(x, 0, z, "minecraft:farmland[moisture=7]")
                t.set(x, 1, z, crops[(z - 1) // 2 % 4] if z != 3 else crops[3])
    t.set(4, 1, 6, "minecraft:oak_fence_gate[facing=south,in_wall=false,open=false,powered=false]")
    t.set(4, 1, 3, "minecraft:oak_fence")
    t.set(4, 2, 3, "minecraft:hay_block[axis=y]")
    t.set(4, 3, 3, "minecraft:carved_pumpkin[facing=south]")
    t.set(3, 2, 3, "minecraft:oak_fence")
    t.set(5, 2, 3, "minecraft:oak_fence")
    t.set(4, 0, 3, "minecraft:coarse_dirt")
    return t


def hama_paths(parts: list[Part], templates: dict[str, Template]) -> Template:
    """Dirt paths between the houses and the well, and the narrow trail to Hama's house (a ground part)."""
    S = 81
    c = S // 2
    t = Template(S, 4, S)
    taken: set = set()
    for p in parts:
        t_ = templates[p.template]
        taken |= p.pad(t_)
        if p.mode == "ground":
            taken |= p.columns(t_)
    rnd = random.Random(16)

    def pave(x, z, narrow=False):
        if (x, z) in taken or not (-c <= x <= c and -c <= z <= c):
            return
        r = rnd.random()
        if narrow:
            s = "minecraft:dirt_path" if r < 0.55 else ("minecraft:coarse_dirt" if r < 0.85 else "minecraft:gravel")
        else:
            s = "minecraft:dirt_path" if r < 0.8 else ("minecraft:coarse_dirt" if r < 0.93 else "minecraft:gravel")
        t.set(x + c, 0, z + c, s)

    def line(x0, z0, x1, z1, w=2, narrow=False):
        n = max(abs(x1 - x0), abs(z1 - z0))
        for i in range(n + 1):
            x = round(x0 + (x1 - x0) * i / max(1, n))
            z = round(z0 + (z1 - z0) * i / max(1, n))
            for a in range(w):
                for b in range(w):
                    pave(x + a - w // 2, z + b - w // 2, narrow)

    for (fx, fz, tx, tz, w, narrow) in PATHS_HAMA:
        line(fx, fz, tx, tz, w, narrow)
    # a ring round the well
    for (a, b) in disc(5.6):
        if math.hypot(a, b) > 4.4:
            pave(WELL[0] + a, WELL[1] + b)
    # lanterns on posts at the corners of the village square, a cart of hay, firewood
    for (x, z) in ((WELL[0] - 6, WELL[1] - 6), (WELL[0] + 6, WELL[1] + 6)):
        if (x, z) not in taken:
            t.set(x + c, 0, z + c, "minecraft:cobblestone")
            t.set(x + c, 1, z + c, "minecraft:spruce_fence")
            t.set(x + c, 2, z + c, "minecraft:spruce_fence")
            t.set(x + c, 3, z + c, LANTERN)
    return t


WELL = (-10, 0)
HAMA_AT = (24, -3)
# from, to, width, narrow
PATHS_HAMA = [
    (-26, 1, 6, 1, 2, False),       # the village street, west-east
    (-10, -12, -10, -6, 2, False),  # north house
    (-10, 6, -10, 13, 2, False),    # south house
    (6, 1, 13, -2, 1, True),        # the trail to Hama's house
    (13, -2, 18, 1, 1, True),
    (18, 1, 23, 1, 1, True),
]


def hamas_village():
    templates = {
        "house_spruce": village_house(0),
        "house_oak": village_house(1),
        "house_small": village_house(2),
        "well": village_well(),
        "garden": village_garden(),
        "hama_house": hama_house(),
    }
    wx, wz = WELL
    parts = [
        Part("well", wx, wz, ground=1, max_slope=5),
        Part("house_oak", wx, wz - 13, "none", ground=2, max_slope=6),           # north of the square, door south
        Part("house_spruce", wx - 1, wz + 12, "180", ground=2, max_slope=6),    # south, door north
        Part("house_small", wx - 13, wz - 7, "none", ground=2, max_slope=6),    # north-west, door south
        Part("house_spruce", wx + 12, wz + 9, door_rotation((0, 1), (0, -1)), ground=2, max_slope=6),
        Part("garden", wx - 14, wz + 9, mode="ground", ground=0),
        Part("hama_house", HAMA_AT[0], HAMA_AT[1], door_rotation((0, 1), (-1, 0)), ground=2, blend=5, max_slope=7),
    ]
    templates["paths"] = hama_paths(parts, templates)
    parts.append(Part("paths", 0, 0, mode="ground", ground=0))
    return templates, parts, 12, {}


# =============================================================================================== iroh's tea camp

def irohs_camp() -> Template:
    """A small clearing (the pad), a tent of pale wool open to the south, the tea table with cushions and a teapot, a
    fire with a kettle, a chest, and Iroh by his table."""
    g = 0
    S = 17
    c = S // 2
    t = Template(S, 9, S)
    rnd = random.Random(18)
    for (a, b) in disc(7.2):
        x, z = c + a, c + b
        r = rnd.random()
        t.set(x, g, z, "minecraft:grass_block[snowy=false]" if r < 0.72 else ("minecraft:coarse_dirt" if r < 0.88 else "minecraft:dirt_path"))
        for y in range(g + 1, 8):
            t.set(x, y, z, AIR)
        if math.hypot(a, b) > 5.6 and rnd.random() < 0.35:
            t.set(x, g + 1, z, "minecraft:pink_petals[facing=north,flower_amount=3]")
    # the tent: an A-frame of white wool on spruce poles, open to the south
    tz0, tz1 = c - 6, c - 1
    for z in range(tz0, tz1 + 1):
        for k in range(4):
            wool = "minecraft:white_wool" if (z + k) % 4 else "minecraft:light_gray_wool"
            t.set(c - 4 + k, g + 1 + k, z, wool)
            t.set(c + 4 - k, g + 1 + k, z, wool)
        t.set(c, g + 5, z, "minecraft:spruce_log[axis=z]")
    for z in (tz0 - 1, tz1 + 1):
        t.fill(c, g + 1, z, c, g + 5, z, "minecraft:spruce_fence")
    t.set(c, g + 5, tz0 - 1, "minecraft:spruce_log[axis=z]")
    t.set(c, g + 5, tz1 + 1, "minecraft:spruce_log[axis=z]")
    t.fill(c - 3, g + 1, tz0, c + 3, g + 1, tz1, "minecraft:brown_carpet")
    t.fill(c - 2, g + 1, tz0, c - 2, g + 1, tz0 + 2, "minecraft:red_carpet")
    state, nbt = chest("chests/irohs_tea_camp", "south")
    t.set(c + 2, g + 1, tz0, state, nbt)
    t.set(c - 2, g + 1, tz0, "minecraft:barrel[facing=up,open=false]")
    t.set(c + 2, g + 1, tz1, LANTERN)
    # the tea table with cushions, the teapot and cups
    tx, tzz = c, c + 3
    t.set(tx, g + 1, tzz, "minecraft:spruce_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]")
    t.set(tx, g + 2, tzz, "minecraft:decorated_pot[cracked=false,facing=north,waterlogged=false]")
    t.set(tx - 1, g + 1, tzz, "minecraft:red_carpet")
    t.set(tx + 1, g + 1, tzz, "minecraft:yellow_carpet")
    t.set(tx, g + 1, tzz + 1, "minecraft:red_carpet")
    t.set(tx, g + 1, tzz - 1, "minecraft:orange_carpet")
    # the fire with a kettle, firewood, a log to sit on
    t.set(c + 4, g + 1, c + 4, CAMPFIRE)
    t.set(c + 5, g + 1, c + 4, "minecraft:cauldron")
    t.set(c + 5, g + 1, c + 2, "minecraft:stripped_spruce_log[axis=z]")
    t.set(c + 5, g + 1, c + 1, "minecraft:stripped_spruce_log[axis=z]")
    t.set(c - 5, g + 1, c + 3, "minecraft:stripped_cherry_log[axis=z]")
    t.set(c - 5, g + 1, c + 4, "minecraft:stripped_cherry_log[axis=z]")
    t.set(c - 4, g + 1, c + 5, "minecraft:potted_red_tulip")
    t.set(c - 6, g + 1, c, LANTERN)
    t.set(c + 6, g + 1, c - 1, "minecraft:potted_cherry_sapling")
    # Iroh, standing by his table
    t.entity(tx + 1.5, g + 1, tzz + 1.5, npc("iroh"))
    return t


def irohs_tea_camp():
    templates = {"camp": irohs_camp()}
    parts = [Part("camp", 0, 0, ground=0, blend=5, max_slope=9)]
    return templates, parts, 10, {}


# =============================================================================================== spirit island

def spirit_island() -> Template:
    """The Spirit World (decision 121: rebuilt with its own blocks, nothing from the overworld). A big floating island of
    spirit grass over a long pointed underside of spirit stone hung with glowing vines; in its middle the deep pond of
    Tui and La, whose water runs off in a channel and falls over the island's edge; a giant glowing spirit tree with
    lanterns hanging from its branches and two smaller ones; a carved gate the arrivals look through; bell flowers and
    crystal lanterns in the grass; and floating islets all round at different heights."""
    rnd = random.Random(17)
    S, H = 61, 58
    t = Template(S, H, S)
    c = S // 2
    top = 30
    ns = "avatarbending:"
    GRASS, STONE, BRICKS = ns + "spirit_grass", ns + "spirit_stone", ns + "spirit_bricks"
    LOG, LEAVES, BLOOM = ns + "spirit_log[axis=y]", ns + "spirit_leaves", ns + "spirit_bloom"
    VINE, LAMP, WATER = ns + "spirit_vine", ns + "spirit_lantern", ns + "spirit_water"

    def islet(cx, cy, cz, r, depth_k, seed):
        """A floating rock: grass on top, an irregular rim, a long pointed underside with vines hanging off it."""
        rr = random.Random(seed)
        for x in range(cx - r - 2, cx + r + 3):
            for z in range(cz - r - 2, cz + r + 3):
                ang = math.atan2(z - cz, x - cx)
                d = math.hypot(x - cx, z - cz) + rr.uniform(-0.7, 0.7) + 0.8 * math.sin(ang * 3 + seed)
                if d > r:
                    continue
                depth = int((r - d) * depth_k + rr.uniform(1, 3))
                for y in range(cy - depth, cy):
                    t.set(x, y, z, STONE)
                t.set(x, cy, z, GRASS)
                if d > r - 1.6 and rr.random() < 0.3:
                    for k in range(1, rr.randint(2, 6)):
                        t.set(x, cy - depth - k, z, VINE)

    def blob(cx, cy, cz, rx, ry, rz, state, keep=0.82, seed=0):
        rr = random.Random(seed)
        for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
            for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
                for z in range(int(cz - rz) - 1, int(cz + rz) + 2):
                    e = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 + ((z - cz) / rz) ** 2
                    if e <= 1 and (e < keep or rr.random() < 0.55) and t.get(x, y, z) is None:
                        t.set(x, y, z, state)

    def spirit_tree(tx, tz, h, crown, seed, thick=False):
        """A pale glowing tree: a trunk (2 x 2 when thick), branches reaching up and out, crowns of leaves, vines and
        lanterns hanging under them."""
        rr = random.Random(seed)
        base = top + 1
        cells = [(0, 0), (1, 0), (0, 1), (1, 1)] if thick else [(0, 0)]
        for (dx, dz) in cells:
            for y in range(base, base + h):
                t.set(tx + dx, y, tz + dz, LOG)
        if thick:  # roots spreading over the grass
            for (dx, dz, ax) in ((-1, 0, "x"), (2, 1, "x"), (1, -1, "z"), (0, 2, "z")):
                t.set(tx + dx, base, tz + dz, f"{ns}spirit_log[axis={ax}]")
        ends = []
        n = 4 if thick else 2
        for k in range(n):
            a = k * 2 * math.pi / n + rr.uniform(-0.4, 0.4)
            length = rr.randint(3, 5) if thick else 2
            y0 = base + h - rr.randint(2, 5)
            x, z, y = tx + 0.5, tz + 0.5, y0
            for s in range(length):
                x += math.cos(a)
                z += math.sin(a)
                y += 0.6
                ax = "x" if abs(math.cos(a)) > abs(math.sin(a)) else "z"
                t.set(int(round(x)), int(round(y)), int(round(z)), f"{ns}spirit_log[axis={ax}]")
            ends.append((x, y, z))
        ends.append((tx + 0.5, base + h, tz + 0.5))
        for (x, y, z) in ends:
            blob(x, y + 1, z, crown, crown * 0.6, crown, LEAVES, seed=rr.randint(0, 999))
        # vines and lanterns hanging from under the crowns
        for (x, y, z) in ends:
            for _ in range(int(crown * 2)):
                vx, vz = int(round(x + rr.uniform(-crown, crown))), int(round(z + rr.uniform(-crown, crown)))
                vy = int(round(y + 1 - crown * 0.6))
                while vy > base and t.get(vx, vy, vz) == LEAVES:
                    vy -= 1
                if t.get(vx, vy + 1, vz) == LEAVES and t.get(vx, vy, vz) is None:
                    for k in range(rr.randint(1, 4)):
                        if t.get(vx, vy - k, vz) is None and vy - k > top:
                            t.set(vx, vy - k, vz, VINE)
            lx, lz = int(round(x)), int(round(z))
            ly = int(round(y - crown * 0.6))
            if t.get(lx, ly, lz) is None and ly > top + 2:
                t.set(lx, ly, lz, LAMP)

    # the main island
    islet(c, top, c, 20, 0.95, 1)
    # the pond of Tui and La: two deep
    for x in range(c - 7, c + 8):
        for z in range(c - 6, c + 7):
            if ((x - c) / 6.6) ** 2 + ((z - c) / 5.2) ** 2 <= 1:
                t.set(x, top - 2, z, STONE)
                t.set(x, top - 1, z, WATER)
                t.set(x, top, z, WATER)
    t.entity(c - 1.5 + 0.5, top + 0.4, c + 0.5, fish(0, True))
    t.entity(c + 1.5 + 0.5, top + 0.4, c + 0.5, fish(1, True))
    # its water runs east in a channel and falls over the edge
    edge = c + 7
    while t.get(edge, top, c) is not None:
        edge += 1
    for x in range(c + 6, edge):
        for z in (c, c + 1):
            t.set(x, top - 1, z, STONE)
            t.set(x, top, z, WATER)
    for y in range(top - 18, top + 1):
        for z in (c, c + 1):
            t.set(edge, y, z, WATER)
    # a ring of carved stone round the pond, broken where the channel leaves it
    for a in range(0, 360, 8):
        x = int(round(c + 7.6 * math.cos(math.radians(a))))
        z = int(round(c + 6.2 * math.sin(math.radians(a))))
        if t.get(x, top, z) == GRASS and not (x > c and z in (c, c + 1)):
            t.set(x, top, z, BRICKS)
    # crystal lanterns standing round it
    for k in range(6):
        a = math.radians(k * 60 + 30)
        x, z = int(round(c + 10.5 * math.cos(a))), int(round(c + 9 * math.sin(a)))
        if t.get(x, top, z) == GRASS and not (abs(x - c) <= 1 and z > c):
            t.set(x, top + 1, z, LAMP)
            t.set(x, top + 2, z, LAMP)
    # a carved path from where arrivals stand to the gate, and the gate
    for z in range(c + 8, c + 17):
        for x in (c - 1, c, c + 1):
            if t.get(x, top, z) == GRASS:
                t.set(x, top, z, BRICKS)
    gz = c + 14
    for px_ in (c - 4, c + 4):
        for y in range(top + 1, top + 8):
            t.set(px_, y, gz, BRICKS)
        t.set(px_, top + 8, gz, LAMP)
    for x in range(c - 6, c + 7):
        t.set(x, top + 9, gz, BRICKS)
    t.set(c - 7, top + 10, gz, BRICKS)
    t.set(c + 7, top + 10, gz, BRICKS)
    for x in range(c - 3, c + 4):
        t.set(x, top + 6, gz, BRICKS)
    t.set(c, top + 10, gz, LAMP)
    # the trees
    spirit_tree(c - 12, c - 10, 15, 5.5, 3, thick=True)
    spirit_tree(c + 12, c - 11, 8, 3.5, 4)
    spirit_tree(c - 14, c + 9, 7, 3.2, 5)
    # bell flowers in the grass
    for _ in range(70):
        x, z = c + rnd.randint(-18, 18), c + rnd.randint(-18, 18)
        if t.get(x, top, z) == GRASS and t.get(x, top + 1, z) is None and not (abs(x - c) <= 1 and z == c + 7):
            t.set(x, top + 1, z, BLOOM)
    # floating islets all round
    for (dx, dy, dz, r, seed, what) in ((24, 4, 8, 4, 11, "tree"), (-25, -3, -5, 5, 12, "lamp"), (8, 10, -24, 3, 13, "bloom"),
                                        (-10, -6, 25, 4, 14, "bloom"), (20, -8, -18, 3, 15, "lamp"), (-22, 6, 18, 3, 16, "tree"),
                                        (2, -10, 26, 2, 17, "bloom")):
        cx, cy, cz = c + dx, top + dy, c + dz
        islet(cx, cy, cz, r, 1.1, seed)
        if what == "tree":
            ttop = top
            top = cy  # spirit_tree stands on 'top'
            spirit_tree(cx, cz, 5, 2.6, seed)
            top = ttop
        elif what == "lamp":
            t.set(cx, cy + 1, cz, LAMP)
        else:
            for (ax, az) in ((0, 0), (1, 1), (-1, 1)):
                if t.get(cx + ax, cy, cz + az) == GRASS:
                    t.set(cx + ax, cy + 1, cz + az, BLOOM)
    return t


# =============================================================================================== kyoshi island

ROOF_BLOCK = {"deepslate_tile": "minecraft:deepslate_tiles", "mud_brick": "minecraft:mud_bricks",
              "dark_prismarine": "minecraft:dark_prismarine", "warped": "minecraft:warped_planks"}
# the raised quarter of a hip roof's corner stair: facing and shape for the NW, NE, SW and SE corners
_CORNER_STAIR = {(0, 0): ("south", "outer_left"), (1, 0): ("south", "outer_right"), (0, 1): ("north", "outer_right"),
                 (1, 1): ("north", "outer_left")}


def curved_roof(t: Template, x0, z0, x1, z1, y, mat: str, over: int = 2, ridge_tips: bool = True, max_rings: int | None = None,
                ceiling: str | None = None) -> int:
    """A hip roof over the walls x0..x1, z0..z1 (its eave layer at y) with a concave profile: a flat eave of slabs
    `over` blocks out whose corners curl up, then stair rings rising one layer per ring (solid inside, the lowest
    layer of `ceiling` under the room), a ridge of full blocks with curled-up ends. With `max_rings` it stops early
    and leaves a flat top (a skirt roof round a taller storey). Returns the top layer."""
    full = ROOF_BLOCK[mat]
    a0, b0, a1, b1 = x0 - over, z0 - over, x1 + over, z1 + over
    for x in range(a0, a1 + 1):  # the eave
        for z in range(b0, b1 + 1):
            if x in (a0, a1) or z in (b0, b1):
                t.set(x, y, z, slab(mat))
    for (cxi, czi), (x, z) in zip(((0, 0), (1, 0), (0, 1), (1, 1)), ((a0, b0), (a1, b0), (a0, b1), (a1, b1))):
        t.set(x, y, z, full)
        t.set(x, y + 1, z, stairs(mat, "west" if cxi == 0 else "east"))  # the curled-up tip, high on the outside
    k = 1
    top = y
    while True:
        ra0, rb0, ra1, rb1 = a0 + k, b0 + k, a1 - k, b1 - k
        if ra0 > ra1 or rb0 > rb1 or (max_rings is not None and k > max_rings):
            break
        yy = y + k - 1
        top = yy
        if ra0 == ra1 or rb0 == rb1 or (ra1 - ra0 <= 1 and rb1 - rb0 <= 1):
            t.fill(ra0, yy, rb0, ra1, yy, rb1, full)
            if ridge_tips:
                for x in range(ra0, ra1 + 1):
                    for z in range(rb0, rb1 + 1):
                        t.set(x, yy + 1, z, slab(mat))
                if ra1 - ra0 >= rb1 - rb0:  # the ridge runs along x: curl its ends up
                    for z in range(rb0, rb1 + 1):
                        t.set(ra0, yy + 1, z, stairs(mat, "east"))
                        t.set(ra1, yy + 1, z, stairs(mat, "west"))
                else:
                    for x in range(ra0, ra1 + 1):
                        t.set(x, yy + 1, rb0, stairs(mat, "south"))
                        t.set(x, yy + 1, rb1, stairs(mat, "north"))
                top = yy + 1
            break
        for x in range(ra0, ra1 + 1):
            for z in range(rb0, rb1 + 1):
                edge_x, edge_z = x in (ra0, ra1), z in (rb0, rb1)
                if edge_x and edge_z:
                    f, shape = _CORNER_STAIR[(int(x == ra1), int(z == rb1))]
                    t.set(x, yy, z, f"minecraft:{mat}_stairs[facing={f},half=bottom,shape={shape},waterlogged=false]")
                elif edge_x or edge_z:
                    face = "south" if z == rb0 else "north" if z == rb1 else "east" if x == ra0 else "west"
                    t.set(x, yy, z, stairs(mat, face))
                else:
                    t.set(x, yy, z, (ceiling or full) if k == 1 else full)
        k += 1
    return top


def lamp_post(t: Template, x, y, z, post: str = "minecraft:spruce_fence"):
    """A lantern on a two-high post standing on (x, y - 1, z)."""
    t.set(x, y, z, post)
    t.set(x, y + 1, z, post)
    t.set(x, y + 2, z, LANTERN)


def tree(t: Template, x, y, z, kind: str, h: int, rnd: random.Random):
    """A small tree standing on (x, y - 1, z): a trunk of h logs and a rounded crown of persistent leaves."""
    log = {"oak": "minecraft:oak_log[axis=y]", "birch": "minecraft:birch_log[axis=y]", "cherry": "minecraft:cherry_log[axis=y]",
           "spruce": "minecraft:spruce_log[axis=y]", "azalea": "minecraft:oak_log[axis=y]"}[kind]
    leaves = {"oak": "oak_leaves", "birch": "birch_leaves", "cherry": "cherry_leaves", "spruce": "spruce_leaves",
              "azalea": "flowering_azalea_leaves"}[kind]
    leaf = f"minecraft:{leaves}[distance=1,persistent=true,waterlogged=false]"
    for dy in range(h):
        t.set(x, y + dy, z, log)
    top = y + h
    if kind == "spruce":
        for dy, r in ((-3, 2.2), (-2, 1.5), (-1, 2.2), (0, 1.5), (1, 1.0), (2, 0.5)):
            for (a, b) in disc(r):
                if (a, b) != (0, 0) or dy >= 0:
                    t.set(x + a, top + dy, z + b, leaf)
        return
    for dy in range(-2, 3):
        r = {-2: 1.8, -1: 2.6, 0: 2.6, 1: 2.0, 2: 1.2}[dy]
        for (a, b) in disc(r):
            if (a, b) == (0, 0) and dy < 0:
                continue
            if math.hypot(a, b) > r - 0.6 and rnd.random() < 0.3:
                continue
            if t.get(x + a, top + dy, z + b) in (None, AIR):
                t.set(x + a, top + dy, z + b, leaf)


# the three house looks: (posts, wainscot, plaster panels, beams along x, door wood, roof, floor)
KI_STYLES = [
    ("minecraft:stripped_dark_oak_log[axis=y]", "minecraft:dark_oak_planks", "minecraft:calcite", "minecraft:dark_oak_log[axis=x]",
     "dark_oak", "deepslate_tile", "minecraft:spruce_planks"),
    ("minecraft:stripped_spruce_log[axis=y]", "minecraft:spruce_planks", "minecraft:white_terracotta", "minecraft:spruce_log[axis=x]",
     "spruce", "dark_prismarine", "minecraft:oak_planks"),
    ("minecraft:spruce_log[axis=y]", "minecraft:stripped_spruce_log[axis=y]", "minecraft:mud_bricks", "minecraft:stripped_spruce_log[axis=x]",
     "spruce", "mud_brick", "minecraft:spruce_planks"),
]


def ki_house(w: int, d: int, style: int, seed: int, loot: str | None = None) -> Template:
    """A Kyoshi Island house: a stone plinth, a dark timber frame with plaster panels and paper windows, a curved hip
    roof of tiles, a door with a little porch roof in the middle of the south wall (+z). Floor layer 0 (the plinth
    replaces the ground). Inside a bed, a low table with cushions, a lantern, a barrel, a flower, and maybe a chest."""
    rnd = random.Random(seed)
    post, wains, plaster, beam, door, roof, floor = KI_STYLES[style]
    m = 3  # room for the eaves
    x0, z0, x1, z1 = m, m, m + w - 1, m + d - 1
    t = Template(w + 2 * m, 5 + (w + d) // 2 + 5, d + 2 * m)
    wall_top = 5
    for x in range(x0 - 1, x1 + 2):  # the stone plinth, one wider than the walls
        for z in range(z0 - 1, z1 + 2):
            edge = x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1)
            t.set(x, 0, z, ("minecraft:stone_bricks" if rnd.random() < 0.8 else "minecraft:mossy_stone_bricks") if edge else floor)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)):
                t.fill(x, 1, z, x, wall_top, z, AIR)
                continue
            k = (x - x0) if z in (z0, z1) else (z - z0)
            is_post = (x in (x0, x1) and z in (z0, z1)) or k % 3 == 0
            for y in range(1, wall_top + 1):
                if is_post:
                    s = post
                elif y == 1:
                    s = wains
                elif y == wall_top:
                    s = beam if z in (z0, z1) else beam.replace("axis=x", "axis=z")
                else:
                    s = plaster
                t.set(x, y, z, s)
            if not is_post and k % 3 == 2 and not (z == z1 and abs(x - (x0 + x1) // 2) <= 1):
                # paper windows: white panes behind a spruce lattice (trapdoors look like it from outside)
                t.set(x, 2, z, "minecraft:white_stained_glass_pane")
                t.set(x, 3, z, "minecraft:white_stained_glass_pane")
    mid = (x0 + x1) // 2
    t.set(mid, 1, z1, f"minecraft:{door}_door[facing=south,half=lower,hinge=left,open=false,powered=false]")
    t.set(mid, 2, z1, f"minecraft:{door}_door[facing=south,half=upper,hinge=left,open=false,powered=false]")
    for x in (mid - 1, mid, mid + 1):  # a porch roof over the door and a step
        t.set(x, 3, z1 + 1, stairs(roof, "north", "top") if x == mid else slab(roof, "top"))
        t.set(x, 0, z1 + 2, "minecraft:stone_brick_slab[type=top,waterlogged=false]" if x == mid else "minecraft:stone_bricks")
    t.set(mid - 1, 1, z1 + 1, LANTERN if style != 1 else "minecraft:potted_azalea_bush")
    curved_roof(t, x0, z0, x1, z1, wall_top + 1, roof, ceiling=floor)
    # inside
    t.set(x0 + 1, 1, z0 + 1, "minecraft:red_bed[facing=north,occupied=false,part=head]" if style != 1 else
          "minecraft:green_bed[facing=north,occupied=false,part=head]")
    t.set(x0 + 1, 1, z0 + 2, "minecraft:red_bed[facing=north,occupied=false,part=foot]" if style != 1 else
          "minecraft:green_bed[facing=north,occupied=false,part=foot]")
    tx, tz = mid, (z0 + z1) // 2
    t.set(tx, 1, tz, "minecraft:spruce_trapdoor[facing=north,half=top,open=false,powered=false,waterlogged=false]")
    t.set(tx - 1, 1, tz, "minecraft:green_carpet")
    t.set(tx + 1, 1, tz, "minecraft:green_carpet")
    t.set(tx, 2, tz, "minecraft:flower_pot" if seed % 2 else "minecraft:potted_red_tulip")
    t.set(x1 - 1, 1, z0 + 1, "minecraft:barrel[facing=up,open=false]")
    t.set(x1 - 1, 2, z0 + 1, LANTERN)
    if loot:
        st, nbt = chest(loot, "south")
        t.set(x1 - 2, 1, z0 + 1, st, nbt)
    else:
        t.set(x1 - 2, 1, z0 + 1, "minecraft:crafting_table" if seed % 3 else "minecraft:loom")
    t.set(x0 + 1, 1, z1 - 1, "minecraft:potted_bamboo" if seed % 2 else "minecraft:potted_fern")
    return t


def ki_dojo() -> Template:
    """The warriors' dojo: a long hall on a stone terrace with a two-tier tiled roof, open sliding fronts (the south
    wall has three wide openings), a polished wooden floor, green banners, weapon racks along the walls and the fan
    emblem in gold on the back wall. Door side south (+z), floor layer 1 (the terrace)."""
    W, D = 15, 9
    m = 4
    x0, z0, x1, z1 = m, m, m + W - 1, m + D - 1
    t = Template(W + 2 * m, 18, D + 2 * m)
    g = 1
    for x in range(x0 - 2, x1 + 3):  # the terrace: two steps of stone
        for z in range(z0 - 2, z1 + 3):
            edge = x in (x0 - 2, x1 + 2) or z in (z0 - 2, z1 + 2)
            t.set(x, g - 1, z, "minecraft:stone_bricks")
            t.set(x, g, z, "minecraft:polished_andesite" if edge else "minecraft:stone_bricks")
    for x in range(x0 - 1, x1 + 2):
        t.set(x, g, z1 + 2, stairs("stone_brick", "north"))
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, g, z, "minecraft:stripped_spruce_log[axis=x]" if (z - z0) % 2 else "minecraft:spruce_planks")
    top = g + 6
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)):
                t.fill(x, g + 1, z, x, top, z, AIR)
                continue
            k = (x - x0) if z in (z0, z1) else (z - z0)
            is_post = (x in (x0, x1) and z in (z0, z1)) or k % 4 == 0
            for y in range(g + 1, top + 1):
                if is_post:
                    s = "minecraft:stripped_dark_oak_log[axis=y]"
                elif y == top:
                    s = "minecraft:dark_oak_log[axis=x]" if z in (z0, z1) else "minecraft:dark_oak_log[axis=z]"
                elif y == g + 1:
                    s = "minecraft:dark_oak_planks"
                else:
                    s = "minecraft:calcite"
                t.set(x, y, z, s)
            if z == z1 and not is_post:  # the open front: wide openings between the posts
                t.fill(x, g + 1, z, x, top - 2, z, AIR)
            elif not is_post and k % 4 == 2 and g + 2 < top - 1:
                t.fill(x, g + 3, z, x, g + 4, z, "minecraft:white_stained_glass_pane")
    # the lower roof (a skirt round the hall) and the main roof above it
    sk = curved_roof(t, x0, z0, x1, z1, top + 1, "deepslate_tile", over=3, max_rings=3, ceiling="minecraft:dark_oak_planks")
    for x in range(x0 + 2, x1 - 1):  # the upper storey above the skirt roof
        for z in range(z0 + 2, z1 - 1):
            if x in (x0 + 2, x1 - 2) or z in (z0 + 2, z1 - 2):
                post = (x - x0) % 4 == 2 and z in (z0 + 2, z1 - 2) or x in (x0 + 2, x1 - 2) and z in (z0 + 2, z1 - 2)
                for y in (sk + 1, sk + 2):
                    t.set(x, y, z, "minecraft:stripped_dark_oak_log[axis=y]" if post else
                          ("minecraft:white_stained_glass_pane" if y == sk + 1 else "minecraft:calcite"))
    curved_roof(t, x0 + 2, z0 + 2, x1 - 2, z1 - 2, sk + 3, "deepslate_tile", over=2)
    # inside: banners, weapon racks, training mats, the fan in gold on the back wall
    for x in (x0 + 2, x1 - 2):
        t.set(x, g + 5, z0 + 1, "minecraft:green_wall_banner[facing=south]")
    for z in (z0 + 2, z0 + 4, z0 + 6):
        for x, f in ((x0 + 1, "east"), (x1 - 1, "west")):
            t.set(x, g + 1, z, "minecraft:spruce_fence")
            t.set(x, g + 2, z, "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]")  # a spear in its rack
    cxm = (x0 + x1) // 2
    for (a, b) in ((0, 0), (-1, 1), (0, 1), (1, 1), (-2, 2), (-1, 2), (0, 2), (1, 2), (2, 2)):
        t.set(cxm + a, g + 5 - b, z0 + 1, GOLD if b < 2 else "minecraft:yellow_terracotta")
    t.set(cxm, g + 2, z0 + 1, "minecraft:green_wall_banner[facing=south]")
    for x in range(cxm - 3, cxm + 4):
        for z in range(z0 + 3, z0 + 6):
            t.set(x, g + 1, z, "minecraft:green_carpet" if (x + z) % 2 else "minecraft:lime_carpet")
    st, nbt = chest("chests/kyoshi_island", "south")
    t.set(x1 - 1, g + 1, z0 + 1, st, nbt)
    t.set(x0 + 1, g + 1, z0 + 1, "minecraft:barrel[facing=up,open=false]")
    for (x, z) in ((x0 + 3, z1 - 2), (x1 - 3, z1 - 2)):
        t.set(x, top, z, HANGING_LANTERN)
    t.set(cxm, top, z0 + 4, HANGING_LANTERN)
    return t


KI_S, KI_G, KI_R = 106, 6, 44.0  # island template size, its ground layer (at sea level), the shore's mean radius
KI_V = 3  # the village ground: this many layers above the ground layer
# (dx, dz) from the island's centre: the houses with their door's facing, size (w, d), look, and chest
KI_HOUSES = [
    (-20, -1, "south", 7, 6, 0, None), (-31, -1, "south", 7, 6, 2, "chests/kyoshi_island"),
    (-11, 15, "north", 7, 6, 1, None), (11, 15, "north", 7, 6, 2, None), (-23, 15, "north", 7, 6, 0, None),
    (23, 15, "north", 7, 6, 1, None), (-15, 27, "east", 7, 6, 2, None), (17, 27, "west", 7, 6, 0, None),
    (35, 4, "north", 7, 6, 2, "chests/kyoshi_island"),
]
KI_STATUE = (0, -9)  # the statue block's column, (dx, dz) from the centre; it looks south down the main street
KI_DOJO = (24, -9)


def ki_island_template() -> Template:
    """Kyoshi Island (a sea part: layer KI_G at sea level, every column filled down to the sea floor): a green island
    with a sand beach, a wooded hill to the north and a harbour cove to the south. The village lies on the flat between
    them: a paved plaza with Kyoshi's statue on a stepped pedestal looking down the main street to the harbour, a
    cross street, ten timber houses with curved tiled roofs, the warriors' dojo with its training yard, terraced
    fields with water channels, gardens and lantern posts, a stone quay round the cove with a pier, two boats and a
    lookout pavilion on the hill. Seven Kyoshi warriors; three chests."""
    rnd = random.Random(56)
    S, g = KI_S, KI_G
    c = S // 2
    t = Template(S, g + KI_V + 28, S)

    def cove(x, z, grow=0.0):
        return ((x - c - 1) / (9.5 + grow)) ** 2 + ((z - c - 38) / (14.0 + grow)) ** 2 <= 1

    def shore(x, z):
        ang = math.atan2(z - c, x - c)
        R = KI_R * (1 + 0.06 * math.sin(3 * ang + 0.6) + 0.04 * math.sin(5 * ang + 2.1) + 0.03 * math.sin(8 * ang + 1.0))
        return math.hypot(x - c, z - c) / R

    def village(x, z):
        return shore(x, z) <= 0.87 and z - c >= -16

    hill_at = (c - 4, c - 27)
    height: dict = {}
    for x in range(S):
        for z in range(S):
            r = shore(x, z) + rnd.uniform(-0.006, 0.006)
            if r > 1.13:
                continue
            if r > 1.0:
                h = -1 - int((r - 1.0) / 0.13 * 5)
            elif r > 0.96:
                h = 0
            else:
                base = min(KI_V, 1 + int((0.96 - r) * 30))
                hill = 13 * math.exp(-((x - hill_at[0]) ** 2 + (z - hill_at[1]) ** 2) / (2 * 11.5 ** 2))
                fade = min(1.0, max(0.0, ((c - 16) - z) / 12)) ** 0.8  # the hill eases into the flat of the village
                h = base + int(round(hill * (fade if base == KI_V else 1.0)))
                if village(x, z):
                    h = KI_V
            if cove(x, z) and z > c + 22:
                h = -4
            height[(x, z)] = h
    # the ground: sand on the beach and the shelf, grass with dirt over stone inland, rock on the steep hillside
    for (x, z), h in height.items():
        steep = max(abs(h - height.get((x + dx, z + dz), h)) for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        if h <= 0 or (h == 1 and shore(x, z) > 0.9):
            top, under = ("minecraft:sand", "minecraft:sand") if rnd.random() < 0.93 else ("minecraft:gravel", "minecraft:sand")
        elif steep >= 3 and h > KI_V + 2:
            top = under = rnd.choice(("minecraft:stone", "minecraft:andesite", "minecraft:stone"))
        else:
            top, under = "minecraft:grass_block[snowy=false]", "minecraft:dirt"
        depth = 1 if h < 0 else 3
        for k in range(depth + 1):
            y = g + h - k
            if y >= 0:
                t.set(x, y, z, top if k == 0 else (under if k < 3 else "minecraft:stone"))

    def at(dx, dz):
        return c + dx, c + dz

    def surf(x, z):
        return g + height.get((x, z), 0)

    def pave(x, z, s):
        if (x, z) in height and height[(x, z)] >= 1:
            t.set(x, surf(x, z), z, s)

    V = g + KI_V  # the village's ground layer; people stand on V + 1
    stone_mix = ("minecraft:stone_bricks", "minecraft:stone_bricks", "minecraft:polished_andesite", "minecraft:mossy_stone_bricks",
                 "minecraft:cracked_stone_bricks")
    # ---- the plaza: stone paving with a ring round the statue, cherry trees in the corners, benches, lanterns
    for dx in range(-12, 13):
        for dz in range(-15, 5):
            x, z = at(dx, dz)
            d = math.hypot(dx - KI_STATUE[0], (dz - KI_STATUE[1]) * 1.3)
            s = rnd.choice(stone_mix)
            if 9.0 <= d <= 10.0:
                s = "minecraft:chiseled_stone_bricks" if (dx + dz) % 2 else "minecraft:polished_andesite"
            elif abs(dx) == 12 or dz in (-15, 4):
                s = "minecraft:polished_andesite"
            pave(x, z, s)
    for (dx, dz) in ((-10, -13), (10, -13), (-10, 2), (10, 2)):
        x, z = at(dx, dz)
        for (a, b) in ((0, 0), (1, 0), (0, 1), (1, 1)):
            t.set(x + a, V, z + b, "minecraft:grass_block[snowy=false]")
        tree(t, x, V + 1, z, "cherry", 4, rnd)
    for (dx, dz, f) in ((-6, 2, "north"), (6, 2, "north"), (-11, -6, "east"), (11, -6, "west")):
        x, z = at(dx, dz)
        for k in (-1, 0, 1):
            xx, zz = (x + k, z) if f == "north" else (x, z + k)
            t.set(xx, V + 1, zz, stairs("spruce", f))
    # ---- Kyoshi's statue on a stepped pedestal: four steps, a plinth notched at the front for the plaque
    sx, sz = at(*KI_STATUE)
    for i, (hw, hd) in enumerate(((7, 5), (6, 4), (5, 3), (4, 2))):
        y = V + 1 + i
        zc = sz + 1  # the steps are centred a block in front of the statue
        for x in range(sx - hw, sx + hw + 1):
            for z in range(zc - hd, zc + hd + 1):
                edge = x in (sx - hw, sx + hw) or z in (zc - hd, zc + hd)
                s = ("minecraft:stone_bricks" if (x + z + i) % 3 else "minecraft:mossy_stone_bricks") if edge else "minecraft:polished_andesite"
                if z == zc + hd and abs(x - sx) <= 2:
                    s = stairs("stone_brick", "north")  # the steps up at the front
                t.set(x, y, z, s)
    py = V + 5  # the plinth layer (on the 9 x 5 platform), the pedestal in its middle
    for x in range(sx - 2, sx + 3):
        for z in range(sz - 1, sz + 2):
            if (x, z) == (sx, sz + 1):
                continue  # the notch in front of the plaque
            t.set(x, py, z, "minecraft:chiseled_stone_bricks" if abs(x - sx) == 2 else "minecraft:polished_andesite")
    statue(t, sx, py + 1, sz, "kyoshi_island", "south", height=11, across=2, along=1)
    for x in (sx - 4, sx + 4):  # lanterns on the platform's front corners
        t.set(x, V + 5, sz + 3, LANTERN)
    # ---- the streets: the main street to the harbour, the cross street, lanes; lantern posts along them
    for dz in range(5, 25):
        for dx in range(-2, 3):
            x, z = at(dx, dz)
            if not cove(x, z, 1.0):
                pave(x, z, rnd.choice(stone_mix) if abs(dx) < 2 else "minecraft:polished_andesite")
    for dx in range(-40, 41):
        for dz in (6, 7, 8):
            x, z = at(dx, dz)
            if (x, z) in height and height[(x, z)] == KI_V and shore(x, z) < 0.86:
                pave(x, z, rnd.choice(("minecraft:packed_mud", "minecraft:packed_mud", "minecraft:dirt_path", "minecraft:gravel")))
    for (fx, fz, tx, tz) in ((13, -2, 13, 5), (-14, -12, -14, 5), (-20, -12, -14, -12)):
        for k in range(max(abs(tx - fx), abs(tz - fz)) + 1):
            dx = fx + (tx - fx) * k // max(1, max(abs(tx - fx), abs(tz - fz)))
            dz = fz + (tz - fz) * k // max(1, max(abs(tx - fx), abs(tz - fz)))
            for a in (0, 1):
                x, z = at(dx + (a if fx == tx else 0), dz + (a if fz == tz else 0))
                pave(x, z, "minecraft:dirt_path" if rnd.random() < 0.7 else "minecraft:packed_mud")
    for dx in range(-36, 37, 8):
        for dz in (5, 9):
            x, z = at(dx + (4 if dz == 9 else 0), dz)
            if (x, z) in height and height[(x, z)] == KI_V and shore(x, z) < 0.84 and abs(dx) > 3:
                lamp_post(t, x, V + 1, z)
    for dz in range(10, 24, 6):
        for dx in (-3, 3):
            x, z = at(dx, dz)
            lamp_post(t, x, V + 1, z)
    # ---- the houses
    houses = []
    for (dx, dz, facing, w, d, style, loot) in KI_HOUSES:
        h = ki_house(w, d, style, seed=dx * 7 + dz, loot=loot)
        r = facing_turns(facing)
        tw, td = turned_size(h, r)
        x, z = at(dx, dz)
        stamp(t, h, x - tw // 2, V, z - td // 2, r)
        houses.append((x - tw // 2, z - td // 2, x - tw // 2 + tw - 1, z - td // 2 + td - 1))
    # ---- the dojo and its training yard: sand, straw targets on posts, target blocks, a weapon rack
    dojo = ki_dojo()
    dw, dd = dojo.size[0], dojo.size[2]
    x, z = at(*KI_DOJO)
    stamp(t, dojo, x - dw // 2, V - 1, z - dd // 2)
    yard = (x - 9, z + dd // 2 + 1, x + 9, z + dd // 2 + 6)
    for xx in range(yard[0], yard[2] + 1):
        for zz in range(yard[1], yard[3] + 1):
            edge = xx in (yard[0], yard[2]) or zz in (yard[1], yard[3])
            pave(xx, zz, "minecraft:polished_andesite" if edge else ("minecraft:sand" if (xx + zz) % 4 else "minecraft:gravel"))
    for k, xx in enumerate(range(yard[0] + 3, yard[2] - 1, 4)):
        t.set(xx, V + 1, yard[1] + 2, "minecraft:spruce_fence")
        t.set(xx, V + 2, yard[1] + 2, "minecraft:hay_block[axis=y]" if k % 2 == 0 else "minecraft:target[power=0]")
    for xx in range(yard[0] + 1, yard[0] + 4):
        t.set(xx, V + 1, yard[3] - 1, "minecraft:spruce_fence")
        t.set(xx, V + 2, yard[3] - 1, "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]")
    # ---- the fields west of the plaza: wheat in rows with water channels, a scarecrow, a fence
    fx0, fz0 = at(-37, -16)
    for xx in range(fx0, fx0 + 17):
        for zz in range(fz0, fz0 + 9):
            if (xx, zz) not in height or height[(xx, zz)] != KI_V or shore(xx, zz) > 0.86:
                continue
            if any(a <= xx <= b and e <= zz <= f for (a, e, b, f) in houses):
                continue
            edge = xx in (fx0, fx0 + 16) or zz in (fz0, fz0 + 8)
            if edge:
                t.set(xx, V, zz, "minecraft:coarse_dirt")
                t.set(xx, V + 1, zz, "minecraft:oak_fence")
            elif (zz - fz0) % 4 == 0:
                t.set(xx, V, zz, "minecraft:water")
            else:
                t.set(xx, V, zz, "minecraft:farmland[moisture=7]")
                t.set(xx, V + 1, zz, "minecraft:wheat[age=7]")
    t.set(fx0 + 8, V + 1, fz0 + 2, "minecraft:oak_fence")
    t.set(fx0 + 8, V + 2, fz0 + 2, "minecraft:hay_block[axis=y]")
    t.set(fx0 + 8, V + 3, fz0 + 2, "minecraft:carved_pumpkin[facing=south]")
    t.set(fx0 + 16, V + 1, fz0 + 4, "minecraft:oak_fence_gate[facing=east,in_wall=false,open=false,powered=false]")
    # ---- the harbour: a stone quay round the cove, a pier with bollards and lanterns, a fish stall
    for (x, z), h in list(height.items()):
        if cove(x, z, 1.6) and not cove(x, z) and z > c + 20 and shore(x, z) < 1.0:
            for y in range(g - 4, g + 1):
                t.set(x, y, z, "minecraft:stone_bricks" if y < g else rnd.choice(("minecraft:stone_bricks", "minecraft:polished_andesite")))
            for y in range(g + 1, g + h + 1):
                t.set(x, y, z, AIR)
            height[(x, z)] = 0
    px, pz = at(1, 24)
    for zz in range(pz, pz + 12):
        for xx in (px - 1, px, px + 1):
            for y in range(g - 4, g):
                t.set(xx, y, zz, "minecraft:stone_bricks")
            t.set(xx, g, zz, "minecraft:spruce_planks")
        if (zz - pz) % 4 == 3:
            for xx in (px - 1, px + 1):
                t.set(xx, g + 1, zz, "minecraft:spruce_fence")
    t.set(px - 1, g + 2, pz + 11, LANTERN)
    t.set(px + 1, g + 2, pz + 11, LANTERN)
    sx_, sz_ = at(-7, 23)  # the fish stall: an awning on posts over barrels
    for (a, b) in ((0, 0), (3, 0), (0, 2), (3, 2)):
        t.fill(sx_ + a, surf(sx_, sz_) + 1, sz_ + b, sx_ + a, surf(sx_, sz_) + 2, sz_ + b, "minecraft:spruce_fence")
    for a in range(-1, 5):
        for b in range(-1, 4):
            t.set(sx_ + a, surf(sx_, sz_) + 3, sz_ + b, slab("mud_brick") if a in (-1, 4) or b in (-1, 3) else "minecraft:mud_bricks")
    for a in (1, 2):
        t.set(sx_ + a, surf(sx_, sz_) + 1, sz_ + 1, "minecraft:barrel[facing=up,open=false]")
    t.set(sx_ + 1, surf(sx_, sz_) + 2, sz_ + 1, "minecraft:smoker[facing=south,lit=false]")
    # ---- the lookout on the hill: a small pavilion with a curved roof, a stone path up to it
    hx, hz = hill_at
    top_h = height[(hx, hz)]
    for a in range(-2, 3):
        for b in range(-2, 3):
            t.set(hx + a, g + top_h, hz + b, "minecraft:stone_bricks")
            for y in range(g + top_h + 1, g + top_h + 5):
                t.set(hx + a, y, hz + b, AIR)
    for (a, b) in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
        t.fill(hx + a, g + top_h + 1, hz + b, hx + a, g + top_h + 3, hz + b, "minecraft:stripped_dark_oak_log[axis=y]")
    curved_roof(t, hx - 2, hz - 2, hx + 2, hz + 2, g + top_h + 4, "deepslate_tile", over=1)
    t.set(hx, g + top_h + 3, hz, HANGING_LANTERN)
    zz = hz + 3
    while zz < c - 14:  # steps down the slope towards the plaza
        hh = height.get((hx, zz), KI_V)
        for xx in (hx, hx + 1):
            t.set(xx, g + hh, zz, "minecraft:cobblestone" if rnd.random() < 0.6 else "minecraft:mossy_cobblestone")
        zz += 1
    # ---- trees on the hill and round the edges of the village
    for _ in range(140):
        x, z = rnd.randint(4, S - 5), rnd.randint(4, S - 5)
        h = height.get((x, z))
        if h is None or h < KI_V or (village(x, z) and shore(x, z) < 0.8) or math.hypot(x - hx, z - hz) < 5 or abs(x - hx) <= 2 and z > hz:
            continue
        if t.get(x, g + h + 1, z) is not None or "grass" not in (t.get(x, g + h, z) or ""):
            continue
        kind = rnd.choice(("oak", "oak", "birch", "spruce", "cherry")) if h > KI_V else "oak"
        tree(t, x, g + h + 1, z, kind, rnd.randint(4, 6), rnd)
    # ---- people and boats
    for (dx, dz) in ((KI_DOJO[0] - 4, 3), (KI_DOJO[0] + 2, 4), (KI_DOJO[0] + 6, 2),  # training in the yard
                     (-5, -2), (5, -3), (0, 12), (4, 23)):
        x, z = at(dx, dz)
        t.entity(x + 0.5, surf(x, z) + 1, z + 0.5, npc("kyoshi_warrior"))
    for (dx, dz) in ((-4, 33), (6, 40)):
        x, z = at(dx, dz)
        t.entity(x + 0.5, g - 0.45, z + 0.5, {"id": "minecraft:spruce_boat"})
    return t


def kyoshi_island():
    templates = {"island": ki_island_template()}
    parts = [Part("island", 0, 0, mode="sea", ground=KI_G, fill="minecraft:stone")]
    return templates, parts, 12, {}


# =============================================================================================== air temple: the peak

CALC, SSAND, CSAND = "minecraft:calcite", "minecraft:smooth_sandstone", "minecraft:cut_sandstone"
WARPED = "minecraft:warped_planks"
AT_K = 8  # the peak's skirt: layers under its ground layer
AT_T1, AT_T2, AT_S = 6, 13, 21  # the lower terrace, the upper terrace and the summit, above the ground layer
AT_REACH = (38, 38, 51)  # how far the peak reaches from the summit centre: sides, back (north), front (south)
# the Air Nomad houses on the terraces: (dx, dz) from the summit centre, round (0) or square (1), chest
AT_HOUSES = [(-11, 24, 1, None), (11, 24, 0, "chests/air_temple"), (-12, 36, 0, None), (12, 36, 1, None),
             (-25, 31, 1, "chests/air_temple"), (25, 31, 0, None)]


def at_ground(dx: int, dz: int) -> tuple[int, str] | None:
    """The peak's surface above its ground layer at (dx, dz) from the summit centre, and what it is: the summit (a
    rounded square), its masonry retaining wall, the upper terrace, a rock cliff, the lower terrace, the slope down to
    the ground and the skirt below it. The terraces are widest at the front (south, +z)."""
    dist = math.hypot(dx, dz)
    fr = (max(0.0, dz / dist) ** 1.2) if dist else 0.0
    d0 = (abs(dx) ** 4 + abs(dz) ** 4) ** 0.25
    if d0 <= 18:
        return AT_S, "summit"
    if d0 <= 19:
        return AT_S, "wall"
    d = d0 + 0.7 * math.sin(dx * 0.37 + dz * 0.21) + 0.5 * math.sin(dz * 0.43 - dx * 0.29)
    r_t2 = 22 + 7 * fr
    r_c2 = r_t2 + 2
    r_t1 = r_c2 + 3 + 7 * fr
    r_sl = r_t1 + 4
    if d <= r_t2:
        return AT_T2, "t2"
    if d <= r_c2:
        return int(round(AT_T2 - (d - r_t2) / 2 * (AT_T2 - AT_T1))), "cliff"
    if d <= r_t1:
        return AT_T1, "t1"
    if d <= r_sl:
        return int(round(AT_T1 - (d - r_t1) / 4 * AT_T1)), "slope"
    h = -int((d - r_sl) * 1.6) - 1
    return (h, "skirt") if h >= -AT_K else None


def at_stair(dz: int) -> int | None:
    """The height of the grand staircase up the front of the peak (5 wide at dx -2..2) at dz from the summit centre."""
    if dz <= 18:
        return None
    if dz <= 26:
        return AT_S - (dz - 18)
    if dz <= 29:
        return AT_T2
    if dz <= 36:
        return AT_T2 - (dz - 29)
    if dz <= 41:
        return AT_T1
    if dz <= 47:
        return AT_T1 - (dz - 41)
    return None


def cone_roof(t: Template, cx: int, cz: int, y: int, r: float, finial: bool = True) -> int:
    """A conical roof of teal planks with stair edges, round about (cx, cz), from layer y; a gold point on top."""
    k = 0
    while r - k * 0.9 >= 0.7:
        cells = set(disc(r - k * 0.9))
        for (a, b) in cells:
            if any((a + da, b + db) not in cells for da, db in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                f = ("west" if a > 0 else "east") if abs(a) >= abs(b) else ("north" if b > 0 else "south")
                t.set(cx + a, y + k, cz + b, stairs("warped", f))
            else:
                t.set(cx + a, y + k, cz + b, WARPED)
        k += 1
    t.set(cx, y + k, cz, WARPED)
    if finial:
        t.set(cx, y + k + 1, cz, GOLD)
        t.set(cx, y + k + 2, cz, "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]")
    return y + k


def round_tower(t: Template, cx: int, cz: int, y0: int, r: float, h: int, door: tuple[int, int] | None, windows: tuple = (3, 9)):
    """A round tower of pale stone: walls of calcite with sandstone bands, floor at y0 - 1, open inside up to y0 + h - 1,
    narrow windows of blue glass at the four points, a doorway towards `door` (a unit step)."""
    for (a, b) in disc(r):
        d = math.hypot(a, b)
        t.set(cx + a, y0 - 1, cz + b, CALC if d > r - 1.05 else (SSAND if (a + b) % 2 else CALC))
        for y in range(y0, y0 + h):
            if d > r - 1.05:
                t.set(cx + a, y, cz + b, SSAND if (y - y0) % 6 == 0 or y == y0 + h - 1 else CALC)
            else:
                t.set(cx + a, y, cz + b, AIR)
    ri = int(math.floor(r))
    for (a, b) in ((ri, 0), (-ri, 0), (0, ri), (0, -ri)):
        if door and (a, b) == (door[0] * ri, door[1] * ri):
            for y in range(y0, y0 + 3):
                t.set(cx + a, y, cz + b, AIR)
            continue
        for wy in windows:
            if wy + 1 < h - 1:
                t.set(cx + a, y0 + wy, cz + b, "minecraft:light_blue_stained_glass_pane")
                t.set(cx + a, y0 + wy + 1, cz + b, "minecraft:light_blue_stained_glass_pane")


def nomad_house(variant: int, seed: int, loot: str | None = None) -> Template:
    """An Air Nomad house, door south (+z), floor layer 0: a round hut of calcite with a teal cone (0) or a square house
    with a curled teal roof (1); inside a bed, cushions, a candle, a barrel, maybe a chest."""
    t = Template(11, 14, 11)
    c = 5
    if variant == 0:
        round_tower(t, c, c, 1, 3.6, 4, (0, 1), windows=(1,))
        cone_roof(t, c, c, 5, 4.6, finial=False)
        t.set(c, 1, c - 2, "minecraft:orange_bed[facing=north,occupied=false,part=head]")
        t.set(c, 1, c - 1, "minecraft:orange_bed[facing=north,occupied=false,part=foot]")
        t.set(c - 2, 1, c, "minecraft:barrel[facing=up,open=false]")
        t.set(c - 2, 2, c, "minecraft:candle[candles=3,lit=true,waterlogged=false]")
        t.set(c + 2, 1, c, chest(loot, "west")[0] if loot else "minecraft:yellow_carpet", chest(loot, "west")[1] if loot else None)
        t.set(c + 1, 1, c + 1, "minecraft:orange_carpet")
    else:
        x0, z0, x1, z1 = 2, 2, 8, 8
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                t.set(x, 0, z, SSAND if x in (x0, x1) or z in (z0, z1) else CALC)
                edge = x in (x0, x1) or z in (z0, z1)
                corner = x in (x0, x1) and z in (z0, z1)
                for y in range(1, 5):
                    if not edge:
                        t.set(x, y, z, AIR)
                    else:
                        t.set(x, y, z, CSAND if corner or y == 4 else (SSAND if y == 1 else CALC))
        for (x, z) in ((c, z0), (x0, c), (x1, c)):
            t.set(x, 2, z, "minecraft:light_blue_stained_glass_pane")
        t.set(c, 1, z1, AIR)
        t.set(c, 2, z1, AIR)
        curved_roof(t, x0, z0, x1, z1, 5, "warped", over=1, ceiling="minecraft:birch_planks")
        t.set(x0 + 1, 1, z0 + 1, "minecraft:yellow_bed[facing=north,occupied=false,part=head]")
        t.set(x0 + 1, 1, z0 + 2, "minecraft:yellow_bed[facing=north,occupied=false,part=foot]")
        t.set(x1 - 1, 1, z0 + 1, "minecraft:barrel[facing=up,open=false]")
        t.set(x1 - 1, 2, z0 + 1, LANTERN)
        if loot:
            st, nbt = chest(loot, "west")
            t.set(x1 - 1, 1, z0 + 3, st, nbt)
        t.set(c, 1, c, "minecraft:orange_carpet")
        t.set(c + 1, 1, c, "minecraft:yellow_carpet")
        t.set(x0 + 1, 1, z1 - 1, "minecraft:potted_azalea_bush")
    t.set(c, 0, c + 4, SSAND)  # the doorstep
    t.set(c - 1, 0, c + 4, CSAND)
    t.set(c + 1, 0, c + 4, CSAND)
    return t


def at_peak() -> Template:
    """The temple mountain (a natural part, ground layer AT_K): a peak of rock with two terraces on its front and a
    masonry platform on top. The temple: a tall round main tower with a balcony hung with bells and a teal cone, a
    prayer hall before it, four corner towers, a courtyard with a bell pavilion and garden beds, the sky bison stable
    on the east (open to the cliff for the bison) and an orchard with a pond on the west, a gateway at the head of the
    grand staircase. Six Air Nomad houses stand on the terraces along paths. Six Air Nomads, three chests."""
    rnd = random.Random(48)
    side, back, front = AT_REACH
    W, D = 2 * side + 1, back + front + 1
    cx, cz = side, back
    K = AT_K
    P = K + AT_S  # the summit's surface layer; people stand on P + 1
    t = Template(W, P + 33, D)
    rock = ("minecraft:stone", "minecraft:stone", "minecraft:andesite", "minecraft:stone", "minecraft:tuff", "minecraft:diorite")
    hmap: dict = {}
    for x in range(W):
        for z in range(D):
            g = at_ground(x - cx, z - cz)
            if g:
                hmap[(x, z)] = g
    # flat pads under the houses (their terrace's height), the grand staircase
    pads = {}
    for (dx, dz, _v, _l) in AT_HOUSES:
        level = AT_T2 if dz < 29 else AT_T1
        for a in range(-5, 6):
            for b in range(-5, 6):
                pads[(cx + dx + a, cz + dz + b)] = level
                hmap[(cx + dx + a, cz + dz + b)] = (level, "t2" if level == AT_T2 else "t1")
    for z in range(D):
        hs = at_stair(z - cz)
        if hs is None:
            continue
        for x in range(cx - 3, cx + 4):
            hmap[(x, z)] = (hs, "stair")
    # the ground: grass over dirt on the terraces, bare rock on the cliffs, masonry on the summit's wall
    for (x, z), (h, kind) in hmap.items():
        y = K + h
        nb = [hmap.get((x + a, z + b), (h, kind))[0] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))]
        steep = max(abs(h - n) for n in nb)
        if kind == "wall":
            for yy in range(K + AT_T2 - 3, y + 1):
                t.set(x, yy, z, CALC if (yy - K) % 4 == 0 else SSAND)
            continue
        if kind == "stair":
            for yy in range(y - 4, y + 1):
                t.set(x, yy, z, CSAND)
            continue
        if kind in ("cliff", "skirt") or (kind == "slope" and steep >= 2):
            for yy in range(y - 4, y + 1):
                t.set(x, yy, z, rnd.choice(rock))
            if kind == "skirt" and steep <= 1 and rnd.random() < 0.5:
                t.set(x, y, z, "minecraft:grass_block[snowy=false]")
            continue
        t.set(x, y, z, "minecraft:grass_block[snowy=false]")
        t.set(x, y - 1, z, "minecraft:dirt")
        t.set(x, y - 2, z, "minecraft:dirt")
        t.set(x, y - 3, z, rnd.choice(rock))
        # clear the mountain above the terraces and the summit (natural ground higher than the peak is cut away)
        if kind in ("summit", "t1", "t2", "slope"):
            for yy in range(y + 1, y + 9):
                t.set(x, yy, z, AIR)
    # rock outcrops on the cliffs and boulders on the terraces' edges
    for _ in range(60):
        x, z = rnd.randrange(W), rnd.randrange(D)
        if hmap.get((x, z), (0, ""))[1] == "cliff" and abs(x - cx) > 4:
            h = hmap[(x, z)][0]
            t.set(x, K + h + 1, z, rnd.choice(rock))
    # ---- the grand staircase: cut sandstone steps, balustrades with lanterns
    for z in range(D):
        hs = at_stair(z - cz)
        if hs is None:
            continue
        nxt = at_stair(z - cz - 1)
        nxt = AT_S if nxt is None else nxt
        for x in range(cx - 2, cx + 3):
            t.set(x, K + hs, z, stairs("sandstone", "north") if nxt > hs else SSAND)
            for yy in range(K + hs + 1, K + hs + 5):
                t.set(x, yy, z, AIR)
        for x in (cx - 3, cx + 3):
            t.set(x, K + hs, z, CSAND)
            t.set(x, K + hs + 1, z, "minecraft:sandstone_wall")
            if (z - cz) % 6 == 0:
                t.set(x, K + hs + 1, z, "minecraft:chiseled_sandstone")
                t.set(x, K + hs + 2, z, LANTERN)
    # ---- the houses on the terraces, paths along the terraces to their doors, lanterns, trees, flowers
    for (dx, dz, variant, loot) in AT_HOUSES:
        level = pads[(cx + dx, cz + dz)]
        h = nomad_house(variant, seed=dx * 3 + dz, loot=loot)
        stamp(t, h, cx + dx - 5, K + level, cz + dz - 5)

    def path(x0, z0, x1, z1, level):
        n = max(abs(x1 - x0), abs(z1 - z0))
        for i in range(n + 1):
            x = x0 + round((x1 - x0) * i / max(1, n))
            z = z0 + round((z1 - z0) * i / max(1, n))
            for a in (0, 1):
                xx, zz = (x, z + a) if abs(x1 - x0) >= abs(z1 - z0) else (x + a, z)
                if hmap.get((xx, zz), (None,))[0] == level and t.get(xx, K + level, zz) in ("minecraft:grass_block[snowy=false]",):
                    t.set(xx, K + level, zz, "minecraft:gravel" if rnd.random() < 0.3 else "minecraft:dirt_path")

    path(cx - 17, cz + 29, cx + 17, cz + 29, AT_T2)
    path(cx - 17, cz + 41, cx + 17, cz + 41, AT_T1)
    for sgn in (-1, 1):
        path(cx + sgn * 17, cz + 41, cx + sgn * 25, cz + 37, AT_T1)
    for (dx, dz, level) in ((-6, 29, AT_T2), (6, 29, AT_T2), (-18, 29, AT_T2), (18, 29, AT_T2), (-6, 41, AT_T1), (6, 41, AT_T1),
                            (-19, 40, AT_T1), (19, 40, AT_T1)):
        x, z = cx + dx, cz + dz + 1
        if hmap.get((x, z), (None,))[0] == level and t.get(x, K + level + 1, z) in (None, AIR):
            t.set(x, K + level + 1, z, "minecraft:sandstone_wall")
            t.set(x, K + level + 2, z, LANTERN)
    for _ in range(90):  # trees and flowers on the terraces, away from the houses, paths and stairs
        x, z = rnd.randrange(W), rnd.randrange(D)
        h, kind = hmap.get((x, z), (None, ""))
        if kind not in ("t1", "t2") or (x, z) in pads or abs(x - cx) <= 4:
            continue
        if t.get(x, K + h, z) != "minecraft:grass_block[snowy=false]" or t.get(x, K + h + 1, z) not in (None, AIR):
            continue
        if rnd.random() < 0.25 and all((x + a, z + b) not in pads for a in range(-3, 4) for b in range(-3, 4)):
            tree(t, x, K + h + 1, z, rnd.choice(("azalea", "birch", "oak")), rnd.randint(3, 5), rnd)
        else:
            t.set(x, K + h + 1, z, rnd.choice(("minecraft:allium", "minecraft:cornflower", "minecraft:azure_bluet", "minecraft:oxeye_daisy",
                                               "minecraft:short_grass", "minecraft:short_grass")))
    at_temple(t, cx, cz, P, rnd)
    # the nomads: two on the terraces (the others are in the temple)
    t.entity(cx + 7.5, K + AT_T2 + 1, cz + 29.5, npc("air_nomad"))
    t.entity(cx - 6.5, K + AT_T1 + 1, cz + 41.5, npc("air_nomad"))
    return t


def at_temple(t: Template, cx: int, cz: int, P: int, rnd: random.Random):
    """The temple on the summit (surface layer P), laid out round the summit centre (cx, cz); see at_peak."""
    def at(dx, dz):
        return cx + dx, cz + dz

    def d0(dx, dz):
        return (abs(dx) ** 4 + abs(dz) ** 4) ** 0.25

    # paving: calcite with sandstone lines in the courtyard and on the walks, grass in the gardens
    for dx in range(-18, 19):
        for dz in range(-18, 19):
            if d0(dx, dz) > 18:
                continue
            x, z = at(dx, dz)
            garden = (dx <= -10 and -8 <= dz <= 7) or (abs(dx) >= 6 and 8 <= dz <= 15)
            if garden:
                continue
            t.set(x, P, z, SSAND if (dx % 4 == 0 or dz % 4 == 0) else CALC)
    for dz in range(5, 19):  # the walk from the gateway to the hall: orange and yellow
        for dx in (-1, 0, 1):
            x, z = at(dx, dz)
            t.set(x, P, z, "minecraft:yellow_terracotta" if dx == 0 else "minecraft:orange_terracotta")
    # the parapet round the platform's edge, posts with lanterns, open at the stairs
    for dx in range(-19, 20):
        for dz in range(-19, 20):
            dd = d0(dx, dz)
            if 17.0 < dd <= 18.0 and not (dz > 0 and abs(dx) <= 2):
                x, z = at(dx, dz)
                post = (dx + dz) % 7 == 0
                t.set(x, P + 1, z, "minecraft:chiseled_sandstone" if post else "minecraft:sandstone_wall")
                if post:
                    t.set(x, P + 2, z, LANTERN)
    # the gateway at the head of the stairs: two pillars, a lintel with a little teal roof, orange banners
    for dx in (-3, 3):
        x, z = at(dx, 17)
        t.fill(x, P + 1, z, x, P + 6, z, CSAND)
        t.set(x, P + 1, z, "minecraft:chiseled_sandstone")
    for dx in range(-4, 5):
        x, z = at(dx, 17)
        t.set(x, P + 7, z, SSAND if abs(dx) < 4 else CSAND)
        t.set(x, P + 8, z, stairs("warped", "south") if abs(dx) < 4 else stairs("warped", "east" if dx < 0 else "west"))
    for dx in (-3, 3):
        x, z = at(dx, 18)
        t.set(x, P + 5, z, "minecraft:orange_wall_banner[facing=south]")
    # ---- the prayer hall
    hx0, hz0, hx1, hz1 = cx - 7, cz - 3, cx + 7, cz + 5
    for x in range(hx0, hx1 + 1):
        for z in range(hz0, hz1 + 1):
            edge = x in (hx0, hx1) or z in (hz0, hz1)
            t.set(x, P, z, SSAND if edge else (CALC if (x + z) % 2 else "minecraft:white_terracotta"))
            for y in range(P + 1, P + 6):
                if not edge:
                    t.set(x, y, z, AIR)
                    continue
                k = (x - hx0) if z in (hz0, hz1) else (z - hz0)
                post = (x in (hx0, hx1) and z in (hz0, hz1)) or k % 3 == 0
                t.set(x, y, z, CSAND if post or y == P + 5 else (SSAND if y == P + 1 else CALC))
            k = (x - hx0) if z in (hz0, hz1) else (z - hz0)
            if edge and k % 3 == 2 and not (z == hz1 and abs(x - cx) <= 2):
                t.fill(x, P + 2, z, x, P + 3, z, "minecraft:light_blue_stained_glass_pane")
    t.fill(cx - 1, P + 1, hz1, cx + 1, P + 3, hz1, AIR)  # the doorway
    curved_roof(t, hx0, hz0, hx1, hz1, P + 6, "warped", over=2, ceiling="minecraft:birch_planks")
    for dz in range(-2, 5):  # inside: a carpet to the shrine, cushions, candles, lanterns, the shrine with the air sign
        x, z = at(0, dz)
        t.set(x, P + 1, z, "minecraft:orange_carpet")
    for (dx, dz) in ((-3, 0), (3, 0), (-3, 3), (3, 3), (-5, 1), (5, 1)):
        x, z = at(dx, dz)
        t.set(x, P + 1, z, "minecraft:yellow_carpet")
    t.set(cx - 1, P + 1, hz0 + 1, slab("smooth_sandstone", "top"))
    t.set(cx + 1, P + 1, hz0 + 1, slab("smooth_sandstone", "top"))
    t.set(cx - 1, P + 2, hz0 + 1, "minecraft:white_candle[candles=4,lit=true,waterlogged=false]")
    t.set(cx + 1, P + 2, hz0 + 1, "minecraft:white_candle[candles=4,lit=true,waterlogged=false]")
    for (a, b) in ((0, 0), (1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1), (0, -1), (1, -1), (2, -1), (2, 0)):
        t.set(cx + a, P + 3 + b, hz0 + 1, "minecraft:orange_terracotta" if (a, b) != (0, 0) else "minecraft:yellow_terracotta")
    for (dx, dz) in ((-4, 1), (4, 1), (-4, 4), (4, 4)):
        t.set(cx + dx, P + 5, cz + dz, HANGING_LANTERN)
    st, nbt = chest("chests/air_temple", "east")
    t.set(hx0 + 1, P + 1, hz0 + 4, st, nbt)
    t.set(hx0 + 1, P + 1, hz0 + 5, "minecraft:barrel[facing=up,open=false]")
    # ---- the main tower behind the hall: a door from the hall, a floor halfway up, a ladder to the bell balcony
    tx, tz = at(0, -9)
    round_tower(t, tx, tz, P + 1, 5.5, 16, (0, 1), windows=(3, 10))
    t.set(tx, P + 1, cz - 3, AIR)
    t.set(tx, P + 2, cz - 3, AIR)
    for (a, b) in disc(4.4):
        t.set(tx + a, P + 8, tz + b, "minecraft:birch_planks")
        t.set(tx + a, P + 16, tz + b, SSAND)
    for y in range(P + 1, P + 17):
        t.set(tx, y, tz - 4, "minecraft:ladder[facing=south,waterlogged=false]")
    t.set(tx, P + 16, tz - 5, AIR)
    t.set(tx, P + 17, tz - 5, AIR)
    for (a, b) in disc(7.0):  # the balcony: full sandstone (the bells hang under it), a railing
        d = math.hypot(a, b)
        if 4.4 < d <= 7.0:
            t.set(tx + a, P + 16, tz + b, SSAND if (a, b) != (0, -5) else AIR)
            if d > 6.0:
                t.set(tx + a, P + 17, tz + b, "minecraft:sandstone_wall")
    t.set(tx, P + 16, tz - 5, "minecraft:ladder[facing=south,waterlogged=false]")
    for (a, b) in ((6, 0), (-6, 0), (0, 6), (4, 4), (-4, 4), (4, -4), (-4, -4)):
        t.set(tx + a, P + 15, tz + b, "minecraft:bell[attachment=ceiling,facing=north,powered=false]")
    round_tower(t, tx, tz, P + 17, 3.6, 5, (0, 1), windows=(2,))
    for (a, b) in disc(2.6):
        t.set(tx + a, P + 16, tz + b, CALC)
    cone_roof(t, tx, tz, P + 22, 5.6)
    t.set(tx, P + 7, tz + 2, HANGING_LANTERN)
    t.set(tx, P + 21, tz, HANGING_LANTERN)
    t.set(tx + 2, P + 1, tz - 2, "minecraft:white_candle[candles=3,lit=true,waterlogged=false]")
    t.set(tx - 2, P + 1, tz - 2, "minecraft:white_candle[candles=3,lit=true,waterlogged=false]")
    # ---- the courtyard: the bell pavilion, garden beds with flowering trees
    bx, bz = at(0, 11)
    for (a, b) in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
        t.fill(bx + a, P + 1, bz + b, bx + a, P + 4, bz + b, "minecraft:stripped_birch_log[axis=y]")
    curved_roof(t, bx - 2, bz - 2, bx + 2, bz + 2, P + 5, "warped", over=1, ceiling="minecraft:birch_planks")
    t.set(bx, P + 4, bz, "minecraft:bell[attachment=ceiling,facing=south,powered=false]")
    for (a, b) in disc(1.5):
        t.set(bx + a, P, bz + b, "minecraft:yellow_terracotta" if (a + b) % 2 else "minecraft:orange_terracotta")
    for sx in (-1, 1):
        for (dz0, dz1) in ((8, 15),):
            for dx in range(6, 9):
                for dz in range(dz0, dz1 + 1):
                    x, z = at(sx * dx, dz)
                    t.set(x, P, z, "minecraft:grass_block[snowy=false]")
                    t.set(x, P + 1, z, rnd.choice(("minecraft:allium", "minecraft:pink_tulip", "minecraft:oxeye_daisy", AIR)))
            x, z = at(sx * 7, 11)
            t.set(x, P + 1, z, AIR)
            tree(t, x, P + 1, z, "azalea", 3, rnd)
    # ---- the sky bison stable on the east side, open to the cliff
    sx0, sz0, sx1, sz1 = cx + 10, cz - 8, cx + 16, cz + 7
    for x in range(sx0, sx1 + 1):
        for z in range(sz0, sz1 + 1):
            t.set(x, P, z, "minecraft:spruce_planks" if x < sx1 else SSAND)
            wall = x == sx0 or z in (sz0, sz1)
            for y in range(P + 1, P + 6):
                if wall and x < sx1:
                    post = z in (sz0, sz1) and x == sx0 or (x == sx0 and (z - sz0) % 5 == 0)
                    t.set(x, y, z, "minecraft:stripped_birch_log[axis=y]" if post else (CALC if y > P + 1 else SSAND))
                elif x == sx1 and z in (sz0, sz1, sz0 + 5, sz0 + 10):
                    t.set(x, y, z, "minecraft:stripped_birch_log[axis=y]")
                else:
                    t.set(x, y, z, AIR)
    curved_roof(t, sx0, sz0, sx1, sz1, P + 6, "warped", over=1, ceiling="minecraft:birch_planks")
    for z in range(sz0 + 1, sz1):
        if (z - sz0) % 3 == 0:
            t.set(sx0 + 1, P + 1, z, "minecraft:water_cauldron[level=3]")
        elif (z - sz0) % 3 == 1:
            t.set(sx0 + 1, P + 1, z, "minecraft:hay_block[axis=y]")
            t.set(sx0 + 1, P + 2, z, "minecraft:hay_block[axis=y]" if z % 2 else AIR)
        else:
            t.set(sx0 + 2, P + 1, z, "minecraft:hay_block[axis=x]")
    for z in range(sz0 + 2, sz1 - 1):
        for x in range(sx0 + 3, sx1):
            t.set(x, P + 1, z, "minecraft:orange_carpet" if (x + z) % 3 else "minecraft:yellow_carpet")
    t.set(sx0 + 3, P + 5, cz, HANGING_LANTERN)
    # ---- the orchard on the west side: fruit trees, a pond with lilies, flowers, stone lanterns
    for dx in range(-16, -9):
        for dz in range(-8, 8):
            x, z = at(dx, dz)
            if d0(dx, dz) > 17:
                continue
            t.set(x, P, z, "minecraft:grass_block[snowy=false]")
    for (a, b) in disc(1.8):
        x, z = at(-13 + a, 0 + b)
        t.set(x, P - 1, z, "minecraft:clay")
        t.set(x, P, z, "minecraft:water")
    x, z = at(-13, 1)
    t.set(x, P + 1, z, "minecraft:lily_pad")
    for (dx, dz) in ((-14, -6), (-11, 5), (-15, 4), (-11, -5)):
        x, z = at(dx, dz)
        tree(t, x, P + 1, z, "azalea", 3, rnd)
    for (dx, dz) in ((-10, -2), (-10, 3)):
        x, z = at(dx, dz)
        t.set(x, P + 1, z, "minecraft:sandstone_wall")
        t.set(x, P + 2, z, LANTERN)
    # ---- the corner towers, doors towards the centre
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = at(12 * sx, 12 * sz)
            door = (-sx, 0)
            round_tower(t, x, z, P + 1, 3.6, 9, door, windows=(4,))
            cone_roof(t, x, z, P + 10, 4.6)
            t.set(x, P + 1, z, LANTERN)
    # the nomads in the temple
    for (dx, dz) in ((-4, 8), (4, 14), (3, 1), (13, -2)):
        x, z = at(dx, dz)
        t.entity(x + 0.5, P + 1, z + 0.5, npc("air_nomad"))


# =============================================================================================== air temple: the holy cave

SANCT_STONE, SANCT_BRICKS, SANCT_TILES = "avatarbending:sanctuary_stone", "avatarbending:sanctuary_bricks", "avatarbending:sanctuary_tiles"


def sanct_pillar(axis: str = "y") -> str:
    return f"avatarbending:sanctuary_pillar[axis={axis}]"


# the holy cave template (cave part): the sanctuary's room, its shell, the doors, the passage
SC_W = 66
SC_ROOM = (3, 62, 2, 18, 3, 62)  # interior x0, x1, y0, y1, z0, z1 (people stand on y 2; the chapels are a step up)
SC_G = 24  # the cave part's ground layer
SC_DOOR = (29, 2, 63)  # the left hinge (visitor's left; the doors face south, out to the passage)
SC_SPIRAL = (33, 83)  # the centre of the spiral stair
# each section: its corner of the room, the order of its statues, and its colours and materials
SC_ELEMENTS = {
    "air": dict(corner=(-1, -1), statues=("aang", "yangchen", "dawa", "lhamo"),
                floor=(CALC, SSAND, "minecraft:yellow_terracotta"), pillar="minecraft:quartz_pillar[axis=y]", beam="minecraft:smooth_quartz",
                glass="yellow", carpets=("yellow", "orange", "white"), banners=("orange", "yellow"), candle="yellow_candle",
                light="minecraft:ochre_froglight", rail="minecraft:sandstone_wall", step="smooth_sandstone", top="minecraft:chiseled_sandstone"),
    "water": dict(corner=(1, -1), statues=("korra", "kuruk", "siku", "taqqiq"),
                  floor=("minecraft:prismarine_bricks", "minecraft:dark_prismarine", "minecraft:light_blue_terracotta"),
                  pillar="minecraft:dark_prismarine", beam="minecraft:prismarine_bricks", glass="light_blue", carpets=("light_blue", "blue", "cyan"),
                  banners=("blue", "light_blue"), candle="light_blue_candle", light="minecraft:sea_lantern", rail="minecraft:prismarine_wall",
                  step="prismarine_brick", top="minecraft:prismarine_bricks"),
    "earth": dict(corner=(1, 1), statues=("kyoshi", "salai", "bao_shan", "lan_yue"),
                  floor=("minecraft:mossy_stone_bricks", "minecraft:polished_andesite", "minecraft:green_terracotta"),
                  pillar="minecraft:mossy_stone_bricks", beam="minecraft:green_terracotta", glass="lime", carpets=("green", "lime", "brown"),
                  banners=("green", "lime"), candle="green_candle", light="minecraft:verdant_froglight", rail="minecraft:mossy_stone_brick_wall",
                  step="mossy_stone_brick", top="minecraft:chiseled_stone_bricks"),
    "fire": dict(corner=(-1, 1), statues=("roku", "szeto", "hoshen", "ryuka"),
                 floor=("minecraft:polished_blackstone_bricks", RNB, "minecraft:gilded_blackstone"), pillar="minecraft:polished_basalt[axis=y]",
                 beam=RNB, glass="red", carpets=("red", "orange", "black"), banners=("red", "orange"), candle="red_candle",
                 light="minecraft:shroomlight", rail="minecraft:polished_blackstone_brick_wall", step="polished_blackstone_brick",
                 top="minecraft:chiseled_polished_blackstone"),
}


def sc_statue_spots(corner: tuple[int, int]) -> list[tuple[int, int, str]]:
    """The four statue columns of the section in a corner of the room: two along the end wall and two along the side
    wall, each looking away from its wall into the section. (x, z, facing)."""
    x0, x1, _y0, _y1, z0, z1 = SC_ROOM
    sx, sz = corner

    def mx(x):
        return x if sx < 0 else x0 + x1 - x

    def mz(z):
        return z if sz < 0 else z0 + z1 - z

    along_end = "south" if sz < 0 else "north"
    along_side = "east" if sx < 0 else "west"
    return [(mx(12), mz(7), along_end), (mx(20), mz(7), along_end), (mx(7), mz(12), along_side), (mx(7), mz(20), along_side)]


def sc_section(t: Template, name: str, rnd: random.Random):
    """One section of the sanctuary in its corner: a floor raised a step in the element's stones, a colonnade with a
    glass screen and banners parting it from the central aisles (open in the middle of each side), the four statues on
    their daises with candles and a glowing window of the element's glass behind each, lanterns, and a feature in the
    corner: wind bells (air), a pool with a sea lantern (water), a rock garden with a green crystal (earth), a great
    brazier (fire)."""
    e = SC_ELEMENTS[name]
    x0, x1, y0, _y1, z0, z1 = SC_ROOM
    sx, sz = e["corner"]
    # the section's square and its two open sides (towards the aisles)
    ax0, ax1 = (x0, 24) if sx < 0 else (41, x1)
    az0, az1 = (z0, 24) if sz < 0 else (41, z1)
    bx = 24 if sx < 0 else 41  # the colonnade's line along z
    bz = 24 if sz < 0 else 41  # and along x
    f1, f2, f3 = e["floor"]
    for x in range(ax0, ax1 + 1):
        for z in range(az0, az1 + 1):
            ring = max(abs(x - (ax0 + ax1) / 2), abs(z - (az0 + az1) / 2))
            s = f1
            if (x + z) % 4 == 0:
                s = f2
            if ring in (4.5, 5.5) or (x - z) % 9 == 0 and ring < 8:
                s = f3
            t.set(x, y0, z, s)
    # the colonnade: pillars to the ceiling, an architrave, a glass screen above it, a low rail between the pillars
    for i in range(22):
        for (x, z) in (((bx, az0 + i) if sz < 0 else (bx, az1 - i)), ((ax0 + i, bz) if sx < 0 else (ax1 - i, bz))):
            k = i
            opening = 7 <= k <= 14
            pillar = k in (1, 6, 15, 20) or k == 21
            if pillar:
                t.fill(x, y0 + 1, z, x, 18, z, e["pillar"])
                t.set(x, 13, z, e["top"])
            else:
                if not opening:
                    t.set(x, y0 + 1, z, e["rail"])
                t.set(x, 14, z, e["beam"])
                for y in range(15, 19):
                    t.set(x, y, z, f"minecraft:{e['glass']}_stained_glass_pane")
    for k in range(7, 15):  # the step up into the section at each opening
        x, z = ((bx + (1 if sx < 0 else -1)), (az0 + k if sz < 0 else az1 - k))
        t.set(x, y0, z, stairs(e["step"], "west" if sx < 0 else "east"))
        x, z = ((ax0 + k if sx < 0 else ax1 - k), (bz + (1 if sz < 0 else -1)))
        t.set(x, y0, z, stairs(e["step"], "north" if sz < 0 else "south"))
    # banners on the pillars beside the openings, on both faces
    for k, col in ((6, e["banners"][0]), (15, e["banners"][1])):
        px, pz = bx, (az0 + k if sz < 0 else az1 - k)
        out = 1 if sx < 0 else -1
        t.set(px + out, 12, pz, f"minecraft:{col}_wall_banner[facing={'east' if out > 0 else 'west'}]")
        t.set(px - out, 12, pz, f"minecraft:{col}_wall_banner[facing={'west' if out > 0 else 'east'}]")
        px, pz = (ax0 + k if sx < 0 else ax1 - k), bz
        out = 1 if sz < 0 else -1
        t.set(px, 12, pz + out, f"minecraft:{col}_wall_banner[facing={'south' if out > 0 else 'north'}]")
        t.set(px, 12, pz - out, f"minecraft:{col}_wall_banner[facing={'north' if out > 0 else 'south'}]")
    # the statues on their daises, candles on the corners, a glowing window behind each
    for (x, z, facing), sid in zip(sc_statue_spots((sx, sz)), e["statues"]):
        for a in range(-2, 3):
            for b in range(-2, 3):
                if abs(a) == 2 and abs(b) == 2:
                    t.set(x + a, y0 + 1, z + b, e["top"])
                elif abs(a) == 2 or abs(b) == 2:
                    face = "east" if a == -2 else "west" if a == 2 else "south" if b == -2 else "north"
                    t.set(x + a, y0 + 1, z + b, stairs(e["step"], face))
                else:
                    t.set(x + a, y0 + 1, z + b, e["top"] if (a, b) != (0, 0) else f2)
        for (a, b) in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
            t.set(x + a, y0 + 2, z + b, f"minecraft:{e['candle']}[candles=4,lit=true,waterlogged=false]")
        statue(t, x, y0 + 3, z, sid, facing, height=8)
        fx, fz = FACING_VEC[facing]
        wx, wz = x - 3 * fx, z - 3 * fz  # the window on the wall behind
        bx2, bz2 = x - 4 * fx, z - 4 * fz
        for k in (-1, 0, 1):
            for y in range(y0 + 4, y0 + 9):
                px, pz = (wx + k, wz) if fx == 0 else (wx, wz + k)
                qx, qz = (bx2 + k, bz2) if fx == 0 else (bx2, bz2 + k)
                t.set(qx, y, qz, e["light"])
                t.set(px, y, pz, f"minecraft:{e['glass']}_stained_glass")
    # lanterns hanging from the ceiling on wall posts (a hanging lantern holds on to them) over the section's open floor
    for (a, b) in ((14, 14), (20, 14), (14, 20), (20, 20)):
        x = a if sx < 0 else x0 + x1 - a
        z = b if sz < 0 else z0 + z1 - b
        t.set(x, 18, z, e["rail"])
        t.set(x, 17, z, e["rail"])
        t.set(x, 16, z, HANGING_LANTERN if name != "water" else SOUL_HANGING)
    # carpets in the open floor: a ring of the element's colours
    cxs, czs = (17 if sx < 0 else x0 + x1 - 17), (17 if sz < 0 else z0 + z1 - 17)
    for (a, b) in disc(3.5):
        d = math.hypot(a, b)
        col = e["carpets"][0] if d > 2.5 else e["carpets"][1] if d > 1.2 else e["carpets"][2]
        t.set(cxs + a, y0 + 1, czs + b, f"minecraft:{col}_carpet")
    # the corner feature
    fxc, fzc = (6 if sx < 0 else x0 + x1 - 6), (6 if sz < 0 else z0 + z1 - 6)
    if name == "air":  # a round meditation stone under wind bells hanging from the ceiling
        for (a, b) in disc(2.2):
            t.set(fxc + a, y0 + 1, fzc + b, SSAND if math.hypot(a, b) > 1.2 else "minecraft:yellow_terracotta")
        t.set(fxc, y0 + 2, fzc, "minecraft:orange_carpet")
        for (a, b) in ((-2, 0), (2, 0), (0, -2), (0, 2)):
            t.set(fxc + a, y0 + 2, fzc + b, "minecraft:white_candle[candles=4,lit=true,waterlogged=false]")
        for (a, b) in ((-1, -1), (1, 1), (1, -1), (-1, 1), (0, 0)):
            t.set(fxc + a, 18, fzc + b, "minecraft:bell[attachment=ceiling,facing=north,powered=false]")
    elif name == "water":  # a pool round a column with a sea lantern, lily pads
        for (a, b) in disc(2.5):
            d = math.hypot(a, b)
            t.set(fxc + a, y0 + 1, fzc + b, "minecraft:prismarine_bricks" if d > 1.6 else "minecraft:water")
        t.set(fxc, y0 + 1, fzc, "minecraft:sea_lantern")
        t.set(fxc + 1, y0 + 2, fzc, "minecraft:lily_pad")
        t.fill(fxc, y0 + 2, fzc, fxc, y0 + 4, fzc, "minecraft:dark_prismarine")
        t.set(fxc, y0 + 5, fzc, "minecraft:sea_lantern")
    elif name == "earth":  # a rock garden: boulders, moss, ferns and a green crystal
        for (a, b) in disc(2.6):
            t.set(fxc + a, y0 + 1, fzc + b, "minecraft:moss_block")
        for (a, b, hgt) in ((0, 0, 3), (-1, 1, 2), (1, -1, 1), (1, 1, 1)):
            t.fill(fxc + a, y0 + 2, fzc + b, fxc + a, y0 + 1 + hgt, fzc + b, "minecraft:tuff" if hgt > 1 else "minecraft:andesite")
        t.set(fxc, y0 + 5, fzc, "minecraft:verdant_froglight")
        for (a, b) in ((-2, 0), (2, 0), (0, 2), (-1, -2)):
            t.set(fxc + a, y0 + 2, fzc + b, "minecraft:fern")
    else:  # fire: a great brazier on a stepped base
        for (a, b) in disc(2.4):
            t.set(fxc + a, y0 + 1, fzc + b, "minecraft:polished_blackstone_bricks" if math.hypot(a, b) > 1.2 else GOLD)
        for (a, b) in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, -1)):
            t.set(fxc + a, y0 + 2, fzc + b, "minecraft:polished_blackstone")
            t.set(fxc + a, y0 + 3, fzc + b, CAMPFIRE)


def at_cave() -> Template:
    """The holy cave (a natural part, ground layer SC_G): a carved arch in a rock outcrop opens on a hall, a spiral
    stair winds down round a pillar of glowing stones, a passage and a vestibule lead to the sanctuary doors, and
    behind them the sanctuary of the Avatars: a 60 x 60 hall 17 high in a shell of unbreakable sanctuary stone two
    blocks thick on every side (the doors are the only way in). Four sections in the room's corners (air north-west,
    water north-east, earth south-east, fire south-west, the order of the Avatar cycle round the room) with four
    statues each, joined by cross-shaped aisles round a centre dais. Lit everywhere (no dark floor for mobs)."""
    rnd = random.Random(60)
    W, D, H = SC_W, 101, SC_G + 13
    t = Template(W, H, D)
    x0, x1, y0, y1, z0, z1 = SC_ROOM
    # ---- the shell: two blocks of sanctuary stone round the room, a skin of stone round that, rock up to the ground
    for x in range(0, W):
        for z in range(0, 66):
            for y in range(0, SC_G):
                inside = x0 <= x <= x1 and z0 <= z <= z1 and y0 <= y <= y1
                if inside:
                    t.set(x, y, z, AIR)
                    continue
                shell = x0 - 2 <= x <= x1 + 2 and z0 - 2 <= z <= z1 + 2 and y <= y1 + 2
                if shell:
                    if y < y0:
                        s = SANCT_TILES if y == y0 - 1 else SANCT_STONE
                    elif y > y1:
                        s = SANCT_BRICKS if y == y1 + 1 else SANCT_STONE
                    else:
                        s = SANCT_BRICKS if (y - y0) % 6 else SANCT_STONE
                    t.set(x, y, z, s)
                else:
                    # rock, topped with grass over dirt where the ground would show if the land falls away
                    t.set(x, y, z, "minecraft:grass_block[snowy=false]" if y == SC_G - 1 else "minecraft:dirt" if y == SC_G - 2 else
                          ("minecraft:stone" if rnd.random() < 0.8 else "minecraft:andesite"))
    # the floor: sanctuary tiles in a pattern (the floor itself is the shell)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, y0 - 1, z, SANCT_BRICKS if (x % 8 == 0 or z % 8 == 0) else SANCT_TILES)
    # pilasters of sanctuary pillars along the walls, beams under the ceiling over the aisles
    for i in range(x0, x1 + 1, 6):
        for (x, z) in ((i, z0), (i, z1), (x0, i), (x1, i)):
            if 25 <= i <= 40:
                continue  # the aisles' ends stay plain (the doors are in the south one)
            t.fill(x, y0, z, x, y1, z, sanct_pillar("y"))
    for z in range(z0, z1 + 1):
        for x in (25, 40):
            t.set(x, y1, z, sanct_pillar("z"))
    for x in range(x0, x1 + 1):
        for zz in (25, 40):
            t.set(x, y1, zz, sanct_pillar("x"))
    # ---- the four sections
    for name in SC_ELEMENTS:
        sc_section(t, name, rnd)
    # ---- the central aisles: a runner from the doors, lamp posts, lanterns on posts, the centre dais
    for z in range(z0, z1 - 4):
        for x in range(31, 35):
            if 26 <= z <= 39:
                continue
            t.set(x, y0, z, "minecraft:white_carpet" if x in (32, 33) else "minecraft:light_gray_carpet")
    for x in range(x0, x1 + 1):
        if 26 <= x <= 39:
            continue
        for z in range(31, 35):
            t.set(x, y0, z, "minecraft:white_carpet" if z in (32, 33) else "minecraft:light_gray_carpet")
    for k in (6, 14, 22, 43, 51, 59):
        for (x, z) in ((26, k), (39, k), (k, 26), (k, 39)):
            if z >= 57 and 28 <= x <= 37:
                continue
            t.set(x, y0, z, sanct_pillar("y"))
            t.set(x, y0 + 1, z, "minecraft:chiseled_quartz_block")
            t.set(x, y0 + 2, z, LANTERN)
    for k in (10, 18, 47, 55):
        for (x, z) in ((28, k), (37, k), (k, 28), (k, 37)):
            t.set(x, y1, z, "minecraft:diorite_wall")
            t.set(x, y1 - 1, z, "minecraft:diorite_wall")
            t.set(x, y1 - 2, z, HANGING_LANTERN)
    ccx, ccz = 32.5, 32.5  # the centre dais: the four colours in the four directions of their sections
    quarter = {(-1, -1): SC_ELEMENTS["air"], (1, -1): SC_ELEMENTS["water"], (1, 1): SC_ELEMENTS["earth"], (-1, 1): SC_ELEMENTS["fire"]}
    for x in range(25, 41):
        for z in range(25, 41):
            d = math.hypot(x - ccx, z - ccz)
            if d > 6.6:
                continue
            q = quarter[(1 if x > ccx else -1, 1 if z > ccz else -1)]
            if d > 5.6:
                face = ("east" if x < ccx else "west") if abs(x - ccx) >= abs(z - ccz) else ("south" if z < ccz else "north")
                t.set(x, y0, z, stairs("quartz", face))
            else:
                t.set(x, y0, z, q["floor"][2] if d > 4.2 else (q["floor"][0] if d > 2 else "minecraft:chiseled_quartz_block"))
    for x in (32, 33):
        for z in (32, 33):
            t.fill(x, y0 + 1, z, x, y0 + 3, z, sanct_pillar("y"))
            t.set(x, y0 + 4, z, "minecraft:pearlescent_froglight")
    for x in (31, 34):
        for z in (31, 34):
            t.set(x, y0 + 1, z, "minecraft:white_candle[candles=4,lit=true,waterlogged=false]")
    for y in range(y1 - 5, y1 + 1):  # a chandelier over the dais
        t.set(32, y, 32, "minecraft:diorite_wall")
    t.set(32, y1 - 6, 32, "minecraft:pearlescent_froglight")
    for (a, b) in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        t.set(32 + a, y1 - 6, 32 + b, "minecraft:end_rod[facing=up]")
    # ---- the doors in the south wall, framed in sanctuary pillars; their swing stays clear
    lx, ly, lz = SC_DOOR
    for x in range(lx, lx + 8):  # the opening through both layers of the wall
        for y in range(ly, ly + 12):
            t.set(x, y, lz + 1, AIR)
    sanctuary_doorway(t, lx, ly, lz, "south")
    for x in (lx - 1, lx + 8):
        for z in (lz, lz + 1):
            t.fill(x, ly, z, x, ly + 12, z, sanct_pillar("y"))
    for x in range(lx - 1, lx + 9):
        t.set(x, ly + 12, lz, sanct_pillar("x"))
        t.set(x, ly + 12, lz + 1, sanct_pillar("x"))
    for x in (lx - 1, lx + 8):  # inside: pillars beside the doors, clear of the leaves' swing
        t.fill(x, ly, lz - 1, x, ly + 13, lz - 1, sanct_pillar("y"))
    for x in range(lx - 1, lx + 9):
        t.set(x, ly + 13, lz - 1, sanct_pillar("x"))
    # outside: a frame of sanctuary stone round the portal, a lintel with a carved sign of the four elements
    fz = lz + 2
    for x in range(lx - 2, lx + 10):
        for y in range(ly, ly + 15):
            if lx <= x <= lx + 7 and y < ly + 12:
                t.set(x, y, fz, AIR)
            elif x in (lx - 2, lx - 1, lx + 8, lx + 9) or y >= ly + 12:
                t.set(x, y, fz, sanct_pillar("y") if x in (lx - 1, lx + 8) and y < ly + 12 else SANCT_BRICKS)
    for (x, s) in ((lx + 2, "minecraft:ochre_froglight"), (lx + 3, "minecraft:sea_lantern"), (lx + 4, "minecraft:verdant_froglight"),
                   (lx + 5, "minecraft:shroomlight")):
        t.set(x, ly + 13, fz, s)
    # ---- the vestibule before the doors: a tall carved hall of stone brick with braziers
    vx0, vx1, vz0, vz1 = 23, 42, fz + 1, fz + 7
    for x in range(vx0 - 1, vx1 + 2):
        for z in range(vz0, vz1 + 2):
            for y in range(0, 19):
                edge = x in (vx0 - 1, vx1 + 1) or z == vz1 + 1 or y in (0, 18)
                if edge:
                    t.set(x, y, z, "minecraft:stone_bricks" if rnd.random() < 0.85 else "minecraft:mossy_stone_bricks")
                elif y == 1:
                    t.set(x, y, z, "minecraft:polished_andesite" if (x + z) % 3 else CALC)
                else:
                    t.set(x, y, z, AIR)
    for x in (vx0, vx1):
        for z in (vz0 + 1, vz1 - 1):
            t.set(x, 2, z, "minecraft:polished_blackstone")
            t.set(x, 3, z, "minecraft:soul_campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]")
    for x in range(vx0, vx1 + 1, 4):
        t.set(x, 17, vz0 + 3, "minecraft:stone_brick_wall")
        t.set(x, 16, vz0 + 3, HANGING_LANTERN)
    for (x, col) in ((vx0 + 1, "white"), (vx0 + 3, "blue"), (vx1 - 3, "green"), (vx1 - 1, "red")):
        t.set(x, 10, vz1, f"minecraft:{col}_wall_banner[facing=north]")
    # ---- the passage from the vestibule to the foot of the spiral stair
    sxc, szc = SC_SPIRAL
    for z in range(vz1 + 1, szc - 4):
        for x in range(sxc - 3, sxc + 3):
            for y in range(0, 7):
                edge = x in (sxc - 3, sxc + 2) or y in (0, 6)
                t.set(x, y, z, ("minecraft:stone_bricks" if y else "minecraft:stone") if edge else
                      ("minecraft:polished_andesite" if y == 1 else AIR))
        if z % 3 == 0:
            t.set(sxc - 2, 5, z, LANTERN.replace("hanging=false", "hanging=true"))
    # ---- the spiral stair: two blocks wide round a pillar, a flight of five on each side, landings in the corners
    top = SC_G
    for a in range(-5, 6):
        for b in range(-5, 6):
            x, z = sxc + a, szc + b
            for y in range(0, top + 6):
                if max(abs(a), abs(b)) == 5:
                    t.set(x, y, z, "minecraft:stone_bricks" if rnd.random() < 0.8 else "minecraft:cracked_stone_bricks")
                elif max(abs(a), abs(b)) <= 2:
                    glow = (a, b) in ((0, -2), (2, 0), (0, 2), (-2, 0)) and y % 5 == 3
                    t.set(x, y, z, "minecraft:shroomlight" if glow else ("minecraft:chiseled_stone_bricks" if y % 5 == 0 else "minecraft:stone_bricks"))
                else:
                    t.set(x, y, z, "minecraft:stone")
    # the path round the ring, clockwise seen from above: the foot on the north side (where the passage comes in),
    # then a flight of five up each side and a landing in each corner, until the top (the ground layer)
    side = {"east": [(4, k) for k in range(-2, 3)], "south": [(-k, 4) for k in range(-2, 3)],
            "west": [(-4, -k) for k in range(-2, 3)], "north": [(k, -4) for k in range(-2, 3)]}
    inner = {"east": [(3, k) for k in range(-2, 3)], "south": [(-k, 3) for k in range(-2, 3)],
             "west": [(-3, -k) for k in range(-2, 3)], "north": [(k, -3) for k in range(-2, 3)]}
    climb = {"east": "south", "south": "west", "west": "north", "north": "east"}  # each side's stairs rise this way
    corner_after = {"east": [(3, 3), (4, 3), (3, 4), (4, 4)], "south": [(-3, 3), (-4, 3), (-3, 4), (-4, 4)],
                    "west": [(-3, -3), (-4, -3), (-3, -4), (-4, -4)], "north": [(3, -3), (4, -3), (3, -4), (4, -4)]}
    floor = 1
    steps = [(side["north"] + inner["north"] + corner_after["north"], floor, None)]
    for travel in ("east", "south", "west", "north", "east"):
        for i in range(5):
            if floor < top:
                floor += 1
                steps.append(([side[travel][i], inner[travel][i]], floor, climb[travel]))
            else:
                steps.append(([side[travel][i], inner[travel][i]], floor, None))
        steps.append((corner_after[travel], floor, None))
    assert floor == top, floor
    for (cells, fy, facing) in steps:
        for (a, b) in cells:
            x, z = sxc + a, szc + b
            t.set(x, fy, z, stairs("stone_brick", facing) if facing else "minecraft:polished_andesite")
            for y in range(fy + 1, fy + 5):
                t.set(x, y, z, AIR)
    for x in range(sxc - 2, sxc + 2):  # the passage comes in through the shaft's north wall
        t.set(x, 1, szc - 5, "minecraft:polished_andesite")
        for y in range(2, 6):
            t.set(x, y, szc - 5, AIR)
    # the way out at the top: south through the wall from the south-east corner, into the entrance hall
    for x in (sxc + 3, sxc + 4):
        for z in range(szc + 5, szc + 7):
            t.set(x, top, z, "minecraft:polished_andesite")
            for y in range(top + 1, top + 5):
                t.set(x, y, z, AIR)
    # ---- the outcrop: a knoll of rock round the top of the stair and the entrance hall, the arch in its south face
    ox, oz = sxc + 2, szc + 7
    for x in range(10, 56):
        for z in range(70, D):
            dd = math.hypot((x - ox) / 1.25, z - oz)
            hgt = int(13 - dd * 0.55 + 0.8 * math.sin(x * 0.7) * math.cos(z * 0.5))
            if z > D - 6:
                continue  # the forecourt
            if hgt <= 0:
                continue
            for y in range(SC_G - 2, SC_G + hgt + 1):
                if t.get(x, y, z) in (None, "minecraft:stone"):
                    t.set(x, y, z, rnd.choice(("minecraft:stone", "minecraft:stone", "minecraft:andesite", "minecraft:tuff")))
            if hgt <= 3 and rnd.random() < 0.6:
                t.set(x, SC_G + hgt, z, "minecraft:grass_block[snowy=false]")
    # the entrance hall: carved, candles, then the arch
    ex0, ex1, ez0, ez1 = sxc + 1, sxc + 6, szc + 7, D - 7
    for x in range(ex0 - 1, ex1 + 2):
        for z in range(ez0, ez1 + 1):
            for y in range(SC_G, SC_G + 7):
                edge = x in (ex0 - 1, ex1 + 1) or y in (SC_G, SC_G + 6)
                if edge:
                    t.set(x, y, z, "minecraft:stone_bricks" if y > SC_G else "minecraft:polished_andesite")
                else:
                    t.set(x, y, z, AIR)
    for z in range(ez0 + 1, ez1, 3):
        t.set(ex0, SC_G + 1, z, "minecraft:white_candle[candles=3,lit=true,waterlogged=false]")
        t.set(ex1, SC_G + 1, z, "minecraft:white_candle[candles=3,lit=true,waterlogged=false]")
        t.set(ex0 + 2, SC_G + 5, z, HANGING_LANTERN)
    az = ez1 + 1  # the arch's face
    acx = (ex0 + ex1) // 2
    for x in range(acx - 5, acx + 7):
        for y in range(SC_G, SC_G + 10):
            dx_ = x - acx - 0.5
            opening = abs(dx_) <= 2.5 and (y <= SC_G + 4 or (y == SC_G + 5 and abs(dx_) <= 1.5))
            if y == SC_G:
                t.set(x, y, az, "minecraft:polished_andesite")
            elif opening:
                t.set(x, y, az, AIR)
            elif abs(dx_) <= 4.5 and y <= SC_G + 7:
                t.set(x, y, az, "minecraft:chiseled_stone_bricks" if abs(dx_) in (3.5,) or y == SC_G + 7 else "minecraft:stone_bricks")
    for x in (acx - 2, acx + 3):
        t.set(x, SC_G + 5, az, stairs("stone_brick", "east" if x < acx else "west", "top"))
    t.set(acx, SC_G + 6, az, "minecraft:ochre_froglight")
    t.set(acx + 1, SC_G + 6, az, "minecraft:ochre_froglight")
    # the forecourt: paving, lanterns on posts either side of the arch, the mountain cut back above it
    for x in range(acx - 6, acx + 8):
        for z in range(az + 1, D):
            t.set(x, SC_G, z, "minecraft:stone_bricks" if (x + z) % 4 else "minecraft:polished_andesite")
            for y in range(SC_G + 1, SC_G + 7):
                t.set(x, y, z, AIR)
    for x in (acx - 4, acx + 5):
        lamp_post(t, x, SC_G + 1, az + 2, "minecraft:stone_brick_wall")
    return t


def check_sanctuary(t: Template):
    """The sanctuary is sealed: every block next to the room's air is sanctuary stone, a statue or barrier, a door or
    door barrier, or decoration standing inside the room; the shell is two thick all round; the room is lit."""
    x0, x1, y0, y1, z0, z1 = SC_ROOM
    sealed = (SANCT_STONE, SANCT_BRICKS, SANCT_TILES, "avatarbending:sanctuary_pillar", "avatarbending:sanctuary_door", "avatarbending:door_barrier")
    for x in range(x0 - 2, x1 + 3):
        for z in range(z0 - 2, z1 + 3):
            for y in range(y0 - 2, y1 + 3):
                if x0 <= x <= x1 and z0 <= z <= z1 and y0 <= y <= y1:
                    continue
                s = t.get(x, y, z) or AIR
                in_door = SC_DOOR[0] <= x <= SC_DOOR[0] + 7 and SC_DOOR[1] <= y <= SC_DOOR[1] + 11 and z in (SC_DOOR[2], SC_DOOR[2] + 1)
                if in_door:
                    want = "door" if z == SC_DOOR[2] else "open"
                    if want == "door":
                        assert _name(s) in ("avatarbending:sanctuary_door", "avatarbending:door_barrier"), (x, y, z, s)
                    continue
                assert _name(s) in sealed, f"the sanctuary's shell has {s} at {(x, y, z)}"
    statues = [(p, n["Statue"]) for p, (s, n) in t.blocks.items() if s.startswith("avatarbending:statue[")]
    pedestals = [p for p, (s, n) in t.blocks.items() if s.startswith("avatarbending:statue_pedestal")]
    assert len(statues) == 16 and len(pedestals) == 16, (len(statues), len(pedestals))
    dark = check_lit(t, x0, y0, z0, x1, y1, z1)
    assert not dark, f"dark floor in the sanctuary: {dark[:8]} ({len(dark)})"
    return statues


LIGHT = {"minecraft:lantern": 15, "minecraft:soul_lantern": 10, "minecraft:sea_lantern": 15, "minecraft:glowstone": 15,
         "minecraft:shroomlight": 15, "minecraft:ochre_froglight": 15, "minecraft:verdant_froglight": 15, "minecraft:pearlescent_froglight": 15,
         "minecraft:campfire": 15, "minecraft:soul_campfire": 10, "minecraft:end_rod": 14, "minecraft:torch": 14, "minecraft:wall_torch": 14,
         "minecraft:lava": 15, "minecraft:magma_block": 3, "minecraft:jack_o_lantern": 15}


def check_lit(t: Template, x0, y0, z0, x1, y1, z1) -> list:
    """Block light in a box (full opaque blocks stop it, everything else lets it through, sources outside the box are
    ignored): every air cell standing on a full block must have some light, or mobs could spawn there."""
    def emission(s):
        n = _name(s)
        if n.endswith("candle"):
            props = dict(kv.split("=") for kv in s.split("[", 1)[1].rstrip("]").split(",")) if "[" in s else {}
            return 3 * int(props.get("candles", "1")) if props.get("lit") == "true" else 0
        return LIGHT.get(n, 0)

    def opaque(s):
        return s not in (None, AIR) and _is_full(s) and "glass" not in s and "barrier" not in s and "leaves" not in s and "ice" not in s

    level: dict = {}
    queue = []
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                em = emission(t.get(x, y, z) or AIR)
                if em:
                    level[(x, y, z)] = em
                    queue.append((x, y, z))
    i = 0
    while i < len(queue):
        x, y, z = queue[i]
        i += 1
        lv = level[(x, y, z)] - 1
        if lv <= 0:
            continue
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            p = (x + dx, y + dy, z + dz)
            if not (x0 <= p[0] <= x1 and y0 <= p[1] <= y1 and z0 <= p[2] <= z1):
                continue
            if opaque(t.get(*p)) or level.get(p, 0) >= lv:
                continue
            level[p] = lv
            queue.append(p)
    dark = []
    for x in range(x0, x1 + 1):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                if (t.get(x, y, z) or AIR) == AIR and opaque(t.get(x, y - 1, z) or (SANCT_TILES if y == y0 else None)) and level.get((x, y, z), 0) < 1:
                    dark.append((x, y, z))
    return dark


def at_gate() -> Template:
    """The gateway at the foot of the grand staircase (a building part, ground layer 1): a paved square with a gate of
    two pale pillars under a little teal roof, orange banners, lantern posts. Being a building, it also keeps the air
    temple off ground too steep for it (its max_slope)."""
    g = 1
    t = Template(11, 12, 7)
    for x in range(11):
        for z in range(7):
            edge = x in (0, 10) or z in (0, 6)
            t.set(x, g - 1, z, CSAND)
            t.set(x, g, z, CSAND if edge else (CALC if (x + z) % 2 else SSAND))
    for z in range(7):
        t.set(5, g, z, "minecraft:yellow_terracotta")
        t.set(4, g, z, "minecraft:orange_terracotta")
        t.set(6, g, z, "minecraft:orange_terracotta")
    for x in (2, 8):
        t.set(x, g + 1, 3, "minecraft:chiseled_sandstone")
        t.fill(x, g + 2, 3, x, g + 6, 3, CSAND)
        t.set(x, g + 5, 2, "minecraft:orange_wall_banner[facing=north]")
        t.set(x, g + 5, 4, "minecraft:yellow_wall_banner[facing=south]")
    for x in range(1, 10):
        t.set(x, g + 7, 3, SSAND)
        t.set(x, g + 8, 3, WARPED if 2 <= x <= 8 else stairs("warped", "east" if x == 1 else "west"))
        t.set(x, g + 7, 2, stairs("warped", "south", "top") if 2 <= x <= 8 else AIR)
        t.set(x, g + 7, 4, stairs("warped", "north", "top") if 2 <= x <= 8 else AIR)
    for x in (2, 8):
        t.set(x, g + 7, 2, stairs("warped", "north"))
        t.set(x, g + 7, 4, stairs("warped", "south"))
    t.set(5, g + 9, 3, GOLD)
    for (x, z) in ((0, 0), (10, 0), (0, 6), (10, 6)):
        t.set(x, g + 1, z, "minecraft:sandstone_wall")
        t.set(x, g + 2, z, LANTERN)
    return t


def at_path(parts: list[Part], templates: dict[str, Template]) -> Template:
    """The path from the gateway down to the holy cave's forecourt (a ground part), kept off the other parts."""
    S = 41
    c = S // 2
    t = Template(S, 4, S)
    taken: set = set()
    for p in parts:
        taken |= p.columns(templates[p.template]) if p.mode != "ground" else set()
    rnd = random.Random(49)
    gate = next(p for p in parts if p.template == "gate")
    z0 = gate.z + templates["gate"].size[2] // 2 + 1
    cave = next(p for p in parts if p.template == "cave")
    z1 = min(z for (_x, z) in cave.columns(templates["cave"])) - 1
    for z in range(z0, z1 + 1):
        f = (z - z0) / max(1, z1 - z0)
        xm = int(round(3 * math.sin(f * math.pi * 1.5)))
        for x in range(xm - 1, xm + 2):
            if (x, z) in taken:
                continue
            t.set(x + c, 0, z + c, "minecraft:gravel" if rnd.random() < 0.35 else ("minecraft:cobblestone" if rnd.random() < 0.5 else CSAND))
        if (z - z0) % 5 == 2:
            side = 2 if (z - z0) % 10 == 2 else -2
            x = xm + side
            if (x, z) not in taken:
                t.set(x + c, 0, z + c, CSAND)
                t.set(x + c, 1, z + c, "minecraft:sandstone_wall")
                t.set(x + c, 2, z + c, LANTERN)
    return t


def air_temple():
    templates = {"peak": at_peak(), "cave": at_cave(), "gate": at_gate()}
    parts = [
        Part("peak", 0, -60, mode="natural", ground=AT_K, fill="minecraft:stone"),
        Part("cave", 3, 58, "180", mode="natural", ground=SC_G, fill="minecraft:stone"),  # the arch faces the peak
        Part("gate", 0, -12, ground=1, blend=4, max_slope=8),
    ]
    templates["path"] = at_path(parts, templates)
    parts.append(Part("path", 0, 0, mode="ground", ground=0))
    return templates, parts, 16, {}


# =============================================================================================== fire nation wreck

FN_L, FN_B, FN_DECK = 46.0, 5.5, 8.0  # length, half beam, deck height of the ship (ship coordinates u, v, w)
FN_BREAK = (27.5, 29.5)  # the ship broke between these u: the stern keeps u < 27.5, the bow u > 29.5


def fn_plan(u: float) -> float:
    """Half-width of the hull at deck level along its length (u 0 = stern, FN_L = the ram bow), negative outside."""
    if u < 0 or u > FN_L:
        return -1.0
    if u < 6:
        return FN_B * math.sqrt(max(0.0, 1 - ((6 - u) / 6.8) ** 2))
    if u <= 30:
        return FN_B
    return FN_B * max(0.0, 1 - ((u - 30) / (FN_L - 30)) ** 1.5)


def fn_hw(u: float, w: float) -> float:
    """Half-width of the hull at height w: a raked stem (the keel ends short of the bow tip) and a rounded bilge."""
    if w < 0:
        return -1.0
    rake = (FN_DECK - min(w, FN_DECK)) * 0.9 * min(1.0, max(0.0, (u - 26) / 20))
    hw = fn_plan(u + rake)
    if hw < 0:
        return -1.0
    if w < 3:
        hw *= 0.4 + 0.6 * math.sqrt(w / 3)
    return hw


def fn_inside(u, v, w) -> bool:
    return 0 <= w < FN_DECK and abs(v) <= fn_hw(u, w)


def fn_ship(u: float, v: float, w: float, rnd: random.Random) -> str | None:
    """What the intact ship has at (u, v, w), or None (open: the sea or the sand gets in). Black steel plates with a
    red band, ribs and portholes; a deck of dark tiles with iron railings and a raised black bulwark round the bow;
    the deckhouse and bridge aft, the smokestack, a catapult on the foredeck; below deck the strongroom (stern),
    the engine room, the hold and the crew quarters (bow), parted by bulkheads."""
    av = abs(v)
    if fn_inside(u, v, w):
        shell = not all(fn_inside(u + du, v + dv, w + dw) for du, dv, dw in
                        ((1.1, 0, 0), (-1.1, 0, 0), (0, 1.1, 0), (0, -1.1, 0), (0, 0, -1.1)))
        if shell:
            if 4 <= w < 5 and 9 <= u <= 34 and (u % 4) < 1:
                return "minecraft:iron_bars"  # a porthole, its glass long gone
            if rnd.random() < 0.03:
                return None  # rusted through
            if 5 <= w < 6:
                return RNB
            if 6 <= w < 8:
                return PBB if rnd.random() < 0.85 else "minecraft:cracked_polished_blackstone_bricks"
            if (u % 4) < 1:
                return "minecraft:polished_basalt[axis=y]"
            return rnd.choice((PB, PB, "minecraft:blackstone", "minecraft:polished_blackstone", "minecraft:basalt[axis=y]"))
        if 7 <= w < 8:
            if rnd.random() < 0.04:
                return None  # holes in the deck
            return "minecraft:deepslate_tiles" if (u + v) % 5 else "minecraft:polished_deepslate"
        if 3 <= w < 4:
            return PB if (u % 3) >= 1 else "minecraft:polished_basalt[axis=x]"
        for bu in (8.0, 22.0, 31.0):  # bulkheads, a doorway in each
            if bu <= u < bu + 1 and 4 <= w < 7:
                if av < 1 and w < 6:
                    return "minecraft:iron_bars" if bu == 8.0 else None  # the strongroom is barred
                return PBB
        return None
    # the bulwark and railings on the deck's edge
    if FN_DECK <= w < FN_DECK + 1 and fn_plan(u) >= 0 and fn_plan(u) - 1 < av <= fn_plan(u):
        return PBB if u > 36 or u < 3 else "minecraft:iron_bars"
    if FN_DECK + 1 <= w < FN_DECK + 2 and u > 38 and fn_plan(u) - 1 < av <= fn_plan(u):
        return RNB  # the bow's red rim
    # the deckhouse (captain's cabin) and the bridge above it
    if 7 <= u < 19 and av <= 3.6 and FN_DECK <= w < FN_DECK + 3:
        wall = av > 2.6 or u < 8 or u >= 18
        if not wall:
            return None
        if u >= 18 and av < 1 and w < FN_DECK + 2:
            return None  # its door, towards the bow
        if FN_DECK + 1 <= w < FN_DECK + 2 and (u % 3) < 1:
            return "minecraft:iron_bars"
        return PBB
    if 6.5 <= u < 19.5 and av <= 4.1 and FN_DECK + 3 <= w < FN_DECK + 4:
        return RNB if (av > 3.6 or u < 7 or u >= 19) else PB
    if 9 <= u < 16 and av <= 2.6 and FN_DECK + 4 <= w < FN_DECK + 6:
        wall = av > 1.6 or u < 10 or u >= 15
        if not wall:
            return None
        if w < FN_DECK + 5 and not ((av > 1.6) and (u < 10 or u >= 15)):
            return "minecraft:black_stained_glass"
        return PBB
    if 8.5 <= u < 16.5 and av <= 3.1 and FN_DECK + 6 <= w < FN_DECK + 7:
        return RNB if (av > 2.6 or u < 9 or u >= 16) else PB
    # the smokestack: black, a red band, a rim on top
    r = math.hypot(u - 21.5, v)
    if FN_DECK <= w < FN_DECK + 13 and r <= 1.9:
        if r < 0.9:
            return None
        if FN_DECK + 9 <= w < FN_DECK + 10.5:
            return RNB
        return PBB if w >= FN_DECK + 12 else PB
    if FN_DECK + 12 <= w < FN_DECK + 13 and r <= 2.4:
        return PBB if r >= 1.4 else None
    # the catapult on the foredeck: a turntable and a broken throwing arm
    if 33 <= u < 36 and av <= 1.5 and FN_DECK <= w < FN_DECK + 1:
        return "minecraft:polished_blackstone_bricks" if av > 0.5 else "minecraft:gilded_blackstone"
    if av < 0.5 and FN_DECK + 1 <= w < FN_DECK + 5:
        arm_u = 34.5 + (w - FN_DECK - 1) * 1.1
        if arm_u <= u < arm_u + 1:
            return "minecraft:dark_oak_wood"
    # a stump of a mast
    if math.hypot(u - 39.5, v) < 0.6 and FN_DECK <= w < FN_DECK + 4:
        return "minecraft:polished_basalt[axis=y]"
    return None


def _rot(axis: str, deg: float):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    if axis == "u":  # roll: turns (v, w)
        return [[1, 0, 0], [0, c, -s], [0, s, c]]
    if axis == "v":  # pitch: turns (u, w)
        return [[c, 0, -s], [0, 1, 0], [s, 0, c]]
    return [[c, -s, 0], [s, c, 0], [0, 0, 1]]  # yaw: turns (u, v)


def _mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def _apply(m, p):
    return tuple(sum(m[i][k] * p[k] for k in range(3)) for i in range(3))


class FnSection:
    """One broken half of the ship and how it lies: turned about `pivot` (ship coordinates) by roll (about the ship's
    length), pitch and yaw, then moved by `shift` (u, v, w)."""

    def __init__(self, umin, umax, roll, pitch, yaw, pivot, shift):
        self.umin, self.umax = umin, umax
        self.m = _mul(_rot("w", yaw), _mul(_rot("v", pitch), _rot("u", roll)))
        self.mt = [list(r) for r in zip(*self.m)]
        self.pivot, self.shift = pivot, shift

    def to_world(self, p):
        q = _apply(self.m, tuple(p[i] - self.pivot[i] for i in range(3)))
        return tuple(q[i] + self.pivot[i] + self.shift[i] for i in range(3))

    def to_ship(self, p):
        q = tuple(p[i] - self.pivot[i] - self.shift[i] for i in range(3))
        q = _apply(self.mt, q)
        return tuple(q[i] + self.pivot[i] for i in range(3))


FN_SECTIONS = [  # the stern lies rolled over to one side, the bow is twisted away and dug in nose first
    FnSection(-1.0, FN_BREAK[0], roll=16, pitch=-3, yaw=0, pivot=(14, 0, 0), shift=(0, 0, 0)),
    FnSection(FN_BREAK[1], FN_L + 1, roll=-9, pitch=-9, yaw=11, pivot=(FN_BREAK[1], 0, 0), shift=(1.5, 1.0, 0)),
]


def fn_wreck_template() -> Template:
    """The wreck (seabed part, ground layer 3): the two halves of the steel ship lying on the sea floor, sunk a few
    blocks into it, with debris between them. Nothing inside the hull is set, so the sea (or the sand, below the floor)
    fills it; no air pockets. Chests: three ordinary ones (the captain's cabin and the crew quarters) and the
    strongroom's two treasure chests."""
    rnd = random.Random(80)
    W, H, D = 54, 27, 26
    t = Template(W, H, D)
    ox, oy, oz = 3.0, 2.4, 12.5  # where the ship's origin (stern, centre line, keel) lands in the template
    for si, sec in enumerate(FN_SECTIONS):
        for x in range(W):
            for y in range(H):
                for z in range(D):
                    su, sv, sw = sec.to_ship((x + 0.5 - ox, z + 0.5 - oz, y + 0.5 - oy))
                    if not (sec.umin <= su < sec.umax):
                        continue
                    # torn edges at the break
                    edge = FN_BREAK[0] - su if si == 0 else su - FN_BREAK[1]
                    if edge < 2.5 and (math.sin(sv * 1.7 + sw * 2.3) + math.sin(sw * 0.9 - sv * 2.9)) * 1.25 + 1.2 > edge * 1.1 + 1.6:
                        continue
                    s = fn_ship(su, sv, sw, rnd)
                    if s is not None:
                        t.set(x, y, z, s)

    def put(sec: FnSection, u, v, w, state, nbt=None):
        """A block at ship point (u, v, w) of a section, standing on something (a floor plate is added if needed)."""
        wx, wz, wy = sec.to_world((u, v, w))
        x, y, z = int(math.floor(wx + ox)), int(math.floor(wy + oy)), int(math.floor(wz + oz))
        while t.get(x, y, z) not in (None, AIR) and y < H - 1:
            y += 1
        if t.get(x, y - 1, z) in (None, AIR):
            t.set(x, y - 1, z, PB)
        t.set(x, y, z, state, nbt)
        return x, y, z

    stern, bow = FN_SECTIONS
    placed = {"chests": [], "treasure": []}
    # the strongroom in the stern: two treasure chests facing the barred door, gold-veined plates, a barrel
    for v in (-2.0, 2.0):
        st, nbt = chest("chests/fn_wreck_treasure", "east")
        placed["treasure"].append(put(stern, 4.5, v, 4.2, st, nbt))
    put(stern, 3.5, 0.0, 4.2, "minecraft:barrel[facing=up,open=false]")
    put(stern, 6.5, -2.5, 4.2, "minecraft:gilded_blackstone")
    # the engine room: a boiler of iron, furnaces, cauldrons, an anvil
    for (u, v) in ((12.5, -1.0), (12.5, 0.0), (12.5, 1.0), (13.5, -1.0), (13.5, 0.0), (13.5, 1.0)):
        put(stern, u, v, 4.2, "minecraft:iron_block")
    for (u, v) in ((15.5, -2.5), (16.5, -2.5), (15.5, 2.5)):
        put(stern, u, v, 4.2, "minecraft:blast_furnace[facing=east,lit=false]")
    put(stern, 18.5, 2.5, 4.2, "minecraft:cauldron")
    put(stern, 10.5, 3.0, 4.2, "minecraft:anvil[facing=north]")
    # the captain's cabin in the deckhouse: a chest, a map table, a red rug
    st, nbt = chest("chests/fn_wreck", "east")
    placed["chests"].append(put(stern, 9.5, -1.8, FN_DECK + 0.2, st, nbt))
    put(stern, 9.5, 1.5, FN_DECK + 0.2, "minecraft:cartography_table")
    put(stern, 13.5, 0.0, FN_DECK + 0.2, "minecraft:red_carpet")
    put(stern, 14.5, 0.0, FN_DECK + 0.2, "minecraft:red_carpet")
    # the hold: barrels, some fallen over
    for (u, v) in ((23.8, -2.5), (24.8, -2.5), (23.8, 2.5), (25.5, 0.5)):
        put(stern, u, v, 4.2, "minecraft:barrel[facing=up,open=false]" if rnd.random() < 0.6 else "minecraft:barrel[facing=north,open=false]")
    # the crew quarters in the bow: two chests, barrels, red bunks
    for (u, v) in ((33.0, -2.5), (36.5, 2.5)):
        st, nbt = chest("chests/fn_wreck", "west")
        placed["chests"].append(put(bow, u, v, 4.2, st, nbt))
    put(bow, 34.5, 2.5, 4.2, "minecraft:barrel[facing=up,open=false]")
    put(bow, 35.0, -2.5, 4.2, "minecraft:red_wool")
    put(bow, 36.0, -2.5, 4.2, "minecraft:red_wool")
    # the anchor hanging off the bow by a rope of iron bars, an anvil for the fluke
    ax, az, ay = bow.to_world((41.0, 3.2, 6.0))
    x, z = int(math.floor(ax + ox)), int(math.floor(az + oz))
    top = int(math.floor(ay + oy))
    for y in range(3, top + 1):
        t.set(x, y, z + 1, "minecraft:iron_bars")
    t.set(x, 3, z + 1, "minecraft:anvil[facing=east]")
    # debris between the halves on the sea floor (layer 3 is the floor's top block)
    for _ in range(26):
        x, z = rnd.randint(28, 36), rnd.randint(5, 21)
        if t.get(x, 3, z) is None and t.get(x, 4, z) is None:
            s = rnd.choice((PB, "minecraft:blackstone", "minecraft:iron_bars", PBB,
                            "minecraft:cracked_polished_blackstone_bricks", "minecraft:barrel[facing=up,open=false]"))
            t.set(x, 3 if rnd.random() < 0.5 else 4, z, s)
    t.meta = placed  # for the checks and the report
    return t


def fn_wreck():
    templates = {"wreck": fn_wreck_template()}
    parts = [Part("wreck", 0, 0, mode="seabed", ground=3)]
    return templates, parts, 12, {}


def check_wreck(t: Template):
    chests = [(p, n["LootTable"]) for p, (s, n) in t.blocks.items() if s.startswith("minecraft:chest") and n]
    treasure = [p for p, lt in chests if lt.endswith("fn_wreck_treasure")]
    ordinary = [p for p, lt in chests if lt.endswith("chests/fn_wreck")]
    assert len(treasure) == 2 and 2 <= len(ordinary) <= 3, (treasure, ordinary)
    assert not any(s == AIR for s, _n in t.blocks.values()), "no air in a wreck: it would leave air pockets under water"
    return ordinary, treasure


# =============================================================================================== the spirit wilds

# The structures of the Spirit Wilds (the dimension avatarbending:spirit_wilds, ground near y -330, build range -365 to
# -215): Wan Shi Tong's library, Koh's lair, the curled stone horns of the Fog of Lost Souls and small weathered ruins.
# Their blocks are the dimension's own (avatarbending:library_*, koh_*, horn_stone, ...); the marker blocks
# (library_entrance, library_dome_entrance, library_guardian, library_chest, koh_lair_center) are read by the mod.

AB = "avatarbending:"


def ab(name: str, **props) -> str:
    """A block of this mod with its properties: ab("horn_stone", axis="y")."""
    return AB + name + ("[" + ",".join(f"{k}={v}" for k, v in props.items()) + "]" if props else "")


LIB_SAND, LIB_BRICKS, LIB_CARVED, LIB_TILES = ab("library_sandstone"), ab("library_bricks"), ab("library_carved"), ab("library_tiles")
LIB_GOLD, LIB_WOOD, LIB_SHELF, LIB_LAMP = ab("library_gold"), ab("library_dark_wood"), ab("library_bookshelf"), ab("library_lamp")
LIB_CHEST, LIB_GUARDIAN, SPIRIT_SAND = ab("library_chest"), ab("library_guardian"), ab("spirit_sand")
DARK_FENCE, WARM_GLOW, END_ROD = "minecraft:dark_oak_fence", "minecraft:ochre_froglight", "minecraft:end_rod[facing=up]"
# the marker blocks the game reads (and the previews and checks treat as empty space)
MARKERS = {ab(n) for n in ("library_entrance", "library_dome_entrance", "library_guardian", "koh_lair_center")}


def lib_pillar(axis: str = "y") -> str:
    return ab("library_pillar", axis=axis)


def profile(points: list[tuple[float, float]], h: float) -> float | None:
    """The radius at height h of a round shape given as (height, radius) points (straight between them), None outside."""
    if h < points[0][0] or h > points[-1][0]:
        return None
    for (h0, r0), (h1, r1) in zip(points, points[1:]):
        if h0 <= h <= h1:
            return r1 if h1 == h0 else r0 + (r1 - r0) * (h - h0) / (h1 - h0)
    return None


def owl_statue(t: Template, cx: int, y0: int, cz: int, s: float, facing: str):
    """A stylised owl standing on layer y0 and looking towards `facing`, `s` its size (1: about 12 high): an egg-shaped
    body of dark wood with folded wings, a pale breast, a round head with a pale heart-shaped face, golden eyes, beak
    and talons. An original figure built for the library, not a copy of any drawing."""
    fx, fz = FACING_VEC[facing]
    n = int(math.ceil(3.2 * s)) + 1
    for x in range(cx - n, cx + n + 1):
        for z in range(cz - n, cz + n + 1):
            rx, rz = x - cx, z - cz
            fwd = rx * fx + rz * fz
            acr = -rx * fz + rz * fx
            for y in range(y0, y0 + int(12 * s) + 2):
                up = y - y0 + 0.5
                body = (acr / (2.6 * s)) ** 2 + ((up - 4.3 * s) / (4.3 * s)) ** 2 + (fwd / (2.3 * s)) ** 2 <= 1
                head = (acr / (2.4 * s)) ** 2 + ((up - 9.4 * s) / (2.3 * s)) ** 2 + (fwd / (2.2 * s)) ** 2 <= 1
                if not (body or head):
                    continue
                st = LIB_WOOD
                if head and fwd >= 0.8 * s and (acr / (1.9 * s)) ** 2 + ((up - 9.3 * s) / (2.0 * s)) ** 2 <= 1:
                    st = LIB_CARVED  # the face
                    if abs(abs(acr) - 0.9 * s) <= 0.5 and abs(up - 9.6 * s) <= 0.5 * max(1.0, s):
                        st = LIB_GOLD  # the eyes
                    if abs(acr) <= 0.5 and abs(up - 8.5 * s) <= 0.5:
                        st = LIB_GOLD  # the beak
                elif body and not head and fwd >= 1.1 * s and abs(acr) <= 1.3 * s and up < 7.5 * s:
                    st = LIB_SAND  # the breast
                if up < 1.0 and fwd >= 0.9 * s and abs(acr) <= 1.3 * s:
                    st = LIB_GOLD  # the talons
                t.set(x, y, z, st)


# ---------------------------------------------------------------------------------------------- Wan Shi Tong's library

WL_S, WL_G, WL_H = 131, 25, 100  # template size (x and z; decision 129: room round the dunes for them to bend into the
# land), the ground layer (the main floor), height
WL_C = WL_S // 2
WL_HALL = 28  # the hall's half width: the great hall and the library under it span c - 28 .. c + 28
WL_WALL = 32  # the outer face of the main walls (four thick: 29 to 32)
WL_PAV = 40  # the outer face of the pavilions in the middle of the four facades (13 wide)
WL_L0, WL_L1, WL_L3 = 3, 14, 36  # floor blocks of the bottom level, the galleries in the wells and the upper gallery
WL_TOP = 47  # the great hall's highest air layer; the ceiling slab above it (48 to 52) carries the roof terrace
WL_ROOF = 52
WL_DOME = 53  # the dome room's floor (and the roof passage's)
WL_DRUM_IN, WL_DRUM_OUT, WL_DRUM_TOP = 10.5, 14.5, 62
WL_STACK = set(range(3, 8)) | set(range(12, 17))  # each well's four shelf stacks span these (p, q)
# the markers, as (dx, y, dz) from the centre column
WL_DOOR = (0, WL_G + 1, 37)  # library_entrance[facing=south]: the 3 x 4 doorway at the back of the south pavilion's arch
WL_DOME_DOOR = (0, WL_DOME + 1, -11)  # library_dome_entrance[facing=north]: the only opening of the dome room
WL_GUARDIAN = (0, WL_G + 1, 6)  # library_guardian: in the central hall, in front of the owl statue, facing the doorway
# the chests, one hidden in a shelf stack of each well: (well signs) -> (stack corner p, q, the side its slot opens to)
WL_CHESTS = {(-1, -1): (12, 12, "p"), (1, -1): (3, 12, "q"), (1, 1): (12, 3, "-q"), (-1, 1): (3, 3, "-p")}
# the four arms of the cross: local (u across, w outwards) -> (dx, dz), and the way each faces
WL_ARMS = {"south": lambda u, w: (u, w), "north": lambda u, w: (-u, -w), "east": lambda u, w: (w, -u), "west": lambda u, w: (-w, u)}
WL_DOME_PROFILE = [(0, 15.0), (2, 16.2), (4, 16.6), (7, 16.2), (10, 14.8), (13, 12.8), (16, 10.2), (19, 7.2), (22, 4.4),
                   (24, 2.6), (26, 1.4), (27, 0.9)]
WL_SMALL_DOME = [(0, 4.2), (1, 4.6), (3, 4.3), (5, 3.3), (7, 1.9), (8, 1.1), (9, 0.6)]
WL_PAV_DOME = [(0, 5.0), (1, 5.5), (3, 5.3), (5, 4.3), (7, 2.8), (9, 1.4), (10, 0.7)]


def wl_well(dx: int, dz: int) -> tuple[int, int] | None:
    """(p, q) of a column in one of the four wells (the wings of the library: p counts from the cross arm along x, q along
    z, 19 next to the walkway along the walls), else None. The inner corner next to the central hall is cut off."""
    p, q = abs(dx) - 5, abs(dz) - 5
    return (p, q) if 0 <= p <= 19 and 0 <= q <= 19 and p + q >= 3 else None


def wl_octagon(dx: int, dz: int, r: int = 8, k: int = 12) -> bool:
    return abs(dx) <= r and abs(dz) <= r and abs(dx) + abs(dz) <= k


def wl_corridor(dx: int, dz: int) -> bool:
    """The four tall corridors of the bottom level, under the arms of the cross."""
    return (abs(dx) <= 2 and 7 <= abs(dz) <= 23) or (abs(dz) <= 2 and 7 <= abs(dx) <= 23)


def wl_iwan(u: int, y: int, top: int = 44) -> bool:
    """The pointed arch of a pavilion's great niche (9 wide, from the main floor up to top + 4)."""
    au = abs(u)
    return (WL_G + 1 <= y <= top and au <= 4) or (y == top + 1 and au <= 3) or (y == top + 2 and au <= 2) \
        or (y == top + 3 and au <= 1) or (y == top + 4 and au == 0)


def wl_template() -> Template:
    """Wan Shi Tong's library (one natural part, ground layer WL_G): a sandstone palace half buried in spirit sand dunes,
    with the library inside it and under it.

    Outside: the main block (65 x 65, walls four thick with two registers of blind pointed arches, carved bands, gilded
    lines and a crenellated parapet), a pavilion in the middle of each facade with a great pointed niche and its own
    dome between two turrets, four corner towers with domes, four slender minarets with two balconies and an open lantern
    under a pointed cap, a roof shaped as a cross of raised ridges, and in the middle the drum and the great golden-ribbed
    onion dome with its spire. Dunes slope away from the walls (highest to the north-west) and leave only a paved sunken
    forecourt clear in front of the main doorway (south), which is the 3 x 4 opening at the back of the south pavilion's
    niche (library_entrance). Windows are blind niches: the building is sealed, three blocks thick at least.

    Inside: the great hall (57 x 57, 22 high) with an upper gallery round the walls and walls of books, a cross of
    walkways over four deep wells (the wings), green lamps on pillars and parapets, arches and beams; the central hall
    at the crossing with a big owl statue and the guardian's place. Each well drops 22 blocks to the bottom level past
    a gallery halfway down, with four shelf stacks 19 high, a stair down from the walkway and a flying stair from the
    gallery to the bottom; one stack in each well hides a library_chest in a nook. On the bottom level four tall
    corridors under the arms (shelves, lamps on pillars, beams, an owl at each end) meet in a crypt with an obelisk.
    From the north end of the cross a spiral stair in the north pavilion climbs to a passage in the north ridge, which
    leads through one 3 x 4 opening (library_dome_entrance) into the dome room: a half hollow ball over a round floor of
    rings, its ceiling ribbed in gold and lit with warm light."""
    S, G, H, c = WL_S, WL_G, WL_H, WL_C
    t = Template(S, H, S)
    rnd = random.Random(1280)
    R, W, P = WL_HALL, WL_WALL, WL_PAV

    def put(dx, y, dz, s, nbt=None):
        t.set(c + dx, y, c + dz, s, nbt)

    def get(dx, y, dz):
        return t.get(c + dx, y, c + dz)

    def solid(dx, y, dz):
        s = get(dx, y, dz)
        return s is not None and s != AIR

    def tile(dx, dz):
        if dx % 8 == 0 and dz % 8 == 0:
            return LIB_GOLD
        if dx % 4 == 0 and dz % 4 == 0:
            return LIB_CARVED
        return LIB_TILES

    sides4 = ((1, 0), (-1, 0), (0, 1), (0, -1))

    # ---- 1. the masses: the main block from the foundation (three under the bottom floor) to the roof terrace, the
    # pavilions and the corner towers, all solid before anything is carved out of them
    for dx in range(-W, W + 1):
        for dz in range(-W, W + 1):
            for y in range(0, WL_ROOF + 1):
                put(dx, y, dz, LIB_SAND)
    for to in WL_ARMS.values():
        for u in range(-6, 7):
            for w in range(W - 7, P + 1):  # over the roof the pavilion reaches back four more (round the stair well)
                for y in range(G - 6 if w >= W - 3 else WL_ROOF + 1, 61):
                    put(to(u, w)[0], y, to(u, w)[1], LIB_SAND)
    towers = [(sx * 33, sz * 33, sx, sz) for sx in (-1, 1) for sz in (-1, 1)]
    for (tx, tz, _sx, _sz) in towers:
        for a in range(-4, 5):
            for b in range(-4, 5):
                if abs(a) + abs(b) <= 6:
                    for y in range(G - 6, 61):
                        put(tx + a, y, tz + b, LIB_SAND)

    # ---- 2. carve the library: the wells from the bottom floor up through the hall, the corridors and the crypt on the
    # bottom level, the great hall over the main floor
    for dx in range(-R, R + 1):
        for dz in range(-R, R + 1):
            pq = wl_well(dx, dz)
            if pq:
                put(dx, WL_L0, dz, tile(dx, dz))
                for y in range(WL_L0 + 1, WL_TOP + 1):
                    put(dx, y, dz, AIR)
                continue
            if wl_corridor(dx, dz) or wl_octagon(dx, dz, 6, 9):
                put(dx, WL_L0, dz, tile(dx, dz))
                for y in range(WL_L0 + 1, 21):
                    put(dx, y, dz, AIR)
            put(dx, G, dz, tile(dx, dz))
            for y in range(G + 1, WL_TOP + 1):
                put(dx, y, dz, AIR)

    def shelf_wall(u, y, y0=WL_L0 + 1, posts=5):
        k = (y - y0) % 6
        if u % posts == 0:
            return LIB_LAMP if k == 3 else LIB_WOOD
        return LIB_WOOD if k == 5 else LIB_SHELF

    # the walls of the wells: books from the bottom floor to the rim, posts with lamps every five, wooden bands
    for dx in range(-R, R + 1):
        for dz in range(-R, R + 1):
            if not wl_well(dx, dz):
                continue
            for (ex, ez) in sides4:
                nx, nz = dx + ex, dz + ez
                if wl_well(nx, nz):
                    continue
                u = nz if ex else nx
                for y in range(WL_L0 + 1, G):
                    if solid(nx, y, nz):
                        put(nx, y, nz, LIB_CARVED if y == G - 1 else (LIB_GOLD if y == G - 2 else shelf_wall(u, y)))

    def in_low(dx, dz):
        return wl_corridor(dx, dz) or wl_octagon(dx, dz, 6, 9)

    # the corridors' and the crypt's walls: books between pillars of the library's stone with lamps
    for dx in range(-R, R + 1):
        for dz in range(-R, R + 1):
            if not in_low(dx, dz):
                continue
            for (ex, ez) in sides4:
                nx, nz = dx + ex, dz + ez
                if in_low(nx, nz) or wl_well(nx, nz):
                    continue
                along = abs(nz if ex else nx)
                for y in range(WL_L0 + 1, 21):
                    if not solid(nx, y, nz):
                        continue
                    if along in (5, 8, 11, 19, 22):  # (not where the doorways into the wells are cut)
                        s = LIB_LAMP if y in (6, 12, 18) else lib_pillar()
                    elif y in (10, 16):
                        s = LIB_WOOD
                    elif y == 20:
                        s = LIB_CARVED
                    else:
                        s = LIB_SHELF
                    put(nx, y, nz, s)
    # beams across the corridors' ceilings, in crosses
    for dx in range(-R, R + 1):
        for dz in range(-R, R + 1):
            if wl_corridor(dx, dz):
                a, b = (dx, dz) if abs(dx) <= 2 else (dz, dx)
                if (b - a) % 6 == 0 or (b + a) % 6 == 0:
                    put(dx, 20, dz, LIB_WOOD)
    # doorways from the corridors into the wells' cross aisles, framed in carved stone
    for to in WL_ARMS.values():
        for side in (-1, 1):
            for w in range(12, 18):
                for y in range(WL_L0 + 1, 11):
                    for u in (3 * side, 4 * side):
                        dx, dz = to(u, w)
                        if 13 <= w <= 16 and y <= 8:
                            put(dx, y, dz, AIR)
                        elif w in (12, 17) or y == 9:
                            put(dx, y, dz, LIB_CARVED)
                for w in (14, 15):
                    dx, dz = to(3 * side, w)
                    put(dx, 9, dz, LIB_LAMP)
    # at the outer end of each corridor a niche with a small owl looking back down the corridor
    for f, to in WL_ARMS.items():
        for u in range(-1, 2):
            for w in range(24, 27):
                for y in range(WL_L0 + 1, 14):
                    put(to(u, w)[0], y, to(u, w)[1], AIR)
        for u in range(-2, 3):
            dx, dz = to(u, 24)
            put(dx, 14, dz, LIB_CARVED)
        dx, dz = to(0, 26)
        put(dx, WL_L0 + 1, dz, LIB_CARVED)
        put(dx, WL_L0 + 2, dz, LIB_GOLD)
        owl_statue(t, c + dx, WL_L0 + 3, c + dz, 0.5, OPPOSITE[f])
        for u in (-1, 1):
            dx, dz = to(u, 26)
            put(dx, WL_L0 + 1, dz, LIB_LAMP)
    # the crypt under the central hall: an obelisk on a stepped base, ringed with lamps
    for dx in range(-3, 4):
        for dz in range(-3, 4):
            if wl_octagon(dx, dz, 3, 4):
                put(dx, WL_L0 + 1, dz, LIB_CARVED if wl_octagon(dx, dz, 2, 3) else LIB_TILES)
            if wl_octagon(dx, dz, 2, 3):
                put(dx, WL_L0 + 2, dz, LIB_GOLD if abs(dx) + abs(dz) == 3 else LIB_CARVED)
    for y in range(WL_L0 + 3, WL_L0 + 13):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                k = WL_L0 + 13 - y
                if abs(dx) + abs(dz) <= (1 if k > 2 else (1 if k > 1 else 0)):
                    put(dx, y, dz, LIB_LAMP if (y == WL_L0 + 5 and abs(dx) + abs(dz) == 1) else (LIB_GOLD if k <= 2 else LIB_CARVED))
    put(0, WL_L0 + 13, 0, LIB_GOLD)
    for (dx, dz) in ((4, 4), (-4, 4), (4, -4), (-4, -4)):
        put(dx, WL_L0 + 1, dz, LIB_CARVED)
        put(dx, WL_L0 + 2, dz, LIB_LAMP)

    # ---- 3. the wells: four shelf stacks, the gallery halfway down, the stairs, the hidden chests
    for sx in (-1, 1):
        for sz in (-1, 1):
            def at(p, q):
                return sx * (p + 5), sz * (q + 5)

            for p0 in (3, 12):
                for q0 in (3, 12):
                    for i in range(5):
                        for j in range(5):
                            dx, dz = at(p0 + i, q0 + j)
                            corner = i in (0, 4) and j in (0, 4)
                            edge = i in (0, 4) or j in (0, 4)
                            for y in range(WL_L0 + 1, 22):
                                if corner:
                                    s = LIB_LAMP if y in (7, 13, 19) else LIB_WOOD
                                elif not edge:
                                    s = LIB_SHELF
                                elif y in (10, 16):
                                    s = LIB_WOOD
                                elif y == 21:
                                    s = LIB_CARVED
                                else:
                                    s = LIB_SHELF
                                put(dx, y, dz, s)
                            put(dx, 22, dz, LIB_LAMP if (i, j) == (2, 2) else (LIB_GOLD if corner else LIB_CARVED))

            def stair_zone(p, q):
                return q >= 17 and p >= 10

            def gallery(p, q):
                return (p <= 2 or p >= 17 or q <= 2 or q >= 17) and not stair_zone(p, q) and p + q >= 3

            for p in range(20):
                for q in range(20):
                    if gallery(p, q):
                        put(at(p, q)[0], WL_L1, at(p, q)[1], LIB_WOOD)
            for p in range(20):
                for q in range(20):
                    if not gallery(p, q):
                        continue
                    for (a, b) in sides4:
                        n = (p + a, q + b)
                        if not (0 <= n[0] <= 19 and 0 <= n[1] <= 19) or n[0] + n[1] < 3 or gallery(*n) or stair_zone(*n):
                            continue
                        if n[0] == 3 and n[1] in (9, 10):
                            continue  # the head of the flying stair
                        ndx, ndz = at(*n)
                        if not solid(ndx, WL_L1 + 1, ndz):
                            dx, dz = at(p, q)
                            put(dx, WL_L1 + 1, dz, DARK_FENCE)
            out = "east" if sx > 0 else "west"
            # down from the walkway: along the outer wall, from the outer corner to the gallery
            for k in range(10):
                for q in (18, 19):
                    dx, dz = at(19 - k, q)
                    put(dx, G - 1 - k, dz, stairs("dark_oak", out))
                dx, dz = at(19 - k, 17)
                put(dx, G - k, dz, DARK_FENCE)
            # from the gallery to the bottom: a flying stair down the middle of the cross aisle
            for k in range(10):
                for q in (9, 10):
                    dx, dz = at(3 + k, q)
                    put(dx, WL_L1 - 1 - k, dz, stairs("dark_oak", OPPOSITE[out]))
            # the hidden chest: a nook inside one stack, its low slot facing an aisle, a lamp in its ceiling
            p0, q0, side = WL_CHESTS[(sx, sz)]
            for i in range(1, 4):
                for j in range(1, 4):
                    for y in range(WL_L0 + 1, WL_L0 + 4):
                        dx, dz = at(p0 + i, q0 + j)
                        put(dx, y, dz, AIR)
            slot = {"p": (4, 2), "-p": (0, 2), "q": (2, 4), "-q": (2, 0)}[side]
            for y in (WL_L0 + 1, WL_L0 + 2):
                dx, dz = at(p0 + slot[0], q0 + slot[1])
                put(dx, y, dz, AIR)
            dx, dz = at(p0 + 2, q0 + 2)
            # which of the four it is: the game fills each with its own treasure (LibraryChestBlockEntity)
            put(dx, WL_L0 + 1, dz, LIB_CHEST, {"id": "avatarbending:library_chest", "Index": list(WL_CHESTS).index((sx, sz))})
            put(dx, WL_L0 + 4, dz, LIB_LAMP)

    # ---- 4. the main floor: the cross of walkways, the central hall, parapets with lamps over the wells, pillars and
    # arches up to the ceiling, the owl statue and the guardian's place
    for dx in range(-R, R + 1):
        for dz in range(-R, R + 1):
            if wl_well(dx, dz):
                continue
            if (dx == 0 and abs(dz) > 8) or (dz == 0 and abs(dx) > 8):
                put(dx, G, dz, LIB_GOLD)  # a golden line down the middle of each arm
            if wl_octagon(dx, dz):
                d = math.hypot(dx, dz)
                put(dx, G, dz, LIB_CARVED if not wl_octagon(dx, dz, 7, 11) else (LIB_GOLD if 4.5 <= d < 5.5 else LIB_TILES))
    for dx in range(-R, R + 1):
        for dz in range(-R, R + 1):
            if wl_well(dx, dz):
                continue
            near = any(wl_well(dx + a, dz + b) for a in (-1, 0, 1) for b in (-1, 0, 1))
            if not near:
                continue
            pq = (abs(dx) - 5, abs(dz) - 5)
            if pq[0] == 20 and pq[1] in (18, 19):
                continue  # the head of the stair down into the well
            put(dx, G + 1, dz, LIB_LAMP if (dx + dz) % 4 == 0 else LIB_CARVED)
    pillar_pq = [(-1, 3), (3, -1), (-1, 10), (10, -1), (-1, 20), (20, -1), (10, 20), (20, 10), (20, 20), (-1, 15), (15, -1),
                 (15, 20), (20, 15)]
    pillars = set()
    for sx in (-1, 1):
        for sz in (-1, 1):
            for (p, q) in pillar_pq:
                pillars.add((sx * (p + 5), sz * (q + 5)))
    for (dx, dz) in pillars:
        put(dx, G + 1, dz, LIB_CARVED)
        for y in range(G + 2, WL_TOP + 1):
            put(dx, y, dz, LIB_LAMP if y in (31, 38, 44) else (LIB_GOLD if y == WL_TOP - 1 else lib_pillar()))
    # arches between the pillars along the wells' edges, hung under the ceiling
    for sx in (-1, 1):
        for sz in (-1, 1):
            for line in ("p", "q"):
                for fixed in (-1, 20):
                    along = sorted(v for (p, q) in pillar_pq for v in ([q] if line == "p" and p == fixed else
                                                                        [p] if line == "q" and q == fixed else []))
                    for v0, v1 in zip(along, along[1:]):
                        for v in range(v0 + 1, v1):
                            p, q = (fixed, v) if line == "p" else (v, fixed)
                            dx, dz = sx * (p + 5), sz * (q + 5)
                            e = min(v - v0, v1 - v)
                            for y in range(WL_TOP - 2, WL_TOP + 1):
                                if y == WL_TOP or (y == WL_TOP - 1 and e <= 2) or (y == WL_TOP - 2 and e <= 1):
                                    put(dx, y, dz, LIB_CARVED)
    # the central hall: a pedestal with the owl, lamps round it, the guardian's place in front (towards the doorway)
    for dx in range(-3, 4):
        for dz in range(-3, 4):
            d = math.hypot(dx, dz)
            if d <= 2.9:
                for y in range(G + 1, G + 4):
                    put(dx, y, dz, LIB_GOLD if (y == G + 3 and d > 1.9) else LIB_CARVED)
    owl_statue(t, c, G + 4, c, 1.0, "south")
    for (dx, dz) in ((5, 0), (-5, 0), (0, -5), (4, 4), (-4, 4), (4, -4), (-4, -4)):
        put(dx, G + 1, dz, lib_pillar())
        put(dx, G + 2, dz, LIB_LAMP)

    # ---- 5. the great hall's walls: books in two storeys round an upper gallery, pilasters with lamps
    def hall_face(u, y):
        if u % 6 == 0:
            return LIB_LAMP if y in (30, 42) else lib_pillar()
        if y in (G + 1, WL_TOP):
            return LIB_CARVED
        if y == WL_L3 - 1:
            return LIB_WOOD
        return LIB_SHELF

    for to in WL_ARMS.values():
        for u in range(-R, R + 1):
            dx, dz = to(u, R + 1)
            for y in range(G + 1, WL_TOP + 1):
                put(dx, y, dz, hall_face(u, y))
    for sx in (-1, 1):  # lamps in the corners, low and under the gallery
        for sz in (-1, 1):
            for y in (G + 3, WL_L3 + 3):
                put(sx * (R + 1), y, sz * R, LIB_LAMP)
                put(sx * R, y, sz * (R + 1), LIB_LAMP)
    for to in WL_ARMS.values():  # the upper gallery: four wide over the walkway, railing on its edge
        for u in range(-R, R + 1):
            for w in range(R - 3, R + 1):
                dx, dz = to(u, w)
                if max(abs(dx), abs(dz)) < R - 3:
                    continue
                put(dx, WL_L3, dz, LIB_WOOD)
                if max(abs(dx), abs(dz)) == R - 3 and (dx, dz) not in pillars:
                    put(dx, WL_L3 + 1, dz, DARK_FENCE)
                if max(abs(dx), abs(dz)) == R - 3 and (dx + dz) % 6 == 0:
                    put(dx, WL_L3 - 1, dz, LIB_CARVED)  # corbels under its edge
    # decision 129: lamps in the walls over the gallery's dim stretches (round 20's gallery could not be reached, its
    # stair was blocked at head height, so the light check never walked it)
    for u in (-9, 9):
        for dx, dz in ((-(R + 1), u), (R + 1, u), (u, -(R + 1)), (u, R + 1)):
            put(dx, WL_L3 + 2, dz, LIB_LAMP)
    # the stairs up to it: along the south wall either side of the doorway, through holes in the gallery
    # (decision 129: the hole in the gallery opens over the last four steps; over three, a head stepping from the
    # seventh step to the eighth hit the gallery floor still lying over the seventh)
    for side in (-1, 1):
        for k in range(11):
            for dz in (R - 1, R):
                put(side * (4 + k), G + 1 + k, dz, stairs("dark_oak", "east" if side > 0 else "west"))
                for y in range(G + 2 + k, G + 5 + k):
                    if y != WL_L3 or k >= 7:
                        if y <= WL_L3:
                            put(side * (4 + k), y, dz, AIR)
        for k in (7, 8, 9):
            put(side * (4 + k), WL_L3 + 1, R - 2, DARK_FENCE)
    # the ceiling: dark beams in crosses over the wells, beams across the arms, coffers with lamps, hanging lamps
    for dx in range(-R, R + 1):
        for dz in range(-R, R + 1):
            put(dx, WL_TOP + 1, dz, LIB_WOOD if (dx % 7 == 0 or dz % 7 == 0) else (LIB_LAMP if (dx % 7 == 3 and dz % 7 == 3) else LIB_CARVED))
            pq = wl_well(dx, dz)
            if pq and (pq[0] == pq[1] or pq[0] + pq[1] == 19):
                put(dx, WL_TOP, dz, LIB_WOOD)
            if (abs(dx) <= 4 and abs(dz) > 8 and dz % 6 == 0) or (abs(dz) <= 4 and abs(dx) > 8 and dx % 6 == 0):
                put(dx, WL_TOP, dz, LIB_WOOD)
    for sx in (-1, 1):
        for sz in (-1, 1):
            dx, dz = sx * 14, sz * 14
            for y in range(WL_TOP - 3, WL_TOP):
                put(dx, y, dz, DARK_FENCE)
            put(dx, WL_TOP - 4, dz, LIB_LAMP)
    for to in WL_ARMS.values():
        for w in (12, 18, 24):
            dx, dz = to(0, w)
            for y in range(WL_TOP - 2, WL_TOP):
                put(dx, y, dz, DARK_FENCE)
            put(dx, WL_TOP - 3, dz, LIB_LAMP)

    # ---- 6. the doorway: a passage 3 wide and 4 high through the south pavilion, lamps in its sides
    for dz in range(R + 1, WL_DOOR[2] + 1):
        for dx in range(-1, 2):
            put(dx, G, dz, LIB_TILES if dx else LIB_GOLD)
            for y in range(G + 1, G + 5):
                put(dx, y, dz, AIR)
        for dx in (-2, 2):
            put(dx, G + 3, dz, LIB_LAMP if dz % 3 == 0 else LIB_CARVED)
        put(-1, G + 5, dz, LIB_CARVED)
        put(0, G + 5, dz, LIB_CARVED)
        put(1, G + 5, dz, LIB_CARVED)

    # ---- 7. the north pavilion's spiral stair (a well 7 x 7 round a core with lamps), from the main floor up to the
    # passage in the north ridge; the door from the hall and the passage out are both on its south side
    wz = -33  # the stair well's centre
    for a in range(-3, 4):
        for b in range(-3, 4):
            put(a, G, wz + b, LIB_TILES)
            for y in range(G + 1, WL_DOME + 5):
                core = abs(a) <= 1 and abs(b) <= 1
                if core:
                    lamp = (abs(a) + abs(b) == 1) and y % 4 == 0
                    put(a, y, wz + b, LIB_LAMP if lamp else LIB_BRICKS)
                else:
                    put(a, y, wz + b, AIR)
    for (a, b) in ((-4, 0), (4, 0), (0, -4), (-4, -3), (4, -3), (-4, 3), (4, 3)):
        for y in range(G + 3, WL_DOME + 4, 6):
            put(a, y, wz + b, LIB_LAMP)
    for a in range(-1, 2):  # the door from the hall
        for y in range(G + 1, G + 5):
            put(a, y, -R - 1, AIR)
    rows = {"S": [[(a, 2), (a, 3)] for a in (1, 0, -1)], "W": [[(-3, b), (-2, b)] for b in (1, 0, -1)],
            "N": [[(a, -3), (a, -2)] for a in (-1, 0, 1)], "E": [[(2, b), (3, b)] for b in (-1, 0, 1)]}
    corners = {"SW": [(-3, 2), (-2, 2), (-3, 3), (-2, 3)], "NW": [(-3, -3), (-2, -3), (-3, -2), (-2, -2)],
               "NE": [(2, -3), (3, -3), (2, -2), (3, -2)], "SE": [(2, 2), (3, 2), (2, 3), (3, 3)]}
    # decision 129: a corner that rises has its step only on the row where the flight comes in; the rest is the landing
    # where it turns (round 20 made all four cells stairs facing one way: up and down half a block twice in a row)
    entry = {"SW": [(-2, 2), (-2, 3)], "NW": [(-3, -2), (-2, -2)], "NE": [(2, -3), (2, -2)], "SE": [(2, 2), (3, 2)]}
    climb = {"S": "west", "W": "north", "N": "east", "E": "south", "SW": "west", "NW": "north", "NE": "east", "SE": "south"}
    plan = [("S", 0), ("SW", 1), ("W", 3), ("NW", 1), ("N", 3), ("NE", 1), ("E", 3), ("SE", 1), ("S", 3),
            ("SW", 1), ("W", 3), ("NW", 1), ("N", 3), ("NE", 0), ("E", 3), ("SE", 1), ("S", 0)]
    h = G
    for name, rise in plan:
        steps = []
        if name in corners:
            h += rise
            if rise:
                steps.append((entry[name], h, climb[name]))
                steps.append(([q for q in corners[name] if q not in entry[name]], h, None))
            else:
                steps.append((corners[name], h, None))
        elif rise == 0:
            steps.append((sum(rows[name], []), h, None))
        else:
            for row in rows[name]:
                h += 1
                steps.append((row, h, climb[name]))
        for cells, hh, f in steps:
            for (a, b) in cells:
                put(a, hh, wz + b, stairs("dark_oak", f) if f else LIB_TILES)
                for y in range(hh + 1, hh + 4):
                    put(a, y, wz + b, AIR)
    assert h == WL_DOME, h

    # ---- 8. the roof: the terrace, the cross of ridges (the north one holds the passage), the drum and the dome room
    for dx in range(-W + 1, W):
        for dz in range(-W + 1, W):
            put(dx, WL_ROOF, dz, LIB_CARVED if (dx % 8 == 0 or dz % 8 == 0) else (LIB_BRICKS if (dx + dz) % 2 else LIB_SAND))
    for to in WL_ARMS.values():
        for u in range(-4, 5):
            for w in range(10, W + 1):
                dx, dz = to(u, w)
                if math.hypot(dx, dz) <= WL_DRUM_OUT:
                    continue
                for y in range(WL_DOME, 61):
                    if get(dx, y, dz) == AIR:
                        continue
                    edge = abs(u) == 4
                    if y == 60 or (edge and y == WL_DOME):
                        s = LIB_CARVED
                    elif edge and y == 58:
                        s = LIB_GOLD
                    elif edge and 54 <= y <= 57 and w % 4 == 0:
                        s = LIB_CARVED
                    else:
                        s = LIB_SAND
                    put(dx, y, dz, s)
                if abs(u) == 4 and w % 2 == 0 and w < W - 7:
                    put(dx, 61, dz, LIB_CARVED)
    # the drum and the dome room in it: a ring floor, golden ribs and warm light on the inside of the dome
    for dx in range(-17, 18):
        for dz in range(-17, 18):
            d = math.hypot(dx, dz)
            if d > 17:
                continue
            ang = math.atan2(dz, dx)
            for y in range(WL_DOME, H):
                hh = y - WL_DRUM_TOP
                if y <= WL_DRUM_TOP:
                    r_out = WL_DRUM_OUT
                else:
                    r_out = profile(WL_DOME_PROFILE, hh)
                    if r_out is None:
                        continue
                if d > r_out:
                    continue
                inner = (d <= WL_DRUM_IN and y > WL_DOME and (y <= WL_DRUM_TOP or math.hypot(d, hh) <= WL_DRUM_IN))
                if inner:
                    put(dx, y, dz, AIR)
                    continue
                skin = d > r_out - 1.2
                rib = any(abs(math.remainder(ang - k * math.pi / 4, 2 * math.pi)) * max(d, 1) < 0.75 for k in range(8))
                if y <= WL_DRUM_TOP:
                    if y == WL_DOME:
                        s = LIB_BRICKS
                    elif y == WL_DRUM_TOP - 1:
                        s = LIB_GOLD
                    elif y == WL_DRUM_TOP:
                        s = LIB_CARVED
                    else:
                        s = LIB_SAND
                elif skin:
                    s = LIB_GOLD if (rib or hh >= 21 or hh in (1, 2)) else (LIB_CARVED if hh in (3, 11) else LIB_SAND)
                else:
                    s = LIB_SAND
                put(dx, y, dz, s)
    # the drum's blind arches outside (not towards the ridges)
    for k in range(12):
        ang = math.radians(15 + 30 * k)
        for y in range(WL_DOME + 2, WL_DRUM_TOP - 1):
            for off in (-1, 0, 1):
                a2 = ang + off / WL_DRUM_OUT
                dx, dz = int(round(WL_DRUM_OUT * 0.97 * math.cos(a2))), int(round(WL_DRUM_OUT * 0.97 * math.sin(a2)))
                top = WL_DRUM_TOP - 3 if off else WL_DRUM_TOP - 2
                if y <= top:
                    put(dx, y, dz, LIB_WOOD)
                elif y == top + 1:
                    put(dx, y, dz, LIB_CARVED)
    # inside the dome room: pilasters and warm lamps round the drum, gold ribs and glowing panels on the dome
    for dx in range(-12, 13):
        for dz in range(-12, 13):
            d = math.hypot(dx, dz)
            if d <= WL_DRUM_IN:
                if d <= 2.5:
                    put(dx, WL_DOME, dz, LIB_GOLD)
                    put(dx, WL_DOME + 1, dz, LIB_GOLD if d <= 1 else LIB_CARVED)
                else:
                    ring = (3.5 <= d < 4.5) or (7.0 <= d < 8.0)
                    spoke = any(abs(math.remainder(math.atan2(dz, dx) - k * math.pi / 4, 2 * math.pi)) * d < 0.6 for k in range(8))
                    put(dx, WL_DOME, dz, LIB_GOLD if ring else (LIB_CARVED if spoke else LIB_TILES))
                continue
            if d > WL_DRUM_IN + 1.6:
                continue
            ang = math.atan2(dz, dx)
            for y in range(WL_DOME + 1, H):
                if get(dx, y, dz) in (None, AIR):
                    continue
                hh = y - WL_DRUM_TOP
                # only the stone that faces the room
                if not any(get(dx + a, y + e, dz + b) == AIR and math.hypot(dx + a, dz + b) <= WL_DRUM_IN + 0.01
                           for (a, e, b) in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0))):
                    continue
                k8 = round(ang / (math.pi / 4)) % 8
                on_rib = abs(math.remainder(ang - k8 * math.pi / 4, 2 * math.pi)) * d < 0.8
                if y <= WL_DRUM_TOP:
                    if on_rib:
                        s = LIB_GOLD if y >= WL_DRUM_TOP - 1 else lib_pillar()
                    elif y == WL_DOME + 4:
                        s = WARM_GLOW
                    elif y == WL_DRUM_TOP:
                        s = LIB_GOLD
                    else:
                        s = LIB_BRICKS
                    put(dx, y, dz, s)
    for dx in range(-11, 12):
        for dz in range(-11, 12):
            for y in range(WL_DRUM_TOP + 1, WL_DRUM_TOP + 12):
                if get(dx, y, dz) in (None, AIR):
                    continue
                if not any(get(dx + a, y + e, dz + b) == AIR for (a, e, b) in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0))):
                    continue
                d = math.hypot(dx, dz)
                elev = math.degrees(math.atan2(y - WL_DRUM_TOP, max(d, 0.01)))
                ang = math.atan2(dz, dx)
                on_rib = any(abs(math.remainder(ang - k * math.pi / 4, 2 * math.pi)) * max(d, 1) < 0.8 for k in range(8))
                if elev > 72:
                    s = WARM_GLOW if d < 1.5 else LIB_GOLD
                elif on_rib:
                    s = LIB_GOLD
                elif 25 <= elev <= 60:
                    s = WARM_GLOW if (int(round(elev / 7)) + int(round(ang * 4))) % 2 == 0 else LIB_GOLD
                else:
                    s = LIB_CARVED
                put(dx, y, dz, s)
    # eight warm lamps on posts round the ring floor, and a light in the middle of the dais
    for k in range(8):
        ang = math.radians(22.5 + 45 * k)
        dx, dz = int(round(6.5 * math.cos(ang))), int(round(6.5 * math.sin(ang)))
        put(dx, WL_DOME + 1, dz, lib_pillar())
        put(dx, WL_DOME + 2, dz, WARM_GLOW)
        put(dx, WL_DOME + 3, dz, LIB_GOLD)
    put(0, WL_DOME + 1, 0, WARM_GLOW)
    # the passage from the top of the stair, south along the north ridge and through the drum's wall
    for dz in range(wz + 3, WL_DOME_DOOR[2] + 1):
        for dx in range(-1, 2):
            put(dx, WL_DOME, dz, LIB_TILES if dx else LIB_GOLD)
            for y in range(WL_DOME + 1, WL_DOME + 5):
                put(dx, y, dz, AIR)
            put(dx, WL_DOME + 5, dz, LIB_CARVED)
        for dx in (-2, 2):
            put(dx, WL_DOME + 3, dz, LIB_LAMP if dz % 3 == 0 else LIB_CARVED)

    # ---- 9. outside: the main walls' faces, the parapet, the pavilions with their great niches, turrets and domes,
    # the corner towers and the minarets
    niche_u = (10, 16, 22)
    for f, to in WL_ARMS.items():
        for u in range(-R, R + 1):
            au = abs(u)
            if au <= 6:
                continue
            for y in range(G, WL_ROOF + 1):
                if y <= G + 3:
                    s = LIB_BRICKS
                elif y in (G + 4, 39, 50, 52):
                    s = LIB_CARVED
                elif y in (40, 51):
                    s = LIB_GOLD
                elif au in (7, 13, 19, 25, 28):
                    s = lib_pillar()
                else:
                    s = LIB_SAND
                put(to(u, W)[0], y, to(u, W)[1], s)
            for uc in niche_u:
                if abs(au - uc) > 2:
                    continue
                for (y0, y1) in ((30, 36), (41, 48)):
                    for y in range(y0, y1 + 3):
                        e = abs(au - uc)
                        hole = (y <= y1 and e <= 1) or (y == y1 + 1 and e == 0)
                        frame = (y <= y1 and e == 2) or (y == y1 + 1 and e == 1) or (y == y1 + 2 and e == 0)
                        dx, dz = to(u, W)
                        bx, bz = to(u, W - 1)
                        if hole:
                            put(dx, y, dz, AIR)
                            put(bx, y, bz, LIB_WOOD)
                        elif frame:
                            put(dx, y, dz, LIB_GOLD if (y == y1 + 2 and e == 0) else LIB_CARVED)
            # the parapet: two thick, crenellated, golden points
            for w in (W - 1, W):
                dx, dz = to(u, w)
                put(dx, WL_ROOF + 1, dz, LIB_SAND)
                if u % 2 == 0:
                    put(dx, WL_ROOF + 2, dz, LIB_CARVED)
            if u % 6 == 0:
                dx, dz = to(u, W)
                put(dx, WL_ROOF + 3, dz, LIB_GOLD)
            # a cornice standing out under the parapet, and a row of corbels under the upper band
            dx, dz = to(u, W + 1)
            put(dx, WL_ROOF, dz, stairs("smooth_sandstone", OPPOSITE[f], "top"))
            if u % 2 == 0:
                put(dx, 49, dz, stairs("smooth_sandstone", OPPOSITE[f], "top"))
    # the pavilions: a great pointed niche (the doorway at the back of the south one), carved frame and gilded border,
    # a cornice and merlons, a dome on a little drum, and a turret at each front corner
    for f, to in WL_ARMS.items():
        depth = 3 if f == "south" else 1
        for u in range(-6, 7):
            for y in range(G, 61):
                for w in range(P - depth + 1, P + 1):
                    if wl_iwan(u, y):
                        put(to(u, w)[0], y, to(u, w)[1], AIR)
                dx, dz = to(u, P)
                if wl_iwan(u, y):
                    bx, bz = to(u, P - depth)
                    inner = (abs(u) <= 2 and y <= 40) or (y == 41 and abs(u) <= 1) or (y == 42 and u == 0)
                    rim = not inner and ((abs(u) <= 3 and y <= 41) or (y == 42 and abs(u) <= 2) or (y == 43 and abs(u) <= 1)
                                         or (y == 44 and u == 0))
                    s = LIB_CARVED if rim else (LIB_WOOD if inner and y > G + 5 else LIB_BRICKS)
                    if inner and y == G + 10 and u == 0:
                        s = LIB_LAMP
                    if f == "south" and abs(u) <= 1 and y <= G + 4:
                        continue  # the doorway
                    put(bx, y, bz, s)
                    continue
                near = any(wl_iwan(u + a, y + e) for a in (-1, 0, 1) for e in (-1, 0, 1))
                near2 = any(wl_iwan(u + a, y + e) for a in (-2, -1, 0, 1, 2) for e in (-2, -1, 0, 1, 2))
                if near:
                    s = LIB_CARVED
                elif near2:
                    s = LIB_GOLD
                elif y <= G + 3:
                    s = LIB_BRICKS
                elif y in (50, 52, 56, 60) or abs(u) == 6:
                    s = LIB_CARVED
                elif y == 51:
                    s = LIB_GOLD
                else:
                    s = LIB_SAND
                put(dx, y, dz, s)
            for w in range(W - 7, P + 1):  # the sides
                for side in (-6, 6):
                    dx, dz = to(side, w)
                    for y in (G + 4, 39, 50, 52, 56, 60):
                        if solid(dx, y, dz):
                            put(dx, y, dz, LIB_CARVED)
                    for y in (40, 51):
                        if solid(dx, y, dz):
                            put(dx, y, dz, LIB_GOLD)
        # lamps either side of the niche, merlons, the dome
        for side in (-5, 5):
            dx, dz = to(side, P)
            if f == "south":
                for w in range(P - 2, P + 1):
                    put(to(side, w)[0], G + 6, to(side, w)[1], LIB_LAMP)
        for u in range(-6, 7):
            for w in range(W - 7, P + 1):
                if (abs(u) == 6 or w in (P, W - 7)) and (u + w) % 2 == 0:
                    dx, dz = to(u, w)
                    put(dx, 61, dz, LIB_CARVED)
        cx, cz = to(0, 35)
        for dx in range(-7, 8):
            for dz in range(-7, 8):
                d = math.hypot(dx, dz)
                for y in range(61, 75):
                    r = 4.6 if y <= 62 else profile(WL_PAV_DOME, y - 63)
                    if r is None or d > r:
                        continue
                    ang = math.atan2(dz, dx)
                    rib = any(abs(math.remainder(ang - k * math.pi / 4, 2 * math.pi)) * max(d, 1) < 0.7 for k in range(8))
                    s = LIB_CARVED if y == 61 else (LIB_BRICKS if y == 62 else (LIB_GOLD if (rib or y - 63 >= 8) and d > r - 1.2 else LIB_SAND))
                    put(cx + dx, y, cz + dz, s)
        put(cx, 74, cz, LIB_GOLD)
        put(cx, 75, cz, END_ROD)
        for side in (-6, 6):  # the turrets
            tx, tz = to(side, P)
            for dx in range(-2, 3):
                for dz in range(-2, 3):
                    d = math.hypot(dx, dz)
                    for y in range(G - 2, 71):
                        r = 1.6 if y <= 64 else 1.6 - (y - 64) * 0.27
                        if d > r:
                            continue
                        s = LIB_GOLD if (y >= 68 or y in (51, 64)) else (LIB_CARVED if y in (G + 4, 39, 50, 56, 60, 63) else LIB_SAND)
                        put(tx + dx, y, tz + dz, s)
            put(tx, 71, tz, END_ROD)
    # the corner towers: bands like the walls, blind niches on the outer faces, a cornice and a ribbed dome
    for (tx, tz, sx, sz) in towers:
        for a in range(-5, 6):
            for b in range(-5, 6):
                if abs(a) + abs(b) > 7 or max(abs(a), abs(b)) > 5:
                    continue
                body = abs(a) <= 4 and abs(b) <= 4 and abs(a) + abs(b) <= 6
                outer = not (abs(a) <= 3 and abs(b) <= 3 and abs(a) + abs(b) <= 5)
                for y in range(G - 6, 64):
                    if body and outer and y <= 60:
                        if y <= G + 3:
                            s = LIB_BRICKS
                        elif y in (G + 4, 39, 50, 52, 60):
                            s = LIB_CARVED
                        elif y in (40, 51):
                            s = LIB_GOLD
                        else:
                            s = LIB_SAND
                        put(tx + a, y, tz + b, s)
                    elif not body and y == 61:
                        put(tx + a, y, tz + b, LIB_CARVED)
                    elif not body and y == 62 and (a + b) % 2 == 0:
                        put(tx + a, y, tz + b, LIB_CARVED)
                    elif body and y == 61:
                        put(tx + a, y, tz + b, LIB_CARVED)
        for (fa, fb) in ((sx, 0), (0, sz)):  # niches on the two outward faces
            for off in (-1, 0, 1):
                a, b = (4 * fa, off) if fa else (off, 4 * fb)
                ia, ib = (3 * fa, off) if fa else (off, 3 * fb)
                for (y0, y1) in ((31, 36), (42, 48)):
                    for y in range(y0, y1 + 2):
                        if y <= y1 or off == 0:
                            put(tx + a, y, tz + b, AIR)
                            put(tx + ia, y, tz + ib, LIB_WOOD)
        for dx in range(-5, 6):
            for dz in range(-5, 6):
                d = math.hypot(dx, dz)
                for y in range(62, 74):
                    r = 3.6 if y <= 63 else profile(WL_SMALL_DOME, y - 64)
                    if r is None or d > r:
                        continue
                    ang = math.atan2(dz, dx)
                    rib = any(abs(math.remainder(ang - k * math.pi / 2, 2 * math.pi)) * max(d, 1) < 0.7 for k in range(4))
                    s = LIB_BRICKS if y <= 63 else (LIB_GOLD if (rib or y >= 70) and d > r - 1.2 else LIB_SAND)
                    put(tx + dx, y, tz + dz, s)
        put(tx, 74, tz, END_ROD)
    # the minarets: a square foot, a round shaft in two stages with a balcony on corbels after each, an open lantern
    # with a lamp and a pointed cap
    for sx in (-1, 1):
        for sz in (-1, 1):
            mx, mz = sx * 41, sz * 41
            for a in range(-5, 6):
                for b in range(-5, 6):
                    d = math.hypot(a, b)
                    for y in range(G - 6, 90):
                        s = None
                        if y <= G + 6:
                            if max(abs(a), abs(b)) <= 3:
                                s = LIB_CARVED if y == G + 6 else LIB_BRICKS
                        elif y <= 56:
                            if d <= 2.6:
                                s = LIB_CARVED if y % 6 == 0 else (LIB_GOLD if y in (G + 7, 45) else LIB_SAND)
                            elif y == 55 and d <= 3.6:
                                s = LIB_CARVED
                            elif y == 56 and d <= 4.3:
                                s = LIB_CARVED
                        elif y == 57:
                            if d <= 2.6:
                                s = LIB_SAND
                            elif 3.3 < d <= 4.3:
                                s = "minecraft:sandstone_wall"
                        elif y <= 73:
                            if d <= 2.2:
                                s = LIB_CARVED if y % 5 == 0 else LIB_SAND
                            elif y == 72 and d <= 3.2:
                                s = LIB_CARVED
                            elif y == 73 and d <= 3.9:
                                s = LIB_CARVED
                        elif y == 74:
                            if d <= 2.2:
                                s = LIB_SAND
                            elif 3.0 < d <= 3.9:
                                s = "minecraft:sandstone_wall"
                        elif y <= 78:
                            if d <= 2.2 and abs(a) == 2 or d <= 2.2 and abs(b) == 2:
                                s = lib_pillar() if (abs(a) + abs(b)) == 2 else None
                            if (a, b) == (0, 0):
                                s = LIB_LAMP if y == 76 else (LIB_CARVED if y == 75 else None)
                        elif y == 79:
                            s = LIB_CARVED if d <= 2.8 else None
                        else:
                            r = 2.5 - (y - 80) * 0.36
                            if d <= r:
                                s = LIB_GOLD if y >= 85 or d > r - 1 and (a == 0 or b == 0) else LIB_SAND
                        if s:
                            put(mx + a, y, mz + b, s)
            put(mx, 87, mz, END_ROD)

    # ---- 10. the forecourt: a paved sunken way through the dunes to the south pavilion's niche, low walls holding the
    # sand back, lamps on posts
    fz0, fz1 = P + 2, P + 12  # decision 129: it ends well inside the template, the dunes bend into the land beyond it
    for dz in range(P - 2, fz1 + 1):
        for dx in range(-5, 6):
            if dz < fz0 and abs(dx) <= 4:
                put(dx, G, dz, LIB_TILES if dx else LIB_GOLD)  # the floor of the niche
                continue
            if dz < fz0:
                continue
            if abs(dx) <= 4:
                put(dx, G - 1, dz, LIB_BRICKS)
                put(dx, G, dz, LIB_GOLD if dx == 0 else (LIB_CARVED if (dz % 4 == 0 or abs(dx) == 4) else LIB_TILES))
                for y in range(G + 1, G + 9):
                    put(dx, y, dz, AIR)
            else:
                for y in range(G - 1, G + 3):
                    put(dx, y, dz, LIB_BRICKS)
                put(dx, G + 3, dz, LIB_CARVED)
                if dz % 4 == 2:
                    put(dx, G + 4, dz, lib_pillar())
                    put(dx, G + 5, dz, LIB_LAMP)
    for dx in (-3, 3):  # two small owls watching the way in
        put(dx, G + 1, fz0 + 1, LIB_CARVED)
        owl_statue(t, c + dx, G + 2, c + fz0 + 1, 0.42, "south")

    # ---- 11. the dunes: spirit sand heaped against the walls (highest on the windward north-west), rippled, sloping
    # away to the ground (only a skin of two). Decision 129: the structure is a mound part, so the game does not place
    # this skin as it is: it fills or cuts the ground to its height, bending it back to the natural ground over the last
    # blocks before the template's edge. Beyond the dunes' reach the skin lies flat at the main floor's level.
    taken = set()
    for (x, y, z) in t.blocks:
        if G <= y <= G + 8:  # the building and its open courts (the wells' air included)
            taken.add((x, z))
    for dz in range(fz0, fz1 + 1):
        for dx in range(-5, 6):
            taken.add((c + dx, c + dz))
    dist = {p: 0.0 for p in taken}
    near = {p: p for p in taken}
    frontier = list(taken)
    while frontier:
        nxt = []
        for (x, z) in frontier:
            for a in (-1, 0, 1):
                for b in (-1, 0, 1):
                    q = (x + a, z + b)
                    if not (0 <= q[0] < S and 0 <= q[1] < S):
                        continue
                    src = near[(x, z)]
                    dd = math.hypot(q[0] - src[0], q[1] - src[1])
                    if dd < dist.get(q, 1e9) - 1e-6:
                        dist[q] = dd
                        near[q] = src
                        nxt.append(q)
        frontier = nxt
    for x in range(S):
        for z in range(S):
            if (x, z) in taken:
                continue
            dx, dz = x - c, z - c
            d = dist.get((x, z), 60.0)
            th = math.atan2(dz, dx)
            wind = (-dx - dz) / (math.hypot(dx, dz) * math.sqrt(2) + 1e-9)  # 1 on the north-west side
            amp = 6.5 + 4.5 * wind + 1.4 * math.sin(3 * th + 0.7)
            reach = 15 + 7 * wind + 3 * math.sin(2 * th + 1.1)
            k = d / max(4.0, reach)
            ripple = 0.9 * math.sin(0.5 * (0.8 * dx - 0.6 * dz) + 1.3 * math.sin(0.11 * dz)) * max(0.0, 1 - k)
            if k < 1:
                hgt = amp * (1 - k) ** 1.5 + ripple
            else:
                hgt = 0.0
            if abs(dx) <= 10 and dz >= P:  # beside the forecourt: no higher than its walls
                hgt = min(hgt, 2 + max(0, abs(dx) - 6) * 1.2)
            if abs(dx) <= 6 and dz > fz1:  # the way out in front of it: level with its floor
                hgt = 0.0
            top = G + int(round(hgt))
            put(dx, top, dz, SPIRIT_SAND)
            put(dx, top - 1, dz, SPIRIT_SAND)

    # ---- 12. the markers the game reads
    put(*WL_DOOR, ab("library_entrance", facing="south"))
    put(*WL_DOME_DOOR, ab("library_dome_entrance", facing="north"))
    # the guardian's place remembers where the openings and the dome room are, as offsets from it (LibraryBlockEntity)
    gx, gy, gz = WL_GUARDIAN
    put(gx, gy, gz, LIB_GUARDIAN, {
        "id": "avatarbending:library",
        "DoorDX": WL_DOOR[0] - gx, "DoorDY": WL_DOOR[1] - gy, "DoorDZ": WL_DOOR[2] - gz,
        "DomeDX": WL_DOME_DOOR[0] - gx, "DomeDY": WL_DOME_DOOR[1] - gy, "DomeDZ": WL_DOME_DOOR[2] - gz,
        "RoomDX": 0 - gx, "RoomDY": WL_DOME + 1 - gy, "RoomDZ": 0 - gz})
    return t


def check_stair_headroom(t: Template, name: str, wood: str = "minecraft:dark_oak_stairs"):
    """Every step of a climbing flight (a stair of `wood` whose next block up the way it faces is a stair or a floor)
    has three free blocks over it, and the top step two (decision 129: a head stepping up the library's gallery stair
    hit the floor over the step below; the walking check never looked up)."""
    bad = []
    for (x, y, z), (st, _n) in t.blocks.items():
        if _name(st) != wood or "half=bottom" not in st:
            continue
        f = st.split("facing=", 1)[1].split(",", 1)[0].split("]", 1)[0]
        fx, fz = FACING_VEC[f]
        nxt = t.get(x + fx, y + 1, z + fz)
        flight = nxt is not None and nxt != AIR and (_name(nxt).endswith("_stairs") or _is_full(nxt))
        for e in range(1, 4 if flight else 3):
            above = t.get(x, y + e, z)
            if above is not None and above != AIR and _name(above) not in MARKERS and _is_full(above):
                bad.append(((x, y, z), e, above))
    assert not bad, f"{name}: steps without headroom (step, blocks up, block): {bad[:6]}"


def check_library(t: Template):
    """The library's rules: the markers (four chests, one in each well; one doorway, one dome opening, one guardian);
    the doorway is an empty 3 x 4 opening in a solid frame; with the doorway sealed (as the game seals it) nothing
    inside reaches the outside, and no outside air comes within three blocks of the inside anywhere (the shell is
    three thick at least, nothing to dig or pearl through); the dome room is entered only through its one opening; and
    every floor inside is lit by the lamps."""
    import numpy as np
    from scipy import ndimage
    c, G = WL_C, WL_G
    chests = [p for p, (s, _n) in t.blocks.items() if s == LIB_CHEST]
    quads = {(1 if x > c else -1, 1 if z > c else -1) for (x, _y, z) in chests}
    assert len(chests) == 4 and len(quads) == 4, f"library chests {chests}"
    for m in ("library_entrance", "library_dome_entrance", "library_guardian"):
        n = sum(1 for s, _n in t.blocks.values() if _name(s) == AB + m)
        assert n == 1, f"{n} {m} markers"
    sx, sy, sz = t.size
    open_ = np.ones((sx, sy, sz), dtype=bool)
    for (x, y, z), (s, _n) in t.blocks.items():
        if s != AIR and _is_full(s) and s not in MARKERS and not _name(s).startswith(AB + "library_entrance") \
                and not _name(s).startswith(AB + "library_dome_entrance"):
            open_[x, y, z] = False

    def opening(marker, facing):
        dx, y, dz = marker
        ax = (1, 0) if FACING_VEC[facing][0] == 0 else (0, 1)
        cells = [(c + dx + a * ax[0], y + e, c + dz + a * ax[1]) for a in (-1, 0, 1) for e in range(4)]
        frame = [(c + dx + a * ax[0], y + e, c + dz + a * ax[1]) for a in (-2, 2) for e in range(4)] + \
                [(c + dx + a * ax[0], y + e, c + dz + a * ax[1]) for a in (-1, 0, 1) for e in (-1, 4)]
        for p in cells:
            assert open_[p], f"the opening at {marker} is blocked at {p}: {t.get(*p)}"
        for p in frame:
            assert not open_[p], f"the opening at {marker} is not framed at {p}: {t.get(*p)}"
        return cells

    door = opening(WL_DOOR, "south")
    dome = opening(WL_DOME_DOOR, "north")
    sealed = open_.copy()
    for p in door:
        sealed[p] = False
    lab, _n = ndimage.label(sealed)
    g = (c + WL_GUARDIAN[0], WL_GUARDIAN[1], c + WL_GUARDIAN[2])
    inside = lab[g]
    border = np.concatenate([lab[0].ravel(), lab[-1].ravel(), lab[:, 0].ravel(), lab[:, -1].ravel(), lab[:, :, 0].ravel(),
                             lab[:, :, -1].ravel()])
    assert inside not in set(border.tolist()), "the library is not sealed: the inside reaches the outside"
    I = lab == inside
    O = sealed & ~I
    near = ndimage.maximum_filter(O.astype(np.uint8), size=7).astype(bool)
    bad = I & near
    bad[c - 6:c + 7, G - 1:G + 9, c + 26:c + WL_PAV + 2] = False  # the doorway's own passage
    pts = np.argwhere(bad)
    assert len(pts) == 0, f"the library's shell is thinner than three blocks next to {[tuple(p) for p in pts[:6]]} ({len(pts)})"
    room = sealed.copy()
    for p in dome:
        room[p] = False
    lab2, _n = ndimage.label(room)
    assert lab2[c, WL_DOME + 2, c] != lab2[g], "the dome room has another way in"
    # light: lamps (and the warm lights of the dome room) through the open cells of the inside
    emit = {LIB_LAMP: 15, WARM_GLOW: 15, END_ROD: 14}
    level = np.zeros((sx, sy, sz), dtype=np.int8)
    queue = []
    for (x, y, z), (s, _n) in t.blocks.items():
        e = emit.get(s, 0)
        if e:
            level[x, y, z] = e
            queue.append((x, y, z))
    i = 0
    while i < len(queue):
        x, y, z = queue[i]
        i += 1
        lv = level[x, y, z] - 1
        if lv <= 0:
            continue
        for (a, b, e) in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            p = (x + a, y + b, z + e)
            if 0 <= p[0] < sx and 0 <= p[1] < sy and 0 <= p[2] < sz and I[p] and level[p] < lv:
                level[p] = lv
                queue.append(p)
    # the floor is every spot a visitor can walk to from the guardian (steps up of one, drops of three at most)
    spots = walkable(t, g)
    lv = [int(level[p]) for p in spots if I[p]]
    dark = [p for p in spots if I[p] and level[p] < 7]
    assert not dark, f"dim floor in the library: {[(p[0] - c, p[1], p[2] - c) for p in dark[:8]]} ({len(dark)})"
    for (dx, y, dz) in (WL_DOOR, WL_DOME_DOOR):
        assert (c + dx, y, c + dz) in spots, f"the opening at {(dx, y, dz)} cannot be walked to"
    assert any(math.hypot(x - c, z - c) < 3 and y > WL_DOME for (x, y, z) in spots), "the dome room cannot be walked to"
    for (x, y, z) in [p for p, (s, _n) in t.blocks.items() if s == LIB_CHEST]:
        assert any(abs(x - a) + abs(z - b) == 2 and y == e for (a, e, b) in spots) or any(
            abs(x - a) + abs(z - b) == 1 and y == e for (a, e, b) in spots), f"the chest at {(x - c, y, z - c)} cannot be reached"
    return {"inside cells": int(I.sum()), "walkable spots": len(spots), "darkest spot": min(lv)}


def walkable(t: Template, start: tuple[int, int, int]) -> set:
    """The spots (the air cell a walker's feet are in) reachable on foot from start: two free cells over something to
    stand on (a full block or stairs), steps up of one, drops of three at most."""
    def free(p):
        s = t.get(*p)
        return s is None or s == AIR or _name(s) in MARKERS or s == "minecraft:cobweb" or _name(s) in (
            ab("spirit_lily"), ab("ghost_grass"), ab("wisp_cap"), ab("soul_reed"), "minecraft:skeleton_skull")

    def support(p):
        s = t.get(*p)
        return s is not None and s != AIR and _name(s) not in MARKERS and (_is_full(s) or "_stairs" in s or s.startswith(LIB_CHEST))

    def spot(p):
        return free(p) and free((p[0], p[1] + 1, p[2])) and support((p[0], p[1] - 1, p[2]))

    sx, sy, sz = t.size
    seen = {start}
    queue = [start]
    while queue:
        x, y, z = queue.pop()
        for (a, b) in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for e in (0, 1, -1, -2, -3):
                q = (x + a, y + e, z + b)
                if q in seen or not (0 <= q[0] < sx and 1 <= q[1] < sy - 1 and 0 <= q[2] < sz) or not spot(q):
                    continue
                if e == 1 and not free((x, y + 2, z)):
                    continue
                if e < 0 and not all(free((q[0], y - k, q[2])) for k in range(0, -e)):
                    continue
                seen.add(q)
                queue.append(q)
                break
    return seen


def wan_shi_tongs_library():
    templates = {"library": wl_template()}
    parts = [Part("library", 0, 0, mode="mound", ground=WL_G, fill=SPIRIT_SAND, blend=20)]
    return templates, parts, 12, {"monster": {"bounding_box": "full", "spawns": []}}


# ---------------------------------------------------------------------------------------------- Koh's lair

KL_S, KL_G, KL_H = 101, 30, 74  # template size, ground layer, height
KL_C = KL_S // 2
KL_TOP = 46  # the cavern's highest ceiling (the floor is near layer 4: 42 high)
KL_MOUND = 33  # how high the mound rises over the ground
KL_SHAFTS = [(6, -4), (-7, 3), (1, 9)]  # where light falls through cracks in the roof onto the tree
KL_CENTER = (-5, -5)  # the koh_lair_center marker's column: in front of the tree, towards the tunnel


def kl_cave_radius(th: float) -> float:
    return 31.0 + 2.6 * math.sin(3 * th + 0.4) + 1.8 * math.sin(5 * th + 1.3)


def kl_floor(dx: int, dz: int) -> int:
    k = math.hypot(dx, dz) / kl_cave_radius(math.atan2(dz, dx))
    return 3 + int(round(5 * k ** 4 + 1.2 * math.sin(0.31 * dx + 0.5) * math.cos(0.27 * dz) + 0.8 * math.sin(0.17 * (dx + dz))))


def kl_ceiling(dx: int, dz: int) -> int:
    k = math.hypot(dx, dz) / kl_cave_radius(math.atan2(dz, dx))
    return int(round(4 + (KL_TOP - 4) * math.sqrt(max(0.0, 1 - k ** 2.2)) + 1.4 * math.sin(0.23 * dx - 0.3) * math.cos(0.19 * dz + 0.8)))


# rock crags standing up out of the mound: (dx, dz, height, radius)
KL_CRAGS = [(14, -9, 10, 5.5), (-13, -17, 12, 6.0), (-19, 7, 9, 5.0), (8, 19, 7, 4.5), (21, 9, 11, 5.0), (-5, -26, 7, 4.5),
            (25, -18, 8, 4.5), (-26, -6, 10, 5.0), (-9, 21, 6, 4.0), (2, -15, 6, 4.5)]


def kl_noise(x: float, z: float) -> float:
    """Smooth irregular noise, about -1 .. 1."""
    return (math.sin(0.23 * x + 0.4) * math.cos(0.19 * z) + 0.7 * math.sin(0.11 * x - 0.17 * z + 2.0)
            + 0.5 * math.sin(0.37 * z + 0.5 + 0.2 * x) + 0.35 * math.sin(0.53 * x - 0.41 * z + 1.1)) / 2.1


def kl_mound(dx: int, dz: int) -> int | None:
    """The mound's top over a column (None outside it): a broad hill, roughened, with crags standing out of it."""
    r, th = math.hypot(dx, dz), math.atan2(dz, dx)
    rm = 47 + 2.5 * math.sin(2 * th + 0.5) + 1.5 * math.sin(5 * th) + 1.2 * math.sin(9 * th + 2)
    if r >= rm:
        return None
    k = r / rm
    h = KL_MOUND * (1 - k * k) ** 1.25 + 3.0 * kl_noise(dx, dz) * (1 - k) ** 0.5
    for (cx, cz, ch, cr) in KL_CRAGS:
        d = math.hypot((dx - cx) * 1.15, dz - cz)
        if d < cr:
            h += ch * (1 - d / cr) ** 1.4
    return KL_G + max(0, int(round(h)))


def kl_rock(x: int, y: int, z: int) -> str:
    """Koh's stone with streaks and patches of wild stone."""
    n = math.sin(0.31 * x + 0.7) + math.sin(0.27 * z - 1.3) + math.sin(0.19 * (x + z) + 0.23 * y) + 0.8 * math.sin(0.45 * y + 0.1 * x)
    return ab("wild_stone") if n > 1.9 else ab("koh_stone")


def kl_template() -> Template:
    """Koh's lair (one natural part, ground layer KL_G): a dark mound of Koh's stone rising from the plains, mossy and
    cragged with dead snags on it, and a cave mouth in a rock face on its south side. A winding tunnel runs in and down
    round the cavern (cobwebs, a few dim wisp caps) and opens high on its north-west side into a vast round cavern about
    64 across and 42 high, its floor near the bottom of the world. In the middle stands a huge dead tree: a trunk six
    wide at the base twisted from three strands, gnarled branches reaching out and up and hooking down at their tips
    like claws, roots running over the floor and up into the walls. Light falls on it through three cracks in the roof;
    stalactites, stalagmites, pale moss, cobwebs, bones and a few glowing wisp caps. The marker koh_lair_center stands
    on the floor in front of the tree."""
    S, G, H, c = KL_S, KL_G, KL_H, KL_C
    t = Template(S, H, S)
    rnd = random.Random(4400)
    STONE, WILD, MOSS, ROOTS = ab("koh_stone"), ab("wild_stone"), ab("pale_moss"), ab("koh_roots")
    COBWEB, WISP, GHOST = "minecraft:cobweb", ab("wisp_cap"), ab("ghost_grass")

    def put(dx, y, dz, s):
        t.set(c + dx, y, c + dz, s)

    def get(dx, y, dz):
        return t.get(c + dx, y, c + dz)

    def bark(vx, vy, vz):
        return ab("koh_bark", axis=max((abs(vx), "x"), (abs(vy), "y"), (abs(vz), "z"))[1])

    # ---- the rock: the mound over the ground, solid rock round the cavern and the tunnel down to the bottom layer
    for dx in range(-c, c + 1):
        for dz in range(-c, c + 1):
            top = kl_mound(dx, dz)
            r = math.hypot(dx, dz)
            if top is None and r > 46:
                continue
            top = KL_G if top is None else top
            flat = all(abs((kl_mound(dx + a, dz + b) or KL_G) - top) <= 1 for (a, b) in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            for y in range(0 if r <= 46 else KL_G - 4, top + 1):
                s = kl_rock(dx, y, dz)
                if y == top and flat and kl_noise(dx * 1.7 + 9, dz * 1.7 - 4) > 0.15:
                    s = MOSS
                put(dx, y, dz, s)
    # a cliff round the cave mouth (south), its face steep, the mouth framed in pale wild stone
    for dx in range(-13, 14):
        for dz in range(34, c + 1):
            dd = math.hypot(dx * 0.85, (dz - 42) * (1.0 if dz < 42 else 1.9))
            hgt = int(17 - dd * 1.05 + 1.5 * kl_noise(dx * 2, dz * 2))
            for y in range(KL_G - 3, KL_G + hgt + 1):
                if get(dx, y, dz) in (None, AIR):
                    put(dx, y, dz, kl_rock(dx, y, dz))
    # ---- the cavern
    cave = {}
    for dx in range(-40, 41):
        for dz in range(-40, 41):
            if math.hypot(dx, dz) >= kl_cave_radius(math.atan2(dz, dx)):
                continue
            f, ce = kl_floor(dx, dz), kl_ceiling(dx, dz)
            if ce < f + 3:
                continue
            cave[(dx, dz)] = (f, ce)
            for y in range(f + 1, ce + 1):
                put(dx, y, dz, AIR)
    # ---- the tunnel: in from the mouth, round the cavern going down, out onto a ledge over the cavern floor
    path = [(0.0, 52.0 - i, KL_G + 1 - i * 0.42) for i in range(13)]
    th0, n = math.pi / 2, 120
    for i in range(1, n + 1):
        th = th0 + i * 2.2 / n
        path.append((40 * math.cos(th), 40 * math.sin(th), path[12][2] - i * 17.5 / n))
    th1 = th0 + 2.2
    for i in range(1, 15):
        r = 40 - i
        path.append((r * math.cos(th1), r * math.sin(th1), path[-1][2] - 0.3))
    for (px, pz, fy) in path:
        for a in range(-4, 5):
            for b in range(-4, 5):
                hr = math.hypot(a, b)
                if hr > 3.3:
                    continue
                x, z = int(round(px)) + a, int(round(pz)) + b
                f = int(round(fy))
                for y in range(f + 1, f + 7 - int(hr * hr / 4.4)):
                    put(x, y, z, AIR)
    for i, (px, pz, fy) in enumerate(path):
        x, z, f = int(round(px)), int(round(pz)), int(round(fy))
        if i % 14 == 7 and get(x, f, z) not in (None, AIR):
            put(x, f, z, MOSS)
            put(x, f + 1, z, WISP)
        if i % 9 == 4:
            for (a, b) in ((2, 2), (-2, -2), (2, -2), (-2, 2)):
                if get(x + a, f + 4, z + b) == AIR and get(x + a, f + 5, z + b) not in (None, AIR) and rnd.random() < 0.5:
                    put(x + a, f + 4, z + b, COBWEB)
    # the mouth: its rim pale wild stone and moss, bones and a skull on its sill, two dead snags over it
    for dx in range(-7, 8):
        for dz in range(40, c + 1):
            for y in range(KL_G - 1, KL_G + 12):
                s = get(dx, y, dz)
                if s in (None, AIR):
                    continue
                if any(get(dx + a, y + e, dz + b) == AIR for (a, e, b) in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1))):
                    if dz >= 44 or y > KL_G:
                        put(dx, y, dz, WILD if (dx + y) % 3 else MOSS)
    for (dx, dz, s) in ((-2, 47, "minecraft:bone_block[axis=x]"), (2, 45, f"minecraft:skeleton_skull[powered=false,rotation=8]"),
                        (1, 48, "minecraft:bone_block[axis=z]")):
        for y in range(KL_G - 3, KL_G + 6):
            if get(dx, y, dz) == AIR and get(dx, y - 1, dz) not in (None, AIR):
                put(dx, y, dz, s)
                break
    for sx in (-9, 9):
        top = KL_G
        for y in range(KL_G + 16, KL_G - 2, -1):
            if get(sx, y, 46) not in (None, AIR):
                top = y
                break
        for y in range(top + 1, top + 6):
            put(sx, y, 46, bark(0, 1, 0))
        put(sx + (1 if sx > 0 else -1), top + 5, 46, bark(1, 0, 0))
        put(sx, top + 6, 46 - 1, bark(0, 0, 1))
        put(sx + (1 if sx > 0 else -1), top + 6, 46, COBWEB)
    # ---- the light shafts: narrow cracks from the top of the mound into the cavern's roof
    for (sx, sz) in KL_SHAFTS:
        for (a, b) in ((0, 0), (1, 0), (1, 1), (0, -1)):
            x, z = sx + a, sz + b
            top = kl_mound(x, z) or KL_G
            for y in range(kl_ceiling(x, z) - 1, top + 2):
                put(x, y, z, AIR)
        for (a, b) in ((-1, 0), (2, 1), (0, 1), (1, -1), (2, 0), (-1, -1)):
            top = kl_mound(sx + a, sz + b)
            if top is not None:
                put(sx + a, top + 1, sz + b, STONE)
    # ---- the tree
    f0 = kl_floor(0, 0)
    tree = set()

    def blob(x, y, z, r, s, only_air=True):
        n = int(math.ceil(r))
        for a in range(-n, n + 1):
            for b in range(-n, n + 1):
                for e in range(-n, n + 1):
                    if a * a + b * b + e * e <= r * r + 0.2:
                        p = (int(round(x)) + a, int(round(y)) + e, int(round(z)) + b)
                        if not only_air or get(*p) == AIR:
                            put(*p, s)
                            tree.add(p)

    def limb(x, y, z, psi, L, r0, r1, up, curl, wob=0.25, clip=True):
        """A branch from (x, y, z): out along psi, rising at `up` degrees and bending down by `curl` towards its tip,
        thick (r0) at its foot and thin (r1) at its tip. Returns the points along it."""
        pts = []
        ds = 0.45
        n = max(2, int(L / ds))
        for j in range(n):
            f = j / n
            el = math.radians(up - curl * f ** 1.5)
            a = psi + wob * math.sin(f * 5 + psi * 3)
            vx, vy, vz = math.cos(el) * math.cos(a), math.sin(el), math.cos(el) * math.sin(a)
            x, y, z = x + vx * ds, y + vy * ds, z + vz * ds
            pts.append((x, y, z))
            r = r1 + (r0 - r1) * (1 - f) ** 0.8
            m = int(math.ceil(r))
            for aa in range(-m, m + 1):
                for bb in range(-m, m + 1):
                    for e in range(-m, m + 1):
                        if aa * aa + bb * bb + e * e <= r * r + 0.2:
                            p = (int(round(x)) + aa, int(round(y)) + e, int(round(z)) + bb)
                            if not clip or get(*p) == AIR:
                                put(*p, bark(vx, vy, vz) if r > 0.75 else ROOTS)
                                tree.add(p)
        return pts

    # the trunk: three strands twisting round each other, flared into buttresses at the foot
    th_ = 40
    for y in range(f0 + 1, f0 + th_):
        h = y - f0
        ax, az = 1.6 * math.sin(h * 0.085), 1.3 * math.sin(h * 0.07 + 1.0)
        for k in range(3):
            ph = h * 0.19 + k * 2 * math.pi / 3
            rho = max(0.7, 2.3 - h * 0.035)
            cx_, cz_ = ax + rho * math.cos(ph), az + rho * math.sin(ph)
            rs = max(1.0, 2.4 - h * 0.035) + max(0.0, 5 - h) * 0.75
            for a in range(-9, 10):
                for b in range(-9, 10):
                    if math.hypot(a - cx_, b - cz_) <= rs:
                        put(a, y, b, bark(0, 1, 0))
                        tree.add((a, y, b))
    # the branches: eight great limbs from the upper trunk reaching out and up, then hooking down like claws, each
    # with two side branches, and three crooked fingers at every tip
    for i in range(8):
        psi = i * 2 * math.pi / 8 + 0.35 * math.sin(i * 1.7)
        h0 = 17 + (i * 5) % 16
        x0, z0 = 1.6 * math.sin(h0 * 0.085), 1.3 * math.sin(h0 * 0.07 + 1.0)
        L = 22 + (i * 7) % 9
        pts = limb(x0, f0 + h0, z0, psi, L, 2.4, 0.7, 62 - (i % 3) * 8, 115)
        for (frac, dpsi, ln) in ((0.38, 0.8, 0.5), (0.6, -0.75, 0.42)):
            sx_, sy_, sz_ = pts[int(frac * len(pts))]
            sub = limb(sx_, sy_, sz_, psi + dpsi, L * ln, 1.3, 0.5, 45, 120)
            ex, ey, ez = sub[-1]
            for d in (-0.6, 0.6):
                limb(ex, ey, ez, psi + dpsi + d, 3.5, 0.6, 0.5, -10, 70, wob=0.0)
        ex, ey, ez = pts[-1]
        for d in (-0.7, 0.0, 0.7):
            limb(ex, ey, ez, psi + d, 5, 0.75, 0.5, 0, 90, wob=0.0)
    # the crown: two limbs carrying on straight up from the top of the trunk towards the roof
    top_x, top_z = 1.6 * math.sin(th_ * 0.085), 1.3 * math.sin(th_ * 0.07 + 1.0)
    for psi in (0.9, 4.0):
        limb(top_x, f0 + th_ - 1, top_z, psi, 12, 1.5, 0.6, 72, 60)
    # the roots: over the floor, half sunk in it, and up into the walls
    for k in range(11):
        psi = k * 2 * math.pi / 11 + 0.25 * math.sin(k * 2.3)
        x, z, s = 2.5 * math.cos(psi), 2.5 * math.sin(psi), 0.0
        climbing, y = 0, None
        while s < 40 and climbing < 7:
            a = psi + 0.35 * math.sin(s * 0.21 + k)
            r = max(0.6, 2.2 - s * 0.045)
            if climbing:
                y += 1
                x, z = x + 0.35 * math.cos(a), z + 0.35 * math.sin(a)
                climbing += 1
            else:
                x, z = x + 0.6 * math.cos(a), z + 0.6 * math.sin(a)
                key = (int(round(x)), int(round(z)))
                if key not in cave:
                    climbing, y = 1, (y if y is not None else f0)
                else:
                    y = cave[key][0] + 0.5
            s += 0.6
            n = int(math.ceil(r))
            for aa in range(-n, n + 1):
                for bb in range(-n, n + 1):
                    for e in range(-n, n + 1):
                        if aa * aa + bb * bb + e * e <= r * r + 0.2:
                            p = (int(round(x)) + aa, int(round(y)) + e, int(round(z)) + bb)
                            if e >= -1:
                                put(*p, bark(math.cos(a), 0.6 if climbing else 0, math.sin(a)) if r > 1.0 else ROOTS)
                                tree.add(p)
    # ---- the cavern's dressing: moss on the floor, stalactites and stalagmites, cobwebs, bones, wisp caps
    for (dx, dz), (f, ce) in cave.items():
        if get(dx, f, dz) == STONE and math.sin(0.21 * dx + 0.4) * math.cos(0.17 * dz) + 0.5 * math.sin(0.4 * (dx - dz)) > 0.35:
            put(dx, f, dz, MOSS)
    cols = sorted(cave)
    for _ in range(46):
        dx, dz = rnd.choice(cols)
        f, ce = cave[(dx, dz)]
        if math.hypot(dx, dz) < 5:
            continue
        ln = rnd.randint(2, 7)
        for i in range(ln):
            if get(dx, ce - i, dz) == AIR and ce - i > f + 3:
                put(dx, ce - i, dz, STONE)
        if ln >= 5:
            for (a, b) in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                for i in range(2):
                    if get(dx + a, ce - i, dz + b) == AIR:
                        put(dx + a, ce - i, dz + b, STONE)
    for _ in range(26):
        dx, dz = rnd.choice(cols)
        f, ce = cave[(dx, dz)]
        if math.hypot(dx, dz) < 9 or get(dx, f + 1, dz) != AIR:
            continue
        for i in range(1, rnd.randint(2, 5)):
            put(dx, f + i, dz, STONE)
    for (x, y, z) in sorted(tree):
        for (a, e, b) in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
            p = (x + a, y + e, z + b)
            if get(*p) == AIR and rnd.random() < 0.035 and get(p[0], p[1] - 1, p[2]) == AIR:
                put(*p, COBWEB)
    for _ in range(16):
        dx, dz = rnd.choice(cols)
        f, _ce = cave[(dx, dz)]
        if math.hypot(dx, dz) < 6 or get(dx, f + 1, dz) != AIR or get(dx, f, dz) in (None, AIR):
            continue
        put(dx, f + 1, dz, "minecraft:bone_block[axis=x]" if rnd.random() < 0.5 else "minecraft:bone_block[axis=z]")
        for (a, b) in ((1, 0), (0, 1)):
            if get(dx + a, f + 1, dz + b) == AIR and get(dx + a, f, dz + b) not in (None, AIR):
                put(dx + a, f + 1, dz + b, f"minecraft:skeleton_skull[powered=false,rotation={rnd.randint(0, 15)}]")
                break
    placed = 0
    for (dx, dz) in rnd.sample(cols, len(cols)):
        f, _ce = cave[(dx, dz)]
        if get(dx, f, dz) == MOSS and get(dx, f + 1, dz) == AIR and math.hypot(dx, dz) > 5:
            put(dx, f + 1, dz, WISP)
            placed += 1
            if placed >= 22:
                break
    # ---- the mound's top: dead snags, ghost grass on the moss
    for (sx, sz, h) in ((-14, -10, 6), (12, -16, 5), (-20, 12, 4), (17, 13, 7)):
        top = kl_mound(sx, sz)
        if top is None:
            continue
        for y in range(top + 1, top + h + 1):
            put(sx, y, sz, bark(0, 1, 0))
        for (a, b, e) in ((1, 0, h - 1), (-1, 0, h - 2), (0, 1, h), (2, 0, h), (-2, -1, h - 1)):
            put(sx + a, top + e, sz + b, bark(a, 0, b))
        put(sx + 2, top + h + 1, sz, COBWEB)
    for dx in range(-48, 49):
        for dz in range(-48, 49):
            top = kl_mound(dx, dz)
            if top is not None and get(dx, top, dz) == MOSS and get(dx, top + 1, dz) is None and rnd.random() < 0.35:
                put(dx, top + 1, dz, GHOST)
    # ---- the marker: on the floor in front of the tree
    mx, mz = KL_CENTER
    f = cave[(mx, mz)][0]
    put(mx, f, mz, STONE)
    for y in range(f + 1, f + 4):
        put(mx, y, mz, AIR)
    put(mx, f + 1, mz, ab("koh_lair_center"))
    return t


def check_kohs_lair(t: Template):
    """One marker, and a walk from it out of the cave mouth (steps up of one, drops of three at most)."""
    marks = [p for p, (s, _n) in t.blocks.items() if s == ab("koh_lair_center")]
    assert len(marks) == 1, marks

    def open_(p):
        s = t.get(*p)
        return s is None or s in (AIR, "minecraft:cobweb") or s in MARKERS or not _is_full(s) and "bark" not in s

    def stand(p):
        x, y, z = p
        return open_(p) and open_((x, y + 1, z)) and not open_((x, y - 1, z)) and t.get(x, y - 1, z) is not None

    start = marks[0]
    seen, queue = {start}, [start]
    out = False
    while queue:
        x, y, z = queue.pop()
        if z >= KL_C + 50:
            out = True
            break
        for (a, b) in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for e in (1, 0, -1, -2, -3):
                q = (x + a, y + e, z + b)
                if q not in seen and 0 <= q[0] < KL_S and 0 <= q[2] < KL_S and 1 <= q[1] < KL_H - 1 and stand(q):
                    if e == 1 and not open_((x, y + 2, z)):
                        continue
                    seen.add(q)
                    queue.append(q)
                    break
    assert out, f"no way from Koh's lair to the cave mouth ({len(seen)} spots reached)"
    return len(seen)


def kohs_lair():
    templates = {"lair": kl_template()}
    parts = [Part("lair", 0, 0, mode="natural", ground=KL_G, fill=ab("koh_stone"))]
    return templates, parts, 12, {}


# ---------------------------------------------------------------------------------------------- the Fog of Lost Souls

# each horn: (length, base radius, how far it bends over in degrees, lean, twist, direction, base offset (x, z))
FOG_HORNS = {
    "fog_horn_1": [(34, 4.2, 205, 0, 0.35, 0.0, (0, 0))],
    "fog_horn_2": [(25, 3.1, 250, 8, -0.6, 1.2, (0, 0))],
    "fog_horn_3": [(42, 5.0, 175, 18, 0.25, 2.4, (0, 0))],
    "fog_horn_4": [(21, 2.9, 215, 4, 0.5, 0.4, (0, 0)), (16, 2.3, 235, 10, -0.4, 3.3, (5, 2))],
}
FH_SINK = 4  # how deep a horn's root goes into the ground


def fog_horn_template(spec: list, seed: int) -> tuple[Template, int]:
    """A great horn of dark horn stone rising from ash and curling over like a claw (or two from one root): a tube along
    a curve that starts upright, bends over by `bend` degrees and twists a little sideways, tapering to a point, with
    rings of ashen stone round it and ash and boulders at its foot. Returns the template and its ground layer."""
    rnd = random.Random(seed)
    cells: dict = {}
    for (L, r0, bend, lean, twist, az, (ox, oz)) in spec:
        path = [(float(ox), float(y), float(oz), (0.0, 1.0, 0.0), r0 + 0.5) for y in range(-FH_SINK - 1, 1)]
        x, y, z = float(ox), 0.0, float(oz)
        ds = 0.4
        n = int(L / ds)
        for i in range(n):
            f = i / n
            el = math.radians(90 - lean * f - bend * f ** 1.35)
            psi = az + twist * f
            v = (math.cos(el) * math.cos(psi), math.sin(el), math.cos(el) * math.sin(psi))
            x, y, z = x + v[0] * ds, y + v[1] * ds, z + v[2] * ds
            path.append((x, y, z, v, r0 * (1 - f) ** 0.85 + 0.4))
        for i, (px, py, pz, v, r) in enumerate(path):
            band = i % 10 < 2 and py > 0.5
            axis = max((abs(v[0]), "x"), (abs(v[1]), "y"), (abs(v[2]), "z"))[1]
            m = int(math.ceil(r))
            for a in range(-m, m + 1):
                for b in range(-m, m + 1):
                    for e in range(-m, m + 1):
                        dd = a * a + b * b + e * e
                        if dd <= r * r:
                            key = (int(round(px)) + a, int(round(py)) + e, int(round(pz)) + b)
                            outer = dd > (r - 1.1) ** 2
                            cells[key] = ab("ashen_stone") if band and outer else ab("horn_stone", axis=axis)
        # ash and boulders round its foot
        for _ in range(int(10 + r0 * 3)):
            ang = rnd.uniform(0, 2 * math.pi)
            d = r0 + rnd.uniform(0.5, 4.5)
            bx, bz = int(round(ox + d * math.cos(ang))), int(round(oz + d * math.sin(ang)))
            cells.setdefault((bx, 0, bz), ab("soul_ash"))
            if rnd.random() < 0.4:
                cells.setdefault((bx, 1, bz), ab("ashen_stone") if rnd.random() < 0.6 else ab("soul_ash"))
    xs = [k[0] for k in cells]
    ys = [k[1] for k in cells]
    zs = [k[2] for k in cells]
    t = Template(max(xs) - min(xs) + 1, max(ys) - min(ys) + 1, max(zs) - min(zs) + 1)
    for (x, y, z), s in cells.items():
        t.set(x - min(xs), y - min(ys), z - min(zs), s)
    return t, -min(ys)


def fog_horn(name: str):
    def builder():
        t, g = fog_horn_template(FOG_HORNS[name], sum(map(ord, name)))
        # rigid and nothing filled under it (seabed mode, on land): a curl over open ground must not grow a column
        return {"horn": t}, [Part("horn", 0, 0, mode="seabed", ground=g)], 12, {}
    return builder


# ---------------------------------------------------------------------------------------------- ruins on the plains

def spirit_ruin_template(kind: int) -> Template:
    """A small weathered ruin of wild stone (a natural part, ground layer 2, on a footing of wild stone) overgrown with
    the plains' spirit plants: 1, a broken shrine on a platform with four snapped pillars, a fallen one and a mossy
    altar with a glowing wisp cap; 2, a broken ring of standing stones (two fallen) round a little dais; 3, the shell
    of a small house, its walls broken to different heights, a fallen corner, a stair to nowhere."""
    rnd = random.Random(300 + kind)
    WSB, CWS, WS = ab("wild_stone_bricks"), ab("chiseled_wild_stone"), ab("wild_stone")
    TURF, LOAM, MOSS = ab("spirit_turf"), ab("spirit_loam"), ab("pale_moss")
    LILY, GG, WISP, REED = ab("spirit_lily"), ab("ghost_grass"), ab("wisp_cap"), ab("soul_reed")
    g = 2
    size = {1: (15, 12, 15), 2: (19, 9, 19), 3: (15, 9, 13)}[kind]
    t = Template(*size)
    cx, cz = size[0] // 2, size[2] // 2

    def plant_on(x, z, y, ground, plants):
        t.set(x, y, z, ground)
        if rnd.random() < 0.75:
            t.set(x, y + 1, z, rnd.choice(plants))

    if kind == 1:
        for a in range(-6, 7):
            for b in range(-6, 7):
                x, z = cx + a, cz + b
                rim = max(abs(a), abs(b)) == 6
                if rim and rnd.random() < 0.35:
                    plant_on(x, z, g, TURF, (GG, LILY))
                    t.set(x, g - 1, z, WS)
                    continue
                t.set(x, g - 1, z, WS)
                t.set(x, g - 2, z, WS)
                r = rnd.random()
                if r < 0.14:
                    plant_on(x, z, g, TURF, (LILY, GG, GG))
                elif r < 0.22:
                    t.set(x, g, z, MOSS)
                else:
                    t.set(x, g, z, WSB)
                if max(abs(a), abs(b)) <= 4 and not (max(abs(a), abs(b)) == 4 and rnd.random() < 0.3):
                    t.set(x, g + 1, z, CWS if max(abs(a), abs(b)) == 4 and (a + b) % 2 == 0 else WSB)
        for (a, b, h) in ((-3, -3, 7), (3, -3, 3), (3, 3, 5), (-3, 3, 2)):
            for y in range(g + 2, g + 2 + h):
                t.set(cx + a, y, cz + b, CWS if y == g + 2 or (h == 7 and y == g + 1 + h) else WSB)
            t.set(cx + a, g + 2 + h, cz + b, MOSS)
        for i in range(4):  # the fallen pillar
            t.set(cx - 5 + i, g + 2, cz + 5, WSB if i < 3 else CWS)
        t.set(cx, g + 2, cz, CWS)
        t.set(cx, g + 3, cz, MOSS)
        t.set(cx, g + 4, cz, WISP)
        for a in range(-1, 2):  # steps up on the south side
            t.set(cx + a, g + 1, cz + 5, WSB)
            t.set(cx + a, g, cz + 6, WSB)
    elif kind == 2:
        for a in range(-9, 10):
            for b in range(-9, 10):
                d = math.hypot(a, b)
                if d > 8.6:
                    continue
                x, z = cx + a, cz + b
                t.set(x, g - 1, z, WS)
                if 5.5 <= d <= 7.0 and rnd.random() < 0.65:
                    t.set(x, g, z, WSB if rnd.random() < 0.8 else MOSS)
                elif rnd.random() < 0.3:
                    plant_on(x, z, g, TURF, (GG, GG, LILY))
                else:
                    t.set(x, g, z, TURF)
        for k in range(8):
            ang = k * math.pi / 4 + 0.2
            x, z = cx + int(round(6.3 * math.cos(ang))), cz + int(round(6.3 * math.sin(ang)))
            if k in (2, 5):  # fallen outwards
                for i in range(4):
                    t.set(x + int(round(i * math.cos(ang))), g + 1, z + int(round(i * math.sin(ang))), WS if i < 3 else CWS)
                continue
            h = 3 + (k * 5) % 3
            for y in range(g + 1, g + 1 + h):
                t.set(x, y, z, WS if y < g + h else CWS)
            t.set(x, g + 1 + h, z, MOSS)
        for a in range(-1, 2):
            for b in range(-1, 2):
                t.set(cx + a, g + 1, cz + b, CWS if a == 0 or b == 0 else WSB)
        t.set(cx, g + 2, cz, MOSS)
        t.set(cx, g + 3, cz, WISP)
        for (a, b) in ((2, 0), (-2, 0), (0, 2), (0, -2)):
            t.set(cx + a, g, cz + b, TURF)
            t.set(cx + a, g + 1, cz + b, LILY)
    else:
        x0, x1, z0, z1 = cx - 5, cx + 5, cz - 4, cz + 4
        for x in range(x0 - 1, x1 + 2):
            for z in range(z0 - 1, z1 + 2):
                t.set(x, g - 1, z, WS)
                inside = x0 < x < x1 and z0 < z < z1
                if inside:
                    r = rnd.random()
                    if r < 0.25:
                        plant_on(x, z, g, LOAM, (REED, GG))
                    elif r < 0.35:
                        t.set(x, g, z, MOSS)
                    else:
                        t.set(x, g, z, WSB)
                elif (x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1)) and rnd.random() < 0.4:
                    plant_on(x, z, g, TURF, (GG, LILY))
                elif x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1):
                    t.set(x, g, z, TURF)
                else:
                    t.set(x, g, z, WSB)
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if not (x in (x0, x1) or z in (z0, z1)):
                    continue
                if z == z1 and cx - 1 <= x <= cx:
                    continue  # the doorway
                h = int(2 + 2.5 * (1 + math.sin(0.9 * x + 0.6 * z)) / 2 * 2)
                if x >= x1 - 1 and z <= z0 + 1:
                    h = 0  # the fallen corner
                for y in range(g + 1, g + 1 + h):
                    t.set(x, y, z, WSB if rnd.random() < 0.85 else WS)
                if h and rnd.random() < 0.4:
                    t.set(x, g + 1 + h, z, MOSS)
        for (a, b, h) in ((x1 + 1, z0, 1), (x1 + 2, z0 + 1, 1), (x1, z0 - 1, 2), (x1 + 1, z0 - 1, 1)):
            for y in range(g + 1, g + 1 + h):
                t.set(a, y, b, WS)
        for i in range(3):  # a stair to nowhere along the west wall
            for y in range(g + 1, g + 2 + i):
                t.set(x0 + 1 + i, y, z0 + 1, WSB)
        t.set(x1 - 1, g, z1 - 1, MOSS)
        t.set(x1 - 1, g + 1, z1 - 1, WISP)
        t.set(cx, g, z1 + 1, TURF)
        t.set(cx, g + 1, z1 + 1, LILY)
    return t


def spirit_ruin(kind: int):
    def builder():
        return {"ruin": spirit_ruin_template(kind)}, [Part("ruin", 0, 0, mode="natural", ground=2, fill=ab("wild_stone"))], 6, {}
    return builder


# =============================================================================================== the element entrances

# decision 130: four small temples, one per element, each a covered well whose floor is a seal of that element. A
# bender of the element who stands on it, looks straight up at the glyph in the ceiling and uses their first slot's
# ability opens it; under it a rough shaft (EntranceShaftPiece, made in code) falls through the bedrock into the void,
# the way into the spirit wilds. Rare: one chance in a region of 64 x 64 chunks, and only in their element's lands.
ENTRANCE_STYLE = {
    # decision 131: a holy shrine for each element (round 22's small covered wells looked plain to the owner)
    "fire": {
        "plinth": "minecraft:polished_blackstone", "floor": "minecraft:polished_blackstone_bricks", "step": "polished_blackstone_brick",
        "inlay": "minecraft:gilded_blackstone", "halo": "minecraft:shroomlight", "curb": "polished_blackstone_brick",
        "base": "minecraft:gilded_blackstone", "pillar": "minecraft:polished_basalt[axis=y]", "capital": "minecraft:chiseled_polished_blackstone",
        "band": "minecraft:gilded_blackstone", "dome": "minecraft:red_nether_bricks", "rib": "minecraft:polished_blackstone_bricks",
        "window": "minecraft:orange_stained_glass", "crown": "minecraft:gilded_blackstone", "spire": "minecraft:polished_blackstone_wall",
        # decision 131: braziers of shroomlight (eight campfires filled the dome with smoke in the first screenshots)
        "finial": CAMPFIRE, "brazier_base": "minecraft:polished_blackstone_wall", "brazier": "minecraft:shroomlight",
        "hanging": HANGING_LANTERN, "chain": "minecraft:iron_chain[axis=y,waterlogged=false]", "banner": "red",
        "guard": "minecraft:polished_basalt[axis=y]", "guard_top": "minecraft:gilded_blackstone", "guard_light": "minecraft:magma_block",
        "garden": "fire",
    },
    "water": {
        "plinth": "minecraft:smooth_quartz", "floor": "minecraft:quartz_bricks", "step": "quartz",
        "inlay": "minecraft:prismarine_bricks", "halo": "minecraft:sea_lantern", "curb": "prismarine_brick",
        "base": "minecraft:prismarine_bricks", "pillar": "minecraft:quartz_pillar[axis=y]", "capital": "minecraft:chiseled_quartz_block",
        "band": "minecraft:prismarine_bricks", "dome": "minecraft:packed_ice", "rib": "minecraft:quartz_bricks",
        "window": "minecraft:light_blue_stained_glass", "crown": "minecraft:prismarine_bricks", "spire": "minecraft:prismarine_wall",
        "finial": "minecraft:sea_lantern", "brazier_base": "minecraft:prismarine_wall", "brazier": "minecraft:water_cauldron[level=3]",
        "hanging": SOUL_HANGING, "chain": "minecraft:iron_chain[axis=y,waterlogged=false]", "banner": "light_blue",
        "guard": "minecraft:quartz_pillar[axis=y]", "guard_top": "minecraft:prismarine_bricks", "guard_light": "minecraft:sea_lantern",
        "garden": "water",
    },
    "earth": {
        "plinth": "minecraft:mossy_stone_bricks", "floor": "minecraft:polished_andesite", "step": "stone_brick",
        "inlay": "minecraft:green_terracotta", "halo": "minecraft:verdant_froglight", "curb": "stone_brick",
        "base": "minecraft:chiseled_stone_bricks", "pillar": "minecraft:stone_bricks", "capital": "minecraft:chiseled_stone_bricks",
        "band": "minecraft:green_terracotta", "dome": "minecraft:waxed_oxidized_cut_copper", "rib": "minecraft:gold_block",
        "window": "minecraft:lime_stained_glass", "crown": "minecraft:gold_block", "spire": "minecraft:mossy_stone_brick_wall",
        "finial": "minecraft:emerald_block", "brazier_base": "minecraft:mossy_stone_brick_wall", "brazier": LANTERN,
        "hanging": HANGING_LANTERN, "chain": "minecraft:iron_chain[axis=y,waterlogged=false]", "banner": "green",
        "guard": "minecraft:stone_bricks", "guard_top": "minecraft:chiseled_stone_bricks", "guard_light": "minecraft:verdant_froglight",
        "garden": "earth",
    },
    "air": {
        "plinth": "minecraft:smooth_sandstone", "floor": "minecraft:calcite", "step": "smooth_sandstone",
        "inlay": "minecraft:orange_terracotta", "halo": "minecraft:pearlescent_froglight", "curb": "smooth_sandstone",
        "base": "minecraft:orange_terracotta", "pillar": "minecraft:calcite", "capital": "minecraft:yellow_terracotta",
        "band": "minecraft:yellow_terracotta", "dome": "minecraft:prismarine_bricks", "rib": "minecraft:dark_prismarine",
        "window": "minecraft:white_stained_glass", "crown": "minecraft:dark_prismarine", "spire": "minecraft:sandstone_wall",
        "finial": "minecraft:end_rod[facing=up]", "brazier_base": "minecraft:sandstone_wall", "brazier": "minecraft:end_rod[facing=up]",
        "hanging": HANGING_LANTERN, "chain": "minecraft:iron_chain[axis=y,waterlogged=false]", "banner": "orange",
        "guard": "minecraft:calcite", "guard_top": "minecraft:orange_terracotta", "guard_light": "minecraft:pearlescent_froglight",
        "garden": "air",
    },
}
# where the seal's middle block lies in the template (x, y, z): the shaft starts right under it
ENTRANCE_SEAL = (13, 2, 13)

ENTRANCE_BIOMES = {
    "fire": ["minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands", "minecraft:desert", "minecraft:savanna",
             "minecraft:savanna_plateau", "minecraft:windswept_savanna"],
    "water": ["minecraft:snowy_plains", "minecraft:snowy_taiga", "minecraft:ice_spikes", "minecraft:snowy_beach", "minecraft:swamp",
              "minecraft:mangrove_swamp"],
    "earth": ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:forest", "minecraft:birch_forest", "minecraft:dark_forest",
              "minecraft:old_growth_birch_forest", "minecraft:taiga", "minecraft:old_growth_pine_taiga", "minecraft:old_growth_spruce_taiga"],
    "air": ["minecraft:meadow", "minecraft:cherry_grove", "minecraft:grove", "minecraft:snowy_slopes", "minecraft:windswept_hills",
            "minecraft:windswept_gravelly_hills", "minecraft:windswept_forest", "minecraft:stony_peaks"],
}


def entrance_temple(el: str) -> Template:
    """One element's entrance (decision 131: remade far grander and holier than round 22's covered well): a domed shrine
    on a stepped base, open on all sides. A plinth of the element's stone, a terrace up a flight of steps all round
    (processional ways of inlay on its four axes, lamp posts on its corners) and the dais a second flight up. On the dais
    a ring of twelve pillars carries a band, a drum of windows and a tall ribbed dome; at the dome's crown, right over the
    seal, the element's glyph in a ring of runes, and over that a crown, a spire and a lit finial. In the dais' floor the
    3 x 3 seal (the official symbol over nine blocks) inside a curb of slabs, a halo of light round it and spokes of inlay
    out to the pillars; braziers stand between the spokes and lanterns hang on long chains from the dome. Outside:
    guardian posts with lights flanking the four ways up, banners of the element's colour on the pillars facing out,
    and the element's own garden in the plinth's corners."""
    import math
    st = ENTRANCE_STYLE[el]
    S, H = 27, 30
    c = S // 2
    D = ENTRANCE_SEAL[1]  # the dais' floor (the seal's level)
    t = Template(S, H, S)
    for x in range(S):
        for z in range(S):
            for y in range(H):
                t.set(x, y, z, AIR)

    def toward_middle(dx, dz, r):
        # a stair on ring r whose high side faces the middle: you walk up it towards the seal
        return "south" if dz == -r else "north" if dz == r else "east" if dx == -r else "west"

    # the base: the plinth at ground level, the terrace a flight up, the dais a second flight up
    for x in range(S):
        for z in range(S):
            dx, dz = x - c, z - c
            ring = max(abs(dx), abs(dz))
            t.set(x, 0, z, st["plinth"])
            if ring <= 11:
                t.set(x, 1, z, st["plinth"])
            elif ring == 12:
                t.set(x, 1, z, slab(st["step"]) if abs(dx) == 12 and abs(dz) == 12 else stairs(st["step"], toward_middle(dx, dz, 12)))
            if ring <= 8:
                t.set(x, 2, z, st["floor"])
            elif ring == 9:
                t.set(x, 2, z, slab(st["step"]) if abs(dx) == 9 and abs(dz) == 9 else stairs(st["step"], toward_middle(dx, dz, 9)))
            # the processional ways: three blocks of inlay along each axis across the terrace, and the rim of the terrace
            if 10 <= ring <= 11 and (abs(dx) <= 1 or abs(dz) <= 1):
                t.set(x, 1, z, st["inlay"])
            elif ring == 11:
                t.set(x, 1, z, st["band"])
    # the floor of the dais: the seal, its curb, a halo of light round it, spokes of inlay out to the pillars
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            part = (dz + 1) * 3 + (dx + 1)
            t.set(c + dx, D, c + dz, f"avatarbending:{el}_seal[facing=north,open=false,part={part}]")
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if max(abs(dx), abs(dz)) == 2:
                t.set(c + dx, D, c + dz, st["inlay"])
                t.set(c + dx, D + 1, c + dz, slab(st["curb"]))
    for x in range(S):
        for z in range(S):
            dx, dz = x - c, z - c
            d = math.hypot(dx, dz)
            if max(abs(dx), abs(dz)) > 8:
                continue
            if 3.5 <= d < 4.5 and max(abs(dx), abs(dz)) > 2:
                t.set(x, D, z, st["halo"])
            elif 4.5 <= d < 7.0 and (dx == 0 or dz == 0 or abs(dx) == abs(dz)):
                t.set(x, D, z, st["inlay"])
    # the colonnade: twelve pillars on a circle, each a base, a shaft and a capital
    pillars = []
    for k in range(12):
        a = k * math.pi / 6 + math.pi / 12
        px, pz = c + round(7.4 * math.cos(a)), c + round(7.4 * math.sin(a))
        pillars.append((px, pz))
        t.set(px, D + 1, pz, st["base"])
        for y in range(D + 2, D + 7):
            t.set(px, y, pz, st["pillar"])
        t.set(px, D + 7, pz, st["capital"])
    # the band the pillars carry, then the drum: a ring of windows between ribs
    band, drum = D + 8, (D + 9, D + 10)
    for x in range(S):
        for z in range(S):
            dx, dz = x - c, z - c
            d = math.hypot(dx, dz)
            if 6.6 <= d < 8.4:
                t.set(x, band, z, st["band"])
            if 6.7 <= d < 7.9:
                ang = math.atan2(dz, dx)
                rib = abs(((ang / (math.pi / 6)) % 1.0) - 0.5) > 0.36
                for y in drum:
                    t.set(x, y, z, st["rib"] if rib else st["window"])
    # the dome: a tall shell (higher than it is wide) from the drum up, ribs every eighth of the way round
    R, RV, yc = 7.4, 8.6, D + 10
    for x in range(S):
        for z in range(S):
            for y in range(D + 11, H):
                dx, dz = x - c, z - c
                d = math.sqrt(dx * dx + dz * dz + ((y - yc) * R / RV) ** 2)
                if not (R - 1.0 <= d < R + 0.25):
                    continue
                ang = math.atan2(dz, dx)
                rib = abs(((ang / (math.pi / 4)) % 1.0) - 0.5) > 0.42
                t.set(x, y, z, st["rib"] if rib else st["dome"])
    top = max(y for y in range(D + 11, H) if t.get(c, y, c) not in (None, AIR))
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            if dx or dz:
                t.set(c + dx, top, c + dz, f"avatarbending:{el}_rune")
    t.set(c, top, c, f"avatarbending:{el}_glyph")
    for y in range(D + 1, top):
        t.set(c, y, c, AIR)
    # the crown over the dome, a spire and the finial
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            if t.get(c + dx, top + 1, c + dz) in (None, AIR):
                t.set(c + dx, top + 1, c + dz, st["crown"])
    for y in range(top + 2, top + 5):
        t.set(c, y, c, st["spire"])
    t.set(c, top + 5, c, st["finial"])
    # lanterns on long chains under the dome, between the seal and the pillars
    for dx, dz in ((-3, -3), (3, -3), (-3, 3), (3, 3)):
        hang_top = max(y for y in range(D + 8, H) if t.get(c + dx, y, c + dz) not in (None, AIR))
        for y in range(hang_top - 1, D + 6, -1):
            t.set(c + dx, y, c + dz, st["chain"])
        t.set(c + dx, D + 6, c + dz, st["hanging"])
    # braziers on the dais between the spokes
    for dx, dz in ((-5, -2), (5, -2), (-5, 2), (5, 2), (-2, -5), (2, -5), (-2, 5), (2, 5)):
        if (c + dx, c + dz) in pillars:
            continue
        t.set(c + dx, D + 1, c + dz, st["brazier_base"])
        t.set(c + dx, D + 2, c + dz, st["brazier"])
    # banners of the element's colour on the pillars, facing out
    for (px, pz) in pillars:
        dx, dz = px - c, pz - c
        if abs(dx) >= abs(dz):
            facing, bx, bz = ("east" if dx > 0 else "west"), px + (1 if dx > 0 else -1), pz
        else:
            facing, bx, bz = ("south" if dz > 0 else "north"), px, pz + (1 if dz > 0 else -1)
        if max(abs(bx - c), abs(bz - c)) <= 8 and t.get(bx, D + 5, bz) == AIR:
            t.set(bx, D + 5, bz, f"minecraft:{st['banner']}_wall_banner[facing={facing}]")
    # lamp posts on the terrace's corners
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = c + sx * 10, c + sz * 10
            for y in range(2, 5):
                t.set(x, y, z, st["spire"])
            t.set(x, 5, z, st["guard_light"])
    # guardian posts flanking the four ways up, at the foot of the steps, lit on top
    for (gx, gz) in ((c - 2, 0), (c + 2, 0), (c - 2, S - 1), (c + 2, S - 1), (0, c - 2), (0, c + 2), (S - 1, c - 2), (S - 1, c + 2)):
        for y in range(1, 5):
            t.set(gx, y, gz, st["guard"])
        t.set(gx, 5, gz, st["guard_top"])
        t.set(gx, 6, gz, st["guard_light"])
    # the element's own touch in the plinth's four corners
    for (gx, gz) in ((0, 0), (S - 1, 0), (0, S - 1), (S - 1, S - 1)):
        garden = st["garden"]
        if garden == "water":
            t.set(gx, 1, gz, "minecraft:blue_ice")
            t.set(gx, 2, gz, "minecraft:sea_lantern")
        elif garden == "fire":
            t.set(gx, 0, gz, "minecraft:magma_block")
            t.set(gx, 1, gz, CAMPFIRE)
        elif garden == "earth":
            t.set(gx, 0, gz, "minecraft:moss_block")
            t.set(gx, 1, gz, "minecraft:flowering_azalea")
        else:
            t.set(gx, 1, gz, "minecraft:calcite")
            t.set(gx, 2, gz, "minecraft:end_rod[facing=up]")
    return t


def entrance(el: str):
    def build():
        templates = {"temple": entrance_temple(el)}
        parts = [Part("temple", 0, 0, ground=0, blend=4, max_slope=5)]
        return templates, parts, 6, {"monster": {"bounding_box": "full", "spawns": []}}
    return build


# =============================================================================================== worldgen JSON

STRUCTURES = {
    # name: (builder, biomes, spacing, separation, salt)
    "fire_temple": (fire_temple, ["minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands", "minecraft:savanna_plateau",
                                  "minecraft:windswept_savanna", "minecraft:desert"], 44, 16, 7731201),
    "northern_water_tribe": (northern_water_tribe, ["minecraft:ice_spikes", "minecraft:snowy_plains", "minecraft:snowy_taiga"], 40, 14, 7731202),
    "hamas_village": (hamas_village, ["minecraft:swamp", "minecraft:plains", "minecraft:taiga"], 36, 12, 7731203),
    "irohs_tea_camp": (irohs_tea_camp, ["minecraft:cherry_grove"], 24, 8, 7731204),
    "air_temple": (air_temple, ["minecraft:windswept_hills", "minecraft:windswept_gravelly_hills", "minecraft:windswept_forest",
                                "minecraft:stony_peaks", "minecraft:jagged_peaks", "minecraft:meadow", "minecraft:grove"], 48, 18, 7731205),
    "kyoshi_island": (kyoshi_island, ["minecraft:ocean", "minecraft:lukewarm_ocean", "minecraft:warm_ocean", "minecraft:deep_lukewarm_ocean",
                                      "minecraft:deep_ocean"], 56, 20, 7731206),
    "fn_wreck": (fn_wreck, ["minecraft:ocean", "minecraft:deep_ocean", "minecraft:lukewarm_ocean", "minecraft:deep_lukewarm_ocean",
                            "minecraft:cold_ocean", "minecraft:beach", "minecraft:stony_shore"], 80, 30, 7731207),
    # the Spirit Wilds
    "wan_shi_tongs_library": (wan_shi_tongs_library, ["avatarbending:spirit_plains", "avatarbending:spirit_dunes",
                                                      "avatarbending:petal_drifts"], 72, 28, 7731210),  # decision 131: far rarer (was 32, 12)
    "kohs_lair": (kohs_lair, ["avatarbending:spirit_plains", "avatarbending:elder_grove"], 44, 14, 7731211),
    "fog_horn_1": (fog_horn("fog_horn_1"), ["avatarbending:fog_of_lost_souls"], 3, 1, 7731212),
    "spirit_ruin_1": (spirit_ruin(1), ["avatarbending:spirit_plains", "avatarbending:elder_grove", "avatarbending:petal_drifts"],
                      10, 4, 7731213),
    # decision 130: the four element entrances, rare
    "fire_entrance": (entrance("fire"), ENTRANCE_BIOMES["fire"], 64, 24, 7731220),
    "water_entrance": (entrance("water"), ENTRANCE_BIOMES["water"], 64, 24, 7731221),
    "earth_entrance": (entrance("earth"), ENTRANCE_BIOMES["earth"], 64, 24, 7731222),
    "air_entrance": (entrance("air"), ENTRANCE_BIOMES["air"], 64, 24, 7731223),
}
# decision 130: the structures with a shaft under a seal: (the seal's element, its middle block in the template)
SHAFTS = {f"{el}_entrance": (el, ENTRANCE_SEAL) for el in ("fire", "water", "earth", "air")}
# structures that take turns with another structure in its structure set (same biomes and spacing):
# name: (builder, the other structure, this one's weight, the other's weight)
VARIANTS = {
    "fire_temple_roku": (fire_temple_roku, "fire_temple", 3, 7),  # 3 in 10 fire temples have Roku's hall
    "fog_horn_2": (fog_horn("fog_horn_2"), "fog_horn_1", 1, 1),  # the four horns of the Fog of Lost Souls share a set
    "fog_horn_3": (fog_horn("fog_horn_3"), "fog_horn_1", 1, 1),
    "fog_horn_4": (fog_horn("fog_horn_4"), "fog_horn_1", 1, 1),
    "spirit_ruin_2": (spirit_ruin(2), "spirit_ruin_1", 1, 1),  # and the three ruins of the plains
    "spirit_ruin_3": (spirit_ruin(3), "spirit_ruin_1", 1, 1),
}
# structure sets (and their biome tags) named apart from their first structure
SET_NAMES = {"fog_horn_1": "fog_horns", "spirit_ruin_1": "spirit_ruins"}
# structures placed in an earlier generation step than the rest: the big structures placed later replace them where
# they overlap, so a ruin or a horn never breaks into the library or the lair
STEPS = {name: "local_modifications" for name in ("fog_horn_1", "fog_horn_2", "fog_horn_3", "fog_horn_4", "spirit_ruin_1",
                                                    "spirit_ruin_2", "spirit_ruin_3")}
# structure sets kept away from another set: name: (the other structure, chunks)
EXCLUSIONS = {"kohs_lair": ("wan_shi_tongs_library", 7)}
# decision 129: structures whose site is skipped when one of these biomes lies within so many blocks of its middle
AVOID = {"wan_shi_tongs_library": (["avatarbending:fog_of_lost_souls", "avatarbending:drifting_isles"], 200),
         "kohs_lair": (["avatarbending:fog_of_lost_souls", "avatarbending:drifting_isles"], 170)}  # decision 130: no island through a dome
# structure tags (tags/worldgen/structure/<tag>.json): the destinations of the wreck's treasure maps
STRUCTURE_TAGS = {
    "fire_temple": ["fire_temple", "fire_temple_roku"],
    "northern_water_tribe": ["northern_water_tribe"],
    "hamas_village": ["hamas_village"],
    "irohs_tea_camp": ["irohs_tea_camp"],
    "air_temple": ["air_temple"],
    "kyoshi_island": ["kyoshi_island"],
}


def all_structures() -> dict:
    """name: builder, for the structures with their own structure set and for the variants."""
    out = {name: v[0] for name, v in STRUCTURES.items()}
    out.update({name: v[0] for name, v in VARIANTS.items()})
    return out


def build() -> tuple[dict[str, Template], dict[str, dict]]:
    """Every template (by its name under structure/) and every structure's JSON, without writing anything."""
    templates: dict[str, Template] = {}
    structures: dict[str, dict] = {}
    for name, builder in all_structures().items():
        tmpls, parts, max_slope, overrides = builder()
        check_layout(name, parts, tmpls)
        for k, v in tmpls.items():
            if all(p.home is None for p in parts if p.template == k):
                templates[f"{name}/{k}"] = v
        base = VARIANTS[name][1] if name in VARIANTS else None
        tag = SET_NAMES.get(base or name, base)
        structures[name] = structure_json(name, parts, max_slope, overrides,
                                          biomes=f"#avatarbending:has_structure/{tag}" if tag else None)
        structures[name]["step"] = STEPS.get(name, "surface_structures")
        if name in AVOID:
            structures[name]["avoid_biomes"], structures[name]["avoid_radius"] = AVOID[name]
        if name in SHAFTS:
            el, (sx, sy, sz) = SHAFTS[name]
            structures[name]["shaft"] = {"x": sx, "y": sy, "z": sz, "element": el}
            check_entrance(tmpls["temple"], el)
    check_sun_shaft(templates["fire_temple/temple"])
    check_sun_shaft(templates["fire_temple_roku/temple_roku"])
    check_roku(templates["fire_temple_roku/temple_roku"])
    check_wreck(templates["fn_wreck/wreck"])
    check_sanctuary(templates["air_temple/cave"])
    check_library(templates["wan_shi_tongs_library/library"])
    check_stair_headroom(templates["wan_shi_tongs_library/library"], "the library")
    check_kohs_lair(templates["kohs_lair/lair"])
    templates["spirit_island"] = spirit_island()
    return templates, structures


def check_entrance(t: Template, el: str):
    """decision 130: the seal's nine tiles lie round ENTRANCE_SEAL with their parts in order, the glyph is right above
    its middle with nothing in between, and the curb rings it."""
    sx, sy, sz = ENTRANCE_SEAL
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            want = f"avatarbending:{el}_seal[facing=north,open=false,part={(dz + 1) * 3 + dx + 1}]"
            got = t.get(sx + dx, sy, sz + dz)
            if got != want:
                raise SystemExit(f"{el}_entrance: {got} at the seal's tile ({dx}, {dz}), not {want}")
    ys = [y for y in range(sy + 1, t.size[1]) if t.get(sx, y, sz) not in (None, AIR)]
    if not ys or t.get(sx, ys[0], sz) != f"avatarbending:{el}_glyph":
        raise SystemExit(f"{el}_entrance: the first block over the seal is {t.get(sx, ys[0], sz) if ys else None}, not the glyph")
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if max(abs(dx), abs(dz)) == 2 and "_slab" not in (t.get(sx + dx, sy + 1, sz + dz) or ""):
                raise SystemExit(f"{el}_entrance: no curb at ({dx}, {dz})")


def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def worldgen(structures: dict[str, dict]):
    for name in all_structures():
        write_json(DATA / f"worldgen/structure/{name}.json", structures[name])
    for name, (_builder, biomes, spacing, separation, salt) in STRUCTURES.items():
        members = [{"structure": f"avatarbending:{name}", "weight": 1}]
        for vname, (_b, base, weight, base_weight) in VARIANTS.items():
            if base == name:
                members[0]["weight"] = base_weight
                members.append({"structure": f"avatarbending:{vname}", "weight": weight})
        placement = {"type": "minecraft:random_spread", "salt": salt, "separation": separation, "spacing": spacing}
        if name in EXCLUSIONS:
            other, chunks = EXCLUSIONS[name]
            placement["exclusion_zone"] = {"chunk_count": chunks, "other_set": f"avatarbending:{SET_NAMES.get(other, other)}"}
        set_name = SET_NAMES.get(name, name)
        write_json(DATA / f"worldgen/structure_set/{set_name}.json", {"placement": placement, "structures": members})
        write_json(DATA / f"tags/worldgen/biome/has_structure/{set_name}.json",
                   {"replace": False, "values": [{"id": b, "required": False} for b in biomes]})
    for tag, names in STRUCTURE_TAGS.items():
        write_json(DATA / f"tags/worldgen/structure/{tag}.json", {"replace": False, "values": [f"avatarbending:{n}" for n in names]})


def remove_stale(templates: dict[str, Template]):
    """The single templates and jigsaw pools of the old structures, and part templates that are no longer built."""
    for name in all_structures():
        old = DATA / f"structure/{name}.nbt"
        if old.exists():
            old.unlink()
        pool_dir = DATA / f"worldgen/template_pool/{name}"
        if pool_dir.exists():
            shutil.rmtree(pool_dir)
        d = DATA / f"structure/{name}"
        if d.exists():
            for f in d.glob("*.nbt"):
                if f"{name}/{f.stem}" not in templates:
                    f.unlink()
    tp = DATA / "worldgen/template_pool"
    if tp.exists() and not any(tp.iterdir()):
        tp.rmdir()


# =============================================================================================== loot, dimension, blocks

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


# the wreck's treasure maps: (structure tag, map decoration, the map's name)
TREASURE_MAPS = [
    ("hamas_village", "minecraft:red_x", "Map to Hama's village"),
    ("irohs_tea_camp", "minecraft:red_x", "Map to Iroh's tea camp"),
    ("air_temple", "minecraft:target_x", "Map to an Air Temple"),
    ("kyoshi_island", "minecraft:target_x", "Map to Kyoshi Island"),
    ("northern_water_tribe", "minecraft:target_x", "Map to the Northern Water Tribe"),
    ("fire_temple", "minecraft:target_x", "Map to a Fire Temple"),
]


def treasure_map(dest: tuple[str, str, str]) -> dict:
    """An empty map that the vanilla exploration_map function turns into a map to the nearest structure in the tag
    avatarbending:<tag> (the destination is a plain tag id: the function reads it without a '#'). Searched up to 100
    chunks away, unexplored chunks included; named through a translation key with an English fallback."""
    tag, decoration, name = dest
    return {"type": "minecraft:item", "name": "minecraft:map", "weight": 1, "functions": [
        {"function": "minecraft:exploration_map", "destination": f"avatarbending:{tag}", "decoration": decoration, "zoom": 2,
         "search_radius": 100, "skip_existing_chunks": False},
        {"function": "minecraft:set_name", "target": "item_name",
         "name": {"translate": f"item.avatarbending.treasure_map.{tag}", "fallback": name}},
    ]}


def passage_potion(weight: int) -> dict:
    """Decision 130: the Potion of Spirit Passage (the overworld's void cannot hurt you: the way into the spirit wilds),
    only in the Northern Water Tribe's houses."""
    return {"type": "minecraft:item", "name": "minecraft:potion", "weight": weight,
            "functions": [{"function": "minecraft:set_potion", "id": "avatarbending:spirit_passage"}]}


def peaceful_potion(weight: int) -> dict:
    """Decision 128: the Potion of Peaceful (it calms the mind in the Fog of Lost Souls) as a chest loot entry."""
    return {"type": "minecraft:item", "name": "minecraft:potion", "weight": weight,
            "functions": [{"function": "minecraft:set_potion", "id": "avatarbending:peaceful"}]}


def loot_tables():
    """Chest loot of the structures. The scrolls: Hama's chest always holds the bloodbending scroll; Iroh's tea camp
    chest holds no scroll (Iroh himself gives the lightning scroll, one per Iroh), and the firebending scroll is not in
    any chest either (it appears when an avatar meditates in the Fire Temple)."""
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
                          item("minecraft:bread", 4, (1, 3)), item("minecraft:red_wool", 1), peaceful_potion(3)])],
        "irohs_tea_camp": [
            pool((3, 5), [item("minecraft:sweet_berries", 5, (2, 6)), item("minecraft:cookie", 4, (2, 5)), item("minecraft:honey_bottle", 3),
                          item("minecraft:glass_bottle", 4, (1, 3)), item("minecraft:bread", 4, (1, 3)), item("minecraft:pink_petals", 4, (1, 4)),
                          item("minecraft:cherry_sapling", 2), item("minecraft:flower_pot", 2), item("minecraft:sugar", 4, (1, 4))])],
        "air_temple": [
            pool((3, 6), [item("minecraft:pumpkin_pie", 5, (1, 3)), item("minecraft:apple", 6, (2, 5)), item("minecraft:sweet_berries", 4, (2, 6)),
                          item("minecraft:string", 4, (2, 5)), item("minecraft:feather", 5, (2, 6)), item("minecraft:candle", 4, (1, 3)),
                          item("minecraft:orange_candle", 3, (1, 2)), item("minecraft:yellow_candle", 3, (1, 2)), item("minecraft:paper", 4, (2, 6)),
                          item("minecraft:bread", 3, (1, 3)), item("minecraft:honey_bottle", 2), item("minecraft:gold_nugget", 3, (2, 6)),
                          item("minecraft:gold_ingot", 1)])],
        "kyoshi_island": [
            pool((3, 6), [item("minecraft:cod", 6, (2, 5)), item("minecraft:salmon", 5, (1, 4)), item("minecraft:cooked_cod", 4, (1, 3)),
                          item("minecraft:wheat", 5, (3, 8)), item("minecraft:bread", 4, (1, 3)), item("minecraft:dried_kelp", 4, (2, 6)),
                          item("minecraft:iron_ingot", 4, (1, 3)), item("minecraft:leather", 4, (1, 3)), item("minecraft:green_dye", 3, (1, 3)),
                          item("minecraft:lantern", 2), item("minecraft:gold_ingot", 2, (1, 2)), item("minecraft:gold_nugget", 3, (2, 6)),
                          peaceful_potion(3)])],
        "fn_wreck": [
            pool((3, 6), [item("minecraft:iron_ingot", 5, (1, 4)), item("minecraft:iron_nugget", 5, (3, 9)), item("minecraft:coal", 6, (2, 8)),
                          item("minecraft:gunpowder", 4, (1, 4)), item("minecraft:iron_bars", 3, (2, 5)), item("minecraft:red_dye", 4, (2, 5)),
                          item("minecraft:rotten_flesh", 4, (1, 4)), item("minecraft:charcoal", 3, (1, 4)), item("minecraft:fire_charge", 2, (1, 2)),
                          item("minecraft:flint_and_steel", 1), peaceful_potion(2)])],
        "water_tribe_house": [
            pool((2, 5), [item("minecraft:cod", 6, (2, 5)), item("minecraft:salmon", 5, (1, 4)), item("minecraft:dried_kelp", 5, (2, 6)),
                          item("minecraft:snowball", 4, (2, 8)), item("minecraft:leather", 4, (1, 3)), item("minecraft:bone", 3, (1, 3)),
                          item("minecraft:white_wool", 3, (1, 2)), item("minecraft:prismarine_shard", 2, (1, 3)), item("minecraft:candle", 3),
                          peaceful_potion(3), passage_potion(6)])],
        "fn_wreck_treasure": [
            pool((3, 5), [item("minecraft:gold_ingot", 6, (2, 6)), item("minecraft:gold_nugget", 5, (4, 12)), item("minecraft:emerald", 5, (1, 4)),
                          item("minecraft:diamond", 2, (1, 2)), item("minecraft:iron_ingot", 4, (2, 5)), item("minecraft:red_dye", 2, (2, 4))]),
            pool((1, 2), [treasure_map(dest) for dest in TREASURE_MAPS])],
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
                "additions": {"sound": "avatarbending:spirit.chime", "tick_chance": 0.0025},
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


# decision 128: the blocks of the spirit wilds (the spirit world under the bedrock). Unlike the sacred blocks above
# they are ordinary survival blocks: each one drops itself and is mined fast with the tool it is listed under here
# (its minecraft:mineable tag); the plants break at once and need no tool. Ground blocks are turned at random, like
# vanilla's dirt and sand, so a field of them does not show the tile: a quarter turn either way when the texture has
# no direction, only half turns when it has streaks or ripples (they must stay parallel, as on vanilla's stone).
WILDS_TOOLS = {
    "pickaxe": ["wild_stone", "wild_stone_bricks", "chiseled_wild_stone", "ashen_stone", "horn_stone", "library_sandstone",
                "library_bricks", "library_carved", "library_tiles", "library_pillar", "library_gold", "library_lamp",
                "koh_stone", "pearl_stone", "skystone", "prism_crystal", "opal_ground", "ink_stone"],
    "shovel": ["spirit_turf", "spirit_loam", "soul_ash", "spirit_sand", "spirit_mud", "blossom_turf", "pearl_sand", "spore_moss",
               "paper_turf"],
    "axe": ["library_dark_wood", "library_bookshelf", "koh_bark", "koh_roots", "elder_log", "glowcap_stem", "ink_wood"],
    "hoe": ["pale_moss", "elder_leaves", "blossom_leaves", "glowcap_cap", "glowcap_gills", "ink_needles"],
}
# decision 129: the Lantern Marsh, the Elder Grove and the Petal Drifts added the last two plants, the lotus (flat on
# the water, not a cross) and the blocks above
WILDS_PLANTS = ("spirit_lily", "ghost_grass", "wisp_cap", "soul_reed", "elder_vine", "lantern_reed",
                "prism_bloom", "vermilion_lily")  # decision 130: the last two
WILDS_FLAT = ("moon_lotus",)
WILDS_PILLARS = ("horn_stone", "library_pillar", "koh_bark", "elder_log", "glowcap_stem", "ink_wood")  # textures <name>_top and <name>_side
WILDS = [n for names in WILDS_TOOLS.values() for n in names] + list(WILDS_PLANTS) + list(WILDS_FLAT)
TURNED = {"spirit_turf", "spirit_loam", "ashen_stone", "soul_ash", "koh_stone", "koh_roots", "pale_moss", "spirit_mud", "blossom_turf",
          "spore_moss", "opal_ground", "skystone", "glowcap_cap", "glowcap_gills"}
# the wilds' own ground (and its plants): what a structure's mound may cut, what a tree's roots may run into
NATURAL_GROUND = ["spirit_turf", "spirit_loam", "wild_stone", "ashen_stone", "soul_ash", "spirit_sand", "pale_moss", "spirit_mud",
                  "blossom_turf", "spirit_lily", "ghost_grass", "wisp_cap", "soul_reed", "lantern_reed", "moon_lotus",
                  # decision 130: the new lands' ground and plants
                  "pearl_sand", "skystone", "opal_ground", "spore_moss", "paper_turf", "ink_stone", "prism_bloom", "vermilion_lily"]
HALF_TURNED = {"wild_stone", "spirit_sand", "pearl_sand", "ink_stone"}


def _cube_all(name: str) -> dict:
    return {"parent": "minecraft:block/cube_all", "textures": {"all": f"avatarbending:block/{name}"}}


def _column(side: str, end: str) -> dict:
    return {"parent": "minecraft:block/cube_column", "textures": {"end": f"avatarbending:block/{end}",
                                                                   "side": f"avatarbending:block/{side}"}}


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
    # decision 121: the Spirit World's own blocks
    "spirit_leaves": {"parent": "minecraft:block/cube_all", "textures": {"all": "avatarbending:block/spirit_leaves"}},
    "spirit_lantern": {"parent": "minecraft:block/cube_all", "textures": {"all": "avatarbending:block/spirit_lantern"}},
    "spirit_bricks": {"parent": "minecraft:block/cube_all", "textures": {"all": "avatarbending:block/spirit_bricks"}},
    "spirit_bloom": {"parent": "minecraft:block/cross", "textures": {"cross": "avatarbending:block/spirit_bloom"}},
    "spirit_vine": {"parent": "minecraft:block/cross", "textures": {"cross": "avatarbending:block/spirit_vine"}},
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
    # decision 128: the spirit wilds (the pillars are written in block_assets)
    "spirit_turf": {"parent": "minecraft:block/cube_bottom_top", "textures": {
        "top": "avatarbending:block/spirit_turf_top", "side": "avatarbending:block/spirit_turf_side",
        "bottom": "avatarbending:block/spirit_loam"}},
    **{name: _cube_all(name) for name in (
        "spirit_loam", "wild_stone", "wild_stone_bricks", "chiseled_wild_stone", "ashen_stone", "soul_ash", "spirit_sand",
        "library_bricks", "library_tiles", "library_gold", "library_dark_wood", "library_lamp", "koh_stone", "koh_roots",
        "pale_moss", "spirit_mud", "elder_leaves", "blossom_leaves")},
    "blossom_turf": {"parent": "minecraft:block/cube_bottom_top", "textures": {
        "top": "avatarbending:block/blossom_turf_top", "side": "avatarbending:block/blossom_turf_side",
        "bottom": "avatarbending:block/spirit_loam"}},
    # decision 130: the new lands (prism crystal, a block with five hues, is written in block_assets)
    **{name: _cube_all(name) for name in ("pearl_sand", "pearl_stone", "skystone", "opal_ground", "glowcap_cap", "glowcap_gills",
                                          "ink_stone", "ink_needles")},
    "spore_moss": {"parent": "minecraft:block/cube_bottom_top", "textures": {
        "top": "avatarbending:block/spore_moss_top", "side": "avatarbending:block/spore_moss_side",
        "bottom": "avatarbending:block/spirit_loam"}},
    "paper_turf": {"parent": "minecraft:block/cube_bottom_top", "textures": {
        "top": "avatarbending:block/paper_turf_top", "side": "avatarbending:block/paper_turf_side",
        "bottom": "avatarbending:block/ink_stone"}},
    # a pad lying flat on the water, seen from both sides
    "moon_lotus": {"ambientocclusion": False, "textures": {"particle": "avatarbending:block/moon_lotus",
                                                            "pad": "avatarbending:block/moon_lotus"},
                   "elements": [{"from": [0, 0.25, 0], "to": [16, 0.25, 16], "faces": {
                       "down": {"uv": [16, 16, 0, 0], "texture": "#pad"}, "up": {"uv": [16, 0, 0, 16], "texture": "#pad"}}}]},
    "library_sandstone": _column("library_sandstone", "library_sandstone_top"),
    "library_carved": _column("library_carved", "library_sandstone_top"),
    "library_bookshelf": _column("library_bookshelf", "library_dark_wood"),
    **{name: {"parent": "minecraft:block/cross", "textures": {"cross": f"avatarbending:block/{name}"}} for name in WILDS_PLANTS},
    # decision 128: the guardian's seal, the treasure chest as the structure leaves it, and the invisible markers
    "library_seal": _cube_all("library_seal"),
    "library_chest": {"parent": "minecraft:block/block", "textures": {
        "particle": "avatarbending:block/library_dark_wood", "wood": "avatarbending:block/library_dark_wood",
        "gold": "avatarbending:block/library_gold"},
        "elements": [{"from": [1, 0, 1], "to": [15, 14, 15], "faces": {
            "down": {"uv": [1, 1, 15, 15], "texture": "#wood", "cullface": "down"},
            "up": {"uv": [1, 1, 15, 15], "texture": "#gold"},
            "north": {"uv": [1, 2, 15, 16], "texture": "#wood"}, "south": {"uv": [1, 2, 15, 16], "texture": "#wood"},
            "west": {"uv": [1, 2, 15, 16], "texture": "#wood"}, "east": {"uv": [1, 2, 15, 16], "texture": "#wood"}}}]},
    **{name: {"textures": {"particle": "avatarbending:block/library_gold"}, "elements": []} for name in (
        "library_guardian", "koh_lair_center", "library_entrance", "library_dome_entrance")},
}
FACING_MARKERS = ("library_entrance", "library_dome_entrance")


def _variants(name: str):
    """The blockstate's one variant, or the random turns of a ground block (decision 128)."""
    model = f"avatarbending:block/{name}"
    if name in TURNED:
        return [{"model": model}] + [{"model": model, "y": y} for y in (90, 180, 270)]
    if name in HALF_TURNED:
        return [{"model": model}, {"model": model, "y": 180}]
    return {"model": model}


def block_assets():
    for name, model in BLOCKS.items():
        if name in FACING_MARKERS:
            write_json(ASSETS / f"blockstates/{name}.json", {"variants": {
                f"facing={f}": {"model": f"avatarbending:block/{name}"} for f in ("north", "south", "east", "west")}})
        else:
            write_json(ASSETS / f"blockstates/{name}.json", {"variants": {"": _variants(name)}})
        write_json(ASSETS / f"models/block/{name}.json", model)
        write_json(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"avatarbending:block/{name}"}})
    # the plants are flat pictures in the hand
    for name in ("spirit_bloom", "spirit_vine") + WILDS_PLANTS + WILDS_FLAT:
        write_json(ASSETS / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"avatarbending:block/{name}"}})
        write_json(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"avatarbending:item/{name}"}})
    # the spirit wood (and the spirit wilds' pillars, decision 128) stands any way round, like a log
    for name in ("spirit_log",) + WILDS_PILLARS:
        log = {"end": f"avatarbending:block/{name}_top", "side": f"avatarbending:block/{name}_side"}
        write_json(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cube_column", "textures": log})
        write_json(ASSETS / f"models/block/{name}_horizontal.json", {"parent": "minecraft:block/cube_column_horizontal", "textures": log})
        write_json(ASSETS / f"blockstates/{name}.json", {"variants": {
            "axis=y": {"model": f"avatarbending:block/{name}"},
            "axis=z": {"model": f"avatarbending:block/{name}_horizontal", "x": 90},
            "axis=x": {"model": f"avatarbending:block/{name}_horizontal", "x": 90, "y": 90}}})
        write_json(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"avatarbending:block/{name}"}})
    # decision 130: prism crystal, one model per hue, see-through (drawn as a translucent block)
    for h in range(5):
        tex = f"avatarbending:block/prism_crystal_{h}"
        write_json(ASSETS / f"models/block/prism_crystal_{h}.json", {"parent": "minecraft:block/cube_all", "textures": {
            "all": {"force_translucent": True, "sprite": tex}, "particle": tex}})
    write_json(ASSETS / "blockstates/prism_crystal.json", {"variants": {
        f"hue={h}": {"model": f"avatarbending:block/prism_crystal_{h}"} for h in range(5)}})
    write_json(ASSETS / "items/prism_crystal.json", {"model": {"type": "minecraft:model", "model": "avatarbending:block/prism_crystal_0"}})
    wilds_drops_and_tools()


# decision 128: 26.3's MOTION_BLOCKING and OCEAN_FLOOR heightmaps (and the spirit wilds' structures' footing, which
# reads OCEAN_FLOOR_WG) ask the block tag minecraft:blocks_motion_in_heightmap, not the block: every solid block of
# the mod must be in it, or the ground reads as the bedrock floor under it.
MOTION_BLOCKING = [
    "spirit_oasis_stone", "spirit_oasis_grass", "spirit_grass", "spirit_stone", "spirit_log", "spirit_leaves", "spirit_lantern",
    "spirit_bricks", "sun_lens", "hamas_chest", "sanctuary_stone", "sanctuary_bricks", "sanctuary_tiles", "sanctuary_pillar",
    "statue", "statue_barrier", "statue_pedestal", "sanctuary_door", "door_barrier", "moon_ice", "oasis_seal", "moon_dial",
    "library_chest", "library_seal",
] + [n for n in WILDS if n not in WILDS_PLANTS and n not in WILDS_FLAT] + [
    # decision 130: the entrances' seals, glyphs, rune stones and the shafts' passage stone
    f"{el}_{kind}" for el in ("fire", "water", "earth", "air") for kind in ("seal", "glyph", "rune")] + ["passage_stone"] + [
    # decision 135: the fire trial's floor tiles
    "trial_tile"]


LEAVES = {"spirit_leaves", "elder_leaves", "blossom_leaves", "ink_needles"}


def motion_blocking_tag():
    """26.3 decides "blocks motion" by tags, and only vanilla's blocks are in them: the mod's solid blocks go into all
    four (decisions 128, 129). The heightmaps MOTION_BLOCKING and OCEAN_FLOOR read blocks_motion_in_heightmap;
    MOTION_BLOCKING_NO_LEAVES reads blocks_motion_in_heightmap_no_leaves (round 21: missing from it, every wild spirit
    and lost soul looked for the ground at the bottom of the world and never appeared)."""
    tags = ROOT / "src/main/resources/data/minecraft/tags/block"
    solid = [f"avatarbending:{n}" for n in MOTION_BLOCKING]
    no_leaves = [f"avatarbending:{n}" for n in MOTION_BLOCKING if n not in LEAVES]
    write_json(tags / "blocks_motion.json", {"replace": False, "values": solid})
    write_json(tags / "blocks_motion_in_heightmap.json", {"replace": False, "values": solid})
    write_json(tags / "blocks_motion_no_leaves.json", {"replace": False, "values": no_leaves})
    write_json(tags / "blocks_motion_in_heightmap_no_leaves.json", {"replace": False, "values": no_leaves})
    # decision 129: the wilds' ground, for the library's mound and the grown trees' roots
    write_json(DATA / "tags/block/natural_ground.json", {"replace": False, "values": [f"avatarbending:{n}" for n in NATURAL_GROUND]})


def wilds_drops_and_tools():
    """decision 128: every block of the spirit wilds drops itself (not when blown up, like vanilla's blocks), and the
    mineable tags let its tool mine it fast."""
    for name in WILDS:
        write_json(DATA / f"loot_table/blocks/{name}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "bonus_rolls": 0.0, "entries": [{"type": "minecraft:item", "name": f"avatarbending:{name}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}],
            "random_sequence": f"avatarbending:blocks/{name}"})
    tags = ROOT / "src/main/resources/data/minecraft/tags/block/mineable"
    for tool, names in WILDS_TOOLS.items():
        write_json(tags / f"{tool}.json", {"replace": False, "values": [f"avatarbending:{n}" for n in names]})


def main():
    templates, structures = build()
    remove_stale(templates)
    for name, t in templates.items():
        t.save(name)
    worldgen(structures)
    loot_tables()
    spirit_world()
    block_assets()
    motion_blocking_tag()


if __name__ == "__main__":
    main()
