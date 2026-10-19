package com.avatarbending.ability;

import java.util.function.Function;

import com.avatarbending.bender.Bender;

/** The usual {@link Ability}: an optional start check plus a factory for the running instance. */
public record AbilityImpl(AbilityDef def, Function<Bender, String> checker, Function<Bender, ActiveAbility> factory) implements Ability {
	public static AbilityImpl of(AbilityDef def, Function<Bender, ActiveAbility> factory) {
		return new AbilityImpl(def, null, factory);
	}

	@Override
	public String check(Bender bender) {
		return checker == null ? null : checker.apply(bender);
	}

	@Override
	public ActiveAbility create(Bender bender) {
		return factory.apply(bender);
	}
}
