"""HUD, screen and toast sprites (original stone-and-bronze pixel style).

Called from tools/gen_textures.py. Sprites go to textures/gui/sprites/... so the game puts them in the GUI atlas;
nine-slice sprites get a .png.mcmeta next to them. Sprites drawn in white/grey are tinted by the code with the
player's element color (selection frame, stamina fill, card glow, node ring).
"""
from __future__ import annotations

import json
from pathlib import Path
from typing import Callable

from PIL import Image

from pixelart import Canvas, hexc, outline, save

OUT = hexc("#0f0e13")
STONE_D = hexc("#24232b")
STONE = hexc("#34323d")
STONE_L = hexc("#4a4756")
STONE_HL = hexc("#5d5a6b")
BRONZE_D = hexc("#6b4a22")
BRONZE = hexc("#a8773a")
BRONZE_L = hexc("#d9a35a")
BRONZE_HL = hexc("#f0cc84")
WELL = hexc("#15141b")
WELL_SH = hexc("#0b0a0f")
WELL_HL = hexc("#2a2833")
SILVER_D = hexc("#4f4868")
SILVER = hexc("#8c7fb0")
SILVER_L = hexc("#c3b8e6")
CLEAR = (0, 0, 0, 0)


def blank(w: int, h: int, color=CLEAR) -> Image.Image:
    return Image.new("RGBA", (w, h), color)


def rect(img: Image.Image, x0: int, y0: int, x1: int, y1: int, color) -> None:
    """Fill [x0, x1) x [y0, y1)."""
    px = img.load()
    for y in range(max(0, y0), min(img.height, y1)):
        for x in range(max(0, x0), min(img.width, x1)):
            px[x, y] = color


def frame(img: Image.Image, x0: int, y0: int, x1: int, y1: int, color) -> None:
    """1px border of [x0, x1) x [y0, y1)."""
    rect(img, x0, y0, x1, y0 + 1, color)
    rect(img, x0, y1 - 1, x1, y1, color)
    rect(img, x0, y0, x0 + 1, y1, color)
    rect(img, x1 - 1, y0, x1, y1, color)


def well(img: Image.Image, x0: int, y0: int, size: int) -> None:
    """Inset slot well: dark inside, shadow top/left, light bottom/right."""
    rect(img, x0, y0, x0 + size, y0 + size, WELL)
    rect(img, x0, y0, x0 + size, y0 + 1, WELL_SH)
    rect(img, x0, y0, x0 + 1, y0 + size, WELL_SH)
    rect(img, x0, y0 + size - 1, x0 + size, y0 + size, WELL_HL)
    rect(img, x0 + size - 1, y0, x0 + size, y0 + size, WELL_HL)


def nine_slice(path: Path, w: int, h: int, border: int) -> None:
    meta = {"gui": {"scaling": {"type": "nine_slice", "width": w, "height": h, "border": border}}}
    path.with_suffix(".png.mcmeta").write_text(json.dumps(meta, indent=2) + "\n")


def stone_noise(img: Image.Image, x0: int, y0: int, x1: int, y1: int, base, alt) -> None:
    """Deterministic speckle so large stone areas do not look flat."""
    px = img.load()
    for y in range(y0, y1):
        for x in range(x0, x1):
            h = (x * 73856093 ^ y * 19349663) & 0xFF
            px[x, y] = alt if h < 22 else base


# ======================================================================================= HUD

def bar(cells: int, horizontal: bool, trim=(BRONZE_L, BRONZE, BRONZE_D)) -> Image.Image:
    """A row (or column) of 20px cells with 18px wells, 1px outline and a metal trim, like a hotbar."""
    long = 2 + cells * 20
    img = blank(long, 22)
    rect(img, 0, 0, long, 22, STONE)
    frame(img, 0, 0, long, 22, OUT)
    rect(img, 1, 1, long - 1, 2, trim[0])
    rect(img, 1, 20, long - 1, 21, trim[2])
    for i in range(cells):
        x = 1 + 20 * i
        well(img, x + 1, 2, 18)
        if i > 0:  # rivet on the separator between wells
            rect(img, x - 1, 10, x + 1, 12, trim[1])
            img.putpixel((x - 1, 10), trim[0])
    if not horizontal:
        img = img.transpose(Image.Transpose.TRANSPOSE)
    return img


