package com.avatarbending.client.look.water;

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
 * The Crashing Wave (decision 139), drawn as its symbol: one great breaker with a long blue back, a thick crest of foam
 * curling over, a cyan hollow under it and foam along its foot. Seen from above it is a crescent whose ends run out into
 * points. Under the full moon a second one rolls close behind it.
 */
public final class Wave {
	/** The water shader's form for the face of a wave. */
	private static final int FACE = 2;
	/** Its cut, heel to toe: forward, up (for a height of 1); a breaker, and the round swell it grows from. */
	private static final float[][] BREAKER = {{-1.45f, 0.00f}, {-1.14f, 0.10f}, {-0.84f, 0.28f}, {-0.56f, 0.53f}, {-0.28f, 0.80f}, {0.06f, 0.99f}, {0.42f, 1.03f}, {0.72f, 0.92f}, {0.86f, 0.74f},
			{0.74f, 0.74f}, {0.54f, 0.82f}, {0.28f, 0.74f}, {0.08f, 0.54f}, {0.02f, 0.30f}, {0.12f, 0.11f}, {0.36f, 0.02f}, {0.62f, 0.00f}},
			SWELL = {{-1.30f, 0.00f}, {-1.10f, 0.10f}, {-0.88f, 0.28f}, {-0.64f, 0.52f}, {-0.40f, 0.76f}, {-0.16f, 0.93f}, {0.04f, 1.00f}, {0.18f, 0.97f}, {0.26f, 0.88f}, {0.30f, 0.76f},
					{0.32f, 0.62f}, {0.35f, 0.48f}, {0.40f, 0.34f}, {0.48f, 0.20f}, {0.62f, 0.09f}, {0.80f, 0.02f}, {1.00f, 0.00f}};
	private static final int KNOTS = 17, PER = 2, ROWS = (KNOTS - 1) * PER + 1, COLS = 26;
	/** How far its ends trail behind its middle, as a share of half its width. */
	private static final float TRAIL = 0.26f;
	private static final Path LINE = new Path();
	private static final float[] CUT = new float[2];

	private Wave() {
	}

	/** The cut at {@code k} (0 to KNOTS - 1), {@code curl} 0 the swell .. 1 the breaker: forward and up. */
	private static void cut(float k, float curl) {
		int i = Math.min(KNOTS - 2, (int) k);
		float f = k - i;
		for (int c = 0; c < 2; c++) {
			float a = at(i - 1, c, curl), b = at(i, c, curl), d = at(i + 1, c, curl), e = at(i + 2, c, curl);
			CUT[c] = 0.5f * (2 * b + (d - a) * f + (2 * a - 5 * b + 4 * d - e) * f * f + (3 * b - a - 3 * d + e) * f * f * f);
		}
	}

	private static float at(int i, int c, float curl) {
		i = Math.max(0, Math.min(KNOTS - 1, i));
		return SWELL[i][c] + (BREAKER[i][c] - SWELL[i][c]) * curl;
	}

	/** How big its cut still is towards its ends: x -1 to 1. Every cut is a small wave of its own, down to nothing. */
	private static float ends(float x) {
		return (float) Math.pow(Math.max(0f, 1f - x * x), 0.80);
	}

