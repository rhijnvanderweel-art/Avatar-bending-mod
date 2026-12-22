package com.avatarbending.client.look.earth;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Decal;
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
 * Dust Veil (decision 139): a stamp breaks the ground and a wall of dust races out from it until it stands as a cloud
 * ({@link com.avatarbending.client.look.Haze}). Round the cloud long cream strokes sweep by and end in a curl, a shorter
 * one under each, as in its symbol.
 */
public final class Veil {
	private static final Path LINE = new Path();

	private Veil() {
	}

	/** The colour of the standing cloud over ground of this colour: paler, and warmer than a puff of dust. */
	public static int hue(int rgb) {
		int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
		return r + (252 - r) * 13 / 20 << 16 | g + (238 - g) * 13 / 20 << 8 | b + (206 - b) * 13 / 20;
	}

	/** The stamp it begins with, at the bender's feet: {@code r} is how far the cloud will reach. */
	public static final class Stamp extends Act {
		private final float r;
		private final Soil soil;
		private Decal ground;

		public Stamp(float r, Soil soil) {
			this.r = r;
			this.soil = soil;
			life = 30f;
		}

		@Override
		public void tick(Stage s) {
			if (age == 1) {
				ground = new Decal(s.ground, x, y, z, 3.4f);
				Grit.blocks(s, x, y, z, soil, 14, 1.2f, 0.17f, 0.32f, 0.12f, 28);
			}
			if (age > 7) return;
			// the wall racing out: rows of puffs, each let go a little further out than the one before
			int n = 10 + 3 * age;
			float d = r * (0.06f + 0.10f * age), v = r * 0.045f;
			for (int i = 0; i < n; i++) {
				int q = s.seed();
				float a = (i + Rand.f(q, 0)) / n * Grit.TAU, c = (float) Math.cos(a), k = (float) Math.sin(a);
				s.motes.add(Motes.Kind.DUST, Ink.DUST, Breeze.pale(soil.dust()), x + c * d, y + 0.3 + 0.12 * age * Rand.f(q, 1), z + k * d, c * v, 0.05 + 0.03 * Rand.f(q, 2), k * v, (0.35f + 0.075f * age) * Rand.in(q, 3, 0.8f, 1.3f), 16);
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (ground != null) {
				float spread = Rand.out((t + 0.5f) / 5f, 2f);
				p.use(Layer.MARK, Rift.FORM, Ink.JADE).grain(Paint.G16).seed(seed).tone(p.light, spread, 1f - Rand.smooth(5f, 18f, t)).life(1f - Rand.smooth(0.7f, 1f, t / life));
				ground.draw(p, ox, oy, oz, 3.4f, 3.4f * spread);
			}
			// strokes torn out along the ground, each bending the same way round
			for (int i = 0; i < 9; i++) {
				int q = seed + 23 * i;
				float a = (i + 0.5f * Rand.f(q, 1)) / 9f * Grit.TAU, long_ = r * Rand.in(q, 2, 0.55f, 0.85f), head = long_ * Rand.out(t / 9f, 1.9f), tail = long_ * Rand.smooth(2f, 13f, t);
				if (head - tail < 0.2f) continue;
				LINE.clear();
				for (int k = 0; k <= 12; k++) {
					float u = Rand.lerp(tail, head, k / 12f), b = a + 0.55f * u / long_;
					LINE.add(ox + (float) Math.cos(b) * u, oy + 0.30f + 0.8f * (u / long_) * (u / long_), oz + (float) Math.sin(b) * u);
				}
				LINE.done();
				Grit.leaf(p, LINE, 0.16f + 0.010f * r, 1f, q);
			}
		}
	}

	/**
	 * The strokes round the standing cloud: its foot at {@code (x, y, z)}, {@code r} blocks wide each way and {@code h}
	 * high, {@code full} 0 to 1 how much of it is there. With {@code through} (its own bender's eyes) they are faint.
	 */
	public static void swirls(Paint p, float x, float y, float z, float r, float h, float t, float full, boolean through, int seed) {
		if (full < 0.3f) return;
		int n = Math.max(3, Math.min(6, Math.round(r * 0.42f)));
		float big = 0.55f + 0.05f * r, wide = r * 0.94f + 0.72f + 0.05f * r;
		for (int i = 0; i < n; i++) {
			float turn = t / 58f + i / (float) n, u = turn - (float) Math.floor(turn);
			int q = seed + 37 * i + 101 * (int) Math.floor(turn);
			float start = (i + 0.8f * Rand.f(q, 1)) / n * Grit.TAU + t * 0.003f, sweep = 0.75f + 0.25f * Rand.f(q, 2), up = h * Rand.in(q, 3, 0.26f, 0.62f), rise = h * Rand.in(q, 4, 0.02f, 0.12f);
			float head = Rand.out(u / 0.42f, 1.6f), tail = Rand.smooth(0.52f, 1f, u), shown = Rand.smooth(0.3f, 0.8f, full) * (through ? 0.55f : 1f);
			if (head - tail < 0.05f) continue;
			for (int k = 0; k < 2; k++) {
				float long_ = k == 0 ? 1f : 0.62f, down = k == 0 ? 0f : -big * 0.95f, w = big * (k == 0 ? 0.31f : 0.22f);
				LINE.clear();
				for (int j = 0; j <= 20; j++) {
					float f = Rand.lerp(tail, head, j / 20f), a = start + (k == 0 ? 0f : 0.10f) + sweep * long_ * f, hy = up + down + rise * f, in = hy / h, d = wide - r * 0.17f * in * in;
					LINE.add(x + (float) Math.cos(a) * d, y + hy, z + (float) Math.sin(a) * d);
				}
				if (k == 0 && head > 0.6f) {
					int e = LINE.size - 1;
					float ax = LINE.x[e] - LINE.x[e - 1], ay = LINE.y[e] - LINE.y[e - 1], az = LINE.z[e] - LINE.z[e - 1], l = 1f / Math.max(1e-4f, (float) Math.sqrt(ax * ax + ay * ay + az * az));
					Breeze.curl(LINE, ax * l, ay * l, az * l, 0f, 1f, 0f, big * 1.15f * Rand.smooth(0.6f, 1f, head), 1.1f, 18);
				}
				LINE.done();
				if (k == 0) Grit.stroke(p, LINE, w, 0.95f, shown, q);
				else Grit.leaf(p, LINE, w, shown, q);
			}
		}
	}
}
