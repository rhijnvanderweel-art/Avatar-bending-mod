package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.registry.ModBlocks;

/** Only there so the client can draw the sun lens's beam (SunLensRenderer); it keeps no data. */
public class SunLensBlockEntity extends BlockEntity {
	public SunLensBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.SUN_LENS_ENTITY, pos, state);
	}
}
