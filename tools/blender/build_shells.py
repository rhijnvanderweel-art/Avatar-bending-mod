"""Stone Armor and the Deep Freeze ice, modelled in Blender (decision 118).

The owner found the old shapes too smooth (Stone Armor was vanilla's armour boxes with a rock texture; the freeze a
plain cube with four sticks), so both are now rough, faceted meshes made of many convex pieces, like hewn rock and
hacked ice:

- **Stone Armor**: one mesh per body part (head, body, both arms, both legs) in that part's own space, drawn on the
  wearer's model parts so it follows every animation. Each part is a dark underlayer of broken rock with chunky plates
  over it (chest and back plates, banded arms and legs, a pauldron with a jutting stone, knee boulders, heavy boots, a
  helmet with a crest and an eye slit), every plate the convex hull of a jittered box, slightly turned, with a few
  loose stones stuck on. Flat-shaded facets with earthy colours, lighter on top; a 32x32 grain texture over them (and
  a cracked copy for worn armour). Nine frames: the rock climbs up the body from the feet to the crown (frame 8 is the
  finished suit), as the Stone Armor animation says.
- **Freeze**: a faceted block of ice with clusters of hexagonal crystals growing out of its top and upper corners and a
  ring of frost shards spreading over the ground round its foot. Two variants, built in the proportions they are drawn
  at so the crystals are not stretched: `freeze_tall` (people: drawn scaled to the box with y divided by 3) and
  `freeze_wide` (animals and the full-moon group block: a cube). Translucent vertex colours. Six frames: the ice grows
  out of the ground and the crystals shoot out of it.

Coordinates: Blender X = the wearer's right, Y = forward, Z = up; armour in model pixels around each part's pivot,
written in blocks; freeze in blocks around its centre. The .abm is written directly (abx.write_abm) so every frame
keeps one topology.

Since decision 119 it also makes the elite moves' spikes: `elite_rock_spike` (a faceted, tapering spike of rock with
broken shards at its foot) and `elite_ice_spike` (a cluster of hexagonal ice crystals round a tall one), 1 block high,
scaled by the game.

Writes models/mesh/stone_armor_<part>.abm, freeze_tall.abm, freeze_wide.abm, elite_rock_spike.abm, elite_ice_spike.abm, the textures
textures/entity/earth/stone_armor_rock.png, stone_armor_rock_cracked.png and textures/entity/water/freeze_ice.png,
tools/blender/blend/shells.blend and tools/blender/previews/shells.jpg.

Run with Blender's Python: `python tools/blender/build_shells.py` (see build_all.py).
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402

import bpy  # noqa: E402
import numpy as np  # noqa: E402
from PIL import Image  # noqa: E402
from scipy.spatial import ConvexHull  # noqa: E402

MESH = abx.ASSETS / "models/mesh"
TEX = abx.ASSETS / "textures/entity"
ARMOR_FRAMES = 9
FREEZE_FRAMES = 6
PX = 1 / 16

# part pivots in model pixels, as heights above the feet (for the climb), and the part boxes (Blender axes, pixels)
PARTS = {
    "head": dict(base=24, box=((-4, -4, 0), (4, 4, 8))),
    "body": dict(base=24, box=((-4, -2, -12), (4, 2, 0))),
    "right_arm": dict(base=22, box=((-1, -2, -10), (3, 2, 2))),
    "left_arm": dict(base=22, box=((-3, -2, -10), (1, 2, 2))),
    "right_leg": dict(base=12, box=((-2, -2, -12), (2, 2, 0))),
    "left_leg": dict(base=12, box=((-2, -2, -12), (2, 2, 0))),
}

ROCK = [(0.43, 0.37, 0.31), (0.50, 0.43, 0.35), (0.37, 0.33, 0.29), (0.55, 0.48, 0.39), (0.46, 0.41, 0.36), (0.40, 0.39, 0.36)]
UNDER = (0.24, 0.21, 0.19)


# ------------------------------------------------------------------ geometry

class Piece:
    """A convex piece: its triangles (vertex positions), one colour per facet, and where it grows from."""

    def __init__(self, pts: np.ndarray, colour, alpha: float, anchor: np.ndarray, start: float, rng: np.random.RandomState,
                 jitter: float = 0.07, kind: str = "rock"):
        hull = ConvexHull(pts)
        self.tris = []
        self.cols = []
        facet = {}
        centre = pts.mean(axis=0)
        for simplex, eq in zip(hull.simplices, hull.equations):
            key = tuple(np.round(eq, 3))
            if key not in facet:
                shade = 1.0 + rng.uniform(-jitter, jitter) + 0.10 * eq[2] - 0.04 * abs(eq[0])
                facet[key] = tuple(min(1.0, max(0.0, c * shade)) for c in colour)
            a, b, c = (pts[i] for i in simplex)
            if np.dot(np.cross(b - a, c - a), a - centre) < 0:  # outward winding
                b, c = c, b
            self.tris.append((a, b, c))
            self.cols.append(facet[key])
        self.alpha = alpha
        self.anchor = anchor
        self.start = start
        self.kind = kind


def rot(rng, deg: float) -> np.ndarray:
    ax, ay, az = (math.radians(rng.uniform(-deg, deg)) for _ in range(3))
    rx = np.array([[1, 0, 0], [0, math.cos(ax), -math.sin(ax)], [0, math.sin(ax), math.cos(ax)]])
    ry = np.array([[math.cos(ay), 0, math.sin(ay)], [0, 1, 0], [-math.sin(ay), 0, math.cos(ay)]])
    rz = np.array([[math.cos(az), -math.sin(az), 0], [math.sin(az), math.cos(az), 0], [0, 0, 1]])
    return rz @ ry @ rx


def chunk_points(centre, half, rng, extra: int = 10, jag: float = 0.22, turn: float = 9.0, bulge: float = 0.16) -> np.ndarray:
    """Points of a hewn chunk: the corners of a box knocked off (pulled in by up to {jag}), points over its faces
    standing proud or sunk by up to {bulge} (so the faces break into many slanted facets), turned a little."""
    half = np.asarray(half, float)
    corners = np.array([[sx, sy, sz] for sx in (-1, 1) for sy in (-1, 1) for sz in (-1, 1)], float)
    corners *= 1 - rng.uniform(0, jag, size=(8, 3))
    pts = [corners]
    for _ in range(extra):
        p = rng.uniform(-0.9, 0.9, 3)
        axis = rng.randint(3)
        p[axis] = math.copysign(rng.uniform(1 - bulge, 1 + bulge * 0.6), p[axis])
        pts.append(p[None])
    pts = np.concatenate(pts) * half
    return pts @ rot(rng, turn).T + np.asarray(centre, float)


def armor_part(name: str, rng: np.random.RandomState) -> list[Piece]:
    """The rock pieces of one part, in pixels around its pivot (Blender axes)."""
    lo, hi = (np.array(v, float) for v in PARTS[name]["box"])
    base = PARTS[name]["base"]
    side = -1.0 if name.startswith("left") else 1.0
    pieces: list[Piece] = []

    def climb(z):  # 0 at the feet, 1 at the crown: when this bit of rock grows
        return float(np.clip((base + z) / 33.0, 0, 1))

    def rock(centre, half, colour=None, extra=18, jag=0.38, turn=13.0, studs=True):
        centre = np.array(centre, float)
        half = np.array(half, float)
        c = colour if colour is not None else ROCK[rng.randint(len(ROCK))]
        pts = chunk_points(centre, half, rng, extra, jag, turn, bulge=0.22)
        pieces.append(Piece(pts, c, 1.0, centre, climb(centre[2]), rng, jitter=0.12))
        if studs and colour is None and min(half) > 0.7:
            # chips and pebbles stuck in the plate's outer face, so no face stays flat
            normal = np.argmin(half)
            for _ in range(rng.randint(1, 3)):
                q = centre + rng.uniform(-0.6, 0.6, 3) * half
                q[normal] = centre[normal] + math.copysign(half[normal] * 0.95, q[normal] - centre[normal] or 1)
                r = rng.uniform(0.45, 0.85)
                cc = ROCK[rng.randint(len(ROCK))]
                pieces.append(Piece(chunk_points(q, (r, r * rng.uniform(0.7, 1.1), r * rng.uniform(0.6, 1.0)), rng, 8, 0.45, 35, 0.3),
                                    cc, 1.0, q, climb(q[2]), rng, jitter=0.14))

    def under(lo_, hi_):
        """The broken underlayer: a slab of dark rock filling the part's box, a little bigger than it."""
        lo_, hi_ = np.array(lo_, float), np.array(hi_, float)
        centre, half = (lo_ + hi_) / 2, (hi_ - lo_) / 2
        rock(centre, half, UNDER, extra=20, jag=0.1, turn=2.0)

    if name == "head":
        # no underlayer over the face: the eyes look out through the slit between the brow and the cheeks
        rock((0, 0, 8.5), (4.6, 4.6, 0.9))  # crown
        rock((0, -0.6, 9.3), (1.1, 3.2, 0.9), extra=6)  # crest
        rock((0, 4.45, 6.1), (4.5, 0.85, 1.55))  # brow over the slit
        for sx in (-1, 1):
            rock((sx * 2.7, 4.45, 1.35), (1.9, 0.85, 1.55))  # cheeks
            rock((sx * 4.5, 0.3, 4.3), (0.85, 4.3, 4.4), extra=12)  # sides
        rock((0, 4.55, 0.7), (1.2, 0.75, 0.95), extra=6)  # chin
        rock((0, -4.5, 4.2), (4.4, 0.9, 4.4), extra=12)  # back
        under((-4.3, -4.3, 4.6), (4.3, 4.3, 8.3))  # inside the crown
        under((-4.3, -4.3, -0.2), (4.3, 4.3, 2.7))  # inside the jaw
        under((-4.3, -4.3, -0.2), (-3.6, 4.3, 8.3))
        under((3.6, -4.3, -0.2), (4.3, 4.3, 8.3))
        under((-4.3, -4.3, -0.2), (4.3, -3.6, 8.3))
        for _ in range(4):
            rock((rng.uniform(-3, 3), rng.uniform(-3, 2), 9.2), (0.7, 0.7, 0.6), extra=5, jag=0.35, turn=25)
    elif name == "body":
        under((-4.7, -2.7, -12.4), (4.7, 2.7, 0.4))
        for sx in (-1, 1):
            rock((sx * 2.3, 2.6, -3.0), (2.25, 0.95, 2.7))  # chest plates
            rock((sx * 2.3, -2.6, -3.6), (2.3, 0.95, 3.2))  # back plates
            rock((sx * 4.55, 0.0, -3.0), (0.9, 2.5, 2.9))  # flanks
            rock((sx * 4.5, 0.0, -9.0), (0.9, 2.3, 2.9))
            rock((sx * 2.5, 2.4, -11.4), (1.95, 0.9, 1.15))  # hip plates
        for k, x in enumerate((-2.7, 0.0, 2.7)):  # three plates over the belly
            rock((x, 2.55, -8.0 - 0.4 * (k == 1)), (1.55, 0.9, 1.9))
        rock((0, -2.45, -9.6), (3.9, 0.95, 2.4))  # lower back
        rock((0, 0, 0.35), (3.8, 2.7, 0.7), extra=8)  # collar
        for _ in range(5):  # loose stones stuck on the chest and back
            y = rng.choice([-1, 1]) * 3.4
            rock((rng.uniform(-3.5, 3.5), y, rng.uniform(-10, -1.5)), (0.75, 0.6, 0.7), extra=5, jag=0.35, turn=25)
    elif name.endswith("arm"):
        cx = 1.0 * side
        under((cx - 2.45, -2.45, -10.3), (cx + 2.45, 2.45, 2.3))
        rock((cx + 1.0 * side, 0, 1.7), (2.4, 2.7, 1.5), extra=12)  # pauldron
        rock((cx + 2.5 * side, 0.2, 2.9), (0.95, 0.95, 1.1), extra=6, jag=0.3, turn=20)  # its jutting stone
        rock((cx, 0, -2.5), (2.65, 2.65, 1.8))  # upper arm band
        rock((cx + 0.2 * side, -0.35, -5.3), (2.45, 2.45, 1.2))  # elbow
        rock((cx, 0.2, -7.6), (2.55, 2.55, 1.6))  # forearm
        rock((cx, 0, -9.5), (2.35, 2.35, 0.95))  # gauntlet
        for _ in range(2):
            rock((cx + side * 2.7, rng.uniform(-1.5, 1.5), rng.uniform(-8, -2)), (0.6, 0.7, 0.7), extra=5, jag=0.35, turn=25)
    else:  # legs
        under((-2.45, -2.45, -12.3), (2.45, 2.45, 0.2))
        rock((0, 0, -2.4), (2.7, 2.7, 2.4))  # thigh
        rock((0, 0.9, -6.0), (2.45, 2.2, 1.3))  # knee
        rock((0.2 * side, 2.65, -6.1), (1.35, 0.85, 1.25), extra=6, jag=0.3)  # knee boulder
        rock((0, 0.2, -8.6), (2.6, 2.6, 1.8))  # shin
        rock((0, 0.5, -11.3), (2.8, 3.05, 1.0))  # boot
    return pieces


