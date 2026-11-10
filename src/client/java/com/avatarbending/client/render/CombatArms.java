package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

import com.avatarbending.anim.AnimationDef.Channel;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.anim.PoseLayer;

/**
 * First-person arms for the close-combat toggles (Stone Fists, Fire Daggers) and the Fire Bow (the bow hand out to
 * the left of centre, the drawing hand coming in as the string is pulled; decision 121). Vanilla only draws the main hand and
 * swings it sideways; here both empty hands are up in a guard in front of the camera, and every strike of the combo has
 * its own first-person motion (straight punch, hook, uppercut, slash, thrust, block) timed by the same strike animation
 * the server plays, so the hit lands on the animation's "hit" frame. The arm itself is drawn by the player renderer
 * (skin, sleeve, and through AvatarRendererMixin the stone gauntlet or the fire blade).
 */
public final class CombatArms {
	private enum Shape {
		STRAIGHT, HOOK, UPPERCUT, SLASH, THRUST, BLOCK
	}

	/** Set while an arm is drawn here: the pose layer's own first-person arm rotation must not apply on top. */
	public static boolean drawing;

	private CombatArms() {
	}

	/** True while the local player holds up Stone Fists, Fire Daggers or the Fire Bow. */
	public static boolean active(LocalPlayer p) {
		PublicBenderState pub = Benders.publicState(p);
		return pub.visual("earth.stone_fists") != 0 || pub.visual("fire.fire_daggers") != 0 || pub.visual(FireBowVisuals.ID) != 0;
	}

