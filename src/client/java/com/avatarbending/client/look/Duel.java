package com.avatarbending.client.look;

import org.joml.Vector3f;

import com.avatarbending.client.look.air.Breeze;
import com.avatarbending.client.look.air.Gust;
import com.avatarbending.client.look.fire.Boom;
import com.avatarbending.client.look.fire.Flames;
import com.avatarbending.client.look.water.Flow;
import com.avatarbending.client.look.water.Splash;

/**
 * Two beams driven into one another (decision 139). Each runs from its bender's hands in its element's own shape: a body of
 * fire wound with licks and racing rings, a tunnel of wind strokes round a white heart, a jet of water with foam rings. A
 * push runs down its beam as a swelling with a glint in it. Where they meet both are flung back round a gold star:
 * tongues, crowns and curls of either element, with rings bursting out across the line.
 */
public final class Duel {
	/** What a beam is made of. */
	public enum Kind {
		AIR(Ink.AIR), WATER(Ink.WATER), FIRE(Ink.FIRE), BLUE_FIRE(Ink.BLUE_FIRE);

		public final Ink ink;

		Kind(Ink ink) {
			this.ink = ink;
		}

		boolean fire() {
			return this == FIRE || this == BLUE_FIRE;
		}
	}

	/** Ticks a push's ring takes to run out. */
	public static final float RING = 8f;

	private static final float TAU = 6.2831855f;
	private static final Path LINE = new Path();
	private static final Frame AXIS = new Frame(), F = new Frame();
	private static final Vector3f A = new Vector3f(), B = new Vector3f(), C = new Vector3f();

	/** The beam being drawn: its length, radius and waver, whether its end is free, and where swellings run on it. */
	private static float len, radius, waver, clock;
	private static boolean free;
	private static float[] surges;

	private Duel() {
	}

	// ------------------------------------------------------------------ the beams

	/**
	 * One beam from the hands {@code from} to where it is stopped, {@code to}; {@code r} its radius in blocks, {@code bend}
	 * how far it wavers between its ends, {@code pushes} where swellings are on it (0 the hands .. 1 its end). {@code loose}
	 * when nothing stops it: its end is torn open.
	 */
	public static void beam(Paint p, Vector3f from, Vector3f to, Kind kind, float r, float bend, float life, boolean loose, float[] pushes, int seed) {
		A.set(to).sub(from);
		len = A.length();
		if (len < 0.4f || r < 0.02f || life < 0.03f) return;
		A.div(len);
		AXIS.set(from.x, from.y, from.z, A.x, A.y, A.z);
		radius = r;
		waver = bend;
		free = loose;
		surges = pushes;
		clock = p.time;
		switch (kind) {
			case AIR -> air(p, life, seed);
			case WATER -> water(p, life, kind.ink, seed);
			default -> fire(p, life, kind.ink, seed);
		}
		// the pushes: a glint in the middle of each swelling
		for (float s : pushes) {
			if (s < 0.05f || s > 0.97f) continue;
			middle(s, B);
			star(p, B.x, B.y, B.z, r * 2.3f * Rand.hump(s * 0.9f + 0.08f, 0.6f), kind.ink);
		}
		Flames.light(p, from.x, from.y, from.z, r * 1.6f, 0.8f * life, kind.ink);
	}

	/** The middle of the beam {@code f} of the way along: it wavers between its two ends, which stay where they are. */
	private static Vector3f middle(float f, Vector3f out) {
		float pin = (float) Math.sin(Math.PI * f) * waver;
		return AXIS.at(len * f, pin * (float) Math.sin(f * 7f - clock * 0.9f), 0.6f * pin * (float) Math.sin(f * 4.6f + clock * 0.7f + 1.3f), out);
	}

	/** A point on the beam's skin: {@code q} times as far from its middle as the beam is thick there. */
	private static Vector3f skin(float f, float q, float angle, Vector3f out) {
		middle(f, out);
		float w = girth(f) * q, c = (float) Math.cos(angle) * w, s = (float) Math.sin(angle) * w;
		return out.add(AXIS.rx * c + AXIS.ux * s, AXIS.ry * c + AXIS.uy * s, AXIS.rz * c + AXIS.uz * s);
	}

