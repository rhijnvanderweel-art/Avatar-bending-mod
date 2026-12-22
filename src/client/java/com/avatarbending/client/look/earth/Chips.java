package com.avatarbending.client.look.earth;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Stone struck on a body (decision 139): a golden glint, chips flying off and cream dashes bursting out all round, where a
 * stone fist lands or a stone suit takes a blow. {@link Shed} is all of it coming off at once.
 */
public final class Chips extends Act {
	private final Soil soil;
	private final float size, dx, dy, dz;

	/** {@code (dx, dy, dz)} is the way the blow went (nothing: all round), {@code size} 1 for a fist's. */
	public Chips(Soil soil, float size, float dx, float dy, float dz) {
		this.soil = soil;
		this.size = size;
		float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), k = l < 1e-3f ? 0f : 1f / l;
		this.dx = dx * k;
		this.dy = dy * k;
		this.dz = dz * k;
		life = 8f;
	}

	@Override
	public void tick(Stage s) {
		if (age != 1) return;
		int n = 5 + Math.round(4f * size);
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			float a = Rand.f(q, 0) * Grit.TAU, v = Rand.in(q, 1, 0.06f, 0.17f) * (0.7f + 0.3f * size);
			s.rubble.add(Rand.f(q, 2) < 0.6f ? soil.rock() : soil.body(), x, y, z, dx * 0.10 + Math.cos(a) * v, dy * 0.06 + 0.10 + 0.14 * Rand.f(q, 3), dz * 0.10 + Math.sin(a) * v, Rand.in(q, 4, 0.03f, 0.075f) * (0.6f + 0.4f * size), 24);
		}
		Grit.dust(s, x, y - 0.1, z, soil.dust(), 3 + Math.round(2f * size), 0.15f * size, 0.07f, 0.02f, 0.17f * size + 0.05f, 13);
	}

	@Override
	public void draw(Paint p, float ox, float oy, float oz, float t) {
		if (t < 6f) Grit.star(p, ox, oy, oz, Rand.hump(t / 6f + 0.10f, 0.30f) * 0.62f * size);
		for (int k = 0; k < 9; k++) {
			// all round, evenly but never in line
			float a = k * 2.399963f + Rand.f(seed, 1) * Grit.TAU, up = 1f - (k + 0.5f) / 4.5f, r = (float) Math.sqrt(Math.max(0f, 1f - up * up)), c = (float) Math.cos(a) * r, s = (float) Math.sin(a) * r;
			float l = size * Rand.in(seed, k + 40, 0.65f, 1.1f), head = l * Rand.out((t + 0.9f) / 4.5f, 2.4f), tail = 0.18f * size + l * Rand.out((t - 1.5f) / 5f, 1.8f);
			if (head - tail > 0.04f) Grit.dash(p, ox + c * head, oy + up * head, oz + s * head, c, up, s, 0.055f * size + 0.01f, head - tail, 1f - Rand.smooth(5f, 8f, t), seed + k);
		}
	}

	/** Stones coming off a body: a column of them round it falls, faster the harder it was broken. */
	public static final class Shed extends Act {
		private final Soil soil;
		private final float r, h, force;
		private final int n;

		/** {@code r} round and {@code h} high is the body they lie on, {@code n} how many, {@code force} 0 they just fall .. 1 burst. */
		public Shed(Soil soil, float r, float h, int n, float force) {
			this.soil = soil;
			this.r = r;
			this.h = h;
			this.n = n;
			this.force = force;
			life = 8f;
		}

		@Override
		public void tick(Stage s) {
			if (age != 1) return;
			for (int i = 0; i < n; i++) {
				int q = s.seed();
				float a = i * 2.4f + Rand.f(q, 0), c = (float) Math.cos(a), k = (float) Math.sin(a), v = Rand.in(q, 1, 0.02f, 0.06f) + 0.13f * force * Rand.f(q, 2), w = Rand.in(q, 3, 0.35f, 0.75f) * Math.min(r * 0.55f, 0.16f);
				s.rubble.add(Rand.f(q, 4) < 0.7f ? soil.rock() : soil.body(), x + c * r, y + h * (i + 0.5f) / n, z + k * r, c * v, 0.02 + 0.16 * force * Rand.f(q, 5), k * v, w * 1.25f, w * Rand.in(q, 6, 0.9f, 1.5f), w * 0.6f,
						30 + 14 * Rand.f(q, 7));
			}
			Grit.dust(s, x, y + 0.1, z, soil.dust(), 3 + n / 5, r, 0.06f + 0.06f * force, 0.02f, 0.14f + 0.35f * r, 16);
			if (force > 0.7f) Grit.dust(s, x, y + h * 0.5, z, soil.dust(), 3 + n / 5, r, 0.09f, 0.03f, 0.12f + 0.3f * r, 16);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (force > 0.7f && t < 5f) Grit.star(p, ox, oy + h * 0.6f, oz, Rand.hump(t / 5f + 0.08f, 0.30f) * 1.2f);
		}
	}
}
