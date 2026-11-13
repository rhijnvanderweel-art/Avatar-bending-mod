package com.avatarbending.entity;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One piece of the Koizilla's body that can be hit (decision 126). The giant is a hundred blocks tall but the player
 * who became it is a small figure in its chest, so on its own nothing would ever touch it. Six of these stand stacked
 * from its foot to its head, each a big box; whatever damage one takes goes to the player (once: the player's own
 * moment of invulnerability stops one attack counting for every box it touches). They are living things so that
 * every bending attack, arrow and sword finds them like any other target, but they do nothing themselves: they do
 * not tick, move, burn, drown or get pushed, they only follow the body.
 *
 * <p>Minecraft finds entities by the 16-block cube their position is in, looking only two blocks beyond the box it
 * searches, so a box this big would be missed by most searches that touch it. {@link #addParts} is called at the end
 * of the level's two entity searches (LevelMixin) and adds the pieces the search box touches, the way the game itself
 * does for the ender dragon's parts.
 */
public class KoiBody extends Mob {
	private static final EntityDataAccessor<Integer> BODY = SynchedEntityData.defineId(KoiBody.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> INDEX = SynchedEntityData.defineId(KoiBody.class, EntityDataSerializers.INT);
	/** Each piece's bottom, top and width, in parts of the body's height (foot, legs, waist, belly, chest and shoulders, head). */
	public static final float[][] LAYOUT = {{0f, 0.16f, 0.20f}, {0.16f, 0.32f, 0.20f}, {0.32f, 0.48f, 0.22f}, {0.48f, 0.61f, 0.24f},
			{0.63f, 0.82f, 0.34f}, {0.82f, 0.98f, 0.22f}};
	/** Every piece in a loaded level, on either side (the integrated server and the client share this). */
	private static final Set<KoiBody> LIVE = ConcurrentHashMap.newKeySet();

	/** Server: the body this piece belongs to. */
	private KoizillaEntity body;
	private float width = 1f, height = 1f;

	public KoiBody(EntityType<? extends KoiBody> type, Level level) {
		super(type, level);
		setNoGravity(true);
		setNoAi(true);
		setSilent(true);
		this.noPhysics = true;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes();
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(BODY, -1);
		builder.define(INDEX, 0);
	}

	/** Server: makes this piece number {@code index} of {@code body}. */
	public void attach(KoizillaEntity body, int index) {
		this.body = body;
		this.entityData.set(BODY, body.getId());
		this.entityData.set(INDEX, index);
		follow(body);
	}

	/** The body this piece belongs to, if it is loaded. */
	public KoizillaEntity body() {
		if (body != null) return body;
		return level().getEntity(this.entityData.get(BODY)) instanceof KoizillaEntity k ? k : null;
	}

	/** True if this piece is part of the body of the entity with this id (a Koizilla never hits itself). */
	public boolean belongsTo(Entity owner) {
		KoizillaEntity k = body();
		return k != null && owner != null && k.ownerEntity() == owner;
	}

	/** Moves and sizes the piece to its place on the body. */
	public void follow(KoizillaEntity k) {
		float[] l = LAYOUT[Math.floorMod(this.entityData.get(INDEX), LAYOUT.length)];
		float h = k.heightNow(1f);
		width = Math.max(0.5f, l[2] * h);
		height = Math.max(0.5f, (l[1] - l[0]) * h);
		setPos(k.getX(), k.baseY(1f) + l[0] * h, k.getZ());
	}

	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		double r = width * 0.5;
		return new AABB(at.x - r, at.y, at.z - r, at.x + r, at.y + height, at.z + r);
	}

	/** It never ticks as a creature (no physics, air, fire or fluids): it only keeps its place on the body. */
	@Override
	public void tick() {
		LIVE.add(this);
		KoizillaEntity k = body();
		if (level() instanceof ServerLevel) {
			if (body == null || body.isRemoved()) discard();
			return;
		}
		if (k != null) follow(k);
	}

	@Override
	public void remove(RemovalReason reason) {
		LIVE.remove(this);
		super.remove(reason);
	}

	/** Whatever hits the body hits the one inside it (never their own attacks). */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		KoizillaEntity k = body();
		LivingEntity rider = k == null ? null : k.rider();
		if (rider == null || !rider.isAlive() || source.getEntity() == rider || source.getDirectEntity() == rider) return false;
		return rider.hurtServer(level, source, amount);
	}

	@Override
	public void kill(ServerLevel level) {
		discard();
	}

	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity entity) {
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean allowVehicles) {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	/** The level's search for everything in a box: adds the pieces the box touches. */
	public static void addParts(Level level, Entity except, AABB box, Predicate<? super Entity> predicate, List<Entity> out) {
		if (LIVE.isEmpty()) return;
		for (KoiBody p : LIVE) {
			if (p.isRemoved()) {
				LIVE.remove(p);
				continue;
			}
			if (p.level() != level || p == except || !box.intersects(p.getBoundingBox()) || out.contains(p) || !predicate.test(p)) continue;
			out.add(p);
		}
	}

	/** The level's search for one kind of entity in a box: adds the pieces of that kind the box touches. */
	public static <T extends Entity> void addParts(Level level, EntityTypeTest<Entity, T> test, AABB box, Predicate<? super T> predicate,
			List<? super T> out, int max) {
		if (LIVE.isEmpty()) return;
		for (KoiBody p : LIVE) {
			if (p.isRemoved()) {
				LIVE.remove(p);
				continue;
			}
			if (p.level() != level || !box.intersects(p.getBoundingBox())) continue;
			T t = test.tryCast(p);
			if (t == null || out.contains(t) || !predicate.test(t)) continue;
			if (out.size() >= max) return;
			out.add(t);
		}
	}
}
