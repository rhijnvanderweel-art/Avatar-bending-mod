package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Avatar;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;

import com.avatarbending.ability.blood.PossessionData;
import com.avatarbending.bender.Benders;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.render.CombatArms;
import com.avatarbending.client.render.DaggerLayer;
import com.avatarbending.client.render.EarthLayers;
import com.avatarbending.client.render.WaterLayers;

/** Possessing bloodbenders wear the possessed player's skin and name. First person: the local player's arm follows the same bending animation (first_person keys or scaled arms) and holds a fire dagger while Fire Daggers is on. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
	/** Puppet Master possession: the bloodbender looks like the player whose body they took (skin and name tag; decision 107). */
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
			at = @At("TAIL"))
	private void avatarbending$disguise(Avatar entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
		PossessionData.Disguise d = entity.getAttached(ModAttachments.DISGUISE);
		if (d == null || d.skin().isEmpty()) return;
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		PlayerInfo info = connection == null ? null : connection.getPlayerInfo(d.skin().get());
		if (info != null) state.skin = info.getSkin();
		if (state.nameTag != null && !d.name().isEmpty()) state.nameTag = Component.literal(d.name());
	}

	/** Possessing a creature: its arm instead of your hand in first person (decision 115). */
	@Inject(method = "renderRightHand", at = @At("HEAD"), cancellable = true)
	private void avatarbending$bodyRightHand(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin, boolean sleeve,
			CallbackInfo ci) {
		if (com.avatarbending.client.render.PossessedBodies.firstPersonArm(poseStack, collector, light, true)) ci.cancel();
	}

	@Inject(method = "renderLeftHand", at = @At("HEAD"), cancellable = true)
	private void avatarbending$bodyLeftHand(PoseStack poseStack, SubmitNodeCollector collector, int light, Identifier skin, boolean sleeve,
			CallbackInfo ci) {
		if (com.avatarbending.client.render.PossessedBodies.firstPersonArm(poseStack, collector, light, false)) ci.cancel();
	}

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
		// the blades burn on, grow and go out by their own clock, so they are asked for whether the flag is on or not
		com.avatarbending.client.render.DaggerVisuals.Sample daggers = com.avatarbending.client.render.DaggerVisuals.sample(mc.player, pub, pose, pt);
		if (daggers != null) {
			DaggerLayer.firstPerson(poseStack, collector, arm, arm == model.rightArm, com.avatarbending.client.render.DaggerVisuals.firstPerson(daggers,
					CombatArms.drawing ? CombatArms.thrust(true) : 0f, CombatArms.drawing ? CombatArms.thrust(false) : 0f));
		}
		if (pub.visual("earth.stone_fists") != 0) EarthLayers.firstPersonFist(poseStack, collector, arm, arm == model.rightArm, light);
		int whip = pub.visual("water.water_whip");
		if (whip != 0 && (arm == model.rightArm || whip >= 2)) {
			WaterLayers.firstPersonSleeve(poseStack, collector, arm, arm == model.rightArm, mc.player.tickCount + pt, light);
			if (whip == 3) WaterLayers.firstPersonTentacles(poseStack, collector, arm, arm == model.rightArm, mc.player.tickCount + pt, light);
		}
	}
}
