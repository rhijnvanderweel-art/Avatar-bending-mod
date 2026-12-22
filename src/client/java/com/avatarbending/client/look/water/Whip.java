package com.avatarbending.client.look.water;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/**
 * The Water Whip (decision 139): one long ribbon of water, wound round the forearm and hanging in the air in a slow S
 * with a loop, like its symbol. It strikes the way a real whip does: a loop rolls out along it from the hand, and when the
 * loop runs out the tip cracks.
 */
public final class Whip {
	private static final Path LINE = new Path();
	private static final Vector3f T = new Vector3f(), S = new Vector3f(), U = new Vector3f(), A = new Vector3f(), B = new Vector3f();

	private Whip() {
	}

	/** Sets T, S, U: along (dx, dy, dz), sideways and upwards from it. */
	private static void frame(float dx, float dy, float dz) {
		T.set(dx, dy, dz).normalize();
		S.set(-T.z, 0f, T.x);
		if (S.lengthSquared() < 1e-4f) S.set(1f, 0f, 0f);
		S.normalize();
		U.set(S).cross(T);
	}

	/** Water wound round the arm from {@code from} (towards the shoulder) to {@code to} (the fist), slowly running round it. */
	public static void sleeve(Paint p, Vector3f from, Vector3f to, float radius, float turns, float grow, Ink ink, int seed) {
		if (grow <= 0.02f) return;
		float t = p.time;
		frame(to.x - from.x, to.y - from.y, to.z - from.z);
		int n = 34;
		LINE.clear();
		for (int i = 0; i <= n; i++) {
			float f = i / (float) n, along = 1f - (1f - f) * grow, a = f * turns * 6.2831855f - t * 0.20f;
			float r = radius * (1f + 0.10f * (float) Math.sin(t * 0.23f + f * 9f)) * (0.85f + 0.35f * (1f - f));
			A.set(from).lerp(to, along);
			float c = (float) Math.cos(a) * r, s = (float) Math.sin(a) * r;
			LINE.add(A.x + S.x * c + U.x * s, A.y + S.y * c + U.y * s, A.z + S.z * c + U.z * s);
		}
		LINE.done();
		Flow.strand(p, LINE, 0.06f, f -> 0.062f * (float) Math.sqrt(Math.max(0f, Math.sin(Math.min(1f, f * 1.02f) * 3.1415f))) + 0.006f, 0.10f, 0.55f, 1f, ink, seed);
	}

	/**
	 * The whip at rest, floating from the fist {@code hand}: out along {@code out} (a unit direction away from the body),
	 * up into a loop and over, its tip curling. {@code size} 1 is as others see it.
	 */
	public static void rest(Paint p, Vector3f hand, Vector3f out, Vector3f ahead, float size, float grow, Ink ink, int seed) {
		if (grow <= 0.02f) return;
		float t = p.time;
		// the symbol's line: a small S into a loop. Its points in (out, up, ahead), blocks at size 1
		float[][] pts = {{0f, 0f, 0f}, {0.30f, -0.16f, 0.10f}, {0.66f, 0.02f, 0.16f}, {0.78f, 0.46f, 0.02f}, {0.58f, 0.92f, -0.16f}, {0.18f, 1.02f, -0.24f}, {-0.06f, 0.74f, -0.16f},
				{0.10f, 0.46f, 0.02f}, {0.38f, 0.44f, 0.12f}, {0.50f, 0.62f, 0.10f}};
		Vector3f[] q = new Vector3f[pts.length];
		for (int i = 0; i < q.length; i++) {
			float f = i / (q.length - 1f), w = 0.10f * f;
			float a = pts[i][0] + w * (float) Math.sin(t * 0.11f - f * 4.2f + seed), b = pts[i][1] + w * (float) Math.cos(t * 0.13f - f * 3.6f), c = pts[i][2] + 1.6f * w * (float) Math.sin(t * 0.09f - f * 5f);
			q[i] = new Vector3f(hand.x + (out.x * a + ahead.x * c) * size, hand.y + (b + out.y * a + ahead.y * c) * size, hand.z + (out.z * a + ahead.z * c) * size);
		}
		LINE.through(q, q.length, 5);
		cut(LINE, grow);
		float s = (float) Math.sqrt(size);
		Flow.strand(p, LINE, 0.12f * s, f -> s * Flow.taper(f, 0.055f, 0.115f, 0.018f), 0.18f, 0.6f, 1f, ink, seed + 1);
		// drops slipping off along it
		for (int k = 0; k < 2; k++) {
			float c = (t * 0.021f + k * 0.5f + seed * 0.01f) % 1f;
			LINE.point(0.25f + 0.6f * k + 0.1f * Rand.f(seed, k), A);
			Flow.drop(p, A.x, A.y - 0.08f * s - c * c * 0.9f * size, A.z, 0f, -1f, 0f, 0.028f * s, 0.11f * s, ink, k);
		}
	}

