package com.avatarbending.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;
import com.avatarbending.world.BlockJobs;

/**
 * Ocean's Wrath's tsunami (decisions 109, 115, 121): a mountain of water {@code height} high and {@code width} wide that
 * rises in front of the avatar and rolls away. Decision 121 made it behave like water:
 * <ul>
 * <li><b>It keeps its level.</b> The wave stays at the height it rose at: it does not ride up hills or sink into
 * valleys. Over a gap its water reaches down to fill it ({@link #gap}); into a hill it simply runs, the hill standing in
 * it.</li>
 * <li><b>Cliffs stop it where they stand.</b> The wave is {@link #COLUMNS} columns across. Where the ground in front of
 * a column rises {@code wallHeight} above the wave's level, that column slams into it and slowly sinks
 * ({@code sinkTicks}); the rest rolls on. Where the ground rises less, the water that is still above it sprays over
 * ({@code water.tsunami_slam}).</li>
 * <li><b>It drags things in.</b> Whoever is under its surface is pulled in and tumbled round inside it (as if in the
 * curl) for up to {@code holdTicks}, hurt every {@code hitInterval}, then thrown out ahead; things that stick out of
 * the ground in front of it (trees, plants, fences, anything up to {@code debrisHardness}) are torn away, some carried
 * along as {@link TsunamiDebris}. Creatures carried into each other, or hit by debris, are hurt ({@code collideDamage},
 * {@code debrisDamage}, both of them for two creatures).</li>
 * </ul>
 * Drawn from a Blender model (decision 113) that swells, curls into a barrel and plunges over its life; the renderer
 * sinks the columns and stretches the foot into gaps from the same measurements, which both sides make every tick.
 */
