package com.avatarbending.client.look.air;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Gust (decision 139), the symbol's three ribbons with curled ends: three strokes of wind winding round each other as they
 * fly, every one of them ending in a curl, so that from behind they make the airbenders' three-armed whirl. Where it
 * strikes, a wheel of curling strokes is flung open round a golden glint; where it runs out, its last curls drift on.
 */
public final class Gust {
	private static final Path LINE = new Path();
	private static final Vector3f SIDE = new Vector3f(), UP = new Vector3f(), OUT = new Vector3f();
	private static final float TAU = Breeze.TAU;

	private Gust() {
	}

	/**
	 * The gust in flight at {@code (x, y, z)}, flying along the unit {@code (dx, dy, dz)}: {@code r} blocks in radius,
	 * {@code flown} blocks from the hand (its tails are no longer than that), {@code t} its age.
	 */
	public static void draw(Paint p, float x, float y, float z, float dx, float dy, float dz, float r, float flown, float t, int seed) {
		float grow = Rand.smooth(0f, 3f, t);
		if (grow < 0.05f) return;
		Breeze.square(dx, dy, dz, SIDE, UP);
		// right before the eye it stays small enough to see past
		r = p.room(x, y, z, r);
		float spin = t * 0.42f, tail = Math.min(flown + 0.3f, r * 3.6f), q = r * (0.45f + 0.55f * grow);
		for (int k = 0; k < 3; k++) {
			float a1 = k * TAU / 3f + spin + seed, reach = q * (0.50f + 0.05f * k), curl = q * (0.40f - 0.03f * k), lag = q * 0.45f * k;
			LINE.clear();
			// the ribbon: from a thin tail near the middle, winding outwards as it comes forward
			int n = 14;
			for (int i = 0; i <= n; i++) {
				float f = i / (float) n, a = a1 - (1f - f) * (1.5f + 0.35f * k), d = -tail * (1f - f) * (1f - 0.18f * k) - lag * 0.5f, w = q * 0.22f + (reach - curl * 0.55f - q * 0.22f) * Rand.smooth(0f, 1f, f);
				float c = (float) Math.cos(a) * w, s = (float) Math.sin(a) * w;
				LINE.add(x + SIDE.x * c + UP.x * s + dx * d, y + SIDE.y * c + UP.y * s + dy * d, z + SIDE.z * c + UP.z * s + dz * d);
			}
			// the curl at its end: it rolls outwards, in a plane that is seen from the side and from behind alike
			float c = (float) Math.cos(a1), s = (float) Math.sin(a1);
			float ox = SIDE.x * c + UP.x * s, oy = SIDE.y * c + UP.y * s, oz = SIDE.z * c + UP.z * s, tx = UP.x * c - SIDE.x * s, ty = UP.y * c - SIDE.y * s, tz = UP.z * c - SIDE.z * s;
			float m = 0.74f, w = 0.67f, ax = dx * m + tx * w, ay = dy * m + ty * w, az = dz * m + tz * w;
			Breeze.open(p, x, y, z, ax, ay, az, OUT.set(ox, oy, oz));
			Breeze.curl(LINE, ax, ay, az, OUT.x, OUT.y, OUT.z, curl, 1.35f, 26);
			LINE.done();
			// no wider than its curl can take: a stroke that overlaps itself is a disc
			Breeze.stroke(p, LINE, curl * 0.40f, 0.85f, 1f, 0, seed + k * 7);
		}
		// the wave of pressed air before it
		for (int k = 0; k < 2; k++) {
			float a = -spin * 0.6f + k * 3.3f + seed, ahead = r * (0.42f - 0.16f * k);
			Breeze.ring(p, x + dx * ahead, y + dy * ahead, z + dz * ahead, dx, dy, dz, q * (0.80f + 0.12f * k), q * (0.88f + 0.12f * k), a, 3.7f - 0.6f * k, r * (0.060f - 0.016f * k), 0.55f, 0.6f, 1f,
					k == 0 ? 0 : 1, seed + 40 + k);
		}
		// dashes torn along behind
		for (int k = 0; k < 6; k++) {
			float h = Rand.f(seed, k), a = k * TAU / 6f + h * 0.8f + spin * 0.25f, far = q * (0.55f + 0.55f * Rand.f(seed, k + 20)), run = ((t * (0.11f + 0.05f * h) + h * 3f) % 1f);
			float d = 0.1f - tail * 1.05f * run, c = (float) Math.cos(a) * far, s = (float) Math.sin(a) * far;
			Breeze.dash(p, x + SIDE.x * c + UP.x * s + dx * d, y + SIDE.y * c + UP.y * s + dy * d, z + SIDE.z * c + UP.z * s + dz * d, dx, dy, dz, 0.022f, r * (0.45f + 0.4f * h), Math.min(1f, (1f - run) * 2f), seed + k);
		}
	}