def selection() -> Image.Image:
    """Corner brackets around a cell (white, tinted with the element color in code)."""
    img = blank(24, 24)
    white, shade = hexc("#ffffff"), hexc("#bdbdbd")
    for cx, cy, sx, sy in ((0, 0, 1, 1), (23, 0, -1, 1), (0, 23, 1, -1), (23, 23, -1, -1)):
        for k in range(7):
            for t in range(2):
                img.putpixel((cx + sx * k, cy + sy * t), white if t == 0 else shade)
                img.putpixel((cx + sx * t, cy + sy * k), white if t == 0 else shade)
    # faint line between the brackets
    faint = (255, 255, 255, 70)
    for k in range(7, 17):
        for x, y in ((k, 0), (k, 23), (0, k), (23, k)):
            img.putpixel((x, y), faint)
    return outline(img, OUT)


def glow_ring() -> Image.Image:
    """2px ring the size of a well, drawn over active (toggled) abilities with a pulsing alpha."""
    img = blank(18, 18)
    frame(img, 0, 0, 18, 18, hexc("#ffffff"))
    frame(img, 1, 1, 17, 17, (255, 255, 255, 140))
    return img


def stamina_background() -> Image.Image:
    img = blank(142, 7)
    rect(img, 0, 0, 142, 7, OUT)
    rect(img, 1, 1, 141, 6, hexc("#0d0c12"))
    rect(img, 1, 1, 141, 2, hexc("#08070b"))
    return img


def stamina_fill() -> Image.Image:
    rows = ["#ffffff", "#f2f2f2", "#dadada", "#bcbcbc", "#9a9a9a"]
    img = blank(140, 5)
    for y, c in enumerate(rows):
        rect(img, 0, y, 140, y + 1, hexc(c))
    return img


def stamina_overlay() -> Image.Image:
    """Segment ticks (10 segments) and a thin sheen, drawn over the fill."""
    img = blank(142, 7)
    for k in range(1, 10):
        x = 1 + 14 * k
        rect(img, x, 1, x + 1, 6, (8, 7, 11, 150))
    rect(img, 1, 1, 141, 2, (255, 255, 255, 36))
    # bronze end caps
    for x in (0, 141):
        rect(img, x, 1, x + 1, 6, BRONZE)
        img.putpixel((x, 1), BRONZE_L)
    return img


def stamina_tab() -> Image.Image:
    img = blank(20, 9)
    rect(img, 0, 0, 20, 9, OUT)
    rect(img, 1, 1, 19, 9, BRONZE)
    rect(img, 1, 1, 19, 2, BRONZE_L)
    rect(img, 2, 2, 18, 9, hexc("#1b1a21"))
    img.putpixel((0, 0), CLEAR)
    img.putpixel((19, 0), CLEAR)
    return img


def badge() -> Image.Image:
    """Round medallion behind the element symbol, left of the ability bar."""
    c = Canvas(22, 22)
    c.ellipse(0, 0, 22, 22, fill=BRONZE_D)
    c.ellipse(1, 1, 21, 21, fill=BRONZE)
    c.ellipse(2, 1.5, 20, 19.5, fill=BRONZE_L)
    c.ellipse(2.5, 2.5, 19.5, 19.5, fill=BRONZE)
    c.ellipse(3, 3, 19, 19, fill=WELL)
    return outline(c.reduce(), OUT)


def charge_frame() -> Image.Image:
    img = blank(18, 4)
    rect(img, 0, 0, 18, 4, OUT)
    rect(img, 1, 1, 17, 3, hexc("#0d0c12"))
    return img


# ======================================================================================= screens

