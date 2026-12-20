package com.avatarbending.client.mixin;

import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;

import com.avatarbending.client.fx.DustClouds;
import com.avatarbending.client.render.SummonedMoonRenderer;
import com.avatarbending.entity.DustCloud;
import com.avatarbending.client.extension.ClientExtensions;

/**
 * Dust Veil: inside someone else's dust cloud the fog closes in to about three blocks and turns sandy. The extensions
 * change the fog their way (decision 138). Moon Call's
 * summoned moon gives the night fog a red cast (decision 115). Inside Ocean's Wrath's tsunami the water is murky
 * (decision 121).
 */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	@Inject(method = "setupFog", at = @At("RETURN"))
	private void avatarbending$dustFog(Camera camera, int renderDistance, DeltaTracker delta, float darkness, ClientLevel level,
			CallbackInfoReturnable<FogData> cir) {
		// inside Ocean's Wrath's tsunami: murky water a few blocks deep (decision 121)
		com.avatarbending.client.water.TsunamiView.fog(cir.getReturnValue(), delta.getGameTimeDeltaPartialTick(false));
		// the extensions' own fog (decisions 129, 138)
		ClientExtensions.fog(cir.getReturnValue());
		DustCloud cloud = DustClouds.veiling(camera.entity(), camera.position());
		if (cloud == null) return;
		FogData fog = cir.getReturnValue();
		float d = cloud.density();
		float end = cloud.visibility() + (1f - d) * 40f;
		fog.environmentalStart = Math.min(fog.environmentalStart, end * 0.2f);
		fog.environmentalEnd = Math.min(fog.environmentalEnd, end);
		fog.skyEnd = Math.min(fog.skyEnd, end);
		fog.cloudEnd = Math.min(fog.cloudEnd, end);
	}

	@Inject(method = "computeFogColor", at = @At("TAIL"))
	private void avatarbending$dustColor(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darkness,
			Vector4f color, CallbackInfo ci) {
		SummonedMoonRenderer.fog(color);
		com.avatarbending.client.water.TsunamiView.fogColor(color, partialTick);
		ClientExtensions.fogColor(color);
		DustCloud cloud = DustClouds.veiling(camera.entity(), camera.position());
		if (cloud == null) return;
		float k = 0.85f * cloud.density();
		// Stomp Burst's dust is white (decision 121), Dust Veil's sandy
		float r = cloud.stomp() ? 0.93f : 0.62f, g = cloud.stomp() ? 0.93f : 0.55f, b = cloud.stomp() ? 0.91f : 0.42f;
		color.x += (r - color.x) * k;
		color.y += (g - color.y) * k;
		color.z += (b - color.z) * k;
	}
}
