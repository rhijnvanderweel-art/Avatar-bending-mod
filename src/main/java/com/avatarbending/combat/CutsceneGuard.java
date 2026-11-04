package com.avatarbending.combat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Nobody can be hurt while they watch a cutscene (decision 118): from the moment a cutscene starts on a player's
 * screen until it ends, every hit on them is cancelled (only damage that ignores invulnerability, such as the void or
 * {@code /kill}, still lands), bending knockback cannot move them, and no ability can pick them as its target (so
 * nobody can freeze, bloodbend or possess them meanwhile). It covers the Avatar State's cutscenes, the sanctuary
 * doors' cutscene and the blackout after the air trial. Kept in memory only: a cutscene never outlives a restart.
 */
public final class CutsceneGuard {
	/** Server tick at which each protected player's cutscene ends. */
	private static final Map<UUID, Long> UNTIL = new HashMap<>();

	private CutsceneGuard() {
	}

	/**
	 * {@code e} is in a cutscene for {@code ticks} from now (a longer one already running is kept). Mostly players;
	 * a creature caught in an elite move's cutscene is protected the same way (decision 119).
	 */
	public static void protect(LivingEntity e, int ticks) {
		if (!(e.level() instanceof ServerLevel level)) return;
		long end = level.getServer().getTickCount() + Math.max(1, ticks);
		UNTIL.merge(e.getUUID(), end, Math::max);
	}

	/** True while {@code e} is in a cutscene. */
	public static boolean isProtected(Entity e) {
		if (!(e instanceof LivingEntity) || !(e.level() instanceof ServerLevel level)) return false;
		Long until = UNTIL.get(e.getUUID());
		if (until == null) return false;
		if (until < level.getServer().getTickCount()) {
			UNTIL.remove(e.getUUID());
			return false;
		}
		return true;
	}

	/** Ticks of protection left (0 when none). */
	public static int left(LivingEntity e) {
		Long until = UNTIL.get(e.getUUID());
		if (until == null || !(e.level() instanceof ServerLevel level)) return 0;
		return (int) Math.max(0, until - level.getServer().getTickCount());
	}

	/** Ends the protection early (the cutscene was cut short on purpose, or its own blow lands). */
	public static void release(LivingEntity e) {
		UNTIL.remove(e.getUUID());
	}

	public static void forget(UUID id) {
		UNTIL.remove(id);
	}

	public static void clear() {
		UNTIL.clear();
	}
}