	/**
	 * One wave with the middle of its foot at the place, running along the level unit {@code (dx, dz)}. {@code curl}: how
	 * far its lip has gone over; {@code life}: 1 whole .. 0 broken up.
	 */
	public static void draw(Paint p, float x, float y, float z, float dx, float dz, float width, float height, float curl, float life, Ink ink, int seed) {
		if (height < 0.04f || life <= 0.02f) return;
		float t = p.time, rx = -dz, rz = dx, half = width * 0.56f;
		// a wide low wave is still a wave: it is drawn at least as deep as a share of its width
		float deep = Math.max(height, width * 0.20f) * 0.92f;
		p.use(Layer.WATER, FACE, ink).grain(height > 4f ? Paint.G12 : Paint.G16).seed(seed).tone(p.light, 0.5f, 0.5f).life(life);
		for (int i = 0; i < ROWS; i++) {
			float k = i / (float) PER;
			for (int j = 0; j <= COLS; j++) {
				float u = j / (float) COLS * 2f - 1f;
				// closer together towards the ends, where it bends most
				u = u * (1.42f - 0.42f * u * u);
				float e = ends(u), roll = 0.07f * (float) Math.sin(u * 5f + t * 0.17f + seed);
				cut(k, curl * (0.35f + 0.65f * e) + roll);
				float f = CUT[0] * deep * e - u * u * half * TRAIL, h = CUT[1] * height * e * (1f + 0.04f * (float) Math.sin(u * 9f - t * 0.21f));
				p.point(i, j, COLS, x + dx * f + rx * u * half, y + h, z + dz * f + rz * u * half);
			}
		}
		p.sheet(ROWS, COLS, width, height * 3.4f);
		if (life < 0.35f) return;
		// the thick lip of foam, and a line of it along the foot
		lip(p, x, y, z, dx, dz, half, deep, height, curl, 7.7f, 0.055f, 0.92f, life, ink, seed + 1);
		lip(p, x, y, z, dx, dz, half, deep, height, curl, 15.8f, 0.050f, 0.96f, life, ink, seed + 2);
		if (curl > 0.35f) claws(p, x, y, z, dx, dz, width, deep, height, curl, life, ink, seed + 3);
	}

	/**
	 * The wave as its own rider sees it, with the eye at the origin. The crest comes up just far enough for its foam to lie
	 * along the lower edge of the view, and on both sides a horn of water rises past the rider and curls in, like the claws
	 * of a painted wave. {@code grow} 0 to 1; everyone else sees {@link #draw}.
	 */
	public static void ride(Paint p, float x, float y, float z, float dx, float dz, float width, float height, float curl, float grow, float life, Ink ink, int seed) {
		float high = Math.min(height * 1.7f, (-0.50f - 0.05f * height - y) / 1.03f) * (0.35f + 0.65f * grow);
		draw(p, x + dx * 0.25f, y, z + dz * 0.25f, dx, dz, Math.max(width, high * 1.9f), high, curl, life, ink, seed);
		if (life < 0.35f) return;
		for (int side = -1; side <= 1; side += 2) {
			horn(p, side, dx, dz, 1f, 0f, grow, life, ink, seed + 60 + side);
			horn(p, side, dx, dz, 0.62f, 0.45f, grow, life, ink, seed + 70 + side);
		}
	}

	/** One horn beside the rider: up past the shoulder, over, and curled in on itself. {@code big} its size, {@code on} how much further ahead it stands. */
	private static void horn(Paint p, int side, float dx, float dz, float big, float on, float grow, float life, Ink ink, int seed) {
		float t = p.time, rx = -dz * side, rz = dx * side, breath = (float) Math.sin(t * 0.16f + seed), size = 0.34f * big * (1f + 0.10f * breath), wide = 1.42f + 0.34f * on;
		LINE.clear();
		int n = 34;
		for (int i = 0; i <= n; i++) {
			// up out of the crest, then a spiral of a turn and a quarter closing on itself
			float f = i / (float) n * Math.max(0.05f, grow), k = Math.min(1f, f / 0.45f), a = Math.max(0f, f - 0.45f) / 0.55f * (6.4f + 0.5f * breath), q = size * (1f - 0.74f * Math.min(1f, a / 6.9f));
			float out = wide - 0.45f * (1f - k) * (1f - k) + size - (f < 0.45f ? 0f : size - (float) Math.cos(a) * q), up = f < 0.45f ? -1.30f + (1.30f - 0.16f - 0.30f * (1f - big)) * (float) Math.pow(k, 1.25) : -0.16f - 0.30f * (1f - big) + (float) Math.sin(a) * q;
			float ahead = 0.55f + 1.25f * k + 0.05f * a + on, w = 0.025f * (float) Math.sin(f * 11f - t * 0.45f + seed);
			LINE.add(rx * (out + w) + dx * ahead, up + w, rz * (out + w) + dz * ahead);
		}
		LINE.done();
		float r = 0.21f * big;
		Flow.body(p, LINE, 16, r, (f, a) -> r * (float) Math.pow(1f - f, 0.6) * (1f + 0.10f * (float) Math.sin(f * 15f - t * 0.8f)) + 0.006f, 0.4f, 1.6f, life, 0, ink, seed);
	}

