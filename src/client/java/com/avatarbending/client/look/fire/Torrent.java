package com.avatarbending.client.look.fire;

import org.joml.Vector3f;

import com.avatarbending.client.look.Frame;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * A torrent of fire from both fists (Flame Stream and Inferno Blast; decision 139): a white-hot strand leaves each fist,
 * the two twist round one another and swell into one roaring body whose end tears into tongues. Inferno Blast adds wheels
 * of gold crescents turning at the fists and rings of fire racing down the blast; at noon a whole sun opens behind them.
 */
public final class Torrent {
	private static final Path LINE = new Path();
	private static final Frame AXIS = new Frame();
	private static final Vector3f A = new Vector3f(), B = new Vector3f();

	private Torrent() {
	}

	/** What kind: Flame Stream, Inferno Blast, or Inferno Blast at noon. */
	public enum Kind {
		STREAM, INFERNO, NOON
	}

	/**
	 * Draws one from the fists {@code right} and {@code left} along {@code dir} from {@code eye}: {@code grow} 0 just let
	 * out .. 1 at its full {@code range}; {@code self} when seen through its bender's own eyes (then it starts further out
	 * and is thinner, so the view stays open).
	 */
	public static void draw(Paint p, Vector3f right, Vector3f left, Vector3f eye, Vector3f dir, float range, float radius, float grow, Kind kind, Ink ink, boolean self,
			int seed) {
		float t = p.time, len = range * Math.max(0.15f, grow);
		// it leaves the fists thin and only opens as it gets going
		radius *= 0.25f + 0.75f * grow;
		AXIS.set(eye.x, eye.y, eye.z, dir.x, dir.y, dir.z);
		AXIS.at(0f, 0f, self ? -0.10f : -0.22f, A);
		AXIS.set(A.x, A.y, A.z, dir.x, dir.y, dir.z);
		boolean big = kind != Kind.STREAM;
		float from = Math.min(len * 0.4f, self ? Math.min(2.4f, range * 0.28f) : Math.min(1.6f, range * 0.16f));
		// the strands, twisting round one another
		for (int side = -1; side <= 1; side += 2) {
			Vector3f fist = side > 0 ? right : left;
			float reach = Math.min(len * 0.86f, 11f + radius);
			LINE.clear();
			for (int i = 0; i <= 22; i++) LINE.add(strand(fist, dir, i / 22f, reach, range, radius, big, side, t));
			LINE.done();
			float full = (big ? 0.34f : 0.27f) * Math.max(0.7f, (float) Math.sqrt(radius));
			Flames.stream(p, LINE, Flames.TORN, self ? 0.03f : 0.075f, self ? full * 0.42f : full, 0.8f, self ? 0.35f : 0.30f, self ? 0.6f : 0.42f, 1f, self ? 0.8f : 1f, ink, seed + side);
			// licks running out along each strand
			int licks = self ? 6 : 3;
			for (int k = 0; k < licks; k++) {
				float c = (t * (self ? 0.075f : 0.06f) + k / (float) licks + (side > 0 ? 0.08f : 0f)) % 1f, a = k * 2.4f + side - t * 0.3f;
				float l = Math.min(0.42f, 0.16f + 0.5f * c), f0 = c * 0.72f, off = (self ? 0.05f : 0.10f) + 0.22f * c * radius;
				LINE.clear();
				for (int i = 0; i <= 9; i++) {
					float g = i / 9f, f = f0 + l * g;
					strand(fist, dir, f, reach, range, radius, big, side, t);
					float w = off * (0.5f + 0.9f * g);
					float ca = (float) Math.cos(a + g * 2.2f) * w, sa = (float) Math.sin(a + g * 2.2f) * w;
					LINE.add(B.x + AXIS.rx * ca + AXIS.ux * sa, B.y + AXIS.ry * ca + AXIS.uy * sa, B.z + AXIS.rz * ca + AXIS.uz * sa);
				}
				LINE.done();
				float half = (0.07f + 0.24f * c * (float) Math.sqrt(radius)) * (self ? 0.75f : 1f) * Rand.hump(c * 0.94f + 0.05f, 0.4f);
				p.use(Layer.FLAME, Flames.TONGUE, ink).grain(half < 0.16f ? Paint.G24 : Paint.G16).seed(seed + 60 + k * 3 + side).tone(0.66f - 0.22f * c, 0.35f, 0.4f).life(1f - 0.35f * c);
				p.ribbon(LINE, f -> half);
			}
			Flames.light(p, fist.x, fist.y, fist.z, self ? 0.24f : 0.55f, self ? 0.4f : 0.9f, ink);
		}
		// the body they swell into, and the coat round it, both winding forward
		float near = self ? 0.62f : 1f;
		LINE.clear();
		for (int i = 0; i <= 20; i++) wave(from, len - from, i / 20f, radius * 0.25f, t, seed);
		LINE.done();
		Flames.stream(p, LINE, Flames.TORN, radius * (self ? 0.16f : 0.10f) + 0.05f, radius * 0.72f, 0.72f, 0.02f, 0.50f, near, self ? 0.9f : 1f, 2.2f, ink, seed + 11);
		LINE.clear();
		float back = from * (self ? 1.2f : 1.5f);
		for (int i = 0; i <= 18; i++) wave(back, len * 1.02f - back, i / 18f, radius * 0.22f, t * 0.87f, seed + 2);
		LINE.done();
		Flames.stream(p, LINE, Flames.COAT, radius * 0.30f, radius * 1.02f, 0.80f, -0.14f, 0.62f, self ? 0.5f : 0.86f, self ? 0.5f : 0.62f, 3.4f, ink, seed + 23);
		// rings of fire racing down a blast
		if (big) {
			for (int k = 0; k < 3; k++) {
				float f = (t * 0.055f + k / 3f) % 1f, d = from + (len * 0.92f - from) * f, r = radius * (0.12f + 0.98f * d / range);
				if (self && d < range * 0.3f) continue;
				for (int h = 0; h < 2; h++) Flames.crescent(p, AXIS, d, r, t * 0.5f + k * 2.1f + h * 3.1416f, 2.3f, r * 0.24f, 1f - 0.5f * f, 0.10f - 0.2f * f, ink, seed + k * 7 + h);
			}
			muzzle(p, right, left, dir, kind, ink, self, seed);
		}
		int lights = 4;
		for (int k = 1; k <= lights; k++) {
			float f = k / (float) lights;
			AXIS.at(len * f * 0.85f, 0f, 0f, A);
			Flames.light(p, A.x, A.y, A.z, 0.6f + radius * 1.3f * f, (self ? 0.35f : 0.55f) * (1f - 0.4f * f), ink);
		}
	}

