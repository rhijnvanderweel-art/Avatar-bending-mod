"""Fire Daggers' blade of living fire, modelled in Blender (decision 125).

The owner's reference (reference/img-9.jpeg) shows a thin, bright blade of fire running from each fist: a white-yellow
core inside an orange glow, slightly curved, wavy along its length and ending in a wisp. The old blade was three
boxes with a scrolling texture; this one is an animated mesh (.abm), like the Fire Bow: every frame is the same mesh
with its flames moved, and the game blends the frames in a loop, so the fire never sits still.

Blade space: the fist at the origin, z along the blade to its point (length 1; the game scales it), y towards the
blade's back (its spine), x through its thin side.

- **Core**: a slender leaf of white heat, narrow where it leaves the fist, widest a fifth of the way out, then a long
  taper to a needle point. It curves towards its back like a sabre, and a wave runs down it from the fist to the
  point twice a loop, growing towards the tip, so the blade ripples like the flame in the picture.
- **Sheath**: ragged flame round the core, boiling, fading out towards the point.
- **Flames**: a few long flames born along the back (and the belly) that lie along the blade, flow towards the point,
  lift a little off it and die while the next ones rise, so its edge is never the same twice.
- **Tail**: two wisps streaming on past the point, whipping with the wave and fading to nothing.
- **Guard**: a small knot of white heat where the blade leaves the fist and two short quillons of flame swept towards
  the point, like a dagger's cross-guard, so it reads as a knife and not a torch.

The vertex colours are only brightness and opacity; the colour comes from the Fire Bow's flame texture
(textures/entity/fire/bow_flame.png and bow_flame_blue.png), so one mesh serves orange and blue fire.

Writes models/mesh/fire_dagger.abm, tools/blender/blend/fire_dagger.blend and tools/blender/previews/fire_dagger.jpg.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
from build_fire_bow import FRAMES, BLUE, ORANGE, Mesh, flame_texture, loop_noise, save_png, smoothstep, to_blender, tongue, tube  # noqa: E402

import bpy  # noqa: E402
from mathutils import Vector  # noqa: E402

TEX = abx.ASSETS / "textures/entity/fire"
MESH = abx.ASSETS / "models/mesh"
# how many times the wave runs down the blade in one loop of the frames
WAVE_CYCLES = 2
RINGS = 22


def spine(s: float, f: int, whip: float = 1.0):
    """The blade's centre line at s (0 at the fist .. 1 at the point, beyond 1 for the tail) in frame f."""
    a = 2 * math.pi * (1.3 * s - WAVE_CYCLES * f / FRAMES)
    grow = s ** 1.25
    # a sabre's curve towards the back, and the wave running down it
    y = 0.15 * s ** 1.8 + 0.03 * grow * math.sin(a) * whip
    x = 0.012 * grow * math.sin(a * 0.5 + 1.1) * whip + 0.005 * s * loop_noise(s * 3.0, 0.3, f, 0.8, 5.0)
    return np.array([x, y, s])


def blade_width(s: float) -> float:
    """Half the blade's breadth (along y) at s: a leaf, narrow at the fist, widest at a quarter, a long taper."""
    s = min(1.0, max(0.0, s))
    return 0.007 + 0.04 * smoothstep(0.0, 0.26, s) * (1 - s) ** 0.8 + 0.008 * (1 - s)