def panel() -> Image.Image:
    """Main window: bronze frame with corner studs and a speckled stone center (nine-slice, border 6)."""
    img = blank(32, 32)
    stone_noise(img, 0, 0, 32, 32, STONE_D, hexc("#2a2932"))
    frame(img, 0, 0, 32, 32, OUT)
    frame(img, 1, 1, 31, 31, BRONZE_L)
    frame(img, 2, 2, 30, 30, BRONZE)
    frame(img, 3, 3, 29, 29, BRONZE_D)
    frame(img, 4, 4, 28, 28, OUT)
    rect(img, 1, 30, 31, 31, BRONZE_D)
    rect(img, 30, 1, 31, 31, BRONZE_D)
    for cx, cy in ((1, 1), (28, 1), (1, 28), (28, 28)):
        rect(img, cx, cy, cx + 3, cy + 3, BRONZE)
        img.putpixel((cx, cy), BRONZE_HL)
        img.putpixel((cx + 1, cy + 1), BRONZE_HL)
    return img


def inset() -> Image.Image:
    """Recessed area (lists, info panel); nine-slice, border 3."""
    img = blank(16, 16)
    rect(img, 0, 0, 16, 16, hexc("#18171e"))
    rect(img, 0, 0, 16, 1, WELL_SH)
    rect(img, 0, 0, 1, 16, WELL_SH)
    rect(img, 1, 1, 15, 2, hexc("#111016"))
    rect(img, 0, 15, 16, 16, STONE_L)
    rect(img, 15, 0, 16, 16, STONE_L)
    return img


def button(state: str) -> Image.Image:
    """40x20 button, nine-slice border 4. state: normal, hover, disabled, pressed."""
    body = {"normal": STONE_L, "hover": STONE_HL, "disabled": hexc("#2c2b33"), "pressed": STONE}[state]
    top = {"normal": STONE_HL, "hover": hexc("#77738a"), "disabled": hexc("#34333b"), "pressed": STONE_L}[state]
    trim = {"normal": BRONZE, "hover": BRONZE_HL, "disabled": hexc("#55504a"), "pressed": BRONZE_L}[state]
    img = blank(40, 20)
    rect(img, 0, 0, 40, 20, OUT)
    rect(img, 1, 1, 39, 19, trim)
    rect(img, 2, 2, 38, 18, body)
    rect(img, 2, 2, 38, 3, top)
    rect(img, 2, 17, 38, 18, hexc("#1d1c23") if state != "disabled" else hexc("#25242b"))
    rect(img, 37, 2, 38, 18, hexc("#2a2933") if state != "disabled" else hexc("#25242b"))
    for x, y in ((0, 0), (39, 0), (0, 19), (39, 19)):
        img.putpixel((x, y), CLEAR)
    return img


def tab(state: str) -> Image.Image:
    """32x22 tab, nine-slice border 5, open at the bottom so the selected one merges into the panel."""
    body = {"normal": STONE, "hover": STONE_L, "selected": STONE_D}[state]
    trim = {"normal": BRONZE_D, "hover": BRONZE, "selected": BRONZE_L}[state]
    img = blank(32, 22)
    rect(img, 0, 0, 32, 22, OUT)
    rect(img, 1, 1, 31, 22, trim)
    rect(img, 2, 2, 30, 22, body)
    rect(img, 2, 2, 30, 3, STONE_HL if state != "selected" else STONE_L)
    if state != "selected":
        rect(img, 0, 21, 32, 22, OUT)
        rect(img, 1, 20, 31, 21, BRONZE_D)
    for x, y in ((0, 0), (31, 0), (1, 0), (30, 0), (0, 1), (31, 1)):
        img.putpixel((x, y), CLEAR)
    return img


def card() -> Image.Image:
    """Element card base, nine-slice border 6."""
    img = blank(32, 32)
    stone_noise(img, 0, 0, 32, 32, STONE, hexc("#3b3945"))
    frame(img, 0, 0, 32, 32, OUT)
    frame(img, 1, 1, 31, 31, STONE_HL)
    rect(img, 1, 30, 31, 31, STONE_D)
    rect(img, 30, 1, 31, 31, STONE_D)
    frame(img, 4, 4, 28, 28, hexc("#26252d"))
    for x, y in ((0, 0), (31, 0), (0, 31), (31, 31)):
        img.putpixel((x, y), CLEAR)
    return img


