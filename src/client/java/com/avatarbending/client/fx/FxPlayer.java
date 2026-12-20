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
	private static final java.util.Set<String> FAR = new java.util.concurrent.CopyOnWriteArraySet<>();
	private static final Set<String> MISSING = new HashSet<>();

	private FxPlayer() {
	}

	public static void register(String id, Handler handler) {
		HANDLERS.put(id, handler);
	}

	/**
	 * Effects whose id starts with {@code prefix} are never dropped for being far from the camera (decision 138: an
	 * extension's giant effects, meant to be seen from far off).
	 */
	public static void far(String prefix) {
		FAR.add(prefix);
	}

	public static void play(Payloads.Fx fx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		// a cutscene, a shake or an impact frame (which fade with distance themselves), and the effects an extension marks as
		// a giant's (decisions 126, 138), are never dropped for being far
		String id = fx.fxId();
		boolean far = id.startsWith("cutscene.") || id.equals("avatar.shake") || id.equals("avatar.impact_frame") || isFar(id);
		if (!far && cam.distanceToSqr(fx.x(), fx.y(), fx.z()) > cull * cull) return;
		Handler h = HANDLERS.get(fx.fxId());
		if (h == null) {
			if (MISSING.add(fx.fxId())) AvatarBending.LOGGER.warn("No client effect registered for '{}'", fx.fxId());
			return;
		}
		h.play(mc.level, fx, quality());
	}

	private static boolean isFar(String id) {
		for (String prefix : FAR) {
			if (id.startsWith(prefix)) return true;
		}
		return false;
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
