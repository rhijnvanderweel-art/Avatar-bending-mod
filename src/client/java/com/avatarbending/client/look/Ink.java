package com.avatarbending.client.look;

/**
 * The inks the abilities are painted with (decision 139): the exact tones of the owner's ability symbols, darkest first,
 * so a move in the world has the colours of its symbol. Six tones (outline, deep, body, bright, hot, white) and an
 * accent (the symbols' gold). The shaders look them up in a small picture with one row per ink ({@link #picture()}).
 * Plain Java on purpose: the offline preview (tools/look_preview) runs this package without the game.
 */
public enum Ink {
	FIRE(0x3A0F22, 0x8E1B2C, 0xD22B30, 0xFF7821, 0xFFD13E, 0xFFF6B0, 0xFFD13E),
	/** Fire at noon, when the sun is behind the firebender. */
	SUN_FIRE(0x5A1A0C, 0xB23A10, 0xF0641A, 0xFFA21F, 0xFFE04E, 0xFFFBDC, 0xFFF1A0),
	BLUE_FIRE(0x101238, 0x1B2F86, 0x2464E6, 0x3FA8FF, 0x9CE4FF, 0xF2FDFF, 0xD7F6FF),
	WATER(0x0B1C48, 0x123A80, 0x1C6BDB, 0x38C2FF, 0x9BEBFF, 0xEFFDFF, 0xD7FBFF),
	/** Water under the full moon. */
	MOON_WATER(0x170F35, 0x2F2674, 0x5954D8, 0x9BAAFF, 0xCBD8FF, 0xF6FFFF, 0xFFE69B),
	ICE(0x16407A, 0x2F74BE, 0x5FAEE8, 0x9ADCFA, 0xD2F5FF, 0xFFFFFF, 0xD7FBFF),
	MOON_ICE(0x2A2170, 0x4B43B8, 0x7F7CEB, 0xB0BCFF, 0xDDE4FF, 0xFFFFFF, 0xFFE69B),
	AIR(0x2B4D63, 0x438D9C, 0x7CC9CF, 0xA9ECE9, 0xDDFBF4, 0xFFFFFF, 0xFFB760),
	/** Dust, sand and smoke puffs: greys, multiplied by the colour of the ground they come from. */
	DUST(0x6E6E6E, 0x969696, 0xB8B8B8, 0xD6D6D6, 0xF0F0F0, 0xFFFFFF, 0xFFFFFF),
	SMOKE(0x1A181C, 0x2A272D, 0x3E3A41, 0x58535A, 0x776F74, 0x9A9192, 0xFF7821),
	EARTH(0x101B21, 0x3A2A1E, 0x7A5230, 0xD8924E, 0xF2C987, 0xFFF4B3, 0xD8924E),
	JADE(0x101B21, 0x253B35, 0x598143, 0x9DCB56, 0xD6E882, 0xFFF4B3, 0xD8924E),
	/** The gold the symbols set off their other colours with. */
	GOLD(0x4A2A12, 0x8E5520, 0xD98A34, 0xFFB760, 0xFFD995, 0xFFFDE5, 0xFFB760),
	/** White dust driven by wind: a cloud with teal shadows. */
	HAZE(0x6B5B50, 0x938072, 0xBDA995, 0xE0D0BB, 0xF8EEDD, 0xFFFFFF, 0xFFFFFF),
	CLOUD(0x5E93A4, 0x92C1CB, 0xC2E1E4, 0xE4F4F2, 0xF9FEFB, 0xFFFFFF, 0xFFB760);

	/** Tones per ink in {@link #picture()} (six tones, the accent and a spare one, to keep the width a power of two). */
	public static final int WIDTH = 8;

	private final int[] tones;

	Ink(int... tones) {
		this.tones = tones;
	}

	/** Tone {@code i} as rgb: 0 the outline .. 5 white, 6 the accent. */
	public int tone(int i) {
		return tones[Math.min(i, tones.length - 1)];
	}

	/** All inks as one picture, {@link #WIDTH} wide with a row per ink, argb. */
	public static int[] picture() {
		Ink[] inks = values();
		int[] out = new int[WIDTH * inks.length];
		for (Ink ink : inks) {
			for (int i = 0; i < WIDTH; i++) out[ink.ordinal() * WIDTH + i] = 0xFF000000 | ink.tone(i);
		}
		return out;
	}
}
