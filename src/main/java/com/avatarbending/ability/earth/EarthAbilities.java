package com.avatarbending.ability.earth;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;

/** Registers the earth abilities (phase 6). Grounded (no suffocation) lives in ServerEvents. */
public final class EarthAbilities {
	private EarthAbilities() {
	}

	public static void register() {
		AbilityRegistry.register(AbilityImpl.of(Abilities.STONE_WALL, StoneWall::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.BOULDER_THROW, BoulderThrow::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.RISING_PILLAR, RisingPillar::check, RisingPillar::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.STONE_ARMOR, StoneArmor::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.STONE_FISTS, StoneFists::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.DUST_VEIL, DustVeil::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.EARTH_LIFT, EarthLift::check, EarthLift::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.EARTH_WAVE, EarthWave::check, EarthWave::new));
		EarthGuards.init();
	}
}
