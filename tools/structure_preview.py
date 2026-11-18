#!/usr/bin/env python3
"""
Offline previews of the structures built by tools/gen_structures.py, as isometric voxel pictures (PIL + numpy only):

  (a) one template, seen from a corner (and optionally cut open to show the inside), and
  (b) a whole `avatarbending:parts` structure, placed on a synthetic gently hilly terrain with the same rules as the
      game's parts structure: building parts at the median ground height of their footprint with the soil fill under the
      pad, the cut above it and the 1:1 blend around it, ground parts following the (reshaped) terrain column by column,
      natural parts rigid with their fill below, and the layout plus each part's own rotation. The structures in OCEAN
      are placed on a sea floor under water instead: a sea part with its ground layer at sea level and its fill down to
      the floor, a seabed part at the median floor height minus its ground layer.

    python3 tools/structure_preview.py                         # the standard set (every template and structure)
    python3 tools/structure_preview.py northern_water_tribe/palace [--view se|ne|nw|sw] [--cut-z 20] [--cut-y 12]
    python3 tools/structure_preview.py --structure fire_temple [--rotation 0..3] [--relief 4] [--seed 3]
    python3 tools/structure_preview.py fire_temple/temple --elevation south      # flat front view

Cutaways remove every block with a coordinate above the given value (--cut-x / --cut-y / --cut-z, template or world
coordinates); --keep-x / --keep-z remove everything below that value. Pictures go to --out (default: the
STRUCTURE_PREVIEW_OUT environment variable, else structure_previews in the temp directory). The invisible statue
barriers are drawn as a translucent stone column (they stand in for the statue's body) and the door barriers as a
translucent wooden leaf. Each block id has an approximate colour (unknown ids
are drawn magenta and listed); glass, ice and water are drawn see-through; stairs, slabs, carpets, fences, lanterns,
plants and the like get their rough shape. Entities are drawn as coloured markers (people as 0.6 x 1.8 posts).
"""
from __future__ import annotations

import argparse
import math
import os
import sys
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).parent))
import gen_structures as gs  # noqa: E402

OUT = Path(os.environ.get("STRUCTURE_PREVIEW_OUT", Path(tempfile.gettempdir()) / "structure_previews"))

# ------------------------------------------------------------------------------------------------ block looks

