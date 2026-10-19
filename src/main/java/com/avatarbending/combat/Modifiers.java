package com.avatarbending.combat;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/** Damage and knockback multipliers that apply on top of an ability's own numbers. */
public final class Modifiers {
	private Modifiers() {
	}

	public static float damage(Bender b, AbilityDef def) {
		ConfigTree c = BendingConfig.get();
		float m = 1f;
		if (b.inAvatarState()) m *= c.f("avatar.stateDamageMultiplier");
		if (b.isAvatar() && def.element() == b.mainElement()) m *= c.f("avatar.mainElementDamageBonus");
		if (b.blueFire() && def.element() == Element.FIRE) m *= c.f("fire.blueFireDamageMultiplier");
		return m;
	}

	public static float knockback(Bender b) {
		return b.inAvatarState() ? BendingConfig.get().f("avatar.stateKnockbackMultiplier") : 1f;
	}
}
