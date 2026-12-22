package com.avatarbending.client.look.game;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

import com.avatarbending.client.render.EarthMaterial;

/** The colour of the dust a place gives off (decision 139): its ground's own, as a map shows it; under turf the soil's. */
final class Hue {
	/** Where there is no ground to ask. */
	static final int PLAIN = 0x9C8D78;

	private Hue() {
	}

	/** The dust of the ground at or right below a place. */
	static int of(ClientLevel level, double x, double y, double z) {
		BlockPos ground = Soils.ground(level, x, y, z);
		return ground == null ? PLAIN : Soils.dust(level, EarthMaterial.under(level.getBlockState(ground)), ground);
	}
}