	/** How thick it is there: thin at the hands, pressed wide where it is stopped, swollen where a push runs. */
	private static float girth(float f) {
		float d = f * len, w = 0.34f + 0.66f * Rand.smooth(0f, 2.4f, d);
		if (!free) w *= 1f + 0.40f * Rand.smooth(len - 1.6f, len, d);
		for (float s : surges) {
			float g = (f - s) * len / 0.9f;
			w += 0.62f * (float) Math.exp(-g * g);
		}
		return radius * w;
	}

	private static void line(float from, float to, int steps) {
		LINE.clear();
		for (int i = 0; i <= steps; i++) LINE.add(middle(from + (to - from) * i / steps, A));
		LINE.done();
	}

	private static void fire(Paint p, float life, Ink ink, int seed) {
		float t = p.time, l = len;
		int steps = Math.max(12, Math.min(44, (int) (len * 2.2f)));
		line(0f, 1f, steps);
		float r = radius;
		p.use(Layer.FLAME, Flames.TORN, ink).grain(r > 0.9f ? Paint.G12 : Paint.G16).seed(seed).tone(0.95f, free ? 0.5f : 0.10f, 0.75f).life(life).twist(2.4f, -t * 0.16f);
		p.body(LINE, 18, r, (f, a) -> 0.66f * girth(f) * (1f + 0.10f * (float) Math.sin(f * l * 1.7f - t * 1.5f + a * 12.566f + seed)) * (free ? 1f - 0.7f * Rand.smooth(0.84f, 1f, f) : 1f));
		p.use(Layer.FLAME, Flames.COAT, ink).grain(r > 0.9f ? Paint.G12 : Paint.G16).seed(seed + 9).tone(0.60f, free ? 0.6f : 0.35f, 0.75f).life(life * 0.58f, life * 0.46f).twist(3.6f, -t * 0.12f);
		p.body(LINE, 18, r, (f, a) -> 1.02f * girth(f) * (1f + 0.09f * (float) Math.sin(f * l * 1.2f - t * 1.2f + a * 12.566f + seed * 2)) * (free ? 1f - 0.6f * Rand.smooth(0.80f, 1f, f) : 1f));
		// licks winding along it
		int licks = Math.max(4, Math.min(12, (int) (len * 0.9f)));
		for (int k = 0; k < licks; k++) {
			float c = (t * 0.9f / len + k / (float) licks + Rand.f(seed, k) * 0.05f) % 1f, a = k * 2.4f - t * 0.25f, long_ = Math.min(0.5f, 2.2f / len);
			if (c + long_ > 1f) continue;
			LINE.clear();
			for (int i = 0; i <= 9; i++) {
				float g = i / 9f;
				LINE.add(skin(c + long_ * g, 0.78f + 0.62f * g, a + g * 2.0f, B));
			}
			LINE.done();
			float half = r * 0.24f;
			p.use(Layer.FLAME, Flames.TONGUE, ink).grain(half < 0.16f ? Paint.G24 : Paint.G16).seed(seed + 60 + k).tone(0.62f, 0.35f, 0.4f).life(life * 0.9f);
			p.ribbon(LINE, f -> half);
		}
		// rings of fire racing to where it is stopped
		int rings = Math.max(2, Math.min(5, (int) (len * 0.35f)));
		for (int k = 0; k < rings; k++) {
			float f = (t * 0.75f / len + k / (float) rings) % 1f;
			if (f * len < 0.8f) continue;
			middle(f, B);
			F.set(B.x, B.y, B.z, AXIS.fx, AXIS.fy, AXIS.fz);
			float q = girth(f) * 1.18f;
			for (int h = 0; h < 2; h++) Flames.crescent(p, F, 0f, q, t * 0.5f + k * 2.1f + h * 3.1416f, 2.3f, q * 0.26f, life, 0.10f, ink, seed + k * 7 + h);
		}
	}

