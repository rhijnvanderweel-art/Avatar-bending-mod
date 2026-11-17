package com.avatarbending.registry;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;

import com.avatarbending.AvatarBending;
import com.avatarbending.effect.BurnOutEffect;
import com.avatarbending.effect.WetEffect;

/**
 * The mod's mob effects: {@code burn_out} (cannot bend, after running out of stamina), {@code wet} (soaked by water
 * bending), {@code peace_of_mind} (the Potion of Peaceful's calm, decision 128) and {@code spirit_passage} (the void
 * cannot hurt, decision 130).
 */
public final class ModEffects {
	public static final Holder<MobEffect> BURN_OUT = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			AvatarBending.id("burn_out"), new BurnOutEffect());
	/** Applied by Water Whip / Frost Barrage (Full Moon); makes Deep Freeze possible and drips water particles. */
	public static final Holder<MobEffect> WET = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			AvatarBending.id("wet"), new WetEffect());
	/** Decision 128: from the Potion of Peaceful; the Fog of Lost Souls eats at the mind more slowly. */
	public static final Holder<MobEffect> PEACE_OF_MIND = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			AvatarBending.id("peace_of_mind"), new com.avatarbending.effect.PeaceOfMindEffect());

	/** Decision 130: from the Potion of Spirit Passage; the overworld's void cannot hurt its drinker. */
	public static final Holder<MobEffect> SPIRIT_PASSAGE = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			AvatarBending.id("spirit_passage"), new com.avatarbending.effect.SpiritPassageEffect());

	private ModEffects() {
	}

	public static void init() {
	}
}
