package com.avatarbending.client.fire;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Benders;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Fire Jet's flying pose (decision 134): the flyer lies along where they look, like a hero flying through the sky, one
 * fist forward, the other arm along the side, the legs together behind, the head raised to look ahead; diving, they go
 * head first, climbing they stand up into it. The whole model turns round its waist, so the body stays in its box. It
 * comes in with the speed (upright while hovering, fully stretched out from {@code poseFullSpeed}), so taking off and
 * stopping blend on their own. The jets then roar out of the soles behind ({@link #feet}).
 */
public final class FireJetPose {
	private static final String VISUAL = "fire.fire_jet";
	/** How far into the flying pose the entity is drawn this frame (0 = upright). */
	public static final RenderStateDataKey<Float> WEIGHT = RenderStateDataKey.create(() -> "avatarbending:fire_jet_pose");
	/** Pixels from the model's origin (the neck) down to the waist, the point the pose turns round. */
	private static final float WAIST = 12f;

	private FireJetPose() {
	}

	/** How stretched out a flyer is: 0 when not jetting or hovering, 1 at {@code poseFullSpeed} blocks a tick or faster. */
	public static float weight(LivingEntity e) {
		if (Benders.publicState(e).visual(VISUAL) == 0) return 0f;
		ConfigTree.Section c = BendingConfig.get().section("abilities.fire.fire_jet");
		double speed = new Vec3(e.getX() - e.xo, e.getY() - e.yo, e.getZ() - e.zo).length();
		double from = c.d("poseStartSpeed"), full = c.d("poseFullSpeed");
		return (float) Mth.clamp((speed - from) / Math.max(0.01, full - from), 0.0, 1.0);
	}

	/** The body's pitch in the pose, in radians: 90 degrees (lying) plus the look's pitch, scaled by the weight. */
	private static float pitch(float lookPitchDeg, float w) {
		return w * (float) Math.toRadians(90f + lookPitchDeg);
	}

	/** Lays the model along the look (after the bending animation and vanilla have posed it). */
	public static void apply(HumanoidModel<?> model, HumanoidRenderState state) {
		Float wBox = state.getData(WEIGHT);
		float w = wBox == null ? 0f : wBox;
		if (w <= 0f) return;
		float theta = pitch(state.xRot, w);
		float psi = w * (float) Math.toRadians(state.yRot);
		// the whole body turns round the waist: the pivot is the neck, so it is moved to keep the waist in place
		var root = model.root();
		root.xRot = theta;
		root.yRot = psi;
		float s = Mth.sin(theta), co = Mth.cos(theta);
		root.x += -WAIST * s * Mth.sin(psi);
		root.y += WAIST - WAIST * co;
		root.z += -WAIST * s * Mth.cos(psi);
		// the head looks ahead along the flight (its own pitch undoes the body's)
		model.head.xRot = Mth.lerp(w, model.head.xRot, (float) Math.toRadians(state.xRot) - theta);
		model.head.yRot = Mth.lerp(w, model.head.yRot, 0f);
		model.head.zRot = Mth.lerp(w, model.head.zRot, 0f);
		model.body.xRot = Mth.lerp(w, model.body.xRot, 0f);
		model.body.yRot = Mth.lerp(w, model.body.yRot, 0f);
		model.body.zRot = Mth.lerp(w, model.body.zRot, 0f);
		// every part back where it belongs on a straight body (a leaning torso has moved them, PoseLayer.bendAtHips)
		place(model.head, w, 0f, 0f, 0f);
		place(model.body, w, 0f, 0f, 0f);
		place(model.rightArm, w, -5f, 2f, 0f);
		place(model.leftArm, w, 5f, 2f, 0f);
		place(model.rightLeg, w, -1.9f, 12f, 0f);
		place(model.leftLeg, w, 1.9f, 12f, 0f);
		// the right fist leads, straight out over the head; the left arm lies along the side
		float sway = Mth.sin(state.ageInTicks * 0.35f) * 0.03f;
		pose(model.rightArm, w, (float) -Math.PI + 0.05f, 0f, -0.06f + sway);
		pose(model.leftArm, w, 0.12f, 0f, 0.08f);
		// the legs together, pointed back, one bent a little
		pose(model.rightLeg, w, 0.04f + sway, 0f, 0.03f);
		pose(model.leftLeg, w, 0.18f - sway, 0f, -0.03f);
	}

	private static void place(net.minecraft.client.model.geom.ModelPart part, float w, float x, float y, float z) {
		part.x = Mth.lerp(w, part.x, x);
		part.y = Mth.lerp(w, part.y, y);
		part.z = Mth.lerp(w, part.z, z);
	}

	private static void pose(net.minecraft.client.model.geom.ModelPart part, float w, float x, float y, float z) {
		part.xRot = Mth.lerp(w, part.xRot, x);
		part.yRot = Mth.lerp(w, part.yRot, y);
		part.zRot = Mth.lerp(w, part.zRot, z);
	}

	/**
	 * Where a flyer's soles are and which way the fire leaves them: at the feet pointing back and down while upright,
	 * behind the body along the flight when stretched out. Returns {x, y, z, dirX, dirY, dirZ} for the middle of the feet.
	 */
	public static double[] feet(LivingEntity p, Vec3 motion) {
		float w = weight(p);
		double speed = motion.length();
		Vec3 back = speed > 0.05 ? motion.scale(-1 / speed) : new Vec3(0, -1, 0);
		Vec3 upright = back.add(0, -0.6, 0).normalize();
		if (w <= 0f) return new double[] {p.getX(), p.getY() + 0.05, p.getZ(), upright.x, upright.y, upright.z};
		// the body lies along the look: the feet are the waist's height off the ground plus the legs' length behind
		Vec3 look = p.getLookAngle();
		double waist = WAIST / 16.0;
		Vec3 stretched = new Vec3(p.getX(), p.getY() + waist, p.getZ()).subtract(look.scale(waist + 0.05));
		Vec3 standing = new Vec3(p.getX(), p.getY() + 0.05, p.getZ());
		Vec3 at = standing.add(stretched.subtract(standing).scale(w));
		Vec3 dir = upright.scale(1 - w).add(look.scale(-w)).normalize();
		return new double[] {at.x, at.y, at.z, dir.x, dir.y, dir.z};
	}
}
