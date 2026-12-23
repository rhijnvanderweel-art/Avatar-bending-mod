package com.avatarbending.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.water.WaterAbilities;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;
import com.avatarbending.water.WaterCombat;
import com.avatarbending.world.TempBlocks;

/**
 * Crashing Wave: a wave of water {@link #size()} wide and {@link #height()} tall rolling along the ground. Whoever it
 * reaches is swept along with it until it has rolled out (hurt once, or every {@code hitInterval} ticks at full moon).
 * A wall in its way (more solid blocks across its front than {@code wallTolerance}) makes it smash against it and
 * collapse. Its bender can ride on top; a full-moon wave also turns where its rider looks. It puts out fires it rolls
 * over and quenches fire attacks. Water is never placed in the world.
 */
public class WaterWave extends BendingEffectEntity implements StandingRide {
	public static final int ROLLING = 0;
	public static final int CRASHING = 1;
	public static final int FADING = 2;
	public static final int CRASH_TICKS = 12;
	public static final int FADE_TICKS = 14;
	private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(WaterWave.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(WaterWave.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> BIG = SynchedEntityData.defineId(WaterWave.class, EntityDataSerializers.BOOLEAN);

	private Vec3 dir = new Vec3(0, 0, 1);
	private double speed;
	private double range;
	private double travelled;
	private float damage;
	private double knockback;
	private int hitInterval;
	private double carry;
	private int wallTolerance;
	private double steerDegrees;
	private LivingEntity rider;
	/** Whoever stands on it like a surfer by now (decision 139). */
	private LivingEntity surfer;
	private static final String SURF = "water/crashing_wave_ride";
	/** When the push of the release is over and the surfer's stance begins, in ticks. */
	private static final int SURF_FROM = 8;
	private int stateAge;
	/** Ticks in a row with no ground under the wave (it pours off a cliff). */
	private int airTicks;
	private static final int MAX_AIR_TICKS = 8;
	private boolean hitAny;
	private final Map<UUID, Integer> lastHit = new HashMap<>();
	/** Client: own tick count when the state last changed (for the crash and fade animations). */
	private int clientStateStart;

	public WaterWave(EntityType<? extends WaterWave> type, Level level) {
		super(type, level);
		setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HEIGHT, 2f);
		builder.define(STATE, ROLLING);
		builder.define(BIG, false);
	}

	public record Params(float width, float height, double speed, double range, float damage, double knockback, int hitInterval,
			double carry, int wallTolerance, double steerDegrees, boolean big) {
	}

	public static WaterWave spawn(Bender owner, AbilityDef def, boolean harmless, Vec3 at, Vec3 dir, Params p, boolean ride) {
		ServerLevel level = owner.level();
		WaterWave w = new WaterWave(ModEntities.WATER_WAVE, level);
		w.init(owner, def, harmless);
		w.setSize(p.width());
		w.entityData.set(HEIGHT, p.height());
		w.entityData.set(BIG, p.big());
		w.dir = new Vec3(dir.x, 0, dir.z).normalize();
		w.speed = p.speed();
		w.range = p.range();
		w.damage = p.damage();
		w.knockback = p.knockback();
		w.hitInterval = p.hitInterval();
		w.carry = p.carry();
		w.wallTolerance = p.wallTolerance();
		w.steerDegrees = p.steerDegrees();
		w.maxLife = (int) (p.range() / Math.max(0.05, p.speed())) + CRASH_TICKS + FADE_TICKS + 40;
		w.setPos(at.x, at.y, at.z);
		w.setYRot(yawOf(w.dir));
		level.addFreshEntity(w);
		if (ride) {
			w.rider = owner.entity();
			owner.entity().startRiding(w, true, true);
		}
		BendingSounds.play(level, at, "water.wave_release", p.big() ? 1.4f : 1f);
		return w;
	}

	private static float yawOf(Vec3 d) {
		return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
	}

	public float height() {
		return this.entityData.get(HEIGHT);
	}

	public int state() {
		return this.entityData.get(STATE);
	}

	public boolean big() {
		return this.entityData.get(BIG);
	}

	/** Ticks since the wave started crashing or fading (client and server). */
	public int stateAge() {
		return level().isClientSide() ? tickCount - clientStateStart : stateAge;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (STATE.equals(accessor) && level().isClientSide()) clientStateStart = tickCount;
	}

	private void setState(int state) {
		this.entityData.set(STATE, state);
		stateAge = 0;
	}

	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		move.accept(passenger, getX(), getY() + height() * 0.85, getZ());
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		return position().add(0, height() * 0.85, 0);
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().isEmpty();
	}

