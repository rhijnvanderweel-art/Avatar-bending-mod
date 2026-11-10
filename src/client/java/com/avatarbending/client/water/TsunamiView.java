package com.avatarbending.client.water;

import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.registry.ModParticles;

/**
 * Inside Ocean's Wrath's tsunami (decisions 121, 123), on the local client: the water is thick with churned-up silt, so
 * the fog closes in to {@code insideSight} blocks (enough to see the blocks and trees tumbling round you) and turns a
 * murky green-blue, the screen darkens towards its edges, sediment and bubbles swirl past, the view lurches and rolls
 * with the turbulence, and the roar of the wave is heard the way it sounds underwater: muffled, deep and chaotic, with
 * things knocking in it. Everything eases in and out over a few ticks. Only what is really close can be seen, including
 * the creatures and debris tumbling along with you.
 */
public final class TsunamiView {
	private static final RandomSource RANDOM = RandomSource.create();
	private static float murk, murkO;

	private TsunamiView() {
	}

	/** The tsunami a point is inside, or null (from the waves the server tells this client of, decision 122). */
	public static TsunamiClient.Wave around(ClientLevel level, Vec3 p) {
		return TsunamiClient.around(p);
	}

	public static void tick(Minecraft mc) {
		murkO = murk;
		ClientLevel level = mc.level;
		Entity viewer = mc.getCameraEntity();
		boolean inside = level != null && viewer != null && around(level, mc.gameRenderer.mainCamera().position()) != null;
		murk += ((inside ? 1f : 0f) - murk) * (inside ? 0.35f : 0.2f);
		String key = "tsunami_inside";
		if (inside) {
			ClientSounds.loop(key, viewer, "water.tsunami_underwater", 1f, 1f);
			// silt and bubbles churning past the eyes
			Vec3 eye = mc.gameRenderer.mainCamera().position();
			float q = FxPlayer.quality();
			for (int k = 0; k < Math.max(2, (int) (8 * q)); k++) {
				double x = eye.x + (RANDOM.nextDouble() * 2 - 1) * 4, y = eye.y + (RANDOM.nextDouble() * 2 - 1) * 3,
						z = eye.z + (RANDOM.nextDouble() * 2 - 1) * 4;
				level.addParticle(k % 3 == 0 ? ModParticles.SPRAY : ModParticles.DUST, x, y, z, (RANDOM.nextDouble() - 0.5) * 0.4,
						(RANDOM.nextDouble() - 0.3) * 0.2, (RANDOM.nextDouble() - 0.5) * 0.4);
			}
		} else if (ClientSounds.hasLoop(key)) {
			ClientSounds.stopLoop(key);
		}
	}

	private static float murk(float pt) {
		return Mth.lerp(pt, murkO, murk);
	}

	/** The fog closes in to {@code insideSight} blocks (decision 123: far enough to see the debris swirling round you). */
	public static void fog(FogData fog, float pt) {
		float m = murk(pt);
		if (m < 0.01f) return;
		float sight = com.avatarbending.config.BendingConfig.get().f("abilities.water.oceans_wrath.insideSight");
		float end = Mth.lerp(m, fog.environmentalEnd, sight);
		fog.environmentalStart = Math.min(fog.environmentalStart, Mth.lerp(m, fog.environmentalStart, -2f));
		fog.environmentalEnd = Math.min(fog.environmentalEnd, end);
		fog.skyEnd = Math.min(fog.skyEnd, end);
		fog.cloudEnd = Math.min(fog.cloudEnd, end);
	}

	/** Murky green-blue water full of silt. */
	public static void fogColor(Vector4f color, float pt) {
		float m = murk(pt) * 0.92f;
		if (m < 0.01f) return;
		color.x += (0.11f - color.x) * m;
		color.y += (0.21f - color.y) * m;
		color.z += (0.23f - color.z) * m;
	}

	/** The view lurches and rolls with the turbulence (after vanilla's hurt tilt). */
	public static void applyView(PoseStack pose, float pt) {
		float m = murk(pt);
		Minecraft mc = Minecraft.getInstance();
		if (m < 0.01f || mc.level == null) return;
		float t = mc.level.getGameTime() + pt;
		pose.rotateDegrees(Axis.ZP, m * (Mth.sin(t * 0.31f) * 9f + Mth.sin(t * 0.83f) * 3f));
		pose.rotateDegrees(Axis.XP, m * (Mth.sin(t * 0.23f + 1f) * 5f + Mth.sin(t * 0.67f) * 2f));
	}

	/** The screen darkens and clouds towards its edges. */
	public static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
		float m = murk(delta.getGameTimeDeltaPartialTick(false));
		if (m < 0.01f) return;
		int w = g.guiWidth(), h = g.guiHeight();
		g.fill(0, 0, w, h, (int) (110 * m) << 24 | 0x0E2224);
		// a vignette: bands darkening towards the edges
		for (int k = 0; k < 8; k++) {
			int a = (int) (m * 22 * (8 - k) / 8f);
			int bx = (int) (w * 0.035f * k), by = (int) (h * 0.035f * k);
			int c = a << 24 | 0x050C0E;
			g.fill(0, 0, w, by + h / 40, c);
			g.fill(0, h - by - h / 40, w, h, c);
			g.fill(0, 0, bx + w / 40, h, c);
			g.fill(w - bx - w / 40, 0, w, h, c);
		}
	}
}
