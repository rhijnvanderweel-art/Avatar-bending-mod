package com.avatarbending.client.look.air;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * A blade of air (decision 139), the crescent of the Gale Slash symbol: a hard white keen edge bent forward like a new
 * moon, two wings of brushed air sweeping back from it (so it has a body from behind, from the side and from above), its
 * own echoes trailing after it, and a thin stroke drawn out of either tip. The wind staff's blade carries gold on its edge;
 * Sky Tempest's slices are the same blade, small and bare.
 */
public final class Blade {
	/** Gale Slash, the wind staff's sweep, Sky Tempest's slice. */
	public static final int GALE = 0, STAFF = 1, SLICE = 2;

	private static final Path LINE = new Path();
	private static final Vector3f SIDE = new Vector3f(), UP = new Vector3f(), ACROSS = new Vector3f(), FLAT = new Vector3f();
	private static final int ROWS = 22, COLS = 4;

	private Blade() {
	}

	/**
	 * The blade at {@code (x, y, z)}, flying along the unit {@code (dx, dy, dz)}, tilted about its flight by {@code roll}
	 * (radians): {@code hw} is half its width, {@code flown} how far it is from the hand, {@code t} its age.
	 */
	public static void draw(Paint p, float x, float y, float z, float dx, float dy, float dz, float roll, float hw, int kind, float flown, float t, int seed) {
		float grow = Rand.out(Math.min(1f, (t + 0.6f) / 3f), 2f);
		Breeze.square(dx, dy, dz, SIDE, UP);
		float c = (float) Math.cos(roll), s = (float) Math.sin(roll);
		ACROSS.set(SIDE.x * c + UP.x * s, SIDE.y * c + UP.y * s, SIDE.z * c + UP.z * s);
		FLAT.set(UP.x * c - SIDE.x * s, UP.y * c - SIDE.y * s, UP.z * c - SIDE.z * s);
		float w = hw * (0.55f + 0.45f * grow);
		// its echoes, thinner and thinner, a little behind
		int echoes = kind == SLICE ? 1 : 2;
		for (int k = echoes; k >= 1; k--) {
			float back = Math.min(flown, hw * 0.62f * k);
			if (back < 0.1f) continue;
			wings(p, x - dx * back, y - dy * back, z - dz * back, dx, dy, dz, w * (1f - 0.13f * k), 0.75f, 0.30f - 0.1f * k, 1f - 0.18f * k, Math.min(3, k), seed + k * 11);
		}
		wings(p, x, y, z, dx, dy, dz, w, 1f, 0.95f, 1f, 0, seed);
		// the keen edge, a line of white that is seen from anywhere
		LINE.clear();
		for (int i = 0; i <= 28; i++) edge(LINE, x, y, z, dx, dy, dz, w, i / 28f * 2f - 1f, 0.012f);
		LINE.done();
		float edge = 0.020f + 0.026f * w;
		p.use(Layer.WIND, Breeze.DASH, Ink.AIR).grain(edge < 0.05f ? Paint.G48 : Paint.G32).seed(seed).tone(1f, 1f, 0f);
		p.ribbon(LINE, f -> edge * (float) Math.pow(Math.max(0f, Math.sin(f * Math.PI)), 0.5) + 0.008f);
		// gold runs before the staff's keen edge; a glint runs along every edge
		if (kind == STAFF) {
			LINE.clear();
			for (int i = 0; i <= 24; i++) edge(LINE, x, y, z, dx, dy, dz, w * 1.03f, (i / 24f * 2f - 1f) * 0.9f, 0.05f + 0.03f * w);
			LINE.done();
			float gold = 0.034f + 0.022f * w;
			p.use(Layer.WIND, Breeze.STROKE, Ink.GOLD).grain(Breeze.grain(gold)).seed(seed + 5).tone(1f, 1f, 0.5f);
			p.ribbon(LINE, f -> gold * (float) Math.sin(f * Math.PI) + 0.006f);
		}
		float run = (t * 0.17f + seed * 0.37f) % 1.4f;
		if (run < 1f) {
			LINE.clear();
			edge(LINE, x, y, z, dx, dy, dz, w, run * 2f - 1f, 0.05f);
			Breeze.star(p, LINE.x[0], LINE.y[0], LINE.z[0], (0.12f + 0.16f * hw) * (float) Math.sin(run * Math.PI), 0f);
		}
		// a stroke drawn out of either tip, rolling in on itself as it is left behind
		float tail = Math.min(flown + 0.2f, hw * 2.6f);
		for (int k = -1; k <= 1; k += 2) {
			LINE.clear();
			for (int i = 0; i <= 18; i++) {
				float f = i / 18f, back = tail * (1f - f) + hw * 0.62f * f, a = (1f - f) * 4.2f + t * 0.25f, q = hw * 0.16f * (1f - f);
				float out = k * (w * (0.97f - 0.12f * (1f - f)) - q + q * (float) Math.cos(a)), up = q * (float) Math.sin(a);
				LINE.add(x + ACROSS.x * out + FLAT.x * up - dx * back, y + ACROSS.y * out + FLAT.y * up - dy * back, z + ACROSS.z * out + FLAT.z * up - dz * back);
			}
			LINE.done();
			Breeze.stroke(p, LINE, 0.030f + 0.030f * hw, 0.45f, 1f, 0, seed + 60 + k);
		}
		// dashes torn along behind the middle
		int n = kind == SLICE ? 3 : 6;
		for (int k = 0; k < n; k++) {
			float h = Rand.f(seed, k + 40), run2 = (t * (0.13f + 0.06f * h) + h * 5f) % 1f, u = ((k + 0.5f) / n * 2f - 1f) * 0.8f + 0.1f * Rand.s(seed, k + 50), back = hw * 0.35f + (tail - hw * 0.35f) * run2;
			float out = u * w;
			Breeze.dash(p, x + ACROSS.x * out - dx * back, y + ACROSS.y * out - dy * back, z + ACROSS.z * out - dz * back, dx, dy, dz, 0.020f, hw * (0.35f + 0.3f * h), Math.min(1f, (1f - run2) * 1.8f), seed + k);
		}
	}

