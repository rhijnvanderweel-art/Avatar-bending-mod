package com.avatarbending.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Earthen Moon's ball (decision 109): a sphere of earth and rock that the ability builds up block by block high in
 * the air (size = its current radius; colour = the average colour of the ground it was torn from) and then hurls down.
 * The ability moves it ({@link #flyTo}) and does the impact; this only carries the look.
 */
public class EarthenMoonEntity extends BendingEffectEntity {
	private Vec3 from;
	private Vec3 to;
	private int flyTicks;
	private int flyStart = -1;

	public EarthenMoonEntity(EntityType<? extends EarthenMoonEntity> type, Level level) {
		super(type, level);
	}

	public void setup(int life) {
		maxLife = life;
		setSize(0.5f);
	}

	/** Server: from now on it plunges to {@code target} over {@code ticks}, faster and faster. */
	public void flyTo(Vec3 target, int ticks) {
		from = position();
		to = target;
		flyTicks = Math.max(1, ticks);
		flyStart = life;
	}

	/** 0..1 of the plunge (0 while it is still being built). */
	public double flight() {
		return flyStart < 0 ? 0 : Math.min(1.0, (life - flyStart) / (double) flyTicks);
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (flyStart < 0) return;
		double f = flight();
		Vec3 now = from.add(to.subtract(from).scale(f * f));
		setDeltaMovement(now.subtract(position()));
		setPos(now.x, now.y, now.z);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 768 * 768;
	}
}
