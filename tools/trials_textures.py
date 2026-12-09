"""
Round 27 art (decision 135; original pixel art): the Avatar trials.

- the veils that fill the gates of the trials' hall, one per element: ``closed`` a pale sheet of the element's light
  that nobody passes, ``open`` a brighter, thinner sheet with light streaming up it (walked through), ``sealed`` a
  panel of white stone traced with the element's colour and gold (that trial is done); closed and open are animated
  (light drifting up), all of them drawn translucent;
- the still water of the water trial: a clear film two pixels deep with slow caustic light (animated, translucent);
- the tiles of the fire trial: idle (dark stone with faint embers in its cracks), warn (red, flickering) and burn
  (a sheet of flame, animated);
- the Potion of Trials (a bottle of white-gold light with the four elements' motes) and the 48 x 48 dialogue portrait
  of the shining orb (a happy little face in its light: it is a playful thing);
- the orb's body (a solid white ball with a pearly rim and a soft edge, drawn facing the eye by TrialOrbRenderer).

Also writes the blocks' models, blockstates and item models. Called from tools/gen_textures.py (generate(TEX,
register)); run on its own it writes a preview sheet to tools/previews/trials_textures.png.
"""
from __future__ import annotations

import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

from pixelart import hexc, save
from spirit_wilds_textures import fbm, noise

N = 16
NS = "avatarbending"
KINDS = ("air", "water", "earth", "fire")
GATES = ("closed", "open", "sealed")
# each element's light: deep, main, bright
LIGHT = {
    "air": ("#b8862e", "#ffd978", "#fff6d8"),
    "water": ("#1d5fae", "#5fc8ff", "#e2f7ff"),
    "earth": ("#2a7a3a", "#6fe07f", "#e4ffe0"),
    "fire": ("#b8361a", "#ff7a2e", "#ffe2b8"),
}
VEIL_FRAMES = 8
WATER_FRAMES = 16
BURN_FRAMES = 4


def _rgb(c: str) -> np.ndarray:
    return np.array(hexc(c)[:3], float)


def _image(rgb: np.ndarray, alpha: np.ndarray) -> Image.Image:
    out = np.dstack([np.clip(rgb, 0, 255), np.clip(alpha, 0, 255)[..., None]]).astype(np.uint8)
    return Image.fromarray(out, "RGBA").copy()


def _ramp(t: np.ndarray, colours: list[str]) -> np.ndarray:
    """Colour along a ramp (t in 0..1)."""
    pts = np.array([_rgb(c) for c in colours])
    t = np.clip(t, 0, 1) * (len(colours) - 1)
    i = np.minimum(t.astype(int), len(colours) - 2)
    f = (t - i)[..., None]
    return pts[i] * (1 - f) + pts[i + 1] * f


# ---------------------------------------------------------------------------------------------------------- veils

