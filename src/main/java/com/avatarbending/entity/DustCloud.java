package com.avatarbending.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.registry.ModEntities;

/**
 * Dust Veil's cloud: a cylinder of dust ({@link #size()} = radius, {@link #height()}) standing on the ground. Inside,
 * every client except the owner's gets a thick dust fog (sight {@link #visibility()} blocks) and name tags of everyone
 * inside are hidden; creatures lose sight of whoever the dust hides (see {@link #blindMobs}); the owner sees the cloud
 * but also an outline around everyone in it. On release it is pulled apart over
 * {@link #DISPERSE_TICKS} ticks, then removed. Stomp Burst raises a white one ({@link #spawnStomp}, decision 121) that also
 * stuns and hurts everyone in it.
 */
public class DustCloud extends BendingEffectEntity {
	public static final int DISPERSE_TICKS = 20;
	private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(DustCloud.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> VISIBILITY = SynchedEntityData.defineId(DustCloud.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DISPERSING = SynchedEntityData.defineId(DustCloud.class, EntityDataSerializers.INT);
	/** Stomp Burst's dust (decision 121): white, sprays out of the cracks, stuns and hurts everyone in it. */
	private static final EntityDataAccessor<Boolean> STOMP = SynchedEntityData.defineId(DustCloud.class, EntityDataSerializers.BOOLEAN);
	/** Stomp Burst's dust: ticks after the stamp before it bursts out of the cracks (decision 122). */
	private static final EntityDataAccessor<Integer> SPRAY_DELAY = SynchedEntityData.defineId(DustCloud.class, EntityDataSerializers.INT);
	/** Ticks the stomp dust takes to thicken once it bursts out. */
	private static final float SPRAY_RAMP_TICKS = 8f;
	/** Server: the stomp dust's numbers (damage per hit, ticks between hits, how long a stun lasts, ticks it sprays). */
	private float stompDamage;
	private int stompEvery = 10, stompStun = 6, stompTicks;
	private boolean sprayHeard;

	public DustCloud(EntityType<? extends DustCloud> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HEIGHT, 6f);
		builder.define(VISIBILITY, 3f);
		builder.define(DISPERSING, -1);
		builder.define(STOMP, false);
		builder.define(SPRAY_DELAY, 0);
	}

	public static DustCloud spawn(Bender owner, AbilityDef def, Vec3 at, float radius, float height, float visibility, int maxTicks) {
		ServerLevel level = owner.level();
		DustCloud c = new DustCloud(ModEntities.DUST_CLOUD, level);
		c.init(owner, def, false);
		c.setSize(radius);
		c.entityData.set(HEIGHT, height);
		c.entityData.set(VISIBILITY, visibility);
		c.maxLife = maxTicks + DISPERSE_TICKS + 40;
		c.setPos(at.x, at.y, at.z);
		level.addFreshEntity(c);
		return c;
	}

	/**
	 * Stomp Burst's dust (decisions 121, 122): {@code delay} ticks after the stamp it bursts out of the cracks, white and
	 * opaque, and keeps spraying for {@code ticks}, then settles. Everyone in it but the bender is stunned (cannot move,
	 * attack or bend) and takes {@code damage} every {@code every} ticks.
	 */
	public static DustCloud spawnStomp(Bender owner, AbilityDef def, Vec3 at, float radius, float height, float visibility, int delay, int ticks,
			float damage, int every, int stun, boolean harmless) {
		DustCloud c = spawn(owner, def, at, radius, height, visibility, delay + ticks);
		c.harmless = harmless;
		c.entityData.set(STOMP, true);
		c.entityData.set(SPRAY_DELAY, Math.max(0, delay));
		c.stompDamage = damage;
		c.stompEvery = Math.max(1, every);
		c.stompStun = Math.max(1, stun);
		c.stompTicks = ticks;
		return c;
	}

	/** True for Stomp Burst's white dust. */
	public boolean stomp() {
		return this.entityData.get(STOMP);
	}

	/** Ticks since the stomp dust burst out of the cracks (negative before it does). */
	public float sprayAge(float pt) {
		return tickCount + pt - this.entityData.get(SPRAY_DELAY);
	}

	public float height() {
		return this.entityData.get(HEIGHT);
	}

	public float visibility() {
		return this.entityData.get(VISIBILITY);
	}

	/** Client: own tick count when the dispersal started (the synced value is the server's tick count). */
	private int clientDisperseStart = -1;

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (DISPERSING.equals(accessor) && level().isClientSide()) {
			clientDisperseStart = this.entityData.get(DISPERSING) < 0 ? -1 : tickCount;
		}
	}

