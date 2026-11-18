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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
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
 * sinks the columns and stretches the foot into gaps from the same measurements.
 *
 * <p>Decision 122: the wave is sent to every client within {@code syncRadius} every tick ({@link Payloads.Tsunami}) and
 * drawn from that, not from the entity, which vanilla stops tracking once its centre leaves a player's view distance
 * (the wave used to pop out of sight long before it was gone). It lasts longer and sinks back over {@code fadeTicks},
 * is thinner front to back, wider, bows forward in the middle like its model, and tears up more: patches of the loose
 * ground along its front ({@code groundChance}, {@code groundDepth} deep) and whole trees, logs and leaves together,
 * carried along as one piece ({@link #liftTree}). A test wave ({@code /bending debug tsunami}) also catches its own
 * caller, so they can see what being inside it is like.
 *
 * <p>Decision 123: far more of what it tears is carried, and where it can be seen ({@link Ride}): churning at the foot
 * of the face, rolling up the face and over the lip, and swirling round whoever is caught inside; when the wave holds
 * {@code maxDebris} blocks or {@code maxTrees} trees, the oldest break up to make room, so there is always fresh debris.
 *
 * <p>Decision 125: way wider (2400 blocks by default), so that seen from the front it is a wall of water from one end
 * of the horizon to the other: {@link #COLUMNS} columns, and its messages go to whoever is near any part of its crest.
 */
public class TsunamiEntity extends BendingEffectEntity {
	/** Columns across the width that each keep their own strength (decision 125: 129, it was 33 when the wave was a third as wide). */
	public static final int COLUMNS = 129;
	private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> FULL_HEIGHT = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.INT);

	/** Who is carried: since when, where in the wave (along, across, up from its level), their tumble. */
	private record Carry(int since, double along, double across, double up, double phase, double radius, double spin) {
	}

	/**
	 * How a piece of debris rides the wave (decision 123): {@link #FOOT} churning round and round at the foot of the face,
	 * {@link #ROLL} carried up the face, over the lip and down in front again, or {@link #ESCORT} swirling round someone
	 * caught inside. {@code along} and {@code up} are shares of the wave's height (FOOT: from the front edge), {@code radius}
	 * is in blocks (FOOT, ESCORT), {@code speed} in radians a tick.
	 */
	private record Ride(int mode, int since, double along, double across, double up, double phase, double radius, double speed,
			UUID escort) {
	}

	private static final int FOOT = 0, ROLL = 1, ESCORT = 2;

	private final float[] power = new float[COLUMNS];
	private final float[] gap = new float[COLUMNS];
	private final float[] rise = new float[COLUMNS];
	private final Map<UUID, Carry> carried = new HashMap<>();
	private final Map<UUID, Integer> freed = new HashMap<>();
	private final Map<Long, Integer> bumped = new HashMap<>();
	private final Map<UUID, Integer> lastHit = new HashMap<>();
	private final List<TsunamiDebris> debris = new ArrayList<>();
	private final Map<UUID, Ride> rides = new HashMap<>();
	/** Blocks already torn away (a block job applies later; they must not be taken twice), with when. */
	private final Map<Long, Integer> taken = new HashMap<>();
	/** Logs found not to be a tree that can go whole (too big, no leaves, protected), so they are not searched again. */
	private final Map<Long, Integer> rejected = new HashMap<>();
	/** Whole-tree searches this tick (each reads a few hundred blocks; a forest's worth a tick would be too many). */
	private int liftTries;
	private int riseTicks = 30;
	private int slamColumn;
	/** A test wave (debug command): it catches and tumbles its own caller too. */
	private boolean hitsOwner;
	/** Where the wave last renewed its chunk ticket, and how many ticks ago. */
	private net.minecraft.world.level.ChunkPos ticketAt;
	private int ticketAge;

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

	/** Makes this a test wave that also catches its caller ({@code /bending debug tsunami}). */
	public void hitsOwner(boolean on) {
		hitsOwner = on;
	}

	@Override
	protected boolean canAffect(LivingEntity e) {
		if (hitsOwner && isOwner(e) && e.isAlive() && !e.isSpectator()) return true;
		return super.canAffect(e);
	}

	/**
	 * How far ahead of the centre the crest runs at a point across the wave (decision 122): the middle runs ahead of the
	 * ends, a crescent seen from above, as in the model (tools/blender/build_tsunami.py, {@code ahead}).
	 */
	public double aheadAt(double across) {
		double e = Math.min(1.0, Math.abs(across) / Math.max(1.0, width() * 0.5));
		return 0.22 * (1 - e * e) * size();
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
		along -= aheadAt(across);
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
			Vec3 ahead = position().add(d.scale(front + aheadAt(across) + 1.0)).add(r.scale(across));
			Vec3 under = position().add(d.scale(aheadAt(across))).add(r.scale(across));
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

	/**
	 * Keeps the wave's own chunks loaded and ticking wherever it rolls (decision 124): its centre runs hundreds of blocks
	 * out, beyond the simulation distance, where vanilla would stop ticking it (it froze, stopped being sent and vanished)
	 * and soon unload it. Renewed every few ticks and whenever it enters another chunk; called once right after it is
	 * spawned too, since a wave that never ticks could never renew it.
	 */
	public void keepTicking(ServerLevel level) {
		net.minecraft.world.level.ChunkPos here = chunkPosition();
		if (here.equals(ticketAt) && ticketAge++ < 10) return;
		level.getChunkSource().addTicketWithRadius(com.avatarbending.registry.ModEntities.TSUNAMI_TICKET, here, cfg().i("keepLoadedRadius"));
		ticketAt = here;
		ticketAge = 0;
	}

	@Override
	protected void serverTick(ServerLevel level) {
		keepTicking(level);
		ConfigTree.Section c = cfg();
		float grow = Math.min(1f, life / (float) riseTicks);
		// it sinks back into the sea over its last fadeTicks
		int fadeTicks = Math.max(1, c.i("fadeTicks"));
		float fade = Math.min(1f, (maxLife - life) / (float) fadeTicks);
		setSize(fullHeight() * grow * Math.max(0.05f, fade));
		measure(level);
		float strongest = 0f;
		for (float p : power) strongest = Math.max(strongest, p);
		// every column stopped by cliffs: it is spent
		if (strongest < 0.04f && maxLife - life > fadeTicks) maxLife = life + fadeTicks;
		// it keeps its level: straight on, never up or down
		Vec3 d = dir();
		setPos(getX() + d.x * c.d("speed"), getY(), getZ() + d.z * c.d("speed"));
		sync(level, c, true);
		if (harmless || size() < 2f) {
			releaseAll(level, c);
			return;
		}
		sweep(level, c);
		carry(level, c);
		moveDebris(level, c);
		if (BlockJobs.griefing(level)) tearFront(level, c);
		if (life % 40 == 0) {
			taken.values().removeIf(t -> life - t > 200);
			rejected.values().removeIf(t -> life - t > 200);
		}
		if (life % 4 == 0) {
			double half = width() * 0.5;
			Fx.send(level, "water.tsunami_spray", position().add(d.scale(c.d("frontReach") * size() + aheadAt(0))).add(0, Math.min(size(), 6), 0), d,
					(float) half, 0);
		}
		slams(level, c);
	}

	/** The wave for every client near enough to see it (decision 122): they draw it from this, not from the entity. */
	private void sync(ServerLevel level, ConfigTree.Section c, boolean alive) {
		byte[] p = new byte[COLUMNS];
		for (int i = 0; i < COLUMNS; i++) p[i] = (byte) Math.round(Mth.clamp(power[i], 0f, 1f) * 255f);
		Payloads.Tsunami msg = new Payloads.Tsunami(getId(), getX(), getY(), getZ(), getYRot(), width(), size(), maxLife, life, p, alive);
		// decision 125: the wave is far wider than any radius round its centre, so it goes to everyone within syncRadius
		// of the nearest point of its crest
		double radius = c.d("syncRadius"), half = width() * 0.5;
		Vec3 r = right();
		for (ServerPlayer player : level.players()) {
			Vec3 rel = player.position().subtract(position());
			double across = Mth.clamp(rel.dot(r), -half, half);
			if (rel.subtract(r.scale(across)).lengthSqr() <= radius * radius) ServerNet.send(player, msg);
		}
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
			if (com.avatarbending.ability.koizilla.Koizilla.unstoppable(e)) {
				// a Koizilla stands in the wave: it is hurt by it like anyone, but nothing carries it off (decision 126)
				Integer last = lastHit.get(e.getUUID());
				if (inside(e.getBoundingBox().getCenter()) && (last == null || life - last >= c.i("hitInterval")) && owner != null) {
					lastHit.put(e.getUUID(), life);
					BendingDamage.pierce(owner, e, ability, BendingDamage.Kind.WATER, c.f("damage"));
				}
				continue;
			}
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
			if (e instanceof net.minecraft.world.entity.player.Player) escort(level, e, c);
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

	/** True for the loose ground the wave scours away: soil, sand, gravel, clay, snow. */
	private static boolean looseGround(BlockState st) {
		// turf too (decision 131: 26.3's #minecraft:dirt tag lost the grass block)
		return com.avatarbending.world.Soil.is(st) || st.is(BlockTags.SAND) || st.is(Blocks.GRAVEL) || st.is(Blocks.CLAY) || st.is(Blocks.SNOW_BLOCK)
				|| st.is(Blocks.SNOW);
	}

	private boolean taken(BlockPos pos) {
		return taken.containsKey(pos.asLong());
	}

	private void take(BlockPos pos) {
		taken.put(pos.asLong(), life);
	}

	/**
	 * Along the front, what sticks out of the ground and is under the water goes: scanning down from the top of each
	 * column through trees, plants and soft blocks to the ground they stand on. A tree goes as a whole when it can
	 * ({@link #liftTree}); some of the rest is carried along as debris. Then, here and there ({@code groundChance}), the
	 * top of the loose ground itself is torn up ({@code groundDepth} deep), some of it carried along too.
	 */
	private void tearFront(ServerLevel level, ConfigTree.Section c) {
		Vec3 d = dir(), r = right();
		double front = c.d("frontReach") * size();
		double half = width() * 0.5;
		float soft = (float) c.d("breakHardness"), tough = (float) c.d("debrisHardness"), loose = (float) c.d("groundHardness");
		int depth = c.i("breakHeight"), groundDepth = c.i("groundDepth");
		float groundChance = c.f("groundChance"), groundDebris = c.f("groundDebrisChance");
		RandomSource rnd = level.getRandom();
		liftTries = 0;
		for (double s = -half; s <= half; s += 1.0) {
			if (powerAt(s) < 0.15f) continue;
			Vec3 p = position().add(d.scale(front + aheadAt(s))).add(r.scale(s));
			int x = Mth.floor(p.x), z = Mth.floor(p.z);
			if (!level.isLoaded(new BlockPos(x, Mth.floor(getY()), z))) continue;
			double water = getY() + size() * powerAt(s);
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			int ground = Integer.MIN_VALUE;
			for (int y = Math.min(top, Mth.floor(water)); y >= top - depth; y--) {
				BlockPos pos = new BlockPos(x, y, z);
				BlockState st = level.getBlockState(pos);
				if (st.isAir() || taken(pos)) continue;
				if ((st.is(BlockTags.LOGS) || st.is(BlockTags.LEAVES)) && !rejected.containsKey(pos.asLong())) {
					// a tree goes whole; with no search left this tick, it waits for the next
					if (liftTries >= c.i("treeSearchesPerTick") || liftTree(level, pos, c)) continue;
				}
				boolean out = sticksOut(st);
				float hardness = st.getDestroySpeed(level, pos);
				if (!out && hardness > soft) {
					ground = y; // the ground itself
					break;
				}
				if (hardness < 0 || hardness > (out ? tough : soft) || !BlockJobs.breakable(level, pos, st, out ? tough : soft)) {
					ground = y;
					break;
				}
				BlockJobs.blast(level, pos, out ? tough : soft);
				take(pos);
				if (out && !st.canBeReplaced() && rnd.nextFloat() < c.f("debrisChance")) addDebris(level, pos, st);
			}
			// the loose ground under the water, torn up in patches
			if (ground == Integer.MIN_VALUE || ground > water - 1 || rnd.nextFloat() >= groundChance) continue;
			for (int k = 0; k < groundDepth; k++) {
				BlockPos pos = new BlockPos(x, ground - k, z);
				BlockState st = level.getBlockState(pos);
				if (taken(pos) || !looseGround(st) || !BlockJobs.breakable(level, pos, st, loose)) break;
				BlockJobs.blast(level, pos, loose);
				take(pos);
				if (rnd.nextFloat() < groundDebris) addDebris(level, pos, st);
			}
		}
	}

	/**
	 * A tree in front of the wave goes as a whole (decision 122): from a log or a leaf block, the connected logs (the
	 * trunk and branches, diagonals too) and the leaves within a few blocks of them are torn out together and carried
	 * along as one piece. Only something with logs and leaves counts (a log cabin is not a tree), at most
	 * {@code treeMaxBlocks} blocks; with {@code maxTrees} already in the wave the oldest breaks up. False if it is no tree,
	 * too big, or protected.
	 */
	private boolean liftTree(ServerLevel level, BlockPos start, ConfigTree.Section c) {
		liftTries++;
		int max = c.i("treeMaxBlocks");
		BlockPos log = start;
		if (!level.getBlockState(start).is(BlockTags.LOGS)) {
			log = nearestLog(level, start, 6);
			if (log == null || rejected.containsKey(log.asLong())) {
				rejected.put(start.asLong(), life);
				return false;
			}
		}
		// the logs: connected through faces, edges and corners (acacia branches go diagonally)
		java.util.LinkedHashSet<BlockPos> logs = new java.util.LinkedHashSet<>();
		java.util.ArrayDeque<BlockPos> open = new java.util.ArrayDeque<>();
		logs.add(log);
		open.add(log);
		int maxLogs = Math.max(8, max / 4);
		while (!open.isEmpty()) {
			BlockPos p = open.poll();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos q = p.offset(dx, dy, dz);
						if (logs.contains(q) || taken(q) || !level.isLoaded(q) || !level.getBlockState(q).is(BlockTags.LOGS)) continue;
						if (Math.abs(q.getX() - log.getX()) > 8 || Math.abs(q.getZ() - log.getZ()) > 8 || Math.abs(q.getY() - log.getY()) > 32) continue;
						logs.add(q);
						if (logs.size() > maxLogs) { // a log pile or a huge build: not a tree
							reject(logs);
							rejected.put(start.asLong(), life);
							return false;
						}
						open.add(q);
					}
				}
			}
		}
		// the leaves: up to four steps from the logs (in a forest the crowns touch; each tree takes its own)
		java.util.LinkedHashSet<BlockPos> leaves = new java.util.LinkedHashSet<>();
		java.util.ArrayDeque<BlockPos> front = new java.util.ArrayDeque<>(logs);
		for (int step = 0; step < 4 && !front.isEmpty(); step++) {
			java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>();
			for (BlockPos p : front) {
				for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
					BlockPos q = p.relative(dir);
					if (logs.contains(q) || leaves.contains(q) || taken(q) || !level.isLoaded(q) || !level.getBlockState(q).is(BlockTags.LEAVES)) continue;
					leaves.add(q);
					next.add(q);
					if (logs.size() + leaves.size() >= max) break;
				}
				if (logs.size() + leaves.size() >= max) break;
			}
			front = next;
		}
		if (leaves.size() < 3) {
			reject(logs);
			rejected.put(start.asLong(), life);
			return false;
		}
		float tough = (float) c.d("debrisHardness");
		List<BlockPos> blocks = new ArrayList<>(logs);
		blocks.addAll(leaves);
		List<BlockState> states = new ArrayList<>();
		for (BlockPos p : blocks) {
			BlockState st = level.getBlockState(p);
			if (!BlockJobs.breakable(level, p, st, tough)) {
				reject(logs);
				rejected.put(start.asLong(), life);
				return false;
			}
			states.add(st);
		}
		// the piece turns about the middle of its trunk
		double cx = 0, cy = 0, cz = 0;
		for (BlockPos p : blocks) {
			cx += p.getX() + 0.5;
			cy += p.getY() + 0.5;
			cz += p.getZ() + 0.5;
		}
		Vec3 centre = new Vec3(cx / blocks.size(), cy / blocks.size(), cz / blocks.size());
		TsunamiDebris tree = TsunamiDebris.spawnTree(level, owner, ability, centre, blocks, states);
		if (tree == null) return false;
		for (BlockPos p : blocks) {
			BlockJobs.blast(level, p, tough);
			take(p);
		}
		// room for it: the oldest tree in the wave breaks up
		makeRoom(c.i("maxTrees"), true);
		debris.add(tree);
		rides.put(tree.getUUID(), newRide(level, tree, c));
		BendingSounds.play(level, centre, "water.tree_torn", 1f);
		return true;
	}

	private void reject(java.util.Collection<BlockPos> logs) {
		for (BlockPos p : logs) rejected.put(p.asLong(), life);
	}

	/** The nearest log within {@code steps} leaf blocks of a leaf block, or null. */
	private BlockPos nearestLog(ServerLevel level, BlockPos leaf, int steps) {
		java.util.Set<BlockPos> seen = new java.util.HashSet<>();
		java.util.ArrayDeque<BlockPos> front = new java.util.ArrayDeque<>();
		front.add(leaf);
		seen.add(leaf);
		for (int step = 0; step < steps && !front.isEmpty(); step++) {
			java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>();
			for (BlockPos p : front) {
				for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
					BlockPos q = p.relative(dir);
					if (!seen.add(q) || !level.isLoaded(q)) continue;
					BlockState st = level.getBlockState(q);
					if (st.is(BlockTags.LOGS)) return taken(q) ? null : q;
					if (st.is(BlockTags.LEAVES)) next.add(q);
				}
			}
			front = next;
		}
		return null;
	}

	/** A torn block joins the wave's debris (the oldest piece breaks up when the wave already carries {@code maxDebris}). */
	private TsunamiDebris addDebris(ServerLevel level, BlockPos pos, BlockState st) {
		ConfigTree.Section c = cfg();
		makeRoom(c.i("maxDebris"), false);
		TsunamiDebris piece = TsunamiDebris.spawn(level, owner, ability, st, Vec3.atCenterOf(pos));
		if (piece == null) return null;
		debris.add(piece);
		rides.put(piece.getUUID(), newRide(level, piece, c));
		return piece;
	}

	/**
	 * Breaks up the oldest pieces (trees, or single blocks) until there is room for one more under {@code max}, so the
	 * wave keeps tearing new things away and its debris never runs dry. Pieces swirling round someone go last.
	 */
	private void makeRoom(int max, boolean tree) {
		int count = 0;
		for (TsunamiDebris piece : debris) {
			if (!piece.isRemoved() && (piece.radius() > 0f) == tree) count++;
		}
		for (int pass = 0; pass < 2 && count >= max; pass++) {
			Iterator<TsunamiDebris> it = debris.iterator();
			while (it.hasNext() && count >= max) {
				TsunamiDebris piece = it.next();
				if (piece.isRemoved() || (piece.radius() > 0f) != tree) continue;
				Ride ride = rides.get(piece.getUUID());
				if (pass == 0 && ride != null && ride.mode == ESCORT) continue;
				piece.breakUp();
				rides.remove(piece.getUUID());
				it.remove();
				count--;
			}
		}
	}

	/**
	 * Where a new piece rides (decision 123): most churn at the foot of the face, just in front of it, where whoever the
	 * wave rolls at sees them tumbling; {@code rollShare} of them are carried up the face and over the lip.
	 */
	private Ride newRide(ServerLevel level, TsunamiDebris piece, ConfigTree.Section c) {
		RandomSource rnd = level.getRandom();
		Vec3 rel = piece.position().subtract(position());
		double across = rel.dot(right());
		boolean tree = piece.radius() > 0f;
		double phase = rnd.nextDouble() * Math.PI * 2;
		if (rnd.nextFloat() < c.f("rollShare")) {
			return new Ride(ROLL, life, -0.04 + rnd.nextDouble() * 0.04, across, 0.38 + rnd.nextDouble() * 0.12, phase, 0,
					0.022 + rnd.nextDouble() * 0.02, null);
		}
		double radius = tree ? 3 + rnd.nextDouble() * 4 : 1.5 + rnd.nextDouble() * 5;
		return new Ride(FOOT, life, -0.08 + rnd.nextDouble() * 0.1, across, rnd.nextDouble() * 0.16, phase, radius,
				(tree ? 0.05 : 0.12) + rnd.nextDouble() * (tree ? 0.07 : 0.2), null);
	}

	/**
	 * Someone caught inside (a player) gets {@code escortDebris} pieces swirling round them, so the murk is full of
	 * tumbling blocks and a tree: the nearest pieces of the foot leave it for them, and if there are too few, the loose
	 * ground under them is torn up for more (two a tick).
	 */
	private void escort(ServerLevel level, LivingEntity e, ConfigTree.Section c) {
		int want = c.i("escortDebris");
		int have = 0;
		boolean tree = false;
		for (TsunamiDebris piece : debris) {
			Ride ride = rides.get(piece.getUUID());
			if (ride == null || ride.mode != ESCORT || !e.getUUID().equals(ride.escort)) continue;
			have++;
			tree |= piece.radius() > 0f;
		}
		if (have >= want) return;
		RandomSource rnd = level.getRandom();
		double min = c.d("escortMinRadius"), max = c.d("escortMaxRadius");
		// the nearest pieces churning at the foot come over
		List<TsunamiDebris> free = new ArrayList<>();
		for (TsunamiDebris piece : debris) {
			Ride ride = rides.get(piece.getUUID());
			if (!piece.isRemoved() && ride != null && ride.mode != ESCORT) free.add(piece);
		}
		free.sort(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(e)));
		for (TsunamiDebris piece : free) {
			if (have >= want) break;
			boolean isTree = piece.radius() > 0f;
			if (isTree && tree) continue;
			tree |= isTree;
			double r = isTree ? max + piece.radius() * 0.5 : min + rnd.nextDouble() * (max - min);
			rides.put(piece.getUUID(), new Ride(ESCORT, life, 0, 0, rnd.nextDouble() * 2 - 1, rnd.nextDouble() * Math.PI * 2, r,
					(0.08 + rnd.nextDouble() * 0.12) * (rnd.nextBoolean() ? 1 : -1), e.getUUID()));
			have++;
		}
		// too few: the ground under them is churned up
		if (!BlockJobs.griefing(level)) return;
		float loose = (float) c.d("groundHardness");
		for (int n = 0; n < 2 && have < want; n++) {
			int x = Mth.floor(e.getX() + (rnd.nextDouble() - 0.5) * 8), z = Mth.floor(e.getZ() + (rnd.nextDouble() - 0.5) * 8);
			if (!level.isLoaded(new BlockPos(x, Mth.floor(getY()), z))) continue;
			BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
			BlockState st = level.getBlockState(pos);
			if (taken(pos) || pos.getY() > getY() + size() || !looseGround(st) || !BlockJobs.breakable(level, pos, st, loose)) continue;
			BlockJobs.blast(level, pos, loose);
			take(pos);
			TsunamiDebris piece = addDebris(level, pos, st);
			if (piece == null) continue;
			rides.put(piece.getUUID(), new Ride(ESCORT, life, 0, 0, rnd.nextDouble() * 2 - 1, rnd.nextDouble() * Math.PI * 2,
					min + rnd.nextDouble() * (max - min), (0.08 + rnd.nextDouble() * 0.12) * (rnd.nextBoolean() ? 1 : -1), e.getUUID()));
			have++;
		}
	}

	/** Where a piece of debris should be this tick, by how it rides; null when the wave lets go of it. */
	private Vec3 rideTarget(ServerLevel level, Ride k, Vec3 d, Vec3 r, ConfigTree.Section c) {
		double t = life - k.since;
		if (k.mode == ESCORT) {
			Entity e = level.getEntity(k.escort);
			if (!(e instanceof LivingEntity le) || !le.isAlive() || !carried.containsKey(k.escort)) return null;
			double a = k.phase + t * k.speed;
			Vec3 centre = le.position().add(0, le.getBbHeight() * 0.5, 0);
			// round them in the plane of the tumble, wobbling across it
			return centre.add(d.scale(Math.cos(a) * k.radius)).add(0, Math.sin(a) * k.radius * 0.8, 0)
					.add(r.scale(Math.sin(a * 0.5 + k.up * 3) * k.radius * 0.5 + k.up * 1.5));
		}
		if (powerAt(k.across) < 0.15f) return null;
		double h = Math.max(4.0, size() * powerAt(k.across));
		double edge = c.d("frontReach") * size() + aheadAt(k.across);
		double along, up, across = k.across;
		if (k.mode == ROLL) {
			// a big loop: up the face, forward over the lip, down in front and back in at the foot
			double a = k.phase - t * k.speed;
			along = edge + k.along * h + Math.cos(a) * 0.13 * h;
			up = k.up * h + Math.sin(a) * 0.38 * h;
		} else {
			// rolling over and over at the foot, forward at the top
			double a = k.phase - t * k.speed;
			along = edge + k.along * h + Math.cos(a) * k.radius;
			up = k.up * h + k.radius + Math.sin(a) * k.radius * 0.8;
			across += Math.sin(a * 0.31 + k.phase) * 2.0;
		}
		return position().add(d.scale(along)).add(r.scale(across)).add(0, Math.max(0.5, up), 0);
	}

	/** The debris rides along with the wave: churning at its foot, rolling over its lip, swirling round the caught. */
	private void moveDebris(ServerLevel level, ConfigTree.Section c) {
		Vec3 d = dir(), r = right();
		Iterator<TsunamiDebris> it = debris.iterator();
		while (it.hasNext()) {
			TsunamiDebris piece = it.next();
			Ride k = rides.get(piece.getUUID());
			if (piece.isRemoved() || k == null) {
				it.remove();
				rides.remove(piece.getUUID());
				continue;
			}
			Vec3 target = rideTarget(level, k, d, r, c);
			if (target == null && k.mode == ESCORT) {
				// the one it swirled round is out: back to the foot
				k = newRide(level, piece, c);
				rides.put(piece.getUUID(), k);
				target = rideTarget(level, k, d, r, c);
			}
			if (target == null) {
				it.remove();
				rides.remove(piece.getUUID());
				continue;
			}
			piece.carry(target);
		}
	}

	/** Where the ground rises in front of a column, the water slams into it and sprays up and over. */
	private void slams(ServerLevel level, ConfigTree.Section c) {
		Vec3 d = dir(), r = right();
		double front = c.d("frontReach") * size();
		// some of the columns each tick, round the front
		for (int n = 0; n < COLUMNS / 10; n++) {
			slamColumn = (slamColumn + 1) % COLUMNS;
			int i = slamColumn;
			float h = size() * power[i];
			if (rise[i] < c.f("slamHeight") || power[i] < 0.08f || h < 3f) continue;
			double across = (i / (double) (COLUMNS - 1) - 0.5) * width() * 0.96;
			Vec3 at = position().add(d.scale(front + aheadAt(across) + 1.0)).add(r.scale(across)).add(0, Math.min(rise[i], h), 0);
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
		if (level() instanceof ServerLevel server) sync(server, cfg(), false);
		super.remove(reason);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 640 * 640;
	}
}
