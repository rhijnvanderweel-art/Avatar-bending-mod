package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.entity.TwisterEntity;

/**
 * The tornado (decision 128; it was a stack of box rings): a funnel of ribbons of wind spiralling up round its axis,
 * narrow at the ground and flaring wide at the top, each one streaming upwards as the band texture scrolls; the
 * funnel sways as a whole. Inside it a column of dust, and at its foot a whirl of dust and a ring where it scours the
 * ground. AirClientFx adds the dust thrown out at the base, wisps climbing it and the debris it carries.
 */
public class TwisterRenderer extends EntityRenderer<TwisterEntity, TwisterRenderer.State> {
	private static final int STRANDS = 8;
	private static final int STEPS = 16;
	private static final int DUST = 0x9A8C78;

	public static class State extends EntityRenderState {
		float height;
		/** The camera seen from the entity. */
		float ex, ey, ez;
		int id;
	}

	public TwisterRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TwisterEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.height = entity.size();
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		Vec3 at = entity.getPosition(partialTick);
		state.ex = (float) (cam.x - at.x);
		state.ey = (float) (cam.y - at.y);
		state.ez = (float) (cam.z - at.z);
		state.id = entity.getId();
	}

	@Override
	protected boolean affectedByCulling(TwisterEntity entity) {
		return false; // the funnel is much taller and wider than the entity's box
	}

	/** How wide the funnel is at {@code f} of its height. */
	private static float radius(float f) {
		return 0.32f + 2.5f * (float) Math.pow(f, 1.45);
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		float h = s.height;
		Vfx.Quads wind = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		for (int k = 0; k < STRANDS; k++) {
			Vec3[] pts = new Vec3[STEPS + 1];
			float[] widths = new float[STEPS + 1];
			int[] colors = new int[STEPS + 1];
			double phase = k * Math.PI * 2 / STRANDS + (k % 2) * 0.4;
			float lift = 0.85f + 0.15f * (k % 3);
			for (int i = 0; i <= STEPS; i++) {
				float f = i / (float) STEPS;
				float r = radius(f) * (0.85f + 0.15f * (float) Math.sin(t * 0.21f + k + f * 3f));
				double a = phase + f * 5.2 - t * (0.32 + 0.04 * (k % 3));
				pts[i] = new Vec3(Math.cos(a) * r + sway(t, f, 0), f * h * lift, Math.sin(a) * r + sway(t, f, 1));
				widths[i] = 0.12f + 0.42f * f;
				float alpha = (0.35f + 0.45f * (float) Math.sin(Math.PI * Math.min(1f, f * 1.15f))) * (k % 2 == 0 ? 1f : 0.75f);
				colors[i] = Vfx.matter(0xFFFFFF, alpha);
			}
			wind.ribbon(pts, widths, colors, -t * 0.09f + k * 0.37f, 0.3f);
		}
		wind.submit(collector, pose, Vfx.WIND_BAND, 2);
		// the dust it has sucked up, a hazy column inside the funnel
		Vfx.Quads dust = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		for (int k = 0; k < 6; k++) {
			float f = (k + 0.5f) / 6f;
			float r = radius(f) * 0.75f + 0.3f;
			dust.billboard(sway(t, f, 0), f * h * 0.9f, sway(t, f, 1), r, r, t * 0.04f * (k % 2 == 0 ? 1 : -1) + k, (k * 3 + s.id) & 7, 4, 2,
					Vfx.matter(DUST, 0.28f * (1f - f * 0.5f)));
		}
		dust.submit(collector, pose, Vfx.SMOKE, 1);
		// its foot: a whirl of dust and the ring it scours
		Vfx.Quads foot = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		foot.flat(0f, 0.08f, 0f, 0f, 1f, 0f, 2.6f, -t * 0.3f, Vfx.matter(DUST, 0.55f));
		foot.flat(0f, 0.3f, 0f, 0f, 1f, 0f, 1.6f, -t * 0.45f, Vfx.matter(0xFFFFFF, 0.35f));
		foot.submit(collector, pose, Vfx.SWIRL, 2);
		Vfx.Quads ring = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		ring.flat(0f, 0.1f, 0f, 0f, 1f, 0f, 2.3f + 0.15f * (float) Math.sin(t * 0.5f), t * 0.1f, Vfx.matter(0xFFFFFF, 0.3f));
		ring.submit(collector, pose, Vfx.RING, 2);
		super.submit(s, pose, collector, camera);
	}

	/** The funnel's sway at {@code f} of its height (x when {@code axis} is 0, z when 1): more the higher it is. */
	private static float sway(float t, float f, int axis) {
		return axis == 0 ? (float) Math.sin(t * 0.09f + f * 2f) * 0.35f * f : (float) Math.cos(t * 0.07f + f * 1.7f) * 0.3f * f;
	}
}
