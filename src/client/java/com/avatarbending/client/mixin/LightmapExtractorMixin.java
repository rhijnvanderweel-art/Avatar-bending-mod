package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;

import com.avatarbending.client.render.SummonedMoonRenderer;

/** Moon Call (decision 115): the summoned moon lights the night, so the sky light is raised while it hangs there. */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapExtractorMixin {
	@Inject(method = "extract", at = @At("TAIL"))
	private void avatarbending$moonlight(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
		// the values are only worked out afresh on ticks that rebuild the lightmap, so only then is it safe to add to them
		if (state.needsUpdate && state.skyLightColor != null) SummonedMoonRenderer.light(state);
		// decision 119: the silhouette impact frames turn every light off
		com.avatarbending.client.fx.Silhouette.lightmap(state);
	}
}
