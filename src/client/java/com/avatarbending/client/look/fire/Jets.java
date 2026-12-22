package com.avatarbending.client.look.fire;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Frame;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Fire Jet (decision 139): a roaring jet out of each sole with bright beads of pressure standing in it, and, at speed, a
 * bow wave of flame parting round the flyer's leading fist and streaming back past them, so they fly like an arrow of
 * fire as on the symbol.
 */
public final class Jets {
	private static final Path LINE = new Path();
	private static final Frame F = new Frame();
	private static final Vector3f A = new Vector3f();

	private Jets() {
	}

	/** One jet out of {@code foot} along the unit {@code back}, {@code power} 0.5 hovering .. 2 at full speed. */
	public static void jet(Paint p, Vector3f foot, Vector3f back, float power, Ink ink, boolean self, int seed) {
		float t = p.time, len = 0.85f + 1.35f * power, r = 0.13f + 0.07f * power;
		Flames.jet(p, foot.x, foot.y, foot.z, back.x, back.y, back.z, len, 0.055f, r * 0.62f, 0.30f, 0.42f, 1f, ink, seed);
		LINE.clear();
		for (int i = 0; i <= 14; i++) {
			float f = i / 14f, w = f * f * r * 0.6f, q = 0.12f + len * 1.15f * f;
			LINE.add(foot.x + back.x * q + (float) Math.sin(t * 0.9f - f * 6f + seed) * w, foot.y + back.y * q, foot.z + back.z * q + (float) Math.cos(t * 0.8f - f * 5f + seed) * w);
		}
		LINE.done();
		Flames.stream(p, LINE, Flames.COAT, 0.07f, r * 1.25f, 0.55f, -0.10f, 0.6f, 0.85f, 0.55f, 2.4f, ink, seed + 7);
		// beads of pressure in the jet
		for (int k = 0; k < 3; k++) {
			float q = len * (0.16f + 0.20f * k), s = (0.15f - 0.035f * k) * (0.85f + 0.2f * (float) Math.sin(t * 2.3f + k * 2f + seed));
			Flames.star(p, foot.x + back.x * q, foot.y + back.y * q, foot.z + back.z * q, s * (0.7f + 0.3f * power), 0.9f, ink);
		}
		Flames.light(p, foot.x + back.x * 0.25f, foot.y + back.y * 0.25f, foot.z + back.z * 0.25f, 0.55f + 0.3f * power, self ? 0.5f : 0.8f, ink);
	}

	/**
	 * The bow wave: from {@code tip}, a little ahead of the leading fist, flames part and stream back along the flight
	 * {@code dir} past the body. {@code speed} 0 .. 1.
	 */
	public static void wave(Paint p, Vector3f tip, Vector3f dir, float speed, Ink ink, int seed) {
		if (speed < 0.05f) return;
		float t = p.time;
		F.set(tip.x, tip.y, tip.z, dir.x, dir.y, dir.z);
		int n = 7;
		for (int k = 0; k < n; k++) {
			float a = k * 6.2831855f / n + t * 0.10f, len = (1.9f + 0.7f * (float) Math.sin(t * 0.5f + k * 2.1f)) * (0.4f + 0.6f * speed);
			LINE.clear();
			for (int i = 0; i <= 12; i++) {
				float f = i / 12f, r = 0.55f * (float) Math.pow(f, 0.55) * (0.6f + 0.4f * speed) + 0.03f;
				LINE.add(F.round(-len * f, r, a + f * 0.7f, A));
			}
			LINE.done();
			p.use(Layer.FLAME, Flames.TONGUE, ink).grain(Paint.G16).seed(seed + k).tone(0.44f + 0.16f * speed, 0.45f, 0.6f).life(0.35f + 0.6f * speed);
			p.ribbon(LINE, f -> 0.15f);
		}
		LINE.clear();
		for (int i = 0; i <= 12; i++) LINE.add(F.at(-(0.05f + 2.4f * i / 12f), 0f, 0f, A));
		LINE.done();
		Flames.stream(p, LINE, Flames.COAT, 0.05f, 0.62f, 0.7f, -0.12f, 0.62f, 0.30f + 0.32f * speed, 0.28f * speed, 1.6f, ink, seed + 20);
		Flames.star(p, tip.x, tip.y, tip.z, 0.32f, 0.9f * speed, ink);
		Flames.light(p, tip.x, tip.y, tip.z, 0.9f, 0.55f * speed, ink);
	}

