package com.avatarbending.client.look.earth;

import com.avatarbending.client.look.Stuff;

/**
 * The ground a bend is torn from, from the top down (decision 139): what lies on top (turf), what is under it (soil), the
 * rock deeper down, and the colour of its dust.
 */
public record Soil(Stuff top, Stuff body, Stuff rock, int dust) {
	/** What a loose piece of it is made of: mostly soil, some with turf still on, some rock. */
	public Stuff piece(float chance) {
		return chance < 0.22f ? top : chance < 0.80f ? body : rock;
	}
}
