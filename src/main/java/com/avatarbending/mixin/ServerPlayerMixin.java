package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import com.avatarbending.bender.Progression;
import com.avatarbending.trials.TrialGear;

/**
 * Decision 135, twice: every point of vanilla experience a player picks up (orbs from mobs, ores, smelting, trading,
 * breeding and fishing, and the /xp command) also gives a bender bending exp, {@code exp.vanillaExpFactor} for each
 * point (orbs that mended a tool first only count what was left over, as vanilla does); and what the air trial lends
 * (the elytra and the rockets, {@link TrialGear}) cannot be dropped: every drop of a player goes through
 * {@code drop(ItemStack, boolean, Prediction)}, which then puts the stack back and drops nothing.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	@Inject(method = "giveExperiencePoints", at = @At("HEAD"))
	private void avatarbending$bendingExp(int amount, CallbackInfo ci) {
		Progression.vanillaExp((ServerPlayer) (Object) this, amount);
	}

	@Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;",
			at = @At("HEAD"), cancellable = true)
	private void avatarbending$keepTrialGear(ItemStack stack, boolean throwRandomly, Prediction prediction, CallbackInfoReturnable<ItemEntity> cir) {
		if (!TrialGear.is(stack)) return;
		TrialGear.keep((ServerPlayer) (Object) this, stack);
		cir.setReturnValue(null);
	}
}
