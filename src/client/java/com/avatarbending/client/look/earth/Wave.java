package com.avatarbending.client.look.earth;

import org.joml.Matrix4f;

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
import com.avatarbending.client.look.air.Breeze;

/**
 * Earth Wave (decision 139): the ground itself rises in square pillars under its rider, as in its symbol. The pillars
 * stand on the world's own grid, torn up out of the ground: some still wear its turf, some are bare soil, some dressed
 * stone, so the wave stands out on any ground. They spring up before the wave, carry the rider level and sink back step by
 * step behind, like keys being played. The crest is a crescent: its two shoulders are the highest, run ahead and lean in
 * like the claws of a painted wave. Dust flies off them like spray, cream strokes sweep up its flanks, dust and small
 * blocks are thrown out at its foot, and the ground it has passed over stays cracked for a moment. When the rider steps off, all of it settles.
 */
public final class Wave extends Act {
	private static final Matrix4f TURN = new Matrix4f();
	private static final Path LINE = new Path();
	private static final int MOST = 170, REACH = 6;
	/** What a pillar shows on top. */
	private static final int TURF = 0, TORN = 1, STONE = 2;
	/** The wave from its tail to its foot in front: how far before the rider, and how high there, 1 the rider's own height. */
	private static final float[] ALONG = {-4.8f, -3.4f, -2.1f, -1.0f, 0.8f, 1.5f, 2.3f, 3.0f, 3.5f}, ROLLING = {0f, 0.28f, 0.64f, 1f, 1f, 1.16f, 1.34f, 0.62f, 0f}, STILL = {0f, 0f, 0.40f, 1f, 1f, 0.86f, 0.40f, 0f, 0f};

	private final Lands lands;
	private final int[] cx = new int[MOST], cz = new int[MOST], when = new int[MOST], kind = new int[MOST];
	private final double[] foot = new double[MOST], was = new double[MOST], now = new double[MOST];
	/** How fast it rises or sinks, and how far its top leans over (x and z), a tick ago and now. */
	private final float[] pace = new float[MOST], leanX = new float[MOST], leanZ = new float[MOST], leantX = new float[MOST], leantZ = new float[MOST];
	private final Soil[] soil = new Soil[MOST];
	private int n;
	/** Where it goes (a unit way), how fast (0 still, 1 its full speed), and how high its rider stands. */
	private float dx, dz = 1f, go, went, high = 1.4f;
	private double fromX, fromY, fromZ;
	/** How far it has come since the last cracks it left behind. */
	private float come;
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

	/** How high the ground stands there, 1 the rider's own height. */
	private float shape(float along, float across) {
		float a = Math.abs(across), z = along - 0.55f * Rand.smooth(0.9f, 2.4f, a) * go;
		if (a > 3.3f || z <= ALONG[0]) return 0f;
		for (int i = 1; i < ALONG.length; i++) {
			if (z >= ALONG[i]) continue;
			float f = (z - ALONG[i - 1]) / (ALONG[i] - ALONG[i - 1]);
			float v = Rand.lerp(Rand.lerp(STILL[i - 1], STILL[i], f), Rand.lerp(ROLLING[i - 1], ROLLING[i], f), go);
			return v * ((a < 0.9f ? 1f : a < 2.5f ? Rand.lerp(1f, 0.62f, (a - 0.9f) / 1.6f) : Rand.lerp(0.62f, 0f, (a - 2.5f) / 0.8f)) + 0.62f * go * claw(z, a));
		}
		return 0f;
	}

	/** How much of a shoulder it is there: 0 the middle and the tail, 1 the claw at either side of the crest. */
	private static float claw(float along, float a) {
		return Rand.smooth(0.1f, 1.9f, along) * Rand.smooth(1.0f, 1.9f, a) * (1f - Rand.smooth(2.6f, 3.3f, a));
	}

