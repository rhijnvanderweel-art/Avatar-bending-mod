package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.combat.DamageReducers;
import com.avatarbending.entity.KoizillaEntity;

/**
 * Players have their own {@code actuallyHurt} (it does not call LivingEntity's), so the damage reducers hook in here too.
 * And (decision 126) sneaking never takes a player out of a Koizilla: not the one who became it (three sneaks end the
 * form instead) and not someone it holds in its hand.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {
	@Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
	private void avatarbending$stayInKoizilla(CallbackInfoReturnable<Boolean> cir) {
		if (((Player) (Object) this).getVehicle() instanceof KoizillaEntity) cir.setReturnValue(false);
	}

	@ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true)
	private float avatarbending$reduceDamage(float amount, ServerLevel level, DamageSource source) {
		return DamageReducers.apply((LivingEntity) (Object) this, source, amount);
	}
}
