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

/**
 * Air Scooter: the view banks into turns and bobs with the ball (after vanilla's own hurt tilt). Cutscenes and the
 * phoenix camera hide the hand.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	/**
	 * Avatar State cutscenes and the Phoenix Dive camera (decisions 109, 114): no hand in front of the camera while it
	 * is away from the player.
	 */
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void avatarbending$noHandInCutscene(CallbackInfo ci) {
		if (com.avatarbending.client.fx.Cinema.inCutscene() || com.avatarbending.client.fx.AvatarMovesClientFx.ridingPhoenix()) ci.cancel();
	}

	@Inject(method = "bobHurt", at = @At("TAIL"))
	private void avatarbending$scooterView(CameraRenderState cameraState, PoseStack poseStack, CallbackInfo ci) {
		float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		ScooterRide.applyView(poseStack, pt);
		// the wind staff's glider banks into turns (decision 121)
		com.avatarbending.client.air.GliderFlight.applyView(poseStack, pt);
		// tumbling inside Ocean's Wrath's tsunami (decision 121)
		com.avatarbending.client.water.TsunamiView.applyView(poseStack, pt);
	}
}
