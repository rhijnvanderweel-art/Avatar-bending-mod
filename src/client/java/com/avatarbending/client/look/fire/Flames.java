package com.avatarbending.client.look.fire;

import org.joml.Vector3f;

import com.avatarbending.client.look.Frame;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/** The strokes all of fire's looks are made of (decision 139): tongues, curling licks, jets of flame, balls and light. */
public final class Flames {
	private static final Path LINE = new Path();
	/** The flame shader's forms. */
	public static final int BODY = 0, TONGUE = 1, BLADE = 2, EMBER = 3, PUFF = 4, SHEET = 5, TORN = 6, COAT = 7, CUT = 8, STRAND = 9, STAR = 10, MANE = 11;

	private Flames() {
	}

	/** One tongue standing on its root and reaching along {@code (dx, dy, dz)}. */
	public static void tongue(Paint p, float x, float y, float z, float dx, float dy, float dz, float half, float life, float heat, Ink ink, int seed) {
		p.use(Layer.FLAME, TONGUE, ink).grain(half > 0.12f ? Paint.G16 : Paint.G32).seed(seed).tone(0.5f + heat * 0.5f, 0.42f, 0.35f).life(life);
		p.stand(x, y, z, dx, dy, dz, half);
	}

	/**
	 * A lick that curls: from its root along {@code (dx, dy, dz)}, bending towards {@code (cx, cy, cz)} (the same length
	 * scale) as it goes.
	 */
	public static void curl(Paint p, float x, float y, float z, float dx, float dy, float dz, float cx, float cy, float cz, float half, float life, float heat,
			Ink ink, int seed) {
		LINE.clear();
		for (int i = 0; i <= 8; i++) {
			float f = i / 8f, g = f * f;
			LINE.add(x + dx * f + cx * g, y + dy * f + cy * g, z + dz * f + cz * g);
		}
		LINE.done();
		p.use(Layer.FLAME, TONGUE, ink).grain(half > 0.12f ? Paint.G16 : Paint.G32).seed(seed).tone(0.5f + heat * 0.5f, 0.3f, 0.3f).life(life);
		p.ribbon(LINE, f -> half);
	}

	/** A ball of boiling flame. {@code life} 1 whole .. 0 burnt out into holes. */
	public static void ball(Paint p, float x, float y, float z, float r, float heat, float life, Ink ink, int seed) {
		if (r < 0.02f) return;
		float t = p.time;
		LINE.line(x, y - r, z, x, y + r, z, 11);
		p.use(Layer.FLAME, BODY, ink).grain(r > 2.5f ? Paint.G8 : Paint.G16).seed(seed).tone(0.5f + heat * 0.5f, 0.5f, 0.4f).life(life);
		p.body(LINE, 18, r, (f, a) -> {
			float k = 2f * f - 1f, w = (float) Math.sqrt(Math.max(0f, 1f - k * k));
			float ang = a * 6.2831855f;
			float lump = 1f + 0.13f * (float) (Math.sin(ang * 3f + k * 4f + seed) * Math.cos(k * 5f - t * 0.2f + seed * 0.7f)) * (w > 0.2f ? 1f : w * 5f);
			return r * w * lump;
		});
	}

	/**
	 * A jet of flame from {@code (x, y, z)} along the unit {@code (dx, dy, dz)}: {@code r0} wide where it leaves, {@code r1}
	 * at its fullest, its end torn into tongues.
	 */
	public static void jet(Paint p, float x, float y, float z, float dx, float dy, float dz, float len, float r0, float r1, float heat, float ragged, float life,
			Ink ink, int seed) {
		float t = p.time;
		LINE.clear();
		float sx = -dz, sz = dx, sl = (float) Math.sqrt(sx * sx + sz * sz);
		if (sl < 1e-3f) {
			sx = 1f;
			sz = 0f;
			sl = 1f;
		}
		sx /= sl;
		sz /= sl;
		int steps = 18;
		for (int i = 0; i <= steps; i++) {
			float f = i / (float) steps, w = f * f * r1 * 0.35f;
			float a = (float) Math.sin(t * 0.7f - f * 5f + seed) * w, b = (float) Math.cos(t * 0.6f - f * 4.4f + seed * 1.3f) * w;
			LINE.add(x + dx * len * f + sx * a, y + dy * len * f + b, z + dz * len * f + sz * a);
		}
		LINE.done();
		stream(p, LINE, TORN, r0, r1, 0.72f, heat, ragged, life, life, ink, seed);
	}

