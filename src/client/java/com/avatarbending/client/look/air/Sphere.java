package com.avatarbending.client.look.air;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * The Wind Sphere (decision 139): the brushed circle of its symbol, painted round whoever is inside, not once but on three
 * tilted rounds that wheel over each other, with the faintest skin of moving air between them. A blow makes it ring; when
 * it bursts, its circles come undone and are flung outwards.
 */
public final class Sphere {
	private static final Path LINE = new Path();
	private static final Vector3f SIDE = new Vector3f(), UP = new Vector3f(), N = new Vector3f();
	private static final float TAU = Breeze.TAU;

	private Sphere() {
	}

	/** The sphere round {@code (x, y, z)}, {@code r} blocks in radius; from within only thin strokes are drawn. */
	public static void draw(Paint p, float x, float y, float z, float r, float grow, boolean self, int seed) {
		if (grow < 0.03f) return;
		float t = p.time, q = r * (0.72f + 0.28f * Rand.back(grow));
		if (!self) {
			LINE.clear();
			for (int i = 0; i <= 16; i++) LINE.add(x, y - (float) Math.cos(i / 16f * 3.1415927f) * q * 0.98f, z);
			LINE.done();
			p.use(Layer.WIND, Breeze.SHELL, Ink.AIR).grain(Paint.G16).seed(seed).tone(p.light, 0.25f, 0.4f).life(grow * 0.9f).sheer(2).twist(1.2f, -t * 0.10f);
			p.body(LINE, 28, q, (f, a) -> {
				float h = 1f - 2f * f;
				return q * (float) Math.sqrt(Math.max(0f, 1f - h * h));
			});
		}
		for (int k = 0; k < 3; k++) {
			float turn = t * (0.016f + 0.006f * k) * (k == 1 ? -1 : 1) + k * 2.1f + seed, tilt = 0.55f + 0.42f * k + 0.10f * (float) Math.sin(t * 0.03f + k);
			N.set((float) (Math.sin(tilt) * Math.cos(turn)), (float) Math.cos(tilt), (float) (Math.sin(tilt) * Math.sin(turn)));
			float way = k == 1 ? -1f : 1f, sweep = way * 5.35f * Rand.smooth(0.15f * k, 0.55f + 0.15f * k, grow), a = way * t * (0.13f + 0.03f * k) + k * 1.9f;
			float w = (0.050f + 0.045f * r) * (self ? 0.42f : 1f) * (1f - 0.16f * k);
			Breeze.ring(p, x, y, z, N.x, N.y, N.z, q * (1.02f + 0.02f * k), q * (1.02f + 0.02f * k), a - sweep, sweep, w, self ? 0.35f : 0.80f, 0.6f, grow, self ? 2 : 0, seed + k * 5);
		}
	}

	/** Once a tick: a wisp slips along the skin. */
	public static void tick(Stage s, double x, double y, double z, float r, boolean self) {
		int q = s.seed();
		if (self || Rand.f(q, 0) > 0.6f) return;
		float a = Rand.f(q, 1) * TAU, h = Rand.s(q, 2) * 0.9f, w = (float) Math.sqrt(1f - h * h) * r * 1.04f, c = (float) Math.cos(a), n = (float) Math.sin(a);
		s.motes.add(Motes.Kind.WISP, Ink.AIR, x + c * w, y + h * r, z + n * w, -n * 0.16, 0.02, c * 0.16, 0.05f, 9);
	}

	/** Something struck it: circles ring out over its skin, and two glints jump off it. */
	public static final class Hit extends Act {
		private final float r;

