package com.avatarbending.client.look.game;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FogType;

import com.avatarbending.ability.blood.PossessionData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.look.OwnArm;
import com.avatarbending.client.look.fire.OwnBow;
import com.avatarbending.client.render.DaggerVisuals;
import com.avatarbending.client.render.FireBowVisuals;
import com.avatarbending.registry.ModAttachments;

/**
 * First person (decision 139): while a move of the four elements plays, both empty hands are drawn doing its real
 * animation, instead of one hand hanging in its corner; the Fire Bow is held in both hands (decision 122). Where an arm is
 * comes from {@link OwnArm} and {@link OwnBow}; the game's own player renderer draws it, with the skin, the sleeve and
 * whatever the arm wears or holds.
 */
public final class OwnArms {
	private static final Matrix4f ARM = new Matrix4f(), PLACE = new Matrix4f();
	private static boolean drawing;
	private static float girth, stretch;

	private OwnArms() {
	}

	/** An arm is being drawn here right now: its place is in the pose stack already, not in the model part. */
	public static boolean drawing() {
		return drawing;
	}

	/**
	 * Where the player's own arm is in their view, from the arm's space to the view's, into {@code out}; returns how far it
	 * does the animation, 0 when the hand does none (nothing playing, something held, the Fire Bow in it).
	 */
	static float arm(LocalPlayer p, boolean right, float down, float partial, Matrix4f out) {
		InteractionHand hand = (p.getMainArm() == HumanoidArm.RIGHT) == right ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		if (!p.getItemInHand(hand).isEmpty() || possessing(p)) return 0f;
		PublicBenderState pub = Benders.publicState(p);
		if (pub.visual(FireBowVisuals.ID) != 0) return 0f;
		PoseLayer.Pose pose = PoseLayer.sample(p, partial);
		float w = pose == null ? 0f : pose.own(right);
		if (w <= 0.001f) return 0f;
		OwnArm.Hold hold = pub.visual(StoneLayer.FISTS) != 0 ? OwnArm.Hold.STONES : pub.visual(DaggerVisuals.ID) != 0 ? OwnArm.Hold.BLADES : OwnArm.Hold.BARE;
		pose.ownArm(right, hand == InteractionHand.MAIN_HAND, down, hold, out);
		return w;
	}

	/** Someone else's body has arms of its own (Puppet Master). */
	private static boolean possessing(LocalPlayer p) {
		PossessionData.Disguise d = p.getAttached(ModAttachments.DISGUISE);
		return d != null && d.bodyId() != 0;
	}

	/**
	 * Draws one of the player's hands doing its move: an empty one its animation, both of them, whatever they hold, on the
	 * Fire Bow. False when the game should draw this hand itself.
	 */
	public static boolean submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar, InteractionHand hand, ItemStack stack,
			float inverseArmHeight, float partial) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null || avatar == null || avatar.isInvisible) return false;
		boolean right = (hand == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT);
		FireBowVisuals.Sample bow = possessing(p) ? null : FireBowVisuals.sample(p, Benders.publicState(p), partial);
		if (bow != null) {
			OwnBow.arm(right, FireBowVisuals.pull(bow), ARM);
			draw(mc, pose, collector, light, avatar, right, 1f);
			// the left fist is on the grip
			if (!right) FireBowVisuals.own(pose, collector, bow);
			return true;
		}
		float w = stack.isEmpty() ? arm(p, right, inverseArmHeight, partial, ARM) : 0f;
		if (w <= 0f) return false;
		draw(mc, pose, collector, light, avatar, right, w);
		return true;
	}

	private static void draw(Minecraft mc, PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar, boolean right, float w) {
		girth = OwnArm.girth(w);
		stretch = OwnArm.stretch(ARM);
		AvatarRenderer<?> renderer = mc.getEntityRenderDispatcher().getRenderer(avatar);
		Identifier skin = avatar.skin.body().texturePath();
		pose.pushPose();
		pose.mulPose(PLACE.set(ARM));
		drawing = true;
		try {
			if (right) renderer.renderRightHand(pose, collector, light, skin, avatar.showRightSleeve);
			else renderer.renderLeftHand(pose, collector, light, skin, avatar.showLeftSleeve);
		} finally {
			drawing = false;
		}
		pose.popPose();
	}

	/** Where the arm that is being drawn is in the view, for what points somewhere of its own (the blades). */
	public static Matrix4f arm() {
		return ARM;
	}

	/** Puts the arm's model part where {@link OwnArm#flesh} has it, within the arm's own space. */
	public static void flesh(ModelPart arm, boolean right) {
		float m = right ? -1f : 1f;
		arm.x = m * (1f - girth);
		arm.y = 10f * (1f - stretch);
		arm.z = arm.xRot = arm.yRot = arm.zRot = 0f;
		arm.xScale = arm.zScale = girth;
		arm.yScale = stretch;
	}

	/** The tangent of half the world's field of view over that of the hands' (70 degrees; less in water, as the world's). */
	static float wide() {
		Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
		FogType in = camera.getFluidInCamera();
		double hands = in == FogType.WATER || in == FogType.LAVA ? 60.0 : 70.0;
		return (float) (Math.tan(Math.toRadians(camera.getFov() / 2.0)) / Math.tan(Math.toRadians(hands / 2.0)));
	}

	/** The player whose own view this is, if {@code e} is that player. */
	static LocalPlayer self(LivingEntity e) {
		return e instanceof LocalPlayer p && p == Minecraft.getInstance().player ? p : null;
	}
}
