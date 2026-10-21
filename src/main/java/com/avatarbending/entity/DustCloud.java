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
 * {@link #DISPERSE_TICKS} ticks, then removed.
 */
public class DustCloud extends BendingEffectEntity {
	public static final int DISPERSE_TICKS = 20;
	private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(DustCloud.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> VISIBILITY = SynchedEntityData.defineId(DustCloud.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DISPERSING = SynchedEntityData.defineId(DustCloud.class, EntityDataSerializers.INT);

	public DustCloud(EntityType<? extends DustCloud> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HEIGHT, 6f);
		builder.define(VISIBILITY, 3f);
		builder.define(DISPERSING, -1);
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

	/** 1 while the cloud stands, falling to 0 while it is pulled apart. */
	public float density() {
		int d = dispersing();
		return d < 0 ? 1f : Math.max(0f, 1f - d / (float) DISPERSE_TICKS);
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
