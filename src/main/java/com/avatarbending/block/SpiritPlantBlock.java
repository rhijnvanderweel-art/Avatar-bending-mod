package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A small glowing plant of the Spirit World (decision 121): the bell flower and the hanging vine; also the plants of the
 * spirit wilds (decision 128: spirit lily, ghost grass, wisp cap, soul reed). Drawn as a cross, nothing to bump into, a
 * slim outline. Whether it can be broken comes from its properties: the Spirit World's plants cannot (like everything
 * there), the spirit wilds' break at once and drop themselves.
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
