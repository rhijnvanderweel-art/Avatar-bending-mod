package com.avatarbending.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.ability.koizilla.KoizillaEntities;

/**
 * The Koizilla (decision 126): the giant of glowing water that the ocean spirit La and a bender become together, a
 * hundred blocks tall by default. This entity is the giant's body; the player who became it rides inside its chest
 * (this entity's position is that seat) and steers it with their movement keys on their own client, like the Water
 * Spout, so it moves smoothly for everyone. It stands on the ground under it, walking over hills without touching
 * them; in a large body of water it sinks to its waist and swims far faster.
 *
 * <p>The body is drawn from a rigged model ({@code tools/blender/build_koizilla.py}, {@code models/rig/koizilla.abr})
 * that every client poses itself from what is synced here: what the giant is doing ({@link #action()}), since when,
 * with which arm and at which point in the world, and what it holds. The server never poses the model; where it
 * needs a place on the body (the hand that holds something, a shoulder) it works it out from the same numbers the
 * model was built with. {@link KoiBody} pieces follow the body so that it can be hit.
 *
 * <p>A second passenger is whatever the giant holds in its hand: a held creature rides at the palm.
 */
public class KoizillaEntity extends BendingEffectEntity implements StandingRide {
	private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> BORN = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> ENDING = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.INT);
	/** Decision 129: when it stood up out of its water form (game time), for the water clearing off it; 0: it did not. */
	private static final EntityDataAccessor<Integer> RISEN = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> ACTION_START = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> ARM = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Vector3fc> TARGET = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.VECTOR3);
	private static final EntityDataAccessor<Integer> HOLD = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<String> LUMP = SynchedEntityData.defineId(KoizillaEntity.class, EntityDataSerializers.STRING);
	private static final String CFG = "koizilla";

	// the model's own measures (tools/blender/build_koizilla.py): it is 3 units tall
	public static final float MODEL_HEIGHT = 3f;
	/** Where the rider sits: the glowing core in the chest. */
	public static final float CHEST = 1.86f;
	public static final float SHOULDER_X = 0.76f, SHOULDER_Y = 2.16f;
	/** From the wrist to the middle of the palm. */
	public static final float PALM = 0.16f;
	/** The rider floats in the hollow in the chest, this far in front of the body's axis (decision 127). */
	public static final float RIDER_Z = 0.29f;
	/** The pose that holds something: the right wrist in front of the chest, the hand flat, its palm up. */
	public static final float HOLD_X = -0.24f, HOLD_Y = 1.72f, HOLD_Z = 0.95f;
	public static final float HOLD_HAND_X = 0.10f, HOLD_HAND_Y = 0.35f, HOLD_HAND_Z = 0.93f;

	/** What the giant is doing ({@link #action()}). */
	public static final int IDLE = 0, PUNCH = 1, SMASH = 2, GRAB = 3, THROW = 4, RAISE = 5, PUSH = 6, DOMAIN = 7, SPIKES = 8;
	/** Decision 128: stirring the sea into a whirlpool; drawing the water in (Spirit Regeneration). */
	public static final int WHIRL = 9, REGEN = 10;
	/** What it holds ({@link #hold()}). */
	public static final int HOLD_NONE = 0, HOLD_LUMP = 1, HOLD_ENTITY = 2;
	public static final int RIGHT = 0, LEFT = 1, BOTH = 2;

	/** Every body in a loaded level, on either side (for the camera and the level's entity searches). */
	private static final Set<KoizillaEntity> LIVE = ConcurrentHashMap.newKeySet();

	/** What stands under the body: the mean surface, the water's level, and whether it swims there. */
	public record Probe(double surface, double water, boolean swim) {
	}

	/** Client of the rider: current horizontal speed. */
	private Vec3 velocity = Vec3.ZERO;
	/** Both sides: what stands under the body now (sensed every few ticks). */
	private Probe under = new Probe(0, 0, false);
	private boolean sensed;
	/** Server: the pieces that can be hit. */
	private final List<KoiBody> parts = new ArrayList<>();
	/** Client: the held lump's blocks, decoded. */
	private List<int[]> lumpBlocks = List.of();

	public KoizillaEntity(EntityType<? extends KoizillaEntity> type, Level level) {
		super(type, level);
		setNoGravity(true);
		this.maxLife = Integer.MAX_VALUE;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HEIGHT, 100f);
		builder.define(BORN, 0);
		builder.define(ENDING, 0);
		builder.define(RISEN, 0);
		builder.define(ACTION, IDLE);
		builder.define(ACTION_START, 0);
		builder.define(ARM, RIGHT);
		builder.define(TARGET, new Vector3f());
		builder.define(HOLD, HOLD_NONE);
		builder.define(LUMP, "");
	}

	/** Server: a body {@code height} blocks tall that starts to rise now. */
	public void setup(float height) {
		this.entityData.set(HEIGHT, height);
		this.entityData.set(BORN, now());
	}

	private int now() {
		return (int) level().getGameTime();
	}

	/**
	 * Server: a body {@code height} blocks tall that stands at its full height at once, made out of its water form
	 * (decision 129: the water has already taken the giant's shape; on clients the water clears off it).
	 */
	public void setupRisen(float height) {
		this.entityData.set(HEIGHT, height);
		this.entityData.set(BORN, now() - 100000);
		this.entityData.set(RISEN, Math.max(1, now()));
	}

	/** Ticks since it stood up out of its water form, or -1. */
	public float risenAge(float partialTick) {
		int r = this.entityData.get(RISEN);
		return r == 0 ? -1f : now() - r + partialTick;
	}

	/** 0..1: how far it has melted into water as it ends (decision 129: it slumps into water, it no longer shrinks). */
	public float melt(float partialTick) {
		int ending = this.entityData.get(ENDING);
		if (ending == 0) return 0f;
		return Mth.clamp((now() - ending + partialTick) / Math.max(1f, BendingConfig.get().f(CFG + ".revertTicks")), 0f, 1f);
	}

	/** Its rising (0..1) without the shrinking of an ending (the renderer melts it into water instead). */
	public float risen(float partialTick) {
		float t = Mth.clamp((now() - this.entityData.get(BORN) + partialTick) / Math.max(1f, BendingConfig.get().f(CFG + ".growTicks")), 0f, 1f);
		return 1f - (1f - t) * (1f - t) * (1f - t);
	}

	/** Server: the body stands at its full height at once (a transformation without its rising, as the CI test makes). */
	public void finishGrowing() {
		double foot = baseY(1f);
		this.entityData.set(BORN, now() - 100000);
		setPos(getX(), foot + seat(1f), getZ());
	}

	// ------------------------------------------------------------------ size and place

	/** Its full height in blocks. */
	public float fullHeight() {
		return this.entityData.get(HEIGHT);
	}

	/** 0..1: how far it has risen (it grows out of the light of the transformation), and shrinks again when it ends. */
	public float grow(float partialTick) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		float t = Mth.clamp((now() - this.entityData.get(BORN) + partialTick) / Math.max(1f, c.f("growTicks")), 0f, 1f);
		float g = 1f - (1f - t) * (1f - t) * (1f - t);
		int ending = this.entityData.get(ENDING);
		if (ending != 0) {
			float e = Mth.clamp((now() - ending + partialTick) / Math.max(1f, c.f("revertTicks")), 0f, 1f);
			g *= 1f - e * e;
		}
		return g;
	}

	public boolean growing() {
		return now() - this.entityData.get(BORN) < BendingConfig.get().i(CFG + ".growTicks");
	}

	public boolean ending() {
		return this.entityData.get(ENDING) != 0;
	}

	/** Its height right now, in blocks. */
	public float heightNow(float partialTick) {
		return fullHeight() * grow(partialTick);
	}

	/** Blocks per unit of the model right now. */
	public float scale(float partialTick) {
		return heightNow(partialTick) / MODEL_HEIGHT;
	}

	/** How far the seat is above the foot of the body right now (never less than a standing player's middle). */
	public double seat(float partialTick) {
		return Math.max(0.9, CHEST * scale(partialTick));
	}

	/** The height of the foot of the body. */
	public double baseY(float partialTick) {
		return Mth.lerp(partialTick, yo, getY()) - seat(partialTick);
	}

	/** A point of the model (y up, z forward, +x the giant's left) in the world, with the body standing upright. */
	public Vec3 world(float mx, float my, float mz) {
		float s = scale(1f);
		double yaw = Math.toRadians(getYRot());
		double fx = -Math.sin(yaw), fz = Math.cos(yaw);
		double lx = Math.cos(yaw), lz = Math.sin(yaw);
		return new Vec3(getX() + (lx * mx + fx * mz) * s, baseY(1f) + my * s, getZ() + (lz * mx + fz * mz) * s);
	}

	/** The middle of the palm that holds something. */
	public Vec3 holdPoint() {
		float n = Mth.sqrt(HOLD_HAND_X * HOLD_HAND_X + HOLD_HAND_Y * HOLD_HAND_Y + HOLD_HAND_Z * HOLD_HAND_Z);
		return world(HOLD_X + HOLD_HAND_X / n * PALM, HOLD_Y + HOLD_HAND_Y / n * PALM + 0.04f, HOLD_Z + HOLD_HAND_Z / n * PALM);
	}

	/** A shoulder in the world ({@link #RIGHT} or {@link #LEFT}). */
	public Vec3 shoulder(int arm) {
		return world(arm == LEFT ? SHOULDER_X : -SHOULDER_X, SHOULDER_Y, 0f);
	}

	// ------------------------------------------------------------------ what it does

	/** Server: the giant starts an action with an arm at a point in the world. */
	public void act(int action, int arm, Vec3 target) {
		Vec3 rel = target == null ? Vec3.ZERO : target.subtract(position());
		this.entityData.set(TARGET, new Vector3f((float) rel.x, (float) rel.y, (float) rel.z));
		this.entityData.set(ARM, arm);
		this.entityData.set(ACTION_START, now());
		this.entityData.set(ACTION, action);
		// every move costs the form some of its spirit (decision 128); the whirlpool pays when it opens
		ConfigTree.Section m = BendingConfig.get().section("abilities.koizilla");
		float cost = switch (action) {
			case PUNCH -> m.f("fists.formCost");
			case SMASH, GRAB, THROW -> 2f * m.f("fists.formCost");
			case RAISE -> m.f("oceans_wrath.formCost");
			case DOMAIN -> m.f("domain.formCost");
			case SPIKES -> m.f("ice_spikes.formCost");
			default -> 0f;
		};
		if (cost > 0f && owner != null && !harmless) com.avatarbending.ability.koizilla.Koizilla.spend(owner.entity(), cost);
	}

	public int action() {
		return this.entityData.get(ACTION);
	}

	public int arm() {
		return this.entityData.get(ARM);
	}

	/** Ticks since the action began. */
	public float actionAge(float partialTick) {
		return now() - this.entityData.get(ACTION_START) + partialTick;
	}

	/** The point the action is aimed at, from this entity's position (world axes, blocks). */
	public Vector3fc target() {
		return this.entityData.get(TARGET);
	}

	public int hold() {
		return this.entityData.get(HOLD);
	}

	/** Server: what the giant holds; {@code lump} is the encoded {@link BlockLump} ("" for none or a creature). */
	public void setHold(int hold, String lump) {
		this.entityData.set(LUMP, lump == null ? "" : lump);
		this.entityData.set(HOLD, hold);
	}

	/** The held lump's blocks ({dx, dy, dz, state id}); empty when it holds none. */
	public List<int[]> lump() {
		return lumpBlocks;
	}

	public String lumpString() {
		return this.entityData.get(LUMP);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (LUMP.equals(accessor)) lumpBlocks = BlockLump.decode(this.entityData.get(LUMP));
	}

	/** Server: the body lets go of its rider and melts away. */
	public void dissolve() {
		if (ending()) return;
		this.entityData.set(ENDING, Math.max(1, now()));
		setHold(HOLD_NONE, "");
		ejectPassengers();
	}

	// ------------------------------------------------------------------ riders

	/** The one who became the giant, wherever they are (the server knows them itself; clients look them up by id). */
	public Entity master() {
		return owner != null ? owner.entity() : ownerEntity();
	}

	/** The one who became the giant, while they ride in its chest. */
	public LivingEntity rider() {
		Entity owner = master();
		return owner instanceof LivingEntity le && hasPassenger(owner) ? le : null;
	}

	/** The creature in its hand, if it holds one. */
	public Entity held() {
		Entity owner = master();
		for (Entity e : getPassengers()) {
			if (e != owner) return e;
		}
		return null;
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return rider();
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().size() < 2 && !ending();
	}

	/**
	 * The rider floats in the chest; a held creature lies in the palm. The server keeps them where the body rests; a client
	 * follows the pose it last drew ({@link #posed}), so the rider stays in the hollow of the chest when the giant bows
	 * deep into a blow and a held creature goes with the hand that winds up to throw it (decision 127).
	 */
	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		boolean posed = level().isClientSide() && tickCount - posedAt <= 4;
		if (passenger == master()) {
			Vec3 seat = riderSeat();
			if (posed) seat = seat.add(world(posedCore.x, posedCore.y, posedCore.z).subtract(world(0f, CHEST, RIDER_Z)));
			move.accept(passenger, seat.x, seat.y, seat.z);
			return;
		}
		Vec3 at = posed && hold() == HOLD_ENTITY ? world(posedPalm.x, posedPalm.y + 0.04f, posedPalm.z) : holdPoint();
		move.accept(passenger, at.x, at.y, at.z);
	}

	/** Client side: the renderer tells the body where the pose it drew put the hollow of its chest and its right palm. */
	public void posed(Vector3fc core, Vector3fc palm) {
		posedCore.set(core);
		posedPalm.set(palm);
		posedAt = tickCount;
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		return passenger == master() ? riderSeat() : holdPoint();
	}

	/** Client side: where the last pose drawn put the chest's hollow and the right palm (model space), and when. */
	private final Vector3f posedCore = new Vector3f(0f, CHEST, RIDER_Z), posedPalm = new Vector3f();
	private int posedAt = Integer.MIN_VALUE / 2;

	/** Where its rider's feet are: in the hollow of the chest, in front of the body's axis. */
	public Vec3 riderSeat() {
		double yaw = Math.toRadians(getYRot());
		double off = RIDER_Z * scale(1f);
		return new Vec3(getX() - Math.sin(yaw) * off, getY() - 0.9, getZ() + Math.cos(yaw) * off);
	}

	/** Its small box says nothing about its size: it is drawn however far away it stands. */
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}

	// ------------------------------------------------------------------ ticking

	/** The body the entity rides in, on either side, or null. */
	public static KoizillaEntity of(Entity e) {
		return e != null && e.getVehicle() instanceof KoizillaEntity k && k.master() == e ? k : null;
	}

	/** Every living body in {@code level}. */
	public static List<KoizillaEntity> all(Level level) {
		List<KoizillaEntity> out = new ArrayList<>();
		for (KoizillaEntity k : LIVE) {
			if (k.isRemoved()) LIVE.remove(k);
			else if (k.level() == level) out.add(k);
		}
		return out;
	}

	@Override
	public void remove(RemovalReason reason) {
		LIVE.remove(this);
		super.remove(reason);
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved()) return;
		LIVE.add(this);
		if (!sensed || life % 4 == 0) sense();
		if (isLocalInstanceAuthoritative() && !ending()) steer();
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (ending()) {
			if (now() - this.entityData.get(ENDING) >= BendingConfig.get().i(CFG + ".revertTicks")) discard();
			return;
		}
		// the spirit's light falls on the world round it: on the ground at its foot and round its hands (decision 127)
		int every = BendingConfig.get().i(CFG + ".lightEvery");
		if (every > 0 && life % every == 0 && !growing()) {
			int level15 = BendingConfig.get().i(CFG + ".lightLevel"), ticks = every + 6;
			double foot = baseY(1f);
			double r = fullHeight() * 0.11;
			for (int k = 0; k < 4; k++) {
				double a = k * Math.PI / 2 + Math.toRadians(getYRot());
				com.avatarbending.world.TempLights.light(level, new Vec3(getX() + Math.cos(a) * r, (swimming() ? waterY() : foot) + 1.5,
						getZ() + Math.sin(a) * r), level15, ticks);
			}
			com.avatarbending.world.TempLights.light(level, world(SHOULDER_X + 0.3f, 0.45f, 0.3f), level15, ticks);
			com.avatarbending.world.TempLights.light(level, world(-SHOULDER_X - 0.3f, 0.45f, 0.3f), level15, ticks);
		}
		// the pieces that can be hit: made once, made again if something removed one
		for (int i = 0; i < KoiBody.LAYOUT.length; i++) {
			KoiBody part = i < parts.size() ? parts.get(i) : null;
			if (part == null || part.isRemoved()) {
				part = KoizillaEntities.KOI_BODY.create(level, EntitySpawnReason.TRIGGERED);
				if (part == null) continue;
				part.attach(this, i);
				level.addFreshEntity(part);
				if (i < parts.size()) parts.set(i, part);
				else parts.add(part);
			} else {
				part.follow(this);
			}
		}
	}

	/** Server: true if {@code e} is one of this body's own pieces. */
	public boolean hasPart(Entity e) {
		return e instanceof KoiBody && parts.contains(e);
	}

	// ------------------------------------------------------------------ the ground and the water under it

	/** What stands under the body now. */
	public Probe under() {
		return under;
	}

	/** True while it stands waist-deep in a large body of water. */
	public boolean swimming() {
		return under.swim;
	}

	/** The level of the water it swims in (only meaningful while {@link #swimming()}). */
	public double waterY() {
		return under.water;
	}

	private void sense() {
		Probe p = probe(getX(), getZ());
		if (p != null) {
			under = p;
			sensed = true;
		}
	}

	/**
	 * Looks at the ground under a spot: nine columns across the body's foot. In each it finds the top (trees and plants
	 * do not count: the giant wades through a forest) and how deep the water stands. Returns null where the ground is
	 * not loaded.
	 */
	public Probe probe(double x, double z) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		double r = c.d("footprint") * fullHeight();
		int minDepth = c.i("swimDepth");
		double surfaces = 0, waters = 0;
		int count = 0, wet = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int k = 0; k < 9; k++) {
			double a = k * Math.PI / 4;
			int bx = Mth.floor(k == 8 ? x : x + Math.cos(a) * r), bz = Mth.floor(k == 8 ? z : z + Math.sin(a) * r);
			p.set(bx, 0, bz);
			if (!level().isLoaded(p)) continue;
			int y = level().getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) - 1;
			int minY = level().getMinY();
			double water = Double.NaN;
			int depth = 0;
			for (int steps = 0; steps < 64 && y > minY; steps++, y--) {
				p.setY(y);
				BlockState s = level().getBlockState(p);
				if (s.getFluidState().is(FluidTags.WATER)) {
					if (Double.isNaN(water)) water = y + 0.9;
					depth++;
					continue;
				}
				if (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.getCollisionShape(level(), p).isEmpty()) continue;
				break;
			}
			count++;
			if (!Double.isNaN(water)) {
				surfaces += water;
				if (depth >= minDepth) {
					wet++;
					waters += water;
				}
			} else {
				surfaces += y + 1;
			}
		}
		if (count == 0) return null;
		boolean swim = wet >= 7;
		return new Probe(surfaces / count, swim ? waters / wet : 0, swim);
	}

	/** The height the foot of the body should stand at over {@code p}: on the ground, or waist-deep when it swims. */
	private double footOver(Probe p) {
		return p.swim ? p.water - BendingConfig.get().d(CFG + ".swimSubmerge") * fullHeight() : p.surface;
	}

	/** True while it cannot walk: rising, or casting something that roots it. */
	private boolean rooted() {
		int a = action();
		return growing() || ((a == DOMAIN || a == RAISE) && actionAge(0f) < BendingConfig.get().i(CFG + ".rootTicks"));
	}

	/** Moves the body from its rider's keys (towards where they look), keeping its foot on the ground or in the water. */
	private void steer() {
		LivingEntity rider = getControllingPassenger();
		if (rider == null) return;
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		Vec2 keys = level().isClientSide() ? ClientBridge.get().localMoveInput(rider) : new Vec2(rider.xxa, rider.zza);
		if (keys == null || rooted()) keys = Vec2.ZERO;
		// the giant turns after its rider's eyes, slower than a head turns
		float turn = c.f("turnDegrees");
		float bodyYaw = getYRot() + Mth.clamp(Mth.wrapDegrees(rider.getYRot() - getYRot()), -turn, turn);
		double yaw = Math.toRadians(rider.getYRot());
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 left = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
		Vec3 wish = forward.scale(keys.y).add(left.scale(keys.x));
		if (wish.lengthSqr() > 1) wish = wish.normalize();
		wish = wish.scale(under.swim ? c.d("swimSpeed") : c.d("walkSpeed"));
		velocity = velocity.add(wish.subtract(velocity).scale(c.d("acceleration")));
		Vec3 next = position().add(velocity);
		Probe ahead = velocity.lengthSqr() < 1e-6 ? under : probe(next.x, next.z);
		if (ahead == null) {
			// the edge of the loaded world: it stops there
			velocity = Vec3.ZERO;
			next = position();
			ahead = under;
		}
		double want = footOver(ahead) + seat(1f);
		// it rises out of the water and sinks into it at its own pace; while it grows it simply follows its size
		double rise = growing() ? 1000 : c.d("riseSpeed");
		double y = sensed ? getY() + Mth.clamp(want - getY(), -rise, rise) : getY();
		setPos(next.x, y, next.z);
		setYRot(bodyYaw);
	}
}
