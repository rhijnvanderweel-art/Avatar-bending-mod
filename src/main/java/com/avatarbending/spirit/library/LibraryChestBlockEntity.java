package com.avatarbending.spirit.library;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import com.avatarbending.spirit.wilds.WildsBlocks;

/**
 * A treasure chest of Wan Shi Tong's library as the structure leaves it (decision 128): it knows which of the four it
 * is ({@code Index}, written by tools/gen_structures.py). On its first tick in a running world it turns into an
 * ordinary chest facing its nook's opening and is filled with that chest's treasure ({@link Treasure#fill}).
 */
public class LibraryChestBlockEntity extends BlockEntity {
	private int index;

	public LibraryChestBlockEntity(BlockPos pos, BlockState state) {
		super(WildsBlocks.LIBRARY_CHEST_ENTITY, pos, state);
	}

	public void serverTick() {
		if (!(this.level instanceof ServerLevel server)) return;
		BlockPos pos = this.worldPosition;
		Direction facing = Direction.NORTH;
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (server.getBlockState(pos.relative(d)).isAir()) {
				facing = d;
				break;
			}
		}
		int which = this.index;
		server.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), Block.UPDATE_ALL);
		if (server.getBlockEntity(pos) instanceof ChestBlockEntity chest) Treasure.fill(server, chest, which);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.index = input.getIntOr("Index", 0);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("Index", this.index);
	}
}
