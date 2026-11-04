package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.sound.BendingSounds;

/**
 * One leaf of the sanctuary's doors (decision 115), kept by the block at its hinge. It knows whether it stands open
 * and since when (clients swing the Blender mesh from that), opens the whole doorway (both leaves and the invisible
 * barrier blocks) and shuts it again after {@code world.sanctuary.doorOpenTicks}. Only wind opens it from outside:
 * every few ticks it looks for an airbending effect (a blast, a tailwind, a twister) in front of it, and its player
 * bender opens the doors through the door cutscene (decision 118, {@link com.avatarbending.world.sanctuary.DoorCutscene}).
 * From inside a plain right click opens it.
 */
public class SanctuaryDoorBlockEntity extends BlockEntity {
	private boolean open;
	private long changedAt = -1000;

	public SanctuaryDoorBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlocks.SANCTUARY_DOOR_ENTITY, pos, state);
	}

	public boolean open() {
		return open;
	}

	/** Game time the door last started to open or close (for the swing). */
	public long changedAt() {
		return changedAt;
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("world.sanctuary");
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, SanctuaryDoorBlockEntity door) {
		if (!(level instanceof ServerLevel server)) return;
		long now = level.getGameTime();
		ConfigTree.Section c = cfg();
		if (door.open) {
			// shut again after a while, but never on someone standing in the doorway
			if (now - door.changedAt > c.i("doorOpenTicks") && !SanctuaryDoorBlock.doorwayOccupied(server, pos, state)) {
				SanctuaryDoorBlock.setDoorway(server, pos, state, false);
			}
			return;
		}
		if ((now + pos.asLong()) % 5 != 0) return;
		// wind from outside: an airbending effect in the space in front of the doorway
		if (state.getValue(SanctuaryDoorBlock.SIDE) != SanctuaryDoorBlock.Side.LEFT) return;
		Direction out = state.getValue(SanctuaryDoorBlock.FACING);
		AABB doorway = SanctuaryDoorBlock.doorwayBox(pos, state);
		AABB front = doorway.expandTowards(new Vec3(out.getStepX(), 0, out.getStepZ()).scale(c.d("doorWindReach"))).inflate(0.5);
		// decision 118: the wind's bender opens them through the door cutscene, one at a time
		if (com.avatarbending.world.sanctuary.DoorCutscene.busy(server, pos)) return;
		for (BendingEffectEntity e : server.getEntitiesOfClass(BendingEffectEntity.class, front,
				e -> e.ability() != null && e.ability().element() == Element.AIR)) {
			com.avatarbending.world.sanctuary.DoorCutscene.onWind(server, pos, e.ownerEntity());
			if (com.avatarbending.world.sanctuary.DoorCutscene.busy(server, pos)) return;
		}
	}

	/** Called by the block when the doorway opens or shuts. */
	void set(boolean open) {
		if (level == null || this.open == open) return;
		this.open = open;
		changedAt = level.getGameTime();
		setChanged();
		level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		if (level instanceof ServerLevel server && getBlockState().getValue(SanctuaryDoorBlock.SIDE) == SanctuaryDoorBlock.Side.LEFT) {
			BendingSounds.play(server, Vec3.atCenterOf(getBlockPos()).add(0, 2, 0), open ? "block.sanctuary_door.open" : "block.sanctuary_door.close", 1f);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		open = input.getBooleanOr("Open", false);
		changedAt = input.getLongOr("ChangedAt", -1000L);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putBoolean("Open", open);
		output.putLong("ChangedAt", changedAt);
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
