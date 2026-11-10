package com.avatarbending.client.render;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.entity.DustCloud;

/**
 * The dust cloud seen from outside (and as haze from inside): big, slowly churning blobs of dust filling the
 * cylinder. When the bender pulls it apart, the blobs fly outwards and thin out.
 */
public class DustCloudRenderer extends EntityRenderer<DustCloud, DustCloudRenderer.State> {
	private static final int BLOBS = 9;
	private static final Identifier STOMP_PUFFS = AvatarBending.id("textures/entity/air/stomp_dust.png");
	/** Stomp dust: crack points it jets from, puffs climbing each jet and how fast, most puffs in the body. */
	private static final int MAX_JETS = 56, JET_PUFFS = 6, MAX_FILL = 110;
	private static final float JET_SPEED = 0.07f;

	public static class State extends EntityRenderState {
		float radius;
		float height;
		float density;
		int dispersing;
		boolean stomp;
		/** Stomp dust: ticks since it burst out of the cracks, the crack points it jets from and the camera (all relative). */
		float spray;
		float[] jets = new float[0];
		double camX, camY, camZ;
	}

	public DustCloudRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(DustCloud entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.radius = entity.size();
		state.height = entity.height();
		state.density = entity.density();
		state.dispersing = entity.dispersing();
		state.stomp = entity.stomp();
		if (state.stomp) {
			state.spray = entity.sprayAge(partialTick);
			state.jets = jets(entity);
			Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
			state.camX = cam.x - Mth.lerp(partialTick, entity.xo, entity.getX());
			state.camY = cam.y - Mth.lerp(partialTick, entity.yo, entity.getY());
			state.camZ = cam.z - Mth.lerp(partialTick, entity.zo, entity.getZ());
		}
	}

	/** Up to {@link #MAX_JETS} points spread along the cloud's cracks, relative to the cloud. */
	private static float[] jets(DustCloud c) {
		List<Vec3> pts = GroundCracks.points(c.position(), 2);
		int n = Math.min(MAX_JETS, pts.size());
		float[] out = new float[n * 3];
		for (int i = 0; i < n; i++) {
			Vec3 p = pts.get((int) ((long) i * pts.size() / n));
			out[i * 3] = (float) (p.x - c.getX());
			out[i * 3 + 1] = (float) (p.y - c.getY());
			out[i * 3 + 2] = (float) (p.z - c.getZ());
		}
		return out;
	}

