package com.avatarbending.client.look.fire;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/**
 * The bow of fire and its golden arrow (decision 139), after the ability's symbol: a recurve bow whose two limbs are
 * blades of solid light wrapped in flame that climbs from the lower tip to the upper one and curls off the ends, a
 * thread of light for a string, and an arrow like a golden spearhead with flames for feathers. Drawn in bow space: y up
 * the bow, z towards the target, the grip at the origin; the string meets the tips at {@link #TIP_Y}, {@link #TIP_Z}.
 */
public final class Bow {
	public static final float TIP_Y = 0.75f, TIP_Z = -0.184f, ARROW = 0.92f;
	private static final Path LINE = new Path(), EDGE = new Path();
	private static final Vector3f FRONT = new Vector3f(0f, 0f, 1f), SIDE = new Vector3f();
	private static final Vector3f[] LIMB = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
	private static final Vector3f D = new Vector3f(), E = new Vector3f(), A = new Vector3f(), B = new Vector3f();

	private Bow() {
	}

	/**
	 * The bow itself. {@code grow} 0 .. 1 as it forms out of the grip, {@code bend} 0 .. 1 how far it is drawn, {@code nock}
	 * where the middle of its string is.
	 */
	public static void draw(Paint p, float grow, float bend, Vector3f nock, float age, Ink ink, int seed) {
		if (grow < 0.03f) return;
		float back = 0.05f * bend, in = 0.035f * bend;
		for (int s = -1; s <= 1; s += 2) {
			// a limb: out of the grip, swelling forward, sweeping back to the tip and curling over it
			LIMB[0].set(0f, 0.03f * s, 0.0f);
			LIMB[1].set(0f, 0.20f * s, 0.075f);
			LIMB[2].set(0f, 0.42f * s, 0.055f - back * 0.4f);
			LIMB[3].set(0f, 0.62f * s, -0.055f - back * 0.8f);
			LIMB[4].set(0f, (TIP_Y - in) * s, TIP_Z - back);
			LIMB[5].set(0f, (0.86f - in) * s, TIP_Z - back - 0.02f);
			LIMB[6].set(0f, (0.95f - in) * s, TIP_Z - back + 0.075f);
			for (Vector3f v : LIMB) v.mul(1f, grow, 0.4f + 0.6f * grow);
			LINE.through(LIMB, 7, 5);
			final Path line = LINE;
			// solid light, cut to a ridge like a blade
			Flames.cut(p, line, FRONT, f -> 0.012f + 0.046f * Rand.hump(f * 0.86f + 0.10f, 0.42f) * (1f - 0.3f * f), 0.42f, 0.12f, 1f, ink, seed + s);
			// a mane of flame blown off its front, thickest where the limb swells
			EDGE.clear();
			for (int i = 1; i < line.size; i++) {
				float f = line.at[i] / line.length(), out = 0.055f + 0.030f * Rand.hump(f * 0.94f + 0.05f, 0.42f);
				EDGE.add(line.x[i], line.y[i] - line.tz[i] * out * s, line.z[i] + line.ty[i] * out * s);
			}
			EDGE.done();
			SIDE.set(s, 0f, 0f);
			p.use(Layer.FLAME, Flames.MANE, ink).grain(Paint.G48).seed(seed + 5 * s + 9).tone(0.50f, 0.7f, 0.8f).life(0.45f + 0.55f * grow);
			p.band(EDGE, f -> 0.075f, SIDE);
			// licks standing off it, climbing
			for (int k = 0; k < 6; k++) {
				float c = (age * 0.028f + k / 6f) % 1f, f = s > 0 ? 0.08f + 0.86f * c : 0.94f - 0.86f * c;
				line.point(f, A);
				float l = (0.17f + 0.05f * (float) Math.sin(age * 0.5f + k * 1.9f + s)) * grow * Rand.hump(c * 0.96f + 0.02f, 0.4f);
				if (l < 0.02f) continue;
				Flames.curl(p, A.x + 0.03f * Rand.s(k, 3), A.y, A.z + 0.02f, 0.03f * Rand.s(k, 4), l * 0.55f, l * 0.8f, 0f, l * 0.55f, -l * 0.45f, 0.042f, 1f, -0.05f, ink, seed + 30 + k * 3 + s);
			}
			// the tip's glint, and the light of the limb
			line.point(1f, A);
			Flames.star(p, A.x, A.y, A.z, 0.07f + 0.025f * (float) Math.sin(age * 0.6f + s), 0.8f * grow, ink);
			line.point(0.45f, A);
			Flames.light(p, A.x, A.y, A.z, 0.42f, 0.34f * grow, ink);
		}
		// the grip: a dark handle between two golden horns
		LINE.line(0f, -0.075f * grow, -0.004f, 0f, 0.075f * grow, -0.004f, 4);
		Flames.cut(p, LINE, FRONT, f -> 0.030f, 0.7f, -0.42f, 1f, ink, seed + 50);
		for (int s = -1; s <= 1; s += 2) {
			D.set(0f, 0.35f * s, 0.94f).normalize();
			E.set(0f, 0.94f * s, -0.35f).normalize();
			Flames.blade(p, 0f, 0.07f * s * grow, 0.02f, D, E, 0.13f * grow, 0.028f, 0.2f, 0.25f, 1f, ink, seed + 60 + s);
		}
		Flames.light(p, 0f, 0f, 0.03f, 0.24f, 0.55f * grow, ink);
		if (grow > 0.9f) {
			float ty = TIP_Y - in, tz = TIP_Z - back, w = 0.0065f + 0.002f * (float) Math.sin(age * 2.1f);
			Flames.strand(p, 0f, ty, tz, nock.x, nock.y, nock.z, w, 0.4f, 1f, ink, seed);
			Flames.strand(p, nock.x, nock.y, nock.z, 0f, -ty, tz, w, 0.4f, 1f, ink, seed);
			Flames.light(p, nock.x, nock.y, nock.z, 0.10f + 0.08f * bend, 0.6f, ink);
		}
	}

