package com.avatarbending.client.render;

import java.util.Random;

import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.registry.ModParticles;

/**
 * The moon Moon Call drags into the sky (decision 115), drawn the same for everyone in that world. It is meant to look
 * wrong: it appears small and then swells over {@code swellTicks} until it looms enormous over the horizon, it slowly
 * turns (the real moon never does), and it beats like a heart ({@code beatTicks}: a double throb, with a low
 * heartbeat everyone in the world hears) while red cracks spread over it and its glow bleeds from silver to red. While
 * it hangs there the night is lit by it ({@code skyLight}, tinted {@code lightRed/Green/Blue}), the fog takes on a red
 * cast at night ({@code fogTint}), the vanilla moon is gone from the sky, and water near the player leaps up towards
 * it. Sent away, it shrinks back into the sky. Pictures, not rings: a moon disc, its glowing cracks and a soft halo,
 * all from {@code tools/sky_textures.py}.
 */
public final class SummonedMoonRenderer {
	private static final Identifier MOON = AvatarBending.id("textures/entity/sky/summoned_moon.png");
	private static final Identifier VEINS = AvatarBending.id("textures/entity/sky/moon_veins.png");
	private static final Identifier HALO = AvatarBending.id("textures/entity/sky/moon_halo.png");
	/** Where it hangs, the same direction for everyone: about thirty degrees above the horizon. */
	private static final Vec3 DIR = new Vec3(0.35, 0.5, 0.62).normalize();
	private static final int LEAVE_TICKS = 40;
	private static final Random RANDOM = new Random();

	/** Game time it started to swell, until when it hangs there, and when it was sent away (-1: it was not). */
	private static long since = -1, until = -1, leaving = -1;

