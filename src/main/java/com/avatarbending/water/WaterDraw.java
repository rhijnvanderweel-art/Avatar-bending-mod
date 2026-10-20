package com.avatarbending.water;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Bender;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Pulling water from a source to the bender: a stream of water flows from the nearest source to the hands (seen by
 * everyone). Without a source in reach (rain, a cold biome, the waterskin) the water gathers out of the air at the
 * bender instead.
 */
public final class WaterDraw {
	private WaterDraw() {
	}

	/** Where the water comes from: the surface of the nearest usable source, or the bender's feet. */
	public static Vec3 source(Bender b) {
		BlockPos src = WaterSources.findSource(b);
		if (src != null) return Vec3.atCenterOf(src).add(0, 0.45, 0);
		return b.entity().position().add(0, 0.3, 0);
	}

	/** Shows the water flowing from its source to {@code to}; returns where it came from. */
	public static Vec3 draw(Bender b, Vec3 to) {
		Vec3 from = source(b);
		Vec3 d = to.subtract(from);
		Fx.send(b.level(), "water.draw", from, d, (float) Math.max(0.5, d.length()), 0);
		BendingSounds.play(b.level(), from, "water.draw", 0.8f);
		return from;
	}
}
