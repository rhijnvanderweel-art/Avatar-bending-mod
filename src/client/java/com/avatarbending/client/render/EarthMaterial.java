package com.avatarbending.client.render;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The real blocks earthbending is drawn with (decision 131: the owner found the rough organic rocks of round 22 weird
 * and wrong; earth looks like the ground it came from): the block a synced state id stands for, and the block that lies
 * under it (turf has earth under it, everything else is itself all the way through).
 */
public final class EarthMaterial {
	private EarthMaterial() {
	}

	/** A synced block state id as a block, stone if there is none (or it is air). */
	public static BlockState of(int id) {
		BlockState s = id <= 0 ? null : Block.stateById(id);
		return s == null || s.isAir() ? Blocks.STONE.defaultBlockState() : s;
	}

	/** What lies under {@code top}: earth under turf, mud and moss; the block itself otherwise. */
	public static BlockState under(BlockState top) {
		if (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.MYCELIUM) || top.is(Blocks.PODZOL) || top.is(Blocks.DIRT_PATH)
				|| top.is(Blocks.FARMLAND) || top.is(Blocks.ROOTED_DIRT) || top.is(Blocks.MOSS_BLOCK)) {
			return Blocks.DIRT.defaultBlockState();
		}
		if (top.is(Blocks.SNOW_BLOCK) || top.is(Blocks.POWDER_SNOW)) return Blocks.DIRT.defaultBlockState();
		if (top.is(Blocks.CRIMSON_NYLIUM) || top.is(Blocks.WARPED_NYLIUM)) return Blocks.NETHERRACK.defaultBlockState();
		if (top.is(BlockTags.LEAVES) || !top.isSolid()) return Blocks.DIRT.defaultBlockState();
		return top;
	}
}
