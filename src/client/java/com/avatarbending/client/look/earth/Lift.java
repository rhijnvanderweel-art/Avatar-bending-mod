package com.avatarbending.client.look.earth;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
import com.avatarbending.client.look.Stuff;
import com.avatarbending.client.look.air.Breeze;

/**
 * Earth Lift (decision 139). While the button is held a ring of light breaks open in the ground, small blocks hopping on
 * it and cream chevrons pointing up over it, one more the wider it gets. Then the real ground comes out, block for block,
 * light in its seams, shafts of rock hanging under it as in its symbol, small blocks circling it; let go it falls and
 * comes down in a crash of dust, cracks and flying blocks.
 */
public final class Lift {
	private static final Hewn STONE = new Hewn();
	private static final Path LINE = new Path();

	private Lift() {
	}

	/** A cream chevron pointing up at a place, turned to the eye: {@code w} half as wide as it is. */
	private static void chevron(Paint p, float x, float y, float z, float w, float widest, float life, int seed) {
		float vx = x - p.cam.x, vz = z - p.cam.z, l = (float) Math.sqrt(vx * vx + vz * vz);
		if (l < 0.01f || life <= 0.02f) return;
		float sx = -vz / l * w, sz = vx / l * w, h = w * 0.62f;
		LINE.clear();
		for (int i = 0; i <= 16; i++) {
			float f = i / 8f - 1f, a = Math.abs(f);
			// the two arms bow in a little; the point is sharp
			LINE.add(x + sx * f, y - h * (float) Math.pow(a, 0.86), z + sz * f);
		}
		LINE.done();
		Grit.bold(p, LINE, widest, f -> widest * (0.35f + 0.65f * (1f - Math.abs(f * 2f - 1f))) * Rand.smooth(0f, 0.06f, Math.min(f, 1f - f)), 1f, life, seed);
	}

	/** The ring that shows what will come up: it lives as long as it is asked for again every few ticks. */
	public static final class Mark extends Act {
		private static final float MOST = 7f;

		private final Soil soil;
		private Decal ground;
		private double dx, dy, dz, tx, tz;
		private float r = 0.6f, to, was = 0.6f;
		private int last;

		public Mark(Soil soil) {
			this.soil = soil;
			life = 1e9f;
		}

		/** It is still there: its middle on the ground and how wide it is by now. */
		public void again(double x, double y, double z, float radius) {
			if (ground == null || y != this.y) at(x, y, z);
			tx = x;
			tz = z;
			to = radius;
			last = age;
		}

		/** The ground is coming out: the ring's work is done. */
		public void done() {
			last = Math.min(last, age - 8);
		}

		@Override
		public void tick(Stage s) {
			was = r;
			r += (to - r) * 0.30f;
			x += (tx - x) * 0.4;
			z += (tz - z) * 0.4;
			if (age - last > 7) {
				if (life > 1e8f) life = age + 6f;
				return;
			}
			if (ground == null || Math.abs(x - dx) + Math.abs(z - dz) > 0.05 || y != dy) {
				ground = new Decal(s.ground, x, y, z, MOST);
				dx = x;
				dy = y;
				dz = z;
			}
			int q = s.seed();
			float a = Rand.f(q, 0) * Grit.TAU, c = (float) Math.cos(a), k = (float) Math.sin(a);
			if ((age & 1) == 0) s.motes.add(Motes.Kind.DUST, Ink.DUST, Breeze.pale(soil.dust()), x + c * r, y + 0.1, z + k * r, c * 0.03, 0.05, k * 0.03, Rand.in(q, 1, 0.16f, 0.30f), 16);
			s.rubble.add(soil.piece(Rand.f(q, 2)), x + k * r, y + 0.1, z + c * r, Rand.s(q, 3) * 0.03, 0.16 + 0.05 * r * Rand.f(q, 4), Rand.s(q, 5) * 0.03, Rand.in(q, 6, 0.05f, 0.11f), 16);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float wide = Rand.lerp(was, r, Rand.clamp01(t - age)), left = life > 1e8f ? 1f : Rand.clamp01((life - t) / 6f), on = Rand.smooth(0f, 4f, t) * left;
			if (ground != null) {
				p.use(Layer.MARK, 6, Ink.JADE).grain(Paint.G16).seed(seed).tone(p.light, wide / MOST, 0.8f + 0.2f * (float) Math.sin(t * 0.4f)).life(left);
				ground.draw(p, ox + (float) (dx - x), oy, oz + (float) (dz - z), MOST, wide + 1.4f);
			}
			// blocks of the ring, lifted out already and hanging over it
			int n = 7 + Math.round(3f * wide);
			for (int i = 0; i < n; i++) {
				int q = seed + 13 * i;
				float a = (i + 0.4f * Rand.f(q, 1)) / n * Grit.TAU + t * 0.012f, d = wide + 0.25f * Rand.s(q, 2), up = (0.25f + 0.55f * Rand.f(q, 3)) * (0.5f + 0.16f * wide) * on + 0.07f * (float) Math.sin(t * 0.25f + i * 2f), s = Rand.in(q, 4, 0.07f, 0.17f) * on;
				if (s < 0.01f) continue;
				p.block(0, soil.piece(Rand.f(q, 5)), Ink.JADE, 0).seed(q);
				Rubble.piece(p, ox + (float) Math.cos(a) * d, oy + up, oz + (float) Math.sin(a) * d, s, s, s, t * (0.04f + 0.05f * Rand.f(q, 6)), q);
			}
			// one chevron more for every step it has grown
			float size = 0.46f + 0.13f * wide;
			for (int i = 0; i < 3; i++) {
				float in = Rand.smooth(1.0f + 1.5f * i, 1.7f + 1.5f * i, wide) * on;
				if (in > 0.02f) chevron(p, ox, oy + 1.15f + 0.18f * wide + (0.44f + 0.12f * wide) * i + 0.08f * (float) Math.sin(t * 0.3f - i * 0.8f), oz, size * (0.5f + 0.5f * in), 0.085f + 0.022f * wide, in, seed + i);
			}
		}
	}

