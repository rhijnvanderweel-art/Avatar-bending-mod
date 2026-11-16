package com.avatarbending.bender;

import net.minecraft.server.level.ServerPlayer;

/**
 * Testing switches per player, set with {@code /bending creative nostamina|nocooldowns|avatarstate} (decisions 108,
 * 111): no stamina spent (the bar stays full, so no burn-out from running empty), no cooldowns, and the endless Avatar
 * State (the state never ends, its power never runs out, and there is no stamina, no cooldown and no burn-out). Kept in
 * the player's bender stats, so they survive relogs and deaths until switched off. NPC benders never have them.
 */
public final class TestModes {
	public static final String NO_STAMINA = "test.no_stamina";
	public static final String NO_COOLDOWNS = "test.no_cooldowns";
	public static final String ENDLESS_AVATAR_STATE = "test.endless_avatar_state";

	private TestModes() {
	}

	public static boolean noStamina(Bender b) {
		return is(b.player(), NO_STAMINA) || is(b.player(), ENDLESS_AVATAR_STATE);
	}

	public static boolean noCooldowns(Bender b) {
		return is(b.player(), NO_COOLDOWNS) || is(b.player(), ENDLESS_AVATAR_STATE);
	}

	/** The endless Avatar State: also no burn-out of any kind. */
	public static boolean endlessAvatarState(net.minecraft.world.entity.LivingEntity e) {
		return e instanceof ServerPlayer p && is(p, ENDLESS_AVATAR_STATE);
	}

	public static boolean is(ServerPlayer p, String mode) {
		return p != null && Benders.data(p).stat(mode) > 0;
	}

	public static void set(ServerPlayer p, String mode, boolean on) {
		Benders.data(p).setStat(mode, on ? 1 : 0);
		Benders.syncData(p);
		if (on && !mode.equals(NO_STAMINA)) Benders.runtime(p).clearCooldowns();
		if (on && !mode.equals(NO_COOLDOWNS)) Stamina.refill(new PlayerBender(p));
	}
}
