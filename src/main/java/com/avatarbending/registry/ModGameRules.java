package com.avatarbending.registry;

import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;

import net.minecraft.world.level.gamerules.GameRule;

import com.avatarbending.AvatarBending;

/** The game rule {@code avatarbending:do_burn_out} (default true): whether running out of stamina burns a bender out. */
public final class ModGameRules {
	/** {@code /gamerule avatarbending:do_burn_out true|false} turns the burn-out feature on or off. */
	public static final GameRule<Boolean> DO_BURN_OUT = GameRuleBuilder.forBoolean(true)
			.buildAndRegister(AvatarBending.id("do_burn_out"));

	private ModGameRules() {
	}

	public static void init() {
	}
}
