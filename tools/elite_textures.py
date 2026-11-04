"""
Round 11 art for elite mode (decision 119; original placeholders):

- entity/white.png: plain white, drawn unlit over the bender and the target in the silhouette impact frames;
- block/arena_stone.png: the Fair Duel's platform, dark carved stone with a pale ring cut into every block, and its
  blockstate, block model and item model.

The elite moves' symbols are glyphs in ability_icons.py; their meshes come from tools/blender/build_shells.py.
Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import json
import random
from pathlib import Path

from PIL import Image

from pixelart import hexc, save

NS = "avatarbending"


def white() -> Image.Image:
    return Image.new("RGBA", (16, 16), (255, 255, 255, 255))


def arena_stone() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(1191)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), hexc(rnd.choices(["#4a4641", "#55504a", "#3f3b37", "#5e5952"], weights=(5, 4, 3, 1))[0]))
    for k in range(16):
        for t in (0, 15):
            img.putpixel((k, t), hexc("#2e2b28"))
            img.putpixel((t, k), hexc("#2e2b28"))
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if 4.6 < d <= 5.6:
                img.putpixel((x, y), hexc("#b8ad96"))
            elif 3.8 < d <= 4.6 and x + y < 15:
                img.putpixel((x, y), hexc("#2e2b28"))
    return img


def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def generate(tex: Path, register) -> None:
    path = tex / "entity/white.png"
    save(white(), path)
    register(path, "Effects", "16x16 plain white: the bender and target in silhouette impact frames")
    path = tex / "block/arena_stone.png"
    save(arena_stone(), path)
    register(path, "Blocks", "16x16 duel stone: the Fair Duel's platform, dark carved stone with a ring")
    assets = tex.parent
    write_json(assets / "models/block/arena_stone.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/arena_stone"}})
    write_json(assets / "blockstates/arena_stone.json", {"variants": {"": {"model": f"{NS}:block/arena_stone"}}})
    write_json(assets / "items/arena_stone.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/arena_stone"}})
