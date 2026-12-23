package com.avatarbending.client.look;

/**
 * Loose pieces of ground (decision 139): little blocks wearing the pictures of what they broke off. They are thrown,
 * tumble, bounce off the ground and off walls, come to lie flat and sink away. The oldest make room when there are too many.
 */
public final class Rubble {
	private static final int MOST = 900;
	private static final float GRAVITY = 0.052f, TAU = 6.2831855f;

	private final double[] x = new double[MOST], y = new double[MOST], z = new double[MOST];
	private final double[] ox = new double[MOST], oy = new double[MOST], oz = new double[MOST];
	private final float[] vx = new float[MOST], vy = new float[MOST], vz = new float[MOST];
	private final float[] hx = new float[MOST], hy = new float[MOST], hz = new float[MOST];
	private final float[] turn = new float[MOST], was = new float[MOST], spin = new float[MOST], life = new float[MOST], light = new float[MOST];
	private final int[] age = new int[MOST], seed = new int[MOST];
	private final Stuff[] stuff = new Stuff[MOST];
	private int count, next, seeds;
	/** The share of the pieces that is really thrown (the player's effect quality). */
	public float share = 1f;

	public void clear() {
		count = 0;
		next = 0;
	}

	public int count() {
		return count;
	}

	/** Throws a piece with these half sizes; {@code life} in ticks. */
	public void add(Stuff what, double px, double py, double pz, double sx, double sy, double sz, float halfX, float halfY, float halfZ, float life) {
		seeds++;
		if (share < 1f && Rand.f(seeds, 12) > share) return;
		int i;
		if (count < MOST) i = count++;
		else {
			i = next;
			next = (next + 1) % MOST;
		}
		x[i] = ox[i] = px;
		y[i] = oy[i] = py;
		z[i] = oz[i] = pz;
		vx[i] = (float) sx;
		vy[i] = (float) sy;
		vz[i] = (float) sz;
		hx[i] = halfX;
		hy[i] = halfY;
		hz[i] = halfZ;
		seed[i] = Rand.i(seeds, 6) & 0x7FFF;
		turn[i] = was[i] = 0f;
		spin[i] = (0.18f + 0.30f * Rand.f(seed[i], 1)) * (Rand.f(seed[i], 2) < 0.5f ? -1f : 1f);
		this.life[i] = Math.max(4f, life);
		light[i] = -1f;
		age[i] = 0;
		stuff[i] = what;
	}

	/** A cube of it. */
	public void add(Stuff what, double px, double py, double pz, double sx, double sy, double sz, float half, float life) {
		int r = seeds + 1;
		add(what, px, py, pz, sx, sy, sz, half * Rand.in(r, 20, 0.8f, 1.25f), half * Rand.in(r, 21, 0.7f, 1.1f), half * Rand.in(r, 22, 0.8f, 1.25f), life);
	}

	public void tick(Ground ground) {
		for (int i = count - 1; i >= 0; i--) {
			if (++age[i] >= life[i]) {
				int last = --count;
				if (i != last) move(last, i);
				stuff[last] = null;
				if (next > count) next = 0;
				continue;
			}
			// a piece begins inside the ground it breaks out of: the air over it is what lights it (one that is dark may only
			// just have come out of there, so it looks again every tick)
			if (light[i] < 0.6f || (age[i] + i & 7) == 0) light[i] = Math.max(ground.light(x[i], y[i] + 0.2, z[i]), ground.light(x[i], y[i] + 1.2, z[i]));
			ox[i] = x[i];
			oy[i] = y[i];
			oz[i] = z[i];
			was[i] = turn[i];
			float low = Math.min(hy[i], Math.min(hx[i], hz[i]));
			vy[i] -= GRAVITY;
			vx[i] *= 0.985f;
			vy[i] *= 0.985f;
			vz[i] *= 0.985f;
			if (vx[i] * vx[i] + vz[i] * vz[i] > 1e-4f && ground.solid(x[i] + vx[i], y[i] + 0.05, z[i] + vz[i])) {
				vx[i] *= -0.3f;
				vz[i] *= -0.3f;
			}
			x[i] += vx[i];
			y[i] += vy[i];
			z[i] += vz[i];
			if (vy[i] < 0f && ground.solid(x[i], y[i] - low, z[i])) {
				double top = ground.floor(x[i], oy[i] + 0.1, z[i]);
				y[i] = Double.isNaN(top) ? oy[i] : top + low;
				vy[i] = vy[i] < -0.16f ? vy[i] * -0.34f : 0f;
				vx[i] *= 0.60f;
				vz[i] *= 0.60f;
				// it comes to lie on one of its sides
				float to = Math.round(turn[i] / TAU) * TAU, left = to - turn[i];
				spin[i] = vy[i] == 0f ? left * 0.45f : spin[i] * 0.6f;
			}
			turn[i] += spin[i];
		}
	}

	private void move(int from, int to) {
		x[to] = x[from];
		y[to] = y[from];
		z[to] = z[from];
		ox[to] = ox[from];
		oy[to] = oy[from];
		oz[to] = oz[from];
		vx[to] = vx[from];
		vy[to] = vy[from];
		vz[to] = vz[from];
		hx[to] = hx[from];
		hy[to] = hy[from];
		hz[to] = hz[from];
		turn[to] = turn[from];
		was[to] = was[from];
		spin[to] = spin[from];
		life[to] = life[from];
		light[to] = light[from];
		age[to] = age[from];
		seed[to] = seed[from];
		stuff[to] = stuff[from];
	}

