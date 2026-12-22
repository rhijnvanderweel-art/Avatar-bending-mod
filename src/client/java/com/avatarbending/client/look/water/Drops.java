package com.avatarbending.client.look.water;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/** The small change of waterbending (decision 139): water called to the hands, water gathering, drips, steam. */
public final class Drops {
	private static final Path LINE = new Path();

	private Drops() {
	}

	/** A few white wisps of steam. */
	public static void steam(Stage s, double x, double y, double z, float spread, int n, int seed) {
		for (int i = 0; i < n; i++) {
			int q = s.seed() + seed;
			s.motes.add(Motes.Kind.MIST, Ink.AIR, x + Rand.s(q, 0) * spread, y + Rand.s(q, 1) * spread * 0.6, z + Rand.s(q, 2) * spread, Rand.s(q, 3) * 0.03, 0.05 + 0.05 * Rand.f(q, 4), Rand.s(q, 5) * 0.03,
					0.30f + 0.30f * Rand.f(q, 6), 16 + 12 * Rand.f(q, 7));
		}
	}

	/**
	 * Water drawn from its source to the hands: a round head pulling two thin ribbons that wind round each other. The
	 * act stands at the source; {@code (dx, dy, dz)} is the whole way to the hands.
	 */
	public static final class Draw extends Act {
		private static final float FLIGHT = 7f;
		private final Ink ink;
		private final float dx, dy, dz, len;

		public Draw(Ink ink, float dx, float dy, float dz) {
			this.ink = ink;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
			life = FLIGHT + 5f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1 && len > 0.8f) stage.play(new Splash(ink, 0.45f, 0, 1, 0, true, false)).at(x, y, z);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (len < 0.3f) return;
			float head = Rand.smooth(0f, FLIGHT, t), tail = Rand.smooth(2.5f, FLIGHT + 4.5f, t);
			if (head - tail < 0.01f) return;
			float tx = dx / len, ty = dy / len, tz = dz / len, nx = -tz, nz = tx, l = (float) Math.sqrt(nx * nx + nz * nz);
			if (l < 1e-3f) {
				nx = 1f;
				l = 1f;
			}
			nx /= l;
			nz /= l;
			float bx = ty * nz, by = tz * nx - tx * nz, bz = -ty * nx, up = Math.min(1.1f, len * 0.22f), wide = Math.min(0.30f, len * 0.09f);
			for (int k = 0; k < 2; k++) {
				LINE.clear();
				for (int i = 0; i <= 26; i++) {
					float f = Rand.lerp(tail, head, i / 26f), a = f * len * 1.5f + k * 3.1416f - p.time * 0.25f, q = wide * (float) Math.sin(f * 3.1416f);
					float c = (float) Math.cos(a) * q, s = (float) Math.sin(a) * q, h = up * (float) Math.sin(f * 3.1416f);
					LINE.add(ox + dx * f + nx * c + bx * s, oy + dy * f + by * s + h, oz + dz * f + nz * c + bz * s);
				}
				LINE.done();
				Flow.strand(p, LINE, 0.075f, f -> 0.075f * (float) Math.sqrt(f) * (f > 0.96f ? (1f - f) / 0.04f : 1f), 0.15f, 1f, 1f, ink, seed + k);
			}
			if (head < 0.99f) {
				float h = up * (float) Math.sin(head * 3.1416f), c = up * (float) Math.cos(head * 3.1416f) * 3.1416f;
				Flow.drop(p, ox + dx * head, oy + dy * head + h, oz + dz * head, dx, dy + c, dz, 0.15f, 0.62f, ink, seed);
			}
		}
	}

	/** Drops and foam drawn in round a place while a move gathers. */
	public static void gather(Stage s, double x, double y, double z, float radius, int n, Ink ink) {
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			float a = Rand.f(q, 0) * 6.2831855f, r = radius * Rand.in(q, 1, 0.7f, 1.2f);
			double px = Math.cos(a) * r, pz = Math.sin(a) * r;
			s.motes.add(i % 3 == 2 ? Motes.Kind.FOAM : Motes.Kind.DROP, ink, x + px, y + 0.1 + 0.3 * Rand.f(q, 2), z + pz, -px * 0.09 - pz * 0.05, 0.13 + 0.10 * Rand.f(q, 3), -pz * 0.09 + px * 0.05, 0.045f + 0.03f * Rand.f(q, 4), 13);
		}
	}

	static float dist(Vector3f a, Vector3f b) {
		return a.distance(b);
	}
}