	/** The moment it comes loose: the ring bursts open, blocks and dust shoot up along its rim, cream strokes after them. */
	public static final class Rip extends Act {
		private final float r;
		private final Soil soil;
		private Decal ground;

		public Rip(float r, Soil soil) {
			this.r = r;
			this.soil = soil;
			life = 44f;
		}

		@Override
		public void tick(Stage s) {
			if (age == 1) {
				ground = new Decal(s.ground, x, y, z, r + 2.4f);
				Grit.blocks(s, x, y, z, soil, 10 + Math.round(7 * r), r * 1.1f, 0.11f, 0.42f + 0.03f * r, 0.13f + 0.012f * r, 32);
				Grit.dust(s, x, y + 0.2, z, soil.dust(), 12 + Math.round(6 * r), r, 0.13f, 0.05f, 0.34f + 0.05f * r, 24);
			}
			if (age < 14 && (age & 1) == 0) Grit.blocks(s, x, y, z, soil, 2 + Math.round(r), r * 1.05f, 0.05f, 0.22f, 0.09f, 26);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (ground != null) {
				float reach = r + 2.4f, spread = Rand.lerp(r / reach, 1f, Rand.out((t + 0.5f) / 7f, 2f));
				p.use(Layer.MARK, Rift.FORM, Ink.JADE).grain(Paint.G16).seed(seed).tone(p.light, spread, 1f - Rand.smooth(12f, 30f, t)).life(1f - Rand.smooth(0.75f, 1f, t / life));
				ground.draw(p, ox, oy, oz, reach, reach * spread);
			}
			int n = 7 + Math.round(2f * r);
			for (int i = 0; i < n; i++) {
				int q = seed + 19 * i;
				float a = (i + 0.6f * Rand.f(q, 1)) / n * Grit.TAU, late = t - 2f * Rand.f(q, 2), long_ = (1.6f + 0.55f * r) * Rand.in(q, 3, 0.6f, 1.2f), head = long_ * Rand.out(late / 9f, 2f), tail = long_ * Rand.smooth(3f, 13f, late), d = r * 1.08f + 0.2f;
				if (late <= 0f || head - tail < 0.08f) continue;
				LINE.clear();
				for (int k = 0; k <= 8; k++) {
					float u = Rand.lerp(tail, head, k / 8f), out = d + 0.10f * u * u / Math.max(1f, long_);
					LINE.add(ox + (float) Math.cos(a) * out, oy + 0.1f + u, oz + (float) Math.sin(a) * out);
				}
				LINE.done();
				float w = 0.07f + 0.018f * r;
				Grit.leaf(p, LINE, w, 1f, q);
			}
			if (t < 7f) Grit.star(p, ox, oy + 1.2f + 0.3f * r, oz, Rand.hump(t / 7f + 0.05f, 0.35f) * (0.7f + 0.22f * r));
		}
	}

