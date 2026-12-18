package com.avatarbending.bender;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.entity.FakePlayer;

import net.minecraft.server.MinecraftServer;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Part of the CI smoke test (decision 136; the world test calls it in both editions), on a fake player: every element's
 * ability 1 is in slot 1 and free from the start; water's first two abilities stand where the owner asked for them
 * (decision 135): Water Whip is slot 1's tap and Tide Shield, ability 2, goes into slot 2 when it unlocks; a save from
 * before that (Tide Shield on slot 1, Water Whip in the fighting slots) is moved to this order when its player joins; and
 * vanilla experience gives a bender {@code exp.vanillaExpFactor} bending exp a point through the game's own
 * {@code giveExperiencePoints} (a fifth since decision 136: just a little), never more than {@code exp.vanillaExpCap} in
 * one stretch of game time, gives a non-bender nothing, and taking experience away takes no bending exp. And the Avatar
 * is a card on the element selection screen beside the four elements (decision 137: the only way to it in the classic
 * jars): a player without an element may pick it there, and a second pick changes nothing.
 */
public final class ProgressionTest {
	private ProgressionTest() {
	}

	public static void run(MinecraftServer server, List<String> problems) {
		FakePlayer p = FakePlayer.get(server.overworld(), new GameProfile(UUID.nameUUIDFromBytes("avatarbending:progression_test".getBytes()), "progression_test"));
		BenderData d = Benders.data(p);
		try {
			firstFree(p, d, problems);
			waterOrder(p, d, problems);
			oldSave(p, d, problems);
			vanillaExp(p, d, problems);
			avatarCard(p, d, problems);
		} finally {
			d.setElement(null);
			d.setExp(0);
		}
	}

	/** The selection screen's fifth card: a player with no element becomes the Avatar by it, once (decision 137). */
	private static void avatarCard(FakePlayer p, BenderData d, List<String> problems) {
		d.setElement(null);
		d.setExp(0);
		if (!ElementService.chooseFromScreen(p, Element.AVATAR) || d.element() != Element.AVATAR) {
			problems.add("progression: a player without an element could not pick the Avatar on the selection screen (" + d.element() + ")");
		} else if (ElementService.chooseFromScreen(p, Element.FIRE) || d.element() != Element.AVATAR) {
			problems.add("progression: a second pick on the selection screen changed the Avatar into " + d.element());
		}
	}

	/** A new bender of any element has its ability 1, in slot 1, with no bending exp at all. */
	private static void firstFree(FakePlayer p, BenderData d, List<String> problems) {
		for (Element e : Element.CLASSIC) {
			fresh(p, d, e, 0);
			AbilityDef first = Abilities.number(e, 1);
			if (first == null || !first.isBase()) {
				problems.add("progression: " + e.id() + "'s ability 1 (" + id(first) + ") is not in slot 1");
			} else if (!d.isUnlocked(first.id())) {
				problems.add("progression: a new " + e.id() + " bender does not have " + first.id() + " (ability 1 is free)");
			}
		}
	}

	/** Water: Water Whip on slot 1's tap from the start, Tide Shield into slot 2 once it unlocks. */
	private static void waterOrder(FakePlayer p, BenderData d, List<String> problems) {
		fresh(p, d, Element.WATER, 0);
		PlayerBender b = new PlayerBender(p);
		AbilityDef[] base = AbilityRunner.baseAbilities(b);
		if (base[0] != Abilities.WATER_WHIP) problems.add("progression: a waterbender's slot 1 (tap) is " + id(base[0]) + ", not Water Whip");
		if (base[1] != null) problems.add("progression: a waterbender's slot 1 has a hold ability as well: " + id(base[1]));
		if (Abilities.number(Element.WATER, 2) != Abilities.TIDE_SHIELD) problems.add("progression: water's ability 2 is " + id(Abilities.number(Element.WATER, 2)) + ", not Tide Shield");
		if (!d.isUnlocked(Abilities.WATER_WHIP.id())) problems.add("progression: a new waterbender does not have Water Whip");
		if (!d.isUnlocked(Abilities.WATER_SPOUT.id())) problems.add("progression: Water Spout does not come with waterbending");
		if (d.isUnlocked(Abilities.TIDE_SHIELD.id())) problems.add("progression: a new waterbender already has Tide Shield");
		double needed = Progression.threshold(Abilities.TIDE_SHIELD);
		d.setExp(needed);
		Progression.checkUnlocks(p, false);
		if (!d.isUnlocked(Abilities.TIDE_SHIELD.id())) problems.add("progression: Tide Shield did not unlock at " + needed + " bending exp");
		AbilityDef second = AbilityRunner.slotAbility(b, false, 1);
		if (second != Abilities.TIDE_SHIELD) problems.add("progression: slot 2 holds " + id(second) + " once Tide Shield is unlocked, not Tide Shield");
		if (d.layout().contains(Abilities.WATER_WHIP.id())) problems.add("progression: Water Whip is in a fighting slot as well as in slot 1");
	}

