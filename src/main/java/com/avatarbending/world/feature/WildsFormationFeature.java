package com.avatarbending.world.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.block.PrismCrystalBlock;

/**
 * The rock and crystal formations of the spirit wilds' new lands (decision 130), grown by code like the trees
 * ({@link SpiritTreeFeature}):
 * <ul>
 * <li>{@code prism} (the Prism Garden): a cluster of three to seven leaning crystal spires, each one hue of
 * {@code main} (prism crystal), the tallest in the middle, small shards and crystal blooms ({@code accent}) round its
 * foot;</li>
 * <li>{@code karst} (the Ink-Wash Vale): a tall narrow tower of ink stone ({@code main}) like the mountains of an ink
 * painting, leaning and swelling as it rises, ledges of paper turf ({@code accent}) on it, a crooked pine of ink wood
 * ({@code detail}) and needles ({@code extra}) on top;</li>
 * <li>{@code arch} (the Still Mirror): a lone arch of pearl stone ({@code main}) over the shallow water, its legs down
 * to the floor, a lantern hanging under its crown;</li>
 * <li>{@code isle} (the Drifting Isles): dresses the floating islands round the spot: vines ({@code main}) hanging
 * from their undersides and now and then a spring at an island's edge that pours off it as a waterfall.</li>
 * </ul>
 * Nothing is written further than one chunk from the chunk being decorated.
 */
