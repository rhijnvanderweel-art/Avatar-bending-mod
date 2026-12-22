package com.avatarbending.client.look.water;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * The Water Spout (decision 139): a waisted pillar of water with white ribbons climbing round it, each ending in a round
 * head as in the symbol, a whirl of foam at its foot and a cup of water under the rider. Under the full moon it is two
 * pillars twisted round each other.
 */
public final class Spout {
	private static final Path LINE = new Path();

	private Spout() {
	}

	/** Its width at a share {@code f} of its height: wide at the foot, a waist, a cup at the top. */
	private static float wide(float f) {
		float foot = (float) Math.pow(1f - Rand.clamp01(f / 0.30f), 2.2), cup = Rand.smooth(0.80f, 1f, f);
		return 0.40f + 0.62f * foot + 0.26f * cup;
	}

	/** The foot at the place, {@code height} blocks tall; {@code (leanX, leanZ)} how far its middle is dragged behind. */
	public static void draw(Paint p, float x, float y, float z, float height, float leanX, float leanZ, boolean moon, Ink ink, int seed) {
		if (height < 0.15f) return;
		float t = p.time;
		int n = Math.min(40, 14 + (int) (height * 4f));
		for (int k = 0; k < (moon ? 2 : 1); k++) {
			LINE.clear();
			for (int i = 0; i <= n; i++) {
				float f = i / (float) n, bow = (float) Math.sin(f * 3.1416f);
				float sway = 0.10f * bow * (float) Math.sin(t * 0.13f + f * 5f), swing = 0.10f * bow * (float) Math.cos(t * 0.11f + f * 4f), a = f * height * 0.85f - t * 0.16f + k * 3.1416f, q = moon ? 0.27f * (0.55f + 0.45f * bow) : 0f;
				LINE.add(x + leanX * bow + sway + (float) Math.cos(a) * q, y + f * height, z + leanZ * bow + swing + (float) Math.sin(a) * q);
			}
			LINE.done();
			float g = moon ? 0.62f : 1f;
			Flow.body(p, LINE, 18, 0.5f * g, (f, a) -> g * wide(f) * (1f + 0.07f * (float) Math.sin(f * height * 4.2f - t * 0.75f) + 0.05f * (float) Math.sin(a * 18.85f + t * 0.3f + f * 6f)) * Math.min(1f, 0.15f + (1f - f) * height / 0.18f),
					0.12f, 1f, 1f, 0, ink, seed + k);
		}
		// ribbons climbing it: a thin tail below, a round head in front
		int rings = Math.max(1, Math.round(height * 0.62f));
		for (int i = 0; i < rings; i++) {
			float c = (t * 0.017f + i / (float) rings) % 1f, turn = t * 0.24f + i * 2.4f, show = Rand.smooth(0f, 0.12f, c) * (1f - Rand.smooth(0.86f, 1f, c));
			if (show < 0.05f) continue;
			LINE.clear();
			for (int j = 0; j <= 26; j++) {
				float f = j / 26f, h = Rand.clamp01(c + (f - 1f) * 0.62f / Math.max(1f, height)), a = turn - (1f - f) * 5.4f, bow = (float) Math.sin(h * 3.1416f);
				float q = wide(h) * (moon ? 1.05f : 1f) + 0.15f + 0.06f * f;
				LINE.add(x + leanX * bow + (float) Math.cos(a) * q, y + 0.10f + h * height * 0.95f, z + leanZ * bow + (float) Math.sin(a) * q);
			}
			LINE.done();
			float w = 0.185f * show;
			Flow.body(p, LINE, 10, 0.185f, (f, a) -> w * (0.16f + 0.55f * f + 0.55f * Rand.smooth(0.80f, 0.92f, f)) * (f > 0.90f ? Flow.round((1f - f) / 0.10f) : Math.min(1f, f * 10f)), 0.95f, 1f, 1f, 0, ink, seed + 10 + i);
		}
		// the foot: foam winding in, and the water it throws up
		float grown = Rand.clamp01(height / 2f);
		Flow.swirl(p, x, y + 0.04f, z, 1.75f * grown, 0f, 0.55f, 1f, 0, ink, seed);
		Flow.crown(p, x, y, z, 0f, 1f, 0f, 1.05f * grown, 0.42f * grown * (1f + 0.15f * (float) Math.sin(t * 0.5f)), 0.36f, 0.9f, ink, seed + (int) (t * 0.25f));
		// petals of water curling out under the feet
		int petals = 6;
		float tx = x, ty = y + height, tz = z;
		for (int i = 0; i < petals; i++) {
			float a = i / (float) petals * 6.2831855f + t * 0.10f, c = (float) Math.cos(a), s = (float) Math.sin(a), l = 0.95f + 0.12f * (float) Math.sin(t * 0.3f + i * 2f);
			LINE.clear();
			for (int j = 0; j <= 9; j++) {
				float f = j / 9f, q = 0.30f + l * f * (1f - 0.12f * f), h = -0.34f + 0.52f * (float) Math.sin(f * 2.3f) - 0.32f * f * f, e = 0.5f * f * f;
				LINE.add(tx + c * q - s * e, ty + h, tz + s * q + c * e);
			}
			LINE.done();
			Flow.body(p, LINE, 9, 0.12f, (f, b) -> 0.135f * (1f - 0.72f * f) * Flow.round(Math.min(f * 8f, (1f - f) * 6f)), 0.45f, 1f, 1f, 0, ink, seed + 30 + i);
		}
	}

	/** Water torn off it; once a tick. */
	public static void tick(Stage s, double x, double y, double z, float height, Ink ink) {
		for (int i = 0; i < 2; i++) {
			int q = s.seed();
			float a = Rand.f(q, 0) * 6.2831855f, h = Rand.f(q, 1) * height, r = wide(h / Math.max(0.1f, height)) + 0.1f;
			s.motes.add(i == 0 ? Motes.Kind.DROP : Motes.Kind.FOAM, ink, x + Math.cos(a) * r, y + h, z + Math.sin(a) * r, -Math.sin(a) * 0.10 + Math.cos(a) * 0.05, 0.06, Math.cos(a) * 0.10 + Math.sin(a) * 0.05, 0.045f + 0.04f * Rand.f(q, 2), 14);
		}
		int q = s.seed();
		float a = Rand.f(q, 0) * 6.2831855f;
		s.motes.add(Motes.Kind.FOAM, ink, x + Math.cos(a) * 1.2, y + 0.1, z + Math.sin(a) * 1.2, Math.cos(a) * 0.05, 0.08, Math.sin(a) * 0.05, 0.10f + 0.07f * Rand.f(q, 1), 12);
	}
}
