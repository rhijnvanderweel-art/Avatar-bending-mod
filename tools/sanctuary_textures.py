"""
Round 8 art for the air temple sanctuary and the spirits of past Avatars (decision 115; original placeholders):

- block textures: sanctuary stone, bricks, floor tiles and pillar (pale warm stone), the statue pedestal with a bronze
  plaque on its front;
- the blockstate, block model and item model files of the sanctuary blocks (the statue, its invisible body, the door
  hinge and the doorway barrier draw nothing as blocks: their models only name a particle texture);
- the see-through, glowing skins of the spirits of Roku and Kyoshi (made from their skins in entity/npc/), and their
  32x32 portraits for the spirit dialogue;
- the benders' blessing necklace (item, and as worn on an NPC) and the Fire Nation revenge potion.

Called from tools/gen_textures.py (generate(TEX, register)); needs the NPC skins to exist (npc_skins runs first).
"""
from __future__ import annotations

import json
import random
from pathlib import Path

from PIL import Image

from pixelart import hexc, save

STONE = ["#d9cfbd", "#cfc4b0", "#e3dac9", "#c4b8a2"]


def px(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), hexc(c) if isinstance(c, str) else c)


def noise(img, colors, seed, weights=(5, 4, 2, 1)):
    rnd = random.Random(seed)
    for y in range(img.height):
        for x in range(img.width):
            px(img, x, y, rnd.choices(colors, weights=weights)[0])


def sanctuary_stone() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    noise(img, STONE, 1151)
    rnd = random.Random(1152)
    for _ in range(3):  # faint darker flecks
        px(img, rnd.randint(0, 15), rnd.randint(0, 15), "#b3a68f")
    return img


def sanctuary_bricks() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    noise(img, STONE, 1153)
    for y in range(16):
        for x in range(16):
            row = y // 4
            off = 0 if row % 2 == 0 else 4
            if y % 4 == 3 or (x + off) % 8 == 7:
                px(img, x, y, "#a89a82")  # mortar
            elif y % 4 == 0:
                px(img, x, y, "#ebe3d3")  # lit top edge of each brick
    return img


def sanctuary_tiles() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    noise(img, ["#e6ddcc", "#ded4c1", "#eee7d9", "#d4c9b4"], 1154)
    for k in range(16):
        px(img, k, 0, "#b8ab93")
        px(img, 0, k, "#b8ab93")
        px(img, k, 8, "#c6baa3")
        px(img, 8, k, "#c6baa3")
    # a small carved swirl in the corner of each tile (wind)
    for ox, oy in ((0, 0), (8, 0), (0, 8), (8, 8)):
        for x, y in ((3, 3), (4, 3), (5, 4), (5, 5), (4, 6), (3, 5)):
            px(img, ox + x, oy + y, "#bcae95")
    return img


def pillar_side() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    noise(img, STONE, 1155)
    for y in range(16):
        for x in (2, 6, 9, 13):  # flutes
            px(img, x, y, "#b9ac95")
        for x in (3, 10):
            px(img, x, y, "#ebe3d3")
    for x in range(16):
        px(img, x, 0, "#a89a82")
        px(img, x, 15, "#a89a82")
    return img


def pillar_top() -> Image.Image:
    img = sanctuary_stone()
    for x in range(16):
        for y in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if 6.2 < d < 7.2:
                px(img, x, y, "#a89a82")
            elif 3.0 < d < 3.8:
                px(img, x, y, "#bcae95")
    return img


def pedestal_side() -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    noise(img, STONE, 1156)
    for k in range(16):  # carved border
        for t in (0, 15):
            px(img, k, t, "#a89a82")
            px(img, t, k, "#a89a82")
        px(img, k, 1, "#ebe3d3")
        px(img, 1, k, "#ebe3d3")
    return img


