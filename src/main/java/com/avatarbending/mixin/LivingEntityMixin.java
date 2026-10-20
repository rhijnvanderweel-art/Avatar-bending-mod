package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.combat.DamageReducers;

/**
 * Stone Armor, Stone Fists blocking and the full-moon ice reduce or change every hit, vanilla or bending (see
 * {@link DamageReducers}). Hooked into {@code actuallyHurt}, which only runs for hits that land (after invulnerability
 * frames, fire resistance, shields and Fabric's damage events), so armour wear and block effects match real hits.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true)
	private float avatarbending$reduceDamage(float amount, ServerLevel level, DamageSource source) {
		return DamageReducers.apply((LivingEntity) (Object) this, source, amount);
	}
}