def veil(kind: str, gate: str, frame: int) -> Image.Image:
    deep, main, bright = LIGHT[kind]
    y, x = np.mgrid[0:N, 0:N].astype(float)
    if gate == "sealed":
        # white temple stone, a frame of the element's colour and a gold rune pattern: closed for good, with honour
        stone = fbm(sum(map(ord, kind)) + 11, (1.2, 0.6), (3.0, 0.4))
        rgb = _ramp(0.55 + 0.35 * stone, ["#b9b1a0", "#d8d1c2", "#efe9dc"])
        border = (x < 1) | (x > 14) | (y < 1) | (y > 14)
        rgb[border] = _rgb(deep)
        inner = ((x == 1) | (x == 14) | (y == 1) | (y == 14)) & ~border
        rgb[inner] = _rgb(main)
        # a diamond of gold lines with the element's light at its heart
        d = np.abs(x - 7.5) + np.abs(y - 7.5)
        rgb[(d > 4.6) & (d < 5.6)] = _rgb("#d8a83a")
        rgb[d < 2.2] = _rgb(main)
        rgb[d < 1.0] = _rgb(bright)
        return _image(rgb, np.full((N, N), 255.0))
    # closed and open: soft vertical bands of light with pulses drifting up them, seamless top to bottom and through
    # the frames (the pulses move one tile height over the animation)
    phase = frame / VEIL_FRAMES
    wobble = noise(sum(map(ord, kind)) * 7 + (3 if gate == "open" else 0), (4.0, 1.5))
    band = 0.5 + 0.5 * np.sin(2 * math.pi * (x / N * 2 + 0.8 * wobble))
    rows = (y / N + phase) % 1.0
    pulse = 0.5 + 0.5 * np.sin(2 * math.pi * (rows * 2 + x / N + 0.5 * wobble))
    sparkle = noise(sum(map(ord, kind)) + frame * 13, 0.6) > 0.94
    if gate == "closed":
        # a pale wall of the element's light
        t = 0.2 + 0.35 * band + 0.25 * pulse
        rgb = _ramp(t, ["#fbf8f0", bright, main])
        alpha = 150 + 45 * band + 25 * pulse
    else:
        # bright and inviting: the element's colour streaming up in rings of light
        rise = 0.5 + 0.5 * np.sin(2 * math.pi * (rows * 2 + 0.25 * wobble))
        t = 0.3 + 0.45 * rise + 0.25 * band
        rgb = _ramp(t, [deep, main, bright, "#ffffff"])
        alpha = 120 + 90 * rise + 30 * band
    rgb[sparkle] = _rgb("#ffffff")
    alpha = np.where(sparkle, 235, alpha)
    return _image(rgb, alpha)


def veil_strip(kind: str, gate: str) -> Image.Image:
    if gate == "sealed":
        return veil(kind, gate, 0)
    strip = Image.new("RGBA", (N, N * VEIL_FRAMES))
    for f in range(VEIL_FRAMES):
        strip.paste(veil(kind, gate, f), (0, N * f))
    return strip


# ---------------------------------------------------------------------------------------------------------- water

def still_water(frame: int) -> Image.Image:
    """Clear shallow water over a glowing floor: pale blue, with slow bright caustic lines drifting across."""
    y, x = np.mgrid[0:N, 0:N].astype(float)
    a = 2 * math.pi * frame / WATER_FRAMES
    c1 = np.sin(2 * math.pi * (x / N) * 2 + 1.3 * np.sin(2 * math.pi * y / N) + a)
    c2 = np.sin(2 * math.pi * (y / N) * 2 + 1.1 * np.sin(2 * math.pi * x / N * 2) - a)
    caustic = np.clip(1 - np.abs(c1 + c2) * 0.9, 0, 1) ** 3
    base = fbm(41, (2.0, 0.6), (0.8, 0.4))
    rgb = _ramp(0.25 + 0.35 * base + 0.6 * caustic, ["#2d6fae", "#5fb8e8", "#bfeaff", "#ffffff"])
    alpha = 110 + 70 * caustic + 20 * base
    return _image(rgb, alpha)


# ---------------------------------------------------------------------------------------------------------- tiles

def _tile_stone() -> tuple[np.ndarray, np.ndarray]:
    stone = fbm(77, (1.0, 0.5), (2.5, 0.5))
    cracks = fbm(78, (0.7, 1.0))
    crack = np.abs(cracks - 0.5) < 0.05
    return stone, crack


def tile(phase: str, frame: int = 0) -> Image.Image:
    y, x = np.mgrid[0:N, 0:N].astype(float)
    stone, crack = _tile_stone()
    edge = (x < 1) | (x > 14) | (y < 1) | (y > 14)
    if phase == "idle":
        rgb = _ramp(0.2 + 0.5 * stone, ["#141114", "#221c20", "#30282a", "#3e3434"])
        rgb[crack] = _rgb("#5a2614")
        rgb[edge] = _rgb("#0c0a0c")
        return _image(rgb, np.full((N, N), 255.0))
    if phase == "warn":
        # two looks swapped without blending: the red flickers
        hot = 0.55 if frame % 2 else 1.0
        rgb = _ramp(0.15 + 0.45 * stone * hot, ["#2a0806", "#7a1208", "#d8281a", "#ff5a3a"])
        rgb[crack] = _rgb("#ffb08a" if frame % 2 == 0 else "#ff6a4a")
        rgb[edge] = _rgb("#3a0a08")
        return _image(rgb, np.full((N, N), 255.0))
    # burn: a molten sheet, flame tongues licking across it
    a = 2 * math.pi * frame / BURN_FRAMES
    lick = 0.5 + 0.5 * np.sin(2 * math.pi * (x / N * 2 + y / N) + a + 3 * stone)
    rgb = _ramp(0.35 + 0.45 * lick + 0.2 * stone, ["#a01e08", "#ff5a14", "#ffa42e", "#ffe27a", "#fff8e0"])
    rgb[crack] = _rgb("#fff8e0")
    rgb[edge] = _rgb("#6a1206")
    return _image(rgb, np.full((N, N), 255.0))