def hex_crystal(base: np.ndarray, axis: np.ndarray, length: float, radius: float, twist: float) -> np.ndarray:
    """Points of a hexagonal ice crystal from {base} along {axis}: a prism with a pointed tip."""
    axis = axis / np.linalg.norm(axis)
    up = np.array((0, 0, 1.0)) if abs(axis[2]) < 0.9 else np.array((1.0, 0, 0))
    u = np.cross(axis, up)
    u /= np.linalg.norm(u)
    v = np.cross(axis, u)
    pts = []
    for k in range(6):
        a = twist + k * math.pi / 3
        ring = (math.cos(a) * u + math.sin(a) * v) * radius
        pts.append(base - axis * radius * 0.6 + ring)
        pts.append(base + axis * length * 0.72 + ring)
    pts.append(base + axis * length)
    return np.array(pts)


def freeze_pieces(half: tuple[float, float, float], rng: np.random.RandomState) -> list[Piece]:
    """The ice: a faceted block of half sizes {half} (blocks) round the origin, crystals, frost on the ground."""
    hx, hy, hz = half
    pieces: list[Piece] = []
    body_col = (0.74, 0.89, 1.0)
    # the block itself: jittered points over a box, so its faces are broken into slanted facets
    pts = []
    for _ in range(70):
        p = rng.uniform(-0.95, 0.95, 3)
        p[rng.randint(3)] = rng.choice([-1, 1]) * rng.uniform(0.8, 1.06)
        pts.append(p * (hx, hy, hz))
    pts += [np.array((sx * hx * 0.9, sy * hy * 0.9, sz * hz * 0.97)) for sx in (-1, 1) for sy in (-1, 1) for sz in (-1, 1)]
    pts = np.array(pts)
    # grown up from the ground: broad at the foot, narrower towards the top
    pts[:, :2] *= (1.06 - 0.2 * (pts[:, 2:3] + hz) / (2 * hz))
    pieces.append(Piece(pts, body_col, 0.5, np.array((0, 0, -hz)), 0.0, rng, jitter=0.08, kind="body"))
    # lumps of ice frozen onto it, so its outline is broken and the light catches facets inside
    for _ in range(7):
        a = rng.uniform(0, 2 * math.pi)
        z = rng.uniform(-0.6, 0.9)
        c = np.array((math.cos(a) * hx * 0.75, math.sin(a) * hy * 0.75, z * hz))
        r = min(hx, hy) * rng.uniform(0.35, 0.55)
        lump = chunk_points(c, (r, r, r * rng.uniform(0.8, 1.6) * (hz / max(hx, hy)) ** 0.3), rng, 12, 0.4, 30, 0.25)
        pieces.append(Piece(lump, (0.78, 0.92, 1.0), 0.42, np.array((c[0], c[1], -hz)), 0.0, rng, jitter=0.08, kind="body"))
    # crystal clusters on the top and the upper corners, smaller ones down the sides
    spots = []
    for _ in range(13):
        spots.append((np.array((rng.uniform(-0.85, 0.85) * hx, rng.uniform(-0.85, 0.85) * hy, hz * 0.9)), 1.15))
    for sx in (-1, 1):
        for sy in (-1, 1):
            spots.append((np.array((sx * hx * 0.85, sy * hy * 0.85, hz * rng.uniform(0.55, 0.85))), 0.9))
    for _ in range(10):
        a = rng.uniform(0, 2 * math.pi)
        spots.append((np.array((math.cos(a) * hx * 0.95, math.sin(a) * hy * 0.95, rng.uniform(-0.6, 0.5) * hz)), 0.7))
    size = min(hx, hy)
    for base, s in spots:
        out = base / np.array((hx, hy, hz))
        axis = out + np.array((0, 0, 0.8)) + rng.uniform(-0.35, 0.35, 3)
        length = size * rng.uniform(0.55, 1.05) * s
        radius = size * rng.uniform(0.09, 0.16) * s
        for k in range(rng.randint(1, 3)):  # one to three crystals per spot, fanning out
            ax = axis + rng.uniform(-0.45, 0.45, 3)
            pieces.append(Piece(hex_crystal(base, ax, length * (1 - 0.25 * k), radius * (1 - 0.2 * k), rng.uniform(0, 1)),
                                (0.88, 0.96, 1.0), 0.72, base, 0.35 + 0.4 * (base[2] + hz) / (2 * hz), rng, jitter=0.05, kind="crystal"))
    # frost shards spreading over the ground round the foot
    for k in range(14):
        a = k / 14 * 2 * math.pi + rng.uniform(-0.15, 0.15)
        base = np.array((math.cos(a) * hx * 0.95, math.sin(a) * hy * 0.95, -hz + 0.02))
        axis = np.array((math.cos(a), math.sin(a), rng.uniform(0.15, 0.45)))
        pieces.append(Piece(hex_crystal(base, axis, size * rng.uniform(0.35, 0.65), size * rng.uniform(0.06, 0.1), rng.uniform(0, 1)),
                            (0.95, 0.99, 1.0), 0.82, base, 0.0, rng, jitter=0.04, kind="frost"))
    return pieces