	/** A point {@code f} of the way along one strand, left in {@link #B}: from its fist to the axis, then winding round it. */
	private static Vector3f strand(Vector3f fist, Vector3f dir, float f, float reach, float range, float radius, boolean big, int side, float t) {
		float d = reach * f, merge = Rand.smooth(0f, 0.34f, f), wide = radius * (big ? 0.40f : 0.36f) * Rand.smooth(0.12f, 0.75f, f) * d / range * 1.25f + 0.10f * merge;
		AXIS.round(d, wide, (side > 0 ? 0f : 3.1416f) + f * 7.5f - t * 0.42f, A);
		B.set(fist.x + dir.x * d, fist.y + dir.y * d, fist.z + dir.z * d);
		return B.lerp(A, merge);
	}

	/** Adds a point of the main body's line: straight along the axis, swaying more and more. */
	private static void wave(float from, float len, float f, float sway, float t, int seed) {
		float w = f * f * sway;
		LINE.add(AXIS.at(from + len * f, (float) Math.sin(t * 0.7f - f * 5f + seed) * w, (float) Math.cos(t * 0.6f - f * 4.4f + seed * 1.3f) * w, A));
	}

	/** The wheels of gold crescents at the fists, and at noon the sun. */
	private static void muzzle(Paint p, Vector3f right, Vector3f left, Vector3f dir, Kind kind, Ink ink, boolean self, int seed) {
		float t = p.time;
		A.set(right).add(left).mul(0.5f);
		Frame f = AXIS;
		f.set(A.x, A.y, A.z, dir.x, dir.y, dir.z);
		float r = kind == Kind.NOON ? 1.5f : 0.72f;
		if (self) r *= 1.25f;
		float ahead = self ? 1.1f : 0.42f, life = self ? 0.75f : 1f;
		for (int k = 0; k < 3; k++) Flames.crescent(p, f, ahead, r, t * 0.55f + k * 2.0944f, 1.75f, r * 0.24f, life, 0.35f, ink, seed + k);
		for (int k = 0; k < 3; k++) Flames.crescent(p, f, ahead + 0.12f, r * 0.58f, -t * 0.7f + k * 2.0944f, 1.6f, r * 0.15f, life, 0.55f, ink, seed + 9 + k);
		f.at(ahead, 0f, 0f, B);
		if (!self) Flames.star(p, B.x, B.y, B.z, r * (1.15f + 0.12f * (float) Math.sin(t * 1.3f)), 0.9f, ink);
		if (kind == Kind.NOON) {
			// the sun: a disc of light with rays, standing behind the blast
			for (int k = 0; k < 12; k++) {
				float a = k * 0.5236f + t * 0.03f, l = (k % 2 == 0 ? 2.6f : 1.7f) * (1f + 0.08f * (float) Math.sin(t * 0.5f + k));
				f.round(ahead - 0.2f, r * 1.25f, a, A);
				f.dir(-0.15f, (float) Math.cos(a), (float) Math.sin(a), B);
				Flames.tongue(p, A.x, A.y, A.z, B.x * l, B.y * l, B.z * l, 0.34f, life, 0.35f, ink, seed + 40 + k);
			}
			f.at(ahead - 0.25f, 0f, 0f, B);
			Flames.light(p, B.x, B.y, B.z, 5.5f, self ? 0.35f : 1f, ink);
		}
	}