public class TsunamiEntity extends BendingEffectEntity {
	/** Columns across the width that each keep their own strength. */
	public static final int COLUMNS = 33;
	private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> FULL_HEIGHT = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.INT);

	/** Who is carried: since when, where in the wave (along, across, up from its level), their tumble. */
	private record Carry(int since, double along, double across, double up, double phase, double radius, double spin) {
	}

	private final float[] power = new float[COLUMNS];
	private final float[] gap = new float[COLUMNS];
	private final float[] rise = new float[COLUMNS];
	private final Map<UUID, Carry> carried = new HashMap<>();
	private final Map<UUID, Integer> freed = new HashMap<>();
	private final Map<Long, Integer> bumped = new HashMap<>();
	private final Map<UUID, Integer> lastHit = new HashMap<>();
	private final List<TsunamiDebris> debris = new ArrayList<>();
	private final Map<UUID, Carry> debrisCarry = new HashMap<>();
	private int riseTicks = 30;
	private int slamColumn;

	public TsunamiEntity(EntityType<? extends TsunamiEntity> type, Level level) {
		super(type, level);
		java.util.Arrays.fill(power, 1f);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(WIDTH, 60f);
		builder.define(FULL_HEIGHT, 100f);
		builder.define(LIFE, 220);
	}

	public float width() {
		return entityData.get(WIDTH);
	}

	public float fullHeight() {
		return entityData.get(FULL_HEIGHT);
	}

	/** How many ticks the wave rolls in all (its shape curls over through them). */
	public int lifeTicks() {
		return entityData.get(LIFE);
	}

	/** The direction it rolls (horizontal, from its facing, so both sides know it). */
	public Vec3 dir() {
		double y = Math.toRadians(getYRot());
		return new Vec3(-Math.sin(y), 0, Math.cos(y));
	}

	private Vec3 right() {
		Vec3 d = dir();
		return new Vec3(-d.z, 0, d.x);
	}

	/** 0..1 strength of column {@code i} (it sinks where a cliff stopped it). */
	public float power(int i) {
		return power[Mth.clamp(i, 0, COLUMNS - 1)];
	}

	/** How deep the ground lies below the wave's level under column {@code i}'s crest (the water fills it). */
	public float gap(int i) {
		return gap[Mth.clamp(i, 0, COLUMNS - 1)];
	}

	/** Strength at a point across the wave (blocks from its middle), between the columns. */
	public float powerAt(double across) {
		double f = (across / Math.max(1.0, width() * 0.96) + 0.5) * (COLUMNS - 1);
		if (f <= 0) return power[0];
		if (f >= COLUMNS - 1) return power[COLUMNS - 1];
		int i = (int) f;
		return Mth.lerp((float) (f - i), power[i], power[i + 1]);
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("abilities.water.oceans_wrath");
	}

	/** Server: the wave's shape and course. */
	public void setup(Vec3 direction, float width, float height, int life, int rise) {
		Vec3 d = new Vec3(direction.x, 0, direction.z).normalize();
		entityData.set(WIDTH, width);
		entityData.set(FULL_HEIGHT, height);
		setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
		maxLife = life;
		entityData.set(LIFE, life);
		riseTicks = Math.max(1, rise);
		setSize(0f);
	}

	/**
	 * How high the water stands above the wave's level, {@code along} blocks ahead of its centre (negative: behind) and
	 * {@code across} blocks to the side: the front face at full height, the long back slope falling away behind the
	 * crest. 0 outside the wave.
	 */
	public double surface(double along, double across) {
		ConfigTree.Section c = cfg();
		double h = size() * powerAt(across);
		double back = c.d("backReach") * size(), front = c.d("frontReach") * size();
		if (Math.abs(across) > width() * 0.5 || along > front || along < -back || h <= 0) return 0;
		if (along >= 0) return h;
		return h * Math.pow(1.0 + along / back, 0.6);
	}

	/** True if a point is inside the water: under its surface, or below its level in a gap it fills. */
	public boolean inside(Vec3 p) {
		Vec3 rel = p.subtract(position());
		double along = rel.dot(dir()), across = rel.dot(right());
		double s = surface(along, across);
		return s > 0 && rel.y < s;
	}

	/** Both sides, every tick: the ground along the front and under the crest, and the columns that hit a cliff sink. */
	private void measure(Level level) {
		if (size() < 1f) return;
		ConfigTree.Section c = cfg();
		float wall = c.f("wallHeight");
		float sink = 1f / Math.max(1, c.i("sinkTicks"));
		double front = c.d("frontReach") * size();
		Vec3 d = dir(), r = right();
		double base = getY();
		for (int i = 0; i < COLUMNS; i++) {
			double across = (i / (double) (COLUMNS - 1) - 0.5) * width() * 0.96;
			Vec3 ahead = position().add(d.scale(front + 1.0)).add(r.scale(across));
			Vec3 under = position().add(r.scale(across));
			BlockPos a = BlockPos.containing(ahead), u = BlockPos.containing(under);
			if (level.isLoaded(a)) {
				int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, a.getX(), a.getZ());
				rise[i] = (float) (ground - base);
				if (rise[i] >= wall) power[i] = Math.max(0f, power[i] - sink);
			}
			if (level.isLoaded(u)) {
				int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, u.getX(), u.getZ());
				gap[i] = (float) Math.max(0.0, base - ground);
			}
		}
	}

	@Override
	protected void clientTick() {
		measure(level());
		super.clientTick();
	}

	@Override
	protected void serverTick(ServerLevel level) {
		ConfigTree.Section c = cfg();
		float grow = Math.min(1f, life / (float) riseTicks);
		// it falls back into the sea over its last second
		float fade = Math.min(1f, (maxLife - life) / 20f);
		setSize(fullHeight() * grow * Math.max(0.05f, fade));
		measure(level);
		float strongest = 0f;
		for (float p : power) strongest = Math.max(strongest, p);
		// every column stopped by cliffs: it is spent
		if (strongest < 0.04f && maxLife - life > 20) maxLife = life + 20;
		// it keeps its level: straight on, never up or down
		Vec3 d = dir();
		setPos(getX() + d.x * c.d("speed"), getY(), getZ() + d.z * c.d("speed"));
		if (harmless || size() < 2f) {
			releaseAll(level, c);
			return;
		}
		sweep(level, c);
		carry(level, c);
		moveDebris(level, c);
		if (life % 2 == 0 && BlockJobs.griefing(level)) tearFront(level, c);
		if (life % 4 == 0) {
			double half = width() * 0.5;
			Fx.send(level, "water.tsunami_spray", position().add(d.scale(c.d("frontReach") * size())).add(0, Math.min(size(), 6), 0), d,
					(float) half, 0);
		}
		slams(level, c);
	}

	// ------------------------------------------------------------------ dragging creatures

	/** Whoever is under the water now is pulled in (unless just thrown out). */
	private void sweep(ServerLevel level, ConfigTree.Section c) {
		double back = c.d("backReach") * size(), front = c.d("frontReach") * size();
		double reach = Math.max(width() * 0.5, Math.max(back, front)) + 2;
		double deepest = 0;
		for (float g : gap) deepest = Math.max(deepest, g);
		AABB box = new AABB(position(), position()).inflate(reach, 0, reach).expandTowards(0, size(), 0).expandTowards(0, -deepest - 2, 0);
		RandomSource rnd = level.getRandom();
		Vec3 d = dir(), r = right();
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, this::canAffect)) {
			if (carried.containsKey(e.getUUID())) continue;
			Integer until = freed.get(e.getUUID());
			if (until != null && life < until) continue;
			if (!inside(e.position().add(0, e.getBbHeight() * 0.5, 0))) continue;
			Vec3 rel = e.position().subtract(position());
			double along = Mth.clamp(rel.dot(d), -back * 0.5, front);
			double up = Mth.clamp(rel.y, -2.0, Math.max(3.0, surface(along, rel.dot(r)) * 0.5));
			carried.put(e.getUUID(), new Carry(life, along, rel.dot(r), up, rnd.nextDouble() * Math.PI * 2,
					c.d("swirlRadius") * (0.5 + rnd.nextDouble() * 0.7), rnd.nextBoolean() ? 1 : -1));
			BendingSounds.play(e, "water.tsunami_catch");
		}
	}

	/** Tumbles everyone carried round inside the wave, hurts them now and then, and throws them out at the end. */
	private void carry(ServerLevel level, ConfigTree.Section c) {
		Vec3 d = dir(), r = right();
		List<LivingEntity> inWave = new ArrayList<>();
		Iterator<Map.Entry<UUID, Carry>> it = carried.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Carry> en = it.next();
			Carry k = en.getValue();
			Entity found = level.getEntity(en.getKey());
			if (!(found instanceof LivingEntity e) || !e.isAlive()) {
				it.remove();
				continue;
			}
			boolean done = life - k.since >= c.i("holdTicks") || powerAt(k.across) < 0.2f || maxLife - life < 15;
			if (done) {
				// thrown out ahead of the wave
				Motion.set(e, d.scale(c.d("speed") * 1.6).add(0, 0.7, 0));
				freed.put(e.getUUID(), life + c.i("releaseTicks"));
				it.remove();
				continue;
			}
			Vec3 target = tumble(k, d, r, c);
			Vec3 v = target.subtract(e.position()).scale(0.4).add(d.scale(c.d("speed")));
			double max = 2.5;
			if (v.lengthSqr() > max * max) v = v.normalize().scale(max);
			Motion.set(e, v);
			e.resetFallDistance();
			e.clearFire();
			Integer last = lastHit.get(e.getUUID());
			if ((last == null || life - last >= c.i("hitInterval")) && owner != null) {
				lastHit.put(e.getUUID(), life);
				BendingDamage.pierce(owner, e, ability, BendingDamage.Kind.WATER, c.f("damage"));
			}
			inWave.add(e);
		}
		// carried into each other: both are hurt
		for (int i = 0; i < inWave.size(); i++) {
			for (int j = i + 1; j < inWave.size(); j++) {
				LivingEntity a = inWave.get(i), b = inWave.get(j);
				if (!a.getBoundingBox().inflate(0.2).intersects(b.getBoundingBox())) continue;
				if (!bump(a.getId(), b.getId(), c)) continue;
				hurt(a, c.f("collideDamage"));
				hurt(b, c.f("collideDamage"));
				BendingSounds.play(level, a.position(), "water.debris_hit", 0.8f);
			}
		}
		for (TsunamiDebris piece : debris) {
			if (piece.isRemoved()) continue;
			for (LivingEntity e : inWave) {
				if (!piece.getBoundingBox().inflate(0.25).intersects(e.getBoundingBox()) || !bump(piece.getId(), e.getId(), c)) continue;
				hurt(e, c.f("debrisDamage"));
				BendingSounds.play(level, e.position(), "water.debris_hit", 1f);
			}
		}
		if (life % 40 == 0) {
			freed.values().removeIf(t -> t < life);
			bumped.values().removeIf(t -> t < life);
		}
	}

	/** Where something carried should be this tick: round and round in a loop along the wave, drifting a little. */
	private Vec3 tumble(Carry k, Vec3 d, Vec3 r, ConfigTree.Section c) {
		double phase = k.phase + (life - k.since) * c.d("swirlSpeed") * k.spin;
		double along = k.along + Math.cos(phase) * k.radius;
		double up = k.up + Math.sin(phase) * k.radius * 0.8 + k.radius;
		double across = k.across + Math.sin(phase * 0.37 + k.radius) * 1.5;
		double top = Math.max(1.0, surface(along, across) - 1.0);
		up = Math.min(up, top);
		return position().add(d.scale(along)).add(r.scale(across)).add(0, up, 0);
	}

	private boolean bump(int a, int b, ConfigTree.Section c) {
		long key = a < b ? ((long) a << 32) | (b & 0xFFFFFFFFL) : ((long) b << 32) | (a & 0xFFFFFFFFL);
		Integer until = bumped.get(key);
		if (until != null && life < until) return false;
		bumped.put(key, life + c.i("collideCooldown"));
		return true;
	}

	private void hurt(LivingEntity e, float amount) {
		if (owner != null && amount > 0) BendingDamage.pierce(owner, e, ability, BendingDamage.Kind.WATER, amount);
	}

	private void releaseAll(ServerLevel level, ConfigTree.Section c) {
		for (UUID id : carried.keySet()) freed.put(id, life + c.i("releaseTicks"));
		carried.clear();
	}

	// ------------------------------------------------------------------ the ground in front of it

	/** True for what sticks out of the ground and the water tears away: trees, plants, fences and the like. */
	private static boolean sticksOut(BlockState st) {
		return st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES) || st.is(BlockTags.FENCES) || st.is(BlockTags.FENCE_GATES)
				|| st.is(BlockTags.FLOWERS) || st.is(BlockTags.SAPLINGS) || st.is(BlockTags.CROPS) || st.canBeReplaced();
	}

	/**
	 * Along the front, what sticks out of the ground and is under the water goes: scanning down from the top of each
	 * column through trees, plants and soft blocks to the ground they stand on. Some of it is carried along as debris.
	 */
	private void tearFront(ServerLevel level, ConfigTree.Section c) {
		Vec3 d = dir(), r = right();
		double front = c.d("frontReach") * size();
		Vec3 strip = position().add(d.scale(front));
		double half = width() * 0.5;
		float soft = (float) c.d("breakHardness"), tough = (float) c.d("debrisHardness");
		int depth = c.i("breakHeight");
		RandomSource rnd = level.getRandom();
		for (double s = -half; s <= half; s += 1.0) {
			Vec3 p = strip.add(r.scale(s));
			double water = getY() + size() * powerAt(s);
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(p.x), Mth.floor(p.z));
			for (int y = Math.min(top, Mth.floor(water)); y >= top - depth; y--) {
				BlockPos pos = BlockPos.containing(p.x, y, p.z);
				BlockState st = level.getBlockState(pos);
				if (st.isAir()) continue;
				boolean out = sticksOut(st);
				float hardness = st.getDestroySpeed(level, pos);
				if (!out && hardness > soft) break; // the ground itself: stop
				if (hardness < 0 || hardness > (out ? tough : soft) || !BlockJobs.breakable(level, pos, st, out ? tough : soft)) break;
				BlockJobs.blast(level, pos, out ? tough : soft);
				if (out && !st.canBeReplaced() && debris.size() < c.i("maxDebris") && rnd.nextFloat() < c.f("debrisChance")) addDebris(level, pos, st);
			}
		}
	}

	private void addDebris(ServerLevel level, BlockPos pos, BlockState st) {
		TsunamiDebris piece = TsunamiDebris.spawn(level, owner, ability, st, Vec3.atCenterOf(pos));
		if (piece == null) return;
		RandomSource rnd = level.getRandom();
		Vec3 rel = piece.position().subtract(position());
		ConfigTree.Section c = cfg();
		debris.add(piece);
		debrisCarry.put(piece.getUUID(), new Carry(life, Mth.clamp(rel.dot(dir()), -10, c.d("frontReach") * size()), rel.dot(right()),
				Math.max(1.0, rel.y), rnd.nextDouble() * Math.PI * 2, c.d("swirlRadius") * (0.4 + rnd.nextDouble()), rnd.nextBoolean() ? 1 : -1));
	}

	/** The debris tumbles along inside the wave like everything else it carries. */
	private void moveDebris(ServerLevel level, ConfigTree.Section c) {
		Vec3 d = dir(), r = right();
		Iterator<TsunamiDebris> it = debris.iterator();
		while (it.hasNext()) {
			TsunamiDebris piece = it.next();
			Carry k = debrisCarry.get(piece.getUUID());
			if (piece.isRemoved() || k == null || powerAt(k.across) < 0.15f) {
				it.remove();
				if (k != null) debrisCarry.remove(piece.getUUID());
				continue;
			}
			Vec3 target = tumble(k, d, r, c);
			piece.carry(target);
		}
	}

	/** Where the ground rises in front of a column, the water slams into it and sprays up and over. */
	private void slams(ServerLevel level, ConfigTree.Section c) {
		Vec3 d = dir(), r = right();
		double front = c.d("frontReach") * size();
		// a few columns a tick, round the front
		for (int n = 0; n < 4; n++) {
			slamColumn = (slamColumn + 1) % COLUMNS;
			int i = slamColumn;
			float h = size() * power[i];
			if (rise[i] < c.f("slamHeight") || power[i] < 0.08f || h < 3f) continue;
			double across = (i / (double) (COLUMNS - 1) - 0.5) * width() * 0.96;
			Vec3 at = position().add(d.scale(front + 1.0)).add(r.scale(across)).add(0, Math.min(rise[i], h), 0);
			// the spray rises as high as the water still standing above the ground there
			Fx.send(level, "water.tsunami_slam", at, d, Math.max(4f, h - Math.max(0f, rise[i])), 0);
			if (level.getRandom().nextFloat() < 0.15f) BendingSounds.play(level, at, "water.tsunami_slam", 1f);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		for (TsunamiDebris piece : debris) {
			if (!piece.isRemoved()) piece.breakUp();
		}
		super.remove(reason);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 640 * 640;
	}
}
