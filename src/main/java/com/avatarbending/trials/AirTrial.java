package com.avatarbending.trials;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.TrialRing;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TempBlocks;

/**
 * The trial of air (decision 135): a course of rings high in the sky of the overworld, at a random spot where no chunk
 * has been generated yet ({@link #search}: the region files are read in the background, so nobody's builds are under
 * it). The player stands on a small three by two platform with an elytra on and a stack of rockets ({@link TrialGear});
 * the rings run round a loop, dipping and climbing, the next one sparkling. Missing a ring, taking one out of turn,
 * touching any block after leaving the platform, or flying away from the course (or too low) puts them back on the
 * platform with fresh rockets. Through the last ring, the trial is passed and what it lent is gone.
 *
 * <p>A search never hangs: while the far chunks are generated their ticket is renewed (it would otherwise run out
 * once the middle chunk is done) and the player is told it is still looking; after {@code searchTimeoutTicks} it gives
 * up and the player may walk through the gate again. Each step is logged ("Air trial: ...").
 */
final class AirTrial implements TrialSession {
	private static final int SKY = 0xFFE6A8;

	private record Ring(Vec3 pos, Vec3 normal, float radius, TrialRing entity) {
	}

	private final ServerPlayer p;
	private final ServerLevel level;
	private final BlockPos platform;
	private final Vec3 start, center;
	private final float startYaw;
	private final Direction side;
	private final double radius, lowest, highest;
	private final ChunkPos ticketAt;
	private final int ticketRadius;
	private final List<Ring> rings = new ArrayList<>();
	private final List<BlockPos> blocks = new ArrayList<>();
	private int next, ticketAge;
	private Vec3 last;
	private boolean launched;

	/** A course being looked for: when it began and, once a spot is found, the ticket loading its chunks. */
	private static final class Search {
		final long began = Util.getMillis();
		ServerLevel world;
		ChunkPos ticketAt;
		int ticketRadius;
		boolean over;
	}

	private static final Map<UUID, Search> SEARCHES = new HashMap<>();

	private static ConfigTree.Section cfg() {
		return Trials.cfg().sub("air");
	}

	// ================================================================== finding a spot

	/** Looks for a course in the background; the player waits in the hall (a gate box does not start another). */
	static void search(ServerPlayer p) {
		UUID id = p.getUUID();
		if (!Trials.SEARCHING.add(id)) return;
		p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.air.searching"));
		MinecraftServer server = p.level().getServer();
		Search search = new Search();
		Search old = SEARCHES.put(id, search);
		if (old != null) end(old);
		AvatarBending.LOGGER.info("Air trial: looking for a course for {}", p.getName().getString());
		Scheduler.later(Math.max(200, cfg().i("searchTimeoutTicks")), () -> {
			if (!current(id, search)) return;
			AvatarBending.LOGGER.warn("Air trial: no course ready after {} ms ({})", Util.getMillis() - search.began,
					search.ticketAt == null ? "no free sky found yet" : "its chunks were still being made");
			giveUp(server, id, search);
		});
		attempt(server, id, search, 0);
	}

	/** Whether this search is still the player's and still running. */
	private static boolean current(UUID id, Search search) {
		return !search.over && SEARCHES.get(id) == search && Trials.SEARCHING.contains(id);
	}

	private static void attempt(MinecraftServer server, UUID id, Search search, int tries) {
		if (!current(id, search)) return;
		ServerLevel world = server.overworld();
		ConfigTree.Section c = cfg();
		WorldBorder border = world.getWorldBorder();
		double half = border.getSize() / 2 - c.d("courseRadius") * 2 - 64;
		double max = Math.min(c.d("maxDistance"), half);
		double min = Math.min(c.d("minDistance"), max * 0.5);
		if (tries >= c.i("searchTries") || max < c.d("courseRadius") * 2) {
			AvatarBending.LOGGER.warn("Air trial: no ungenerated sky found in {} tries (border {}, spots {} to {} blocks out)", tries, border.getSize(),
					min, max);
			giveUp(server, id, search);
			return;
		}
		RandomSource r = world.getRandom();
		double a = r.nextDouble() * Math.PI * 2, d = min + r.nextDouble() * (max - min);
		int x = Mth.floor(border.getCenterX() + Math.cos(a) * d), z = Mth.floor(border.getCenterZ() + Math.sin(a) * d);
		ServerChunkCache chunks = world.getChunkSource();
		int reach = (int) Math.ceil((c.d("courseRadius") * 2 + c.d("leash")) / 16.0) + 1;
		int cx = x >> 4, cz = z >> 4;
		List<CompletableFuture<Optional<CompoundTag>>> reads = new ArrayList<>();
		// every other chunk: anything ever generated covers far more than one chunk
		for (int i = -reach; i <= reach; i += 2) {
			for (int j = -reach; j <= reach; j += 2) {
				if (chunks.hasChunk(cx + i, cz + j)) {
					attempt(server, id, search, tries + 1);
					return;
				}
				reads.add(chunks.chunkMap.read(new ChunkPos(cx + i, cz + j)));
			}
		}
		CompletableFuture.allOf(reads.toArray(CompletableFuture[]::new)).whenComplete((done, error) -> server.execute(() -> {
			boolean taken = error != null || reads.stream().anyMatch(f -> f.isCompletedExceptionally() || f.join().isPresent());
			if (taken) attempt(server, id, search, tries + 1);
			else prepare(server, id, search, x, z, tries + 1);
		}));
	}

