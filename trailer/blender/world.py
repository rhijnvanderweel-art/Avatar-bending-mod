"""The voxel world of the trailer: a forest path leading to an open clearing with a pond and a rocky ridge.

Generation is numpy only (World). Meshing turns the voxels into a few big meshes with only the visible faces, texture
atlas UVs and Minecraft-style corner ambient occlusion baked into a colour attribute ("ao"). Plants are crossed quads.
"""
from __future__ import annotations

import math

import numpy as np

from common import (BOUNDS, ZMIN, ZMAX, PATH_LINE, PATH_HALF_W, CLEARING_C, CLEARING_R, POND_C, POND_R, WATER_Z,
                    RIDGE_C, RIDGE_TOP, TEXTURES)

AIR, GRASS, DIRT, PATH, STONE, COBBLE, MOSSY, OAK_LOG, BIRCH_LOG, OAK_LEAVES, BIRCH_LEAVES, SAND, CLAY, COARSE, WATER = range(15)
LEAVES = (OAK_LEAVES, BIRCH_LEAVES)

# atlas tile names, in order
TILES = ["grass_top", "grass_side", "dirt", "path_top", "path_side", "stone", "cobblestone", "mossy_cobblestone",
         "oak_log", "oak_log_top", "birch_log", "birch_log_top", "oak_leaves", "birch_leaves", "sand", "clay",
         "coarse_dirt", "short_grass", "fern", "poppy", "dandelion", "daisy", "cornflower", "allium", "water", "ice"]
ATLAS_COLS = 8

# block -> (top, side, bottom) tile names
FACES = {
    GRASS: ("grass_top", "grass_side", "dirt"),
    DIRT: ("dirt", "dirt", "dirt"),
    PATH: ("path_top", "path_side", "dirt"),
    STONE: ("stone", "stone", "stone"),
    COBBLE: ("cobblestone", "cobblestone", "cobblestone"),
    MOSSY: ("mossy_cobblestone", "mossy_cobblestone", "mossy_cobblestone"),
    OAK_LOG: ("oak_log_top", "oak_log", "oak_log_top"),
    BIRCH_LOG: ("birch_log_top", "birch_log", "birch_log_top"),
    OAK_LEAVES: ("oak_leaves",) * 3,
    BIRCH_LEAVES: ("birch_leaves",) * 3,
    SAND: ("sand",) * 3,
    CLAY: ("clay",) * 3,
    COARSE: ("coarse_dirt",) * 3,
}

PLANTS = ["short_grass", "fern", "poppy", "dandelion", "daisy", "cornflower", "allium"]


def value_noise(x, y, scale, seed):
    """Smooth 2D value noise in -1..1 on numpy arrays."""
    r = np.random.default_rng(seed)
    g = r.uniform(-1, 1, (256, 256))
    fx, fy = x / scale + 64, y / scale + 64
    x0, y0 = np.floor(fx).astype(int), np.floor(fy).astype(int)
    tx, ty = fx - x0, fy - y0
    tx = tx * tx * (3 - 2 * tx)
    ty = ty * ty * (3 - 2 * ty)
    a = g[y0 % 256, x0 % 256] * (1 - tx) + g[y0 % 256, (x0 + 1) % 256] * tx
    b = g[(y0 + 1) % 256, x0 % 256] * (1 - tx) + g[(y0 + 1) % 256, (x0 + 1) % 256] * tx
    return a * (1 - ty) + b * ty


def poly_dist(px, py, line):
    L = np.array(line)
    a, b = L[:-1], L[1:]
    best = np.full(px.shape, 1e9)
    for (ax, ay), (bx, by) in zip(a, b):
        dx, dy = bx - ax, by - ay
        L2 = dx * dx + dy * dy
        t = np.clip(((px - ax) * dx + (py - ay) * dy) / max(L2, 1e-9), 0, 1)
        d = np.hypot(px - (ax + dx * t), py - (ay + dy * t))
        best = np.minimum(best, d)
    return best