	private static void air(Paint p, float life, int seed) {
		float t = p.time, r = radius;
		// the white heart
		int steps = Math.max(12, Math.min(40, (int) (len * 2f)));
		line(0f, 1f, steps);
		Breeze.stroke(p, LINE, r * 0.30f, f -> r * (0.13f + 0.17f * Rand.smooth(0f, 0.2f, f)) * girth(f) / r, 0.95f, 1.6f, life, 0, seed);
		// strokes racing down it on a spiral
		int n = Math.max(6, Math.min(14, (int) (len * 1.1f)));
		for (int k = 0; k < n; k++) {
			float h = Rand.f(seed, k), u = (t * 0.85f / len + k / (float) n + h * 0.08f) % 1f, long_ = Math.min(0.6f, 3.6f / len), head = Math.min(1f, u * (1f + long_)), tail = Math.max(0f, u * (1f + long_) - long_);
			if (head - tail < 0.05f) continue;
			LINE.clear();
			for (int i = 0; i <= 20; i++) {
				float f = tail + (head - tail) * i / 20f;
				LINE.add(skin(f, 0.80f + 0.35f * h, k * 2.4f + f * len * 1.15f + t * 0.10f, B));
			}
			LINE.done();
			Breeze.stroke(p, LINE, r * (0.13f + 0.08f * h), 0.75f, life * Rand.smooth(0f, 0.12f, u) * (1f - 0.4f * Rand.smooth(0.9f, 1f, u)), k % 3 == 0 ? 1 : 0, seed + k * 3);
		}
		// rings of wind sliding out with them
		int rings = Math.max(3, Math.min(7, (int) (len * 0.5f)));
		for (int k = 0; k < rings; k++) {
			float u = (t * 0.55f / len + k / (float) rings) % 1f, sway = 0.24f * (k % 2 == 0 ? 1 : -1);
			middle(u, B);
			C.set(AXIS.fx + AXIS.rx * sway + AXIS.ux * sway * 0.6f, AXIS.fy + AXIS.ry * sway + AXIS.uy * sway * 0.6f, AXIS.fz + AXIS.rz * sway + AXIS.uz * sway * 0.6f).normalize();
			float q = girth(u) * 1.32f, w = r * 0.13f;
			Breeze.ring(p, B.x, B.y, B.z, C.x, C.y, C.z, q * 0.94f, q * 1.05f, t * 0.4f * (k % 2 == 0 ? 1 : -1) + k * 1.9f, 5.0f * (k % 2 == 0 ? 1 : -1), w, 0.7f, 0.8f, life * Rand.smooth(0f, 0.1f, u), k % 2 == 0 ? 0 : 1, seed + 40 + k);
		}
	}

	private static void water(Paint p, float life, Ink ink, int seed) {
		float t = p.time, l = len, r = radius;
		int steps = Math.max(12, Math.min(44, (int) (len * 2.2f)));
		line(0f, 1f, steps);
		// pressure: swells of water racing down it
		Flow.body(p, LINE, 18, r, (f, a) -> 0.80f * girth(f) * (1f + 0.13f * (float) Math.pow(Math.max(0f, Math.sin(f * l * 1.7f - t * 1.7f)), 2.0)) * Flow.round(f * l / 0.25f) * Flow.round((1f - f) * l / Math.max(0.2f, r * (free ? 1f : 0.4f))),
				0.34f, 1f, life, 0, ink, seed);
		// ribbons wound about it, white on their edge
		for (int k = 0; k < 2; k++) {
			LINE.clear();
			int m = Math.min(94, (int) (len * 6f) + 12);
			for (int i = 0; i <= m; i++) {
				float f = i / (float) m;
				LINE.add(skin(f, 1.22f + 0.14f * (float) Math.sin(f * l * 0.9f - t * 0.5f), -f * l * 1.7f - t * 0.55f + k * 3.1416f, B));
			}
			LINE.done();
			float w = r * 0.13f;
			Flow.strand(p, LINE, w, f -> w * Math.min(1f, f * 6f) * Math.min(1f, (1f - f) * 8f), 0.45f, 1f, life, ink, seed + 5 + k);
		}
		// rings of foam racing down it
		int rings = Math.max(2, Math.min(5, (int) (len * 0.4f)));
		for (int k = 0; k < rings; k++) {
			float f = (t * 0.8f / len + k / (float) rings) % 1f, show = Math.min(1f, Math.min(f, 1f - f) * len * 1.2f);
			LINE.clear();
			for (int j = 0; j <= 20; j++) LINE.add(skin(f, 0.86f, j / 20f * TAU, B));
			LINE.done();
			float w = r * 0.17f * show;
			Flow.froth(p, LINE, 7, r * 0.17f, (g, a) -> w * (0.85f + 0.3f * (float) Math.sin(g * 31.4f + t)), 1f, life, ink, seed + 40 + k);
		}
	}

	// ------------------------------------------------------------------ where they meet

