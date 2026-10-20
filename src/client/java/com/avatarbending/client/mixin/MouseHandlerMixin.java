package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.MouseHandler;
import net.minecraft.world.entity.player.Inventory;

import com.avatarbending.client.input.FightingInput;
import com.avatarbending.client.water.LocalRestraint;

/**
 * Mouse wheel cycles ability slots in fighting mode; Alt + wheel still changes the held item. Frozen or bloodbent, the
 * mouse cannot turn the player's head.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Redirect(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"))
	private void avatarbending$scrollSlots(Inventory inventory, int newSlot) {
		int current = inventory.getSelectedSlot();
		int direction = Math.floorMod(newSlot - current, 9) == 1 ? 1 : -1;
		if (!FightingInput.onScroll(direction)) inventory.setSelectedSlot(newSlot);
	}

	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void avatarbending$noTurning(double movementTime, CallbackInfo ci) {
		if (LocalRestraint.restrained()) ci.cancel();
	}
}
