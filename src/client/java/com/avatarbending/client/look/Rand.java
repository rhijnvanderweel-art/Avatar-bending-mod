package com.avatarbending.client.look;

/** Random numbers that are the same every frame for the same seed and place in line, so a look never flickers (decision 139). */
public final class Rand {
	private Rand() {
	}

	private static int mix(int h) {
		h ^= h >>> 16;
		h *= 0x85EBCA6B;
		h ^= h >>> 13;
		h *= 0xC2B2AE35;
		return h ^ h >>> 16;
	}

	/** 0 to 1. */
	public static float f(int seed, int i) {
		return (mix(seed * 0x9E3779B9 + i * 0x6C8E9CF5 + 0x1234567) >>> 8) / 16777216f;
	}

	/** -1 to 1. */
	public static float s(int seed, int i) {
		return f(seed, i) * 2f - 1f;
	}

	/** From a to b. */
	public static float in(int seed, int i, float a, float b) {
		return a + (b - a) * f(seed, i);
	}

	public static int i(int seed, int i) {
		return mix(seed * 0x9E3779B9 + i * 0x6C8E9CF5 + 0x1234567);
	}

	// ------------------------------------------------------------------ curves everyone needs

	public static float clamp01(float v) {
		return v <= 0f ? 0f : v >= 1f ? 1f : v;
	}

	public static float smooth(float a, float b, float v) {
		float t = clamp01((v - a) / (b - a));
		return t * t * (3f - 2f * t);
	}

	public static float lerp(float a, float b, float k) {
		return a + (b - a) * k;
	}

	/** Fast at first, then settling. */
	public static float out(float t, float power) {
		return 1f - (float) Math.pow(1f - clamp01(t), power);
	}

	/** Past its goal and back. */
	public static float back(float t) {
		t = clamp01(t) - 1f;
		return 1f + 2.70158f * t * t * t + 1.70158f * t * t;
	}

	/** Up and down again: 0 at both ends, 1 at {@code peak}. */
	public static float hump(float t, float peak) {
		return t <= 0f || t >= 1f ? 0f : t < peak ? smooth(0f, peak, t) : 1f - smooth(peak, 1f, t);
	}
}
