package com.avatarbending.client.look.air;

import org.joml.Vector2f;
import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Decal;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Rift;
import com.avatarbending.client.look.Stage;

/**
 * Stomp Burst (decision 139): wind is wound up round the raised foot; the stamp throws eight pointed rays over the ground,
 * as in its symbol, with a wave of curling air after them, and where the rays ran the ground breaks open. Pressed air
 * shines and hisses out of the cracks, until all of it bursts out at once (the dust itself is {@code Haze}).
 */
public final class Stomp {
	private static final Path LINE = new Path();
	private static final Vector2f AT = new Vector2f();
	private static final Vector3f UP = new Vector3f();
	private static final float TAU = Breeze.TAU;

	private Stomp() {
	}

	/**
	 * The stomp being charged: strokes drawn in over the ground that climb round the raised {@code foot}, faster and
	 * tighter the longer it is held. {@code power} 0 to 1.
	 */
	public static void charge(Paint p, Vector3f feet, Vector3f foot, float power, float grow, boolean self, int seed) {
		if (grow < 0.03f) return;
		float t = p.time;
		for (int k = 0; k < 4; k++) {
			float h = Rand.f(seed, k), a0 = -t * (0.20f + 0.22f * power) - k * TAU / 4f - h * 0.6f, wide = 2.3f - 0.9f * power + 0.25f * h, tight = 0.24f + 0.04f * k;
			LINE.clear();
			for (int i = 0; i <= 26; i++) {
				float f = i / 26f, a = a0 - f * (2.6f + 1.6f * power), in = Rand.smooth(0f, 0.75f, f), r = wide + (tight - wide) * in, up = Rand.smooth(0.45f, 1f, f);
				float cx = feet.x + (foot.x - feet.x) * in, cz = feet.z + (foot.z - feet.z) * in, y = feet.y + 0.07f + 0.05f * k + (foot.y - feet.y + 0.10f * k - 0.15f) * up;
				LINE.add(cx + (float) Math.cos(a) * r, y, cz + (float) Math.sin(a) * r);
			}
			LINE.done();
			Breeze.stroke(p, LINE, (0.05f + 0.045f * power) * grow, 0.45f + 0.45f * power, grow, self ? 1 : 0, seed + k * 7);
		}
		if (power > 0.98f) Breeze.star(p, foot.x, foot.y - 0.12f, foot.z, 0.26f + 0.07f * (float) Math.sin(t * 0.7f), 0f);
	}

	/** The stamp and the ground it breaks. */
	public static final class Crash extends Act {
		private final float r;
		private final int delay, rgb;
		private Decal ground;

		/** {@code r} blocks in radius; the dust bursts out after {@code delay} ticks and the cracks stay for {@code stay}. */
		public Crash(float r, int delay, float stay, int rgb) {
			this.r = r;
			this.delay = delay;
			this.rgb = rgb;
			life = stay;
		}

		@Override
		public void tick(Stage s) {
			if (age == 1) {
				ground = new Decal(s.ground, x, y, z, r);
				Breeze.dust(s, x, y + 0.2, z, rgb, 10 + Math.round(r), 0.20f + 0.035f * r, 0.34f);
				Breeze.wisps(s, x, y + 0.15, z, 0f, 1f, 0f, 14, 0.30f + 0.05f * r, 0.05f, 0.07f);
			}
			if (age < delay) {
				// it hisses out of the cracks, more and more
				int n = 1 + Math.round(4f * age / delay);
				for (int i = 0; i < n; i++) {
					int q = s.seed(), k = Rand.i(q, 0) >>> 1 & 7;
					Rift.point(seed, k, Rift.length(seed, k, r) * Rand.in(q, 1, 0.08f, 0.85f), AT);
					s.motes.add(Motes.Kind.WISP, Ink.AIR, x + AT.x, y + height(AT) + 0.1, z + AT.y, Rand.s(q, 2) * 0.02, 0.14 + 0.14 * Rand.f(q, 3), Rand.s(q, 4) * 0.02, 0.05f, 9);
				}
			}
			if (age == delay) {
				for (int i = 0; i < 22; i++) {
					int q = s.seed(), k = i & 7;
					Rift.point(seed, k, Rift.length(seed, k, r) * Rand.in(q, 1, 0.1f, 0.9f), AT);
					s.motes.add(Motes.Kind.CRUMB, Ink.EARTH, rgb, x + AT.x, y + height(AT) + 0.15, z + AT.y, Rand.s(q, 2) * 0.10, 0.34 + 0.25 * Rand.f(q, 3), Rand.s(q, 4) * 0.10, 0.05f + 0.05f * Rand.f(q, 5), 26);
				}
			}
		}

