package com.avatarbending.ability.fire;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;

/** Registers the fire abilities (phase 5). Ember Skin lives in {@link com.avatarbending.bender.Passives}. */
public final class FireAbilities {
	private FireAbilities() {
	}

	/** Per-bender state kept between uses, dropped when the bender is gone. */
	public static void forget(java.util.UUID id) {
		Fireball.forget(id);
	}

	public static void register() {
		AbilityRegistry.register(AbilityImpl.of(Abilities.FIREBALL, Fireball::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.FLAME_STREAM, FlameStream::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.CRESCENT_KICK, CrescentKick::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.FLAME_GUARD, FlameGuard::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.RISING_SLASH, RisingSlash::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.FIRE_SLAM, FireSlam::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.FIRE_DAGGERS, FireDaggers::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.INFERNO_BLAST, InfernoBlast::new));
		FlameGuards.init();
	}
}
