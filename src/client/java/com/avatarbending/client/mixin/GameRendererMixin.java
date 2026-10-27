package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.client.air.ScooterRide;

/** Air Scooter: the view banks into turns and bobs with the ball (after vanilla's own hurt tilt). Cutscenes hide the hand. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	/** Avatar State cutscenes (decision 109): no hand in front of the camera while the camera flies around the player. */
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void avatarbending$noHandInCutscene(CallbackInfo ci) {
		if (com.avatarbending.client.fx.Cinema.inCutscene()) ci.cancel();
	}

	@Inject(method = "bobHurt", at = @At("TAIL"))
	private void avatarbending$scooterView(CameraRenderState cameraState, PoseStack poseStack, CallbackInfo ci) {
		ScooterRide.applyView(poseStack, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
	}
}
