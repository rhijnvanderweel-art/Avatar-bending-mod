package com.avatarbending.client.look.water;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Frame;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * The Water Cannon (decision 139): water pressed into a ball between the palms with ribbons racing round it, then let go
 * as one thick jet with a round head and a thin ribbon wound about it, as in its symbol. Under the full moon two strands
 * twist into one beam.
 */
public final class Cannon {
	private static final Path LINE = new Path();
	private static final Frame F = new Frame();
	private static final Vector3f A = new Vector3f(), M = new Vector3f();

	private Cannon() {
	}

	/** Between the palms, a little in front of them. */
	private static Vector3f middle(Vector3f right, Vector3f left, Vector3f dir, float ahead) {
		return M.set(right).add(left).mul(0.5f).add(dir.x * ahead, dir.y * ahead, dir.z * ahead);
	}

	/** The ball while it is charged, {@code power} 0 to 1. */
	public static void charge(Paint p, Vector3f right, Vector3f left, Vector3f dir, float power, boolean moon, boolean self, Ink ink, int seed) {
		float t = p.time, k = self ? 0.72f : 1f, r = (0.09f + 0.21f * power) * (moon ? 1.35f : 1f) * k;
		middle(right, left, dir, 0.16f + r * 0.6f);
		float mx = M.x, my = M.y, mz = M.z;
		Flow.ball(p, mx, my, mz, r, 0.15f + 0.25f * power, 1f, 1f, 0, ink, seed);
		F.set(mx, my, mz, dir.x, dir.y, dir.z);
		// ribbons racing round it on tilted rings, more the fuller it is
		int rings = 2 + Math.round(power * 2f) + (moon ? 1 : 0);
		for (int i = 0; i < rings; i++) {
			float tilt = 0.5f + i * 1.13f, cs = (float) Math.cos(tilt), sn = (float) Math.sin(tilt), q = r * (1.55f + 0.22f * i) + 0.02f, from = t * (0.42f + 0.05f * i) * (i % 2 == 0 ? 1f : -1f) + i * 2f;
			float span = i % 2 == 0 ? 4.4f : -4.4f;
			LINE.clear();
			for (int j = 0; j <= 24; j++) {
				float a = from - span * (1f - j / 24f), c = (float) Math.cos(a) * q, s = (float) Math.sin(a) * q;
				F.at(s * sn, c, s * cs, A);
				LINE.add(A);
			}
			LINE.done();
			float w = 0.034f * k * (moon ? 1.3f : 1f) * (0.7f + 0.6f * power);
			Flow.strand(p, LINE, w, f -> w * (float) Math.sqrt(f) * (f > 0.92f ? Flow.round((1f - f) / 0.08f) : 1f) + 0.004f, 0.4f, 1f, 1f, ink, seed + i);
		}
		// strands drawn in from all round
		for (int i = 0; i < 3; i++) {
			float c = (t * 0.055f + i / 3f) % 1f, a0 = i * 2.1f + (float) Math.floor(t * 0.055f + i / 3f) * 1.7f;
			LINE.clear();
			for (int j = 0; j <= 14; j++) {
				float f = Rand.clamp01(c * 1.5f - 0.5f + j / 14f * 0.5f), a = a0 + f * 3.2f, q = r + (1f - f) * (1f - f) * (0.9f + 0.5f * power) * k;
				F.at(-0.2f * (1f - f), (float) Math.cos(a) * q, (float) Math.sin(a) * q, A);
				LINE.add(A);
			}
			LINE.done();
			if (LINE.length() > 0.05f) Flow.strand(p, LINE, 0.04f, f -> 0.034f * k * (float) Math.sin(f * 3.0f + 0.1f), 0.3f, 1f, 1f, ink, seed + 20 + i);
		}
	}

