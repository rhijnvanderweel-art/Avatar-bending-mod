package com.avatarbending.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Velocity changes that reach the client too (players move client-side, so a plain setDeltaMovement is not enough). */
public final class Motion {
	private Motion() {
	}

	/** Replaces the entity's velocity. */
	public static void set(Entity e, Vec3 velocity) {
		e.setDeltaMovement(Vec3.ZERO);
		e.push(velocity); // push adds to the velocity and marks it for sync
	}

	/** Adds to the entity's velocity. */
	public static void add(Entity e, Vec3 velocity) {
		e.push(velocity);
	}
}
