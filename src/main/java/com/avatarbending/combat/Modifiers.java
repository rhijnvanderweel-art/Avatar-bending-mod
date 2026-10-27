package com.avatarbending.combat;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.item.WindStaffItem;
import com.avatarbending.npc.NpcBender;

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
		// a comet in the sky (Comet Fall) empowers every fire bender in that world
		if (def.element() == Element.FIRE && com.avatarbending.world.CelestialEvents.cometActive(b.level())) {
			m *= c.f("abilities.fire.comet_fall.boostDamageMultiplier");
		}
		if (def.element() == Element.AIR && WindStaffItem.empowers(b.entity())) m *= c.f("items.windStaff.airDamageMultiplier");
		if (b instanceof NpcBender npc) m *= npc.damageMultiplier();
		return m;
	}

	/** Reach of an ability's projectiles: air reaches further with the wind staff in hand. */
	public static double range(Bender b, AbilityDef def) {
		if (def.element() == Element.AIR && WindStaffItem.empowers(b.entity())) return BendingConfig.get().d("items.windStaff.airRangeMultiplier");
		return 1.0;
	}

	public static float knockback(Bender b) {
		return b.inAvatarState() ? BendingConfig.get().f("avatar.stateKnockbackMultiplier") : 1f;
	}
}
