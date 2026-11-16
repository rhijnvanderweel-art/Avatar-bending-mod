"""
Round 10 art for the way down to the spirit oasis (decision 118; original placeholders):

- moon ice: the clear, pale blue ice of the window in the palace hall's floor (translucent, frost streaks);
- the moon seal: thick carved ice with a crescent moon and wave lines cut into it (translucent, mostly opaque);
- the moon dials: a disc of dark blue stone set in carved white stone, one texture per face of the moon (phase 0 new,
  1 waxing crescent, 2 first quarter, 3 waxing gibbous, 4 full, 5 waning gibbous, 6 last quarter, 7 waning crescent;
  waxing moons are lit on the right, as seen from the north), and the dial's carved sides;
- the blockstate, block model and item model files of the three blocks.

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import json
import math
import random
from pathlib import Path

from PIL import Image

from pixelart import hexc, save

NS = "avatarbending"
STONE = ["#e9eef5", "#dfe6ef", "#f3f6fa", "#d3dce8"]


def px(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), hexc(c) if isinstance(c, str) else c)


def rgba(h: str, a: int):
    r, g, b = hexc(h)[:3]
    return (r, g, b, a)


def moon_ice() -> Image.Image:
    """Clear ice: a pale blue wash, lighter frost streaks running diagonally, a few bright glints."""
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(1181)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), rgba(rnd.choice(["#cfe8fb", "#c4e1f8", "#d8eefc"]), 108 + rnd.randint(-6, 6)))
    for k in range(3):
        x0 = rnd.randint(-6, 12)
        for t in range(rnd.randint(5, 9)):
            px(img, (x0 + t) % 16, (k * 5 + t) % 16, rgba("#eef8ff", 150))
    for _ in range(4):
        px(img, rnd.randint(0, 15), rnd.randint(0, 15), rgba("#ffffff", 190))
    return img


def oasis_seal() -> Image.Image:
    """Carved ice: a crescent moon cut into it over two wave lines, a frosted rim."""
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(1182)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), rgba(rnd.choice(["#a9d4f2", "#9fcdee", "#b6dbf5"]), 205))
    for k in range(16):
        for t in (0, 15):
            px(img, k, t, rgba("#e4f3ff", 230))
            px(img, t, k, rgba("#e4f3ff", 230))
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 6.5
            outer = math.hypot(dx, dy) <= 4.6
            inner = math.hypot(dx - 1.8, dy + 0.9) <= 3.9
            if outer and not inner:
                px(img, x, y, rgba("#f6fbff", 245))
            elif outer and math.hypot(dx, dy) > 4.0:
                px(img, x, y, rgba("#7fb6e0", 220))
    for x in range(2, 14):
        y = 12 + (1 if (x // 2) % 2 else 0)
        px(img, x, y, rgba("#e8f5ff", 235))
        px(img, x, y + 1, rgba("#7fb6e0", 215))
    return img


def dial_frame(seed: int) -> Image.Image:
    img = Image.new("RGBA", (16, 16))
    rnd = random.Random(seed)
    for y in range(16):
        for x in range(16):
            px(img, x, y, rnd.choices(STONE, weights=(5, 4, 2, 1))[0])
    for k in range(16):
        for t in (0, 15):
            px(img, k, t, "#b3c1d4")
            px(img, t, k, "#b3c1d4")
        px(img, k, 1, "#fbfdff")
        px(img, 1, k, "#fbfdff")
    return img


def moon_dial(phase: int) -> Image.Image:
    """The dial's face: the moon in one of her eight phases, in a carved ring."""
    img = dial_frame(1183)
    rnd = random.Random(1184)
    theta = phase * math.pi / 4
    c, r = 7.5, 5.6
    for y in range(16):
        for x in range(16):
            u, v = (x - c) / r, (y - c) / r
            d = math.hypot(u, v)
            if d > 1.0:
                if d <= 1.0 + 1.1 / r:
                    px(img, x, y, "#8ea2bf")  # the carved ring round the disc
                continue
            edge = math.sqrt(max(0.0, 1 - v * v))
            # the terminator, nudged so the thin crescents still show a clear sliver at 16 pixels
            k = math.cos(theta) * 0.86
            lit = u > k * edge if theta <= math.pi else u < -k * edge
            if lit:
                col = rnd.choices(["#f4f1e2", "#ece8d4", "#fbf9ef", "#d9d4bd"], weights=(6, 3, 2, 1))[0]
            else:
                col = rnd.choices(["#25304a", "#2b3753", "#202a41"], weights=(5, 3, 2))[0]
            px(img, x, y, col)
    return img


