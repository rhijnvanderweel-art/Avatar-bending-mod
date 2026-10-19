package com.avatarbending.ability.air;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.AirProjectile;

/** Air 1 (tap, empty hand): a quick wave of wind that leaves the palm on the animation's release frame. */
final class Gust extends ActiveAbility {
	Gust(Bender bender) {
		super(bender, Abilities.GUST);
	}

	@Override
	protected void onStart() {
		playAnim("air/gust");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		ConfigTree.Section c = cfg();
		AirProjectile.spawn(bender, def, harmless(), AirProjectile.GUST, handPos(0.7), look(), c.d("speed"),
				(float) c.d("radius") * 2, (float) c.d("damage"), (float) c.d("knockback"), (float) c.d("knockbackUp"),
				c.d("range"), 0f);
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
