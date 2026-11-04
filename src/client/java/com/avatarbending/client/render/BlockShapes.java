package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Block-built shapes for the elite earth and ice moves (decision 120), made of whole blocks on the world's grid so they
 * look like Minecraft: spikes in six families (square, diamond, round and rough, a leaning shard, twin peaks, a
 * cluster with little spires round it), each with its own height, taper and tip, so no two look alike; lumpy
 * boulders; walls with a broken top; and flat slabs. A cell is one block; {@code m} picks the block of its height band
 * (0 foot, 1 body, 2 tip; see {@link BlockCubes#layers}). Every cell knows which of its faces touch air, so only those
 * are drawn. Shapes are cached by their parameters.
 */
public final class BlockShapes {
	/** One block of a shape: its cell, its material band and the faces that show (BlockCubes face bits). */
	public record Cell(int x, int y, int z, int m, int faces) {
	}

	/** A finished shape: its cells, its height in blocks and its half width at the foot. */
	public record Shape(List<Cell> cells, int height, int halfWidth) {
	}

	private static final Map<String, Shape> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Shape> eldest) {
			return size() > 96;
		}
	};

	/** The number of spike families. */
	public static final int SPIKE_KINDS = 6;

	private BlockShapes() {
	}

	private static long key(int x, int y, int z) {
		return ((long) (x + 512) << 42) | ((long) (y + 512) << 21) | (z + 512);
	}

	private static Shape finish(Map<Long, int[]> raw, int height, int halfWidth) {
		List<Cell> cells = new ArrayList<>(raw.size());
		int[][] dirs = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
		for (int[] c : raw.values()) {
			int faces = 0;
			for (int d = 0; d < 6; d++) {
				if (!raw.containsKey(key(c[0] + dirs[d][0], c[1] + dirs[d][1], c[2] + dirs[d][2]))) faces |= 1 << d;
			}
			if (faces != 0) cells.add(new Cell(c[0], c[1], c[2], c[3], faces));
		}
		return new Shape(cells, height, halfWidth);
	}

	private static void put(Map<Long, int[]> raw, int x, int y, int z, int m) {
		raw.putIfAbsent(key(x, y, z), new int[] {x, y, z, m});
	}

	/** The material band of a cell at {@code y} in a shape {@code h} high, now and then a band off for variety. */
	private static int band(int y, int h, Random rnd) {
		float f = y / (float) Math.max(1, h);
		int m = f < 0.3f ? 0 : f < 0.75f ? 1 : 2;
		if (rnd.nextFloat() < 0.14f) m = Math.max(0, Math.min(2, m + (rnd.nextBoolean() ? 1 : -1)));
		return m;
	}

	/**
	 * A spike {@code height} blocks high (at least 1) of family {@code kind} (any number; taken modulo
	 * {@link #SPIKE_KINDS}), shaped by {@code seed}. Its foot is centred on cell (0, 0, 0).
	 */
	public static Shape spike(int height, int kind, int seed) {
		int h = Math.max(1, Math.min(48, height));
		int k = Math.floorMod(kind, SPIKE_KINDS);
		String id = "spike:" + h + ":" + k + ":" + seed;
		Shape cached = CACHE.get(id);
		if (cached != null) return cached;
		Random rnd = new Random(seed * 31L + h * 7919L + k);
		Map<Long, int[]> raw = new LinkedHashMap<>();
		float base = Math.max(0.5f, Math.min(4.0f, h * (0.17f + rnd.nextFloat() * 0.09f)));
		float taper = 0.8f + rnd.nextFloat() * 0.6f;
		switch (k) {
			case 4 -> {
				// twin peaks out of one foot
				int a = rnd.nextBoolean() ? 1 : 0;
				int off = Math.max(1, Math.round(base * 0.7f));
				column(raw, h, base, taper, off * a, off * (1 - a), 0, 0, 0, rnd);
				column(raw, Math.max(1, Math.round(h * (0.6f + rnd.nextFloat() * 0.25f))), base * 0.8f, taper, -off * a, -off * (1 - a), 0, 0, 1, rnd);
			}
			case 5 -> {
				// a spike with little spires round its foot
				column(raw, h, base, taper, 0, 0, 0, 0, 0, rnd);
				int n = 2 + rnd.nextInt(3);
				for (int i = 0; i < n; i++) {
					double ang = rnd.nextDouble() * Math.PI * 2;
					float dist = base + 1.2f + rnd.nextFloat() * 1.5f;
					column(raw, Math.max(1, Math.round(h * (0.2f + rnd.nextFloat() * 0.25f))), Math.max(0.5f, base * 0.35f), 1f,
							(int) Math.round(Math.cos(ang) * dist), (int) Math.round(Math.sin(ang) * dist), 0, 0, 1, rnd);
				}
			}
			case 3 -> {
				// a shard leaning over as it climbs
				double ang = rnd.nextDouble() * Math.PI * 2;
				float lean = 0.22f + rnd.nextFloat() * 0.2f;
				column(raw, h, base, taper, 0, 0, (float) Math.cos(ang) * lean, (float) Math.sin(ang) * lean, 2, rnd);
			}
			default -> column(raw, h, base, taper, 0, 0, 0, 0, k, rnd);
		}
		Shape s = finish(raw, h, Math.round(base));
		CACHE.put(id, s);
		return s;
	}

	/**
	 * One tapering column of cells {@code h} high, its foot centred on ({@code cx}, {@code cz}), drifting by
	 * ({@code lx}, {@code lz}) per layer. Each layer is a whole number of blocks across, shrinking from about
	 * {@code 2 * base} at the foot to one at the tip (so it steps 4, 3, 2, 1 like a Minecraft spire).
	 * {@code profile}: 0 square, 1 diamond (corners cut), 2 round and rough.
	 */
	private static void column(Map<Long, int[]> raw, int h, float base, float taper, int cx, int cz, float lx, float lz, int profile,
			Random rnd) {
		float ox = 0, oz = 0;
		int px = cx, pz = cz;
		for (int y = 0; y < h; y++) {
			float f = y / (float) h;
			int n = y >= h - 1 ? 1 : Math.max(1, Math.round(base * 2 * (float) Math.pow(1 - f, taper)));
			int ix = cx + Math.round(ox), iz = cz + Math.round(oz);
			layer(raw, ix, y, iz, n, profile, h, rnd);
			// a leaning column steps over: the layer is laid on its old place as well, so it never hangs by a corner
			if (y > 0 && (ix != px || iz != pz)) layer(raw, px, y, pz, n, profile, h, rnd);
			px = ix;
			pz = iz;
			// now and then a last block stands on the tip
			if (y == h - 1 && h > 4 && rnd.nextFloat() < 0.25f) put(raw, ix, y + 1, iz, band(y, h, rnd));
			ox += lx;
			oz += lz;
		}
	}

	/** One layer of a column: {@code n} blocks across round (x, z). */
	private static void layer(Map<Long, int[]> raw, int x, int y, int z, int n, int profile, int h, Random rnd) {
		int lo = -((n - 1) / 2), hi = lo + n - 1;
		float c = (lo + hi) / 2f;
		for (int dx = lo; dx <= hi; dx++) {
			for (int dz = lo; dz <= hi; dz++) {
				boolean in = n <= 2 || switch (profile) {
					case 1 -> Math.abs(dx - c) + Math.abs(dz - c) <= n / 2f + 0.01f;
					case 2 -> (dx - c) * (dx - c) + (dz - c) * (dz - c) <= (n / 2f) * (n / 2f) * (0.8f + rnd.nextFloat() * 0.45f);
					default -> true;
				};
				if (in) put(raw, x + dx, y, z + dz, band(y, h, rnd));
			}
		}
	}

	/** A lumpy boulder about {@code size} blocks across, its middle on cell (0, 0, 0). */
	public static Shape boulder(int size, int seed) {
		int s = Math.max(1, Math.min(9, size));
		String id = "boulder:" + s + ":" + seed;
		Shape cached = CACHE.get(id);
		if (cached != null) return cached;
		Random rnd = new Random(seed * 131L + s);
		Map<Long, int[]> raw = new LinkedHashMap<>();
		float r = s / 2f;
		int ri = (int) Math.ceil(r);
		float sx = 0.85f + rnd.nextFloat() * 0.3f, sy = 0.75f + rnd.nextFloat() * 0.3f, sz = 0.85f + rnd.nextFloat() * 0.3f;
		for (int x = -ri; x <= ri; x++) {
			for (int y = -ri; y <= ri; y++) {
				for (int z = -ri; z <= ri; z++) {
					double d = Math.sqrt(sq(x / sx) + sq(y / sy) + sq(z / sz));
					if (d <= r * (0.8 + rnd.nextDouble() * 0.35) || s == 1 && x == 0 && y == 0 && z == 0) {
						put(raw, x, y, z, rnd.nextFloat() < 0.7f ? 1 : rnd.nextBoolean() ? 0 : 2);
					}
				}
			}
		}
		Shape shape = finish(raw, s, ri);
		CACHE.put(id, shape);
		return shape;
	}

	/** A wall {@code length} blocks long (along x), up to {@code height} high and {@code thick} thick, with a broken top. */
	public static Shape wall(int length, int height, int thick, int seed) {
		String id = "wall:" + length + ":" + height + ":" + thick + ":" + seed;
		Shape cached = CACHE.get(id);
		if (cached != null) return cached;
		Random rnd = new Random(seed * 977L + length);
		Map<Long, int[]> raw = new LinkedHashMap<>();
		int half = length / 2;
		for (int x = -half; x < length - half; x++) {
			int edge = Math.min(x + half, length - half - 1 - x);
			int top = height - (edge == 0 ? 1 + rnd.nextInt(2) : rnd.nextInt(2));
			for (int z = 0; z < thick; z++) {
				for (int y = 0; y < Math.max(1, top - (z > 0 && rnd.nextFloat() < 0.3f ? 1 : 0)); y++) put(raw, x, y, z, band(y, height, rnd));
			}
		}
		Shape s = finish(raw, height, half);
		CACHE.put(id, s);
		return s;
	}

	/** A flat slab {@code size} x {@code size}, one block thick, its corner on cell (-size/2, 0, -size/2). */
	public static Shape slab(int size) {
		String id = "slab:" + size;
		Shape cached = CACHE.get(id);
		if (cached != null) return cached;
		Map<Long, int[]> raw = new LinkedHashMap<>();
		int half = size / 2;
		for (int x = -half; x < size - half; x++) {
			for (int z = -half; z < size - half; z++) put(raw, x, 0, z, 0);
		}
		Shape s = finish(raw, 1, half);
		CACHE.put(id, s);
		return s;
	}

	private static double sq(double v) {
		return v * v;
	}

	/** The cells of a shape as cubes of the given materials (by band), offset by ({@code ox}, {@code oy}, {@code oz}). */
	public static List<BlockCubes.Cube> cubes(Shape s, BlockCubes.Material[] bands, float ox, float oy, float oz) {
		List<BlockCubes.Cube> out = new ArrayList<>(s.cells().size());
		for (Cell c : s.cells()) {
			out.add(new BlockCubes.Cube(ox + c.x(), oy + c.y(), oz + c.z(), 1, 1, 1, bands[Math.min(bands.length - 1, c.m())], c.faces()));
		}
		return out;
	}

	/** Submits a whole shape under the current pose, its cells drawn with the materials of their bands. */
	public static void submit(net.minecraft.client.renderer.SubmitNodeCollector collector, com.mojang.blaze3d.vertex.PoseStack pose, Shape s,
			BlockCubes.Material[] bands, int light) {
		if (s.cells().isEmpty()) return;
		collector.submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.entityCutoutCull(
				net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS), (p, buffer) -> {
			for (Cell c : s.cells()) {
				BlockCubes.cube(p, buffer, new BlockCubes.Cube(c.x(), c.y(), c.z(), 1, 1, 1, bands[Math.min(bands.length - 1, c.m())], c.faces()),
						light);
			}
		});
	}
}
