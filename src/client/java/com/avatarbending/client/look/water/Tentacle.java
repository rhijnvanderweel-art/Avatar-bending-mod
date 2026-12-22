package com.avatarbending.client.look.water;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/**
 * The Water Whip under the full moon (decision 139): one great arm of water out of each hand, swaying like an octopus's
 * with its tip curled in. For a strike the very same arm rears up, whips down on the spot the bender looks at, its tip
 * arriving last, and curls home again; the last strike of the combo stretches both out and sweeps them all the way round.
 */
public final class Tentacle {
	/** Which way a strike goes: from the right, from the left, both from above, all round. */
	public static final int IDLE = -1, RIGHT = 0, LEFT = 1, SLAM = 2, SPIN = 3;

	private static final int N = 10, PER = 4;
	/** The arm at rest and drawn back to strike: out to its side, up, ahead of the bender (blocks, others' view). */
	private static final float[][] REST = {{0f, 0f, 0f}, {0.30f, -0.08f, 0.30f}, {0.80f, 0.08f, 0.52f}, {1.22f, 0.58f, 0.46f}, {1.34f, 1.22f, 0.20f}, {1.12f, 1.80f, -0.02f},
			{0.68f, 2.08f, 0.00f}, {0.30f, 1.90f, 0.18f}, {0.30f, 1.52f, 0.34f}, {0.58f, 1.40f, 0.36f}},
			REAR = {{0f, 0f, 0f}, {0.34f, 0.34f, 0.10f}, {0.72f, 0.95f, -0.10f}, {1.02f, 1.70f, -0.50f}, {1.12f, 2.42f, -1.10f}, {1.00f, 2.92f, -1.85f}, {0.72f, 3.05f, -2.60f},
					{0.42f, 2.80f, -3.20f}, {0.22f, 2.35f, -3.45f}, {0.20f, 2.00f, -3.30f}};

	private static final Vector3f[] Q = new Vector3f[N];
	private static final Path LINE = new Path();
	private static final Vector3f A = new Vector3f(), B = new Vector3f();

	static {
		for (int i = 0; i < N; i++) Q[i] = new Vector3f();
	}

	private Tentacle() {
	}

