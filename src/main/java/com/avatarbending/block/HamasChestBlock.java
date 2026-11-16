package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.AvatarBending;
import com.avatarbending.registry.ModItems;
import com.avatarbending.sound.BendingSounds;

/**
 * Hama's locked chest (decision 102). Only Hama's key opens it: the key is used up, the lock falls off and it becomes
 * an ordinary chest holding Hama's things and her bloodbending scroll (loot table {@code chests/hama_house}), opened
 * for the player right away. Without the key it rattles. Broken, it drops nothing: whatever was inside is lost.
 */
public class HamasChestBlock extends HorizontalDirectionalBlock {
	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, AvatarBending.id("chests/hama_house"));
	private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

	public HamasChestBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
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
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
			BlockHitResult hit) {
		if (!stack.is(ModItems.HAMAS_KEY)) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, state.getValue(FACING)), Block.UPDATE_ALL);
		if (!player.isCreative()) stack.shrink(1);
		BendingSounds.play(server, Vec3.atCenterOf(pos), "block.hamas_chest.unlock", 1f);
		if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
			chest.setLootTable(LOOT, level.getRandom().nextLong());
			if (player instanceof ServerPlayer p) {
				p.sendOverlayMessage(Component.translatable("message.avatarbending.hamas_chest.unlocked"));
				p.openMenu(chest);
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel server && player instanceof ServerPlayer p) {
			BendingSounds.play(server, Vec3.atCenterOf(pos), "block.hamas_chest.locked", 1f);
			p.sendOverlayMessage(Component.translatable("message.avatarbending.hamas_chest.locked"));
		}
		return InteractionResult.SUCCESS;
	}
}
