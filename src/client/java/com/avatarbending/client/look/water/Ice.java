package com.avatarbending.client.look.water;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Crystal;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * Ice that is bent (decision 139): long two-toned lances with a waist and a needle point, as in the symbols, the frost
 * they leave in the air, and what is left of them when they strike.
 */
public final class Ice {
	/** The ice shader's snowflake. */
	public static final int FLAKE = 1;
	private static final int CLEAR = 9;
	private static final Path LINE = new Path();

	private Ice() {
	}

	public static Ink ink(boolean moon) {
		return moon ? Ink.MOON_ICE : Ink.ICE;
	}

	/** A cut crystal of ice from its foot to its point. {@code frost}: how frosted its foot is. */
	public static void crystal(Paint p, float x, float y, float z, float dx, float dy, float dz, float radius, int sides, float frost, float life, Ink ink, int seed, float foot, float waist) {
		float r = radius;
		p.use(Layer.ICE, 0, ink).grain(r < 0.12f ? Paint.G48 : r < 0.26f ? Paint.G32 : r < 0.55f ? Paint.G24 : Paint.G16).seed(seed).tone(p.light, frost, 1f).life(life);
		Crystal.draw(p, x, y, z, dx, dy, dz, r, sides, seed, foot, waist);
	}

	/** The same in clear ice: what is inside shows through. */
	public static void clear(Paint p, float x, float y, float z, float dx, float dy, float dz, float radius, int sides, float life, int sheer, Ink ink, int seed, float foot, float waist) {
		p.use(Layer.WATER, CLEAR, ink).grain(Paint.G16).seed(seed).tone(p.light, 0.5f, 0.5f).life(life).sheer(sheer);
		Crystal.draw(p, x, y, z, dx, dy, dz, radius, sides, seed, foot, waist);
	}

	/**
	 * A lance of ice with its middle at the place and its point along the unit {@code (dx, dy, dz)}: a needle in front, a
	 * shorter tail behind, small splinters riding with it. {@code size} 1 is a Frost Barrage spike.
	 */
	public static void lance(Paint p, float x, float y, float z, float dx, float dy, float dz, float size, float grow, float life, Ink ink, int seed) {
		if (grow <= 0.02f) return;
		float g = Rand.back(grow), len = 1.45f * size * g, r = 0.145f * size * Math.min(1f, grow * 1.4f);
		crystal(p, x - dx * len * 0.42f, y - dy * len * 0.42f, z - dz * len * 0.42f, dx * len, dy * len, dz * len, r, 6, 0f, life, ink, seed, 0.06f, 0.36f);
		// splinters grown against its waist
		float nx = -dz, nz = dx, l = (float) Math.sqrt(nx * nx + nz * nz);
		if (l < 1e-3f) {
			nx = 1f;
			l = 1f;
		}
		nx /= l;
		nz /= l;
		float bx = dy * nz, by = dz * nx - dx * nz, bz = -dy * nx;
		for (int i = 0; i < 3; i++) {
			float a = i * 2.1f + Rand.f(seed, 70 + i), c = (float) Math.cos(a), s = (float) Math.sin(a), sl = len * Rand.in(seed, 80 + i, 0.26f, 0.40f), at = len * Rand.in(seed, 90 + i, -0.24f, -0.10f), o = r * 0.75f;
			float ox = nx * c + bx * s, oy = by * s, oz = nz * c + bz * s;
			crystal(p, x + dx * at + ox * o, y + dy * at + oy * o, z + dz * at + oz * o, dx * sl + ox * r * 0.9f, dy * sl + oy * r * 0.9f, dz * sl + oz * r * 0.9f, r * 0.42f, 4, 0f, life, ink, seed + 11 + i, 0.2f, 0.35f);
		}
	}

