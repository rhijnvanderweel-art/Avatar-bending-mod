package com.avatarbending.combat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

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

	/** {@code player} watches a cutscene for {@code ticks} from now (a longer one already running is kept). */
	public static void protect(ServerPlayer player, int ticks) {
		long end = player.level().getServer().getTickCount() + Math.max(1, ticks);
		UNTIL.merge(player.getUUID(), end, Math::max);
	}

	/** True while {@code e} is in a cutscene. */
	public static boolean isProtected(Entity e) {
		if (!(e instanceof ServerPlayer p)) return false;
		Long until = UNTIL.get(p.getUUID());
		if (until == null) return false;
		if (until < p.level().getServer().getTickCount()) {
			UNTIL.remove(p.getUUID());
			return false;
		}
		return true;
	}

	/** Ends the protection early (the cutscene was cut short on purpose). */
	public static void release(ServerPlayer player) {
		UNTIL.remove(player.getUUID());
	}

	public static void forget(UUID id) {
		UNTIL.remove(id);
	}

	public static void clear() {
		UNTIL.clear();
	}
}