	/**
	 * No course: the player stays in the hall and is told; walking through the gate again tries again. Only the player's
	 * running search does this (one replaced by a newer search is already over).
	 */
	private static void giveUp(MinecraftServer server, UUID id, Search search) {
		if (search.over) return;
		end(search);
		SEARCHES.remove(id, search);
		boolean was = Trials.SEARCHING.remove(id);
		ServerPlayer p = server.getPlayerList().getPlayer(id);
		if (was && p != null && Trials.active(p)) Trials.airFailed(p);
	}

	/** A search stops: its ticket goes (a pending load of its chunks then finds it over). */
	private static void end(Search search) {
		search.over = true;
		if (search.ticketAt != null) search.world.getChunkSource().removeTicketWithRadius(ModEntities.TRIAL_TICKET, search.ticketAt, search.ticketRadius);
	}

	/** Keeps the course's ticket from running out while its far chunks are made, and the player told it still looks. */
	private static void renew(MinecraftServer server, UUID id, Search search) {
		Scheduler.later(40, () -> {
			if (!current(id, search)) return;
			search.world.getChunkSource().addTicketWithRadius(ModEntities.TRIAL_TICKET, search.ticketAt, search.ticketRadius);
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p != null) p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.air.searching"));
			renew(server, id, search);
		});
	}

	/** A free spot: the course's height from the terrain the generator will make there, then its chunks are loaded. */
	private static void prepare(MinecraftServer server, UUID id, Search search, int x, int z, int tries) {
		ServerPlayer p = server.getPlayerList().getPlayer(id);
		if (p == null || !current(id, search) || !Trials.active(p)) {
			giveUp(server, id, search);
			return;
		}
		ServerLevel world = server.overworld();
		ConfigTree.Section c = cfg();
		RandomSource r = world.getRandom();
		Direction facing = Direction.Plane.HORIZONTAL.getRandomDirection(r);
		Direction side = r.nextBoolean() ? facing.getClockWise() : facing.getCounterClockWise();
		double radius = c.d("courseRadius");
		Vec3 center = new Vec3(x + 0.5 + side.getStepX() * radius, 0, z + 0.5 + side.getStepZ() * radius);
		// the highest ground under the whole course (nothing is generated there yet: ask the generator)
		int top = world.getSeaLevel();
		int span = (int) (radius + 24);
		for (int i = -2; i <= 2; i++) {
			for (int j = -2; j <= 2; j++) {
				int sx = Mth.floor(center.x) + i * span / 2, sz = Mth.floor(center.z) + j * span / 2;
				top = Math.max(top, world.getChunkSource().getGenerator().getBaseHeight(sx, sz, Heightmap.Types.WORLD_SURFACE_WG, world,
						world.getChunkSource().randomState()));
			}
		}
		int y = Math.min(top + c.i("clearance") + c.i("dip"), world.getMaxY() - 12);
		BlockPos platform = new BlockPos(x, y - 1, z);
		ChunkPos ticketAt = new ChunkPos(Mth.floor(center.x) >> 4, Mth.floor(center.z) >> 4);
		int ticketRadius = (int) Math.ceil((radius + 16) / 16.0);
		search.world = world;
		search.ticketAt = ticketAt;
		search.ticketRadius = ticketRadius;
		AvatarBending.LOGGER.info("Air trial: free sky at {} {} after {} tries ({} ms), ground up to y {}; loading its chunks", x, z, tries,
				Util.getMillis() - search.began, top);
		renew(server, id, search);
		world.getChunkSource().addTicketAndLoadWithRadius(ModEntities.TRIAL_TICKET, ticketAt, ticketRadius)
				.whenComplete((done, error) -> server.execute(() -> {
					ServerPlayer now = server.getPlayerList().getPlayer(id);
					if (error != null) AvatarBending.LOGGER.warn("Air trial: loading the course's chunks failed", error);
					if (now == null || !current(id, search) || !Trials.active(now) || error != null) {
						giveUp(server, id, search);
						return;
					}
					search.over = true;
					SEARCHES.remove(id, search);
					Trials.SEARCHING.remove(id);
					AirTrial trial = new AirTrial(now, world, platform, facing, side, center, ticketAt, ticketRadius);
					if (trial.blocks.isEmpty()) {
						AvatarBending.LOGGER.warn("Air trial: the platform at {} could not be placed", platform);
						trial.end();
						Trials.airFailed(now);
						return;
					}
					AvatarBending.LOGGER.info("Air trial: course ready after {} ms", Util.getMillis() - search.began);
					trial.begin();
				}));
	}

	/** Every search stops (the server is stopping). */
	static void clear() {
		for (Search search : SEARCHES.values()) end(search);
		SEARCHES.clear();
	}

	// ================================================================== the course

	private AirTrial(ServerPlayer p, ServerLevel level, BlockPos platform, Direction facing, Direction side, Vec3 center, ChunkPos ticketAt,
			int ticketRadius) {
		this.p = p;
		this.level = level;
		this.platform = platform;
		this.side = side;
		this.ticketAt = ticketAt;
		this.ticketRadius = ticketRadius;
		ConfigTree.Section c = cfg();
		this.radius = c.d("courseRadius");
		this.start = new Vec3(platform.getX() + 0.5, platform.getY() + 1, platform.getZ() + 0.5);
		this.startYaw = facing.toYRot();
		this.center = new Vec3(center.x, start.y, center.z);
		// the platform: three across, two along the way the player looks, the player on its front middle
		for (int w = -1; w <= 1; w++) {
			for (int d = -1; d <= 0; d++) {
				BlockPos q = platform.relative(side, w).relative(facing, d);
				if (TempBlocks.place(level, q, ModBlocks.PASSAGE_STONE.defaultBlockState())) blocks.add(q);
			}
		}
		// the rings: round the loop from the platform and back to it, dipping down and climbing again
		int n = c.i("rings");
		float ringRadius = c.f("ringRadius");
		double dip = c.d("dip");
		double a0 = Math.atan2(start.z - this.center.z, start.x - this.center.x);
		// which way round: the way the player faces
		double turn = Math.signum(-Math.sin(a0) * facing.getStepX() + Math.cos(a0) * facing.getStepZ());
		if (turn == 0) turn = 1;
		List<Vec3> spots = new ArrayList<>();
		for (int i = 0; i <= n + 1; i++) {
			double t = i / (double) (n + 1);
			double a = a0 + turn * t * Math.PI * 2 * c.d("loopFraction");
			double yy = start.y - 3 - dip * Math.sin(Math.PI * t) + 3 * Math.sin(i * 1.7);
			spots.add(new Vec3(this.center.x + Math.cos(a) * radius, yy, this.center.z + Math.sin(a) * radius));
		}
		double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
		for (int i = 1; i <= n; i++) {
			Vec3 at = spots.get(i);
			Vec3 normal = spots.get(i + 1).subtract(spots.get(i - 1)).normalize();
			TrialRing ring = new TrialRing(ModEntities.TRIAL_RING, level);
			float yaw = (float) (Mth.atan2(-normal.x, normal.z) * Mth.RAD_TO_DEG);
			float pitch = (float) (Math.asin(-normal.y) * Mth.RAD_TO_DEG);
			ring.setup(ringRadius, yaw, pitch);
			ring.setPos(at.x, at.y, at.z);
			ring.setState(i == 1 ? TrialRing.NEXT : TrialRing.WAITING);
			level.addFreshEntity(ring);
			rings.add(new Ring(at, normal, ringRadius, ring));
			low = Math.min(low, at.y);
			high = Math.max(high, at.y);
		}
		this.lowest = low;
		this.highest = Math.max(high, start.y);
	}

	/** The player is put on the platform with what the trial lends; the orb floats beside it. */
	private void begin() {
		TrialGear.give(p);
		Trials.teleport(p, level, start, startYaw, 0f);
		Trials.spawnOrb(p, level, "air", start.add(side.getStepX() * 2.2, 0.6, side.getStepZ() * 2.2));
		last = null;
		launched = false;
		Trials.airStarted(p, this);
		Fx.send(level, "trials.gate", start.add(0, 1, 0), Vec3.ZERO, 1.4f, SKY);
		AvatarBending.LOGGER.info("Air trial: course for {} at {}", p.getName().getString(), platform);
	}

	@Override
	public String trial() {
		return "air";
	}

	private boolean onPlatform(Vec3 feet) {
		double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
		for (BlockPos b : blocks) {
			minX = Math.min(minX, b.getX());
			minZ = Math.min(minZ, b.getZ());
			maxX = Math.max(maxX, b.getX() + 1);
			maxZ = Math.max(maxZ, b.getZ() + 1);
		}
		return feet.x > minX - 0.4 && feet.x < maxX + 0.4 && feet.z > minZ - 0.4 && feet.z < maxZ + 0.4 && feet.y > start.y - 0.2
				&& feet.y < start.y + 2.5;
	}

	@Override
	public void tick() {
		if (p.level() != level) {
			reset("away");
			return;
		}
		if (++ticketAge >= 40) {
			ticketAge = 0;
			level.getChunkSource().addTicketWithRadius(ModEntities.TRIAL_TICKET, ticketAt, ticketRadius);
		}
		Vec3 feet = p.position();
		Vec3 now = feet.add(0, p.getBbHeight() * 0.5, 0);
		if (!launched && !onPlatform(feet)) launched = true;
		if (launched && (p.onGround() || p.horizontalCollision || p.isInWater() || p.isInLava()
				|| !level.noCollision(p, p.getBoundingBox().inflate(0.06)))) {
			reset("touched");
			return;
		}
		double away = Math.sqrt((now.x - center.x) * (now.x - center.x) + (now.z - center.z) * (now.z - center.z));
		double leash = cfg().d("leash");
		if (away > radius + leash || now.y < lowest - leash || now.y > highest + leash * 1.5) {
			reset("away");
			return;
		}
		if (last != null) {
			for (int k = next; k < rings.size(); k++) {
				Ring r = rings.get(k);
				int through = crossing(last, now, r);
				if (through == 0) continue;
				if (k == next && through == 1) {
					pass(k);
					if (next >= rings.size()) {
						Trials.passTrial(p, "air");
						return;
					}
					break;
				}
				// past a ring without going through it, or through one out of turn
				if (through == 1 || k == next) {
					reset("missed");
					return;
				}
			}
		}
		last = now;
	}

	/** 0: the move did not cross the ring's plane near it; 1: it went through the ring; 2: it went past just outside. */
	private static int crossing(Vec3 from, Vec3 to, Ring r) {
		double a = from.subtract(r.pos).dot(r.normal), b = to.subtract(r.pos).dot(r.normal);
		if ((a > 0) == (b > 0) || a == b) return 0;
		double t = a / (a - b);
		Vec3 hit = from.add(to.subtract(from).scale(t));
		double off = hit.distanceTo(r.pos);
		if (off <= r.radius + 0.45) return 1;
		return off <= r.radius * 3 ? 2 : 0;
	}

	private void pass(int k) {
		Ring r = rings.get(k);
		r.entity.setState(TrialRing.PASSED);
		next = k + 1;
		if (next < rings.size()) rings.get(next).entity.setState(TrialRing.NEXT);
		Fx.send(level, "trials.ring", r.pos, r.normal, r.radius, SKY);
		BendingSounds.play(level, r.pos, "trials.ring_pass", 1f);
		p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.air.ring", next, rings.size()));
	}

	/** Back onto the platform, every ring to fly again, fresh rockets. */
	private void reset(String why) {
		Fx.send(level, "trials.reset", p.position().add(0, 1, 0), Vec3.ZERO, 1f, SKY);
		BendingSounds.play(level, p.position(), "trials.reset", 1f);
		next = 0;
		for (int k = 0; k < rings.size(); k++) rings.get(k).entity.setState(k == 0 ? TrialRing.NEXT : TrialRing.WAITING);
		TrialGear.give(p);
		Trials.teleport(p, level, start, startYaw, 0f);
		launched = false;
		last = null;
		p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.air." + why));
	}

	@Override
	public void end() {
		for (Ring r : rings) {
			if (!r.entity.isRemoved()) r.entity.discard();
		}
		for (BlockPos b : blocks) TempBlocks.remove(level, b, false);
		blocks.clear();
		level.getChunkSource().removeTicketWithRadius(ModEntities.TRIAL_TICKET, ticketAt, ticketRadius);
	}
}