	/** What a flying lance draws behind it: a white streak and a thin spiral of frost. */
	public static void wake(Paint p, float x, float y, float z, float dx, float dy, float dz, float size, float len, Ink water, int seed) {
		if (len < 0.1f) return;
		float t = p.time;
		float nx = -dz, nz = dx, l = (float) Math.sqrt(nx * nx + nz * nz);
		if (l < 1e-3f) {
			nx = 1f;
			l = 1f;
		}
		nx /= l;
		nz /= l;
		float bx = dy * nz, by = dz * nx - dx * nz, bz = -dy * nx;
		LINE.line(x - dx * 0.4f * size, y - dy * 0.4f * size, z - dz * 0.4f * size, x - dx * len, y - dy * len, z - dz * len, 8);
		// its shooter sees it leave from right before their eyes: it thins out there
		p.use(Layer.GLOW, 3, water).grain(Paint.G24).seed(seed).tone(1f, 1f, 1f).life(0.75f, 0f).ribbon(LINE, f -> 0.085f * size * (1f - f) * near(LINE, f));
		LINE.clear();
		for (int i = 0; i <= 28; i++) {
			float f = i / 28f, a = f * 9f + t * 1.1f + seed, r = (0.10f + 0.16f * f) * size, c = (float) Math.cos(a) * r, s = (float) Math.sin(a) * r, d = -len * 0.85f * f - 0.2f * size;
			LINE.add(x + dx * d + nx * c + bx * s, y + dy * d + by * s, z + dz * d + nz * c + bz * s);
		}
		LINE.done();
		Flow.strand(p, LINE, 0.03f, f -> (0.034f * size * (1f - f) + 0.004f) * near(LINE, f), 0.9f, 1f, 1f, water, seed);
	}

	/** 0 right at the eye .. 1 a few blocks off, at a share {@code f} of a line. */
	private static float near(Path line, float f) {
		int i = Math.min(line.size - 1, Math.round(f * (line.size - 1)));
		return Rand.smooth(1.3f, 3.4f, (float) Math.sqrt(line.x[i] * line.x[i] + line.y[i] * line.y[i] + line.z[i] * line.z[i]));
	}

