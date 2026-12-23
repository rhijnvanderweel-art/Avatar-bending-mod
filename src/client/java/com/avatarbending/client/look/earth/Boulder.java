package com.avatarbending.client.look.earth;

import org.joml.Matrix4f;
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
import com.avatarbending.client.look.Rubble;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.look.air.Breeze;

/**
 * Boulder Throw (decision 139): a great square block torn out of the ground, turf still on it and its root of rock hanging
 * under it, light in its cracks while it is held, with small blocks of the same ground circling it, as in its symbol.
 * Thrown it tumbles, two cream strokes closing on it from behind, and where it strikes it breaks into its blocks.
 */
public final class Boulder {
	private static final Hewn STONE = new Hewn();
	private static final Matrix4f TURN = new Matrix4f();
	private static final Path LINE = new Path();
	private static final Vector3f SIDE = new Vector3f(), UP = new Vector3f();

	private Boulder() {
	}

	/** The block itself, turned by {@code turn}, {@code h} half a side; {@code heat} is the light in its cracks, 0 to 3. */
	public static void stone(Paint p, float x, float y, float z, Matrix4f turn, float h, Soil soil, int heat, float life, int seed) {
		Paint.Move m = p.move(TURN.translation(x, y, z).mul(turn));
		// the block: its root torn off rough, its sides hewn, turf on top
		STONE.start(seed, 0.11f * h).grid(-h, h, -h)
				.level(-1.18f * h, 0.22f * h, 0.26f * h, 0.08f * h, soil.rock())
				.level(-0.92f * h, 0.60f * h, 0.56f * h, 0.16f * h, soil.rock())
				.level(-0.60f * h, 0.90f * h, 0.92f * h, 0.20f * h, soil.body())
				.level(-0.30f * h, h, h, 0.16f * h, soil.body())
				.level(Math.max(-0.28f * h, h - Hewn.TURF), h, h, 0.14f * h, soil.top())
				.level(0.90f * h, h, h, 0.14f * h, soil.top())
				.level(h, 0.90f * h, 0.90f * h, 0.12f * h, soil.top());
		STONE.draw(p, Ink.JADE, heat, 1f, life);
		// lumps standing out of its sides, so no two are alike
		for (int i = 0; i < 4; i++) {
			int r = seed + 31 * i;
			float a = i * 1.5708f, s = h * Rand.in(r, 1, 0.24f, 0.40f), u = h * Rand.in(r, 2, -0.55f, 0.55f), v = h * Rand.in(r, 3, -0.5f, 0.45f), out = h - s * 0.45f;
			float c = (float) Math.cos(a), k = (float) Math.sin(a);
			Paint.Move at = p.move(c * out - k * u, v, k * out + c * u);
			STONE.cube(s, 0.10f * h, soil.piece(Rand.f(r, 4) * 0.5f + 0.4f), soil.body(), r, 0.03f * h).draw(p, Ink.JADE, 0, 0.97f, life);
			at.back();
		}
		m.back();
	}

	/**
	 * It hangs in the air ({@code grow} 0 to 1 while it comes up) and slowly turns, its cracks alight, small blocks
	 * circling it and earth trickling down.
	 */
	public static void held(Paint p, float x, float y, float z, float h, Soil soil, float grow, float t, int seed) {
		TILT.identity().rotateY(0.6f + 0.012f * t).rotateX(0.10f * (float) Math.sin(t * 0.07f) + 0.5f * (1f - grow)).rotateZ(0.08f * (float) Math.cos(t * 0.09f));
		stone(p, x, y, z, TILT, h, soil, grow < 1f ? 3 : 2, 1f, seed);
		moons(p, x, y, z, h, soil, grow, 0f, t, seed);
	}

	private static final Matrix4f TILT = new Matrix4f();

	/** How much smaller it is in its own bender's eyes while it hangs right before them. */
	private static final float SMALLER = 0.28f;

	/** How much of its size its own bender sees, {@code near} 0 to 1 how near it hangs ({@link #near}). */
	public static float seen(float near) {
		return 1f - SMALLER * near;
	}

	/** 1 for a block hanging right before the eye, 0 for one far enough off to look past. */
	public static float near(float far) {
		return 1f - Rand.smooth(2.4f, 4.4f, far);
	}

	/**
	 * Right before its own bender it would hide all they aim at, so in their eyes it hangs lower and they look over it: by how
	 * many blocks, for one whose middle is at {@code (x, y, z)} from the eye, {@code h} half a side, looked along the unit
	 * {@code (lx, ly, lz)}. Its middle is {@code room} above the ground, and it never goes into that.
	 */
	public static float duck(float x, float y, float z, float h, float lx, float ly, float lz, float room) {
		float a = x * lx + y * ly + z * lz, level = 1f - ly * ly;
		if (a < 0.2f || level < 0.08f) return 0f;
		// from the crosshair's line to its middle: how far up the view, and how far to a side
		float qx = x - lx * a, qy = y - ly * a, qz = z - lz * a, l = (float) Math.sqrt(level), up = (-qx * lx * ly + qy * level - qz * lz * ly) / l;
		float side = (float) Math.sqrt(Math.max(0f, qx * qx + qy * qy + qz * qz - up * up)), free = 1.15f * h + 0.09f * a;
		// looking down at something under it needs none of this
		float need = Math.max(0f, up + free) * (1f - Rand.smooth(h, 1.7f * h, side)) * (1f - Rand.smooth(0.6f * free, free, up));
		return Math.min(need / l, Math.max(0f, room - h));
	}

