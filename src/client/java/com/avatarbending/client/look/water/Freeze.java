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
 * Deep Freeze (decision 139): a ribbon of frost races from the bender's hand to the one they look at, a great
 * six-armed snowflake (the move's symbol) springs open round it, and crystals grow up out of the ground until it stands
 * inside clear ice. Water freezes from the middle out, under a snowflake as wide as the patch.
 */
public final class Freeze {
	private static final Path LINE = new Path();

	private Freeze() {
	}

	/** The ribbon of frost on its way; it arrives on tick {@code hit}. */
	public static final class Ray extends Act {
		private final Ink ink, water;
		private final float dx, dy, dz, len, hit;

		/** {@code (dx, dy, dz)}: the whole way from the hand to the target. */
		public Ray(boolean moon, float dx, float dy, float dz, float hit) {
			ink = Ice.ink(moon);
			water = moon ? Ink.MOON_WATER : Ink.WATER;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.hit = hit;
			len = Math.max(0.01f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
			life = hit + 7f;
		}

		/** How far the head is: slow off the hand, fast into the target. */
		private float head(float t) {
			float k = Rand.clamp01(t / hit);
			return k * k * (1.6f - 0.6f * k);
		}

		/** The way it takes: two ribbons ({@code side} 1 and -1) winding round one line. */
		private void way(float f, float side, float[] out) {
			float ux = dx / len, uz = dz / len, l = Math.max(0.05f, (float) Math.sqrt(ux * ux + uz * uz)), rx = -uz / l, rz = ux / l;
			float w = (float) Math.sin(f * 3.1416f) * Math.min(0.42f, len * 0.06f), a = f * (3.5f + len * 0.55f) + (seed & 7);
			float c = (float) Math.cos(a) * w * side, s = (float) Math.sin(a) * w * side;
			out[0] = dx * f + rx * c;
			out[1] = dy * f + s + (float) Math.sin(f * 3.1416f) * Math.min(0.5f, len * 0.04f);
			out[2] = dz * f + rz * c;
		}

		private final float[] at = new float[3];

		@Override
		public void tick(Stage stage) {
			if (age > hit) return;
			float from = head(age - 1), to = head(age);
			for (int i = 0; i < 5; i++) {
				int q = stage.seed();
				way(Rand.lerp(from, to, Rand.f(q, 0)), i % 2 == 0 ? 1f : -1f, at);
				stage.motes.add(i == 0 ? Motes.Kind.MIST : Motes.Kind.FROST, ink, x + at[0], y + at[1], z + at[2], Rand.s(q, 1) * 0.03, Rand.s(q, 2) * 0.03 - 0.01, Rand.s(q, 3) * 0.03,
						i == 0 ? 0.20f : 0.05f + 0.05f * Rand.f(q, 4), 12 + 10 * Rand.f(q, 5));
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float h = head(t), tail = Rand.smooth(hit * 0.55f, life, t), gone = Rand.smooth(hit, life, t);
			for (int side = -1; side <= 1; side += 2) {
				if (h - tail < 0.02f) break;
				LINE.clear();
				for (int i = 0; i <= 40; i++) {
					way(Rand.lerp(tail, h, i / 40f), side, at);
					LINE.add(ox + at[0], oy + at[1], oz + at[2]);
				}
				LINE.done();
				float w = side > 0 ? 0.075f : 0.050f;
				Flow.strand(p, LINE, w, f -> w * (0.25f + 0.75f * f) * (f > 0.95f ? Flow.round((1f - f) / 0.05f) : 1f), side > 0 ? 0.75f : 0.35f, 1f, 1f - gone, water, seed + side);
			}
			// crystals growing out of the frost as it passes, falling away behind it
			int n = Math.max(3, Math.min(12, (int) (len * 1.4f)));
			for (int i = 0; i < n; i++) {
				float f = (i + 0.6f) / (n + 0.2f), since = h > f ? t - reach(f) : -1f;
				if (since < 0f || since > 9f) continue;
				float g = Rand.hump(0.04f + since / 9f * 0.95f, 0.30f), l = Rand.in(seed, i, 0.26f, 0.46f) * g;
				way(f, i % 2 == 0 ? 1f : -1f, at);
				float a = Rand.f(seed, i + 30) * 6.28f, c = (float) Math.cos(a), s = (float) Math.sin(a), ux = dx / len, uy = dy / len, uz = dz / len;
				float fx = ux * 0.75f - uz * c * 0.6f, fy = uy * 0.75f + s * 0.6f, fz = uz * 0.75f + ux * c * 0.6f;
				Ice.crystal(p, ox + at[0], oy + at[1] - since * since * 0.004f, oz + at[2], fx * l, fy * l, fz * l, l * 0.17f, 5, 0f, 1f, ink, seed + i, 0.25f, 0.35f);
			}
			// its head: a small lance
			if (t < hit) {
				way(Math.max(0f, h - 0.03f), 1f, at);
				float ax = at[0], ay = at[1], az = at[2];
				way(h, 1f, at);
				float vx = at[0] - ax, vy = at[1] - ay, vz = at[2] - az, l = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
				if (l > 1e-4f) Ice.lance(p, ox + at[0], oy + at[1], oz + at[2], vx / l, vy / l, vz / l, 0.62f, Rand.clamp01(t / 3f), 1f, ink, seed + 60);
			}
		}

		/** When the head passed the place {@code f}. */
		private float reach(float f) {
			float lo = 0f, hi = hit;
			for (int i = 0; i < 9; i++) {
				float m = (lo + hi) * 0.5f;
				if (head(m) < f) lo = m;
				else hi = m;
			}
			return hi;
		}
	}

	/** The moment it closes: the great snowflake springs open round the creature, turned to whoever looks. */
	public static final class Bloom extends Act {
		private final Ink ink, water;
		private final float size;

		public Bloom(boolean moon, float size) {
			ink = Ice.ink(moon);
			water = moon ? Ink.MOON_WATER : Ink.WATER;
			this.size = size;
			life = 15f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) Ice.burst(stage, x, y, z, 0f, 0.2f, 0f, size * 0.6f, 0.10f, (int) (8 + 6 * size), ink);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float l = (float) Math.sqrt(ox * ox + oy * oy + oz * oz), open = Rand.back(Rand.clamp01(t / 6f)), gone = Rand.smooth(8f, life, t);
			if (l > 0.3f) {
				float nx = -ox / l, ny = -oy / l, nz = -oz / l, off = Math.min(l * 0.4f, size * 0.45f);
				Ice.flake(p, ox + nx * off, oy + ny * off, oz + nz * off, nx, ny, nz, size * (0.95f + 0.10f * gone), Math.min(1f, open), 1f - gone, 0.3f + t * 0.03f, ink);
			}
			if (t < 5f) Flow.star(p, ox, oy, oz, size * 0.62f * Rand.hump(t / 5f + 0.04f, 0.3f), 0f, water);
		}
	}

	/**
	 * The ice a creature stands in, {@code age} ticks after it froze; the place is between its feet. {@code self}: it is
	 * one's own body, and only the crystals round the feet are drawn.
	 */
	public static void cocoon(Paint p, float x, float y, float z, float wide, float tall, float age, boolean self, boolean moon, int seed) {
		Ink ink = Ice.ink(moon);
		float grow = Rand.back(Rand.clamp01(age / 7f)), w = Math.max(0.55f, wide);
		p.use(Layer.MARK, 1, ink).grain(Paint.G16).seed(seed).tone(p.light, Rand.out(age / 8f, 2f), 0f).life(1f);
		Splash.lie(p, x, y, z, 0f, 1f, 0f, w * 1.9f, 0.03f);
		// white crystals crowding round its foot, some taller than others
		int n = 9;
		for (int i = 0; i < n; i++) {
			float a = (i + Rand.s(seed, i) * 0.35f) / n * 6.2831855f, late = Rand.back(Rand.clamp01((age - Rand.f(seed, i + 9) * 3f) / 5f)), h = tall * (i % 3 == 0 ? 0.52f : 0.30f) * Rand.in(seed, i + 20, 0.85f, 1.2f) * late;
			if (h < 0.03f) continue;
			float r = w * Rand.in(seed, i + 40, 0.62f, 0.86f), c = (float) Math.cos(a), s = (float) Math.sin(a), lean = Rand.in(seed, i + 60, 0.28f, 0.62f);
			Ice.crystal(p, x + c * r, y - 0.08f, z + s * r, c * h * lean, h, s * h * lean, w * (i % 3 == 0 ? 0.23f : 0.17f), 5, 0.55f, 1f, ink, seed + i, 0.75f, 0.30f);
		}
		if (self) return;
		// three tall clear ones leaning on one another, and the great one it stands in
		for (int i = 0; i < 3; i++) {
			float a = i * 2.0944f + Rand.f(seed, 70) * 6.28f, c = (float) Math.cos(a), s = (float) Math.sin(a), h = tall * Rand.in(seed, i + 72, 0.86f, 1.08f) * Rand.back(Rand.clamp01((age - 1.5f - i) / 6f));
			if (h < 0.05f) continue;
			Ice.clear(p, x + c * w * 0.50f, y - 0.06f, z + s * w * 0.50f, c * h * 0.30f, h, s * h * 0.30f, w * 0.40f, 6, 1f, 1, ink, seed + 31 + i, 0.8f, 0.42f);
		}
		Ice.clear(p, x, y - 0.06f, z, 0f, (tall * 1.30f + 0.10f) * grow, 0f, (w * 0.98f) * Math.min(1f, grow), 7, 1f, 2, ink, seed + 30, 0.88f, 0.50f);
		// now and then one of its edges flashes
		float beat = age * 0.045f + Rand.f(seed, 90), part = beat - (float) Math.floor(beat);
		if (part < 0.22f) {
			int q = seed + (int) Math.floor(beat) * 7;
			float a = Rand.f(q, 91) * 6.28f;
			Flow.star(p, x + (float) Math.cos(a) * w * 0.7f, y + tall * Rand.in(q, 92, 0.45f, 1.05f), z + (float) Math.sin(a) * w * 0.7f, 0.26f * Rand.hump(part / 0.22f, 0.4f), 0f, moon ? Ink.MOON_WATER : Ink.WATER);
		}
	}

	/** The full moon's ice round a whole group: a ring of tall crystals and one huge one in the middle, as in the symbol. */
	public static void cluster(Paint p, float x, float y, float z, float radius, float tall, float age, int seed) {
		Ink ink = Ink.MOON_ICE;
		p.use(Layer.MARK, 1, ink).grain(Paint.G16).seed(seed).tone(p.light, Rand.out(age / 9f, 2f), 0f).life(1f);
		Splash.lie(p, x, y, z, 0f, 1f, 0f, radius * 1.7f, 0.025f);
		int n = Math.max(8, Math.round(radius * 5f));
		for (int i = 0; i < n; i++) {
			float a = (i + Rand.s(seed, i) * 0.3f) / n * 6.2831855f, c = (float) Math.cos(a), s = (float) Math.sin(a), h = tall * (i % 2 == 0 ? 0.85f : 0.45f) * Rand.in(seed, i + 40, 0.8f, 1.25f) * Rand.back(Rand.clamp01((age - 2f - Rand.f(seed, i + 80) * 3f) / 6f));
			if (h < 0.05f) continue;
			float r = radius * Rand.in(seed, i + 120, 0.96f, 1.14f);
			if (i % 2 == 0) Ice.clear(p, x + c * r, y - 0.1f, z + s * r, c * h * 0.34f, h, s * h * 0.34f, tall * 0.17f, 6, 1f, 1, ink, seed + i, 0.7f, 0.38f);
			else Ice.crystal(p, x + c * r, y - 0.1f, z + s * r, c * h * 0.55f, h, s * h * 0.55f, tall * 0.13f, 5, 0.5f, 1f, ink, seed + i, 0.7f, 0.32f);
		}
		float h = tall * 2.1f * Rand.back(Rand.clamp01((age - 3f) / 8f));
		if (h < 0.1f) return;
		Ice.clear(p, x, y - 0.1f, z, tall * 0.10f, h, tall * 0.05f, tall * 0.34f, 7, 1f, 1, ink, seed + 200, 0.75f, 0.40f);
		float glint = 0.75f + 0.25f * (float) Math.sin(age * 0.25f);
		Flow.star(p, x + tall * 0.08f, y + h * 0.86f, z + tall * 0.04f, 0.55f * glint * Rand.clamp01((age - 8f) / 4f), 0f, Ink.MOON_WATER);
	}

	/** Water freezing over: the snowflake opens as wide as the patch, small crystals jump up as it passes. */
	public static final class Over extends Act {
		private final Ink ink;
		private final float radius;

		public Over(boolean moon, float radius) {
			ink = Ice.ink(moon);
			this.radius = radius;
			life = 34f;
		}

		@Override
		public void tick(Stage stage) {
			if (age > 10) return;
			float r = radius * Rand.out(age / 10f, 1.8f);
			for (int i = 0; i < 7; i++) {
				int q = stage.seed();
				float a = Rand.f(q, 0) * 6.2831855f, c = (float) Math.cos(a), s = (float) Math.sin(a);
				stage.motes.add(i < 2 ? Motes.Kind.MIST : i < 5 ? Motes.Kind.FROST : Motes.Kind.SHARD, ink, x + c * r, y + 0.15, z + s * r, c * 0.07, 0.05 + 0.09 * Rand.f(q, 1), s * 0.07, i < 2 ? 0.45f : 0.08f, 14 + 8 * Rand.f(q, 2));
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float open = Rand.out(t / 10f, 1.8f), gone = Rand.smooth(20f, life, t), turn = Rand.f(seed, 0) * 6.28f;
			Ice.flake(p, ox, oy + 0.03f, oz, 0f, 1f, 0f, radius, open, 1f - gone, turn, ink);
			float ring = t / 11f;
			if (ring < 1f) {
				p.use(Layer.MARK, 3, ink).grain(Paint.G16).seed(seed).tone(0.4f + 0.6f * p.light, open, 0f).life(1f - ring * ring);
				Splash.lie(p, ox, oy, oz, 0f, 1f, 0f, radius * 1.08f, 0.06f);
			}
			// along the six arms and between them
			for (int i = 0; i < 30; i++) {
				boolean arm = i < 18;
				float a = arm ? turn + (i % 6) * 1.0472f : Rand.f(seed, i) * 6.2831855f, d = arm ? (i / 6 + 1) / 3.3f : Rand.in(seed, i + 40, 0.35f, 0.98f), since = t - 10f * (1f - (float) Math.pow(1f - Math.min(0.99f, d), 1 / 1.8));
				if (since <= 0f) continue;
				float g = Rand.back(Rand.clamp01(since / 4f)) * (1f - Rand.smooth(9f, 17f, since)), h = (arm ? 0.95f - 0.35f * d : 0.42f) * Rand.in(seed, i + 80, 0.8f, 1.2f) * g;
				if (h < 0.04f) continue;
				float c = (float) Math.cos(a), s = (float) Math.sin(a), r = d * radius;
				Ice.crystal(p, ox + c * r, oy - 0.05f, oz + s * r, c * h * 0.45f, h, s * h * 0.45f, h * 0.22f, 5, 0.6f, 1f, ink, seed + i, 0.7f, 0.30f);
			}
		}
	}

	/** The ice breaking apart round whoever stood in it: great pieces tumble away, splinters and cold fly. */
	public static final class Shatter extends Act {
		private final Ink ink, water;
		private final float size;

		public Shatter(boolean moon, float size) {
			ink = Ice.ink(moon);
			water = moon ? Ink.MOON_WATER : Ink.WATER;
			this.size = size;
			life = 20f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) Ice.burst(stage, x, y, z, 0f, 0.15f, 0f, size * 0.8f, 0.20f, (int) (14 + 12 * size), ink);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (t < 4f) Flow.star(p, ox, oy, oz, size * 0.8f * Rand.hump(t / 4f + 0.05f, 0.3f), 0.785f, water);
			int n = 11;
			for (int i = 0; i < n; i++) {
				float a = (i + Rand.f(seed, i)) / n * 6.2831855f, v = size * Rand.in(seed, i + 20, 0.07f, 0.14f), c = (float) Math.cos(a), s = (float) Math.sin(a), slow = 12f * (1f - (float) Math.exp(-t / 12f));
				float px = ox + c * (size * 0.22f + v * slow), pz = oz + s * (size * 0.22f + v * slow), py = oy + size * Rand.in(seed, i + 40, -0.35f, 0.40f) + Rand.in(seed, i + 60, 0.05f, 0.16f) * t - 0.016f * t * t;
				float tumble = a + t * Rand.s(seed, i + 80) * 0.45f, l = size * Rand.in(seed, i + 100, 0.26f, 0.50f) * (1f - Rand.smooth(12f, life, t));
				if (l < 0.04f) continue;
				float ux = (float) Math.cos(tumble) * c, uy = (float) Math.sin(tumble), uz = (float) Math.cos(tumble) * s;
				if (i % 3 == 0) Ice.clear(p, px - ux * l * 0.5f, py - uy * l * 0.5f, pz - uz * l * 0.5f, ux * l, uy * l, uz * l, l * 0.34f, 5, 1f, 0, ink, seed + i, 0.55f, 0.42f);
				else Ice.crystal(p, px - ux * l * 0.5f, py - uy * l * 0.5f, pz - uz * l * 0.5f, ux * l, uy * l, uz * l, l * 0.24f, 5, 0f, 1f, ink, seed + i, 0.35f, 0.40f);
			}
		}
	}

	/** The ice letting go by itself: it runs down in drops, a puddle and a last breath of cold. */
	public static final class Melt extends Act {
		private final Ink ink, water;
		private final float size;
		private float drop = Float.NaN;

		public Melt(boolean moon, float size) {
			ink = Ice.ink(moon);
			water = moon ? Ink.MOON_WATER : Ink.WATER;
			this.size = size;
			life = 26f;
		}

		@Override
		public void tick(Stage stage) {
			if (Float.isNaN(drop)) {
				double f = stage.ground.floor(x, y, z);
				drop = Double.isNaN(f) ? size * 0.5f : (float) (y - f);
			}
			if (age > 7) return;
			for (int i = 0; i < 5; i++) {
				int q = stage.seed();
				float a = Rand.f(q, 0) * 6.2831855f, r = size * 0.32f, h = Rand.s(q, 1) * size * 0.45f;
				stage.motes.add(i == 4 ? Motes.Kind.MIST : Motes.Kind.DROP, i == 4 ? ink : water, x + Math.cos(a) * r, y + h, z + Math.sin(a) * r, Math.cos(a) * 0.03, -0.02, Math.sin(a) * 0.03, i == 4 ? 0.28f : 0.045f + 0.03f * Rand.f(q, 2), 16);
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (Float.isNaN(drop)) return;
			Flow.puddle(p, ox, oy - drop + 0.03f, oz, 0f, 1f, 0f, size * (0.5f + 0.5f * Rand.out(t / 10f, 2f)), 1f - Rand.smooth(12f, life, t), water, seed);
			// the last stumps of the crystals sinking
			float left = 1f - Rand.smooth(0f, 9f, t);
			if (left < 0.05f) return;
			for (int i = 0; i < 7; i++) {
				float a = i / 7f * 6.2831855f + Rand.f(seed, i), r = size * 0.34f, h = size * 0.30f * left * Rand.in(seed, i + 20, 0.7f, 1.2f);
				Ice.crystal(p, ox + (float) Math.cos(a) * r, oy - drop - 0.05f, oz + (float) Math.sin(a) * r, 0.1f * h, h, 0f, size * 0.09f, 5, 0.3f, 1f, ink, seed + i, 0.8f, 0.4f);
			}
		}
	}
}
