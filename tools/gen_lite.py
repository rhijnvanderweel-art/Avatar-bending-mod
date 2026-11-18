#!/usr/bin/env python3
"""The lite edition's data (decision 132): the jar without the Koizilla and the spirit wilds.

The lite jar is built from the same code with `./gradlew build -Plite`. This writes what that build needs:

  lite/excludes.txt          the resources it leaves out (paths under src/main/resources, globs allowed): the spirit
                             wilds' dimension, lands, growths and noises (all of tools/gen_spirit_wilds.py's output),
                             their structures (Wan Shi Tong's library, Koh's lair, the fog's horns, the spirit ruins)
                             and the four element entrances, the achievements of the wilds and the Koizilla, the
                             Potion of Peaceful's brewing, and the loot tables that are replaced;
  src/lite/resources/        what it adds: the edition marker (com.avatarbending.Edition looks for it) and the mod's
                             chest loot tables without the Potions of Spirit Passage and Peaceful.

Run it after tools/gen_structures.py, tools/gen_spirit_wilds.py and tools/gen_advancements.py (it reads their output).
"""
import json
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
DATA = RES / "data/avatarbending"
LITE = ROOT / "src/lite/resources"
EXCLUDES = ROOT / "lite/excludes.txt"

# the spirit wilds' structures and the element entrances (their structure sets as gen_structures.py names them)
STRUCTURES = ["wan_shi_tongs_library", "kohs_lair", "fog_horn_1", "fog_horn_2", "fog_horn_3", "fog_horn_4", "spirit_ruin_1",
              "spirit_ruin_2", "spirit_ruin_3", "fire_entrance", "water_entrance", "earth_entrance", "air_entrance"]
STRUCTURE_SETS = ["wan_shi_tongs_library", "kohs_lair", "fog_horns", "spirit_ruins", "fire_entrance", "water_entrance",
                  "earth_entrance", "air_entrance"]
# the achievements of the wilds, the entrances and the Koizilla (tools/gen_advancements.py); Tui and La's stay
ACHIEVEMENTS = ["the_way_below", "into_the_wilds", "lost_in_the_fog", "peace_of_mind", "spirit_hunter", "he_who_knows",
                "you_can_look", "a_ride_home", "face_to_face", "faceless", "a_face_like_stone", "the_face_stealer_falls",
                "push_and_pull", "koizilla"]
# the potions that belong to the wilds
POTIONS = {"avatarbending:peaceful", "avatarbending:long_peaceful", "avatarbending:spirit_passage"}


def wilds_files() -> list[str]:
    """Everything tools/gen_spirit_wilds.py writes, as resource paths."""
    out = ["data/avatarbending/dimension/spirit_wilds.json", "data/avatarbending/dimension_type/spirit_wilds.json",
           "data/avatarbending/worldgen/noise_settings/spirit_wilds.json", "data/avatarbending/worldgen/material_rule/spirit_wilds.json",
           "data/avatarbending/worldgen/noise/spirit_wilds_*.json", "data/avatarbending/worldgen/feature/**",
           "data/avatarbending/worldgen/placed_feature/**"]
    import sys
    sys.path.insert(0, str(ROOT / "tools"))
    import gen_spirit_wilds as g
    out += [f"data/avatarbending/worldgen/biome/{b}.json" for b in g.BIOMES]
    # nothing else may live in the folders left out whole
    for folder in ("feature", "placed_feature"):
        mine = {f"{n}.json" for n in (g.FEATURES if folder == "feature" else g.PLACED)}
        stray = [f.name for f in (DATA / "worldgen" / folder).glob("*.json") if f.name not in mine]
        if stray:
            raise SystemExit(f"worldgen/{folder} holds files that are not the spirit wilds': {stray}")
    return out


def strip_potions(node):
    """A loot table without the entries that give one of POTIONS."""
    if isinstance(node, dict):
        if node.get("type") == "minecraft:item" and any(f.get("function") == "minecraft:set_potion" and f.get("id") in POTIONS
                                                        for f in node.get("functions", [])):
            return None
        out = {}
        for k, v in node.items():
            v2 = strip_potions(v)
            if v2 is not None:
                out[k] = v2
        return out
    if isinstance(node, list):
        return [x for x in (strip_potions(v) for v in node) if x is not None]
    return node


def main():
    excludes = wilds_files()
    for name in STRUCTURES:
        excludes += [f"data/avatarbending/worldgen/structure/{name}.json", f"data/avatarbending/structure/{name}/**"]
    for name in STRUCTURE_SETS:
        excludes += [f"data/avatarbending/worldgen/structure_set/{name}.json", f"data/avatarbending/tags/worldgen/biome/has_structure/{name}.json"]
    excludes += [f"data/avatarbending/advancement/bending/{a}.json" for a in ACHIEVEMENTS]
    excludes += ["data/avatarbending/recipe/brewing/*peaceful*.json", "data/avatarbending/recipe/brewing/*awkward_moss_block*.json"]
    # the chest loot tables that hand out the wilds' potions: replaced by ones without them
    if LITE.exists():
        shutil.rmtree(LITE)
    LITE.mkdir(parents=True)
    (LITE / "avatarbending_lite.marker").write_text("The lite edition: no Koizilla, no spirit wilds (decision 132).\n")
    replaced = 0
    for f in sorted((DATA / "loot_table").rglob("*.json")):
        text = f.read_text()
        if not any(p in text for p in POTIONS):
            continue
        rel = f.relative_to(RES).as_posix()
        excludes.append(rel)
        out = LITE / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(strip_potions(json.loads(text)), indent=2) + "\n")
        replaced += 1
    # every pattern must match something (a renamed file would otherwise slip into the lite jar unnoticed)
    for pattern in excludes:
        if not list(RES.glob(pattern)):
            raise SystemExit(f"lite: {pattern} matches nothing under src/main/resources")
    EXCLUDES.parent.mkdir(parents=True, exist_ok=True)
    EXCLUDES.write_text("# Written by tools/gen_lite.py (decision 132): resources the lite jar (-Plite) leaves out.\n"
                        + "\n".join(excludes) + "\n")
    print(f"lite: {len(excludes)} patterns left out, {replaced} loot tables replaced")


if __name__ == "__main__":
    main()
