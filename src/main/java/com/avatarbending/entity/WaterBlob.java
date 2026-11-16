package com.avatarbending.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;

/**
 * Icefall's water: a wobbling mass pulled from the source up to a point high in front of the bender, where it hangs
 * for a moment, freezes into spikes and drops them onto the spot below.
 */
public class WaterBlob extends BendingEffectEntity {
	public static final int RISING = 0;
	public static final int HANGING = 1;
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(WaterBlob.class, EntityDataSerializers.INT);

	public record Spikes(int count, double spread, float size, double fallSpeed, float damage, double hitRadius, double knockback) {
	}

	private Vec3 from = Vec3.ZERO;
	private Vec3 to = Vec3.ZERO;
	private int riseTicks;
	private int hangTicks;
	private int stateAge;
	private Spikes spikes;

	public WaterBlob(EntityType<? extends WaterBlob> type, Level level) {
		super(type, level);
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(STATE, RISING);
	}

	public int state() {
		return this.entityData.get(STATE);
	}

	public static WaterBlob raise(Bender owner, AbilityDef def, boolean harmless, Vec3 from, Vec3 to, int riseTicks, int hangTicks,
			float size, Spikes spikes) {
		ServerLevel level = owner.level();
		WaterBlob b = new WaterBlob(ModEntities.WATER_BLOB, level);
		b.init(owner, def, harmless);
		b.setSize(size);
		b.from = from;
		b.to = to;
		b.riseTicks = Math.max(1, riseTicks);
		b.hangTicks = hangTicks;
		b.spikes = spikes;
		b.maxLife = riseTicks + hangTicks + 40;
		b.setPos(from.x, from.y, from.z);
		level.addFreshEntity(b);
		return b;
	}

	@Override
	protected void serverTick(ServerLevel level) {
		stateAge++;
		if (state() == RISING) {
			double t = Math.min(1.0, stateAge / (double) riseTicks);
			double ease = t * t * (3 - 2 * t);
			// an arc: up first, then over
			Vec3 flat = from.add(to.subtract(from).multiply(ease, 0, ease));
			double y = from.y + (to.y - from.y) * Math.sin(t * Math.PI * 0.5);
			setPos(flat.x, y, flat.z);
			if (stateAge % 3 == 0) Fx.send(level, "water.drip", position(), Vec3.ZERO, size(), 0);
			if (t >= 1) {
				this.entityData.set(STATE, HANGING);
				stateAge = 0;
			}
		} else {
			double bob = Math.sin(life * 0.4) * 0.06;
			setPos(to.x, to.y + bob, to.z);
			if (stateAge >= hangTicks) freeze(level);
		}
	}

	/** The water turns to ice and the spikes plunge down. */
	private void freeze(ServerLevel level) {
		Bender owner = ownerBender();
		Fx.send(level, "water.freeze_burst", position(), Vec3.ZERO, size(), 0);
		BendingSounds.play(level, position(), "water.icefall_freeze", 1f);
		if (owner != null && spikes != null) {
			RandomSource r = level.getRandom();
			for (int i = 0; i < spikes.count(); i++) {
				double a = spikes.count() == 1 ? 0 : i * Math.PI * 2 / spikes.count() + r.nextDouble() * 0.6;
				double d = spikes.count() == 1 ? 0 : spikes.spread() * (0.4 + 0.6 * r.nextDouble());
				Vec3 at = position().add(Math.cos(a) * d, -0.3 + r.nextDouble() * 0.4, Math.sin(a) * d);
				// spikes start a little apart in time, like they snap off one after another
				IceSpike s = IceSpike.drop(owner, ability, harmless, at, spikes.fallSpeed() * (0.85 + 0.3 * r.nextDouble()), spikes.size(),
						spikes.damage(), spikes.hitRadius(), spikes.knockback());
				s.setDeltaMovement(s.getDeltaMovement().scale(0.4 + 0.15 * i));
			}
		}
		discard();
	}

	/** Ground under the hang point (where the spikes will land), for the target marker. */
	public static Vec3 groundBelow(ServerLevel level, Vec3 at) {
		BlockPos p = BlockPos.containing(at);
		for (int i = 0; i < 24; i++) {
			if (level.getBlockState(p.below(i)).isSolid()) return new Vec3(at.x, p.below(i).getY() + 1.0, at.z);
		}
		return at.add(0, -6, 0);
	}
}
