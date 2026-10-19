package com.avatarbending.ability;

/** Why a running ability ended. Every reason runs the same cleanup (loops stop, visuals clear, entities removed). */
public enum EndReason {
	FINISHED, RELEASED, TOGGLED_OFF, NO_STAMINA, BURN_OUT, DEATH, LOGOUT, LEFT_FIGHTING, INTERRUPTED, ELEMENT_CHANGED,
	RESTRAINED, REPLACED, DEBUG;

	/** Ends caused by something going wrong (as opposed to the bender choosing to stop). */
	public boolean forced() {
		return this != FINISHED && this != RELEASED && this != TOGGLED_OFF;
	}
}