def burn_strip() -> Image.Image:
    strip = Image.new("RGBA", (N, N * BURN_FRAMES))
    for f in range(BURN_FRAMES):
        strip.paste(tile("burn", f), (0, N * f))
    return strip


def warn_strip() -> Image.Image:
    strip = Image.new("RGBA", (N, N * 2))
    for f in range(2):
        strip.paste(tile("warn", f), (0, N * f))
    return strip


# ---------------------------------------------------------------------------------------------------------- potion

def potion() -> Image.Image:
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    px = img.load()
    glass_dark, glass, glass_light = hexc("#3a4a66"), hexc("#9fb4d8"), hexc("#e8f2ff")
    cork, cork_dark = hexc("#c8a070"), hexc("#7a5a36")
    # the cork and the neck
    for x in range(6, 10):
        px[x, 1] = cork
        px[x, 2] = cork_dark if x in (6, 9) else cork
    for y in (3, 4):
        px[6, y] = glass_dark
        px[9, y] = glass_dark
        px[7, y] = glass_light
        px[8, y] = glass
    # the round body: light inside, a dark rim, a highlight
    for y in range(5, 15):
        for x in range(2, 14):
            dx, dy = x - 7.5, y - 9.5
            r = math.hypot(dx / 5.6, dy / 5.0)
            if r > 1.0:
                continue
            if r > 0.82:
                px[x, y] = glass_dark
                continue
            t = 1 - r
            # white-gold light, brightest in the middle
            c = _ramp(np.array(0.35 + 0.65 * t), ["#c89a3a", "#ffe7a8", "#ffffff"])
            px[x, y] = tuple(int(v) for v in c) + (255,)
    for (x, y) in ((4, 8), (4, 9), (5, 7)):
        px[x, y] = glass_light
    # the four elements' motes swirling in it
    for (x, y), el in zip(((6, 8), (10, 9), (8, 12), (5, 11)), KINDS):
        px[x, y] = hexc(LIGHT[el][1])
    return img


# ---------------------------------------------------------------------------------------------------------- portrait

def portrait() -> Image.Image:
    """48 x 48: the shining orb with a happy little face (closed smiling eyes, a grin, rosy cheeks), two motes round it."""
    S = 48
    y, x = np.mgrid[0:S, 0:S].astype(float)
    cx, cy = 24.0, 25.0
    r = np.hypot(x - cx, y - cy)
    core = np.clip(1 - r / 15.0, 0, 1)
    halo = np.clip(1 - r / 23.0, 0, 1) ** 2
    rgb = _ramp(np.clip(core * 1.6, 0, 1), ["#cfd8f0", "#f4f0e6", "#ffffff"])
    alpha = np.clip(255 * np.maximum(halo * 0.9, (r < 15).astype(float)), 0, 255)
    rgb[(r > 14) & (r < 15.2)] = _rgb("#e8e2d0")
    img = _image(rgb, alpha)
    px = img.load()
    eye = hexc("#3a3550")
    # closed happy eyes: little arches
    for ex in (18, 29):
        for dx, dy in ((-2, 1), (-1, 0), (0, -1), (1, -1), (2, 0), (3, 1)):
            px[ex + dx, 22 + dy] = eye
    # a grin
    for dx in range(-4, 5):
        dy = 1 if abs(dx) < 3 else 0
        px[24 + dx, 29 + dy] = eye
    for dx in range(-2, 3):
        px[24 + dx, 31] = hexc("#e07a8a")
    # rosy cheeks
    for bx in (15, 31):
        for dx in range(3):
            px[bx + dx, 26] = hexc("#ffc2c8")
    # motes
    for (mx, my, c) in ((8, 12, "#fff4d8"), (40, 36, "#e8f4ff"), (39, 10, "#fff4d8")):
        px[mx, my] = hexc(c)
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            px[mx + dx, my + dy] = hexc(c, 140)
    return img


