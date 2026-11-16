package com.avatarbending.ability.water;

import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.WaterBlob;
import com.avatarbending.net.Fx;
import com.avatarbending.water.WaterDraw;

/**
 * Water 6 (tap): the bender lifts water from a source up to {@code riseHeight} blocks above the ground and
 * {@code forward} blocks ahead; it hangs there for a moment, freezes into spikes and they smash down onto the spot
 * below (marked for everyone). Full moon: one huge spike instead of several small ones.
 */
final class Icefall extends ActiveAbility {
	Icefall(Bender bender) {
		super(bender, Abilities.ICEFALL);
	}

	@Override
	protected void onStart() {
		playAnim("water/icefall");
	}

	@Override
	protected void onTick() {
		if (age > 40) onEvent("lift"); // safety net if the animation (and its "lift" frame) is missing
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("lift") || ended()) return;
		ConfigTree.Section c = cfg();
		Vec3 feet = entity().position();
		Vec3 hang = feet.add(lookFlat().scale(c.d("forward"))).add(0, c.d("riseHeight"), 0);
		Vec3 from = WaterDraw.source(bender, def);
		int spikes = c.i("spikes");
		float size = c.f("spikeSize");
		WaterBlob.raise(bender, def, harmless(), from, hang, c.i("riseTicks"), c.i("hangTicks"), spikes == 1 ? size : 1.2f + spikes * 0.15f,
				new WaterBlob.Spikes(spikes, c.d("spread"), size, c.d("fallSpeed"), c.f("damage"), c.d("hitRadius"), c.d("knockback")));
		Vec3 ground = WaterBlob.groundBelow(level(), hang);
		Fx.send(level(), "water.icefall_target", ground, Vec3.ZERO, (float) (c.d("spread") + c.d("hitRadius")),
				c.i("riseTicks") + c.i("hangTicks") + 10);
		cue("water.icefall_rise");
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
