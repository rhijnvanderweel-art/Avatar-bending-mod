package com.avatarbending.ability.lightning;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.entity.LivingEntity;

/** Benders whose Redirect window is open right now. A bolt that reaches them is caught instead of hitting them. */
public final class Redirects {
	private static final Map<UUID, Redirect> OPEN = new HashMap<>();

	private Redirects() {
	}

	static void open(LivingEntity e, Redirect r) {
		OPEN.put(e.getUUID(), r);
	}

	static void close(LivingEntity e, Redirect r) {
		OPEN.remove(e.getUUID(), r);
	}

	/** If {@code target} is redirecting, consumes the window and returns the Redirect; otherwise null. */
	static Redirect catchBolt(LivingEntity target) {
		Redirect r = OPEN.get(target.getUUID());
		if (r == null || r.ended()) return null;
		OPEN.remove(target.getUUID());
		return r;
	}

	public static void clear() {
		OPEN.clear();
	}
}
