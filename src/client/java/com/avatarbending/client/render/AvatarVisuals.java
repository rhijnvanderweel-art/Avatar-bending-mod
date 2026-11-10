package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;

/**
 * The Avatar State around its avatar, in world space (so it also shows in first person): when the state begins, a
 * sphere of light that bursts outwards with the shockwave, and for the first 20 seconds the four elements around the
 * avatar ({@link #intro}). For the whole state a faint glow in the main element's colour ({@link #aura}, decision 121;
 * the sparks that crackled round the avatar are gone), and the entrance's gathering light and column of light.
 */
public final class AvatarVisuals {
	private static final int GLOW = 0x7FD4FF;
	private static final List<Burst> BURSTS = new ArrayList<>();

	private AvatarVisuals() {
	}

	private record Burst(Vec3 pos, float radius, long start) {
	}

	/** Client: the light sphere of the Avatar State's start, growing to {@code radius} blocks. */
	public static void burst(Vec3 pos, float radius) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		if (BURSTS.size() > 8) BURSTS.remove(0);
		BURSTS.add(new Burst(pos, radius, level.getGameTime()));
	}

	public static void clear() {
		BURSTS.clear();
		IGNITES.clear();
		PILLARS.clear();
	}

	public static void bender(PoseStack pose, SubmitNodeCollector collector, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt,
			boolean self) {
		if (!pub.avatarState()) return;
		float age = e.tickCount + pt;
		Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ())).subtract(cam);
		if (pub.visual(com.avatarbending.ability.avatar.AvatarState.INTRO_VISUAL) != 0) intro(pose, collector, e, at, age, self);
		if (!self) aura(collector, pose, e, at, pub.visual(com.avatarbending.ability.avatar.AvatarState.MAIN_VISUAL), age);
	}

	/** The faint glow's colour per main element (air gold, water blue, fire red, earth green), by element number + 1. */
	private static int auraColor(int main) {
		return switch (main) {
			case 1 -> 0xFFC23A;
			case 2 -> 0x2E86FF;
			case 3 -> 0xFF3320;
			case 4 -> 0x3CD24A;
			default -> 0x7FD4FF;
		};
	}

	private static final net.minecraft.resources.Identifier SOFT = com.avatarbending.AvatarBending.id("textures/entity/avatar/eye_glow.png");

	/**
	 * The faint glow round an avatar in the state (decision 121), in their main element's colour: soft blooms of light
	 * stacked up the body, always facing the viewer and added onto what is behind them (no vanilla glowing outline),
	 * breathing slowly. It is meant to be barely there: a halo you notice rather than see. Not drawn in the avatar's own
	 * first-person view.
	 */
	private static void aura(SubmitNodeCollector collector, PoseStack pose, LivingEntity e, Vec3 at, int main, float age) {
		float strength = com.avatarbending.config.BendingConfig.local().f("avatar.auraStrength") * (0.85f + 0.15f * Mth.sin(age * 0.08f));
		int rgb = auraColor(main);
		float h = e.getBbHeight();
		float[][] blobs = {{0.12f, 0.7f, 0.55f}, {0.42f, 0.85f, 0.8f}, {0.72f, 0.8f, 0.8f}, {0.95f, 0.6f, 0.55f}, {0.5f, 1.35f, 1.6f}};
		Vec3 toCam = at.scale(-1);
		collector.order(3).submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.eyes(SOFT), (p, buffer) -> {
			for (float[] b : blobs) {
				Vec3 c = at.add(0, h * b[0], 0);
				Vec3 view = c.scale(-1);
				if (view.lengthSqr() < 1e-4) view = toCam;
				view = view.normalize();
				Vec3 right = new Vec3(0, 1, 0).cross(view);
				if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
				right = right.normalize().scale(b[1]);
				Vec3 up = view.cross(right).normalize().scale(b[2] * h * 0.6f);
				int color = 0xFF000000 | FireModels.scale(rgb, strength * (b == blobs[4] ? 0.6f : 1f));
				billboard(p, buffer, c, right, up, color);
			}
		});
	}

	/** A quad centred on {@code c} spanning {@code right} and {@code up} each way, both sides, the whole texture on it. */
	private static void billboard(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer buffer, Vec3 c, Vec3 right, Vec3 up, int color) {
		Vec3[] v = {c.subtract(right).subtract(up), c.subtract(right).add(up), c.add(right).add(up), c.add(right).subtract(up)};
		float[][] uv = {{0, 1}, {0, 0}, {1, 0}, {1, 1}};
		for (int pass = 0; pass < 2; pass++) {
			for (int k = 0; k < 4; k++) {
				int i = pass == 0 ? k : 3 - k;
				buffer.addVertex(p, (float) v[i].x, (float) v[i].y, (float) v[i].z).setColor(color).setUv(uv[i][0], uv[i][1])
						.setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT).setNormal(p, 0, 0, 1);
			}
		}
	}

	/** The entrance: who is igniting (entity id), when it started, how long until the burst. */
	private record Ignite(int entity, long start, float ticks) {
	}

	/** A column of light into the sky: its foot, the main element (number + 1), its start and life. */
	private record Pillar(Vec3 ground, int main, long start, float life) {
	}

	private static final List<Ignite> IGNITES = new ArrayList<>();
	private static final List<Pillar> PILLARS = new ArrayList<>();

	/** The Avatar State's entrance begins on entity {@code id}: light gathers round them for {@code ticks} (decision 121). */
	public static void ignite(int id, float ticks) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		if (IGNITES.size() > 8) IGNITES.remove(0);
		IGNITES.add(new Ignite(id, level.getGameTime(), Math.max(1, ticks)));
	}

	/** The burst of the entrance: a column of light shooting into the sky from {@code ground} (decision 121). */
	public static void pillar(Vec3 ground, int main, float life) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		if (PILLARS.size() > 8) PILLARS.remove(0);
		PILLARS.add(new Pillar(ground, main, level.getGameTime(), Math.max(10, life)));
	}

	private static void entranceTransients(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		ClientLevel level = Minecraft.getInstance().level;
		float age = (float) (now % 24000.0);
		Iterator<Ignite> ii = IGNITES.iterator();
		while (ii.hasNext()) {
			Ignite g = ii.next();
			float f = (float) ((now - g.start) / g.ticks);
			if (f >= 1f || level == null) {
				ii.remove();
				continue;
			}
			var e = level.getEntity(g.entity);
			if (e == null) continue;
			Vec3 c = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(cam);
			// light drawing in round the avatar, brighter and tighter until the burst
			pose.pushPose();
			pose.translate(c.x, c.y, c.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 9f));
			float s = (2.6f - 1.2f * f) * 2f;
			pose.scale(s, s * 1.2f, s);
			FireModels.glow(collector, WindModels.ball(), state(age), pose, WindModels.WIND_TEXTURE, GLOW, 0.25f + 0.6f * f * f);
			pose.popPose();
		}
		Iterator<Pillar> pi = PILLARS.iterator();
		while (pi.hasNext()) {
			Pillar pl = pi.next();
			float f = (float) ((now - pl.start) / pl.life);
			if (f >= 1f) {
				pi.remove();
				continue;
			}
			float up = Math.min(1f, f / 0.08f);
			float fade = f < 0.5f ? 1f : 1f - (f - 0.5f) / 0.5f;
			float height = 220f * up;
			Vec3 g = pl.ground.subtract(cam);
			for (int layer = 0; layer < 2; layer++) {
				pose.pushPose();
				pose.translate(g.x, g.y + height * 0.5f, g.z);
				WindModels.rotate(pose, Axis.YP.rotationDegrees(age * (layer == 0 ? 6f : -4f)));
				float r = (layer == 0 ? 0.9f : 2.2f) * (1f + 0.08f * Mth.sin(age * 1.1f));
				pose.scale(r, Math.max(0.01f, height), r);
				FireModels.glow(collector, WindModels.ball(), state(age), pose, WindModels.WIND_TEXTURE, layer == 0 ? 0xFFFFFF : auraColor(pl.main),
						(layer == 0 ? 0.95f : 0.55f) * fade);
				pose.popPose();
			}
		}
	}

	/**
	 * The opening of the Avatar State (decisions 110, 112), as in the classic picture: a great bubble of air around the
	 * avatar, a ring of water circling them on a steep slant, a ring of fire blazing round their waist, and rocks
	 * tumbling around them. The avatar's own first-person view stays clear: no bubble in front of their eyes, and the
	 * rings and rocks circle wide and low, below the line of sight, so they only frame the bottom of the screen.
	 */
	private static void intro(PoseStack pose, SubmitNodeCollector collector, LivingEntity e, Vec3 at, float age, boolean self) {
		float cy = e.getBbHeight() * (self ? 0.3f : 0.55f);
		EntityRenderState st = state(age);
		if (!self) {
			// the bubble of air: a swirling translucent sphere
			pose.pushPose();
			pose.translate(at.x, at.y + cy, at.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 3f % 360f));
			float bubble = 2.5f / 0.5f;
			pose.scale(bubble, bubble, bubble);
			WindModels.submit(collector, WindModels.ball(), st, pose, 0x50FFFFFF);
			pose.scale(1.03f, 1.03f, 1.03f);
			FireModels.glow(collector, WindModels.ball(), st, pose, WindModels.WIND_TEXTURE, 0xE8F4FF, 0.18f);
			pose.popPose();
		}
		// the ring of water on a steep slant (in first person a gentle one, so it never sweeps across the view)
		pose.pushPose();
		pose.translate(at.x, at.y + cy, at.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(25f + age * 0.6f % 360f));
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(self ? 14f : 62f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 9f % 360f));
		float ring = (self ? 3.2f : 2.2f) / 0.5f;
		pose.scale(ring, 0.55f, ring);
		WaterModels.water(collector, WindModels.ring(), st, pose, WindModels.FULL_BRIGHT, 0xF0FFFFFF);
		pose.popPose();
		// the ring of fire round the waist
		pose.pushPose();
		pose.translate(at.x, at.y + cy - 0.15f, at.z);
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-8f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-age * 11f % 360f));
		float fire = (self ? 3.6f : 2.7f) / 0.5f;
		pose.scale(fire, self ? 0.6f : 0.9f, fire);
		FireModels.fire(collector, WindModels.ring(), st, pose, false, 0xF5FFFFFF);
		pose.scale(1.08f, 1.6f, 1.08f);
		FireModels.glow(collector, WindModels.ring(), st, pose, FireModels.FIRE, FireModels.glowColor(false), self ? 0.35f : 0.6f);
		pose.popPose();
		// rocks tumbling around on a tilted orbit (in first person a flatter, wider one at waist height)
		for (int k = 0; k < 9; k++) {
			double a = age * 0.05 + k * Math.PI * 2 / 9;
			float r = (self ? 3.6f : 2.5f) + (k % 3) * 0.35f;
			float y = (float) Math.sin(a + 1.1) * (self ? 0.35f : 1.1f);
			pose.pushPose();
			pose.translate(at.x + Math.cos(a) * r, at.y + cy + y, at.z + Math.sin(a) * r);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(age * (5f + k) % 360f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 3f + k * 40f));
			float size = 0.35f + (k % 4) * 0.12f;
			pose.scale(size, size, size);
			EarthModels.rock(collector, EarthModels.chunk(), st, pose, WindModels.FULL_BRIGHT);
			pose.popPose();
		}
	}

	public static void transients(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		entranceTransients(pose, collector, now, cam);
		Iterator<Burst> it = BURSTS.iterator();
		while (it.hasNext()) {
			Burst b = it.next();
			float f = (float) ((now - b.start) / 12.0);
			if (f >= 1f || f < -1f) {
				it.remove();
				continue;
			}
			if (f < 0f) continue;
			float ease = 1f - (1f - f) * (1f - f);
			Vec3 rel = b.pos.subtract(cam);
			pose.pushPose();
			pose.translate(rel.x, rel.y, rel.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((float) (now * 6.0 % 360.0)));
			float s = (0.5f + ease * (b.radius - 0.5f)) * 2f;
			pose.scale(s, s * 0.8f, s);
			FireModels.glow(collector, WindModels.ball(), state((float) (now % 24000.0)), pose, WindModels.WIND_TEXTURE, GLOW, 0.9f * (1f - f));
			pose.popPose();
		}
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}
}