# ---------------------------------------------------------------------------------------------------------- models

def orb_core() -> Image.Image:
    """
    The shining orb's body, drawn facing the eye (32 x 32): a solid white ball with a pearly rim and a soft edge of light.
    The round glow texture alone is solid only in its middle quarter, so the orb read as a pale haze in the in-game
    pictures, lost against the hall's sandstone; this core gives it a clear, bright body.
    """
    n = 32
    yy, xx = np.mgrid[0:n, 0:n].astype(float)
    r = np.hypot(xx + 0.5 - n / 2, yy + 0.5 - n / 2) / (n / 2)
    edge = 0.62
    # solid inside, then the light falls away to the square's edge
    alpha = np.where(r < edge, 1.0, np.exp(-((r - edge) / 0.16) ** 2))
    alpha = np.where(r >= 1.0, 0.0, alpha)
    # white in the middle, a cool pearly tint towards the rim, so it reads as a ball and not a disc
    t = np.clip(r / edge, 0, 1) ** 2
    rgb = _ramp(t, ["#ffffff", "#ffffff", "#f2f6ff", "#d8e6ff"])
    return _image(rgb, alpha * 255)


def write_json(path: Path, obj) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def block_assets(assets: Path) -> None:
    variants = {}
    for kind in KINDS:
        for gate in GATES:
            name = f"trial_veil_{kind}_{gate}"
            tex = f"{NS}:block/{name}"
            write_json(assets / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {
                "all": {"force_translucent": True, "sprite": tex}, "particle": tex}})
            variants[f"gate={gate},kind={kind}"] = {"model": f"{NS}:block/{name}"}
    write_json(assets / "blockstates/trial_veil.json", {"variants": variants})
    write_json(assets / "items/trial_veil.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/trial_veil_air_open"}})
    # the still water: a film two pixels deep, faces culled against neighbours
    tex = f"{NS}:block/trial_water"
    face = {"texture": "#water"}
    write_json(assets / "models/block/trial_water.json", {
        "textures": {"water": {"force_translucent": True, "sprite": tex}, "particle": tex},
        "elements": [{"from": [0, 0, 0], "to": [16, 2, 16], "shade": False, "faces": {
            "up": dict(face, uv=[0, 0, 16, 16]),
            "down": dict(face, uv=[0, 0, 16, 16], cullface="down"),
            "north": dict(face, uv=[0, 14, 16, 16], cullface="north"),
            "south": dict(face, uv=[0, 14, 16, 16], cullface="south"),
            "east": dict(face, uv=[0, 14, 16, 16], cullface="east"),
            "west": dict(face, uv=[0, 14, 16, 16], cullface="west")}}]})
    write_json(assets / "blockstates/trial_water.json", {"variants": {"": {"model": f"{NS}:block/trial_water"}}})
    write_json(assets / "items/trial_water.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/trial_water"}})
    for phase in ("idle", "warn", "burn"):
        name = f"trial_tile_{phase}"
        write_json(assets / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/{name}"}})
    write_json(assets / "blockstates/trial_tile.json", {"variants": {
        f"phase={phase}": {"model": f"{NS}:block/trial_tile_{phase}"} for phase in ("idle", "warn", "burn")}})
    write_json(assets / "items/trial_tile.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/trial_tile_idle"}})
    write_json(assets / "models/item/potion_of_trials.json", {"parent": "minecraft:item/generated", "textures": {
        "layer0": f"{NS}:item/potion_of_trials"}})
    write_json(assets / "items/potion_of_trials.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/potion_of_trials"}})


