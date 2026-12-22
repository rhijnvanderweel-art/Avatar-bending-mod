package com.avatarbending.client.look.earth;

import org.joml.Matrix4f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.look.air.Breeze;

/**
 * Earth Wave (decision 139): the ground itself rises in square pillars under its rider, as in its symbol. The pillars
 * stand on the world's own grid, each wearing the ground of its place: they spring up before the wave, lean into it at
 * the crest, carry the rider level and sink back step by step behind, like keys being played, while two cream strokes
 * curl over the crest and dust and small blocks are thrown ahead. When the rider steps off, all of it settles.
 */
public final class Wave extends Act {
	private static final Matrix4f TURN = new Matrix4f();
	private static final Path LINE = new Path();
	private static final int MOST = 150, REACH = 6;
	/** The wave from its tail to its foot in front: how far before the rider, and how high there, 1 the rider's own height. */
	private static final float[] ALONG = {-4.6f, -3.3f, -2.1f, -1.0f, 0.8f, 1.5f, 2.3f, 3.0f, 3.7f}, ROLLING = {0f, 0.30f, 0.66f, 1f, 1f, 1.20f, 1.38f, 0.55f, 0f}, STILL = {0f, 0f, 0.40f, 1f, 1f, 0.86f, 0.40f, 0f, 0f};

	private final Lands lands;
	private final int[] cx = new int[MOST], cz = new int[MOST], when = new int[MOST];
	private final double[] foot = new double[MOST], was = new double[MOST], now = new double[MOST];
	private final float[] pace = new float[MOST], lean = new float[MOST], leant = new float[MOST];
	private final Soil[] soil = new Soil[MOST];
	private int n;
	/** Where it goes (a unit way), how fast (0 still, 1 its full speed), and how high its rider stands. */
	private float dx, dz = 1f, go, went, high = 1.4f;
	private double fromX, fromY, fromZ;
	private int left;
	/** Seen through the rider's own eyes: the strokes keep out of the view. */
	public boolean own;

	public Wave(Lands lands) {
		this.lands = lands;
		life = 1e9f;
	}

	/**
	 * Every tick it is ridden: where the rider's feet are over ({@code y} the ground there), the unit way it goes, how fast
	 * (0 to 1) and how high the rider stands.
	 */
	public void steer(double x, double y, double z, float dx, float dz, float speed, float high) {
		if (age == 0) {
			fromX = x;
			fromY = y;
			fromZ = z;
		} else {
			fromX = this.x;
			fromY = this.y;
			fromZ = this.z;
		}
		at(x, y, z);
		this.dx = dx;
		this.dz = dz;
		went = go;
		go += (Rand.clamp01(speed) - go) * 0.3f;
		this.high = high;
		left = 0;
	}

	private float shape(float along, float across) {
		float a = Math.abs(across), z = along + 0.30f * a * go;
		if (a > 3.1f || z <= ALONG[0]) return 0f;
		for (int i = 1; i < ALONG.length; i++) {
			if (z >= ALONG[i]) continue;
			float f = (z - ALONG[i - 1]) / (ALONG[i] - ALONG[i - 1]);
			float v = Rand.lerp(Rand.lerp(STILL[i - 1], STILL[i], f), Rand.lerp(ROLLING[i - 1], ROLLING[i], f), go);
			return v * (a < 0.9f ? 1f : a < 1.9f ? Rand.lerp(1f, 0.70f, a - 0.9f) : Rand.lerp(0.70f, 0f, (a - 1.9f) / 1.2f));
		}
		return 0f;
	}

