package com.avatarbending.client.look.air;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Vortex Beam (decision 139), as its symbol shows it: a straight white heart with rings of wind wheeling round it, a gold
 * star at its far end. Everything runs towards the bender, because it pulls: strokes race down the tunnel on a spiral that
 * narrows to the hands, the rings slide home with them, and whatever is caught has rings of its own.
 */
public final class Vortex {
	private static final Path LINE = new Path();
	private static final Vector3f SIDE = new Vector3f(), UP = new Vector3f(), M = new Vector3f(), D = new Vector3f();
	private static final float TAU = Breeze.TAU;

	private Vortex() {
	}

	/** How wide the tunnel is {@code f} of the way out; its own bender looks into it, so there it opens round their hands too. */
	private static float wide(float f, float mouth, boolean self) {
		float hands = self ? 0.40f : 0.16f;
		return hands + (mouth - hands) * (float) Math.pow(f, self ? 0.6 : 0.85);
	}

	/**
	 * The vortex from between the fists to {@code end}, its mouth {@code mouth} blocks in radius. {@code grow} runs 0 to 1
	 * as it opens and back as it is let go.
	 */
	public static void draw(Paint p, Vector3f right, Vector3f left, Vector3f end, float mouth, float grow, boolean self, int seed) {
		if (grow < 0.03f) return;
		float t = p.time;
		M.set(right).add(left).mul(0.5f);
		D.set(end).sub(M);
		float len = D.length();
		if (len < 0.4f) return;
		D.div(len);
		// it unrolls from the hands outwards
		float out = Rand.out(grow, 1.8f), reach = len * out;
		Breeze.square(D.x, D.y, D.z, SIDE, UP);
		float near = self ? 0.05f : 0f, thin = self ? 1.05f : 1.25f;
		// the heart, its head at the hands
		LINE.clear();
		for (int i = 0; i <= 20; i++) {
			float f = 1f - i / 20f, d = near * len + (reach - near * len) * f, w = 0.05f * f * (float) Math.sin(t * 0.5f + f * 9f), v = 0.05f * f * (float) Math.cos(t * 0.43f + f * 8f);
			LINE.add(M.x + D.x * d + SIDE.x * w + UP.x * v, M.y + D.y * d + SIDE.y * w + UP.y * v, M.z + D.z * d + SIDE.z * w + UP.z * v);
		}
		LINE.done();
		Breeze.stroke(p, LINE, 0.08f * thin, f -> thin * (0.030f + 0.052f * f) * (f > 0.97f ? Breeze.round((1f - f) / 0.03f) : 1f), 0.9f, 1f, grow, 0, seed);
		// two strands coming off the tunnel, one into each palm
		for (int side = -1; side <= 1; side += 2) {
			Vector3f palm = side > 0 ? right : left;
			LINE.clear();
			for (int i = 0; i <= 18; i++) {
				float f = 0.46f * (1f - i / 18f), d = reach * f, a = side * 1.5708f + t * 0.24f * -1f - f * 9f, q = wide(f, mouth, self) * 0.55f * out, on = Rand.smooth(0f, 0.30f, f);
				float c = (float) Math.cos(a) * q, s = (float) Math.sin(a) * q;
				LINE.add(Rand.lerp(palm.x, M.x + SIDE.x * c + UP.x * s, on) + D.x * d, Rand.lerp(palm.y, M.y + SIDE.y * c + UP.y * s, on) + D.y * d,
						Rand.lerp(palm.z, M.z + SIDE.z * c + UP.z * s, on) + D.z * d);
			}
			LINE.done();
			Breeze.stroke(p, LINE, 0.085f, f -> (self ? 0.7f : 1f) * (0.030f + 0.055f * (1f - f)) * (f > 0.96f ? Breeze.round((1f - f) / 0.04f) : 1f), 0.8f, 1.2f, grow, 0, seed + 60 + side);
		}
		// strokes racing home down the tunnel
		int n = self ? 7 : 8;
		for (int k = 0; k < n; k++) {
			float h = Rand.f(seed, k), u = (t * 0.030f + k / (float) n + h * 0.12f) % 1f;
			float head = 1f - u * 1.35f, tail = head + 0.42f;
			head = Math.max(near + 0.01f, head);
			tail = Math.min(1f, tail);
			if (tail - head < 0.03f) continue;
			float a0 = k * 2.4f + t * 0.13f, in = Rand.smooth(0f, 0.10f, u) * (1f - Rand.smooth(0.86f, 1f, u));
			LINE.clear();
			for (int i = 0; i <= 26; i++) {
				float f = tail + (head - tail) * i / 26f, a = a0 - f * 8.5f, q = wide(f, mouth, self) * (0.92f + 0.12f * h) * out, d = reach * f, c = (float) Math.cos(a) * q, s = (float) Math.sin(a) * q;
				LINE.add(M.x + D.x * d + SIDE.x * c + UP.x * s, M.y + D.y * d + SIDE.y * c + UP.y * s, M.z + D.z * d + SIDE.z * c + UP.z * s);
			}
			LINE.done();
			float w = (0.055f + 0.11f * (tail + head) * 0.5f) * thin;
			Breeze.stroke(p, LINE, w, 0.75f, grow * (0.35f + 0.65f * in), in < 0.5f ? 1 : 0, seed + k * 3);
		}
		// the rings, tilted this way and that, sliding home
		int rings = self ? 4 : 6;
		for (int k = 0; k < rings; k++) {
			float u = (t * 0.021f + k / (float) rings) % 1f, f = 1f - u, q = wide(f, mouth, self) * 1.22f * out, d = reach * f, sway = 0.32f * (k % 2 == 0 ? 1 : -1);
			if (f < near + 0.04f) continue;
			float ax = D.x + SIDE.x * sway + UP.x * sway * 0.6f, ay = D.y + SIDE.y * sway + UP.y * sway * 0.6f, az = D.z + SIDE.z * sway + UP.z * sway * 0.6f, l = 1f / (float) Math.sqrt(ax * ax + ay * ay + az * az);
			float fade = Rand.smooth(0f, 0.12f, u) * Rand.smooth(near + 0.02f, near + 0.16f, f);
			Breeze.ring(p, M.x + D.x * d, M.y + D.y * d, M.z + D.z * d, ax * l, ay * l, az * l, q * 0.94f, q * 1.04f, t * 0.34f * (k % 2 == 0 ? 1 : -1) + k * 1.9f, 5.0f * (k % 2 == 0 ? 1 : -1),
					(0.030f + 0.055f * f) * thin, 0.7f, 0.7f, grow * fade, k % 2 == 0 ? 0 : 1, seed + 20 + k);
		}
		// its open mouth, and the star
		if (out > 0.8f) {
			float x = M.x + D.x * reach, y = M.y + D.y * reach, z = M.z + D.z * reach;
			for (int k = 0; k < 3; k++) {
				Breeze.ring(p, x, y, z, D.x, D.y, D.z, mouth * 1.25f, mouth * 0.62f, k * TAU / 3f - t * 0.16f + seed, -2.6f, 0.075f, 0.55f, 0.6f, grow * 0.9f, 0, seed + 40 + k);
			}
			float beat = 0.75f + 0.25f * (float) Math.sin(t * 0.45f);
			Breeze.star(p, x, y, z, 0.42f * beat * grow, 0f);
		}
	}

