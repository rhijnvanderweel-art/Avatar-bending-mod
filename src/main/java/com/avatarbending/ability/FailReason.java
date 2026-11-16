package com.avatarbending.ability;

import java.util.Locale;

/** Why an ability did not start. The client shows {@code message.avatarbending.fail.<id>} and plays {@code fail.<id>}. */
public enum FailReason {
	NO_ELEMENT, LOCKED, NOT_FIGHTING, BURN_OUT, RESTRAINED, EXCLUSIVE, COOLDOWN, STAMINA, NO_WATER, CONDITION, NOT_IMPLEMENTED;

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}
}
