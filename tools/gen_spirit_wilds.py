#!/usr/bin/env python3
"""The spirit wilds' world generation data (decisions 128, 129): the dimension's biome layout, its terrain, the ground of
each biome, the biomes themselves and their plants and trees.

Writes (all under src/main/resources/data/avatarbending/):
  dimension/spirit_wilds.json                    the biome source: six biomes chosen by five climate noises
  worldgen/noise/spirit_wilds_*.json             the noises
  worldgen/noise_settings/spirit_wilds.json      the terrain (final_density), the router, sea level -340
  worldgen/material_rule/spirit_wilds.json       the ground of each biome (turf, sand, ash, mud, blossom turf, ...)
  worldgen/biome/<biome>.json                    the six biomes: colours, fog, particles, sounds (no music), features
  worldgen/feature/*.json, placed_feature/*.json the plants, rocks, spires and the grown trees (avatarbending:spirit_tree)

The layout (decision 129):
  - The Fog of Lost Souls is its own low noise (base octave -10): only where it is high, so it is rare and comes in a
    few big round areas instead of the thin ribbons of round 20 (it followed the valley noise's zero line then). The
    ground sinks into a shallow basin there. Wan Shi Tong's library and Koh's lair keep away from it (their structures'
    avoid_biomes, tools/gen_structures.py).
  - Elsewhere the dunes are the hot lands (temperature), and the rest is split by the realm noise (erosion): the Lantern
    Marsh low down (its ground sinks to the water line: shallow pools everywhere), the spirit plains in the middle, and
    high up the Elder Grove (giant trees) or, where it is wet (humidity), the Petal Drifts (blossom trees, petals).
  - The valleys (the ridges noise) run through every land; with the sea level at -340 their bottoms are rivers.
Decision 130 added five lands of their own, each with its own ground, light, sounds and growths:
  - The Still Mirror where the fog noise is lowest (as rare and as big as the fog): a plain of pale pearl sand under a
    sheet of still water one block deep, lone pearl arches with lanterns, lotuses and reeds.
  - The Drifting Isles where the isles noise (routed as the climate's depth) is high: floating islands of skystone
    under turf, hung with vines, waterfalls pouring off them into the lake below. The islands are a 3D noise kept to a
    band of heights (a pointed underside, a flat top) and joined to the terrain by a max.
  - The Prism Garden in the coldest lands: opal ground grown with spires of crystal in five hues.
  - The Glowcap Hollows in the damp middle lands: dim, misty hollows of spore moss under giant glowing mushrooms.
  - The Ink-Wash Vale in the dry high lands: an ink painting, paper-white ground over black ink stone, tall ink towers
    with pines on top, a red lily here and there.
Tune with tools/wilds_map_preview.py, which reads these files and prints the share of each biome.

    python3 tools/gen_spirit_wilds.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src/main/resources/data/avatarbending"
AB = "avatarbending:"
SEA_LEVEL = -340
# the terrain's terms (density units: 16 blocks each; the ground lies at -330 where they add up to nothing)
VALLEY_WIDTH = 0.05     # the valleys lie where |valley noise| is below this ...
VALLEY_DEPTH = 1.0      # ... sunk this deep in the middle (16 blocks: their bottoms are rivers)
HILLS = 0.5             # the rolling ground (times the hills noise)
MARSH_SINK = 0.64       # the Lantern Marsh sinks to just under the water line ...
MARSH_FLAT = 0.7        # ... with its hills flattened this much ...
MARSH_POOLS = 0.2       # ... and small bumps and hollows of its own: pools and mud islands everywhere
MARSH_RAMP = (-0.22, -0.33)  # the realm noise over which the marsh sinks (the biome begins at MARSH_BELOW)
FOG_SINK = 0.25         # the Fog of Lost Souls' shallow basin
DUNES = 0.3             # dune ridges on the hot lands
# decision 130: the five new lands
MIRROR_SINK = 0.72      # the Still Mirror sinks to one block and a half under the water line ...
MIRROR_FLAT = 0.95      # ... with its hills all but gone ...
MIRROR_CALM = 0.045     # ... and half its small detail (a sandbar now and then; the first screenshots showed half of it dry)
ISLES_SINK = 0.9        # the lake under the Drifting Isles
GLOW_SINK = 0.2         # the Glowcap Hollows lie a little low ...
GLOW_ROUGH = 0.15       # ... and lumpy
INK_HILLS = 0.6         # the Ink-Wash Vale's hills are steeper
ISLE_BAND = (-318, -292, -270, -262)  # the islands: their undersides taper from the first height to the second; flat tops between the last two
ISLE_AMP = 1.0          # the islands' 3D noise ...
ISLE_BIAS = 0.25        # ... is solid above this in the middle of the band
ISLE_TAPER = 1.5        # how much harder it is towards the band's ends
ISLE_GATE = 2.0         # and outside the Drifting Isles

# ------------------------------------------------------------------------------------------------ noises

NOISES = {  # name: (base octave, octaves)
    # decision 131: the lands twice as big across (every noise that picks a land one octave lower, the humidity sampled
    # at a quarter of the hills' scale instead of a half); the terrain's own noises (hills, valleys, detail) are unchanged
    "climate": (-10, 2),  # temperature: the dunes are the hot lands, the Prism Garden the cold
    "hills": (-8, 3),     # rolling ground; also the humidity (sampled at HUMID_SCALE)
    "valley": (-9, 2),    # the valleys (and rivers) along its zero line (decision 129: half as many as round 20's)
    "detail": (-4, 2),    # small bumps; moss patches
    "dunes": (-5, 1),     # dune ridges
    "fog": (-11, 2),      # decision 129: the Fog of Lost Souls where it is high (decision 131: rarer and further apart)
    "realm": (-10, 2),    # decision 129: marsh (low), plains, grove or petals (high)
    "isles": (-10, 2),    # decision 130: the Drifting Isles where it is high (the climate's depth)
    "isle_shape": (-6, 2),  # decision 130: the floating islands themselves (3D)
}
HUMID_SCALE = 0.25      # decision 131: the humidity is the hills noise sampled this much further out

# ------------------------------------------------------------------------------------------------ biome layout

FOG_FROM = 0.6          # continentalness (the fog noise) from here up: the Fog of Lost Souls (decision 131: was 0.5)
HOT_FROM = 0.35         # temperature from here up: the dunes
MARSH_BELOW = -0.3      # erosion (the realm noise) below this: the Lantern Marsh
HIGH_FROM = 0.25        # erosion from here up: the Elder Grove or the Petal Drifts
PETALS_FROM = 0.1       # humidity from here up (in the high realm): the Petal Drifts, else the Elder Grove
# decision 130
MIRROR_BELOW = -0.5     # continentalness (the fog noise) below this: the Still Mirror
ISLES_FROM = 0.4        # depth (the isles noise) from here up: the Drifting Isles, over everything else
COLD_BELOW = -0.38      # temperature below this: the Prism Garden
GLOW_FROM = 0.28        # humidity from here up, in the middle realm: the Glowcap Hollows, else the spirit plains (was 0.2)
INK_BELOW = -0.16       # humidity below this, in the high realm: the Ink-Wash Vale

FULL = [-1.0, 1.0]
# where the fog's basin and the mirror's flat sink in (they begin a little before their land does)
FOG_RAMP = (FOG_FROM - 0.08, FOG_FROM + 0.045)
MIRROR_RAMP = (MIRROR_BELOW + 0.08, MIRROR_BELOW - 0.045)


def entry(biome: str, temperature=FULL, humidity=FULL, continentalness=FULL, erosion=FULL, weirdness=FULL, depth=FULL) -> dict:
    return {"biome": AB + biome, "parameters": {"temperature": temperature, "humidity": humidity,
                                                "continentalness": continentalness, "erosion": erosion,
                                                "weirdness": weirdness, "depth": depth, "offset": 0.0}}


def biome_source() -> list:
    """The ranges tile the climate space (every point lies in exactly one entry), so each land ends where its own
    numbers say: the isles over everything, then the fog and the mirror at the two ends of the fog noise, then the hot
    and the cold lands, then the realm and the humidity."""
    low = [-1.0, ISLES_FROM]
    land = [MIRROR_BELOW, FOG_FROM]
    mid = [COLD_BELOW, HOT_FROM]
    middle = [MARSH_BELOW, HIGH_FROM]
    high = [HIGH_FROM, 1.0]
    return [
        entry("drifting_isles", depth=[ISLES_FROM, 1.0]),
        entry("fog_of_lost_souls", continentalness=[FOG_FROM, 1.0], depth=low),
        entry("still_mirror", continentalness=[-1.0, MIRROR_BELOW], depth=low),
        entry("spirit_dunes", temperature=[HOT_FROM, 1.0], continentalness=land, depth=low),
        entry("prism_garden", temperature=[-1.0, COLD_BELOW], continentalness=land, depth=low),
        entry("lantern_marsh", temperature=mid, continentalness=land, erosion=[-1.0, MARSH_BELOW], depth=low),
        entry("spirit_plains", temperature=mid, humidity=[-1.0, GLOW_FROM], continentalness=land, erosion=middle, depth=low),
        entry("glowcap_hollows", temperature=mid, humidity=[GLOW_FROM, 1.0], continentalness=land, erosion=middle, depth=low),
        entry("ink_wash_vale", temperature=mid, humidity=[-1.0, INK_BELOW], continentalness=land, erosion=high, depth=low),
        entry("elder_grove", temperature=mid, humidity=[INK_BELOW, PETALS_FROM], continentalness=land, erosion=high, depth=low),
        entry("petal_drifts", temperature=mid, humidity=[PETALS_FROM, 1.0], continentalness=land, erosion=high, depth=low),
    ]

# ------------------------------------------------------------------------------------------------ density functions


def noise(name: str, xz: float = 1.0) -> dict:
    return {"type": "minecraft:cache", "input": {"type": "minecraft:noise", "noise": f"{AB}spirit_wilds_{name}",
                                                 "xz_scale": xz, "y_scale": 0.0}}


def add(*terms):
    out = terms[0]
    for t in terms[1:]:
        out = {"type": "minecraft:add", "left": out, "right": t}
    return out


def mul(a, b):
    return {"type": "minecraft:mul", "left": a, "right": b}


def clamp(a, lo: float, hi: float):
    return {"type": "minecraft:clamp", "input": a, "min": lo, "max": hi}


def ramp(n, lo: float, hi: float):
    """0 at lo, 1 at hi (either way round), clamped."""
    return clamp(mul(add(n, -lo), 1.0 / (hi - lo)), 0.0, 1.0)


def one_minus(w):
    return add(1.0, mul(w, -1.0))


def gradient(y0: float, v0: float, y1: float, v1: float) -> dict:
    return {"type": "minecraft:gradient", "axis": "y", "from_coordinate": y0, "from_value": v0, "to_coordinate": y1, "to_value": v1}


def min_of(a, b):
    return {"type": "minecraft:min", "left": a, "right": b}


def max_of(a, b):
    return {"type": "minecraft:max", "left": a, "right": b}


def islands() -> dict:
    """Decision 130: the Drifting Isles' floating islands. A 3D noise is solid where it is high, in a band of heights:
    harder and harder to be solid towards the band's ends (a long taper below: pointed undersides; a short one above:
    flat tops), and impossible outside the isles (the gate)."""
    shape = {"type": "minecraft:noise", "noise": f"{AB}spirit_wilds_isle_shape", "xz_scale": 1.0, "y_scale": 1.0}
    lo0, lo1, hi0, hi1 = ISLE_BAND
    band = clamp(min_of(gradient(lo0, 0.0, lo1, 1.0), gradient(hi0, 1.0, hi1, 0.0)), 0.0, 1.0)
    gate = ramp(noise("isles"), ISLES_FROM - 0.1, ISLES_FROM + 0.05)
    return add(mul(shape, ISLE_AMP), -ISLE_BIAS, mul(one_minus(band), -ISLE_TAPER), mul(one_minus(gate), -ISLE_GATE))


def final_density() -> dict:
    """The ground: a falling gradient that crosses zero at y -330 (16 blocks a unit), plus:
    hills (flattened in the marsh), small detail, the valleys (their bottoms are rivers), dunes on the hot lands, the
    marsh sunk to the water line and the fog's shallow basin; decision 130: the Still Mirror flattened to just under
    the water line, the lake under the Drifting Isles, the low lumpy Glowcap Hollows, the Ink-Wash Vale's steeper hills,
    and the floating islands (a max with the rest)."""
    hot = ramp(noise("climate"), 0.3, 0.5)              # 0 at 0.3, 1 at 0.5 (the dunes begin at 0.35)
    cold = ramp(noise("climate"), COLD_BELOW + 0.05, COLD_BELOW - 0.1)  # the Prism Garden (keeps none of the marsh's sink)
    fog = ramp(noise("fog"), *FOG_RAMP)                 # the fog's basin (the biome begins at FOG_FROM)
    mirror = ramp(noise("fog"), *MIRROR_RAMP)           # the mirror (the biome begins at MIRROR_BELOW)
    isles = ramp(noise("isles"), ISLES_FROM - 0.1, ISLES_FROM + 0.05)
    plain = mul(mul(mul(mul(one_minus(hot), one_minus(fog)), one_minus(cold)), one_minus(mirror)), one_minus(isles))
    realm = noise("realm")
    humid = noise("hills", HUMID_SCALE)
    marsh = mul(ramp(realm, *MARSH_RAMP), plain)
    high = ramp(realm, HIGH_FROM - 0.05, HIGH_FROM + 0.05)
    ink = mul(mul(ramp(humid, INK_BELOW + 0.05, INK_BELOW - 0.08), high), plain)
    glow = mul(mul(mul(ramp(humid, GLOW_FROM - 0.05, GLOW_FROM + 0.08), ramp(realm, MARSH_BELOW - 0.05, MARSH_BELOW + 0.05)),
                   one_minus(high)), plain)
    valley = noise("valley")
    terrain = add(
        gradient(-394, 4.0, -266, -4.0),
        mul(mul(noise("hills"), HILLS), add(1.0, add(mul(marsh, -MARSH_FLAT), mul(mirror, -MIRROR_FLAT)))),
        mul(mul(noise("hills"), INK_HILLS), ink),
        mul(noise("detail"), add(0.08, add(add(mul(marsh, MARSH_POOLS), mul(glow, GLOW_ROUGH)), mul(mirror, -MIRROR_CALM)))),
        mul(clamp(add(VALLEY_WIDTH ** 2, mul(mul(valley, valley), -1.0)), 0.0, VALLEY_WIDTH ** 2), -VALLEY_DEPTH / VALLEY_WIDTH ** 2),
        mul(hot, mul(noise("dunes"), DUNES)),
        mul(marsh, -MARSH_SINK),
        mul(fog, -FOG_SINK),
        mul(mirror, -MIRROR_SINK),
        mul(isles, -ISLES_SINK),
        mul(glow, -GLOW_SINK),
        {"type": "minecraft:beardifier"},
    )
    return max_of(terrain, islands())


def noise_settings() -> dict:
    return {
        "debug_functions": [],
        "default_block": AB + "wild_stone",
        "default_fluid": "minecraft:water",
        "disable_mob_generation": False,
        "legacy_random_source": False,
        "material_rule": AB + "spirit_wilds",
        "noise": {"height": 384, "min_y": -384},
        "noise_router": {
            "chunk_surface_level": 0.0,
            "continents": noise("fog"),
            "depth": noise("isles"),
            "erosion": noise("realm"),
            "final_density": final_density(),
            "ridges": noise("valley"),
            "temperature": noise("climate"),
            "vegetation": noise("hills", HUMID_SCALE),
        },
        "sea_level": SEA_LEVEL,
        "spawn_target": [],
    }

# ------------------------------------------------------------------------------------------------ ground (material rule)


def block(name: str) -> dict:
    return {"type": "minecraft:block", "result_state": name if ":" in name else AB + name}


def cond(test, then) -> dict:
    return {"type": "minecraft:condition", "if_true": test, "then_run": then}


def seq(*rules) -> dict:
    return {"type": "minecraft:sequence", "sequence": list(rules)}


def biome_is(*names) -> dict:
    return {"type": "minecraft:biome", "biome_is": [AB + n for n in names]} if len(names) > 1 else \
        {"type": "minecraft:biome", "biome_is": AB + names[0]}


def above_noise(name: str, threshold: float) -> dict:
    return {"type": "minecraft:noise_threshold", "noise": f"{AB}spirit_wilds_{name}", "min_threshold": threshold,
            "max_threshold": 1.7976931348623157e+308}


def above_y(y: int) -> dict:
    return {"type": "minecraft:y_above", "anchor": {"absolute": y}, "surface_depth_multiplier": 0, "add_stone_depth": False}


def material_rule() -> dict:
    """The ground of each biome. River and pool beds (under the water line) are mud, or sand in the dunes."""
    bed = SEA_LEVEL - 1
    return seq(
        cond({"type": "minecraft:vertical_gradient", "false_at_and_above": {"above_bottom": 5},
              "random_name": AB + "spirit_wilds_bedrock", "true_at_and_below": {"above_bottom": 0}}, block("minecraft:bedrock")),
        cond(biome_is("spirit_dunes"), cond("minecraft:under_floor", block("spirit_sand"))),
        cond(biome_is("fog_of_lost_souls"), seq(
            cond("minecraft:on_floor", seq(cond(above_noise("detail", 0.15), block("soul_ash")), block("ashen_stone"))),
            cond("minecraft:under_floor", block("ashen_stone")))),
        cond(biome_is("lantern_marsh"), seq(
            cond("minecraft:on_floor", seq(
                cond(above_y(bed), seq(cond(above_noise("detail", 0.35), block("pale_moss")), block("spirit_mud"))),
                block("spirit_mud"))),
            cond("minecraft:under_floor", block("spirit_mud")))),
        # decision 130: the five new lands
        cond(biome_is("still_mirror"), seq(
            cond("minecraft:on_floor", block("pearl_sand")),
            cond("minecraft:under_floor", block("pearl_sand")))),
        cond(biome_is("drifting_isles"), seq(
            cond(above_y(ISLE_BAND[0] - 4), seq(  # the islands: turf on loam on skystone
                cond("minecraft:on_floor", seq(cond(above_noise("detail", 0.45), block("blossom_turf")), block("spirit_turf"))),
                cond("minecraft:under_floor", block("spirit_loam")),
                block("skystone"))),
            cond("minecraft:on_floor", block("spirit_mud")),  # the lake's bed
            cond("minecraft:under_floor", block("spirit_mud")))),
        cond(biome_is("prism_garden"), seq(
            cond("minecraft:on_floor", seq(cond({"type": "minecraft:not", "invert": above_y(bed)}, block("pearl_sand")),
                                           block("opal_ground"))),
            cond("minecraft:under_floor", block("opal_ground")))),
        cond(biome_is("glowcap_hollows"), seq(
            cond("minecraft:on_floor", seq(cond({"type": "minecraft:not", "invert": above_y(bed)}, block("spirit_mud")),
                                           cond(above_noise("detail", 0.55), block("pale_moss")), block("spore_moss"))),
            cond("minecraft:under_floor", block("spirit_loam")))),
        cond(biome_is("ink_wash_vale"), seq(  # paper over ink: its cliffs are black
            cond("minecraft:on_floor", seq(cond({"type": "minecraft:not", "invert": above_y(bed)}, block("ink_stone")),
                                           cond(above_noise("detail", 0.6), block("ink_stone")), block("paper_turf"))),
            block("ink_stone"))),
        cond(biome_is("spirit_plains", "elder_grove", "petal_drifts"), seq(
            cond("minecraft:on_floor", seq(
                cond({"type": "minecraft:not", "invert": above_y(bed)}, block("spirit_mud")),
                cond(biome_is("petal_drifts"), seq(cond(above_noise("detail", 0.7), block("pale_moss")), block("blossom_turf"))),
                cond(biome_is("elder_grove"), seq(cond(above_noise("detail", 0.25), block("pale_moss")), block("spirit_turf"))),
                cond(above_noise("detail", 0.62), block("pale_moss")),
                block("spirit_turf"))),
            cond("minecraft:under_floor", block("spirit_loam")))),
    )

# ------------------------------------------------------------------------------------------------ biomes

NO_SPAWNS = {"argument": {"spawn_costs": {}, "spawns_by_category": {k: [] for k in (
    "ambient", "axolotls", "creature", "misc", "monster", "underground_water_creature", "water_ambient", "water_creature")}},
    "modifier": "overlay"}


def chimes(chance: float) -> dict:
    """No music and no droning loop any more (decision 129: the owner found the loop tiring): only rare chimes."""
    return {"additions": {"sound": AB + "spirit.chime", "tick_chance": chance}}


def particles(*pairs) -> dict:
    return {"argument": [{"particle": {"type": t}, "probability": p} for t, p in pairs], "modifier": "append"}


def features(**steps) -> list:
    """The eleven generation steps; plants are vegetal_decoration (9), rocks and spires local_modifications (2)."""
    order = ["raw_generation", "lakes", "local_modifications", "underground_structures", "surface_structures",
             "strongholds", "underground_ores", "underground_decoration", "fluid_springs", "vegetal_decoration",
             "top_layer_modification"]
    return [[AB + f for f in steps.get(s, [])] for s in order]


def biome(attributes: dict, effects: dict, feats: list, downfall: float, temperature: float) -> dict:
    return {"attributes": attributes, "carvers": [], "downfall": downfall, "effects": effects, "features": feats,
            "has_precipitation": False, "temperature": temperature}


BIOMES = {
    "spirit_plains": biome({
        "minecraft:audio/ambient_sounds": chimes(0.0012),
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:glow", 0.0025), ("minecraft:white_ash", 0.004)),
        "minecraft:visual/fog_color": "#9aa6cc", "minecraft:visual/sky_color": "#6f5f9c"},
        {"water_color": "#6fc6ff", "grass_color": "#7fd8c4", "foliage_color": "#c8a0e8"},
        features(local_modifications=["spirit_wilds_rock"],
                 vegetal_decoration=["spirit_wilds_stone_circles", "spirit_wilds_standing_stones", "spirit_wilds_plains_springs",
                                     "spirit_wilds_plains_fallen_elders", "spirit_wilds_plains_lanterns", "spirit_wilds_lone_elder",
                                     "spirit_wilds_ghost_grass",
                                     "spirit_wilds_lilies", "spirit_wilds_wisp_caps"]), 0.5, 0.6),
    "spirit_dunes": biome({
        "minecraft:audio/ambient_sounds": chimes(0.0008),
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:white_ash", 0.006)),
        "minecraft:visual/fog_color": "#c8b8a8", "minecraft:visual/sky_color": "#8a74a8"},
        {"water_color": "#6fc6ff", "grass_color": "#c8d0a0", "foliage_color": "#d8c8a0"},
        features(vegetal_decoration=["spirit_wilds_sand_hoodoos", "spirit_wilds_giant_ribs", "spirit_wilds_bleached_trees",
                                     "spirit_wilds_sand_cairns", "spirit_wilds_dune_grass"]), 0.0, 1.2),
    "fog_of_lost_souls": biome({
        "minecraft:audio/ambient_sounds": {
            "additions": {"sound": "minecraft:ambient.soul_sand_valley.additions", "tick_chance": 0.012},
            "mood": {"block_search_extent": 8, "offset": 2.0, "sound": "minecraft:ambient.soul_sand_valley.mood", "tick_delay": 3000}},
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:white_ash", 0.02), ("minecraft:ash", 0.01)),
        "minecraft:visual/fog_color": "#8c9096", "minecraft:visual/sky_color": "#7a7c84",
        "minecraft:visual/fog_start_distance": 0.0, "minecraft:visual/fog_end_distance": 30.0},
        {"water_color": "#5a6470", "grass_color": "#8a9088", "foliage_color": "#80847c"},
        features(local_modifications=["fog_spire"],
                 vegetal_decoration=["spirit_wilds_fog_dead_trees", "spirit_wilds_fog_cairns", "spirit_wilds_soul_reeds"]), 0.8, 0.3),
    # decision 129: the new lands
    "lantern_marsh": biome({
        "minecraft:audio/ambient_sounds": {"additions": {"sound": AB + "spirit.marsh", "tick_chance": 0.004}},
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:firefly", 0.004), ("minecraft:glow", 0.002)),
        "minecraft:visual/fog_color": "#7fa8a0", "minecraft:visual/sky_color": "#4f6f8c",
        "minecraft:visual/fog_start_distance": 8.0, "minecraft:visual/fog_end_distance": 96.0},
        {"water_color": "#3fa0a0", "grass_color": "#5fb89c", "foliage_color": "#7fc8a0"},
        features(vegetal_decoration=["spirit_wilds_marsh_lanterns", "spirit_wilds_marsh_trees", "spirit_wilds_marsh_fallen_elders",
                                     "spirit_wilds_moon_lotus", "spirit_wilds_lantern_reeds", "spirit_wilds_marsh_grass"]), 0.9, 0.5),
    "elder_grove": biome({
        "minecraft:audio/ambient_sounds": {"additions": {"sound": AB + "spirit.grove", "tick_chance": 0.003}},
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:glow", 0.004), ("minecraft:spore_blossom_air", 0.003)),
        "minecraft:visual/fog_color": "#6f9c9a", "minecraft:visual/sky_color": "#4a5f86"},
        {"water_color": "#5fb6d6", "grass_color": "#5fc4a8", "foliage_color": "#6fd0c0"},
        features(vegetal_decoration=["spirit_wilds_moss_circles", "spirit_wilds_grove_springs", "spirit_wilds_grove_lanterns",
                                     "spirit_wilds_elder_trees", "spirit_wilds_fallen_elders", "spirit_wilds_ghost_grass",
                                     "spirit_wilds_wisp_caps_dense", "spirit_wilds_lilies"]), 0.7, 0.5),
    "petal_drifts": biome({
        "minecraft:audio/ambient_sounds": chimes(0.002),
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:cherry_leaves", 0.012), ("minecraft:glow", 0.002)),
        "minecraft:visual/fog_color": "#d8b4d8", "minecraft:visual/sky_color": "#9a78b8"},
        {"water_color": "#8fd0f0", "grass_color": "#e8a8d0", "foliage_color": "#f0b8e0"},
        features(vegetal_decoration=["spirit_wilds_vermilion_gates", "spirit_wilds_petal_springs", "spirit_wilds_petal_lanterns",
                                     "spirit_wilds_blossom_trees", "spirit_wilds_petals", "spirit_wilds_petal_lilies"]), 0.6, 0.7),
    # decision 130: the five new lands
    "still_mirror": biome({
        "minecraft:audio/ambient_sounds": chimes(0.003),
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:end_rod", 0.0015), ("minecraft:glow", 0.002)),
        "minecraft:visual/fog_color": "#f2dce6", "minecraft:visual/sky_color": "#d8b0d8",
        "minecraft:visual/fog_start_distance": 24.0, "minecraft:visual/fog_end_distance": 220.0},
        {"water_color": "#d8f0ff", "grass_color": "#e8d8f0", "foliage_color": "#f0d8e8"},
        features(local_modifications=["spirit_wilds_mirror_arches"],
                 vegetal_decoration=["spirit_wilds_mirror_pillars", "spirit_wilds_mirror_lotus", "spirit_wilds_mirror_reeds"]), 0.4, 0.6),
    "drifting_isles": biome({
        "minecraft:audio/ambient_sounds": chimes(0.002),
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:white_ash", 0.004), ("minecraft:glow", 0.002)),
        "minecraft:visual/fog_color": "#cfe6f8", "minecraft:visual/sky_color": "#7fb4e8"},
        {"water_color": "#5fb6e6", "grass_color": "#8fe0c0", "foliage_color": "#a8e8d0"},
        features(vegetal_decoration=["spirit_wilds_isle_dressing", "spirit_wilds_isle_stones", "spirit_wilds_isle_fallen_elders",
                                     "spirit_wilds_isle_trees", "spirit_wilds_isle_grass", "spirit_wilds_isle_lilies"]), 0.6, 0.6),
    "prism_garden": biome({
        "minecraft:audio/ambient_sounds": chimes(0.005),
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:end_rod", 0.004), ("minecraft:glow", 0.003)),
        "minecraft:visual/fog_color": "#e0d0f8", "minecraft:visual/sky_color": "#b8a0e8"},
        {"water_color": "#a0e8ff", "grass_color": "#d0c8f0", "foliage_color": "#e0c8f0"},
        features(local_modifications=["spirit_wilds_prism_spires", "spirit_wilds_great_prism_spires"],
                 vegetal_decoration=["spirit_wilds_prism_geodes", "spirit_wilds_prism_arches", "spirit_wilds_crystal_trees",
                                     "spirit_wilds_prism_shards", "spirit_wilds_prism_blooms"]), 0.3, 0.2),
    "glowcap_hollows": biome({
        "minecraft:audio/ambient_sounds": {"additions": {"sound": AB + "spirit.grove", "tick_chance": 0.003}},
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:warped_spore", 0.02), ("minecraft:glow", 0.004)),
        "minecraft:visual/fog_color": "#2a3a5a", "minecraft:visual/sky_color": "#1e2a4a",
        "minecraft:visual/fog_start_distance": 4.0, "minecraft:visual/fog_end_distance": 72.0},
        {"water_color": "#2a6a8a", "grass_color": "#3a6a8a", "foliage_color": "#4a7aa0"},
        features(vegetal_decoration=["spirit_wilds_glow_springs", "spirit_wilds_glowcaps", "spirit_wilds_fallen_glowcaps",
                                     "spirit_wilds_glowcap_small"]), 0.9, 0.5),
    "ink_wash_vale": biome({
        "minecraft:audio/ambient_sounds": chimes(0.0015),
        "minecraft:gameplay/natural_mob_spawns": NO_SPAWNS,
        "minecraft:visual/ambient_particles": particles(("minecraft:ash", 0.008), ("minecraft:white_ash", 0.003)),
        "minecraft:visual/fog_color": "#efebe0", "minecraft:visual/sky_color": "#e8e4da",
        "minecraft:visual/fog_start_distance": 16.0, "minecraft:visual/fog_end_distance": 140.0},
        {"water_color": "#2a2a30", "grass_color": "#9a9a98", "foliage_color": "#585858"},
        features(local_modifications=["spirit_wilds_ink_karst"],
                 vegetal_decoration=["spirit_wilds_ink_gates", "spirit_wilds_ink_lanterns", "spirit_wilds_ink_cairns",
                                     "spirit_wilds_ink_pines", "spirit_wilds_vermilion", "spirit_wilds_ink_grass"]), 0.3, 0.5),
}

# ------------------------------------------------------------------------------------------------ features


def formation(style: str, main: str, accent: str, extra: str = "minecraft:air", detail: str = "minecraft:air", size=(0, 0)) -> dict:
    """Decision 130: one of the new lands' formations (WildsFormationFeature)."""
    def b(n):
        return n if ":" in n else AB + n
    return {"type": AB + "wilds_formation", "style": style, "main": b(main), "accent": b(accent), "extra": b(extra),
            "detail": b(detail), "min_size": size[0], "max_size": size[1]}


