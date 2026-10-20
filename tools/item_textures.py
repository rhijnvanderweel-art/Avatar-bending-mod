"""
Item art (all original pixel art, placeholders): the waterskin (empty and full), the wind staff's flat icon and the
texture of its 3D in-hand model, the three scrolls, and the waterskin as worn on the body (equipment layer).

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import math
from pathlib import Path

from PIL import Image

from pixelart import hexc, outline, save

LINE = "#21170f"


def px(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), hexc(c) if isinstance(c, str) else c)


def waterskin(full: bool) -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    leather, dark, light = "#8b5a2b", "#5e3a1a", "#b07a42"
    cx, cy = 8.0, 9.6
    rx, ry = (5.4, 5.6) if full else (4.6, 4.6)
    for y in range(16):
        for x in range(16):
            dx, dy = (x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry
            if not full and y > cy:
                dx /= 1.0 + 0.12 * (y - cy)  # an empty skin sags to the bottom
            if dx * dx + dy * dy <= 1:
                c = leather
                if dx < -0.35 and dy < -0.2:
                    c = light
                elif dx > 0.45 or dy > 0.6:
                    c = dark
                if not full and (x + y) % 5 == 0 and abs(dy) < 0.6:
                    c = dark  # wrinkles
                px(img, x, y, c)
    # stitching down the middle
    for y in range(int(cy - ry + 2), int(cy + ry - 1)):
        if y % 2 == 0:
            px(img, 8, y, "#d9b07a")
    # neck and cork
    for y in (2, 3, 4):
        for x in (7, 8):
            px(img, x, y, dark if y == 4 else leather)
    px(img, 7, 1, "#c9a26b")
    px(img, 8, 1, "#c9a26b")
    if full:
        px(img, 9, 3, "#5aa8ff")  # a drop at the neck
        px(img, 9, 4, "#2d6fd0")
        px(img, 5, 8, "#9fd2ff")  # glint of the water inside
    # strap loop
    for t in range(9):
        a = math.pi * (0.55 + t / 9 * 0.9)
        x = int(round(8 + math.cos(a) * 6.2))
        y = int(round(5 + math.sin(a) * -3.5))
        px(img, x, y, "#4a2e14")
    return outline(img, hexc(LINE))


def staff_icon() -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    wood, wood_dark, orange, orange_light, red = "#b8864e", "#7a522a", "#e8862a", "#f7b04a", "#b8322a"
    # the folded glider: a solid band along the top half of the pole (pole from bottom left to top right)
    for y in range(16):
        for x in range(16):
            along = (x - y + 13) / 2.0  # 0 at the bottom-left end, 13 at the top-right end
            perp = (x + y - 15) / 2.0
            if 6.0 <= along <= 12.0 and abs(perp) <= 1.6:
                c = orange_light if perp < 0 else orange
                if along >= 11.2:
                    c = red  # red tips
                px(img, x, y, c)
    # the pole on top
    for i in range(14):
        x, y = 1 + i, 14 - i
        px(img, x, y, wood if i % 3 else wood_dark)
    # the head
    px(img, 14, 1, wood_dark)
    px(img, 15, 1, wood_dark)
    px(img, 14, 0, wood_dark)
    px(img, 1, 14, wood_dark)
    return outline(img, hexc(LINE))


def staff_model_texture() -> Image.Image:
    """16x16 atlas for the 3D staff: wood (light / dark), orange and red cloth, dark wood for the knobs."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    for y in range(16):
        for x in range(16):
            if x < 2:
                c = "#b8864e" if (y + x) % 4 else "#a37440"
            elif x < 4:
                c = "#9c6c38" if (y + x) % 4 else "#8a5c2e"
            elif x < 8 and y < 8:
                c = "#e8862a" if (x + y) % 5 else "#d4741e"
            elif x < 8:
                c = "#f7b04a" if (x + y) % 5 else "#e8962e"
            elif x < 12 and y < 8:
                c = "#b8322a"
            elif x < 12:
                c = "#8e241e"
            else:
                c = "#5e3a1a" if (x + y) % 3 else "#4a2e14"
            img.putpixel((x, y), hexc(c))
    return img


SCROLL_SEALS = {
    "bloodbending": ("#8e1020", "#d4344f"),
    "firebending": ("#c84a10", "#ffb340"),
    "lightning": ("#1f5fd0", "#9fd8ff"),
}