def card_glow() -> Image.Image:
    """White 2px frame with corner gems, tinted with the element color (hover/selected card), nine-slice border 6."""
    img = blank(32, 32)
    frame(img, 1, 1, 31, 31, hexc("#ffffff"))
    frame(img, 2, 2, 30, 30, hexc("#d0d0d0"))
    frame(img, 3, 3, 29, 29, (255, 255, 255, 90))
    for cx, cy in ((0, 0), (28, 0), (0, 28), (28, 28)):
        rect(img, cx, cy, cx + 4, cy + 4, hexc("#ffffff"))
        rect(img, cx + 1, cy + 1, cx + 3, cy + 3, hexc("#e8e8e8"))
    return img


def node() -> Image.Image:
    """22x22 skill node: bronze-edged stone square with an 18px well (icon at 3,3)."""
    img = blank(22, 22)
    rect(img, 0, 0, 22, 22, OUT)
    rect(img, 1, 1, 21, 21, BRONZE)
    rect(img, 1, 1, 21, 2, BRONZE_L)
    rect(img, 1, 1, 2, 21, BRONZE_L)
    rect(img, 1, 20, 21, 21, BRONZE_D)
    rect(img, 20, 1, 21, 21, BRONZE_D)
    well(img, 2, 2, 18)
    for x, y in ((0, 0), (21, 0), (0, 21), (21, 21)):
        img.putpixel((x, y), CLEAR)
    return img


def node_locked() -> Image.Image:
    img = blank(22, 22)
    rect(img, 0, 0, 22, 22, OUT)
    rect(img, 1, 1, 21, 21, hexc("#3a3840"))
    rect(img, 1, 1, 21, 2, hexc("#4a4852"))
    well(img, 2, 2, 18)
    for x, y in ((0, 0), (21, 0), (0, 21), (21, 21)):
        img.putpixel((x, y), CLEAR)
    return img


def node_ring() -> Image.Image:
    """26x26 white ring with corner accents around a node (tinted: available = pulsing element color, selected = white)."""
    img = blank(26, 26)
    frame(img, 0, 0, 26, 26, (255, 255, 255, 120))
    frame(img, 1, 1, 25, 25, hexc("#ffffff"))
    for cx, cy, sx, sy in ((0, 0, 1, 1), (25, 0, -1, 1), (0, 25, 1, -1), (25, 25, -1, -1)):
        for k in range(5):
            img.putpixel((cx + sx * k, cy), hexc("#ffffff"))
            img.putpixel((cx, cy + sy * k), hexc("#ffffff"))
    return img


def exp_background() -> Image.Image:
    img = blank(32, 7)
    rect(img, 0, 0, 32, 7, OUT)
    rect(img, 1, 1, 31, 6, hexc("#0d0c12"))
    rect(img, 1, 1, 31, 2, hexc("#08070b"))
    return img


def exp_fill() -> Image.Image:
    rows = ["#ffffff", "#ececec", "#d2d2d2", "#b3b3b3", "#8f8f8f"]
    img = blank(30, 5)
    for y, c in enumerate(rows):
        rect(img, 0, y, 30, y + 1, hexc(c))
    for x in range(0, 30, 6):  # little sparkle marks, tinted gold in code
        img.putpixel((x, 1), hexc("#ffffff"))
    return img


def lock() -> Image.Image:
    img = blank(7, 8)
    gold, dark = hexc("#d9b44a"), hexc("#7a5a1c")
    for x, y in ((2, 0), (3, 0), (4, 0), (1, 1), (5, 1), (1, 2), (5, 2)):
        img.putpixel((x, y), hexc("#bfbfbf"))
    rect(img, 0, 3, 7, 8, gold)
    rect(img, 0, 7, 7, 8, dark)
    img.putpixel((3, 4), OUT)
    img.putpixel((3, 5), OUT)
    return outline(img, OUT)


def check() -> Image.Image:
    img = blank(8, 7)
    g = hexc("#7ee08a")
    for x, y in ((0, 3), (1, 4), (2, 5), (3, 4), (4, 3), (5, 2), (6, 1), (7, 0), (1, 3), (2, 4), (3, 3), (4, 2), (5, 1), (6, 0)):
        img.putpixel((x, y), g)
    return img


