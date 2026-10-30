package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import com.avatarbending.registry.ModBlocks;

/**
 * The data of an Avatar statue (decision 115): which statue it is ({@code Statue}, set by the structure template) and
 * until which game time its eyes or gem glow ({@code LitUntil}). Both are sent to clients, which draw the statue's
 * mesh (StatueRenderer).
 */
public class StatueBlockEntity extends BlockEntity {
	private String statue = "";
	private long litUntil;
	private long litSince;

	public StatueBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.STATUE_ENTITY, pos, state);
	}

	public String statue() {
		return statue;
	}

	public void setStatue(String statue) {
		this.statue = statue == null ? "" : statue;
		changed();
	}

	public long litUntil() {
		return litUntil;
	}

	public long litSince() {
		return litSince;
	}

	/** Makes its eyes (or gem) glow from now for {@code ticks} ticks. */
	public void light(int ticks) {
		if (level == null) return;
		long now = level.getGameTime();
		if (litUntil < now) litSince = now;
		litUntil = now + ticks;
		changed();
	}

	public boolean lit() {
		return level != null && litUntil > level.getGameTime();
	}

	private void changed() {
		setChanged();
		if (level != null && !level.isClientSide()) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		statue = input.getStringOr("Statue", "");
		litUntil = input.getLongOr("LitUntil", 0L);
		litSince = input.getLongOr("LitSince", 0L);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putString("Statue", statue);
		output.putLong("LitUntil", litUntil);
		output.putLong("LitSince", litSince);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveCustomOnly(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
