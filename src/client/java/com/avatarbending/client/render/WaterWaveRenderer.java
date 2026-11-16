package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.WaterWave;

/**
 * Crashing Wave: block-wide slices of a curling wave side by side across its width, each rising and falling a little
 * out of step so the crest ripples, with white foam on the crest and the curl. Smashing against a wall it rears up and
 * collapses; rolling out it sinks into a flat sheet of water.
 */
public class WaterWaveRenderer extends EntityRenderer<WaterWave, WaterWaveRenderer.State> {
	public static class State extends EntityRenderState {
		float width;
		float height;
		float yaw;
		int stage;
		int stageAge;
		boolean big;
	}

	public WaterWaveRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(WaterWave entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.width = entity.size();
		state.height = entity.height();
		state.yaw = net.minecraft.util.Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		state.stage = entity.state();
		state.stageAge = entity.stateAge();
		state.big = entity.big();
	}

	@Override
	protected boolean affectedByCulling(WaterWave entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		float rise = Math.min(1f, t / 6f);
		float hScale = s.height / 1.75f * rise;
		float crash = s.stage == WaterWave.CRASHING ? Math.min(1f, s.stageAge / (float) WaterWave.CRASH_TICKS) : 0f;
		float fade = s.stage == WaterWave.FADING ? Math.min(1f, s.stageAge / (float) WaterWave.FADE_TICKS) : 0f;
		// crashing: the wave rears up for a moment, then falls apart; fading: it flattens out
		float rear = crash < 0.35f ? 1f + crash * 0.8f : Math.max(0.05f, (1f - crash) * 1.6f);
		float flatten = 1f - fade * 0.95f;
		int alpha = (int) (225 * (1f - Math.max(fade, crash > 0.6f ? (crash - 0.6f) / 0.4f : 0f)));
		if (alpha <= 4) return;
		int slices = Math.max(1, Math.round(s.width));
		float sliceW = s.width / slices;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-s.yaw));
		for (int i = 0; i < slices; i++) {
			float off = (i + 0.5f) * sliceW - s.width / 2f;
			float edge = Math.abs(off) / (s.width / 2f); // lower towards the ends of the wave
			float swell = 1f + 0.12f * (float) Math.sin(t * 0.45f + i * 0.9f);
			float sh = hScale * swell * rear * flatten * (1f - 0.45f * edge * edge);
			pose.pushPose();
			pose.translate(off, 0f, 0.15f * (float) Math.sin(t * 0.3f + i * 1.3f));
			pose.scale(sliceW * 1.02f, sh, (s.big ? 1.25f : 1f) * (0.85f + 0.3f * rise));
			WaterModels.water(collector, WaterModels.waveBody(), s, pose, s.lightCoords, alpha << 24 | 0xFFFFFF);
			WaterModels.water(collector, WaterModels.waveFoam(), s, pose, s.lightCoords, Math.min(255, alpha + 20) << 24 | 0xF2FAFF);
			pose.popPose();
		}
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