class World:
    def __init__(self, seed=7):
        self.seed = seed
        x0, x1, y0, y1 = BOUNDS
        self.x0, self.y0, self.z0 = x0, y0, ZMIN
        self.nx, self.ny, self.nz = x1 - x0, y1 - y0, ZMAX - ZMIN
        self.B = np.zeros((self.nx, self.ny, self.nz), np.uint8)
        self.plants = []      # (x, y, z, kind)
        self.path_blocks = set()
        self.rng = np.random.default_rng(seed)
        self._generate()

    # -------------------------------------------------------------- helpers
    def idx(self, x, y, z):
        return x - self.x0, y - self.y0, z - self.z0

    def get(self, x, y, z):
        i, j, k = self.idx(x, y, z)
        if 0 <= i < self.nx and 0 <= j < self.ny and 0 <= k < self.nz:
            return int(self.B[i, j, k])
        return AIR

    def set(self, x, y, z, b, replace=True):
        i, j, k = self.idx(x, y, z)
        if 0 <= i < self.nx and 0 <= j < self.ny and 0 <= k < self.nz:
            if replace or self.B[i, j, k] == AIR:
                self.B[i, j, k] = b

    def top(self, x, y):
        """z of the top surface of the column (block top), ignoring leaves and logs."""
        i, j = x - self.x0, y - self.y0
        if not (0 <= i < self.nx and 0 <= j < self.ny):
            return 0
        return int(self.H[i, j])

    def ground_z(self, x: float, y: float) -> float:
        """Height a character's feet rest at, at a world position (path blocks are 15/16 high)."""
        xi, yi = int(math.floor(x)), int(math.floor(y))
        h = self.top(xi, yi)
        if self.get(xi, yi, h - 1) == PATH:
            return h - 1 / 16
        return float(h)

    # -------------------------------------------------------------- generation
    def _generate(self):
        r = self.rng
        xs = np.arange(self.nx) + self.x0 + 0.5
        ys = np.arange(self.ny) + self.y0 + 0.5
        X, Y = np.meshgrid(xs, ys, indexing="ij")
        self.X, self.Y = X, Y
        dpath = poly_dist(X, Y, PATH_LINE)
        self.dpath = dpath
        ell = np.sqrt(((X - CLEARING_C[0]) / CLEARING_R[0]) ** 2 + ((Y - CLEARING_C[1]) / CLEARING_R[1]) ** 2)
        self.ell = ell

        raw = 1.6 * value_noise(X, Y, 22, self.seed) + 0.9 * value_noise(X, Y, 9, self.seed + 1) + 0.6
        f_path = np.clip((dpath - 3.0) / 7.0, 0, 1)
        f_clear = np.clip((ell - 0.92) / 0.35, 0, 1)
        f = np.minimum(f_path, f_clear)
        H = raw * f
        # the clearing has a very gentle swell
        H += (1 - f_clear) * 0.45 * value_noise(X, Y, 14, self.seed + 4)
        # ridge on the north edge
        rd = np.hypot((X - RIDGE_C[0]) / 7.5, (Y - RIDGE_C[1]) / 5.5)
        ridge = (RIDGE_TOP + 0.6) * np.clip(1 - rd ** 2, 0, 1) ** 0.6 + 0.8 * value_noise(X, Y, 3, self.seed + 5) * (rd < 1)
        H = np.maximum(H, ridge)
        # gentle hills far out on the east and west so the skyline is not flat
        far = np.clip((np.abs(X - 2) - 40) / 30, 0, 1)
        H += far * (2.5 + 2.5 * value_noise(X, Y, 18, self.seed + 6))
        H = np.round(H).astype(int)
        # pond
        pond = ((X - POND_C[0]) / POND_R[0]) ** 2 + ((Y - POND_C[1]) / POND_R[1]) ** 2
        pond_noise = 0.12 * value_noise(X, Y, 2.5, self.seed + 7)
        self.pond_mask = pond + pond_noise < 1.0
        deep = pond + pond_noise < 0.45
        H[self.pond_mask] = -1
        H[deep] = -2
        self.H = H
        nz = self.nz

        for i in range(self.nx):
            for j in range(self.ny):
                h = H[i, j]
                kz = h - self.z0          # index of first air above surface
                lo = max(0, kz - 4)
                self.B[i, j, lo:kz] = DIRT
                x, y = X[i, j], Y[i, j]
                if rd[i, j] < 1.0 and h >= 2:
                    # rocky outcrop: stone body, moss and cobble, grass on gentle tops
                    for k in range(lo, kz):
                        v = r.random()
                        self.B[i, j, k] = STONE if v < 0.55 else (MOSSY if v < 0.8 else COBBLE)
                    if r.random() < 0.55:
                        self.B[i, j, kz - 1] = GRASS
                    continue
                if self.pond_mask[i, j]:
                    self.B[i, j, kz - 1] = SAND if r.random() < 0.5 else CLAY
                    for k in range(kz, -self.z0):
                        self.B[i, j, k] = WATER
                    continue
                top = GRASS
                if dpath[i, j] < PATH_HALF_W + 0.45 * value_noise(x, y, 3, self.seed + 8) and ell[i, j] > 0.35:
                    top = PATH
                elif dpath[i, j] < PATH_HALF_W + 1.2 and r.random() < 0.18 and ell[i, j] > 0.35:
                    top = COARSE
                elif pond[i, j] < 1.6 and r.random() < 0.7:
                    top = SAND if pond[i, j] < 1.25 else GRASS
                elif value_noise(x, y, 6, self.seed + 9) > 0.62 and ell[i, j] > 1.1:
                    top = COARSE
                self.B[i, j, kz - 1] = top
                if top == PATH:
                    self.path_blocks.add((i, j))
        self._trees()
        self._trim_path()
        self._rocks()
        self._plants()

    def _tree(self, x, y, kind, h=None, big=False):
        r = self.rng
        base = self.top(x, y)
        log = OAK_LOG if kind == "oak" else BIRCH_LOG
        leaf = OAK_LEAVES if kind == "oak" else BIRCH_LEAVES
        if h is None:
            h = int(r.integers(4, 7)) if kind == "oak" else int(r.integers(5, 8))
        if big:
            h += 2
        if not hasattr(self, "tree_info"):
            self.tree_info = []
        self.tree_info.append((x, y, base, h, big, kind))
        # the block under the trunk becomes dirt
        self.set(x, y, base - 1, DIRT)
        if big:
            cz = base + h - 1
            for dx in range(-3, 4):
                for dy in range(-3, 4):
                    for dz in range(-2, 3):
                        d = (dx * dx) / 9.5 + (dy * dy) / 9.5 + (dz * dz) / 5.0
                        if d < 1.0 and (d < 0.75 or r.random() < 0.6):
                            self.set(x + dx, y + dy, cz + dz, leaf, replace=False)
        else:
            for dz in range(-3, 1):
                rad = 2 if dz <= -2 else 1
                for dx in range(-rad, rad + 1):
                    for dy in range(-rad, rad + 1):
                        corner = abs(dx) == rad and abs(dy) == rad
                        if corner and (dz == 0 or r.random() < 0.5):
                            continue
                        self.set(x + dx, y + dy, base + h + dz, leaf, replace=False)
        for k in range(h):
            self.set(x, y, base + k, log)

    def _trees(self):
        r = self.rng
        pts = []
        tries = 26000
        cand = r.uniform(0, 1, (tries, 2))
        for cx, cy in cand:
            x = int(self.x0 + 2 + cx * (self.nx - 4))
            y = int(self.y0 + 2 + cy * (self.ny - 4))
            i, j = x - self.x0, y - self.y0
            if self.dpath[i, j] < 3.6 or self.ell[i, j] < 1.07 or self.pond_mask[i, j]:
                continue
            if abs(x - 2) < 7 and -139 < y < -122:     # keep the camera tree's view open; it is placed by hand
                continue
            if -131 < y < -106 and self.dpath[i, j] < 7.5:     # room for the title over the path
                continue
            if 28 < y < 52 and abs(x - RIDGE_C[0]) < 11:      # open sky behind Azula for the words
                continue
            rd = math.hypot((x - RIDGE_C[0]) / 7.5, (y - RIDGE_C[1]) / 5.5)
            if rd < 0.85:
                continue
            md = 4.2 if self.ell[i, j] < 1.6 else 3.6
            if any((x - px) ** 2 + (y - py) ** 2 < md * md for px, py in pts[-400:]):
                continue
            if any((x - px) ** 2 + (y - py) ** 2 < md * md for px, py in pts):
                continue
            pts.append((x, y))
        self.trees = []
        for x, y in pts:
            kind = "birch" if r.random() < 0.45 else "oak"
            big = kind == "oak" and r.random() < 0.18
            self._tree(x, y, kind, big=big)
            self.trees.append((x, y, kind))
        # bushes
        for _ in range(500):
            x = int(r.integers(self.x0 + 2, self.x0 + self.nx - 2))
            y = int(r.integers(self.y0 + 2, self.y0 + self.ny - 2))
            i, j = x - self.x0, y - self.y0
            if self.dpath[i, j] < 3.6 or self.ell[i, j] < 1.0 or self.pond_mask[i, j]:
                continue
            z = self.top(x, y)
            if self.get(x, y, z) != AIR:
                continue
            self.set(x, y, z, OAK_LEAVES, replace=False)
            if r.random() < 0.5:
                self.set(x + int(r.integers(-1, 2)), y + int(r.integers(-1, 2)), z, OAK_LEAVES, replace=False)

    def _trim_path(self):
        """Keep a tunnel along the path: no leaves within 2.6 blocks of its middle below 4.5 blocks up."""
        mask = self.dpath < 2.6
        k_hi = int(4.5 - self.z0)
        sub = self.B[:, :, :k_hi]
        leaf = (sub == OAK_LEAVES) | (sub == BIRCH_LEAVES)
        sub[leaf & mask[:, :, None]] = AIR

    def _rocks(self):
        """Mossy boulders scattered through the forest and around the clearing edge."""
        r = self.rng
        spots = [(-20, -6), (24, 14), (19, -10), (-23, 24), (-8, -40), (10, -70), (-9, -100), (12, -150)]
        for _ in range(26):
            spots.append((int(r.integers(self.x0 + 4, self.x0 + self.nx - 4)), int(r.integers(self.y0 + 4, self.y0 + self.ny - 4))))
        for (x, y) in spots:
            i, j = x - self.x0, y - self.y0
            if self.dpath[i, j] < 3.2 or self.pond_mask[i, j] or self.ell[i, j] < 0.85:
                continue
            z = self.top(x, y)
            for dx in range(-1, 2):
                for dy in range(-1, 2):
                    for dz in range(0, 2):
                        if abs(dx) + abs(dy) + dz <= 2 and r.random() < 0.85:
                            b = MOSSY if r.random() < 0.55 else (COBBLE if r.random() < 0.5 else STONE)
                            self.set(x + dx, y + dy, self.top(x + dx, y + dy) + dz, b, replace=False)

    def _plants(self):
        r = self.rng
        for i in range(self.nx):
            for j in range(self.ny):
                h = self.H[i, j]
                k = h - self.z0
                if k >= self.nz or self.B[i, j, k - 1] != GRASS or self.B[i, j, k] != AIR:
                    continue
                clearing = self.ell[i, j] < 1.0
                v = r.random()
                if clearing:
                    # keep the fighting ground readable: fewer, shorter plants in the middle
                    dens = 0.10 + 0.25 * min(1.0, self.ell[i, j] ** 3)
                    if v < dens:
                        kind = "short_grass"
                    elif v < dens + 0.06:
                        kind = PLANTS[2 + int(r.integers(0, 5))]
                    else:
                        continue
                else:
                    if v < 0.36:
                        kind = "short_grass"
                    elif v < 0.43:
                        kind = "fern"
                    elif v < 0.46:
                        kind = PLANTS[2 + int(r.integers(0, 5))]
                    else:
                        continue
                self.plants.append((i + self.x0, j + self.y0, h, kind))

    def clear_plants_near(self, x, y, rad):
        self.plants = [p for p in self.plants if (p[0] + 0.5 - x) ** 2 + (p[1] + 0.5 - y) ** 2 > rad * rad]


