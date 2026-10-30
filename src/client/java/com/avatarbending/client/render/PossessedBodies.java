package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.ability.blood.Possession;
import com.avatarbending.ability.blood.PossessionData;
import com.avatarbending.bender.Benders;
import com.avatarbending.registry.ModAttachments;

/**
 * A creature possessed by a player's Puppet Master, as clients draw it (decisions 107, 115). Its picture is pinned to
 * the bloodbender's own (smoothly moving) position, turn and stride every frame, instead of trailing behind the
 * server's position updates: no delay and no sliding while standing still. In first person the bloodbender sees the
 * creature's own arm instead of their hand (for creatures with humanoid arms; others show no bare hand).
 */
public final class PossessedBodies {
	private PossessedBodies() {
	}

	/** Pins a possessed creature's picture to its bloodbender. */
	public static void pin(LivingEntity body, LivingEntityRenderState state, float pt) {
		int userId = Benders.publicState(body).visual(Possession.BODY_VISUAL);
		if (userId == 0 || body.level() == null || !(body.level().getEntity(userId) instanceof LivingEntity user)) return;
		state.x = Mth.lerp(pt, user.xo, user.getX());
		state.y = Mth.lerp(pt, user.yo, user.getY());
		state.z = Mth.lerp(pt, user.zo, user.getZ());
		float bodyRot = Mth.rotLerp(pt, user.yBodyRotO, user.yBodyRot);
		float headRot = Mth.rotLerp(pt, user.yHeadRotO, user.getYHeadRot());
		state.bodyRot = bodyRot;
		state.yRot = Mth.wrapDegrees(headRot - bodyRot);
		state.xRot = user.getXRot(pt);
		state.walkAnimationPos = user.walkAnimation.position(pt);
		state.walkAnimationSpeed = user.walkAnimation.speed(pt);
	}

	/**
	 * First person while possessing a creature: draws its arm in place of the hand. True when the hand was handled
	 * (drawn, or deliberately left out because the creature has no arm to show).
	 */
	public static boolean firstPersonArm(PoseStack pose, SubmitNodeCollector collector, int light, boolean right) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return false;
		PossessionData.Disguise d = mc.player.getAttached(ModAttachments.DISGUISE);
		if (d == null || d.bodyId() == 0 || !(mc.level.getEntity(d.bodyId()) instanceof LivingEntity body)) return false;
		EntityRenderer<?, ?> renderer = mc.getEntityRenderDispatcher().getRenderer(body);
		if (!(renderer instanceof LivingEntityRenderer<?, ?, ?> living) || !(living.getModel() instanceof HumanoidModel<?> model)) return true;
		Identifier texture = texture(living, body, mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		if (texture == null) return true;
		ModelPart arm = right ? model.rightArm : model.leftArm;
		arm.resetPose();
		arm.visible = true;
		arm.zRot = right ? 0.1f : -0.1f;
		collector.submitModelPart(arm, pose, RenderTypes.entityTranslucent(texture), light, OverlayTexture.NO_OVERLAY, null);
		return true;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Identifier texture(LivingEntityRenderer renderer, LivingEntity body, float pt) {
		LivingEntityRenderState state = (LivingEntityRenderState) renderer.createRenderState();
		renderer.extractRenderState(body, state, pt);
		return renderer.getTextureLocation(state);
	}
}
