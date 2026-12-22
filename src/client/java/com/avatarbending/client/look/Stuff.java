package com.avatarbending.client.look;

/**
 * What a piece of bent earth is made of (decision 139): the pictures a block of the world shows on its top, its sides and
 * its underside, each by its place in the game's one big picture of all blocks, with the tint the game lays over it (turf
 * is green because of it). So a new shape still looks like the very ground it came from. The game's side of it is
 * {@code client/look/game/Soils}; the preview has a small picture of its own.
 */
public final class Stuff {
	public static final int TOP = 0, SIDE = 1, UNDER = 2;

	/** Per side: where its picture begins (x and y in pixels, as two shorts), how wide it is (as a power of two), its tint. */
	final int[] at = new int[3], log = new int[3], tint = new int[3];

	/** Sets the picture of one side: its first pixel, its width in pixels and its tint (rgb). */
	public Stuff side(int side, int x, int y, int pixels, int rgb) {
		at[side] = x & 0x7FFF | (y & 0x7FFF) << 16;
		log[side] = Math.max(0, Math.min(15, 31 - Integer.numberOfLeadingZeros(Math.max(1, pixels))));
		tint[side] = rgb;
		return this;
	}

	/** The same block wearing the picture of its underside everywhere: what it looks like inside. */
	public Stuff core() {
		Stuff s = new Stuff();
		for (int i = 0; i < 3; i++) {
			s.at[i] = at[UNDER];
			s.log[i] = log[UNDER];
			s.tint[i] = tint[UNDER];
		}
		return s;
	}
}
