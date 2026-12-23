package com.avatarbending.client.look.earth;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Decal;
import com.avatarbending.client.look.Ground;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Rift;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.look.air.Breeze;

/**
 * Stone Wall (decision 139): the ground shoots up in square pillars side by side, turf still on them, then soil, rock at
 * the foot, the middle one first and highest, as in its symbol. Light flashes in their cracks and a cream stroke sweeps
 * past their feet. Pushed, the pillars slide off with a bow wave of dust and loose blocks; when the wall comes down, every
 * block that goes breaks into pieces.
 */
public final class Wall {
	private static final Hewn STONE = new Hewn();
	private static final Path LINE = new Path();

	private Wall() {
	}

	/**
	 * A square pillar cut out of the ground, standing at {@code (x, y, z)} from {@code low} up to {@code top}: rock at its
	 * foot, soil from {@code deep} blocks under the top, the ground's own top on it and a capstone wider by {@code cap}.
	 * {@code cut} is how much its corners are cut off.
	 */
	static void pillar(Paint p, float x, float y, float z, float low, float top, float hx, float hz, float cut, float deep, float cap, Soil soil, int heat, float life, int seed) {
		pillar(p, x, y, z, low, top, hx, hz, cut, deep, cap, soil, heat, life, seed, 0);
	}

	/** The same, its top (1) or all of it (2) dressed pale as in the symbols. */
	static void pillar(Paint p, float x, float y, float z, float low, float top, float hx, float hz, float cut, float deep, float cap, Soil soil, int heat, float life, int seed, int pale) {
		if (top - low < 0.04f) return;
		Paint.Move m = p.move(x, y, z);
		float r = top - deep, t = top - Hewn.TURF, c = top - 0.30f;
		STONE.start(seed, 0.018f).grid(-0.5f, top, -0.5f).pale(pale);
		if (r > low + 0.12f) {
			STONE.level(low, hx + 0.030f, hz + 0.030f, cut, soil.rock());
			// a groove where one course of stone lies on the next
			float g = low + (r - low) * Rand.in(seed, 40, 0.40f, 0.62f);
			if (r - low > 0.9f) {
				STONE.level(g - 0.05f, hx + 0.030f, hz + 0.030f, cut, soil.rock()).level(g, hx - 0.012f, hz - 0.012f, cut, soil.rock()).level(g + 0.05f, hx + 0.022f, hz + 0.022f, cut, soil.rock());
			}
			STONE.level(r - 0.06f, hx + 0.026f, hz + 0.026f, cut, soil.rock()).level(r, hx - 0.012f, hz - 0.012f, cut, soil.body());
		} else STONE.level(low, hx - 0.012f, hz - 0.012f, cut, t > low ? soil.body() : soil.top());
		if (t > low && t > r) STONE.level(t, hx - 0.012f, hz - 0.012f, cut, soil.top());
		if (c - 0.05f > low) STONE.level(c - 0.05f, hx - 0.010f, hz - 0.010f, cut, soil.top()).level(c, hx + cap, hz + cap, cut * 1.3f, soil.top());
		if (top - 0.06f > low) STONE.level(top - 0.06f, hx + cap, hz + cap, cut * 1.3f, soil.top());
		STONE.level(top, hx + cap - 0.055f, hz + cap - 0.055f, cut * 1.1f, soil.top());
		STONE.draw(p, Ink.JADE, heat, 1f, life);
		m.back();
	}

	/** One pillar of the wall, at the middle of its foot. */
	public static final class Column extends Act {
		/** Just so much wider than its real blocks that these stay inside its cut corners. */
		private static final float HALF = 0.57f, CUT = 0.13f;

		private final int high;
		private final float over, deep, rise;
		private final Soil soil;
		private final Cells cells;
		/** The real blocks that stand: from {@code low} up to just under {@code left}. */
		private int low, left;
		/** Where it was a tick ago and is now: its height, and how far it has been pushed. */
		private float was, now;
		private int wx, wy, wz, px, py, pz, dirX, dirZ;

		/** {@code off} is how many blocks it stands from the wall's middle, {@code high} how many blocks it is made of. */
		public Column(int high, float off, Soil soil, Cells cells, int seed) {
			this.high = high;
			this.soil = soil;
			this.cells = cells;
			this.seed = Math.max(1, seed);
			over = Math.max(0.05f, 0.58f - 0.21f * off) + 0.07f * Rand.f(seed, 1);
			deep = Rand.in(seed, 2, 2.0f, 2.75f);
			rise = 4f + 1.1f * off;
			life = 900f;
		}