	/**
	 * The arrow from its nock along the unit {@code d}: {@code grow} 0 .. 1 as it forms, {@code charge} 0 .. 1 as the shot
	 * gathers in its head.
	 */
	public static void arrow(Paint p, Vector3f nock, Vector3f d, float grow, float charge, float age, Ink ink, int seed) {
		if (grow < 0.03f) return;
		E.set(0f, 1f, 0f).sub(A.set(d).mul(d.y));
		if (E.lengthSquared() < 1e-4f) E.set(1f, 0f, 0f);
		E.normalize();
		B.set(d).cross(E);
		float len = ARROW * grow, hx = nock.x + d.x * (len - 0.20f), hy = nock.y + d.y * (len - 0.20f), hz = nock.z + d.z * (len - 0.20f);
		Flames.strand(p, nock.x, nock.y, nock.z, hx, hy, hz, 0.011f, 0.15f + 0.3f * charge, 1f, ink, seed);
		// the head: a spear point of four crossed edges with two barbs
		float hot = 0.12f + 0.35f * charge, big = 1f + 0.35f * charge;
		Flames.blade(p, hx, hy, hz, d, E, 0.22f * big, 0.034f * big, 0f, hot, 1f, ink, seed + 1);
		Flames.blade(p, hx, hy, hz, d, B, 0.22f * big, 0.034f * big, 0f, hot, 1f, ink, seed + 2);
		for (int s = -1; s <= 1; s += 2) {
			A.set(E).mul(0.62f * s).sub(d.x * 0.78f, d.y * 0.78f, d.z * 0.78f);
			D.set(E).mul(0.78f * s).add(d.x * 0.62f, d.y * 0.62f, d.z * 0.62f);
			Flames.blade(p, hx + d.x * 0.05f, hy + d.y * 0.05f, hz + d.z * 0.05f, A, D, 0.10f * big, 0.018f, 0f, hot, 1f, ink, seed + 3);
		}
		// feathers of flame, blown back
		for (int k = 0; k < 3; k++) {
			float a = k * 2.0944f, c = (float) Math.cos(a) * 0.045f, n = (float) Math.sin(a) * 0.045f;
			float fx = E.x * c + B.x * n, fy = E.y * c + B.y * n, fz = E.z * c + B.z * n;
			float l = 0.17f + 0.03f * (float) Math.sin(age * 0.9f + k);
			Flames.curl(p, nock.x + d.x * 0.16f, nock.y + d.y * 0.16f, nock.z + d.z * 0.16f, fx * 1.6f - d.x * l, fy * 1.6f - d.y * l, fz * 1.6f - d.z * l, fx * 0.6f, fy * 0.6f, fz * 0.6f, 0.026f, 1f, 0.15f, ink,
					seed + 10 + k);
		}
		Flames.light(p, hx + d.x * 0.1f, hy + d.y * 0.1f, hz + d.z * 0.1f, 0.16f + 0.26f * charge, 0.45f + 0.4f * charge, ink);
		if (charge > 0f) {
			float full = charge >= 1f ? 1f + 0.15f * (float) Math.sin(age * 1.7f) : charge;
			Flames.star(p, hx + d.x * 0.2f * big, hy + d.y * 0.2f * big, hz + d.z * 0.2f * big, 0.05f + 0.17f * full, 0.5f + 0.5f * charge, ink);
			// flames spiralling into the head while it charges
			for (int k = 0; k < 3; k++) {
				float a = age * 0.55f + k * 2.0944f, r = 0.10f * (1f - 0.35f * charge) + 0.02f;
				LINE.clear();
				for (int i = 0; i <= 8; i++) {
					float f = i / 8f, b = a - f * 2.1f, rr = r * (1f - 0.75f * (1f - f) * 0.4f);
					float c = (float) Math.cos(b) * rr, n = (float) Math.sin(b) * rr, q = 0.12f - 0.24f * f;
					LINE.add(hx + d.x * q + E.x * c + B.x * n, hy + d.y * q + E.y * c + B.y * n, hz + d.z * q + E.z * c + B.z * n);
				}
				LINE.done();
				p.use(Layer.FLAME, Flames.TONGUE, ink).grain(Paint.G48).seed(seed + 20 + k).tone(0.62f, 0.3f, 0.3f).life(0.4f + 0.6f * charge);
				p.ribbon(LINE, f -> 0.020f * (0.6f + 0.6f * charge));
			}
		}
	}
}
