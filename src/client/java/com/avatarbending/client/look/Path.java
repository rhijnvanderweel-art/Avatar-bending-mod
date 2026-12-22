package com.avatarbending.client.look;

import org.joml.Vector3f;

/**
 * A line through space that a look is drawn along (decision 139): points, how far along each lies, the way it runs and a
 * steady pair of side directions that never flip (so a tube or a ribbon does not twist where the line bends).
 */
public final class Path {
	public static final int MAX = 96;

	public final float[] x = new float[MAX], y = new float[MAX], z = new float[MAX];
	/** Blocks from the start. */
	public final float[] at = new float[MAX];
	public final float[] tx = new float[MAX], ty = new float[MAX], tz = new float[MAX];
	/** One side direction ... */
	public final float[] nx = new float[MAX], ny = new float[MAX], nz = new float[MAX];
	/** ... and the other. */
	public final float[] bx = new float[MAX], by = new float[MAX], bz = new float[MAX];
	public int size;

	public Path clear() {
		size = 0;
		return this;
	}

	public Path add(float px, float py, float pz) {
		if (size < MAX) {
			x[size] = px;
			y[size] = py;
			z[size] = pz;
			size++;
		}
		return this;
	}

	public Path add(Vector3f p) {
		return add(p.x, p.y, p.z);
	}

	/** A straight line of {@code steps} pieces. */
	public Path line(float ax, float ay, float az, float bx, float by, float bz, int steps) {
		clear();
		for (int i = 0; i <= steps; i++) {
			float f = i / (float) steps;
			add(ax + (bx - ax) * f, ay + (by - ay) * f, az + (bz - az) * f);
		}
		return done();
	}

	/** A bend from a to b pulled towards c on the way. */
	public Path bend(Vector3f a, Vector3f c, Vector3f b, int steps) {
		clear();
		for (int i = 0; i <= steps; i++) {
			float f = i / (float) steps, g = 1f - f;
			float ka = g * g, kc = 2f * g * f, kb = f * f;
			add(a.x * ka + c.x * kc + b.x * kb, a.y * ka + c.y * kc + b.y * kb, a.z * ka + c.z * kc + b.z * kb);
		}
		return done();
	}

	/** A smooth line through the given points, {@code per} pieces between each two. */
	public Path through(Vector3f[] p, int count, int per) {
		clear();
		for (int k = 0; k < count - 1; k++) {
			Vector3f a = p[Math.max(0, k - 1)], b = p[k], c = p[k + 1], d = p[Math.min(count - 1, k + 2)];
			for (int i = k == 0 ? 0 : 1; i <= per; i++) {
				float t = i / (float) per, t2 = t * t, t3 = t2 * t;
				add(0.5f * (2 * b.x + (c.x - a.x) * t + (2 * a.x - 5 * b.x + 4 * c.x - d.x) * t2 + (3 * b.x - a.x - 3 * c.x + d.x) * t3),
						0.5f * (2 * b.y + (c.y - a.y) * t + (2 * a.y - 5 * b.y + 4 * c.y - d.y) * t2 + (3 * b.y - a.y - 3 * c.y + d.y) * t3),
						0.5f * (2 * b.z + (c.z - a.z) * t + (2 * a.z - 5 * b.z + 4 * c.z - d.z) * t2 + (3 * b.z - a.z - 3 * c.z + d.z) * t3));
			}
		}
		return done();
	}

	/** Works out lengths, directions and sides; call after the last point. */
	public Path done() {
		if (size == 0) return this;
		at[0] = 0f;
		for (int i = 0; i < size; i++) {
			int a = Math.max(0, i - 1), b = Math.min(size - 1, i + 1);
			float dx = x[b] - x[a], dy = y[b] - y[a], dz = z[b] - z[a];
			float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			if (l < 1e-6f) {
				tx[i] = i > 0 ? tx[i - 1] : 0f;
				ty[i] = i > 0 ? ty[i - 1] : 1f;
				tz[i] = i > 0 ? tz[i - 1] : 0f;
			} else {
				tx[i] = dx / l;
				ty[i] = dy / l;
				tz[i] = dz / l;
			}
			if (i > 0) at[i] = at[i - 1] + (float) Math.sqrt(sq(x[i] - x[i - 1]) + sq(y[i] - y[i - 1]) + sq(z[i] - z[i - 1]));
		}
		// the first side: level where the line allows it
		float sx = tz[0], sy = 0f, sz = -tx[0];
		if (sx * sx + sz * sz < 1e-4f) sx = 1f;
		side(0, sx, sy, sz);
		for (int i = 1; i < size; i++) side(i, nx[i - 1], ny[i - 1], nz[i - 1]);
		return this;
	}

	/** Carries a side direction to point i: made square to the line there. */
	private void side(int i, float sx, float sy, float sz) {
		float d = sx * tx[i] + sy * ty[i] + sz * tz[i];
		sx -= d * tx[i];
		sy -= d * ty[i];
		sz -= d * tz[i];
		float l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (l < 1e-5f) {
			sx = Math.abs(ty[i]) > 0.9f ? 1f : 0f;
			sy = Math.abs(ty[i]) > 0.9f ? 0f : 1f;
			sz = 0f;
			d = sx * tx[i] + sy * ty[i];
			sx -= d * tx[i];
			sy -= d * ty[i];
			sz -= d * tz[i];
			l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		}
		nx[i] = sx / l;
		ny[i] = sy / l;
		nz[i] = sz / l;
		bx[i] = ty[i] * nz[i] - tz[i] * ny[i];
		by[i] = tz[i] * nx[i] - tx[i] * nz[i];
		bz[i] = tx[i] * ny[i] - ty[i] * nx[i];
	}

	public float length() {
		return size == 0 ? 0f : at[size - 1];
	}

	/** The point {@code f} (0 to 1) of the way along. */
	public Vector3f point(float f, Vector3f out) {
		float d = f * length();
		int i = 1;
		while (i < size - 1 && at[i] < d) i++;
		if (size < 2) return out.set(x[0], y[0], z[0]);
		float k = at[i] - at[i - 1] < 1e-6f ? 0f : (d - at[i - 1]) / (at[i] - at[i - 1]);
		return out.set(x[i - 1] + (x[i] - x[i - 1]) * k, y[i - 1] + (y[i] - y[i - 1]) * k, z[i - 1] + (z[i] - z[i - 1]) * k);
	}

	private static float sq(float v) {
		return v * v;
	}
}
