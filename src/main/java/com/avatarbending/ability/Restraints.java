package com.avatarbending.ability;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.entity.LivingEntity;

/**
 * Entities that cannot bend right now because something holds them: frozen by Deep Freeze, controlled by Puppet
 * Master, stunned by a failed Redirect. Server side only; expiry by game time.
 */
public final class Restraints {
	public enum Kind {
		FROZEN, PUPPETED, STUNNED
	}

	private record Hold(Kind kind, long until) {
	}

	private static final Map<UUID, Hold> HOLDS = new HashMap<>();

	private Restraints() {
	}

	public static void restrain(LivingEntity e, Kind kind, int ticks) {
		HOLDS.put(e.getUUID(), new Hold(kind, e.level().getGameTime() + ticks));
	}

	public static void release(LivingEntity e) {
		HOLDS.remove(e.getUUID());
	}

	public static boolean isRestrained(LivingEntity e) {
		return kind(e) != null;
	}

	public static Kind kind(LivingEntity e) {
		Hold h = HOLDS.get(e.getUUID());
		if (h == null) return null;
		if (e.level().getGameTime() >= h.until) {
			HOLDS.remove(e.getUUID());
			return null;
		}
		return h.kind;
	}

	public static void clear() {
		HOLDS.clear();
	}
}
