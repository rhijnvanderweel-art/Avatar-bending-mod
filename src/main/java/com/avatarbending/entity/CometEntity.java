package com.avatarbending.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.net.Fx;

/**
 * Comet Fall's meteor (decision 109): a burning ball of rock {@code size} blocks across that falls from high in the sky
 * onto a fixed point over {@code fallTicks}, faster and faster, wrapped in the fire of its fall through the air. The
 * ability does the impact when {@link #landed()} turns true. Synced: the size; the client draws the rock, the burning
 * shell, the long trail of fire behind it and the glow of the air it tears through.
 */
public class CometEntity extends BendingEffectEntity {
	private Vec3 start = Vec3.ZERO;
	private Vec3 target = Vec3.ZERO;
	private int fallTicks = 100;
	private boolean landed;

	public CometEntity(EntityType<? extends CometEntity> type, Level level) {
		super(type, level);
	}

	public void setup(Vec3 from, Vec3 to, int ticks, float size) {
		start = from;
		target = to;
		fallTicks = Math.max(1, ticks);
		maxLife = ticks + 40;
		setSize(size);
		setPos(from.x, from.y, from.z);
		Vec3 dir = to.subtract(from).normalize();
		setDeltaMovement(dir);
		setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
		setXRot((float) Math.toDegrees(-Math.asin(Math.max(-1, Math.min(1, dir.y)))));
	}

	public boolean landed() {
		return landed;
	}

	public Vec3 target() {
		return target;
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (landed) return;
		double f = Math.min(1.0, life / (double) fallTicks);
		// accelerating: slow and huge at first, then it plunges
		double eased = f * f * (0.4 + 0.6 * f) / (0.4 + 0.6);
		Vec3 now = start.add(target.subtract(start).scale(Math.min(1.0, eased)));
		setDeltaMovement(now.subtract(position()));
		setPos(now.x, now.y, now.z);
		if (f >= 1.0) landed = true;
		if (life % 3 == 0) Fx.send(level, "fire.comet_trail", position(), target.subtract(start).normalize(), size(), 0);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 1024 * 1024;
	}
}
