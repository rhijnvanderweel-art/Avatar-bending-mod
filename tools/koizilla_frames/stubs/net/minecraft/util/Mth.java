package net.minecraft.util;
/** A stand-in for the few {@code Mth} functions the poser uses (tools/koizilla_frames). */
public final class Mth {
	public static float clamp(float v, float a, float b) { return v < a ? a : Math.min(v, b); }
	public static double clamp(double v, double a, double b) { return v < a ? a : Math.min(v, b); }
	public static int clamp(int v, int a, int b) { return v < a ? a : Math.min(v, b); }
	public static float sin(float v) { return (float) Math.sin(v); }
	public static float cos(float v) { return (float) Math.cos(v); }
	public static float sqrt(float v) { return (float) Math.sqrt(v); }
	public static float lerp(float t, float a, float b) { return a + t * (b - a); }
	public static double lerp(double t, double a, double b) { return a + t * (b - a); }
	public static float wrapDegrees(float d) { float f = d % 360f; if (f >= 180f) f -= 360f; if (f < -180f) f += 360f; return f; }
	public static float rotLerp(float t, float a, float b) { return a + t * wrapDegrees(b - a); }
}
