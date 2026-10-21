package com.avatarbending.ability.fire;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;

/**
 * Fire 4 (tap, timing): the arms cross and a shield of flame flares up for {@code guardTicks}. Any attack that lands
 * in that window is blocked completely and its damage goes back to the attacker (see {@link FlameGuards}); Lightning
 * Strike gets through.
 */
final class FlameGuard extends ActiveAbility {
	private int guardUntil = -1;

	FlameGuard(Bender bender) {
		super(bender, Abilities.FLAME_GUARD);
	}

	@Override
	protected void onStart() {
		playAnim("fire/flame_guard");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("guard") || guardUntil >= 0) return;
		int ticks = cfg().i("guardTicks");
		guardUntil = age + ticks;
		FlameGuards.guard(entity(), ticks, FireCombat.color(bender));
		setVisual(1);
		fired(false);
	}

	@Override
	protected void onTick() {
		if (guardUntil >= 0 && age >= guardUntil) finish(EndReason.FINISHED);
		else if (age > 40) finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		FlameGuards.stop(entity());
		startCooldown();
	}
}
