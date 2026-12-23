package com.avatarbending.client.look.earth;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stuff;

/**
 * Stone Armor (decision 139): a suit of hewn stones, as in its symbol: a cube on each shoulder with a pale top, plates in
 * chevrons over the chest, a helmet with a slit for the eyes. The stones fly up out of the ground and lock on one after
 * the other from the feet to the crest. Worn, they crack, and the first ones break off before all of it does. Each stone
 * is drawn in the space of the body part that carries it, so the suit moves with every animation.
 */
public final class Armor {
	/** The body parts, in the order they are drawn. */
	public static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, LEFT_ARM = 3, RIGHT_LEG = 4, LEFT_LEG = 5;
	/** How high each part's own origin is over the ground, in sixteenths. */
	private static final float[] OVER = {24f, 24f, 22f, 22f, 12f, 12f};

	/**
	 * One stone: the part it sits on, its middle and half sizes there (sixteenths of a block, y up, z to the front, x to the
	 * wearer's left), how it is turned (degrees), the tick it comes, from which wear on it is gone (4 never), pale or not.
	 */
	private record Stone(int part, float x, float y, float z, float hx, float hy, float hz, float rx, float ry, float rz, float at, int lost, int pale) {
	}

	private static final List<Stone> SUIT = new ArrayList<>();

	static {
		for (int side = -1; side <= 1; side += 2) {
			int leg = side < 0 ? RIGHT_LEG : LEFT_LEG, arm = side < 0 ? RIGHT_ARM : LEFT_ARM;
			// one side a hair smaller than the other, so stones that touch never fight for the same pixels
			float s = side < 0 ? 1f : 0.985f, w = side < 0 ? 0f : 0.6f;
			add(leg, 0, -11.15f, 0.9f, 2.62f * s, 0.95f, 3.25f * s, 0, 0, 0, w, 4, 0);
			add(leg, 0, -8.5f, 0, 2.62f * s, 1.75f, 2.62f * s, 0, 0, 0, 1.4f + w, 4, 0);
			add(leg, 0, -5.55f, 2.25f, 1.55f, 1.40f, 1.15f, -6, 0, 0, 2.8f + w, 3, 1);
			add(leg, 0.1f * side, -1.9f, 2.45f, 1.95f, 1.95f, 0.62f, -7, 0, 0, 3.8f + w, 2, 0);
			add(leg, 2.35f * side, -2.0f, 0, 0.62f, 2.05f, 2.05f, 0, 0, 5 * side, 3.4f + w, 4, 0);
			add(leg, 0.1f * side, -2.9f, -2.45f, 1.90f * s, 2.35f, 0.60f, 5, 0, 0, 4.2f + w, 3, 0);
			// the arm hangs a pixel outside its own pivot
			float c = side;
			add(arm, c, -7.2f, 0, 2.62f * s, 1.75f, 2.62f * s, 0, 0, 0, 6f + w, 4, 0);
			add(arm, c + 2.75f * side, -6.9f, 0, 0.55f, 2.30f, 1.45f, 0, 0, 0, 7.4f + w, 2, 0);
			add(arm, c + 0.75f * side, -2.35f, 0, 2.75f, 0.85f, 2.85f, 0, 0, 7 * side, 8f + w, 3, 0);
			add(arm, c + 1.10f * side, 1.35f, 0, 3.05f, 2.45f, 3.25f, 0, 0, 9 * side, 9.4f + w, 4, 1);
			// the chevrons over the chest, two plates each, the uppermost pale
			add(BODY, 2.00f * side, -2.05f, 2.75f, 2.40f, 1.05f, 0.80f, 0, 12 * side, 25 * side, 7.2f, 4, 2);
			add(BODY, 1.95f * side, -4.75f, 2.65f, 2.35f, 1.10f, 0.75f, 0, 10 * side, 25 * side, 6.2f, 4, 0);
			add(BODY, 1.80f * side, -7.45f, 2.55f, 2.15f, 1.10f, 0.70f, 0, 8 * side, 25 * side, 5.2f, 3, 0);
			add(BODY, 2.65f * side, 0.35f, -0.1f, 1.45f, 0.75f, 2.45f, 0, 0, -6 * side, 8.4f, 4, 0);
			add(BODY, 4.35f * side, -10.95f, 0, 0.55f, 1.05f, 2.35f, 0, 0, 0, 4.6f, 4, 0);
			add(HEAD, 4.65f * side, 4.55f, -0.7f, 0.72f, 3.35f, 3.95f, 0, 0, 0, 10.8f + w, 4, 0);
			add(HEAD, 3.35f * side, 1.35f, 4.35f, 1.55f, 1.35f, 0.78f, 0, 8 * side, 0, 10f + w, 3, 0);
		}
		add(BODY, 0, -10.95f, 2.45f, 4.25f, 1.05f, 0.62f, 0, 0, 0, 4.2f, 4, 0);
		add(BODY, 0, -10.95f, -2.45f, 4.25f, 1.05f, 0.62f, 0, 0, 0, 4.4f, 4, 0);
		add(BODY, 0, -10.5f, 3.05f, 1.15f, 1.15f, 0.70f, 0, 0, 45, 5f, 2, 1);
		add(BODY, 0, -4.75f, -2.70f, 4.10f, 4.55f, 0.72f, 0, 0, 0, 5.6f, 4, 0);
		for (int i = 0; i < 3; i++) add(BODY, 0, -7.9f + 3.1f * i, -3.75f, 1.05f - 0.05f * i, 1.10f, 0.75f, 0, 0, 0, 6.4f + i, i == 1 ? 3 : 4, 1);
		add(HEAD, 0, 4.25f, -4.65f, 4.25f, 3.75f, 0.72f, 0, 0, 0, 10.2f, 4, 0);
		add(HEAD, 0, 0.55f, 4.65f, 2.20f, 0.85f, 0.85f, 0, 0, 0, 9.8f, 4, 0);
		add(HEAD, 0, 6.75f, 4.55f, 4.60f, 0.95f, 0.78f, 9, 0, 0, 11.8f, 4, 0);
		add(HEAD, 0, 8.55f, -0.1f, 4.80f, 1.05f, 4.95f, 0, 0, 0, 12.6f, 4, 0);
		add(HEAD, 0, 10.15f, 0.5f, 1.35f, 0.95f, 3.35f, 0, 0, 0, 13.6f, 2, 1);
	}

