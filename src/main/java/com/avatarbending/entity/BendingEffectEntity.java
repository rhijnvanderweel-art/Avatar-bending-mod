package com.avatarbending.entity;

import java.util.UUID;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.net.Fx;

/**
 * Base of every bending effect entity (gusts, blades, twisters, wind zones, later waves and boulders). They are
 * server-driven, never saved (a reload simply removes them), cannot be hit, and move the same way on server and
 * client so other players see them smoothly. The client half spawns the particles and loop sounds.
 */
public abstract class BendingEffectEntity extends Entity {
	private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(BendingEffectEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(BendingEffectEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(BendingEffectEntity.class, EntityDataSerializers.INT);

	/** Server only: who made it and with which ability (null after a reload; the entity then removes itself). */
	protected Bender owner;
	protected AbilityDef ability;
	protected UUID ownerUuid;
	/** Started by animtest: no damage, no knockback. */
	protected boolean harmless;
	protected int life;
	protected int maxLife = 200;

	protected BendingEffectEntity(EntityType<? extends BendingEffectEntity> type, Level level) {
		super(type, level);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(OWNER_ID, -1);
		builder.define(SIZE, 1.0f);
		builder.define(COLOR, 0xFFFFFF);
	}

	public void init(Bender owner, AbilityDef ability, boolean harmless) {
		this.owner = owner;
		this.ability = ability;
		this.harmless = harmless;
		this.ownerUuid = owner.entity().getUUID();
		this.entityData.set(OWNER_ID, owner.entity().getId());
	}

	/** The ability that made it (server side; null on clients and before init). */
	public AbilityDef ability() {
		return ability;
	}

	public float size() {
		return this.entityData.get(SIZE);
	}

	public void setSize(float size) {
		this.entityData.set(SIZE, size);
	}

	public int color() {
		return this.entityData.get(COLOR);
	}

	public void setColor(int rgb) {
		this.entityData.set(COLOR, rgb);
	}

	/** Client and server: the entity that made this one, if it is loaded. */
	public Entity ownerEntity() {
		return level().getEntity(this.entityData.get(OWNER_ID));
	}

	protected boolean isOwner(Entity e) {
		return ownerUuid != null && ownerUuid.equals(e.getUUID());
	}

	@Override
	public void tick() {
		super.tick();
		life++;
		if (level() instanceof ServerLevel server) {
			if (owner == null || life > maxLife) {
				discard();
				return;
			}
			Bender previous = Fx.swapSource(owner);
			try {
				serverTick(server);
			} finally {
				Fx.swapSource(previous);
			}
		} else {
			clientTick();
		}
	}

	protected abstract void serverTick(ServerLevel level);

	protected void clientTick() {
		ClientBridge.get().effectTick(this);
	}

	/** Bending target filter: alive, not the owner or the owner's mount, not a spectator. */
	protected boolean canAffect(LivingEntity e) {
		if (!e.isAlive() || isOwner(e) || e.isSpectator()) return false;
		Entity owner = ownerEntity();
		if (e instanceof OwnedPart part && part.belongsTo(owner)) return false; // the pieces of the owner's own Koizilla body
		return owner == null || !BendingDamage.sameRide(owner, e);
	}

	/** True if nothing solid stands between two points (a hit through a wall is no hit). */
	protected boolean clearLine(ServerLevel level, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
	}

	/** Owner as a Bender again after the ability that made us ended (still valid while the owner is loaded). */
	protected Bender ownerBender() {
		if (owner != null) return owner;
		return null;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	/** Bending effects live only as long as the ability that made them: never written to a save. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}

	/** Helper for subclasses: re-resolve the owner's bender view (players get a fresh PlayerBender). */
	protected static Bender benderOf(Entity e) {
		return e instanceof LivingEntity le ? Benders.of(le) : null;
	}
}
