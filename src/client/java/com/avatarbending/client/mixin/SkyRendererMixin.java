package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.SkyRenderer;

import com.avatarbending.client.render.SummonedMoonRenderer;

/** Moon Call (decision 115): while the summoned moon hangs in the sky, the ordinary moon is gone from its place. */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
	/** Decision 119: no sky at all during silhouette impact frames. */
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void avatarbending$silhouette(CallbackInfo ci) {
		if (com.avatarbending.client.fx.Silhouette.active()) ci.cancel();
	}

	@Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
	private void avatarbending$hideMoon(CallbackInfo ci) {
		if (SummonedMoonRenderer.visible()) ci.cancel();
	}
}
