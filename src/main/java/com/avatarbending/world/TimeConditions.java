package com.avatarbending.world;

import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.MoonPhase;

import com.avatarbending.config.BendingConfig;

/**
 * Full moon and noon, from vanilla's own clock and moon phase. Debug commands can force either on.
 * Full moon = vanilla full-moon phase during the night. Noon = day time 6000 +- world.noonWindow. The Avatar State's
 * summoned moon and comet ({@link CelestialEvents}) count as full moon and noon while they last.
 */
public final class TimeConditions {
	public enum Override {
		AUTO, FORCE
	}

	private static Override moon = Override.AUTO;
	private static Override noon = Override.AUTO;

	private TimeConditions() {
	}

	public static void setMoon(Override o) {
		moon = o;
	}

	public static void setNoon(Override o) {
		noon = o;
	}

	public static Override moon() {
		return moon;
	}

	public static Override noon() {
		return noon;
	}

	public static long timeOfDay(Level level) {
		return Math.floorMod(level.getOverworldClockTime(), 24000L);
	}

	public static boolean isNight(Level level) {
		long t = timeOfDay(level);
		return t >= BendingConfig.get().l("world.nightStart") && t <= BendingConfig.get().l("world.nightEnd");
	}

	public static boolean isFullMoon(Level level) {
		if (moon == Override.FORCE || CelestialEvents.moonSummoned(level)) return true;
		MoonPhase phase = level.environmentAttributes().getDimensionValue(EnvironmentAttributes.MOON_PHASE);
		return phase == MoonPhase.FULL_MOON && isNight(level);
	}

	public static boolean isNoon(Level level) {
		if (noon == Override.FORCE || CelestialEvents.cometActive(level)) return true;
		long t = timeOfDay(level);
		return Math.abs(t - BendingConfig.get().l("world.noonCenterTime")) <= BendingConfig.get().l("world.noonWindow");
	}
}