	@Override
	public void tick(Stage s) {
		boolean ridden = left++ < 2;
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		if (ridden) {
			for (int i = -REACH; i <= REACH; i++) {
				for (int j = -REACH; j <= REACH; j++) {
					float px = (float) (bx + i + 0.5 - x), pz = (float) (bz + j + 0.5 - z);
					if (shape(px * dx + pz * dz, px * dz - pz * dx) < 0.10f || n >= MOST || find(bx + i, bz + j) >= 0) continue;
					double f = s.ground.floor(bx + i + 0.5, y + 1.8, bz + j + 0.5);
					if (Double.isNaN(f) || f > y + 1.05 || f < y - 4.0) continue;
					cx[n] = bx + i;
					cz[n] = bz + j;
					foot[n] = was[n] = now[n] = f;
					pace[n] = lean[n] = leant[n] = 0f;
					when[n] = age;
					soil[n++] = lands.at(bx + i + 0.5, f - 0.5, bz + j + 0.5);
				}
			}
		}
		for (int i = n - 1; i >= 0; i--) {
			was[i] = now[i];
			leant[i] = lean[i];
			float px = (float) (cx[i] + 0.5 - x), pz = (float) (cz[i] + 0.5 - z), along = px * dx + pz * dz, across = px * dz - pz * dx;
			int r = cx[i] * 73856093 ^ cz[i] * 19349663;
			float v = ridden ? shape(along, across) : 0f;
			double to = v <= 0.02f ? foot[i] - 0.1 : y + high * v + (0.17f * Rand.s(r, 1) + 0.03f * (float) Math.sin(age * 0.5f + r)) * Math.min(1f, v * 1.4f);
			if (ridden && Math.max(Math.abs(px), Math.abs(pz)) < 0.98f) {
				// under the rider they stand level, whatever happens
				now[i] = age < 2 ? (foot[i] + y + high) * 0.5 : y + high - 0.012;
				pace[i] = 0f;
			} else if (to > now[i]) {
				pace[i] = pace[i] * 0.55f + (float) (to - now[i]) * 0.42f;
				now[i] += pace[i];
			} else {
				// sinking back, the ones left behind all at once
				float k = ridden ? 0.30f : px * px + pz * pz < 8f ? 1.3f : 0.16f + 0.10f * Rand.f(r, 2);
				pace[i] = pace[i] * 0.45f + (float) (to - now[i]) * k * 0.7f;
				now[i] += pace[i];
				// going down a step the crest comes along at once, or it would stand before the rider's eyes
				if (ridden) now[i] = Math.min(now[i], y + high * 1.5);
			}
			float l = ridden ? 0.36f * go * Rand.smooth(0.9f, 2.3f, along) * Rand.smooth(3.2f, 1.6f, Math.abs(across)) : 0f;
			lean[i] += (l - lean[i]) * 0.4f;
			if (now[i] < foot[i] + 0.03 && v <= 0.02f) {
				int last = --n;
				cx[i] = cx[last];
				cz[i] = cz[last];
				when[i] = when[last];
				foot[i] = foot[last];
				was[i] = was[last];
				now[i] = now[last];
				pace[i] = pace[last];
				lean[i] = lean[last];
				leant[i] = leant[last];
				soil[i] = soil[last];
				soil[last] = null;
			}
		}
		if (n == 0 && !ridden) life = age;
		if (left == 2 && age > 1) settle(s);
		if (ridden) spray(s);
	}

	private int find(int x, int z) {
		for (int i = 0; i < n; i++) if (cx[i] == x && cz[i] == z) return i;
		return -1;
	}

	/** What it throws up on its way. */
	private void spray(Stage s) {
		Soil here = n > 0 ? soil[0] : lands.at(x, y - 0.5, z);
		int pale = Breeze.pale(here.dust());
		if (age == 1) {
			Grit.dust(s, x, y + 0.2, z, here.dust(), 14, 1.6f, 0.15f, 0.03f, 0.34f, 20);
			Grit.blocks(s, x, y, z, here, 12, 1.6f, 0.13f, 0.34f, 0.12f, 28);
			return;
		}
		if (go < 0.12f) return;
		for (int k = 0; k < 4; k++) {
			// a bow wave of dust, thrown out to both sides of its foot
			int q = s.seed();
			float side = (k & 1) == 0 ? 1f : -1f, a = Rand.in(q, 0, 0.3f, 2.5f) * side, f = 2.9f - 0.40f * Math.abs(a);
			if (Rand.f(q, 5) > go) continue;
			s.motes.add(Motes.Kind.DUST, Ink.DUST, pale, x + dx * f + dz * a, y + 0.2, z + dz * f - dx * a, dx * 0.10 * go + dz * side * 0.13, 0.05, dz * 0.10 * go - dx * side * 0.13, Rand.in(q, 1, 0.24f, 0.46f), 20);
		}
		int q = s.seed();
		if (Rand.f(q, 0) < 0.75f * go) {
			float a = Rand.s(q, 1) * 1.8f, v = 0.62f * go;
			s.rubble.add(here.piece(Rand.f(q, 2)), x + dx * 2.4 + dz * a, y + high * 1.1, z + dz * 2.4 - dx * a, dx * v + Rand.s(q, 3) * 0.10 + dz * a * 0.05, 0.16 + 0.18 * Rand.f(q, 4), dz * v + Rand.s(q, 5) * 0.10 - dx * a * 0.05,
					Rand.in(q, 6, 0.07f, 0.16f), 26);
		}
		if ((age & 1) == 0) {
			// what the sinking tail leaves in the air
			float a = Rand.s(q, 7) * 1.3f;
			s.motes.add(Motes.Kind.DUST, Ink.DUST, pale, x - dx * 3.6 + dz * a, y + 0.25, z - dz * 3.6 - dx * a, 0, 0.02, 0, Rand.in(q, 8, 0.30f, 0.50f), 22);
		}
	}