# ------------------------------------------------------------------------------------------------ meshing

# face corners (bl, br, tr, tl) relative to the block's min corner, per direction
DIRS = {
    "px": ((1, 0, 0), [(1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)]),
    "nx": ((-1, 0, 0), [(0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)]),
    "py": ((0, 1, 0), [(1, 1, 0), (0, 1, 0), (0, 1, 1), (1, 1, 1)]),
    "ny": ((0, -1, 0), [(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)]),
    "pz": ((0, 0, 1), [(0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)]),
    "nz": ((0, 0, -1), [(0, 1, 0), (1, 1, 0), (1, 0, 0), (0, 0, 0)]),
}
UV4 = np.array([(0, 0), (1, 0), (1, 1), (0, 1)], float)


def tile_uv(name):
    t = TILES.index(name)
    c, rrow = t % ATLAS_COLS, t // ATLAS_COLS
    rows = (len(TILES) + ATLAS_COLS - 1) // ATLAS_COLS
    eps = 0.02 / 16
    u0, u1 = c / ATLAS_COLS + eps, (c + 1) / ATLAS_COLS - eps
    v1, v0 = 1 - rrow / rows - eps, 1 - (rrow + 1) / rows + eps
    return u0, v0, u1, v1


def build_atlas(path):
    from PIL import Image
    rows = (len(TILES) + ATLAS_COLS - 1) // ATLAS_COLS
    atlas = Image.new("RGBA", (16 * ATLAS_COLS, 16 * rows), (0, 0, 0, 0))
    for t, name in enumerate(TILES):
        im = Image.open(TEXTURES / f"{name}.png").convert("RGBA")
        atlas.paste(im, ((t % ATLAS_COLS) * 16, (t // ATLAS_COLS) * 16))
    atlas.save(path)
    return path


def mesh_blocks(w: World, select):
    """Visible faces of the blocks for which select(B) is True. Returns verts, uvs, ao (per loop) as numpy arrays."""
    B = w.B
    P = np.pad(B, 1, constant_values=AIR)
    solid_opaque = (P != AIR) & (P != WATER) & (P != OAK_LEAVES) & (P != BIRCH_LEAVES)
    occl = (P != AIR) & (P != WATER)
    sel = select(B)
    verts, uvs, aos = [], [], []
    for name, (n, corners) in DIRS.items():
        nb = P[1 + n[0]:1 + n[0] + w.nx, 1 + n[1]:1 + n[1] + w.ny, 1 + n[2]:1 + n[2] + w.nz]
        nb_opaque = solid_opaque[1 + n[0]:1 + n[0] + w.nx, 1 + n[1]:1 + n[1] + w.ny, 1 + n[2]:1 + n[2] + w.nz]
        vis = sel & ~nb_opaque & (nb != B)
        # leaves next to leaves of the same kind are culled (cheaper); faces next to logs are culled too
        I, J, K = np.nonzero(vis)
        if len(I) == 0:
            continue
        b = B[I, J, K]
        base = np.stack([I + w.x0, J + w.y0, K + w.z0], 1).astype(float)
        cs = np.array(corners, float)
        v = base[:, None, :] + cs[None, :, :]
        # path blocks are 15/16 tall
        is_path = b == PATH
        if name != "nz":
            top_mask = (cs[:, 2] == 1)[None, :] & is_path[:, None]
            v[..., 2] -= top_mask * (1 / 16)
        verts.append(v.reshape(-1, 3))
        # uvs per block kind
        uv = np.zeros((len(I), 4, 2))
        for kind in np.unique(b):
            m = b == kind
            tname = FACES[int(kind)][0 if name == "pz" else (2 if name == "nz" else 1)]
            u0, v0, u1, v1 = tile_uv(tname)
            q = UV4.copy()
            if name not in ("pz", "nz") and kind == PATH:
                q[2:, 1] = 15 / 16
            uv[m, :, 0] = u0 + q[None, :, 0] * (u1 - u0)
            uv[m, :, 1] = v0 + q[None, :, 1] * (v1 - v0)
        uvs.append(uv.reshape(-1, 2))
        # corner ambient occlusion
        ao = np.ones((len(I), 4))
        nvec = np.array(n)
        tang = [a for a in range(3) if n[a] == 0]
        for c in range(4):
            off = cs[c] - 0.5
            t1 = np.zeros(3, int)
            t2 = np.zeros(3, int)
            t1[tang[0]] = 1 if off[tang[0]] > 0 else -1
            t2[tang[1]] = 1 if off[tang[1]] > 0 else -1
            def occ(o):
                o = nvec + o
                return occl[I + 1 + o[0], J + 1 + o[1], K + 1 + o[2]]
            s1, s2, cr = occ(t1), occ(t2), occ(t1 + t2)
            level = np.where(s1 & s2, 0, 3 - (s1.astype(int) + s2.astype(int) + cr.astype(int)))
            ao[:, c] = np.array([0.45, 0.64, 0.82, 1.0])[level]
        aos.append(ao.reshape(-1))
    if not verts:
        return None
    return np.concatenate(verts), np.concatenate(uvs), np.concatenate(aos)


def mesh_plants(w: World):
    r = np.random.default_rng(w.seed + 50)
    verts, uvs, sway = [], [], []
    for (x, y, z, kind) in w.plants:
        ox, oy = r.uniform(-0.18, 0.18, 2)
        hgt = 1.0 if kind in ("short_grass", "fern") else 0.8
        s = r.uniform(0.85, 1.05)
        cx, cy = x + 0.5 + ox, y + 0.5 + oy
        u0, v0, u1, v1 = tile_uv(kind)
        for (dx, dy) in ((0.45, 0.45), (0.45, -0.45)):
            q = [(cx - dx * s, cy - dy * s, z), (cx + dx * s, cy + dy * s, z),
                 (cx + dx * s, cy + dy * s, z + hgt * s), (cx - dx * s, cy - dy * s, z + hgt * s)]
            verts.extend(q)
            uvs.extend([(u0, v0), (u1, v0), (u1, v1), (u0, v1)])
            sway.extend([0, 0, 1, 1])
    return np.array(verts, float), np.array(uvs, float), np.array(sway, float)


def mesh_water(w: World):
    verts = []
    for i in range(w.nx):
        for j in range(w.ny):
            if w.pond_mask[i, j]:
                x, y = i + w.x0, j + w.y0
                verts.extend([(x, y, WATER_Z), (x + 1, y, WATER_Z), (x + 1, y + 1, WATER_Z), (x, y + 1, WATER_Z)])
    return np.array(verts, float)


# ------------------------------------------------------------------------------------------------ bpy

def quads_to_object(name, verts, uvs=None, loop_float=None, point_float=None, collection=None):
    """Create a mesh object from quads given as consecutive groups of 4 vertices."""
    import bpy
    nq = len(verts) // 4
    me = bpy.data.meshes.new(name)
    me.vertices.add(len(verts))
    me.vertices.foreach_set("co", verts.astype(np.float32).ravel())
    me.loops.add(len(verts))
    me.loops.foreach_set("vertex_index", np.arange(len(verts), dtype=np.int32))
    me.polygons.add(nq)
    me.polygons.foreach_set("loop_start", (np.arange(nq) * 4).astype(np.int32))
    me.polygons.foreach_set("loop_total", np.full(nq, 4, np.int32))
    if uvs is not None:
        uvl = me.uv_layers.new(name="UVMap")
        uvl.data.foreach_set("uv", uvs.astype(np.float32).ravel())
    if loop_float:
        for an, arr in loop_float.items():
            a = me.attributes.new(an, "FLOAT", "CORNER")
            a.data.foreach_set("value", arr.astype(np.float32))
    if point_float:
        for an, arr in point_float.items():
            a = me.attributes.new(an, "FLOAT", "POINT")
            a.data.foreach_set("value", arr.astype(np.float32))
    me.update(calc_edges=True)
    me.validate(clean_customdata=False)
    ob = bpy.data.objects.new(name, me)
    (collection or bpy.context.scene.collection).objects.link(ob)
    return ob