	/** The small blocks round it, {@code loose} 0 to 1 how far they have been left behind. */
	private static void moons(Paint p, float x, float y, float z, float h, Soil soil, float grow, float loose, float t, int seed) {
		for (int i = 0; i < 7; i++) {
			int r = seed + 17 * i + 5;
			float g = Rand.smooth(0.1f + 0.08f * i, 0.5f + 0.08f * i, grow);
			if (g < 0.02f) continue;
			float a = i * Grit.TAU / 7f + t * (0.055f + 0.02f * Rand.f(r, 1)), far = h * (1.55f + 0.55f * Rand.f(r, 2)) * (0.6f + 0.4f * g), up = h * (1.5f * Rand.f(r, 3) - 0.75f) + 0.10f * (float) Math.sin(t * 0.11f + i);
			float s = h * Rand.in(r, 4, 0.09f, 0.19f) * g * (1f - 0.6f * loose);
			p.block(0, soil.piece(Rand.f(r, 5)), Ink.JADE, 0).seed(r);
			Rubble.piece(p, x + (float) Math.cos(a) * far, y + up, z + (float) Math.sin(a) * far, s, s * 0.9f, s, t * (0.05f + 0.06f * Rand.f(r, 6)), r);
		}
	}

	/** Thrown: tumbling head over heels along {@code (vx, vy, vz)}, {@code flown} blocks from where it left. */
	public static void thrown(Paint p, float x, float y, float z, float vx, float vy, float vz, float h, Soil soil, float flown, int seed) {
		float v = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
		if (v < 1e-3f) return;
		float dx = vx / v, dy = vy / v, dz = vz / v;
		square(dx, dy, dz);
		TILT.identity().rotate(flown / h * 0.42f, SIDE.x, SIDE.y, SIDE.z).rotateY(0.6f);
		stone(p, x, y, z, TILT, h, soil, 1, 1f, seed);
		// two strokes closing on it from behind and a thin one between them, as in the symbol
		float back = Math.min(flown, 6.5f * h);
		if (back > 0.8f) {
			for (int k = 0; k < 4; k++) {
				float side = k == 0 ? 0.92f : k == 1 ? -0.92f : k == 2 ? 0.30f : -0.35f, rise = k == 0 ? 0.40f : k == 1 ? -0.30f : k == 2 ? 0.95f : -0.90f, len = back * (k < 2 ? 1f : 0.62f), wide = h * (k < 2 ? 0.24f : 0.12f);
				LINE.clear();
				for (int i = 0; i <= 14; i++) {
					float f = i / 14f, b = h * 0.55f + len * (1f - f), out = h * (0.92f + 0.70f * (1f - f)), w = 0.05f * h * (float) Math.sin(f * 4f + flown * 0.5f + k);
					LINE.add(x - dx * b + (SIDE.x * side + UP.x * rise) * out + UP.x * w, y - dy * b + (SIDE.y * side + UP.y * rise) * out + UP.y * w, z - dz * b + (SIDE.z * side + UP.z * rise) * out + UP.z * w);
				}
				LINE.done();
				Grit.stroke(p, LINE, wide, 0.95f, 0.95f, seed + k);
			}
		}
		// the small blocks trail after it
		for (int i = 0; i < 6; i++) {
			int r = seed + 17 * i + 5;
			float b = h * (1.3f + 0.75f * i) + 0.2f * (float) Math.sin(flown + i), a = flown * 0.35f + i * 2.1f, o = h * (0.55f + 0.35f * Rand.f(r, 1)), c = (float) Math.cos(a) * o, k = (float) Math.sin(a) * o, s = h * Rand.in(r, 4, 0.08f, 0.17f);
			if (b > flown + h) continue;
			p.block(0, soil.piece(Rand.f(r, 5)), Ink.JADE, 0).seed(r);
			Rubble.piece(p, x - dx * b + SIDE.x * c + UP.x * k, y - dy * b + SIDE.y * c + UP.y * k, z - dz * b + SIDE.z * c + UP.z * k, s, s, s, flown * 0.7f, r);
		}
	}

	private static void square(float dx, float dy, float dz) {
		SIDE.set(dz, 0f, -dx);
		if (SIDE.lengthSquared() < 1e-6f) SIDE.set(1f, 0f, 0f);
		SIDE.normalize();
		UP.set(dy * SIDE.z - dz * SIDE.y, dz * SIDE.x - dx * SIDE.z, dx * SIDE.y - dy * SIDE.x);
	}