def simple(name: str) -> dict:
    return {"type": "minecraft:simple_block", "to_place": {"id": name if ":" in name else AB + name}}


FEATURES = {
    "fog_spire": {"type": "minecraft:spike",
                  "can_place_on": {"type": "minecraft:matching_blocks", "blocks": [AB + "ashen_stone", AB + "soul_ash"]},
                  "can_replace": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:air", AB + "soul_reed"]},
                  "state": AB + "ashen_stone"},
    "ghost_grass": simple("ghost_grass"),
    "soul_reed": simple("soul_reed"),
    "spirit_lily": simple("spirit_lily"),
    "spirit_wilds_rock": {"type": "minecraft:block_blob",
                          "can_place_on": {"type": "minecraft:matching_blocks",
                                           "blocks": [AB + "spirit_turf", AB + "pale_moss", AB + "spirit_sand"]},
                          "state": AB + "wild_stone"},
    "wisp_cap": simple("wisp_cap"),
    # decision 129
    "lantern_reed": simple("lantern_reed"),
    "moon_lotus": simple("moon_lotus"),
    "elder_tree": {"type": AB + "spirit_tree", "style": "elder", "log": AB + "elder_log", "leaves": AB + "elder_leaves",
                   "vine": AB + "elder_vine", "min_height": 15, "max_height": 25},
    "blossom_tree": {"type": AB + "spirit_tree", "style": "blossom", "log": AB + "elder_log", "leaves": AB + "blossom_leaves",
                     "vine": AB + "blossom_leaves", "min_height": 4, "max_height": 7},
    # decision 130: the new lands' growths and formations
    "glowcap": {"type": AB + "spirit_tree", "style": "glowcap", "log": AB + "glowcap_stem", "leaves": AB + "glowcap_cap",
                "vine": AB + "glowcap_gills", "min_height": 7, "max_height": 16},
    "ink_pine": {"type": AB + "spirit_tree", "style": "ink_pine", "log": AB + "ink_wood", "leaves": AB + "ink_needles",
                 "vine": AB + "ink_needles", "min_height": 5, "max_height": 10},
    "pearl_arch": formation("arch", "pearl_stone", "minecraft:lantern", size=(8, 15)),
    "prism_spires": formation("prism", "prism_crystal", "prism_bloom", size=(9, 22)),
    "ink_karst": formation("karst", "ink_stone", "paper_turf", extra="ink_needles", detail="ink_wood", size=(16, 42)),
    "isle_dressing": formation("isle", "elder_vine", "minecraft:air", size=(0, 0)),
    "prism_bloom": simple("prism_bloom"),
    "vermilion_lily": simple("vermilion_lily"),
    # decision 131: more in every land (the owner found them too plain, the Prism Garden most of all)
    "great_prism_spires": formation("prism", "prism_crystal", "prism_bloom", size=(22, 34)),
    "crystal_tree": formation("crystal_tree", "prism_crystal", "prism_crystal", extra="prism_bloom", size=(6, 11)),
    "prism_geode": formation("geode", "minecraft:calcite", "prism_crystal", extra="prism_bloom", size=(4, 7)),
    "prism_shards": formation("shards", "prism_crystal", "prism_bloom", size=(8, 16)),
    "prism_arch": formation("arch", "prism_crystal", "minecraft:soul_lantern", size=(8, 14)),
    "standing_stone": formation("obelisk", "wild_stone_bricks", "minecraft:verdant_froglight", extra="ghost_grass",
                                detail="chiseled_wild_stone", size=(5, 9)),
    "stone_circle": formation("ring", "wild_stone", "minecraft:verdant_froglight", extra="spirit_lily",
                              detail="chiseled_wild_stone", size=(0, 0)),
    "moss_circle": formation("ring", "minecraft:mossy_cobblestone", "minecraft:verdant_froglight", extra="wisp_cap",
                             detail="minecraft:mossy_stone_bricks", size=(0, 0)),
    "plains_spring": formation("pool", "pearl_sand", "moon_lotus", extra="minecraft:sea_lantern", detail="pale_moss", size=(2, 4)),
    "grove_spring": formation("pool", "spirit_loam", "spirit_lily", extra="minecraft:sea_lantern", detail="pale_moss", size=(2, 3)),
    "petal_spring": formation("pool", "pearl_sand", "moon_lotus", extra="minecraft:sea_lantern", detail="blossom_turf", size=(2, 4)),
    "glow_spring": formation("pool", "spore_moss", "spirit_lily", extra="minecraft:sea_lantern", detail="spore_moss", size=(2, 4)),
    "fallen_elder": formation("fallen_log", "elder_log", "wisp_cap", extra="ghost_grass", size=(5, 9)),
    "fallen_glowcap": formation("fallen_log", "glowcap_stem", "wisp_cap", extra="wisp_cap", size=(4, 8)),
    "marsh_lantern": formation("lantern", "wild_stone_bricks", "minecraft:ochre_froglight", extra="minecraft:mossy_stone_brick_slab",
                               detail="minecraft:mossy_stone_brick_wall"),
    "petal_lantern": formation("lantern", "wild_stone_bricks", "minecraft:pearlescent_froglight", extra="minecraft:stone_brick_slab",
                               detail="minecraft:stone_brick_wall"),
    "ink_lantern": formation("lantern", "ink_stone", "minecraft:ochre_froglight", extra="minecraft:polished_blackstone_slab",
                             detail="minecraft:polished_blackstone_wall"),
    "sand_hoodoo": formation("hoodoo", "minecraft:smooth_sandstone", "minecraft:cut_sandstone", extra="minecraft:orange_terracotta",
                             detail="minecraft:cut_red_sandstone", size=(6, 14)),
    "giant_ribs": formation("ribs", "minecraft:bone_block", "minecraft:air", size=(14, 26)),
    "sand_cairn": formation("cairn", "minecraft:smooth_sandstone", "minecraft:lantern"),
    "bleached_tree": formation("dead_tree", "minecraft:stripped_birch_log", "minecraft:air", extra="ghost_grass", size=(4, 7)),
    "fog_dead_tree": formation("dead_tree", "koh_bark", "minecraft:air", extra="soul_reed", size=(5, 10)),
    "fog_cairn": formation("cairn", "ashen_stone", "minecraft:soul_lantern"),
    "ink_cairn": formation("cairn", "ink_stone", "minecraft:lantern"),
    "vermilion_gate": formation("gate", "minecraft:red_terracotta", "minecraft:polished_blackstone", detail="minecraft:yellow_terracotta",
                                size=(5, 7)),
    "mirror_pillars": formation("pillars", "pearl_stone", "minecraft:quartz_block", size=(5, 12)),
    "marsh_tree": {"type": AB + "spirit_tree", "style": "blossom", "log": AB + "elder_log", "leaves": AB + "elder_leaves",
                   "vine": AB + "elder_vine", "min_height": 4, "max_height": 7},
}