def spike_pieces(rng: np.random.RandomState, ice: bool) -> list[Piece]:
    """The elite spikes (decision 119), 1 block tall on the origin: a faceted rock spike with a couple of broken shards
    at its foot, or a cluster of ice crystals round one tall one."""
    pieces: list[Piece] = []
    if ice:
        base = np.zeros(3)
        pieces.append(Piece(hex_crystal(base, np.array((0.05, 0.03, 1.0)), 1.0, 0.2, 0.3), (0.86, 0.95, 1.0), 0.78, base, 0, rng,
                            jitter=0.05, kind="crystal"))
        for k in range(4):
            a = k * math.pi / 2 + rng.uniform(-0.4, 0.4)
            b = np.array((math.cos(a) * 0.12, math.sin(a) * 0.12, 0))
            ax = np.array((math.cos(a) * 0.55, math.sin(a) * 0.55, 1.0))
            pieces.append(Piece(hex_crystal(b, ax, rng.uniform(0.3, 0.55), rng.uniform(0.07, 0.11), rng.uniform(0, 1)), (0.8, 0.93, 1.0),
                                0.7, b, 0, rng, jitter=0.05, kind="crystal"))
        return pieces
    pts = []
    for z, r, n in ((0.0, 0.3, 9), (0.3, 0.22, 8), (0.62, 0.13, 7), (0.86, 0.06, 5)):
        for k in range(n):
            a = k * 2 * math.pi / n + rng.uniform(-0.3, 0.3)
            rr = r * rng.uniform(0.8, 1.1)
            pts.append((math.cos(a) * rr, math.sin(a) * rr, z + rng.uniform(-0.03, 0.03)))
    pts.append((rng.uniform(-0.03, 0.03), rng.uniform(-0.03, 0.03), 1.0))
    pieces.append(Piece(np.array(pts), ROCK[1], 1.0, np.zeros(3), 0, rng, jitter=0.12))
    for k in range(3):
        a = rng.uniform(0, 2 * math.pi)
        c = np.array((math.cos(a) * 0.3, math.sin(a) * 0.3, 0.06))
        pieces.append(Piece(chunk_points(c, (0.09, 0.08, 0.1), rng, 6, 0.45, 30, 0.3), ROCK[rng.randint(len(ROCK))], 1.0, c, 0, rng, jitter=0.14))
    return pieces


