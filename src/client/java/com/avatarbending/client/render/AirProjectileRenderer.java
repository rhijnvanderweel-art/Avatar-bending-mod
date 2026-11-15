package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.entity.AirProjectile;

/**
 * Air in flight (decision 128; it was a box ball and a box blade that hardly showed). Gust: a rushing wall of wind, a
 * pressure ring and a whirl across its front, a ring of streaks streaming back from it and the faint edge of a ball of
 * air. Gale Slash, Staff Slash and Sky Tempest's slices: a crescent blade of compressed air lying in its flight (twice,
 * a little apart, so it has body when seen edge on), its leading edge a bright line of light, and streaks trailing back
 * from it, longest in the middle. AirClientFx sheds the wisps and streaks that hang in the air behind them.
 */
public class AirProjectileRenderer extends EntityRenderer<AirProjectile, AirProjectileRenderer.State> {
	private static final int AIR_LIGHT = 0xE6F6FF;

	public static class State extends EntityRenderState {
		int kind;
		float size;
		float roll;
		/** The camera seen from the entity, and its flight (blocks per tick). */
		float ex, ey, ez;
		float vx, vy, vz;
	}

	public AirProjectileRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(AirProjectile entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.kind = entity.kind();
		state.size = entity.size();
		state.roll = entity.roll();
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		Vec3 at = entity.getPosition(partialTick);
		state.ex = (float) (cam.x - at.x);
		state.ey = (float) (cam.y - at.y);
		state.ez = (float) (cam.z - at.z);
		Vec3 v = entity.getDeltaMovement();
		state.vx = (float) v.x;
		state.vy = (float) v.y;
		state.vz = (float) v.z;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		Vec3 dir = new Vec3(s.vx, s.vy, s.vz);
		dir = dir.lengthSqr() < 1e-8 ? new Vec3(0, 0, 1) : dir.normalize();
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(dir).normalize();
		if (s.kind == AirProjectile.GUST) gust(s, pose, collector, dir, side, up);
		else blade(s, pose, collector, dir, side, up);
		super.submit(s, pose, collector, camera);
	}

