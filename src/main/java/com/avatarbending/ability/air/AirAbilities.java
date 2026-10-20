package com.avatarbending.ability.air;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;

/** Registers the air abilities (phase 4). Light Step lives in {@link com.avatarbending.bender.Passives}. */
public final class AirAbilities {
	private AirAbilities() {
	}

	public static void register() {
		AbilityRegistry.register(new AbilityImpl(Abilities.GUST, AirChecks::emptyHand, Gust::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.VORTEX_BEAM, AirChecks::emptyHand, VortexBeam::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.AIR_SCOOTER, AirChecks::onGround, AirScooter::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.GALE_SLASH, GaleSlash::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.STOMP_BURST, AirChecks::onGround, StompBurst::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.TWISTER, Twister::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.WIND_SPHERE, WindSphere::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.SKY_TEMPEST, AirChecks::onGround, SkyTempest::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.TAILWIND, Tailwind::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.STAFF_SLASH, StaffSlash::new));
		WindSpheres.init();
	}
}