	/** It has come down: cracks, a wall of dust rolling off, blocks flying, cream strokes along the ground. */
	public static final class Crash extends Act {
		private final float r;
		private final Soil soil;
		private Decal ground;

		public Crash(float r, Soil soil) {
			this.r = r;
			this.soil = soil;
			life = 50f;
		}

		@Override
		public void tick(Stage s) {
			if (age == 1) {
				ground = new Decal(s.ground, x, y, z, r + 3f);
				Grit.blocks(s, x, y + 0.2, z, soil, 14 + Math.round(8 * r), r * 1.05f, 0.24f, 0.32f, 0.15f + 0.012f * r, 36);
				Grit.dust(s, x, y + 0.3, z, soil.dust(), 16 + Math.round(6 * r), r * 1.05f, 0.34f, 0.02f, 0.42f + 0.06f * r, 24);
			} else if (age == 3) Grit.dust(s, x, y + 0.4, z, soil.dust(), 12 + Math.round(5 * r), r * 1.2f, 0.18f, 0.05f, 0.50f + 0.07f * r, 30);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (ground != null) {
				float reach = r + 3f, spread = Rand.lerp(0.5f, 1f, Rand.out((t + 0.5f) / 5f, 2f));
				p.use(Layer.MARK, Rift.FORM, Ink.JADE).grain(Paint.G16).seed(seed).tone(p.light, spread, 1f - Rand.smooth(3f, 16f, t)).life(1f - Rand.smooth(0.75f, 1f, t / life));
				ground.draw(p, ox, oy, oz, reach, reach * spread);
			}
			int n = 10;
			for (int i = 0; i < n; i++) {
				int q = seed + 19 * i;
				float a = (i + 0.6f * Rand.f(q, 1)) / n * Grit.TAU, long_ = (2.2f + 0.5f * r) * Rand.in(q, 3, 0.7f, 1.2f), head = long_ * Rand.out(t / 7f, 2.2f), tail = long_ * Rand.smooth(2f, 11f, t);
				if (head - tail < 0.08f) continue;
				LINE.clear();
				for (int k = 0; k <= 10; k++) {
					float u = Rand.lerp(tail, head, k / 10f), out = r + u, b = a + 0.10f * u / Math.max(1f, r);
					LINE.add(ox + (float) Math.cos(b) * out, oy + 0.22f + 0.26f * u * u / long_, oz + (float) Math.sin(b) * out);
				}
				LINE.done();
				float w = 0.09f + 0.02f * r;
				Grit.leaf(p, LINE, w, 1f, q);
			}
		}
	}

	/** What each side of a real block looks like: down, up, north, south, west, east. */
	public interface Faces {
		Stuff of(int state, int face);
	}

	/** The lifted ground (or tree) itself, every block as it lay. */
	public static final class Mass {
		private static final int[][] NEXT = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

		private final int[] bx, by, bz, face;
		private final Stuff[] stuff;
		/** Shafts of rock under it: where, how wide and how long. */
		private final List<float[]> shafts = new ArrayList<>();
		private final Soil soil;
		private final boolean tree;
		private final float r;
		private final List<int[]> low = new ArrayList<>();
		private final float[] at = new float[12], uv = new float[8];
		private final int seed;

		/** {@code blocks} are {dx, dy, dz, state id} round the middle of their first block; {@code r} is how far they reach. */
		public Mass(List<int[]> blocks, float r, Faces faces, Soil soil, boolean tree, int seed) {
			this.soil = soil;
			this.tree = tree;
			this.seed = seed;
			this.r = r;
			Set<Long> there = new HashSet<>();
			for (int[] b : blocks) there.add(key(b[0], b[1], b[2]));
			List<int[]> open = new ArrayList<>();
			for (int[] b : blocks) {
				for (int f = 0; f < 6; f++) {
					if (!there.contains(key(b[0] + NEXT[f][0], b[1] + NEXT[f][1], b[2] + NEXT[f][2]))) open.add(new int[] {b[0], b[1], b[2], f, b[3]});
				}
				if (!there.contains(key(b[0], b[1] - 1, b[2]))) low.add(b);
			}
			int n = open.size();
			bx = new int[n];
			by = new int[n];
			bz = new int[n];
			face = new int[n];
			stuff = new Stuff[n];
			for (int i = 0; i < n; i++) {
				int[] o = open.get(i);
				bx[i] = o[0];
				by[i] = o[1];
				bz[i] = o[2];
				face[i] = o[3];
				stuff[i] = faces.of(o[4], o[3]);
			}
			root();
		}

