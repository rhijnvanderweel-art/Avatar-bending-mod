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

import com.avatarbending.bender.Benders;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.render.CombatArms;
import com.avatarbending.client.render.DaggerLayer;
import com.avatarbending.client.render.EarthLayers;
import com.avatarbending.client.render.WaterLayers;

/** First person: the local player's arm follows the same bending animation (first_person keys or scaled arms) and holds a fire dagger while Fire Daggers is on. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	@Inject(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitModelPart"))
	private void avatarbending$firstPersonArm(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin,
			ModelPart arm, boolean sleeve, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		PlayerModel model = (PlayerModel) ((AvatarRenderer<?>) (Object) this).getModel();
		PoseLayer.Pose pose = PoseLayer.sample(mc.player, pt);
		// the combat guard places the arm itself (CombatArms); otherwise the bending animation moves it
		if (pose != null && !CombatArms.drawing) PoseLayer.applyFirstPersonArm(arm, pose, arm == model.rightArm);
		PublicBenderState pub = Benders.publicState(mc.player);
		if (pub.visual("fire.fire_daggers") != 0) {
			DaggerLayer.firstPerson(poseStack, collector, arm, arm == model.rightArm, mc.player.tickCount + pt, pub.blueFire());
		}
		if (pub.visual("earth.stone_fists") != 0) EarthLayers.firstPersonFist(poseStack, collector, arm, arm == model.rightArm, light);
		int whip = pub.visual("water.water_whip");
		if (whip != 0 && (arm == model.rightArm || whip >= 2)) {
			WaterLayers.firstPersonSleeve(poseStack, collector, arm, arm == model.rightArm, mc.player.tickCount + pt, light);
		}
	}
}