	/** Whatever hangs in the vortex: two rings wheeling round it and a third over its head. */
	public static void caught(Paint p, float x, float y, float z, float r, float h, float grow, int seed) {
		float t = p.time;
		for (int k = 0; k < 3; k++) {
			float tilt = 0.30f * (float) Math.sin(t * 0.09f + k * 2.1f + seed), lean = 0.30f * (float) Math.cos(t * 0.08f + k * 1.7f), l = 1f / (float) Math.sqrt(tilt * tilt + 1f + lean * lean);
			Breeze.ring(p, x, y + h * (0.18f + 0.32f * k), z, tilt * l, l, lean * l, r * (1.15f + 0.08f * k), r * (1.05f + 0.08f * k), -t * (0.42f + 0.05f * k) - k * 2.2f, -4.3f, 0.055f + 0.02f * r, 0.7f, 0.8f, grow, 0, seed + k);
		}
	}

	/** Once a tick: wisps sucked in at the mouth. */
	public static void tick(Stage s, double x, double y, double z, float dx, float dy, float dz, float mouth) {
		int q = s.seed();
		Breeze.square(dx, dy, dz, SIDE, UP);
		float a = Rand.f(q, 0) * TAU, r = mouth * Rand.in(q, 1, 0.9f, 1.7f), c = (float) Math.cos(a) * r, n = (float) Math.sin(a) * r, v = 0.10f;
		double px = SIDE.x * c + UP.x * n, py = SIDE.y * c + UP.y * n, pz = SIDE.z * c + UP.z * n;
		s.motes.add(Motes.Kind.WISP, Ink.AIR, x + px + dx * 0.6, y + py + dy * 0.6, z + pz + dz * 0.6, -px * v - dx * 0.30, -py * v - dy * 0.30, -pz * v - dz * 0.30, 0.055f, 9);
	}
}
