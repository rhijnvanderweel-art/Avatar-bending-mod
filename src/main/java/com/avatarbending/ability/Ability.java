package com.avatarbending.ability;

import com.avatarbending.bender.Bender;

/**
 * Shared interface of every ability. One implementation per ability; it only decides extra start conditions and
 * creates the running instance. Input, cooldowns, stamina, water, burn-out, variants and multipliers are handled by
 * {@link AbilityRunner} and {@link ActiveAbility} for players and NPC benders alike.
 */
public interface Ability {
	AbilityDef def();

	/** Ability-specific start condition (e.g. "must be on the ground"). Return a translation key suffix to refuse, or null. */
	default String check(Bender bender) {
		return null;
	}

	ActiveAbility create(Bender bender);
}
