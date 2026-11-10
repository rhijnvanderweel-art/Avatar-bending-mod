package com.avatarbending.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;

/**
 * A block torn away by Ocean's Wrath's tsunami (decision 121): a log, a clump of leaves, a fence post, a flower ...
 * tumbling along inside the wave, which moves it every tick ({@link #carry}). Creatures it runs into in the water are
 * hurt (the wave checks). Once the wave lets go of it, or after a while, it breaks up into its block's particles. Drawn
 * as its block, turning over and over (synced: the block state).
 */
public class TsunamiDebris extends BendingEffectEntity {
	private static final EntityDataAccessor<Integer> BLOCK = SynchedEntityData.defineId(TsunamiDebris.class, EntityDataSerializers.INT);
	private int lastCarried;

	public TsunamiDebris(EntityType<? extends TsunamiDebris> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(BLOCK, 0);
	}

	/** The block state it is (its id). */
	public int blockId() {
		return entityData.get(BLOCK);
	}

	public static TsunamiDebris spawn(ServerLevel level, Bender owner, AbilityDef ability, BlockState state, Vec3 at) {
		if (owner == null) return null;
		TsunamiDebris piece = ModEntities.TSUNAMI_DEBRIS.create(level, EntitySpawnReason.TRIGGERED);
		if (piece == null) return null;
		piece.init(owner, ability, false);
		piece.entityData.set(BLOCK, Block.getId(state));
		piece.setPos(at.x, at.y, at.z);
		piece.maxLife = 20 * 30;
		piece.lastCarried = 0;
		level.addFreshEntity(piece);
		return piece;
	}

	/** The wave moves it towards {@code target} this tick. */
	public void carry(Vec3 target) {
		Vec3 v = target.subtract(position()).scale(0.45);
		if (v.lengthSqr() > 9) v = v.normalize().scale(3);
		setDeltaMovement(v);
		setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
		lastCarried = life;
	}

	/** Breaks up into its block's particles and is gone. */
	public void breakUp() {
		if (level() instanceof ServerLevel server) Fx.send(server, "water.debris_break", position(), Vec3.ZERO, 1f, blockId());
		discard();
	}

	@Override
	protected void serverTick(ServerLevel level) {
		// let go of: it sinks a moment, then breaks up
		if (life - lastCarried > 8) breakUp();
	}
}
