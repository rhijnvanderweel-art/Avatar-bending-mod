package com.avatarbending.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.registry.ModEntities;

/**
 * Water Spout: a twisting column of water, like a water tornado, standing on the water surface with its rider on top. It is a vehicle that
 * the rider steers with their movement keys on their own client (like a boat), so the ride is smooth and every other
 * player sees the column and the rider move together. It only ever moves over water: at the shore it stops. The
 * server side only checks the rules (still over water, not standing still for too long) through the ability.
 */
public class WaterSpout extends BendingEffectEntity implements StandingRide {
	private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(WaterSpout.class, EntityDataSerializers.FLOAT);
	private static final String CFG = "abilities.water.water_spout";

	/** Client of the rider: current horizontal speed. */
	private Vec3 velocity = Vec3.ZERO;
	/** Client: smoothed horizontal movement per tick (the column's foot trails behind it, like a tornado). */
	private double driftX, driftZ;

	public WaterSpout(EntityType<? extends WaterSpout> type, Level level) {
		super(type, level);
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HEIGHT, 4f);
	}

	/** Raises a spout on the water surface at {@code surface} and puts the bender on top. */
	public static WaterSpout spawn(Bender owner, AbilityDef def, boolean harmless, Vec3 surface, float height, int maxTicks) {
		ServerLevel level = owner.level();
		WaterSpout s = new WaterSpout(ModEntities.WATER_SPOUT, level);
		s.init(owner, def, harmless);
		s.entityData.set(HEIGHT, height);
		s.maxLife = maxTicks;
		s.setPos(surface.x, surface.y, surface.z);
		s.setYRot(owner.entity().getYRot());
		level.addFreshEntity(s);
		owner.entity().startRiding(s, true, true);
		return s;
	}

	public float height() {
		return this.entityData.get(HEIGHT);
	}

	/**
	 * The column's height right now: it rises out of the water over {@code riseTicks} (fast, then easing in), and the
	 * rider rises with it; after that the full {@link #height()}.
	 */
	public float currentHeight(float partialTick) {
		int rise = Math.max(1, BendingConfig.get().i(CFG + ".riseTicks"));
		float t = Math.min(1f, (tickCount + partialTick) / rise);
		float eased = 1f - (1f - t) * (1f - t) * (1f - t);
		return Math.max(0.35f, height() * eased);
	}

	/** True while the column is still rising out of the water. */
	public boolean rising() {
		return tickCount < BendingConfig.get().i(CFG + ".riseTicks");
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof LivingEntity le ? le : null;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().isEmpty();
	}

	/** The rider stands on top of the column (and rises with it while it forms). */
	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		move.accept(passenger, getX(), getY() + currentHeight(0f), getZ());
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		return position().add(0, currentHeight(0f), 0);
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved()) return;
		if (isLocalInstanceAuthoritative()) steer();
	}

	@Override
	protected void clientTick() {
		super.clientTick();
		driftX += ((getX() - xo) - driftX) * 0.15;
		driftZ += ((getZ() - zo) - driftZ) * 0.15;
	}

	public double driftX() {
		return driftX;
	}

	public double driftZ() {
		return driftZ;
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (getFirstPassenger() == null && life > 2) discard();
	}

	/** Moves the column from the rider's keys (where they look), keeping it on the water surface. */
	private void steer() {
		LivingEntity rider = getControllingPassenger();
		if (rider == null) return;
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		Vec2 keys = level().isClientSide() ? ClientBridge.get().localMoveInput(rider) : new Vec2(rider.xxa, rider.zza);
		if (keys == null) keys = Vec2.ZERO;
		double yaw = Math.toRadians(rider.getYRot());
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 left = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
		Vec3 wish = forward.scale(keys.y).add(left.scale(keys.x));
		if (wish.lengthSqr() > 1) wish = wish.normalize();
		wish = wish.scale(c.d("speed"));
		// ease towards the wanted speed: the column gathers speed and glides to a stop
		velocity = velocity.add(wish.subtract(velocity).scale(c.d("acceleration")));
		Vec3 next = position().add(velocity);
		Double surface = surfaceBelow(next, c.i("maxWaterDepthSearch"));
		if (surface == null) {
			// the shore: the column cannot leave the water
			velocity = Vec3.ZERO;
			surface = surfaceBelow(position(), c.i("maxWaterDepthSearch"));
			next = position();
		}
		double y = surface == null ? getY() : getY() + (surface - getY()) * 0.5;
		setPos(next.x, y, next.z);
		setYRot(rider.getYRot());
	}

	/** Height of the water surface under a point (searching down), or null if there is no water below. */
	private Double surfaceBelow(Vec3 at, int depth) {
		BlockPos start = BlockPos.containing(at.x, at.y + 1.0, at.z);
		for (int dy = 0; dy <= depth + 1; dy++) {
			BlockPos p = start.below(dy);
			FluidState f = level().getFluidState(p);
			if (f.is(FluidTags.WATER)) return p.getY() + (double) f.getHeight(level(), p);
			if (!level().getBlockState(p).isAir() && !level().getBlockState(p).canBeReplaced()) return null;
		}
		return null;
	}

	/** Server: true while there is water under the column. */
	public boolean overWater() {
		return surfaceBelow(position(), BendingConfig.get().i(CFG + ".maxWaterDepthSearch")) != null;
	}
}
