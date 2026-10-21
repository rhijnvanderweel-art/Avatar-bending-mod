package com.avatarbending.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.config.BendingConfig;

/**
 * How an NPC uses each ability: its role (ranged attack, close combat, defence), the distances it is used at and how
 * long it is held, charged or how often it strikes. The abilities an NPC has come from the config whitelist
 * {@code npc.abilities.<variant>}; abilities without a profile here get one from their activation type.
 */
public final class NpcMoves {
	public enum Role {
		RANGED, MELEE, DEFENSE
	}

	public enum Use {
		/** Fires on start and ends by itself. */
		TAP,
		/** Tap, then a left click {@code useTicks} later (Boulder Throw: raise the boulder, then throw it). */
		TAP_THEN_CLICK,
		/** Held for {@code useTicks}, then released. */
		HOLD,
		/** Charged for {@code useTicks}, then released. */
		CHARGE,
		/** Toggled on; left clicks every {@code useTicks} while in reach; toggled off when the target is gone. */
		TOGGLE
	}

	/** {@code engage}: the distance the NPC fights from while this move is out (close-combat toggles). */
	public record Move(AbilityDef def, Role role, Use use, double minRange, double maxRange, int useTicks, double engage) {
	}

	private record Profile(Role role, Use use, double minRange, double maxRange, int useTicks, double engage) {
	}

	private static final Map<String, Profile> PROFILES = Map.ofEntries(
			Map.entry("air.gust", new Profile(Role.RANGED, Use.TAP, 2, 16, 0, 0)),
			Map.entry("air.vortex_beam", new Profile(Role.RANGED, Use.HOLD, 3, 10, 30, 0)),
			Map.entry("air.gale_slash", new Profile(Role.RANGED, Use.CHARGE, 3, 14, 18, 0)),
			Map.entry("water.tide_shield", new Profile(Role.DEFENSE, Use.HOLD, 0, 32, 30, 0)),
			Map.entry("water.water_whip", new Profile(Role.MELEE, Use.TOGGLE, 0, 6.5, 22, 4.5)),
			Map.entry("water.crashing_wave", new Profile(Role.RANGED, Use.CHARGE, 4, 14, 30, 0)),
			Map.entry("fire.fireball", new Profile(Role.RANGED, Use.TAP, 3, 18, 0, 0)),
			Map.entry("fire.flame_stream", new Profile(Role.RANGED, Use.HOLD, 2, 7, 35, 0)),
			Map.entry("fire.fire_daggers", new Profile(Role.MELEE, Use.TOGGLE, 0, 3.0, 10, 0)),
			Map.entry("earth.stone_wall", new Profile(Role.DEFENSE, Use.HOLD, 0, 32, 40, 0)),
			Map.entry("earth.boulder_throw", new Profile(Role.RANGED, Use.TAP_THEN_CLICK, 3, 16, 14, 0)),
			Map.entry("earth.stone_fists", new Profile(Role.MELEE, Use.TOGGLE, 0, 3.0, 9, 0)),
			// the shards orbit until clicked off: a toggle, fired from a distance
			Map.entry("water.frost_barrage", new Profile(Role.RANGED, Use.TOGGLE, 3, 16, 12, 8.0)),
			Map.entry("fire.flame_guard", new Profile(Role.DEFENSE, Use.TAP, 0, 32, 0, 0)),
			Map.entry("blood.puppet_master", new Profile(Role.RANGED, Use.TAP, 3, 14, 0, 0)),
			Map.entry("blood.disarm", new Profile(Role.RANGED, Use.TAP, 2, 12, 0, 0)),
			Map.entry("lightning.lightning_strike", new Profile(Role.RANGED, Use.CHARGE, 5, 26, 26, 0)));

	private NpcMoves() {
	}

	/**
	 * The moves of a variant, from the config whitelist (unknown ids are skipped, and sub-element abilities unless the
	 * variant knows that sub-element: Hama bloodbends, Iroh bends lightning).
	 */
	public static List<Move> of(NpcVariant variant) {
		List<Move> moves = new ArrayList<>();
		for (String id : BendingConfig.get().strings("npc.abilities." + variant.id())) {
			AbilityDef def = Abilities.byId(id);
			if (def == null || (def.isSub() && def.sub() != variant.sub()) || def.isPassive()
					|| def.activation() == AbilityDef.ActivationType.TRIGGER) {
				AvatarBending.LOGGER.warn("npc.abilities.{}: '{}' cannot be used by NPC benders", variant.id(), id);
				continue;
			}
			Profile p = PROFILES.getOrDefault(id, fallback(def));
			double engage = p.engage() > 0 ? p.engage() : BendingConfig.get().d("npc.meleeDistance");
			moves.add(new Move(def, p.role(), p.use(), p.minRange(), p.maxRange(), p.useTicks(), engage));
		}
		return moves;
	}

	private static Profile fallback(AbilityDef def) {
		return switch (def.activation()) {
			case HOLD -> new Profile(Role.RANGED, Use.HOLD, 2, 10, 30, 0);
			case CHARGE -> new Profile(Role.RANGED, Use.CHARGE, 3, 14, 20, 0);
			case TOGGLE -> new Profile(Role.MELEE, Use.TOGGLE, 0, 3.0, 12, 0);
			default -> new Profile(Role.RANGED, Use.TAP, 3, 14, 0, 0);
		};
	}
}
