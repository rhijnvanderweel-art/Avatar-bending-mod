package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The moon lotus of the Lantern Marsh (decision 129): a glowing pad with a pale flower lying on still water, thin enough
 * to stand on, like a lily pad. Worldgen lays it on the marsh's pools; it breaks at once and drops itself.
 */
public class MoonLotusBlock extends Block {
	private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 1.5, 15);

	public MoonLotusBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}
}
