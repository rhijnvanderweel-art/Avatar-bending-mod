package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.oasis.OasisSeals;

/**
 * A moon dial of the oasis seal (decision 118): a carved stone disc set in the shrine wall, showing one of the eight
 * faces of the moon ({@code phase} 0 new, 1 waxing crescent, 2 first quarter, 3 waxing gibbous, 4 full, 5 waning
 * gibbous, 6 last quarter, 7 waning crescent). A right click turns it on to the next face, a right click while
 * sneaking back to the one before; then {@link OasisSeals} looks whether the dials beside the seal now tell the moon's
 * waking. Indestructible, like the shrine it is set in.
 */
public class MoonDialBlock extends HorizontalDirectionalBlock {
	public static final int PHASES = 8;
	public static final IntegerProperty PHASE = IntegerProperty.create("phase", 0, PHASES - 1);

	public MoonDialBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(PHASE, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, PHASE);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		int step = player.isShiftKeyDown() ? PHASES - 1 : 1;
		BlockState turned = state.setValue(PHASE, (state.getValue(PHASE) + step) % PHASES);
		server.setBlock(pos, turned, Block.UPDATE_CLIENTS);
		BendingSounds.play(server, Vec3.atCenterOf(pos), "block.moon_dial.turn", 1f);
		OasisSeals.dialTurned(server, pos);
		return InteractionResult.SUCCESS;
	}
}
