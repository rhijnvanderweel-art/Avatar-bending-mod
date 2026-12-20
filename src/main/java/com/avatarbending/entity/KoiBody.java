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
 *
 * <p>One more kind of piece (index -1, decision 128) covers a Koizilla's water form ({@link KoiWaterEntity}): its box
 * is the water's own, whatever shape the space round it gives it.
 */
public class KoiBody extends Mob implements OwnedPart {
	private static final EntityDataAccessor<Integer> BODY = SynchedEntityData.defineId(KoiBody.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> INDEX = SynchedEntityData.defineId(KoiBody.class, EntityDataSerializers.INT);
	/** Each piece's bottom, top and width, in parts of the body's height (foot, legs, waist, belly, chest and shoulders, head). */
	public static final float[][] LAYOUT = {{0f, 0.16f, 0.20f}, {0.16f, 0.32f, 0.20f}, {0.32f, 0.48f, 0.22f}, {0.48f, 0.61f, 0.24f},
			{0.63f, 0.82f, 0.34f}, {0.82f, 0.98f, 0.22f}};
	/** Every piece in a loaded level, on either side (the integrated server and the client share this). */
	private static final Set<KoiBody> LIVE = ConcurrentHashMap.newKeySet();

	/** Server: the body this piece belongs to, or the water form it covers (decision 128; index -1). */
	private KoizillaEntity body;
	private KoiWaterEntity water;
	private float width = 1f, depth = 1f, height = 1f;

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

	/** Server: makes this piece the one that covers a Koizilla's water form (decision 128). */
	public void attachWater(KoiWaterEntity water) {
		this.water = water;
		this.entityData.set(BODY, water.getId());
		this.entityData.set(INDEX, -1);
		followWater(water);
	}

	/** True if this piece covers a water form rather than a part of the giant's body. */
	public boolean isWater() {
		return this.entityData.get(INDEX) < 0;
	}

	/** The body this piece belongs to, if it is loaded. */
	public KoizillaEntity body() {
		if (body != null) return body;
		return !isWater() && level().getEntity(this.entityData.get(BODY)) instanceof KoizillaEntity k ? k : null;
	}

	/** The water form this piece covers, if it is one and it is loaded. */
	public KoiWaterEntity water() {
		if (water != null) return water;
		return isWater() && level().getEntity(this.entityData.get(BODY)) instanceof KoiWaterEntity w ? w : null;
	}

	/** True if this piece is part of the body {@code owner} became (a Koizilla never hits itself). */
	@Override
	public boolean belongsTo(Entity owner) {
		if (owner == null) return false;
		KoiWaterEntity w = water();
		if (w != null) return w.isPlayer(owner);
		KoizillaEntity k = body();
		return k != null && k.master() == owner;
	}

	/** The one inside: who takes what hits this piece. */
	private LivingEntity inside() {
		KoiWaterEntity w = water();
		if (w != null) return w.player();
		KoizillaEntity k = body();
		return k == null ? null : k.rider();
	}

	/** Moves and sizes the piece to its place on the body. */
	public void follow(KoizillaEntity k) {
		float[] l = LAYOUT[Math.floorMod(this.entityData.get(INDEX), LAYOUT.length)];
		float h = k.heightNow(1f);
		width = depth = Math.max(0.5f, l[2] * h);
		height = Math.max(0.5f, (l[1] - l[0]) * h);
		setPos(k.getX(), k.baseY(1f) + l[0] * h, k.getZ());
	}

	/** Moves and sizes the piece to the water as it is now. */
	public void followWater(KoiWaterEntity w) {
		AABB box = w.shape().box(w.position());
		width = (float) Math.max(0.6, box.getXsize());
		depth = (float) Math.max(0.6, box.getZsize());
		height = (float) Math.max(0.6, box.getYsize());
		setPos((box.minX + box.maxX) * 0.5, box.minY, (box.minZ + box.maxZ) * 0.5);
	}

	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		double rx = width * 0.5, rz = depth * 0.5;
		return new AABB(at.x - rx, at.y, at.z - rz, at.x + rx, at.y + height, at.z + rz);
	}

	/** It never ticks as a creature (no physics, air, fire or fluids): it only keeps its place on the body. */
	@Override
	public void tick() {
		LIVE.add(this);
		if (level() instanceof ServerLevel) {
			boolean gone = water != null ? water.isRemoved() : body == null || body.isRemoved();
			if (gone) discard();
			return;
		}
		KoiWaterEntity w = water();
		if (w != null) {
			followWater(w);
			return;
		}
		KoizillaEntity k = body();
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
		LivingEntity rider = inside();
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
