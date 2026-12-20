package com.avatarbending.combat;

/**
 * A creature the mod fights as a boss without being one of its benders (decision 129: Koh): a beam hurts it as much as
 * it hurts Hama or Iroh ({@code combat.beams.vsBoss}), and bending hits it plainly, as it hits the mod's own people
 * (no {@code combat.mobs} multiplier). Decision 138: a marker, so the damage rules need not know the creature's class.
 */
public interface Boss {
}