	/**
	 * Draws one empty hand in the guard (with the current strike). Returns false when vanilla should draw this hand
	 * itself (the stance is off, or the hand holds something).
	 */
	public static boolean submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar, InteractionHand hand,
			ItemStack stack, float inverseArmHeight, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null || avatar == null || avatar.isInvisible || !stack.isEmpty() || !active(p)) return false;
		HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
		float s = arm == HumanoidArm.RIGHT ? 1f : -1f;
		float t = p.tickCount + partialTick;

		// the guard: both fists up and a little in, a slow bob (the two arms out of step)
		float[] o = {-0.10f, 0.06f + 0.015f * Mth.sin(t * 0.2f + s), 0f, 6f, 0f, 0f}; // dx, dy, dz, yaw, roll, pitch
		PoseLayer.Playing strike = PoseLayer.playing(p, Channel.OVERLAY, partialTick);
		PublicBenderState pub = Benders.publicState(p);
		if (pub.visual(FireBowVisuals.ID) != 0) {
			// Fire Bow (decision 121): the bow hand held out left of centre, the drawing hand coming in and back
			FireBowVisuals.Sample bow = FireBowVisuals.sample(p, pub, partialTick);
			if (arm == HumanoidArm.LEFT) add(o, 1f, -0.24f, 0.1f, -0.12f, 8f, 0f, -12f);
			else if (bow != null) add(o, FireBowVisuals.pull(bow), -0.26f, -0.06f, 0.28f, 22f, 0f, 6f);
			strike = null;
		}
		if (strike != null) {
			Shape shape = shapeOf(strike.def().id);
			HumanoidArm striking = armOf(strike.def().id);
			if (shape != null && (striking == null || striking == arm)) addStrike(o, shape, strike, s);
		}

		pose.pushPose();
		pose.translate(s * (0.64f + o[0]), -0.6f + o[1] + inverseArmHeight * -0.6f, -0.72f + o[2]);
		pose.rotateDegrees(Axis.YP, s * (45f + o[3]));
		pose.rotateDegrees(Axis.ZP, s * o[4]);
		pose.rotateDegrees(Axis.XP, o[5]);
		// from here on vanilla's own arm placement (FirstPersonHandsAndItemsRenderer.renderPlayerArm)
		pose.translate(s * -1.0f, 3.6f, 3.5f);
		pose.rotateDegrees(Axis.ZP, s * 120f);
		pose.rotateDegrees(Axis.XP, 200f);
		pose.rotateDegrees(Axis.YP, s * -135f);
		pose.translate(s * 5.6f, 0f, 0f);
		AvatarRenderer<?> renderer = mc.getEntityRenderDispatcher().getRenderer(avatar);
		Identifier skin = avatar.skin.body().texturePath();
		drawing = true;
		try {
			if (arm == HumanoidArm.RIGHT) renderer.renderRightHand(pose, collector, light, skin, avatar.showRightSleeve);
			else renderer.renderLeftHand(pose, collector, light, skin, avatar.showLeftSleeve);
		} finally {
			drawing = false;
		}
		pose.popPose();
		return true;
	}

	private static Shape shapeOf(String animId) {
		return switch (animId) {
			case "earth/stone_fists_combo_1" -> Shape.STRAIGHT;
			case "earth/stone_fists_combo_2" -> Shape.HOOK;
			case "earth/stone_fists_combo_3" -> Shape.UPPERCUT;
			case "earth/stone_fists_block" -> Shape.BLOCK;
			case "fire/fire_daggers_combo_1", "fire/fire_daggers_combo_2" -> Shape.SLASH;
			case "fire/fire_daggers_combo_3" -> Shape.THRUST;
			default -> null;
		};
	}

	/** The arm a strike uses, or null for both (block, double thrust). */
	private static HumanoidArm armOf(String animId) {
		return switch (animId) {
			case "earth/stone_fists_combo_1", "earth/stone_fists_combo_3", "fire/fire_daggers_combo_1" -> HumanoidArm.RIGHT;
			case "earth/stone_fists_combo_2", "fire/fire_daggers_combo_2" -> HumanoidArm.LEFT;
			default -> null;
		};
	}

	/**
	 * Adds a strike to the guard offsets. {@code wind} rises during the wind-up and falls back as the strike goes out;
	 * {@code ext} rises fast to the hit frame, holds for a moment and eases back to the guard.
	 */
	private static void addStrike(float[] o, Shape shape, PoseLayer.Playing strike, float s) {
		float t = strike.time();
		float w = strike.weight();
		if (shape == Shape.BLOCK) {
			float b = w * ease(Math.min(1f, t / 3f));
			add(o, b, -0.30f, 0.30f, 0.06f, 28f, -18f, -10f);
			return;
		}
		float hit = Math.max(1f, strike.def().event("hit"));
		float len = Math.max(hit + 2f, strike.def().length);
		float wind;
		float ext;
		if (t < hit * 0.5f) {
			wind = ease(t / (hit * 0.5f));
			ext = 0f;
		} else if (t < hit) {
			float f = (t - hit * 0.5f) / (hit * 0.5f);
			wind = 1f - ease(f);
			ext = 1f - (1f - f) * (1f - f) * (1f - f);
		} else if (t < hit + 1.5f) {
			wind = 0f;
			ext = 1f;
		} else {
			wind = 0f;
			ext = 1f - ease(Math.min(1f, (t - hit - 1.5f) / (len - hit - 1.5f)));
		}
		wind *= w;
		ext *= w;
		switch (shape) {
			case STRAIGHT -> {
				add(o, wind, 0f, -0.04f, 0.10f, 0f, 0f, 0f);
				add(o, ext, -0.30f, 0.10f, -0.52f, 18f, 0f, -4f);
			}
			case HOOK -> {
				add(o, wind, 0.12f, 0.02f, 0.04f, -30f, 10f, 0f);
				add(o, ext, -0.42f, 0.14f, -0.30f, 60f, -25f, 0f);
			}
			case UPPERCUT -> {
				add(o, wind, 0f, -0.18f, 0.02f, 0f, 0f, 18f);
				add(o, ext, -0.22f, 0.42f, -0.30f, 12f, 0f, -40f);
			}
			case SLASH -> {
				add(o, wind, 0.15f, 0.32f, 0.02f, -25f, 30f, -10f);
				add(o, ext, -0.48f, -0.12f, -0.30f, 55f, -25f, 10f);
			}
			case THRUST -> {
				add(o, wind, 0f, -0.10f, 0.12f, 0f, 0f, 6f);
				add(o, ext, -0.14f, 0.04f, -0.58f, 10f, 0f, -6f);
			}
			default -> {
			}
		}
	}

	private static void add(float[] o, float k, float dx, float dy, float dz, float yaw, float roll, float pitch) {
		o[0] += dx * k;
		o[1] += dy * k;
		o[2] += dz * k;
		o[3] += yaw * k;
		o[4] += roll * k;
		o[5] += pitch * k;
	}

	private static float ease(float x) {
		x = Mth.clamp(x, 0f, 1f);
		return x * x * (3f - 2f * x);
	}
}
