package com.avatarbending.client.look.water;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/**
 * The strokes bending water is painted with (decision 139): strands that are lit as if they were round, thick bodies,
 * crowns of splashed water, clots of foam, drops and swirls on a surface. The other water looks are made of these.
 */
public final class Flow {
	/** The water shader's forms. */
	public static final int BODY = 0, BAND = 1, DROP = 3, CLOT = 4, CROWN = 5, SWASH = 6, FROTH = 7, SWIRL = 8, PUDDLE = 12;

	private static final Path LINE = new Path();

	private Flow() {
	}

	/** The width of a whip or tentacle along its length: round at the root, thin towards a fine tip. */
	public static float taper(float f, float root, float mid, float tip) {
		float w = f < 0.3f ? Rand.lerp(root, mid, Rand.smooth(0f, 0.3f, f)) : Rand.lerp(mid, tip, Rand.smooth(0.3f, 1f, f));
		return w * (f > 0.94f ? round((1f - f) / 0.06f) : f < 0.03f ? round(f / 0.03f) : 1f);
	}

	/** A round end: 0 at its very tip ({@code f} 0), 1 where it has reached its full width ({@code f} 1). */
	public static float round(float f) {
		f = Rand.clamp01(f);
		return (float) Math.sqrt(f * (2f - f));
	}

	/** The grain for something this thin: fine enough to show its bands. */
	static int grain(float half) {
		return half < 0.07f ? Paint.G48 : half < 0.13f ? Paint.G32 : half < 0.26f ? Paint.G24 : Paint.G16;
	}

	/** A strand of water along a line. */
	public static void strand(Paint p, Path line, float widest, Paint.Along half, float foam, float speed, float life, Ink ink, int seed) {
		p.use(Layer.WATER, BAND, ink).grain(grain(widest)).seed(seed).tone(p.light, foam, speed).life(life);
		p.ribbon(line, half);
	}

	/** A round body of water along a line (its ends should close: a radius of 0). */
	public static void body(Paint p, Path line, int sides, float girth, Paint.Around radius, float foam, float speed, float life, int sheer, Ink ink, int seed) {
		p.use(Layer.WATER, BODY, ink).grain(grain(girth)).seed(seed).tone(p.light, foam, speed).life(life).sheer(sheer);
		p.body(line, sides, girth, radius);
	}

	/** A heap of foam along a line. */
	public static void froth(Paint p, Path line, int sides, float girth, Paint.Around radius, float speed, float life, Ink ink, int seed) {
		p.use(Layer.WATER, FROTH, ink).grain(grain(girth)).seed(seed).tone(p.light, 1f, speed).life(life);
		p.body(line, sides, girth, radius);
	}

	/** A round ball of water. */
	public static void ball(Paint p, float x, float y, float z, float r, float foam, float speed, float life, int sheer, Ink ink, int seed) {
		LINE.clear();
		for (int i = 0; i <= 10; i++) {
			float a = i / 10f * 3.1415927f;
			LINE.add(x, y - (float) Math.cos(a) * r, z);
		}
		LINE.done();
		float t = p.time;
		body(p, LINE, 18, r, (f, a) -> {
			float h = 1f - 2f * f, w = (float) Math.sqrt(Math.max(0f, 1f - h * h));
			return r * w * (1f + 0.05f * (float) Math.sin(a * 12.566f + t * 0.35f + f * 5f) * w);
		}, foam, speed, life, sheer, ink, seed);
	}

	/** One drop flying along {@code (dx, dy, dz)}, its head at the place given. */
	public static void drop(Paint p, float x, float y, float z, float dx, float dy, float dz, float half, float len, Ink ink, int seed) {
		float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (l < 1e-4f) {
			dy = -1f;
			l = 1f;
		}
		float k = len / l;
		p.use(Layer.WATER, DROP, ink).grain(Paint.G32).seed(seed).tone(p.light, 0f, 0.5f);
		p.stand(x - dx * k, y - dy * k, z - dz * k, dx * k, dy * k, dz * k, half);
	}