# id: colour (top colour, side colour) or one colour for both
COLORS: dict[str, tuple] = {
    "minecraft:stone": (125, 125, 125), "minecraft:dirt": (134, 96, 67), "minecraft:coarse_dirt": (119, 85, 59),
    "minecraft:rooted_dirt": (144, 104, 77), "minecraft:podzol": ((91, 63, 24), (134, 96, 67)),
    "minecraft:mud": (60, 57, 60), "minecraft:packed_mud": (142, 107, 80),
    "minecraft:grass_block": ((112, 160, 72), (126, 112, 70)), "minecraft:dirt_path": ((148, 122, 65), (134, 96, 67)),
    "minecraft:farmland": ((82, 46, 18), (134, 96, 67)), "minecraft:gravel": (131, 127, 126),
    "minecraft:sand": (219, 207, 163), "minecraft:red_sand": (190, 102, 33), "minecraft:sandstone": (216, 203, 155),
    "minecraft:terracotta": (152, 94, 68), "minecraft:orange_terracotta": (161, 83, 37), "minecraft:red_terracotta": (143, 61, 46),
    "minecraft:yellow_terracotta": (186, 133, 35), "minecraft:brown_terracotta": (77, 51, 36), "minecraft:white_terracotta": (210, 178, 161),
    "minecraft:light_gray_terracotta": (135, 107, 98), "minecraft:black_terracotta": (37, 23, 16),
    "minecraft:snow_block": (246, 250, 250), "minecraft:snow": (246, 250, 250), "minecraft:powder_snow": (248, 253, 253),
    "minecraft:packed_ice": (141, 180, 250), "minecraft:blue_ice": (104, 154, 250), "minecraft:ice": (145, 183, 253),
    "minecraft:white_concrete": (207, 213, 214), "minecraft:light_blue_concrete": (36, 137, 199), "minecraft:blue_concrete": (45, 47, 143),
    "minecraft:cyan_concrete": (21, 119, 136), "minecraft:light_gray_concrete": (125, 125, 115),
    "minecraft:calcite": (223, 224, 220), "minecraft:diorite": (188, 188, 188), "minecraft:polished_diorite": (192, 193, 194),
    "minecraft:quartz_block": (236, 230, 223), "minecraft:smooth_quartz": (235, 229, 222), "minecraft:quartz_pillar": (235, 230, 224),
    "minecraft:chiseled_quartz_block": (231, 226, 218), "minecraft:quartz_bricks": (234, 229, 221),
    "minecraft:bone_block": (229, 225, 207), "minecraft:white_wool": (233, 236, 236), "minecraft:light_gray_wool": (142, 142, 134),
    "minecraft:light_blue_wool": (58, 175, 217), "minecraft:blue_wool": (53, 57, 157), "minecraft:brown_wool": (114, 71, 40),
    "minecraft:red_wool": (160, 39, 34), "minecraft:yellow_wool": (248, 197, 39), "minecraft:gray_wool": (62, 68, 71),
    "minecraft:black_wool": (20, 21, 25), "minecraft:orange_wool": (240, 118, 19), "minecraft:cyan_wool": (21, 137, 145),
    "minecraft:sea_lantern": (210, 230, 222), "minecraft:glowstone": (171, 131, 84), "minecraft:shroomlight": (240, 146, 70),
    "minecraft:end_rod": (230, 225, 215), "minecraft:prismarine_bricks": (99, 171, 158), "minecraft:dark_prismarine": (51, 91, 75),
    "minecraft:prismarine": (99, 156, 151),
    "minecraft:glass": (200, 225, 232), "minecraft:white_stained_glass": (240, 245, 250), "minecraft:light_blue_stained_glass": (102, 153, 216),
    "minecraft:blue_stained_glass": (51, 76, 178), "minecraft:cyan_stained_glass": (76, 127, 153),
    "minecraft:red_stained_glass": (153, 51, 51), "minecraft:orange_stained_glass": (216, 127, 51), "minecraft:yellow_stained_glass": (229, 229, 51),
    "minecraft:black_stained_glass": (25, 25, 25), "minecraft:gray_stained_glass": (76, 76, 76), "minecraft:brown_stained_glass": (102, 76, 51),
    "minecraft:water": (52, 110, 226), "minecraft:lava": (230, 110, 20),
    "minecraft:red_nether_bricks": (69, 7, 9), "minecraft:nether_bricks": (44, 21, 26), "minecraft:chiseled_nether_bricks": (47, 23, 28),
    "minecraft:cracked_nether_bricks": (40, 20, 23),
    "minecraft:polished_blackstone": (53, 48, 56), "minecraft:polished_blackstone_bricks": (48, 42, 49),
    "minecraft:cracked_polished_blackstone_bricks": (44, 37, 43), "minecraft:chiseled_polished_blackstone": (53, 48, 56),
    "minecraft:blackstone": (42, 36, 41), "minecraft:gilded_blackstone": (75, 55, 40),
    "minecraft:basalt": ((81, 81, 86), (73, 72, 78)), "minecraft:polished_basalt": ((99, 98, 100), (89, 88, 91)),
    "minecraft:smooth_basalt": (72, 72, 78), "minecraft:tuff": (108, 109, 102), "minecraft:magma_block": (142, 63, 31),
    "minecraft:obsidian": (15, 10, 24), "minecraft:crying_obsidian": (32, 10, 60),
    "minecraft:gold_block": (246, 208, 61), "minecraft:raw_gold_block": (221, 169, 46), "minecraft:waxed_copper_block": (192, 107, 79),
    "minecraft:cut_red_sandstone": (189, 101, 31), "minecraft:chiseled_red_sandstone": (183, 96, 27), "minecraft:red_sandstone": (186, 99, 29),
    "minecraft:smooth_red_sandstone": (181, 98, 31),
    "minecraft:spruce_planks": (114, 84, 48), "minecraft:spruce_log": ((108, 80, 46), (58, 37, 16)),
    "minecraft:stripped_spruce_log": ((105, 80, 46), (115, 89, 52)), "minecraft:spruce_wood": (58, 37, 16),
    "minecraft:oak_planks": (162, 130, 78), "minecraft:oak_log": ((151, 121, 73), (109, 85, 50)), "minecraft:stripped_oak_log": (177, 144, 86),
    "minecraft:dark_oak_planks": (66, 43, 20), "minecraft:dark_oak_log": ((65, 45, 22), (60, 46, 26)), "minecraft:stripped_dark_oak_log": (72, 56, 36),
    "minecraft:birch_log": ((193, 179, 135), (216, 215, 210)), "minecraft:birch_planks": (192, 175, 121),
    "minecraft:cherry_log": ((185, 141, 137), (54, 33, 44)), "minecraft:cherry_planks": (226, 178, 172),
    "minecraft:cherry_leaves": (229, 172, 194), "minecraft:oak_leaves": (70, 110, 40), "minecraft:spruce_leaves": (55, 90, 55),
    "minecraft:dark_oak_leaves": (60, 100, 35), "minecraft:bamboo_block": (127, 144, 58), "minecraft:bamboo_planks": (194, 173, 80),
    "minecraft:cobblestone": (127, 127, 127), "minecraft:mossy_cobblestone": (110, 118, 94), "minecraft:stone_bricks": (122, 121, 122),
    "minecraft:mossy_stone_bricks": (115, 121, 105), "minecraft:cracked_stone_bricks": (118, 117, 118), "minecraft:smooth_stone": (159, 159, 159),
    "minecraft:andesite": (136, 136, 137), "minecraft:polished_andesite": (132, 135, 134), "minecraft:bricks": (150, 97, 83),
    "minecraft:moss_block": (89, 109, 45), "minecraft:deepslate_tiles": (54, 54, 56), "minecraft:deepslate_bricks": (70, 70, 72),
    "minecraft:cobbled_deepslate": (77, 77, 80), "minecraft:stripped_cherry_log": (215, 145, 150), "minecraft:hay_block": ((166, 139, 12), (148, 116, 18)),
    "minecraft:barrel": ((134, 100, 58), (106, 80, 48)), "minecraft:crafting_table": ((120, 73, 42), (130, 104, 70)),
    "minecraft:chest": (160, 110, 45), "minecraft:cauldron": (73, 72, 74), "minecraft:water_cauldron": (73, 72, 74),
    "minecraft:composter": (110, 75, 40), "minecraft:smoker": (90, 85, 80), "minecraft:furnace": (110, 110, 110),
    "minecraft:loom": (142, 119, 91), "minecraft:bookshelf": (117, 94, 59), "minecraft:lectern": (173, 137, 83),
    "minecraft:cobweb": (228, 233, 234), "minecraft:dried_kelp_block": (50, 58, 38), "minecraft:target": (226, 170, 157),
    "minecraft:lantern": (215, 165, 85), "minecraft:soul_lantern": (90, 190, 205), "minecraft:campfire": (225, 140, 50),
    "minecraft:soul_campfire": (80, 200, 210), "minecraft:torch": (255, 210, 110), "minecraft:wall_torch": (255, 210, 110),
    "minecraft:soul_torch": (100, 220, 230), "minecraft:candle": (220, 210, 180), "minecraft:red_candle": (160, 40, 35),
    "minecraft:white_candle": (225, 225, 220), "minecraft:black_candle": (40, 35, 45), "minecraft:light_blue_candle": (60, 160, 210),
    "minecraft:chain": (60, 65, 75), "minecraft:iron_chain": (60, 65, 75), "minecraft:flowering_azalea": ((98, 126, 58), (90, 110, 50)), "minecraft:iron_bars": (110, 112, 112), "minecraft:lightning_rod": (200, 110, 80),
    "minecraft:decorated_pot": (140, 80, 60), "minecraft:flower_pot": (124, 68, 53),
    "minecraft:bell": (240, 200, 60), "minecraft:anvil": (70, 70, 70), "minecraft:grindstone": (140, 140, 140),
    "minecraft:lily_of_the_valley": (225, 235, 225), "minecraft:poppy": (190, 40, 30), "minecraft:dandelion": (240, 220, 40),
    "minecraft:azure_bluet": (200, 210, 230), "minecraft:white_tulip": (230, 240, 230), "minecraft:red_tulip": (200, 50, 40),
    "minecraft:pink_tulip": (230, 160, 200), "minecraft:orange_tulip": (230, 120, 40), "minecraft:cornflower": (70, 100, 220),
    "minecraft:allium": (180, 110, 220), "minecraft:oxeye_daisy": (230, 230, 210), "minecraft:blue_orchid": (40, 160, 220),
    "minecraft:lilac": (200, 150, 200), "minecraft:peony": (230, 170, 210), "minecraft:rose_bush": (180, 40, 40),
    "minecraft:short_grass": (100, 150, 60), "minecraft:tall_grass": (100, 150, 60), "minecraft:fern": (90, 140, 60),
    "minecraft:large_fern": (90, 140, 60), "minecraft:dead_bush": (120, 90, 50), "minecraft:sweet_berry_bush": (60, 100, 50),
    "minecraft:wheat": (200, 180, 80), "minecraft:carrots": (80, 150, 50), "minecraft:potatoes": (80, 150, 50),
    "minecraft:beetroots": (90, 140, 60), "minecraft:pumpkin": (198, 118, 24), "minecraft:carved_pumpkin": (198, 118, 24),
    "minecraft:melon": (111, 145, 30), "minecraft:pink_petals": (247, 180, 214), "minecraft:cherry_sapling": (230, 170, 200),
    "minecraft:spruce_sapling": (50, 80, 50), "minecraft:lily_pad": (40, 120, 40), "minecraft:moss_carpet": (89, 109, 45),
    "minecraft:vine": (60, 110, 40), "minecraft:glow_lichen": (110, 130, 110), "minecraft:hanging_roots": (160, 115, 90),
    "minecraft:seagrass": (40, 120, 60), "minecraft:kelp": (60, 120, 40), "minecraft:sea_pickle": (100, 120, 50),
    "minecraft:white_bed": (220, 220, 220), "minecraft:light_blue_bed": (58, 175, 217), "minecraft:blue_bed": (53, 57, 157),
    "minecraft:red_bed": (160, 39, 34), "minecraft:brown_bed": (114, 71, 40),
    "minecraft:white_banner": (233, 236, 236), "minecraft:light_blue_banner": (58, 175, 217), "minecraft:blue_banner": (53, 57, 157),
    "minecraft:red_banner": (160, 39, 34), "minecraft:white_wall_banner": (233, 236, 236), "minecraft:blue_wall_banner": (53, 57, 157),
    "minecraft:light_blue_wall_banner": (58, 175, 217), "minecraft:red_wall_banner": (160, 39, 34),
    "minecraft:ladder": (130, 100, 60), "minecraft:scaffolding": (180, 150, 80), "minecraft:lever": (120, 110, 100),
    "minecraft:armor_stand": (150, 120, 80), "minecraft:brewing_stand": (120, 110, 90), "minecraft:skeleton_skull": (200, 200, 190),
    "minecraft:tripwire_hook": (120, 110, 100), "minecraft:heavy_core": (80, 80, 90), "minecraft:respawn_anchor": (40, 20, 60),
    "minecraft:warped_planks": (43, 104, 99), "minecraft:warped_stem": ((57, 103, 103), (88, 44, 84)),
    "minecraft:stripped_warped_stem": (57, 150, 147), "minecraft:light_blue_terracotta": (113, 108, 137),
    "minecraft:cyan_terracotta": (86, 91, 91), "minecraft:blue_terracotta": (74, 59, 91), "minecraft:green_terracotta": (76, 83, 42),
    "minecraft:lime_terracotta": (103, 117, 53), "minecraft:smooth_sandstone": (223, 214, 170), "minecraft:cut_sandstone": (217, 206, 159),
    "minecraft:chiseled_sandstone": (216, 203, 155), "minecraft:polished_granite": (154, 106, 89), "minecraft:granite": (149, 103, 85),
    "minecraft:mud_bricks": (137, 103, 79), "minecraft:packed_mud": (142, 107, 80), "minecraft:stripped_birch_log": (196, 176, 118),
    "minecraft:stripped_dark_oak_log": (72, 56, 36), "minecraft:dark_oak_wood": (60, 46, 26), "minecraft:white_concrete": (207, 213, 214),
    "minecraft:green_wool": (84, 109, 27), "minecraft:lime_wool": (112, 185, 25), "minecraft:magenta_wool": (189, 68, 179),
    "minecraft:purple_wool": (121, 42, 172), "minecraft:pink_wool": (237, 141, 172),
    "minecraft:green_stained_glass": (102, 127, 51), "minecraft:lime_stained_glass": (127, 204, 25),
    "minecraft:emerald_block": (42, 203, 87), "minecraft:lapis_block": (31, 67, 140),
    "minecraft:polished_deepslate": (72, 72, 73), "minecraft:chiseled_deepslate": (54, 54, 55),
    "minecraft:chiseled_stone_bricks": (119, 118, 119),
    "minecraft:flowering_azalea_leaves": (100, 128, 60), "minecraft:azalea_leaves": (90, 115, 44), "minecraft:birch_leaves": (128, 167, 85),
    "minecraft:suspicious_sand": (219, 207, 163), "minecraft:clay": (160, 166, 179),
    "minecraft:iron_block": (220, 220, 220), "minecraft:blast_furnace": (100, 100, 100), "minecraft:red_concrete": (142, 32, 32),
    "minecraft:black_concrete": (8, 10, 15), "minecraft:gray_concrete": (54, 57, 61), "minecraft:netherite_block": (66, 61, 63),
    "minecraft:tinted_glass": (44, 38, 46), "minecraft:waxed_oxidized_cut_copper": (79, 153, 126), "minecraft:oxidized_copper": (82, 162, 132),
    "minecraft:redstone_lamp": (180, 100, 60), "minecraft:jack_o_lantern": (210, 130, 30), "minecraft:ochre_froglight": (245, 230, 160),
    "minecraft:pearlescent_froglight": (240, 225, 230), "minecraft:verdant_froglight": (220, 240, 200),
    "minecraft:green_candle": (80, 110, 30), "minecraft:lime_candle": (110, 180, 30), "minecraft:yellow_candle": (230, 190, 40),
    "minecraft:orange_candle": (230, 120, 30), "minecraft:blue_candle": (50, 60, 160),
    "minecraft:oak_boat": (162, 130, 78), "minecraft:spruce_boat": (114, 84, 48),
    # this mod
    "avatarbending:spirit_oasis_stone": (213, 224, 234), "avatarbending:spirit_oasis_grass": ((88, 180, 97), (171, 206, 189)),
    "avatarbending:spirit_water": (77, 146, 224), "avatarbending:spirit_grass": ((153, 229, 205), (145, 164, 184)),
    "avatarbending:spirit_stone": (151, 142, 181), "avatarbending:meditation_mat": (180, 70, 40),
    "avatarbending:spirit_log": (200, 194, 220), "avatarbending:spirit_leaves": (150, 232, 216),
    "avatarbending:spirit_bloom": (200, 248, 255), "avatarbending:spirit_vine": (110, 200, 180),
    "avatarbending:spirit_lantern": (220, 250, 255), "avatarbending:spirit_bricks": (130, 120, 160),
    "avatarbending:sun_lens": (250, 205, 70), "avatarbending:hamas_chest": (80, 50, 40),
    "avatarbending:sanctuary_stone": (196, 188, 174), "avatarbending:sanctuary_bricks": (186, 178, 163),
    "avatarbending:sanctuary_tiles": (204, 197, 184), "avatarbending:sanctuary_pillar": ((210, 203, 190), (190, 182, 168)),
    # the statue block shows its plinth; the invisible statue barriers stand in for the statue's body in previews
    "avatarbending:statue": (150, 150, 145), "avatarbending:statue_pedestal": (170, 165, 155),
    "avatarbending:statue_barrier": (165, 160, 152), "avatarbending:sanctuary_door": (95, 62, 34),
    "avatarbending:door_barrier": (120, 80, 45),
    # the way down to the oasis (decision 118)
    "avatarbending:moon_ice": (200, 232, 252), "avatarbending:oasis_seal": (150, 205, 240), "avatarbending:moon_dial": (60, 72, 110),
}

