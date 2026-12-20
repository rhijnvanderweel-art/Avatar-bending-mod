package com.avatarbending.spirit.wilds;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.BendingConfig;

/**
 * The spirit wilds' potions (decision 138: part of their extension).
 * <p>
 * The Potion of Peaceful (decision 128) calms a mind the Fog of Lost Souls is eating at. Drinking it takes most of the
 * insanity away at once ({@code fogOfLostSouls.peacefulPotion}) and gives Peace of Mind for a while (three minutes,
 * eight for the long one), during which the fog works far more slowly. Brewed from an awkward potion and moss, made long
 * with a flower; found in chests by the sea (shipwrecks, Hama's village, Kyoshi Island, the Fire Nation wreck, the Water
 * Tribe's houses).
 * <p>
 * The Potion of Spirit Passage (decision 130), found only in the Northern Water Tribe's houses: the overworld's void
 * cannot hurt its drinker for {@code spiritWilds.passagePotionTicks}, the way into the spirit wilds.
 */
public final class WildsPotions {
	public static final Holder<Potion> PEACEFUL = Registry.registerForHolder(BuiltInRegistries.POTION, AvatarBending.id("peaceful"),
			new Potion("peaceful", new MobEffectInstance(WildsEffects.PEACE_OF_MIND, 3600)));
	public static final Holder<Potion> LONG_PEACEFUL = Registry.registerForHolder(BuiltInRegistries.POTION, AvatarBending.id("long_peaceful"),
			new Potion("peaceful", new MobEffectInstance(WildsEffects.PEACE_OF_MIND, 9600)));
	public static final Holder<Potion> SPIRIT_PASSAGE = Registry.registerForHolder(BuiltInRegistries.POTION, AvatarBending.id("spirit_passage"),
			new Potion("spirit_passage", new MobEffectInstance(WildsEffects.SPIRIT_PASSAGE, BendingConfig.get().i("spiritWilds.passagePotionTicks"))));

	private WildsPotions() {
	}

	/** Registers the potions (loading the class is enough). */
	public static void init() {
	}
}
