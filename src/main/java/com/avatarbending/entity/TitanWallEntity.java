package com.avatarbending.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * Titan Wall's wall (decision 109): a slab of rock {@code width} wide and {@code fullHeight} tall that the ability
 * raises out of the ground (size = how far it is up) and then tips forward until it lies flat (tilt, 0-90 degrees),
 * hinged on its front foot. Only a picture: the ability decides who is trapped and who is crushed. Faces its yaw.
 */
public class TitanWallEntity extends BendingEffectEntity {
	private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(TitanWallEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> FULL_HEIGHT = SynchedEntityData.defineId(TitanWallEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> TILT = SynchedEntityData.defineId(TitanWallEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> CRUMBLE = SynchedEntityData.defineId(TitanWallEntity.class, EntityDataSerializers.FLOAT);

	public TitanWallEntity(EntityType<? extends TitanWallEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(WIDTH, 40f);
		builder.define(FULL_HEIGHT, 200f);
		builder.define(TILT, 0f);
		builder.define(CRUMBLE, 0f);
	}

	public void setup(float yaw, float width, float height, int life) {
		setYRot(yaw);
		entityData.set(WIDTH, width);
		entityData.set(FULL_HEIGHT, height);
		maxLife = life;
		setSize(0f);
	}

	public float width() {
		return entityData.get(WIDTH);
	}

	public float fullHeight() {
		return entityData.get(FULL_HEIGHT);
	}

	public float tilt() {
		return entityData.get(TILT);
	}

	public void setTilt(float degrees) {
		entityData.set(TILT, degrees);
	}

	/** 0..1: the fallen wall breaking apart and sinking into the ground. */
	public float crumble() {
		return entityData.get(CRUMBLE);
	}

	public void setCrumble(float f) {
		entityData.set(CRUMBLE, f);
	}

	@Override
	protected void serverTick(ServerLevel level) {
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 768 * 768;
	}
}