	/** The foam claws of the painted waves: short hooks of water curling down off the lip, no two alike. */
	private static void claws(Paint p, float x, float y, float z, float dx, float dz, float width, float deep, float height, float curl, float life, Ink ink, int seed) {
		float t = p.time, rx = -dz, rz = dx, half = width * 0.5f;
		int n = Math.max(5, Math.min(30, Math.round(width / (0.24f + 0.13f * height))));
		for (int i = 0; i < n; i++) {
			// each grows out of the lip, reaches over and is thrown off, one after the other
			float c = (t * 0.035f + Rand.f(seed, i)) % 1f, grow = Rand.hump(0.06f + c * 0.93f, 0.55f);
			float u = ((i + 0.5f + Rand.s(seed, i + 40) * 0.35f) / n * 2f - 1f) * 0.93f, e = ends(u), roll = 0.07f * (float) Math.sin(u * 5f + t * 0.17f + seed);
			cut(7.75f, curl * (0.35f + 0.65f * e) + roll);
			float f = CUT[0] * deep * e - u * u * half * TRAIL, h = CUT[1] * height * e, l = height * e * Rand.in(seed, i + 80, 0.20f, 0.36f) * grow, lean = Rand.s(seed, i + 120) * 0.35f;
			if (l < 0.05f) continue;
			LINE.clear();
			for (int j = 0; j <= 7; j++) {
				float k = j / 7f, a = 0.35f + k * 2.5f, out = l * 0.62f * (float) Math.sin(a) + l * 0.25f * k, down = l * 0.72f * (1f - (float) Math.cos(a)) - l * 0.05f, s = lean * l * k;
				LINE.add(x + dx * (f + out) + rx * (u * half + s), y + h - down, z + dz * (f + out) + rz * (u * half + s));
			}
			LINE.done();
			float w = l * 0.19f;
			Flow.strand(p, LINE, w, k -> w * (1f - 0.86f * k), 0.85f, 0.7f, life, ink, seed + i);
		}
	}

	private static void lip(Paint p, float x, float y, float z, float dx, float dz, float half, float deep, float height, float curl, float k, float thick, float far, float life, Ink ink, int seed) {
		float t = p.time, rx = -dz, rz = dx;
		LINE.clear();
		for (int j = 0; j <= 30; j++) {
			float u = (j / 30f * 2f - 1f) * far;
			float e = ends(u), roll = 0.07f * (float) Math.sin(u * 5f + t * 0.17f + seed);
			cut(k, curl * (0.35f + 0.65f * e) + roll);
			float f = CUT[0] * deep * e - u * u * half * TRAIL, h = CUT[1] * height * e;
			LINE.add(x + dx * f + rx * u * half, y + Math.max(0.02f, h), z + dz * f + rz * u * half);
		}
		LINE.done();
		float r = thick * height;
		Flow.froth(p, LINE, 9, r, (f, a) -> {
			float q = Math.min(1f, Math.min(f, 1f - f) * 5f);
			return r * (float) Math.sqrt(q) * (1f + 0.30f * (float) Math.sin(f * half * 9f + a * 6.28f + t * 0.35f) + 0.15f * (float) Math.sin(f * half * 21f - t * 0.5f));
		}, 0.6f, life, ink, seed);
	}

