package com.avatarbending.client.look;

/**
 * A standing cloud of dust (decision 139), heaped up like a thunderhead: a wall that bulges out in great heads, more heads
 * piled on its shoulders and one on top, all of it drawn puffs that well up, roll over and go. The heads catch the light
 * and the clefts between them lie in shade. From outside it is solid: nobody looks into it. Its own bender sees the same
 * puffs as thin mist. Dust Veil raises one in the ground's colour, Stomp Burst a white one.
 */
public final class Haze {
	private static final float TAU = 6.2831855f;
	/** The cloud's own height at its rim, a share of its height in the middle. */
	private static final float RIM = 0.54f;
	/** How far the puffs of the walls lie apart on their spiral: the golden angle, so they never line up. */
	private static final float GOLDEN = 2.3999632f;
	/** Heads round its foot, on its shoulders, and the one on top. */
	private static final int LOW = 9, HIGH = 6, HEADS = LOW + HIGH + 1;
	private static final float[] HX = new float[HEADS], HY = new float[HEADS], HZ = new float[HEADS], HR = new float[HEADS];
	private static final float[] AT = new float[7];

	private Haze() {
	}

	/**
	 * The cloud standing on {@code (x, y, z)}: {@code r} blocks in radius and {@code h} high, {@code t} ticks old,
	 * {@code full} 0 to 1 how thick it is, {@code apart} 0 to 1 how far it has been pulled apart; in the tones of
	 * {@code ink} tinted {@code rgb}. {@code through} draws it for the one who can look through it.
	 */
	public static void draw(Paint p, float x, float y, float z, float r, float h, float t, float full, float apart, Ink ink, int rgb, boolean through, int seed) {
		if (full <= 0.02f) return;
		heads(r, h, t, seed);
		float half = 0.52f + 0.092f * r, area = TAU * r * h * RIM + 1.25f * TAU * 0.5f * r * r;
		int n = Math.max(40, Math.min(through ? 90 : 430, Math.round(area * (through ? 0.28f : 1.22f) / (half * half))));
		if (!through) {
			// behind the ones that are seen a layer of bigger ones, so no gap lets anyone look in
			int m = Math.max(24, n / 4);
			for (int i = 0; i < m; i++) {
				place(i, m, r * 0.76f, h * 0.78f, t, seed + 5);
				puff(p, x, y, z, r, h, half * 1.6f, t, full, apart, ink, rgb, false, true, 0.92f, seed + 3000 + i * 7);
			}
			// and a row lying close together along its foot
			int foot = Math.max(12, Math.round(TAU * r / (half * 0.80f)));
			for (int i = 0; i < foot; i++) {
				spot((i + 0.4f * Rand.s(seed + i, 6)) / foot * TAU + t * 0.0022f, 1f, half * (0.45f + 0.35f * Rand.f(seed + i, 7)), 1f, 0.2f, r, h);
				puff(p, x, y, z, r, h, half * 0.95f, t, full, apart, ink, rgb, false, false, 0.96f, seed + 6000 + i * 7);
				if ((i & 1) != 0) continue;
				spot((i + 0.5f) / foot * TAU + t * 0.0022f, 0.82f, half * 0.95f, 1f, 0.2f, r, h);
				puff(p, x, y, z, r, h, half * 1.5f, t, full, apart, ink, rgb, false, true, 0.90f, seed + 9000 + i * 7);
			}
		}
		for (int i = 0; i < n; i++) {
			place(i, n, r, h, t, seed);
			puff(p, x, y, z, r, h, half, t, full, apart, ink, rgb, through, false, 1f, seed + i * 7);
		}
	}

	/** Where its heads bulge out this moment: they drift round slowly and swell in turn. */
	private static void heads(float r, float h, float t, int seed) {
		for (int j = 0; j < HEADS; j++) {
			float g = Rand.f(seed + j, 21), a, out, up, big;
			if (j < LOW) {
				a = (j + 0.6f * Rand.s(seed + j, 22)) / LOW * TAU;
				out = 0.96f;
				up = h * (0.10f + 0.24f * g);
				big = 0.36f + 0.10f * g;
			} else if (j < LOW + HIGH) {
				a = (j + 0.5f + 0.5f * Rand.s(seed + j, 22)) / HIGH * TAU;
				out = 0.60f + 0.08f * g;
				up = h * (0.62f + 0.16f * g);
				big = 0.40f + 0.10f * g;
			} else {
				a = g * TAU;
				out = 0.10f;
				up = h * 0.92f;
				big = 0.44f;
			}
			a += t * 0.0022f;
			HX[j] = (float) Math.cos(a) * out * r;
			HY[j] = up;
			HZ[j] = (float) Math.sin(a) * out * r;
			HR[j] = r * big * (1f + 0.07f * (float) Math.sin(t * 0.045f + j * 1.7f));
		}
	}

