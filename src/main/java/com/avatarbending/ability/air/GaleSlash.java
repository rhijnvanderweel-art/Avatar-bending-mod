package com.avatarbending.ability.air;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ChargedAbility;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.AirProjectile;

/** Air 4 (charge): a horizontal blade of air; longer charge = wider, faster and stronger. */
final class GaleSlash extends ChargedAbility {
	GaleSlash(Bender bender) {
		super(bender, Abilities.GALE_SLASH);
	}

	@Override
	protected String chargeAnim() {
		return "air/gale_slash_charge";
	}

	@Override
	protected String releaseAnim() {
		return "air/gale_slash_release";
	}

	@Override
	protected String chargeChannel() {
		return "upper";
	}

	@Override
	protected void unleash() {
		ConfigTree.Section c = cfg();
		float width = (float) lerp(c.d("minWidth"), c.d("maxWidth"));
		AirProjectile.spawn(bender, def, harmless(), AirProjectile.BLADE, handPos(0.8), look(), lerp(c.d("minSpeed"), c.d("maxSpeed")),
				width, (float) lerp(c.d("minDamage"), c.d("maxDamage")), (float) c.d("knockback"), 0.15f, c.d("range"), 0f);
	}

	private double lerp(double a, double b) {
		return a + (b - a) * power;
	}
}
