package com.avatarbending.client.look.water;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Icefall (decision 139): water torn loose climbs as two braided ropes and winds itself into a turning whirl high in the
 * air. Out of its underside grow the crystals of the symbol, points down; then it breaks and they come down with lines of
 * speed behind them. A snowflake of frost on the ground shows everyone where.
 */
public final class Icefall {
	private static final Path LINE = new Path();

	private Icefall() {
	}

	/**
	 * The water at its place. {@code trail}: where it came from, its newest point last (null: no rope any more);
	 * {@code hung}: how far its ice has grown, 0 to 1; {@code count} crystals of {@code ice} size.
	 */
	public static void water(Paint p, Path trail, float rope, float x, float y, float z, float size, float grow, float hung, int count, float ice, boolean moon, int seed) {
		Ink ink = moon ? Ink.MOON_WATER : Ink.WATER;
		float t = p.time, r = size * 0.42f * grow;
		if (trail != null && trail.size > 2 && rope > 0.02f && trail.length() > 0.2f) {
			for (int k = 0; k < 2; k++) {
				LINE.clear();
				int n = 40;
				for (int i = 0; i <= n; i++) {
					float f = i / (float) n, from = 1f - rope, at = from + (1f - from) * f, a = at * 9f - t * 0.6f + k * 3.1416f, w = 0.17f * (float) Math.sin(Math.min(1f, f * 1.1f) * 2.9f) * size * 0.5f;
					float q = at * (trail.size - 1);
					int j = Math.min(trail.size - 2, (int) q);
					float m = q - j;
					LINE.add(Rand.lerp(trail.x[j], trail.x[j + 1], m) + (float) Math.cos(a) * w, Rand.lerp(trail.y[j], trail.y[j + 1], m), Rand.lerp(trail.z[j], trail.z[j + 1], m) + (float) Math.sin(a) * w);
				}
				LINE.done();
				float g = 0.115f * size * (k == 0 ? 0.62f : 0.46f);
				Flow.body(p, LINE, 11, g, (f, a) -> g * (0.25f + 0.75f * f) * Flow.round(Math.min(f * 10f, (1f - f) * 8f)), 0.35f, 1f, 1f, 0, ink, seed + k);
			}
		}
		if (r < 0.03f) return;
		// the whirl: a flat turning heart, arms of water wound round it, wider the longer it turns
		LINE.clear();
		for (int i = 0; i <= 10; i++) {
			float a = i / 10f * 3.1415927f;
			LINE.add(x, y - (float) Math.cos(a) * r * 0.62f, z);
		}
		LINE.done();
		Flow.body(p, LINE, 18, r, (f, a) -> r * 1.02f * (float) Math.sin(f * 3.1416f) * (1f + 0.10f * (float) Math.sin(a * 18.85f + t * 0.5f)), 0.25f, 1f, 1f, 0, ink, seed + 3);
		int arms = moon ? 5 : 4;
		for (int k = 0; k < arms; k++) {
			float from = t * 0.42f + k * 6.2831855f / arms;
			LINE.clear();
			for (int i = 0; i <= 26; i++) {
				float f = i / 26f, a = from - f * 3.3f, q = r * (0.75f + 1.15f * f);
				LINE.add(x + (float) Math.cos(a) * q, y + r * (0.10f + 0.16f * (float) Math.sin(f * 3f + k)) - r * 0.25f * f, z + (float) Math.sin(a) * q);
			}
			LINE.done();
			float w = r * 0.21f;
			Flow.body(p, LINE, 10, w, (f, a) -> w * (1f - 0.85f * f) * Flow.round(Math.min(1f, f * 9f)), 0.45f, 1f, 1f, 0, ink, seed + 5 + k);
		}
		if (hung <= 0.02f) return;
		// ice reaching down out of it
		Ink cold = Ice.ink(moon);
		for (int i = 0; i < count; i++) {
			float g = count == 1 ? Rand.smooth(0f, 1f, hung) : Rand.smooth(i * 0.07f, 0.6f + i * 0.07f, hung), a = i * 6.2831855f / count + 0.4f + t * 0.06f * (1f - hung), d = count == 1 ? 0f : r * Rand.in(seed, i, 0.55f, 1.35f), l = 1.35f * ice * g * (count == 1 ? 1f : Rand.in(seed, i + 10, 0.7f, 1.05f));
			if (l < 0.05f) continue;
			Ice.crystal(p, x + (float) Math.cos(a) * d, y - r * 0.18f, z + (float) Math.sin(a) * d, Rand.s(seed, i + 20) * 0.10f * l, -l, Rand.s(seed, i + 30) * 0.10f * l, 0.20f * ice * (0.5f + 0.5f * g), 6, 0.2f, 1f, cold, seed + i, 0.8f, 0.30f);
		}
	}

