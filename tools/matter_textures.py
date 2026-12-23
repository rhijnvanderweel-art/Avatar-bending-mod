"""
Round 22 art (decision 130; original): the tileable textures of the giant tubes of water the Avatar State's water moves
roll out in (client/render/organic/Organic.java). The basic moves used them too until decision 139 gave those water of
their own (client/look/water).

- water/flow.png: see-through blue water flowing one way, long brighter streaks and darker troughs, so a tube with its
  texture scrolling along looks like water running;
- water/foam.png: white lace of foam with holes in it, for crests, rims and the heads of jets.

All are computed on a torus (they tile) from smooth noise. Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

import math
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

from pixelart import hexc, save

S = 64


def _noise(seed: int, sigma, size: int = S) -> np.ndarray:
    a = ndimage.gaussian_filter(np.random.default_rng(seed).random((size, size)), sigma, mode="wrap")
    a = a - a.min()
    return a / max(1e-9, a.max())


def _ramp(v: np.ndarray, stops: list[tuple[float, str, int]]) -> np.ndarray:
    """RGBA from a value in 0..1 through colour stops (position, colour, alpha), linearly."""
    out = np.zeros(v.shape + (4,), float)
    pos = [p for p, _, _ in stops]
    cols = [np.array(hexc(c)[:3] + (a,), float) for _, c, a in stops]
    for i in range(len(stops) - 1):
        lo, hi = pos[i], pos[i + 1]
        m = (v >= lo) & (v <= hi)
        t = ((v - lo) / max(1e-9, hi - lo))[m][:, None]
        out[m] = cols[i] * (1 - t) + cols[i + 1] * t
    out[v < pos[0]] = cols[0]
    out[v > pos[-1]] = cols[-1]
    return out


def flow() -> Image.Image:
    """Water running along v (down the texture): streaks stretched that way, troughs and glints."""
    streak = _noise(3100, (6.0, 0.9))
    swell = _noise(3101, 5.0)
    fine = _noise(3102, (2.0, 0.6))
    v = 0.5 * streak + 0.3 * swell + 0.2 * fine
    rgba = _ramp(v, [(0.0, "#0b3f86", 170), (0.35, "#1f62b8", 185), (0.62, "#3f8fdc", 200), (0.82, "#8fd0ff", 215),
                     (0.94, "#e6f8ff", 235), (1.0, "#ffffff", 245)])
    return Image.fromarray(rgba.astype(np.uint8), "RGBA")


def foam() -> Image.Image:
    """Foam: white lace, cells of bubbles with holes between them (alpha 0 in the holes)."""
    rng = np.random.default_rng(3110)
    pts = rng.random((26, 2)) * S
    yy, xx = np.mgrid[0:S, 0:S] + 0.5
    d = []
    for px, py in pts:
        dx = np.minimum(np.abs(xx - px), S - np.abs(xx - px))
        dy = np.minimum(np.abs(yy - py), S - np.abs(yy - py))
        d.append(np.hypot(dx, dy))
    d = np.sort(np.stack(d), axis=0)
    edge = d[1] - d[0]  # small near the cell walls
    lace = np.clip(1.0 - edge / 3.2, 0, 1) ** 1.4
    lace = np.maximum(lace, _noise(3111, 1.2) * 0.35)
    alpha = np.clip(lace * 1.6 - 0.25, 0, 1)
    rgba = np.zeros((S, S, 4))
    tone = 225 + 30 * _noise(3112, 3.0)
    rgba[..., 0] = tone
    rgba[..., 1] = tone + 2
    rgba[..., 2] = 255
    rgba[..., 3] = alpha * 235
    return Image.fromarray(np.clip(rgba, 0, 255).astype(np.uint8), "RGBA")


TEXTURES = {
    "entity/water/flow": (flow, "flowing see-through water, streaks along v (the water revamp's tubes and sheets)"),
    "entity/water/foam": (foam, "white foam lace with holes (crests, rims, jet heads)"),
}


def generate(tex: Path, register) -> None:
    for name, (fn, desc) in TEXTURES.items():
        path = tex / f"{name}.png"
        save(fn(), path)
        register(path, "Entities", f"64x64 {desc} (decision 130)")


if __name__ == "__main__":
    out = Path(__file__).resolve().parent / "previews/matter_textures.png"
    sheet = Image.new("RGBA", (4 * 132, 132), (40, 44, 56, 255))
    for i, (name, (fn, _)) in enumerate(TEXTURES.items()):
        img = fn()
        tile = Image.new("RGBA", (128, 128))
        for a in range(2):
            for b in range(2):
                tile.paste(img, (a * 64, b * 64))
        sheet.alpha_composite(tile, (i * 132 + 2, 2))
    sheet.resize((sheet.width * 2, sheet.height * 2), Image.Resampling.NEAREST).save(out)
    print("wrote", out)
