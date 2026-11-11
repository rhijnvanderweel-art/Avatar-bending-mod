package com.avatarbending.world;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Craters for the Avatar State's giant impacts (decisions 109, 115). The ground goes at once: the whole bowl is carved
 * within a few ticks ({@code world.craters.blocksPerTick}, far above the normal block budget), not dug out over
 * seconds. The shape is meant to look like a real impact rather than a perfect bowl: the rim wanders in and out, the
 * floor is rough, the walls are lined with rubble (scorched stone and magma for fire), a ring of thrown-out earth
 * piles up round the edge, and chunks of the ground fly out as falling blocks that land around it. The biggest impacts
 * also split the ground: fissures run out from the rim, narrowing and getting shallower as they go
 * ({@code fissureLength}, {@code fissureWidth}, {@code fissureDepth}, as shares of the radius). It obeys mobGriefing,
 * bending-proof blocks and {@code maxHardness} like every other bending block change. Decision 125 adds the blast
 * wave that rolls on beyond the crater ({@link #blastWave}).
 */
public final class Craters {
	private static final BlockState[] RUBBLE = {Blocks.COARSE_DIRT.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(),
			Blocks.COBBLESTONE.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.DIRT.defaultBlockState()};
	private static final BlockState[] SCORCHED = {Blocks.BLACKSTONE.defaultBlockState(), Blocks.BASALT.defaultBlockState(),
			Blocks.MAGMA_BLOCK.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState()};

	/** The ground a blast wave leaves behind (decision 125). */
	private static final BlockState[] BURNT = {Blocks.COARSE_DIRT.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(),
			Blocks.BASALT.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState(), Blocks.TUFF.defaultBlockState(),
			Blocks.COBBLED_DEEPSLATE.defaultBlockState()};

	private Craters() {
	}

	/** One block change of a crater, applied in order (middle first). */
	private record Change(BlockPos pos, BlockState state, int flags) {
	}

	/**
	 * Blasts a crater centred on {@code center}: about {@code radius} wide, {@code depth} times as deep (0.5 = half as
	 * deep as wide), with a little room cleared above it. Blocks harder than {@code maxHardness} stay; {@code fire}
	 * scorches the walls and sets the rim burning.
	 */
	public static void blast(ServerLevel level, BlockPos center, double radius, double depth, float maxHardness, boolean fire) {
		blast(level, center, radius, depth, maxHardness, fire, 0);
	}

	/** Like {@link #blast(ServerLevel, BlockPos, double, double, float, boolean)}, with {@code fissures} cracks running out. */
	public static void blast(ServerLevel level, BlockPos center, double radius, double depth, float maxHardness, boolean fire, int fissures) {
		if (!BlockJobs.griefing(level) || radius <= 0) return;
		ConfigTree.Section c = BendingConfig.get().section("world.craters");
		RandomSource rnd = RandomSource.create(center.asLong() ^ level.getGameTime());
		// the rim wanders in and out: three waves of different lengths round the circle
		double[] phase = {rnd.nextDouble() * Math.PI * 2, rnd.nextDouble() * Math.PI * 2, rnd.nextDouble() * Math.PI * 2};
		double[] amp = {c.d("rimWobble"), c.d("rimWobble") * 0.6, c.d("rimWobble") * 0.35};
		int[] waves = {3, 5, 9};
		double rimWidth = c.d("ejectaWidth");
		int reach = (int) Math.ceil(radius * (1 + amp[0] + amp[1] + amp[2]) * (1 + rimWidth));
		int down = (int) Math.ceil(radius * depth);
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState[] lining = fire ? SCORCHED : RUBBLE;
		List<Change> carve = new ArrayList<>();
		List<Change> after = new ArrayList<>();
		List<BlockPos> flung = new ArrayList<>();
		double flingChance = c.d("debrisPerArea") / Math.max(1, radius);
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				double a = Math.atan2(dz, dx);
				double edge = radius;
				for (int k = 0; k < 3; k++) edge += radius * amp[k] * Math.sin(waves[k] * a + phase[k]);
				double f = dist / edge;
				if (f <= 1) {
					double rough = (hash(center.getX() + dx, center.getZ() + dz) - 0.5) * 2 * c.d("floorRoughness");
					int floor = (int) Math.round(-down * Math.pow(1 - f * f, 0.6) + rough * (1 - f * 0.5));
					int top = (int) Math.round(Math.max(2, radius * 0.35) * (1 - f)) + 2;
					boolean outer = f > 0.82;
					for (int dy = top; dy >= floor; dy--) {
						BlockPos p = center.offset(dx, dy, dz);
						BlockState s = level.getBlockState(p);
						if (s.isAir() || !BlockJobs.breakable(level, p, s, maxHardness)) continue;
						// the surface near the middle is thrown out as debris; the rest just goes
						if (dy >= top - 3 && rnd.nextDouble() < flingChance) flung.add(p);
						// walls and floor tell their neighbours (water flows in); the inside goes quietly
						carve.add(new Change(p, air, outer || dy == floor ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS));
					}
					BlockPos below = center.offset(dx, floor - 1, dz);
					BlockState bs = level.getBlockState(below);
					if (!bs.isAir() && bs.isSolid() && BlockJobs.breakable(level, below, bs, maxHardness) && rnd.nextDouble() < c.d("liningChance")) {
						after.add(new Change(below, lining[rnd.nextInt(lining.length)], Block.UPDATE_CLIENTS));
					}
				} else if (f <= 1 + rimWidth) {
					// the ring of thrown-out earth, highest right at the edge
					double t = 1 - (f - 1) / rimWidth;
					int h = (int) Math.round(c.d("ejectaHeight") * (radius / 10.0) * t * t * (0.6 + 0.4 * rnd.nextDouble()));
					if (h <= 0) continue;
					int x = center.getX() + dx, z = center.getZ() + dz;
					int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
					if (Math.abs(y - center.getY()) > radius) continue;
					for (int k = 0; k < h; k++) {
						BlockPos p = new BlockPos(x, y + k, z);
						if (!level.getBlockState(p).isAir()) break;
						after.add(new Change(p, (fire && rnd.nextFloat() < 0.4f ? SCORCHED : RUBBLE)[rnd.nextInt(RUBBLE.length)], Block.UPDATE_CLIENTS));
					}
				}
			}
		}
		fissures(level, center, radius, fissures, maxHardness, rnd, c, carve, after, lining);
		carve.sort((x, y) -> Double.compare(x.pos.distSqr(center), y.pos.distSqr(center)));
		fling(level, center, flung, c);
		apply(level, carve, after, 0, c.i("blocksPerTick"), fire ? rimFires(center, radius, rnd) : List.of());
	}

	/** Cracks splitting the ground outwards from the rim, each wandering a little, narrowing and shallowing to nothing. */
	private static void fissures(ServerLevel level, BlockPos center, double radius, int count, float maxHardness, RandomSource rnd,
			ConfigTree.Section c, List<Change> carve, List<Change> after, BlockState[] lining) {
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int k = 0; k < count; k++) {
			double a = (k + rnd.nextDouble() * 0.7) * Math.PI * 2 / count;
			double start = radius * 0.85;
			double length = radius * c.d("fissureLength") * (0.6 + rnd.nextDouble() * 0.8);
			double width = Math.max(1.5, radius * c.d("fissureWidth"));
			double deepest = Math.max(2, radius * c.d("fissureDepth"));
			for (double t = 0; t < length; t += 0.8) {
				double f = t / length;
				a += (rnd.nextDouble() - 0.5) * 0.06;
				double half = width * (1 - f * 0.85) * 0.5;
				int down = (int) Math.round(deepest * (1 - f));
				int cx = center.getX() + (int) Math.round(Math.cos(a) * (start + t));
				int cz = center.getZ() + (int) Math.round(Math.sin(a) * (start + t));
				int r = (int) Math.ceil(half);
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						if (dx * dx + dz * dz > half * half + 0.25) continue;
						int x = cx + dx, z = cz + dz;
						int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
						if (Math.abs(top - center.getY()) > radius) continue;
						for (int dy = 0; dy <= down; dy++) {
							BlockPos p = new BlockPos(x, top - dy, z);
							BlockState s = level.getBlockState(p);
							if (s.isAir() || !BlockJobs.breakable(level, p, s, maxHardness)) continue;
							carve.add(new Change(p, air, dy == down ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS));
						}
						BlockPos floor = new BlockPos(x, top - down - 1, z);
						BlockState fs = level.getBlockState(floor);
						if (!fs.isAir() && BlockJobs.breakable(level, floor, fs, maxHardness) && rnd.nextFloat() < 0.5f) {
							after.add(new Change(floor, lining[rnd.nextInt(lining.length)], Block.UPDATE_CLIENTS));
						}
					}
				}
			}
		}
	}

	/** Chunks of the crater's surface fly out and land round it as blocks. */
	private static void fling(ServerLevel level, BlockPos center, List<BlockPos> picks, ConfigTree.Section c) {
		int max = c.i("maxDebris");
		RandomSource rnd = level.getRandom();
		for (int i = 0; i < picks.size() && i < max; i++) {
			BlockPos p = picks.get(i);
			BlockState s = level.getBlockState(p);
			if (s.isAir()) continue;
			FallingBlockEntity block = FallingBlockEntity.fall(level, p, s);
			block.dropItem = false;
			Vec3 out = Vec3.atCenterOf(p).subtract(Vec3.atCenterOf(center));
			Vec3 flat = new Vec3(out.x, 0, out.z);
			flat = flat.lengthSqr() < 1e-4 ? new Vec3(rnd.nextDouble() - 0.5, 0, rnd.nextDouble() - 0.5).normalize() : flat.normalize();
			double speed = c.d("debrisSpeed") * (0.6 + rnd.nextDouble() * 0.8);
			block.setDeltaMovement(flat.x * speed, c.d("debrisLift") * (0.7 + rnd.nextDouble() * 0.6), flat.z * speed);
		}
	}

	/** Air spots on the rim where fire will burn (a fire crater). */
	private static List<BlockPos> rimFires(BlockPos center, double radius, RandomSource rnd) {
		List<BlockPos> out = new ArrayList<>();
		int fires = Math.max(6, (int) (radius * 4));
		for (int k = 0; k < fires; k++) {
			double a = rnd.nextDouble() * Math.PI * 2;
			double d = radius * (0.5 + rnd.nextDouble() * 0.8);
			out.add(center.offset((int) Math.round(Math.cos(a) * d), 0, (int) Math.round(Math.sin(a) * d)));
		}
		return out;
	}

	/** Applies the changes {@code perTick} at a time, the rest on the next ticks; then the lining, rim and fires. */
	private static void apply(ServerLevel level, List<Change> carve, List<Change> after, int from, int perTick, List<BlockPos> fires) {
		int end = Math.min(carve.size(), from + Math.max(1000, perTick));
		for (int i = from; i < end; i++) {
			Change ch = carve.get(i);
			if (level.isLoaded(ch.pos)) level.setBlock(ch.pos, ch.state, ch.flags);
		}
		if (end < carve.size()) {
			Scheduler.later(1, () -> apply(level, carve, after, end, perTick, fires));
			return;
		}
		for (Change ch : after) {
			if (level.isLoaded(ch.pos)) level.setBlock(ch.pos, ch.state, ch.flags);
		}
		for (BlockPos rim : fires) {
			for (int dy = 6; dy >= -64; dy--) {
				BlockPos p = rim.above(dy);
				if (!level.isLoaded(p)) break;
				if (level.getBlockState(p).isAir() && !level.getBlockState(p.below()).isAir()) {
					if (BaseFireBlock.canBePlacedAt(level, p, Direction.UP)) level.setBlock(p, BaseFireBlock.getState(level, p), Block.UPDATE_ALL_IMMEDIATE);
					break;
				}
			}
		}
	}

	/**
	 * The blast wave of a giant impact (decision 125: Phoenix Dive's explosion wrecks far more than its crater). A ring
	 * of destruction races outwards from {@code from} blocks to {@code to} blocks over {@code ticks}, and what it does
	 * to a column fades with the distance:
	 * <ul>
	 * <li>plants, leaves and whole trees go (anything fragile, however far down the column it stands);</li>
	 * <li>whatever stands up into the blast is torn away from the side the blast comes from: a block goes if the
	 * block next to it towards the centre is open, up to {@code strip} blocks down a column next to the crater and
	 * fewer further out, and only blocks no harder than {@code nearHardness} at the crater falling to
	 * {@code farHardness} at the edge. Because the ring moves outwards, a wall is eaten from its near face through to
	 * its far face and a slope facing the blast is scoured, while flat ground and the lee of a hill stay;</li>
	 * <li>the ground left is scorched in patches (burnt earth, blackstone, basalt, a little magma) and set alight
	 * here and there ({@code fireChance}).</li>
	 * </ul>
	 * It obeys mobGriefing, bending-proof blocks and protected containers like every other bending block change, and
	 * only touches loaded chunks.
	 */
	public static void blastWave(ServerLevel level, BlockPos center, double from, double to, int ticks, int strip, float nearHardness,
			float farHardness, double fireChance) {
		if (!BlockJobs.griefing(level) || to <= from || ticks <= 0) return;
		int reach = (int) Math.ceil(to);
		List<long[]> columns = new ArrayList<>();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d >= from && d <= to) columns.add(new long[] {dx, dz, Math.round(d * 1000)});
			}
		}
		columns.sort((a, b) -> Long.compare(a[2], b[2]));
		wave(level, center, columns, 0, 1, from, to, ticks, strip, nearHardness, farHardness, fireChance, RandomSource.create(center.asLong() ^ 0x5DEECE66DL));
	}

	/** One tick of the blast wave: the columns the ring has reached by now; the rest on the next ticks. */
	private static void wave(ServerLevel level, BlockPos center, List<long[]> columns, int next, int tick, double from, double to, int ticks,
			int strip, float nearHardness, float farHardness, double fireChance, RandomSource rnd) {
		double front = from + (to - from) * tick / ticks;
		BlockState air = Blocks.AIR.defaultBlockState();
		int i = next;
		for (; i < columns.size() && columns.get(i)[2] <= front * 1000; i++) {
			long[] col = columns.get(i);
			int dx = (int) col[0], dz = (int) col[1];
			double dist = col[2] / 1000.0;
			double f = (dist - from) / (to - from);
			int x = center.getX() + dx, z = center.getZ() + dz;
			if (!level.isLoaded(new BlockPos(x, center.getY(), z))) continue;
			int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
			if (Math.abs(top - center.getY()) > to) continue;
			float hard = (float) (nearHardness + (farHardness - nearHardness) * Math.pow(f, 0.6));
			int maxStrip = (int) Math.round(strip * (1 - f) * (1 - f));
			// the block next door on the side the blast comes from
			int ix = (int) Math.round(-dx / dist), iz = (int) Math.round(-dz / dist);
			int torn = 0;
			int ground = Integer.MIN_VALUE;
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			for (int y = top; y >= top - 40 && y > level.getMinY(); y--) {
				p.set(x, y, z);
				BlockState s = level.getBlockState(p);
				if (s.isAir()) continue;
				boolean fragile = !s.isSolid() || s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS)
						|| s.getDestroySpeed(level, p) <= 0.3f && !s.liquid();
				if (fragile && !s.liquid()) {
					if (BlockJobs.breakable(level, p, s, Math.max(hard, 2.5f))) level.setBlock(p, air, Block.UPDATE_CLIENTS);
					continue;
				}
				BlockState inward = level.getBlockState(p.offset(ix, 0, iz));
				boolean open = inward.isAir() || !inward.isSolid() && !inward.liquid();
				if (!s.liquid() && open && torn < maxStrip && BlockJobs.breakable(level, p, s, hard)) {
					level.setBlock(p, air, Block.UPDATE_CLIENTS);
					torn++;
					continue;
				}
				ground = y;
				break;
			}
			if (ground == Integer.MIN_VALUE) continue;
			p.set(x, ground, z);
			BlockState g = level.getBlockState(p);
			if (!g.liquid() && g.isSolid() && rnd.nextDouble() < 0.55 * (1 - f) && BlockJobs.breakable(level, p, g, Math.min(hard, 3f))) {
				// mostly burnt earth and dark rock; a little magma, only near the crater
				BlockState burnt = f < 0.5 && rnd.nextDouble() < 0.12 * (1 - f) ? Blocks.MAGMA_BLOCK.defaultBlockState() : BURNT[rnd.nextInt(BURNT.length)];
				level.setBlock(p, burnt, Block.UPDATE_CLIENTS);
			}
			if (rnd.nextDouble() < fireChance * (1.3 - f)) {
				BlockPos above = p.above();
				if (level.getBlockState(above).isAir() && BaseFireBlock.canBePlacedAt(level, above, Direction.UP)) {
					level.setBlock(above, BaseFireBlock.getState(level, above), Block.UPDATE_ALL);
				}
			}
		}
		if (i >= columns.size() || tick >= ticks) return;
		int from2 = i;
		Scheduler.later(1, () -> wave(level, center, columns, from2, tick + 1, from, to, ticks, strip, nearHardness, farHardness, fireChance, rnd));
	}

	/** Repeatable 0..1 noise per column, so the floor's bumps do not flicker between neighbours. */
	private static double hash(int x, int z) {
		long h = x * 3129871L ^ z * 116129781L;
		h = h * h * 42317861L + h * 11L;
		return ((h >> 16) & 0xFFFF) / 65535.0;
	}
}