# ------------------------------------------------------------------ frames and export

def ease(t: float) -> float:
    t = min(1.0, max(0.0, t))
    return t * t * (3 - 2 * t)


def armor_scale(piece: Piece, progress: float) -> float:
    """The rock climbs: each piece grows in over a fifth of the climb, starting when the climb reaches its height."""
    return ease((progress - piece.start * 0.8) / 0.2)


def freeze_scale(piece: Piece, progress: float) -> float:
    if piece.kind == "frost":
        return ease(progress / 0.4)
    if piece.kind == "body":
        return 1.0
    return ease((progress - piece.start * 0.6) / 0.4)


def freeze_body_squash(progress: float) -> float:
    return 0.25 + 0.75 * ease(progress / 0.7)


def flatten(pieces: list[Piece], scale_of, frames: int, unit: float, body_squash=None):
    """Per vertex UV and colour, per frame positions and normals (Minecraft model axes, blocks), and the triangles.
    {unit}: how many of the pieces' units make a block (16 for the armour's pixels, 1 for the ice)."""
    uvs, cols, tris = [], [], []
    frames_pos = [[] for _ in range(frames)]
    frames_nrm = [[] for _ in range(frames)]
    for piece in pieces:
        a8 = int(round(piece.alpha * 255))
        for (a, b, c), col in zip(piece.tris, piece.cols):
            n = np.cross(b - a, c - a)
            n = n / (np.linalg.norm(n) or 1)
            k = int(np.argmax(np.abs(n)))
            axes = [i for i in range(3) if i != k]
            base = len(uvs)
            for p in (a, b, c):
                # planar on the facet's main axis, one texel per model pixel (the texture repeats every 2 blocks)
                uvs.append((float(p[axes[0]]) * 16 / unit / 32, float(p[axes[1]]) * 16 / unit / 32))
                r, g, bl = (int(round(v * 255)) for v in col)
                cols.append((a8 << 24) | (r << 16) | (g << 8) | bl)
            tris.append((base, base + 1, base + 2))
            for f in range(frames):
                progress = f / (frames - 1) if frames > 1 else 1.0
                s = scale_of(piece, progress)
                for p in (a, b, c):
                    q = piece.anchor + (p - piece.anchor) * max(s, 1e-4)
                    if body_squash is not None and piece.kind == "body":
                        q = piece.anchor + (p - piece.anchor) * np.array((1, 1, body_squash(progress)))
                    frames_pos[f].append(abx.to_mc(q / unit))
                    frames_nrm[f].append(abx.to_mc(n))
    return uvs, cols, frames_pos, frames_nrm, tris


