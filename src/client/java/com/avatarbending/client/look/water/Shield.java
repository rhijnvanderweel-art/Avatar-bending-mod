package com.avatarbending.client.look.water;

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
 * The Tide Shield (decision 139): its symbol standing in the air before the bender, a bulging five-cornered plate of water
 * with a white rim and a wave curling into its middle. Under the full moon it is six thick arms of water turning round a
 * star, with a thin skin between them. Blows tear holes in both.
 */
public final class Shield {
	/** The water shader's forms. */
	private static final int PLATE = 10, SKIN = 11;
	private static final Frame F = new Frame();
	private static final Path LINE = new Path();
	private static final Vector3f A = new Vector3f();

	private Shield() {
	}

	/** {@code at} its middle, {@code dir} the way it faces, {@code wear} 0 (whole) to 3 (nearly gone), {@code self} seen from behind it. */
	public static void draw(Paint p, Vector3f at, Vector3f dir, float radius, float grow, int wear, boolean moon, boolean self, Ink ink, int seed) {
		if (grow <= 0.02f) return;
		float t = p.time, open = Rand.back(grow);
		F.set(at, dir);
		if (moon) moon(p, radius * open, wear, self, 0f, ink, seed);
		// (its own bender looks at the hollow side: bulging as much, its edges would seem to bend inwards)
		else plate(p, radius * open, 1f - wear * 0.27f, self ? 2 : 0, self ? -0.02f : 0.075f, ink, seed, 0.9f + 0.6f * (1f - grow), t);
	}

	/** The plate, bulging forward by {@code bulge} of its size. */
	private static void plate(Paint p, float r, float whole, int sheer, float bulge, Ink ink, int seed, float speed, float t) {
		int n = 12;
		p.use(Layer.WATER, PLATE, ink).grain(sheer == 0 ? Paint.G16 : Paint.G48).seed(seed).tone(p.light, 0.5f, speed * 0.4f).life(whole).sheer(sheer);
		for (int i = 0; i <= n; i++) {
			float y = i / (float) n * 2f - 1f;
			for (int j = 0; j <= n; j++) {
				float x = j / (float) n * 2f - 1f, q = Math.min(1f, x * x + y * y);
				// it breathes: slow waves run out over it
				float w = r * (bulge * (1f - q) * 2.2f + 0.030f * (float) Math.sin(q * 9f - t * 0.30f));
				F.at(w, x * r, y * r, A);
				p.point(i, j, n, A.x, A.y, A.z);
			}
		}
		p.curtain(n + 1, n, r * 2f, r * 2f);
	}

	/** {@code fall} 0 whole .. 1 fallen: the arms let go of each other, drop and run thin. */
	private static void moon(Paint p, float r, int wear, boolean self, float fall, Ink ink, int seed) {
		float t = p.time, turn = -t * 0.055f, left = 1f - fall;
		int n = 10;
		p.use(Layer.WATER, SKIN, ink).grain(Paint.G16).seed(seed).tone(p.light, 0.3f, 0.5f).life(1f - wear * 0.30f - fall * 1.3f).sheer(self ? 2 : 0);
		for (int i = 0; i <= n; i++) {
			float y = i / (float) n * 2f - 1f;
			for (int j = 0; j <= n; j++) {
				float x = j / (float) n * 2f - 1f, q = Math.min(1f, x * x + y * y);
				F.at(r * 0.22f * (1f - q), x * r, y * r, A);
				p.point(i, j, n, A.x, A.y, A.z);
			}
		}
		if (fall < 0.7f) p.curtain(n + 1, n, r * 2f, r * 2f);
		// six arms: fat round heads outside, running out thin towards the middle; the worst worn are gone
		int arms = 6 - wear;
		for (int k = 0; k < arms; k++) {
			float from = turn + (k * (wear == 0 ? 1f : wear == 1 ? 5f : 2f) + k * 0f) * 6.2831855f / 6f;
			LINE.clear();
			for (int i = 0; i <= 22; i++) {
				// closer together at the fat end, so it is round
				float f = (float) Math.pow(i / 22f, 1.6), q = r * (0.93f - 0.62f * f * (0.55f + 0.45f * f)), a = from - f * 1.75f;
				F.round(r * 0.24f * (1f - (q / r) * (q / r)) + 0.05f, q, a, A);
				// letting go: each drops at its own time, its tail after its head
				float drop = Rand.clamp01(fall * 1.35f - 0.06f * k - 0.15f * f);
				LINE.add(A.x, A.y - 2.2f * drop * drop * r, A.z);
			}
			LINE.done();
			float fat = r * 0.125f * (0.35f + 0.65f * left);
			Flow.body(p, LINE, 12, fat, (f, a) -> fat * (f < 0.12f ? Flow.round(f / 0.12f) : (float) Math.pow(1f - (f - 0.12f) / 0.88f, 0.75)), 0.30f, 0.9f, Math.min(1f, left * 1.6f), self ? 2 : 0, ink, seed + k);
		}
		// the star in its middle
		F.at(r * 0.30f, 0f, 0f, A);
		float beat = 1f + 0.10f * (float) Math.sin(t * 0.25f);
		if (!self && fall < 0.3f) Flow.star(p, A.x, A.y, A.z, r * 0.34f * beat * (1f - fall * 3.3f), 0f, ink);
	}

