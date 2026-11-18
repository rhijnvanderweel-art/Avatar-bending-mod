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
 * Crashing Wave: a breaking wave (decision 131): one sheet of water swept across the wave's width, its cross-section a
 * long back rising out of the sea to the crest, the crest curling over into a lip, and a hollow face under the lip, its
 * height falling smoothly to nothing at both ends; white water over the crest and lip, foam along the lip and churning
 * white water where the face meets the sea. Smashing against a wall it rears up and collapses; rolling out it sinks.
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
		// decision 131: a breaking wave (decision 130's curling sheet ended in flat cut sides and lay flat on the water,
		// where it flickered against the sea's own surface): its cross-section runs from the back foot, under the surface,
		// up the long back to the crest, curls forward and down into the lip, then back under the lip down the hollow face
		// to the front foot, under the surface again; its height tapers smoothly to nothing at both ends, so the sides close
		// and it rises out of the water rather than ending in a wall
		int cols = Math.max(10, Math.round(s.width * 3f));
		int rows = 30;
		float sink = 0.35f;
		float[][][] pts = new float[rows + 1][cols + 1][];
		float[][] lip = new float[cols + 1][];
		int foamFrom = (int) (rows * 0.36f), foamTo = (int) (rows * 0.72f);
		float[][][] foam = new float[foamTo - foamFrom + 1][cols + 1][];
		for (int j = 0; j <= cols; j++) {
			float x = -s.width / 2f + s.width * j / cols;
			float edge = Math.abs(x) / (s.width / 2f);
			float taper = (float) Math.pow(Math.max(0.0, Math.cos(edge * Math.PI / 2)), 0.65);
			float swell = 1f + 0.1f * (float) Math.sin(t * 0.45f + j * 0.5f);
			float h = s.height * rise * swell * rear * flatten * taper;
			// the curl peels along the wave: further over in some places than others, and less where it is low
			float curl = (0.55f + 0.3f * (float) Math.sin(t * 0.25f + j * 0.45f)) * (1f - fade) * (0.4f + 0.6f * taper);
			float back = depth * (0.5f + 0.7f * taper);
			float r = 0.36f * h;
			double phiMax = Math.PI * (0.45 + 0.5 * curl);
			float lipZ = r * (float) Math.sin(phiMax), lipY = h - r + r * (float) Math.cos(phiMax);
			float frontZ = r * 0.55f;
			for (int i = 0; i <= rows; i++) {
				float u = i / (float) rows;
				float y, z;
				if (u <= 0.45f) {
					// the back: a long convex slope from under the surface up to the crest
					float v = u / 0.45f;
					z = -back + back * v;
					y = -sink + (h + sink) * (float) Math.sin(v * Math.PI / 2);
				} else if (u <= 0.72f) {
					// over the crest and down into the lip, round a circle that curls further the more it breaks
					float v = (u - 0.45f) / 0.27f;
					double phi = v * phiMax;
					z = r * (float) Math.sin(phi);
					y = h - r + r * (float) Math.cos(phi);
				} else {
					// under the lip and down the hollow face to the front foot, bowed back into the wave
					float v = (u - 0.72f) / 0.28f;
					z = lipZ + (frontZ - lipZ) * v - 0.35f * r * (float) Math.sin(v * Math.PI);
					y = lipY + (-sink - lipY) * v;
				}
				pts[i][j] = new float[]{x, y, z};
				if (i >= foamFrom && i <= foamTo) {
					// the foam a hair outside the water, over the crest and the lip
					float nx = 0f, ny = y - (h - r), nz = z;
					float nl = (float) Math.sqrt(ny * ny + nz * nz);
					float push = nl > 1e-4f ? 0.04f / nl : 0f;
					foam[i - foamFrom][j] = new float[]{x + nx, y + ny * push, z + nz * push};
				}
			}
			lip[j] = new float[]{x, lipY, lipZ};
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
		// white water over the crest and the lip, running faster than the water under it
		collector.order(2).submitCustomGeometry(pose,
				net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(com.avatarbending.client.render.organic.Organic.FOAM),
				(pp, b) -> com.avatarbending.client.render.organic.Organic.sheet(pp, b, foam, s.width / 3f, 1.2f, -flow * 2.5f,
						(int) (a * 0.6f) << 24 | 0xFFFFFF, 0.4f, eye, com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords)));
		// churning white water where the face meets the sea, along the middle of the wave
		int heads = Math.max(2, Math.round(s.width / 1.6f));
		for (int k = 0; k < heads; k++) {
			float x = -s.width / 2f + s.width * (k + 0.5f) / heads;
			float edge = Math.abs(x) / (s.width / 2f);
			float hh = s.height * rise * rear * flatten * (float) Math.cos(edge * Math.PI / 2);
			if (hh < 0.3f) continue;
			com.avatarbending.client.render.organic.WaterShapes.foamBall(collector, pose, new net.minecraft.world.phys.Vec3(x, 0.05, hh * 0.3f),
					0.25f + 0.18f * hh, t + k * 7, k * 13 + 5, (int) (a * 0.75f), com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords));
		}
		net.minecraft.world.phys.Vec3[] crest = new net.minecraft.world.phys.Vec3[cols + 1];
		float[] froth = new float[cols + 1];
		for (int j = 0; j <= cols; j++) {
			crest[j] = new net.minecraft.world.phys.Vec3(lip[j][0], lip[j][1], lip[j][2]);
			float edge = Math.abs(lip[j][0]) / (s.width / 2f);
			froth[j] = 0.22f * (s.big ? 1.3f : 1f) * (0.8f + 0.2f * (float) Math.sin(t * 0.7f + j)) * (float) Math.cos(edge * Math.PI / 2) + 0.01f;
		}
		com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, crest, froth, t * 2f, Math.min(255, a + 20), com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords),
				true, eye, 0.6f);
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
