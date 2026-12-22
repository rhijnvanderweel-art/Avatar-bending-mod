package com.avatarbending.client.look.air;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * The Air Scooter (decision 139), the wound-up ball of its symbol: a great white spiral on either flank that rolls the way
 * one rides, bands of wind running over the ball between them, and one thin ring slung round it at a tilt. The faster it
 * goes the harder it spins and the longer the strokes it leaves behind.
 */
public final class Scooter {
	private static final Path LINE = new Path();
	private static final Vector3f C = new Vector3f();
	private static final float TAU = Breeze.TAU;

	private Scooter() {
	}

	/**
	 * The ball, its middle at {@code (x, y, z)}, {@code r} blocks in radius, heading along the level unit
	 * {@code (hx, hz)}; {@code turned} is how far it has rolled (radians), {@code speed} 0 to 1 of its best.
	 */
	public static void draw(Paint p, float x, float y, float z, float hx, float hz, float r, float turned, float speed, float grow, boolean self, int seed) {
		if (grow < 0.03f) return;
		float t = p.time, q = r * (0.35f + 0.65f * Rand.back(grow)), sx = -hz, sz = hx;
		int veil = self ? 1 : 0;
		// the ball's skin: bands of wind running over it, round the axle
		LINE.clear();
		for (int i = 0; i <= 12; i++) {
			float a = i / 12f * 3.1415927f, d = -(float) Math.cos(a) * q * 0.98f;
			LINE.add(x + sx * d, y, z + sz * d);
		}
		LINE.done();
		p.use(Layer.WIND, Breeze.SHELL, Ink.AIR).grain(Paint.G24).seed(seed).tone(p.light, 0.75f, 0.6f).life(grow).sheer(veil).twist(0f, -turned);
		p.body(LINE, 20, q, (f, a) -> {
			float h = 1f - 2f * f;
			return q * (float) Math.sqrt(Math.max(0f, 1f - h * h)) * (1f + 0.03f * (float) Math.sin(a * TAU * 3f + t * 0.4f));
		});
		// the spirals on its flanks, two arms each, winding into the axle
		for (int side = -1; side <= 1; side += 2) {
			for (int k = 0; k < 2; k++) {
				float a0 = -turned + k * 3.1415927f;
				LINE.clear();
				for (int i = 0; i <= 30; i++) {
					float f = i / 30f, w = q * (1.06f - 0.92f * (float) Math.pow(f, 0.85)), a = a0 - f * 5.6f, out = side * (float) Math.sqrt(Math.max(0f, q * q * 1.10f - w * w)) * 0.92f;
					float c = (float) Math.cos(a) * w, n = (float) Math.sin(a) * w;
					LINE.add(x + hx * c + sx * out, y + n, z + hz * c + sz * out);
				}
				LINE.done();
				float w = q * 0.165f;
				Breeze.stroke(p, LINE, w, f -> w * (0.35f + 0.65f * Rand.smooth(0f, 0.35f, f)) * (f > 0.9f ? Breeze.round((1f - f) / 0.1f) : 1f), 1f, 0.6f, grow, veil, seed + k + side * 3);
			}
		}
		// the ring slung round it
		float tilt = 0.22f + 0.05f * (float) Math.sin(t * 0.11f), l = 1f / (float) Math.sqrt(1f + tilt * tilt);
		float ax = (hx * 0.4f + sx * 0.9f) * tilt * l, az = (hz * 0.4f + sz * 0.9f) * tilt * l;
		Breeze.ring(p, x, y + q * 0.04f, z, ax, l, az, q * 1.62f, q * 1.50f, -t * 0.30f, -5.3f, 0.030f + 0.035f * q, 0.65f, 0.7f, grow, veil, seed + 9);
		// strokes torn off behind at speed
		if (speed > 0.15f) {
			for (int k = 0; k < 5; k++) {
				float h = Rand.f(seed, k + 30), run = (t * (0.12f + 0.06f * h) + h * 4f) % 1f, u = (k - 2) * 0.42f * q, d = q * 0.7f + run * (0.8f + 1.5f * speed), up = (h - 0.55f) * q * 1.3f;
				Breeze.dash(p, x - hx * d + sx * u, y + up, z - hz * d + sz * u, hx, 0f, hz, 0.026f, (0.35f + 0.7f * h) * speed, Math.min(1f, (1f - run) * 1.7f) * grow, seed + k);
			}
			for (int side = -1; side <= 1; side += 2) {
				LINE.clear();
				float trail = 1.6f * speed;
				for (int i = 0; i <= 16; i++) {
					float f = i / 16f, b = trail * (1f - f), w = q * (1.02f + 0.25f * (1f - f)) * side, lift = 0.10f * (float) Math.sin(f * 5f - t * 0.6f) * (1f - f) - q * 0.45f;
					LINE.add(x - hx * b + sx * w, y + lift, z - hz * b + sz * w);
				}
				LINE.done();
				Breeze.stroke(p, LINE, 0.045f, 0.4f, grow * Rand.smooth(0.15f, 0.4f, speed), veil, seed + 50 + side);
			}
		}
	}

