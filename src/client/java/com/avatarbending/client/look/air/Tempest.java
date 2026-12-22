package com.avatarbending.client.look.air;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Sky Tempest (decision 139), its symbol come alive: the bender hangs in the middle of a great pinwheel of four thick,
 * curled arms of wind. A whirl flings them up from the ground, the pinwheel turns under and round them while they rain
 * their slices, and when they let go its arms fly off and come undone.
 */
public final class Tempest {
	private static final Path LINE = new Path();
	private static final Vector3f OUT = new Vector3f(), AX = new Vector3f();
	private static final float TAU = Breeze.TAU;

	private Tempest() {
	}

	/**
	 * The wheel round a hovering bender whose feet are at {@code (x, y, z)}; {@code grow} 0 to 1. {@code leaving} is true
	 * once they let go: then the arms fly outwards instead of folding in.
	 */
	public static void draw(Paint p, float x, float y, float z, float height, float grow, boolean leaving, boolean self, int seed) {
		if (grow < 0.03f) return;
		float t = p.time, size = leaving ? 1f + 0.8f * (1f - grow) : Rand.back(grow), turn = -t * 0.17f;
		// the big wheel under the feet, dished like a bowl
		arms(p, x, y - 0.55f, z, 0f, 1f, 0f, 0.55f, 3.1f * size, 0.55f * size, turn, 0.30f * (0.4f + 0.6f * grow), leaving ? grow : 1f, self ? 1 : 0, seed);
		// a smaller one turning the other way beneath it
		arms(p, x, y - 1.05f, z, 0f, 1f, 0f, 0.35f, 1.7f * size, 0.25f, -turn * 1.4f + 0.8f, 0.15f, (leaving ? grow : 1f) * 0.9f, 1, seed + 40);
		if (!self) {
			// and two sweeps round the body, on the slant
			for (int k = 0; k < 2; k++) {
				float lean = (k == 0 ? 0.75f : -0.60f), a = t * 0.045f + k * 1.6f, l = 1f / (float) Math.sqrt(1f + lean * lean);
				AX.set((float) Math.cos(a) * lean * l, l, (float) Math.sin(a) * lean * l);
				float way = k == 0 ? -1f : 1f, r = (1.55f + 0.25f * k) * size;
				Breeze.ring(p, x, y + height * 0.55f, z, AX.x, AX.y, AX.z, r * 1.08f, r, way * t * (0.30f - 0.05f * k), way * 4.1f, 0.12f * (0.5f + 0.5f * grow), 0.85f, 0.7f, leaving ? grow : 1f, 0, seed + 60 + k);
			}
		}
		// what holds them up streams down
		for (int k = 0; k < 7; k++) {
			float h = Rand.f(seed, k + 70), run = (t * (0.07f + 0.03f * h) + h * 3f) % 1f, a = turn * 0.7f + k * TAU / 7f, r = 0.45f + 0.9f * h;
			Breeze.dash(p, x + (float) Math.cos(a) * r, y - 0.9f - 2.6f * run, z + (float) Math.sin(a) * r, 0f, -1f, 0f, 0.035f, 0.9f, grow * (float) Math.sin(run * Math.PI), seed + k);
		}
	}

	/** Four arms round a unit axis: each swells outwards from {@code r0} to {@code r1}, lifts by {@code lift}, and curls in at its end. */
	private static void arms(Paint p, float x, float y, float z, float ax, float ay, float az, float r0, float r1, float lift, float turn, float widest, float life, int sheer, int seed) {
		if (r1 - r0 < 0.1f) return;
		for (int k = 0; k < 4; k++) {
			float a = turn + k * TAU / 4f;
			LINE.clear();
			// the arm bows out and back again, its head rolled in like a hook
			for (int i = 0; i <= 34; i++) {
				float f = i / 34f, r = r0 + (r1 - r0) * (float) Math.sin(Math.min(1f, f * 1.12f) * 1.5708f) - (f > 0.80f ? (f - 0.80f) * (r1 - r0) * 1.25f : 0f), b = a - f * 2.05f - (f > 0.7f ? (f - 0.7f) * (f - 0.7f) * 3.0f : 0f);
				LINE.add(x + (float) Math.cos(b) * r, y + lift * f * f, z + (float) Math.sin(b) * r);
			}
			LINE.done();
			Breeze.stroke(p, LINE, widest, f -> widest * (0.10f + 0.90f * Rand.smooth(0f, 0.55f, f)) * (f > 0.90f ? Breeze.round((1f - f) / 0.10f) : 1f), 0.95f, 0.6f, life, sheer, seed + k);
		}
	}