	private static void gust(State s, PoseStack pose, SubmitNodeCollector c, Vec3 dir, Vec3 side, Vec3 up) {
		float r = Math.max(0.4f, s.size * 0.5f);
		float age = s.ageInTicks;
		float nx = (float) dir.x, ny = (float) dir.y, nz = (float) dir.z;
		Vfx.Quads front = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		front.flat(nx * 0.15f, ny * 0.15f, nz * 0.15f, nx, ny, nz, r * 1.15f, age * 0.35f, Vfx.matter(0xFFFFFF, 0.6f));
		front.submit(c, pose, Vfx.RING, 2);
		Vfx.Quads whirl = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		whirl.flat(0f, 0f, 0f, nx, ny, nz, r * 1.05f, -age * 0.55f, Vfx.matter(0xFFFFFF, 0.42f));
		whirl.flat(-nx * r * 0.6f, -ny * r * 0.6f, -nz * r * 0.6f, nx, ny, nz, r * 0.8f, age * 0.7f, Vfx.matter(0xFFFFFF, 0.3f));
		whirl.submit(c, pose, Vfx.SWIRL, 2);
		// streaks streaming back from the front, curling in a little as they go
		Vfx.Quads streaks = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		int n = 10;
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n + age * 0.12 + (k % 3) * 0.3;
			Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
			float len = r * (1.6f + 0.5f * (k % 3));
			Vec3 head = out.scale(r * 0.85).add(dir.scale(0.1));
			Vec3 tail = out.scale(r * 0.55).add(dir.scale(-len)).add(out.cross(dir).scale(r * 0.25));
			streaks.stripAlong(tail, head, 0.03f, 0.07f, 0f, 1f, Vfx.matter(0xFFFFFF, 0.75f), Vfx.matter(0xFFFFFF, 0.75f));
		}
		streaks.submit(c, pose, Vfx.STREAK, 2);
		Vfx.Quads rim = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		rim.billboard(0f, 0f, 0f, r * 1.1f, r * 1.1f, age * 0.1f, Vfx.matter(0xFFFFFF, 0.38f));
		rim.submit(c, pose, Vfx.RIM, 2);
		Vfx.Quads light = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		light.billboard(0f, 0f, 0f, r * 1.2f, r * 1.2f, 0f, Vfx.light(AIR_LIGHT, 0.22f));
		light.submit(c, pose, Vfx.GLOW, 3);
	}

	private static void blade(State s, PoseStack pose, SubmitNodeCollector c, Vec3 dir, Vec3 side, Vec3 up) {
		// the slice's tilt about its flight
		double roll = Math.toRadians(s.roll);
		Vec3 across = side.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
		Vec3 normal = across.cross(dir).normalize();
		float hw = Math.max(0.4f, s.size * 0.5f);
		float back = hw * 0.9f, front = hw * 0.22f;
		float age = s.ageInTicks;
		Vfx.Quads body = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		for (int k = -1; k <= 1; k += 2) {
			// two sheets a little apart, tilted about the flight: a blade with body, never a line when seen edge on
			Vec3 a = across.scale(Math.cos(0.32 * k)).add(normal.scale(Math.sin(0.32 * k))).normalize();
			Vec3 off = normal.scale(0.04 * k);
			float[] q = new float[20];
			put(q, 0, off.add(a.scale(-hw)).add(dir.scale(-back)), 0f, 1f);
			put(q, 1, off.add(a.scale(hw)).add(dir.scale(-back)), 1f, 1f);
			put(q, 2, off.add(a.scale(hw)).add(dir.scale(front)), 1f, 0f);
			put(q, 3, off.add(a.scale(-hw)).add(dir.scale(front)), 0f, 0f);
			body.quad(q, Vfx.matter(0xFFFFFF, 0.8f));
		}
		body.submit(c, pose, Vfx.CRESCENT, 2);
		// the leading edge: a bright line of light along the arc, and streaks trailing back from it
		int m = 9;
		Vec3[] edge = new Vec3[m];
		float[] widths = new float[m];
		int[] colors = new int[m];
		for (int i = 0; i < m; i++) {
			float x = i / (float) (m - 1) * 2f - 1f;
			edge[i] = across.scale(x * hw * 0.96).add(dir.scale(front * 0.75 - x * x * back * 0.6));
			widths[i] = 0.05f + 0.06f * (1f - x * x);
			colors[i] = Vfx.light(AIR_LIGHT, 0.95f);
		}
		Vfx.Quads line = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		line.ribbon(edge, widths, colors, 0f, 1f / (hw * 2.1f));
		line.submit(c, pose, Vfx.STREAK, 3);
		Vfx.Quads trails = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		for (int i = 1; i < m - 1; i++) {
			float x = i / (float) (m - 1) * 2f - 1f;
			float len = hw * (0.9f + 1.4f * (1f - x * x)) * (0.85f + 0.15f * (float) Math.sin(age * 0.8f + i));
			trails.stripAlong(edge[i].subtract(dir.scale(len)), edge[i], 0.02f, 0.06f, 0f, 1f, Vfx.matter(0xFFFFFF, 0.7f), Vfx.matter(0xFFFFFF, 0.7f));
		}
		trails.submit(c, pose, Vfx.STREAK, 2);
		Vfx.Quads light = new Vfx.Quads().eye(s.ex, s.ey, s.ez);
		light.billboard((float) (dir.x * front * 0.3), (float) (dir.y * front * 0.3), (float) (dir.z * front * 0.3), hw * 0.9f, hw * 0.9f, 0f,
				Vfx.light(AIR_LIGHT, 0.25f));
		light.submit(c, pose, Vfx.GLOW, 3);
	}

	private static void put(float[] q, int k, Vec3 p, float u, float v) {
		q[k * 5] = (float) p.x;
		q[k * 5 + 1] = (float) p.y;
		q[k * 5 + 2] = (float) p.z;
		q[k * 5 + 3] = u;
		q[k * 5 + 4] = v;
	}
}
