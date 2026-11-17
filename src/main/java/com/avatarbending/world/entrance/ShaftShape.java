package com.avatarbending.world.entrance;

import net.minecraft.util.Mth;

import com.avatarbending.config.ConfigTree;

/**
 * The shape of an element entrance's shaft (decision 130), a pure function of the block position so every chunk the
 * shaft runs through carves its own part of the same rock: {@link EntranceShaftPiece} builds it, the world test checks
 * it. Seen from the seal down:
 * <ul>
 * <li>the collar: the first few blocks under the seal are exactly its 3 x 3 opening;</li>
 * <li>the flare: then the walls open out to the shaft's width;</li>
 * <li>the shaft: rough rock walls whose distance from the axis changes with the depth and the direction (two scales of
 * value noise sampled round the shaft, so there is no seam), a wandering axis, chambers where the walls bulge out, and
 * ledges that reach in;</li>
 * <li>the throat: near the bottom of the world the walls close in again over the hole in the bedrock.</li>
 * </ul>
 * The 3 x 3 column under the seal is always open, ledges or not: whoever drops through falls freely all the way.
 */
public final class ShaftShape {
	public static final int OUTSIDE = 0;
	/** Air: the shaft itself. */
	public static final int OPEN = 1;
	/** The first layer of rock round the shaft: where its lights and the element's stones go. */
	public static final int SKIN = 2;
	/** The rest of the wall: passage stone only, so the shaft is a closed tube. */
	public static final int SHELL = 3;

	final int cx, cz, top, bottom;
	final long seed;
	private final double radius, rough, chamber, ledge, wobble, shell, throatRadius, maxRadius;
	private final int collar, flare, throat;

	/**
	 * @param top    the highest block of the shaft (right under the seal's middle block)
	 * @param bottom the lowest (the bottom of the world)
	 */
	public ShaftShape(int cx, int cz, int top, int bottom, long seed, ConfigTree.Section c) {
		this.cx = cx;
		this.cz = cz;
		this.top = top;
		this.bottom = bottom;
		this.seed = seed;
		this.radius = c.d("shaftRadius");
		this.rough = c.d("shaftRoughness");
		this.chamber = c.d("shaftChamber");
		this.ledge = c.d("shaftLedge");
		this.wobble = c.d("shaftWobble");
		this.shell = c.d("shaftShell");
		this.throatRadius = c.d("shaftThroatRadius");
		this.collar = c.i("shaftCollar");
		this.flare = c.i("shaftFlare");
		this.throat = c.i("shaftThroat");
		this.maxRadius = halfWidth() - shell - wobble - 1;
	}

	/** How far from the axis the piece's box reaches. */
	public static int halfWidth() {
		return 13;
	}

	/** The axis' sideways wander at y (none in the collar, eased in over the flare). */
	double axisX(int y) {
		return wobble * fade(y) * (noise(seed + 11, y / 26.0, 0.3, 0.7) * 2 - 1);
	}

	double axisZ(int y) {
		return wobble * fade(y) * (noise(seed + 13, 0.6, y / 26.0, 0.2) * 2 - 1);
	}

	private double fade(int y) {
		int d = top - y;
		return Mth.clamp((d - collar) / (double) Math.max(1, flare), 0, 1);
	}

	/** The wall's distance from the axis at height y towards angle a (radians). */
	public double wall(int y, double a) {
		double ca = Math.cos(a), sa = Math.sin(a);
		double big = noise(seed, ca * 1.3, y / 9.0, sa * 1.3) * 2 - 1;
		double fine = noise(seed + 7, ca * 3.1, y / 3.4, sa * 3.1) * 2 - 1;
		double bulge = Math.max(0, noise(seed + 3, 0.5, y / 21.0, 0.5) - 0.56) / 0.44;
		double shelf = Math.max(0, noise(seed + 5, ca * 2.0, y / 2.6, sa * 2.0) - 0.7) / 0.3;
		double r = radius + rough * big + 0.6 * fine + chamber * smooth(bulge) - ledge * shelf;
		int d = top - y;
		if (d < collar + flare) {
			double t = smooth(Mth.clamp((d - collar + 1) / (double) (flare + 1), 0, 1));
			r = Mth.lerp(t, 1.7, r);
		}
		if (y < bottom + throat) {
			double t = smooth(Mth.clamp((y - bottom) / (double) throat, 0, 1));
			r = Mth.lerp(t, Math.min(r, throatRadius), r);
		}
		return Mth.clamp(r, 1.6, maxRadius);
	}

