package com.avatarbending.client.look.fire;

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

/** Fire's small moments (decision 139): a flame going out, a cut, a strike's sweep, fire being gathered. */
public final class Puffs {
	private static final Frame F = new Frame();
	private static final Vector3f A = new Vector3f();
	private static final Path LINE = new Path();

	private Puffs() {
	}

	/** A flame that goes out: a ball burning into holes, a few licks curling up off it, a wisp of smoke. */
	public static final class Out extends Act {
		private final Ink ink;
		private final float size;

		public Out(Ink ink, float size) {
			this.ink = ink;
			this.size = size;
			life = 9f + 3f * size;
		}

		@Override
		public void tick(Stage s) {
			if (age == 1) {
				for (int i = 0; i < 5 + 4 * size; i++) {
					s.motes.add(Motes.Kind.EMBER, ink, x, y, z, Rand.s(seed, i) * 0.10, 0.03 + 0.08 * Rand.f(seed, i + 20), Rand.s(seed, i + 40) * 0.10, 0.04f + 0.03f * Rand.f(seed, i + 60), 10 + 10 * Rand.f(seed, i + 80));
				}
			}
			if (age == 3) s.motes.add(Motes.Kind.SMOKE, Ink.SMOKE, x, y + 0.1 * size, z, 0, 0.05, 0, 0.32f * size + 0.08f, 20);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, out = Rand.out(k * 1.6f, 2f);
			Flames.ball(p, ox, oy + 0.15f * size * k, oz, size * (0.24f + 0.28f * out), 0.35f - 0.7f * k, 1f - Rand.smooth(0.15f, 0.9f, k), ink, seed);
			for (int i = 0; i < 5; i++) {
				float a = i * 1.2566f + seed, c = (float) Math.cos(a), n = (float) Math.sin(a), l = size * 0.62f * (0.4f + 0.7f * out);
				Flames.curl(p, ox + c * 0.2f * size, oy, oz + n * 0.2f * size, c * l * 0.7f, l * 0.35f, n * l * 0.7f, -n * l * 0.3f, l * 0.55f, c * l * 0.3f, size * 0.15f * (1f - 0.5f * k), 1f - 0.95f * Rand.smooth(0.25f, 1f, k), 0.15f - 0.5f * k, ink, seed + i);
			}
			Flames.light(p, ox, oy, oz, size * 1.5f, 0.9f * (1f - k), ink);
		}
	}

	/** A cut: a thin crescent slashed across the target with a star on it, breaking into embers. */
	public static final class Cut extends Act {
		private final Ink ink;
		private final float size, dx, dy, dz, tilt;

		public Cut(Ink ink, float size, float dx, float dy, float dz, float tilt) {
			this.ink = ink;
			this.size = size;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.tilt = tilt;
			life = 8f;
		}

		@Override
		public void tick(Stage s) {
			if (age != 1) return;
			F.set(0f, 0f, 0f, dx, dy, dz);
			for (int i = 0; i < 9; i++) {
				F.dir(0.10f, Rand.s(seed, i) * 0.14f, Rand.s(seed, i + 20) * 0.14f, A);
				s.motes.add(Motes.Kind.EMBER, ink, x, y, z, A.x, A.y + 0.04, A.z, 0.04f + 0.03f * Rand.f(seed, i + 40), 8 + 9 * Rand.f(seed, i + 60));
			}
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, sweep = 2.7f * Rand.out(k * 3f, 2f);
			F.set(ox, oy, oz, dx, dy, dz);
			// the crescent's middle lies on the target: its centre is a radius off to the side
			float c = (float) Math.cos(tilt), s = (float) Math.sin(tilt);
			F.at(0f, -c * size * 0.8f, -s * size * 0.8f, A);
			F.set(A.x, A.y, A.z, dx, dy, dz);
			Flames.crescent(p, F, 0f, size * 0.8f, tilt + 1.35f - 0.3f * k, sweep, size * 0.17f * (1f - 0.6f * k), 1f - 0.9f * Rand.smooth(0.35f, 1f, k), 0.35f - 0.4f * k, ink, seed);
			Flames.star(p, ox, oy, oz, size * 0.75f * Rand.hump(t / 5f + 0.1f, 0.3f), 1f, ink);
			Flames.light(p, ox, oy, oz, size, 0.8f * (1f - k), ink);
		}
	}

	/** Fire drawn in out of the air to a place: licks spiralling inwards, gathering into a glow. */
	public static final class Gather extends Act {
		private final Ink ink;
		private final float size;

		public Gather(Ink ink, float size) {
			this.ink = ink;
			this.size = size;
			life = 12f;
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			for (int i = 0; i < 9; i++) {
				float k = (t - i * 0.55f) / 6.5f;
				if (k <= 0f || k >= 1f) continue;
				float h = Rand.s(seed, i) * 0.8f, w = (float) Math.sqrt(1f - h * h), a0 = i * 2.4f + seed;
				LINE.clear();
				for (int j = 0; j <= 9; j++) {
					float f = Math.max(0f, k - 0.32f * j / 9f), r = size * 2.4f * (1f - f) * (1f - f) + 0.02f, a = a0 + f * 3.2f;
					LINE.add(ox + (float) Math.cos(a) * w * r, oy + h * r, oz + (float) Math.sin(a) * w * r);
				}
				LINE.done();
				p.use(Layer.FLAME, Flames.TONGUE, ink).grain(Paint.G24).seed(seed + i).tone(0.55f + 0.15f * k, 0.3f, 0.3f).life(Rand.hump(k, 0.4f) * 0.7f + 0.3f);
				p.ribbon(LINE, f -> size * 0.17f);
			}
			Flames.light(p, ox, oy, oz, size * 1.3f, Rand.smooth(0f, 0.7f, t / life) * (1f - Rand.smooth(0.8f, 1f, t / life)), ink);
		}
	}

	/** The ball of a Fire Slam held overhead: it grows, crescents wheel round it, licks stream in. {@code grow} 0 .. 1. */
	public static void held(Paint p, float x, float y, float z, float r, float grow, Ink ink, int seed) {
		if (grow < 0.03f) return;
		float t = p.time, g = r * Rand.back(grow);
		Flames.ball(p, x, y, z, g, 0.10f, 1f, ink, seed);
		for (int k = 0; k < 9; k++) {
			float a = k * 0.6981f + t * 0.05f, c = (float) Math.cos(a), n = (float) Math.sin(a), up = 0.35f + 0.5f * Rand.f(k, 3);
			float w = (float) Math.sqrt(1f - up * up), l = g * (0.95f + 0.25f * (float) Math.sin(t * 0.6f + k * 2.3f));
			Flames.curl(p, x + c * w * g * 0.85f, y + up * g * 0.75f, z + n * w * g * 0.85f, c * w * l * 0.8f, l * 0.55f, n * w * l * 0.8f, -c * w * l * 0.75f, l * 0.6f, -n * w * l * 0.75f, g * 0.24f, 1f, 0f, ink, seed + 20 + k);
		}
		Flames.light(p, x, y, z, g * 3f, 0.9f, ink);
		for (int k = 0; k < 3; k++) {
			float a = k * 1.0472f + 0.4f;
			F.set(x, y, z, (float) Math.sin(a) * 0.9f, 0.436f, (float) Math.cos(a) * 0.9f);
			for (int h = 0; h < 2; h++) Flames.crescent(p, F, 0f, g * (1.42f + 0.16f * k), t * (0.42f + 0.06f * k) * (k == 1 ? -1f : 1f) + h * 3.1416f, 1.8f, g * 0.17f, 1f, 0.25f, ink, seed + k * 3 + h);
		}
	}
}