	/**
	 * The wave being called: the sea heaves up behind the bender, higher and nearer to breaking the more it is charged
	 * ({@code power} 0 to 1; {@code full} once it can grow no more), and a stream runs from each of its shoulders into the
	 * bender's hands. {@code (ax, az)} is the bender's level front.
	 */
	public static void charge(Paint p, Vector3f feet, float ax, float az, Vector3f right, Vector3f left, float power, float grow, boolean full, boolean moon, boolean self, Ink ink, int seed) {
		if (grow <= 0.02f) return;
		float t = p.time, beat = full ? 0.5f + 0.5f * (float) Math.sin(t * 0.55f) : 0f;
		float height = (0.45f + (moon ? 2.5f : 1.55f) * power) * grow * (1f + 0.05f * (float) Math.sin(t * 0.22f)), width = (2.3f + (moon ? 4.2f : 2.4f) * power) * (0.7f + 0.3f * grow);
		// the higher it stands, the further back its foot has to be
		float back = 0.75f + 0.55f * height, x = feet.x - ax * back, z = feet.z - az * back;
		draw(p, x, feet.y, z, ax, az, width, height, 0.10f + 0.55f * power + 0.12f * beat, 1f, ink, seed);
		float w = (0.050f + 0.045f * power) * grow;
		for (int side = -1; side <= 1; side += 2) {
			Vector3f hand = side > 0 ? right : left;
			float rx = -az * side, rz = ax * side, wide = width * 0.30f, high = height * 0.62f;
			if (self) {
				// through one's own eyes: a small wave of its own stands over each hand, curling in
				crest(p, hand, ax, az, rx, rz, 0.13f + 0.12f * power, grow, beat, ink, seed + side);
				continue;
			}
			// out of the swell's shoulder, down and round past the hip, up into the palm
			K[0].set(x + rx * wide, feet.y + high, z + rz * wide);
			K[1].set(feet.x + rx * (0.75f + 0.25f * power) - ax * 0.55f, feet.y + 0.30f + 0.35f * high, feet.z + rz * (0.75f + 0.25f * power) - az * 0.55f);
			K[2].set(feet.x + rx * 0.80f + ax * 0.15f, feet.y + 0.42f + 0.08f * (float) Math.sin(t * 0.3f + side), feet.z + rz * 0.80f + az * 0.15f);
			K[3].set(hand);
			LINE.through(K, 4, 8);
			float len = LINE.length();
			Flow.strand(p, LINE, w * 1.3f, f -> w * (0.45f + 0.95f * (1f - f)) * (1f + 0.30f * (float) Math.sin(f * len * 6f - t * 0.9f)), 0.25f, 1f, 1f, ink, seed + 20 + side);
			Flow.ball(p, hand.x, hand.y, hand.z, w * 1.5f, 0.3f, 1f, 1f, 0, ink, seed + 30 + side);
		}
	}

	/** A tongue of water rising past a hand from behind and curling over towards the middle of the view. */
	private static void crest(Paint p, Vector3f hand, float ax, float az, float rx, float rz, float size, float grow, float beat, Ink ink, int seed) {
		float t = p.time;
		LINE.clear();
		int n = 30;
		for (int i = 0; i <= n; i++) {
			// up along the arm, then a spiral of one turn and a half closing on itself
			float f = i / (float) n * grow, a = Math.max(0f, f - 0.34f) / 0.66f * (7.2f + 0.5f * beat), q = size * (1f - 0.80f * Math.min(1f, a / 7.7f)), up, in, on;
			if (f < 0.34f) {
				float k = f / 0.34f;
				up = -1.05f * (1f - k) + size * 0.10f * k;
				in = -0.55f * (1f - k) * (1f - k) - size;
				on = -0.75f * (1f - k);
			} else {
				up = size * 0.10f + (float) Math.sin(a) * q;
				in = -(float) Math.cos(a) * q;
				on = 0.10f * a / 7f;
			}
			float w = 0.02f * (float) Math.sin(f * 9f - t * 0.35f + seed);
			LINE.add(hand.x - rx * (in + w - 0.09f) + ax * on, hand.y + up + w - 0.03f, hand.z - rz * (in + w - 0.09f) + az * on);
		}
		LINE.done();
		float wide = 0.045f + 0.20f * size;
		Flow.body(p, LINE, 14, wide, (f, a) -> wide * (float) Math.pow(1f - f, 0.55) * (1f + 0.08f * (float) Math.sin(f * 16f - t * 0.7f)) + 0.006f, 0.35f, 1f, 1f, 0, ink, seed + 40);
	}

