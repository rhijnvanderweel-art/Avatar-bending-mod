#!/usr/bin/env python3
"""A rough map of the spirit wilds' biomes and ground (decision 129), to tune the dimension's noises and biome ranges
without starting the game.

The game's noises (vanilla NormalNoise: two Perlin stacks of `octave_count` octaves from `base_octave`, the second
sampled 1.0181 times further out) are imitated with the same octave layout and value factor, so sizes and how often a
range comes up match the game. The shapes do not: the permutations are not the game's (they depend on the world seed
there).

It reads the real files (`dimension/spirit_wilds.json`, `worldgen/noise/*.json`) and recomputes the terrain from the
same terms as `worldgen/noise_settings/spirit_wilds.json` (kept in step by hand; see `ground()` below), then prints the
share of each biome, how big the Fog of Lost Souls areas are and how much of the ground lies under water, and writes
`tools/previews/spirit_wilds_map.png` (biome colours, water dark blue, ground shaded by height).

    python3 tools/wilds_map_preview.py [size in blocks, default 6144] [seed]
"""
import json
import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src/main/resources/data/avatarbending"
OUT = ROOT / "tools/previews/spirit_wilds_map.png"

COLOURS = {
    "avatarbending:spirit_plains": (118, 196, 170),
    "avatarbending:spirit_dunes": (214, 196, 150),
    "avatarbending:fog_of_lost_souls": (120, 122, 132),
    "avatarbending:lantern_marsh": (70, 140, 128),
    "avatarbending:elder_grove": (60, 110, 84),
    "avatarbending:petal_drifts": (226, 168, 206),
    # decision 130
    "avatarbending:still_mirror": (236, 226, 244),
    "avatarbending:drifting_isles": (140, 196, 240),
    "avatarbending:prism_garden": (196, 150, 240),
    "avatarbending:glowcap_hollows": (40, 70, 130),
    "avatarbending:ink_wash_vale": (30, 30, 34),
}


class Perlin:
    """Improved Perlin noise in 2D (y is always 0 for the wilds' noises), vectorised."""

    def __init__(self, rng):
        p = rng.permutation(256)
        self.p = np.concatenate([p, p])
        self.ox, self.oz = rng.random() * 256, rng.random() * 256

    @staticmethod
    def fade(t):
        return t * t * t * (t * (t * 6 - 15) + 10)

    def grad(self, h, x, z):
        g = h & 15
        u = np.where(g < 8, x, 0.0)
        v = np.where(g < 4, 0.0, np.where((g == 12) | (g == 14), x, z))
        return np.where(g & 1, -u, u) + np.where(g & 2, -v, v)

    def __call__(self, x, z):
        x, z = x + self.ox, z + self.oz
        xi, zi = np.floor(x).astype(int) & 255, np.floor(z).astype(int) & 255
        xf, zf = x - np.floor(x), z - np.floor(z)
        u, w = self.fade(xf), self.fade(zf)
        p = self.p
        aa, ab = p[p[xi] + zi], p[p[xi] + zi + 1]
        ba, bb = p[p[xi + 1] + zi], p[p[xi + 1] + zi + 1]
        x1 = self.grad(aa, xf, zf) * (1 - u) + self.grad(ba, xf - 1, zf) * u
        x2 = self.grad(ab, xf, zf - 1) * (1 - u) + self.grad(bb, xf - 1, zf - 1) * u
        return x1 * (1 - w) + x2 * w


class Normal:
    """Vanilla's NormalNoise layout: two octave stacks, value factor 1/6 over the expected deviation."""

    def __init__(self, rng, first: int, count: int, amp: float = 1.0):
        self.first, self.count, self.amp = first, count, amp
        self.a = [Perlin(rng) for _ in range(count)]
        self.b = [Perlin(rng) for _ in range(count)]
        self.factor = (1 / 6) / (0.1 * (1 + 1 / (count - 1 + 1)))

    def stack(self, octs, x, z):
        total = 0.0
        freq = 2.0 ** self.first
        weight = 2.0 ** (self.count - 1) / (2.0 ** self.count - 1)
        for o in octs:
            total = total + self.amp * o(x * freq, z * freq) * weight
            freq *= 2
            weight /= 2
        return total

    def __call__(self, x, z):
        return (self.stack(self.a, x, z) + self.stack(self.b, x * 1.0181268882175227, z * 1.0181268882175227)) * self.factor


def noises(rng) -> dict:
    out = {}
    for f in sorted((DATA / "worldgen/noise").glob("spirit_wilds_*.json")):
        d = json.loads(f.read_text())
        out[f.stem.removeprefix("spirit_wilds_")] = Normal(rng, d["base_octave"], d["octave_count"], d.get("base_amplitude", 1.0))
    return out


def clamp(v, lo, hi):
    return np.minimum(np.maximum(v, lo), hi)


def climate(n, x, z) -> dict:
    """The router's climate values (noise_settings/spirit_wilds.json)."""
    import gen_spirit_wilds as g
    k = g.HUMID_SCALE
    return {"temperature": n["climate"](x, z), "humidity": n["hills"](x * k, z * k), "continentalness": n["fog"](x, z),
            "erosion": n["realm"](x, z), "weirdness": n["valley"](x, z), "depth": n["isles"](x, z)}


