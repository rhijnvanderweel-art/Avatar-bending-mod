package com.avatarbending.client.look;

/**
 * A standing cloud of dust (decision 139): great drawn puffs heaped over each other round a cylinder and over its top,
 * always welling up and rolling over, paler towards the top. From outside it is solid: nobody looks into it. Its own
 * bender sees the same puffs as thin mist. Dust Veil raises one in the ground's colour, Stomp Burst a white one.
 */
public final class Haze {
	private static final int MOST = 420;

	private Haze() {
	}

	/**
	 * The cloud standing on {@code (x, y, z)}: {@code r} blocks in radius and {@code h} high, {@code t} ticks old,
	 * {@code full} 0 to 1 how thick it is, {@code apart} 0 to 1 how far it has been pulled apart; in the tones of
	 * {@code ink} tinted {@code rgb}. {@code through} draws it for the one who can look through it.
	 */
	public static void draw(Paint p, float x, float y, float z, float r, float h, float t, float full, float apart, Ink ink, int rgb, boolean through, int seed) {
		if (full <= 0.02f) return;
		float half = 0.80f + 0.055f * r, gap = through ? half * 2.1f : half * 0.92f;
		int rows = Math.max(2, Math.round(h * 0.86f / gap)), n = 0;
		// the wall: rows of puffs, each row set between the ones of the row under it
		for (int row = 0; row < rows; row++) {
			float k = (row + 0.35f) / rows, out = r * (0.94f - 0.17f * k * k);
			int cols = Math.max(5, (int) Math.ceil(6.2832f * out / gap));
			for (int c = 0; c < cols && n < MOST; c++, n++) {
				float g = Rand.f(seed + n, 1), a = (c + 0.5f * (row & 1) + 0.30f * Rand.s(seed + n, 2)) / cols * 6.2832f + t * 0.003f;
				puff(p, x, y, z, a, out * (0.96f + 0.08f * g), h * (0.05f + 0.86f * k) + 0.12f * h / rows * Rand.s(seed + n, 3), r, h, half, t, full, apart, ink, rgb, through, seed + n * 7);
			}
		}
		if (!through) {
			// behind it a second wall of bigger ones, so no gap lets anyone look in
			float big = half * 1.5f, wide = big * 1.05f, in = Math.max(0f, r - half * 1.35f);
			int tiers = Math.max(1, Math.round(h * 0.8f / wide)), cols = Math.max(3, (int) Math.ceil(6.2832f * in / wide));
			for (int row = 0; row < tiers; row++) {
				for (int c = 0; c < cols && n < MOST; c++, n++) {
					puff(p, x, y, z, (c + 0.5f * (row & 1)) / cols * 6.2832f + t * 0.002f, in, h * (0.10f + 0.72f * row / tiers), r, h, big, t, full, apart, ink, rgb, false, seed + n * 7);
				}
			}
		}
		// the lid
		int lid = Math.round(3.1416f * r * r * 0.72f / (gap * gap));
		for (int i = 0; i < lid && n < MOST; i++, n++) {
			float q = (float) Math.sqrt((i + 0.5f) / lid);
			puff(p, x, y, z, i * 2.39996f + t * 0.003f, r * 0.80f * q, h * (0.94f - 0.10f * q * q) + 0.10f * h * Rand.s(seed + n, 3), r, h, half, t, full, apart, ink, rgb, through, seed + n * 7);
		}
	}

	/** One puff that swells, rolls up a little and goes, over and over, at {@code a} round the cloud, {@code out} from its middle and {@code up} high. */
	private static void puff(Paint p, float x, float y, float z, float a, float out, float up, float r, float h, float half, float t, float full, float apart, Ink ink, int rgb, boolean through,
			int seed) {
		float g = Rand.f(seed, 4), g2 = Rand.f(seed, 5), turn = t * (0.0065f + 0.0045f * g2) + g, u = turn - (float) Math.floor(turn);
		int round = (int) Math.floor(turn);
		out *= 1f + 0.75f * apart;
		up += 0.30f * u - 0.10f + apart * (0.6f + g) * 1.2f;
		float w = half * (0.95f + 0.40f * g2) * Rand.smooth(0f, 0.16f, u) * (0.45f + 0.55f * full) * (1f + 0.25f * apart), left = Math.min(1f, (1f - u) * 6f) * Math.min(1f, full * 1.4f);
		if (w < 0.05f || left < 0.05f) return;
		float px = x + (float) Math.cos(a) * out, py = y + up, pz = z + (float) Math.sin(a) * out;
		float dx = px - p.cam.x, dy = py - p.cam.y, dz = pz - p.cam.z, far = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		// none right before the eye
		left *= Rand.smooth(w * 0.7f, w * 1.6f + 0.6f, far);
		if (left < 0.05f) return;
		if (through) {
			p.use(Layer.WIND, 3, Ink.AIR).grain(Paint.G12).seed(seed + round).tone(p.light, 0.4f, 0.5f).sheer(2).life(left * 0.8f);
		} else {
			float k = p.light * (0.84f + 0.18f * Rand.clamp01(up / h));
			p.use(Layer.DUST, ink == Ink.DUST ? 1 : 0, ink).grain(Paint.G12).seed(seed + round).life(left)
					.tone(Math.min(1f, (rgb >> 16 & 255) / 255f * k), Math.min(1f, (rgb >> 8 & 255) / 255f * k), Math.min(1f, (rgb & 255) / 255f * k));
		}
		p.face(px, py, pz, w, w, 0f);
	}
}
