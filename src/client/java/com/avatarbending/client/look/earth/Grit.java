package com.avatarbending.client.look.earth;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.look.air.Breeze;

/**
 * What flies up wherever earth is bent (decision 139): dust in the ground's own colour, loose blocks of it, and the cream
 * strokes and golden glint the earth symbols set their stones off with.
 */
public final class Grit {
	static final float TAU = 6.2831855f;

	private Grit() {
	}

	/** Puffs of dust all round a place: {@code out} and {@code up} blocks a tick, {@code size} half as wide as a puff. */
	public static void dust(Stage s, double x, double y, double z, int rgb, int n, float spread, float out, float up, float size, float life) {
		int pale = Breeze.pale(rgb);
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			float a = (i + Rand.f(q, 0)) / n * TAU, c = (float) Math.cos(a), k = (float) Math.sin(a), v = out * Rand.in(q, 1, 0.5f, 1.25f), d = spread * Rand.in(q, 2, 0.6f, 1.1f);
			s.motes.add(Motes.Kind.DUST, Ink.DUST, pale, x + c * d, y + size * 0.4 * Rand.f(q, 3), z + k * d, c * v, up * Rand.in(q, 4, 0.5f, 1.4f), k * v, size * Rand.in(q, 5, 0.7f, 1.35f),
					life * Rand.in(q, 6, 0.7f, 1.25f));
		}
	}

	/** Loose blocks thrown up from round a place. */
	public static void blocks(Stage s, double x, double y, double z, Soil soil, int n, float spread, float out, float up, float size, float life) {
		for (int i = 0; i < n; i++) {
			int q = s.seed();
			float a = (i + Rand.f(q, 0)) / n * TAU, c = (float) Math.cos(a), k = (float) Math.sin(a), v = out * Rand.in(q, 1, 0.3f, 1.3f), d = spread * (float) Math.sqrt(Rand.f(q, 2));
			s.rubble.add(soil.piece(Rand.f(q, 3)), x + c * d, y + 0.1, z + k * d, c * v, up * Rand.in(q, 4, 0.55f, 1.25f), k * v, size * Rand.in(q, 5, 0.45f, 1.25f), life * Rand.in(q, 6, 0.7f, 1.2f));
		}
	}

	/** A cream stroke of the brush along a line, its head at the line's end. */
	public static void stroke(Paint p, Path line, float widest, float full, float life, int seed) {
		stroke(p, line, widest, f -> Breeze.brush(f, widest), full, life, seed);
	}

	/** The same with a shape of its own. A short line makes a thin stroke, so none ever ends as a blot. */
	public static void stroke(Paint p, Path line, float widest, Paint.Along half, float full, float life, int seed) {
		float thin = Math.min(1f, line.length() * 0.045f / Math.max(1e-4f, widest)), w = widest * thin;
		bold(p, line, w, thin < 1f ? f -> half.at(f) * thin : half, full, life, seed);
	}

	/** A stroke exactly as wide as its shape says, however short it is: a sign rather than a movement. */
	static void bold(Paint p, Path line, float widest, Paint.Along half, float full, float life, int seed) {
		if (life <= 0.02f || widest < 0.004f) return;
		p.use(Layer.WIND, Breeze.STROKE, Ink.EARTH).grain(widest < 0.045f ? Paint.G48 : widest < 0.09f ? Paint.G32 : widest < 0.22f ? Paint.G24 : Paint.G16).seed(seed).tone(p.light, full, 0.5f).life(life);
		p.ribbon(line, half);
	}

	/** A stroke thin at both ends. */
	public static void leaf(Paint p, Path line, float widest, float life, int seed) {
		stroke(p, line, widest, f -> Breeze.leaf(f, widest), 1f, life, seed);
	}

	/** A short cream dash, pointed at both ends, its head at the place given, flying along the unit {@code (dx, dy, dz)}. */
	public static void dash(Paint p, float x, float y, float z, float dx, float dy, float dz, float half, float len, float life, int seed) {
		if (life <= 0.02f || len < 0.02f) return;
		p.use(Layer.WIND, Breeze.DASH, Ink.EARTH).grain(half < 0.07f ? Paint.G64 : half < 0.12f ? Paint.G32 : Paint.G24).seed(seed).tone(p.light, 0.5f, 0.5f).life(life);
		p.stand(x - dx * len, y - dy * len, z - dz * len, dx * len, dy * len, dz * len, half);
	}

	/** The golden four-pointed glint. */
	public static void star(Paint p, float x, float y, float z, float size) {
		if (size < 0.02f) return;
		p.use(Layer.FLAME, 10, Ink.EARTH).grain(size < 0.35f ? Paint.G32 : size < 0.8f ? Paint.G24 : Paint.G16);
		p.face(x, y, z, size, size, 0f);
	}
}
