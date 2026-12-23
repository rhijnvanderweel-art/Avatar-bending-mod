package com.avatarbending.client.look.earth;

import org.joml.Matrix4f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ground;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Rubble;
import com.avatarbending.client.look.Stage;

/**
 * Rising Pillar (decision 139): one great square pillar grows under its bender, course on course, a wide capstone under
 * their feet, a cream stroke running up its edge and an amber one beside it, small blocks floating along, as in its
 * symbol. Once it stands it settles into the plain stone the server left there. Looking ahead it is a bridge: square
 * stones swing up out of nothing and click into place one after the other.
 */
public final class Pillar extends Act {
	private static final Hewn STONE = new Hewn();
	private static final Matrix4f TURN = new Matrix4f();
	private static final Path LINE = new Path();
	/** How much of it below its top is still being bent; under that it is plain stone already. */
	private static final float FRESH = 11f;

	private final Soil soil;
	private final Cells cells;
	private int top, before, still;

	/** It stands at the middle of its two by two blocks, on the ground; {@code cells} counts from there. */
	public Pillar(Soil soil, Cells cells) {
		this.soil = soil;
		this.cells = cells;
		life = 2000f;
	}

	/** True when it is the pillar standing here. */
	public boolean standsAt(double bx, double by, double bz) {
		return Math.abs(x - bx) < 1.1 && Math.abs(z - bz) < 1.1 && Math.abs(y - by) < 1.5;
	}

	/** True for a body {@code wide} blocks across that the stone is carrying up: it stands on it, or trails behind inside it. */
	public boolean carries(double px, double py, double pz, double wide) {
		double r = 0.99 + wide * 0.5;
		return top > 0 && still < 12 && Math.abs(px - x) < r && Math.abs(pz - z) < r && py > y - 1.5 && py < y + top + 0.5;
	}

	/** How high its top is drawn, {@code part} of a tick on. */
	public double top(float part) {
		return y + Rand.lerp(before, top, part) + 0.02;
	}

	/** The middle of the first air over the real stone, which stands a little higher than what is drawn: where the light is. */
	public double air() {
		int up = top;
		while (up < top + 8 && stands(up)) up++;
		return y + up + 0.5;
	}

	@Override
	public void tick(Stage s) {
		before = top;
		int up = top;
		while (up < top + 80 && stands(up)) up++;
		while (up > 0 && !stands(up - 1)) up--;
		if (up < top) {
			// it is coming down
			for (int i = up; i < top; i++) {
				Grit.blocks(s, x, y + i + 0.4, z, soil, 7, 1.0f, 0.10f, 0.12f, 0.20f, 34);
				Grit.dust(s, x, y + i + 0.5, z, soil.dust(), 3, 0.9f, 0.06f, 0.01f, 0.36f, 22);
			}
		}
		still = up == top ? still + 1 : 0;
		top = up;
		if (still == 0 && up > before) {
			// earth and dust shaken off its edges
			for (int i = 0; i < 2; i++) {
				int q = s.seed();
				float a = Rand.f(q, 0) * Grit.TAU, c = (float) Math.cos(a), k = (float) Math.sin(a);
				s.rubble.add(soil.piece(Rand.f(q, 1)), x + c * 1.25, y + top - 0.3, z + k * 1.25, c * 0.07, 0.10, k * 0.07, Rand.in(q, 2, 0.05f, 0.12f), 30);
			}
			if ((age & 1) == 0) Grit.dust(s, x, y + Math.max(0.2, top - 1.5), z, soil.dust(), 3, 1.15f, 0.05f, -0.01f, 0.24f, 14);
		}
		if (still == 3 && top > 0) Grit.dust(s, x, y + top - 0.25, z, soil.dust(), 9, 1.1f, 0.11f, 0.01f, 0.27f, 16);
		if (top == 0 && age > 8 || still > 30) life = age;
	}

	@Override
	protected float light(Ground ground) {
		return beside(ground, x, y + Math.max(0, top - 2), z, 1.6, 2.6);
	}

	private boolean stands(int dy) {
		return cells.stands(0, dy, 0) || cells.stands(-1, dy, 0) || cells.stands(0, dy, -1) || cells.stands(-1, dy, -1);
	}

