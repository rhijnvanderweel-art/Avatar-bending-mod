package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Moon ice (decision 118): the clear, indestructible ice of the window in the palace hall's floor, through which the
 * spirit oasis glows far below and the moonlight falls down to it. It lets light through like glass and hides its
 * faces against its own kind, so the window reads as one pane.
 */
public class MoonIceBlock extends Block {
	public MoonIceBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}

	@Override
	protected boolean skipRendering(BlockState state, BlockState neighbour, Direction direction) {
		return neighbour.is(this) || super.skipRendering(state, neighbour, direction);
	}

	@Override
	protected float getShadeBrightness(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
		return 1.0f;
	}
}