def pedestal_front() -> Image.Image:
    """The bronze plaque, with rows of engraved script."""
    img = pedestal_side()
    for y in range(4, 13):
        for x in range(3, 13):
            px(img, x, y, "#b07a3a")
    for x in range(3, 13):
        px(img, x, 4, "#d9a45a")
        px(img, x, 12, "#7a4f22")
    for y in range(4, 13):
        px(img, 3, y, "#d9a45a")
        px(img, 12, y, "#7a4f22")
    rnd = random.Random(1157)
    for y in (6, 8, 10):
        x = 5
        while x < 11:
            n = rnd.randint(1, 3)
            for k in range(n):
                if x + k < 11:
                    px(img, x + k, y, "#6b4319")
            x += n + 1
    return img


BLOCK_TEXTURES = {
    "sanctuary_stone": (sanctuary_stone, "sanctuary stone (indestructible pale stone)"),
    "sanctuary_bricks": (sanctuary_bricks, "sanctuary bricks"),
    "sanctuary_tiles": (sanctuary_tiles, "sanctuary floor tiles with carved wind swirls"),
    "sanctuary_pillar_side": (pillar_side, "fluted sanctuary pillar, side"),
    "sanctuary_pillar_top": (pillar_top, "sanctuary pillar, top"),
    "statue_pedestal_side": (pedestal_side, "statue pedestal, carved side"),
    "statue_pedestal_front": (pedestal_front, "statue pedestal front with its bronze plaque"),
}