	@Override
	public void tick(Stage s) {
		boolean ridden = left++ < 2;
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		if (ridden) {
			for (int i = -REACH; i <= REACH; i++) {
				for (int j = -REACH; j <= REACH; j++) {
					float px = (float) (bx + i + 0.5 - x), pz = (float) (bz + j + 0.5 - z), across = px * dz - pz * dx;
					if (shape(px * dx + pz * dz, across) < 0.10f || n >= MOST || find(bx + i, bz + j) >= 0) continue;
					double f = s.ground.floor(bx + i + 0.5, y + 1.8, bz + j + 0.5);
					if (Double.isNaN(f) || f > y + 1.05 || f < y - 4.0) continue;
					cx[n] = bx + i;
					cz[n] = bz + j;
					foot[n] = was[n] = now[n] = f;
					pace[n] = leanX[n] = leanZ[n] = leantX[n] = leantZ[n] = 0f;
					when[n] = age;
					// the shoulders are mostly stone, the rest soil with some of its turf left
					float r = Rand.f(cx[n] * 73856093 ^ cz[n] * 19349663, 7), stone = Rand.lerp(0.20f, 0.62f, Rand.smooth(1.0f, 2.0f, Math.abs(across)));
					kind[n] = r < stone ? STONE : r < stone + (1f - stone) * 0.60f ? TORN : TURF;
					soil[n++] = lands.at(bx + i + 0.5, f - 0.5, bz + j + 0.5);
				}
			}
		}
		for (int i = n - 1; i >= 0; i--) {
			was[i] = now[i];
			leantX[i] = leanX[i];
			leantZ[i] = leanZ[i];
			float px = (float) (cx[i] + 0.5 - x), pz = (float) (cz[i] + 0.5 - z), along = px * dx + pz * dz, across = px * dz - pz * dx;
			int r = cx[i] * 73856093 ^ cz[i] * 19349663;
			float v = ridden ? shape(along, across) : 0f;
			double to = v <= 0.02f ? foot[i] - 0.1 : y + high * v + (0.20f * Rand.s(r, 1) + 0.03f * (float) Math.sin(age * 0.5f + r)) * Math.min(1f, v * 1.4f);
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
				if (ridden) now[i] = Math.min(now[i], y + high * Math.max(1.30, v + 0.12));
			}
			// the crest leans on ahead, its shoulders in towards each other
			float l = ridden ? 0.40f * go * Rand.smooth(0.9f, 2.3f, along) : 0f, in = ridden ? -Math.signum(across) * 0.34f * go * claw(along, Math.abs(across)) : 0f;
			leanX[i] += (dx * l + dz * in - leanX[i]) * 0.4f;
			leanZ[i] += (dz * l - dx * in - leanZ[i]) * 0.4f;
			if (now[i] < foot[i] + 0.03 && v <= 0.02f) {
				int last = --n;
				cx[i] = cx[last];
				cz[i] = cz[last];
				when[i] = when[last];
				kind[i] = kind[last];
				foot[i] = foot[last];
				was[i] = was[last];
				now[i] = now[last];
				pace[i] = pace[last];
				leanX[i] = leanX[last];
				leanZ[i] = leanZ[last];
				leantX[i] = leantX[last];
				leantZ[i] = leantZ[last];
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
		come += (float) Math.hypot(x - fromX, z - fromZ);
		if (come > 2.1f) {
			come = 0f;
			s.play(new Furrow(here)).at(x - dx * 2.2 + dz * Rand.s(s.seed(), 1) * 0.5, y + 0.02, z - dz * 2.2 - dx * Rand.s(s.seed(), 2) * 0.5);
		}
		for (int k = 0; k < 6; k++) {
			// a bow wave of dust, rolling out to both sides of its foot
			int q = s.seed();
			float side = (k & 1) == 0 ? 1f : -1f, a = Rand.in(q, 0, 0.6f, 3.0f) * side, f = 3.1f - 0.30f * Math.abs(a);
			if (Rand.f(q, 5) > go) continue;
			s.motes.add(Motes.Kind.DUST, Ink.DUST, pale, x + dx * f + dz * a, y + 0.2, z + dz * f - dx * a, dx * 0.16 * go + dz * side * 0.12, 0.04 + 0.03 * Rand.f(q, 6), dz * 0.16 * go - dx * side * 0.12, Rand.in(q, 1, own ? 0.20f : 0.30f, own ? 0.38f : 0.62f), 22);
		}
		for (int k = 0; k < 2; k++) {
			// blocks breaking off the claws and flying on ahead
			int q = s.seed();
			if (Rand.f(q, 0) > 0.62f * go) continue;
			float side = k == 0 ? 1f : -1f, a = side * Rand.in(q, 1, 1.4f, 2.7f), v = 0.60f * go;
			s.rubble.add(here.piece(Rand.f(q, 2)), x + dx * 2.6 + dz * a, y + high * 1.3, z + dz * 2.6 - dx * a, dx * v + Rand.s(q, 3) * 0.10 + dz * side * 0.07, 0.16 + 0.18 * Rand.f(q, 4), dz * v + Rand.s(q, 5) * 0.10 - dx * side * 0.07, Rand.in(q, 6, 0.08f, 0.19f), 26);
		}
		for (int k = 0; k < 3; k++) {
			// dust torn off the claws, as spray flies off a breaking wave
			int q = s.seed();
			if (Rand.f(q, 0) > go) continue;
			float a = (Rand.f(q, 1) < 0.5f ? 1f : -1f) * Rand.in(q, 2, own ? 1.7f : 0.8f, 2.7f), v = Rand.in(q, 3, 0.62f, 0.88f) * go;
			s.motes.add(Motes.Kind.DUST, Ink.DUST, pale, x + dx * 2.6 + dz * a, y + high * Rand.in(q, 4, 1.25f, 1.75f), z + dz * 2.6 - dx * a, dx * v, 0.06 + 0.05 * Rand.f(q, 5), dz * v, Rand.in(q, 6, 0.14f, 0.32f), 13);
		}
		if ((age & 1) == 0) {
			// what the sinking tail leaves in the air
			int q = s.seed();
			float a = Rand.s(q, 7) * 1.6f;
			s.motes.add(Motes.Kind.DUST, Ink.DUST, pale, x - dx * 3.6 + dz * a, y + 0.25, z - dz * 3.6 - dx * a, 0, 0.03, 0, Rand.in(q, 8, 0.32f, 0.56f), 24);
		}
	}

	/** The cracks it leaves in the ground it has rolled over: they close again before long. */
	private static final class Furrow extends Act {
		private static final float R = 1.9f;
		private Decal ground;

		Furrow(Soil soil) {
			life = 34f;
		}

		@Override
		public void tick(Stage s) {
			if (age == 1) ground = new Decal(s.ground, x, y, z, R);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (ground == null) return;
			float spread = Rand.out((t + 0.5f) / 5f, 2f);
			p.use(Layer.MARK, Rift.FORM, Ink.JADE).grain(Paint.G16).seed(seed).tone(p.light, spread, 0.75f * (1f - Rand.smooth(4f, 16f, t))).life(1f - Rand.smooth(0.55f, 1f, t / life));
			ground.draw(p, ox, oy, oz, R, R * spread);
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
			float px = (float) (cx[i] + 0.5 - x), pz = (float) (cz[i] + 0.5 - z), along = px * dx + pz * dz, young = t - when[i];
			float lx = Rand.lerp(leantX[i], leanX[i], part), lz = Rand.lerp(leantZ[i], leanZ[i], part), l = (float) Math.sqrt(lx * lx + lz * lz);
			// the light of the bending is in the cracks of what is just being torn up
			int heat = left > 1 ? 0 : young < 5f && age < 8 ? 2 : along > 1.2f && go > 0.3f && kind[i] != TURF ? 1 + (r >> 5 & 1) : 0;
			TURN.translation(ox + px, oy + (float) (foot[i] - y), oz + pz);
			if (l > 1e-3f) TURN.rotate(l, lz / l, 0f, -lx / l);
			Paint.Move m = p.move(TURN);
			// a hair apart, so the gaps between them show each one
			float half = 0.485f - 0.02f * Rand.f(r, 3), low = -0.04f - 0.5f * l, deep = 0.95f + 0.5f * Rand.f(r, 4);
			Soil g = soil[i];
			switch (kind[i]) {
				case STONE -> Wall.pillar(p, 0f, 0f, 0f, low, top, half, half, 0.07f, deep, 0.035f, new Soil(g.rock(), g.rock(), g.rock(), g.dust()), heat, 1f, r & 0x3FFF, 1);
				case TORN -> Wall.pillar(p, 0f, 0f, 0f, low, top, half, half, 0.07f, deep, 0.028f, new Soil(g.body(), g.body(), g.rock(), g.dust()), heat, 1f, r & 0x3FFF, 0);
				default -> Wall.pillar(p, 0f, 0f, 0f, low, top, half, half, 0.07f, deep, 0.028f, g, heat, 1f, r & 0x3FFF, 0);
			}
			m.back();
		}
		float speed = Rand.lerp(went, go, part);
		if (left > 1 || speed < 0.1f) return;
		// where it is this very moment, for what goes with the rider
		float bx = ox + (float) (fromX - x) * (1f - part), by = oy + (float) (fromY - y) * (1f - part), bz = oz + (float) (fromZ - z) * (1f - part);
		for (int side = -1; side <= 1; side += 2) {
			for (int k = 0; k < 2; k++) swoosh(p, bx, by, bz, side, k, t, Rand.smooth(0.1f, 0.6f, speed));
		}
	}

	/** A cream stroke along one flank, as in the symbol: it sweeps up out of the tail towards the claw, low beside the stones. */
	private void swoosh(Paint p, float bx, float by, float bz, int side, int k, float t, float shown) {
		// each is painted again and again: the brush runs along it, then it dries from its tail
		float turn = t / (15f + 4f * k) + k * 0.45f + (side < 0 ? 0.22f : 0f), u = turn - (float) Math.floor(turn), head = Rand.out(u / 0.50f, 1.6f), tail = Rand.smooth(0.36f, 1f, u);
		if (head - tail < 0.05f) return;
		float from = k == 0 ? -3.8f : -2.6f, to = k == 0 ? 2.2f : 2.7f, wide = k == 0 ? 2.95f : 3.35f, up = high * (k == 0 ? 1.05f : 0.40f);
		LINE.clear();
		for (int i = 0; i <= 24; i++) {
			float f = Rand.lerp(tail, head, i / 24f), out = wide - 0.55f * f * f;
			LINE.add(bx + dx * Rand.lerp(from, to, f) + dz * side * out, by + 0.16f + up * (float) Math.pow(f, 2.3), bz + dz * Rand.lerp(from, to, f) - dx * side * out);
		}
		LINE.done();
		Grit.leaf(p, LINE, (k == 0 ? 0.135f : 0.085f) * (own ? 0.7f : 1f) * shown, 1f, seed + side + k * 5);
	}
}
