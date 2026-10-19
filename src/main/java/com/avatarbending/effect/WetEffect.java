package com.avatarbending.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** Soaked by waterbending. Deep Freeze only works on wet targets; the client draws dripping water. */
public class WetEffect extends MobEffect {
	public WetEffect() {
		super(MobEffectCategory.NEUTRAL, 0x3F76E4);
	}
}
