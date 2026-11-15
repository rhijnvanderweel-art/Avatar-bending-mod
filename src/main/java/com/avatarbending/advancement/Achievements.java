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
}
