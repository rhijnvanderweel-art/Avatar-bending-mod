package com.avatarbending.client.sound;

import com.google.gson.JsonPrimitive;

import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;

import com.avatarbending.config.BendingConfig;

/**
 * The mod's own volume ({@code client.masterVolume} in the config). It multiplies every sound whose event id is in the
 * avatarbending namespace (see AbstractSoundInstanceMixin), on top of the vanilla category sliders. It is shown as an
 * extra "Avatar Bending" slider in the vanilla Music & Sounds screen and in the skill tree's settings tab.
 */
public final class BendingVolume {
	public static final String PATH = "client.masterVolume";

	private BendingVolume() {
	}

	public static float get() {
		return (float) Math.clamp(BendingConfig.local().d(PATH), 0.0, 1.0);
	}

	public static void set(double value) {
		BendingConfig.setLocal(PATH, new JsonPrimitive(Math.round(Math.clamp(value, 0.0, 1.0) * 100) / 100.0));
	}

	public static Component label(Component caption, double value) {
		return Options.genericValueLabel(caption, Component.literal(Math.round(value * 100) + "%"));
	}

	/** A fresh option for the vanilla sound screen (created each time the screen opens, from the current value). */
	public static OptionInstance<Double> option() {
		return new OptionInstance<>("options.avatarbending.volume", OptionInstance.noTooltip(), BendingVolume::label,
				OptionInstance.UnitDouble.INSTANCE, (double) get(), value -> set(value));
	}
}
