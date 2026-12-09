package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.entity.TrialOrb;

/**
 * The white orb of the Avatar trials (decision 135): a bright white core in layers of soft light, breathing slowly and
 * bobbing in the air. While it speaks it bounces and pulses with its words, a little giddy; two small motes circle it
 * all the time, like a playful thing that cannot keep still.
 */
public class TrialOrbRenderer extends EntityRenderer<TrialOrb, TrialOrbRenderer.State> {
	/** The orb's body ({@code tools/trials_textures.py}). */
	private static final Identifier CORE = AvatarBending.id("textures/entity/trials/orb_core.png");

	public static class State extends EntityRenderState {
		boolean talking;
		int seed;
	}

	public TrialOrbRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TrialOrb entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.talking = entity.talking();
		state.seed = entity.getId();
	}

	@Override
	protected boolean affectedByCulling(TrialOrb entity) {
		return false;
	}

	/** How many times an orb was drawn (the in-game picture test logs it: decision 135). */
	private static int submits;

	public static int submits() {
		return submits;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		submits++;
		float t = s.ageInTicks + (s.seed % 97);
		float bob = (float) Math.sin(t * 0.08) * 0.08f;
		float bounce = s.talking ? (float) Math.abs(Math.sin(t * 0.45)) * 0.18f : 0f;
		float breathe = 1f + (float) Math.sin(t * 0.11) * 0.06f + (s.talking ? (float) Math.sin(t * 0.9) * 0.08f : 0f);
		float y = 0.4f + bob + bounce;
		// two motes on tilted circles round it
		float a1 = t * 0.21f, a2 = -t * 0.17f + 2.1f;
		float m1x = (float) Math.cos(a1) * 0.62f, m1y = (float) Math.sin(a1 * 1.3f) * 0.18f, m1z = (float) Math.sin(a1) * 0.62f;
		float m2x = (float) Math.cos(a2) * 0.55f, m2y = (float) Math.cos(a2 * 0.9f) * 0.22f, m2z = (float) Math.sin(a2) * 0.55f;
		// faced to the eye: the camera in the orb's own space
		Vec3 eye = camera.pos.subtract(s.x, s.y, s.z);
		SoftGlow.Facing glow = new SoftGlow.Facing(eye);
		// the light round it: a wide pale halo, then brighter towards the body (the round glow texture is solid only in its
		// middle quarter, so these are large)
		glow.ball(0f, y, 0f, 1.9f * breathe, 0x4A4C50);
		glow.ball(0f, y, 0f, 1.15f * breathe, 0x8C8E92);
		glow.ball(0f, y, 0f, 0.72f * breathe, 0xE6EAF0);
		glow.ball(m1x, y + m1y, m1z, 0.22f, 0xFFF4D8);
		glow.ball(m2x, y + m2y, m2z, 0.18f, 0xE8F4FF);
		glow.submit(pose, collector, 3);
		// the body: a solid white ball with a pearly rim, over its light (the in-game pictures showed only a pale haze
		// without it, lost against the hall's sandstone)
		SoftGlow.Facing body = new SoftGlow.Facing(eye);
		body.ball(0f, y, 0f, 0.42f * breathe, 0xFFFFFF);
		body.submit(pose, collector, 4, SoftGlow.over(CORE));
		super.submit(s, pose, collector, camera);
	}
}