	/** The place of puff {@code i} of {@code n}, all over the heap from its top down to its foot: x, y, z, the way out of the heap there, and how far out on a head it lies (0 to 1). */
	private static void place(int i, int n, float r, float h, float t, int seed) {
		float s = (i + 0.5f) / n, wall = TAU * r * h * RIM, roof = 1.25f * TAU * 0.5f * r * r, dome = roof / (roof + wall), a = i * GOLDEN + t * 0.0022f + 0.2f * Rand.s(seed + i, 2);
		float q, up, nx, ny;
		if (s < dome) {
			q = (float) Math.sqrt(s / dome);
			up = h * (1f - (1f - RIM) * (float) Math.pow(q, 2.4));
			ny = 1f - 0.75f * q * q;
			nx = 0.15f + 0.85f * q;
		} else {
			q = 1f;
			up = h * RIM * (1f - (s - dome) / (1f - dome));
			ny = 0.20f;
			nx = 1f;
		}
		spot(a, q, up * 0.94f, nx, ny, r, h);
	}

	/** The same for one place: {@code a} round the heap, {@code q} from its middle (0 to 1), {@code up} high, the way out of it there {@code (nx, ny)}. */
	private static void spot(float a, float q, float up, float nx, float ny, float r, float h) {
		float c = (float) Math.cos(a), k = (float) Math.sin(a), px = c * q * r * 0.90f, py = up, pz = k * q * r * 0.90f, best = 0f;
		// pushed out on to the head it lies nearest to
		for (int j = 0; j < HEADS; j++) {
			float dx = px - HX[j], dy = (py - HY[j]) * 1.1f, dz = pz - HZ[j], d = 1f - (dx * dx + dy * dy + dz * dz) / (HR[j] * HR[j]);
			if (d > best) best = d;
		}
		best = (float) Math.sqrt(best);
		float l = 1f / (float) Math.sqrt(nx * nx + ny * ny), push = (0.24f * best - 0.08f) * r;
		AT[0] = px + c * nx * l * push;
		AT[1] = Math.max(0.035f * r + 0.2f, py + ny * l * push * 0.8f);
		AT[2] = pz + k * nx * l * push;
		AT[3] = c * nx * l;
		AT[4] = ny * l;
		AT[5] = k * nx * l;
		AT[6] = best;
	}

	/** One puff that swells, rolls up a little and goes, over and over; a {@code steady} one only sways, so it never leaves a gap. */
	private static void puff(Paint p, float x, float y, float z, float r, float h, float half, float t, float full, float apart, Ink ink, int rgb, boolean through, boolean steady, float dim, int seed) {
		float g = Rand.f(seed, 4), g2 = Rand.f(seed, 5), turn = t * (0.0065f + 0.0045f * g2) + g, u = steady ? 0.5f + 0.2f * (float) Math.sin(t * 0.05f + g * TAU) : turn - (float) Math.floor(turn);
		int round = steady ? 0 : (int) Math.floor(turn);
		float w = half * (0.80f + 0.55f * g2) * Rand.smooth(0f, 0.16f, u) * (0.45f + 0.55f * full) * (1f + 0.25f * apart), left = Math.min(1f, (1f - u) * 6f) * Math.min(1f, full * 1.4f);
		if (w < 0.05f || left < 0.05f) return;
		float out = 1f + 0.75f * apart, px = x + AT[0] * out, py = y + AT[1] + 0.30f * u - 0.10f + apart * (0.6f + g) * 1.2f, pz = z + AT[2] * out;
		float dx = px - p.cam.x, dy = py - p.cam.y, dz = pz - p.cam.z, far = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		// none right before the eye
		left *= Rand.smooth(w * 0.7f, w * 1.6f + 0.6f, far);
		if (left < 0.05f) return;
		if (through) {
			p.use(Layer.WIND, 3, Ink.AIR).grain(Paint.G12).seed(seed + round).tone(p.light, 0.4f, 0.5f).sheer(2).life(left * 0.8f);
		} else {
			// light on the heads and from above, shade in the clefts and at its foot
			float k = p.light * dim * (0.60f + 0.27f * AT[6] + 0.10f * Rand.clamp01(AT[1] / h) + 0.12f * (0.55f * AT[3] + 0.75f * AT[4] - 0.35f * AT[5]));
			p.use(Layer.DUST, ink == Ink.HAZE ? 1 : 0, ink).grain(half > 1.4f ? Paint.G8 : Paint.G12).seed(seed + round).life(left)
					.tone(Math.min(1f, (rgb >> 16 & 255) / 255f * k), Math.min(1f, (rgb >> 8 & 255) / 255f * k), Math.min(1f, (rgb & 255) / 255f * k));
		}
		p.face(px, py, pz, w, w, 0f);
	}
}
