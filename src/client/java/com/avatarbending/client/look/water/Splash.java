package com.avatarbending.client.look.water;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Water striking something (decision 139): a glint, two crowns of water thrown open one inside the other, their fingers
 * breaking into drops, clots of foam, and a ring running over the ground. {@code size} is about the radius it reaches.
 */
public final class Splash extends Act {
	private final Ink ink;
	private final float size, nx, ny, nz;
	private final boolean ground, glint;

	public Splash(Ink ink, float size, float nx, float ny, float nz, boolean ground, boolean glint) {
		this.ink = ink;
		this.size = size;
		float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		this.nx = l < 1e-4f ? 0f : nx / l;
		this.ny = l < 1e-4f ? 1f : ny / l;
		this.nz = l < 1e-4f ? 0f : nz / l;
		this.ground = ground;
		this.glint = glint;
		life = 11f + 2.5f * Math.min(4f, size);
	}

	@Override
	public void tick(Stage stage) {
		if (age != 1) return;
		int drops = (int) (8 + 12 * size), clots = (int) (4 + 7 * size);
		throwAround(stage.motes, Motes.Kind.DROP, drops, 0.16f + 0.10f * size, 0.030f + 0.014f * Math.min(3f, size), 16f, 0);
		throwAround(stage.motes, Motes.Kind.FOAM, clots, 0.10f + 0.07f * size, 0.055f + 0.03f * Math.min(3f, size), 11f, 500);
	}

	private void throwAround(Motes m, Motes.Kind kind, int n, float speed, float big, float lives, int k) {
		for (int i = 0; i < n; i++) {
			float a = Rand.f(seed, k + i) * 6.2831855f, out = Rand.in(seed, k + i + 100, 0.35f, 1f) * speed, up = Rand.in(seed, k + i + 200, 0.5f, 1.35f) * speed;
			float c = (float) Math.cos(a), s = (float) Math.sin(a);
			// round the way it was thrown
			float ax = Math.abs(ny) > 0.9f ? 1f : -nz, az = Math.abs(ny) > 0.9f ? 0f : nx, l = 1f / (float) Math.sqrt(ax * ax + az * az);
			ax *= l;
			az *= l;
			float bx = ny * az, by = nz * ax - nx * az, bz = -ny * ax, r = size * 0.3f;
			float dx = ax * c + bx * s, dy = by * s, dz = az * c + bz * s;
			m.add(kind, ink, x + dx * r, y + dy * r + ny * 0.1, z + dz * r, dx * out + nx * up, dy * out + ny * up + 0.03, dz * out + nz * up, big * Rand.in(seed, k + i + 300, 0.7f, 1.4f),
					lives * Rand.in(seed, k + i + 400, 0.7f, 1.3f));
		}
	}

	@Override
	public void draw(Paint p, float ox, float oy, float oz, float t) {
		// (whoever it breaks right in front of still sees something)
		float k = t / life, s = p.room(ox + nx * size * 0.3f, oy + ny * size * 0.3f, oz + nz * size * 0.3f, size);
		if (glint && t < 4f) Flow.star(p, ox + nx * 0.1f, oy + ny * 0.1f, oz + nz * 0.1f, s * 1.1f * Rand.hump(t / 4f + 0.04f, 0.3f), 0f, ink);
		// the outer crown rises, opens and falls; the inner one follows, taller and thinner
		float up = Rand.hump(Math.min(0.999f, 0.10f + k * 0.98f), 0.42f), open = Rand.out(k * 1.3f, 2.2f), gone = Rand.smooth(0.42f, 0.98f, k);
		Flow.crown(p, ox, oy, oz, nx, ny, nz, s * (0.22f + 0.45f * open), s * 0.95f * up, s * (0.16f + 0.40f * open), 1f - gone, ink, seed);
		float k2 = (t - 1.5f) / (life - 1.5f);
		if (k2 > 0f) {
			float up2 = Rand.hump(Math.min(0.999f, 0.08f + k2 * 0.98f), 0.36f);
			Flow.crown(p, ox, oy, oz, nx, ny, nz, s * (0.10f + 0.20f * k2), s * 1.35f * up2, s * (0.05f + 0.16f * k2), 1f - Rand.smooth(0.36f, 0.9f, k2), ink, seed + 7);
		}
		if (ground) Flow.puddle(p, ox + nx * 0.02f, oy + ny * 0.02f, oz + nz * 0.02f, nx, ny, nz, size * (0.5f + 0.6f * open), 1f - Rand.smooth(0.6f, 1f, k), ink, seed);
		if (ground && k < 0.85f) {
			float w = size * 2.3f;
			p.use(Layer.MARK, 3, ink).grain(size > 1.6f ? Paint.G12 : Paint.G16).seed(seed).tone(0.3f + 0.7f * p.light, Rand.out(k / 0.85f, 2f), 0f).life(1f - Rand.smooth(0.4f, 0.85f, k));
			lie(p, ox, oy, oz, nx, ny, nz, w, 0.03f);
		}
	}

	/** A square lying on what was struck, {@code off} above it. */
	static void lie(Paint p, float x, float y, float z, float nx, float ny, float nz, float w, float off) {
		float ax = Math.abs(ny) > 0.7f ? 1f : -nz, az = Math.abs(ny) > 0.7f ? 0f : nx, l = (float) Math.sqrt(ax * ax + az * az);
		ax /= l;
		az /= l;
		float bx = ny * az, by = nz * ax - nx * az, bz = -ny * ax;
		p.card(x + nx * off, y + ny * off, z + nz * off, ax * w, 0f, az * w, bx * w, by * w, bz * w);
	}
}
