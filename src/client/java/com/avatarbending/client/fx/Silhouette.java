package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import org.joml.Vector3f;
import org.joml.Vector4f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.world.entity.Entity;

/**
 * Silhouette impact frames (decision 119), on this client only: for a few frames the whole picture goes black (the
 * lightmap, the fog and the sky), and only the bender and their target are drawn, pure white, by the
 * {@code SilhouetteLayer}, with the blast itself (it is drawn fully lit, so it stays bright). Started by the server's
 * {@code elite.silhouette} burst (the frames and the two entity ids).
 */
public final class Silhouette {
	private static final Set<Integer> IDS = new HashSet<>();
	private static long until = -1;
	/** One more lightmap rebuild after the frames, so the world's own light comes back at once. */
	private static boolean restore;

	private Silhouette() {
	}

	public static void register() {
		FxPlayer.register("elite.silhouette", (level, fx, q) -> {
			if (until < level.getGameTime()) IDS.clear();
			until = level.getGameTime() + Math.max(1, (int) fx.scale());
			IDS.add(fx.seed());
			if (fx.color() >= 0) IDS.add(fx.color());
		});
	}

	public static boolean active() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || until < 0) return false;
		if (mc.level.getGameTime() >= until) {
			until = -1;
			IDS.clear();
			restore = true;
			return false;
		}
		return true;
	}

	/** True if {@code e} is drawn white in the current frames. */
	public static boolean shows(Entity e) {
		return active() && IDS.contains(e.getId());
	}

	/** The lightmap: black everywhere while the frames last (LightmapExtractorMixin). */
	public static void lightmap(LightmapRenderState state) {
		if (active()) {
			state.needsUpdate = true;
			state.blockFactor = 0f;
			state.skyFactor = 0f;
			state.ambientColor = new Vector3f();
			state.skyLightColor = new Vector3f();
			state.blockLightTint = new Vector3f();
			state.brightness = 0f;
			state.nightVisionEffectIntensity = 0f;
		} else if (restore) {
			restore = false;
			state.needsUpdate = true;
		}
	}

	/** The fog (and so the clear colour): black while the frames last. */
	public static void fog(Vector4f color) {
		if (!active()) return;
		color.x = 0f;
		color.y = 0f;
		color.z = 0f;
	}
}