	/** Water thrown off where the shield was struck: a small crown facing the attacker and rings over the plate; steam if it was fire. */
	public static final class Hit extends Act {
		private final Ink ink;
		private final float nx, ny, nz, size;
		private final boolean steam;

		/** {@code (nx, ny, nz)} points to the attacker; {@code size} the shield's radius. */
		public Hit(Ink ink, float nx, float ny, float nz, float size, boolean steam) {
			this.ink = ink;
			this.nx = nx;
			this.ny = ny;
			this.nz = nz;
			this.size = size;
			this.steam = steam;
			life = 10f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) stage.play(new Splash(ink, 0.45f + size * 0.18f, nx, ny, nz, false, true)).at(x + nx * 0.25, y + ny * 0.25, z + nz * 0.25);
			if (steam && age < 7) Drops.steam(stage, x + nx * 0.4, y + ny * 0.4, z + nz * 0.4, 0.5f, 3, seed + age);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			for (int i = 0; i < 2; i++) {
				float k = (t - i * 2.5f) / 7f;
				if (k <= 0f || k >= 1f) continue;
				float w = size * (0.35f + 0.75f * Rand.out(k, 1.8f));
				p.use(Layer.MARK, 3, ink).grain(Paint.G16).seed(seed + i).tone(0.4f + 0.6f * p.light, 0.95f, 0f).life(1f - k * k);
				Splash.lie(p, ox, oy, oz, nx, ny, nz, w, 0.32f - i * 0.05f);
			}
		}
	}

	/** The shield giving way: it is flung open and rains down ({@code burst}), or simply lets go and falls. */
	public static final class Gone extends Act {
		private final Ink ink;
		private final float nx, ny, nz, size;
		private final boolean burst, moon;

		public Gone(boolean moon, float nx, float ny, float nz, float size, boolean burst) {
			this.moon = moon;
			ink = moon ? Ink.MOON_WATER : Ink.WATER;
			this.nx = nx;
			this.ny = ny;
			this.nz = nz;
			this.size = size;
			this.burst = burst;
			life = burst ? 12f : 16f;
		}

		@Override
		public void tick(Stage stage) {
			Motes m = stage.motes;
			if (burst && age == 1) {
				stage.play(new Splash(ink, size * 0.85f, nx, ny, nz, false, true)).at(x, y, z);
				return;
			}
			if (burst || age > 6) return;
			for (int i = 0; i < 9; i++) {
				int q = stage.seed();
				float a = Rand.f(q, 0) * 6.2831855f, r = size * (float) Math.sqrt(Rand.f(q, 1));
				float rx = -nz, rz = nx, l = (float) Math.sqrt(rx * rx + rz * rz);
				l = l < 1e-3f ? 1f : 1f / l;
				double px = x + rx * l * Math.cos(a) * r, py = y + Math.sin(a) * r * 0.9, pz = z + rz * l * Math.cos(a) * r;
				m.add(i % 3 == 0 ? Motes.Kind.FOAM : Motes.Kind.DROP, ink, px, py, pz, Rand.s(q, 2) * 0.03, -0.02 - 0.05 * Rand.f(q, 3), Rand.s(q, 4) * 0.03, 0.05f + 0.05f * Rand.f(q, 5), 18);
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life;
			if (burst || k > 0.62f) return;
			// right before the eye it is the bender's own: thin enough to look through
			boolean own = ox * ox + oy * oy + oz * oz < 3f * size * size;
			if (moon) {
				F.set(ox, oy, oz, nx, ny, nz);
				moon(p, size, 0, own, Math.min(1f, k * 1.6f), ink, seed);
				return;
			}
			// the plate sags, grows long and tears
			F.set(ox, oy - 1.9f * k * k * size, oz, nx, ny, nz);
			plate(p, size * (1f + 0.15f * k), 1f - k * 1.55f, own ? 2 : 0, own ? -0.02f : 0.075f * (1f - k), ink, seed, 0.6f, p.time);
		}
	}
}