	/** Once a tick: dust thrown up behind, in the ground's colour. {@code (vx, vz)} is how far it went this tick. */
	public static void tick(Stage s, double x, double y, double z, double vx, double vz, boolean ground, int rgb) {
		double sp = Math.sqrt(vx * vx + vz * vz);
		int q = s.seed();
		if (ground && sp > 0.08 && Rand.f(q, 0) < 0.35f + sp) {
			s.motes.add(Motes.Kind.DUST, Ink.DUST, Breeze.pale(rgb), x - vx * 1.5 + Rand.s(q, 1) * 0.15, y + 0.16, z - vz * 1.5 + Rand.s(q, 2) * 0.15, -vx * 0.10 + Rand.s(q, 3) * 0.04, 0.045, -vz * 0.10 + Rand.s(q, 4) * 0.04, 0.17f + 0.22f * (float) Math.min(1, sp),
					16);
			if (Rand.f(q, 5) < sp) s.motes.add(Motes.Kind.CRUMB, Ink.EARTH, rgb, x - vx, y + 0.1, z - vz, -vx * 0.2 + Rand.s(q, 6) * 0.08, 0.20, -vz * 0.2 + Rand.s(q, 7) * 0.08, 0.04f, 16);
		}
		if (Rand.f(q, 8) < 0.25f + sp) {
			float a = Rand.f(q, 9) * TAU, c = (float) Math.cos(a), n = (float) Math.sin(a);
			s.motes.add(Motes.Kind.WISP, Ink.AIR, x + c * 0.5, y + 0.3 + 0.4 * Rand.f(q, 10), z + n * 0.5, -n * 0.10, 0.01, c * 0.10, 0.045f, 8);
		}
	}

	/** The ball winding itself up under the rider, or coming undone when it is left: strokes flung round it and out. */
	public static final class Unwind extends Act {
		private final float size;

		public Unwind(float size) {
			this.size = size;
			life = 11f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) Breeze.wisps(stage, x, y, z, 0f, 1f, 0f, 8, 0.16f, 0.05f, 0.05f);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, open = Rand.out(k, 2.2f), dry = Rand.smooth(0.3f, 1f, k);
			for (int i = 0; i < 4; i++) {
				float a = i * TAU / 4f + seed + t * 0.10f, c = (float) Math.cos(a), s = (float) Math.sin(a), from = size * (0.4f + 0.7f * open);
				C.set(ox + c * from, oy + size * 0.1f * i, oz + s * from);
				LINE.clear();
				Breeze.around(LINE, ox, oy + size * (0.25f * i - 0.3f), oz, 0f, 1f, 0f, size * (0.5f + 0.5f * open), size * (0.7f + 1.0f * open), 0f, 0f, a - 1.5f, 1.5f, 12);
				int e = LINE.size - 1;
				float ex = LINE.x[e] - LINE.x[e - 1], ez = LINE.z[e] - LINE.z[e - 1], l = 1f / Math.max(1e-4f, (float) Math.sqrt(ex * ex + ez * ez));
				ex *= l;
				ez *= l;
				Breeze.curl(LINE, ex, 0f, ez, 0f, 1f, 0f, size * 0.26f, 1.2f - 0.5f * k, 14);
				LINE.done();
				Breeze.stroke(p, LINE, size * 0.12f * (1f - 0.4f * dry), 1f - 0.6f * dry, 1f - dry, 0, seed + i);
			}
		}
	}
}
