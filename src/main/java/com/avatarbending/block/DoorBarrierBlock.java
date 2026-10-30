package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.registry.ModBlocks;

/**
 * The invisible body of the sanctuary doors (decision 115): it fills the doorway behind the drawn leaves and blocks
 * the way while they are shut; open, it lets everything through. A right click on it acts like one on the doors.
 * Indestructible.
 */
public class DoorBarrierBlock extends Block {
	public static final BooleanProperty OPEN = SanctuaryDoorBlock.OPEN;

	public DoorBarrierBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(OPEN, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(OPEN);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		BlockPos door = findDoor(level, pos);
		if (door == null) return InteractionResult.PASS;
		return SanctuaryDoorBlock.tryOpen(level, door, level.getBlockState(door), player);
	}

	/** The nearest door hinge on the bottom row of this doorway. */
	static BlockPos findDoor(BlockGetter level, BlockPos pos) {
		for (int dy = 0; dy < SanctuaryDoorBlock.HEIGHT; dy++) {
			for (int k = 0; k < SanctuaryDoorBlock.WIDTH; k++) {
				for (int sign = -1; sign <= 1; sign += 2) {
					BlockPos a = pos.below(dy).offset(sign * k, 0, 0), b = pos.below(dy).offset(0, 0, sign * k);
					if (level.getBlockState(a).is(ModBlocks.SANCTUARY_DOOR)) return a;
					if (level.getBlockState(b).is(ModBlocks.SANCTUARY_DOOR)) return b;
				}
			}
		}
		return null;
	}
}
