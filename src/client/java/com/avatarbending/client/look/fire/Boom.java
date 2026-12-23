package com.avatarbending.client.look.fire;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Fire striking home (decision 139): a gold star of light, a ball of flame that swells, boils and burns out into holes,
 * sharp tongues thrown out all round it, a ring racing over what it struck, embers, and dark smoke rolling up at the end.
 * From a fireball's hit ({@code size} about 1) to a Fire Slam's explosion (about 4).
 */
public final class Boom extends Act {
	private final Ink ink;
	private final float size;
	/** Away from what was struck. */
	private final float nx, ny, nz;
	private final boolean surface;

	public Boom(Ink ink, float size, float nx, float ny, float nz, boolean surface) {
		this.ink = ink;
		this.size = size;
		float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		this.nx = l < 1e-4f ? 0f : nx / l;
		this.ny = l < 1e-4f ? 1f : ny / l;
		this.nz = l < 1e-4f ? 0f : nz / l;
		this.surface = surface;
		life = 13f + 4f * size;
	}

	@Override
	public void tick(Stage stage) {
		Motes m = stage.motes;
		if (age == 1) {
			int n = (int) (9 + 11 * size);
			for (int i = 0; i < n; i++) {
				float a = Rand.f(seed, i) * 6.2831855f, h = Rand.s(seed, i + 100), w = (float) Math.sqrt(1f - h * h), v = (0.14f + 0.24f * Rand.f(seed, i + 200)) * (0.7f + 0.3f * size);
				m.add(Motes.Kind.EMBER, ink, x, y, z, Math.cos(a) * w * v + nx * 0.1, h * v + ny * 0.1 + 0.06, Math.sin(a) * w * v + nz * 0.1,
						0.045f + 0.05f * Rand.f(seed, i + 300), 14 + 18 * Rand.f(seed, i + 400));
			}
		}
		int from = (int) (life * 0.28f), to = (int) (life * 0.62f);
		if (age >= from && age < to && size > 0.5f) {
			int n = size > 2f ? 2 : 1;
			for (int i = 0; i < n; i++) {
				int k = age * 7 + i;
				m.add(Motes.Kind.SMOKE, Ink.SMOKE, x + Rand.s(seed, k) * 0.55 * size + nx * 0.3 * size, y + ny * 0.35 * size + Rand.f(seed, k + 1) * 0.45 * size, z + Rand.s(seed, k + 2) * 0.55 * size + nz * 0.3 * size,
						Rand.s(seed, k + 3) * 0.03, 0.06 + 0.04 * Rand.f(seed, k + 4), Rand.s(seed, k + 5) * 0.03, 0.36f * size * Rand.in(seed, k + 6, 0.7f, 1.15f), 18 + 14 * Rand.f(seed, k + 7));
			}
		}
	}

	@Override
	public void draw(Paint p, float ox, float oy, float oz, float t) {
		float k = t / life;
		float cx = ox + nx * size * 0.25f, cy = oy + ny * size * 0.25f, cz = oz + nz * size * 0.25f;
		// whoever set it off stands right beside it: for them it stays small enough to see past
		float s = p.room(cx, cy, cz, size);
		// the flash
		if (t < 3.5f) {
			float f = Rand.hump(t / 3.6f + 0.05f, 0.35f);
			Flames.star(p, cx, cy, cz, s * 1.8f * f, 1f, ink);
		}
		Flames.light(p, cx, cy, cz, s * (2.2f + 1.4f * Rand.out(k * 2f, 2f)), 1f - Rand.smooth(0.15f, 0.75f, k), ink);
		// the ball and the smaller ones breaking out of it
		float grow = Rand.out(t / (life * 0.5f), 3f), left = 1f - Rand.smooth(0.30f, 0.92f, k), heat = 0.42f - 0.75f * Rand.smooth(0.05f, 0.65f, k);
		if (left > 0.02f) Flames.ball(p, cx, cy + s * 0.25f * k, cz, s * (0.28f + 0.62f * grow), heat, left, ink, seed);
		int puffs = s > 1.6f ? 5 : 3;
		for (int i = 0; i < puffs; i++) {
			float a = (i + Rand.f(seed, i + 30) * 0.7f) * 6.2831855f / puffs, late = 0.03f + 0.07f * Rand.f(seed, i + 40);
			float kk = (k - late) / (1f - late);
			if (kk <= 0f) continue;
			float out = s * (0.35f + 0.5f * Rand.out(kk * 1.8f, 2.4f));
			float px = (float) Math.cos(a) * out, pz = (float) Math.sin(a) * out, py = s * (Rand.in(seed, i + 50, -0.1f, 0.6f) + 0.45f * kk);
			float lf = 1f - Rand.smooth(0.25f, 0.85f, kk);
			if (lf > 0.02f) Flames.ball(p, cx + px, cy + py, cz + pz, s * Rand.in(seed, i + 60, 0.30f, 0.46f) * (0.4f + 0.75f * Rand.out(kk * 2f, 2f)), heat, lf, ink, seed + i * 17 + 3);
		}
		// tongues thrown out
		int n = s > 1.6f ? 12 : 8;
		float burst = Rand.out(t / (life * 0.42f), 2.6f), gone = Rand.smooth(0.22f, 0.66f, k);
		if (gone < 1f) {
			for (int i = 0; i < n; i++) {
				float a = (i + Rand.s(seed, i + 70) * 0.35f) * 6.2831855f / n, h = Rand.in(seed, i + 80, -0.25f, 0.85f), w = (float) Math.sqrt(1f - h * h);
				float dx = (float) Math.cos(a) * w + nx * 0.5f, dy = h + ny * 0.5f, dz = (float) Math.sin(a) * w + nz * 0.5f;
				float len = s * Rand.in(seed, i + 90, 0.75f, 1.25f) * (0.35f + 0.65f * burst) * (1f - 0.45f * gone), root = s * (0.3f + 0.35f * burst + 0.45f * gone);
				float turn = (Rand.f(seed, i + 95) < 0.5f ? -0.55f : 0.55f) * len;
				Flames.curl(p, cx + dx * root, cy + dy * root, cz + dz * root, dx * len, dy * len, dz * len, -dz * turn, len * 0.18f, dx * turn, s * Rand.in(seed, i + 96, 0.20f, 0.30f) * (1f - gone * 0.6f),
						1f - gone * 0.75f, 0.25f - 0.5f * gone, ink, seed + i * 13);
			}
		}
		// the ring along the surface it struck
		if (surface && k < 0.6f) {
			float w = size * 2.6f;
			p.use(Layer.MARK, 3, ink).grain(size > 2f ? Paint.G8 : Paint.G16).seed(seed).tone(1f, Rand.out(k / 0.6f, 2f), 1f).life(1f - Rand.smooth(0.3f, 0.6f, k));
			onSurface(p, ox, oy, oz, w);
		}
	}

	/** A square lying on what was struck. */
	private void onSurface(Paint p, float x, float y, float z, float w) {
		float ax = Math.abs(ny) > 0.7f ? 1f : -nz, az = Math.abs(ny) > 0.7f ? 0f : nx, l = (float) Math.sqrt(ax * ax + az * az);
		ax /= l;
		az /= l;
		float bx = ny * az, by = nz * ax - nx * az, bz = -ny * ax;
		p.card(x + nx * 0.04f, y + ny * 0.04f, z + nz * 0.04f, ax * w, 0f, az * w, bx * w, by * w, bz * w);
	}
}
