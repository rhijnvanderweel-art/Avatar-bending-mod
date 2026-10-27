package com.avatarbending.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * Craters for the Avatar State's giant impacts (decision 109): a bowl carved out of the ground through {@link BlockJobs}
 * (so it obeys mobGriefing, bending-proof blocks and the per-tick budget), from the middle outwards, so it opens up
 * over a few seconds like the ground giving way. Optionally fire on the rim.
 */
public final class Craters {
	private Craters() {
	}

	/**
	 * Carves a bowl centred on {@code center}: {@code radius} wide, {@code depth} times as deep (0.5 = half as deep as
	 * wide), and a little room above it. Blocks harder than {@code maxHardness} stay.
	 */
	public static void blast(ServerLevel level, BlockPos center, double radius, double depth, float maxHardness, boolean fire) {
		if (!BlockJobs.griefing(level) || radius <= 0) return;
		int r = (int) Math.ceil(radius);
		int down = (int) Math.ceil(radius * depth);
		List<BlockPos> cells = new ArrayList<>();
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				double flat = (dx * dx + dz * dz) / (radius * radius);
				if (flat > 1) continue;
				// the bowl's floor: deepest in the middle
				int floor = (int) Math.round(-down * Math.sqrt(Math.max(0, 1 - flat)));
				int top = (int) Math.round(Math.max(2, radius * 0.35) * (1 - flat)) + 1;
				for (int dy = floor; dy <= top; dy++) {
					BlockPos p = center.offset(dx, dy, dz);
					if (!level.getBlockState(p).isAir()) cells.add(p);
				}
			}
		}
		cells.sort(Comparator.comparingDouble(p -> p.distSqr(center)));
		for (BlockPos p : cells) BlockJobs.blast(level, p, maxHardness);
		if (!fire) return;
		RandomSource random = level.getRandom();
		int fires = Math.max(4, (int) (radius * 3));
		for (int k = 0; k < fires; k++) {
			double a = random.nextDouble() * Math.PI * 2;
			double d = radius * (0.7 + random.nextDouble() * 0.5);
			BlockPos rim = center.offset((int) Math.round(Math.cos(a) * d), 0, (int) Math.round(Math.sin(a) * d));
			for (int dy = 4; dy >= -down; dy--) {
				BlockPos p = rim.above(dy);
				if (level.getBlockState(p).isAir() && !level.getBlockState(p.below()).isAir()) {
					BlockJobs.ignite(level, p);
					break;
				}
			}
		}
	}
}
