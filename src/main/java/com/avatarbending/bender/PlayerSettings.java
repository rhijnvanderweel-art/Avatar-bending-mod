package com.avatarbending.bender;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.advancement.Achievements;
import com.avatarbending.sound.BendingSounds;

/**
 * Per-player settings the client asks for (decision 115), kept in the bender data so they follow the player to any
 * computer: giving up blue fire for good ("Ungrateful with a Blessing"), and the fighting hotbar's control scheme.
 */
public final class PlayerSettings {
	/** Stat: blue fire was given up; it never comes back, not even with a new fire roll. */
	public static final String BLUE_FIRE_REFUSED = "blue_fire_refused";
	/** Stat: 1 = abilities on the number keys (new scheme), 0 = scroll to select and right click (old scheme). */
	public static final String HOTBAR_KEYS = "hotbar_keys";
	/** Stat: the scheme was chosen once (the element screen asks only the first time). */
	public static final String HOTBAR_CHOSEN = "hotbar_scheme_chosen";

	/** Settings an extension adds (decision 138: the Koizilla's key), by key. */
	private static final Map<String, BiConsumer<ServerPlayer, String>> EXTRA = new HashMap<>();

	private PlayerSettings() {
	}

	/** Lets an extension handle a setting of its own (decision 138). */
	public static void register(String key, BiConsumer<ServerPlayer, String> handler) {
		EXTRA.put(key, handler);
	}

	public static void apply(ServerPlayer p, String key, String value) {
		BenderData d = Benders.data(p);
		BiConsumer<ServerPlayer, String> extra = EXTRA.get(key);
		if (extra != null) {
			extra.accept(p, value);
			return;
		}
		switch (key) {
			case "refuse_blue_fire" -> {
				if (!d.blueFire()) return;
				d.setStat(BLUE_FIRE_REFUSED, 1);
				ElementService.setBlueFire(p, false);
				p.sendSystemMessage(Component.translatable("message.avatarbending.blue_fire_refused"));
				BendingSounds.play(p, "status.burnout_end");
				Achievements.fire(p, Achievements.BLUE_FIRE_REFUSED);
			}
			case "hotbar_scheme" -> {
				d.setStat(HOTBAR_KEYS, "keys".equals(value) ? 1 : 0);
				d.setStat(HOTBAR_CHOSEN, 1);
				Benders.syncData(p);
			}
			// earth's seismic sense (decision 115): held on and off, and who it shows
			case "seismic" -> com.avatarbending.ability.earth.SeismicSense.setActive(p, "on".equals(value));
			case "seismic_off" -> {
				int bar = value.lastIndexOf('|');
				if (bar > 0) com.avatarbending.ability.earth.SeismicSense.toggle(p, value.substring(0, bar), value.endsWith("|1"));
			}
			default -> {
			}
		}
	}

	/** True if the player bends with the number keys (new scheme). */
	public static boolean numberKeys(BenderData d) {
		return d.stat(HOTBAR_KEYS) > 0;
	}
}
