package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws a {@link com.avatarbending.entity.BlockLump} (decision 126): the piece of ground in the Koizilla's hand or in
 * the air, every block where it lay, with the faces between two of its blocks left out. The cubes of a lump are made
 * once and kept for as long as the lump's block list lives.
 */
public final class LumpCubes {
	/** The six neighbours in BlockCubes' face order: down, up, north, south, west, east. */
	private static final int[][] NEIGHBOURS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
	private static final Map<List<int[]>, List<BlockCubes.Cube>> CACHE = new WeakHashMap<>();

	private LumpCubes() {
	}

	/** The cubes of {@code blocks} ({dx, dy, dz, state id} each), centred on the lump's own middle; {@code at} tints grass and leaves. */
	public static List<BlockCubes.Cube> of(List<int[]> blocks, BlockPos at) {
		List<BlockCubes.Cube> cached = CACHE.get(blocks);
		if (cached != null) return cached;
		Set<Long> filled = new HashSet<>();
		for (int[] b : blocks) filled.add(BlockPos.asLong(b[0], b[1], b[2]));
		List<BlockCubes.Cube> cubes = new ArrayList<>(blocks.size());
		for (int[] b : blocks) {
			int faces = 0;
			for (int d = 0; d < 6; d++) {
				int[] n = NEIGHBOURS[d];
				if (!filled.contains(BlockPos.asLong(b[0] + n[0], b[1] + n[1], b[2] + n[2]))) faces |= 1 << d;
			}
			if (faces == 0) continue;
			BlockState block = BlockCubes.state(b[3], Blocks.STONE.defaultBlockState());
			cubes.add(new BlockCubes.Cube(b[0] - 0.5f, b[1] - 0.5f, b[2] - 0.5f, 1f, 1f, 1f, BlockCubes.material(block, at), faces));
		}
		CACHE.put(blocks, cubes);
		return cubes;
	}
}