		/** From now on it slides off this way, a block for every step its real blocks take. */
		public void push(int dx, int dz) {
			dirX = dx;
			dirZ = dz;
		}

		/** Where it stands now. */
		public boolean standsAt(double bx, double by, double bz) {
			return Math.abs(x + px - bx) < 0.6 && Math.abs(z + pz - bz) < 0.6 && Math.abs(y + py - by) < 1.6;
		}

		@Override
		public void tick(Stage s) {
			was = now;
			wx = px;
			wy = py;
			wz = pz;
			if (age <= high + 5) {
				if (age == 1) {
					Grit.dust(s, x, y + 0.1, z, soil.dust(), 5, 0.5f, 0.09f, 0.035f, 0.27f, 20);
					Grit.blocks(s, x, y, z, soil, 5, 0.6f, 0.10f, 0.30f, 0.11f, 26);
				}
				left = high;
				now = high;
				// its blocks come up a row a tick: until they all had their chance it stands as it was meant
				if (age < high + 5) return;
			}
			if (dirX != 0 || dirZ != 0) {
				for (int k = 0; k < 3 && !stands() && step(); k++) {
				}
				slide(s);
			}
			int from = -1, to = 0;
			for (int i = 0; i < high; i++) {
				if (!cells.stands(px, py + i, pz)) continue;
				if (from < 0) from = i;
				to = i + 1;
			}
			for (int i = low; i < left; i++) {
				if (from < 0 || i < from || i >= to) crumble(s, i);
			}
			if (from < 0) {
				life = age;
				return;
			}
			low = from;
			left = to;
			now = to;
		}

		@Override
		protected float light(Ground ground) {
			return beside(ground, x + px, y + py, z + pz, 1, high + 0.5);
		}

		private boolean stands() {
			for (int i = 0; i < high; i++) {
				if (cells.stands(px, py + i, pz)) return true;
			}
			return false;
		}

		/** Its real blocks have moved on: after them, up to one block higher or lower. */
		private boolean step() {
			int nx = px + dirX, nz = pz + dirZ;
			// the ground it stands on is solid too: its highest block tells where its foot is now
			for (int dy = 1; dy >= -2; dy--) {
				int up = dy == -2 ? 0 : dy;
				if (!cells.stands(nx, py + up + left - 1, nz) || dy > -2 && cells.stands(nx, py + up + left, nz)) continue;
				px = nx;
				pz = nz;
				py += up;
				return true;
			}
			return false;
		}

		private void slide(Stage s) {
			int q = s.seed();
			double fx = x + px + dirX * 0.8, fz = z + pz + dirZ * 0.8;
			for (int i = 0; i < 2; i++) {
				double a = Rand.s(q, i) * 0.55;
				s.motes.add(Motes.Kind.DUST, Ink.DUST, Breeze.pale(soil.dust()), fx - dirZ * a, y + py + 0.2, fz + dirX * a, dirX * 0.30 + Rand.s(q, i + 4) * 0.06, 0.05, dirZ * 0.30 + Rand.s(q, i + 6) * 0.06,
						Rand.in(q, i + 8, 0.24f, 0.42f), 17);
			}
			double b = Rand.s(q, 12) * 0.5;
			s.rubble.add(soil.piece(Rand.f(q, 13)), fx - dirZ * b, y + py + 0.2, fz + dirX * b, dirX * 0.42 + Rand.s(q, 14) * 0.10, 0.16 + 0.14 * Rand.f(q, 15), dirZ * 0.42 + Rand.s(q, 16) * 0.10, 0.10f, 22);
		}

