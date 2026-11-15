"""
Round 20 art (decision 128; original pixel art): the face Koh leaves behind.

- textures/entity/koh/faceless.png (16 x 16): a smooth plate of skin over a stolen face, nothing on it but faint
  hollows where the eyes were and the soft ridge of the nose, shaded round its edges like the head it covers.

Called from tools/gen_textures.py (generate(TEX, register)).
"""
from __future__ import annotations

from pathlib import Path

import numpy as np
from PIL import Image

from pixelart import save

SKIN = np.array([(118, 86, 70), (150, 112, 92), (178, 138, 114), (201, 160, 134), (219, 180, 154), (232, 199, 175)], dtype=np.float32)


def faceless() -> Image.Image:
    n = 16
    yy, xx = np.mgrid[0:n, 0:n] + 0.5
    cx, cy = n / 2, n / 2
    # a dome of light: brightest a little above the middle, darker to the edges and the chin
    v = 1.0 - 0.55 * (((xx - cx) / (n * 0.62)) ** 2 + ((yy - cy + 1.2) / (n * 0.66)) ** 2)
    v -= 0.12 * np.clip((yy - 12) / 4, 0, 1)
    # faint hollows where the eyes were, and the ridge of the nose between them
    for ex in (5.0, 11.0):
        v -= 0.16 * np.exp(-(((xx - ex) / 1.7) ** 2 + ((yy - 7.0) / 1.0) ** 2))
    v += 0.08 * np.exp(-(((xx - cx) / 0.9) ** 2 + ((yy - 9.0) / 2.0) ** 2))
    # the faintest dent where the mouth was
    v -= 0.05 * np.exp(-(((xx - cx) / 2.2) ** 2 + ((yy - 12.4) / 0.6) ** 2))
    rng = np.random.default_rng(1281)
    v += rng.normal(0, 0.02, v.shape)
    idx = np.clip(np.round((v - 0.35) / 0.65 * (len(SKIN) - 1)), 0, len(SKIN) - 1).astype(int)
    rgb = SKIN[idx].astype(np.uint8)
    a = np.full((n, n, 1), 255, dtype=np.uint8)
    return Image.fromarray(np.concatenate([rgb, a], axis=2), "RGBA")


def generate(tex: Path, register) -> None:
    path = tex / "entity/koh/faceless.png"
    save(faceless(), path)
    register(path, "Entities", "16x16 a stolen face: smooth skin with nothing on it (Koh, decision 128)")
