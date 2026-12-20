package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.spirit.koh.KohLairBlockEntity;
import com.avatarbending.spirit.wilds.WildsBlocks;

/**
 * The heart of Koh's lair, in front of the dead tree (decision 128): an invisible marker whose block entity keeps
 * Koh there ({@link KohLairBlockEntity}).
 */
public class KohLairBlock extends SpiritMarkerBlock implements EntityBlock {
	public KohLairBlock(Properties properties) {
		super(properties);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new KohLairBlockEntity(pos, state);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != WildsBlocks.KOH_LAIR_ENTITY) return null;
		return (l, p, s, be) -> ((KohLairBlockEntity) be).serverTick();
	}
}