	private SummonedMoonRenderer() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("abilities.blood.moon_call");
	}

	private static long now() {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getGameTime();
	}

	/** The server says the moon hangs there for {@code seconds} more (0: it is gone). */
	public static void update(float seconds) {
		long now = now();
		if (seconds <= 0) {
			if (up() && leaving < 0) leaving = now;
			until = -1;
			return;
		}
		if (!up() || leaving >= 0) {
			// someone arriving later sees it as far along as it really is
			float elapsed = Math.max(0f, cfg().i("durationTicks") / 20f - seconds);
			since = now - (long) (elapsed * 20);
			leaving = -1;
		}
		until = now + (long) (seconds * 20) + 120;
	}

	/** True while it hangs in the sky (not counting the shrinking away). */
	public static boolean up() {
		return until > now();
	}

	/** True while anything of it is drawn. */
	public static boolean visible() {
		return up() || (leaving >= 0 && now() - leaving < LEAVE_TICKS);
	}

	public static void clear() {
		since = until = leaving = -1;
	}

	/** 0 .. 1 how far it has swollen, eased so it overshoots a little and settles. */
	private static float swell(double t) {
		float p = (float) Math.min(1.0, Math.max(0.0, (t - since) / Math.max(1, cfg().i("swellTicks"))));
		float c1 = 1.4f, c3 = c1 + 1f;
		float q = p - 1f;
		return 1f + c3 * q * q * q + c1 * q * q;
	}

	/** 0 .. 1 how much of it is there: rises with the swell, falls while it is sent away. */
	private static float presence(double t) {
		if (!visible()) return 0f;
		float s = (float) Math.min(1.0, Math.max(0.0, (t - since) / Math.max(1, cfg().i("swellTicks"))));
		if (leaving >= 0) s *= (float) Math.max(0.0, 1.0 - (t - leaving) / LEAVE_TICKS);
		return s;
	}

	/** 0 .. 1 how red it has turned: the cracks and the bleeding glow come in during the second half of the swell. */
	private static float redness(double t) {
		float p = presence(t);
		float r = Math.max(0f, Math.min(1f, (p - 0.3f) / 0.7f));
		return r * r * (3f - 2f * r);
	}

	/** The heartbeat, 0 .. 1: a strong throb and a weaker one just after it, once every {@code beatTicks}. */
	private static float beat(double t) {
		double period = Math.max(4, cfg().i("beatTicks"));
		double ph = ((t - since) % period) / period;
		double a = (ph - 0.02) / 0.05, b = (ph - 0.2) / 0.05;
		return (float) Math.min(1.0, Math.exp(-a * a) + 0.6 * Math.exp(-b * b));
	}

	/** Every tick: the heartbeat sound, water leaping towards it, and forgetting it once it has shrunk away. */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			clear();
			return;
		}
		if (leaving >= 0 && !visible()) clear();
		if (!up()) return;
		ConfigTree.Section c = cfg();
		long now = now();
		if ((now - since) % Math.max(4, c.i("beatTicks")) == 0) ClientSounds.ui("blood.moon_pulse", 0.9f + 0.1f * presence(now));
		if (now % 2 == 0) tide(mc.level, mc.player.position(), c);
	}

	/** Drops leap up from the surface of the water near the player, pulled towards the moon. */
	private static void tide(ClientLevel level, Vec3 around, ConfigTree.Section c) {
		double radius = c.d("tideRadius");
		for (int k = 0; k < c.i("tideDrops"); k++) {
			int x = (int) Math.floor(around.x + (RANDOM.nextDouble() * 2 - 1) * radius);
			int z = (int) Math.floor(around.z + (RANDOM.nextDouble() * 2 - 1) * radius);
			for (int y = (int) around.y + 8; y > around.y - 10; y--) {
				BlockPos p = new BlockPos(x, y, z);
				if (!level.getFluidState(p).is(FluidTags.WATER)) continue;
				if (!level.getBlockState(p.above()).isAir()) break;
				level.addParticle(ModParticles.WATER_DROP, x + RANDOM.nextDouble(), y + 1.0, z + RANDOM.nextDouble(), 0,
						0.3 + RANDOM.nextDouble() * 0.35, 0);
				break;
			}
		}
	}

	/** Lights the night while it hangs there (called when the lightmap is worked out). */
	public static void light(LightmapRenderState state) {
		float k = presence(now() + partial());
		if (k <= 0f) return;
		ConfigTree.Section c = cfg();
		float night = Math.max(0f, Math.min(1f, (0.95f - state.skyFactor) / 0.6f));
		float target = c.f("skyLight");
		if (state.skyFactor < target) state.skyFactor += (target - state.skyFactor) * k;
		state.skyLightColor = new Vector3f(state.skyLightColor).lerp(new Vector3f(c.f("lightRed"), c.f("lightGreen"), c.f("lightBlue")),
				k * night);
	}

	/** The fog turns a little red at night while it hangs there. */
	public static void fog(Vector4f color) {
		float red = redness(now() + partial());
		if (red <= 0f) return;
		float lum = 0.3f * color.x + 0.59f * color.y + 0.11f * color.z;
		float k = cfg().f("fogTint") * red * Math.max(0f, 1f - lum * 1.4f);
		color.x += (0.42f - color.x) * k;
		color.y += (0.05f - color.y) * k;
		color.z += (0.07f - color.z) * k;
	}

	private static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
	}

	/** Draws it (the pose is in camera-relative world space). */
	static void render(PoseStack pose, SubmitNodeCollector collector, double t) {
		float pres = presence(t);
		if (pres <= 0f) return;
		ConfigTree.Section c = cfg();
		Minecraft mc = Minecraft.getInstance();
		// near enough to stay out of the fog at short view distances; the size scales with it, so it looks the same
		double dist = Math.max(48, Math.min(180, mc.options.getEffectiveRenderDistance() * 16 * 0.55));
		float sw = swell(t);
		if (leaving >= 0) sw *= pres;
		double deg = c.d("startSize") + (c.d("fullSize") - c.d("startSize")) * sw;
		float b = beat(t);
		float red = redness(t);
		deg *= 1.0 + 0.012 * b * red - 0.03 * (1 - pres);
		double r = dist * Math.tan(Math.toRadians(deg));
		// it trembles on every beat
		double jitter = 0.0025 * b * red;
		Vec3 dir = DIR.add((RANDOM.nextDouble() - 0.5) * jitter, (RANDOM.nextDouble() - 0.5) * jitter, (RANDOM.nextDouble() - 0.5) * jitter).normalize();
		Vec3 right = dir.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = right.cross(dir).normalize();
		float spin = (float) ((t - since) * c.d("spinDegreesPerTick") * Math.PI / 180.0);
		// the halo: silver at first, bleeding to red
		int haloRgb = lerpRgb(0xC4D6FF, 0xB3241C, red * 0.85f);
		float haloA = (0.55f + 0.35f * b * red) * pres;
		Vec3 centreHalo = dir.scale(dist * 1.01);
		collector.order(0).submitCustomGeometry(pose, RenderTypes.eyes(HALO), (p, buffer) ->
				quad(p, buffer, centreHalo, right, up, r * (2.7 + 0.25 * b * red), 0f, scale(haloRgb, haloA)));
		// the moon itself, a touch flushed as it reddens
		int moonRgb = lerpRgb(0xFFFFFF, 0xFFC4BC, red * 0.7f);
		int moonArgb = ((int) (255 * Math.min(1f, pres * 1.4f)) << 24) | moonRgb;
		Vec3 centre = dir.scale(dist);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(MOON), (p, buffer) ->
				quad(p, buffer, centre, right, up, r, spin, moonArgb));
		// the cracks, flaring on every beat
		if (red > 0.01f) {
			float va = red * (0.45f + 0.55f * b) * pres;
			Vec3 centreVeins = dir.scale(dist * 0.995);
			collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(VEINS), (p, buffer) ->
					quad(p, buffer, centreVeins, right, up, r * 0.995, spin, scale(0xFFFFFF, va)));
		}
	}

	/** A square of half-size {@code half} facing back along {@code dir}, turned by {@code spin}; both windings. */
	private static void quad(PoseStack.Pose p, VertexConsumer buffer, Vec3 centre, Vec3 right, Vec3 up, double half, float spin, int argb) {
		double cs = Math.cos(spin) * half, sn = Math.sin(spin) * half;
		Vec3 ax = right.scale(cs).add(up.scale(sn));
		Vec3 ay = up.scale(cs).subtract(right.scale(sn));
		Vec3 a = centre.subtract(ax).subtract(ay), b = centre.subtract(ax).add(ay), cc = centre.add(ax).add(ay), d = centre.add(ax).subtract(ay);
		Vec3 n = centre.normalize().scale(-1);
		vertex(p, buffer, a, 0f, 1f, argb, n);
		vertex(p, buffer, b, 0f, 0f, argb, n);
		vertex(p, buffer, cc, 1f, 0f, argb, n);
		vertex(p, buffer, d, 1f, 1f, argb, n);
		vertex(p, buffer, d, 1f, 1f, argb, n);
		vertex(p, buffer, cc, 1f, 0f, argb, n);
		vertex(p, buffer, b, 0f, 0f, argb, n);
		vertex(p, buffer, a, 0f, 1f, argb, n);
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer buffer, Vec3 v, float u, float w, int argb, Vec3 n) {
		buffer.addVertex(p, (float) v.x, (float) v.y, (float) v.z).setColor(argb).setUv(u, w).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(WindModels.FULL_BRIGHT).setNormal(p, (float) n.x, (float) n.y, (float) n.z);
	}

	/** For the additive (eyes) layers: the colour scaled by strength, alpha full. */
	private static int scale(int rgb, float k) {
		k = Math.max(0f, Math.min(1f, k));
		int r = (int) (((rgb >> 16) & 0xFF) * k), g = (int) (((rgb >> 8) & 0xFF) * k), b = (int) ((rgb & 0xFF) * k);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	private static int lerpRgb(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int r = (int) (((a >> 16) & 0xFF) + ((((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t));
		int g = (int) (((a >> 8) & 0xFF) + ((((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t));
		int bl = (int) ((a & 0xFF) + (((b & 0xFF) - (a & 0xFF)) * t));
		return r << 16 | g << 8 | bl;
	}
}
