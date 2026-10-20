package com.avatarbending.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.registry.ModEntities;

/**
 * Dust Veil's cloud: a cylinder of dust ({@link #size()} = radius, {@link #height()}) standing on the ground. Inside,
 * every client except the owner's gets a thick dust fog (sight about three blocks) and name tags of everyone inside
 * are hidden; the owner sees the cloud but also an outline around everyone in it. On release it is pulled apart over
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
		if (d >= DISPERSE_TICKS) discard();
	}

	/** Follows the bender (config {@code followsBender}). */
	public void moveTo(Vec3 at) {
		setPos(at.x, at.y, at.z);
	}
}