	/** Once a tick while the bender hangs there. */
	public static void tick(Stage s, double x, double y, double z) {
		int q = s.seed();
		float a = Rand.f(q, 0) * TAU, r = Rand.in(q, 1, 1.4f, 3.2f), c = (float) Math.cos(a), n = (float) Math.sin(a);
		s.motes.add(Motes.Kind.WISP, Ink.AIR, x + c * r, y - 0.4 + 0.5 * Rand.s(q, 2), z + n * r, n * 0.42, -0.02, -c * 0.42, 0.07f, 9);
	}

	/** The whirl that throws them up: arms racing in over the ground, and strokes winding up into the sky. */
	public static final class Launch extends Act {
		private final float high;
		private final int rgb;

		public Launch(float high, int rgb) {
			this.high = high;
			this.rgb = rgb;
			life = 22f;
		}

		@Override
		public void tick(Stage s) {
			if (age == 1) {
				Breeze.dust(s, x, y + 0.2, z, rgb, 22, 0.42f, 0.46f);
				Breeze.wisps(s, x, y + 0.3, z, 0f, 1f, 0f, 16, 0.45f, 0.20f, 0.08f);
			}
			if (age < 12) {
				int q = s.seed();
				float a = Rand.f(q, 0) * TAU, r = Rand.in(q, 1, 0.8f, 1.9f), c = (float) Math.cos(a), n = (float) Math.sin(a);
				s.motes.add(Motes.Kind.CRUMB, Ink.EARTH, rgb, x + c * r, y + 0.2, z + n * r, n * 0.12, 0.6 + 0.4 * Rand.f(q, 2), -c * 0.12, 0.05f, 24);
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, dry = Rand.smooth(0.45f, 1f, k);
			// the wheel on the ground
			arms(p, ox, oy + 0.14f, oz, 0f, 1f, 0f, 0.5f, 0.8f + 3.6f * Rand.out(t / 9f, 2.2f), 0.15f, -t * 0.42f, 0.27f * (1f - 0.6f * dry), 1f - dry, 0, seed);
			for (int i = 0; i < 2; i++) {
				float run = Rand.out((t - i * 2f) / 11f, 2f);
				if (run > 0f) Breeze.ring(p, ox, oy + 0.10f, oz, 0f, 1f, 0f, 5.6f * run, 5.9f * run, seed + i * 3f, 3.0f, 0.10f * (1f - 0.7f * run) + 0.01f, 0.7f, 0.6f, 1f - Rand.smooth(0.5f, 1f, run), 0, seed + 10 + i);
			}
			// the column: strokes winding up after them
			for (int i = 0; i < 6; i++) {
				float h = Rand.f(seed, i), u = (t - i * 1.1f) / 13f;
				if (u <= 0f || u >= 1f) continue;
				float head = Rand.out(u * 1.25f, 1.7f), tail = Rand.out((u - 0.28f) * 1.3f, 1.6f), a0 = i * TAU / 6f + h;
				LINE.clear();
				for (int j = 0; j <= 34; j++) {
					float f = tail + (head - tail) * j / 34f, a = a0 - f * 9f, r = 0.55f + 1.0f * (1f - f) * (1f - f) + 0.55f * f;
					LINE.add(ox + (float) Math.cos(a) * r, oy + f * high * (0.85f + 0.25f * h), oz + (float) Math.sin(a) * r);
				}
				LINE.done();
				Breeze.stroke(p, LINE, 0.17f, 0.9f, 1f - Rand.smooth(0.55f, 1f, u), 0, seed + 20 + i);
			}
			if (t < 5f) Breeze.star(p, ox, oy + 0.5f, oz, 1.2f * Rand.hump(t / 5f + 0.05f, 0.3f), 0f);
		}
	}
}