	private static void add(int part, float x, float y, float z, float hx, float hy, float hz, float rx, float ry, float rz, float at, int lost, int pale) {
		SUIT.add(new Stone(part, x, y, z, hx, hy, hz, rx, ry, rz, at, lost, pale));
	}

	/** Ticks until the whole suit is on. */
	public static final float DONE = 22f;
	private static final float FLIGHT = 7f, PX = 1f / 16f;
	private static final Hewn STONE = new Hewn();
	private static final Matrix4f TURN = new Matrix4f();

	private Armor() {
	}

	/**
	 * Draws the stones one body part carries, with the pen in that part's own space (as the game's models have it: y down,
	 * the front at -z). {@code age} is how long ago the suit was called up, {@code wear} 1 whole, 2 cracked, 3 about to break.
	 */
	public static void draw(Paint p, int part, Soil soil, float age, int wear, int seed) {
		for (int i = 0; i < SUIT.size(); i++) {
			Stone s = SUIT.get(i);
			if (s.part != part || wear >= s.lost) continue;
			float t = age - s.at, k = Rand.clamp01(t / FLIGHT);
			if (t <= 0f) continue;
			// out of the ground beside the feet, turning, and home with a snap
			float home = Rand.out(k, 2.6f), left = 1f - home, snap = t > FLIGHT && t < FLIGHT + 4f ? 0.09f * (1f - (t - FLIGHT) / 4f) : 0f, size = (0.35f + 0.65f * Rand.smooth(0f, 0.7f, k)) * (1f + snap);
			float ax = s.x + (part == RIGHT_ARM || part == RIGHT_LEG ? -4f : part == LEFT_ARM || part == LEFT_LEG ? 4f : 0f), az = s.z, l = Math.max(0.6f, (float) Math.sqrt(ax * ax + az * az));
			float far = 15f + 8f * Rand.f(seed + i, 1), down = OVER[part] + s.y - 1f;
			float x = s.x + ax / l * far * left + 3f * Rand.s(seed + i, 2) * left, y = s.y - down * (float) Math.pow(1f - k, 1.6), z = s.z + az / l * far * left + 3f * Rand.s(seed + i, 3) * left;
			TURN.identity().scale(1f, -1f, -1f).translate(x * PX, y * PX, z * PX).rotateZYX(rad(s.rz) + 1.9f * left * Rand.s(seed + i, 4), rad(s.ry) + 2.6f * left * Rand.s(seed + i, 5), rad(s.rx) + 2.2f * left * Rand.s(seed + i, 6))
					.scale(size);
			Paint.Move m = p.move(TURN);
			Stuff rock = soil.rock();
			float hx = s.hx * PX, hy = s.hy * PX, hz = s.hz * PX, worn = Math.min(0.045f, 0.30f * Math.min(hx, Math.min(hy, hz)));
			boolean fresh = t < FLIGHT + 7f;
			int heat = fresh ? t < FLIGHT + 3f ? 2 : 1 : wear >= 3 ? 2 : wear == 2 ? 1 : 0;
			STONE.block(hx, hy, hz, worn, rock, rock, seed + i * 13, 0.006f).pale(s.pale).fine().draw(p, fresh ? Ink.JADE : Ink.EARTH, heat, 1f, 1f);
			m.back();
		}
	}

	private static float rad(float d) {
		return d * 0.017453292f;
	}
}
