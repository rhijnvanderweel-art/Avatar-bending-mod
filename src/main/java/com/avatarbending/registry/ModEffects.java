package com.avatarbending.registry;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;

import com.avatarbending.AvatarBending;
import com.avatarbending.effect.BurnOutEffect;
import com.avatarbending.effect.WetEffect;

/**
 * The mod's mob effects: {@code burn_out} (cannot bend, after running out of stamina) and {@code wet} (soaked by water
 * bending). The spirit wilds' own effects are in their extension (decision 138).
 */
public final class ModEffects {
	public static final Holder<MobEffect> BURN_OUT = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			AvatarBending.id("burn_out"), new BurnOutEffect());
	/** Applied by Water Whip / Frost Barrage (Full Moon); makes Deep Freeze possible and drips water particles. */
	public static final Holder<MobEffect> WET = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			AvatarBending.id("wet"), new WetEffect());

	private ModEffects() {
	}

	public static void init() {
	}
}