TRANSPARENT = {  # id: alpha
    "minecraft:glass": 0.3, "minecraft:white_stained_glass": 0.4, "minecraft:light_blue_stained_glass": 0.5,
    "minecraft:blue_stained_glass": 0.55, "minecraft:cyan_stained_glass": 0.5, "minecraft:red_stained_glass": 0.55,
    "minecraft:orange_stained_glass": 0.55, "minecraft:yellow_stained_glass": 0.5, "minecraft:black_stained_glass": 0.7,
    "minecraft:gray_stained_glass": 0.6, "minecraft:brown_stained_glass": 0.6,
    "minecraft:ice": 0.7, "minecraft:water": 0.55, "minecraft:lava": 0.95, "avatarbending:spirit_water": 0.6,
    "minecraft:cobweb": 0.35, "avatarbending:sun_lens": 0.6, "minecraft:iron_bars": 0.6,
    "minecraft:green_stained_glass": 0.55, "minecraft:lime_stained_glass": 0.5, "minecraft:tinted_glass": 0.75,
    "avatarbending:statue_barrier": 0.55, "avatarbending:door_barrier": 0.8,
    "avatarbending:moon_ice": 0.35, "avatarbending:oasis_seal": 0.75,
}

EMISSIVE = {"minecraft:sea_lantern", "minecraft:glowstone", "minecraft:shroomlight", "minecraft:lava", "minecraft:magma_block",
            "minecraft:lantern", "minecraft:soul_lantern", "minecraft:campfire", "minecraft:soul_campfire", "minecraft:torch",
            "minecraft:wall_torch", "minecraft:soul_torch", "minecraft:end_rod", "avatarbending:sun_lens", "minecraft:candle",
            "minecraft:red_candle", "minecraft:white_candle", "minecraft:light_blue_candle", "minecraft:black_candle"}

PLANTS = {"lily_of_the_valley", "poppy", "dandelion", "azure_bluet", "white_tulip", "red_tulip", "pink_tulip", "orange_tulip",
          "cornflower", "allium", "oxeye_daisy", "blue_orchid", "short_grass", "fern", "dead_bush", "sweet_berry_bush", "wheat",
          "carrots", "potatoes", "beetroots", "cherry_sapling", "spruce_sapling", "seagrass", "kelp", "sea_pickle", "hanging_roots",
          "lilac", "peony", "rose_bush", "tall_grass", "large_fern"}

ENTITY_COLORS = {"avatarbending:water_tribe_bender": (40, 90, 200), "avatarbending:hama": (120, 20, 60),
                 "avatarbending:iroh": (230, 120, 20), "avatarbending:spirit_fish": (255, 255, 255),
                 "avatarbending:air_nomad": (250, 170, 30), "avatarbending:kyoshi_warrior": (40, 150, 60),
                 "minecraft:spruce_boat": (114, 84, 48), "minecraft:oak_boat": (162, 130, 78)}
BOATS = {"minecraft:spruce_boat", "minecraft:oak_boat"}

FACINGS = ["north", "east", "south", "west"]
UNKNOWN: set[str] = set()


def split_state(state: str) -> tuple[str, dict]:
    if "[" not in state:
        return state, {}
    name, rest = state.split("[", 1)
    props = dict(kv.split("=") for kv in rest.rstrip("]").split(",") if kv)
    return name, props


def join_state(name: str, props: dict) -> str:
    return name if not props else name + "[" + ",".join(f"{k}={v}" for k, v in props.items()) + "]"


def rotate_state(state: str, r: int) -> str:
    """The block state turned r quarter turns clockwise (like the game's Rotation.CLOCKWISE_90 applied r times)."""
    r %= 4
    if r == 0 or "[" not in state:
        return state
    name, props = split_state(state)
    out = {}
    for k, v in props.items():
        if k == "facing" and v in FACINGS:
            v = FACINGS[(FACINGS.index(v) + r) % 4]
        elif k == "axis" and r % 2 == 1 and v in ("x", "z"):
            v = "z" if v == "x" else "x"
        elif k == "rotation":
            v = str((int(v) + 4 * r) % 16)
        elif k in FACINGS:
            k = FACINGS[(FACINGS.index(k) + r) % 4]
        out[k] = v
    return join_state(name, out)


