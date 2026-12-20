package com.avatarbending.ability;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.entity.LivingEntity;

/**
 * Entities that cannot bend right now because something holds them: frozen by Deep Freeze, controlled by Puppet
 * Master, stunned by a failed Redirect. Each kind is held and released on its own (a puppet can be frozen too). Server
 * side only; expiry by game time.
 */
public final class Restraints {
	/** In order of strength: {@link #kind} reports the strongest one that holds. */
	public enum Kind {
		FROZEN, PUPPETED, STUNNED
	}

	private static final Map<UUID, EnumMap<Kind, Long>> HOLDS = new HashMap<>();

	private Restraints() {
	}

	/** Holds {@code e} for at least {@code ticks} more (an existing longer hold of the same kind stays). */
	public static void restrain(LivingEntity e, Kind kind, int ticks) {
		if (com.avatarbending.extension.Extensions.unstoppable(e)) return; // nothing holds a Koizilla (decisions 126, 138)
		HOLDS.computeIfAbsent(e.getUUID(), u -> new EnumMap<>(Kind.class))
				.merge(kind, e.level().getGameTime() + ticks, Math::max);
	}

	/** The creature is gone (despawned, logged out): its holds go with it. */
	public static void forget(UUID id) {
		HOLDS.remove(id);
	}

	/** Ends one kind of hold; the others stay. */
	public static void release(LivingEntity e, Kind kind) {
		EnumMap<Kind, Long> holds = HOLDS.get(e.getUUID());
		if (holds == null) return;
		holds.remove(kind);
		if (holds.isEmpty()) HOLDS.remove(e.getUUID());
	}

	public static boolean isRestrained(LivingEntity e) {
		return kind(e) != null;
	}

	public static boolean is(LivingEntity e, Kind kind) {
		EnumMap<Kind, Long> holds = HOLDS.get(e.getUUID());
		Long until = holds == null ? null : holds.get(kind);
		return until != null && e.level().getGameTime() < until;
	}

	/** The strongest hold on {@code e} right now, or null. */
	public static Kind kind(LivingEntity e) {
		EnumMap<Kind, Long> holds = HOLDS.get(e.getUUID());
		if (holds == null) return null;
		long now = e.level().getGameTime();
		holds.values().removeIf(until -> now >= until);
		if (holds.isEmpty()) {
			HOLDS.remove(e.getUUID());
			return null;
		}
		return holds.keySet().iterator().next();
	}

	public static void clear() {
		HOLDS.clear();
	}
}
