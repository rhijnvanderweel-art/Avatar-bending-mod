package com.avatarbending.util;

import net.minecraft.util.Mth;

/**
 * Small deterministic noise for world generation (decision 130): a hash of a block position to [0, 1) and smooth 2D
 * value noise (hashed lattice values, eased bilinear blend). The same inputs give the same numbers in every chunk and
 * every run, so things drawn from it line up across chunk borders.
 */
public final class ValueNoise {
	private ValueNoise() {
	}

	/** A number in [0, 1) for (x, z) and a seed. */
	public static double hash(long seed, int x, int z) {
		long h = seed ^ (x * 0x632BE59BD9B4E019L) ^ (z * 0xD6E8FEB86659FD93L);
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		h *= 0xC4CEB9FE1A85EC53L;
		h ^= h >>> 33;
		return (h >>> 11) * 0x1.0p-53;
	}

	/** Smooth value noise in [0, 1] with features about one unit apart (divide the coordinates to scale it). */
	public static double noise(long seed, double x, double z) {
		int x0 = Mth.floor(x), z0 = Mth.floor(z);
		double fx = smooth(x - x0), fz = smooth(z - z0);
		double a = Mth.lerp(fx, hash(seed, x0, z0), hash(seed, x0 + 1, z0));
		double b = Mth.lerp(fx, hash(seed, x0, z0 + 1), hash(seed, x0 + 1, z0 + 1));
		return Mth.lerp(fz, a, b);
	}

	private static double smooth(double t) {
		return t * t * (3 - 2 * t);
	}
}