	/** Once a tick while it flies: wisps shed behind, dust blown up where it skims the ground. */
	public static void tick(Stage s, double x, double y, double z, double vx, double vy, double vz, float r, int rgb) {
		int q = s.seed();
		for (int i = 0; i < 2; i++) {
			s.motes.add(Motes.Kind.WISP, Ink.AIR, x + Rand.s(q, i) * r, y + Rand.s(q, i + 3) * r, z + Rand.s(q, i + 6) * r, vx * 0.35, vy * 0.35, vz * 0.35, 0.05f, 8);
		}
		double floor = s.ground.floor(x, y, z);
		if (!Double.isNaN(floor) && y - floor < r + 0.9 && Rand.f(q, 9) < 0.8f) {
			s.motes.add(Motes.Kind.DUST, Ink.DUST, Breeze.pale(rgb), x + Rand.s(q, 10) * r, floor + 0.2, z + Rand.s(q, 11) * r, vx * 0.25, 0.04, vz * 0.25, 0.22f + 0.12f * r, 18);
		}
	}

	/** The gust leaving the hands: a ring thrown open and a few dashes. */
	public static final class Loose extends Act {
		private final float dx, dy, dz, size;

		public Loose(float dx, float dy, float dz, float size) {
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.size = size;
			life = 8f;
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, r = size * (0.25f + 0.75f * Rand.out(k, 2.4f)), d = 0.5f * k * size;
			for (int i = 0; i < 2; i++) {
				Breeze.ring(p, ox + dx * d, oy + dy * d, oz + dz * d, dx, dy, dz, r * 0.86f, r, seed + i * 3.1416f + t * 0.35f, 2.6f, size * 0.065f * (1f - 0.6f * k), 0.7f, 0.6f, 1f - Rand.smooth(0.45f, 1f, k), 0, seed + i);
			}
		}
	}

	/**
	 * Wind striking something: strokes flung open from the blow all round the unit {@code (nx, ny, nz)}, each curling
	 * over the same way, a ring running out ahead of them, and a golden glint. {@code size} is about how far they reach.
	 */
	public static final class Burst extends Act {
		private final float size, nx, ny, nz;
		private final int rgb;

		public Burst(float size, float nx, float ny, float nz, int rgb) {
			this.size = size;
			this.nx = nx;
			this.ny = ny;
			this.nz = nz;
			this.rgb = rgb;
			life = 13f;
		}

