package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.entity.TrialRing;

/**
 * A ring of the air trial (decision 135): a hoop of soft light beads in the ring's plane. The next ring to fly through
 * is bright gold and pulses, with a faint disc of light inside it; the others wait pale blue and dim; a ring flown
 * through fades to a faint white trace. Drawn from far away, so the whole course can be seen from the platform.
 */
public class TrialRingRenderer extends EntityRenderer<TrialRing, TrialRingRenderer.State> {
	public static class State extends EntityRenderState {
		float radius;
		Vec3 normal = new Vec3(0, 0, 1);
		int stage;
	}

	public TrialRingRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TrialRing entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.radius = entity.radius();
		state.normal = entity.normal();
		state.stage = entity.state();
	}

	@Override
	protected boolean affectedByCulling(TrialRing entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		Vec3 n = s.normal.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : s.normal.normalize();
		Vec3 u = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : n.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 v = n.cross(u).normalize();
		float t = s.ageInTicks;
		float pulse = 0.75f + 0.25f * (float) Math.sin(t * 0.25);
		int bead = switch (s.stage) {
			case TrialRing.NEXT -> scale(0xFFD978, pulse);
			case TrialRing.PASSED -> 0x2A2A2A;
			default -> 0x4A6A88;
		};
		int halo = switch (s.stage) {
			case TrialRing.NEXT -> scale(0x6A5020, pulse);
			case TrialRing.PASSED -> 0x101010;
			default -> 0x1A2836;
		};
		float r = s.radius;
		int count = Math.max(24, (int) (r * 9));
		float size = s.stage == TrialRing.NEXT ? 0.34f : 0.26f;
		float spin = t * (s.stage == TrialRing.NEXT ? 0.03f : 0.01f);
		// faced to the eye: the camera in the ring's own space
		SoftGlow.Facing glow = new SoftGlow.Facing(camera.pos.subtract(s.x, s.y, s.z));
		for (int k = 0; k < count; k++) {
			double a = k * Math.PI * 2 / count + spin;
			Vec3 at = u.scale(Math.cos(a) * r).add(v.scale(Math.sin(a) * r));
			glow.ball((float) at.x, (float) at.y, (float) at.z, size, bead);
			if (k % 2 == 0) glow.ball((float) at.x, (float) at.y, (float) at.z, size * 2.6f, halo);
		}
		// the next ring holds a faint veil of light, so it reads as a way through
		if (s.stage == TrialRing.NEXT) {
			for (int k = 0; k < 6; k++) {
				double a = k * Math.PI / 3 + spin * 2;
				Vec3 at = u.scale(Math.cos(a) * r * 0.45).add(v.scale(Math.sin(a) * r * 0.45));
				glow.ball((float) at.x, (float) at.y, (float) at.z, r * 0.55f, scale(0x30281A, pulse));
			}
		}
		glow.submit(pose, collector, 2);
		submits++;
		super.submit(s, pose, collector, camera);
	}

	/** How many times a ring was drawn (the in-game picture test logs it). */
	private static int submits;

	public static int submits() {
		return submits;
	}

	private static int scale(int rgb, float k) {
		int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k)), g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k)),
				b = Math.min(255, Math.round((rgb & 0xFF) * k));
		return r << 16 | g << 8 | b;
	}
}
