package com.avatarbending.spirit.wilds;

/**
 * The events of the spirit wilds' achievements (decision 128), fired through
 * {@link com.avatarbending.advancement.Achievements#fire}: part of the spirit wilds' extension (decision 138), so a jar
 * without the wilds holds neither the events nor the advancements they grant.
 */
public final class WildsAchievements {
	/** Fell into the spirit wilds under the bedrock. */
	public static final String SPIRIT_WILDS = "spirit_wilds";
	/** Decision 130: opened the seal of an element entrance. */
	public static final String ENTRANCE_OPENED = "entrance_opened";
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

	private WildsAchievements() {
	}
}
