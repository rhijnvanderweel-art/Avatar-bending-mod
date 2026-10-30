"""The engine behind build_statues.py: carved stone statues as Minecraft box models (decision 115).

A statue is a list of parts in texel coordinates (16 texels per block, origin at the centre of the feet, y up, facing
+z): axis-aligned boxes, plus a few stepped shapes (ellipsoids, limbs) given as cell masks. Every part carries a tag
that tells its painter what it is (skin, cloth, hair, fur, armour, wood, ...). The parts are united on the texel grid
(a later part wins where two overlap), and the visible surface of that union is split into rectangles, one part per
rectangle, the way build_props.py removes and cuts hidden box faces. So no two faces ever lie on top of each other.

Each rectangle gets its own spot in one atlas (16 texels per block, power-of-two size) and is painted texel by texel
from where the texel sits on the statue: the painter gives a stone tone and a relief height (folds, strands, incised
lines, carved features); a shading pass lights the relief from the upper left, adds the stone's own grain, a voxel
ambient occlusion and a bevel on convex edges, and snaps the result to the stone's ten-tone palette. A second atlas
with the same layout holds the additive glow (eyes, a gem), black wherever nothing glows.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import abx  # noqa: E402
import build_props as bp  # noqa: E402

import bpy  # noqa: E402
import numpy as np  # noqa: E402

NORMALS = bp.NORMALS
AXIS = {"+x": (0, 1), "-x": (0, -1), "+y": (1, 1), "-y": (1, -1), "+z": (2, 1), "-z": (2, -1)}
LIGHT = np.array((-0.62, 0.62, 0.48)) / np.linalg.norm((-0.62, 0.62, 0.48))
RIM_LIGHT = np.array((-0.5, 0.85, 0.45)) / np.linalg.norm((-0.5, 0.85, 0.45))
RELIEF = 2.8      # tones per unit of relief slope
AO_GAIN = 3.3     # tones taken off a fully occluded texel
AO_REACH = 14     # texels an occlusion ray looks
RIM_GAIN = 0.75   # tones a convex edge gains facing the light (loses facing away)

# Base tones on the ten-step palette (0 darkest .. 9 lightest).
SKIN, CLOTH, CLOTH_DARK, HAIR, TRIM, FUR, WOOD, METAL, PLINTH = 6.3, 5.0, 4.2, 3.5, 5.6, 6.4, 4.3, 4.6, 4.3


def hexes(*codes):
    return np.array([bp.hexcol(c) for c in codes])


# ---------------------------------------------------------------------------------------------------------------------
# Building statues out of parts.

class Part:
    __slots__ = ("lo", "hi", "tag", "mask")

    def __init__(self, lo, hi, tag, mask=None):
        self.lo, self.hi, self.tag, self.mask = lo, hi, tag, mask


class Statue:
    """Parts in texels. {stone} names the section's stone (see STONES)."""

    def __init__(self, sid: str, stone: str):
        self.id = sid
        self.stone = stone
        self.parts: list[Part] = []

    def box(self, lo, hi, tag, **kw) -> Part:
        a, b = np.round(np.asarray(lo, float)).astype(int), np.round(np.asarray(hi, float)).astype(int)
        lo, hi = np.minimum(a, b), np.maximum(a, b)
        assert np.all(lo < hi), (lo, hi, tag.get("kind"))
        t = dict(tag)
        t.update(kw)
        part = Part(tuple(int(v) for v in lo), tuple(int(v) for v in hi), t)
        self.parts.append(part)
        return part

    def sym(self, lo, hi, tag, **kw) -> None:
        """A box and its mirror image across x = 0."""
        self.box(lo, hi, tag, **kw)
        self.box((-hi[0], lo[1], lo[2]), (-lo[0], hi[1], hi[2]), tag, **kw)

    def cells(self, lo, mask: np.ndarray, tag, **kw) -> Part | None:
        """A stepped shape: the cells of {mask} (x, y, z), its first cell at {lo}."""
        if not mask.any():
            return None
        idx = np.nonzero(mask)
        a = np.array([i.min() for i in idx])
        b = np.array([i.max() + 1 for i in idx])
        mask = mask[a[0]:b[0], a[1]:b[1], a[2]:b[2]]
        lo = np.asarray(lo, int) + a
        t = dict(tag)
        t.update(kw)
        part = Part(tuple(int(v) for v in lo), tuple(int(v) for v in lo + np.array(mask.shape)), t, mask.copy())
        self.parts.append(part)
        return part

    def mirror(self, parts) -> None:
        """Adds the mirror images (across x = 0) of {parts}."""
        for p in list(parts):
            if p is None:
                continue
            lo, hi = (-p.hi[0], p.lo[1], p.lo[2]), (-p.lo[0], p.hi[1], p.hi[2])
            self.parts.append(Part(lo, hi, dict(p.tag), None if p.mask is None else p.mask[::-1].copy()))

    def height(self) -> float:
        """Blocks above the feet."""
        return max(p.hi[1] for p in self.parts) / 16


