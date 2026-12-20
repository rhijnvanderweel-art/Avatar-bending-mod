package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.spirit.library.LibraryChestBlockEntity;
import com.avatarbending.spirit.wilds.WildsBlocks;

/**
 * One of the four treasure chests hidden in Wan Shi Tong's library (decision 128), as the structure leaves it: the
 * first time its chunk runs it becomes an ordinary chest, turned to its nook's opening and filled with the treasure
 * of its place in the library, every stack marked as the library's ({@link LibraryChestBlockEntity}).
 */
public class LibraryChestBlock extends Block implements EntityBlock {
	private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

	public LibraryChestBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new LibraryChestBlockEntity(pos, state);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != WildsBlocks.LIBRARY_CHEST_ENTITY) return null;
		return (l, p, s, be) -> ((LibraryChestBlockEntity) be).serverTick();
	}
}