		/** One of its blocks has gone: it breaks to pieces. */
		private void crumble(Stage s, int i) {
			double cx = x + px, cy = y + py + i + 0.5, cz = z + pz;
			for (int k = 0; k < 5; k++) {
				int q = s.seed();
				float h = i == high - 1 ? 0.1f : i + 1 > high - deep ? 0.5f : 0.9f;
				s.rubble.add(soil.piece(k == 0 ? h : h * 0.6f + 0.4f * Rand.f(q, 0)), cx + Rand.s(q, 1) * 0.35, cy + Rand.s(q, 2) * 0.35, cz + Rand.s(q, 3) * 0.35, Rand.s(q, 4) * 0.09 + dirX * 0.12, 0.05 + 0.10 * Rand.f(q, 5),
						Rand.s(q, 6) * 0.09 + dirZ * 0.12, Rand.in(q, 7, 0.12f, 0.23f), 26 + 14 * Rand.f(q, 8));
			}
			Grit.dust(s, cx, cy, cz, soil.dust(), 2, 0.4f, 0.06f, 0.02f, 0.30f, 20);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float part = Rand.clamp01(t - age), k = (t + 0.4f) / rise;
			float top = k < 1f ? (high + over) * Rand.back(k) : Rand.lerp(was, now, part) + (left == high ? over : 0f);
			int heat = t < 6f ? 3 : t < 12f ? 2 : t < 18f || dirX != 0 || dirZ != 0 ? 1 : 0;
			// pushed, it is drawn from where it smoothly is up to where its real blocks already are
			float back = 1f - part, bx = (wx - px) * back, bz = (wz - pz) * back, by = (wy - py) * back;
			pillar(p, ox + px + bx * 0.5f, oy + py + by, oz + pz + bz * 0.5f, low == 0 ? -0.02f : low, top, HALF + Math.abs(bx) * 0.5f, HALF + Math.abs(bz) * 0.5f, CUT, deep, 0.05f, soil, heat, 1f, seed);
		}
	}

	/** The wall as a whole, at the middle of its foot: the ground cracks along it and a cream stroke sweeps past on each side. */
	public static final class Sweep extends Act {
		private final float dx, dz, half;
		private Decal ground;

		/** {@code (dx, dz)} is the way its bender looks, {@code wide} the wall's width. */
		public Sweep(float dx, float dz, float wide) {
			float l = Math.max(1e-4f, (float) Math.sqrt(dx * dx + dz * dz));
			this.dx = dx / l;
			this.dz = dz / l;
			half = wide * 0.5f;
			life = 40f;
		}

		@Override
		public void tick(Stage s) {
			// its lowest row may stand there already: the cracks run on under it
			if (age == 1) ground = new Decal(new Bare(s.ground, y, (px, pz) -> Math.abs((px - x) * dx + (pz - z) * dz) < 1.1 && Math.abs((pz - z) * dx - (px - x) * dz) < half + 0.6), x, y, z, half + 1.6f);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (ground != null) {
				float reach = half + 1.6f, spread = Rand.out((t + 0.5f) / 6f, 2f);
				p.use(Layer.MARK, Rift.FORM, Ink.JADE).grain(Paint.G16).seed(seed).tone(p.light, spread, 1f - Rand.smooth(8f, 24f, t)).life(1f - Rand.smooth(0.7f, 1f, t / life));
				ground.draw(p, ox, oy, oz, reach, reach * spread);
			}
			for (int side = -1; side <= 1; side += 2) arc(p, ox, oy, oz, side, t - 1.5f);
			if (t > 3f && t < 9f) Grit.star(p, ox - dx * 0.75f, oy + 4.1f, oz - dz * 0.75f, Rand.hump((t - 3f) / 6f, 0.35f) * 0.75f);
		}

		/** The stroke along the feet on one side ({@code side} -1 the bender's), from one end of the wall to the other and up in a curl. */
		private void arc(Paint p, float ox, float oy, float oz, int side, float t) {
			float head = Rand.out(t / 8f, 1.8f), tail = Rand.smooth(5f, 15f, t);
			if (t <= 0f || head - tail < 0.04f) return;
			float rx = -dz * side, rz = dx * side, long_ = half + 0.75f;
			LINE.clear();
			for (int i = 0; i <= 26; i++) {
				float a = Rand.lerp(tail, head, i / 26f) * 2f - 1f, out = 0.80f + 0.62f * (float) Math.cos(a * 1.35f), up = 0.16f + 0.16f * (a + 1f) * (a + 1f) * 0.5f;
				LINE.add(ox + rx * a * long_ + dx * side * out, oy + up, oz + rz * a * long_ + dz * side * out);
			}
			int e = LINE.size - 1;
			float ax = LINE.x[e] - LINE.x[e - 1], ay = LINE.y[e] - LINE.y[e - 1], az = LINE.z[e] - LINE.z[e - 1], l = 1f / Math.max(1e-4f, (float) Math.sqrt(ax * ax + ay * ay + az * az));
			if (head > 0.55f) Breeze.curl(LINE, ax * l, ay * l, az * l, 0f, 1f, 0f, 0.30f * Rand.smooth(0.55f, 1f, head), 1.15f, 16);
			LINE.done();
			Grit.stroke(p, LINE, 0.12f, 0.95f, 1f - Rand.smooth(10f, 16f, t), seed + side);
		}
	}
}
