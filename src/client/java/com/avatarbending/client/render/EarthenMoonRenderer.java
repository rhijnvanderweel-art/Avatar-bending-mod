package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.RandomSource;

import com.avatarbending.entity.EarthenMoonEntity;

/**
 * Earthen Moon (decision 109): a sphere packed from hundreds of chunks of earth and rock in the colour of the ground
 * they were torn from, slowly turning, with loose chunks orbiting its surface while it is still being built.
 */
public class EarthenMoonRenderer extends EntityRenderer<EarthenMoonEntity, EarthenMoonRenderer.State> {
	private static final int CHUNKS = 260;

	public static class State extends EntityRenderState {
		float radius;
		int color;
	}

	public EarthenMoonRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(EarthenMoonEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.radius = entity.size();
		state.color = entity.color();
	}

	@Override
	protected boolean affectedByCulling(EarthenMoonEntity entity) {
		return false;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float r = state.radius;
		float t = state.ageInTicks;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(t * 0.6f % 360f));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(t * 0.25f % 360f));
		// the core
		pose.pushPose();
		pose.scale(r * 1.75f, r * 1.75f, r * 1.75f);
		EarthModels.rock(collector, EarthModels.boulder(), state, pose, state.lightCoords, 0xFF000000 | tint(state.color, 0.8f));
		pose.popPose();
		// chunks on a Fibonacci sphere: the rough surface
		RandomSource rnd = RandomSource.create(7);
		double golden = Math.PI * (3 - Math.sqrt(5));
		int n = Math.max(12, (int) (CHUNKS * Math.min(1f, r / 10f)));
		for (int i = 0; i < n; i++) {
			double y = 1 - (i + 0.5) * 2.0 / n;
			double rr = Math.sqrt(1 - y * y);
			double a = golden * i;
			float jitter = rnd.nextFloat();
			float d = r * (0.92f + jitter * 0.12f);
			pose.pushPose();
			pose.translate((float) (Math.cos(a) * rr) * d, (float) y * d, (float) (Math.sin(a) * rr) * d);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(jitter * 360f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(jitter * 170f));
			float s = Math.max(0.6f, r * 0.22f) * (0.7f + jitter * 0.6f);
			pose.scale(s, s, s);
			EarthModels.rock(collector, EarthModels.chunk(), state, pose, state.lightCoords, 0xFF000000 | tint(state.color, 0.75f + 0.5f * jitter));
			pose.popPose();
		}
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	private static int tint(int rgb, float k) {
		int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * k + 40));
		int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * k + 32));
		int b = Math.min(255, (int) ((rgb & 0xFF) * k + 24));
		return r << 16 | g << 8 | b;
	}
}