		private static long key(int x, int y, int z) {
			return (x + 512L) << 40 | (y + 512L) << 20 | z + 512L;
		}

		/** Hangs shafts under it: long ones near its middle, shorter ones towards the rim, never two side by side. */
		private void root() {
			if (low.isEmpty()) return;
			int foot = Integer.MAX_VALUE;
			for (int[] b : low) foot = Math.min(foot, b[1]);
			if (tree) {
				// the ball of earth round its roots
				for (int[] b : low) {
					if (b[1] == foot && shafts.size() < 4) shafts.add(new float[] {b[0], b[1] - 0.5f, b[2], 0.72f, 0.95f});
				}
				return;
			}
			int most = Math.max(3, Math.min(13, Math.round(1.5f + 1.9f * r)));
			for (int k = 0; k < low.size() * 3 && shafts.size() < most; k++) {
				int[] b = low.get(Math.floorMod(Rand.i(seed + k, 3), low.size()));
				float d = (float) Math.sqrt(b[0] * b[0] + b[2] * b[2]) / Math.max(1f, r);
				boolean near = false;
				for (float[] s : shafts) near |= Math.abs(s[0] - b[0]) + Math.abs(s[2] - b[2]) < 1.5f;
				if (near) continue;
				float long_ = (0.75f + 0.42f * r) * (1.15f - 0.75f * d) * Rand.in(seed + k, 5, 0.75f, 1.2f);
				shafts.add(new float[] {b[0], b[1] - 0.5f, b[2], Rand.in(seed + k, 6, 0.36f, 0.48f), Math.max(0.5f, long_)});
			}
		}

		public float r() {
			return r;
		}

		/**
		 * Draws it with the middle of its first block at {@code (x, y, z)}. {@code heat} is the light in its seams (0 to 3),
		 * {@code hang} 0 to 1 how far the small blocks round it have joined it, {@code fall} how fast it comes down.
		 */
		public void draw(Paint p, float x, float y, float z, int heat, float hang, float fall, float t) {
			float l = p.light;
			for (int i = 0; i < face.length; i++) {
				int[] n = NEXT[face[i]];
				float cx = x + bx[i] + n[0] * 0.5f, cy = y + by[i] + n[1] * 0.5f, cz = z + bz[i] + n[2] * 0.5f;
				p.block(0, stuff[i], Ink.JADE, tree ? 0 : heat).seed(seed).tone(l, l, l);
				if (n[1] != 0) {
					put(0, cx - 0.5f, cy, cz - 0.5f, 0f, 1f);
					put(1, cx - 0.5f, cy, cz + 0.5f, 0f, 0f);
					put(2, cx + 0.5f, cy, cz + 0.5f, 1f, 0f);
					put(3, cx + 0.5f, cy, cz - 0.5f, 1f, 1f);
				} else {
					// seen from outside its right is where the picture goes on
					float rx = n[2] * 0.5f, rz = -n[0] * 0.5f;
					put(0, cx - rx, cy - 0.5f, cz - rz, 0f, 0f);
					put(1, cx + rx, cy - 0.5f, cz + rz, 1f, 0f);
					put(2, cx + rx, cy + 0.5f, cz + rz, 1f, 1f);
					put(3, cx - rx, cy + 0.5f, cz - rz, 0f, 1f);
				}
				// the cracks run on from block to block
				float ou = n[1] != 0 ? bx[i] : bx[i] * n[2] - bz[i] * n[0], ov = n[1] != 0 ? -bz[i] : by[i];
				for (int k = 0; k < 4; k++) {
					uv[k * 2] += ou;
					uv[k * 2 + 1] += ov;
				}
				p.tile(at, uv, n[1] > 0 ? Stuff.TOP : n[1] < 0 ? Stuff.UNDER : Stuff.SIDE, n[0], n[1], n[2]);
			}
			for (int i = 0; i < shafts.size(); i++) shaft(p, x, y, z, i, heat);
			moons(p, x, y, z, hang, t);
			if (fall > 0.15f) {
				// it draws strokes behind it as it falls
				int n = 5 + Math.round(1.5f * r);
				for (int i = 0; i < n; i++) {
					int q = seed + 29 * i;
					float a = (i + 0.7f * Rand.f(q, 1)) / n * Grit.TAU, d = r * Rand.in(q, 2, 0.65f, 1.05f), long_ = Math.min(4.5f, fall * 5f) * Rand.in(q, 3, 0.5f, 1.1f), w = 0.08f + 0.012f * r;
					LINE.clear();
					for (int k = 0; k <= 6; k++) LINE.add(x + (float) Math.cos(a) * d, y + 0.7f + long_ * (1f - k / 6f), z + (float) Math.sin(a) * d);
					LINE.done();
					Grit.stroke(p, LINE, w, 0.9f, Rand.smooth(0.15f, 0.5f, fall), q);
				}
			}
		}