def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def block_assets(assets: Path) -> None:
    """Blockstates, block models and item models of the sanctuary blocks."""
    ns = "avatarbending"
    for name in ("sanctuary_stone", "sanctuary_bricks", "sanctuary_tiles"):
        write_json(assets / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ns}:block/{name}"}})
        write_json(assets / f"blockstates/{name}.json", {"variants": {"": {"model": f"{ns}:block/{name}"}}})
    write_json(assets / "models/block/sanctuary_pillar.json", {"parent": "minecraft:block/cube_column", "textures": {
        "end": f"{ns}:block/sanctuary_pillar_top", "side": f"{ns}:block/sanctuary_pillar_side"}})
    write_json(assets / "models/block/sanctuary_pillar_horizontal.json", {"parent": "minecraft:block/cube_column_horizontal", "textures": {
        "end": f"{ns}:block/sanctuary_pillar_top", "side": f"{ns}:block/sanctuary_pillar_side"}})
    write_json(assets / "blockstates/sanctuary_pillar.json", {"variants": {
        "axis=y": {"model": f"{ns}:block/sanctuary_pillar"},
        "axis=z": {"model": f"{ns}:block/sanctuary_pillar_horizontal", "x": 90},
        "axis=x": {"model": f"{ns}:block/sanctuary_pillar_horizontal", "x": 90, "y": 90}}})
    # the pedestal: plaque on the north face of the model, turned to face the block's facing
    write_json(assets / "models/block/statue_pedestal.json", {"parent": "minecraft:block/orientable", "textures": {
        "front": f"{ns}:block/statue_pedestal_front", "side": f"{ns}:block/statue_pedestal_side", "top": f"{ns}:block/sanctuary_tiles"}})
    rot = {"north": 0, "east": 90, "south": 180, "west": 270}
    write_json(assets / "blockstates/statue_pedestal.json", {"variants": {
        f"facing={f}": ({"model": f"{ns}:block/statue_pedestal", "y": r} if r else {"model": f"{ns}:block/statue_pedestal"}) for f, r in rot.items()}})
    # blocks that draw nothing themselves
    for name, particle in (("statue", "block/sanctuary_stone"), ("statue_barrier", "block/sanctuary_stone"),
                           ("sanctuary_door", "entity/sanctuary/door"), ("door_barrier", "entity/sanctuary/door")):
        write_json(assets / f"models/block/{name}.json", {"textures": {"particle": f"{ns}:{particle}"}})
    write_json(assets / "blockstates/statue.json", {"variants": {f"facing={f}": {"model": f"{ns}:block/statue"} for f in rot}})
    write_json(assets / "blockstates/statue_barrier.json", {"variants": {"": {"model": f"{ns}:block/statue_barrier"}}})
    write_json(assets / "blockstates/door_barrier.json", {"variants": {f"open={o}": {"model": f"{ns}:block/door_barrier"} for o in ("true", "false")}})
    write_json(assets / "blockstates/sanctuary_door.json", {"variants": {
        f"facing={f},open={o},side={s}": {"model": f"{ns}:block/sanctuary_door"} for f in rot for o in ("true", "false") for s in ("left", "right")}})
    # item models: the visible blocks show themselves; the invisible ones borrow a picture
    items = {"sanctuary_stone": f"{ns}:block/sanctuary_stone", "sanctuary_bricks": f"{ns}:block/sanctuary_bricks",
             "sanctuary_tiles": f"{ns}:block/sanctuary_tiles", "sanctuary_pillar": f"{ns}:block/sanctuary_pillar",
             "statue_pedestal": f"{ns}:block/statue_pedestal", "statue": f"{ns}:block/statue_pedestal",
             "statue_barrier": "minecraft:item/barrier", "door_barrier": "minecraft:item/barrier",
             "sanctuary_door": "minecraft:item/dark_oak_door"}
    for name, model in items.items():
        write_json(assets / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": model}})


def spirit_skin(skin: Image.Image, glow: tuple[int, int, int]) -> Image.Image:
    """A see-through, glowing copy of a skin: lighter, washed towards the spirit's colour, two thirds opaque."""
    out = Image.new("RGBA", skin.size, (0, 0, 0, 0))
    src = skin.convert("RGBA")
    for y in range(src.height):
        for x in range(src.width):
            r, g, b, a = src.getpixel((x, y))
            if a == 0:
                continue
            lum = (r * 3 + g * 6 + b) / 10
            k = 0.55
            nr = int(min(255, (r * (1 - k) + glow[0] * k) * 0.6 + lum * 0.55))
            ng = int(min(255, (g * (1 - k) + glow[1] * k) * 0.6 + lum * 0.55))
            nb = int(min(255, (b * (1 - k) + glow[2] * k) * 0.6 + lum * 0.55))
            out.putpixel((x, y), (nr, ng, nb, int(a * 0.68)))
    return out


def portrait(skin: Image.Image, glow: tuple[int, int, int]) -> Image.Image:
    """32x32: the face (and hat layer) three times as big, on a dusky disc ringed in the spirit's colour."""
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    for y in range(32):
        for x in range(32):
            d = ((x - 15.5) ** 2 + (y - 15.5) ** 2) ** 0.5
            if d <= 15.5:
                edge = d > 14.0
                c = glow if edge else (24 + int(d), 26 + int(d), 46 + int(d))
                img.putpixel((x, y), c + (255,))
    face = skin.crop((8, 8, 16, 16)).convert("RGBA")
    hat = skin.crop((40, 8, 48, 16)).convert("RGBA")
    face.alpha_composite(hat)
    big = face.resize((24, 24), Image.NEAREST)
    img.alpha_composite(big, (4, 5))
    return img


ELEMENTS = ["#cfe8ff", "#3f7fd6", "#e0532b", "#5d9a3a"]  # air, water, fire, earth


def blessing_item() -> Image.Image:
    """The benders' blessing: a golden chain looped round, with a round pendant of the four elements."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    gold, dark = "#e8b84a", "#9a6a1e"
    for k in range(13):  # the loop of chain, an open U
        x = 2 + k
        y = 2 + int(round(5.5 * (1 - ((k - 6) / 6.0) ** 2)))
        px(img, x, y, gold if k % 2 == 0 else dark)
    cx, cy = 8, 11
    for y in range(16):
        for x in range(16):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            if 2.6 < d <= 3.6:
                px(img, x, y, gold if (x + y) % 3 else dark)
            elif d <= 2.6:
                # the four elements in the pendant's quarters
                px(img, x, y, ELEMENTS[(0 if x < cx else 1) + (0 if y < cy else 2)])
    px(img, cx, cy, "#fff6d8")
    return img


def blessing_worn() -> Image.Image:
    """The necklace as worn on an NPC's chest (drawn over 8x8 model pixels): a chain from the shoulders to a pendant."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    gold, dark = "#e8b84a", "#9a6a1e"
    for k in range(9):
        y = k
        px(img, 1 + k * 6 // 9, y, gold if k % 2 == 0 else dark)
        px(img, 14 - k * 6 // 9, y, gold if k % 2 == 0 else dark)
    for y in range(9, 15):
        for x in range(5, 11):
            d = ((x - 7.5) ** 2 + (y - 11.5) ** 2) ** 0.5
            if 2.0 < d <= 3.0:
                px(img, x, y, gold)
            elif d <= 2.0:
                px(img, x, y, ELEMENTS[(0 if x < 8 else 1) + (0 if y < 12 else 2)])
    return img


def revenge_potion() -> Image.Image:
    """The Fire Nation revenge potion: a squat dark bottle of smouldering red with a flame emblem and a black stopper."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    glass, rim = "#8c8f9c", "#d7dae4"
    for y in range(6, 15):
        half = 3 if y < 8 else 5 if y < 13 else 4
        for x in range(8 - half, 8 + half):
            edge = x in (8 - half, 8 + half - 1) or y == 14
            if edge:
                px(img, x, y, glass)
            else:
                px(img, x, y, "#7a1010" if y > 9 else "#b3201a")
    for y in (3, 4, 5):  # neck
        px(img, 7, y, glass)
        px(img, 8, y, glass)
    for x in (6, 7, 8, 9):  # black stopper
        px(img, x, 2, "#1d1a1f")
    px(img, 6, 10, rim)  # glint
    px(img, 6, 11, rim)
    # the flame emblem
    for x, y in ((8, 9), (7, 10), (8, 10), (9, 10), (7, 11), (8, 11), (9, 11), (8, 12)):
        px(img, x, y, "#ffb02e" if y < 11 else "#ff6a1f")
    return img


def generate(tex: Path, register) -> None:
    for name, (fn, desc) in BLOCK_TEXTURES.items():
        path = tex / f"block/{name}.png"
        save(fn(), path)
        register(path, "Blocks", f"16x16 {desc}")
    block_assets(tex.parent)
    for who, glow in (("roku", (255, 170, 110)), ("kyoshi", (150, 235, 170))):
        skin = Image.open(tex / f"entity/npc/{who}_0.png")
        path = tex / f"entity/npc/{who}_spirit.png"
        save(spirit_skin(skin, glow), path)
        register(path, "NPC skins", f"Avatar {who.capitalize()}'s spirit: the skin washed pale and see-through (64x64, translucent)")
        path = tex / f"gui/sprites/spirit/portrait_{who}.png"
        save(portrait(skin, glow), path)
        register(path, "Screens", f"32x32 spirit dialogue portrait of Avatar {who.capitalize()}")
    path = tex / "item/benders_blessing.png"
    save(blessing_item(), path)
    register(path, "Items", "16x16 benders' blessing necklace: a golden chain with a pendant of the four elements")
    path = tex / "entity/npc/blessing.png"
    save(blessing_worn(), path)
    register(path, "NPC skins", "16x16 the benders' blessing as worn on an NPC's chest (transparent; drawn by BlessingLayer)")
    assets = tex.parent
    write_json(assets / "models/item/benders_blessing.json", {"parent": "minecraft:item/generated",
                                                              "textures": {"layer0": "avatarbending:item/benders_blessing"}})
    write_json(assets / "items/benders_blessing.json", {"model": {"type": "minecraft:model", "model": "avatarbending:item/benders_blessing"}})
    path = tex / "item/fire_nation_revenge_potion.png"
    save(revenge_potion(), path)
    register(path, "Items", "16x16 Fire Nation revenge potion: a dark bottle of smouldering red with a flame emblem")
    write_json(assets / "models/item/fire_nation_revenge_potion.json", {"parent": "minecraft:item/generated",
                                                                        "textures": {"layer0": "avatarbending:item/fire_nation_revenge_potion"}})
    write_json(assets / "items/fire_nation_revenge_potion.json", {"model": {"type": "minecraft:model",
                                                                            "model": "avatarbending:item/fire_nation_revenge_potion"}})