def scroll(kind: str) -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    paper, paper_dark, rod = "#efe0b8", "#c9b37f", "#6b4423"
    seal, glow = SCROLL_SEALS[kind]
    # a rolled scroll lying diagonally: a thick band of paper with rods at both ends
    for y in range(16):
        for x in range(16):
            # distance from the diagonal line x + y = 15
            d = (x - y) / math.sqrt(2)
            along = (x + y - 15) / math.sqrt(2)
            if abs(along) <= 1.6 and -5.6 <= d <= 5.6:
                c = paper if along < 0.8 else paper_dark
                if abs(d) > 4.6:
                    c = paper_dark  # the rolled ends
                px(img, x, y, c)
    for (x, y) in ((2, 10), (3, 11), (4, 12), (10, 2), (11, 3), (12, 4)):
        px(img, x, y, rod)
    # the seal in the middle, coloured for the technique
    for (x, y) in ((7, 7), (8, 7), (7, 8), (8, 8), (6, 8), (9, 7)):
        px(img, x, y, seal)
    px(img, 7, 7, glow)
    if kind == "lightning":
        px(img, 9, 8, glow)
        px(img, 6, 7, glow)
    if kind == "firebending":
        px(img, 8, 6, glow)
    # a ribbon hanging from the seal
    px(img, 8, 9, seal)
    px(img, 8, 10, seal)
    px(img, 9, 11, seal)
    return outline(img, hexc(LINE))


def worn_waterskin() -> Image.Image:
    """64x32 humanoid armour layout: a leather strap from the right shoulder across the chest and the back to the
    left hip, and the bag hanging at the left hip."""
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    strap, strap_dark, bag, bag_dark, bag_light = "#5a3a1c", "#3e2810", "#8b5a2b", "#5e3a1a", "#b07a42"
    # body: front face (20,20)-(28,32), back face (32,20)-(40,32); diagonal strap on both
    for i in range(10):
        px(img, 20 + int(i * 0.8), 20 + i, strap)
        px(img, 21 + int(i * 0.8), 20 + i, strap_dark)
        px(img, 39 - int(i * 0.8), 20 + i, strap)
        px(img, 38 - int(i * 0.8), 20 + i, strap_dark)
    # shoulders (top face 20..28, 16..20)
    for x in (20, 21):
        for y in range(16, 20):
            px(img, x, y, strap)
    # the bag on the left side face (28,20)-(32,32), lower part, and wrapping onto the front/back edges
    for y in range(25, 32):
        for x in range(28, 32):
            c = bag if (x + y) % 4 else bag_dark
            if y == 25:
                c = bag_dark
            if x == 29 and y in (27, 28):
                c = bag_light
            px(img, x, y, c)
        px(img, 27, y, bag_dark)
        px(img, 32, y, bag_dark)
    px(img, 29, 24, "#c9a26b")  # the cork
    px(img, 30, 24, "#c9a26b")
    return img


def glider() -> Image.Image:
    """128x64 texture of the open glider (GliderVisuals): two cloth wings, red tips and the wooden staff."""
    img = Image.new("RGBA", (128, 64), (0, 0, 0, 0))
    for y in range(64):
        for x in range(128):
            if x < 64 and y < 30:
                c = "#e8862a" if (x // 4 + y) % 7 else "#cf6f1c"  # cloth with ribs
                if y % 16 in (12, 13) or x % 30 in (0, 29):
                    c = "#b8322a"  # a red band along the edge
                if (x // 3) % 5 == 0 and y % 16 < 12:
                    c = "#f7b04a"
            elif x < 32 and 32 <= y < 46:
                c = "#b8322a" if (x + y) % 5 else "#8e241e"
            elif 64 <= x < 124 and y < 30:
                c = "#b8864e" if (x + y) % 6 else "#9c6c38"
            else:
                continue
            img.putpixel((x, y), hexc(c))
    return img


def generate(tex: Path, register) -> None:
    for full in (False, True):
        path = tex / f"item/waterskin{'_full' if full else ''}.png"
        save(waterskin(full), path)
        register(path, "Items", f"Waterskin ({'full' if full else 'empty'}) icon")
    path = tex / "item/wind_staff.png"
    save(staff_icon(), path)
    register(path, "Items", "Wind staff flat icon (inventory, hotbar, ground)")
    path = tex / "item/wind_staff_model.png"
    save(staff_model_texture(), path)
    register(path, "Items", "Texture atlas of the wind staff's 3D in-hand model (models/item/wind_staff_in_hand.json)")
    for kind in SCROLL_SEALS:
        path = tex / f"item/{kind}_scroll.png"
        save(scroll(kind), path)
        register(path, "Items", f"{kind.capitalize()} scroll icon")
    path = tex / "entity/air/glider.png"
    save(glider(), path)
    register(path, "Items", "Open wind staff glider (128x64, GliderVisuals model)")
    path = tex / "entity/equipment/humanoid/waterskin.png"
    save(worn_waterskin(), path)
    register(path, "Items", "Waterskin worn in the chest slot (strap and bag, humanoid armour layout)")
