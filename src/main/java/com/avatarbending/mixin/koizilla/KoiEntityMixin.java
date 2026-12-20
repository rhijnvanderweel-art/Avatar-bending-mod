package com.avatarbending.mixin.koizilla;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.ability.koizilla.Koizilla;

/** A Koizilla's water form (decision 128) swims whenever it is in water, sprinting or not: it is the water. */
@Mixin(Entity.class)
public abstract class KoiEntityMixin {
	@Inject(method = "updateSwimming", at = @At("HEAD"), cancellable = true)
	private void avatarbending$waterFormSwims(CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (self instanceof Player && Koizilla.inWater(self)) {
			self.setSwimming(self.isInWater() && !self.isPassenger());
			ci.cancel();
		}
	}
}