	/** Once a tick: tongues, embers and smoke flying off its end. */
	public static void tick(Stage s, double ex, double ey, double ez, Vector3f dir, float range, float radius, Kind kind, Ink ink, boolean self, int n) {
		int seed = s.seed();
		Motes m = s.motes;
		AXIS.set(0f, 0f, 0f, dir.x, dir.y, dir.z);
		int licks = (int) ((kind == Kind.NOON ? 9 : kind == Kind.INFERNO ? 4 : 3) * (self ? 0.6f : 1f)), embers = kind == Kind.STREAM ? 3 : 6;
		for (int i = 0; i < licks; i++) {
			float d = range * Rand.in(seed, i, 0.62f, 0.98f), r = radius * d / range * 0.85f * (float) Math.sqrt(Rand.f(seed, i + 20)), v = range * 0.045f;
			AXIS.round(d, r, Rand.f(seed, i + 40) * 6.2831855f, A);
			m.add(Motes.Kind.LICK, ink, ex + A.x, ey - 0.2 + A.y, ez + A.z, dir.x * v, dir.y * v + 0.03, dir.z * v, 0.10f + radius * Rand.in(seed, i + 60, 0.10f, 0.17f), 7 + 5 * Rand.f(seed, i + 80));
		}
		for (int i = 0; i < embers; i++) {
			float d = range * Rand.in(seed, i + 100, 0.2f, 1f), r = radius * d / range * Rand.f(seed, i + 120), v = 0.2f + range * 0.03f;
			AXIS.round(d, r, Rand.f(seed, i + 140) * 6.2831855f, A);
			m.add(Motes.Kind.EMBER, ink, ex + A.x, ey - 0.2 + A.y, ez + A.z, dir.x * v + Rand.s(seed, i + 150) * 0.05, dir.y * v + 0.05, dir.z * v + Rand.s(seed, i + 160) * 0.05,
					0.05f + 0.05f * Rand.f(seed, i + 180) + (kind == Kind.NOON ? 0.08f : 0f), 12 + 12 * Rand.f(seed, i + 190));
		}
		if (n % (kind == Kind.STREAM ? 3 : 2) == 0) {
			float d = range * Rand.in(seed, 200, 0.75f, 1.02f);
			AXIS.round(d, radius * 0.7f * Rand.f(seed, 201), Rand.f(seed, 202) * 6.2831855f, A);
			m.add(Motes.Kind.SMOKE, Ink.SMOKE, ex + A.x, ey + A.y + radius * 0.3, ez + A.z, dir.x * 0.08, 0.06, dir.z * 0.08, 0.2f + radius * 0.28f, 18 + 12 * Rand.f(seed, 203));
		}
	}
}
