package com.avatarbending.client.look;

import org.joml.Vector2f;

/**
 * Ground broken open in rays (decision 139): eight jagged cracks run out from the middle, each forking twice. The mark
 * shader draws them on the blocks ({@link Decal}, form {@link #FORM}); the same lines are worked out here, from the same
 * seed and the same random numbers, for whatever comes out of them: wind, dust, rubble. Keep the two alike
 * (assets/avatarbending/shaders/core/look_mark.fsh).
 */
public final class Rift {
	/** The mark shader's form for it. */
	public static final int FORM = 5;
	public static final int RAYS = 8;
	/** Blocks between two bends of a crack. */
	private static final float BEND = 0.8f;

	private Rift() {
	}

	/** The way ray {@code k} heads, in radians. */
	public static float angle(int seed, int k) {
		return (k + 0.5f + (Rand.f(seed, k) - 0.5f) * 0.6f) / RAYS * 6.2831855f;
	}

	/** How long ray {@code k} is in a rift {@code reach} blocks in radius. */
	public static float length(int seed, int k, float reach) {
		return reach * (0.74f + 0.26f * Rand.f(seed, k + 16));
	}

	/** The place on ray {@code k} that lies {@code d} blocks out, from the rift's middle (x and z). */
	public static Vector2f point(int seed, int k, float d, Vector2f out) {
		float a = angle(seed, k), c = (float) Math.cos(a), s = (float) Math.sin(a), at = d / BEND;
		int i = (int) Math.floor(at);
		float p = Rand.f(seed, 64 + k * 40 + i) * 2f - 1f, q = Rand.f(seed, 65 + k * 40 + i) * 2f - 1f, off = (p + (q - p) * (at - i)) * Math.min(0.45f, d * 0.30f);
		return out.set(c * d - s * off, s * d + c * off);
	}
}