def export(pieces, path: Path, scale_of, frames: int, unit: float, body_squash=None):
    uvs, cols, fp, fn, tris = flatten(pieces, scale_of, frames, unit, body_squash)
    worst = max(abs(c) for p in fp[-1] for c in p)
    assert worst < 4.0, f"{path.name}: a position reaches {worst:.2f}"
    abx.write_abm(path, uvs, cols, fp, fn, tris)
    print(f"{path.name}: {len(tris)} triangles, {len(uvs)} vertices, {frames} frames")
    return uvs, cols, fp[-1], tris


# ------------------------------------------------------------------ textures

def grain(seed: int, cracked: bool) -> np.ndarray:
    """A 32x32 rock grain around white (the vertex colours give the rock its colour): pits, specks, strata; cracks."""
    rng = np.random.RandomState(seed)
    img = np.ones((32, 32, 3)) * 0.92
    img += rng.uniform(-0.07, 0.07, (32, 32, 1))
    for _ in range(40):
        y, x = rng.randint(32, size=2)
        img[y, x] = 0.68
    for _ in range(30):
        y, x = rng.randint(32, size=2)
        img[y, x] = 1.0
    for y in range(0, 32, 7):
        img[y, :] *= 0.94
    if cracked:
        for _ in range(5):
            x, y = rng.uniform(0, 32, 2)
            a = rng.uniform(0, 2 * math.pi)
            for _ in range(rng.randint(8, 16)):
                img[int(y) % 32, int(x) % 32] = 0.28
                a += rng.uniform(-0.6, 0.6)
                x, y = x + math.cos(a), y + math.sin(a)
    return np.clip(img, 0, 1)


