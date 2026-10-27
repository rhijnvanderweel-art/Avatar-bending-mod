package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.entity.TsunamiEntity;

/**
 * Ocean's Wrath's tsunami (decisions 109, 113), modelled in Blender ({@code tools/blender/build_tsunami.py},
 * {@code models/mesh/tsunami.abm}): a breaking wall of water, scaled to the wave's width and current height, that
 * swells, steepens, pitches its crest forward, curls into an open barrel and plunges over its life (nine frames,
 * blended). The middle runs ahead of the lower ends, the crest and lip carry foam, foam streaks run down the face and
 * whitewater rolls along its foot; the water texture scrolls up the face so the water visibly climbs into the curl.
 * Spray and drops come from the particles (water.tsunami_spray). If the model cannot be read, the older drawn sheet
 * (a curling profile swept across the width) stands in.
 */
public class TsunamiRenderer extends EntityRenderer<TsunamiEntity, TsunamiRenderer.State> {
	/** The cross-section, in units of the wave's height: (forward, up), from the back foot over the crest to the front foot. */
	private static final float[][] PROFILE = {
			{-1.10f, 0.00f}, {-0.80f, 0.12f}, {-0.55f, 0.30f}, {-0.35f, 0.52f}, {-0.18f, 0.74f}, {-0.05f, 0.90f},
			{0.08f, 0.99f}, {0.20f, 1.00f}, {0.31f, 0.94f}, {0.37f, 0.83f}, {0.36f, 0.72f}, {0.30f, 0.66f},
			{0.22f, 0.66f}, {0.15f, 0.58f}, {0.11f, 0.44f}, {0.11f, 0.30f}, {0.15f, 0.16f}, {0.24f, 0.05f}, {0.34f, 0.00f}};
	private static final int ACROSS = 36;
	private static final int SUB = 2;

	private static final Identifier MODEL = AvatarBending.id("models/mesh/tsunami.abm");

	public static class State extends EntityRenderState {
		float height;
		float width;
		float yaw;
		float phase;
	}

	public TsunamiRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TsunamiEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.height = entity.size();
		state.width = entity.width();
		state.yaw = entity.getYRot();
		// the shape curls over through most of its life and plunges at the end
		state.phase = Math.min(1f, (entity.tickCount + partialTick) / (Math.max(20, entity.lifeTicks()) * 0.85f));
	}

	@Override
	protected boolean affectedByCulling(TsunamiEntity entity) {
		return false;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.height < 1f) return;
		float h = state.height;
		float w = state.width;
		float t = state.ageInTicks;
		int light = state.lightCoords;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		MeshAsset mesh = MeshAsset.get(MODEL);
		if (mesh != null) {
			pose.scale(w, h, h);
			float frame = state.phase * (mesh.frames - 1);
			collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WaterModels.WATER),
					(p, buffer) -> mesh.submit(p, buffer, frame, 0f, -t * 0.045f, 0xFFFFFF, 1f, light));
			pose.popPose();
			super.submit(state, pose, collector, camera);
			return;
		}
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(WaterModels.WATER), (p, buffer) -> {
			int rows = (PROFILE.length - 1) * SUB;
			for (int r = 0; r < rows; r++) {
				for (int c = 0; c < ACROSS; c++) {
					vertex(p, buffer, h, w, t, r, c, light);
					vertex(p, buffer, h, w, t, r + 1, c, light);
					vertex(p, buffer, h, w, t, r + 1, c + 1, light);
					vertex(p, buffer, h, w, t, r, c + 1, light);
				}
			}
		});
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	/** One point of the sheet: row {@code r} along the profile (subdivided), column {@code c} across the width. */
	private static void vertex(PoseStack.Pose p, VertexConsumer buffer, float h, float w, float t, int r, int c, int light) {
		float along = r / (float) SUB;
		int i = Math.min(PROFILE.length - 2, (int) along);
		float f = along - i;
		float z = lerp(PROFILE[i][0], PROFILE[i + 1][0], f);
		float y = lerp(PROFILE[i][1], PROFILE[i + 1][1], f);
		float across = c / (float) ACROSS - 0.5f;
		float x = across * w;
		// travelling swells along the width, stronger near the crest; the ends of the wave sag lower
		float swell = (float) (Math.sin(x * 0.11f + t * 0.12f) * 0.04f + Math.sin(x * 0.27f - t * 0.2f) * 0.02f);
		float ends = 1f - 0.35f * (float) Math.pow(Math.abs(across) * 2f, 4);
		float yy = (y * ends + swell * y) * h;
		float zz = (z + swell * 0.6f) * h * 0.55f;
		// colour: dark at the foot, clear blue on the face, white foam on the crest and lip
		float crest = Math.max(0f, 1f - Math.abs(along / (PROFILE.length - 1) - 0.42f) * 6f);
		int rr = (int) lerp(30, 120, y) , gg = (int) lerp(80, 200, y), bb = (int) lerp(150, 240, y);
		rr = (int) lerp(rr, 245, crest);
		gg = (int) lerp(gg, 250, crest);
		bb = (int) lerp(bb, 255, crest);
		int a = (int) lerp(215, 245, crest);
		int color = a << 24 | rr << 16 | gg << 8 | bb;
		float u = x / 6f;
		float v = along * 1.4f - t * 0.06f;
		buffer.addVertex(p, x, yy, zz).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
				.setNormal(p, 0f, 1f, 0f);
	}

	private static float lerp(float a, float b, float f) {
		return a + (b - a) * f;
	}
}