def base_material(name: str) -> str | None:
    """The colour table entry for a block id: the id itself, or the block a stair/slab/wall/fence/pane is made of."""
    if name in COLORS:
        return name
    ns, path = name.split(":", 1)
    if path.endswith("_carpet"):
        return f"{ns}:{path[:-7]}_wool" if f"{ns}:{path[:-7]}_wool" in COLORS else ("minecraft:moss_block" if "moss" in path else None)
    if path.startswith("potted_"):
        return "minecraft:flower_pot"
    for suf in ("_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_pane", "_trapdoor", "_door", "_pressure_plate", "_button",
                "_wall_sign", "_sign", "_hanging_sign", "_wall_banner", "_banner", "_bed", "_candle"):
        if path.endswith(suf):
            stem = path[: -len(suf)]
            for cand in (stem, stem + "s", stem + "_block", stem + "_planks", stem.replace("_brick", "_bricks"),
                         stem.replace("_tile", "_tiles")):
                if f"{ns}:{cand}" in COLORS:
                    return f"{ns}:{cand}"
            if suf == "_candle":
                return "minecraft:candle"
            if suf in ("_bed", "_banner", "_wall_banner"):
                colour = stem[:-5] if stem.endswith("_wall") else stem
                if f"minecraft:{colour}_wool" in COLORS:
                    return f"minecraft:{colour}_wool"
    return None


class Look:
    """How one block state is drawn: colours, transparency, glow and shape (a list of boxes in the cell)."""

    def __init__(self, state: str):
        name, props = split_state(state)
        self.name = name
        mat = base_material(name)
        if mat is None:
            UNKNOWN.add(name)
            col = (255, 0, 255)
        else:
            col = COLORS[mat]
        if isinstance(col[0], tuple):
            self.top, self.side = col
        else:
            self.top = self.side = col
        self.alpha = TRANSPARENT.get(name, TRANSPARENT.get(mat, 1.0) if mat else 1.0)
        if name.endswith("_pane"):
            self.alpha = TRANSPARENT.get(mat, 0.5) if mat else 0.5
        self.emissive = name in EMISSIVE or (mat in EMISSIVE)
        self.kind = "full"
        self.boxes = None  # None: a full cube
        path = name.split(":", 1)[1]
        f = props.get("facing", "north")
        if path.endswith("_stairs"):
            top = props.get("half", "bottom") == "top"
            slab = (0, 1, 0.5, 1, 0, 1) if top else (0, 1, 0, 0.5, 0, 1)
            y0, y1 = (0, 0.5) if top else (0.5, 1)
            step = {"north": (0, 1, y0, y1, 0, 0.5), "south": (0, 1, y0, y1, 0.5, 1),
                    "east": (0.5, 1, y0, y1, 0, 1), "west": (0, 0.5, y0, y1, 0, 1)}[f]
            self.boxes = [slab, step]
        elif path.endswith("_slab"):
            t = props.get("type", "bottom")
            if t != "double":
                self.boxes = [(0, 1, 0.5, 1, 0, 1) if t == "top" else (0, 1, 0, 0.5, 0, 1)]
        elif path.endswith("_carpet") or path in ("pink_petals", "moss_carpet", "meditation_mat") or path.endswith("pressure_plate") \
                or path == "lily_pad":
            self.boxes = [(0, 1, 0, 0.07, 0, 1)]
        elif path == "snow":
            h = int(props.get("layers", "1")) / 8
            self.boxes = [(0, 1, 0, h, 0, 1)]
        elif path.endswith("_fence") or path.endswith("_wall") or path == "iron_bars" or path.endswith("_pane"):
            self.kind = "post"
            w = 0.25 if path.endswith("_wall") else (0.375 if path.endswith("_fence") else 0.44)
            arm = 0.37 if path.endswith("_wall") else (0.44 if path.endswith("_fence") else 0.47)
            top = 0.8 if path.endswith("_wall") else 1.0
            armh = (0, 0.8) if path.endswith("_wall") else ((0.38, 0.94) if path.endswith("_fence") else (0, 1))
            self.post = (w, 1 - w, 0, top, w, 1 - w)
            self.arms = {"north": (arm, 1 - arm, armh[0], armh[1], 0, w), "south": (arm, 1 - arm, armh[0], armh[1], 1 - w, 1),
                         "west": (0, w, armh[0], armh[1], arm, 1 - arm), "east": (1 - w, 1, armh[0], armh[1], arm, 1 - arm)}
        elif path in ("lantern", "soul_lantern"):
            self.boxes = [(0.31, 0.69, 0.06, 0.56, 0.31, 0.69)] if props.get("hanging") == "true" else [(0.31, 0.69, 0, 0.5, 0.31, 0.69)]
        elif path in ("campfire", "soul_campfire"):
            self.boxes = [(0, 1, 0, 0.2, 0, 1), (0.2, 0.8, 0.2, 0.6, 0.2, 0.8)]
        elif path in ("chest", "trapped_chest", "hamas_chest", "ender_chest"):
            self.boxes = [(0.06, 0.94, 0, 0.88, 0.06, 0.94)]
        elif path == "decorated_pot":
            self.boxes = [(0.06, 0.94, 0, 1, 0.06, 0.94)]
        elif path.endswith("candle"):
            n = int(props.get("candles", "1"))
            self.boxes = [(0.4, 0.6, 0, 0.4, 0.4, 0.6)] if n == 1 else [(0.25, 0.75, 0, 0.4, 0.25, 0.75)]
        elif path in PLANTS:
            self.boxes = [(0.25, 0.75, 0, 0.75, 0.25, 0.75)]
            self.alpha = 0.85
        elif path.startswith("potted_") or path == "flower_pot":
            self.boxes = [(0.31, 0.69, 0, 0.375, 0.31, 0.69), (0.38, 0.62, 0.375, 0.8, 0.38, 0.62)]
        elif path in ("torch", "soul_torch", "end_rod", "lightning_rod", "chain", "iron_chain"):
            self.boxes = [(0.44, 0.56, 0, 0.75 if "torch" in path else 1, 0.44, 0.56)]
        elif path in ("wall_torch", "soul_wall_torch"):
            self.boxes = [(0.44, 0.56, 0.2, 0.9, 0.44, 0.56)]
        elif path.endswith("_bed"):
            self.boxes = [(0, 1, 0, 0.56, 0, 1)]
        elif path.endswith("_trapdoor"):
            if props.get("open") == "true":
                self.boxes = [{"north": (0, 1, 0, 1, 0.81, 1), "south": (0, 1, 0, 1, 0, 0.19),
                               "east": (0, 0.19, 0, 1, 0, 1), "west": (0.81, 1, 0, 1, 0, 1)}[f]]
            else:
                self.boxes = [(0, 1, 0.81, 1, 0, 1) if props.get("half") == "top" else (0, 1, 0, 0.19, 0, 1)]
        elif path.endswith("_door") or path == "ladder" or path.endswith("wall_banner") or path.endswith("_wall_sign"):
            self.boxes = [{"north": (0, 1, 0, 1, 0.81, 1), "south": (0, 1, 0, 1, 0, 0.19),
                           "east": (0, 0.19, 0, 1, 0, 1), "west": (0.81, 1, 0, 1, 0, 1)}[f]]
            if path.endswith("_door"):
                self.boxes = [{"north": (0, 1, 0, 1, 0.81, 1), "south": (0, 1, 0, 1, 0, 0.19),
                               "east": (0, 0.19, 0, 1, 0, 1), "west": (0.81, 1, 0, 1, 0, 1)}[f]]
        elif path.endswith("_banner"):
            self.boxes = [(0.45, 0.55, 0, 1, 0.45, 0.55), (0.1, 0.9, 0.2, 1, 0.42, 0.58)]
        elif path in ("bell", "brewing_stand", "skeleton_skull", "lever", "tripwire_hook", "sea_pickle"):
            self.boxes = [(0.3, 0.7, 0, 0.6, 0.3, 0.7)]
        elif path == "water" and props.get("level", "0") not in ("0", "8"):
            self.boxes = [(0, 1, 0, 0.8, 0, 1)]
        if self.boxes is not None:
            self.kind = "boxes"
        self.opaque_full = self.kind == "full" and self.alpha >= 1.0


# ------------------------------------------------------------------------------------------------ voxel scenes

