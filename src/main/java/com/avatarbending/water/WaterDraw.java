package com.avatarbending.water;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.item.WaterskinItem;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Pulling water from a source to the bender: a stream of water flows from the nearest source to the hands (seen by
 * everyone). Without a source in reach (rain, a cold biome, the waterskin) the water gathers out of the air at the
 * bender instead, or it comes out of the worn waterskin, or (away from deserts and the Nether) out of the air.
 */
public final class WaterDraw {
	private WaterDraw() {
	}

	/**
	 * Where the water for {@code def} comes from: the surface of the nearest source in range; else, in a dry place
	 * without rain or cold, the worn waterskin (which Icefall and Frost Barrage empty); else it condenses out of the
	 * air just in front of the bender (decision 115).
	 */
	public static Vec3 source(Bender b, AbilityDef def) {
		BlockPos src = WaterSources.findSource(b);
		if (src != null) return Vec3.atCenterOf(src).add(0, 0.45, 0);
		if (!b.ignoresWaterSource() && WaterSources.dryPlace(b) && !WaterSources.hasWaterBondExemption(b)
				&& def.waterskin() != AbilityDef.WaterskinUse.NONE && !WaterskinItem.worn(b.entity()).isEmpty()) {
			return WaterskinItem.draw(b.entity(), def);
		}
		Vec3 look = b.entity().getLookAngle();
		return b.entity().position().add(look.x * 1.6, 1.0, look.z * 1.6);
	}

	/** Shows the water flowing from its source to {@code to}; returns where it came from. */
	public static Vec3 draw(Bender b, AbilityDef def, Vec3 to) {
		Vec3 from = source(b, def);
		Vec3 d = to.subtract(from);
		Fx.send(b.level(), "water.draw", from, d, (float) Math.max(0.5, d.length()), 0);
		BendingSounds.play(b.level(), from, "water.draw", 0.8f);
		return from;
	}
}
