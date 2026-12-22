package com.avatarbending.client.look.air;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * The strokes bending air is painted with (decision 139), taken from the owner's air symbols: a stroke of the brush that
 * starts thin and dry and ends thick and white, a stroke whose end curls up like a fern, a ring painted in one sweep, a
 * short dash, a crescent, and a golden glint. The other air looks are made of these.
 */
public final class Breeze {
	/** The wind shader's forms. */
	public static final int DASH = 0, STROKE = 1, BLADE = 2, MIST = 3, SHELL = 4;
	static final float TAU = 6.2831855f;

	private static final Path LINE = new Path();

	private Breeze() {
	}

	/** The grain for something this thin: fine enough to show its tones. */
	static int grain(float half) {
		return half < 0.045f ? Paint.G48 : half < 0.09f ? Paint.G32 : half < 0.22f ? Paint.G24 : half < 0.6f ? Paint.G16 : Paint.G12;
	}

	/** How wide a stroke is along its length: a thin tail, thickest near its head, the head rounded off. */
	public static float brush(float f, float widest) {
		float w = 0.16f + 0.84f * Rand.smooth(0f, 0.66f, f);
		if (f > 0.94f) w *= round((1f - f) / 0.06f);
		return widest * w;
	}

	/** Thin at both ends, thickest a little past its middle. */
	public static float leaf(float f, float widest) {
		return widest * (float) Math.pow(Math.max(0f, Math.sin(Math.pow(f, 1.25f) * Math.PI)), 0.7);
	}

	/** A round end: 0 at its very tip, 1 where it has its full width. */
	public static float round(float f) {
		f = Rand.clamp01(f);
		return (float) Math.sqrt(f * (2f - f));
	}

	/**
	 * A stroke along a line, its head at the line's end. {@code full} is how much paint is on the brush (1 wet and whole,
	 * 0 dry and streaked), {@code life} 1 whole to 0 dried up, {@code sheer} how well one sees through it (0 to 3).
	 */
	public static void stroke(Paint p, Path line, float widest, Paint.Along half, float full, float speed, float life, int sheer, int seed) {
		if (life <= 0.02f || widest < 0.004f) return;
		p.use(Layer.WIND, STROKE, Ink.AIR).grain(grain(widest)).seed(seed).tone(p.light, full, speed).life(life).sheer(sheer);
		p.ribbon(line, half);
	}

	/** A stroke of the usual shape ({@link #brush}). */
	public static void stroke(Paint p, Path line, float widest, float full, float life, int sheer, int seed) {
		stroke(p, line, widest, f -> brush(f, widest), full, 0.5f, life, sheer, seed);
	}

	/**
	 * Goes on with a line in a curl: from its last point it runs along the unit {@code (ax, ay, az)}, then winds up towards
	 * the unit {@code (sx, sy, sz)} for {@code turns}, its first bend {@code r} wide, ever tighter.
	 */
	public static void curl(Path line, float ax, float ay, float az, float sx, float sy, float sz, float r, float turns, int steps) {
		int n = line.size - 1;
		float x = line.x[n] + sx * r, y = line.y[n] + sy * r, z = line.z[n] + sz * r;
		for (int i = 1; i <= steps; i++) {
			float f = i / (float) steps, a = f * turns * TAU, q = r * (1f - 0.80f * (float) Math.pow(f, 0.85));
			float s = (float) Math.sin(a) * q, c = (float) Math.cos(a) * q;
			line.add(x + ax * s - sx * c, y + ay * s - sy * c, z + az * s - sz * c);
		}
	}

	/**
	 * Turns the side a curl winds up towards a little to the eye, so it is seen as a curl and not as a bent pipe: the part
	 * of the unit {@code side} that lies across the view counts more. {@code side} stays square to {@code (ax, ay, az)}.
	 */
	public static void open(Paint p, float x, float y, float z, float ax, float ay, float az, Vector3f side) {
		float vx = p.cam.x - x, vy = p.cam.y - y, vz = p.cam.z - z;
		float wx = vy * az - vz * ay, wy = vz * ax - vx * az, wz = vx * ay - vy * ax, l = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
		if (l < 1e-4f) return;
		wx /= l;
		wy /= l;
		wz /= l;
		float d = (side.x * wx + side.y * wy + side.z * wz) * 3.5f;
		side.add(wx * d, wy * d, wz * d).normalize();
	}

	/**
	 * A ring painted in one sweep round the unit axis {@code (ax, ay, az)}, like a brushed circle: from {@code start}
	 * (radians) over {@code sweep}; the head is at its end. {@code r0} and {@code r1} are its radius at tail and head.
	 */
	public static void ring(Paint p, float x, float y, float z, float ax, float ay, float az, float r0, float r1, float start, float sweep, float widest, float full,
			float speed, float life, int sheer, int seed) {
		if (life <= 0.02f || Math.abs(sweep) < 0.05f || Math.max(r0, r1) < 0.02f) return;
		LINE.clear();
		around(LINE, x, y, z, ax, ay, az, r0, r1, 0f, 0f, start, sweep, Math.max(8, Math.min(60, (int) (Math.abs(sweep) * 7f))));
		LINE.done();
		stroke(p, LINE, widest, f -> brush(f, widest), full, speed, life, sheer, seed);
	}

