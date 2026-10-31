package com.avatarbending.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/**
 * Sky events the Avatar State calls down (decision 109), per dimension and not saved (a restart ends them):
 * <ul>
 * <li>a <b>summoned full moon</b> (Moon Call): while it hangs in the sky it counts as a full moon for every water bender
 * there (full-moon abilities, bloodbending), day or night, until its caster dismisses it or its time runs out;</li>
 * <li>a <b>comet</b> (Comet Fall's impact): like Sozin's comet it empowers every fire bender in that world for a while:
 * it counts as noon and fire hits harder ({@code abilities.fire.comet_fall.boostDamageMultiplier}).</li>
 * </ul>
 * Clients are told every few seconds ({@code sky.moon} / {@code sky.comet} bursts), so players who arrive later see
 * the moon too.
 */
public final class CelestialEvents {
	private record Moon(UUID owner, long until) {
	}

	private static final Map<ResourceKey<Level>, Moon> MOONS = new HashMap<>();
	private static final Map<ResourceKey<Level>, Long> COMETS = new HashMap<>();

	private CelestialEvents() {
	}

	public static boolean moonSummoned(Level level) {
		Moon m = MOONS.get(level.dimension());
		return m != null && level.getGameTime() < m.until;
	}

	public static boolean moonOf(Level level, UUID owner) {
		Moon m = MOONS.get(level.dimension());
		return m != null && m.owner.equals(owner) && level.getGameTime() < m.until;
	}

	public static void summonMoon(ServerLevel level, UUID owner, int ticks) {
		MOONS.put(level.dimension(), new Moon(owner, level.getGameTime() + ticks));
		announce(level);
	}

	/**
	 * Sweeps the world's own clock forward to {@code target} (a time of day) over {@code ticks}, so the sun races down
	 * and night falls (decision 115: Moon Call turns it night). Nothing happens in a dimension without a day clock.
	 */
	public static void sweepToTime(ServerLevel level, long target, int ticks) {
		var clock = level.dimensionTypeRegistration().value().defaultClock();
		if (clock.isEmpty()) return;
		long now = TimeConditions.timeOfDay(level);
		long total = Math.floorMod(target - now, 24000L);
		if (total == 0) return;
		int steps = Math.max(1, ticks);
		long per = total / steps;
		long rest = total - per * steps;
		for (int k = 0; k < steps; k++) {
			long add = per + (k < rest ? 1 : 0);
			if (add <= 0) continue;
			Scheduler.later(k, () -> level.getServer().clockManager().addTicks(clock.get(), (int) add));
		}
	}

	public static void dismissMoon(ServerLevel level) {
		MOONS.remove(level.dimension());
		announce(level);
	}

	public static boolean cometActive(Level level) {
		Long until = COMETS.get(level.dimension());
		return until != null && level.getGameTime() < until;
	}

	public static void comet(ServerLevel level, int ticks) {
		COMETS.put(level.dimension(), level.getGameTime() + ticks);
		announce(level);
	}

	/** Every second: expired events go, and every 5 s the players of a level with an event are reminded of it. */
	public static void tick(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			long now = level.getGameTime();
			Moon m = MOONS.get(level.dimension());
			if (m != null && now >= m.until) {
				MOONS.remove(level.dimension());
				announce(level);
			}
			Long c = COMETS.get(level.dimension());
			if (c != null && now >= c) {
				COMETS.remove(level.dimension());
				announce(level);
			}
			if (now % 100 == 0 && (moonSummoned(level) || cometActive(level))) announce(level);
		}
	}

	/** Tells everyone in the level what hangs in its sky (scale 1 = there, 0 = gone; dir.x = seconds left). */
	public static void announce(ServerLevel level) {
		long now = level.getGameTime();
		Moon m = MOONS.get(level.dimension());
		Long c = COMETS.get(level.dimension());
		float moonLeft = m == null ? 0 : Math.max(0, (m.until - now) / 20f);
		float cometLeft = c == null ? 0 : Math.max(0, (c - now) / 20f);
		for (ServerPlayer p : level.players()) {
			Vec3 at = p.position();
			ServerNet.send(p, new Payloads.Fx("sky.moon", at.x, at.y, at.z, moonLeft, 0, 0, moonLeft > 0 ? 1 : 0, 0, 0));
			ServerNet.send(p, new Payloads.Fx("sky.comet", at.x, at.y, at.z, cometLeft, 0, 0, cometLeft > 0 ? 1 : 0, 0, 0));
		}
	}

	public static void clear() {
		MOONS.clear();
		COMETS.clear();
	}
}