def build_dagger() -> Mesh:
    m = Mesh()
    ss = [i / (RINGS - 1) for i in range(RINGS)]

    def centre(f, i):
        return spine(ss[i], f)

    # the white-hot core: a rounded blade, broader along y than through x
    core = [(blade_width(s) * 0.42, blade_width(s) * 0.7) for s in ss]
    tube(m, centre, core, 6, 0.0, 0.5, 0.16, lambda i, k: 255, wobble=0.06, seed=3.0)

    # the sheath of flame round it, boiling gently, thinner and fainter towards the point
    sheath = [(blade_width(s) * 0.8 + 0.005, blade_width(s) * 1.3 + 0.007) for s in ss]
    tube(m, centre, sheath, 8, 0.5, 1.0, 0.16, lambda i, k: (200 - int(40 * ss[i]), 175 - int(80 * ss[i])), wobble=0.14, seed=7.0)

    # flames swept along the blade: born on the back (a few on the belly), they flow towards the point, lift a little
    # off the blade and die while the next ones rise, so the edge of the blade is never the same twice
    rng = np.random.default_rng(125)
    for j in range(11):
        s0 = 0.06 + 0.78 * j / 10 + rng.uniform(-0.03, 0.03)
        back = j % 4 != 3
        seed = rng.uniform(0, 1)
        length = rng.uniform(0.16, 0.3) * (1.1 - 0.45 * s0)
        lean = rng.uniform(-0.3, 0.3)

        def path(f, life, s0=s0, back=back, seed=seed, lean=lean):
            s = min(0.96, s0 + 0.12 * life)
            c = spine(s, f)
            side = 1.0 if back else -1.0
            base = c + np.array([0.0, side * blade_width(s) * 0.5, 0.0])
            flick = loop_noise(seed * 9, 0.0, f, 1.0, seed * 7)
            # the blade's own direction here, so the flame lies along it
            tan = spine(min(1.0, s + 0.05), f) - c
            tan /= np.linalg.norm(tan)
            d = tan + np.array([lean * 0.12, side * (0.2 + 0.12 * flick), 0.0])
            return base, d, (lean * 0.25, side * 0.3, 0.0)

        tongue(m, path, length, 0.021 * (1.05 - 0.4 * s0), 235, 0.6 + 0.3 * (j % 3) / 3, seed)

    # the tail: wisps streaming on past the point, whipping harder than the blade
    for w, (off, reach, whip) in enumerate(((0.0, 0.26, 1.6), (0.008, 0.15, 2.3))):
        segs = 9

        def wcentre(f, i, off=off, reach=reach, whip=whip, w=w):
            t = i / (segs - 1)
            s = 0.9 + (0.1 + reach) * t
            p = spine(min(s, 1.0), f) if s <= 1.0 else spine(1.0, f) + (spine(s, f, whip) - spine(1.0, f, whip))
            return p + np.array([0.0, off * (1 - t), 0.0]) + np.array([0.01 * loop_noise(t * 2 + w, 1.0, f, 1.3, 20.0 + w) * t, 0.0, 0.0])

        radius = [(0.006 * (1 - i / segs) + 0.002, 0.01 * (1 - i / segs) + 0.002) for i in range(segs)]
        tube(m, wcentre, radius, 5, 0.5, 1.0, 0.22, lambda i, k: (225 - 12 * i, max(0, 235 - 28 * i)), wobble=0.25, seed=30.0 + w)

    # the guard: a small knot of white heat where the blade leaves the fist ...
    def gcentre(f, i):
        return (0.0, 0.0, -0.035 + 0.085 * i / 5)

    knot = [(0.012, 0.014), (0.026, 0.03), (0.032, 0.038), (0.03, 0.036), (0.02, 0.026), (0.01, 0.018)]
    tube(m, gcentre, knot, 8, 0.0, 0.5, 0.1, lambda i, k: 255, wobble=0.12, seed=50.0, cap_end=False)
    # ... and two short quillons of flame, swept towards the point like a dagger's cross-guard
    for sign in (1.0, -1.0):
        segs = 6

        def hcentre(f, i, sign=sign):
            t = i / (segs - 1)
            sway = 0.008 * loop_noise(t * 2.0, sign, f, 1.2, 60.0)
            return np.array([sway * t, sign * (0.028 + 0.06 * t - 0.022 * t * t) + 0.02 * t * t, 0.015 + 0.1 * t * t])

        radius = [(0.011 * (1 - i / segs) + 0.002, 0.015 * (1 - i / segs) + 0.003) for i in range(segs)]
        tube(m, hcentre, radius, 5, 0.0, 0.5, 0.2, lambda i, k: (250 - 14 * i, 255 - 26 * i), wobble=0.2, seed=62.0 + sign)
    return m


def build() -> None:
    dagger = build_dagger()
    dagger.write(MESH / "fire_dagger.abm")
    # the texture is the Fire Bow's; written here too so this script can run on its own
    save_png(flame_texture(ORANGE), TEX / "bow_flame.png")
    save_png(flame_texture(BLUE), TEX / "bow_flame_blue.png")

    scene = abx.reset_scene("fire_dagger")
    abx.setup_render(scene, 420, 260, 24)
    abx.sky(scene, top=(0.01, 0.01, 0.015), bottom=(0.03, 0.025, 0.025), strength=0.3)
    cam_data = bpy.data.cameras.new("cam")
    cam_data.lens = 60
    cam = abx.link(bpy.data.objects.new("cam", cam_data))
    # blade space (x thin, y back, z along) becomes Blender (-x, z, y): the blade runs along Blender's y
    views = {
        "broad side": ((1.9, 0.6, 0.08), (0.0, 0.6, 0.08)),
        "from above (its edge)": ((0.0, 0.6, 1.9), (0.0, 0.6, 0.0)),
        "down the blade": ((0.8, -0.9, 0.45), (0.0, 0.5, 0.08)),
    }
    previews, labels = [], []
    for variant, png in (("orange", TEX / "bow_flame.png"), ("blue", TEX / "bow_flame_blue.png")):
        for frame in (0, 4, 8, 12):
            if variant == "blue" and frame not in (0, 8):
                continue
            obj = to_blender(dagger, f"dagger_{variant}_{frame}", frame, png)
            for name, (at, target) in views.items():
                if name != "broad side" and (variant == "blue" or frame not in (0, 8)):
                    continue
                cam.location = at
                abx.look_at(cam, Vector(target))
                path = abx.render(scene, abx.PREVIEW_DIR / "fire_dagger" / f"{variant}_{frame}_{name.split()[0]}.png", cam)
                previews.append(path)
                labels.append(f"{variant}, frame {frame}, {name}")
            obj.hide_render = True
    abx.contact_sheet(previews, 4, abx.PREVIEW_DIR / "fire_dagger.jpg", labels)
    for p in previews:
        Path(p).unlink()
    (abx.PREVIEW_DIR / "fire_dagger").rmdir()
    abx.save_blend("fire_dagger")


if __name__ == "__main__":
    build()
