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
 *
 * <p>The wall is grown out of the open space (decision 135): every block touching an open one (by a face, an edge or a
 * corner, above and below too) is the wall's first layer, and every block within two of one is wall, so the tube is
 * closed and at least two blocks thick everywhere; the distance from the axis only adds to it, for the rough look.
 * Round 22's wall followed that distance alone, and where a ledge reached in sharply the wall at one angle missed the
 * open space at the next: about three shafts in a hundred were open to the rock round them somewhere (the world test caught
 * one at y -18, where a cave lay behind the gap). A layer's kinds are worked out once, for the whole box, when first
 * asked for ({@link #kind}).
 */
public final class ShaftShape {
	public static final int OUTSIDE = 0;
	/** Air: the shaft itself. */
	public static final int OPEN = 1;
	/** The first layer of rock round the shaft: where its lights and the element's stones go. */
	public static final int SKIN = 2;
	/** The rest of the wall: passage stone only, so the shaft is a closed tube. */
	public static final int SHELL = 3;

	/** How far from the axis the piece's box reaches, and the box's width. */
	private static final int HALF = 13, SIDE = 2 * HALF + 1;
	private static final boolean[] NONE = new boolean[SIDE * SIDE];

	final int cx, cz, top, bottom;
	final long seed;
	private final double radius, rough, chamber, ledge, wobble, shell, throatRadius, maxRadius;
	private final int collar, flare, throat;
	/** Per layer ({@code y - bottom}): which columns of the box are open, and every column's kind; made when first needed. */
	private final boolean[][] open;
	private final byte[][] kinds;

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
		this.open = new boolean[Math.max(0, top - bottom + 1)][];
		this.kinds = new byte[Math.max(0, top - bottom + 1)][];
	}

	/** How far from the axis the piece's box reaches. */
	public static int halfWidth() {
		return HALF;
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
		int dx = x - cx, dz = z - cz;
		if (y > top || y < bottom || Math.abs(dx) > HALF || Math.abs(dz) > HALF) return OUTSIDE;
		return kinds(y)[index(dx, dz)];
	}

	private static int index(int dx, int dz) {
		return (dx + HALF) * SIDE + dz + HALF;
	}

	/**
	 * The kinds of a layer: open where the shaft is; the first layer of wall wherever an open block touches (a face, an
	 * edge or a corner away, in this layer or the next ones up and down); then the wall the distance from the axis gives;
	 * then wall wherever an open block is within two, so no gap is ever left.
	 */
	private synchronized byte[] kinds(int y) {
		byte[] k = kinds[y - bottom];
		if (k != null) return k;
		k = new byte[SIDE * SIDE];
		boolean inCollar = top - y < collar;
		double ax = inCollar ? 0 : axisX(y), az = inCollar ? 0 : axisZ(y);
		boolean[] here = open(y);
		for (int dx = -HALF; dx <= HALF; dx++) {
			for (int dz = -HALF; dz <= HALF; dz++) {
				int i = index(dx, dz);
				int kind;
				if (here[i]) kind = OPEN;
				else if (near(dx, y, dz, 1)) kind = SKIN;
				else {
					kind = radial(dx, y, dz, ax, az, inCollar);
					if (kind == OUTSIDE && near(dx, y, dz, 2)) kind = SHELL;
				}
				k[i] = (byte) kind;
			}
		}
		kinds[y - bottom] = k;
		return k;
	}

	/** Whether an open block lies within {@code reach} of the column (dx, dz) at y, in every direction. */
	private boolean near(int dx, int y, int dz, int reach) {
		int x0 = Math.max(-HALF, dx - reach), x1 = Math.min(HALF, dx + reach);
		int z0 = Math.max(-HALF, dz - reach), z1 = Math.min(HALF, dz + reach);
		for (int yy = y - reach; yy <= y + reach; yy++) {
			boolean[] g = open(yy);
			if (g == NONE) continue;
			for (int ex = x0; ex <= x1; ex++) {
				for (int ez = z0; ez <= z1; ez++) {
					if (g[index(ex, ez)]) return true;
				}
			}
		}
		return false;
	}

	/** Which columns of the box are open at y: the collar's 3 x 3, else the falling column and all inside the wall. */
	private boolean[] open(int y) {
		if (y > top || y < bottom) return NONE;
		boolean[] g = open[y - bottom];
		if (g != null) return g;
		g = new boolean[SIDE * SIDE];
		boolean inCollar = top - y < collar;
		double ax = inCollar ? 0 : axisX(y), az = inCollar ? 0 : axisZ(y);
		for (int dx = -HALF; dx <= HALF; dx++) {
			for (int dz = -HALF; dz <= HALF; dz++) {
				if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
					g[index(dx, dz)] = true;
					continue;
				}
				if (inCollar) continue;
				double px = dx - ax, pz = dz - az;
				double dist = Math.sqrt(px * px + pz * pz);
				if (dist < maxRadius && dist < wall(y, Math.atan2(pz, px))) g[index(dx, dz)] = true;
			}
		}
		open[y - bottom] = g;
		return g;
	}

	/** The wall by the distance from the axis alone (the collar's by its square): the rough look. */
	private int radial(int dx, int y, int dz, double ax, double az, boolean inCollar) {
		if (inCollar) {
			int cheb = Math.max(Math.abs(dx), Math.abs(dz));
			return cheb == 2 ? SKIN : cheb == 3 ? SHELL : OUTSIDE;
		}
		double px = dx - ax, pz = dz - az;
		double dist = Math.sqrt(px * px + pz * pz);
		if (dist >= maxRadius + Math.max(1, shell)) return OUTSIDE;
		double r = wall(y, Math.atan2(pz, px));
		return dist < r + 1 ? SKIN : dist < r + shell ? SHELL : OUTSIDE;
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
