package com.avatarbending.client.look.game;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.render.DaggerLayer;

/** Draws nothing: notes where the fists and shoulders of a bending body ended up once every animation has posed it ({@link Hands}). */
public class HandsLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	private final Vector3f fist = new Vector3f(), shoulder = new Vector3f();

	public HandsLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		Integer entity = state.getData(Hands.ENTITY);
		if (entity == null) return;
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		boolean bends = pub != null && !pub.visuals().isEmpty();
		if (!bends && state.getData(PoseLayer.POSE) == null) return;
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		for (HumanoidArm arm : HumanoidArm.values()) {
			boolean right = arm == HumanoidArm.RIGHT;
			pose.pushPose();
			getParentModel().translateToHand(state, arm, pose);
			pose.last().pose().transformPosition(fist.set(right ? -1f / 16f : 1f / 16f, 10f / 16f, 0f));
			pose.last().pose().transformPosition(shoulder.set(0f, 0f, 0f));
			pose.popPose();
			Hands.note(entity, right, cam, fist, shoulder);
		}
	}
}
