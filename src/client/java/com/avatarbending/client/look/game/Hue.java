package com.avatarbending.client.look.game;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.client.render.EarthMaterial;

/** The colour of the dust a place gives off (decision 139): its ground's own, as a map shows it; under turf the soil's. */
final class Hue {
	/** Where there is no ground to ask. */
	static final int PLAIN = 0x9C8D78;

	private Hue() {
	}

	/** The dust of the ground at or right below a place. */
	static int of(ClientLevel level, double x, double y, double z) {
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int d = 0; d <= 3; d++) {
			at.set(Mth.floor(x), Mth.floor(y + 0.1) - d, Mth.floor(z));
			BlockState state = level.getBlockState(at);
			if (state.isAir() || !state.getFluidState().isEmpty() || state.getShape(level, at).isEmpty() || !state.isSolid()) continue;
			int rgb = EarthMaterial.under(state).getMapColor(level, at).col;
			return rgb == 0 ? PLAIN : rgb;
		}
		return PLAIN;
	}
}