class Scene:
    """A dense grid of block-state indices (0 = air) plus entity markers."""

    def __init__(self, shape, origin=(0, 0, 0)):
        self.grid = np.zeros(shape, dtype=np.int32)
        self.states = ["minecraft:air"]
        self.index = {"minecraft:air": 0}
        self.origin = origin  # world coordinates of grid[0, 0, 0]
        self.entities: list[tuple[float, float, float, str]] = []

    def sid(self, state: str) -> int:
        if state == "minecraft:air" or state == "minecraft:cave_air" or state == "minecraft:structure_void":
            return 0
        i = self.index.get(state)
        if i is None:
            i = self.index[state] = len(self.states)
            self.states.append(state)
        return i


def template_scene(t: "gs.Template") -> Scene:
    sc = Scene(t.size)
    for (x, y, z), (state, _nbt) in t.blocks.items():
        sc.grid[x, y, z] = sc.sid(state)
    for (x, y, z), nbt in t.entities:
        sc.entities.append((x, y, z, nbt.get("id", "?")))
    return sc


def cut_scene(sc: Scene, cut_x=None, cut_y=None, cut_z=None, keep_x=None, keep_z=None):
    """Removes every block above the given coordinates (in scene grid coordinates + origin)."""
    ox, oy, oz = sc.origin
    g = sc.grid
    if cut_x is not None:
        g[max(0, cut_x - ox + 1):, :, :] = 0
    if cut_y is not None:
        g[:, max(0, cut_y - oy + 1):, :] = 0
    if cut_z is not None:
        g[:, :, max(0, cut_z - oz + 1):] = 0
    if keep_x is not None:
        g[: max(0, keep_x - ox), :, :] = 0
    if keep_z is not None:
        g[:, :, : max(0, keep_z - oz)] = 0
    sc.entities = [e for e in sc.entities if (cut_x is None or e[0] < cut_x + 1) and (cut_y is None or e[1] < cut_y + 1)
                   and (cut_z is None or e[2] < cut_z + 1)]


def rotate_scene(sc: Scene, r: int) -> Scene:
    """The scene turned r quarter turns clockwise (seen from above): (x, z) -> (D - 1 - z, x)."""
    r %= 4
    out = sc
    for _ in range(r):
        W, H, D = out.grid.shape
        n = Scene((D, H, W))
        n.states = [rotate_state(s, 1) for s in out.states]
        n.index = {s: i for i, s in enumerate(n.states)}
        n.grid = out.grid.transpose(2, 1, 0)[::-1].copy()
        n.entities = [(D - z, y, x, k) for (x, y, z, k) in out.entities]
        n.origin = out.origin
        out = n
    return out


# ------------------------------------------------------------------------------------------------ isometric renderer

class Iso:
    def __init__(self, k: int = 3):
        self.k = k
        self.h = max(2, round(2.35 * k))
        self.cache: dict = {}

    def proj(self, x, y, z):
        return 2 * self.k * (x - z), self.k * (x + z) - self.h * y

    def sprite(self, box):
        """Pixel offsets (dv, du) of the three visible faces (top, +x, +z) of a box in a cell, with an edge flag."""
        s = self.cache.get(box)
        if s is not None:
            return s
        x0, x1, y0, y1, z0, z1 = box
        k, h = self.k, self.h
        W, H = 4 * k + 8, 2 * k + h + 8
        ou, ov = 2 * k + 4, h + 4
        faces = {
            "top": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
            "px": [(x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1)],
            "pz": [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)],
        }
        out = {}
        for f, pts in faces.items():
            img = Image.new("L", (W, H), 0)
            d = ImageDraw.Draw(img)
            poly = [(self.proj(*p)[0] + ou - 0.5, self.proj(*p)[1] + ov - 0.5) for p in pts]
            d.polygon(poly, fill=255, outline=128)
            a = np.asarray(img)
            vv, uu = np.nonzero(a)
            edge = a[vv, uu] == 128
            out[f] = (vv - ov, uu - ou, edge)
        self.cache[box] = out
        return out


FULL = (0, 1, 0, 1, 0, 1)
SHADE = {"top": 1.0, "pz": 0.82, "px": 0.64}


def render(sc: Scene, k: int = 3, bg=((112, 150, 196), (178, 200, 222)), title: str | None = None) -> Image.Image:
    looks = [None] + [Look(s) for s in sc.states[1:]]
    g = sc.grid
    W, H, D = g.shape
    nl = len(looks)
    opaque = np.zeros(nl, dtype=bool)
    transp = np.zeros(nl, dtype=bool)
    boxes = np.zeros(nl, dtype=bool)
    fam = np.zeros(nl, dtype=np.int32)
    names = {}
    for i, lk in enumerate(looks[1:], 1):
        opaque[i] = lk.opaque_full
        transp[i] = lk.kind == "full" and not lk.opaque_full
        boxes[i] = lk.kind != "full"
        fam[i] = names.setdefault(lk.name, len(names) + 1)
    O = opaque[g]
    pad = np.zeros((W + 1, H + 1, D + 1), dtype=bool)
    pad[:W, :H, :D] = O
    famg = fam[g]
    fpad = np.zeros((W + 1, H + 1, D + 1), dtype=np.int32)
    fpad[:W, :H, :D] = famg
    # faces showing towards the camera (+y, +x, +z)
    nb_top, nb_px, nb_pz = pad[:W, 1:H + 1, :D], pad[1:W + 1, :H, :D], pad[:W, :H, 1:D + 1]
    solid = g > 0
    isT = transp[g]
    vis_top = solid & ~nb_top
    vis_px = solid & ~nb_px
    vis_pz = solid & ~nb_pz
    # see-through blocks: no faces between two blocks of the same kind
    vis_top &= ~(isT & (fpad[:W, 1:H + 1, :D] == famg))
    vis_px &= ~(isT & (fpad[1:W + 1, :H, :D] == famg))
    vis_pz &= ~(isT & (fpad[:W, :H, 1:D + 1] == famg))
    isB = boxes[g]
    anyvis = (vis_top | vis_px | vis_pz | isB) & solid
    xs, ys, zs = np.nonzero(anyvis)
    iso = Iso(k)
    # canvas
    corners = [iso.proj(x, y, z) for x in (0, W) for y in (0, H) for z in (0, D)]
    umin = min(c[0] for c in corners) - 10
    umax = max(c[0] for c in corners) + 10
    vmin = min(c[1] for c in corners) - 10 - (40 if title else 0)
    vmax = max(c[1] for c in corners) + 10
    IW, IH = umax - umin, vmax - vmin
    img = np.zeros((IH, IW, 3), dtype=np.float32)
    t = np.linspace(0, 1, IH)[:, None]
    for c in range(3):
        img[:, :, c] = (bg[0][c] * (1 - t) + bg[1][c] * t)
    # draw items: (level, x, y, z, state, box, faces)
    items = []
    for x, y, z in zip(xs.tolist(), ys.tolist(), zs.tolist()):
        s = int(g[x, y, z])
        lk = looks[s]
        d = x + y + z
        if lk.kind == "full":
            fb = (vis_top[x, y, z], vis_px[x, y, z], vis_pz[x, y, z])
            items.append((d * 16 + 6, x, y, z, s, FULL, fb))
        else:
            bl = list(lk.boxes) if lk.kind == "boxes" else [lk.post]
            if lk.kind == "post":
                for dirn, (dx, dz) in (("north", (0, -1)), ("south", (0, 1)), ("west", (-1, 0)), ("east", (1, 0))):
                    nx, nz = x + dx, z + dz
                    if 0 <= nx < W and 0 <= nz < D:
                        ns = int(g[nx, y, nz])
                        if ns and (opaque[ns] or looks[ns].kind == "post"):
                            bl.append(lk.arms[dirn])
            for b in bl:
                sub = int(round((b[0] + b[1] + b[2] + b[3] + b[4] + b[5]) * 2))
                items.append((d * 16 + sub, x, y, z, s, b, (True, True, True)))
    # colour tables (the entity markers get extra entries after the block states)
    topc = [np.zeros(3)] + [np.array(lk.top, dtype=np.float32) for lk in looks[1:]]
    sidec = [np.zeros(3)] + [np.array(lk.side, dtype=np.float32) for lk in looks[1:]]
    alph = [1.0] + [lk.alpha for lk in looks[1:]]
    emis = [False] + [lk.emissive for lk in looks[1:]]
    for (ex, ey, ez, kind) in sc.entities:
        col = ENTITY_COLORS.get(kind, (255, 60, 200))
        s = len(topc)
        topc.append(np.array(col, dtype=np.float32))
        sidec.append(np.array(col, dtype=np.float32))
        alph.append(1.0)
        emis.append(False)
        cx, cy, cz = math.floor(ex), math.floor(ey), math.floor(ez)
        fx, fz = ex - cx, ez - cz
        if kind == "avatarbending:spirit_fish":
            b = (max(0, fx - 0.35), min(1, fx + 0.35), max(0, ey - cy - 0.1), min(1, ey - cy + 0.25), max(0, fz - 0.2), min(1, fz + 0.2))
            items.append(((cx + cy + cz) * 16 + 15, cx, cy, cz, s, b, (True, True, True)))
            continue
        if kind in BOATS:  # a low hull, about a block long
            b = (0.0, 1.0, max(0.0, ey - cy), min(1.0, ey - cy + 0.45), 0.15, 0.85)
            items.append(((cx + cy + cz) * 16 + 15, cx, cy, cz, s, b, (True, True, True)))
            continue
        for part, (y0, y1) in enumerate(((ey - cy, 1.0), (0.0, ey - cy + 0.8))):
            if y1 <= y0:
                continue
            b = (max(0, fx - 0.3), min(1, fx + 0.3), y0, min(1, y1), max(0, fz - 0.3), min(1, fz + 0.3))
            items.append(((cx + cy + part + cz) * 16 + 15, cx, cy + part, cz, s, b, (True, True, True)))
    topc, sidec = np.array(topc), np.array(sidec)
    alph, emis = np.array(alph, dtype=np.float32), np.array(emis)
    items.sort(key=lambda it: it[0])
    ou, ov = -umin, -vmin
    i = 0
    n = len(items)
    while i < n:
        j = i
        lvl = items[i][0]
        while j < n and items[j][0] == lvl:
            j += 1
        groups: dict = {}
        for it in items[i:j]:
            groups.setdefault(it[5], []).append(it)
        for box, its in groups.items():
            sp = iso.sprite(box)
            X = np.array([it[1] for it in its])
            Yv = np.array([it[2] for it in its])
            Z = np.array([it[3] for it in its])
            S = np.array([it[4] for it in its])
            U = 2 * k * (X - Z) + ou
            V = k * (X + Z) - iso.h * Yv + ov
            jit = 1.0 + ((((X * 73856093) ^ (Yv * 19349663) ^ (Z * 83492791)) & 255) / 255.0 - 0.5) * 0.08
            for f, fi in (("pz", 2), ("px", 1), ("top", 0)):
                dv, du, edge = sp[f]
                if len(dv) == 0:
                    continue
                fm = np.array([it[6][fi] for it in its], dtype=bool)
                for want_opaque in (True, False):
                    m = fm & ((alph[S] >= 1.0) == want_opaque)
                    if not m.any():
                        continue
                    s_ = S[m]
                    base = topc[s_] if f == "top" else sidec[s_]
                    sh = np.where(emis[s_], 0.9 + 0.1 * SHADE[f], SHADE[f]) * jit[m]
                    C = base * sh[:, None]
                    P = len(dv)
                    vv = (V[m][:, None] + dv[None, :]).ravel()
                    uu = (U[m][:, None] + du[None, :]).ravel()
                    pix = np.repeat(C, P, axis=0)
                    ee = np.tile(edge, len(s_))
                    ef = np.repeat(np.where(emis[s_], 0.92, 0.8), P)
                    pix[ee] *= ef[ee][:, None]
                    ok = (vv >= 0) & (vv < IH) & (uu >= 0) & (uu < IW)
                    vv, uu, pix = vv[ok], uu[ok], pix[ok]
                    if want_opaque:
                        img[vv, uu] = pix
                    else:
                        a = np.repeat(alph[s_], P)[ok][:, None]
                        img[vv, uu] = img[vv, uu] * (1 - a) + pix * a
        i = j
    out = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
    if title:
        ImageDraw.Draw(out).text((8, 8), title, fill=(20, 20, 30))
    return out