	/** Shortens a line to the share {@code f} of its length. */
	static void cut(Path line, float f) {
		if (f >= 1f || line.size < 2) return;
		float want = line.length() * f;
		int i = 1;
		while (i < line.size - 1 && line.at[i] < want) i++;
		float k = line.at[i] - line.at[i - 1] < 1e-6f ? 0f : Rand.clamp01((want - line.at[i - 1]) / (line.at[i] - line.at[i - 1]));
		line.x[i] = Rand.lerp(line.x[i - 1], line.x[i], k);
		line.y[i] = Rand.lerp(line.y[i - 1], line.y[i], k);
		line.z[i] = Rand.lerp(line.z[i - 1], line.z[i], k);
		line.size = i + 1;
		line.done();
	}

	/** How long after its crack the whip is back at the hand, in ticks. */
	public static final float BACK = 7f;

	/**
	 * The strike from {@code hand} to {@code target}, {@code t} ticks in; the tip arrives at {@code hit}. {@code side} 1
	 * for the right hand, -1 for the left. Returns how much of the whip is still away from its rest (1 .. 0).
	 */
	public static float lash(Paint p, Vector3f hand, Vector3f target, float t, float hit, float side, float size, Ink ink, int seed) {
		float len = hand.distance(target);
		if (len < 0.2f) return 0f;
		frame(target.x - hand.x, target.y - hand.y, target.z - hand.z);
		// the loop stands half up, half to the side it is struck from, so it shows from every eye
		B.set(U).mul(0.86f).add(S.x * 0.5f * side, S.y * 0.5f * side, S.z * 0.5f * side).normalize();
		LINE.clear();
		if (t < hit) {
			float q = Rand.clamp01(t / hit), d = len * (0.08f + 0.92f * (float) Math.pow(q, 1.15)), r = 0.62f * (1f - 0.72f * q) + 0.05f, back = Math.min(len * 0.62f * (1f - q) + 0.15f, d * 0.9f + 0.5f);
			int a = 16;
			for (int i = 0; i <= a; i++) {
				float f = i / (float) a, w = 0.11f * (float) Math.sin(f * 7f - t * 1.7f) * (float) Math.sin(f * 3.1416f);
				put(hand, d * f, w * side, -0.06f * (float) Math.sin(f * 3.1416f));
			}
			for (int i = 1; i <= 12; i++) {
				float an = i / 12f * 3.7f;
				put(hand, d + (float) Math.sin(an) * r, 0f, r - (float) Math.cos(an) * r);
			}
			float e = 3.7f, ox = d + (float) Math.sin(e) * r, oy = r - (float) Math.cos(e) * r;
			for (int i = 1; i <= 12; i++) {
				float f = i / 12f;
				put(hand, ox - back * f, 0f, oy + (0.10f + 0.34f * f) * (float) Math.sin(f * 4.4f + 0.5f) * (0.4f + back * 0.25f));
			}
		} else {
			// cracked: straight for a moment, then it is drawn home in growing waves
			float k = Rand.clamp01((t - hit) / BACK), d = len * (1f - k * k * (3f - 2f * k)), w = 0.05f + 0.55f * k;
			int a = 34;
			for (int i = 0; i <= a; i++) {
				float f = i / (float) a, env = (float) Math.sin(Math.min(1f, f * 1.15f) * 3.1416f);
				put(hand, d * f, side * w * env * (float) Math.sin(f * 8.5f - t * 0.9f), w * 0.8f * env * (float) Math.cos(f * 7f - t * 0.8f));
			}
			if (d < 0.25f) return 0f;
		}
		LINE.done();
		float s = size;
		Flow.strand(p, LINE, 0.14f * s, f -> s * Flow.taper(f, 0.065f, 0.135f, 0.03f), 0.22f, 1f, 1f, ink, seed);
		return t < hit ? 1f : 1f - Rand.clamp01((t - hit) / BACK);
	}

	/** Adds a point {@code f} along the strike, {@code s} sideways and {@code l} towards the side the loop stands to. */
	private static void put(Vector3f from, float f, float s, float l) {
		LINE.add(from.x + T.x * f + S.x * s + B.x * l, from.y + T.y * f + S.y * s + B.y * l, from.z + T.z * f + S.z * s + B.z * l);
	}
}
