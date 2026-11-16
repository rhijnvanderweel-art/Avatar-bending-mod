package com.avatarbending.ability.air;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.AirProjectile;

/**
 * Wind staff, weapon mode (right click on the base slot while holding the staff in fighting mode, instead of Gust):
 * a sweep of the staff throws a long, wide blade of air. Strong, so it has its own short cooldown.
 */
final class StaffSlash extends ActiveAbility {
	private static int swing;
	/** This sweep's direction, fixed at the start (the counter is shared, so it must not be read again later). */
	private boolean left;

	StaffSlash(Bender bender) {
		super(bender, Abilities.STAFF_SLASH);
	}

	@Override
	protected void onStart() {
		// sweeps alternate between right-to-left and left-to-right
		left = (++swing & 1) == 0;
		playAnim(left ? "air/staff_slash_l" : "air/staff_slash_r");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		ConfigTree.Section c = cfg();
		float roll = left ? -12f : 12f;
		AirProjectile.spawn(bender, def, harmless(), AirProjectile.BLADE, handPos(1.1), look(), c.d("speed"), (float) c.d("width"),
				(float) c.d("damage"), (float) c.d("knockback"), (float) c.d("knockbackUp"), c.d("range"), roll);
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
