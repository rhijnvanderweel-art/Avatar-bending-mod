package com.avatarbending.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.koizilla.WaterShape;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.ability.koizilla.KoizillaEntities;

/**
 * The Koizilla's water form (decision 128): the mass of living water a Koizilla becomes to travel, with La's blue light
 * moving in it. The player who became it moves themselves, lying down (so they fit through any gap a block high), and
 * this entity only follows them: it knows how big the water is meant to be ({@link #targetSize()}, the mouse wheel),
 * what it is doing ({@link #phase()}: pouring itself out of the giant, travelling, swelling back into the giant,
 * fading) and the shape the space round it gives it ({@link WaterShape}, measured on both sides). Clients draw it
 * ({@code KoiWaterRenderer}); on the server a {@link KoiBody} piece the size of the water lets whatever hits it hit
 * the player inside.
 */
public class KoiWaterEntity extends BendingEffectEntity {
	private static final EntityDataAccessor<Float> TARGET = SynchedEntityData.defineId(KoiWaterEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(KoiWaterEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> PHASE_AT = SynchedEntityData.defineId(KoiWaterEntity.class, EntityDataSerializers.INT);
	private static final String CFG = "abilities.koizilla.water_form";

	/** What the water is doing ({@link #phase()}). */
	public static final int FORMING = 0, ACTIVE = 1, REGROW = 2, FADING = 3;

	/** Both sides: the shape the space gives the water (measured every few ticks), and the one before it. */
	private final WaterShape shape = new WaterShape(), previous = new WaterShape();
	private boolean measured;
	/** Both sides: the size it shows, following the chosen size smoothly. */
	private float shown = -1f, shownO;
	/** Server: the piece that can be hit. */
	private KoiBody part;

	public KoiWaterEntity(EntityType<? extends KoiWaterEntity> type, Level level) {
		super(type, level);
		setNoGravity(true);
		this.noPhysics = true;
		this.maxLife = Integer.MAX_VALUE;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(TARGET, 0.3f);
		builder.define(PHASE, FORMING);
		builder.define(PHASE_AT, 0);
	}

	private int now() {
		return (int) level().getGameTime();
	}

	/** Server: the size the player chose (0..1). */
	public void setTargetSize(float size) {
		this.entityData.set(TARGET, Mth.clamp(size, 0f, 1f));
	}

	public float targetSize() {
		return this.entityData.get(TARGET);
	}

	/** Server: the water starts doing something else now. */
	public void setPhase(int phase) {
		this.entityData.set(PHASE_AT, now());
		this.entityData.set(PHASE, phase);
	}

	public int phase() {
		return this.entityData.get(PHASE);
	}

	/** Ticks since the phase began. */
	public float phaseAge(float partialTick) {
		return now() - this.entityData.get(PHASE_AT) + partialTick;
	}

	/** The size it shows now (0..1), easing towards the chosen size. */
	public float shownSize(float partialTick) {
		return Mth.lerp(partialTick, shownO, shown < 0 ? targetSize() : shown);
	}

	/** The shape measured last. */
	public WaterShape shape() {
		return shape;
	}

	/** The shape measured before it (clients blend the two). */
	public WaterShape previousShape() {
		return previous;
	}

	/** The player whose water this is. */
	public LivingEntity player() {
		return ownerEntity() instanceof LivingEntity le ? le : null;
	}

	/** Where the player's feet are, between ticks. */
	public Vec3 feet(float partialTick) {
		LivingEntity p = player();
		if (p == null || phase() == FADING) return position();
		return new Vec3(Mth.lerp(partialTick, p.xo, p.getX()), Mth.lerp(partialTick, p.yo, p.getY()), Mth.lerp(partialTick, p.zo, p.getZ()));
	}

	/** The way the water faces: the way its player's body faces. */
	public float facing(float partialTick) {
		LivingEntity p = player();
		return p == null ? getYRot() : Mth.rotLerp(partialTick, p.yBodyRotO, p.yBodyRot);
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved()) return;
		LivingEntity p = player();
		// fading, the water stays where the giant rose out of it (its player is up in the chest by then)
		if (p != null && phase() != FADING) {
			setPos(p.getX(), p.getY(), p.getZ());
			setYRot(p.yBodyRot);
		}
		float target = targetSize();
		shownO = shown < 0 ? target : shown;
		shown = shown < 0 ? target : shown + (target - shown) * 0.18f;
		if (!measured || life % 3 == 0) {
			previous.set(measured ? shape : previous);
			shape.measure(level(), position(), getYRot(), shown);
			if (!measured) previous.set(shape);
			measured = true;
		}
	}

	@Override
	protected void serverTick(ServerLevel level) {
		LivingEntity p = player();
		if (p == null || !p.isAlive() || p.level() != level) {
			discard();
			return;
		}
		if (phase() == FADING && phaseAge(0f) > BendingConfig.get().i("koizilla.growTicks") + 10) {
			discard();
			return;
		}
		// the piece that can be hit: the size of the water while it travels
		if (phase() == ACTIVE || phase() == FORMING) {
			if (part == null || part.isRemoved()) {
				part = KoizillaEntities.KOI_BODY.create(level, EntitySpawnReason.TRIGGERED);
				if (part != null) {
					part.attachWater(this);
					level.addFreshEntity(part);
				}
			} else {
				part.followWater(this);
			}
		} else if (part != null) {
			part.discard();
			part = null;
		}
		int every = 8;
		if (life % every == 0) {
			com.avatarbending.world.TempLights.light(level, p.position().add(0, 0.8, 0), BendingConfig.get().i(CFG + ".lightLevel"), every + 4);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (part != null) part.discard();
		super.remove(reason);
	}

	/** It follows its player wherever they are seen from: its box says nothing about its size. */
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 256 * 256;
	}

	/** True if {@code e} is the player of this water. */
	public boolean isPlayer(Entity e) {
		return e != null && e == player();
	}
}
