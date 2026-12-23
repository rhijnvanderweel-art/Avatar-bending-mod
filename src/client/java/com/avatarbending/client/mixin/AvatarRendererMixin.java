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
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.render.DaggerLayer;
import com.avatarbending.client.render.DaggerVisuals;
import com.avatarbending.client.look.game.OwnArms;
import com.avatarbending.client.look.game.StoneLayer;

/** Possessing bloodbenders wear the possessed player's skin and name. First person: the player's own arms do the bending animation (OwnArms; the sub-elements and the Avatar State move the game's hand by their first_person keys), with the blades of Fire Daggers and the stone on them. */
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
		boolean right = arm == model.rightArm;
		PoseLayer.Pose pose = PoseLayer.sample(mc.player, pt);
		// an arm that does its move has its place already; otherwise the animation moves the game's hand
		if (OwnArms.drawing()) OwnArms.flesh(arm, right);
		else if (pose != null) PoseLayer.applyFirstPersonArm(arm, pose, right);
		// the blades burn on, grow and go out by their own clock, so they are asked for whether the flag is on or not
		DaggerVisuals.Sample daggers = DaggerVisuals.sample(mc.player, Benders.publicState(mc.player), pose, pt);
		if (daggers != null) DaggerLayer.firstPerson(poseStack, collector, arm, right, daggers);
		// Stone Armor and Stone Fists (decision 139)
		StoneLayer.firstPerson(poseStack, collector, light, arm, right);
	}
}