		private void put(int k, float px, float py, float pz, float u, float v) {
			at[k * 3] = px;
			at[k * 3 + 1] = py;
			at[k * 3 + 2] = pz;
			uv[k * 2] = u;
			uv[k * 2 + 1] = v;
		}

		private void shaft(Paint p, float x, float y, float z, int i, int heat) {
			float[] s = shafts.get(i);
			int q = seed + 41 * i;
			Paint.Move m = p.move(x + s[0], y + s[1], z + s[2]);
			float w = s[3], h = s[4];
			Stuff rock = tree ? soil.body() : soil.rock();
			STONE.start(q, 0.05f).grid(-0.5f, 0f, -0.5f);
			STONE.level(-h, 0.05f, 0.05f, 0.02f, rock).shift(0.05f * Rand.s(q, 11), 0.05f * Rand.s(q, 12)).level(-h * 0.62f, w * 0.46f, w * 0.44f, 0.06f, rock).level(-h * 0.60f, w * 0.56f, w * 0.55f, 0.07f, rock)
					.shift(0f, 0f).level(-h * 0.26f, w * 0.80f, w * 0.80f, 0.09f, rock).level(-h * 0.23f, w * 0.92f, w * 0.92f, 0.09f, tree ? soil.body() : rock).level(-0.02f, w, w, 0.08f, soil.body()).level(0.05f, w, w, 0.08f, soil.body());
			STONE.draw(p, Ink.JADE, Math.min(2, heat), 1f, 1f);
			m.back();
		}

		/** The small blocks that circle it. */
		private void moons(Paint p, float x, float y, float z, float hang, float t) {
			int n = 6 + Math.round(2.2f * Math.min(6f, r));
			for (int i = 0; i < n; i++) {
				int q = seed + 17 * i + 5;
				float in = Rand.smooth(0.5f * Rand.f(q, 7), 0.5f + 0.5f * Rand.f(q, 7), hang);
				if (in < 0.03f) continue;
				float a = i * Grit.TAU / n + t * (0.018f + 0.012f * Rand.f(q, 1)), d = (tree ? Math.min(r, 2f) : r) * (1.05f + 0.25f * Rand.f(q, 2)) + 0.4f, up = -0.4f - (0.5f + 0.28f * r) * Rand.f(q, 3) + 0.14f * (float) Math.sin(t * 0.10f + i * 1.9f), s = Rand.in(q, 4, 0.08f, 0.20f) * in;
				p.block(0, soil.piece(Rand.f(q, 5)), Ink.JADE, 0).seed(q);
				Rubble.piece(p, x + (float) Math.cos(a) * d, y + up, z + (float) Math.sin(a) * d, s, s, s, t * (0.03f + 0.05f * Rand.f(q, 6)), q);
			}
		}

		/** Once a tick while it hangs: earth trickles out from under it. */
		public void tick(Stage s, double x, double y, double z) {
			if (low.isEmpty()) return;
			for (int k = 0; k < (r > 3f ? 2 : 1); k++) {
				int q = s.seed();
				if (Rand.f(q, 0) > 0.6f) continue;
				int[] b = low.get(Math.floorMod(Rand.i(q, 1), low.size()));
				double px = x + b[0] + Rand.s(q, 2) * 0.4, py = y + b[1] - 0.6, pz = z + b[2] + Rand.s(q, 3) * 0.4;
				if (Rand.f(q, 4) < 0.5f) s.rubble.add(soil.body(), px, py, pz, 0, -0.02, 0, Rand.in(q, 5, 0.03f, 0.07f), 26);
				else s.motes.add(Motes.Kind.DUST, Ink.DUST, Breeze.pale(soil.dust()), px, py, pz, 0, -0.06, 0, Rand.in(q, 6, 0.12f, 0.24f), 20);
			}
		}
	}
}
