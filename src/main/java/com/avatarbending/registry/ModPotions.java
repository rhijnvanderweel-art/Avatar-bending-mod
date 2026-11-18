package com.avatarbending.registry;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;

import com.avatarbending.AvatarBending;

/**
 * The Potion of Peaceful (decision 128): it calms a mind the Fog of Lost Souls is eating at. Drinking it takes most of
 * the insanity away at once ({@code fogOfLostSouls.peacefulPotion}) and gives Peace of Mind for a while (three minutes,
 * eight for the long one), during which the fog works far more slowly. Brewed from an awkward potion and moss, made
 * long with a flower; found in chests by the sea (shipwrecks, Hama's village, Kyoshi Island, the Fire Nation wreck, the
 * Water Tribe's houses).
 */
public final class ModPotions {
	// decision 132: the lite jar has no spirit wilds, so neither of their potions (they would show in the creative tabs)
	public static final Holder<Potion> PEACEFUL = com.avatarbending.Edition.lite() ? null : Registry.registerForHolder(BuiltInRegistries.POTION,
			AvatarBending.id("peaceful"), new Potion("peaceful", new MobEffectInstance(ModEffects.PEACE_OF_MIND, 3600)));
	public static final Holder<Potion> LONG_PEACEFUL = com.avatarbending.Edition.lite() ? null : Registry.registerForHolder(BuiltInRegistries.POTION,
			AvatarBending.id("long_peaceful"), new Potion("peaceful", new MobEffectInstance(ModEffects.PEACE_OF_MIND, 9600)));

	/**
	 * Decision 130: the Potion of Spirit Passage, found only in the Northern Water Tribe's houses: the overworld's void
	 * cannot hurt its drinker for {@code spiritWilds.passagePotionTicks}, the way into the spirit wilds.
	 */
	public static final Holder<Potion> SPIRIT_PASSAGE = com.avatarbending.Edition.lite() ? null : Registry.registerForHolder(BuiltInRegistries.POTION, AvatarBending.id("spirit_passage"),
			new Potion("spirit_passage", new MobEffectInstance(ModEffects.SPIRIT_PASSAGE,
					com.avatarbending.config.BendingConfig.get().i("spiritWilds.passagePotionTicks"))));

	private ModPotions() {
	}

	public static void init() {
	}
}
