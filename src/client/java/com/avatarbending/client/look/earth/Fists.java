package com.avatarbending.client.look.earth;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Frame;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Rubble;
import com.avatarbending.client.look.air.Breeze;

/**
 * Stone Fists (decision 139): a great fist built of blocks round each hand, as in its symbol: four finger blocks with pale
 * ends, a big thumb block laid over them, a pale band at the wrist, and loose stones that hang round the forearm. The
 * blocks fly up from the ground and close round the hand. While they block, plates slide forward over the forearm. Every
 * punch flings swooshes off the fist ({@link Blow}).
 */
public final class Fists {
	private static final float PX = 1f / 16f, FLIGHT = 6f;
	private static final Hewn STONE = new Hewn();
	private static final Matrix4f TURN = new Matrix4f();

	private Fists() {
	}

	/**
	 * Draws one fist with the pen in the arm's own space (as the game's models have it: y down the arm, the front at -z).
	 * {@code age} is how long ago they were called up, {@code guard} 0 to 1 how far the plates are out, {@code punch} 0 to 1
	 * how hot they are from a blow. In one's {@code own} view the loose stones are left out (they would hang before the eye) and the cracks are finer.
	 */
	public static void draw(Paint p, boolean right, Soil soil, float age, float guard, float punch, float t, int seed, boolean own) {
		float in = right ? 1f : -1f, cx = -in;
		int most = own ? 1 : 3, hot = Math.min(most, punch > 0.6f ? 3 : punch > 0.25f ? 2 : punch > 0.02f ? 1 : 0);
		// the palm, the fingers side by side, each a little longer or shorter, the thumb over them
		stone(p, soil, 0, cx, 8.5f, 0.1f, 4.15f, 1.95f, 3.25f, 0, 0, 0, age, 0f, 0, hot, most, seed);
		for (int i = 0; i < 4; i++) {
			float d = (i - 1.5f) * 2.16f, long_ = i == 0 || i == 3 ? 1.95f : 2.30f;
			stone(p, soil, 1 + i, cx + d, 10.3f + long_, 0.15f, 1.01f, long_, 2.95f - 0.12f * Math.abs(i - 1.5f), 0, 0, 0, age, 1.2f + 0.5f * i, 1, hot, most, seed);
		}
		stone(p, soil, 5, cx + 1.55f * in, 10.7f, -3.55f, 2.45f, 1.85f, 1.35f, 0, 0, -13f * in, age, 3.4f, 1, hot, most, seed);
		stone(p, soil, 6, cx, 5.75f, 0f, 3.05f, 0.62f, 3.05f, 0, 0, 0, age, 0.8f, 2, hot, most, seed);
		// plates over the forearm, slid towards the wrist and wider while they block
		float g = Rand.smooth(0f, 1f, guard);
		stone(p, soil, 7, cx - 2.55f * in, 3.0f + 2.6f * g, 0f, 0.62f + 0.12f * g, 1.75f + 1.4f * g, 1.65f + 1.5f * g, 0, 0, 0, age, 2.4f, 0, hot, most, seed);
		stone(p, soil, 8, cx, 2.6f + 3.4f * g, 2.65f + 0.7f * g, 1.65f + 2.0f * g, 1.65f + 2.2f * g, 0.62f + 0.2f * g, 0, 0, 0, age, 2.9f, g > 0.5f ? 0 : 0, hot, most, seed);
		// loose stones hanging round it
		float here = Rand.smooth(4f, 10f, age);
		for (int i = 0; i < 4 && !own; i++) {
			int r = seed + 71 * i;
			float a = i * 1.5708f + t * 0.06f * in, far = (4.4f + 1.2f * Rand.f(r, 1)) * PX, up = (2.2f + 4.2f * Rand.f(r, 2) + 0.7f * (float) Math.sin(t * 0.13f + i * 1.7f)) * PX, s = (0.55f + 0.45f * Rand.f(r, 3)) * PX * here;
			if (s < 0.004f) continue;
			p.block(0, soil.rock(), Ink.JADE, 0).seed(r);
			Rubble.piece(p, cx * PX + (float) Math.cos(a) * far, up, (float) Math.sin(a) * far, s, s, s, t * 0.05f * (1 + i % 2), r);
		}
	}

