package com.avatarbending.bender;

import net.minecraft.server.level.ServerPlayer;

/**
 * Testing switches per player, set with {@code /bending creative nostamina|nocooldowns} (decision 108): no stamina
 * spent (the bar stays full, so no burn-out from running empty) and no cooldowns. Kept in the player's bender stats, so
 * they survive relogs and deaths until switched off. NPC benders never have them.
 */
public final class TestModes {
	public static final String NO_STAMINA = "test.no_stamina";
	public static final String NO_COOLDOWNS = "test.no_cooldowns";

	private TestModes() {
	}

	public static boolean noStamina(Bender b) {
		return is(b.player(), NO_STAMINA);
	}

	public static boolean noCooldowns(Bender b) {
		return is(b.player(), NO_COOLDOWNS);
	}

	public static boolean is(ServerPlayer p, String mode) {
		return p != null && Benders.data(p).stat(mode) > 0;
	}

	public static void set(ServerPlayer p, String mode, boolean on) {
		Benders.data(p).setStat(mode, on ? 1 : 0);
		Benders.syncData(p);
		if (on && mode.equals(NO_COOLDOWNS)) Benders.runtime(p).clearCooldowns();
		if (on && mode.equals(NO_STAMINA)) Stamina.refill(new PlayerBender(p));
	}
}
