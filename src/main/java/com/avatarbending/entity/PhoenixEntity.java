package com.avatarbending.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Phoenix Dive's firebird (decision 109): a great bird of fire the avatar flies from its own eyes. The ability steers
 * it each tick ({@link #steer}); it reports when it strikes a block or a creature ({@link #struck()}), and the ability
 * makes the explosion. The client follows it with the avatar's camera and draws wings, tail and a trail of fire.
 */
public class PhoenixEntity extends BendingEffectEntity {
	private Vec3 struckAt;

	public PhoenixEntity(EntityType<? extends PhoenixEntity> type, Level level) {
		super(type, level);
	}

	/** Server: turns towards {@code wanted} (by at most {@code turn} per tick) and flies on at {@code speed}. */
	public void steer(Vec3 wanted, double speed, double turn) {
		Vec3 v = getDeltaMovement();
		Vec3 now = v.lengthSqr() < 1e-6 ? wanted : v.normalize();
		Vec3 dir = now.add(wanted.subtract(now).scale(turn)).normalize();
		setDeltaMovement(dir.scale(speed));
		setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
		setXRot((float) Math.toDegrees(-Math.asin(Math.max(-1, Math.min(1, dir.y)))));
	}

	/** Where it struck, or null while it still flies. */
	public Vec3 struck() {
		return struckAt;
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (struckAt != null) return;
		Vec3 from = position();
		Vec3 to = from.add(getDeltaMovement());
		HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
		Vec3 end = hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(1.2), this::canAffect)) {
			struckAt = e.position().add(0, e.getBbHeight() * 0.5, 0);
			return;
		}
		if (hit.getType() != HitResult.Type.MISS) {
			struckAt = hit.getLocation();
			setPos(struckAt.x, struckAt.y, struckAt.z);
			return;
		}
		setPos(to.x, to.y, to.z);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 256 * 256;
	}
}