	/** One block of it: its middle and half sizes in sixteenths, how it is turned (degrees), and the tick it comes. */
	private static void stone(Paint p, Soil soil, int i, float x, float y, float z, float hx, float hy, float hz, float rx, float ry, float rz, float age, float at, int pale, int hot, int most, int seed) {
		float t = age - at, k = Rand.clamp01(t / FLIGHT);
		if (t <= 0f) return;
		float left = 1f - Rand.out(k, 2.4f), snap = t > FLIGHT && t < FLIGHT + 3f ? 0.12f * (1f - (t - FLIGHT) / 3f) : 0f, size = (0.3f + 0.7f * Rand.smooth(0f, 0.7f, k)) * (1f + snap);
		float ox = Rand.s(seed + i, 1) * 9f * left, oy = (9f + 7f * Rand.f(seed + i, 2)) * left, oz = Rand.s(seed + i, 3) * 11f * left;
		TURN.identity().translate((x + ox) * PX, (y + oy) * PX, (z + oz) * PX).rotateZYX(rad(rz) + 2f * left * Rand.s(seed + i, 4), rad(ry) + 2f * left * Rand.s(seed + i, 5), rad(rx) + 2f * left).scale(size);
		Paint.Move m = p.move(TURN);
		float a = hx * PX, b = hy * PX, c = hz * PX, worn = Math.min(0.04f, 0.32f * Math.min(a, Math.min(b, c)));
		int heat = Math.min(most, Math.max(hot, t < FLIGHT + 2f ? 2 : t < FLIGHT + 6f ? 1 : 0));
		STONE.block(a, b, c, worn, soil.rock(), soil.rock(), seed + i * 13, 0.005f).pale(pale).fine().draw(p, Ink.JADE, heat, 1f, 1f);
		m.back();
	}

	private static float rad(float d) {
		return d * 0.017453292f;
	}

	/** What a punch does to the air, hit or miss: cream swooshes flung round off the fist and dashes flying along with it. */
	public static final class Blow extends Act {
		private static final Path RING = new Path();
		private static final Frame WAY = new Frame();
		private static final Vector3f AT = new Vector3f();

		private final float dx, dy, dz, size;

		/** It goes the unit way {@code (dx, dy, dz)}; {@code size} 1 seen by others, less in one's own view. */
		public Blow(float dx, float dy, float dz, float size) {
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.size = size;
			life = 7f;
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			WAY.set(ox, oy, oz, dx, dy, dz);
			float k = Rand.out((t + 0.5f) / 5.5f, 2.2f), w = size * 0.066f * (1f - Rand.smooth(2f, 6.8f, t));
			for (int n = 0; n < 3; n++) {
				// three swooshes chasing each other round the blow, the last of them further back
				float from = seed + n * 2.0944f + 1.1f * k, r = size * Rand.lerp(0.26f, 0.64f - 0.07f * n, k), long_ = 2.5f - 0.35f * n, ahead = size * (Rand.lerp(0.02f, 0.34f, k) - 0.13f * n);
				RING.clear();
				for (int i = 0; i <= 20; i++) {
					float f = i / 20f;
					WAY.round(ahead - size * 0.22f * (1f - f), r * (0.72f + 0.28f * f), from + long_ * f, AT);
					RING.add(AT);
				}
				RING.done();
				Grit.bold(p, RING, w, f -> Breeze.leaf(f, w), 1f, 1f, seed + n);
			}
			for (int i = 0; i < 6; i++) {
				float a = (i + 0.6f * Rand.f(seed, i)) / 6f * Grit.TAU, q = size * Rand.in(seed, i + 10, 0.24f, 0.40f), head = size * (Rand.lerp(-0.35f, 0.55f, k) + 0.25f * Rand.f(seed, i + 20)), long_ = size * Rand.in(seed, i + 30, 0.35f, 0.65f) * (1f - Rand.smooth(1.5f, 6f, t));
				WAY.round(head, q, a, AT);
				Grit.dash(p, AT.x, AT.y, AT.z, dx, dy, dz, 0.045f * size, long_, 1f - Rand.smooth(3.5f, 7f, t), seed + i);
			}
		}
	}
}
