package com.avatarbending.advancement;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.AvatarBending;

/** Event names fired into the {@link BendingTrigger}; the advancement JSON files match on these names. */
public final class Achievements {
	public static final BendingTrigger TRIGGER = Registry.register(BuiltInRegistries.TRIGGER_TYPES,
			AvatarBending.id("bending"), new BendingTrigger());

	public static final String CHOOSE_ELEMENT = "choose_element";
	public static final String CHOOSE_AVATAR = "choose_avatar";
	public static final String FIGHTING_MODE = "fighting_mode";
	public static final String FIRST_BEND = "first_bend";
	public static final String STAMINA_EMPTY = "stamina_empty";
	public static final String ARMOR_HIT = "armor_hit";
	public static final String DEFEAT_BENDER = "defeat_bender";
	public static final String OUTNUMBERED = "outnumbered";
	public static final String UNLOCK_COUNT = "unlock_count";
	public static final String ELEMENT_MASTER = "element_master";
	public static final String SCOOTER_DISTANCE = "scooter_distance";
	public static final String DEEP_FREEZE = "deep_freeze";
	public static final String FIREBALL_IGNITE = "fireball_ignite";
	public static final String PILLAR_HEIGHT = "pillar_height";
	public static final String SCROLL_LEARNED = "scroll_learned";
	public static final String NOON_BLAST = "noon_blast";
	public static final String FULL_MOON_USE = "full_moon_use";
	public static final String SPIRIT_WORLD = "spirit_world";
	/** Decision 128: fell into the spirit wilds under the bedrock. */
	public static final String SPIRIT_WILDS = "spirit_wilds";
	/** Decision 130: opened the seal of an element entrance. */
	public static final String ENTRANCE_OPENED = "entrance_opened";
	public static final String FAIR_TRADE = "fair_trade";
	public static final String AVATAR_STATE = "avatar_state";
	public static final String BLUE_FIRE = "blue_fire";
	public static final String LIGHTNING_LEARNED = "lightning_learned";
	public static final String PUPPET_MOB = "puppet_mob";
	/** Value: how many elements' full potential the avatar knows (decision 115). */
	public static final String FULL_POTENTIAL = "full_potential";
	public static final String BLUE_FIRE_REFUSED = "blue_fire_refused";
	// decision 128: the spirit wilds, Wan Shi Tong's library and Koh
	public static final String WAN_SHI_TONG = "wan_shi_tong";
	public static final String CARRIED_OUT = "carried_out";
	public static final String LIBRARY_THIEF = "library_thief";
	public static final String FOG_POSSESSED = "fog_possessed";
	public static final String FOG_CALMED = "fog_calmed";
	public static final String KOH_MET = "koh_met";
	public static final String KOH_FACE_TAKEN = "koh_face_taken";
	public static final String KOH_UNMOVED = "koh_unmoved";
	public static final String KOH_DEFEATED = "koh_defeated";
	public static final String KOH_SECRET = "koh_secret";
	public static final String SPIRIT_SLAIN = "spirit_slain";
	public static final String BEAM_CLASH = "beam_clash";
	public static final String BEAM_CLASH_WON = "beam_clash_won";
	public static final String LAST_STAND = "last_stand";
	public static final String KOIZILLA = "koizilla";
	public static final String FIRE_JET_CRASH = "fire_jet_crash";
	/** "avatar_move" with how many of the ten state moves were used, and "avatar_move.<move>" for each. */
	public static final String AVATAR_MOVE = "avatar_move";
	public static final String ALL_ACHIEVEMENTS = "all_achievements";
	/** Decision 135: the Potion of Trials drunk; "trial_passed.<trial>" for each trial passed; all four passed. */
	public static final String TRIALS_BEGIN = "trials_entered";
	public static final String TRIAL_PASSED = "trial_passed";
	public static final String AVATAR_REBORN = "trials_avatar";
	/** The Avatar State's ten moves (decision 109), in a fixed order for the bit mask of those used. */
	private static final java.util.List<String> STATE_MOVES = java.util.List.of("air.sky_maelstrom", "air.gale_cannon", "water.oceans_wrath",
			"fire.phoenix_dive", "fire.comet_fall", "earth.titan_wall", "earth.earthen_moon", "blood.blood_frenzy", "blood.moon_call",
			"lightning.sky_splitter");
	private static final String STATE_MOVES_USED = "avatar_moves_used";

	private Achievements() {
	}

	public static void init() {
	}

	public static void fire(ServerPlayer player, String event) {
		fire(player, event, 1.0);
	}

	public static void fire(ServerPlayer player, String event, double value) {
		if (player != null) TRIGGER.trigger(player, event, value);
	}

	/** A move done for real: if it is one of the Avatar State's own moves, done in the state, it counts (decision 128). */
	public static void stateMove(ServerPlayer player, String abilityId) {
		int i = STATE_MOVES.indexOf(abilityId);
		if (i < 0 || !com.avatarbending.ability.avatar.AvatarState.active(player)) return;
		var data = com.avatarbending.bender.Benders.data(player);
		int mask = (int) data.stat(STATE_MOVES_USED) | (1 << i);
		data.setStat(STATE_MOVES_USED, mask);
		fire(player, AVATAR_MOVE + "." + abilityId.substring(abilityId.indexOf('.') + 1));
		fire(player, AVATAR_MOVE, Integer.bitCount(mask));
	}

	/**
	 * Every few seconds: whoever has every other achievement of the Bending tab gets the last one (decision 128,
	 * "Avatar of Achievements").
	 */
	public static void checkAll(net.minecraft.server.MinecraftServer server) {
		if (server.getTickCount() % 100 != 37) return;
		var all = server.getAdvancements().getAllAdvancements();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			boolean done = true;
			int count = 0;
			for (var holder : all) {
				var id = holder.id();
				if (!id.getNamespace().equals(AvatarBending.MOD_ID) || !id.getPath().startsWith("bending/") || id.getPath().endsWith("/every_achievement")) continue;
				count++;
				if (!p.getAdvancements().getOrStartProgress(holder).isDone()) {
					done = false;
					break;
				}
			}
			if (done && count > 0) fire(p, ALL_ACHIEVEMENTS);
		}
	}
}