def elevation(sc: Scene, side: str = "south", p: int = 8, title: str | None = None) -> Image.Image:
    """A flat orthographic view of one side (south = looking north at the south face), nearer blocks brighter."""
    looks = [None] + [Look(s) for s in sc.states[1:]]
    g = sc.grid
    r = {"south": 0, "west": 1, "north": 2, "east": 3}[side]
    if r:
        sc2 = rotate_scene(sc, r)
        g = sc2.grid
        looks = [None] + [Look(s) for s in sc2.states[1:]]
    W, H, D = g.shape
    img = np.zeros((H, W, 3), dtype=np.float32) + np.array([150, 180, 215], dtype=np.float32)
    nl = len(looks)
    cols = np.zeros((nl, 3), dtype=np.float32)
    alph = np.zeros(nl, dtype=np.float32)
    for i, lk in enumerate(looks[1:], 1):
        cols[i] = lk.side
        alph[i] = lk.alpha if lk.kind == "full" else (0.85 if lk.alpha >= 1 else lk.alpha)
    for z in range(D):
        sl = g[:, ::-1, z].T  # rows: y from the top
        m = sl > 0
        if not m.any():
            continue
        f = 0.55 + 0.45 * (z / max(1, D - 1))
        c = cols[sl] * f
        a = alph[sl][:, :, None]
        img = np.where(m[:, :, None], img * (1 - a) + c * a, img)
    big = np.repeat(np.repeat(img, p, axis=0), p, axis=1)
    big[::p, :, :] *= 0.85
    big[:, ::p, :] *= 0.85
    out = Image.fromarray(np.clip(big, 0, 255).astype(np.uint8))
    if title:
        ImageDraw.Draw(out).text((6, 6), title, fill=(20, 20, 30))
    return out


# ------------------------------------------------------------------------------------------------ parts placement

ROT = {"none": 0, "clockwise_90": 1, "180": 2, "counterclockwise_90": 3}


def rot_offset(dx, dz, r):
    r %= 4
    if r == 0:
        return dx, dz
    if r == 1:
        return -dz, dx
    if r == 2:
        return -dx, -dz
    return dz, -dx


TERRAIN = {  # structure: (surface block, soil, deep)
    "northern_water_tribe": ("minecraft:snow_block", "minecraft:dirt", "minecraft:stone"),
    "fire_temple": ("minecraft:red_sand", "minecraft:terracotta", "minecraft:orange_terracotta"),
    "hamas_village": ("minecraft:grass_block", "minecraft:dirt", "minecraft:stone"),
    "irohs_tea_camp": ("minecraft:grass_block", "minecraft:dirt", "minecraft:stone"),
    "air_temple": ("minecraft:grass_block", "minecraft:dirt", "minecraft:stone"),
    "kyoshi_island": ("minecraft:sand", "minecraft:sand", "minecraft:stone"),
    "fn_wreck": ("minecraft:sand", "minecraft:gravel", "minecraft:stone"),
}
OCEAN = {"kyoshi_island": 46, "fn_wreck": 50}  # structures previewed on a sea floor at about this height

# the Spirit Wilds' blocks (approximate colours; their textures are made elsewhere) and the structures' ground
_AB = "avatarbending:"
COLORS.update({_AB + k: v for k, v in {
    "spirit_turf": ((104, 176, 150), (112, 100, 122)), "spirit_loam": (104, 88, 108), "wild_stone": (112, 114, 128),
    "wild_stone_bricks": (120, 121, 134), "chiseled_wild_stone": (130, 130, 144), "ashen_stone": (74, 66, 66),
    "soul_ash": (96, 86, 80), "horn_stone": ((96, 58, 50), (70, 42, 40)), "spirit_sand": (226, 210, 168),
    "library_sandstone": (214, 190, 140), "library_bricks": (198, 170, 120), "library_carved": (186, 156, 106),
    "library_tiles": (52, 138, 132), "library_pillar": ((210, 186, 136), (196, 172, 122)), "library_gold": (236, 192, 66),
    "library_dark_wood": (54, 44, 40), "library_bookshelf": ((70, 54, 44), (96, 66, 50)), "library_lamp": (110, 236, 140),
    "koh_stone": (48, 45, 52), "koh_bark": ((64, 56, 52), (42, 36, 34)), "koh_roots": (58, 48, 42), "pale_moss": (168, 178, 160),
    "spirit_lily": (232, 240, 255), "ghost_grass": (188, 208, 220), "wisp_cap": (150, 232, 255), "soul_reed": (118, 150, 140),
    "library_chest": (176, 126, 52), "library_entrance": (255, 70, 200), "library_dome_entrance": (255, 70, 200),
    "library_guardian": (255, 255, 255), "koh_lair_center": (255, 40, 40)}.items()})