	/** A body of flame along any line: {@code r0} wide at its start, {@code r1} at {@code full} of the way, closing after. */
	public static void stream(Paint p, Path line, int form, float r0, float r1, float full, float heat, float ragged, float life0, float life1, Ink ink, int seed) {
		stream(p, line, form, r0, r1, full, heat, ragged, life0, life1, 0f, ink, seed);
	}

	/** The same, wound round its line by {@code twist} radians and turning with time. */
	public static void stream(Paint p, Path line, int form, float r0, float r1, float full, float heat, float ragged, float life0, float life1, float twist, Ink ink,
			int seed) {
		float t = p.time;
		p.use(Layer.FLAME, form, ink).grain(r1 > 6f ? Paint.G8 : r1 > 1.8f ? Paint.G12 : r1 < 0.16f ? Paint.G24 : Paint.G16).seed(seed)
				.tone(0.5f + heat * 0.5f, ragged, 0.75f).life(life0, life1).twist(twist, twist == 0f ? 0f : -t * 0.16f);
		p.body(line, r1 > 1f ? 24 : 16, r1, (f, a) -> {
			float w = Rand.lerp(r0, r1, (float) Math.pow(Math.min(1f, f / full), 0.8f)) * (f > full ? 1f - 0.75f * Rand.smooth(full, 1f, f) : 1f);
			return w * (1f + 0.10f * (float) Math.sin(f * 16f - t * 1.5f + a * 12.566f + seed)) * (form == COAT ? 1f : Math.min(1f, f * 14f + 0.35f));
		});
	}

	/**
	 * A crescent of fire on the plane square to {@code n}: round {@code (x, y, z)} at radius {@code r}, {@code sweep} radians
	 * long ending at {@code angle} (its hot edge outside, licks trailing inside).
	 */
	public static void crescent(Paint p, Frame fr, float ahead, float r, float angle, float sweep, float half, float life, float heat, Ink ink,
			int seed) {
		LINE.clear();
		int n = 16;
		for (int i = 0; i <= n; i++) LINE.add(fr.round(ahead, r, angle - sweep * (1f - i / (float) n), POINT));
		LINE.done();
		p.use(Layer.FLAME, BLADE, ink).grain(half > 0.5f ? Paint.G16 : Paint.G24).seed(seed).tone(0.5f + heat * 0.5f, 0.5f, 0.5f).life(life);
		NORMAL.set(-fr.fx, -fr.fy, -fr.fz);
		p.band(LINE, f -> half, NORMAL);
	}

	private static final Vector3f POINT = new Vector3f(), NORMAL = new Vector3f();

	/** Fire's light round a place, {@code r} blocks across half: softer by day. */
	public static void light(Paint p, float x, float y, float z, float r, float strength, Ink ink) {
		p.use(Layer.GLOW, 0, ink).grain(r < 0.5f ? Paint.G32 : r < 1.2f ? Paint.G16 : Paint.G8).life(strength * Rand.lerp(1f, 0.5f, p.light)).face(x, y, z, r, r, 0f);
	}

	/** The gold star that glints on the symbols. */
	public static void star(Paint p, float x, float y, float z, float r, float strength, Ink ink) {
		r *= strength;
		p.use(Layer.FLAME, STAR, ink).grain(r > 0.8f ? Paint.G12 : r > 0.25f ? Paint.G24 : r > 0.1f ? Paint.G48 : Paint.G96).face(x, y, z, r, r, 0f);
	}

	private static final float[] Q = new float[12];
	private static final Path EDGE = new Path();

