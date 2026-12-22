package com.avatarbending.client.look;

/**
 * Cut crystals (decision 139): a few flat sides that swell from a narrow foot and run out into a point, no two the same.
 * Spikes of ice, shards, and whatever else is cut rather than grown.
 */
public final class Crystal {
	private static final float[] Q = new float[12];

	private Crystal() {
	}

	/** A crystal from its foot along {@code (dx, dy, dz)} to its point; {@code radius} at its widest, {@code sides} flat sides. */
	public static void draw(Paint p, float x, float y, float z, float dx, float dy, float dz, float radius, int sides, int seed) {
		draw(p, x, y, z, dx, dy, dz, radius, sides, seed, 0.45f, 0.32f);
	}

	/** The same with the foot's width ({@code foot}, a share of the widest) and where along it is widest ({@code waist}). */
	public static void draw(Paint p, float x, float y, float z, float dx, float dy, float dz, float radius, int sides, int seed, float foot, float waist) {
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1e-4f || radius < 1e-4f) return;
		float tx = dx / len, ty = dy / len, tz = dz / len;
		float nx = tz, ny = 0f, nz = -tx;
		float l = (float) Math.sqrt(nx * nx + nz * nz);
		if (l < 1e-3f) {
			nx = 1f;
			nz = 0f;
			l = 1f;
		}
		nx /= l;
		nz /= l;
		float bx = ty * nz - tz * ny, by = tz * nx - tx * nz, bz = tx * ny - ty * nx;
		float[] c = new float[sides + 1], s = new float[sides + 1], r = new float[sides + 1], h = new float[sides + 1];
		float turn = Rand.f(seed, 0) * 6.2831855f;
		for (int j = 0; j < sides; j++) {
			float a = turn + (j + Rand.s(seed, j + 1) * 0.22f) / sides * 6.2831855f;
			c[j] = (float) Math.cos(a);
			s[j] = (float) Math.sin(a);
			r[j] = radius * Rand.in(seed, j + 20, 0.78f, 1.12f);
			h[j] = waist + Rand.s(seed, j + 40) * 0.10f;
		}
		c[sides] = c[0];
		s[sides] = s[0];
		r[sides] = r[0];
		h[sides] = h[0];
		// the point leans a little to one side
		float px = x + dx + (nx * Rand.s(seed, 60) + bx * Rand.s(seed, 61)) * radius * 0.35f, py = y + dy + by * Rand.s(seed, 61) * radius * 0.35f,
				pz = z + dz + (nz * Rand.s(seed, 60) + bz * Rand.s(seed, 61)) * radius * 0.35f;
		for (int j = 0; j < sides; j++) {
			float w = (r[j] + r[j + 1]) * 0.5f * (float) Math.sin(Math.PI / sides);
			// foot to waist
			put(0, x, y, z, nx, ny, nz, bx, by, bz, tx, ty, tz, c[j] * r[j] * foot, s[j] * r[j] * foot, 0f);
			put(1, x, y, z, nx, ny, nz, bx, by, bz, tx, ty, tz, c[j + 1] * r[j + 1] * foot, s[j + 1] * r[j + 1] * foot, 0f);
			put(2, x, y, z, nx, ny, nz, bx, by, bz, tx, ty, tz, c[j + 1] * r[j + 1], s[j + 1] * r[j + 1], h[j + 1] * len);
			put(3, x, y, z, nx, ny, nz, bx, by, bz, tx, ty, tz, c[j] * r[j], s[j] * r[j], h[j] * len);
			p.facet(Q, w * foot, w, 0f, waist * len, len);
			// waist to point
			System.arraycopy(Q, 9, Q, 0, 3);
			float ax = Q[6], ay = Q[7], az = Q[8];
			Q[3] = ax;
			Q[4] = ay;
			Q[5] = az;
			Q[6] = Q[9] = px;
			Q[7] = Q[10] = py;
			Q[8] = Q[11] = pz;
			p.facet(Q, w, 0.002f, waist * len, len, len);
		}
	}

	private static void put(int k, float x, float y, float z, float nx, float ny, float nz, float bx, float by, float bz, float tx, float ty, float tz,
			float a, float b, float h) {
		Q[k * 3] = x + nx * a + bx * b + tx * h;
		Q[k * 3 + 1] = y + ny * a + by * b + ty * h;
		Q[k * 3 + 2] = z + nz * a + bz * b + tz * h;
	}
}