	/**
	 * Where the beams meet: {@code axis} is the unit way from a's side to b's, {@code size} its radius in blocks, {@code
	 * shock} how hard a push has just struck it (1 as it arrives .. 0).
	 */
	public static void meet(Paint p, Vector3f at, Vector3f axis, Kind a, Kind b, float size, float shock, int seed) {
		float t = p.time;
		flung(p, at, -axis.x, -axis.y, -axis.z, a, size * (1f + 0.35f * shock), seed);
		flung(p, at, axis.x, axis.y, axis.z, b, size * (1f + 0.35f * shock), seed + 50);
		// rings bursting out across the line, one of either element after the other, each tipped its own way
		for (int k = 0; k < 2; k++) {
			float run = t * 0.075f + k / 2f, u = run % 1f;
			int n = (int) run * 2 + k;
			tip(axis, n * 2.4f, 0.42f);
			across(p, at, C, (n & 1) == 0 ? a : b, size * (0.7f + 1.5f * Rand.out(u, 1.8f)), size * 0.13f * (1f - 0.8f * u), 1f - Rand.smooth(0.45f, 1f, u), n * 1.7f, seed + 90 + k);
		}
		// lines of force, thrown out again and again
		for (int k = 0; k < 12; k++) {
			float run = t * 0.16f + Rand.f(seed, k), u = run % 1f;
			int n = (int) run;
			float ang = k * TAU / 12f + Rand.s(seed + n * 31, k) * 0.35f, from = size * (0.8f + 1.5f * Rand.out(u, 1.7f)), long_ = size * Rand.in(seed + n * 31, k + 20, 0.5f, 1.1f) * (1f - u);
			float tilt = Rand.s(seed + n * 31, k + 40) * 0.45f;
			F.set(at.x, at.y, at.z, axis.x, axis.y, axis.z);
			F.dir(tilt, (float) Math.cos(ang), (float) Math.sin(ang), C).normalize();
			dash(p, at.x + C.x * (from + long_), at.y + C.y * (from + long_), at.z + C.z * (from + long_), C.x, C.y, C.z, 0.055f * size + 0.02f, long_, 1f - Rand.smooth(0.6f, 1f, u), (k & 1) == 0 ? a.ink : b.ink, seed + k);
		}
		float beat = 1f + 0.12f * (float) Math.sin(t * 1.7f) + 0.55f * shock;
		glint(p, at, size * 1.7f * beat, 0.04f * (float) Math.sin(t * 0.31f));
		glint(p, at, size * 0.95f * beat, 0.785f);
		Flames.light(p, at.x - axis.x * size * 0.5f, at.y - axis.y * size * 0.5f, at.z - axis.z * size * 0.5f, size * 2.6f, 0.9f, a.ink);
		Flames.light(p, at.x + axis.x * size * 0.5f, at.y + axis.y * size * 0.5f, at.z + axis.z * size * 0.5f, size * 2.6f, 0.9f, b.ink);
	}

	/** The great star where they meet: nearly all of it white, gold only at its edge. */
	private static void glint(Paint p, Vector3f at, float size, float roll) {
		p.use(Layer.FLAME, Flames.STAR, Ink.GOLD).grain(size > 1f ? Paint.G12 : Paint.G16).tone(0.95f, 0.5f, 0.5f).face(at.x, at.y, at.z, size, size, roll);
	}

	/** The ring a push sends out across the line when it strikes the point, {@code age} ticks ago (gone after {@link #RING}). */
	public static void ring(Paint p, Vector3f at, Vector3f axis, Kind by, float size, float age, int seed) {
		if (age < 0f || age >= RING) return;
		tip(axis, seed, 0.28f);
		float f = age / RING;
		across(p, at, C, by, size * (0.6f + 2.8f * Rand.out(Math.min(1f, f + 0.05f), 2.2f)), size * 0.18f * (1f - Rand.smooth(0.1f, 1f, f)) + 0.02f, 1f - Rand.smooth(0.5f, 1f, f), seed * 0.7f + age * 0.1f, seed + 97);
	}

	/** The way {@code axis} tipped over by {@code much} towards the side at {@code angle}, left in {@link #C}. */
	private static void tip(Vector3f axis, float angle, float much) {
		F.set(0f, 0f, 0f, axis.x, axis.y, axis.z).dir(1f, much * (float) Math.cos(angle), much * (float) Math.sin(angle), C).normalize();
	}

