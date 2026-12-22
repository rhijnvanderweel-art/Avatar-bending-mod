package com.avatarbending.client.look.fire;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/**
 * A ball of fire in flight (Fireball, Fire Slam's ball; decision 139): a comet like the one on the ability's symbol. A
 * round white-hot head, a body of flame drawn out behind it that writhes and tears into tongues at its end, and a looser
 * coat of flame blown back over it.
 */
public final class Comet {
	private static final Path LINE = new Path();

	private Comet() {
	}

	/**
	 * Draws one at {@code (x, y, z)} flying along the unit {@code (dx, dy, dz)}: {@code r} the head's radius, {@code tail}
	 * how long the body behind it is (0 a ball at rest, 1 in full flight), though never longer than the {@code flown} blocks
	 * it has come: no fire hangs behind the bender's back when it leaves the fist.
	 */
	public static void draw(Paint p, float x, float y, float z, float dx, float dy, float dz, float r, float tail, float flown, Ink ink, int seed, float t) {
		// from the nose back along the flight, the end swaying
		float len = r * 1.2f + Math.min(r * 4.6f * tail, flown);
		line(x, y, z, dx, dy, dz, r, len, 0.55f * tail, seed, t);
		float nose = 2f * r / LINE.length();
		p.use(Layer.FLAME, 6, ink).grain(Paint.G16).seed(seed).tone(0.57f, 0.34f + 0.12f * tail, 0.45f);
		p.body(LINE, 20, r, (f, a) -> r * profile(f, nose, 0.75f) * (1f + 0.10f * f * (float) Math.sin(f * 14f - t * 1.2f + seed)));
		// a looser coat of flame over it, open in front, its tongues standing off the body
		line(x - dx * r * 0.1f, y - dy * r * 0.1f, z - dz * r * 0.1f, dx, dy, dz, r * 0.9f, len * 0.72f, 0.8f * tail, seed + 5, t);
		float open = 1.7f * r / LINE.length();
		p.use(Layer.FLAME, 7, ink).grain(Paint.G16).seed(seed + 91).tone(0.50f, 0.52f, 0.5f).life(0.86f, 0.62f);
		p.body(LINE, 20, r * 1.2f, (f, a) -> r * (f < open * 0.5f ? 0.72f * profile(f, open, 1f) : 0.95f + 0.42f * Rand.smooth(open * 0.4f, 0.7f, f) - 0.75f * Rand.smooth(0.6f, 1f, f)));
		// its light
		float strength = Rand.lerp(0.95f, 0.45f, p.light) + 0.06f * (float) Math.sin(t * 1.7f);
		p.use(Layer.GLOW, 0, ink).grain(Paint.G8).life(strength).face(x, y, z, r * 3.4f, r * 3.4f, 0f);
	}

	private static void line(float x, float y, float z, float dx, float dy, float dz, float r, float len, float sway, int seed, float t) {
		LINE.clear();
		int steps = 20;
		for (int i = 0; i <= steps; i++) {
			float f = i / (float) steps, g = f * f * 0.5f + f * 0.5f, b = r - g * (len + r), w = g * g * r * sway;
			float a = (float) Math.sin(t * 0.8f - g * 6f + seed) * w, c = (float) Math.sin(t * 0.67f - g * 5f + seed * 2f) * w * 0.8f + g * g * r * 0.5f * sway;
			LINE.add(x + dx * b - dz * a, y + dy * b + c, z + dz * b + dx * a);
		}
		LINE.done();
	}

	/** Round at the nose ({@code nose}: the share of the length the ball takes), then drawn out to a point. */
	private static float profile(float f, float nose, float power) {
		if (f < nose * 0.5f) {
			float k = 1f - f / (nose * 0.5f);
			return (float) Math.sqrt(Math.max(0f, 1f - k * k));
		}
		return (float) Math.pow(1f - (f - nose * 0.5f) / (1f - nose * 0.5f), power);
	}
}