def dial_side() -> Image.Image:
    img = dial_frame(1185)
    for x in range(3, 13):
        px(img, x, 7, "#c3cfdf")
        px(img, x, 8, "#fbfdff")
    return img


PHASE_NAMES = ["new moon", "waxing crescent", "first quarter", "waxing gibbous", "full moon", "waning gibbous", "last quarter",
               "waning crescent"]


def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def block_assets(assets: Path) -> None:
    write_json(assets / "models/block/moon_ice.json", {"parent": "minecraft:block/cube_all", "textures": {
        "all": {"force_translucent": True, "sprite": f"{NS}:block/moon_ice"}, "particle": f"{NS}:block/moon_ice"}})
    write_json(assets / "blockstates/moon_ice.json", {"variants": {"": {"model": f"{NS}:block/moon_ice"}}})
    write_json(assets / "models/block/oasis_seal.json", {"parent": "minecraft:block/cube_all", "textures": {
        "all": {"force_translucent": True, "sprite": f"{NS}:block/oasis_seal"}, "particle": f"{NS}:block/oasis_seal"}})
    write_json(assets / "models/block/oasis_seal_open.json", {"textures": {"particle": f"{NS}:block/oasis_seal"}})
    rot = {"north": 0, "east": 90, "south": 180, "west": 270}
    write_json(assets / "blockstates/oasis_seal.json", {"variants": {
        f"facing={f},key={k},open={o}": {"model": f"{NS}:block/oasis_seal" + ("_open" if o == "true" else "")}
        for f in rot for k in ("false", "true") for o in ("false", "true")}})
    for p in range(8):
        write_json(assets / f"models/block/moon_dial_{p}.json", {"parent": "minecraft:block/orientable", "textures": {
            "front": f"{NS}:block/moon_dial_{p}", "side": f"{NS}:block/moon_dial_side", "top": f"{NS}:block/moon_dial_side"}})
    variants = {}
    for f, r in rot.items():
        for p in range(8):
            v = {"model": f"{NS}:block/moon_dial_{p}"}
            if r:
                v["y"] = r
            variants[f"facing={f},phase={p}"] = v
    write_json(assets / "blockstates/moon_dial.json", {"variants": variants})
    items = {"moon_ice": f"{NS}:block/moon_ice", "oasis_seal": f"{NS}:block/oasis_seal", "moon_dial": f"{NS}:block/moon_dial_4"}
    for name, model in items.items():
        write_json(assets / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": model}})


def generate(tex: Path, register) -> None:
    for name, fn, desc in (("moon_ice", moon_ice, "moon ice: the clear window over the spirit oasis (translucent)"),
                           ("oasis_seal", oasis_seal, "moon seal: carved ice with a crescent moon (translucent)"),
                           ("moon_dial_side", dial_side, "moon dial, carved white stone side")):
        path = tex / f"block/{name}.png"
        save(fn(), path)
        register(path, "Blocks", f"16x16 {desc}")
    for p in range(8):
        path = tex / f"block/moon_dial_{p}.png"
        save(moon_dial(p), path)
        register(path, "Blocks", f"16x16 moon dial face: the {PHASE_NAMES[p]}")
    block_assets(tex.parent)
