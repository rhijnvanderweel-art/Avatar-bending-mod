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
 * Scooter the keys drive the ball (ScooterRide). In a beam clash the jump key only pushes the beam (decision 128): the
 * player does not jump.
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void avatarbending$restrained(CallbackInfo ci) {
		LocalRestraint.adjust((ClientInput) (Object) this);
		com.avatarbending.client.air.ScooterRide.drive((ClientInput) (Object) this);
		ClientInput input = (ClientInput) (Object) this;
		if (com.avatarbending.client.render.ClashRenderer.inClash() && input.keyPresses.jump()) {
			net.minecraft.world.entity.player.Input k = input.keyPresses;
			input.keyPresses = new net.minecraft.world.entity.player.Input(k.forward(), k.backward(), k.left(), k.right(), false, k.shift(), k.sprint());
		}
	}
}
