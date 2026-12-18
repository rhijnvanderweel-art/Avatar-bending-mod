package com.avatarbending;

/**
 * Which jar this is. The editions are built from the same code; each carries a marker this class looks for, and leaves
 * out some of the mod's data.
 * <ul>
 * <li><b>Lite</b> (decision 132, {@code -Plite}): everything except the Koizilla and the spirit wilds under the bedrock
 * (with all that belongs to them: the Fog of Lost Souls, Wan Shi Tong's library, Koh, the wild spirits, the element
 * entrances, the Potions of Spirit Passage and Peaceful, their achievements). The Spirit World of Tui and La stays. Its
 * data leaves out the spirit wilds' dimension and lands and those structures, advancements and recipes
 * ({@code lite/excludes.txt}, written by {@code tools/gen_lite.py}); the code switches off what would still reach a
 * player (the potions, the creative tabs' blocks, the Koizilla's command, key and form, Koh's secret before Tui and La).</li>
 * <li><b>Classic</b> (decision 137, {@code -Pclassic}, alone or with {@code -Plite}): everything except the trials of
 * the Avatar, so the Avatar is chosen on the element selection screen beside the four elements, as before round 27.
 * Its data leaves out the trials' dimension, rooms, layout, the Potion of Trials' recipe and the six trial achievements
 * ({@code classic/excludes.txt}, written by {@code tools/gen_classic.py}); the code keeps the potion out of the creative
 * tabs and refuses one brought from a world played with another jar.</li>
 * </ul>
 */
public final class Edition {
	private static final boolean LITE = Edition.class.getResource("/avatarbending_lite.marker") != null;
	private static final boolean CLASSIC = Edition.class.getResource("/avatarbending_classic.marker") != null;

	private Edition() {
	}

	/** True in the lite jars (no Koizilla, no spirit wilds). */
	public static boolean lite() {
		return LITE;
	}

	/** True in the classic jars (no trials of the Avatar: the Avatar is chosen on the selection screen only). */
	public static boolean classic() {
		return CLASSIC;
	}

	/** The jar's name, as players see it in the mod list ("Avatar Bending Classic Lite"). */
	public static String title() {
		return "Avatar Bending" + (CLASSIC ? " Classic" : "") + (LITE ? " Lite" : "");
	}
}
