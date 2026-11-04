"""
Round 11 art for elite mode (decision 119; original placeholders):

- entity/white.png: plain white, drawn unlit over the bender and the target in the silhouette impact frames;
- block/arena_stone.png: the Fair Duel's platform, the grey-brown rock of the earth moves (round 12, decision 120), and
  its blockstate, block model and item model.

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
    """The grey-brown rock of the earth moves' boulders and slabs (gen_textures' rock.png), as a seamless 16x16 block:
    the same colour formula with waves that repeat every 16 pixels, darker cracks and lighter chips. The duel platform
    is drawn of this block while it rises and sinks, so it is one material all the way (decision 120)."""
    import math
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(1191)
    q5, q6 = rnd.uniform(0, math.tau), rnd.uniform(0, math.tau)
    for y in range(16):
        for x in range(16):
            u, v = x / 16 * math.tau, y / 16 * math.tau
            n = 0.5 + 0.22 * math.sin(u + v + q5) + 0.16 * math.sin(2 * v - u + q6) + 0.1 * math.sin(3 * u + 2 * v)
            n += rnd.uniform(-0.07, 0.07)
            g = int(96 + 70 * n)
            img.putpixel((x, y), (g + 6, g, g - 10, 255))
    for _ in range(4):  # cracks
        x, y = rnd.uniform(0, 16), rnd.uniform(0, 16)
        ang = rnd.uniform(0, math.tau)
        for _ in range(rnd.randint(4, 8)):
            ang += rnd.uniform(-0.7, 0.7)
            x, y = (x + math.cos(ang)) % 16, (y + math.sin(ang)) % 16
            r, g, b, a = img.getpixel((int(x), int(y)))
            img.putpixel((int(x), int(y)), (int(r * 0.55), int(g * 0.55), int(b * 0.55), 255))
    for _ in range(8):  # chips
        x, y = rnd.randrange(16), rnd.randrange(16)
        r, g, b, a = img.getpixel((x, y))
        img.putpixel((x, y), (min(255, r + 40), min(255, g + 38), min(255, b + 30), 255))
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
    register(path, "Blocks", "16x16 duel stone: the Fair Duel's platform, the grey-brown rock of the earth moves")
    assets = tex.parent
    write_json(assets / "models/block/arena_stone.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/arena_stone"}})
    write_json(assets / "blockstates/arena_stone.json", {"variants": {"": {"model": f"{NS}:block/arena_stone"}}})
    write_json(assets / "items/arena_stone.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/arena_stone"}})
