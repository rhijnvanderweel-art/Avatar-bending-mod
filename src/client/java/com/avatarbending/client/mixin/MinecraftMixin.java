package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;

import com.avatarbending.client.ClientState;
import com.avatarbending.client.input.FightingInput;

/** In fighting mode, clicks bend instead of using items or attacking (see FightingInput for the exceptions). */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void avatarbending$drainHotbarKeys(CallbackInfo ci) {
		Minecraft mc = (Minecraft) (Object) this;
		if (!ClientState.fighting || mc.gui.screen() != null) return;
		// number keys select ability slots while fighting; they must not also switch the held item
		for (var key : mc.options.keyHotbarSlots) {
			while (key.consumeClick()) {
			}
		}
	}

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void avatarbending$blockUse(CallbackInfo ci) {
		if (FightingInput.blocksUse((Minecraft) (Object) this)) ci.cancel();
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void avatarbending$blockAttack(CallbackInfoReturnable<Boolean> cir) {
		if (FightingInput.blocksAttack((Minecraft) (Object) this)) cir.setReturnValue(false);
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void avatarbending$blockContinueAttack(boolean down, CallbackInfo ci) {
		if (FightingInput.blocksAttack((Minecraft) (Object) this)) ci.cancel();
	}
}