		public Hit(float r) {
			this.r = r;
			life = 9f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) Breeze.wisps(stage, x, y, z, Rand.s(seed, 1) * 0.5f, 0.8f, Rand.s(seed, 2) * 0.5f, 7, 0.12f + 0.10f * r, 0.04f, 0.05f);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life;
			N.set(Rand.s(seed, 3), Rand.s(seed, 4) * 0.6f, Rand.s(seed, 5));
			if (N.lengthSquared() < 1e-3f) N.set(1f, 0f, 0f);
			N.normalize();
			// circles running over the skin away from where it was struck
			for (int i = 0; i < 2; i++) {
				float a = Rand.out(Math.min(1f, (t + 1f - i * 1.6f) / life), 1.6f) * 2.2f;
				if (a <= 0.05f) continue;
				float d = (float) Math.cos(a) * r * 1.04f, w = (float) Math.sin(a) * r * 1.04f;
				Breeze.ring(p, ox + N.x * d, oy + N.y * d, oz + N.z * d, N.x, N.y, N.z, w, w, seed + i, 5.7f, (0.075f - 0.025f * i) * (1f - 0.6f * k), 0.9f, 0.6f, 1f - Rand.smooth(0.35f, 1f, k), 0, seed + i);
			}
			if (t < 5f) Breeze.star(p, ox + N.x * r * 1.08f, oy + N.y * r * 1.08f, oz + N.z * r * 1.08f, (0.25f + 0.2f * r) * Rand.hump(t / 5f + 0.05f, 0.3f), 0f);
		}
	}

	/** It bursts: the brushed circles come undone, each end curling away outwards, and a ring runs over the ground. */
	public static final class Pop extends Act {
		private final float r;
		private final int rgb;

		public Pop(float r, int rgb) {
			this.r = r;
			this.rgb = rgb;
			life = 15f;
		}

		@Override
		public void tick(Stage stage) {
			if (age != 1) return;
			Breeze.wisps(stage, x, y, z, 0f, 1f, 0f, 14, 0.30f, 0.10f, 0.06f);
			Breeze.dust(stage, x, y, z, rgb, 9, 0.22f, 0.32f);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, open = Rand.out(k, 2.4f), dry = Rand.smooth(0.30f, 1f, k);
			for (int i = 0; i < 6; i++) {
				float turn = i * TAU / 6f + seed, tilt = 0.45f + 0.75f * Rand.f(seed, i), a = Rand.f(seed, i + 10) * TAU;
				N.set((float) (Math.sin(tilt) * Math.cos(turn)), (float) Math.cos(tilt), (float) (Math.sin(tilt) * Math.sin(turn)));
				LINE.clear();
				float from = r * (1f + 0.45f * open), to = r * (1.05f + 0.85f * open);
				Breeze.around(LINE, ox, oy, oz, N.x, N.y, N.z, from, to, 0f, 0f, a, 1.5f - 0.3f * open, 16);
				int e = LINE.size - 1;
				float ex = LINE.x[e] - LINE.x[e - 1], ey = LINE.y[e] - LINE.y[e - 1], ez = LINE.z[e] - LINE.z[e - 1], l = 1f / Math.max(1e-4f, (float) Math.sqrt(ex * ex + ey * ey + ez * ez));
				ex *= l;
				ey *= l;
				ez *= l;
				// outwards, square to the way it runs
				float rx = LINE.x[e] - ox, ry = LINE.y[e] - oy, rz = LINE.z[e] - oz, d = rx * ex + ry * ey + rz * ez;
				SIDE.set(rx - ex * d, ry - ey * d, rz - ez * d).normalize();
				Breeze.open(p, LINE.x[e], LINE.y[e], LINE.z[e], ex, ey, ez, SIDE);
				Breeze.curl(LINE, ex, ey, ez, SIDE.x, SIDE.y, SIDE.z, r * 0.24f, 1.25f - 0.6f * k, 16);
				LINE.done();
				Breeze.stroke(p, LINE, (0.045f + 0.05f * r) * (1f - 0.45f * dry), 1f - 0.6f * dry, 1f - dry, 0, seed + i * 3);
			}
			float run = Rand.out(Math.min(1f, t / 10f), 2f);
			for (int i = 0; i < 2; i++) {
				Breeze.ring(p, ox, oy, oz, 0f, 1f, 0f, r * (1f + 1.2f * run), r * (1.05f + 1.25f * run), seed + i * 3.2f, 2.9f, 0.075f * (1f - 0.7f * run) + 0.012f, 0.7f, 0.6f, 1f - Rand.smooth(0.3f, 0.85f, k), 0, seed + 30 + i);
			}
			if (t < 5f) Breeze.star(p, ox, oy, oz, 0.55f * r * Rand.hump(t / 5f + 0.05f, 0.3f), 0f);
		}
	}
}