	/** Splinters, frost and mist flying off ice. */
	public static void burst(Stage s, double x, double y, double z, float nx, float ny, float nz, float size, float force, int n, Ink ink) {
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			float a = Rand.f(q, 0) * 6.2831855f, up = Rand.s(q, 1), r = (float) Math.sqrt(1f - up * up);
			float vx = (float) Math.cos(a) * r, vy = up, vz = (float) Math.sin(a) * r, f = force * Rand.in(q, 2, 0.4f, 1.2f);
			double px = x + vx * size * 0.4, py = y + vy * size * 0.4, pz = z + vz * size * 0.4;
			vx = vx * 0.8f + nx * 0.9f;
			vy = vy * 0.8f + ny * 0.9f + 0.25f;
			vz = vz * 0.8f + nz * 0.9f;
			s.motes.add(Motes.Kind.SHARD, ink, px, py, pz, vx * f, vy * f, vz * f, (0.07f + 0.12f * Rand.f(q, 3)) * (0.6f + 0.4f * size), 14 + 14 * Rand.f(q, 4));
			if ((i & 1) == 0) s.motes.add(Motes.Kind.FROST, ink, px, py, pz, vx * f * 0.6, vy * f * 0.6, vz * f * 0.6, 0.06f + 0.06f * Rand.f(q, 5), 14 + 12 * Rand.f(q, 6));
			if (i % 4 == 0) s.motes.add(Motes.Kind.MIST, ink, px, py, pz, vx * f * 0.35, vy * f * 0.25, vz * f * 0.35, 0.22f + 0.22f * size * Rand.f(q, 7), 14 + 10 * Rand.f(q, 8));
		}
	}

	/** A cold breath: a few glints and a wisp of frost. */
	public static void breath(Stage s, double x, double y, double z, float spread, Ink ink) {
		int q = s.seed();
		s.motes.add(Motes.Kind.FROST, ink, x + Rand.s(q, 0) * spread, y + Rand.s(q, 1) * spread, z + Rand.s(q, 2) * spread, Rand.s(q, 3) * 0.01, -0.012, Rand.s(q, 4) * 0.01, 0.05f + 0.05f * Rand.f(q, 5), 16 + 10 * Rand.f(q, 6));
	}

	/** A spike breaking: a star, a flash of cold and its splinters; on the ground a patch of frost and a crown of small crystals. */
	public static final class Break extends Act {
		private final Ink ink, water;
		private final float nx, ny, nz, size;
		private final boolean ground;

		/** {@code (nx, ny, nz)} points away from what was struck. */
		public Break(boolean moon, float size, float nx, float ny, float nz, boolean ground) {
			this.ink = ink(moon);
			this.water = moon ? Ink.MOON_WATER : Ink.WATER;
			this.size = size;
			this.nx = nx;
			this.ny = ny;
			this.nz = nz;
			this.ground = ground;
			life = ground ? 18f : 7f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) burst(stage, x, y, z, nx, ny, nz, size, 0.17f + 0.05f * size, (int) (8 + 9 * size), ink);
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			if (t < 4f) Flow.star(p, ox + nx * 0.15f, oy + ny * 0.15f, oz + nz * 0.15f, (0.45f + 0.35f * size) * Rand.hump(t / 4f + 0.05f, 0.3f), 0.78f, water);
			float k = t / 7f;
			if (k < 1f) {
				p.use(Layer.MARK, 3, ink).grain(Paint.G24).seed(seed).tone(0.4f + 0.6f * p.light, Rand.out(k, 2f), 0f).life(1f - k * k);
				Splash.lie(p, ox, oy, oz, nx, ny, nz, size * 0.95f, 0.05f);
			}
			if (!ground) return;
			float gone = Rand.smooth(11f, 18f, t), up = Rand.back(Rand.clamp01(t / 4f)) * (1f - gone);
			p.use(Layer.MARK, 1, ink).grain(Paint.G16).seed(seed).tone(p.light, Rand.out(t / 5f, 2f), 0f).life(1f - gone);
			Splash.lie(p, ox, oy, oz, nx, ny, nz, size * 1.05f, 0.025f);
			if (up < 0.05f || Math.abs(ny) < 0.7f) return;
			int n = 6 + Math.round(size * 2f);
			for (int i = 0; i < n; i++) {
				float a = (i + Rand.f(seed, i) * 0.7f) / n * 6.2831855f, r = size * Rand.in(seed, i + 20, 0.16f, 0.52f), h = size * Rand.in(seed, i + 40, 0.28f, 0.62f) * up, c = (float) Math.cos(a), s = (float) Math.sin(a);
				crystal(p, ox + c * r, oy - 0.06f, oz + s * r, c * h * 0.62f, h, s * h * 0.62f, size * 0.10f * (0.7f + 0.6f * Rand.f(seed, i + 60)), 5, 0.6f, 1f, ink, seed + i, 0.7f, 0.25f);
			}
		}
	}

	/** A spike leaving its place: a small ring of cold and a flash. */
	public static final class Loose extends Act {
		private final boolean moon;
		private final float dx, dy, dz, size;

		public Loose(boolean moon, float dx, float dy, float dz, float size) {
			this.moon = moon;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.size = size;
			life = 7f;
		}

		@Override
		public void tick(Stage stage) {
			if (age == 1) burst(stage, x, y, z, -dx, -dy, -dz, size * 0.5f, 0.07f, 5, ink(moon));
		}

		@Override
		public void draw(Paint p, float ox, float oy, float oz, float t) {
			float k = t / life, wide = size * (0.40f + 0.60f * Rand.smooth(1.0f, 2.8f, (float) Math.sqrt(ox * ox + oy * oy + oz * oz)));
			for (int i = 0; i < 2; i++) {
				float q = k - i * 0.18f;
				if (q <= 0f || q >= 1f) continue;
				p.use(Layer.MARK, 3, ink(moon)).grain(Paint.G24).seed(seed + i).tone(0.4f + 0.6f * p.light, Rand.out(q, 2f), 0f).life(1f - q * q);
				Splash.lie(p, ox + dx * i * 0.5f, oy + dy * i * 0.5f, oz + dz * i * 0.5f, dx, dy, dz, wide * (0.75f - i * 0.2f), 0f);
			}
		}
	}

	/** A great snowflake of frost: opening in the air round a freezing creature, or lying on the ground as a mark. */
	public static void flake(Paint p, float x, float y, float z, float nx, float ny, float nz, float radius, float open, float life, float turn, Ink ink) {
		if (radius < 0.05f || open <= 0.02f || life <= 0.02f) return;
		p.use(Layer.ICE, FLAKE, ink).grain(radius > 2.6f ? Paint.G16 : radius > 1f ? Paint.G24 : Paint.G32).seed((int) (turn * 5.78f) & 0x7FFF).tone(p.light, open, 0f).life(life);
		Splash.lie(p, x, y, z, nx, ny, nz, radius, 0.03f);
	}
}
