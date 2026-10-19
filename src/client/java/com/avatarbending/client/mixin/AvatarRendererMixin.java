package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;

import com.avatarbending.client.anim.PoseLayer;

/** First person: the local player's arm follows the same bending animation (first_person keys or scaled arms). */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart"))
	private void avatarbending$firstPersonArm(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin,
			ModelPart arm, boolean sleeve, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		PoseLayer.Pose pose = PoseLayer.sample(mc.player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		if (pose == null) return;
		PlayerModel model = (PlayerModel) ((AvatarRenderer<?>) (Object) this).getModel();
		PoseLayer.applyFirstPersonArm(arm, pose, arm == model.rightArm);
	}
}