	/** A waterbender's save from before decision 135: Water Whip in slot 2, Deep Freeze in slot 3; Tide Shield was slot 1. */
	private static void oldSave(FakePlayer p, BenderData d, List<String> problems) {
		fresh(p, d, Element.WATER, Progression.threshold(Abilities.TIDE_SHIELD));
		d.unlocked().add(Abilities.DEEP_FREEZE.id());
		d.setSlot(1, Abilities.WATER_WHIP.id());
		d.setSlot(2, Abilities.DEEP_FREEZE.id());
		for (int k = 3; k < BenderData.SLOTS; k++) d.setSlot(k, "");
		d.setStat(Progression.MIGRATED, 0);
		Progression.migrate(p);
		List<String> layout = List.copyOf(d.layout());
		if (!Abilities.TIDE_SHIELD.id().equals(layout.get(1)) || !Abilities.DEEP_FREEZE.id().equals(layout.get(2)) || layout.contains(Abilities.WATER_WHIP.id())) {
			problems.add("progression: an old waterbender's save became " + layout + " (Tide Shield should take Water Whip's place in slot 2, Deep Freeze stay in slot 3)");
		}
		if (AbilityRunner.baseAbilities(new PlayerBender(p))[0] != Abilities.WATER_WHIP) problems.add("progression: an old waterbender's slot 1 is not Water Whip");
		if (!d.isUnlocked(Abilities.WATER_WHIP.id())) problems.add("progression: an old waterbender's save does not have Water Whip after the move");
		if (d.stat(Progression.MIGRATED) < 135) problems.add("progression: an old save was not marked as moved");
	}

	/**
	 * Vanilla experience: the factor for each point to a bender, no more than the cap in one stretch of game time (the
	 * dragon's 12,000 points), nothing taken away, nothing to a non-bender. The test runs within one tick, so all of it
	 * falls in one stretch.
	 */
	private static void vanillaExp(FakePlayer p, BenderData d, List<String> problems) {
		ConfigTree c = BendingConfig.get();
		double factor = c.d("exp.vanillaExpFactor");
		double cap = c.d("exp.vanillaExpCap") > 0 && c.l("exp.vanillaExpCapTicks") > 0 ? c.d("exp.vanillaExpCap") : Double.MAX_VALUE;
		fresh(p, d, Element.WATER, 0);
		d.setStat(Progression.VANILLA_WINDOW, -1); // nothing counted yet in this stretch of game time
		double before = d.exp();
		p.giveExperiencePoints(50);
		double got = d.exp() - before;
		double expected = Math.min(50 * factor, cap);
		if (Math.abs(got - expected) > 1e-6) problems.add("progression: 50 points of vanilla experience gave " + got + " bending exp, not " + expected);
		double had = d.exp();
		p.giveExperiencePoints(-30);
		if (Math.abs(d.exp() - had) > 1e-6) problems.add("progression: taking vanilla experience away changed bending exp from " + had + " to " + d.exp());
		p.giveExperiencePoints(12000);
		double total = d.exp() - before;
		expected = Math.min(12050 * factor, cap);
		if (Math.abs(total - expected) > 1e-6) problems.add("progression: 12,050 points of vanilla experience at once gave " + total + " bending exp, not " + expected + " (the cap)");
		d.setElement(null);
		d.setExp(0);
		p.giveExperiencePoints(50);
		if (d.exp() != 0) problems.add("progression: someone without an element got " + d.exp() + " bending exp from vanilla experience");
	}

	/** The fake player as a new bender of an element with this much bending exp. */
	private static void fresh(FakePlayer p, BenderData d, Element e, double exp) {
		d.setElement(e);
		d.setExp(exp);
		d.setStat(Progression.MIGRATED, 135);
		Progression.checkUnlocks(p, false);
	}

	private static String id(AbilityDef def) {
		return def == null ? "nothing" : def.id();
	}
}