	/**
	 * One arm. {@code hand} its root; {@code ahead} the bender's level front; {@code side} 1 for the right arm, -1 for the
	 * left; {@code size} 1 as others see it. {@code step} is the strike being made, {@code t} ticks into it, landing at
	 * {@code hit} on {@code target}; {@code middle} is the bender's own middle and {@code reach} how far a spin goes.
	 */
	public static void draw(Paint p, Vector3f hand, Vector3f ahead, float side, float size, float grow, int step, float t, float hit, Vector3f target, Vector3f middle,
			float reach, Ink ink, int seed) {
		if (grow <= 0.02f) return;
		float time = p.time, rx = -ahead.z * side, rz = ahead.x * side;
		boolean strikes = step == SLAM || step == SPIN || step == RIGHT && side > 0 || step == LEFT && side < 0;
		float len = strikes ? hand.distance(target) : 0f;
		for (int i = 0; i < N; i++) {
			float f = i / (N - 1f);
			// at rest: swaying, the sway running out to the tip
			float w = 0.17f * f;
			float a = REST[i][0] + w * (float) Math.sin(time * 0.10f - f * 3.6f + side + seed), b = REST[i][1] + w * (float) Math.cos(time * 0.12f - f * 3.1f + side * 2f),
					c = REST[i][2] + 1.5f * w * (float) Math.sin(time * 0.083f - f * 4f + seed);
			float x = (rx * a + ahead.x * c) * size, y = b * size, z = (rz * a + ahead.z * c) * size;
			if (strikes) {
				float home = Rand.smooth(hit + 1.6f + 1.4f * f, hit + 5.2f + 1.6f * f, t);
				if (step == SPIN) {
					// all the way round, the tip trailing behind the root
					float out = Rand.smooth(hit * 0.30f + f, hit * 0.62f + 1.2f * f, t) * (1f - home);
					float turn = Rand.smooth(hit * 0.34f, hit + 4.2f, t) * 6.2831855f * 1.25f - f * 1.15f;
					float cs = (float) Math.cos(turn), sn = (float) Math.sin(turn);
					// from this arm's side, turning to the right
					float dx = rx * cs + ahead.x * sn * side, dz = rz * cs + ahead.z * sn * side, far = reach * f;
					float sx = middle.x + dx * far - hand.x, sy = middle.y - hand.y + 0.35f - 0.75f * f + 0.22f * (float) Math.sin(f * 7f - time * 0.8f), sz = middle.z + dz * far - hand.z;
					float keep = f < 0.12f ? f / 0.12f : 1f;
					x = Rand.lerp(x, sx, out * keep);
					y = Rand.lerp(y, sy, out * keep);
					z = Rand.lerp(z, sz, out * keep);
				} else {
					float rear = Rand.smooth(0.2f * f, hit - 2.6f + 0.6f * f, t), whip = Rand.smooth(hit - 2.9f + 1.4f * f, hit - 1.1f + 1.1f * f, t);
					float ra = REAR[i][0] * (step == SLAM ? 0.55f : 1.15f), rb = REAR[i][1] * (step == SLAM ? 1.12f : 0.92f), rc = REAR[i][2];
					x = Rand.lerp(x, (rx * ra + ahead.x * rc) * size, rear);
					y = Rand.lerp(y, rb * size, rear);
					z = Rand.lerp(z, (rz * ra + ahead.z * rc) * size, rear);
					// laid down on the target: over the top, and in from its own side
					float arc = (float) Math.sin(f * 3.1416f), high = len * (step == SLAM ? 0.20f : 0.12f) * arc * (1f - 0.75f * Rand.smooth(hit - 0.5f, hit + 1.5f, t)),
							wide = len * (step == SLAM ? 0.05f : 0.15f) * arc, on = Math.min(1f, f * 1.12f), past = Math.max(0f, f * 1.12f - 1f) * 5f;
					float sx = (target.x - hand.x) * on + rx * wide - rx * past, sy = (target.y - hand.y) * on + high + past * 0.6f, sz = (target.z - hand.z) * on + rz * wide - rz * past;
					// water never lies still: a last shiver runs down it
					float shiver = 0.10f * arc * (float) Math.sin(f * 11f - time * 1.5f);
					x = Rand.lerp(x, sx, whip);
					y = Rand.lerp(y, sy + shiver, whip);
					z = Rand.lerp(z, sz, whip);
					x = Rand.lerp(x, (rx * REST[i][0] + ahead.x * REST[i][2]) * size, home);
					y = Rand.lerp(y, REST[i][1] * size, home);
					z = Rand.lerp(z, (rz * REST[i][0] + ahead.z * REST[i][2]) * size, home);
				}
			}
			Q[i].set(hand.x + x, hand.y + y, hand.z + z);
		}
		LINE.through(Q, N, PER);
		Whip.cut(LINE, grow);
		float l = LINE.length(), thick = size * (strikes ? 1.15f : 1f);
		float girth = 0.20f * thick;
		// pulses of water run along it from the hand
		Flow.body(p, LINE, 14, girth, (f, a) -> thick * Flow.taper(f, 0.12f, 0.205f, 0.045f) * (1f + 0.13f * (float) Math.sin(f * l * 2.6f - time * 0.55f)), 0.20f, 0.8f, 1f, 0, ink, seed + (int) side);
		// a thin ribbon wound round it
		int turns = 5, n = Math.min(90, LINE.size * 2);
		RIBBON.clear();
		for (int i = 0; i <= n; i++) {
			float f = i / (float) n * 0.9f, a = f * turns * 6.2831855f - time * 0.22f;
			int k = Math.min(LINE.size - 1, Math.round(f * (LINE.size - 1)));
			float r = thick * Flow.taper(f, 0.12f, 0.205f, 0.045f) * 1.30f + 0.015f, cs = (float) Math.cos(a) * r, sn = (float) Math.sin(a) * r;
			LINE.point(f, A);
			RIBBON.add(A.x + LINE.nx[k] * cs + LINE.bx[k] * sn, A.y + LINE.ny[k] * cs + LINE.by[k] * sn, A.z + LINE.nz[k] * cs + LINE.bz[k] * sn);
		}
		RIBBON.done();
		Flow.strand(p, RIBBON, 0.04f, f -> 0.040f * thick * (1f - f) + 0.010f, 0.6f, 1f, 1f, ink, seed + 9);
	}

	private static final Path RIBBON = new Path();
}
