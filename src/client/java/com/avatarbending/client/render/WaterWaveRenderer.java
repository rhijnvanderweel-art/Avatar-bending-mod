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
		/** The camera relative to the wave's foot, in the wave's own turned frame (decision 130). */
		net.minecraft.world.phys.Vec3 eye = net.minecraft.world.phys.Vec3.ZERO;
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
		net.minecraft.world.phys.Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
		net.minecraft.world.phys.Vec3 rel = cam.subtract(net.minecraft.util.Mth.lerp(partialTick, entity.xo, entity.getX()),
				net.minecraft.util.Mth.lerp(partialTick, entity.yo, entity.getY()), net.minecraft.util.Mth.lerp(partialTick, entity.zo, entity.getZ()));
		// into the frame the wave is drawn in (turned by its yaw round y)
		double a = Math.toRadians(state.yaw);
		state.eye = new net.minecraft.world.phys.Vec3(rel.x * Math.cos(a) + rel.z * Math.sin(a), rel.y, -rel.x * Math.sin(a) + rel.z * Math.cos(a));
	}

	@Override
	protected boolean affectedByCulling(WaterWave entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		float rise = Math.min(1f, t / 6f);
		float crash = s.stage == WaterWave.CRASHING ? Math.min(1f, s.stageAge / (float) WaterWave.CRASH_TICKS) : 0f;
		float fade = s.stage == WaterWave.FADING ? Math.min(1f, s.stageAge / (float) WaterWave.FADE_TICKS) : 0f;
		// crashing: the wave rears up for a moment, then falls apart; fading: it flattens out
		float rear = crash < 0.35f ? 1f + crash * 0.8f : Math.max(0.05f, (1f - crash) * 1.6f);
		float flatten = 1f - fade * 0.95f;
		int alpha = (int) (225 * (1f - Math.max(fade, crash > 0.6f ? (crash - 0.6f) / 0.4f : 0f)));
		if (alpha <= 4) return;
		float depth = (s.big ? 1.25f : 1f) * (0.85f + 0.3f * rise);
		// decision 130: one smooth sheet of water curling over at its crest (round 21: block-wide box slices), its
		// profile from the low back up over the crest and down into the lip, rippling along its width, foam along the lip
		int cols = Math.max(6, Math.round(s.width * 3f));
		int rows = 14;
		float[][][] pts = new float[rows + 1][cols + 1][];
		float[][] lip = new float[cols + 1][];
		for (int j = 0; j <= cols; j++) {
			float x = -s.width / 2f + s.width * j / cols;
			float edge = Math.abs(x) / (s.width / 2f);
			float swell = 1f + 0.12f * (float) Math.sin(t * 0.45f + j * 0.6f);
			float h = s.height * rise * swell * rear * flatten * (1f - 0.45f * edge * edge);
			float curl = (0.55f + 0.25f * (float) Math.sin(t * 0.3f + j * 0.8f)) * (1f - fade);
			for (int i = 0; i <= rows; i++) {
				float u = i / (float) rows;
				// the profile: up the long back to the crest, then a curl forward and down (an arc from the crest)
				float y, z;
				if (u <= 0.55f) {
					float v = u / 0.55f;
					z = depth * (-0.9f + 1.15f * v);
					y = h * (float) Math.sin(v * Math.PI / 2);
				} else {
					float v = (u - 0.55f) / 0.45f;
					double phi = v * Math.PI * (0.5 + 0.6 * curl);
					float rc = 0.45f * h;
					z = depth * 0.25f + rc * (float) Math.sin(phi);
					y = h - rc * (1f - (float) Math.cos(phi));
				}
				pts[i][j] = new float[]{x, Math.max(0f, y), z};
			}
			lip[j] = pts[rows][j];
		}
		float flow = t * 0.04f;
		net.minecraft.world.phys.Vec3 eye = s.eye;
		int a = alpha;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-s.yaw));
		collector.order(1).submitCustomGeometry(pose,
				net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(com.avatarbending.client.render.organic.Organic.FLOW),
				(pp, b) -> com.avatarbending.client.render.organic.Organic.sheet(pp, b, pts, s.width / 2f, 1f, -flow, a << 24 | 0xFFFFFF, 0.9f,
						eye, com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords)));
		collector.order(2).submitCustomGeometry(pose,
				net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(com.avatarbending.client.render.organic.Organic.FOAM),
				(pp, b) -> com.avatarbending.client.render.organic.Organic.sheet(pp, b, pts, s.width / 3f, 1.5f, -flow * 2f,
						(int) (a * 0.35f) << 24 | 0xFFFFFF, 0.4f, eye, com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords)));
		net.minecraft.world.phys.Vec3[] crest = new net.minecraft.world.phys.Vec3[cols + 1];
		float[] froth = new float[cols + 1];
		for (int j = 0; j <= cols; j++) {
			crest[j] = new net.minecraft.world.phys.Vec3(lip[j][0], lip[j][1], lip[j][2]);
			froth[j] = 0.22f * (s.big ? 1.3f : 1f) * (0.8f + 0.2f * (float) Math.sin(t * 0.7f + j));
		}
		com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, crest, froth, t * 2f, Math.min(255, a + 20), com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords),
				true, eye, 0.6f);
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
