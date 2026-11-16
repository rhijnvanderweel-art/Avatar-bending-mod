package com.avatarbending.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.sound.BendingSounds;

/**
 * Burn-out: the bender overdid it and cannot use any ability until it wears off.
 * The ability runner checks for it (only while the {@code avatarbending:do_burn_out} game rule is on).
 */
public class BurnOutEffect extends MobEffect {
	public BurnOutEffect() {
		super(MobEffectCategory.HARMFUL, 0x5A2A1E);
	}

	@Override
	public void onEffectStarted(MobEffectInstance effectInstance, LivingEntity entity) {
		BendingSounds.burnOutStart(entity);
	}

	@Override
	public void onEffectRemoved(MobEffectInstance effectInstance, LivingEntity entity) {
		BendingSounds.burnOutEnd(entity);
	}
}