	/** One element thrown back from the point along the unit {@code (bx, by, bz)}, towards its own bender. */
	private static void flung(Paint p, Vector3f at, float bx, float by, float bz, Kind kind, float size, int seed) {
		float t = p.time;
		F.set(at.x, at.y, at.z, bx, by, bz);
		if (kind.fire()) {
			for (int k = 0; k < 13; k++) {
				float run = t * 0.095f + Rand.f(seed, k), u = run % 1f;
				int n = (int) run;
				float ang = k * TAU / 13f + Rand.s(seed + n * 17, k) * 0.3f, l = size * Rand.in(seed + n * 17, k + 20, 1.0f, 1.7f) * (0.45f + 0.75f * Rand.out(u, 2f));
				F.at(size * (0.04f + 0.5f * u), size * (0.25f + 0.55f * u) * (float) Math.cos(ang), size * (0.25f + 0.55f * u) * (float) Math.sin(ang), A);
				F.dir(0.10f, (float) Math.cos(ang), (float) Math.sin(ang), B);
				F.dir(0.95f, 0.10f * (float) Math.cos(ang + 1.2f), 0.10f * (float) Math.sin(ang + 1.2f), C);
				Flames.curl(p, A.x, A.y, A.z, B.x * l, B.y * l, B.z * l, C.x * l, C.y * l, C.z * l, size * 0.24f * (1f - 0.5f * u), 1f - Rand.smooth(0.45f, 1f, u) * 0.92f, 0.35f - 0.5f * u, kind.ink, seed + k);
			}
			return;
		}
		if (kind == Kind.WATER) {
			for (int k = 0; k < 2; k++) {
				float u = (t * 0.11f + k * 0.5f) % 1f, out = Rand.out(u, 1.8f);
				Flow.crown(p, at.x + bx * size * 0.2f * u, at.y + by * size * 0.2f * u, at.z + bz * size * 0.2f * u, bx, by, bz, size * (0.30f + 0.5f * out), size * 0.95f * Rand.hump(0.10f + 0.88f * u, 0.4f), size * (0.4f + 0.8f * out),
						1f - Rand.smooth(0.55f, 1f, u), kind.ink, seed + k * 3 + (int) (t * 0.11f + k * 0.5f) * 7);
			}
			return;
		}
		for (int k = 0; k < 6; k++) {
			float run = t * 0.085f + k / 6f, u = run % 1f, out = Rand.out(u, 1.7f), from = k * TAU / 6f + (int) run * 2.1f + u * 1.6f;
			LINE.clear();
			for (int i = 0; i <= 16; i++) {
				float f = i / 16f, q = size * (0.30f + 1.25f * out) * (0.62f + 0.38f * f);
				F.round(size * (0.10f + 0.75f * out * (1f - 0.55f * f)), q, from + 1.9f * f, A);
				LINE.add(A);
			}
			LINE.done();
			Breeze.stroke(p, LINE, size * 0.17f * (1f - 0.55f * u), 0.75f, Rand.smooth(0f, 0.12f, u) * (1f - Rand.smooth(0.55f, 1f, u)), k % 3 == 2 ? 1 : 0, seed + k);
		}
	}

	/** A ring of an element round the line. */
	private static void across(Paint p, Vector3f at, Vector3f axis, Kind kind, float r, float half, float life, float turn, int seed) {
		if (life < 0.03f || half < 0.01f) return;
		F.set(at.x, at.y, at.z, axis.x, axis.y, axis.z);
		if (kind.fire()) {
			for (int h = 0; h < 3; h++) Flames.crescent(p, F, 0f, r, turn + h * TAU / 3f, 1.7f, half, life, 0.2f, kind.ink, seed + h);
		} else if (kind == Kind.WATER) {
			for (int h = 0; h < 3; h++) {
				LINE.clear();
				for (int j = 0; j <= 14; j++) LINE.add(F.round(0f, r, turn + h * TAU / 3f + 1.8f * j / 14f, A));
				LINE.done();
				Flow.strand(p, LINE, half, f -> half * (float) Math.sin(f * 3.0f + 0.07f), 0.6f, 1f, life, kind.ink, seed + h);
			}
		} else {
			for (int h = 0; h < 3; h++) Breeze.ring(p, at.x, at.y, at.z, axis.x, axis.y, axis.z, r * 0.93f, r, turn + h * TAU / 3f, 1.9f, half * 0.8f, 0.7f, 0.8f, life, 0, seed + h);
		}
	}