		@Override
		public void tick(Stage stage) {
			if (age != 1) return;
			Breeze.wisps(stage, x, y, z, nx, ny, nz, Math.round(7 + 4 * size), 0.20f + 0.09f * size, 0.10f, 0.055f);
			Breeze.dust(stage, x, y, z, rgb, Math.round(4 + 3 * size), 0.10f + 0.04f * size, 0.24f + 0.08f * size);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			// (whoever it bursts right in front of still sees something)
			float k = t / life, size = p.room(ox + nx * 0.2f, oy + ny * 0.2f, oz + nz * 0.2f, this.size);
			Breeze.square(nx, ny, nz, SIDE, UP);
			if (t < 4.5f) Breeze.star(p, ox + nx * 0.12f, oy + ny * 0.12f, oz + nz * 0.12f, size * 0.62f * Rand.hump(t / 4.5f + 0.05f, 0.3f), 0f);
			int arms = 5;
			float open = Rand.out(Math.min(1f, t / 7f), 2.6f), dry = Rand.smooth(0.40f, 1f, k);
			for (int i = 0; i < arms; i++) {
				float a = (i + 0.35f * Rand.s(seed, i)) * TAU / arms + seed, len = size * Rand.in(seed, i + 9, 0.75f, 1.1f), curl = len * 0.30f * open;
				LINE.clear();
				int n = 10;
				float bend = 0.75f, from = Rand.lerp(0.10f, 0.34f, dry);
				float ex = 0, ey = 0, ez = 0;
				for (int j = 0; j <= n; j++) {
					float f = j / (float) n, q = len * open * Rand.lerp(from, 0.78f, f), b = a + bend * f * f, c = (float) Math.cos(b) * q, s = (float) Math.sin(b) * q, h = len * 0.34f * f * open;
					ex = ox + SIDE.x * c + UP.x * s + nx * h;
					ey = oy + SIDE.y * c + UP.y * s + ny * h;
					ez = oz + SIDE.z * c + UP.z * s + nz * h;
					LINE.add(ex, ey, ez);
				}
				// it curls on the way it bends
				float b = a + bend * 1.9f, c = (float) Math.cos(b), s = (float) Math.sin(b), b2 = b + 1.5708f, c2 = (float) Math.cos(b2), s2 = (float) Math.sin(b2);
				Breeze.curl(LINE, SIDE.x * c + UP.x * s, SIDE.y * c + UP.y * s, SIDE.z * c + UP.z * s, SIDE.x * c2 + UP.x * s2, SIDE.y * c2 + UP.y * s2, SIDE.z * c2 + UP.z * s2, curl, 1.1f, 16);
				LINE.done();
				Breeze.stroke(p, LINE, size * 0.085f * (1f - 0.35f * dry), 1f - 0.6f * dry, 1f - dry, 0, seed + i * 3);
			}
			float run = Rand.out(Math.min(1f, t / 9f), 2f);
			for (int i = 0; i < 2; i++) {
				Breeze.ring(p, ox, oy, oz, nx, ny, nz, size * 1.15f * run, size * 1.25f * run, seed * 2f + i * 3.3f, 2.7f, size * 0.050f * (1f - 0.7f * run) + 0.012f, 0.6f, 0.5f, 1f - Rand.smooth(0.35f, 0.8f, k), 0, seed + 30 + i);
			}
		}
	}

	/** Wind that has run out: two last curls drift on, unwind and dry up. */
	public static final class Fade extends Act {
		private final float dx, dy, dz, size;

		public Fade(float size, float dx, float dy, float dz) {
			this.size = size;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			life = 14f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) Breeze.wisps(stage, x, y, z, dx, dy, dz, Math.round(3 + 2 * size), 0.05f, 0.16f, 0.05f);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, on = size * 0.9f * Rand.out(k, 2f);
			Breeze.square(dx, dy, dz, SIDE, UP);
			for (int i = 0; i < 3; i++) {
				float a = i * TAU / 3f + seed, c = (float) Math.cos(a), s = (float) Math.sin(a), sx = SIDE.x * c + UP.x * s, sy = SIDE.y * c + UP.y * s, sz = SIDE.z * c + UP.z * s;
				float r = size * (0.17f + 0.12f * k), out = size * 0.22f, len = size * (0.9f - 0.3f * k);
				Breeze.open(p, ox, oy, oz, dx, dy, dz, OUT.set(sx, sy, sz));
				LINE.clear();
				for (int j = 0; j <= 8; j++) {
					float f = j / 8f, d = on - len * (1f - f);
					LINE.add(ox + dx * d + sx * out * f, oy + dy * d + sy * out * f, oz + dz * d + sz * out * f);
				}
				Breeze.curl(LINE, dx, dy, dz, OUT.x, OUT.y, OUT.z, r, 1.2f - 0.7f * k, 16);
				LINE.done();
				Breeze.stroke(p, LINE, size * 0.07f * (1f - 0.5f * k), 0.7f * (1f - k), 1f - Rand.smooth(0.15f, 1f, k), 0, seed + i * 5);
			}
		}
	}
}
