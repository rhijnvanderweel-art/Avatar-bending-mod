package com.avatarbending.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A ring of the air trial's course (decision 135), hanging in the sky: its middle is the entity's position, it faces
 * along {@code yaw}/{@code pitch} (the way to fly through it) with an opening of {@code radius}. {@code state} tells
 * everyone's client how to draw it: waiting (pale), the next one to fly through (golden, sparkling) or passed (a faint
 * green). The air trial ({@link com.avatarbending.trials.AirTrial}) places the rings, decides when one is passed and
 * takes them away again; they are never saved.
 */
public class TrialRing extends Entity {
	public static final int WAITING = 0, NEXT = 1, PASSED = 2;

	private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(TrialRing.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> FACE_YAW = SynchedEntityData.defineId(TrialRing.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> FACE_PITCH = SynchedEntityData.defineId(TrialRing.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(TrialRing.class, EntityDataSerializers.INT);

	public TrialRing(EntityType<? extends TrialRing> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(RADIUS, 3f);
		builder.define(FACE_YAW, 0f);
		builder.define(FACE_PITCH, 0f);
		builder.define(STATE, WAITING);
	}

	public void setup(float radius, float yaw, float pitch) {
		this.entityData.set(RADIUS, radius);
		this.entityData.set(FACE_YAW, yaw);
		this.entityData.set(FACE_PITCH, pitch);
	}

	public float radius() {
		return this.entityData.get(RADIUS);
	}

	/** Degrees, Minecraft's convention (0 looks south, +z). */
	public float faceYaw() {
		return this.entityData.get(FACE_YAW);
	}

	/** Degrees, Minecraft's convention (positive looks down). */
	public float facePitch() {
		return this.entityData.get(FACE_PITCH);
	}

	public int state() {
		return this.entityData.get(STATE);
	}

	public void setState(int state) {
		if (state() != state) this.entityData.set(STATE, state);
	}

	/** The way through the ring (unit vector). */
	public Vec3 normal() {
		return Vec3.directionFromRotation(facePitch(), faceYaw());
	}

	@Override
	public void tick() {
		super.tick();
		setDeltaMovement(Vec3.ZERO);
		if (!level().isClientSide() || state() != NEXT || this.random.nextInt(2) != 0) return;
		// the next ring sheds sparks round its rim
		Vec3 n = normal();
		Vec3 u = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : n.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 v = n.cross(u).normalize();
		double a = this.random.nextDouble() * Math.PI * 2;
		Vec3 at = position().add(u.scale(Math.cos(a) * radius())).add(v.scale(Math.sin(a) * radius()));
		level().addParticle(ParticleTypes.END_ROD, at.x, at.y, at.z, n.x * 0.02, 0.01, n.z * 0.02);
	}

	/** Seen from across the whole course (an entity of its size would otherwise vanish 64 blocks off). */
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 256 * 256;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