def ice_grain(seed: int) -> np.ndarray:
    rng = np.random.RandomState(seed)
    img = np.ones((32, 32, 3)) * 0.95
    for _ in range(6):  # streaks
        x0, y0 = rng.randint(32, size=2)
        for t in range(rng.randint(6, 14)):
            img[(y0 + t) % 32, (x0 + t // 2) % 32] = 0.8
    for _ in range(14):  # bubbles and glints
        y, x = rng.randint(32, size=2)
        img[y, x] = 1.0 if rng.rand() < 0.5 else 0.86
    return img


def save_png(rgb: np.ndarray, path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray((rgb * 255).round().astype(np.uint8), "RGB").save(path)


# ------------------------------------------------------------------ the Blender scene and previews

def to_object(name: str, uvs, cols, pos, tris, png: Path, translucent: bool) -> bpy.types.Object:
    """A Blender object from the exported data (Minecraft axes back to Blender), flat shaded, vertex colours x texture."""
    verts = [(-p[0], p[2], p[1]) for p in pos]
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(verts, [], [tuple(t) for t in tris])
    mesh.update()
    uv = mesh.uv_layers.new(name="UV")
    col = mesh.color_attributes.new("Col", "FLOAT_COLOR", "CORNER")
    for poly in mesh.polygons:
        for li in poly.loop_indices:
            vi = mesh.loops[li].vertex_index
            u, v = uvs[vi]
            uv.data[li].uv = (u, 1 - v)
            c = cols[vi]
            col.data[li].color = (((c >> 16) & 255) / 255, ((c >> 8) & 255) / 255, (c & 255) / 255, ((c >> 24) & 255) / 255)
    obj = abx.link(bpy.data.objects.new(name, mesh))
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nt = mat.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    tex = nt.nodes.new("ShaderNodeTexImage")
    tex.image = bpy.data.images.load(str(png))
    tex.interpolation = "Closest"
    vc = nt.nodes.new("ShaderNodeVertexColor")
    vc.layer_name = "Col"
    mul = nt.nodes.new("ShaderNodeMixRGB")
    mul.blend_type = "MULTIPLY"
    mul.inputs["Fac"].default_value = 1.0
    nt.links.new(vc.outputs["Color"], mul.inputs[1])
    nt.links.new(tex.outputs["Color"], mul.inputs[2])
    nt.links.new(mul.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Roughness"].default_value = 0.25 if translucent else 0.95
    if translucent:
        nt.links.new(vc.outputs["Alpha"], bsdf.inputs["Alpha"])
        bsdf.inputs["IOR"].default_value = 1.31
    obj.data.materials.append(mat)
    return obj


def stand_in(parent_name: str, at) -> dict[str, bpy.types.Object]:
    """A blocky player (8x8x8 head, 8x12x4 body, 4x12x4 limbs, pixels) with an empty on every part's pivot."""
    skin = abx.material(parent_name + "_skin", (0.78, 0.6, 0.45))
    shirt = abx.material(parent_name + "_shirt", (0.25, 0.45, 0.35))
    trousers = abx.material(parent_name + "_trousers", (0.3, 0.3, 0.45))
    root = abx.empty(parent_name, at)
    pivots = {"head": (0, 0, 24), "body": (0, 0, 24), "right_arm": (5, 0, 22), "left_arm": (-5, 0, 22),
              "right_leg": (1.9, 0, 12), "left_leg": (-1.9, 0, 12)}
    mats = {"head": skin, "body": shirt, "right_arm": skin, "left_arm": skin, "right_leg": trousers, "left_leg": trousers}
    out = {}
    for part, piv in pivots.items():
        e = abx.empty(f"{parent_name}_{part}", tuple(v * PX for v in piv), root)
        lo, hi = (np.array(v, float) for v in PARTS[part]["box"])
        abx.box(f"{parent_name}_{part}_box", tuple((hi - lo) * PX), tuple((lo + hi) / 2 * PX), mats[part], e)
        out[part] = e
    return out


def build() -> None:
    scene = abx.reset_scene("shells")
    abx.setup_render(scene, 420, 420, 24)
    scene.render.film_transparent = False
    abx.sky(scene, top=(0.42, 0.5, 0.62), bottom=(0.8, 0.82, 0.86), strength=0.8)
    abx.sun(rotation=(0.8, 0.2, 2.5), energy=3.2)
    ground = abx.material("ground", (0.35, 0.42, 0.3), roughness=1.0)
    abx.box("ground", (40, 40, 0.2), (0, 0, -0.1), ground)

    rock_png = TEX / "earth/stone_armor_rock.png"
    save_png(grain(118, False), rock_png)
    save_png(grain(118, True), TEX / "earth/stone_armor_rock_cracked.png")
    ice_png = TEX / "water/freeze_ice.png"
    save_png(ice_grain(119), ice_png)

    # stone armour on two stand-ins: one finished, one half way up the climb
    full = stand_in("wearer", (0, 0, 0))
    half = stand_in("climbing", (1.6, 0.6, 0))
    for k, part in enumerate(PARTS):
        rng = np.random.RandomState(1180 + k)
        pieces = armor_part(part, rng)
        uvs, cols, pos, tris = export(pieces, MESH / f"stone_armor_{part}.abm", armor_scale, ARMOR_FRAMES, 16)
        obj = to_object(f"stone_armor_{part}", uvs, cols, pos, tris, rock_png, False)
        obj.parent = full[part]
        # the half-grown copy: frame 4 of 8
        _, _, fp, _, _ = flatten(pieces, armor_scale, ARMOR_FRAMES, 16)
        mid = to_object(f"stone_armor_{part}_climb", uvs, cols, fp[4], tris, rock_png, False)
        mid.parent = half[part]

    # the ice round a player-sized stand-in and round a cow-sized one
    tall_half = (0.5, 0.5, 1.5)
    wide_half = (0.5, 0.5, 0.5)
    frozen = stand_in("frozen", (-2.2, 0.4, 0))
    cow = abx.material("cow", (0.35, 0.25, 0.2))
    abx.box("cow", (0.9, 1.4, 1.3), (-4.4, 0.4, 0.65), cow)
    for name, half_size, seed, at, scale in (("freeze_tall", tall_half, 1190, (-2.2, 0.4, 1.0), (0.85, 0.85, 2.1 / 3)),
                                             ("freeze_wide", wide_half, 1191, (-4.4, 0.4, 0.72), (1.25, 1.75, 1.6))):
        rng = np.random.RandomState(seed)
        pieces = freeze_pieces(half_size, rng)
        uvs, cols, pos, tris = export(pieces, MESH / f"{name}.abm", freeze_scale, FREEZE_FRAMES, 1.0, freeze_body_squash)
        obj = to_object(name, uvs, cols, pos, tris, ice_png, True)
        obj.location = at
        obj.scale = scale
    del frozen

    # the elite spikes (decision 119), standing on the ground in front of the stand-ins
    for name, ice, seed, at, size in (("elite_rock_spike", False, 1195, (2.6, 2.2, 0), 2.2), ("elite_ice_spike", True, 1196, (-0.8, 2.4, 0), 2.0)):
        rng = np.random.RandomState(seed)
        pieces = spike_pieces(rng, ice)
        uvs, cols, pos, tris = export(pieces, MESH / f"{name}.abm", lambda piece, progress: 1.0, 1, 1.0)
        obj = to_object(name, uvs, cols, pos, tris, ice_png if ice else rock_png, ice)
        obj.location = at
        obj.scale = (size * (0.5 if ice else 0.6), size * (0.5 if ice else 0.6), size)

    cams = []
    for name, loc, target in (("armor_front", (0.9, 3.6, 1.5), (0.7, 0.3, 1.0)), ("armor_back", (-0.4, -3.2, 1.9), (0.7, 0.2, 1.0)),
                              ("armor_close", (0.55, 1.45, 1.75), (0, 0, 1.6)), ("freeze_front", (-3.1, 4.2, 1.6), (-3.2, 0.4, 0.9)),
                              ("freeze_side", (-0.4, 2.2, 2.4), (-3.2, 0.4, 0.8)), ("elite_spikes", (0.9, 6.2, 1.4), (0.9, 2.3, 1.0))):
        data = bpy.data.cameras.new(name)
        data.lens = 40 if "close" in name else 32
        cam = abx.link(bpy.data.objects.new(name, data))
        cam.location = loc
        abx.look_at(cam, target)
        cams.append(cam)
    images, labels = [], []
    for cam in cams:
        images.append(abx.render(scene, abx.PREVIEW_DIR / f"shells_{cam.name}.png", cam))
        labels.append(cam.name.replace("_", " ") + (" (left: climbing, frame 4 of 8; right: done)" if cam.name.startswith("armor_f") else ""))
    abx.contact_sheet(images, 3, abx.PREVIEW_DIR / "shells.jpg", labels)
    for p in images:
        Path(p).unlink()
    abx.save_blend("shells")


if __name__ == "__main__":
    build()