	/** Adds a piece of a spiral round an axis to a line: its radius from r0 to r1, its height along the axis from h0 to h1. */
	public static void around(Path line, float x, float y, float z, float ax, float ay, float az, float r0, float r1, float h0, float h1, float start, float sweep, int steps) {
		// two directions square to the axis
		float ux = Math.abs(ay) > 0.95f ? 1f : -az, uz = Math.abs(ay) > 0.95f ? 0f : ax, l = 1f / (float) Math.sqrt(ux * ux + uz * uz);
		ux *= l;
		uz *= l;
		float vx = ay * uz, vy = az * ux - ax * uz, vz = -ay * ux;
		for (int i = 0; i <= steps; i++) {
			float f = i / (float) steps, a = start + sweep * f, r = r0 + (r1 - r0) * f, h = h0 + (h1 - h0) * f, c = (float) Math.cos(a) * r, s = (float) Math.sin(a) * r;
			line.add(x + ux * c + vx * s + ax * h, y + vy * s + ay * h, z + uz * c + vz * s + az * h);
		}
	}

	/** A short dash with its head at the place given, flying along {@code (dx, dy, dz)}. */
	public static void dash(Paint p, float x, float y, float z, float dx, float dy, float dz, float half, float len, float life, int seed) {
		float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (l < 1e-4f || life <= 0.02f) return;
		float k = len / l;
		p.use(Layer.WIND, DASH, Ink.AIR).grain(half < 0.03f ? Paint.G48 : Paint.G32).seed(seed).tone(p.light, 0.5f, 0.5f).life(life);
		p.stand(x - dx * k, y - dy * k, z - dz * k, dx * k, dy * k, dz * k, half);
	}

	/** The four-pointed glint of the symbols, with golden arms. */
	public static void star(Paint p, float x, float y, float z, float size, float roll) {
		if (size < 0.02f) return;
		p.use(Layer.FLAME, 10, Ink.AIR).grain(size < 0.35f ? Paint.G32 : size < 0.8f ? Paint.G24 : Paint.G16);
		p.face(x, y, z, size, size, roll);
	}

	/** Wisps flying off a place, {@code speed} blocks a tick, all round the unit {@code (nx, ny, nz)} and {@code up} along it. */
	public static void wisps(Stage s, double x, double y, double z, float nx, float ny, float nz, int n, float speed, float up, float size) {
		float ux = Math.abs(ny) > 0.95f ? 1f : -nz, uz = Math.abs(ny) > 0.95f ? 0f : nx, l = 1f / (float) Math.sqrt(ux * ux + uz * uz);
		ux *= l;
		uz *= l;
		float vx = ny * uz, vy = nz * ux - nx * uz, vz = -ny * ux;
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			float a = (i + Rand.f(q, 0)) / n * TAU, out = speed * Rand.in(q, 1, 0.55f, 1.2f), h = up * Rand.in(q, 2, 0.4f, 1.2f), c = (float) Math.cos(a), k = (float) Math.sin(a);
			float dx = ux * c + vx * k, dy = vy * k, dz = uz * c + vz * k;
			s.motes.add(Motes.Kind.WISP, Ink.AIR, x + dx * 0.15, y + dy * 0.15, z + dz * 0.15, dx * out + nx * h, dy * out + ny * h, dz * out + nz * h, size * Rand.in(q, 3, 0.7f, 1.3f),
					8 + 6 * Rand.f(q, 4));
		}
	}

	/** Dust is always paler than the ground it comes from. */
	public static int pale(int rgb) {
		int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
		return r + (240 - r) * 15 / 20 << 16 | g + (232 - g) * 15 / 20 << 8 | b + (214 - b) * 15 / 20;
	}

	/** Dust and crumbs of the ground blown out along it from a place, in the ground's colour. */
	public static void dust(Stage s, double x, double y, double z, int rgb, int n, float speed, float size) {
		double floor = s.ground.floor(x, y + 0.3, z);
		if (Double.isNaN(floor) || y - floor > 2.2) return;
		int pale = pale(rgb);
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			float a = (i + Rand.f(q, 0)) / n * TAU, v = speed * Rand.in(q, 1, 0.5f, 1.2f), c = (float) Math.cos(a), k = (float) Math.sin(a);
			s.motes.add(Motes.Kind.DUST, Ink.DUST, pale, x + c * 0.25, floor + size * 0.5, z + k * 0.25, c * v, 0.02 + 0.03 * Rand.f(q, 2), k * v, size * Rand.in(q, 3, 0.7f, 1.3f), 14 + 10 * Rand.f(q, 4));
			if (i % 3 == 0) s.motes.add(Motes.Kind.CRUMB, Ink.EARTH, rgb, x + c * 0.3, floor + 0.1, z + k * 0.3, c * v * 0.8, 0.16 + 0.10 * Rand.f(q, 5), k * v * 0.8, 0.045f, 18);
		}
	}

	/** Two unit directions square to a unit direction, the first level. */
	static void square(float dx, float dy, float dz, Vector3f side, Vector3f up) {
		side.set(-dz, 0f, dx);
		if (side.lengthSquared() < 1e-6f) side.set(1f, 0f, 0f);
		side.normalize();
		up.set(side.y * dz - side.z * dy, side.z * dx - side.x * dz, side.x * dy - side.y * dx);
	}
}
