package com.avatarbending.ability.air;

import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.entity.TwisterEntity;

/** Air 6 (tap): arms circle and a tornado forms a few blocks ahead on the release frame, drifting the way you faced. */
final class Twister extends ActiveAbility {
	Twister(Bender bender) {
		super(bender, Abilities.TWISTER);
	}

	@Override
	protected void onStart() {
		playAnim("air/twister");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		Vec3 dir = lookFlat();
		Vec3 pos = entity().position().add(dir.scale(cfg().d("distance")));
		TwisterEntity.spawn(bender, def, harmless(), pos, dir, cfg());
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
