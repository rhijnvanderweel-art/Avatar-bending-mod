#!/usr/bin/env python3
"""Writes the brewing recipes for the Potion of Peaceful (decision 128).

26.3 brews from data: data/<ns>/recipe/brewing/<container>_<input>_<reagent>.json, in the same shape as vanilla's
potion_awkward_blaze_powder.json. Every mix is written for the three containers (potion, splash, lingering), as
vanilla does.

  awkward + moss block            -> peaceful (3:00)
  peaceful + a flower or redstone -> long peaceful (8:00)

Run from the repository root: python3 tools/gen_brewing.py
"""
import json
import os

OUT = "src/main/resources/data/avatarbending/recipe/brewing"
CONTAINERS = ["potion", "splash_potion", "lingering_potion"]
FLOWERS = ["dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip",
           "pink_tulip", "oxeye_daisy", "cornflower", "lily_of_the_valley"]
MIXES = [("minecraft:awkward", "minecraft:moss_block", "avatarbending:peaceful")]
MIXES += [("avatarbending:peaceful", "minecraft:" + f, "avatarbending:long_peaceful") for f in FLOWERS]
MIXES += [("avatarbending:peaceful", "minecraft:redstone", "avatarbending:long_peaceful")]


def short(rid):
    return rid.split(":", 1)[1]


def main():
    os.makedirs(OUT, exist_ok=True)
    for name in os.listdir(OUT):
        if name.endswith(".json"):
            os.remove(os.path.join(OUT, name))
    n = 0
    for container in CONTAINERS:
        for src, reagent, dst in MIXES:
            recipe = {
                "type": "minecraft:brewing",
                "input": {"item": "minecraft:" + container, "potion_contents": {"potions": src}},
                "output": {"components": {"minecraft:potion_contents": {"potion": dst}}, "id": "minecraft:" + container},
                "reagent": {"item": reagent},
            }
            path = os.path.join(OUT, "%s_%s_%s.json" % (container, short(src), short(reagent)))
            with open(path, "w", encoding="utf-8") as f:
                json.dump(recipe, f, indent=2)
                f.write("\n")
            n += 1
    print("wrote %d brewing recipes" % n)


if __name__ == "__main__":
    main()
