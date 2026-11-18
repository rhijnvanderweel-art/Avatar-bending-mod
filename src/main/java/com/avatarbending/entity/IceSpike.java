package com.avatarbending.entity;

import java.util.List;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.water.WaterCombat;

/**
 * An ice spike. {@link #SHOT}: fired by Frost Barrage, flies straight and fast, point first, and shatters on what it
 * hits. {@link #FALL}: one of Icefall's spikes plunging down, smashing everyone near where it lands. {@link #DROPPED}:
 * left over when Frost Barrage ends; it falls to the ground, lies there harmless and melts away.
 */
public class IceSpike extends BendingEffectEntity {
	public static final int SHOT = 0;
	public static final int FALL = 1;
	public static final int DROPPED = 2;
	public static final int MELT_TICKS = 14;
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(IceSpike.class, EntityDataSerializers.INT);

	private float damage;
	private double knockback;
	private double hitRadius;
	private float wetSeconds;
	private double range;
	private double travelled;
	private int groundTicks;
	private int restingFor = -1;

	public IceSpike(EntityType<? extends IceSpike> type, Level level) {
		super(type, level);
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(KIND, SHOT);
	}

	public int kind() {
		return this.entityData.get(KIND);
	}

	private static IceSpike create(Bender owner, AbilityDef def, boolean harmless, int kind, Vec3 pos, Vec3 velocity, float size) {
		ServerLevel level = owner.level();
		IceSpike s = new IceSpike(ModEntities.ICE_SPIKE, level);
		s.init(owner, def, harmless);
		s.entityData.set(KIND, kind);
		s.setSize(size);
		s.setPos(pos.x, pos.y, pos.z);
		s.setDeltaMovement(velocity);
		s.face(velocity);
		return s;
	}

	/** Frost Barrage: a spike flying from {@code pos} along {@code dir}. */
	public static IceSpike shoot(Bender owner, AbilityDef def, boolean harmless, Vec3 pos, Vec3 dir, double speed, float size,
			float damage, double knockback, float wetSeconds, double range) {
		IceSpike s = create(owner, def, harmless, SHOT, pos, dir.normalize().scale(speed), size);
		s.damage = damage;
		s.knockback = knockback;
		s.wetSeconds = wetSeconds;
		s.range = range;
		s.maxLife = (int) (range / Math.max(0.1, speed)) + 20;
		owner.level().addFreshEntity(s);
		return s;
	}

	/** Icefall: a spike plunging straight down from {@code pos}. */
	public static IceSpike drop(Bender owner, AbilityDef def, boolean harmless, Vec3 pos, double speed, float size, float damage,
			double hitRadius, double knockback) {
		IceSpike s = create(owner, def, harmless, FALL, pos, new Vec3(0, -speed, 0), size);
		s.damage = damage;
		s.hitRadius = hitRadius;
		s.knockback = knockback;
		s.range = 64;
		s.maxLife = 120;
		owner.level().addFreshEntity(s);
		return s;
	}

	/** Frost Barrage ended: a leftover spike falls from where it floated, lies on the ground and melts. */
	public static IceSpike leftover(Bender owner, AbilityDef def, Vec3 pos, Vec3 pointing, float size, int groundTicks) {
		IceSpike s = create(owner, def, true, DROPPED, pos, Vec3.ZERO, size);
		s.face(pointing);
		s.groundTicks = groundTicks;
		s.maxLife = groundTicks + 200;
		owner.level().addFreshEntity(s);
		return s;
	}

	/** Points the spike along a direction (the renderer draws it along its rotation). */
	private void face(Vec3 v) {
		if (v.lengthSqr() < 1e-6) return;
		Vec3 d = v.normalize();
		setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
		setXRot((float) Math.toDegrees(-Math.asin(Math.max(-1, Math.min(1, d.y)))));
		yRotO = getYRot();
		xRotO = getXRot();
	}

