package com.avatarbending.ability.water;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;

/** Registers the water abilities (phase 7). Water Bond (rain and cold biomes count as a source) lives in WaterSources. */
public final class WaterAbilities {
	private WaterAbilities() {
	}

	public static void register() {
		AbilityRegistry.register(new AbilityImpl(Abilities.WATER_SPOUT, WaterSpoutRide::check, WaterSpoutRide::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.TIDE_SHIELD, TideShield::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.WATER_WHIP, WaterWhip::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.DEEP_FREEZE, DeepFreeze::check, DeepFreeze::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.CRASHING_WAVE, CrashingWave::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.ICEFALL, Icefall::new));
		AbilityRegistry.register(AbilityImpl.of(Abilities.FROST_BARRAGE, FrostBarrage::new));
		TideShield.init();
		Freezes.init();
	}

	/** Server stopping: drop every shield and thaw everyone (frozen players get their flight state back). */
	public static void clear() {
		TideShield.clear();
		Freezes.clear();
	}
}