	/** Once a tick on its way: dust it sheds. */
	public static void tick(Stage s, double x, double y, double z, double vx, double vy, double vz, float h, Soil soil, boolean flying) {
		int q = s.seed();
		if (flying) {
			for (int i = 0; i < 2; i++) {
				s.motes.add(Motes.Kind.DUST, Ink.DUST, Breeze.pale(soil.dust()), x + Rand.s(q, i * 3) * h * 0.7, y + Rand.s(q, i * 3 + 1) * h * 0.7, z + Rand.s(q, i * 3 + 2) * h * 0.7, vx * 0.12,
						vy * 0.12 + 0.01, vz * 0.12, h * Rand.in(q, 9 + i, 0.30f, 0.50f), 13);
			}
		} else if (Rand.f(q, 0) < 0.45f) {
			// earth trickles out of its root
			double a = Rand.f(q, 1) * Grit.TAU, d = h * 0.6 * Rand.f(q, 2);
			s.rubble.add(soil.body(), x + Math.cos(a) * d, y - h, z + Math.sin(a) * d, 0, -0.02, 0, h * 0.06f, 16);
		}
	}

	/** It strikes: a golden glint, the block bursting into its own blocks, dust, and cracks in the ground under it. */
	public static final class Shatter extends Act {
		private final float h;
		private final Soil soil;
		private Decal ground;
		private double floor;

		public Shatter(float h, Soil soil) {
			this.h = h;
			this.soil = soil;
			life = 34f;
		}

		@Override
		public void tick(Stage s) {
			if (age != 1) return;
			floor = s.ground.floor(x, y + 0.5, z);
			boolean low = !Double.isNaN(floor) && y - floor < h * 2.2;
			if (low) ground = new Decal(s.ground, x, floor, z, h * 2.9f);
			// the block comes apart where its pieces were
			for (int i = 0; i < 27; i++) {
				int q = s.seed(), a = i % 3 - 1, b = i / 3 % 3 - 1, c = i / 9 - 1;
				if (a == 0 && b == 0 && c == 0 || Rand.f(q, 9) < 0.12f) continue;
				double l = Math.sqrt(a * a + b * b + c * c), v = 0.13 + 0.14 * Rand.f(q, 1);
				float size = h * Rand.in(q, 2, 0.14f, 0.30f);
				s.rubble.add(b > 0 ? soil.top() : b < 0 && Rand.f(q, 3) < 0.6f ? soil.rock() : soil.piece(Rand.f(q, 3)), x + a * h * 0.55, y + b * h * 0.5 + 0.1, z + c * h * 0.55, a / l * v + Rand.s(q, 4) * 0.05,
						0.12 + b / l * v * 0.7 + 0.15 * Rand.f(q, 5), c / l * v + Rand.s(q, 6) * 0.05, size, 34 + 14 * Rand.f(q, 7));
			}
			Grit.dust(s, x, y, z, soil.dust(), 12, h * 0.6f, 0.13f + 0.03f * h, 0.03f, h * 0.55f, 24);
			if (low) Grit.dust(s, x, floor + 0.1, z, soil.dust(), 12, h, 0.24f, 0.015f, h * 0.42f, 18);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (ground != null) {
				float spread = Rand.out((t + 0.5f) / 4f, 2f), up = (float) (floor - y);
				p.use(Layer.MARK, Rift.FORM, Ink.JADE).grain(Paint.G16).seed(seed).tone(p.light, spread, 1f - Rand.smooth(3f, 14f, t)).life(1f - Rand.smooth(0.7f, 1f, t / life));
				ground.draw(p, ox, oy + up, oz, h * 2.9f, h * 2.9f * spread);
			}
			if (t < 5f) Grit.star(p, ox, oy, oz, Rand.hump(t / 5f + 0.06f, 0.30f) * h * 2.6f);
			if (t < 10f) {
				// rays of cream bursting out of it
				for (int k = 0; k < 9; k++) {
					float a = (k + 0.7f * Rand.f(seed, k)) * Grit.TAU / 9f, e = Rand.in(seed, k + 20, -0.10f, 0.80f), c = (float) Math.cos(a) * (float) Math.cos(e), s = (float) Math.sin(a) * (float) Math.cos(e), u = (float) Math.sin(e);
					float len = h * (2.6f + 1.6f * Rand.f(seed, k + 40)), head = len * Rand.out((t + 0.8f) / 6f, 2.4f), tail = 0.3f * h + len * Rand.out((t - 3f) / 7f, 1.8f);
					if (head - tail < 0.08f) continue;
					LINE.clear();
					for (int i = 0; i <= 8; i++) {
						float d = tail + (head - tail) * i / 8f;
						LINE.add(ox + c * d, oy + u * d, oz + s * d);
					}
					LINE.done();
					float w = 0.13f * h;
					Grit.leaf(p, LINE, w, 1f - Rand.smooth(6f, 10f, t), seed + k);
				}
			}
		}
	}
}
