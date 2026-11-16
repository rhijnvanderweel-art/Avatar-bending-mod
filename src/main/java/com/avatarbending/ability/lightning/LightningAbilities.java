package com.avatarbending.ability.lightning;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;

/** Registers lightning bending (sub-element of fire, phase 5): learned from the lightning scroll or with /max. */
public final class LightningAbilities {
	private LightningAbilities() {
	}

	public static void register() {
		AbilityRegistry.register(AbilityImpl.of(Abilities.LIGHTNING_STRIKE, LightningStrike::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.REDIRECT, Redirect::new));
	}
}
