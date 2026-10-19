package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;

import com.avatarbending.client.fx.DustClouds;

/** Dust Veil: name tags of everyone inside a dust cloud are hidden. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "shouldShowName", at = @At("HEAD"), cancellable = true)
	private void avatarbending$hideInDust(Entity entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
		if (DustClouds.hidesName(entity)) cir.setReturnValue(false);
	}
}
