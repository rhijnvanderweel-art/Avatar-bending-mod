package com.avatarbending.client.fx;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;

/**
 * Client-side effect bursts. Each element registers handlers by effect id; the server only sends the id, position,
 * direction, scale, colour and a seed, so every client spawns the same effect at its own quality setting.
 */
public final class FxPlayer {
	public interface Handler {
		void play(ClientLevel level, Payloads.Fx fx, float quality);
	}

	private static final Map<String, Handler> HANDLERS = new HashMap<>();
	private static final Set<String> MISSING = new HashSet<>();

	private FxPlayer() {
	}

	public static void register(String id, Handler handler) {
		HANDLERS.put(id, handler);
	}

	public static void play(Payloads.Fx fx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		// the Koizilla's effects are a giant's and meant to be seen from far off, and its own player's camera stands far
		// from it: they, and a cutscene, a shake or an impact frame (which fade with distance themselves), are never dropped
		// for being far (decision 126)
		String id = fx.fxId();
		boolean far = id.startsWith("koizilla.") || id.startsWith("cutscene.") || id.equals("avatar.shake") || id.equals("avatar.impact_frame");
		if (!far && cam.distanceToSqr(fx.x(), fx.y(), fx.z()) > cull * cull) return;
		Handler h = HANDLERS.get(fx.fxId());
		if (h == null) {
			if (MISSING.add(fx.fxId())) AvatarBending.LOGGER.warn("No client effect registered for '{}'", fx.fxId());
			return;
		}
		h.play(mc.level, fx, quality());
	}

	/** True if an entity is further from the camera than {@code client.fxCullDistance} (its particles are skipped). */
	public static boolean culled(net.minecraft.world.entity.Entity e) {
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		return e.distanceToSqr(cam) > cull * cull;
	}

	/** Particle multiplier from the effect-quality setting (low / normal / high). */
	public static float quality() {
		String q = BendingConfig.local().s("client.effectQuality");
		return BendingConfig.local().f("client.particleMultiplier." + (q.isEmpty() ? "normal" : q));
	}
}
