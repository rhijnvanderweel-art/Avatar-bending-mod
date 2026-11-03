"""Shared constants for the trailer build: paths, frame rate, and the layout of the world (path, clearing, pond, ridge).

Coordinates are Blender units = blocks. Z is up; the grass surface of the flat ground is z = 0.
"""
from __future__ import annotations

import math
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent          # trailer/
REPO = ROOT.parent
MODELS = ROOT / "models"
TEXTURES = ROOT / "textures"
MOD_TEX = REPO / "src/main/resources/assets/avatarbending/textures"
AUDIO = ROOT / "audio"
OUT = ROOT / "out"

FPS = 24
RES = (1920, 1080)

# ------------------------------------------------------------------------------------------------ world layout

# The forest path, as control points (x, y) from the far south to the middle of the clearing.
PATH_PTS = [(2.0, -182.0), (1.0, -160.0), (0.5, -140.0), (0.0, -126.0), (-1.5, -110.0), (0.5, -94.0),
            (4.0, -78.0), (5.0, -62.0), (2.0, -46.0), (0.0, -32.0), (0.5, -18.0), (1.5, -6.0)]
PATH_HALF_W = 1.7

CLEARING_C = (2.0, 6.0)
CLEARING_R = (25.0, 23.0)

POND_C = (-15.0, 12.0)
POND_R = (4.6, 3.6)
WATER_Z = -0.125           # water surface sits a little below the grass, like a source block

RIDGE_C = (5.0, 34.0)      # the rocky outcrop on the north edge where Azula appears
RIDGE_TOP = 4              # its top block surface height

BOUNDS = (-74, 74, -188, 84)   # x0, x1, y0, y1 of the voxel world
ZMIN, ZMAX = -5, 18


def catmull(pts, n_per=24):
    """Dense polyline through control points (Catmull-Rom)."""
    out = []
    P = [pts[0]] + list(pts) + [pts[-1]]
    for i in range(1, len(P) - 2):
        p0, p1, p2, p3 = P[i - 1], P[i], P[i + 1], P[i + 2]
        for k in range(n_per):
            t = k / n_per
            t2, t3 = t * t, t * t * t
            out.append(tuple(0.5 * ((2 * p1[j]) + (-p0[j] + p2[j]) * t + (2 * p0[j] - 5 * p1[j] + 4 * p2[j] - p3[j]) * t2
                                    + (-p0[j] + 3 * p1[j] - 3 * p2[j] + p3[j]) * t3) for j in range(2)))
    out.append(tuple(pts[-1]))
    return out


PATH_LINE = catmull(PATH_PTS)


def path_x_at(y: float) -> float:
    """x of the path centreline at a given y (the path runs roughly along +y)."""
    best = None
    for (ax, ay), (bx, by) in zip(PATH_LINE, PATH_LINE[1:]):
        if min(ay, by) <= y <= max(ay, by) and ay != by:
            t = (y - ay) / (by - ay)
            return ax + (bx - ax) * t
        d = abs(ay - y)
        if best is None or d < best[0]:
            best = (d, ax)
    return best[1]


def dist_to_path(x: float, y: float) -> float:
    best = 1e9
    for (ax, ay), (bx, by) in zip(PATH_LINE, PATH_LINE[1:]):
        dx, dy = bx - ax, by - ay
        L2 = dx * dx + dy * dy
        t = 0.0 if L2 == 0 else max(0.0, min(1.0, ((x - ax) * dx + (y - ay) * dy) / L2))
        px, py = ax + dx * t, ay + dy * t
        best = min(best, math.hypot(x - px, y - py))
    return best


def in_ellipse(x, y, c, r, grow=0.0):
    return ((x - c[0]) / (r[0] + grow)) ** 2 + ((y - c[1]) / (r[1] + grow)) ** 2 <= 1.0