	/** Adds the point of the keen edge at {@code u} (-1 to 1 across), {@code ahead} blocks before it. */
	private static void edge(Path out, float x, float y, float z, float dx, float dy, float dz, float w, float u, float ahead) {
		float a = u * 1.22f, o = w * (float) Math.sin(a) / 0.939f, f = w * 0.30f - w * 1.05f * (1f - (float) Math.cos(a)) + ahead;
		out.add(x + ACROSS.x * o + dx * f, y + ACROSS.y * o + dy * f, z + ACROSS.z * o + dz * f);
	}

	/**
	 * The two wings behind the keen edge: they open {@code open} (radians, half the angle between them) and sweep back
	 * furthest in the middle.
	 */
	private static void wings(Paint p, float x, float y, float z, float dx, float dy, float dz, float w, float deep, float full, float life, int sheer, int seed) {
		for (int side = -1; side <= 1; side += 2) {
			p.use(Layer.WIND, Breeze.BLADE, Ink.AIR).grain(w < 1.1f ? Paint.G24 : Paint.G16).seed(seed + side).tone(p.light, full, 0.55f).life(life).sheer(sheer);
			for (int i = 0; i < ROWS; i++) {
				float u = i / (ROWS - 1f) * 2f - 1f, a = u * 1.22f, sn = (float) Math.sin(a), cs = (float) Math.cos(a);
				float o = w * sn / 0.939f, f = w * 0.30f - w * 1.05f * (1f - cs);
				// how far the wing sweeps back here, and how it lifts off the other one
				float depth = w * 0.62f * deep * (float) Math.pow(Math.max(0f, 1f - u * u), 0.75), lift = side * depth * 0.42f;
				for (int j = 0; j <= COLS; j++) {
					float g = 1f - j / (float) COLS, b = depth * g, l = lift * (float) Math.pow(g, 1.3);
					// it narrows as it goes back, like the inside of a new moon
					float in = o * (1f - 0.16f * g);
					p.point(i, j, COLS, x + ACROSS.x * in + dx * (f - b) + FLAT.x * l, y + ACROSS.y * in + dy * (f - b) + FLAT.y * l, z + ACROSS.z * in + dz * (f - b) + FLAT.z * l);
				}
			}
			p.sheet(ROWS, COLS, w * 0.62f * deep, w * 2.3f);
		}
	}

	/** Once a tick while it flies. */
	public static void tick(Stage s, double x, double y, double z, double vx, double vy, double vz, float hw, int rgb) {
		int q = s.seed();
		s.motes.add(Motes.Kind.WISP, Ink.AIR, x + Rand.s(q, 0) * hw * 0.8, y + Rand.s(q, 1) * 0.3, z + Rand.s(q, 2) * hw * 0.8, vx * 0.25, vy * 0.25, vz * 0.25, 0.05f, 8);
		double floor = s.ground.floor(x, y, z);
		if (!Double.isNaN(floor) && y - floor < 1.7 && Rand.f(q, 3) < 0.7f) {
			s.motes.add(Motes.Kind.DUST, Ink.DUST, Breeze.pale(rgb), x + Rand.s(q, 4) * hw, floor + 0.2, z + Rand.s(q, 5) * hw, vx * 0.12, 0.05, vz * 0.12, 0.24f, 16);
		}
	}

	/**
	 * Wind drawn in while a slash is charged: arcs racing round the bender's middle, tighter and whiter the longer it is
	 * held, and a glint on the hand that holds it back. {@code power} 0 to 1.
	 */
	public static void charge(Paint p, Vector3f feet, float height, Vector3f hand, float power, float grow, boolean self, int seed) {
		if (grow < 0.03f) return;
		float t = p.time, y = feet.y + height * (self ? 0.42f : 0.58f);
		int n = 3;
		for (int k = 0; k < n; k++) {
			float h = Rand.f(seed, k), r = Rand.lerp(1.55f, 0.95f, power) + 0.16f * k + 0.10f * (float) Math.sin(t * 0.21f + k * 2f), tilt = 0.16f * (float) Math.sin(t * 0.07f + k * 2.1f);
			float ax = tilt, az = 0.14f * (float) Math.cos(t * 0.08f + k * 1.7f), l = 1f / (float) Math.sqrt(ax * ax + 1f + az * az);
			Breeze.ring(p, feet.x, y + (k - 1) * 0.17f, feet.z, ax * l, l, az * l, r * 1.14f, r, -t * (0.24f + 0.26f * power) - k * 2.09f - h, -(1.5f + 1.0f * power), (0.045f + 0.055f * power) * (self ? 0.7f : 1f) * grow,
					0.35f + 0.5f * power, 0.8f, grow, self ? 1 : 0, seed + k);
		}
		if (power > 0.98f) {
			float beat = 0.5f + 0.5f * (float) Math.sin(t * 0.7f);
			Breeze.star(p, hand.x, hand.y, hand.z, (self ? 0.13f : 0.24f) + 0.06f * beat, 0f);
		}
	}
}