	/** Its rider is gone: it falls apart where it stands. */
	private void settle(Stage s) {
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			if (now[i] - foot[i] < 0.5 || Rand.f(q, 0) < 0.3f) continue;
			s.rubble.add(soil[i].piece(Rand.f(q, 1)), cx[i] + 0.5, now[i], cz[i] + 0.5, Rand.s(q, 2) * 0.10 + dx * 0.10 * go, 0.10 + 0.14 * Rand.f(q, 3), Rand.s(q, 4) * 0.10 + dz * 0.10 * go, Rand.in(q, 5, 0.10f, 0.20f), 30);
			if ((i & 1) == 0) Grit.dust(s, cx[i] + 0.5, foot[i] + 0.3, cz[i] + 0.5, soil[i].dust(), 2, 0.4f, 0.07f, 0.02f, 0.34f, 22);
		}
	}

	@Override
	public void draw(Paint p, float ox, float oy, float oz, float t) {
		float part = Rand.clamp01(t - age);
		for (int i = 0; i < n; i++) {
			float top = (float) (was[i] + (now[i] - was[i]) * part - foot[i]);
			if (top < 0.05f) continue;
			int r = cx[i] * 73856093 ^ cz[i] * 19349663;
			float px = (float) (cx[i] + 0.5 - x), pz = (float) (cz[i] + 0.5 - z), along = px * dx + pz * dz, l = Rand.lerp(leant[i], lean[i], part), young = t - when[i];
			int heat = left > 1 ? 0 : young < 4f ? 2 : along > 1.0f && go > 0.3f ? 1 + (r >> 5 & 1) : Rand.f(r, 5) < 0.3f ? 1 : 0;
			Paint.Move m = p.move(TURN.translation(ox + px, oy + (float) (foot[i] - y), oz + pz).rotate(l, dz, 0f, -dx));
			// a hair apart, so the gaps between them show each one
			float half = 0.485f - 0.02f * Rand.f(r, 3);
			Wall.pillar(p, 0f, 0f, 0f, -0.04f - 0.5f * l, top, half, half, 0.07f, 0.95f + 0.5f * Rand.f(r, 4), 0.028f, soil[i], heat, 1f, r & 0x3FFF);
			m.back();
		}
		float speed = Rand.lerp(went, go, part);
		if (left > 1 || speed < 0.1f) return;
		// where it is this very moment, for what goes with the rider
		float bx = ox + (float) (fromX - x) * (1f - part), by = oy + (float) (fromY - y) * (1f - part), bz = oz + (float) (fromZ - z) * (1f - part);
		for (int side = -1; side <= 1; side += 2) {
			for (int k = 0; k < 3; k++) swoosh(p, bx, by, bz, side, k, t, Rand.smooth(0.1f, 0.6f, speed));
		}
	}

	/**
	 * A cream stroke along one side of it, thin at both ends, sweeping up out of its tail and over the crest, as in the
	 * symbol; the others are lower and shorter.
	 */
	private void swoosh(Paint p, float bx, float by, float bz, int side, int k, float t, float shown) {
		LINE.clear();
		// each is painted again and again: the brush runs along it, then it dries from its tail
		float turn = t / 15f + k * 0.37f + (side < 0 ? 0.18f : 0f), u = turn - (float) Math.floor(turn), head = Rand.out(u / 0.45f, 1.7f), tail = Rand.smooth(0.40f, 1f, u);
		if (head - tail < 0.05f) return;
		float low = own ? 0.30f : 1f, from = k == 0 ? -4.2f : k == 1 ? -2.6f : -3.4f, to = k == 0 ? 3.1f : k == 1 ? 2.4f : 2.0f, wide = k == 0 ? 2.15f : k == 1 ? 2.95f : 2.6f;
		float up = k == 0 ? (high + 0.95f) * low : k == 1 ? high * 0.60f * low : (high + 0.25f) * low;
		for (int i = 0; i <= 22; i++) {
			float f = Rand.lerp(tail, head, i / 22f), out = wide - 0.75f * f * f + 0.10f * (float) Math.sin(f * 5f + turn);
			LINE.add(bx + dx * Rand.lerp(from, to, f) + dz * side * out, by + 0.22f + up * (float) Math.pow(f, 2.2), bz + dz * Rand.lerp(from, to, f) - dx * side * out);
		}
		LINE.done();
		float widest = (k == 0 ? 0.21f : 0.13f) * (own ? 0.7f : 1f) * shown;
		Grit.leaf(p, LINE, widest, 1f, seed + side + k * 5);
	}
}
