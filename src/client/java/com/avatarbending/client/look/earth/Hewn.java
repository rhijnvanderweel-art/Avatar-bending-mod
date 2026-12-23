package com.avatarbending.client.look.earth;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stuff;

/**
 * Earth cut square (decision 139): the one shape all earthbending is made of, as in the owner's symbols. A body with a
 * square foot and cut corners, built up level by level like masonry: a cube with worn edges, a tall pillar with its cap, a
 * plate, a spike pointing down. Each level says how wide the body is there and what it is made of from there upwards; the
 * pictures of the blocks are laid over it as big as they are in the world.
 */
public final class Hewn {
	private static final int LEVELS = 24, RING = 8;
	/** How far down from the top the uppermost block's own picture reaches: just short of a block, so it never shows twice. */
	public static final float TURF = 0.94f;

	private final float[] y = new float[LEVELS], hx = new float[LEVELS], hz = new float[LEVELS], cut = new float[LEVELS];
	private final Stuff[] stuff = new Stuff[LEVELS];
	private final float[] px = new float[LEVELS * RING], py = new float[LEVELS * RING], pz = new float[LEVELS * RING];
	private final float[] at = new float[12], uv = new float[8];
	private int n, seed, pale;
	private boolean fine;
	private float rough, ou, ov, ow, mx, mz;

	/** Begins a body; {@code rough} is how far its corners may lie off the square, in blocks. */
	public Hewn start(int seed, float rough) {
		n = pale = 0;
		fine = false;
		this.seed = seed;
		this.rough = rough;
		ou = ov = ow = mx = mz = 0f;
		return this;
	}

	/** Lays the pictures out from this place in the body's own space, so they lie on the world's grid. */
	public Hewn grid(float u, float v, float w) {
		ou = u;
		ov = v;
		ow = w;
		return this;
	}

	/** Dressed stone, pale as in the symbols: its top (1), or all of it (2). */
	public Hewn pale(int how) {
		pale = how;
		return this;
	}

	/** A small thing seen close: its cracks are drawn twice as fine as the pictures of the blocks. */
	public Hewn fine() {
		fine = true;
		return this;
	}

	/** From here on the levels are this far off the middle: a leaning or stepped body. */
	public Hewn shift(float x, float z) {
		mx = x;
		mz = z;
		return this;
	}

	/** The next level up: how high, its half widths, how much is cut off its corners, and what it is made of above that. */
	public Hewn level(float y, float hx, float hz, float cut, Stuff stuff) {
		if (n >= LEVELS) return this;
		this.y[n] = y;
		this.hx[n] = Math.max(0f, hx);
		this.hz[n] = Math.max(0f, hz);
		this.cut[n] = Math.min(cut, Math.min(this.hx[n], this.hz[n]));
		this.stuff[n] = stuff;
		for (int j = 0; j < RING; j++) {
			// 0-1 east, 2-3 south, 4-5 west, 6-7 north; between them the cut corners
			int c = (j + 1) / 2 & 3;
			float sx = j < 2 || j == 7 || j == 2 ? 1f : -1f, sz = j >= 1 && j <= 4 ? 1f : -1f;
			float x = this.hx[n] - ((j & 3) >= 2 ? this.cut[n] : 0f), z = this.hz[n] - ((j & 3) < 2 ? this.cut[n] : 0f);
			int k = n * RING + j, r = seed + n * 4 + c;
			px[k] = mx + sx * Math.max(0f, x - rough * Rand.f(r, 1));
			pz[k] = mz + sz * Math.max(0f, z - rough * Rand.f(r, 2));
			py[k] = y + (n == 0 ? 0f : rough * 0.5f * Rand.s(r, 3));
		}
		n++;
		return this;
	}