	@Override
	protected void serverTick(ServerLevel level) {
		stateAge++;
		surf();
		switch (state()) {
			case ROLLING -> roll(level);
			case CRASHING -> {
				if (stateAge >= CRASH_TICKS) end();
			}
			case FADING -> {
				if (!move(level, speed * Math.max(0, 1 - stateAge / (double) FADE_TICKS))) end();
				if (!isRemoved()) sweep(level, 0.5);
				if (stateAge >= FADE_TICKS) end();
			}
			default -> {
			}
		}
	}

	/** Its rider stands like a surfer from the moment the push of the release is over until they step off. */
	private void surf() {
		boolean on = rider != null && rider.getVehicle() == this;
		if (on && surfer == null && life >= SURF_FROM) {
			surfer = rider;
			AnimationSync.play(surfer, SURF);
		} else if (!on && surfer != null) {
			AnimationSync.stopIfPlaying(surfer, SURF);
			surfer = null;
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (surfer != null) {
			AnimationSync.stopIfPlaying(surfer, SURF);
			surfer = null;
		}
		super.remove(reason);
	}

	private void roll(ServerLevel level) {
		if (rider != null && rider.getVehicle() != this) rider = null; // the rider jumped off
		if (steerDegrees > 0 && rider != null) {
			Vec3 look = rider.getLookAngle();
			Vec3 want = new Vec3(look.x, 0, look.z);
			if (want.lengthSqr() > 1e-4) {
				double a = Math.atan2(dir.z, dir.x);
				double b = Math.atan2(want.z, want.x);
				double diff = Math.atan2(Math.sin(b - a), Math.cos(b - a));
				double step = Math.toRadians(steerDegrees);
				a += Math.max(-step, Math.min(step, diff));
				dir = new Vec3(Math.cos(a), 0, Math.sin(a));
				setYRot(yawOf(dir));
			}
		}
		if (wallAhead(level) || !move(level, speed)) {
			crash(level);
			return;
		}
		if (isRemoved()) return;
		travelled += speed;
		sweep(level, 1.0);
		if (!harmless && life % 4 == 0) WaterCombat.quench(level, box());
		if (life % 3 == 0) Fx.send(level, "water.wave_trail", position(), dir, size(), big() ? 1 : 0);
		if (travelled >= range) setState(FADING);
	}

	/**
	 * One step forward, following the ground: the wave pours down slopes and rolls up steps of one block. Returns false
	 * if the ground ahead rises more than that (a tree trunk, a pillar, a house corner): the wave breaks on it. Over a
	 * drop with no ground in reach it falls and, after a few ticks of that, has poured away.
	 */
	private boolean move(ServerLevel level, double step) {
		Vec3 next = position().add(dir.scale(step));
		Double ground = groundAt(level, next);
		if (ground != null && ground - getY() > 1.05) return false;
		if (ground == null) {
			if (++airTicks > MAX_AIR_TICKS) {
				end();
				return true;
			}
			setPos(next.x, getY() - 0.5, next.z);
			return true;
		}
		airTicks = 0;
		setPos(next.x, ground, next.z);
		return true;
	}

	/** Top of the ground under a point: from one block up to seven down; water counts as ground (waves roll on lakes). */
	private static Double groundAt(ServerLevel level, Vec3 at) {
		BlockPos start = BlockPos.containing(at.x, at.y + 1.0, at.z);
		for (int dy = 0; dy <= 8; dy++) {
			BlockPos p = start.below(dy);
			BlockState s = level.getBlockState(p);
			if (s.isSolid() || !s.getFluidState().isEmpty()) return p.getY() + 1.0;
		}
		return null;
	}

	/** True if the blocks right in front would stop the wave: more solid blocks across its face than it can wash over. */
	private boolean wallAhead(ServerLevel level) {
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		Vec3 front = position().add(dir.scale(speed + 0.8));
		int solid = 0;
		int across = Math.max(1, Math.round(size()));
		int up = Math.max(1, Math.round(height()));
		for (int i = 0; i < across; i++) {
			double off = (i + 0.5) - across / 2.0;
			Vec3 col = front.add(side.scale(off));
			for (int h = 1; h <= up; h++) {
				BlockPos p = BlockPos.containing(col.x, getY() + h - 0.5, col.z);
				BlockState s = level.getBlockState(p);
				if (s.isSolid() || TempBlocks.isTemp(level, p)) solid++;
			}
		}
		// a step of one block is washed over; above that every solid block counts
		return solid > wallTolerance + across;
	}

	private void crash(ServerLevel level) {
		setState(CRASHING);
		Vec3 front = position().add(dir.scale(0.8)).add(0, height() * 0.5, 0);
		Fx.send(level, "water.wave_crash", front, dir, size(), big() ? 1 : 0);
		BendingSounds.play(level, front, "water.wave_crash", big() ? 1.4f : 1f);
		sweep(level, 0.3);
		if (harmless) return;
		for (Entity e : level.getEntities(this, box().inflate(1.0), e -> e instanceof LivingEntity && e != rider && e != ownerEntity())) {
			Motion.add(e, dir.scale(-0.3).add(0, 0.25, 0)); // thrown back off the wall a little
		}
	}

	/** Everyone in the wave is swept along; hits are dealt once (or every hitInterval ticks). */
	private void sweep(ServerLevel level, double strength) {
		Bender owner = ownerBender();
		for (Entity e : level.getEntities(this, box(), e -> e != rider && e.isAlive() && !e.isSpectator()
				&& (e instanceof LivingEntity || e instanceof ItemEntity) && e.getVehicle() != this)) {
			if (e instanceof LivingEntity le && isOwner(le)) continue;
			// a Tide Shield facing the wave parts the water: its holder stays put (the hit below wears the shield down)
			boolean shielded = e instanceof LivingEntity living && WaterAbilities.shielded(living, position().subtract(dir.scale(2)).add(0, 1, 0));
			if (!harmless && !shielded) {
				Motion.set(e, dir.scale(speed * carry * strength).add(0, e.onGround() ? 0.12 : 0.02, 0));
				e.resetFallDistance();
			}
			if (!(e instanceof LivingEntity le) || owner == null) continue;
			if (!harmless) WaterCombat.douse(le);
			Integer last = lastHit.get(le.getUUID());
			boolean due = last == null || (hitInterval > 0 && life - last >= hitInterval);
			if (!due) continue;
			lastHit.put(le.getUUID(), life);
			float dealt = WaterCombat.hit(owner, le, ability, damage, dir, last == null ? knockback * 0.5 : 0, last == null ? 0.25 : 0, harmless);
			if (dealt > 0 && !hitAny) {
				hitAny = true;
				if (owner.player() != null) Progression.awardHit(owner.player(), ability);
			}
		}
	}

	/** The wave's volume: its width across, its height up, a little more than a block deep. */
	private AABB box() {
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		double half = size() * 0.5;
		Vec3 a = position().add(side.scale(half)).add(dir.scale(-0.6));
		Vec3 b = position().add(side.scale(-half)).add(dir.scale(1.0)).add(0, height(), 0);
		return new AABB(a, b).inflate(0.2, 0, 0.2);
	}

	/** The wave has rolled out: whoever rides it lands softly, then it is gone. */
	private void end() {
		if (rider != null && rider.getVehicle() == this) rider.stopRiding();
		if (rider != null) FallGuard.grant(rider, 60);
		for (Entity p : getPassengers()) p.stopRiding();
		discard();
	}

	public Vec3 direction() {
		return dir;
	}
}
