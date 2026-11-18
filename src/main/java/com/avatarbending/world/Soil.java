package com.avatarbending.world;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Natural soil, turf included (decision 131). In 26.3 the {@code #minecraft:dirt} tag holds only dirt, coarse dirt and
 * rooted dirt: the grass block, podzol, mycelium, moss and mud left it. So every check for "earth" that read the tag
 * missed the ground most of the world is covered with: Earth Lift found no ground and no tree on a lawn, the structures'
 * ground shaping laid plain dirt round themselves in grassland and left turf standing where they cut the ground down,
 * and the tsunami scoured no turf. They all ask here now.
 */
public final class Soil {
	private Soil() {
	}

	/** True for soil: dirt of every kind and the turf, moss and mud that cover it. */
	public static boolean is(BlockState s) {
		return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.ROOTED_DIRT)
				|| s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.PALE_MOSS_BLOCK) || s.is(Blocks.MUD)
				|| s.is(Blocks.MUDDY_MANGROVE_ROOTS) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND);
	}
}