	@Override
	protected boolean affectedByCulling(DustCloud entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (s.stomp) {
			stomp(s, pose, collector);
			super.submit(s, pose, collector, camera);
			return;
		}
		float t = s.ageInTicks;
		float spread = s.dispersing < 0 ? 0f : s.dispersing / (float) DustCloud.DISPERSE_TICKS;
		int alpha = (int) (150 * s.density);
		if (alpha <= 2) return;
		for (int i = 0; i < BLOBS; i++) {
			double a = i * 2.39996 + t * 0.004 * (i % 2 == 0 ? 1 : -1); // golden-angle spread, slow churn
			float ring = (float) Math.sqrt((i + 0.5) / BLOBS);
			float r = s.radius * ring * (0.7f + spread * 1.4f);
			float y = s.height * (0.25f + 0.5f * ((i * 0.37f) % 1f)) + spread * 2f;
			float size = s.radius * (0.85f - ring * 0.25f) * 1.6f * (1f + spread * 0.5f);
			pose.pushPose();
			pose.translate((float) Math.cos(a) * r, y, (float) Math.sin(a) * r);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(i * 40f + t * 0.6f));
			pose.scale(size, size * 0.7f, size);
			EarthModels.dust(collector, WindModels.ball(), s, pose, s.lightCoords, alpha << 24 | 0xFFFFFF);
			pose.popPose();
		}
		super.submit(s, pose, collector, camera);
	}

	/**
	 * Stomp Burst's dust (decisions 121, 122): nothing until it bursts out of the cracks; then jets of dust shoot up out
	 * of every crack, narrow and fast where they leave the ground and billowing wider as they climb and slow, while the
	 * cloud's body thickens behind them into a white mass you can barely see through. All of it is soft camera-facing
	 * puffs ({@code textures/entity/air/stomp_dust.png}), lit by the world. Settling, it spreads out and thins.
	 */
	private void stomp(State s, PoseStack pose, SubmitNodeCollector collector) {
		if (s.spray <= 0f || s.density <= 0.01f) return;
		float t = s.ageInTicks;
		float settle = s.dispersing < 0 ? 0f : s.dispersing / (float) DustCloud.DISPERSE_TICKS;
		float dens = s.density;
		Vec3 cam = new Vec3(s.camX, s.camY, s.camZ);
		int light = s.lightCoords;
		// the first burst races up out of the cracks
		float front = Math.min(1f, s.spray / 5f);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(STOMP_PUFFS), (p, buffer) -> {
			int nj = s.jets.length / 3;
			for (int j = 0; j < nj; j++) {
				float jx = s.jets[j * 3], jy = s.jets[j * 3 + 1], jz = s.jets[j * 3 + 2];
				float hash = (j * 0.618034f) % 1f;
				float jetH = s.height * (0.8f + 0.5f * ((j * 0.379f) % 1f));
				float dl = Mth.sqrt(jx * jx + jz * jz);
				float ox = dl > 0.01f ? jx / dl : 0f, oz = dl > 0.01f ? jz / dl : 0f;
				for (int k = 0; k < JET_PUFFS; k++) {
					float ph = (t * JET_SPEED + k / (float) JET_PUFFS + hash) % 1f;
					float rise = 1f - (1f - ph) * (1f - ph); // fast out of the crack, slowing as it climbs
					float y = rise * jetH;
					if (y > front * jetH + 0.3f) continue;
					float size = 0.28f + ph * 1.5f + settle * 1.5f;
					float out = ph * 0.8f + settle * 2.5f;
					float fadeIn = Math.min(1f, ph / 0.06f), fadeOut = ph > 0.82f ? (1f - ph) / 0.18f : 1f;
					int alpha = (int) (255 * dens * fadeIn * fadeOut);
					if (alpha <= 3) continue;
					Vec3 c = new Vec3(jx + ox * out, jy + y + size * 0.3f, jz + oz * out);
					puff(p, buffer, c, cam, size, j * 1.7f + k * 2.3f + t * 0.02f * (k % 2 == 0 ? 1 : -1), (j + k) & 3, alpha, light);
				}
			}
			// the body: billows climbing slowly through the whole column, thickening as the jets fill it
			float body = Math.min(1f, s.spray / 14f);
			int fill = Mth.clamp((int) (s.radius * s.radius * 0.7f), 24, MAX_FILL);
			for (int i = 0; i < fill; i++) {
				double a = i * 2.39996;
				float ring = Mth.sqrt((i + 0.5f) / fill);
				float r = s.radius * ring * (0.95f + settle * 0.8f);
				float ph = (t * 0.02f + i * 0.137f) % 1f;
				float y = (0.15f + ph * 0.95f) * s.height * body + settle * 2f;
				float size = (1.7f + ph * 1.4f) * (0.8f + 0.4f * ((i * 0.61f) % 1f)) * (1f + settle * 0.6f);
				float fadeOut = ph > 0.85f ? (1f - ph) / 0.15f : 1f;
				int alpha = (int) (235 * dens * body * Math.min(1f, ph / 0.1f) * fadeOut);
				if (alpha <= 3) continue;
				Vec3 c = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
				puff(p, buffer, c, cam, size, i * 0.9f + t * 0.008f, i & 3, alpha, light);
			}
		});
	}

	/**
	 * One puff of dust facing the camera at {@code c} (relative to the cloud), {@code size} blocks across, turned by
	 * {@code spin} about the view, showing puff {@code cell} of the 2x2 texture.
	 */
	private static void puff(PoseStack.Pose p, VertexConsumer buffer, Vec3 c, Vec3 cam, float size, float spin, int cell, int alpha, int light) {
		Vec3 view = c.subtract(cam);
		if (view.lengthSqr() < 1e-4) return;
		view = view.normalize();
		// screen right and up, so the corners below run anticlockwise as the camera sees them
		Vec3 right = view.cross(new Vec3(0, 1, 0));
		if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
		right = right.normalize();
		Vec3 up = right.cross(view).normalize();
		float cs = Mth.cos(spin), sn = Mth.sin(spin);
		float h = size * 0.5f;
		Vec3 r = right.scale(cs * h).add(up.scale(sn * h));
		Vec3 u = up.scale(cs * h).subtract(right.scale(sn * h));
		float u0 = (cell & 1) * 0.5f, v0 = (cell >> 1) * 0.5f;
		Vec3[] v = {c.subtract(r).subtract(u), c.add(r).subtract(u), c.add(r).add(u), c.subtract(r).add(u)};
		float[][] uv = {{u0, v0 + 0.5f}, {u0 + 0.5f, v0 + 0.5f}, {u0 + 0.5f, v0}, {u0, v0}};
		int color = alpha << 24 | 0xFFFFFF;
		float nx = (float) -view.x, ny = (float) -view.y, nz = (float) -view.z;
		for (int k = 0; k < 4; k++) {
			buffer.addVertex(p, (float) v[k].x, (float) v[k].y, (float) v[k].z).setColor(color).setUv(uv[k][0], uv[k][1])
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
		}
	}
}
