package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.FireProjectile;

/**
 * Fireball: a churning ball of flame with a glow and a tapering comet tail. Crescent Kick: a horizontal crescent of
 * fire. Rising Slash: a tall, thin crescent standing upright along its path, leaning to one side. Fire Slam: a big
 * ball of fire. All in orange, or blue for blue-fire benders; particles from FireClientFx trail behind.
 */
public class FireProjectileRenderer extends EntityRenderer<FireProjectile, FireProjectileRenderer.State> {
	public static class State extends EntityRenderState {
		int kind;
		float size;
		float lean;
		float yaw;
		float pitch;
		boolean blue;
	}

	public FireProjectileRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(FireProjectile entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.kind = entity.kind();
		state.size = entity.size();
		state.lean = entity.lean();
		state.yaw = entity.getYRot();
		state.pitch = entity.getXRot();
		state.blue = FireModels.isBlue(entity.color());
	}

	@Override
	protected boolean affectedByCulling(FireProjectile entity) {
		return entity.kind() != FireProjectile.RISING; // the wall is much taller than the entity's box
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		int glow = FireModels.glowColor(s.blue);
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-s.yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(s.pitch));
		switch (s.kind) {
			case FireProjectile.CRESCENT -> {
				WindModels.rotate(pose, Axis.ZP.rotationDegrees(s.lean));
				float k = s.size / 1.08f;
				pose.scale(k, k * 2.2f, k * 0.8f);
				FireModels.fire(collector, WindModels.blade(), s, pose, s.blue, 0xF0FFFFFF);
				pose.scale(1.15f, 1.6f, 1.2f);
				FireModels.glow(collector, WindModels.blade(), s, pose, s.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, glow, 0.55f);
			}
			case FireProjectile.RISING -> {
				// an upright crescent: the blade's width becomes the height, leaning sideways
				WindModels.rotate(pose, Axis.ZP.rotationDegrees(90f + s.lean));
				pose.translate(s.size * 0.5f, 0f, 0f); // stand on the ground: the rotated x axis points up
				float k = s.size / 1.08f;
				pose.scale(k, 2.6f, k * 0.6f);
				FireModels.fire(collector, WindModels.blade(), s, pose, s.blue, 0xF2FFFFFF);
				pose.scale(1.08f, 1.8f, 1.3f);
				FireModels.glow(collector, WindModels.blade(), s, pose, s.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, glow, 0.5f);
			}
			default -> ball(s, pose, collector, glow, s.kind == FireProjectile.SLAM ? 1.25f : 1f);
		}
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}

	/** Ball of fire with a glow and a three-step tail behind it (the tail points backwards along the flight). */
	private static void ball(State s, PoseStack pose, SubmitNodeCollector collector, int glow, float boost) {
		float k = Math.max(0.4f, s.size) * boost;
		pose.pushPose();
		pose.scale(k, k, k);
		FireModels.fire(collector, WindModels.ball(), s, pose, s.blue, 0xF5FFFFFF);
		pose.scale(1.35f, 1.35f, 1.35f);
		FireModels.glow(collector, WindModels.ball(), s, pose, s.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, glow, 0.7f);
		pose.popPose();
		for (int i = 1; i <= 3; i++) {
			float t = i / 4f;
			pose.pushPose();
			pose.translate(0f, 0f, -k * (0.45f + i * 0.38f));
			float kk = k * (1f - t * 0.75f);
			pose.scale(kk, kk, kk * 1.4f);
			FireModels.fire(collector, WindModels.ball(), s, pose, s.blue, ((int) (220 * (1f - t * 0.7f)) << 24) | 0xFFFFFF);
			pose.popPose();
		}
	}
}
