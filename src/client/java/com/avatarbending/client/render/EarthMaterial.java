package com.avatarbending.client.render;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The real blocks earthbending is drawn with (decision 131: the owner found the rough organic rocks of round 22 weird
 * and wrong; earth now looks like the ground it came from): the block on top (grass stays grass, sand stays sand) and
 * the block under it (turf has earth under it, everything else is itself all the way through), as {@link BlockCubes}
 * materials.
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

	/** The cube material of the top block, tinted for {@code at}. */
	public static BlockCubes.Material top(int id, BlockPos at) {
		BlockState s = of(id);
		if (!s.isSolid()) s = Blocks.GRASS_BLOCK.defaultBlockState();
		return BlockCubes.material(s, at);
	}

	/** The cube material of what lies under the top block. */
	public static BlockCubes.Material body(int id, BlockPos at) {
		return BlockCubes.material(under(of(id)), at);
	}

	/**
	 * Ground torn up by bending: coarse earth under turf, cobbles from stone, the block itself otherwise (the Earth
	 * Wave's churned surface, so a mound of turf on a lawn does not vanish into the lawn).
	 */
	public static BlockCubes.Material torn(int id, BlockPos at) {
		BlockState body = under(of(id));
		BlockState torn = body.is(Blocks.DIRT) ? Blocks.COARSE_DIRT.defaultBlockState()
				: body.is(Blocks.STONE) || body.is(Blocks.DEEPSLATE) ? Blocks.COBBLESTONE.defaultBlockState() : body;
		return BlockCubes.material(torn, at);
	}
}
