package com.avatarbending.client.look.fire;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Frame;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Flame Guard (decision 139): a wheel of fire between the bender and the blow. Three great crescents chase one another
 * round it with long tongues whipping off its rim, three small ones run the other way inside, and a gold star burns in
 * the middle, as on its symbol.
 */
public final class Guard {
	private static final Frame F = new Frame();
	private static final Vector3f A = new Vector3f(), B = new Vector3f();

	private Guard() {
	}

	/** At {@code at} facing {@code dir}; {@code grow} 0 .. 1 as it opens. */
	public static void draw(Paint p, Vector3f at, Vector3f dir, float r, float grow, Ink ink, boolean self, int seed) {
		float t = p.time, open = Rand.back(grow), spin = t * 0.62f;
		r *= open;
		if (r < 0.05f) return;
		F.set(at.x, at.y, at.z, dir.x, dir.y, dir.z);
		float life = self ? 0.8f : 1f;
		for (int k = 0; k < 3; k++) Flames.crescent(p, F, 0.05f, r * 0.84f, spin + k * 2.0944f, 2.05f, r * (self ? 0.17f : 0.24f), life, 0.22f, ink, seed + k);
		for (int k = 0; k < 3; k++) Flames.crescent(p, F, -0.03f, r * 0.42f, -spin * 1.3f + k * 2.0944f, 1.7f, r * (self ? 0.08f : 0.13f), life, 0.45f, ink, seed + 5 + k);
		// tongues whipped off the rim, bending back against the turn
		int n = 9;
		for (int k = 0; k < n; k++) {
			float a = spin + k * 6.2831855f / n, l = r * (0.42f + 0.16f * (float) Math.sin(t * 0.9f + k * 2.3f));
			F.round(0f, r * 0.94f, a, A);
			F.dir(0f, (float) Math.cos(a - 0.9f), (float) Math.sin(a - 0.9f), B);
			float len = l;
			F.dir(0f, (float) Math.cos(a - 1.9f) * len * 0.6f, (float) Math.sin(a - 1.9f) * len * 0.6f, C);
			Flames.curl(p, A.x, A.y, A.z, B.x * len, B.y * len, B.z * len, C.x, C.y, C.z, r * 0.13f, life, 0.05f, ink, seed + 20 + k);
		}
		Flames.star(p, at.x, at.y, at.z, r * (0.34f + 0.05f * (float) Math.sin(t * 1.4f)), self ? 0.45f : 1f, ink);
		Flames.light(p, at.x, at.y, at.z, r * 1.9f, self ? 0.35f : 0.8f, ink);
	}

	private static final Vector3f C = new Vector3f();

	/** A blow caught on the wheel: a star of light on the spot, flames thrown forward off it, embers. */
	public static final class Block extends Act {
		private final Ink ink;
		private final float dx, dy, dz;

		public Block(Ink ink, float dx, float dy, float dz) {
			this.ink = ink;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			life = 9f;
		}

		@Override
		public void tick(Stage s) {
			if (age != 1) return;
			for (int i = 0; i < 14; i++) {
				s.motes.add(Motes.Kind.EMBER, ink, x, y, z, dx * 0.16 + Rand.s(seed, i) * 0.16, dy * 0.16 + Rand.s(seed, i + 20) * 0.16 + 0.05, dz * 0.16 + Rand.s(seed, i + 40) * 0.16,
						0.05f + 0.04f * Rand.f(seed, i + 60), 10 + 10 * Rand.f(seed, i + 80));
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life;
			Flames.star(p, ox + dx * 0.1f, oy + dy * 0.1f, oz + dz * 0.1f, 0.85f * Rand.hump(k * 1.2f + 0.08f, 0.25f), 1f, ink);
			F.set(ox, oy, oz, dx, dy, dz);
			for (int i = 0; i < 7; i++) {
				float a = i * 0.8976f + seed, len = 0.55f * (0.45f + 0.75f * Rand.out(k * 1.5f, 2f)), out = 0.25f + 0.45f * Rand.out(k * 1.6f, 2f);
				float ca = (float) Math.cos(a + 1.6f) * len * 0.6f, sa = (float) Math.sin(a + 1.6f) * len * 0.6f;
				F.round(0.1f, out, a, A);
				F.dir(0.45f, (float) Math.cos(a), (float) Math.sin(a), B);
				F.dir(0.3f * len, ca, sa, C);
				Flames.curl(p, A.x, A.y, A.z, B.x * len, B.y * len, B.z * len, C.x, C.y, C.z, 0.17f * (1f - k * 0.5f), 1f - Rand.smooth(0.3f, 1f, k) * 0.9f, 0.2f - 0.5f * k, ink, seed + i);
			}
			Flames.light(p, ox, oy, oz, 1.8f, 1f - k, ink);
		}
	}
}