def close() -> Image.Image:
    img = blank(9, 9)
    rect(img, 0, 0, 9, 9, OUT)
    rect(img, 1, 1, 8, 8, hexc("#5a2a2a"))
    for k in range(5):
        img.putpixel((2 + k, 2 + k), hexc("#f0d0d0"))
        img.putpixel((6 - k, 2 + k), hexc("#f0d0d0"))
    return img


def slider_track() -> Image.Image:
    img = blank(40, 20)
    rect(img, 0, 0, 40, 20, OUT)
    rect(img, 1, 1, 39, 19, BRONZE_D)
    rect(img, 2, 2, 38, 18, hexc("#1b1a21"))
    rect(img, 2, 2, 38, 3, WELL_SH)
    for x, y in ((0, 0), (39, 0), (0, 19), (39, 19)):
        img.putpixel((x, y), CLEAR)
    return img


def slider_handle(hover: bool) -> Image.Image:
    img = blank(8, 20)
    rect(img, 0, 0, 8, 20, OUT)
    rect(img, 1, 1, 7, 19, BRONZE_HL if hover else BRONZE_L)
    rect(img, 2, 2, 6, 18, BRONZE_L if hover else BRONZE)
    rect(img, 2, 17, 6, 18, BRONZE_D)
    for y in (8, 10, 12):
        rect(img, 3, y, 5, y + 1, BRONZE_D)
    return img


def connector_dot() -> Image.Image:
    img = blank(4, 4)
    rect(img, 1, 0, 3, 4, hexc("#ffffff"))
    rect(img, 0, 1, 4, 3, hexc("#ffffff"))
    return img


def toast_background() -> Image.Image:
    """160x32 unlock toast: stone plate, bronze trim, icon well at (6,6)."""
    img = blank(160, 32)
    stone_noise(img, 0, 0, 160, 32, STONE_D, hexc("#2a2932"))
    frame(img, 0, 0, 160, 32, OUT)
    frame(img, 1, 1, 159, 31, BRONZE_L)
    frame(img, 2, 2, 158, 30, BRONZE_D)
    rect(img, 1, 30, 159, 31, BRONZE_D)
    rect(img, 158, 1, 159, 31, BRONZE_D)
    well(img, 6, 6, 20)
    for x in range(30, 154, 4):
        img.putpixel((x, 27), hexc("#3b3945"))
    for x, y in ((0, 0), (159, 0), (0, 31), (159, 31)):
        img.putpixel((x, y), CLEAR)
    return img


def koi_waves(form: bool) -> Image.Image:
    """Decision 126: a 32x32 tile of pixel waves that laps round the fighting hotbar of someone who can become the Koizilla
    (it repeats sideways; the HUD slides two rows of it past each other). ``form``: the brighter, higher water of the
    Koizilla form itself."""
    import math
    img = blank(32, 32)
    deep, mid, light, foam, shine = (hexc(c) for c in (("#0e3c9a", "#2a78e0", "#7fd0ff", "#e8f8ff", "#ffffff") if form
                                                      else ("#0a2a6e", "#1c58b8", "#4a9cf0", "#c4e8ff", "#f2fbff")))
    for x in range(32):
        # two crests a tile, each a wave that leans over to the right with a curl of foam at its lip
        phase = (x % 16) / 16.0
        crest = (5 if form else 9) + round(4.0 * (1 - math.sin(phase * math.pi)) ** 1.5)
        for y in range(crest, 32):
            d = y - crest
            c = foam if d == 0 else light if d <= 1 else mid if d <= (9 if form else 6) else deep
            # dithered bands deeper down, so the water has grain
            if d > 2 and (x + y) % 4 == 0 and c == mid:
                c = light
            if d > 8 and (x * 3 + y) % 5 == 0:
                c = mid
            img.putpixel((x, y), c)
        if phase > 0.55 and phase < 0.8:
            # the curl: foam thrown ahead of the lip
            img.putpixel((x, crest - 1), foam)
        if abs(phase - 0.68) < 0.04:
            img.putpixel((x, crest - 2), shine)
    # a few drops of spray above the crests
    for x, y in ((3, 4), (12, 2), (19, 5), (28, 3)):
        img.putpixel((x, y if form else y + 3), light if form else foam)
    return img