VOID = {"kind": "void"}


def solid(s: Statue, lo, hi, inside, tag, step=1, **kw) -> Part | None:
    """The cells between {lo} and {hi} whose centres pass {inside}(x, y, z) (arrays); with {step} (an int or one
    per axis), decided per block of cells of that size, for coarser steps and fewer faces."""
    lo, hi = np.asarray(lo, int), np.asarray(hi, int)
    st = np.array(step if np.ndim(step) else (step,) * 3, int)
    n = -(-(hi - lo) // st)
    g = np.meshgrid(*[lo[k] + (np.arange(n[k]) + 0.5) * st[k] for k in range(3)], indexing="ij")
    mask = np.asarray(inside(*g), dtype=bool)
    for k in range(3):
        if st[k] > 1:
            mask = mask.repeat(st[k], axis=k)
    return s.cells(lo, mask, tag, **kw)


def rounded(s: Statue, lo, hi, r: float, tag, step=1, **kw) -> Part | None:
    """A box whose vertical edges are rounded off with radius {r} (in steps)."""
    lo, hi = np.asarray(lo, float), np.asarray(hi, float)
    cx, cz = (lo[0] + hi[0]) / 2, (lo[2] + hi[2]) / 2
    hw, hd = (hi[0] - lo[0]) / 2, (hi[2] - lo[2]) / 2

    def inside(x, y, z):
        ax, az = np.abs(x - cx), np.abs(z - cz)
        return (ax <= hw - r) | (az <= hd - r) | ((ax - (hw - r)) ** 2 + (az - (hd - r)) ** 2 <= r * r)
    return solid(s, lo, hi, inside, tag, step, **kw)


def ellipsoid(s: Statue, centre, radii, tag, cut=None, step: int = 1, **kw) -> Part | None:
    """A stepped ellipsoid (radii in texels), in steps of {step} texels; {cut}(x, y, z) -> bool keeps only part."""
    c = np.asarray(centre, float)
    r = np.asarray(radii, float)
    lo = (np.floor((c - r) / step) * step).astype(int)  # on a grid of {step}, so shapes of one statue line up
    hi = np.ceil(c + r).astype(int)
    n = -(-(hi - lo) // step)
    hi = lo + n * step
    g = np.stack(np.meshgrid(*[lo[k] + (np.arange(n[k]) + 0.5) * step for k in range(3)], indexing="ij"), -1)
    inside = (((g - c) / r) ** 2).sum(-1) <= 1.0
    if cut is not None:
        inside &= cut(g[..., 0], g[..., 1], g[..., 2])
    if step > 1:
        inside = inside.repeat(step, 0).repeat(step, 1).repeat(step, 2)
    return s.cells(lo, inside, tag, **kw)


def limb(s: Statue, a, b, size, tag, **kw) -> Part | None:
    """A stepped bar from point {a} to point {b} (texels): the union of boxes of {size} (x, y, z) centred along it."""
    a, b = np.asarray(a, float), np.asarray(b, float)
    size = np.asarray(size, float) if np.ndim(size) else np.array((size,) * 3, float)
    n = max(2, int(np.abs(b - a).max() * 2) + 1)
    lo = np.floor(np.minimum(a, b) - size).astype(int) - 1
    hi = np.ceil(np.maximum(a, b) + size).astype(int) + 1
    mask = np.zeros(hi - lo, dtype=bool)
    for t in np.linspace(0, 1, n):
        p = a + (b - a) * t
        q0 = np.round(p - size / 2).astype(int) - lo
        q1 = q0 + size.astype(int)
        mask[q0[0]:q1[0], q0[1]:q1[1], q0[2]:q1[2]] = True
    return s.cells(lo, mask, tag, **kw)


def taper(s: Statue, y0: int, y1: int, w0: float, w1: float, front0: float, front1: float, back0: float, back1: float,
          tag, step: int = 2, cx: float = 0, **kw) -> None:
    """A stack of boxes from y0 up to y1: half width w, front z and back z each blended from the first value at the
    bottom to the second at the top (a skirt flaring out, a sleeve, a hat's crown)."""
    for y in range(y0, y1, step):
        t = (y + min(step, y1 - y) / 2 - y0) / (y1 - y0)
        w = w0 + (w1 - w0) * t
        zf = front0 + (front1 - front0) * t
        zb = back0 + (back1 - back0) * t
        s.box((round(cx - w), y, round(zb)), (round(cx + w), min(y + step, y1), round(zf)), tag, **kw)


def disc_y(s: Statue, cx, y0, y1, cz, r, tag, rz=None, **kw) -> Part | None:
    """A stepped round (or oval) slab, axis vertical."""
    rz = r if rz is None else rz
    lo = np.array((math.floor(cx - r), y0, math.floor(cz - rz)))
    hi = np.array((math.ceil(cx + r), y1, math.ceil(cz + rz)))
    x = np.arange(lo[0], hi[0]) + 0.5
    z = np.arange(lo[2], hi[2]) + 0.5
    inside = ((x[:, None] - cx) / r) ** 2 + ((z[None, :] - cz) / rz) ** 2 <= 1.0
    mask = np.repeat(inside[:, None, :], y1 - y0, axis=1)
    return s.cells(lo, mask, tag, **kw)


def plate_z(s: Statue, lo_xy, mask2d: np.ndarray, z0: int, z1: int, tag, **kw) -> Part | None:
    """A flat shape facing +z: the cells of a 2D mask (rows from the top, columns along +x) from z0 to z1."""
    h, w = mask2d.shape
    m = mask2d[::-1].T  # (x, y) with y up
    mask = np.repeat(m[:, :, None], z1 - z0, axis=2)
    return s.cells((lo_xy[0], lo_xy[1], z0), mask, tag, **kw)


def plate_x(s: Statue, lo_zy, mask2d: np.ndarray, x0: int, x1: int, tag, **kw) -> Part | None:
    """A flat shape facing +x: a 2D mask (rows from the top, columns along +z) from x0 to x1."""
    m = mask2d[::-1].T  # (z, y)
    mask = np.repeat(m.T[None, :, :], x1 - x0, axis=0)  # (x, y, z)
    return s.cells((x0, lo_zy[1], lo_zy[0]), mask, tag, **kw)


# ---------------------------------------------------------------------------------------------------------------------
# The union on the texel grid and its surface.

def voxelize(statue: Statue):
    lo = np.min([p.lo for p in statue.parts], axis=0) - 2
    hi = np.max([p.hi for p in statue.parts], axis=0) + 2
    grid = np.full(hi - lo, -1, dtype=np.int32)
    for i, p in enumerate(statue.parts):
        sl = tuple(slice(a - o, b - o) for a, b, o in zip(p.lo, p.hi, lo))
        value = -1 if p.tag.get("kind") == "void" else i
        if p.mask is None:
            grid[sl] = value
        else:
            view = grid[sl]
            view[p.mask] = value
    return grid, lo


def surface(grid: np.ndarray, lo: np.ndarray):
    """(corners in texels, direction, part index) of the rectangles that cover the union's visible surface."""
    occ = grid >= 0
    faces = []
    for d in NORMALS:
        a, sgn = AXIS[d]
        nb = np.roll(grid, -sgn, axis=a)
        vis = occ & (nb < 0)
        V = np.moveaxis(vis, a, 0)
        G = np.moveaxis(grid, a, 0)
        other = [ax for ax in range(3) if ax != a]
        for k in np.nonzero(V.any(axis=(1, 2)))[0]:
            ids = np.where(V[k], G[k], -1)
            for pid in np.unique(ids[ids >= 0]):
                m = ids == pid
                rr, cc = np.nonzero(m)
                r0, c0 = rr.min(), cc.min()
                sub = m[r0:rr.max() + 1, c0:cc.max() + 1]
                for ra, ca, rb, cb in bp.rectangles(sub):
                    cl, ch = [0, 0, 0], [0, 0, 0]
                    cl[a], ch[a] = k, k + 1
                    cl[other[0]], ch[other[0]] = r0 + ra, r0 + rb
                    cl[other[1]], ch[other[1]] = c0 + ca, c0 + cb
                    wl, wh = np.array(cl) + lo, np.array(ch) + lo
                    faces.append((np.array(bp.face_corners(wl, wh, d), float), d, int(pid)))
    return faces


# ---------------------------------------------------------------------------------------------------------------------
# Painting. A Face holds one rectangle's texels with a ring of one texel round it (so relief slopes run on across
# rectangle borders); painters add to its tone and height.

def hash3(c: np.ndarray, seed: int = 0) -> np.ndarray:
    """A random value in [0, 1) per integer cell."""
    c = c.astype(np.int64)
    h = (c[..., 0] * 73856093) ^ (c[..., 1] * 19349663) ^ (c[..., 2] * 83492791) ^ (seed * 2654435761)
    h = (h ^ (h >> 13)) * 1274126177
    return ((h ^ (h >> 16)) & 0xFFFF) / 65536.0


class Face:
    def __init__(self, corners, d: str, part: Part, w: int, h: int):
        self.d = d
        self.n = np.array(NORMALS[d], float)
        across = (corners[2] - corners[3]) / w
        down = (corners[0] - corners[3]) / h
        i = np.arange(-1, w + 1) + 0.5
        j = np.arange(-1, h + 1) + 0.5
        self.P = corners[3] + across * i[None, :, None] + down * j[:, None, None]
        self.Q = self.P - self.n * 0.5
        self.cell = np.floor(self.Q).astype(int)
        self.x, self.y, self.z = self.Q[..., 0], self.Q[..., 1], self.Q[..., 2]
        self.U = across / np.linalg.norm(across)
        self.V = -down / np.linalg.norm(down)
        self.part = part
        self.tag = part.tag
        shape = self.x.shape
        self.tone = np.zeros(shape)
        self.h = np.zeros(shape)
        self.pal = np.zeros(shape, dtype=int)
        self.glow = np.zeros(shape + (3,))
        self.smooth = np.zeros(shape)  # 1 = polished: no grain
        self.side = d in ("+x", "-x")
        self.top = d in ("+y", "-y")

    @property
    def u(self) -> np.ndarray:
        """The horizontal coordinate along the face: x on front, back and top faces, z on the sides."""
        return self.z if self.side else self.x

    def local(self):
        """(column, row) of each texel on its part's bounding box face, seen from outside (rows from the top)."""
        (x0, y0, z0), (x1, y1, z1) = self.part.lo, self.part.hi
        x, y, z = self.cell[..., 0], self.cell[..., 1], self.cell[..., 2]
        row = y1 - 1 - y
        return {
            "+z": (x - x0, row), "-z": (x1 - 1 - x, row), "+x": (z1 - 1 - z, row), "-x": (z - z0, row),
            "+y": (x - x0, z - z0), "-y": (x - x0, z1 - 1 - z),
        }[self.d]

    def incise(self, mask, depth: float = 1.0, dark: float = 0.9) -> None:
        self.h[mask] -= depth
        self.tone[mask] -= dark

    def raise_(self, mask, height: float = 1.0, light: float = 0.25) -> None:
        self.h[mask] += height
        self.tone[mask] += light


def k_plain(F: Face) -> None:
    F.tone += F.tag.get("tone", CLOTH)


def k_skin(F: Face) -> None:
    F.tone += F.tag.get("tone", SKIN)
    F.smooth += 0.7


def k_cloth(F: Face) -> None:
    """Cloth: carved creases running down, irregularly spaced, each starting at its own height and deepening towards
    the hem (the garment's lower edge, or {fbot}); raised hems, incised lines."""
    t = F.tag
    F.tone += t.get("tone", CLOTH)
    if not F.top and t.get("amp", 1.1) > 0.3:
        sp = t.get("sp", 7.0) * 1.3
        amp = t.get("amp", 1.1) * 1.5
        top = t.get("ftop", F.part.hi[1])
        bot = t.get("fbot", F.part.lo[1])
        seed = t.get("seed", 0) + (1 if F.side else 0) + (2 if F.d in ("-z", "-x") else 0)
        u = F.u + t.get("phase", 0.0) + 2.5 * bp.fbm(np.stack([F.u * 0.04, F.y * 0.02, np.full(F.u.shape, seed * 3.7)], -1), 2)
        k = np.floor(u / sp)
        kk = np.stack([k, k * 0 + seed, k * 0], -1)
        off = (hash3(kk, 21) - 0.5) * 0.5 * sp
        d = (u / sp - k - 0.5) * sp - off
        start = bot + (top - bot) * (0.35 + 0.65 * hash3(kk, 22))
        env = np.clip((start - F.y) / 8.0, 0, 1) * np.clip(0.5 + (top - F.y) / max(1.0, top - bot), 0.5, 1.0)
        crease = np.clip(1 - np.abs(d) / 1.7, 0, 1)
        F.h -= amp * env * crease
        F.tone -= 0.5 * env * (np.abs(d) < 0.5)
    for y0, y1 in t.get("hems", ()):
        band = (F.y >= y0) & (F.y < y1)
        F.raise_(band, 0.9, 0.35)
        edge = band & ((F.y < y0 + 1) | (F.y >= y1 - 1))
        F.tone[edge & (F.y < y0 + 1)] -= 0.5
    for y0 in t.get("lines", ()):
        F.incise((F.y >= y0) & (F.y < y0 + 1), 0.8, 0.9)


def k_hair(F: Face) -> None:
    """Hair: fine strands with broader locks; strands run front to back on top faces."""
    t = F.tag
    F.tone += t.get("tone", HAIR)
    if F.top:
        u = F.x if t.get("flow", "back") == "back" else F.z
    elif t.get("flow") == "across":
        u = F.y
    else:
        u = F.u
    seed = t.get("seed", 0)
    wob = bp.fbm(np.stack([u * 0.05, F.y * 0.04, np.full(u.shape, seed + 1.3)], -1), 3)
    F.h += 0.75 * np.sin(2 * math.pi * u / t.get("strand", 3.2) + 2.2 * wob)
    F.tone += 0.55 * np.sin(2 * math.pi * u / 10.5 + 4 * wob + seed)


def k_fur(F: Face) -> None:
    t = F.tag
    F.tone += t.get("tone", FUR)
    c = np.floor(F.Q / np.array((2.0, 3.0, 2.0)))
    r = hash3(c, 7)
    F.h += r * 1.4
    F.tone += (r - 0.5) * 0.9
    tip = hash3(np.floor(F.Q), 8) < 0.12
    F.tone[tip] -= 0.8


def k_wood(F: Face) -> None:
    """A staff or shaft: grain along the box's long axis."""
    t = F.tag
    F.tone += t.get("tone", WOOD)
    ext = np.array(F.part.hi) - np.array(F.part.lo)
    long_axis = int(np.argmax(ext))
    across = [a for a in range(3) if a != long_axis and abs(F.n[a]) < 0.5][0]
    u = F.Q[..., across]
    v = F.Q[..., long_axis]
    wob = bp.fbm(np.stack([u * 0.2, v * 0.03, np.full(u.shape, 2.0)], -1), 2)
    F.h += 0.5 * np.sin(2 * math.pi * u / 2.2 + 3 * wob)


def k_scales(F: Face) -> None:
    """Armour of overlapping plates in rows (lamellar): each row lit along its face, a shadow under its lower edge,
    seams staggered row by row, a rivet on each plate."""
    t = F.tag
    F.tone += t.get("tone", METAL)
    rh = t.get("rh", 4)
    cw = t.get("cw", 5)
    y = F.y - t.get("y0", 0)
    row = np.floor(y / rh)
    fy = y / rh - row
    if F.top:
        return
    F.h += (1 - fy) * 0.9
    F.tone[fy > 1 - 1.0 / rh] -= 0.6
    u = F.u + (row % 2) * cw / 2
    seam = np.abs(((u + 0.5) % cw) - 0.5) < 0.5
    F.incise(seam, 0.6, 0.7)
    rivet = (np.abs((u % cw) - cw / 2) < 0.6) & (np.abs(fy - 0.5) < 0.5 / rh + 0.01)
    F.tone[rivet] += 1.4


def k_metal(F: Face) -> None:
    F.tone += F.tag.get("tone", METAL)
    F.smooth += 0.6


def k_gem(F: Face) -> None:
    t = F.tag
    F.pal[:] = 1
    F.tone += t.get("tone", 5.5)
    F.smooth += 1.0
    if t.get("glow") is not None:
        F.glow[:] = t["glow"]


def k_stone(F: Face) -> None:
    F.tone += F.tag.get("tone", PLINTH)


PAINTERS = {"plain": k_plain, "skin": k_skin, "cloth": k_cloth, "hair": k_hair, "fur": k_fur, "wood": k_wood,
            "scales": k_scales, "metal": k_metal, "gem": k_gem, "stone": k_stone}


# ---------------------------------------------------------------------------------------------------------------------
# Faces drawn as pixel art. Templates are rows of characters from the top of a head's front face; each character is
# a tone change on the skin (and a glow, for the eyes).

FACE_TOKENS = {
    ".": (0.0, 0.0), " ": (0.0, 0.0), "'": (0.7, 0.0), "+": (1.4, 0.0), "*": (2.3, 0.0),
    ",": (-0.8, 0.0), "-": (-1.6, 0.0), "=": (-2.6, 0.0), "#": (-3.6, 0.0), "@": (-4.6, 0.0),
    "w": (1.8, 0.8), "o": (-3.0, 1.0), "p": (-4.4, 1.0), "h": (2.6, 1.0), "l": (-2.8, 0.55),
}


def apply_template(F: Face, rows, anchor, glow_rgb=(0.82, 0.92, 1.0), tokens=None) -> None:
    """Draws a template on a front (+z) face, its top-left texel at x = anchor[0], just under y = anchor[1]."""
    tok = dict(FACE_TOKENS)
    if tokens:
        tok.update(tokens)
    tc = F.cell[..., 0] - anchor[0]
    tr = anchor[1] - 1 - F.cell[..., 1]
    h, w = len(rows), max(len(r) for r in rows)
    inside = (tr >= 0) & (tr < h) & (tc >= 0) & (tc < w)
    grid_t = np.zeros((h, w))
    grid_g = np.zeros((h, w))
    grid_h = np.zeros((h, w))
    for r, line in enumerate(rows):
        for c, ch in enumerate(line):
            v = tok.get(ch, (0.0, 0.0))
            grid_t[r, c] = v[0]
            grid_g[r, c] = v[1]
            grid_h[r, c] = v[2] if len(v) > 2 else 0.0
    rr, cc = np.clip(tr, 0, h - 1), np.clip(tc, 0, w - 1)
    F.tone += np.where(inside, grid_t[rr, cc], 0.0)
    F.h += np.where(inside, grid_h[rr, cc], 0.0)
    g = np.where(inside, grid_g[rr, cc], 0.0)
    F.glow += g[..., None] * np.asarray(glow_rgb)[None, None, :]
    F.smooth += np.where(inside & (grid_t[rr, cc] != 0), 0.8, 0.0)


# ---------------------------------------------------------------------------------------------------------------------
# Stones: ten-tone palettes and their grain.

STONES = {
    # pale cream sandstone, warm shadows, bedded in thin strata
    "air": dict(pal=hexes("3b2b1f", "56412f", "715942", "8c7356", "a78d6c", "bea482", "d2ba97", "e1cdaa", "ecdcbd", "f7eed6"),
                grain="sandstone"),
    # blue-grey stone with faint pale veins
    "water": dict(pal=hexes("1a2028", "27313c", "36434f", "475664", "5a6a79", "6e7f8f", "8394a4", "99aab8", "b2c1cd", "ccd9e2"),
                  grain="slate"),
    # dark red granite, speckled black and pale
    "fire": dict(pal=hexes("1a0a09", "2c100e", "421612", "581d17", "6e251d", "853024", "9a3d2e", "ae4d3b", "c2614d", "d67c66"),
                 grain="granite"),
    # green-grey jade, clouded, with pale veins
    "earth": dict(pal=hexes("17231c", "223429", "2d4637", "395845", "466a53", "557c62", "678f74", "7ba288", "94b69f", "b1ceba"),
                  grain="jade"),
}
# accent palettes, indexed by Face.pal: 1 = the red gem
ACCENTS = {1: hexes("2a0505", "4a0808", "6e0d0b", "951611", "b9221a", "d83a2a", "ee5a40", "fb8463", "ffb293", "ffe0cf")}


def grain(kind: str, P: np.ndarray, cell: np.ndarray):
    """(smooth, speck): a slow variation that shifts whole areas by part of a tone, and sparse single-texel specks
    (whole tones) that survive the snapping to the palette as the stone's grain."""
    r = hash3(cell, 3)
    if kind == "sandstone":
        y = P[..., 1] + 4.0 * bp.fbm(P * 0.02, 3)
        smooth = 0.32 * np.sin(y * 0.36) + 0.18 * np.sin(y * 0.13 + 1.0)
        bed = np.where(np.abs((y % 23.0) - 11.5) > 11.0, -0.7, 0.0)
        speck = np.where(r < 0.035, -1.0, np.where(r > 0.975, 0.9, 0.0))
        return smooth + bed, speck
    if kind == "slate":
        smooth = 0.4 * bp.fbm(P * np.array((0.03, 0.012, 0.03)), 3)
        vein = 1 - bp.smoothstep(0.0, 0.03, np.abs(bp.fbm(P * 0.02 + 9.0, 3)))
        speck = np.where(r < 0.03, -0.9, np.where(r > 0.98, 0.9, 0.0))
        return smooth + vein * 0.9, speck
    if kind == "granite":
        smooth = 0.3 * bp.fbm(P * 0.04, 2)
        speck = np.where(r < 0.075, -1.4, np.where(r > 0.95, 1.2, 0.0))
        return smooth, speck
    if kind == "jade":
        smooth = 0.45 * bp.fbm(P * 0.03, 3)
        vein = 1 - bp.smoothstep(0.0, 0.035, np.abs(bp.fbm(P * 0.02 + 4.0, 4)))
        speck = np.where(r < 0.02, -0.8, np.where(r > 0.985, 0.8, 0.0))
        return smooth + vein * 1.1, speck
    return np.zeros(P.shape[:-1]), np.zeros(P.shape[:-1])


# ---------------------------------------------------------------------------------------------------------------------
# Shading: occlusion, bevels, quantising.

def _hemisphere(n, k: int = 24) -> np.ndarray:
    i = np.arange(k) + 0.5
    r = np.sqrt(i / k)
    phi = i * math.pi * (3 - math.sqrt(5))
    loc = np.stack([r * np.cos(phi), r * np.sin(phi), np.sqrt(1 - r * r)], -1)
    n = np.asarray(n, float)
    t = np.cross(n, (0, 1, 0) if abs(n[1]) < 0.9 else (1, 0, 0))
    t /= np.linalg.norm(t)
    b = np.cross(n, t)
    return loc[:, 0, None] * t + loc[:, 1, None] * b + loc[:, 2, None] * n


DIRS = {d: _hemisphere(n) for d, n in NORMALS.items()}


def occupied(occ: np.ndarray, lo: np.ndarray, pts: np.ndarray) -> np.ndarray:
    q = np.floor(pts).astype(int) - lo
    inb = np.all((q >= 0) & (q < np.array(occ.shape)), axis=-1)
    out = np.zeros(q.shape[:-1], dtype=bool)
    qq = q[inb]
    out[inb] = occ[qq[..., 0], qq[..., 1], qq[..., 2]]
    return out


def occlusion(F: Face, occ, lo, inner) -> np.ndarray:
    pts = (F.P[inner] + F.n * 0.5).reshape(-1, 3)
    dirs = DIRS[F.d]
    alive = np.ones((len(pts), len(dirs)), dtype=bool)
    shade = np.zeros((len(pts), len(dirs)))
    for s in range(1, AO_REACH + 1):
        hit = occupied(occ, lo, pts[:, None, :] + dirs[None] * s) & alive
        shade[hit] = 1.0 - (s - 1) / AO_REACH
        alive &= ~hit
    return (1 - shade.mean(axis=1)).reshape(F.P[inner].shape[:-1])


def bevel(F: Face, occ, lo, inner) -> np.ndarray:
    Q = F.Q[inner]
    out = np.zeros(Q.shape[:-1])
    for D in (F.U, -F.U, F.V, -F.V):
        open_ = ~occupied(occ, lo, Q + D)
        out += np.where(open_, float(D @ RIM_LIGHT), 0.0)
    return out * RIM_GAIN


def finish(F: Face, stone: dict, occ, lo):
    """The face's texels as sRGB colours (h, w, 3) and its glow (h, w, 3)."""
    inner = (slice(1, -1), slice(1, -1))
    H = F.h
    dhdu = (H[1:-1, 2:] - H[1:-1, :-2]) / 2
    dhdv = (H[:-2, 1:-1] - H[2:, 1:-1]) / 2
    slope = -(dhdu * float(F.U @ LIGHT) + dhdv * float(F.V @ LIGHT))
    tone = F.tone[inner] + RELIEF * slope
    smooth = np.clip(F.smooth[inner], 0, 1)
    slow, speck = grain(stone["grain"], F.P[inner], F.cell[inner])
    tone = tone + slow * (1 - 0.5 * smooth) + speck * (1 - smooth)
    tone = tone - AO_GAIN * (1 - occlusion(F, occ, lo, inner))
    tone = tone + bevel(F, occ, lo, inner)
    idx = np.clip(np.round(tone), 0, 9).astype(int)
    pal = F.pal[inner]
    rgb = stone["pal"][idx]
    for k, accent in ACCENTS.items():
        sel = pal == k
        rgb[sel] = accent[idx[sel]]
    return rgb, np.clip(F.glow[inner], 0, 1)


# ---------------------------------------------------------------------------------------------------------------------
# Atlas, mesh and export.

ATLAS_SIZES = ((64, 64), (128, 64), (128, 128), (256, 128), (256, 256), (512, 256), (512, 512), (1024, 512), (1024, 1024))


def realize(statue: Statue, png: Path, glow_png: Path | None, extra_painters=None):
    """Paints the statue into its atlas (and glow atlas) and returns a flat-shaded Blender object in blocks, with
    (rectangles, atlas size)."""
    grid, lo = voxelize(statue)
    occ = grid >= 0
    faces = surface(grid, lo)
    sizes = [(int(round(np.linalg.norm(c[1] - c[0]))), int(round(np.linalg.norm(c[3] - c[0])))) for c, _, _ in faces]
    for w, h in ATLAS_SIZES:
        pos, used = bp.skyline_pack(sizes, w)
        if used <= h and max(s[0] for s in sizes) <= w:
            break
    else:
        raise RuntimeError(f"{statue.id}: the faces do not fit a 1024 x 1024 atlas")
    stone = STONES[statue.stone]
    painters = dict(PAINTERS)
    if extra_painters:
        painters.update(extra_painters)
    img = np.zeros((h, w, 3)) + stone["pal"][1]
    glow = np.zeros((h, w, 3))
    verts, quads, uvs = [], [], []
    for (c, d, pid), (u, v), (fw, fh) in zip(faces, pos, sizes):
        part = statue.parts[pid]
        F = Face(c, d, part, fw, fh)
        painters[part.tag.get("kind", "plain")](F)
        for fx in part.tag.get("fx", ()):
            fx(F)
        rgb, g = finish(F, stone, occ, lo)
        img[v:v + fh, u:u + fw] = rgb
        glow[v:v + fh, u:u + fw] = g
        base = len(verts)
        verts.extend(bp.bl(*(corner / 16)) for corner in c)
        quads.append((base, base + 1, base + 2, base + 3))
        uvs.extend(((u / w, 1 - (v + fh) / h), ((u + fw) / w, 1 - (v + fh) / h), ((u + fw) / w, 1 - v / h), (u / w, 1 - v / h)))
    from PIL import Image
    png.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray((np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8), "RGB").save(png, optimize=True)
    if glow_png is not None:
        Image.fromarray((np.clip(glow, 0, 1) * 255 + 0.5).astype(np.uint8), "RGB").save(glow_png, optimize=True)
    mesh = bpy.data.meshes.new("statue_" + statue.id)
    mesh.from_pydata(verts, [], quads)
    layer = mesh.uv_layers.new(name="UVMap")
    for poly in mesh.polygons:
        poly.use_smooth = False
        for li in poly.loop_indices:
            layer.data[li].uv = uvs[mesh.loops[li].vertex_index]
    obj = abx.link(bpy.data.objects.new("statue_" + statue.id, mesh))
    idx = np.nonzero(occ)
    extent = (tuple(int(i.min()) + int(o) for i, o in zip(idx, lo)), tuple(int(i.max()) + 1 + int(o) for i, o in zip(idx, lo)))
    return obj, len(faces), (w, h), extent