	@Override
	public void draw(Paint p, float ox, float oy, float oz, float t) {
		float part = Rand.clamp01(t - age), h = Rand.lerp(before, top, part) + 0.02f, rest = still + part;
		if (h < 0.1f) return;
		// settling: its edges draw in until only the real stone is left
		float in = Rand.smooth(13f, 24f, rest), wide = Rand.lerp(1.075f, 0.996f, in);
		if (in >= 1f) return;
		Paint.Move m = p.move(ox, oy, oz);
		float low = Math.max(-0.02f, h - FRESH), cut = 0.10f * (1f - in) + 0.004f;
		int heat = rest > 9f ? 0 : rest > 4f ? 1 : 2;
		STONE.start(seed, 0.02f * (1f - in)).grid(-1f, 0f, -1f);
		STONE.level(low, low > 0f ? 0.996f : wide + 0.05f * (1f - in), low > 0f ? 0.996f : wide + 0.05f * (1f - in), low > 0f ? 0.004f : cut, soil.body());
		// the courses: grooves that stay where they are while it grows past them
		for (int k = (int) Math.ceil(low / 2.4f); k < 8 + (int) (low / 2.4f); k++) {
			float g = k * 2.4f + 0.9f * Rand.f(seed, k + 50) + 0.7f, near = Rand.smooth(0f, 5f, g - low);
			if (g < low + 0.3f || g > h - 0.75f) continue;
			float a = Rand.lerp(0.996f, wide + 0.035f * Rand.s(seed, k + 80) * (1f - in), near), b = Rand.lerp(0.996f, wide + 0.035f * Rand.s(seed, k + 81) * (1f - in), near), d = 0.05f * near * (1f - in);
			STONE.level(g - 0.06f, a, a, cut * near + 0.004f, soil.body()).level(g, a - d, a - d, cut * near + 0.004f, soil.body()).level(g + 0.06f, b, b, cut * near + 0.004f, soil.body());
		}
		float cap = 0.12f * (1f - in);
		if (h > 0.6f) {
			STONE.level(h - 0.46f, wide, wide, cut, soil.top()).level(h - 0.39f, wide + cap, wide + cap, cut * 1.3f, soil.top()).level(h - 0.07f, wide + cap, wide + cap, cut * 1.3f, soil.top());
		}
		STONE.level(h, wide + cap - 0.07f * (1f - in), wide + cap - 0.07f * (1f - in), cut, soil.top());
		STONE.draw(p, Ink.JADE, heat, 1f, 1f);
		m.back();

		// the strokes: cream up one edge, amber beside it, dashes that shoot past the others
		float go = 1f - Rand.smooth(2f, 9f, rest);
		if (go > 0.02f) {
			for (int k = 0; k < 4; k++) {
				float a = 0.7854f + k * 1.5708f, r = 1.62f + 0.12f * k, c = (float) Math.cos(a) * r, s = (float) Math.sin(a) * r;
				float len = Math.min(h, (k == 0 ? 7.5f : k == 2 ? 5.5f : 3.2f)), up = k == 0 ? -0.35f : k == 2 ? -0.9f : -1.6f + 0.5f * (float) Math.sin(t * 0.5f + k), wd = k == 0 ? 0.19f : 0.14f;
				float end = h + up, from = Math.max(0.05f, end - len + (1f - go) * len);
				if (end - from < 0.15f) continue;
				LINE.clear();
				for (int i = 0; i <= 10; i++) {
					float f = i / 10f;
					LINE.add(ox + c * (1f + 0.05f * (float) Math.sin(f * 5f + t * 0.3f)), oy + Rand.lerp(from, end, f), oz + s * (1f + 0.05f * (float) Math.cos(f * 5f + t * 0.3f)));
				}
				LINE.done();
				Grit.stroke(p, LINE, wd, 1f, go, seed + k);
			}
		}
		// small blocks floating round its head; they fall behind when it stands
		float float_ = 1f - Rand.smooth(5f, 12f, rest);
		if (float_ > 0.02f) {
			for (int i = 0; i < 8; i++) {
				int r = seed + 17 * i + 3;
				float a = i * 0.7854f + t * (0.03f + 0.02f * Rand.f(r, 1)), far = 1.75f + 0.65f * Rand.f(r, 2), up = h - 0.4f - 3.6f * Rand.f(r, 3) + 0.12f * (float) Math.sin(t * 0.17f + i) - 1.2f * (1f - float_), sz = Rand.in(r, 4, 0.07f, 0.17f) * float_;
				if (up < 0.3f) continue;
				p.block(0, soil.piece(Rand.f(r, 5)), Ink.JADE, 0).seed(r);
				Rubble.piece(p, ox + (float) Math.cos(a) * far, oy + up, oz + (float) Math.sin(a) * far, sz, sz, sz, t * (0.06f + 0.06f * Rand.f(r, 6)), r);
			}
		}
	}

	/** The bridge: it stands at its far end and grows towards its bender, two stones wide. */
	public static final class Bridge extends Act {
		private static final int MOST = 260;
		/** A stone begins to swing up this many ticks before the real one is set down, which is then never seen bare. */
		private static final float AHEAD = 4f;

		private final Soil soil;
		private final Cells cells;
		private final float dx, dz, long_, speed;
		/** Its stones in the order they come: blocks east and south of its own place, and when. */
		private final int[] cx = new int[MOST], cz = new int[MOST];
		private final float[] when = new float[MOST];
		private final byte[] state = new byte[MOST];
		private final float fx, fz;
		private int n;