	/**
	 * Draws it with its light as it is in the brush times {@code dim}. {@code heat} (0 to 3) is the light in its cracks, in
	 * the ink {@code glow}; {@code life} 1 whole to 0 crumbled.
	 */
	public void draw(Paint p, Ink glow, int heat, float dim, float life) {
		if (n < 2 || life <= 0.01f) return;
		for (int i = 0; i + 1 < n; i++) {
			// a narrow slanting band is a worn edge
			boolean edge = Math.abs(y[i + 1] - y[i]) < 0.16f && (Math.abs(hx[i + 1] - hx[i]) > 0.01f || Math.abs(hz[i + 1] - hz[i]) > 0.01f);
			for (int j = 0; j < RING; j++) {
				int a = i * RING + j, b = i * RING + (j + 1) % RING;
				pen(p, stuff[i], pale == 2 ? 3 : edge || (j & 1) == 1 && cut[i] < 0.14f ? 1 : 0, glow, heat, dim, life);
				quad(p, a, b, b + RING, a + RING, false);
			}
		}
		int t = (n - 1) * RING;
		pen(p, stuff[n - 2], pale > 0 ? 3 : 0, glow, heat, dim, life);
		cap(p, t, false);
		pen(p, stuff[0], pale == 2 ? 3 : 0, glow, heat, dim, life);
		cap(p, 0, true);
	}

	private void pen(Paint p, Stuff s, int form, Ink glow, int heat, float dim, float life) {
		float l = p.light * dim;
		p.block(form, s, glow, heat).grain(fine ? Paint.G32 : Paint.G16).seed(seed).tone(l, l, l).life(life);
	}

	private void cap(Paint p, int k, boolean under) {
		quad(p, k, k + 1, k + 2, k + 3, under);
		quad(p, k, k + 3, k + 4, k + 7, under);
		quad(p, k + 7, k + 4, k + 5, k + 6, under);
	}

	/** One side, its corners clockwise as seen from outside (or the other way round with {@code flip}). */
	private void quad(Paint p, int a, int b, int c, int d, boolean flip) {
		float ex = px[c] - px[a], ey = py[c] - py[a], ez = pz[c] - pz[a], fx = px[d] - px[b], fy = py[d] - py[b], fz = pz[d] - pz[b];
		float nx = fy * ez - fz * ey, ny = fz * ex - fx * ez, nz = fx * ey - fy * ex, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (l < 1e-6f) return;
		l = flip ? -1f / l : 1f / l;
		nx *= l;
		ny *= l;
		nz *= l;
		int side = ny > 0.6f ? Stuff.TOP : ny < -0.6f ? Stuff.UNDER : Stuff.SIDE;
		float hl = (float) Math.sqrt(nx * nx + nz * nz), hnx = hl < 1e-4f ? 0f : nx / hl, hnz = hl < 1e-4f ? 1f : nz / hl;
		boolean level = Math.abs(ny) > 0.85f;
		put(0, flip ? a : b, level, hnx, hnz);
		put(1, flip ? b : a, level, hnx, hnz);
		put(2, flip ? c : d, level, hnx, hnz);
		put(3, flip ? d : c, level, hnx, hnz);
		p.tile(at, uv, side, nx, ny, nz);
	}

	private void put(int i, int k, boolean level, float nx, float nz) {
		at[i * 3] = px[k];
		at[i * 3 + 1] = py[k];
		at[i * 3 + 2] = pz[k];
		float x = px[k] - ou, z = pz[k] - ow;
		uv[i * 2] = level ? x : x * nz - z * nx;
		uv[i * 2 + 1] = level ? -z : py[k] - ov;
	}

	// ------------------------------------------------------------------ the shapes everyone needs

	/** A cube with worn edges round the origin, {@code h} half a side; the turf (if any) of {@code top} is its uppermost block. */
	public Hewn cube(float h, float worn, Stuff top, Stuff body, int seed, float rough) {
		return block(h, h, h, worn, top, body, seed, rough);
	}

	/** The same with three sizes of its own. */
	public Hewn block(float hx, float hy, float hz, float worn, Stuff top, Stuff body, int seed, float rough) {
		start(seed, rough).grid(-hx, hy, -hz);
		level(-hy, hx - worn, hz - worn, worn * 1.4f, body);
		level(-hy + worn, hx, hz, worn * 1.6f, hy > 0.5f ? body : top);
		if (hy > 0.5f) level(hy - TURF, hx, hz, worn * 1.6f, top);
		level(hy - worn, hx, hz, worn * 1.6f, top);
		level(hy, hx - worn, hz - worn, worn * 1.4f, top);
		return this;
	}
}