	private static final Vector3f[] K = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};

	/** Foam and puddles a passing wave leaves on the ground, drying from their edges. */
	public static final class Wet extends Act {
		private final Ink ink;
		private final float dx, dz, width;

		public Wet(Ink ink, float dx, float dz, float width) {
			this.ink = ink;
			this.dx = dx;
			this.dz = dz;
			this.width = width;
			life = 30f;
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float dry = 1f - Rand.smooth(0.25f, 1f, t / life), come = Rand.out(Rand.clamp01(t / 5f), 2f), half = width * 0.48f;
			for (int i = 0; i < 2; i++) {
				float u = (i == 0 ? -0.42f : 0.42f) * half + Rand.s(seed, i) * half * 0.3f, f = Rand.s(seed, i + 40) * 0.7f;
				Flow.puddle(p, ox + dx * f - dz * u, oy + 0.02f + 0.004f * i, oz + dz * f + dx * u, 0f, 1f, 0f, (0.7f + 0.16f * width) * come, dry * 0.9f, ink, seed + i);
			}
			// the lace of foam a wave leaves behind: it creeps on a little, then breaks up
			LINE.clear();
			int n = 30;
			for (int j = 0; j <= n; j++) {
				float u = j / (float) n * 2f - 1f, f = 0.5f * come - 0.55f * u * u + 0.20f * (float) Math.sin(u * width * 1.4f + seed) + 0.09f * (float) Math.sin(u * width * 3.7f + seed * 1.7f);
				LINE.add(ox + dx * f - dz * u * half, oy + 0.035f, oz + dz * f + dx * u * half);
			}
			LINE.done();
			p.use(Layer.WATER, Flow.BAND, ink).grain(Paint.G16).seed(seed).tone(p.light, 0.95f, 0.1f).life(dry);
			p.band(LINE, f -> 0.13f * come * (float) Math.sqrt(Math.max(0f, Math.sin(f * 3.1416f))) * (0.65f + 0.45f * (float) Math.sin(f * width * 5f + seed)), UP);
		}
	}

	private static final Vector3f UP = new Vector3f(0f, 1f, 0f);

	/** Spray thrown off the lip, and foam left behind at the foot; once a tick. */
	public static void spray(Stage s, double x, double y, double z, float dx, float dz, float width, float height, float speed, Ink ink) {
		float rx = -dz, rz = dx, half = width * 0.5f;
		int n = 2 + Math.round(width * 0.55f);
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			float u = Rand.s(q, 0) * 0.85f, e = ends(u), f = (0.75f * e) * height - u * u * half * TRAIL;
			double px = x + dx * f + rx * u * half, py = y + height * e * Rand.in(q, 1, 0.80f, 1.02f), pz = z + dz * f + rz * u * half;
			if (i % 3 == 0) {
				s.motes.add(Motes.Kind.FOAM, ink, px, py, pz, dx * speed * 0.6, 0.05 + 0.06 * Rand.f(q, 2), dz * speed * 0.6, 0.07f + 0.07f * height * 0.4f * Rand.f(q, 3), 9 + 6 * Rand.f(q, 4));
			} else {
				s.motes.add(Motes.Kind.DROP, ink, px, py, pz, dx * speed * 0.75 + Rand.s(q, 5) * 0.06, 0.10 + 0.13 * Rand.f(q, 6), dz * speed * 0.75 + Rand.s(q, 7) * 0.06, 0.04f + 0.04f * Rand.f(q, 8), 16);
			}
		}
		for (int i = 0; i < 2; i++) {
			int q = s.seed();
			float u = Rand.s(q, 0) * 0.9f, f = -1.2f * height;
			s.motes.add(Motes.Kind.FOAM, ink, x + dx * f + rx * u * half, y + 0.12, z + dz * f + rz * u * half, 0, 0.02, 0, 0.12f + 0.10f * Rand.f(q, 1), 12);
		}
	}

	/** What flies past the rider's own eyes at {@code (x, y, z)} while the wave runs on at {@code speed}: spray off both horns, never through the middle of the view. */
	public static void past(Stage s, double x, double y, double z, float dx, float dz, float speed, Ink ink) {
		float rx = -dz, rz = dx;
		for (int i = 0; i < 4; i++) {
			int q = s.seed();
			float side = (i & 1) == 0 ? 1f : -1f, out = side * Rand.in(q, 0, 0.95f, 1.9f), on = Rand.in(q, 1, 1.9f, 3.4f), v = speed * Rand.in(q, 2, 0.45f, 0.8f);
			s.motes.add(i == 3 ? Motes.Kind.FOAM : Motes.Kind.DROP, ink, x + dx * on + rx * out, y - Rand.in(q, 3, 0.25f, 1.0f), z + dz * on + rz * out, dx * v + rx * side * 0.03, 0.09 + 0.13 * Rand.f(q, 4), dz * v + rz * side * 0.03,
					i == 3 ? 0.06f + 0.05f * Rand.f(q, 5) : 0.03f + 0.035f * Rand.f(q, 5), 12);
		}
	}

	/** The wave throwing itself down: crowns of water one after the other along its front, foam running on ahead. */
	public static final class Crash extends Act {
		private final Ink ink;
		private final float dx, dz, width;

		public Crash(Ink ink, float dx, float dz, float width) {
			this.ink = ink;
			this.dx = dx;
			this.dz = dz;
			this.width = width;
			life = 22f;
		}

		@Override
		public void tick(Stage stage) {
			if (age > 4) return;
			// the middle comes down first
			int n = Math.max(2, Math.round(width * 0.36f));
			for (int side = -1; side <= 1; side += 2) {
				float u = side * (age - 1 + Rand.f(seed, age) * 0.6f) / 4f * 0.5f * width;
				if (age == 1 && side > 0) continue;
				double px = x - dz * u + dx * (0.3 - Math.abs(u) * 0.25), pz = z + dx * u + dz * (0.3 - Math.abs(u) * 0.25);
				stage.play(new Splash(ink, (0.9f + 0.16f * width) * (1.15f - 0.13f * age), dx * 0.35f, 1f, dz * 0.35f, true, age == 1)).at(px, y + 0.05, pz);
			}
			for (int i = 0; i < n * 3; i++) {
				int q = stage.seed();
				float u = Rand.s(q, 0) * width * 0.5f, v = Rand.in(q, 1, 0.12f, 0.42f);
				stage.motes.add(i % 3 == 0 ? Motes.Kind.DROP : Motes.Kind.FOAM, ink, x - dz * u, y + 0.3, z + dx * u, dx * v, 0.10 + 0.22 * Rand.f(q, 2), dz * v, 0.09f + 0.10f * Rand.f(q, 3), 14 + 8 * Rand.f(q, 4));
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, gone = Rand.smooth(0.45f, 1f, k), r = width * (0.40f + 0.35f * Rand.out(k * 1.3f, 2f));
			// the wet ground, and two rolls of foam running on over it, the second behind the first
			Flow.puddle(p, ox + dx * width * 0.18f, oy + 0.03f, oz + dz * width * 0.18f, 0f, 1f, 0f, r, 1f - gone, ink, seed);
			for (int i = 0; i < 2; i++) {
				float q = Rand.clamp01((t - i * 3.5f) / (life - 4f));
				if (q <= 0f || q >= 1f) continue;
				float far = (0.4f + (0.9f + 0.30f * width) * Rand.out(q, 1.7f)) * (i == 0 ? 1f : 0.62f), half = width * (0.42f + 0.16f * q), big = (0.20f + 0.035f * width) * (1f - 0.35f * i) * (1f - q * q);
				LINE.clear();
				for (int j = 0; j <= 26; j++) {
					float u = j / 26f * 2f - 1f, f = far * (1f - 0.72f * u * u) + 0.12f * (float) Math.sin(u * 14f + seed);
					LINE.add(ox + dx * f - dz * u * half, oy + big * 0.45f, oz + dz * f + dx * u * half);
				}
				LINE.done();
				Flow.froth(p, LINE, 9, big, (f, a) -> big * Flow.round(Math.min(1f, Math.min(f, 1f - f) * 3.4f)) * (0.85f + 0.32f * (float) Math.sin(f * width * 7f + a * 6.28f + t * 0.4f)), 0.8f, 1f - q * q * 0.9f, ink, seed + i);
			}
		}
	}
}
