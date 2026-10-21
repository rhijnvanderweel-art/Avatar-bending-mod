package com.avatarbending.npc;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;

import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.SpiritFish;

/**
 * How much harm a player has done (decision 104): points for killing those who did them no harm (villagers and
 * traders, golems, someone's pet, other players, the peaceful Water Tribe, Iroh, Tui and La) and a little for every
 * other bender, fading by {@code evil.decayPerDay} each game day. Iroh reads it: calm (talks and may give his scroll),
 * wary (talks, keeps the scroll) or evil (attacks). Saved in the player's bending data (stats), kept on death.
 */
public final class EvilMeter {
	public enum Band {
		CALM, WARY, EVIL
	}

	private static final String POINTS = "evil_points";
	/** 1 + the game day the points were last brought up to date. */
	private static final String DAY = "evil_day";

	private EvilMeter() {
	}

	public static double points(ServerPlayer p) {
		BenderData d = Benders.data(p);
		decay(p, d);
		return d.stat(POINTS);
	}

	public static Band band(ServerPlayer p) {
		ConfigTree c = BendingConfig.get();
		double v = points(p);
		if (v >= c.d("evil.irohHostile")) return Band.EVIL;
		if (v >= c.d("evil.irohWary")) return Band.WARY;
		return Band.CALM;
	}

	public static void set(ServerPlayer p, double value) {
		BenderData d = Benders.data(p);
		decay(p, d);
		d.setStat(POINTS, Math.max(0, value));
	}

	private static void add(ServerPlayer p, double value) {
		if (value <= 0) return;
		BenderData d = Benders.data(p);
		decay(p, d);
		d.setStat(POINTS, d.stat(POINTS) + value);
	}

	private static void decay(ServerPlayer p, BenderData d) {
		long day = p.level().getGameTime() / 24000L + 1;
		long last = (long) d.stat(DAY);
		if (last <= 0) {
			d.setStat(DAY, day);
			return;
		}
		if (day <= last) return;
		double fade = (day - last) * BendingConfig.get().d("evil.decayPerDay");
		d.setStat(POINTS, Math.max(0, d.stat(POINTS) - fade));
		d.setStat(DAY, day);
	}

	/** A player killed something: how bad was it? */
	public static void onKill(ServerPlayer killer, LivingEntity victim) {
		if (victim == killer) return;
		ConfigTree c = BendingConfig.get();
		double points = 0;
		// by id: the vanilla field names of entity types moved around between versions
		String type = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
		if (victim instanceof BenderNpc npc) {
			points = switch (npc.variant()) {
				case HAMA -> 0;
				case IROH -> c.d("evil.iroh");
				case TRIBE -> c.d("evil.peacefulBender");
				default -> c.d("evil.hostileBender");
			};
		} else if (victim instanceof ServerPlayer) {
			points = c.d("evil.player");
		} else if (type.equals("minecraft:villager") || type.equals("minecraft:wandering_trader")) {
			points = c.d("evil.villager");
		} else if (type.equals("minecraft:iron_golem") || type.equals("minecraft:snow_golem")) {
			points = c.d("evil.golem");
		} else if (victim instanceof SpiritFish) {
			points = c.d("evil.spiritFish");
		} else if (victim instanceof OwnableEntity pet && pet.getOwnerReference() != null) {
			points = c.d("evil.pet");
		}
		add(killer, points);
	}
}
