package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.combat.DamageReducers;

/**
 * Players have their own {@code actuallyHurt} (it does not call LivingEntity's), so the damage reducers hook in here too.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true)
	private float avatarbending$reduceDamage(float amount, ServerLevel level, DamageSource source) {
		return DamageReducers.apply((LivingEntity) (Object) this, source, amount);
	}
}
