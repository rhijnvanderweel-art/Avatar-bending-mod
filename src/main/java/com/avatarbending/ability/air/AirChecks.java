package com.avatarbending.ability.air;

import com.avatarbending.bender.Bender;

/** Start conditions shared by air abilities. Each returns a fail reason (message.avatarbending.fail.<id>) or null. */
final class AirChecks {
	private AirChecks() {
	}

	static String emptyHand(Bender b) {
		return b.entity().getMainHandItem().isEmpty() ? null : "empty_hand";
	}

	static String onGround(Bender b) {
		return b.entity().onGround() ? null : "on_ground";
	}
}
