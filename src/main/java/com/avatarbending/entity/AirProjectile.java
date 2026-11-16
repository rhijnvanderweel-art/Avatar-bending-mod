package com.avatarbending.entity;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
import com.avatarbending.combat.Modifiers;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;

/**
 * A flying wave of air: Gust (stops at the first entity), Gale Slash blade and Sky Tempest slice (cut through every
 * entity on their path). Moves in a straight line at constant speed on both sides; hits are decided on the server.
 */
public class AirProjectile extends BendingEffectEntity {
	public static final int GUST = 0;
	public static final int BLADE = 1;
	public static final int SLICE = 2;
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(AirProjectile.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> ROLL = SynchedEntityData.defineId(AirProjectile.class, EntityDataSerializers.FLOAT);

	private float damage;
	private float knockback;
	private float knockbackUp;
	private double range;
	private double travelled;
	private final Set<UUID> hit = new HashSet<>();

	public AirProjectile(EntityType<? extends AirProjectile> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(KIND, GUST);
		builder.define(ROLL, 0f);
	}

	public int kind() {
		return this.entityData.get(KIND);
	}

	/** Tilt of a slice around its flight direction, in degrees (visual only). */
	public float roll() {
		return this.entityData.get(ROLL);
	}

	/** Creates and adds a projectile. {@code size} is the width of the wave in blocks. */
	public static AirProjectile spawn(Bender owner, AbilityDef def, boolean harmless, int kind, Vec3 pos, Vec3 dir,
			double speed, float size, float damage, float knockback, float knockbackUp, double range, float roll) {
		ServerLevel level = owner.level();
		AirProjectile p = new AirProjectile(ModEntities.AIR_PROJECTILE, level);
		p.init(owner, def, harmless);
		p.entityData.set(KIND, kind);
		p.entityData.set(ROLL, roll);
		p.setSize(size);
		p.damage = damage;
		p.knockback = knockback;
		p.knockbackUp = knockbackUp;
		range *= Modifiers.range(owner, def); // the wind staff
		p.range = range;
		p.maxLife = (int) Math.ceil(range / Math.max(0.1, speed)) + 5;
		p.setPos(pos.x, pos.y, pos.z);
		Vec3 v = dir.normalize().scale(speed);
		p.setDeltaMovement(v);
		p.setYRot((float) (Math.atan2(-v.x, v.z) * 180 / Math.PI));
		p.setXRot((float) (-Math.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)) * 180 / Math.PI));
		level.addFreshEntity(p);
		return p;
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved() || level() instanceof ServerLevel) return;
		Vec3 p = position().add(getDeltaMovement());
		setPos(p.x, p.y, p.z); // client: same straight-line motion as the server, corrected by its updates
	}

	@Override
	protected void serverTick(ServerLevel level) {
		Vec3 v = getDeltaMovement();
		Vec3 from = position();
		Vec3 to = from.add(v);
		double reach = size() * 0.5 + 0.3;
		// only the open part of this tick's step reaches anyone: nobody is hit on the far side of a wall
		BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();

		List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class,
				new AABB(from, end).inflate(reach + 1.0), e -> canAffect(e) && !hit.contains(e.getUUID()));
		candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
		for (LivingEntity target : candidates) {
			AABB box = target.getBoundingBox().inflate(reach);
			if (!box.contains(from) && box.clip(from, end).isEmpty()) continue;
			// a wide blade's edge must not reach round a corner either
			if (!box.contains(from) && !clearLine(level, from, target.getBoundingBox().getCenter())) continue;
			hitEntity(level, target, v);
			if (kind() == GUST) {
				discard();
				return;
			}
		}

		if (block.getType() != HitResult.Type.MISS) {
			Fx.send(level, "air.burst", block.getLocation(), v.normalize().scale(-1), size(), 0xFFFFFF);
			BendingSounds.play(level, block.getLocation(), "air.impact", 0.6f);
			discard();
			return;
		}
		setPos(to.x, to.y, to.z);
		travelled += v.length();
		if (travelled >= range) {
			Fx.send(level, "air.fade", to, v.normalize(), size(), 0xFFFFFF);
			discard();
		}
	}

	private void hitEntity(ServerLevel level, LivingEntity target, Vec3 v) {
		hit.add(target.getUUID());
		Vec3 at = target.position().add(0, target.getBbHeight() * 0.5, 0);
		Fx.send(level, "air.burst", at, v.normalize(), size(), 0xFFFFFF);
		BendingSounds.play(level, at, "air.impact", 1f);
		if (harmless) return;
		float dealt = BendingDamage.hurt(owner, target, ability, BendingDamage.Kind.AIR, damage);
		if (dealt > 0 && target.isOnFire()) {
			// air feeds fire: a burning target hit by wind burns longer
			target.setRemainingFireTicks(target.getRemainingFireTicks() + BendingConfig.get().i("air.feedsFireTicks"));
		}
		if (dealt > 0) {
			BendingDamage.knockback(owner, target, v, knockback, knockbackUp);
			if (owner.player() != null && hit.size() == 1) Progression.awardHit(owner.player(), ability);
		}
	}
}