# ======================================================================================= generation

def generate(tex: Path, register: Callable[[Path, str, str], None]) -> None:
    sprites = tex / "gui/sprites"

    def put(rel: str, img: Image.Image, category: str, desc: str, slice_border: int | None = None) -> None:
        path = sprites / f"{rel}.png"
        save(img, path)
        if slice_border is not None:
            nine_slice(path, img.width, img.height, slice_border)
        register(path, category, desc)

    hud = "HUD"
    put("hud/ability_bar", bar(7, True), hud, "142x22 fighting hotbar frame with 7 slot wells")
    put("hud/koizilla_waves", koi_waves(False), hud, "32x32 tile of pixel waves round the hotbar of someone who can become the Koizilla (decision 126)")
    put("hud/koizilla_waves_form", koi_waves(True), hud, "32x32 tile of the higher, brighter waves round the hotbar in the Koizilla form")
    put("hud/sub_bar", bar(2, True, (SILVER_L, SILVER, SILVER_D)), hud, "42x22 sub-element hotbar frame (2 wells, violet trim)")
    put("hud/selection", selection(), hud, "24x24 corner-bracket selection frame (tinted with the element color)")
    put("hud/active_glow", glow_ring(), hud, "18x18 ring over an active toggle (tinted, pulsing)")
    put("hud/stamina_background", stamina_background(), hud, "142x7 stamina bar track")
    put("hud/stamina_fill", stamina_fill(), hud, "140x5 stamina bar fill (grey gradient, tinted with the element color)")
    put("hud/stamina_overlay", stamina_overlay(), hud, "142x7 stamina bar segment ticks and end caps")
    put("hud/stamina_tab", stamina_tab(), hud, "20x9 raised tab above the stamina bar that shows the number")
    put("hud/element_badge", badge(), hud, "22x22 medallion behind the element symbol left of the ability bar")
    put("hud/charge_frame", charge_frame(), hud, "18x4 charge meter frame inside the selected slot")

    ui = "Screens"
    put("screen/panel", panel(), ui, "32x32 nine-slice window frame (skill tree, element selection)", 6)
    put("screen/inset", inset(), ui, "16x16 nine-slice recessed area (info panel, lists)", 3)
    for state in ("normal", "hover", "disabled", "pressed"):
        put(f"screen/button_{state}", button(state), ui, f"40x20 nine-slice button ({state})", 4)
    for state in ("normal", "hover", "selected"):
        put(f"screen/tab_{state}", tab(state), ui, f"32x22 nine-slice tab ({state})", 5)
    put("screen/card", card(), ui, "32x32 nine-slice element card", 6)
    put("screen/card_glow", card_glow(), ui, "32x32 nine-slice card highlight (tinted with the element color)", 6)
    put("screen/node", node(), ui, "22x22 skill tree node (unlocked)")
    put("screen/node_locked", node_locked(), ui, "22x22 skill tree node (locked)")
    put("screen/node_ring", node_ring(), ui, "26x26 ring around a selected / available node (tinted)")
    put("screen/exp_background", exp_background(), ui, "32x7 nine-slice bending exp bar track", 2)
    put("screen/exp_fill", exp_fill(), ui, "30x5 bending exp bar fill (tinted gold)")
    put("screen/lock", lock(), ui, "7x8 lock glyph (locked node, fixed base slot)")
    put("screen/check", check(), ui, "8x7 check glyph (ability is in the fighting hotbar)")
    put("screen/close", close(), ui, "9x9 close button of the info panel")
    put("screen/slider_track", slider_track(), ui, "40x20 nine-slice slider track", 4)
    put("screen/slider_handle", slider_handle(False), ui, "8x20 slider handle")
    put("screen/slider_handle_hover", slider_handle(True), ui, "8x20 slider handle (hover)")
    put("screen/connector_dot", connector_dot(), ui, "4x4 junction dot of skill tree connectors (tinted)")

    put("toast/unlock", toast_background(), "Toasts", "160x32 background of the ability unlocked / avatar slot toast")
