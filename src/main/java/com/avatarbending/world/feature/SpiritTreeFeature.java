package com.avatarbending.world.feature;

import java.util.ArrayList;
import java.util.List;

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
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;

/**
 * The trees of the spirit wilds (decision 129), grown by code so they can be as big and strange as the place.
 * <ul>
 * <li>{@code elder} (the Elder Grove): a giant with a flared, slowly winding trunk, buttress roots running into the
 * ground, great boughs that curve out and up, each carrying a wide dome of glowing leaves, and vines hanging from the
 * domes.</li>
 * <li>{@code blossom} (the Petal Drifts): a small crooked tree with two or three short branches under an umbrella of
 * blossom that droops at the rim.</li>
 * <li>{@code glowcap} (the Glowcap Hollows, decision 130): a giant glowing mushroom, its pale stem gently bent, a wide
 * dome of glowing cap ({@code leaves}) with its rim curled down and glowing gills ({@code vine}) under it, a smaller
 * cap or two sprouting from the stem.</li>
 * <li>{@code ink_pine} (the Ink-Wash Vale, decision 130): a crooked pine as an ink painting draws one, a black trunk
 * leaning and stepping aside, flat sprays of needles held out on short branches.</li>
 * </ul>
 * Wood goes into air, plants and the wilds' soft ground (roots run into it); leaves and vines only into air and plants.
 * Nothing is written further than one chunk from the chunk being decorated (the region the game lets a feature
 * write to), so the biggest crowns are trimmed there rather than spilling over.
 */
