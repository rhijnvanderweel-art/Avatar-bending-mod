package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.bender.Passives;

/**
 * Ember Skin (fire passive): fire benders and fire-main avatars are fire immune like a blaze, so lava, fire blocks and
 * flint and steel never burn them. Bending fire uses its own damage type (not tagged as vanilla fire), so other
 * firebenders' attacks still hurt them; they just are not set on fire. Works on both sides from the synced flag.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
	/** A Koizilla's water form (decision 128) swims whenever it is in water, sprinting or not: it is the water. */
	@Inject(method = "updateSwimming", at = @At("HEAD"), cancellable = true)
	private void avatarbending$waterFormSwims(CallbackInfo ci) {
		Entity self = (Entity) (Object) this;
		if (self instanceof net.minecraft.world.entity.player.Player && com.avatarbending.ability.koizilla.Koizilla.inWater(self)) {
			self.setSwimming(self.isInWater() && !self.isPassenger());
			ci.cancel();
		}
	}

	@Inject(method = "fireImmune", at = @At("HEAD"), cancellable = true)
	private void avatarbending$emberSkin(CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof LivingEntity living && Passives.hasEmberSkin(living)) cir.setReturnValue(true);
	}
}