def trapezoid(n: int) -> dict:
    return {"type": "minecraft:trapezoid", "max": n, "min": -n, "plateau": 0}


def scatter(count: int, spread: int, below: list[str], extra=None) -> list:
    """A patch: count tries spread round the spot, each on free air over one of the blocks below."""
    preds = [{"type": "minecraft:matching_block_tag", "tag": "minecraft:air"},
             {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": [b if ":" in b else AB + b for b in below]}]
    if extra:
        preds.append(extra)
    return [{"type": "minecraft:count", "count": count},
            {"type": "minecraft:offset", "x": trapezoid(spread), "y": trapezoid(2), "z": trapezoid(spread)},
            {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": preds}}]


def spot(rarity: int = 0, count: int = 0, heightmap: str = "MOTION_BLOCKING") -> list:
    out = []
    if rarity:
        out.append({"type": "minecraft:rarity_filter", "chance": rarity})
    if count:
        out.append({"type": "minecraft:count", "count": count})
    return out + [{"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": heightmap}, {"type": "minecraft:biome"}]


TURF = ["spirit_turf", "pale_moss"]
NEAR_WATER = {"type": "minecraft:any_of", "predicates": [
    {"type": "minecraft:matching_fluids", "fluids": ["minecraft:water", "minecraft:flowing_water"], "offset": o}
    for o in ([1, -1, 0], [-1, -1, 0], [0, -1, 1], [0, -1, -1], [2, -1, 0], [-2, -1, 0], [0, -1, 2], [0, -1, -2])]}

PLACED = {
    "fog_spire": ("fog_spire", spot(rarity=2)),
    "spirit_wilds_dune_grass": ("ghost_grass", spot(rarity=2) + scatter(10, 6, ["spirit_sand"])),
    "spirit_wilds_ghost_grass": ("ghost_grass", spot(count=3) + scatter(28, 7, TURF)),
    "spirit_wilds_lilies": ("spirit_lily", spot(rarity=3) + scatter(16, 5, TURF)),
    "spirit_wilds_rock": ("spirit_wilds_rock", spot(rarity=5)),
    "spirit_wilds_soul_reeds": ("soul_reed", spot(count=2) + scatter(20, 6, ["soul_ash", "ashen_stone"])),
    "spirit_wilds_wisp_caps": ("wisp_cap", spot(rarity=6) + scatter(10, 3, TURF + ["spirit_loam"])),
    # decision 129
    "spirit_wilds_wisp_caps_dense": ("wisp_cap", spot(count=2) + scatter(12, 4, TURF + ["spirit_loam"])),
    "spirit_wilds_lone_elder": ("elder_tree", spot(rarity=9)),
    "spirit_wilds_elder_trees": ("elder_tree", spot(rarity=2)),
    "spirit_wilds_blossom_trees": ("blossom_tree", spot(count=2)),
    "spirit_wilds_petals": ("minecraft:flower_cherry", spot(count=4) + scatter(40, 6, ["blossom_turf", "pale_moss"])),
    "spirit_wilds_petal_lilies": ("spirit_lily", spot(rarity=2) + scatter(12, 5, ["blossom_turf"])),
    "spirit_wilds_moon_lotus": ("moon_lotus", spot(count=6, heightmap="WORLD_SURFACE") + [
        {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_block_tag", "tag": "minecraft:air"},
            {"type": "minecraft:matching_fluids", "fluids": ["minecraft:water"], "offset": [0, -1, 0]}]}}]),
    "spirit_wilds_lantern_reeds": ("lantern_reed", spot(count=4) + scatter(14, 4, ["spirit_mud", "pale_moss"], NEAR_WATER)),
    "spirit_wilds_marsh_grass": ("ghost_grass", spot(count=2) + scatter(20, 6, ["spirit_mud", "pale_moss"])),
    # decision 130
    "spirit_wilds_mirror_arches": ("pearl_arch", spot(rarity=6, heightmap="OCEAN_FLOOR")),
    "spirit_wilds_mirror_lotus": ("moon_lotus", spot(count=3, heightmap="WORLD_SURFACE") + [
        {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_block_tag", "tag": "minecraft:air"},
            {"type": "minecraft:matching_fluids", "fluids": ["minecraft:water"], "offset": [0, -1, 0]}]}}]),
    "spirit_wilds_mirror_reeds": ("lantern_reed", spot(rarity=2) + scatter(10, 5, ["pearl_sand"], NEAR_WATER)),
    "spirit_wilds_isle_dressing": ("isle_dressing", [{"type": "minecraft:in_square"}, {"type": "minecraft:biome"}]),
    "spirit_wilds_isle_trees": ("blossom_tree", spot(count=1)),
    "spirit_wilds_isle_grass": ("ghost_grass", spot(count=2) + scatter(16, 6, TURF + ["blossom_turf"])),
    "spirit_wilds_isle_lilies": ("spirit_lily", spot(rarity=2) + scatter(10, 5, TURF + ["blossom_turf"])),
    "spirit_wilds_prism_spires": ("prism_spires", spot(count=1)),
    "spirit_wilds_prism_blooms": ("prism_bloom", spot(count=4) + scatter(16, 6, ["opal_ground"])),
    "spirit_wilds_glowcaps": ("glowcap", spot(count=1)),
    "spirit_wilds_glowcap_small": ("wisp_cap", spot(count=3) + scatter(14, 5, ["spore_moss", "pale_moss"])),
    "spirit_wilds_ink_karst": ("ink_karst", spot(rarity=2)),
    "spirit_wilds_ink_pines": ("ink_pine", spot(count=1)),
    "spirit_wilds_vermilion": ("vermilion_lily", spot(rarity=3) + scatter(8, 4, ["paper_turf"])),
    "spirit_wilds_ink_grass": ("ghost_grass", spot(rarity=2) + scatter(10, 5, ["paper_turf"])),
    # decision 131: more in every land
    "spirit_wilds_great_prism_spires": ("great_prism_spires", spot(rarity=7)),
    "spirit_wilds_crystal_trees": ("crystal_tree", spot(rarity=2)),
    "spirit_wilds_prism_geodes": ("prism_geode", spot(rarity=6)),
    "spirit_wilds_prism_shards": ("prism_shards", spot(count=1)),
    "spirit_wilds_prism_arches": ("prism_arch", spot(rarity=10)),
    "spirit_wilds_standing_stones": ("standing_stone", spot(rarity=6)),
    "spirit_wilds_stone_circles": ("stone_circle", spot(rarity=22)),
    "spirit_wilds_moss_circles": ("moss_circle", spot(rarity=36)),
    "spirit_wilds_plains_springs": ("plains_spring", spot(rarity=5)),
    "spirit_wilds_grove_springs": ("grove_spring", spot(rarity=10)),
    "spirit_wilds_petal_springs": ("petal_spring", spot(rarity=9)),
    "spirit_wilds_glow_springs": ("glow_spring", spot(rarity=7)),
    "spirit_wilds_fallen_elders": ("fallen_elder", spot(rarity=6)),
    "spirit_wilds_plains_fallen_elders": ("fallen_elder", spot(rarity=7)),
    "spirit_wilds_plains_lanterns": ("marsh_lantern", spot(rarity=14)),
    "spirit_wilds_fallen_glowcaps": ("fallen_glowcap", spot(rarity=4)),
    "spirit_wilds_marsh_lanterns": ("marsh_lantern", spot(rarity=3) + [{"type": "minecraft:block_predicate_filter", "predicate": NEAR_WATER}]),
    "spirit_wilds_marsh_fallen_elders": ("fallen_elder", spot(rarity=8)),
    "spirit_wilds_marsh_trees": ("marsh_tree", spot(rarity=3)),
    "spirit_wilds_petal_lanterns": ("petal_lantern", spot(rarity=8)),
    "spirit_wilds_grove_lanterns": ("marsh_lantern", spot(rarity=18)),
    "spirit_wilds_vermilion_gates": ("vermilion_gate", spot(rarity=20)),
    "spirit_wilds_ink_gates": ("vermilion_gate", spot(rarity=14)),
    "spirit_wilds_ink_lanterns": ("ink_lantern", spot(rarity=10)),
    "spirit_wilds_ink_cairns": ("ink_cairn", spot(rarity=10)),
    "spirit_wilds_sand_hoodoos": ("sand_hoodoo", spot(rarity=6)),
    "spirit_wilds_giant_ribs": ("giant_ribs", spot(rarity=18)),
    "spirit_wilds_sand_cairns": ("sand_cairn", spot(rarity=12)),
    "spirit_wilds_bleached_trees": ("bleached_tree", spot(rarity=10)),
    "spirit_wilds_fog_dead_trees": ("fog_dead_tree", spot(rarity=2)),
    "spirit_wilds_fog_cairns": ("fog_cairn", spot(rarity=5)),
    "spirit_wilds_mirror_pillars": ("mirror_pillars", spot(rarity=5, heightmap="OCEAN_FLOOR")),
    "spirit_wilds_isle_stones": ("standing_stone", spot(rarity=16)),
    "spirit_wilds_isle_fallen_elders": ("fallen_elder", spot(rarity=12)),
}


