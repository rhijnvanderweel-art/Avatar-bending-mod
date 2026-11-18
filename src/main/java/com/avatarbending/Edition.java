package com.avatarbending;

/**
 * Which jar this is (decision 132): the full mod, or the lite edition the owner asked for, which has everything except
 * the Koizilla and the spirit wilds under the bedrock (with all that belongs to them: the Fog of Lost Souls, Wan Shi
 * Tong's library, Koh, the wild spirits, the element entrances, the Potions of Spirit Passage and Peaceful, their
 * achievements). The Spirit World of Tui and La stays. The lite jar is built from the same code with {@code -Plite}:
 * its data leaves out the spirit wilds' dimension and lands and those structures, advancements and recipes
 * ({@code lite/excludes.txt}, written by {@code tools/gen_lite.py}), and it carries the marker this class looks for;
 * the code switches off what would still reach a player (the potions, the creative tabs' blocks, the Koizilla's command,
 * key and form, Koh's secret before Tui and La).
 */
public final class Edition {
	private static final boolean LITE = Edition.class.getResource("/avatarbending_lite.marker") != null;

	private Edition() {
	}

	/** True in the lite jar (no Koizilla, no spirit wilds). */
	public static boolean lite() {
		return LITE;
	}
}
