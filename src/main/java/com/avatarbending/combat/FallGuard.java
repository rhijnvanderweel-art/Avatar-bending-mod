package com.avatarbending.combat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.entity.LivingEntity;

/**
 * "No fall damage until you land": Air Scooter, being launched by your own Twister, the end of Sky Tempest. The next
 * fall damage within the time window is cancelled and uses up the guard.
 */
public final class FallGuard {
	private static final Map<UUID, Long> UNTIL = new HashMap<>();

	private FallGuard() {
	}

	public static void grant(LivingEntity e, int ticks) {
		UNTIL.merge(e.getUUID(), e.level().getGameTime() + ticks, Math::max);
		e.resetFallDistance();
	}

	/** True (and the guard is used up) if this entity's fall damage should be cancelled now. */
	public static boolean consume(LivingEntity e) {
		Long until = UNTIL.remove(e.getUUID());
		return until != null && until >= e.level().getGameTime();
	}

	public static void forget(UUID id) {
		UNTIL.remove(id);
	}

	public static void clear() {
		UNTIL.clear();
	}
}