	/** True in the 3 x 3 column right under the seal, which is always open. */
	public boolean freeColumn(int x, int z) {
		return Math.abs(x - cx) <= 1 && Math.abs(z - cz) <= 1;
	}

	/** {@link #OUTSIDE}, {@link #OPEN}, {@link #SKIN} or {@link #SHELL} for the block at (x, y, z). */
	public int kind(int x, int y, int z) {
		if (y > top || y < bottom) return OUTSIDE;
		int dx = x - cx, dz = z - cz;
		if (top - y < collar) {
			int cheb = Math.max(Math.abs(dx), Math.abs(dz));
			return cheb <= 1 ? OPEN : cheb == 2 ? SKIN : cheb == 3 ? SHELL : OUTSIDE;
		}
		if (freeColumn(x, z)) return OPEN;
		double ax = dx - axisX(y), az = dz - axisZ(y);
		double dist = Math.sqrt(ax * ax + az * az);
		double r = wall(y, Math.atan2(az, ax));
		if (dist < r) return OPEN;
		if (dist < r + 1) return SKIN;
		if (dist < r + shell) return SHELL;
		return OUTSIDE;
	}

	/** A number in [0, 1) for the block at (x, y, z) and a purpose {@code salt}: the same every time. */
	public double hash(int x, int y, int z, int salt) {
		long h = seed * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
		h ^= x * 0x165667B19E3779F9L;
		h = Long.rotateLeft(h, 31) * 0x85EBCA77C2B2AE63L;
		h ^= y * 0x27D4EB2F165667C5L;
		h = Long.rotateLeft(h, 27) * 0x94D049BB133111EBL;
		h ^= z * 0x9E3779B97F4A7C15L;
		h ^= h >>> 29;
		h *= 0xBF58476D1CE4E5B9L;
		h ^= h >>> 32;
		return (h >>> 11) * 0x1.0p-53;
	}

	private static double smooth(double t) {
		return t * t * (3 - 2 * t);
	}

	/** Smooth value noise in [0, 1] (hashed lattice values, eased trilinear blend). */
	static double noise(long seed, double x, double y, double z) {
		int x0 = Mth.floor(x), y0 = Mth.floor(y), z0 = Mth.floor(z);
		double fx = smooth(x - x0), fy = smooth(y - y0), fz = smooth(z - z0);
		double v000 = lattice(seed, x0, y0, z0), v100 = lattice(seed, x0 + 1, y0, z0);
		double v010 = lattice(seed, x0, y0 + 1, z0), v110 = lattice(seed, x0 + 1, y0 + 1, z0);
		double v001 = lattice(seed, x0, y0, z0 + 1), v101 = lattice(seed, x0 + 1, y0, z0 + 1);
		double v011 = lattice(seed, x0, y0 + 1, z0 + 1), v111 = lattice(seed, x0 + 1, y0 + 1, z0 + 1);
		double a = Mth.lerp(fx, v000, v100), b = Mth.lerp(fx, v010, v110);
		double c = Mth.lerp(fx, v001, v101), d = Mth.lerp(fx, v011, v111);
		return Mth.lerp(fz, Mth.lerp(fy, a, b), Mth.lerp(fy, c, d));
	}

	private static double lattice(long seed, int x, int y, int z) {
		long h = seed ^ (x * 0x632BE59BD9B4E019L) ^ (y * 0x8CB92BA72F3D8DD7L) ^ (z * 0xD6E8FEB86659FD93L);
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		h *= 0xC4CEB9FE1A85EC53L;
		h ^= h >>> 33;
		return (h >>> 11) * 0x1.0p-53;
	}
}