# decision 130: the element entrances' seals, glyphs and rune stones
COLORS.update({
    _AB + "fire_seal": (150, 52, 40), _AB + "water_seal": (176, 200, 228), _AB + "earth_seal": (84, 112, 80), _AB + "air_seal": (222, 196, 140),
    _AB + "fire_glyph": (255, 140, 60), _AB + "water_glyph": (110, 200, 255), _AB + "earth_glyph": (120, 230, 130),
    _AB + "air_glyph": (255, 228, 140), _AB + "passage_stone": (36, 34, 48),
    **{_AB + f"{el}_rune": (60, 52, 70) for el in ("fire", "water", "earth", "air")},
    "minecraft:waxed_oxidized_copper": (82, 162, 132)})
EMISSIVE |= {_AB + f"{el}_glyph" for el in ("fire", "water", "earth", "air")}
TRANSPARENT.update({_AB + "library_entrance": 0.45, _AB + "library_dome_entrance": 0.45, _AB + "library_guardian": 0.5,
                    _AB + "koh_lair_center": 0.6})
EMISSIVE |= {_AB + "library_lamp", _AB + "wisp_cap", "minecraft:ochre_froglight"}
PLANTS |= {"spirit_lily", "ghost_grass", "wisp_cap", "soul_reed"}
_WILDS = (_AB + "spirit_turf", _AB + "spirit_loam", _AB + "wild_stone")
TERRAIN.update({"wan_shi_tongs_library": _WILDS, "kohs_lair": _WILDS, "spirit_ruin_1": _WILDS, "spirit_ruin_2": _WILDS,
                "spirit_ruin_3": _WILDS})
TERRAIN.update({f"fog_horn_{i}": (_AB + "soul_ash", _AB + "ashen_stone", _AB + "ashen_stone") for i in range(1, 5)})
SEA_LEVEL = 63  # water up to y 62, like the game's sea level


def heightmap(W, D, relief, seed):
    rnd = np.random.default_rng(seed)
    x = np.arange(W)[:, None]
    z = np.arange(D)[None, :]
    h = np.zeros((W, D))
    for (sx, sz, amp) in ((1 / 14, 1 / 19, 1.0), (1 / 23, -1 / 11, 0.6), (1 / 9, 1 / 31, 0.35), (-1 / 37, 1 / 29, 0.9)):
        h += amp * np.sin(x * sx * 2 * math.pi / 3 + z * sz * 2 * math.pi / 3 + rnd.uniform(0, 6.3))
    h = h / np.abs(h).max()
    return np.round(64 + relief * h).astype(int)


class Placed:
    def __init__(self, part, tmpl, r, px, pz):
        self.part, self.t, self.r, self.px, self.pz = part, tmpl, r, px, pz
        sx, _, sz = tmpl.size
        self.cx, self.cz = sx // 2, sz // 2

    def world_xz(self, lx, lz):
        dx, dz = rot_offset(lx - self.cx, lz - self.cz, self.r)
        return self.px + dx, self.pz + dz

    def columns(self):
        """column (world x, z) -> list of (local y, state) for the template's blocks"""
        cols: dict = {}
        for (x, y, z), (state, _n) in self.t.blocks.items():
            cols.setdefault(self.world_xz(x, z), []).append((y, rotate_state(state, self.r)))
        return cols