public record WildsFormationFeature(String style, BlockState main, BlockState accent, BlockState extra, BlockState detail, int minSize,
		int maxSize) implements Feature {
	public static final MapCodec<WildsFormationFeature> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.STRING.fieldOf("style").forGetter(WildsFormationFeature::style),
			BlockState.CODEC.fieldOf("main").forGetter(WildsFormationFeature::main),
			BlockState.CODEC.fieldOf("accent").forGetter(WildsFormationFeature::accent),
			BlockState.CODEC.fieldOf("extra").forGetter(WildsFormationFeature::extra),
			BlockState.CODEC.fieldOf("detail").forGetter(WildsFormationFeature::detail),
			Codec.INT.fieldOf("min_size").forGetter(WildsFormationFeature::minSize),
			Codec.INT.fieldOf("max_size").forGetter(WildsFormationFeature::maxSize)
	).apply(i, WildsFormationFeature::new));

	private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, AvatarBending.id("natural_ground"));

	@Override
	public MapCodec<WildsFormationFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		Writer w = new Writer(level, random, origin.getX() >> 4, origin.getZ() >> 4);
		if ("isle".equals(style)) return isle(w, origin);
		BlockPos base = origin;
		while (base.getY() > level.getMinY() + 4 && (level.isEmptyBlock(base.below()) || level.getBlockState(base.below()).canBeReplaced())) {
			base = base.below();
		}
		if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) return false;
		// only on the wilds' own ground, never on a structure's roof
		if (!level.getBlockState(base.below()).is(GROUND)) return false;
		switch (style) {
			case "prism" -> prism(w, base);
			case "karst" -> karst(w, base);
			case "arch" -> arch(w, base);
			default -> {
				return false;
			}
		}
		return true;
	}

	/** Writes blocks inside the region the game lets a feature write to. */
	private static final class Writer {
		final WorldGenLevel level;
		final RandomSource random;
		final int chunkX, chunkZ;
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		Writer(WorldGenLevel level, RandomSource random, int chunkX, int chunkZ) {
			this.level = level;
			this.random = random;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
		}

		boolean writable(int x, int y, int z) {
			return Math.abs((x >> 4) - chunkX) <= 1 && Math.abs((z >> 4) - chunkZ) <= 1 && y > level.getMinY() && y < level.getMaxY();
		}

		/** Into air, plants, water and the wilds' soft ground (a formation stands in the land, not on it). */
		boolean put(int x, int y, int z, BlockState state, boolean intoGround) {
			if (!writable(x, y, z)) return false;
			BlockState here = level.getBlockState(pos.set(x, y, z));
			boolean soft = here.isAir() || here.canBeReplaced() || here.is(Blocks.WATER) || (intoGround && here.is(GROUND));
			if (!soft) return false;
			level.setBlock(pos, state, 2);
			return true;
		}

		BlockState get(int x, int y, int z) {
			return writable(x, y, z) ? level.getBlockState(pos.set(x, y, z)) : Blocks.STONE.defaultBlockState();
		}

		boolean air(int x, int y, int z) {
			return writable(x, y, z) && level.isEmptyBlock(pos.set(x, y, z));
		}

		/** A ball of {@code state} round (cx, cy, cz). */
		void ball(double cx, double cy, double cz, double r, BlockState state, boolean intoGround) {
			int n = (int) Math.ceil(r);
			for (int a = -n; a <= n; a++) {
				for (int b = -n; b <= n; b++) {
					for (int e = -n; e <= n; e++) {
						if (a * a + b * b + e * e > r * r + 0.25) continue;
						put((int) Math.floor(cx) + a, (int) Math.floor(cy) + e, (int) Math.floor(cz) + b, state, intoGround);
					}
				}
			}
		}

		/** A round slice of {@code state}, radius r, at height y. */
		void disc(double cx, int y, double cz, double r, BlockState state, boolean intoGround) {
			int n = (int) Math.ceil(r);
			for (int a = -n; a <= n; a++) {
				for (int b = -n; b <= n; b++) {
					double ex = a + 0.5 - (cx - Math.floor(cx)), ez = b + 0.5 - (cz - Math.floor(cz));
					if (ex * ex + ez * ez <= r * r) put((int) Math.floor(cx) + a, y, (int) Math.floor(cz) + b, state, intoGround);
				}
			}
		}
	}

	private int size(RandomSource r) {
		return minSize + r.nextInt(Math.max(1, maxSize - minSize + 1));
	}

	private BlockState hue(BlockState s, int hue) {
		return s.hasProperty(PrismCrystalBlock.HUE) ? s.setValue(PrismCrystalBlock.HUE, hue) : s;
	}

	/** The Prism Garden's crystal cluster. */
	private void prism(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int spires = 3 + r.nextInt(5);
		double phase = r.nextDouble() * Math.PI * 2;
		for (int k = 0; k < spires; k++) {
			boolean first = k == 0;
			int len = first ? size(r) : Math.max(3, (int) (size(r) * (0.4 + 0.4 * r.nextDouble())));
			double a = phase + k * 2.399 + r.nextDouble() * 0.5;  // the golden angle spreads them round
			double tilt = first ? r.nextDouble() * 0.15 : 0.25 + r.nextDouble() * 0.45;
			Vec3 dir = new Vec3(Math.cos(a) * Math.sin(tilt), Math.cos(tilt), Math.sin(a) * Math.sin(tilt));
			double off = first ? 0 : 1.0 + r.nextDouble() * 1.8;
			Vec3 start = new Vec3(base.getX() + 0.5 + Math.cos(a) * off, base.getY() - 1, base.getZ() + 0.5 + Math.sin(a) * off);
			BlockState crystal = hue(main, r.nextInt(5));
			double r0 = 0.9 + len / 11.0, r1 = 0.35;
			int steps = len * 2;
			for (int i = 0; i <= steps; i++) {
				double s = i / (double) steps;
				Vec3 p = start.add(dir.scale(len * s));
				w.ball(p.x, p.y, p.z, r0 + (r1 - r0) * s, crystal, true);
			}
		}
		// shards and blooms round the foot
		for (int k = 0; k < 10; k++) {
			int x = base.getX() + r.nextInt(9) - 4, z = base.getZ() + r.nextInt(9) - 4;
			int y = base.getY();
			for (int dy = 2; dy >= -2; dy--) {
				if (w.air(x, y + dy, z) && !w.air(x, y + dy - 1, z) && w.get(x, y + dy - 1, z).isFaceSturdy(w.level, w.pos, Direction.UP)) {
					w.put(x, y + dy, z, k % 3 == 0 ? hue(main, r.nextInt(5)) : accent, false);
					break;
				}
			}
		}
	}

	/** The Ink-Wash Vale's tower of ink stone, a pine on its head. */
	private void karst(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int h = size(r);
		double R = 2.2 + r.nextDouble() * 1.8;
		double lean = r.nextDouble() * Math.PI * 2, leanBy = 1.0 + r.nextDouble() * 3.0;
		double phase = r.nextDouble() * 6.28;
		double cx = base.getX() + 0.5, cz = base.getZ() + 0.5;
		double topX = cx, topZ = cz;
		for (int y = -4; y <= h; y++) {
			double t = Math.max(0, y) / (double) h;
			double ox = Math.cos(lean) * leanBy * t * t, oz = Math.sin(lean) * leanBy * t * t;
			double rad = R * (1 - 0.3 * t) + 0.6 * Math.sin(y * 0.45 + phase) + (y < 2 ? (2 - y) * 0.6 : 0);
			w.disc(cx + ox, base.getY() + y, cz + oz, Math.max(1.2, rad), main, true);
			// now and then a ledge with a lip of paper turf on it
			if (y > 4 && y < h - 3 && r.nextInt(7) == 0) {
				double a = r.nextDouble() * Math.PI * 2;
				double lx = cx + ox + Math.cos(a) * (rad + 0.8), lz = cz + oz + Math.sin(a) * (rad + 0.8);
				w.disc(lx, base.getY() + y, lz, 1.4, main, false);
				w.disc(lx, base.getY() + y + 1, lz, 1.1, accent, false);
			}
			topX = cx + ox;
			topZ = cz + oz;
		}
		int top = base.getY() + h;
		w.disc(topX, top + 1, topZ, Math.max(1.2, R * 0.7 - 0.2), accent, false);
		if (r.nextInt(3) > 0) pine(w, (int) Math.floor(topX), top + 2, (int) Math.floor(topZ));
	}

	/** A small crooked pine of ink wood with flat sprays of needles, as an ink painting draws one. */
	private void pine(Writer w, int x, int y, int z) {
		RandomSource r = w.random;
		int h = 3 + r.nextInt(3);
		double lean = r.nextDouble() * Math.PI * 2;
		int px = x, pz = z;
		BlockState log = detail.hasProperty(RotatedPillarBlock.AXIS) ? detail.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y) : detail;
		for (int k = 0; k < h; k++) {
			if (k > 0 && r.nextInt(3) == 0) {
				px += (int) Math.round(Math.cos(lean));
				pz += (int) Math.round(Math.sin(lean));
			}
			w.put(px, y + k, pz, log, false);
		}
		for (int k = 0; k < 3; k++) {
			double a = lean + Math.PI + (k - 1) * 1.2 + r.nextDouble() * 0.5;
			int by = y + h - 1 - k;
			double ex = px + 0.5 + Math.cos(a) * (1.5 + k), ez = pz + 0.5 + Math.sin(a) * (1.5 + k);
			w.disc(ex, by, ez, 1.6 + k * 0.4, extra, false);
		}
		w.disc(px + 0.5, y + h, pz + 0.5, 1.4, extra, false);
	}

	/** The Still Mirror's lone arch of pearl stone. */
	private void arch(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int span = size(r);
		double half = span / 2.0, height = span * (0.7 + r.nextDouble() * 0.3);
		double a = r.nextDouble() * Math.PI;
		double dx = Math.cos(a), dz = Math.sin(a);
		double cx = base.getX() + 0.5, cz = base.getZ() + 0.5;
		int y0 = base.getY() - 1;
		int steps = span * 4;
		for (int i = 0; i <= steps; i++) {
			double t = Math.PI * i / steps;
			double along = -Math.cos(t) * half;
			double up = Math.sin(t) * height;
			w.ball(cx + dx * along, y0 + up, cz + dz * along, 1.15, main, true);
		}
		// the legs down to the floor, under the water if need be
		for (int side = -1; side <= 1; side += 2) {
			double lx = cx + dx * half * side, lz = cz + dz * half * side;
			for (int y = y0; y > y0 - 12; y--) {
				BlockState below = w.get((int) Math.floor(lx), y, (int) Math.floor(lz));
				if (!below.isAir() && below.getFluidState().isEmpty() && !below.canBeReplaced()) break;
				w.disc(lx, y, lz, 1.3, main, true);
			}
		}
		// a lantern hangs under the crown
		int ax = (int) Math.floor(cx), az = (int) Math.floor(cz);
		int crown = (int) Math.floor(y0 + height - 1.2);
		if (w.air(ax, crown, az)) {
			BlockState lantern = accent.hasProperty(LanternBlock.HANGING) ? accent.setValue(LanternBlock.HANGING, true) : accent;
			w.put(ax, crown, az, lantern, false);
		}
	}

	/** Vines under the floating islands near the spot, and a waterfall off an island's edge now and then. */
	private boolean isle(Writer w, BlockPos origin) {
		RandomSource r = w.random;
		boolean any = false;
		int high = Math.min(w.level.getMaxY() - 1, -240), low = Math.max(w.level.getMinY() + 1, -330);
		for (int k = 0; k < 10; k++) {
			int x = (origin.getX() & ~15) + r.nextInt(16), z = (origin.getZ() & ~15) + r.nextInt(16);
			// down through the air to an island's top, through the island to its underside
			int y = high;
			while (y > low && w.air(x, y, z)) y--;
			if (y <= low) continue;
			int topY = y;
			while (y > low && !w.air(x, y, z)) y--;
			if (y <= low || topY - y < 2) continue;
			int under = y;  // the first open block under the island
			int len = 2 + r.nextInt(7);
			for (int i = 0; i < len && w.air(x, under - i, z); i++) w.put(x, under - i, z, main, false);
			any = true;
			// a spring at the island's edge pours over it
			if (k == 0 && r.nextInt(3) == 0) {
				for (Direction d : Direction.Plane.HORIZONTAL) {
					int ex = x + d.getStepX(), ez = z + d.getStepZ();
					if (w.air(ex, topY, ez) && w.air(ex, topY - 1, ez) && w.writable(x, topY, z)) {
						w.level.setBlock(w.pos.set(x, topY, z), Blocks.WATER.defaultBlockState(), 2);
						w.level.scheduleTick(w.pos.immutable(), Fluids.WATER, 0);
						break;
					}
				}
			}
		}
		return any;
	}
}