		/** The ground's height there over the stamp's own. */
		private float height(Vector2f at) {
			float h = ground == null ? 0f : ground.top(at.x, at.y);
			return Float.isNaN(h) ? 0f : h;
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float left = 1f - Rand.smooth(0.80f, 1f, t / life);
			if (ground != null) {
				float spread = Rand.out((t + 0.5f) / 6f, 2f);
				float hot = t < delay ? (0.45f + 0.55f * t / delay) * (0.88f + 0.12f * (float) Math.sin(t * 1.9f)) : 1f - Rand.smooth(delay + 1f, delay + 14f, t);
				p.use(Layer.MARK, Rift.FORM, Ink.AIR).grain(Paint.G16).seed(seed).tone(p.light, spread, hot).life(left);
				ground.draw(p, ox, oy, oz, r, r * spread);
			}
			if (t < 5f) {
				// the foot comes down: a wide golden star, flat on the ground
				float s = Rand.hump(t / 5f + 0.06f, 0.28f) * (0.7f + 0.09f * r);
				p.use(Layer.FLAME, 10, Ink.AIR).grain(Paint.G16);
				p.face(ox, oy + 0.22f, oz, s * 1.9f, s * 0.55f, 0f);
			}
			if (t < 11f) rays(p, ox, oy, oz, t);
			if (t < 13f) wave(p, ox, oy, oz, t);
			float b = t - delay;
			if (b > 0f && b < 15f) jets(p, ox, oy, oz, b);
		}

		/** Eight pointed rays racing out over the ground along the cracks they open. */
		private void rays(Paint p, float ox, float oy, float oz, float t) {
			for (int k = 0; k < Rift.RAYS; k++) {
				float a = Rift.angle(seed, k), c = (float) Math.cos(a), s = (float) Math.sin(a), len = Rift.length(seed, k, r) * 1.05f;
				float head = len * Rand.out((t + 0.8f) / 5.5f, 2.2f), tail = 0.35f + (len - 0.35f) * Rand.out((t - 2.2f) / 7f, 2f);
				if (head - tail < 0.15f) continue;
				LINE.clear();
				for (int i = 0; i <= 14; i++) {
					float d = tail + (head - tail) * i / 14f;
					AT.set(c * d, s * d);
					LINE.add(ox + AT.x, oy + height(AT) + 0.12f, oz + AT.y);
				}
				LINE.done();
				float w = (0.10f + 0.022f * r) * (1f - 0.5f * t / 11f);
				Breeze.stroke(p, LINE, w, f -> w * (float) Math.pow(Math.max(0f, Math.sin(Math.pow(f, 1.7) * Math.PI)), 0.8), 1f, 1f, 1f - Rand.smooth(6f, 11f, t), 0, seed + k);
			}
		}

		/** The wave of air after them: a ring that rolls up into curls as it goes. */
		private void wave(Paint p, float ox, float oy, float oz, float t) {
			float run = Rand.out((t + 0.5f) / 9f, 1.9f), rr = r * run * 0.96f, dry = Rand.smooth(6f, 13f, t);
			int n = Math.max(6, Math.round(4f + r * 0.8f));
			for (int k = 0; k < n; k++) {
				float a = (k + 0.5f) * TAU / n + Rand.f(seed, 90) * TAU, sweep = TAU / n * 0.86f, size = (0.20f + 0.045f * r) * (0.8f + 0.4f * Rand.f(seed, k + 100));
				LINE.clear();
				Breeze.around(LINE, ox, oy + 0.10f, oz, 0f, 1f, 0f, rr * 0.90f, rr, 0f, 0f, a, sweep, 10);
				int e = LINE.size - 1;
				float ex = LINE.x[e] - LINE.x[e - 1], ez = LINE.z[e] - LINE.z[e - 1], l = 1f / Math.max(1e-4f, (float) Math.sqrt(ex * ex + ez * ez));
				Breeze.curl(LINE, ex * l, 0f, ez * l, 0f, 1f, 0f, size, 1.15f - 0.6f * dry, 14);
				LINE.done();
				Breeze.stroke(p, LINE, (0.05f + 0.010f * r) * (1f - 0.5f * dry), 1f - 0.5f * dry, 1f - dry, 0, seed + 20 + k);
			}
		}

		/** The air bursts out of the cracks: strokes shooting up, their heads curling over. */
		private void jets(Paint p, float ox, float oy, float oz, float b) {
			int n = 10 + Math.round(r);
			for (int j = 0; j < n; j++) {
				int k = j & 7;
				float h = Rand.f(seed, 200 + j), late = h * 3f, u = (b - late) / 11f;
				if (u <= 0f || u >= 1f) continue;
				Rift.point(seed, k, Rift.length(seed, k, r) * (0.10f + 0.80f * Rand.f(seed, 230 + j)), AT);
				float a = (float) Math.atan2(AT.y, AT.x) + Rand.s(seed, 260 + j) * 0.8f, c = (float) Math.cos(a), s = (float) Math.sin(a), y = oy + height(AT);
				float tall = (1.6f + 0.22f * r) * (0.7f + 0.6f * h), head = tall * Rand.out(u * 1.5f, 2f), tail = tall * Rand.out((u - 0.32f) * 1.4f, 2f), bow = 0.22f * tall;
				LINE.clear();
				for (int i = 0; i <= 12; i++) {
					float f = tail + (head - tail) * i / 12f, q = f / tall, out = bow * q * q;
					LINE.add(ox + AT.x + c * out, y + f, oz + AT.y + s * out);
				}
				UP.set(c * 0.40f, 0.92f, s * 0.40f).normalize();
				Breeze.curl(LINE, UP.x, UP.y, UP.z, c * UP.y, -0.40f, s * UP.y, 0.22f + 0.02f * r, 0.9f * Rand.smooth(0.1f, 0.5f, u) + 0.05f, 14);
				LINE.done();
				Breeze.stroke(p, LINE, 0.085f + 0.008f * r, 0.9f, 1f - Rand.smooth(0.5f, 1f, u), 0, seed + 40 + j);
			}
		}
	}
}