public record SpiritTreeFeature(String style, BlockState log, BlockState leaves, BlockState vine, int minHeight, int maxHeight) implements Feature {
	public static final MapCodec<SpiritTreeFeature> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.STRING.fieldOf("style").forGetter(SpiritTreeFeature::style),
			BlockState.CODEC.fieldOf("log").forGetter(SpiritTreeFeature::log),
			BlockState.CODEC.fieldOf("leaves").forGetter(SpiritTreeFeature::leaves),
			BlockState.CODEC.fieldOf("vine").forGetter(SpiritTreeFeature::vine),
			Codec.INT.fieldOf("min_height").forGetter(SpiritTreeFeature::minHeight),
			Codec.INT.fieldOf("max_height").forGetter(SpiritTreeFeature::maxHeight)
	).apply(i, SpiritTreeFeature::new));

	/** The wilds' ground and plants (written by tools/gen_structures.py): roots may run into it. */
	private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, AvatarBending.id("natural_ground"));

	@Override
	public MapCodec<SpiritTreeFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		BlockPos base = origin;
		while (base.getY() > level.getMinY() + 4 && level.isEmptyBlock(base.below())) base = base.below();
		BlockPos below = base.below();
		if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP) || !level.getFluidState(base).isEmpty()) return false;
		// decision 130: only on the wilds' own ground, never on a structure's roof (a giant glowcap once grew on the library)
		if (!level.getBlockState(below).is(GROUND)) return false;
		Grower g = new Grower(level, random, base, origin.getX() >> 4, origin.getZ() >> 4);
		switch (style) {
			case "blossom" -> blossom(g);
			case "glowcap" -> glowcap(g);
			case "ink_pine" -> inkPine(g);
			default -> elder(g);
		}
		return true;
	}

	/** Writes blocks for one tree, inside the region the game allows. */
	private final class Grower {
		final WorldGenLevel level;
		final RandomSource random;
		final BlockPos base;
		final int chunkX, chunkZ;
		final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		Grower(WorldGenLevel level, RandomSource random, BlockPos base, int chunkX, int chunkZ) {
			this.level = level;
			this.random = random;
			this.base = base;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
		}

		private boolean writable(int x, int y, int z) {
			return Math.abs((x >> 4) - chunkX) <= 1 && Math.abs((z >> 4) - chunkZ) <= 1 && y > level.getMinY() && y < level.getMaxY();
		}

		private boolean soft(BlockState here) {
			return here.isAir() || here.canBeReplaced() || (here.is(GROUND) && here.getCollisionShape(level, pos).isEmpty());
		}

		/** Wood (dx, dy, dz from the base): into air, plants, leaves and soft ground; never into another trunk. */
		void wood(double dx, double dy, double dz, Direction.Axis axis) {
			int x = base.getX() + (int) Math.floor(dx), y = base.getY() + (int) Math.floor(dy), z = base.getZ() + (int) Math.floor(dz);
			if (!writable(x, y, z)) return;
			BlockState here = level.getBlockState(pos.set(x, y, z));
			if (here.is(log.getBlock())) return;
			if (soft(here) || here.is(leaves.getBlock()) || here.is(vine.getBlock()) || here.is(GROUND)) {
				BlockState s = log.hasProperty(RotatedPillarBlock.AXIS) ? log.setValue(RotatedPillarBlock.AXIS, axis) : log;
				level.setBlock(pos, s, 2);
			}
		}

		/** Leaves or a vine: only into air and plants. */
		boolean light(double dx, double dy, double dz, BlockState state) {
			int x = base.getX() + (int) Math.floor(dx), y = base.getY() + (int) Math.floor(dy), z = base.getZ() + (int) Math.floor(dz);
			if (!writable(x, y, z)) return false;
			BlockState here = level.getBlockState(pos.set(x, y, z));
			if (!soft(here) || !here.getFluidState().isEmpty()) return false;
			level.setBlock(pos, state, 2);
			return true;
		}

		boolean isLeaves(double dx, double dy, double dz) {
			int x = base.getX() + (int) Math.floor(dx), y = base.getY() + (int) Math.floor(dy), z = base.getZ() + (int) Math.floor(dz);
			return writable(x, y, z) && level.getBlockState(pos.set(x, y, z)).is(leaves.getBlock());
		}

		boolean isAir(double dx, double dy, double dz) {
			int x = base.getX() + (int) Math.floor(dx), y = base.getY() + (int) Math.floor(dy), z = base.getZ() + (int) Math.floor(dz);
			return writable(x, y, z) && level.isEmptyBlock(pos.set(x, y, z));
		}

		/** A round section of wood, radius r, centred on (cx, y, cz). */
		void disc(double cx, int y, double cz, double r) {
			int n = (int) Math.ceil(r) + 1;
			for (int a = -n; a <= n; a++) {
				for (int b = -n; b <= n; b++) {
					double ex = a + 0.5 - (cx - Math.floor(cx)), ez = b + 0.5 - (cz - Math.floor(cz));
					if (ex * ex + ez * ez <= r * r) wood(Math.floor(cx) + a, y, Math.floor(cz) + b, Direction.Axis.Y);
				}
			}
		}

		/** A ball of wood (a bough's cross-section as it runs), radius r. */
		void ball(Vec3 c, double r, Direction.Axis axis) {
			int n = (int) Math.ceil(r);
			for (int a = -n; a <= n; a++) {
				for (int b = -n; b <= n; b++) {
					for (int e = -n; e <= n; e++) {
						if (a * a + b * b + e * e <= r * r + 0.3) wood(c.x + a, c.y + e, c.z + b, axis);
					}
				}
			}
		}

		/** A dome of leaves round c: radius rx across, ry up, its underside flattened; holes in its shell. */
		void crown(Vec3 c, double rx, double ry, double holes) {
			int nx = (int) Math.ceil(rx), ny = (int) Math.ceil(ry);
			for (int a = -nx; a <= nx; a++) {
				for (int b = -nx; b <= nx; b++) {
					for (int e = -ny; e <= ny; e++) {
						double under = e < 0 ? 1.8 : 1.0;  // the underside is flatter than the top
						double q = (a * a + b * b) / (rx * rx) + (e * under) * (e * under) / (ry * ry);
						if (q > 1.0) continue;
						if (q > 0.6 && random.nextDouble() < holes) continue;
						light(c.x + a, c.y + e, c.z + b, leaves);
					}
				}
			}
		}

		/** Vines hanging from the underside of the crown round c. */
		void hang(Vec3 c, double rx, double ry, double chance, int longest) {
			int nx = (int) Math.ceil(rx * 0.9);
			for (int a = -nx; a <= nx; a++) {
				for (int b = -nx; b <= nx; b++) {
					if (a * a + b * b > rx * rx * 0.8 || random.nextDouble() >= chance) continue;
					// the lowest leaf of this column
					int e = (int) Math.ceil(ry);
					while (e > -ry - 2 && !(isLeaves(c.x + a, c.y + e, c.z + b) && isAir(c.x + a, c.y + e - 1, c.z + b))) e--;
					if (e <= -ry - 2) continue;
					int len = 2 + random.nextInt(Math.max(1, longest - 1));
					for (int k = 1; k <= len; k++) {
						if (!light(c.x + a, c.y + e - k, c.z + b, vine)) break;
					}
				}
			}
		}
	}

	/** The Elder Grove's giant. */
	private void elder(Grower g) {
		RandomSource r = g.random;
		int h = minHeight + r.nextInt(Math.max(1, maxHeight - minHeight + 1));
		double phase = r.nextDouble() * Math.PI * 2;
		double lean = r.nextDouble() * Math.PI * 2, leanBy = 0.8 + r.nextDouble() * 1.6;
		double r0 = 2.2 + r.nextDouble() * 0.9, r1 = 1.0;
		// the trunk, flared at the foot, winding a little as it rises
		Vec3[] axis = new Vec3[h + 1];
		for (int y = -2; y <= h; y++) {
			double t = Math.max(0, y) / (double) h;
			double ox = Math.cos(lean) * leanBy * t * t + Math.sin(y * 0.21 + phase) * 0.45;
			double oz = Math.sin(lean) * leanBy * t * t + Math.cos(y * 0.18 + phase) * 0.45;
			double rad = r0 + (r1 - r0) * Math.pow(t, 0.55) + (y < 3 ? (3 - y) * 0.5 : 0);
			g.disc(ox, y, oz, rad);
			if (y >= 0) axis[y] = new Vec3(ox, y, oz);
		}
		// buttress roots: ridges running out from the foot and down into the ground
		int roots = 4 + r.nextInt(3);
		for (int k = 0; k < roots; k++) {
			double a = phase + k * Math.PI * 2 / roots + (r.nextDouble() - 0.5) * 0.7;
			double from = r0 * 0.7, len = r0 + 2.5 + r.nextDouble() * 3.5;
			for (double d = from; d < len; d += 0.5) {
				double top = 3.8 * (1 - (d - from) / (len - from));
				double x = Math.cos(a) * d, z = Math.sin(a) * d;
				for (int y = -2; y <= top; y++) g.wood(x, y, z, Direction.Axis.Y);
			}
		}
		// the boughs: out from the upper trunk, curving up, each ending in a crown
		List<Vec3> crowns = new ArrayList<>();
		crowns.add(axis[h].add(0, 1.5, 0));
		int boughs = 3 + r.nextInt(3);
		for (int k = 0; k < boughs; k++) {
			double a = phase * 1.7 + k * Math.PI * 2 / boughs + (r.nextDouble() - 0.5) * 0.8;
			int y0 = (int) (h * (0.5 + 0.35 * r.nextDouble()));
			Vec3 start = axis[Math.min(h, y0)];
			double len = 5 + r.nextDouble() * 4, rise = 3 + r.nextDouble() * 4;
			Vec3 end = start;
			int steps = (int) (len * 2.5);
			for (int i = 0; i <= steps; i++) {
				double s = i / (double) steps;
				double out = len * s, up = rise * (1 - (1 - s) * (1 - s));
				end = start.add(Math.cos(a) * out, up, Math.sin(a) * out);
				g.ball(end, 1.2 - 0.7 * s, Math.abs(Math.cos(a)) > 0.7 ? Direction.Axis.X : Direction.Axis.Z);
			}
			crowns.add(end.add(0, 1.0, 0));
		}
		// the crowns, then the vines under them
		for (Vec3 c : crowns) {
			double rx = 4.2 + r.nextDouble() * 2.4, ry = 2.3 + r.nextDouble() * 1.0;
			g.crown(c, rx, ry, 0.16);
		}
		for (Vec3 c : crowns) g.hang(c, 5.5, 3.3, 0.1, 7);
	}

	/** The Petal Drifts' blossom tree. */
	private void blossom(Grower g) {
		RandomSource r = g.random;
		int h = minHeight + r.nextInt(Math.max(1, maxHeight - minHeight + 1));
		double lean = r.nextDouble() * Math.PI * 2;
		double x = 0, z = 0;
		Vec3 top = Vec3.ZERO;
		for (int y = 0; y <= h; y++) {
			// a crooked trunk: it steps aside once or twice on its way up
			if (y > 1 && r.nextDouble() < 0.28) {
				x += Math.cos(lean);
				z += Math.sin(lean);
			}
			g.wood(x, y, z, Direction.Axis.Y);
			top = new Vec3(x, y, z);
		}
		List<Vec3> crowns = new ArrayList<>();
		crowns.add(top.add(0, 1, 0));
		int branches = 2 + r.nextInt(2);
		for (int k = 0; k < branches; k++) {
			double a = lean + Math.PI + k * Math.PI * 2 / branches + (r.nextDouble() - 0.5);
			Vec3 at = top.add(0, -1 - r.nextInt(2), 0);
			int len = 2 + r.nextInt(2);
			for (int i = 1; i <= len; i++) {
				at = at.add(Math.cos(a), i % 2 == 0 ? 1 : 0, Math.sin(a));
				g.wood(at.x, at.y, at.z, Math.abs(Math.cos(a)) > 0.7 ? Direction.Axis.X : Direction.Axis.Z);
			}
			crowns.add(at.add(0, 1, 0));
		}
		for (Vec3 c : crowns) {
			double rx = 2.8 + r.nextDouble() * 1.6;
			g.crown(c, rx, 1.7, 0.12);
		}
		// the umbrella droops at its rim
		for (Vec3 c : crowns) g.hang(c, 3.6, 1.7, 0.18, 2);
	}

	/** The Glowcap Hollows' giant mushroom (decision 130). */
	private void glowcap(Grower g) {
		RandomSource r = g.random;
		int h = minHeight + r.nextInt(Math.max(1, maxHeight - minHeight + 1));
		double lean = r.nextDouble() * Math.PI * 2, leanBy = 0.6 + r.nextDouble() * 1.6;
		double stem = 1.0 + h / 14.0;
		Vec3 top = Vec3.ZERO;
		for (int y = -1; y <= h; y++) {
			double t = Math.max(0, y) / (double) h;
			double ox = Math.cos(lean) * leanBy * Math.sin(t * Math.PI * 0.5), oz = Math.sin(lean) * leanBy * Math.sin(t * Math.PI * 0.5);
			g.disc(ox, y, oz, stem * (1.15 - 0.25 * t) + (y < 1 ? 0.6 : 0));
			top = new Vec3(ox, y, oz);
		}
		// decision 130: caps wide enough to shade the hollows under them, not to roof the land over (the first ones did)
		cap(g, top.add(0, 1, 0), 2.8 + h * 0.22 + r.nextDouble() * 1.2);
		// a smaller cap or two sprouting from the stem
		int babies = r.nextInt(3);
		for (int k = 0; k < babies; k++) {
			double a = r.nextDouble() * Math.PI * 2;
			int y = 2 + r.nextInt(Math.max(1, h / 2));
			Vec3 at = new Vec3(Math.cos(a) * (stem + 0.8), y, Math.sin(a) * (stem + 0.8));
			g.wood(at.x, at.y, at.z, Math.abs(Math.cos(a)) > 0.7 ? Direction.Axis.X : Direction.Axis.Z);
			Vec3 out = at.add(Math.cos(a), 1, Math.sin(a));
			g.wood(out.x, out.y, out.z, Direction.Axis.Y);
			cap(g, out.add(0, 1, 0), 1.6 + r.nextDouble());
		}
	}

	/** A dome of cap blocks round c, its rim curled down, gills under it. */
	private void cap(Grower g, Vec3 c, double radius) {
		double rise = Math.max(1.5, radius * 0.45);
		int n = (int) Math.ceil(radius) + 1;
		for (int a = -n; a <= n; a++) {
			for (int b = -n; b <= n; b++) {
				double d = Math.sqrt(a * a + b * b);
				if (d > radius + 0.3) continue;
				double t = d / radius;
				int y = (int) Math.round(rise * (1 - t * t));
				g.light(c.x + a, c.y + y, c.z + b, leaves);
				if (t > 0.55) g.light(c.x + a, c.y + y - 1, c.z + b, leaves);  // a thicker shell towards the rim
				if (t > 0.85) g.light(c.x + a, c.y + y - 2, c.z + b, leaves);  // the rim curls down
				if (t < 0.82) g.light(c.x + a, c.y + y - (t > 0.55 ? 2 : 1), c.z + b, vine);  // the gills under it
			}
		}
	}

	/** The Ink-Wash Vale's pine (decision 130). */
	private void inkPine(Grower g) {
		RandomSource r = g.random;
		int h = minHeight + r.nextInt(Math.max(1, maxHeight - minHeight + 1));
		double lean = r.nextDouble() * Math.PI * 2;
		double x = 0, z = 0;
		List<Vec3> trunk = new ArrayList<>();
		for (int y = 0; y <= h; y++) {
			if (y > 1 && r.nextDouble() < 0.33) {
				x += Math.cos(lean);
				z += Math.sin(lean);
			}
			g.wood(x, y, z, Direction.Axis.Y);
			trunk.add(new Vec3(x, y, z));
		}
		// short branches holding flat sprays out, more of them high up
		int branches = 3 + r.nextInt(3);
		for (int k = 0; k < branches; k++) {
			int at = (int) (h * (0.45 + 0.5 * k / Math.max(1, branches - 1)));
			Vec3 from = trunk.get(Math.min(h, at));
			double a = lean + Math.PI * (k % 2 == 0 ? 0.5 : -0.5) + (r.nextDouble() - 0.5) * 1.2;
			int len = 2 + r.nextInt(3);
			Vec3 end = from;
			for (int i = 1; i <= len; i++) {
				end = from.add(Math.cos(a) * i, i > len - 1 ? 1 : 0, Math.sin(a) * i);
				g.wood(end.x, end.y, end.z, Math.abs(Math.cos(a)) > 0.7 ? Direction.Axis.X : Direction.Axis.Z);
			}
			spray(g, end.add(0, 1, 0), 2.2 + r.nextDouble() * 1.4);
		}
		spray(g, trunk.get(h).add(0, 1, 0), 2.0 + r.nextDouble());
	}

	/** A flat spray of needles: a wide, thin cushion. */
	private void spray(Grower g, Vec3 c, double rx) {
		int n = (int) Math.ceil(rx);
		for (int a = -n; a <= n; a++) {
			for (int b = -n; b <= n; b++) {
				double q = (a * a + b * b) / (rx * rx);
				if (q > 1.0) continue;
				g.light(c.x + a, c.y, c.z + b, leaves);
				if (q < 0.35) g.light(c.x + a, c.y + 1, c.z + b, leaves);
			}
		}
	}
}