	/** Ticks since the cloud started dispersing, or -1 while it stands. */
	public int dispersing() {
		int start = level().isClientSide() ? clientDisperseStart : this.entityData.get(DISPERSING);
		return start < 0 ? -1 : tickCount - start;
	}

	/**
	 * 1 while the cloud stands, falling to 0 while it is pulled apart. The stomp dust is 0 until it bursts out of the
	 * cracks and thickens over a few ticks.
	 */
	public float density() {
		int d = dispersing();
		float k = d < 0 ? 1f : Math.max(0f, 1f - d / (float) DISPERSE_TICKS);
		if (stomp()) k *= Math.max(0f, Math.min(1f, sprayAge(0f) / SPRAY_RAMP_TICKS));
		return k;
	}

	public void disperse() {
		if (this.entityData.get(DISPERSING) < 0) this.entityData.set(DISPERSING, tickCount);
	}

	/** True if a point is inside the (still dense) cloud. */
	public boolean contains(Vec3 p) {
		if (density() < 0.35f) return false;
		double dx = p.x - getX(), dz = p.z - getZ();
		double r = size() * (0.6 + 0.4 * density());
		return dx * dx + dz * dz <= r * r && p.y >= getY() - 1.5 && p.y <= getY() + height();
	}

	/** True if an entity (its eyes or middle) is inside the cloud. */
	public boolean contains(Entity e) {
		return contains(e.getEyePosition()) || contains(e.position().add(0, e.getBbHeight() * 0.5, 0));
	}

	@Override
	protected void serverTick(ServerLevel level) {
		int d = dispersing();
		if (d >= DISPERSE_TICKS) {
			discard();
			return;
		}
		if (life % 2 == 0) blindMobs(level);
		if (stomp()) stompTick(level);
	}

	/**
	 * The stomp dust: bursts out of the cracks after its delay (with its sound, heard by everyone), then stuns and hurts
	 * everyone in it while it sprays, then settles and is pulled apart.
	 */
	private void stompTick(ServerLevel level) {
		if (dispersing() >= 0) return;
		float age = sprayAge(0f);
		if (age < 0f) return;
		if (!sprayHeard) {
			sprayHeard = true;
			com.avatarbending.sound.BendingSounds.play(this, "air.stomp_spray");
		}
		if (age >= stompTicks) {
			disperse();
			return;
		}
		if (harmless || owner == null) return;
		AABB area = new AABB(getX() - size(), getY() - 1.5, getZ() - size(), getX() + size(), getY() + height(), getZ() + size());
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, e -> canAffect(e) && contains(e))) {
			com.avatarbending.ability.Restraints.restrain(e, com.avatarbending.ability.Restraints.Kind.STUNNED, stompStun);
			e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, stompStun, 9, false, false, false));
			e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
			if (life % stompEvery == 0) {
				com.avatarbending.combat.BendingDamage.hurt(owner, e, ability, com.avatarbending.combat.BendingDamage.Kind.AIR, stompDamage);
			}
		}
	}

	/**
	 * Creatures cannot see through the dust either (players get the fog on their own screens): a mob in the cloud, or
	 * one after a target in the cloud or seen through it, loses that target unless it is within {@link #visibility()}
	 * blocks. Only the cloud's own bender sees through it.
	 */
	private void blindMobs(ServerLevel level) {
		if (density() < 0.35f) return;
		Entity owner = ownerEntity();
		double reach = size() + 32;
		AABB area = new AABB(getX() - reach, getY() - 16, getZ() - reach, getX() + reach, getY() + height() + 16, getZ() + reach);
		for (Mob mob : level.getEntitiesOfClass(Mob.class, area, m -> m != owner && m.getTarget() != null)) {
			LivingEntity target = mob.getTarget();
			Vec3 eyes = mob.getEyePosition();
			Vec3 seen = target.position().add(0, target.getBbHeight() * 0.5, 0);
			boolean throughDust = contains(mob) || contains(target) || contains(eyes.add(seen).scale(0.5));
			if (!throughDust) continue;
			double gap = mob.distanceTo(target) - (mob.getBbWidth() + target.getBbWidth()) * 0.5;
			if (gap <= visibility()) continue;
			mob.setTarget(null);
			mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
			mob.getNavigation().stop();
		}
	}

	/** Follows the bender (config {@code followsBender}). */
	public void moveTo(Vec3 at) {
		setPos(at.x, at.y, at.z);
	}
}
