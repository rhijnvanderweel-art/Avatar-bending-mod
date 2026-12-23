package com.avatarbending.client.look.fire;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;

/**
 * A crown of fire bursting out of the ground round a heavy blow (Fire Slam, Fire Jet's crash; decision 139), as on Fire
 * Slam's symbol: rings of tall tongues that shoot up one after the other from the middle outwards, lean out, and sink.
 */
public final class Crown extends Act {
	private final Ink ink;
	private final float size;

	public Crown(Ink ink, float size) {
		this.ink = ink;
		this.size = size;
		life = 24f;
	}

	@Override
	public void draw(Paint p, float ox, float oy, float oz, float t) {
		int rings = 3;
		for (int q = 0; q < rings; q++) {
			float r = size * (0.30f + 0.36f * q), begin = q * 2.6f, last = 12f - q * 1.2f, k = (t - begin) / last;
			if (k <= 0f || k >= 1f) continue;
			int n = 7 + q * 5;
			float up = Rand.back(Math.min(1f, k * 3f)) * (1f - Rand.smooth(0.5f, 1f, k) * 0.7f);
			for (int i = 0; i < n; i++) {
				float a = (i + 0.5f * q + Rand.s(seed, i + q * 40) * 0.3f) * 6.2831855f / n, c = (float) Math.cos(a), s = (float) Math.sin(a);
				// those before one's own feet stay low
				float near = ground(p, ox + c * r, oz + s * r);
				if (near < 0.05f) continue;
				float h = size * Rand.in(seed, i + q * 40 + 100, 0.55f, 0.95f) * (1.05f - 0.22f * q) * up * near, w = size * 0.13f * (1f - 0.35f * k) * (0.4f + 0.6f * near);
				float lean = 0.18f + 0.22f * q, turn = Rand.s(seed, i + q * 40 + 200) * 0.25f;
				Flames.curl(p, ox + c * r, oy - 0.05f, oz + s * r, c * h * lean, h * 0.8f, s * h * lean, (c * 0.30f - s * turn) * h, h * 0.2f, (s * 0.30f + c * turn) * h, w, 1f - Rand.smooth(0.45f, 1f, k) * 0.95f, 0.22f - 0.5f * k, ink,
						seed + i + q * 50);
			}
		}
	}

	/** 0 .. 1: how far from the eye this place on the ground is. */
	private static float ground(Paint p, float x, float z) {
		float dx = x - p.cam.x, dz = z - p.cam.z;
		return Rand.smooth(1.2f, 4.2f, (float) Math.sqrt(dx * dx + dz * dz));
	}
}
