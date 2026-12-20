package com.avatarbending.client.mixin.koizilla;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;

import com.avatarbending.ability.koizilla.Koizilla;

/**
 * A Koizilla's water form (decision 128) is the player: the water is drawn by {@code KoiWaterRenderer}, never the
 * player themselves. Part of the Koizilla extension (decision 138).
 */
@Mixin(EntityRenderer.class)
public abstract class KoiEntityRendererMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void avatarbending$hideInWater(Entity entity, Frustum frustum, double x, double y, double z, float partialTicks,
			CallbackInfoReturnable<Boolean> cir) {
		if (Koizilla.inWater(entity)) cir.setReturnValue(false);
	}
}