	/**
	 * A crown of water thrown up round a place, its walls leaning out by {@code lean}: {@code radius} at its foot, {@code
	 * tall} blocks high, along the unit {@code (nx, ny, nz)}.
	 */
	public static void crown(Paint p, float x, float y, float z, float nx, float ny, float nz, float radius, float tall, float lean, float life, Ink ink, int seed) {
		if (life <= 0.02f || tall < 0.02f) return;
		// two directions square to the way up
		float ax = Math.abs(ny) > 0.9f ? 1f : -nz, az = Math.abs(ny) > 0.9f ? 0f : nx;
		float al = 1f / (float) Math.sqrt(ax * ax + az * az);
		ax *= al;
		az *= al;
		float bx = ny * az, by = nz * ax - nx * az, bz = -ny * ax;
		int rows = 6, cols = 28;
		p.use(Layer.WATER, CROWN, ink).grain(tall > 1.4f ? Paint.G16 : tall > 0.6f ? Paint.G24 : Paint.G32).seed(seed).tone(p.light, 0.5f, 0.4f).life(life);
		for (int i = 0; i < rows; i++) {
			float f = i / (rows - 1f), r = radius + lean * f * f + 0.12f * lean * f, h = tall * (float) Math.sin(f * 1.35f) / 0.9757f;
			for (int j = 0; j <= cols; j++) {
				float a = j / (float) cols * 6.2831855f, w = r * (1f + 0.07f * (float) Math.sin(a * 3f + seed));
				float c = (float) Math.cos(a) * w, s = (float) Math.sin(a) * w;
				p.point(i, j, cols, x + ax * c + bx * s + nx * h, y + by * s + ny * h, z + az * c + bz * s + nz * h);
			}
		}
		p.curtain(rows, cols, 6.2831855f * (radius + lean * 0.4f), tall);
	}

	/** Foam swirling flat on the ground or on water. */
	public static void swirl(Paint p, float x, float y, float z, float radius, float yaw, float foam, float life, int sheer, Ink ink, int seed) {
		p.use(Layer.WATER, SWIRL, ink).grain(radius > 1.5f ? Paint.G16 : Paint.G24).seed(seed).tone(p.light, foam, 0.8f).life(life).sheer(sheer);
		float c = (float) Math.cos(yaw) * radius, s = (float) Math.sin(yaw) * radius;
		p.card(x, y, z, c, 0f, -s, -s, 0f, -c);
	}

	/** A thin film of water left on what was struck; {@code (nx, ny, nz)} points out of it. */
	public static void puddle(Paint p, float x, float y, float z, float nx, float ny, float nz, float radius, float life, Ink ink, int seed) {
		if (life <= 0.02f) return;
		p.use(Layer.WATER, PUDDLE, ink).grain(Paint.G16).seed(seed).tone(p.light, 0f, 0.3f).life(life);
		Splash.lie(p, x, y, z, nx, ny, nz, radius, 0f);
	}

	/** The four-pointed glint of the symbols: a white heart with pale arms (gold under the full moon). */
	public static void star(Paint p, float x, float y, float z, float size, float roll, Ink ink) {
		if (size < 0.02f) return;
		p.use(Layer.FLAME, 10, ink).grain(size < 0.35f ? Paint.G32 : size < 0.8f ? Paint.G24 : Paint.G16).tone(0.5f, 0.5f, 0.5f);
		p.face(x, y, z, size, size, roll);
	}

	/** A soft shimmer round something bright. */
	public static void light(Paint p, float x, float y, float z, float r, float strength, Ink ink) {
		if (strength < 0.02f) return;
		p.use(Layer.GLOW, 0, ink).grain(r > 1.2f ? Paint.G8 : Paint.G16).life(strength).face(x, y, z, r, r, 0f);
	}

	static float len(Vector3f v) {
		return v.length();
	}
}