	/** Once a tick while flying, for one foot: licks, embers and smoke left behind. */
	public static void trail(Stage s, double x, double y, double z, Vector3f back, float power, Ink ink) {
		int q = s.seed();
		double v = 0.10 + 0.10 * power;
		if ((q & 1) == 0) s.motes.add(Motes.Kind.LICK, ink, x + back.x * 0.9, y + back.y * 0.9, z + back.z * 0.9, back.x * v, back.y * v, back.z * v, 0.10f + 0.05f * power, 8 + 5 * Rand.f(q, 1));
		s.motes.add(Motes.Kind.EMBER, ink, x + back.x, y + back.y, z + back.z, back.x * v + Rand.s(q, 2) * 0.07, back.y * v + Rand.s(q, 3) * 0.05, back.z * v + Rand.s(q, 4) * 0.07, 0.04f + 0.04f * Rand.f(q, 5), 12 + 12 * Rand.f(q, 6));
		if ((q & 3) == 0) s.motes.add(Motes.Kind.SMOKE, Ink.SMOKE, x + back.x * 1.8, y + back.y * 1.8, z + back.z * 1.8, back.x * 0.05, 0.02, back.z * 0.05, 0.24f + 0.10f * power, 18 + 10 * Rand.f(q, 7));
	}

	/** Taking off: flames thrown out flat along the ground, a ring, a flash and smoke. */
	public static final class Start extends Act {
		private final Ink ink;

		public Start(Ink ink) {
			this.ink = ink;
			life = 14f;
		}

		@Override
		public void tick(Stage s) {
			if (age != 1) return;
			for (int i = 0; i < 16; i++) {
				float a = i * 0.3927f + Rand.f(seed, i), v = 0.16f + 0.10f * Rand.f(seed, i + 20);
				s.motes.add(Motes.Kind.EMBER, ink, x, y + 0.1, z, Math.cos(a) * v, 0.05 + 0.10 * Rand.f(seed, i + 40), Math.sin(a) * v, 0.05f + 0.04f * Rand.f(seed, i + 60), 12 + 12 * Rand.f(seed, i + 80));
				if (i % 3 == 0) s.motes.add(Motes.Kind.SMOKE, Ink.SMOKE, x + Math.cos(a) * 0.7, y + 0.15, z + Math.sin(a) * 0.7, Math.cos(a) * 0.09, 0.02, Math.sin(a) * 0.09, 0.42f, 18 + 12 * Rand.f(seed, i + 100));
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, out = Rand.out(k * 1.3f, 2.6f);
			for (int i = 0; i < 12; i++) {
				float a = i * 0.5236f + Rand.s(seed, i) * 0.2f, c = (float) Math.cos(a), n = (float) Math.sin(a), len = 1.1f * (0.5f + 0.6f * out) * Rand.in(seed, i + 20, 0.8f, 1.25f) * (1f - 0.4f * k);
				float r = 0.25f + 1.35f * out;
				Flames.curl(p, ox + c * r, oy + 0.06f, oz + n * r, c * len * 0.7f, len * 0.18f, n * len * 0.7f, -n * len * 0.25f, len * 0.65f, c * len * 0.25f, 0.24f * (1f - 0.4f * k), 1f - Rand.smooth(0.3f, 1f, k) * 0.95f, 0.25f - 0.5f * k, ink,
						seed + i);
			}
			if (k < 0.65f) p.use(Layer.MARK, 3, ink).grain(Paint.G16).seed(seed).tone(1f, Rand.out(k / 0.65f, 2f), 1f).life(1f - Rand.smooth(0.3f, 0.65f, k)).flat(ox, oy + 0.03f, oz, 2.6f, 2.6f, 0f);
			Flames.star(p, ox, oy + 0.3f, oz, 1.5f * Rand.hump(t / 6f + 0.08f, 0.3f), 1f, ink);
			Flames.light(p, ox, oy + 0.3f, oz, 2.6f, 1f - k, ink);
		}
	}
}
