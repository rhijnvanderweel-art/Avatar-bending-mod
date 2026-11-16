package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

import com.avatarbending.world.sanctuary.Sanctuary;

/**
 * The pedestal under an Avatar statue, with a bronze plaque on its {@code facing} side (decision 115). A right click
 * reads the plaque: who the statue shows and what they did. In the sanctuary's air section, an avatar who reads every
 * plaque wakes the statues ({@link Sanctuary}). Indestructible.
 */
public class StatuePedestalBlock extends HorizontalDirectionalBlock implements EntityBlock {
	public StatuePedestalBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.SOUTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new StatuePedestalBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof StatuePedestalBlockEntity pedestal) {
			Sanctuary.read(p, pos, pedestal.statue());
		}
		return InteractionResult.SUCCESS;
	}
}
