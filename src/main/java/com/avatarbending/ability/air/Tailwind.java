package com.avatarbending.ability.air;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.entity.TailwindEntity;

/** Air 9 (tap): calls a strong wind blowing the way the bender faces; see {@link TailwindEntity}. */
final class Tailwind extends ActiveAbility {
	Tailwind(Bender bender) {
		super(bender, Abilities.TAILWIND);
	}

	@Override
	protected void onStart() {
		playAnim("air/tailwind");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		TailwindEntity.spawn(bender, def, harmless(), entity().position(), entity().getYRot(), cfg());
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
