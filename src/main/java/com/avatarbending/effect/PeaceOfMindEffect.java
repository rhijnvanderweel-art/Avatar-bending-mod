package com.avatarbending.effect;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Peace of Mind (decision 128), from the Potion of Peaceful: while it lasts the Fog of Lost Souls eats at the mind far
 * more slowly ({@code fogOfLostSouls.peaceRiseScale}). Drinking the potion also takes most of the insanity away at once.
 */
public class PeaceOfMindEffect extends MobEffect {
	public PeaceOfMindEffect() {
		super(MobEffectCategory.BENEFICIAL, 0x9FE0C8, ParticleTypes.HAPPY_VILLAGER);
	}
}
