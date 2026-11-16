package com.avatarbending.anim;

import java.util.Locale;

/** Easing curves (easings.net names). Every function maps 0..1 to 0..1 (back/elastic may overshoot). */
public enum Easing {
	LINEAR,
	EASE_IN_SINE, EASE_OUT_SINE, EASE_IN_OUT_SINE,
	EASE_IN_QUAD, EASE_OUT_QUAD, EASE_IN_OUT_QUAD,
	EASE_IN_CUBIC, EASE_OUT_CUBIC, EASE_IN_OUT_CUBIC,
	EASE_IN_QUART, EASE_OUT_QUART, EASE_IN_OUT_QUART,
	EASE_IN_EXPO, EASE_OUT_EXPO, EASE_IN_OUT_EXPO,
	EASE_IN_BACK, EASE_OUT_BACK, EASE_IN_OUT_BACK,
	EASE_OUT_ELASTIC, EASE_OUT_BOUNCE,
	STEP;

	private static final double C1 = 1.70158;
	private static final double C2 = C1 * 1.525;
	private static final double C3 = C1 + 1;

	public static Easing byName(String name) {
		try {
			return valueOf(name.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return EASE_IN_OUT_SINE;
		}
	}

	public double apply(double x) {
		x = Math.clamp(x, 0.0, 1.0);
		return switch (this) {
			case LINEAR -> x;
			case EASE_IN_SINE -> 1 - Math.cos(x * Math.PI / 2);
			case EASE_OUT_SINE -> Math.sin(x * Math.PI / 2);
			case EASE_IN_OUT_SINE -> -(Math.cos(Math.PI * x) - 1) / 2;
			case EASE_IN_QUAD -> x * x;
			case EASE_OUT_QUAD -> 1 - (1 - x) * (1 - x);
			case EASE_IN_OUT_QUAD -> x < 0.5 ? 2 * x * x : 1 - Math.pow(-2 * x + 2, 2) / 2;
			case EASE_IN_CUBIC -> x * x * x;
			case EASE_OUT_CUBIC -> 1 - Math.pow(1 - x, 3);
			case EASE_IN_OUT_CUBIC -> x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2;
			case EASE_IN_QUART -> x * x * x * x;
			case EASE_OUT_QUART -> 1 - Math.pow(1 - x, 4);
			case EASE_IN_OUT_QUART -> x < 0.5 ? 8 * x * x * x * x : 1 - Math.pow(-2 * x + 2, 4) / 2;
			case EASE_IN_EXPO -> x == 0 ? 0 : Math.pow(2, 10 * x - 10);
			case EASE_OUT_EXPO -> x == 1 ? 1 : 1 - Math.pow(2, -10 * x);
			case EASE_IN_OUT_EXPO -> x == 0 ? 0 : x == 1 ? 1
					: x < 0.5 ? Math.pow(2, 20 * x - 10) / 2 : (2 - Math.pow(2, -20 * x + 10)) / 2;
			case EASE_IN_BACK -> C3 * x * x * x - C1 * x * x;
			case EASE_OUT_BACK -> 1 + C3 * Math.pow(x - 1, 3) + C1 * Math.pow(x - 1, 2);
			case EASE_IN_OUT_BACK -> x < 0.5
					? (Math.pow(2 * x, 2) * ((C2 + 1) * 2 * x - C2)) / 2
					: (Math.pow(2 * x - 2, 2) * ((C2 + 1) * (x * 2 - 2) + C2) + 2) / 2;
			case EASE_OUT_ELASTIC -> x == 0 ? 0 : x == 1 ? 1
					: Math.pow(2, -10 * x) * Math.sin((x * 10 - 0.75) * (2 * Math.PI) / 3) + 1;
			case EASE_OUT_BOUNCE -> bounce(x);
			case STEP -> x < 1 ? 0 : 1;
		};
	}

	private static double bounce(double x) {
		double n1 = 7.5625, d1 = 2.75;
		if (x < 1 / d1) return n1 * x * x;
		if (x < 2 / d1) return n1 * (x -= 1.5 / d1) * x + 0.75;
		if (x < 2.5 / d1) return n1 * (x -= 2.25 / d1) * x + 0.9375;
		return n1 * (x -= 2.625 / d1) * x + 0.984375;
	}

	/** Smooth 0..1 weight used for blending into and out of the vanilla pose. */
	public static double smoothstep(double x) {
		x = Math.clamp(x, 0.0, 1.0);
		return x * x * (3 - 2 * x);
	}
}