def _anim(path: Path, frametime: int, interpolate: bool) -> None:
    path.with_suffix(".png.mcmeta").write_text(json.dumps({"animation": {"frametime": frametime, "interpolate": interpolate}}, indent=2) + "\n")


def generate(tex: Path, register) -> None:
    for kind in KINDS:
        for gate in GATES:
            path = tex / f"block/trial_veil_{kind}_{gate}.png"
            save(veil_strip(kind, gate), path)
            if gate == "sealed":
                register(path, "Blocks", f"16x16 sealed {kind} veil of the trials: white stone traced with {kind}'s colour (decision 135)")
            else:
                _anim(path, 3, True)
                register(path, "Blocks", f"16x{16 * VEIL_FRAMES} {gate} {kind} veil of the trials, {VEIL_FRAMES} frames of light "
                                         f"drifting up (translucent, decision 135)")
    strip = Image.new("RGBA", (N, N * WATER_FRAMES))
    for f in range(WATER_FRAMES):
        strip.paste(still_water(f), (0, N * f))
    path = tex / "block/trial_water.png"
    save(strip, path)
    _anim(path, 4, True)
    register(path, "Blocks", f"16x{16 * WATER_FRAMES} still water of the water trial, {WATER_FRAMES} frames of caustics (translucent, decision 135)")
    path = tex / "block/trial_tile_idle.png"
    save(tile("idle"), path)
    register(path, "Blocks", "16x16 fire trial tile, idle: dark stone with embers in its cracks (decision 135)")
    path = tex / "block/trial_tile_warn.png"
    save(warn_strip(), path)
    _anim(path, 3, False)
    register(path, "Blocks", "16x32 fire trial tile, warning: red, flickering (2 frames, decision 135)")
    path = tex / "block/trial_tile_burn.png"
    save(burn_strip(), path)
    _anim(path, 2, True)
    register(path, "Blocks", f"16x{16 * BURN_FRAMES} fire trial tile, burning: a molten sheet of flame ({BURN_FRAMES} frames, decision 135)")
    path = tex / "item/potion_of_trials.png"
    save(potion(), path)
    register(path, "Items", "16x16 Potion of Trials: a bottle of white-gold light with the four elements' motes (decision 135)")
    path = tex / "gui/sprites/talk/portrait_trial_orb.png"
    save(portrait(), path)
    register(path, "Screens", "48x48 dialogue portrait of the trials' shining orb: a happy little face in its light (decision 135)")
    path = tex / "entity/trials/orb_core.png"
    save(orb_core(), path)
    register(path, "Entities", "32x32 the trials' shining orb's body: a solid white ball with a pearly rim and a soft edge (decision 135)")
    block_assets(tex.parent)


if __name__ == "__main__":
    out = Path(__file__).resolve().parent / "previews"
    sheet = Image.new("RGBA", (10 * 36, 5 * 36), (40, 40, 48, 255))
    for i, kind in enumerate(KINDS):
        for j, gate in enumerate(GATES):
            sheet.alpha_composite(veil(kind, gate, 0).resize((32, 32), Image.Resampling.NEAREST), (2 + j * 36, 2 + i * 36))
            sheet.alpha_composite(veil(kind, gate, VEIL_FRAMES // 2).resize((32, 32), Image.Resampling.NEAREST), (110 + j * 36, 2 + i * 36))
    for j, img in enumerate((still_water(0), still_water(8), tile("idle"), tile("warn", 0), tile("warn", 1), tile("burn", 0), tile("burn", 2), potion())):
        sheet.alpha_composite(img.resize((32, 32), Image.Resampling.NEAREST), (2 + j * 36, 4 * 36 + 2))
    sheet.alpha_composite(portrait().resize((96, 96), Image.Resampling.NEAREST), (226, 2))
    sheet.resize((sheet.width * 2, sheet.height * 2), Image.Resampling.NEAREST).save(out / "trials_textures.png")
    print("wrote", out / "trials_textures.png")
