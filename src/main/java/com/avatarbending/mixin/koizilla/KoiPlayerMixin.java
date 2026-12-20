package com.avatarbending.mixin.koizilla;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.ability.koizilla.Koizilla;
import com.avatarbending.entity.KoizillaEntity;

/**
 * Sneaking never takes a player out of a Koizilla (decision 126): not the one who became it (three sneaks end the form
 * instead) and not someone it holds in its hand. A Koizilla's water form (decision 128) lies down, so the player inside
 * fits through any gap a block high.
 */
@Mixin(Player.class)
public abstract class KoiPlayerMixin {
	@Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
	private void avatarbending$stayInKoizilla(CallbackInfoReturnable<Boolean> cir) {
		if (((Player) (Object) this).getVehicle() instanceof KoizillaEntity) cir.setReturnValue(false);
	}

	/** The water form keeps its player lying down (swimming in water, crawling on land), on both sides. */
	@Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
	private void avatarbending$waterFormLies(CallbackInfo ci) {
		Player self = (Player) (Object) this;
		if (Koizilla.inWater(self) && !self.isSpectator() && !self.isPassenger()) {
			self.setPose(Pose.SWIMMING);
			ci.cancel();
		}
	}
}