	/** Drops flung off the whirl; once a tick. */
	public static void tick(Stage s, double x, double y, double z, float size, boolean moon) {
		Ink ink = moon ? Ink.MOON_WATER : Ink.WATER;
		for (int i = 0; i < 3; i++) {
			int q = s.seed();
			float a = Rand.f(q, 0) * 6.2831855f, c = (float) Math.cos(a), n = (float) Math.sin(a), r = size * 0.6f;
			s.motes.add(i == 0 ? Motes.Kind.FOAM : Motes.Kind.DROP, ink, x + c * r, y, z + n * r, -n * 0.16 + c * 0.05, 0.02, c * 0.16 + n * 0.05, 0.05f + 0.05f * Rand.f(q, 1), 18);
		}
	}

	/** The whirl turned to ice and broken: rings of cold run out flat, splinters and frost rain down. */
	public static final class Burst extends Act {
		private final boolean moon;
		private final float size;

		public Burst(boolean moon, float size) {
			this.moon = moon;
			this.size = size;
			life = 12f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) Ice.burst(stage, x, y, z, 0f, -0.25f, 0f, size * 0.7f, 0.15f, (int) (14 + 7 * size), Ice.ink(moon));
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life;
			Ink ink = Ice.ink(moon);
			if (t < 5f) Flow.star(p, ox, oy, oz, size * 0.75f * Rand.hump(t / 5f + 0.04f, 0.3f), 0f, moon ? Ink.MOON_WATER : Ink.WATER);
			Ice.flake(p, ox, oy, oz, 0f, 1f, 0f, size * (0.9f + 0.7f * k), Rand.out(k * 2f, 2f), 1f - Rand.smooth(0.35f, 1f, k), 0.2f + t * 0.04f, ink);
			p.use(Layer.MARK, 3, ink).grain(Paint.G16).seed(seed).tone(0.4f + 0.6f * p.light, Rand.out(k, 2f), 0f).life(1f - k * k).flat(ox, oy + 0.03f, oz, size * 1.7f, size * 1.7f, 0f);
		}
	}

	/** Where it will come down: a snowflake of frost on the ground, and a ring closing on it as the time runs out. */
	public static final class Mark extends Act {
		private final Ink ink;
		private final float radius;

		public Mark(boolean moon, float radius, float ticks) {
			ink = Ice.ink(moon);
			this.radius = radius;
			life = ticks + 4f;
		}

		@Override
		public void tick(Stage stage) {
			if ((age & 1) == 0) {
				int q = stage.seed();
				float a = Rand.f(q, 0) * 6.2831855f, r = radius * (float) Math.sqrt(Rand.f(q, 1));
				stage.motes.add(Motes.Kind.FROST, ink, x + Math.cos(a) * r, y + 0.1, z + Math.sin(a) * r, 0, 0.03, 0, 0.05f + 0.04f * Rand.f(q, 2), 14);
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float gone = Rand.smooth(life - 5f, life, t), turn = Rand.f(seed, 0) * 1.05f + 0.1f;
			Ice.flake(p, ox, oy + 0.02f, oz, 0f, 1f, 0f, radius, Rand.out(t / 12f, 1.8f), 0.999f - gone, turn, ink);
			float k = Rand.clamp01(t / (life - 6f)), r = radius * (1.75f - 0.72f * k);
			// an outline of long dashes, drawn in as it closes
			int n = 12;
			for (int i = 0; i < n; i++) {
				float a = i / (float) n * 6.2831855f + k * 1.2f, half = 0.17f;
				LINE.clear();
				for (int j = 0; j <= 5; j++) {
					float b = a + (j / 5f * 2f - 1f) * half;
					LINE.add(ox + (float) Math.cos(b) * r, oy + 0.06f, oz + (float) Math.sin(b) * r);
				}
				LINE.done();
				float w = 0.055f * Math.min(1f, t / 4f) * (1f - gone);
				if (w < 0.01f) break;
				p.use(Layer.WATER, Flow.BAND, ink == Ink.MOON_ICE ? Ink.MOON_WATER : Ink.WATER).grain(Paint.G24).seed(seed + i).tone(p.light, 0.9f, 0f).band(LINE, f -> w * Flow.round(Math.min(f, 1f - f) * 4f), UP);
			}
		}

		private static final org.joml.Vector3f UP = new org.joml.Vector3f(0f, 1f, 0f);
	}
}
