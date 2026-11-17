package com.avatarbending.effect;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Spirit Passage (decision 130), from the Potion of Spirit Passage the Northern Water Tribe keeps: while it lasts the
 * overworld's void cannot hurt its drinker, who falls through it into the spirit wilds unharmed. Without it the void
 * kills on the way down ({@code spirit/SpiritWilds#allowDamage}).
 */
public class SpiritPassageEffect extends MobEffect {
	public SpiritPassageEffect() {
		super(MobEffectCategory.BENEFICIAL, 0xB9C9FF, ParticleTypes.END_ROD);
	}
}
