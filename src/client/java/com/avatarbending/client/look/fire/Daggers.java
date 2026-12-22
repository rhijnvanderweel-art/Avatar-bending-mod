package com.avatarbending.client.look.fire;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/**
 * A fire dagger (decision 139): a long thin blade of solid gold light with a ridge down its middle, two short horns for
 * a guard, a ragged edge of living flame blown off its back and a glint that runs up it. Drawn in the blade's own space:
 * the fist at the origin, z along the blade, y towards its back.
 */
public final class Daggers {
	private static final Vector3f ALONG = new Vector3f(0f, 0f, 1f), EDGE = new Vector3f(0f, -1f, 0f), HORN = new Vector3f(), OUT = new Vector3f(), FLAT = new Vector3f(-1f, 0f, 0f);
	private static final Path LINE = new Path();

	private Daggers() {
	}

	/** {@code len} its length now, {@code grow} 0 .. 1 as it is lit, {@code flare} 0 .. 1 as it strikes, {@code age} in ticks. */
	public static void draw(Paint p, float len, float grow, float flare, float age, Ink ink, int seed) {
		if (grow < 0.02f) return;
		float half = 0.058f * (0.5f + 0.5f * grow) * (1f + 0.35f * flare);
		Flames.blade(p, 0f, 0f, 0.05f, ALONG, EDGE, len, half, 0.10f, 0.05f + 0.3f * flare, Math.min(1f, 0.2f + grow), ink, seed);
		// the guard: two horns curving forward
		for (int s = -1; s <= 1; s += 2) {
			HORN.set(0f, 0.86f * s, 0.51f);
			OUT.set(0f, 0.51f * s, -0.86f);
			Flames.blade(p, 0f, 0.012f * s, 0.045f, HORN, OUT, 0.155f * grow, 0.026f, -0.25f, 0.1f, 1f, ink, seed + 2 + s);
		}
		// living flame blown off its back, longest in the middle
		LINE.clear();
		for (int i = 0; i <= 12; i++) {
			float f = i / 12f, w = (float) Math.sin(age * 0.8f - f * 7f) * 0.012f * f;
			LINE.add(w, half * 0.6f * (1f - 0.7f * f * f) + 0.10f * len * f * f + 0.045f, 0.07f + len * (0.02f + 0.97f * f));
		}
		LINE.done();
		p.use(Layer.FLAME, Flames.MANE, ink).grain(Paint.G48).seed(seed + 9).tone(0.46f + 0.2f * flare, 0.62f, 0.9f).life(0.35f + 0.65f * grow);
		p.band(LINE, f -> 0.070f + 0.05f * flare, FLAT);
		// a glint running up the blade, and its light
		float run = age * 0.045f % 1.6f;
		if (run < 1f) Flames.star(p, 0f, 0.10f * len * run * run, 0.05f + len * run, 0.085f * Rand.hump(run, 0.5f) + 0.05f * flare, 0.9f, ink);
		Flames.light(p, 0f, 0.02f, 0.05f + len * 0.45f, 0.30f + 0.16f * flare, 0.42f * grow, ink);
		Flames.light(p, 0f, 0f, 0.06f, 0.16f, 0.6f * grow, ink);
	}
}
