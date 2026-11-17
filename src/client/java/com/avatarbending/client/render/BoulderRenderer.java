package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.EarthBoulder;

/**
 * A rough boulder (decision 130: a lumpy, faceted rock of its own shape): turns slowly while it floats, pebbles circling
 * it, tumbles while it flies or falls. Lit by the world.
 */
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
		// decision 130: a real rough rock (round 21: a box with boxes jutting out), its own shape for each boulder
		EarthModels.rough(collector, pose, 0.5f, s.seed, false, s.lightCoords, 0xFFFFFFFF);
		if (s.stage != EarthBoulder.FLYING && s.stage != EarthBoulder.FALLING) {
			// pebbles circling it while it floats
			for (int k = 0; k < 3; k++) {
				double a = t * 0.12 + k * Math.PI * 2 / 3;
				pose.pushPose();
				pose.translate((float) Math.cos(a) * 0.75f, 0.15f * (float) Math.sin(t * 0.2f + k), (float) Math.sin(a) * 0.75f);
				EarthModels.rough(collector, pose, 0.07f, s.seed + k, false, s.lightCoords, 0xFFFFFFFF);
				pose.popPose();
			}
		}
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
