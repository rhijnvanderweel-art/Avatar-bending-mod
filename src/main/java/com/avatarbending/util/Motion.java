package com.avatarbending.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Velocity changes that reach every client, the moved player's own included. Players move client-side: a plain
 * {@code push} only tells the players watching (vanilla's {@code needsSync}); {@code syncVelocity} (what a hit sets)
 * also sends the new velocity to the player themselves.
 */
public final class Motion {
	private Motion() {
	}

	/** Replaces the entity's velocity. */
	public static void set(Entity e, Vec3 velocity) {
		e.setDeltaMovement(Vec3.ZERO);
		add(e, velocity);
	}

	/** Adds to the entity's velocity. */
	public static void add(Entity e, Vec3 velocity) {
		e.push(velocity);
		e.syncVelocity = true;
	}
}
