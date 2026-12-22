package com.avatarbending.client.look;

/**
 * A mark laid over the ground block by block (decision 139): the top of every block round a place and the faces where the
 * ground steps up or down, each showing its piece of one picture. So cracks run on over uneven ground, down a step and up
 * the next, on the blocks' own pixels. The heights are looked up once, when the mark is made.
 */
public final class Decal {
	/** Ground this much higher is a wall; the mark ends there. */
	private static final double WALL = 2.05;
	private static final float LIFT = 0.02f;

	private final int x0, z0, across, deep;
	/** Where the picture's middle is: on a sixteenth of a block, so its pixels are the blocks' own. */
	private final double cx, cz;
	private final double x, z;
	/** The ground's height over the mark's own, per column; NaN where there is none. */
	private final float[] top;
	private final float[] at = new float[12], uv = new float[8];

	public Decal(Ground ground, double x, double y, double z, float reach) {
		this.x = x;
		this.z = z;
		cx = Math.floor(x * 16.0) / 16.0;
		cz = Math.floor(z * 16.0) / 16.0;
		x0 = (int) Math.floor(cx - reach);
		z0 = (int) Math.floor(cz - reach);
		across = (int) Math.floor(cx + reach) - x0 + 1;
		deep = (int) Math.floor(cz + reach) - z0 + 1;
		top = new float[across * deep];
		for (int i = 0; i < across; i++) {
			for (int j = 0; j < deep; j++) {
				double f = far(i, j) > reach ? Double.NaN : ground.floor(x0 + i + 0.5, y + WALL, z0 + j + 0.5);
				top[i * deep + j] = Double.isNaN(f) || f - y > WALL ? Float.NaN : (float) (f - y);
			}
		}
	}

	/** How far the nearest corner of a column is from the middle. */
	private double far(int i, int j) {
		double dx = Math.max(0, Math.max(x0 + i - cx, cx - (x0 + i + 1))), dz = Math.max(0, Math.max(z0 + j - cz, cz - (z0 + j + 1)));
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** The ground's height over the mark's own at a place (blocks from its middle), or NaN. */
	public float top(float u, float v) {
		int i = (int) Math.floor(cx + u) - x0, j = (int) Math.floor(cz + v) - z0;
		return i < 0 || j < 0 || i >= across || j >= deep ? Float.NaN : top[i * deep + j];
	}

	/**
	 * Draws it with the pen as it is (a form of the mark shader that reads its place in blocks): the mark's own place lies
	 * at {@code (ox, oy, oz)}, the picture is {@code reach} blocks in radius and so far shown out to {@code shown}.
	 */
	public void draw(Paint p, float ox, float oy, float oz, float reach, float shown) {
		for (int i = 0; i < across; i++) {
			for (int j = 0; j < deep; j++) {
				float h = top[i * deep + j];
				if (Float.isNaN(h) || far(i, j) > shown) continue;
				float u = (float) (x0 + i - cx), v = (float) (z0 + j - cz), px = ox + (float) (x0 + i - x), pz = oz + (float) (z0 + j - z), y = oy + h + LIFT;
				corner(0, px, y, pz, u, v);
				corner(1, px, y, pz + 1f, u, v + 1f);
				corner(2, px + 1f, y, pz + 1f, u + 1f, v + 1f);
				corner(3, px + 1f, y, pz, u + 1f, v);
				p.patch(at, uv, reach, 0f, 1f, 0f);
				if (i + 1 < across) step(p, px + 1f, pz, px + 1f, pz + 1f, u + 1f, v, u + 1f, v + 1f, oy, h, top[(i + 1) * deep + j], reach, 1f, 0f);
				if (j + 1 < deep) step(p, px, pz + 1f, px + 1f, pz + 1f, u, v + 1f, u + 1f, v + 1f, oy, h, top[i * deep + j + 1], reach, 0f, 1f);
			}
		}
	}

	/** The face between two columns of different heights, on its open side. */
	private void step(Paint p, float ax, float az, float bx, float bz, float au, float av, float bu, float bv, float oy, float h, float h2, float reach, float nx, float nz) {
		if (Float.isNaN(h2) || Math.abs(h - h2) < 0.03f) return;
		float side = h > h2 ? LIFT : -LIFT, lo = oy + Math.min(h, h2) + LIFT, hi = oy + Math.max(h, h2) + LIFT, n = Math.signum(side);
		ax += nx * side;
		bx += nx * side;
		az += nz * side;
		bz += nz * side;
		corner(0, ax, lo, az, au, av);
		corner(1, bx, lo, bz, bu, bv);
		corner(2, bx, hi, bz, bu, bv);
		corner(3, ax, hi, az, au, av);
		p.patch(at, uv, reach, nx * n, 0f, nz * n);
	}

	private void corner(int k, float px, float py, float pz, float u, float v) {
		at[k * 3] = px;
		at[k * 3 + 1] = py;
		at[k * 3 + 2] = pz;
		uv[k * 2] = u;
		uv[k * 2 + 1] = v;
	}
}
