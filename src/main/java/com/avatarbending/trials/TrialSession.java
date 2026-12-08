package com.avatarbending.trials;

/**
 * One trial being played by one player (decision 135): {@link AirTrial}, {@link WaterTrial}, {@link EarthTrial} or
 * {@link FireTrial}. Not saved: logging out, dying or leaving ends it, and the player starts again from the trials hall.
 */
interface TrialSession {
	/** "air", "water", "earth" or "fire". */
	String trial();

	/** Every server tick while its player is in it. */
	void tick();

	/** Takes away whatever the trial put into the world (the air course, the fire grid's flames); the caller moves the player. */
	void end();
}