	/** Ticks the spike has been lying on the ground (client and server), or -1. */
	public int restingFor() {
		return restingFor;
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved() || !level().isClientSide()) return;
		if (kind() == DROPPED) {
			droppedTick();
		} else {
			Vec3 p = position().add(getDeltaMovement());
			setPos(p.x, p.y, p.z); // client: same motion as the server, corrected by its updates
		}
	}

	@Override
	protected void serverTick(ServerLevel level) {
		switch (kind()) {
			case SHOT -> flyTick(level);
			case FALL -> {
				setDeltaMovement(getDeltaMovement().add(0, -0.05, 0));
				flyTick(level);
			}
			case DROPPED -> {
				droppedTick();
				if (restingFor > groundTicks + MELT_TICKS) discard();
			}
			default -> {
			}
		}
	}

	/** Falls under gravity until it rests on a block, then counts how long it has been lying there. */
	private void droppedTick() {
		if (restingFor >= 0) {
			restingFor++;
			return;
		}
		Vec3 v = getDeltaMovement().add(0, -0.06, 0);
		Vec3 from = position();
		Vec3 to = from.add(v);
		BlockHitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() != HitResult.Type.MISS) {
			Vec3 at = hit.getLocation();
			setPos(at.x, at.y + 0.05, at.z);
			setDeltaMovement(Vec3.ZERO);
			restingFor = 0;
			return;
		}
		setDeltaMovement(v.scale(0.98));
		setPos(to.x, to.y, to.z);
	}

	private void flyTick(ServerLevel level) {
		Vec3 v = getDeltaMovement();
		face(v);
		Vec3 from = position();
		Vec3 to = from.add(v);
		double reach = size() * 0.35;
		List<LivingEntity> hits = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(reach + 0.4), this::canAffect);
		LivingEntity first = null;
		double best = Double.MAX_VALUE;
		for (LivingEntity e : hits) {
			AABB box = e.getBoundingBox().inflate(reach);
			var clip = box.clip(from, to);
			if (box.contains(from) || clip.isPresent()) {
				double d = clip.map(from::distanceToSqr).orElse(0.0);
				if (d < best) {
					best = d;
					first = e;
				}
			}
		}
		BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (first != null && (block.getType() == HitResult.Type.MISS || block.getLocation().distanceToSqr(from) > best)) {
			impact(level, first.position().add(0, first.getBbHeight() * 0.5, 0), first);
			return;
		}
		if (block.getType() != HitResult.Type.MISS) {
			impact(level, block.getLocation(), null);
			return;
		}
		setPos(to.x, to.y, to.z);
		travelled += v.length();
		if (!harmless && life % 3 == 0) WaterCombat.quench(level, getBoundingBox().inflate(0.4));
		if (travelled > range) impact(level, position(), null);
	}

	private void impact(ServerLevel level, Vec3 at, LivingEntity direct) {
		Bender owner = ownerBender();
		boolean big = size() >= 2f;
		Fx.send(level, "water.spike_shatter", at, getDeltaMovement().normalize(), size(), kind());
		BendingSounds.play(level, at, kind() == FALL ? "water.icefall_smash" : "water.spike_hit", big ? 1.3f : 1f);
		if (owner != null) {
			boolean hit = false;
			if (kind() == SHOT && direct != null) {
				hit = WaterCombat.iceHit(owner, direct, ability, damage, getDeltaMovement(), knockback, 0.1, harmless) > 0;
				if (hit) WaterCombat.soak(direct, wetSeconds, harmless);
			} else if (kind() == FALL) {
				for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(hitRadius, hitRadius + 1, hitRadius),
						e -> canAffect(e) && e.position().distanceTo(at) <= hitRadius + e.getBbWidth())) {
					hit |= WaterCombat.iceHit(owner, e, ability, damage, e.position().subtract(at), knockback, 0.3, harmless) > 0;
				}
			}
			if (hit && owner.player() != null) Progression.awardHit(owner.player(), ability);
		}
		discard();
	}
}
