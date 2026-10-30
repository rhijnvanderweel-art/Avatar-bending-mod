package com.avatarbending.ability.water;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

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
		AbilityRegistry.register(AbilityImpl.of(Abilities.WATER_CANNON, WaterCannon::new));
		TideShield.init();
		Freezes.init();
	}

	/** True if {@code target} holds up a Tide Shield facing {@code from} (a wave parts around them). */
	public static boolean shielded(LivingEntity target, Vec3 from) {
		return TideShield.shielded(target, from);
	}

	/**
	 * Bending that is not damage (Deep Freeze, bloodbending) reaches {@code target} from {@code from}: if their Tide Shield
	 * faces it, the shield takes {@code wear} and the bending is stopped (returns true).
	 */
	public static boolean shieldTakes(LivingEntity target, Vec3 from, float wear) {
		return TideShield.takes(target, from, wear);
	}

	/** Server stopping: drop every shield and thaw everyone (frozen players get their flight state back). */
	public static void clear() {
		TideShield.clear();
		Freezes.clear();
	}
}
