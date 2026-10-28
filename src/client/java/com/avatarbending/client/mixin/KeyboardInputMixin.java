package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;

import com.avatarbending.client.water.LocalRestraint;

/**
 * Frozen: the keys do nothing. Bloodbent: the bloodbender's keys walk the body instead of the player's own. On the Air
 * Scooter the keys drive the ball (ScooterRide).
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void avatarbending$restrained(CallbackInfo ci) {
		LocalRestraint.adjust((ClientInput) (Object) this);
		com.avatarbending.client.air.ScooterRide.drive((ClientInput) (Object) this);
	}
}
