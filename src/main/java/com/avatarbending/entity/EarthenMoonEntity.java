package com.avatarbending.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Earthen Moon's ball (decisions 109, 113): a moon of real blocks that the ability builds up high in the air and then
 * hurls down. Synced for the renderer, which builds it from a block shape modelled in Blender: how far it is built
 * (0-1), its full radius, and the palette of blocks torn from the ground ("block state id:count,..."; the faces wear
 * those blocks' own textures). Size is its current radius (for hits); colour is the ground's average colour (for the
 * dust). The ability moves it ({@link #flyTo}) and does the impact; this only carries the look.
 */
public class EarthenMoonEntity extends BendingEffectEntity {
	private static final EntityDataAccessor<Float> BUILD = SynchedEntityData.defineId(EarthenMoonEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> FULL_RADIUS = SynchedEntityData.defineId(EarthenMoonEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<String> PALETTE = SynchedEntityData.defineId(EarthenMoonEntity.class, EntityDataSerializers.STRING);
	private Vec3 from;
	private Vec3 to;
	private int flyTicks;
	private int flyStart = -1;

	public EarthenMoonEntity(EntityType<? extends EarthenMoonEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(BUILD, 0f);
		builder.define(FULL_RADIUS, 25f);
		builder.define(PALETTE, "");
	}

	public void setup(int life, float fullRadius) {
		maxLife = life;
		setSize(0.5f);
		entityData.set(FULL_RADIUS, fullRadius);
	}

	/** 0..1: how much of the ball is built. */
	public float build() {
		return entityData.get(BUILD);
	}

	public void setBuild(float f) {
		entityData.set(BUILD, Math.max(0f, Math.min(1f, f)));
	}

	public float fullRadius() {
		return entityData.get(FULL_RADIUS);
	}

	public String palette() {
		return entityData.get(PALETTE);
	}

	public void setPalette(String palette) {
		if (!palette.equals(palette())) entityData.set(PALETTE, palette);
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
