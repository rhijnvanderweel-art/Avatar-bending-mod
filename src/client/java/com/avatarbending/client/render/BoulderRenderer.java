package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.EarthBoulder;

/** A lumpy boulder: turns slowly while it floats, tumbles while it flies or falls. Lit by the world. */
public class BoulderRenderer extends EntityRenderer<EarthBoulder, BoulderRenderer.State> {
	public static class State extends EntityRenderState {
		float size;
		int stage;
		int seed;
	}

	public BoulderRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(EarthBoulder entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = entity.size();
		state.stage = entity.state();
		state.seed = entity.getId();
	}

	@Override
	protected boolean affectedByCulling(EarthBoulder entity) {
		return entity.size() < 2.5f; // the Sky Crash boulder is much bigger than the entity box
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		boolean tumbling = s.stage == EarthBoulder.FLYING || s.stage == EarthBoulder.FALLING;
		pose.pushPose();
		pose.translate(0f, s.size * 0.5f, 0f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(s.seed * 37f + t * (tumbling ? 9f : 1.2f)));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(s.seed * 11f + (tumbling ? t * 14f : 0f)));
		pose.scale(s.size, s.size, s.size);
		EarthModels.rock(collector, EarthModels.boulder(), s, pose, s.lightCoords);
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
