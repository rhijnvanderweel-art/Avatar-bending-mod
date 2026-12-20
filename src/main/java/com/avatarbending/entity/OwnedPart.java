package com.avatarbending.entity;

import net.minecraft.world.entity.Entity;

/**
 * A piece of a body someone has become (decision 126: the pieces of a Koizilla's body): their own bending passes through
 * it, so nobody hits themselves. Decision 138: an interface, so the shared effects need not know the piece's class.
 */
public interface OwnedPart {
	/** True if this piece is part of the body {@code owner} became. */
	boolean belongsTo(Entity owner);
}
