package com.avatarbending.client.look.fire;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Ember Skin (decision 139): fire and lava cannot hold on to a firebender. While they stand in it, it winds up round them in
 * a few narrow ribbons that never touch them, runs off over their shoulders and lets go in embers.
 */
public final class Skin {
	private static final Path LINE = new Path();
	private static final float TAU = 6.2831855f;
	private static final int RIBBONS = 5;

	private Skin() {
	}

	/**
	 * The fire running up whoever stands with their feet at {@code feet}, {@code height} blocks tall; {@code heat} 0 (it has
	 * let go of them) to 1. {@code look} is where they look, given for their own eyes only: the ribbons then stay below the
	 * view, and only two of them lick up into its low corners.
	 */
	public static void draw(Paint p, Vector3f feet, float height, float heat, Vector3f look, Ink ink, int seed) {
		if (heat < 0.03f) return;
		boolean self = look != null;
		float t = p.time, top = height * (self ? 0.62f : 1.04f);
		for (int k = 0; k < RIBBONS; k++) {
			// each runs up from the feet and off the top, one after the other, and starts again somewhere else
			float turn = t * (0.040f + 0.006f * (k % 3)) + k / (float) RIBBONS + Rand.f(seed, k) * 0.12f, run = turn - (float) Math.floor(turn);
			int again = seed + k * 7 + (int) Math.floor(turn) * 31;
			float way = (k & 1) == 0 ? 1f : -1f, start = Rand.f(again, 1) * TAU, long_ = 0.62f;
			float from = Math.max(0f, run * 1.45f - long_), to = Math.min(1f, run * 1.45f);
			if (to - from < 0.08f) continue;
			LINE.clear();
			int n = 14;
			for (int i = 0; i <= n; i++) {
				float f = Rand.lerp(from, to, i / (float) n), a = start + way * f * 4.2f;
				// close round the legs, wider round the arms, in again over the head
				float r = (0.40f + 0.20f * Rand.hump(Math.min(1f, f * 1.02f), 0.62f)) * (self ? 1.25f : 1f) + 0.03f * (float) Math.sin(t * 0.7f + f * 9f + k);
				LINE.add(feet.x + (float) Math.cos(a) * r, feet.y + 0.04f + f * top, feet.z + (float) Math.sin(a) * r);
			}
			LINE.done();
			float edge = Rand.smooth(0f, 0.18f, run) * (1f - Rand.smooth(0.86f, 1f, run));
			Flames.stream(p, LINE, Flames.TORN, 0.02f, (self ? 0.045f : 0.085f) * (0.4f + 0.6f * heat), 0.72f, 0.30f, 0.55f, heat * edge * 0.6f, heat * edge, ink, again & 0x7FFF);
		}
		// where it comes up off the ground: low tongues in a ring round the feet
		int tongues = self ? 5 : 8;
		for (int k = 0; k < tongues; k++) {
			float a = k * TAU / tongues + seed + 0.25f * (float) Math.sin(t * 0.21f + k * 2f), r = 0.46f + 0.05f * Rand.s(seed, k + 20), c = (float) Math.cos(a), s = (float) Math.sin(a);
			float h = (0.30f + 0.24f * Rand.f(seed, k + 30)) * heat * (0.75f + 0.25f * (float) Math.sin(t * 0.9f + k * 2.7f));
			Flames.tongue(p, feet.x + c * r, feet.y, feet.z + s * r, c * 0.10f, h, s * 0.10f, h * 0.36f, heat, 0.05f, ink, seed + k * 3);
		}
		if (self) corners(p, feet, height, heat, look, ink, seed);
		else Flames.light(p, feet.x, feet.y + height * 0.45f, feet.z, height * 0.62f, 0.30f * heat, ink);
	}

	/** One's own view: a ribbon comes round from behind on either side in turn and licks up in the corner of the picture. */
	private static void corners(Paint p, Vector3f feet, float height, float heat, Vector3f look, Ink ink, int seed) {
		float flat = (float) Math.hypot(look.x, look.z);
		if (flat < 0.2f) return;
		float t = p.time, ax = look.x / flat, az = look.z / flat;
		for (int side = -1; side <= 1; side += 2) {
			float turn = t * 0.052f + (side > 0 ? 0.5f : 0f), run = turn - (float) Math.floor(turn);
			int again = seed + side * 11 + (int) Math.floor(turn) * 17;
			float from = Math.max(0f, run * 1.7f - 0.7f), to = Math.min(1f, run * 1.7f), tall = Rand.in(again, 1, 0.24f, 0.34f);
			if (to - from < 0.08f) continue;
			LINE.clear();
			int n = 14;
			for (int i = 0; i <= n; i++) {
				float f = Rand.lerp(from, to, i / (float) n), a = side * (1.45f - 0.80f * f + 0.05f * (float) Math.sin(t * 0.8f + f * 7f)), c = (float) Math.cos(a), s = (float) Math.sin(a);
				// out of the corner of the eye: up from below, over, and away to the front
				LINE.add(feet.x + (ax * c - az * s) * 0.84f, feet.y + height * 0.9f - 0.80f + (0.80f - tall) * (float) Math.pow(f, 0.8f), feet.z + (az * c + ax * s) * 0.84f);
			}
			LINE.done();
			float edge = Rand.smooth(0f, 0.18f, run) * (1f - Rand.smooth(0.80f, 1f, run));
			Flames.stream(p, LINE, Flames.TORN, 0.012f, 0.055f * (0.4f + 0.6f * heat), 0.72f, 0.30f, 0.55f, heat * edge * 0.6f, heat * edge, ink, again & 0x7FFF);
		}
	}

	/** Once a tick: embers let go at the shoulders. */
	public static void tick(Stage s, double x, double y, double z, float height, float heat, Ink ink) {
		int q = s.seed();
		if (Rand.f(q, 0) > heat * 0.8f) return;
		float a = Rand.f(q, 1) * TAU, c = (float) Math.cos(a), n = (float) Math.sin(a);
		s.motes.add(Motes.Kind.EMBER, ink, x + c * 0.45, y + height * Rand.in(q, 2, 0.55f, 0.95f), z + n * 0.45, -n * 0.03 + c * 0.02, 0.07 + 0.05 * Rand.f(q, 3), c * 0.03 + n * 0.02, 0.035f, 16);
	}
}