	/**
	 * The jet from between the palms to {@code end}, pressed out of the ball they still hold. {@code radius} is its real one:
	 * at the palms it is narrow, so the bender can see past it.
	 */
	public static void jet(Paint p, Vector3f right, Vector3f left, Vector3f dir, Vector3f end, float radius, float grow, boolean moon, boolean self, Ink ink, int seed) {
		float k0 = (moon ? 1.35f : 1f) * (self ? 0.72f : 1f), ball = (self ? 0.235f : 0.29f) * k0 * (0.6f + 0.4f * grow) * (1f + 0.05f * (float) Math.sin(p.time * 1.9f));
		middle(right, left, dir, 0.16f + 0.18f * k0);
		float mx = M.x, my = M.y, mz = M.z, dx = end.x - mx, dy = end.y - my, dz = end.z - mz, len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 0.3f || grow <= 0.02f) return;
		float t = p.time, narrow = self ? 0.22f : 0.42f, open = self ? 7f : 2.2f;
		dx /= len;
		dy /= len;
		dz /= len;
		F.set(mx, my, mz, dx, dy, dz);
		// the ball it is pressed out of, and two ribbons racing round the mouth of the jet, one each way
		Flow.ball(p, mx, my, mz, ball, 0.35f, 1f, 1f, 0, ink, seed + 30);
		for (int i = 0; i < 2; i++) {
			float way = i == 0 ? 1f : -1f, from = way * t * (0.85f - 0.2f * i) + i * 3f, q = ball * (1.42f + 0.30f * i), ahead = ball * (0.25f + 0.75f * i), w = 0.036f * k0;
			LINE.clear();
			for (int j = 0; j <= 18; j++) {
				F.round(ahead, q, from + way * j / 18f * 4.5f, A);
				LINE.add(A);
			}
			LINE.done();
			Flow.strand(p, LINE, w, f -> w * (float) Math.sqrt(f) * (f > 0.92f ? Flow.round((1f - f) / 0.08f) : 1f) + 0.004f, 0.4f, 1f, 1f, ink, seed + 31 + i);
		}
		float r = radius * (0.75f + 0.25f * grow);
		// how wide the whole jet is at a distance from the palms
		int n = Math.min(44, 10 + (int) (len * 2f));
		if (moon) {
			// two strands twisting into one another
			for (int k = 0; k < 2; k++) {
				LINE.clear();
				for (int i = 0; i <= n; i++) {
					float f = i / (float) n, d = f * len, w = wide(d, narrow, open) * r * 0.42f, a = d * 1.05f - t * 0.75f + k * 3.1416f;
					F.round(d, w, a, A);
					LINE.add(A);
				}
				LINE.done();
				float g = r * 0.62f;
				Flow.body(p, LINE, 14, g, (f, a) -> g * wide(f * len, narrow, open) * tip(f, len, r) * (1f + 0.10f * (float) Math.sin(f * len * 3.2f - t * 1.9f)), 0.30f, 1f, 1f, 0, ink, seed + k);
			}
		} else {
			LINE.clear();
			for (int i = 0; i <= n; i++) {
				float f = i / (float) n, d = f * len, w = 0.05f * r * (float) Math.sin(d * 1.3f - t * 0.9f);
				F.round(d, w, d * 0.8f - t * 0.4f, A);
				LINE.add(A);
			}
			LINE.done();
			float g = r * 0.80f;
			// pressure: swells of water racing down it
			Flow.body(p, LINE, 18, g, (f, a) -> g * wide(f * len, narrow, open) * tip(f, len, r) * (1f + 0.13f * (float) Math.pow(Math.max(0f, Math.sin(f * len * 1.7f - t * 1.7f)), 2.0)), 0.34f, 1f, 1f, 0, ink, seed);
		}
		// the thin ribbon that loops round it, white on its edge
		int loops = moon ? 2 : 1;
		for (int k = 0; k < loops; k++) {
			LINE.clear();
			int m = Math.min(94, (int) (len * 7f) + 12);
			for (int i = 0; i <= m; i++) {
				float f = i / (float) m, d = f * len * 0.97f, w = wide(d, narrow, open) * r * (1.30f + 0.18f * (float) Math.sin(d * 0.9f - t * 0.5f)), a = -d * 1.9f - t * 0.55f + k * 3.1416f;
				F.round(d, w, a, A);
				LINE.add(A);
			}
			LINE.done();
			float w = (self ? 0.045f : 0.062f) * (moon ? 1.5f : 1f);
			Flow.strand(p, LINE, w, f -> w * Math.min(1f, f * 6f) * Math.min(1f, (1f - f) * 8f) * (self ? Math.min(1f, 0.25f + f * 1.5f) : 1f), 0.45f, 1f, 1f, ink, seed + 5 + k);
		}
		// rings of foam racing down it, pushed along by the pressure
		for (int i = 0; i < 3; i++) {
			float c = (t * 0.105f + i / 3f) % 1f, d = c * len;
			if (d < (self ? 1.6f : 0.6f) || d > len - r) continue;
			float q = r * wide(d, narrow, open) * (moon ? 1.18f : 0.98f), show = Math.min(1f, Math.min(d, len - d) * 1.5f);
			LINE.clear();
			for (int j = 0; j <= 20; j++) {
				F.round(d, q, j / 20f * 6.2831855f, A);
				LINE.add(A);
			}
			LINE.done();
			float w = r * 0.17f * show;
			Flow.froth(p, LINE, 7, r * 0.17f, (f, a) -> w * (0.85f + 0.3f * (float) Math.sin(f * 31.4f + t)), 1f, 1f, ink, seed + 40 + i);
		}
		// where it strikes: water torn open round the head
		if (grow > 0.6f) {
			float beat = 0.8f + 0.2f * (float) Math.sin(t * 1.3f);
			Flow.crown(p, end.x, end.y, end.z, -dx, -dy, -dz, r * 0.75f, r * 1.2f * beat, r * 0.9f, 1f, ink, seed + (int) (t * 0.5f) * 3);
		}
	}

	private static float wide(float d, float narrow, float open) {
		return narrow + (1f - narrow) * Rand.smooth(0f, open, d);
	}

	/** Round at both ends. */
	private static float tip(float f, float len, float r) {
		return Flow.round(f * len / 0.25f) * Flow.round((1f - f) * len / Math.max(0.2f, r));
	}

	/** Drops flung off along the jet; once a tick. */
	public static void tick(Stage s, double x, double y, double z, Vector3f dir, float len, float radius, Ink ink) {
		for (int i = 0; i < 3; i++) {
			int q = s.seed();
			float d = Rand.in(q, 0, 0.25f, 1f) * len, a = Rand.f(q, 1) * 6.2831855f;
			F.set((float) 0, 0, 0, dir.x, dir.y, dir.z).round(d, radius * 0.9f, a, A);
			double px = x + A.x, py = y + A.y, pz = z + A.z;
			F.round(0f, 0.10f, a, A);
			s.motes.add(i == 0 ? Motes.Kind.FOAM : Motes.Kind.DROP, ink, px, py, pz, dir.x * 0.35 + A.x, dir.y * 0.35 + A.y + 0.04, dir.z * 0.35 + A.z, 0.04f + 0.05f * Rand.f(q, 2), 12);
		}
	}

	/** The ball let go: a ring of water flung open round the palms and a glint. */
	public static final class Fire extends Act {
		private final Ink ink;
		private final float dx, dy, dz, size;

		public Fire(Ink ink, float dx, float dy, float dz, float size) {
			this.ink = ink;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.size = size;
			life = 9f;
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life;
			if (t < 4f) Flow.star(p, ox + dx * 0.3f, oy + dy * 0.3f, oz + dz * 0.3f, size * 0.55f * Rand.hump(t / 4f + 0.05f, 0.35f), 0f, ink);
			Flow.crown(p, ox + dx * (0.4f + k), oy + dy * (0.4f + k), oz + dz * (0.4f + k), dx, dy, dz, size * (0.18f + 0.42f * Rand.out(k, 2f)), size * 0.5f * Rand.hump(0.12f + k * 0.87f, 0.4f), size * 0.45f * k,
					1f - Rand.smooth(0.4f, 1f, k), ink, seed);
		}
	}
}
