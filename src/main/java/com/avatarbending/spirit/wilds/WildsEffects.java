package com.avatarbending.spirit.wilds;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;

import com.avatarbending.AvatarBending;
import com.avatarbending.effect.PeaceOfMindEffect;
import com.avatarbending.effect.SpiritPassageEffect;

/**
 * The spirit wilds' mob effects: {@code peace_of_mind} (the Potion of Peaceful's calm, decision 128) and
 * {@code spirit_passage} (the void cannot hurt, decision 130). Part of the spirit wilds' extension (decision 138).
 */
public final class WildsEffects {
	/** From the Potion of Peaceful; the Fog of Lost Souls eats at the mind more slowly. */
	public static final Holder<MobEffect> PEACE_OF_MIND = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			AvatarBending.id("peace_of_mind"), new PeaceOfMindEffect());
	/** From the Potion of Spirit Passage; the overworld's void cannot hurt its drinker. */
	public static final Holder<MobEffect> SPIRIT_PASSAGE = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
			AvatarBending.id("spirit_passage"), new SpiritPassageEffect());

	private WildsEffects() {
	}

	/** Registers the effects (loading the class is enough). */
	public static void init() {
	}
}
