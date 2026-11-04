package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.world.oasis.OasisSeals;

/**
 * The state of one moon seal (decision 118), kept by its key block: when it last opened. An open seal closes again
 * after {@code world.oasis.sealOpenTicks} once nobody stands in or right behind the doorway, and the dials are turned
 * to new faces, so everyone who comes later solves the riddle again.
 */
public class OasisSealBlockEntity extends BlockEntity {
	private long openedAt = -1;

	public OasisSealBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.OASIS_SEAL_ENTITY, pos, state);
	}

	public void opened(long time) {
		openedAt = time;
		setChanged();
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, OasisSealBlockEntity seal) {
		if (!(level instanceof ServerLevel server) || !state.getValue(OasisSealBlock.OPEN)) return;
		long now = level.getGameTime();
		if ((now + pos.asLong()) % 20 != 0) return;
		if (seal.openedAt < 0) seal.opened(now); // opened by hand or by an old save: start counting now
		if (now - seal.openedAt < BendingConfig.get().i("world.oasis.sealOpenTicks")) return;
		if (OasisSeals.doorwayOccupied(server, pos, state)) return;
		OasisSeals.close(server, pos);
		seal.openedAt = -1;
		seal.setChanged();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		openedAt = input.getLongOr("OpenedAt", -1L);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putLong("OpenedAt", openedAt);
	}
}
