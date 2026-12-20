package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.spirit.library.LibraryBlockEntity;
import com.avatarbending.spirit.wilds.WildsBlocks;

/**
 * Wan Shi Tong's place in the middle of his library (decision 128), an invisible marker whose block entity is the
 * library's memory: where its doorway and dome opening are, its owl, whether it is sealed ({@link LibraryBlockEntity}).
 */
public class LibraryGuardianBlock extends SpiritMarkerBlock implements EntityBlock {
	public LibraryGuardianBlock(Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new LibraryBlockEntity(pos, state);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != WildsBlocks.LIBRARY_ENTITY) return null;
		return (l, p, s, be) -> ((LibraryBlockEntity) be).serverTick();
	}
}