def simulate(name: str, struct: dict, templates: dict, rotation: int = 0, relief: float = 4.0, seed: int = 1,
             log=print) -> Scene:
    """Places a parts structure on a synthetic hilly terrain (or a sea floor under water, for the structures in OCEAN)
    the way PartsStructure / PartPiece do it."""
    surf, soil, deep = TERRAIN.get(name, TERRAIN["hamas_village"])
    parts = struct["parts"]
    placed = []
    for p in parts:
        t = templates[p["template"].split(":", 1)[1]]
        r = (ROT[p.get("rotation", "none")] + rotation) % 4
        px, pz = rot_offset(p["x"], p["z"], rotation)
        placed.append(Placed(p, t, r, px, pz))
    # world extent
    xs, zs = [], []
    for pl in placed:
        sx, _, sz = pl.t.size
        for lx in (0, sx - 1):
            for lz in (0, sz - 1):
                wx, wz = pl.world_xz(lx, lz)
                xs.append(wx)
                zs.append(wz)
    m = 12
    x0, x1, z0, z1 = min(xs) - m, max(xs) + m, min(zs) - m, max(zs) + m
    W, D = x1 - x0 + 1, z1 - z0 + 1
    Hn = heightmap(W, D, relief, seed)
    if name in OCEAN:
        Hn = Hn - 64 + OCEAN[name]
    ymax_t = max(pl.t.size[1] for pl in placed)
    y0 = int(Hn.min()) - 16
    Y = max(int(Hn.max()), SEA_LEVEL) + ymax_t + 16 - y0
    sc = Scene((W, Y, D), origin=(x0, y0, z0))
    g = sc.grid
    s_surf, s_soil, s_deep = sc.sid(surf), sc.sid(soil), sc.sid(deep)
    s_water = sc.sid("minecraft:water")
    natural = {s_surf, s_soil, s_deep}
    for x in range(W):
        for z in range(D):
            h = Hn[x, z] - y0
            g[x, :h - 3, z] = s_deep
            g[x, max(0, h - 3):h, z] = s_soil
            g[x, h, z] = s_surf
            if name in OCEAN and h + 1 < SEA_LEVEL - y0:
                g[x, h + 1:SEA_LEVEL - y0, z] = s_water

    def top(gx, gz):  # grid y of the highest non-air block
        col = np.nonzero(g[gx, :, gz])[0]
        return int(col[-1]) if len(col) else 0

    def inside(wx, wz):
        return x0 <= wx <= x1 and z0 <= wz <= z1

    heights = []
    pads: dict = {}
    rigid = [pl for pl in placed if pl.part.get("mode", "building") != "ground"]
    ground_parts = [pl for pl in placed if pl.part.get("mode") == "ground"]
    for pl in rigid:
        mode = pl.part.get("mode", "building")
        gl = pl.part.get("ground", 0)
        cols = pl.columns()
        tname = pl.part["template"].split("/")[-1]
        # the median and spread of 9 samples over the bounding box (corners, edge middles, centre)
        bx = [c[0] for c in cols]
        bz = [c[1] for c in cols]
        sx_ = (min(bx), (min(bx) + max(bx)) // 2, max(bx))
        sz_ = (min(bz), (min(bz) + max(bz)) // 2, max(bz))
        samples = sorted(int(Hn[a - x0, b - z0]) for a in sx_ for b in sz_)
        h0, spread = samples[4], samples[8] - samples[0]
        if mode == "sea":  # the ground layer at sea level, the site has to be open sea
            h0 = SEA_LEVEL
            if Hn[(min(bx) + max(bx)) // 2 - x0, (min(bz) + max(bz)) // 2 - z0] > SEA_LEVEL - 5:
                log(f"  ! {name}: {tname} centre not in open sea (site skipped)")
        heights.append((tname, h0))
        if mode == "building":
            ms = pl.part.get("max_slope", 6)
            if spread > ms:
                log(f"  ! {name}: {tname} ground spread {spread} > max_slope {ms} (site skipped)")
            pad = [c for c, lst in cols.items() if any(y == gl and st != gs.AIR for y, st in lst)]
            for c in pad:
                if c in pads:
                    log(f"  ! {name}: pads of {tname} and {pads[c]} overlap at {c}")
                pads[c] = tname
            blend = pl.part.get("blend", 6)
            pa = np.array(pad)
            for wx in range(min(bx) - blend, max(bx) + blend + 1):
                for wz in range(min(bz) - blend, max(bz) + blend + 1):
                    if not inside(wx, wz):
                        continue
                    d = float(np.sqrt(((pa - (wx, wz)) ** 2).sum(axis=1)).min())
                    if d > blend:
                        continue
                    allowed = int(math.floor(d))
                    gx, gz = wx - x0, wz - z0
                    tp = top(gx, gz) + y0
                    target = max(h0 - allowed, min(h0 + allowed, tp))
                    if target > tp:
                        g[gx, tp - y0 + 1:target - y0, gz] = s_soil
                        g[gx, target - y0, gz] = s_surf
                    elif target < tp:
                        for yy in range(target - y0 + 1, tp - y0 + 1):
                            if g[gx, yy, gz] in natural:
                                g[gx, yy, gz] = 0
                        if g[gx, target - y0, gz] in natural:
                            g[gx, target - y0, gz] = s_surf
        for (wx, wz), lst in cols.items():
            gx, gz = wx - x0, wz - z0
            if not inside(wx, wz):
                continue
            for y, st in lst:
                yy = y - gl + h0 - y0
                if 0 <= yy < Y:
                    g[gx, yy, gz] = sc.sid(st)
        if mode in ("natural", "sea"):
            fill = sc.sid(pl.part.get("fill", "minecraft:stone"))
            for (wx, wz), lst in cols.items():
                if not inside(wx, wz):
                    continue
                nonair = [y for y, st in lst if st != gs.AIR]
                if not nonair:
                    continue
                gx, gz = wx - x0, wz - z0
                yy = min(nonair) - gl + h0 - y0 - 1
                n = 0
                while yy > 0 and n < 32 and g[gx, yy, gz] in (0, s_water):
                    g[gx, yy, gz] = fill
                    yy -= 1
                    n += 1
        for (ex, ey, ez), nbt in pl.t.entities:
            dx, dz = rot_offset(ex - pl.cx - 0.5, ez - pl.cz - 0.5, pl.r)
            sc.entities.append((pl.px + dx + 0.5 - x0, ey - gl + h0 - y0, pl.pz + dz + 0.5 - z0, nbt.get("id", "?")))
    for pl in ground_parts:  # every column on its own top block
        gl = pl.part.get("ground", 0)
        tname = pl.part["template"].split("/")[-1]
        for (wx, wz), lst in pl.columns().items():
            if not inside(wx, wz):
                continue
            gx, gz = wx - x0, wz - z0
            if (wx, wz) in pads and any(st != gs.AIR for _, st in lst):
                log(f"  ! {name}: ground part {tname} covers the pad of {pads[(wx, wz)]} at {(wx, wz)}")
            hc = top(gx, gz)
            while hc > 0 and Look(sc.states[g[gx, hc, gz]]).kind != "full" and sc.states[g[gx, hc, gz]].split("[")[0] not in (
                    "minecraft:water", "avatarbending:spirit_water"):
                hc -= 1
            for y, st in lst:
                yy = y - gl + hc
                if 0 <= yy < Y:
                    g[gx, yy, gz] = sc.sid(st)
    if heights:
        hs = [h for _, h in heights]
        ms = struct.get("max_slope", 12)
        msg = ", ".join(f"{t}={h}" for t, h in heights)
        log(f"  {name}: part ground heights {msg}; spread {max(hs) - min(hs)} (max_slope {ms})"
            + ("  ! site would be skipped" if max(hs) - min(hs) > ms else ""))
    return sc


def plan(sc: Scene, p: int = 4, title: str | None = None) -> Image.Image:
    """Top-down map: the colour of the highest block, lighter with height."""
    looks = [None] + [Look(s) for s in sc.states[1:]]
    g = sc.grid
    W, H, D = g.shape
    solid = g > 0
    ys = np.where(solid.any(axis=1), H - 1 - np.argmax(solid[:, ::-1, :], axis=1), 0)
    tops = np.take_along_axis(g, ys[:, None, :], axis=1)[:, 0, :]
    cols = np.zeros((len(looks), 3), dtype=np.float32)
    for i, lk in enumerate(looks[1:], 1):
        cols[i] = lk.top
    lo, hi = ys[tops > 0].min(), ys.max()
    f = 0.6 + 0.4 * (ys - lo) / max(1, hi - lo)
    img = cols[tops] * f[:, :, None]
    img = img.transpose(1, 0, 2)  # rows: z, columns: x
    big = np.repeat(np.repeat(img, p, axis=0), p, axis=1)
    out = Image.fromarray(np.clip(big, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(out)
    for (ex, ey, ez, kind) in sc.entities:
        col = ENTITY_COLORS.get(kind, (255, 60, 200))
        d.ellipse([ex * p - 3, ez * p - 3, ex * p + 3, ez * p + 3], fill=col, outline=(0, 0, 0))
    if title:
        d.text((6, 6), title, fill=(20, 20, 30))
    return out


# ------------------------------------------------------------------------------------------------ main

def save(img: Image.Image, path: Path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    print(f"  wrote {path}  ({img.size[0]}x{img.size[1]})")


def render_template(tname, t, out: Path, view="se", k=4, cut=None, suffix=""):
    sc = template_scene(t)
    if cut:
        cut_scene(sc, **cut)
    r = {"se": 0, "ne": 1, "nw": 2, "sw": 3}[view]
    sc = rotate_scene(sc, r)
    img = render(sc, k=k, title=f"{tname}  view {view}{suffix}")
    save(img, out / f"{tname.replace('/', '__')}__{view}{suffix.replace(' ', '_')}.png")
    return img


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("templates", nargs="*", help="template names like northern_water_tribe/palace")
    ap.add_argument("--structure", action="append", default=[], help="render a whole parts structure on hills")
    ap.add_argument("--view", default=None, help="se, ne, nw, sw (default: se and nw)")
    ap.add_argument("--scale", type=int, default=None)
    ap.add_argument("--cut-x", type=int)
    ap.add_argument("--cut-y", type=int)
    ap.add_argument("--cut-z", type=int)
    ap.add_argument("--keep-x", type=int)
    ap.add_argument("--keep-z", type=int)
    ap.add_argument("--elevation", default=None, help="south, north, east or west: a flat side view")
    ap.add_argument("--plan", action="store_true", help="also a top-down map of each structure")
    ap.add_argument("--rotation", type=int, default=0)
    ap.add_argument("--relief", type=float, default=4.0)
    ap.add_argument("--seed", type=int, default=1)
    ap.add_argument("--out", default=str(OUT))
    ap.add_argument("--suffix", default="")
    a = ap.parse_args()
    out = Path(a.out)
    templates, structures = gs.build()
    views = [a.view] if a.view else ["se", "nw"]
    cut = {k: v for k, v in (("cut_x", a.cut_x), ("cut_y", a.cut_y), ("cut_z", a.cut_z), ("keep_x", a.keep_x),
                             ("keep_z", a.keep_z)) if v is not None}
    if not a.templates and not a.structure:
        a.templates = sorted(templates)
        a.structure = sorted(structures)
    for tn in a.templates:
        t = templates[tn]
        if a.elevation:
            sc = template_scene(t)
            if cut:
                cut_scene(sc, **cut)
            save(elevation(sc, a.elevation, title=f"{tn} {a.elevation}"), out / f"{tn.replace('/', '__')}__elev_{a.elevation}{a.suffix}.png")
            continue
        k = a.scale or (4 if max(t.size) <= 60 else 3)
        sfx = a.suffix or ("" if not cut else " cut " + " ".join(f"{kk}={v}" for kk, v in cut.items()))
        for v in views:
            render_template(tn, t, out, view=v, k=k, cut=cut or None, suffix=sfx)
    for sn in a.structure:
        print(f"{sn} (rotation {a.rotation}, relief {a.relief}, seed {a.seed})")
        sc = simulate(sn, structures[sn], templates, rotation=a.rotation, relief=a.relief, seed=a.seed)
        if cut:
            cut_scene(sc, **cut)
        k = a.scale or 3
        if a.plan:
            save(plan(sc, title=f"{sn} plan, rotation {a.rotation}"), out / f"{sn}__plan_r{a.rotation}_s{a.seed}{a.suffix}.png")
        for v in views:
            r = {"se": 0, "ne": 1, "nw": 2, "sw": 3}[v]
            img = render(rotate_scene(sc, r), k=k, title=f"{sn} on hills, rotation {a.rotation}, view {v}")
            save(img, out / f"{sn}__hills_r{a.rotation}_s{a.seed}__{v}{a.suffix}.png")
    if UNKNOWN:
        print("unknown block ids (drawn magenta):", ", ".join(sorted(UNKNOWN)))


if __name__ == "__main__":
    main()
