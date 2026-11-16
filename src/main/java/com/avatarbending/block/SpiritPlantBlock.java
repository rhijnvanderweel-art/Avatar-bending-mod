package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A small glowing plant of the Spirit World (decision 121): the bell flower and the hanging vine. Drawn as a cross,
 * nothing to bump into, a slim outline. Like everything in the Spirit World it cannot be broken there.
 */
public class SpiritPlantBlock extends Block {
	private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 14, 13);

	public SpiritPlantBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}
}
