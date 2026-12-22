package com.avatarbending.client.look.air;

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
 * The Twister (decision 139), drawn as in its symbol: not a cone but loop upon loop of thick brushed wind, wide at the top
 * and narrow at the foot, each tilted its own way with its tail flung out, all racing round and climbing. A thin skin of
 * wind holds them together, and the ground is torn up round its foot.
 */
public final class Funnel {
	private static final Path LINE = new Path();
	private static final Vector3f OUT = new Vector3f();
	private static final float TAU = Breeze.TAU;

	private Funnel() {
	}

	/** How wide it is {@code f} of the way up. */
	private static float wide(float f, float h) {
		return h * (0.055f + 0.30f * (float) Math.pow(f, 1.35));
	}

	private static float swayX(float t, float f) {
		return (float) Math.sin(t * 0.085f + f * 2.4f) * 0.42f * f;
	}

	private static float swayZ(float t, float f) {
		return (float) Math.cos(t * 0.067f + f * 2.0f) * 0.36f * f;
	}

	/**
	 * The twister standing at {@code (x, y, z)}, {@code h} blocks high; {@code grow} 0 to 1 as it winds up, {@code loose}
	 * 0 to 1 as it comes undone at its end: its loops fly wide open and dry up.
	 */
	public static void draw(Paint p, float x, float y, float z, float h, float grow, float loose, int seed) {
		if (grow < 0.03f || loose > 0.97f) return;
		float t = p.time, tall = h * (0.35f + 0.65f * Rand.out(grow, 2f)) * (1f + 0.18f * loose), spread = (0.55f + 0.45f * grow) * (1f + 0.85f * loose);
		grow *= 1f - loose;
		// its skin
		LINE.clear();
		for (int i = 0; i <= 18; i++) {
			float f = i / 18f;
			LINE.add(x + swayX(t, f), y + f * tall * 0.97f, z + swayZ(t, f));
		}
		LINE.done();
		p.use(Layer.WIND, Breeze.SHELL, Ink.AIR).grain(Paint.G12).seed(seed).tone(p.light, 0.45f, 0.7f).life(grow * grow * 0.95f).sheer(1).twist(5.5f, -t * 0.42f);
		p.body(LINE, 26, wide(0.6f, h), (f, a) -> wide(f, h) * 0.86f * spread);
		// the loops, climbing
		int n = 11;
		for (int k = 0; k < n; k++) {
			float f = (k / (float) n + t * 0.0045f) % 1f, in = Rand.smooth(0f, 0.10f, f) * (1f - Rand.smooth(0.90f, 1f, f));
			float r = wide(f, h) * spread, lean = (0.10f + 0.07f * Rand.f(seed, k)) * (k % 2 == 0 ? 1f : -1f), turn = t * 0.05f + k * 1.9f;
			float ax = lean * (float) Math.cos(turn), az = lean * (float) Math.sin(turn), l = 1f / (float) Math.sqrt(1f + ax * ax + az * az);
			float w = (0.085f + 0.27f * f) * h / 7f * (0.35f + 0.65f * in) * grow, start = -t * (0.62f - 0.27f * f) + k * 2.4f;
			LINE.clear();
			Breeze.around(LINE, x + swayX(t, f), y + f * tall, z + swayZ(t, f), ax * l, l, az * l, r * 1.22f, r * 0.98f, -0.05f * h * (0.4f + f), 0.02f * h, start, -(4.7f + 0.8f * Rand.f(seed, k + 20)), 40);
			LINE.done();
			Breeze.stroke(p, LINE, w, 0.95f - 0.5f * loose, grow * (0.3f + 0.7f * in), 0, seed + k * 3);
		}
		// tails flung off its rim, curling away
		for (int k = 0; k < 4; k++) {
			float u = (t * 0.031f + k * 0.25f) % 1f, a = -t * 0.36f - k * TAU / 4f, r = wide(0.96f, h) * spread, c = (float) Math.cos(a), s = (float) Math.sin(a);
			LINE.clear();
			Breeze.around(LINE, x + swayX(t, 0.95f), y + tall * 0.95f, z + swayZ(t, 0.95f), 0f, 1f, 0f, r * 0.9f, r * (1.15f + 0.45f * u), 0f, 0.10f * h * u, a + 1.7f, -1.7f, 14);
			int e = LINE.size - 1;
			float ex = LINE.x[e] - LINE.x[e - 1], ez = LINE.z[e] - LINE.z[e - 1], l = 1f / Math.max(1e-4f, (float) Math.sqrt(ex * ex + ez * ez));
			OUT.set(c, 0f, s);
			Breeze.curl(LINE, ex * l, 0f, ez * l, 0f, 1f, 0f, 0.05f * h, 1.1f, 14);
			LINE.done();
			Breeze.stroke(p, LINE, 0.021f * h * grow, 0.8f, grow * (float) Math.sin(u * Math.PI), 0, seed + 50 + k);
		}
		// it scours the ground
		for (int k = 0; k < 3; k++) {
			float r = h * (0.17f + 0.07f * k) * spread;
			Breeze.ring(p, x, y + 0.10f + 0.06f * k, z, 0f, 1f, 0f, r * 1.1f, r, -t * (0.52f - 0.08f * k) + k * 2.1f, -(3.6f - 0.5f * k), 0.012f * h, 0.45f, 0.8f, grow * 0.9f, 0, seed + 70 + k);
		}
	}

	/** Once a tick: the ground torn up round its foot, in the ground's colour. */
	public static void tick(Stage s, double x, double y, double z, float h, int rgb) {
		int pale = Breeze.pale(rgb);
		for (int i = 0; i < 2; i++) {
			int q = s.seed();
			float a = Rand.f(q, 0) * TAU, r = h * Rand.in(q, 1, 0.10f, 0.26f), c = (float) Math.cos(a), n = (float) Math.sin(a), v = 0.26f;
			s.motes.add(Motes.Kind.DUST, Ink.DUST, pale, x + c * r, y + 0.3, z + n * r, n * v + c * 0.04, 0.05 + 0.05 * Rand.f(q, 2), -c * v + n * 0.04, 0.34f + 0.26f * Rand.f(q, 3), 20);
		}
		int q = s.seed();
		float a = Rand.f(q, 0) * TAU, c = (float) Math.cos(a), n = (float) Math.sin(a), r = h * 0.13f;
		s.motes.add(Rand.f(q, 4) < 0.5f ? Motes.Kind.CRUMB : Motes.Kind.LEAF, Ink.EARTH, rgb, x + c * r, y + 0.2, z + n * r, n * 0.24, 0.42 + 0.22 * Rand.f(q, 1), -c * 0.24, 0.05f + 0.05f * Rand.f(q, 2), 26);
		if (Rand.f(q, 5) < 0.7f) {
			float f = Rand.f(q, 6), w = wide(f, h) * 1.15f, b = Rand.f(q, 7) * TAU, bc = (float) Math.cos(b), bn = (float) Math.sin(b);
			s.motes.add(Motes.Kind.WISP, Ink.AIR, x + bc * w, y + f * h, z + bn * w, bn * 0.34, 0.10, -bc * 0.34, 0.075f, 8);
		}
	}

	/** What is left of one that is gone: its loops come undone where it stood. */
	public static final class Gone extends Act {
		private final float h;

		public Gone(float h) {
			this.h = h;
			life = 12f;
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			Funnel.draw(p, ox, oy, oz, h, 1f, Rand.out(t / life, 1.6f), seed);
		}
	}
}
