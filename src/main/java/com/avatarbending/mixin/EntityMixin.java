package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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

	@Inject(method = "fireImmune", at = @At("HEAD"), cancellable = true)
	private void avatarbending$emberSkin(CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof LivingEntity living && Passives.hasEmberSkin(living)) cir.setReturnValue(true);
	}
}