		/**
		 * {@code (dx, dz)} the unit way it grows, {@code long_} how far, {@code pace} as the server has it: twice as many
		 * steps of half a block a tick, leaving out those that bring no new stone (so a straight bridge grows faster than a
		 * slanting one). It begins at {@code (fromX, fromZ)}. The stones are the ones the server places.
		 */
		public Bridge(float dx, float dz, float long_, float pace, double fromX, double fromZ, Soil soil, Cells cells) {
			this.dx = dx;
			this.dz = dz;
			this.long_ = long_ + 1f;
			this.soil = soil;
			this.cells = cells;
			int bx = (int) Math.floor(fromX), bz = (int) Math.floor(fromZ);
			fx = (float) (fromX - bx);
			fz = (float) (fromZ - bz);
			float s = 0f, last = 0f;
			int steps = 0;
			for (int k = 0; s <= long_ + 1f; k++, s = k * 0.5f) {
				boolean any = false;
				for (int w = -1; w <= 1; w += 2) {
					int px = (int) Math.floor(fx + dx * s - dz * w * 0.5f), pz = (int) Math.floor(fz + dz * s + dx * w * 0.5f);
					boolean had = false;
					for (int i = Math.max(0, n - 8); i < n && !had; i++) had = cx[i] == px && cz[i] == pz;
					if (had || n >= MOST) continue;
					cx[n] = px;
					cz[n] = pz;
					when[n++] = last = steps / (2f * pace);
					any = true;
				}
				if (any) steps++;
			}
			speed = this.long_ / Math.max(1f, last);
			life = last + 34f;
		}

		@Override
		protected float light(Ground ground) {
			int middle = n / 2;
			return n == 0 ? 1f : beside(ground, x + cx[middle] + 0.5, y, z + cz[middle] + 0.5, 2, 1.5);
		}

		@Override
		public void tick(Stage s) {
			for (int i = 0; i < n; i++) {
				float t = age - when[i];
				// where something stands already the server leaves it as it is
				if (age <= 1f && when[i] > 1f && s.ground.solid(x + cx[i] + 0.5, y + 0.5, z + cz[i] + 0.5)) state[i] = 2;
				if (t < 1f || state[i] != 0) continue;
				if (cells.stands(cx[i], 0, cz[i])) {
					state[i] = 1;
					double px = x + cx[i] + 0.5, pz = z + cz[i] + 0.5;
					if ((i & 1) == 0) Grit.dust(s, px, y - 0.1, pz, soil.dust(), 2, 0.5f, 0.05f, -0.03f, 0.25f, 16);
					// crumbs fall from under it, where there is room under it
					int q = s.seed();
					if (!s.ground.solid(px, y - 0.5, pz)) s.rubble.add(soil.body(), px + Rand.s(q, 0) * 0.4, y - 0.3, pz + Rand.s(q, 1) * 0.4, Rand.s(q, 2) * 0.04, 0.0, Rand.s(q, 3) * 0.04, Rand.in(q, 4, 0.05f, 0.12f), 34);
				} else if (t > 6f) state[i] = 2;
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			for (int i = 0; i < n; i++) {
				float a = t - when[i] + AHEAD;
				// a stone the server did not place (something stood there already) is not drawn
				if (a <= 0f || a > 28f || state[i] == 2 || state[i] == 0 && a > AHEAD + 4f) continue;
				float k = Rand.clamp01(a / 5f), up = Rand.back(k), in = Rand.smooth(16f, 26f, a), half = Rand.lerp(0.555f, 0.499f, in) * (0.45f + 0.55f * k), swing = (1f - up) * 1.1f;
				Paint.Move m = p.move(TURN.translation(ox + cx[i] + 0.5f, oy + 0.5f - 1.7f * (1f - up), oz + cz[i] + 0.5f).rotate(swing, dz, 0f, -dx));
				float cut = 0.07f * (1f - in) + 0.003f;
				STONE.start(seed + i * 9, 0.025f * (1f - in)).grid(-0.5f, 0.5f, -0.5f);
				// a root of rock under it that draws in as it settles
				float root = (0.35f + 0.45f * Rand.f(seed, i)) * (1f - in);
				if (root > 0.03f) STONE.level(-half - root, 0.16f, 0.18f, 0.06f, soil.rock()).level(-half - root * 0.45f, half * 0.66f, half * 0.62f, 0.12f, soil.rock());
				STONE.level(-half, half, half, cut, soil.body()).level(half - 0.05f, half, half, cut, soil.top()).level(half, half - 0.045f * (1f - in), half - 0.045f * (1f - in), cut, soil.top());
				STONE.draw(p, Ink.JADE, a < 9f ? 3 : a < 15f ? 1 : 0, 1f, 1f);
				m.back();
			}
			// a cream stroke runs along each side with its head
			float head = Math.min((t + 2f) * speed, long_), dry = Rand.smooth(life - 26f, life - 16f, t), tail = Math.max(0f, head - 8.5f * (1f - dry));
			if (head - tail < 0.3f || dry >= 1f) return;
			for (int side = -1; side <= 1; side += 2) {
				LINE.clear();
				for (int i = 0; i <= 20; i++) {
					float d = Rand.lerp(tail, head, i / 20f), w = 1.35f + 0.10f * (float) Math.sin(d * 1.1f + side), up = 0.95f + 0.16f * (float) Math.sin(d * 0.9f + t * 0.2f + side);
					LINE.add(ox + fx + dx * d - dz * side * w, oy + up, oz + fz + dz * d + dx * side * w);
				}
				LINE.done();
				Grit.stroke(p, LINE, 0.10f, 0.95f, 1f - dry, seed + side);
			}
		}
	}
}
