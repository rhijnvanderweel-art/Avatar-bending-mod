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
import com.avatarbending.spirit.wilds.WildsBlocks;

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
 * Decision 131 (the owner found the lands too plain, the Prism Garden most of all) adds:
 * <ul>
 * <li>{@code crystal_tree}: a tree of crystal, its trunk and boughs one hue of {@code main}, crowns of other hues
 * ({@code accent}), blooms ({@code extra}) at its foot;</li>
 * <li>{@code geode}: a broken crystal geode in the ground, a crater with a shell of {@code main}, lined with crystal
 * ({@code accent}), crystals growing from its floor and blooms ({@code extra}) between them;</li>
 * <li>{@code shards}: a field of small crystals ({@code main}) with blooms ({@code accent}) between them;</li>
 * <li>{@code obelisk}: a standing stone of {@code main} banded with {@code detail}, a light ({@code accent}) on top,
 * plants ({@code extra}) at its foot;</li>
 * <li>{@code ring}: a ring of standing stones ({@code main}, some topped with {@code detail}) round a glowing stone
 * ({@code accent}) set in the ground, plants ({@code extra}) round it;</li>
 * <li>{@code pool}: a little spring on flat ground, its bed of {@code main}, a light ({@code extra}) in its middle, its
 * rim of {@code detail} (or the ground), lotuses or lilies ({@code accent}) on it and round it;</li>
 * <li>{@code lantern}: a stone lantern: a footing of {@code main}, a post of {@code detail}, a light ({@code accent})
 * under a roof of {@code extra};</li>
 * <li>{@code fallen_log}: a fallen trunk ({@code main}) along the ground, things ({@code accent}) growing on it and
 * plants ({@code extra}) round it;</li>
 * <li>{@code hoodoo}: a banded pillar of wind-worn rock ({@code main}, bands of {@code accent} and {@code extra})
 * under a wider cap rock ({@code detail});</li>
 * <li>{@code ribs}: the bones of something enormous half sunk in the ground, a spine of {@code main} and its ribs
 * arching up from it;</li>
 * <li>{@code gate}: a shrine gate, two posts and a beam of {@code main}, a top beam of {@code accent} curving up at its
 * ends, a plaque ({@code detail}) between the beams;</li>
 * <li>{@code dead_tree}: a bare, twisted dead tree of {@code main}, plants ({@code extra}) at its foot;</li>
 * <li>{@code cairn}: a pile of stones ({@code main}) with a light ({@code accent}) on top;</li>
 * <li>{@code pillars}: one to three lone columns of {@code main} standing up from the floor (under water too), a
 * capital of {@code accent} on the whole ones.</li>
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
			// decision 131
			case "crystal_tree" -> crystalTree(w, base);
			case "geode" -> geode(w, base);
			case "shards" -> shards(w, base);
			case "obelisk" -> obelisk(w, base);
			case "ring" -> ring(w, base);
			case "pool" -> {
				return pool(w, base);
			}
			case "lantern" -> stoneLantern(w, base);
			case "fallen_log" -> fallenLog(w, base);
			case "hoodoo" -> hoodoo(w, base);
			case "ribs" -> ribs(w, base);
			case "gate" -> gate(w, base);
			case "dead_tree" -> deadTree(w, base);
			case "cairn" -> cairn(w, base);
			case "pillars" -> pillars(w, base);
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

		/**
		 * Digs or fills (a pool, a geode): sets a block over air, plants, water and the wilds' own ground, never over
		 * anything else (a structure next to it stays whole).
		 */
		boolean force(int x, int y, int z, BlockState state) {
			if (!writable(x, y, z)) return false;
			BlockState here = level.getBlockState(pos.set(x, y, z));
			if (!(here.isAir() || here.canBeReplaced() || !here.getFluidState().isEmpty() || here.is(GROUND))) return false;
			level.setBlock(pos, state, 2);
			return true;
		}

		/**
		 * The first open, dry block over sturdy ground in column x, z, looked for from y + 4 down to y - 6, or
		 * {@link Integer#MIN_VALUE} if there is none.
		 */
		int surface(int x, int y, int z) {
			for (int dy = 4; dy >= -6; dy--) {
				int yy = y + dy;
				if (!writable(x, yy, z) || !writable(x, yy - 1, z)) continue;
				BlockState here = level.getBlockState(pos.set(x, yy, z));
				if (!(here.isAir() || here.canBeReplaced()) || !here.getFluidState().isEmpty()) continue;
				BlockState below = level.getBlockState(pos.set(x, yy - 1, z));
				if (below.getFluidState().isEmpty() && below.isFaceSturdy(level, pos, Direction.UP)) return yy;
			}
			return Integer.MIN_VALUE;
		}

		/** A plant on the ground near (x, y, z), if there is room for it. */
		void plant(int x, int y, int z, BlockState state) {
			if (state.isAir()) return;
			int sy = surface(x, y, z);
			if (sy != Integer.MIN_VALUE && air(x, sy, z)) put(x, sy, z, state, false);
		}

		/** A run of balls from a to b, their radius going from r0 to r1. */
		void line(Vec3 a, Vec3 b, double r0, double r1, BlockState state, boolean intoGround) {
			int steps = Math.max(1, (int) Math.ceil(a.distanceTo(b) * 2));
			for (int i = 0; i <= steps; i++) {
				double t = i / (double) steps;
				Vec3 p = a.add(b.subtract(a).scale(t));
				ball(p.x, p.y, p.z, r0 + (r1 - r0) * t, state, intoGround);
			}
		}

		/** A column of {@code state} from y down through air, plants and water to whatever it stands on (at most 12). */
		void column(int x, int y, int z, BlockState state) {
			for (int k = 0; k < 12; k++) {
				BlockState here = get(x, y - k, z);
				boolean open = here.isAir() || here.canBeReplaced() || !here.getFluidState().isEmpty() || here.is(GROUND);
				if (!open || (k > 0 && here.is(GROUND))) {
					if (k > 0 && here.is(GROUND)) put(x, y - k, z, state, true);
					return;
				}
				put(x, y - k, z, state, true);
			}
		}
	}

	private static BlockState upright(BlockState s) {
		return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y) : s;
	}

	private static BlockState along(BlockState s, double dx, double dz) {
		if (!s.hasProperty(RotatedPillarBlock.AXIS)) return s;
		return s.setValue(RotatedPillarBlock.AXIS, Math.abs(dx) > Math.abs(dz) ? Direction.Axis.X : Direction.Axis.Z);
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

	// ------------------------------------------------------------------ decision 131: more in every land

	/** A tree of crystal: a trunk and boughs of one hue, crowns of others. */
	private void crystalTree(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int h = size(r);
		int hue = r.nextInt(5);
		BlockState trunk = hue(main, hue);
		double lean = r.nextDouble() * Math.PI * 2, leanBy = 0.12 + r.nextDouble() * 0.22;
		Vec3 dir = new Vec3(Math.cos(lean) * leanBy, 1, Math.sin(lean) * leanBy).normalize();
		Vec3 foot = new Vec3(base.getX() + 0.5, base.getY() - 1, base.getZ() + 0.5);
		Vec3 top = foot.add(dir.scale(h));
		w.line(foot, top, 1.0, 0.6, trunk, true);
		int boughs = 3 + r.nextInt(3);
		double phase = r.nextDouble() * Math.PI * 2;
		for (int k = 0; k < boughs; k++) {
			double a = phase + k * 2.399 + r.nextDouble() * 0.4;
			Vec3 from = foot.add(dir.scale(h * (0.5 + 0.45 * r.nextDouble())));
			Vec3 out = new Vec3(Math.cos(a), 0.45 + r.nextDouble() * 0.6, Math.sin(a)).normalize();
			Vec3 end = from.add(out.scale(2.5 + r.nextDouble() * h * 0.35));
			w.line(from, end, 0.6, 0.45, trunk, false);
			w.ball(end.x, end.y, end.z, 1.2 + r.nextDouble() * 0.9, hue(accent, (hue + 1 + r.nextInt(4)) % 5), false);
		}
		w.ball(top.x, top.y + 0.5, top.z, 1.6 + r.nextDouble() * 0.8, hue(accent, (hue + 2) % 5), false);
		for (int k = 0; k < 6; k++) w.plant(base.getX() + r.nextInt(7) - 3, base.getY(), base.getZ() + r.nextInt(7) - 3, extra);
	}

	/** A broken geode: a crater with a shell of {@code main}, lined with crystal, crystals growing from its floor. */
	private void geode(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int R = Math.max(3, size(r));
		int x = base.getX(), z = base.getZ(), top = base.getY() - 1;
		double cy = top + 1.0;
		for (int a = -R; a <= R; a++) {
			for (int b = -R; b <= R; b++) {
				for (int e = -R; e <= 2; e++) {
					int by = (int) Math.floor(cy) + e;
					double d = Math.sqrt(a * a + b * b + (by + 0.5 - cy) * (by + 0.5 - cy));
					if (d > R + 0.3) continue;
					boolean aboveGround = by > top;
					if (d >= R - 1) {
						// the shell; above the ground only a broken rim, a block or two high
						if (aboveGround && (by > top + 1 || r.nextInt(3) == 0)) continue;
						if (aboveGround) w.put(x + a, by, z + b, main, false);
						else w.force(x + a, by, z + b, main);
					} else if (d >= R - 2) {
						if (aboveGround) {
							if (by == top + 1 && r.nextInt(2) == 0) w.put(x + a, by, z + b, hue(accent, r.nextInt(5)), false);
						} else {
							w.force(x + a, by, z + b, hue(accent, r.nextInt(5)));
						}
					} else if (!aboveGround || by <= top + 2) {
						w.force(x + a, by, z + b, Blocks.AIR.defaultBlockState());
					}
				}
			}
		}
		// crystals growing from the floor, blooms between them
		int floor = (int) Math.floor(cy) - R + 2;
		for (int k = 0; k < 2 + r.nextInt(3); k++) {
			int px = x + r.nextInt(R) - R / 2, pz = z + r.nextInt(R) - R / 2;
			int len = 2 + r.nextInt(Math.max(1, R - 1));
			BlockState c = hue(accent, r.nextInt(5));
			int fy = floor;
			while (fy < top && w.air(px, fy - 1, pz)) fy--;
			for (int i = 0; i < len; i++) w.put(px, fy + i, pz, c, false);
		}
		for (int k = 0; k < 8; k++) w.plant(x + r.nextInt(2 * R - 1) - R + 1, floor, z + r.nextInt(2 * R - 1) - R + 1, extra);
	}

	/** A field of small crystals with blooms between them. */
	private void shards(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int n = Math.max(4, size(r));
		for (int k = 0; k < n; k++) {
			int px = base.getX() + r.nextInt(11) - 5, pz = base.getZ() + r.nextInt(11) - 5;
			int sy = w.surface(px, base.getY(), pz);
			if (sy == Integer.MIN_VALUE) continue;
			BlockState c = hue(main, r.nextInt(5));
			int len = 1 + r.nextInt(1 + r.nextInt(4));
			w.put(px, sy - 1, pz, c, true);
			int ox = 0, oz = 0;
			for (int i = 0; i < len; i++) {
				if (i > 0 && r.nextInt(3) == 0) {
					ox += r.nextInt(3) - 1;
					oz += r.nextInt(3) - 1;
				}
				w.put(px + ox, sy + i, pz + oz, c, false);
			}
		}
		for (int k = 0; k < n; k++) w.plant(base.getX() + r.nextInt(11) - 5, base.getY(), base.getZ() + r.nextInt(11) - 5, accent);
	}

	/** A standing stone banded with {@code detail}, a light on top. */
	private void obelisk(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int h = Math.max(4, size(r));
		int x = base.getX(), y = base.getY(), z = base.getZ();
		BlockState band = detail.isAir() ? main : detail;
		// a footing in a cross, set into the ground, then the shaft banded every third block
		w.column(x, y - 1, z, main);
		w.put(x, y, z, main, false);
		for (Direction d : Direction.Plane.HORIZONTAL) {
			w.column(x + d.getStepX(), y - 1, z + d.getStepZ(), main);
			w.put(x + d.getStepX(), y, z + d.getStepZ(), band, false);
		}
		for (int k = 1; k < h; k++) w.put(x, y + k, z, k % 3 == 0 ? band : main, false);
		w.put(x, y + h, z, accent, false);
		for (int k = 0; k < 7; k++) w.plant(x + r.nextInt(6) - 2, y, z + r.nextInt(6) - 2, extra);
	}

	/** A ring of standing stones round a glowing stone set in the ground. */
	private void ring(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int n = 6 + r.nextInt(4);
		double rad = 3.5 + r.nextDouble() * 2.5, phase = r.nextDouble() * Math.PI * 2;
		double cx = base.getX() + 0.5, cz = base.getZ() + 0.5;
		for (int k = 0; k < n; k++) {
			double a = phase + k * Math.PI * 2 / n;
			int px = (int) Math.floor(cx + Math.cos(a) * rad), pz = (int) Math.floor(cz + Math.sin(a) * rad);
			int sy = w.surface(px, base.getY(), pz);
			if (sy == Integer.MIN_VALUE) continue;
			int h = 2 + r.nextInt(3);
			w.put(px, sy - 1, pz, main, true);
			for (int i = 0; i < h; i++) w.put(px, sy + i, pz, i == h - 1 && !detail.isAir() && r.nextInt(3) == 0 ? detail : main, false);
		}
		int sy = w.surface(base.getX(), base.getY(), base.getZ());
		if (sy == Integer.MIN_VALUE) return;
		w.force(base.getX(), sy - 1, base.getZ(), accent);
		for (int k = 0; k < 8; k++) w.plant(base.getX() + r.nextInt(5) - 2, sy, base.getZ() + r.nextInt(5) - 2, extra);
	}

	/**
	 * A little spring on flat ground, as big as the ground round the spot allows (from its size down to 2); false
	 * (nothing done) where even that is not flat (the first screenshots found rolling plains with hardly a spring).
	 */
	private boolean pool(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int x = base.getX(), z = base.getZ(), top = base.getY() - 1;
		int R = Math.max(2, size(r));
		while (R >= 2 && !flat(w, x, top, z, R)) R--;
		if (R < 2) return false;
		BlockState water = Blocks.WATER.defaultBlockState(), airState = Blocks.AIR.defaultBlockState();
		for (int a = -R - 1; a <= R + 1; a++) {
			for (int b = -R - 1; b <= R + 1; b++) {
				int d2 = a * a + b * b;
				if (d2 > (R + 1) * (R + 1)) continue;
				if (!w.get(x + a, top + 1, z + b).isAir()) w.force(x + a, top + 1, z + b, airState);
				if (d2 <= R * R) {
					int depth = d2 <= (R - 1) * (R - 1) ? 2 : 1;
					for (int k = 0; k < depth; k++) w.force(x + a, top - k, z + b, water);
					w.force(x + a, top - depth, z + b, d2 == 0 && !extra.isAir() ? extra : main);
					for (int k = depth + 1; k <= depth + 1; k++) {
						BlockState under = w.get(x + a, top - k, z + b);
						if (under.isAir() || !under.getFluidState().isEmpty()) w.force(x + a, top - k, z + b, main);
					}
				} else if (!detail.isAir()) {
					w.force(x + a, top, z + b, detail);
				}
			}
		}
		for (int k = 0; k < 2 + R; k++) {
			int a = r.nextInt(2 * R + 3) - R - 1, b = r.nextInt(2 * R + 3) - R - 1;
			int d2 = a * a + b * b;
			if (d2 > (R + 1) * (R + 1)) continue;
			if (d2 <= R * R) {
				if (accent.is(WildsBlocks.MOON_LOTUS)) w.put(x + a, top + 1, z + b, accent, false);
			} else if (!accent.is(WildsBlocks.MOON_LOTUS)) {
				w.put(x + a, top + 1, z + b, accent, false);
			}
		}
		return true;
	}

	/** True if the ground within R + 1 of (x, z) lies at {@code top} with room over it (a spring's site). */
	private static boolean flat(Writer w, int x, int top, int z, int R) {
		for (int a = -R - 1; a <= R + 1; a++) {
			for (int b = -R - 1; b <= R + 1; b++) {
				if (a * a + b * b > (R + 1) * (R + 1)) continue;
				if (!w.writable(x + a, top - 3, z + b) || !w.writable(x + a, top + 1, z + b)) return false;
				BlockState g = w.get(x + a, top, z + b), above = w.get(x + a, top + 1, z + b);
				if (!g.is(GROUND) || g.canBeReplaced() || !above.getFluidState().isEmpty() || !(above.isAir() || above.canBeReplaced())) return false;
			}
		}
		return true;
	}

	/** A stone lantern: footing, post, light, a roof spreading over it. */
	private void stoneLantern(Writer w, BlockPos base) {
		int x = base.getX(), y = base.getY(), z = base.getZ();
		w.column(x, y - 1, z, main);
		w.put(x, y, z, main, false);
		w.put(x, y + 1, z, detail.isAir() ? main : detail, false);
		w.put(x, y + 2, z, accent, false);
		w.put(x, y + 3, z, extra.isAir() ? main : extra, false);
		if (!extra.isAir()) {
			for (Direction d : Direction.Plane.HORIZONTAL) w.put(x + d.getStepX(), y + 3, z + d.getStepZ(), extra, false);
		}
	}

	/** A fallen trunk along the ground, things growing on it, plants round it. */
	private void fallenLog(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int len = Math.max(4, size(r));
		double a = r.nextDouble() * Math.PI, dx = Math.cos(a), dz = Math.sin(a);
		BlockState log = along(main, dx, dz);
		for (int i = 0; i < len; i++) {
			double s = i - len / 2.0;
			int px = (int) Math.floor(base.getX() + 0.5 + dx * s), pz = (int) Math.floor(base.getZ() + 0.5 + dz * s);
			int sy = w.surface(px, base.getY(), pz);
			if (sy == Integer.MIN_VALUE) continue;
			w.put(px, sy, pz, log, false);
			if (!accent.isAir() && r.nextInt(3) == 0) w.put(px, sy + 1, pz, accent, false);
		}
		for (int k = 0; k < 6; k++) w.plant(base.getX() + r.nextInt(9) - 4, base.getY(), base.getZ() + r.nextInt(9) - 4, extra);
	}

	/** A banded pillar of wind-worn rock under a wider cap rock. */
	private void hoodoo(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int h = Math.max(5, size(r));
		double R = 1.5 + r.nextDouble() * 1.3, phase = r.nextDouble() * 6.28;
		double cx = base.getX() + 0.5, cz = base.getZ() + 0.5;
		for (int y = -3; y <= h; y++) {
			double t = Math.max(0, y) / (double) h;
			double rad = R * (1 - 0.35 * t) + 0.45 * Math.sin(y * 0.7 + phase) + (y < 1 ? (1 - y) * 0.5 : 0);
			BlockState s = Math.floorMod(y, 4) == 1 ? accent : (Math.floorMod(y, 4) == 3 && !extra.isAir() ? extra : main);
			w.disc(cx, base.getY() + y, cz, Math.max(1.0, rad), s, true);
		}
		BlockState cap = detail.isAir() ? main : detail;
		w.disc(cx, base.getY() + h + 1, cz, R + 1.0, cap, false);
		w.disc(cx, base.getY() + h + 2, cz, R + 0.3, cap, false);
	}

	/** The bones of something enormous half sunk in the ground: a spine and its ribs arching up from it. */
	private void ribs(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int len = Math.max(10, size(r));
		double a = r.nextDouble() * Math.PI, dx = Math.cos(a), dz = Math.sin(a);
		double cx = base.getX() + 0.5, cz = base.getZ() + 0.5;
		int y0 = base.getY() - 1;
		BlockState spine = along(main, dx, dz), rib = upright(main);
		for (int i = 0; i <= len; i++) {
			double s = i - len / 2.0;
			w.put((int) Math.floor(cx + dx * s), y0, (int) Math.floor(cz + dz * s), spine, true);
			if (i % 3 != 1 || i < 3 || i > len - 3) continue;
			double rr = 1.5 + (len / 6.0) * Math.sin(Math.PI * i / len);
			for (int side = -1; side <= 1; side += 2) {
				int steps = (int) Math.ceil(rr * 4);
				for (int j = 1; j <= steps; j++) {
					double th = Math.PI * 0.85 * j / steps;
					double lat = side * rr * Math.sin(th), up = rr * (1 - Math.cos(th));
					w.put((int) Math.floor(cx + dx * s - dz * lat), (int) Math.floor(y0 + up), (int) Math.floor(cz + dz * s + dx * lat), rib, true);
				}
			}
		}
		// a skull at one end
		double s = len / 2.0 + 1.5;
		w.ball(cx + dx * s, y0 + 1, cz + dz * s, 1.6, rib, true);
	}

	/** A shrine gate: two posts and a beam, a top beam curving up at its ends, a plaque between the beams. */
	private void gate(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int span = Math.max(4, size(r)), half = span / 2, h = span + 1;
		boolean xAxis = r.nextBoolean();
		int ax = xAxis ? 1 : 0, az = xAxis ? 0 : 1;
		int x0 = base.getX(), y = base.getY(), z0 = base.getZ();
		for (int side = -1; side <= 1; side += 2) {
			int px = x0 + ax * half * side, pz = z0 + az * half * side;
			w.column(px, y - 1, pz, main);
			for (int k = 0; k <= h; k++) w.put(px, y + k, pz, main, false);
		}
		for (int i = -half; i <= half; i++) w.put(x0 + ax * i, y + h - 2, z0 + az * i, main, false);
		for (int i = -half - 1; i <= half + 1; i++) w.put(x0 + ax * i, y + h + 1, z0 + az * i, accent, false);
		w.put(x0 + ax * (-half - 1), y + h + 2, z0 + az * (-half - 1), accent, false);
		w.put(x0 + ax * (half + 1), y + h + 2, z0 + az * (half + 1), accent, false);
		w.put(x0, y + h - 1, z0, detail.isAir() ? accent : detail, false);
		w.put(x0, y + h, z0, main, false);
	}

	/** A bare, twisted dead tree. */
	private void deadTree(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int h = Math.max(4, size(r));
		BlockState wood = upright(main);
		double lean = r.nextDouble() * Math.PI * 2, leanBy = 0.2 + r.nextDouble() * 0.35;
		Vec3 dir = new Vec3(Math.cos(lean) * leanBy, 1, Math.sin(lean) * leanBy).normalize();
		Vec3 foot = new Vec3(base.getX() + 0.5, base.getY() - 1, base.getZ() + 0.5);
		Vec3 top = foot.add(dir.scale(h));
		w.line(foot, foot.add(dir.scale(2)), 1.0, 0.6, wood, true);
		w.line(foot.add(dir.scale(2)), top, 0.6, 0.5, wood, false);
		int branches = 2 + r.nextInt(3);
		for (int k = 0; k < branches; k++) {
			double a = r.nextDouble() * Math.PI * 2;
			Vec3 from = foot.add(dir.scale(h * (0.45 + 0.5 * r.nextDouble())));
			Vec3 out = new Vec3(Math.cos(a), 0.3 + r.nextDouble() * 0.7, Math.sin(a)).normalize();
			Vec3 mid = from.add(out.scale(1.5 + r.nextDouble() * 2));
			w.line(from, mid, 0.5, 0.5, wood, false);
			Vec3 twig = mid.add(new Vec3(Math.cos(a + 0.8), 0.9, Math.sin(a + 0.8)).normalize().scale(1 + r.nextDouble() * 1.5));
			w.line(mid, twig, 0.5, 0.5, wood, false);
		}
		for (int k = 0; k < 5; k++) w.plant(base.getX() + r.nextInt(7) - 3, base.getY(), base.getZ() + r.nextInt(7) - 3, extra);
	}

	/** A pile of stones with a light on top. */
	private void cairn(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int x = base.getX(), y = base.getY(), z = base.getZ();
		w.put(x, y, z, main, false);
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (r.nextInt(3) > 0) w.put(x + d.getStepX(), y, z + d.getStepZ(), main, false);
		}
		int h = 2 + r.nextInt(3);
		for (int k = 1; k < h; k++) w.put(x, y + k, z, main, false);
		w.put(x, y + h, z, accent, false);
	}

	/** One to three lone columns standing up from the floor (under water too), a capital on the whole ones. */
	private void pillars(Writer w, BlockPos base) {
		RandomSource r = w.random;
		int n = 1 + r.nextInt(3);
		for (int k = 0; k < n; k++) {
			int px = base.getX() + (k == 0 ? 0 : r.nextInt(11) - 5), pz = base.getZ() + (k == 0 ? 0 : r.nextInt(11) - 5);
			// down to the floor through water and air
			int fy = base.getY() + 3;
			while (fy > base.getY() - 10 && (w.get(px, fy - 1, pz).isAir() || !w.get(px, fy - 1, pz).getFluidState().isEmpty()
					|| w.get(px, fy - 1, pz).canBeReplaced())) {
				fy--;
			}
			if (!w.get(px, fy - 1, pz).is(GROUND)) continue;
			int h = Math.max(3, (int) (size(r) * (k == 0 ? 1.0 : 0.6)));
			boolean broken = r.nextInt(3) == 0;
			if (broken) h = Math.max(2, h / 2);
			// a column three blocks across (a cross), on a wider footing; the whole ones under a square capital (a single
			// block with a flat cap read as a lamp post in the first screenshots)
			for (int i = -1; i < h; i++) {
				w.put(px, fy + i, pz, main, true);
				for (Direction d : Direction.Plane.HORIZONTAL) w.put(px + d.getStepX(), fy + i, pz + d.getStepZ(), main, true);
				if (i < 1) w.disc(px + 0.5, fy + i, pz + 0.5, 2.1, main, true);
			}
			if (!broken) {
				for (int a = -1; a <= 1; a++) {
					for (int b = -1; b <= 1; b++) w.put(px + a, fy + h, pz + b, accent, false);
				}
				w.disc(px + 0.5, fy + h + 1, pz + 0.5, 2.1, accent, false);
			} else {
				// a broken drum lying in the water beside it
				int pick = r.nextInt(4);
				Direction d = Direction.NORTH;
				for (Direction each : Direction.Plane.HORIZONTAL) {
					if (pick-- == 0) {
						d = each;
						break;
					}
				}
				for (int i = 2; i < 5; i++) w.put(px + d.getStepX() * i, fy, pz + d.getStepZ() * i, main, true);
			}
		}
	}
}
