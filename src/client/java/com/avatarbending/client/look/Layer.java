package com.avatarbending.client.look;

/**
 * What a piece of a look is made of (decision 139): each kind is drawn by its own shader. The solid ones are cut out
 * crisply and written into the depth buffer like blocks, so they are right in front of and behind ice, water and glass on
 * every graphics setting; the blended ones (see-through water, wind, light) are drawn after the see-through blocks.
 */
public enum Layer {
	/** Living fire: tongues, shells and bursts cut into crisp tones, giving their own light. */
	FLAME(false),
	/** Cut ice: flat facets, bright edges, cracks inside. */
	ICE(false),
	/** Puffs of dust, sand, smoke and steam, crumbling away as they age. */
	DUST(false),
	/** Marks lying on the ground: scorches, frost, cracks, rings. */
	MARK(false),
	/** Bent earth: any shape, wearing the pictures of the world's own blocks ({@link Stuff}). */
	BLOCK(false),
	/** Bending water: a deep body with bands of light, foam on its edges. */
	WATER(true),
	/** Brush strokes of wind. */
	WIND(true),
	/** Light itself: halos, glints, rings and beams, added to the picture. */
	GLOW(true);

	public final boolean blended;

	Layer(boolean blended) {
		this.blended = blended;
	}
}
