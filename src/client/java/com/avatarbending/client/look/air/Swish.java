package com.avatarbending.client.look.air;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * The stroke an airbender's hand leaves in the air as it sweeps (decision 139): it follows the fist through every airbending
 * animation and dries up behind it, so the whole form reads as one brushed movement. Also the soft landing of Light Step.
 */
public final class Swish {
	/** Places kept, and ticks one lasts. */
	private static final int KEPT = 48;
	private static final float LASTS = 7f;

	/** One hand's stroke: where the fist was, and when. */
	public static final class Trail {
		private final double[] x = new double[KEPT], y = new double[KEPT], z = new double[KEPT];
		private final float[] when = new float[KEPT];
		private int count, next;
		private final Path line = new Path();
		private float oldest;

		/** Notes where the fist is now ({@code now} in ticks); too close to the last place it is left out. */
		public void add(double px, double py, double pz, float now) {
			if (count > 0) {
				int l = (next + KEPT - 1) % KEPT;
				double d = (px - x[l]) * (px - x[l]) + (py - y[l]) * (py - y[l]) + (pz - z[l]) * (pz - z[l]);
				if (now < when[l] || d > 9.0) count = 0;
				else if (d < 0.0009) return;
			}
			x[next] = px;
			y[next] = py;
			z[next] = pz;
			when[next] = now;
			next = (next + 1) % KEPT;
			count = Math.min(KEPT, count + 1);
		}

		/** What is left of its line, seen from {@code (cx, cy, cz)}, the newest place last; null when there is hardly any. */
		public Path line(double cx, double cy, double cz, float now) {
			line.clear();
			oldest = LASTS;
			for (int i = count; i >= 1; i--) {
				int k = (next + KEPT - i) % KEPT;
				float age = now - when[k];
				if (age > LASTS || age < 0f) continue;
				if (line.size == 0) oldest = age;
				line.add((float) (x[k] - cx), (float) (y[k] - cy), (float) (z[k] - cz));
			}
			return line.size < 3 ? null : line.done();
		}

		/** Draws what is left of it as wind; {@code life} 0 to 1. */
		public void draw(Paint p, double cx, double cy, double cz, float now, float life, float widest, int seed) {
			Path line = line(cx, cy, cz, now);
			if (line == null) return;
			// a slow hand leaves hardly anything
			float quick = Rand.smooth(0.25f, 1.1f, line.length()) * Rand.clamp01(oldest);
			Breeze.stroke(p, line, widest, f -> widest * (0.10f + 0.90f * f) * (f > 0.92f ? Breeze.round((1f - f) / 0.08f) : 1f), 0.7f, 0.5f, life * quick, 0, seed);
		}
	}

	private Swish() {
	}

	/** Light Step catches a fall: a cushion of air pressed out under the feet, its strokes curling up at their ends. */
	public static final class Landing extends Act {
		private final int rgb;

		public Landing(int rgb) {
			this.rgb = rgb;
			life = 13f;
		}

		private static final Path LINE = new Path();
		private static final Vector3f UP = new Vector3f();

		@Override
		public void tick(Stage s) {
			if (age == 1) Breeze.dust(s, x, y + 0.2, z, rgb, 6, 0.16f, 0.24f);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, open = Rand.out(k, 2.2f), dry = Rand.smooth(0.4f, 1f, k);
			for (int i = 0; i < 5; i++) {
				float a = i * Breeze.TAU / 5f + seed, r = 0.30f + 0.95f * open;
				LINE.clear();
				Breeze.around(LINE, ox, oy + 0.08f, oz, 0f, 1f, 0f, r * 0.75f, r, 0f, 0f, a, 0.95f, 8);
				int e = LINE.size - 1;
				float ex = LINE.x[e] - LINE.x[e - 1], ez = LINE.z[e] - LINE.z[e - 1], l = 1f / Math.max(1e-4f, (float) Math.sqrt(ex * ex + ez * ez));
				UP.set(0f, 1f, 0f);
				Breeze.curl(LINE, ex * l, 0f, ez * l, UP.x, UP.y, UP.z, 0.13f, 1.2f - 0.5f * dry, 12);
				LINE.done();
				Breeze.stroke(p, LINE, 0.055f * (1f - 0.4f * dry), 0.9f - 0.5f * dry, 1f - dry, 0, seed + i);
			}
			Breeze.ring(p, ox, oy + 0.06f, oz, 0f, 1f, 0f, 1.5f * open, 1.6f * open, seed, 5.4f, 0.04f * (1f - 0.6f * k), 0.6f, 0.5f, 1f - dry, 0, seed + 9);
		}
	}
}
