package com.avatarbending.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.registry.ModEntities;

/**
 * Earth Wave: a rolling mound of earth that the bender stands on and steers with their movement keys, like the Water
 * Spout. It follows the ground, rolls up steps of a block and down slopes, and stops at anything taller. It is a
 * vehicle moved on the rider's own client (smooth riding); the server only enforces the rules through the ability
 * (no water, hits in front).
 */
public class EarthWaveMount extends BendingEffectEntity implements StandingRide {
	private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(EarthWaveMount.class, EntityDataSerializers.FLOAT);
	/** The ground's block (state id), for its colour. */
	private static final EntityDataAccessor<Integer> MATERIAL = SynchedEntityData.defineId(EarthWaveMount.class, EntityDataSerializers.INT);
	private static final String CFG = "abilities.earth.earth_wave";

	/** Client of the rider: current horizontal speed. */
	private Vec3 velocity = Vec3.ZERO;
	/** Client: smoothed movement per tick (the mound leans into it and rolls its rocks forward). */
	private double driftX, driftZ;

	public EarthWaveMount(EntityType<? extends EarthWaveMount> type, Level level) {
		super(type, level);
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HEIGHT, 1.3f);
		builder.define(MATERIAL, 0);
	}

	/** Raises the mound under the bender (standing at {@code ground}) and puts them on top. */
	public static EarthWaveMount spawn(Bender owner, AbilityDef def, boolean harmless, Vec3 ground, float height, int material, int maxTicks) {
		ServerLevel level = owner.level();
		EarthWaveMount m = new EarthWaveMount(ModEntities.EARTH_WAVE, level);
		m.init(owner, def, harmless);
		m.entityData.set(HEIGHT, height);
		m.entityData.set(MATERIAL, material);
		m.maxLife = maxTicks;
		m.setPos(ground.x, ground.y, ground.z);
		m.setYRot(owner.entity().getYRot());
		level.addFreshEntity(m);
		owner.entity().startRiding(m, true, true);
		return m;
	}

	public float height() {
		return this.entityData.get(HEIGHT);
	}

	public int material() {
		return this.entityData.get(MATERIAL);
	}

	public double driftX() {
		return driftX;
	}

	public double driftZ() {
		return driftZ;
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof LivingEntity le ? le : null;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().isEmpty();
	}

	/** The rider stands on top of the mound. */
	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		move.accept(passenger, getX(), getY() + height(), getZ());
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		return position().add(0, 0.1, 0);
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
		driftX += ((getX() - xo) - driftX) * 0.2;
		driftZ += ((getZ() - zo) - driftZ) * 0.2;
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (getFirstPassenger() == null && life > 2) discard();
	}

	/** Moves the mound from the rider's keys (where they look), following the ground. */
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
		wish = wish.scale(c.d("rideSpeed"));
		velocity = velocity.add(wish.subtract(velocity).scale(c.d("rideAcceleration")));
		Vec3 next = position().add(velocity);
		Double ground = supportAt(next);
		double y;
		if (ground == null) {
			y = getY() - 0.5; // over a drop: the mound pours down
		} else if (ground - getY() > 1.1) {
			velocity = Vec3.ZERO; // a wall or a step taller than a block: the mound stops against it
			next = position();
			y = getY();
		} else if (ground > getY()) {
			// up a step: onto it at once (part way up, the mound would be inside the step, and the server refuses that)
			y = ground;
		} else {
			// down: only once the whole mound is past the edge, where it is and where it goes (the server checks the drop
			// at the old spot first, then the move sideways), then smoothly
			Double here = supportAt(position());
			double floor = here == null ? ground : Math.max(ground, Math.min(here, getY()));
			y = Math.max(floor, getY() - 0.6);
		}
		setPos(next.x, y, next.z);
		setYRot(rider.getYRot());
	}

	/** The highest ground under the mound's footprint at {@code at} (its centre and corners), or null over a drop. */
	private Double supportAt(Vec3 at) {
		double half = getBbWidth() * 0.5;
		Double best = null;
		for (double[] o : new double[][] {{0, 0}, {-half, -half}, {half, -half}, {-half, half}, {half, half}}) {
			Double g = groundAt(at.add(o[0], 0, o[1]));
			if (g != null && (best == null || g > best)) best = g;
		}
		return best;
	}

	/** Top of the ground under a point: from a block and a bit above down to six below, or null over a drop. */
	private Double groundAt(Vec3 at) {
		BlockPos start = BlockPos.containing(at.x, at.y + 1.2, at.z);
		for (int dy = 0; dy <= 8; dy++) {
			BlockPos p = start.below(dy);
			BlockState s = level().getBlockState(p);
			if (!s.getFluidState().isEmpty()) return p.getY() + 1.0;
			if (s.isSolid()) return p.getY() + 1.0;
		}
		return null;
	}

	/** Server: true if the mound has rolled onto water or lava (it collapses there). */
	public boolean onFluid() {
		BlockPos below = BlockPos.containing(getX(), getY() - 0.5, getZ());
		return !level().getFluidState(below).isEmpty() || !level().getFluidState(below.above()).isEmpty();
	}
}