	public void draw(Paint p, float partial, double camX, double camY, double camZ) {
		for (int i = 0; i < count; i++) {
			float t = age[i] + partial, left = Rand.clamp01((life[i] - t) / 7f);
			if (left <= 0.02f) continue;
			p.light = light[i] < 0f ? 1f : light[i];
			p.block(0, stuff[i], Ink.JADE, 0).seed(seed[i]);
			piece(p, (float) (ox[i] + (x[i] - ox[i]) * partial - camX), (float) (oy[i] + (y[i] - oy[i]) * partial - camY) - (1f - left) * hy[i],
					(float) (oz[i] + (z[i] - oz[i]) * partial - camZ), hx[i] * left, hy[i] * left, hz[i] * left, was[i] + (turn[i] - was[i]) * partial, seed[i]);
		}
	}

	private static final float[] AT = new float[12], UV = new float[8];
	private static final float[] R = new float[9];

	/**
	 * One small block with the pen as it is ({@link Paint#block}): its middle, half sizes, and how far it has turned about an
	 * axis of its own (after a turn on the spot, both from the seed). Its picture keeps the ground's pixels.
	 */
	public static void piece(Paint p, float x, float y, float z, float hx, float hy, float hz, float turn, int seed) {
		float a = Rand.f(seed, 3) * TAU, c = (float) Math.cos(a), s = (float) Math.sin(a), up = Rand.in(seed, 4, -0.5f, 0.5f), l = (float) Math.sqrt(1f + up * up);
		piece(p, x, y, z, hx, hy, hz, c / l, up / l, s / l, turn, Rand.f(seed, 5) * TAU, seed);
	}

	/** The same turned {@code turn} about the unit axis {@code (ax, ay, az)}, after {@code yaw} on the spot. */
	public static void piece(Paint p, float x, float y, float z, float hx, float hy, float hz, float ax, float ay, float az, float turn, float yaw, int seed) {
		float c = (float) Math.cos(turn), s = (float) Math.sin(turn), k = 1f - c, cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
		// the three edges: first turned on the spot, then about the axis
		for (int e = 0; e < 3; e++) {
			float vx = e == 0 ? cy : e == 2 ? sy : 0f, vy = e == 1 ? 1f : 0f, vz = e == 0 ? -sy : e == 2 ? cy : 0f, d = (ax * vx + ay * vy + az * vz) * k;
			R[e * 3] = vx * c + (ay * vz - az * vy) * s + ax * d;
			R[e * 3 + 1] = vy * c + (az * vx - ax * vz) * s + ay * d;
			R[e * 3 + 2] = vz * c + (ax * vy - ay * vx) * s + az * d;
		}
		float u = (Rand.i(seed, 7) & 7) / 16f, w = (Rand.i(seed, 8) & 7) / 16f;
		side(p, x, y, z, 1, 1f, hy, 0, hx, 2, hz, Stuff.TOP, u, w);
		side(p, x, y, z, 1, -1f, hy, 0, hx, 2, -hz, Stuff.UNDER, u, w);
		side(p, x, y, z, 2, 1f, hz, 0, hx, 1, -hy, Stuff.SIDE, u, 1f - 2f * hy);
		side(p, x, y, z, 2, -1f, hz, 0, -hx, 1, -hy, Stuff.SIDE, w, 1f - 2f * hy);
		side(p, x, y, z, 0, 1f, hx, 2, -hz, 1, -hy, Stuff.SIDE, u, 1f - 2f * hy);
		side(p, x, y, z, 0, -1f, hx, 2, hz, 1, -hy, Stuff.SIDE, w, 1f - 2f * hy);
	}

	/** One side: the edge it faces along ({@code n}), the edges to its right and down, and where its picture begins. */
	private static void side(Paint p, float x, float y, float z, int n, float sign, float out, int right, float hr, int down, float hd, int side, float u, float v) {
		float nx = R[n * 3] * sign, ny = R[n * 3 + 1] * sign, nz = R[n * 3 + 2] * sign;
		float mx = x + nx * out, my = y + ny * out, mz = z + nz * out;
		float rx = R[right * 3] * hr, ry = R[right * 3 + 1] * hr, rz = R[right * 3 + 2] * hr, dx = R[down * 3] * hd, dy = R[down * 3 + 1] * hd, dz = R[down * 3 + 2] * hd;
		corner(0, mx - rx + dx, my - ry + dy, mz - rz + dz, u, v);
		corner(1, mx + rx + dx, my + ry + dy, mz + rz + dz, u + 2f * Math.abs(hr), v);
		corner(2, mx + rx - dx, my + ry - dy, mz + rz - dz, u + 2f * Math.abs(hr), v + 2f * Math.abs(hd));
		corner(3, mx - rx - dx, my - ry - dy, mz - rz - dz, u, v + 2f * Math.abs(hd));
		p.tile(AT, UV, side, nx, ny, nz);
	}

	private static void corner(int i, float x, float y, float z, float u, float v) {
		AT[i * 3] = x;
		AT[i * 3 + 1] = y;
		AT[i * 3 + 2] = z;
		UV[i * 2] = u;
		UV[i * 2 + 1] = v;
	}
}
