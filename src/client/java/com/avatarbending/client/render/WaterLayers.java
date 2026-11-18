package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;

import com.avatarbending.bender.PublicBenderState;

/**
 * Water on the body, for every viewer: the Water Whip wound around the forearm while it is out (both arms at full moon,
 * with one tentacle out of each hand).
 * Works for any humanoid model.
 */
public class WaterLayers<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	public WaterLayers(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int rawLight, S state, float yRot, float xRot) {
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(rawLight);
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub == null) return;
		int whip = pub.visual("water.water_whip");
		if (whip == 0) return;
		for (HumanoidArm arm : HumanoidArm.values()) {
			if (arm == HumanoidArm.LEFT && whip < 2) continue;
			pose.pushPose();
			getParentModel().translateToHand(state, arm, pose);
			pose.translate((arm == HumanoidArm.LEFT ? 1f : -1f) / 16f, 5f / 16f, 0f);
			sleeve(pose, collector, state.ageInTicks, light);
			if (whip == 3) tentacles(pose, collector, state.ageInTicks, light, arm == HumanoidArm.RIGHT, 9);
			pose.popPose();
		}
	}

	/**
	 * Full moon (decisions 115, 129): one water tentacle growing out of each hand, curling and swaying like an
	 * octopus's, {@code links} pieces long (round 21: the owner asked for one on each arm, not two). Drawn in the arm's own
	 * frame, so it follows every move of the combo.
	 */
	private static void tentacles(PoseStack pose, SubmitNodeCollector collector, float age, int light, boolean right, int links) {
		// decision 130: one smooth tentacle (round 21: a chain of box links), its path traced with the same bends the chain
		// had: out of the hand, down the arm, leaning a little outwards, each piece bending with a wave
		PoseStack chain = new PoseStack();
		WindModels.rotate(chain, Axis.XP.rotationDegrees(-90f));
		WindModels.rotate(chain, Axis.YP.rotationDegrees((right ? -1 : 1) * 14f));
		net.minecraft.world.phys.Vec3[] pts = new net.minecraft.world.phys.Vec3[links + 1];
		float[] radii = new float[links + 1];
		for (int i = 0; i <= links; i++) {
			org.joml.Vector3f at = chain.last().pose().transformPosition(new org.joml.Vector3f());
			pts[i] = new net.minecraft.world.phys.Vec3(at.x(), at.y(), at.z());
			radii[i] = (0.15f - 0.012f * i) * (i == links ? 0.6f : 1f);
			chain.translate(0f, 0f, 0.38f * 0.92f);
			float wave = (float) Math.sin(age * 0.18f + i * 0.7f + (right ? 0f : 2.1f));
			WindModels.rotate(chain, Axis.XP.rotationDegrees(7f + wave * 9f));
			WindModels.rotate(chain, Axis.YP.rotationDegrees(wave * 7f * (right ? 1 : -1)));
		}
		com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, pts, radii, age * 3f, 0xE0, light, true,
				net.minecraft.world.phys.Vec3.ZERO, 0f);
		com.avatarbending.client.render.organic.WaterShapes.blob(collector, pose, pts[links], 0.11f, 0.3f, age, right ? 1 : 2, 0xE0, light, false);
	}

	/**
	 * First person (full moon): a shorter tentacle on the visible arm; decision 131: when that arm strikes, this tentacle
	 * itself stretches out from the hand to the crosshair, as far as the target, and draws back (the strike used to be
	 * drawn from the body, so in first person it seemed to come out of the arm, not the whip).
	 */
	public static void firstPersonTentacles(PoseStack pose, SubmitNodeCollector collector, ModelPart arm, boolean right, float age, int rawLight) {
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(rawLight);
		pose.pushPose();
		arm.translateAndRotate(pose);
		pose.translate((right ? -1f : 1f) / 16f, 10f / 16f, 0f);
		float[] strike = WaterVisualsRenderer.firstPersonStrike(right);
		if (strike == null) {
			tentacles(pose, collector, age, light, right, 5);
		} else {
			strike(pose, collector, age, light, right, strike[0], strike[1]);
		}
		pose.popPose();
	}

	/**
	 * The first-person strike (decision 131): from the hand (the pose's origin) to the point on the line of sight
	 * {@code reach} blocks ahead (the view's axis, brought into the arm's own frame), {@code out} of the way there, bowed
	 * up a little and waving as it goes, thick at the hand, a heavy drop at its tip.
	 */
	private static void strike(PoseStack pose, SubmitNodeCollector collector, float age, int light, boolean right, float out, float reach) {
		org.joml.Matrix4f inv = new org.joml.Matrix4f(pose.last().pose()).invert();
		org.joml.Vector3f aim = inv.transformPosition(new org.joml.Vector3f(0f, 0f, -reach));
		org.joml.Vector3f up = inv.transformDirection(new org.joml.Vector3f(0f, 1f, 0f));
		org.joml.Vector3f side = inv.transformDirection(new org.joml.Vector3f(1f, 0f, 0f));
		if (up.lengthSquared() > 1e-8f) up.normalize();
		if (side.lengthSquared() > 1e-8f) side.normalize();
		int n = 18;
		net.minecraft.world.phys.Vec3[] pts = new net.minecraft.world.phys.Vec3[n + 1];
		float[] radii = new float[n + 1];
		double len = Math.sqrt(aim.x() * aim.x() + aim.y() * aim.y() + aim.z() * aim.z()) * out;
		for (int i = 0; i <= n; i++) {
			float u = i / (float) n;
			double bow = Math.sin(u * Math.PI) * Math.min(0.9, len * 0.12);
			double wave = Math.sin(u * Math.PI * 2 - age * 0.9) * 0.18 * (1 - u) * (right ? 1 : -1);
			pts[i] = new net.minecraft.world.phys.Vec3(aim.x() * out * u + up.x() * bow + side.x() * wave,
					aim.y() * out * u + up.y() * bow + side.y() * wave, aim.z() * out * u + up.z() * bow + side.z() * wave);
			radii[i] = 0.13f * (1f - 0.6f * u) + 0.02f;
		}
		com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, pts, radii, age * 4f, 0xE0, light, true,
				net.minecraft.world.phys.Vec3.ZERO, 0f);
		com.avatarbending.client.render.organic.WaterShapes.blob(collector, pose, pts[n], 0.12f, 0.3f, age, right ? 1 : 2, 0xE0, light, false);
	}

	/** First person: the water on the visible arm. */
	public static void firstPersonSleeve(PoseStack pose, SubmitNodeCollector collector, ModelPart arm, boolean right, float age, int rawLight) {
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(rawLight);
		pose.pushPose();
		arm.translateAndRotate(pose);
		pose.translate((right ? -1f : 1f) / 16f, 5f / 16f, 0f);
		sleeve(pose, collector, age, light);
		pose.popPose();
	}

	private static void sleeve(PoseStack pose, SubmitNodeCollector collector, float age, int light) {
		// decision 130: water wound round the forearm in a smooth spiral, running round it (round 21: box rings)
		int n = 30;
		net.minecraft.world.phys.Vec3[] pts = new net.minecraft.world.phys.Vec3[n + 1];
		float[] radii = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			float u = i / (float) n;
			double a = u * Math.PI * 5 + age * 0.21;
			double r = 0.2 + 0.03 * Math.sin(age * 0.3 + u * 9);
			pts[i] = new net.minecraft.world.phys.Vec3(Math.cos(a) * r, -0.28 + u * 0.5, Math.sin(a) * r);
			radii[i] = 0.055f * (float) Math.sin(u * Math.PI) + 0.015f;
		}
		com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, pts, radii, age * 3f, 0xD8, light, true,
				net.minecraft.world.phys.Vec3.ZERO, 0f);
	}
}