	private static void dash(Paint p, float x, float y, float z, float dx, float dy, float dz, float half, float l, float life, Ink ink, int seed) {
		if (life <= 0.03f || l < 0.03f) return;
		p.use(Layer.WIND, Breeze.DASH, ink).grain(half < 0.05f ? Paint.G48 : Paint.G24).seed(seed).tone(p.light, 0.5f, 0.5f).life(life);
		p.stand(x - dx * l, y - dy * l, z - dz * l, dx * l, dy * l, dz * l, half);
	}

	private static void star(Paint p, float x, float y, float z, float size, Ink ink) {
		if (size < 0.03f) return;
		p.use(Layer.FLAME, Flames.STAR, ink).grain(size > 0.8f ? Paint.G12 : Paint.G16).face(x, y, z, size, size, 0f);
	}

	/** Once a tick: what flies off the point, some of either element. */
	public static void tick(Stage s, double x, double y, double z, Vector3f axis, Kind a, Kind b, float size) {
		F.set(0f, 0f, 0f, axis.x, axis.y, axis.z);
		for (int i = 0; i < 6; i++) {
			int q = s.seed();
			Kind kind = (i & 1) == 0 ? a : b;
			float back = (i & 1) == 0 ? -1f : 1f, ang = Rand.f(q, 1) * TAU, v = Rand.in(q, 2, 0.20f, 0.45f);
			F.dir(back * Rand.in(q, 3, 0.1f, 0.6f), (float) Math.cos(ang), (float) Math.sin(ang), A);
			Motes.Kind what = kind.fire() ? (i < 2 ? Motes.Kind.LICK : Motes.Kind.EMBER) : kind == Kind.WATER ? (i < 2 ? Motes.Kind.FOAM : Motes.Kind.DROP) : (i < 2 ? Motes.Kind.STAR : Motes.Kind.WISP);
			float big = switch (what) {
				case LICK -> 0.20f * size;
				case STAR -> 0.10f * size;
				default -> 0.05f + 0.05f * Rand.f(q, 4);
			};
			s.motes.add(what, kind.ink, x + A.x * size * 0.4, y + A.y * size * 0.4, z + A.z * size * 0.4, A.x * v, A.y * v + 0.03, A.z * v, big, 10 + 10 * Rand.f(q, 5));
		}
		if ((a.fire() || b.fire()) && (s.seed() & 3) == 0) {
			int q = s.seed();
			s.motes.add(Motes.Kind.SMOKE, Ink.SMOKE, x + Rand.s(q, 0) * size * 0.6, y + size * 0.9, z + Rand.s(q, 1) * size * 0.6, Rand.s(q, 2) * 0.03, 0.11, Rand.s(q, 3) * 0.03, 0.30f * size, 20 + 10 * Rand.f(q, 4));
		}
	}

	/** A push reaching the point, once: a shower of its element. */
	public static void pushed(Stage s, double x, double y, double z, Kind by, float size) {
		Motes.Kind what = by.fire() ? Motes.Kind.EMBER : by == Kind.WATER ? Motes.Kind.DROP : Motes.Kind.WISP;
		for (int i = 0; i < 14; i++) {
			int q = s.seed();
			float a = Rand.f(q, 0) * TAU, up = Rand.s(q, 1), c = (float) Math.sqrt(1f - up * up), v = Rand.in(q, 2, 0.25f, 0.55f);
			s.motes.add(what, by.ink, x, y, z, Math.cos(a) * c * v, up * v + 0.05, Math.sin(a) * c * v, 0.05f + 0.06f * Rand.f(q, 3), 10 + 10 * Rand.f(q, 4));
		}
		for (int i = 0; i < 3; i++) {
			int q = s.seed();
			s.motes.add(Motes.Kind.STAR, Ink.GOLD, x, y, z, Rand.s(q, 0) * 0.25, Rand.s(q, 1) * 0.25 + 0.05, Rand.s(q, 2) * 0.25, 0.14f * size, 10 + 4 * Rand.f(q, 3));
		}
	}

	/** An element breaking over a place at the end of it all; {@code n} is the unit way it bursts. */
	public static Act burst(Kind kind, float size, float nx, float ny, float nz) {
		return switch (kind) {
			case AIR -> new Gust.Burst(size, nx, ny, nz, 0);
			case WATER -> new Splash(kind.ink, size, nx, ny, nz, false, true);
			default -> new Boom(kind.ink, size, nx, ny, nz, false);
		};
	}
}