def ground(n, c, x, z):
    """The ground's height: where final_density crosses 0 (16 blocks a unit from -330), with the terms and constants of
    tools/gen_spirit_wilds.py."""
    import gen_spirit_wilds as g

    def ramp(v, lo, hi):
        return clamp((v - lo) / (hi - lo), 0, 1)
    hot = ramp(c["temperature"], 0.3, 0.5)
    cold = ramp(c["temperature"], g.COLD_BELOW + 0.05, g.COLD_BELOW - 0.1)
    fog = ramp(c["continentalness"], *g.FOG_RAMP)
    mirror = ramp(c["continentalness"], *g.MIRROR_RAMP)
    isles = ramp(c["depth"], g.ISLES_FROM - 0.1, g.ISLES_FROM + 0.05)
    plain = (1 - hot) * (1 - fog) * (1 - cold) * (1 - mirror) * (1 - isles)
    lo, hi = g.MARSH_RAMP
    marsh = ramp(c["erosion"], lo, hi) * plain
    high = ramp(c["erosion"], g.HIGH_FROM - 0.05, g.HIGH_FROM + 0.05)
    ink = ramp(c["humidity"], g.INK_BELOW + 0.05, g.INK_BELOW - 0.08) * high * plain
    glow = ramp(c["humidity"], g.GLOW_FROM - 0.05, g.GLOW_FROM + 0.08) * ramp(c["erosion"], g.MARSH_BELOW - 0.05, g.MARSH_BELOW + 0.05) \
        * (1 - high) * plain
    v = c["weirdness"]
    w2 = g.VALLEY_WIDTH ** 2
    hills = n["hills"](x, z)
    d = (hills * g.HILLS * (1 - g.MARSH_FLAT * marsh - g.MIRROR_FLAT * mirror) + hills * g.INK_HILLS * ink
         + n["detail"](x, z) * (0.08 + g.MARSH_POOLS * marsh + g.GLOW_ROUGH * glow - g.MIRROR_CALM * mirror)
         + clamp(w2 - v * v, 0, w2) * -g.VALLEY_DEPTH / w2 + hot * n["dunes"](x, z) * g.DUNES - marsh * g.MARSH_SINK - fog * g.FOG_SINK
         - mirror * g.MIRROR_SINK - isles * g.ISLES_SINK - glow * g.GLOW_SINK)
    return -330 + d * 16


def biome_of(c, entries):
    """Multi-noise lookup: the entry whose ranges lie nearest (squared distances summed)."""
    best, best_d = None, None
    for name, ranges in entries:
        d = 0
        for k, (lo, hi) in ranges.items():
            v = c[k]
            d = d + np.where(v < lo, lo - v, np.where(v > hi, v - hi, 0.0)) ** 2
        if best is None:
            best, best_d = np.full(d.shape, name, dtype=object), d
        else:
            take = d < best_d
            best = np.where(take, name, best)
            best_d = np.where(take, d, best_d)
    return best


def main():
    size = int(sys.argv[1]) if len(sys.argv) > 1 else 6144
    rng = np.random.default_rng(int(sys.argv[2]) if len(sys.argv) > 2 else 1)
    n = noises(rng)
    dim = json.loads((DATA / "dimension/spirit_wilds.json").read_text())
    entries = []
    for e in dim["generator"]["biome_source"]["biomes"]:
        p = e["parameters"]
        entries.append((e["biome"], {k: tuple(p[k]) if isinstance(p[k], list) else (p[k], p[k])
                                     for k in ("temperature", "humidity", "continentalness", "erosion", "weirdness", "depth")}))
    step = 8
    xs = np.arange(-size // 2, size // 2, step, dtype=float)
    x, z = np.meshgrid(xs, xs, indexing="xy")
    c = climate(n, x, z)
    b = biome_of(c, entries)
    h = ground(n, c, x, z)
    sea = json.loads((DATA / "worldgen/noise_settings/spirit_wilds.json").read_text())["sea_level"]
    wet = h < sea
    img = np.zeros(x.shape + (3,), dtype=float)
    for name, col in COLOURS.items():
        img[b == name] = col
    shade = clamp((h - (sea - 6)) / 24, 0, 1)[..., None] * 0.45 + 0.75
    img = img * shade
    img[wet] = img[wet] * 0.55 + np.array((40, 70, 130)) * 0.45
    OUT.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(clamp(img, 0, 255).astype(np.uint8)).resize((min(1024, x.shape[1] * 2),) * 2, Image.NEAREST).save(OUT)
    total = b.size
    print(f"{size} x {size} blocks, sea level {sea}")
    from scipy import ndimage
    for name in COLOURS:
        share = (b == name).sum() / total
        # decision 131: how big its patches are (the median patch of those over 64 x 64 blocks, as the side of a square)
        lab, k = ndimage.label(b == name)
        sizes = np.sort(ndimage.sum(b == name, lab, range(1, k + 1)))[::-1] * step * step if k else np.array([0.0])
        big = sizes[sizes >= 64 * 64]
        typical = math.sqrt(np.median(big)) if big.size else 0.0
        print(f"  {name.split(':')[1]:20s} {share * 100:5.1f} %   under water {((b == name) & wet).sum() / max(1, (b == name).sum()) * 100:5.1f} %"
              f"   patches {big.size:3d}, typical {typical:5.0f}^2, biggest {math.sqrt(sizes[0]):5.0f}^2")
    fog = b == "avatarbending:fog_of_lost_souls"
    lab, k = ndimage.label(fog)
    if k:
        areas = np.sort(ndimage.sum(fog, lab, range(1, k + 1)))[::-1] * step * step
        print(f"  fog areas: {k}, the biggest {', '.join(f'{math.sqrt(a):.0f}^2' for a in areas[:6])} blocks;"
              f" one per {size * size / k / 1e6:.2f} km^2")
    print(f"  ground {np.percentile(h, 5):.0f} .. {np.percentile(h, 95):.0f} (5-95 %), under water {wet.mean() * 100:.1f} %")
    print(f"wrote {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