	/**
	 * A blade of solid fire with a ridge down its middle: from {@code (x, y, z)} along the unit {@code d}, its cutting edge
	 * towards the unit {@code e}; {@code half} its half width, {@code curve} how far its point bends towards the back.
	 */
	public static void blade(Paint p, float x, float y, float z, Vector3f d, Vector3f e, float len, float half, float curve, float heat, float life, Ink ink,
			int seed) {
		if (len < 0.01f || half < 0.002f) return;
		EDGE.clear();
		for (int i = 0; i <= 9; i++) {
			float f = i / 9f, b = -curve * len * f * f;
			EDGE.add(x + d.x * len * f + e.x * b, y + d.y * len * f + e.y * b, z + d.z * len * f + e.z * b);
		}
		cut(p, EDGE.done(), e, f -> half * edge(f), 0.26f, heat, life, ink, seed);
	}

	/** Solid fire cut to a ridge and two edges along any line; its broad side lies in the plane of the line and {@code e}. */
	public static void cut(Paint p, Path line, Vector3f e, Paint.Along half, float thick, float heat, float life, Ink ink, int seed) {
		float len = line.length(), most = 0f;
		for (int i = 0; i < line.size; i++) most = Math.max(most, half.at(line.at[i] / len));
		p.use(Layer.FLAME, CUT, ink).grain(most < 0.07f ? Paint.G64 : most < 0.14f ? Paint.G32 : Paint.G16).seed(seed).tone(0.5f + heat * 0.5f, 0.35f, 0.4f).life(life);
		float lw = 0f, lv = 0f, lx = 0f, ly = 0f, lz = 0f, lex = 0f, ley = 0f, lez = 0f, ltx = 0f, lty = 0f, ltz = 0f;
		for (int i = 0; i < line.size; i++) {
			// the edge direction, square to the line here
			float dot = e.x * line.tx[i] + e.y * line.ty[i] + e.z * line.tz[i];
			float ex = e.x - dot * line.tx[i], ey = e.y - dot * line.ty[i], ez = e.z - dot * line.tz[i];
			float l = 1f / Math.max(1e-5f, (float) Math.sqrt(ex * ex + ey * ey + ez * ez));
			ex *= l;
			ey *= l;
			ez *= l;
			float tx = line.ty[i] * ez - line.tz[i] * ey, ty = line.tz[i] * ex - line.tx[i] * ez, tz = line.tx[i] * ey - line.ty[i] * ex;
			float w = half.at(line.at[i] / len), v = line.at[i], cx = line.x[i], cy = line.y[i], cz = line.z[i];
			if (i > 0) {
				for (int side = -1; side <= 1; side += 2) {
					for (int c = -1; c <= 1; c += 2) {
						float k0 = lw * thick * side, k1 = w * thick * side, w0 = lw * (c < 0 ? -0.8f : 1f), w1 = w * (c < 0 ? -0.8f : 1f);
						set(0, lx + ltx * k0, ly + lty * k0, lz + ltz * k0);
						set(1, lx + lex * w0, ly + ley * w0, lz + lez * w0);
						set(2, cx + ex * w1, cy + ey * w1, cz + ez * w1);
						set(3, cx + tx * k1, cy + ty * k1, cz + tz * k1);
						p.facet(Q, Math.max(0.004f, lw * 0.5f), Math.max(0.004f, w * 0.5f), lv, v, len);
					}
				}
			}
			lw = w;
			lv = v;
			lx = cx;
			ly = cy;
			lz = cz;
			lex = ex;
			ley = ey;
			lez = ez;
			ltx = tx;
			lty = ty;
			ltz = tz;
		}
	}

	private static float edge(float f) {
		return (0.55f + 0.45f * Rand.smooth(0f, 0.28f, f)) * (float) Math.pow(Math.max(0f, 1f - (float) Math.pow(f, 2.6)), 0.8);
	}

	private static void set(int k, float x, float y, float z) {
		Q[k * 3] = x;
		Q[k * 3 + 1] = y;
		Q[k * 3 + 2] = z;
	}

	/** A thin strand of light between two points, turned to the eye. */
	public static void strand(Paint p, float ax, float ay, float az, float bx, float by, float bz, float half, float heat, float life, Ink ink, int seed) {
		p.use(Layer.FLAME, STRAND, ink).grain(half < 0.03f ? Paint.G64 : Paint.G24).seed(seed).tone(0.5f + heat * 0.5f, 0.5f, 0.5f).life(life);
		p.stand(ax, ay, az, bx - ax, by - ay, bz - az, half);
	}
}