def write(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def main():
    for name, (octave, count) in NOISES.items():
        write(DATA / f"worldgen/noise/spirit_wilds_{name}.json", {"base_amplitude": 1.0, "base_octave": octave, "octave_count": count})
    write(DATA / "worldgen/noise_settings/spirit_wilds.json", noise_settings())
    write(DATA / "dimension/spirit_wilds.json", {"type": AB + "spirit_wilds", "generator": {
        "type": "minecraft:noise", "biome_source": {"type": "minecraft:multi_noise", "biomes": biome_source()},
        "settings": AB + "spirit_wilds"}})
    write(DATA / "worldgen/material_rule/spirit_wilds.json", material_rule())
    for name, b in BIOMES.items():
        write(DATA / f"worldgen/biome/{name}.json", b)
    for name, f in FEATURES.items():
        write(DATA / f"worldgen/feature/{name}.json", f)
    for name, (feature, placement) in PLACED.items():
        write(DATA / f"worldgen/placed_feature/{name}.json", {"feature": feature if ":" in feature else AB + feature,
                                                              "placement": placement})
    print(f"spirit wilds: {len(BIOMES)} biomes, {len(FEATURES)} features, {len(PLACED)} placed features, sea level {SEA_LEVEL}")


if __name__ == "__main__":
    main()
