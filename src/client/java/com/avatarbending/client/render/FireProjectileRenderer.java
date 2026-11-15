package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.fx.FireClientFx;

import com.avatarbending.entity.FireProjectile;

/**
 * Fireball and Fire Slam's ball (decision 128): a churning ball of flipbook flames round a white-hot heart, in a halo of
 * light, with flames streaming back from it along its flight; the long tail of flames, smoke and embers is spawned by
 * FireClientFx. Crescent Kick: a horizontal crescent of fire (unchanged). Orange, or blue for blue-fire benders.
 */
public class FireProjectileRenderer extends EntityRenderer<FireProjectile, FireProjectileRenderer.State> {
	public static class State extends EntityRenderState {
		int kind;
		float size;
		float lean;
		float yaw;
		float pitch;
		boolean blue;
		/** The camera seen from the entity, and its flight (blocks per tick). */
		float ex, ey, ez;
		float vx, vy, vz;
		int id;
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
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		Vec3 at = entity.getPosition(partialTick);
		state.ex = (float) (cam.x - at.x);
		state.ey = (float) (cam.y - at.y);
		state.ez = (float) (cam.z - at.z);
		Vec3 v = entity.getDeltaMovement();
		state.vx = (float) v.x;
		state.vy = (float) v.y;
		state.vz = (float) v.z;
		state.id = entity.getId();
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (s.kind == FireProjectile.CRESCENT) {
			int glow = FireModels.glowColor(s.blue);
			pose.pushPose();
			WindModels.rotate(pose, Axis.YP.rotationDegrees(-s.yaw));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(s.pitch));
			WindModels.rotate(pose, Axis.ZP.rotationDegrees(s.lean));
			float k = s.size / 1.08f;
			pose.scale(k, k * 2.2f, k * 0.8f);
			FireModels.fire(collector, WindModels.blade(), s, pose, s.blue, 0xF0FFFFFF);
			pose.scale(1.15f, 1.6f, 1.2f);
			FireModels.glow(collector, WindModels.blade(), s, pose, s.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, glow, 0.55f);
			pose.popPose();
		} else {
			ball(s, pose, collector);
		}
		super.submit(s, pose, collector, camera);
	}

	/**
	 * The ball at the entity's origin: flames churning round it (each with its own frame of the flipbook), more streaming
	 * back along the flight and leaning back from it, a white heart, a flicker of a flare and a halo of fire's light.
	 */
	private static void ball(State s, PoseStack pose, SubmitNodeCollector collector) {
		boolean slam = s.kind == FireProjectile.SLAM;
		float r = Math.max(0.25f, s.size * 0.5f) * (slam ? 1.3f : 1f);
		float age = s.ageInTicks;
		float sp = (float) Math.sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz);
		float dx = sp > 1e-4f ? s.vx / sp : 0f, dy = sp > 1e-4f ? s.vy / sp : 0f, dz = sp > 1e-4f ? s.vz / sp : 1f;
		// the flames point back against the flight and up a little
		float tx = -dx * 2f, ty = 0.4f - dy * 2f, tz = -dz * 2f;
		Vfx.Quads flames = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		for (int k = 0; k < 5; k++) {
			double a = k * 1.2566 + age * 0.21, b = k * 2.1 + age * 0.13;
			float x = (float) (Math.cos(a) * Math.cos(b)) * r * 0.28f, y = (float) Math.sin(b) * r * 0.28f, z = (float) (Math.sin(a) * Math.cos(b)) * r * 0.28f;
			float rot = Vfx.towards(x - s.ex, y - s.ey, z - s.ez, tx, ty, tz) + 0.25f * (float) Math.sin(age * 0.7f + k);
			int frame = (int) (age * 0.6f + k * 3) & 7;
			flames.billboard(x, y, z, r * 1.05f, r * 1.3f, rot, frame, 4, 2, Vfx.matter(0xFFFFFF, 0.95f));
		}
		for (int k = 0; k < 4; k++) {
			float back = r * (0.7f + 0.75f * k);
			float x = -dx * back, y = -dy * back + r * 0.1f * k, z = -dz * back;
			float rot = Vfx.towards(x - s.ex, y - s.ey, z - s.ez, tx, ty, tz) + 0.2f * (float) Math.sin(age * 0.9f + k * 2f);
			int frame = (int) (age * 0.7f + k * 5 + 2) & 7;
			float size = r * (1f - 0.17f * k);
			flames.billboard(x, y, z, size, size * 1.6f, rot, frame, 4, 2, Vfx.matter(0xFFFFFF, 0.9f - 0.16f * k));
		}
		flames.submit(collector, pose, s.blue ? Vfx.FLAME_BLUE : Vfx.FLAME, 2);
		int hot = s.blue ? FireClientFx.HOT_BLUE : FireClientFx.HOT, glow = s.blue ? FireClientFx.GLOW_BLUE : FireClientFx.GLOW;
		Vfx.Quads light = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		light.billboard(0f, 0f, 0f, r * 0.85f, r * 0.85f, 0f, Vfx.light(hot, 0.95f));
		light.billboard(0f, 0f, 0f, r * 3.2f, r * 3.2f, 0f, Vfx.light(glow, 0.5f + 0.06f * (float) Math.sin(age * 1.9f)));
		light.submit(collector, pose, Vfx.GLOW, 3);
		Vfx.Quads flare = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		flare.billboard(0f, 0f, 0f, r * 1.4f, r * 1.4f, age * 0.05f + s.id, Vfx.light(hot, 0.3f));
		flare.submit(collector, pose, Vfx.FLARE, 3);
	}
}
