package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;

/**
 * A rough rock made of small real blocks (decision 131: the owner found round 22's smooth faceted rocks weird and
 * wrong in a world of blocks): a ball of cells with a jagged edge (each cell in or out by its own hash, so every rock
 * has its own shape), the cells on top wearing the ground's surface block and the rest what lies under it. Shapes are
 * made once per size and seed; the faces between two cells of a rock are left out.
 */
public final class VoxelRock {
	/** One cell of a rock: where it lies (0 to cells - 1 on each axis), whether it is on top, which faces show. */
	private record Cell(int x, int y, int z, boolean top, int faces) {
	}

	/** The six neighbours in {@link BlockCubes}' face order: down, up, north, south, west, east. */
	private static final int[][] NEIGHBOURS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
	private static final Map<Long, List<Cell>> SHAPES = new HashMap<>();

	private VoxelRock() {
	}

	private static List<Cell> shape(int cells, int seed) {
		long key = (long) cells << 32 ^ (seed & 0xFFFFFFFFL);
		List<Cell> cached = SHAPES.get(key);
		if (cached != null) return cached;
		float r = cells / 2f;
		Set<Long> in = new HashSet<>();
		for (int x = 0; x < cells; x++) {
			for (int y = 0; y < cells; y++) {
				for (int z = 0; z < cells; z++) {
					float cx = x + 0.5f - r, cy = (y + 0.5f - r) * 1.1f, cz = z + 0.5f - r;
					float d = (float) Math.sqrt(cx * cx + cy * cy + cz * cz) / r;
					if (d <= 0.9f + 0.2f * hash(x, y, z, seed)) in.add(BlockPos.asLong(x, y, z));
				}
			}
		}
		List<Cell> out = new ArrayList<>();
		for (long l : in) {
			int x = BlockPos.getX(l), y = BlockPos.getY(l), z = BlockPos.getZ(l);
			int faces = 0;
			for (int d = 0; d < 6; d++) {
				int[] n = NEIGHBOURS[d];
				if (!in.contains(BlockPos.asLong(x + n[0], y + n[1], z + n[2]))) faces |= 1 << d;
			}
			if (faces != 0) out.add(new Cell(x, y, z, !in.contains(BlockPos.asLong(x, y + 1, z)), faces));
		}
		if (SHAPES.size() > 256) SHAPES.clear();
		SHAPES.put(key, out);
		return out;
	}

	/** A number in -1..1 for a cell of a rock. */
	private static float hash(int x, int y, int z, int seed) {
		int h = x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ seed * 0x9E3779B1;
		h ^= h >>> 13;
		h *= 0x5BD1E995;
		h ^= h >>> 15;
		return (h & 0xFFFF) / 32767.5f - 1f;
	}

	/**
	 * The cubes of a rock {@code size} blocks across made of {@code cells} cells on each axis, centred on the pose's
	 * origin: {@code top} on its top, {@code body} everywhere else.
	 */
	public static List<BlockCubes.Cube> cubes(int cells, int seed, float size, BlockCubes.Material top, BlockCubes.Material body) {
		float c = size / cells, half = cells / 2f;
		List<Cell> shape = shape(cells, seed);
		List<BlockCubes.Cube> out = new ArrayList<>(shape.size());
		for (Cell k : shape) {
			out.add(new BlockCubes.Cube((k.x - half) * c, (k.y - half) * c, (k.z - half) * c, c, c, c, k.top ? top : body, k.faces));
		}
		return out;
	}
}
