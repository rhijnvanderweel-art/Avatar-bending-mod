package com.avatarbending.client.render;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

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
 * First-person arms for the close-combat toggles (Stone Fists, Fire Daggers) and the Fire Bow (decision 122: the left
 * fist on the grip of a full-size bow pointing where it shoots, the right fist on the string, coming back to the jaw
 * as it is drawn). Vanilla only draws the main hand and
 * swings it sideways; here both empty hands are up in a guard in front of the camera, and every strike of the combo has
 * its own first-person motion (straight punch, hook, uppercut, block; the daggers' stab, lunge, plunge and rip) timed by the same strike animation
 * the server plays, so the hit lands on the animation's "hit" frame. The arm itself is drawn by the player renderer
 * (skin, sleeve, and through AvatarRendererMixin the stone gauntlet or the fire blade).
 */
public final class CombatArms {
	private enum Shape {
		STRAIGHT, HOOK, UPPERCUT, STAB, LUNGE, PLUNGE, RIP, BLOCK
	}

	/** Set while an arm is drawn here: the pose layer's own first-person arm rotation must not apply on top. */
	public static boolean drawing;
	/** Fire Daggers (decision 125): how far each arm's strike has whipped its blade forward (0 guard .. 1 driven in); right, left. */
	private static final float[] THRUST = new float[2];

	/** How far this arm's stab has turned its blade from the guard to point at the target (first person). */
	public static float thrust(boolean right) {
		return THRUST[right ? 0 : 1];
	}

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
		if (p == null || avatar == null || avatar.isInvisible || !active(p)) return false;
		HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? p.getMainArm() : p.getMainArm().getOpposite();
		PublicBenderState pub = Benders.publicState(p);
		// the Fire Bow takes both hands, whatever they hold (decision 122)
		if (pub.visual(FireBowVisuals.ID) != 0) return bow(pose, collector, light, avatar, arm, partialTick, p, pub);
		if (!stack.isEmpty()) return false;
		float s = arm == HumanoidArm.RIGHT ? 1f : -1f;
		float t = p.tickCount + partialTick;

		// the guard: both fists up and a little in, a slow bob (the two arms out of step)
		float[] o = {-0.10f, 0.06f + 0.015f * Mth.sin(t * 0.2f + s), 0f, 6f, 0f, 0f}; // dx, dy, dz, yaw, roll, pitch
		PoseLayer.Playing strike = PoseLayer.playing(p, Channel.OVERLAY, partialTick);
		float thrust = 0f;
		if (strike != null) {
			Shape shape = shapeOf(strike.def().id);
			HumanoidArm striking = armOf(strike.def().id);
			if (shape != null && (striking == null || striking == arm)) thrust = addStrike(o, shape, strike, s);
		}
		THRUST[arm == HumanoidArm.RIGHT ? 0 : 1] = thrust;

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

	// ------------------------------------------------------------------ the Fire Bow (decision 122)

	/**
	 * Where things are in first person with the Fire Bow, in camera space (x right, y up, the camera looking down -z, in
	 * blocks): the left fist on the grip, a little left of and below the crosshair; the bow at full size (its tips leave
	 * the top and bottom of the picture, as big as others see it), canted a little, pointing where the shot goes; the
	 * nock at rest, and drawn back under the eye. Each arm is placed so it reaches up from below the picture to its fist.
	 */
	private static final Vector3f FP_GRIP = new Vector3f(-0.13f, -0.17f, -0.80f);
	private static final Vector3f FP_DRAWN = new Vector3f(-0.10f, -0.23f, -0.28f);
	private static final Vector3f FP_LEFT_REACH = new Vector3f(0.32f, 0.82f, -0.48f).normalize();
	private static final Vector3f FP_RIGHT_SHOULDER = new Vector3f(0.34f, -0.78f, -0.30f);
	private static final float FP_SCALE = 0.95f, FP_CANT = 12f, ARM_REACH = 10f / 16f;

	/** The bow's own frame in first person: at the grip, its forward the camera's forward, canted. */
	private static Matrix4f bowFrame() {
		return new Matrix4f().translation(FP_GRIP).rotateY((float) Math.PI).rotateZ((float) Math.toRadians(FP_CANT)).scale(FP_SCALE);
	}

	/** Both hands on the Fire Bow: the left on the grip (with the bow), the right on the string. */
	private static boolean bow(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState avatar, HumanoidArm arm, float pt,
			LocalPlayer p, PublicBenderState pub) {
		FireBowVisuals.Sample s = FireBowVisuals.sample(p, pub, pt);
		if (s == null) return false;
		Matrix4f frame = bowFrame();
		Vector3f rest = frame.transformPosition(new Vector3f(0f, 0f, FireBowVisuals.TIP_Z));
		Vector3f fist, reach;
		if (arm == HumanoidArm.LEFT) {
			fist = new Vector3f(FP_GRIP);
			reach = new Vector3f(FP_LEFT_REACH);
		} else {
			fist = new Vector3f(rest).lerp(FP_DRAWN, FireBowVisuals.pull(s));
			reach = new Vector3f(fist).sub(FP_RIGHT_SHOULDER).normalize();
		}
		// the arm's pivot (its shoulder end) sits one arm's reach back from the fist, below the picture
		Vector3f shoulder = new Vector3f(fist).sub(new Vector3f(reach).mul(ARM_REACH));
		float side = arm == HumanoidArm.RIGHT ? -1f : 1f;
		pose.pushPose();
		pose.translate(shoulder.x, shoulder.y, shoulder.z);
		pose.mulPose(new Matrix4f().rotation(new Quaternionf().rotationTo(0f, 1f, 0f, reach.x, reach.y, reach.z)));
		// undo the arm's own pivot offset (5, 2, 0 pixels to its side), so the pivot lands on the shoulder point
		pose.translate(-side * 5f / 16f, -2f / 16f, 0f);
		Minecraft mc = Minecraft.getInstance();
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
		if (arm == HumanoidArm.LEFT) {
			pose.pushPose();
			pose.mulPose(frame);
			// the string comes back to where the drawing fist goes
			Vector3f drawn = new Matrix4f(frame).invert().transformPosition(new Vector3f(FP_DRAWN));
			FireBowVisuals.drawBow(pose, collector, s, drawn);
			float forming = FireBowVisuals.arrowInHand(s);
			if (forming > 0f) {
				// the new arrow forms right on the string
				pose.translate(0.03f, 0f, FireBowVisuals.TIP_Z + FireBowVisuals.ARROW_LENGTH * 0.5f);
				FireBowVisuals.arrow(pose, collector, s, forming);
			}
			pose.popPose();
		}
		return true;
	}

	private static Shape shapeOf(String animId) {
		return switch (animId) {
			case "earth/stone_fists_combo_1" -> Shape.STRAIGHT;
			case "earth/stone_fists_combo_2" -> Shape.HOOK;
			case "earth/stone_fists_combo_3" -> Shape.UPPERCUT;
			case "earth/stone_fists_block" -> Shape.BLOCK;
			case "fire/fire_daggers_combo_1" -> Shape.STAB;
			case "fire/fire_daggers_combo_2" -> Shape.LUNGE;
			case "fire/fire_daggers_combo_3" -> Shape.PLUNGE;
			case "fire/fire_daggers_combo_4" -> Shape.RIP;
			default -> null;
		};
	}

	/** The arm a strike uses, or null for both (block, the daggers' finisher). */
	private static HumanoidArm armOf(String animId) {
		return switch (animId) {
			case "earth/stone_fists_combo_1", "earth/stone_fists_combo_3", "fire/fire_daggers_combo_2" -> HumanoidArm.RIGHT;
			case "earth/stone_fists_combo_2", "fire/fire_daggers_combo_1", "fire/fire_daggers_combo_3" -> HumanoidArm.LEFT;
			default -> null;
		};
	}

	/**
	 * Adds a strike to the guard offsets. {@code wind} rises during the wind-up and falls back as the strike goes out;
	 * {@code ext} rises fast to the hit frame, holds for a moment and eases back to the guard. Returns how far the
	 * strike has turned a held blade forward (Fire Daggers: the blade whips round in the wind-up and stays on the
	 * target until the arm is back in the guard).
	 */
	private static float addStrike(float[] o, Shape shape, PoseLayer.Playing strike, float s) {
		float t = strike.time();
		float w = strike.weight();
		if (shape == Shape.BLOCK) {
			float b = w * ease(Math.min(1f, t / 3f));
			add(o, b, -0.30f, 0.30f, 0.06f, 28f, -18f, -10f);
			return 0f;
		}
		float hit = Math.max(1f, strike.def().event("hit"));
		float len = Math.max(hit + 2f, strike.def().length);
		// the finisher holds both blades in until its rip, then the arms tear apart
		float rip = strike.def().event("rip");
		float held = rip > hit ? rip - hit : 1.5f;
		float wind;
		float ext;
		if (t < hit * 0.5f) {
			wind = ease(t / (hit * 0.5f));
			ext = 0f;
		} else if (t < hit) {
			float f = (t - hit * 0.5f) / (hit * 0.5f);
			wind = 1f - ease(f);
			ext = 1f - (1f - f) * (1f - f) * (1f - f);
		} else if (t < hit + held) {
			wind = 0f;
			ext = 1f;
		} else {
			wind = 0f;
			ext = 1f - ease(Math.min(1f, (t - hit - held) / (len - hit - held)));
		}
		float turned = Math.max(Math.min(1f, t / (hit * 0.5f)) * (t < hit ? 1f : 0f), ext) * w;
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
			case STAB -> {
				// a fast straight stab with the lead hand: back a little, then the point goes to the crosshair
				add(o, wind, 0.02f, -0.06f, 0.14f, 0f, 0f, 4f);
				add(o, ext, -0.20f, 0.12f, -0.62f, 20f, 0f, -6f);
			}
			case LUNGE -> {
				// the rear hand drops to the hip, then drives in deep and low
				add(o, wind, 0.06f, -0.22f, 0.16f, -6f, 0f, 10f);
				add(o, ext, -0.24f, 0.06f, -0.74f, 22f, 0f, -8f);
			}
			case PLUNGE -> {
				// up over the head, then down point first
				add(o, wind, -0.06f, 0.40f, 0.06f, -2f, 12f, -24f);
				add(o, ext, -0.36f, -0.10f, -0.44f, 36f, -14f, 22f);
			}
			case RIP -> {
				// both hands back to the hips, both blades driven in side by side, then torn apart sideways
				add(o, wind, 0.04f, -0.20f, 0.16f, 0f, 0f, 10f);
				float torn = rip > hit && t >= rip ? ease((t - rip) / 2.5f) * ext : 0f;
				add(o, ext - torn, -0.24f, 0.06f, -0.72f, 20f, 0f, -8f);
				add(o, torn, 0.34f, 0.06f, -0.30f, -34f, 16f, -4f);
			}
			default -> {
			}
		}
		return shape == Shape.STAB || shape == Shape.LUNGE || shape == Shape.PLUNGE || shape == Shape.RIP ? turned : 0f;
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
