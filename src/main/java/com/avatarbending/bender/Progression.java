package com.avatarbending.bender;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/**
 * Bending exp and unlocking (see PLAN.md §6): exp is a running total that is never spent. A single-element bender
 * unlocks ability N when the total reaches threshold N; the avatar gets a slot to choose at each slot threshold.
 */
public final class Progression {
	/** Recent use times per player and ability, for diminishing returns on spam. Not saved. */
	private static final Map<UUID, Map<String, Deque<Long>>> RECENT = new HashMap<>();

	private Progression() {
	}

	// ------------------------------------------------------------------ exp

	/** Awards exp for an ability that actually fired. */
	public static void award(ServerPlayer player, AbilityDef def, float staminaCost, boolean hitSomething) {
		if (def.isSub() || def.isPassive()) return;
		ConfigTree c = BendingConfig.get();
		double base = Math.max(c.d("exp.minExpPerUse"), staminaCost * c.d("exp.expPerStamina"));
		if (hitSomething) base *= c.d("exp.hitBonus");
		base *= spamFactor(player, def.id(), player.level().getGameTime(), c);
		addExp(player, base, true);
	}

	/**
	 * Extra exp when an ability's projectile or effect hits something after the release frame already awarded the base
	 * amount (the hit bonus of {@link #award} for delayed hits).
	 */
	public static void awardHit(ServerPlayer player, AbilityDef def) {
		if (def == null || def.isSub() || def.isPassive()) return;
		ConfigTree c = BendingConfig.get();
		double base = Math.max(c.d("exp.minExpPerUse"), c.f(def.configSection() + ".staminaCost") * c.d("exp.expPerStamina"));
		addExp(player, base * Math.max(0, c.d("exp.hitBonus") - 1), true);
	}

	private static double spamFactor(ServerPlayer player, String id, long now, ConfigTree c) {
		Deque<Long> uses = RECENT.computeIfAbsent(player.getUUID(), u -> new HashMap<>()).computeIfAbsent(id, k -> new ArrayDeque<>());
		long window = c.l("exp.spamWindowTicks");
		while (!uses.isEmpty() && uses.peekFirst() < now - window) uses.pollFirst();
		double factor = Math.max(c.d("exp.spamMin"), Math.pow(c.d("exp.spamFactor"), uses.size()));
		uses.addLast(now);
		return factor;
	}

	public static void addExp(ServerPlayer player, double amount, boolean notify) {
		BenderData d = Benders.data(player);
		d.setExp(d.exp() + amount);
		checkUnlocks(player, notify);
		Benders.syncData(player);
	}

	public static void forget(UUID player) {
		RECENT.remove(player);
	}

	// ------------------------------------------------------------------ thresholds

	/** Exp needed for ability number {@code n} (1-based) of a single element, or MAX_VALUE if there is no such ability. */
	public static double threshold(Element element, int n) {
		int[] t = BendingConfig.get().ints("exp.thresholds." + element.id());
		return n >= 1 && n <= t.length ? t[n - 1] : Double.MAX_VALUE;
	}

	/** Exp needed to choose avatar slot {@code slot} (1-7). */
	public static double avatarSlotThreshold(int slot) {
		int[] t = BendingConfig.get().ints("exp.avatarSlotThresholds");
		return slot >= 1 && slot <= t.length ? t[slot - 1] : Double.MAX_VALUE;
	}

	/** Next exp milestone above the current total (for the skill tree), or -1 if everything is reached. */
	public static double nextThreshold(BenderData d) {
		Element e = d.element();
		if (e == null) return -1;
		double best = Double.MAX_VALUE;
		if (e == Element.AVATAR) {
			for (int s = 1; s <= BenderData.SLOTS; s++) {
				double t = avatarSlotThreshold(s);
				if (t > d.exp() && t < best) best = t;
			}
		} else {
			for (AbilityDef def : Abilities.ofElement(e)) {
				double t = threshold(e, def.number());
				if (t > d.exp() && t < best) best = t;
			}
		}
		return best == Double.MAX_VALUE ? -1 : best;
	}

	// ------------------------------------------------------------------ unlocking

	/** Unlocks everything the current exp allows. Sends toasts when {@code notify}. */
	public static void checkUnlocks(ServerPlayer player, boolean notify) {
		BenderData d = Benders.data(player);
		Element e = d.element();
		if (e == null) return;
		if (e == Element.AVATAR) {
			for (int slot = 2; slot <= BenderData.SLOTS; slot++) {
				String key = "avatar_slot_notified_" + slot;
				if (d.exp() >= avatarSlotThreshold(slot) && d.avatarChoice(slot) == null && d.stat(key) == 0) {
					d.setStat(key, 1);
					if (notify) ServerNet.send(player, new Payloads.Unlock("avatar_slot", Integer.toString(slot)));
				}
			}
		} else {
			for (AbilityDef def : Abilities.ofElement(e)) {
				if (!d.isUnlocked(def.id()) && d.exp() >= threshold(e, def.number())) {
					d.unlocked().add(def.id());
					autoPlace(d, def);
					if (notify && d.exp() > 0) ServerNet.send(player, new Payloads.Unlock("ability", def.id()));
				}
			}
		}
		fireUnlockAchievements(player, d);
	}

	/** Puts a newly unlocked slot ability into the first empty fighting slot. */
	public static void autoPlace(BenderData d, AbilityDef def) {
		if (def.isBase() || def.activation() == AbilityDef.ActivationType.TRIGGER || def.isPassive()) return;
		List<String> layout = d.layout();
		if (layout.contains(def.id())) return;
		for (int k = 1; k < layout.size(); k++) {
			if (layout.get(k).isEmpty()) {
				d.setSlot(k, def.id());
				return;
			}
		}
	}

	/** Avatar: lock in a slot choice. Returns a failure reason or null on success. */
	public static String chooseAvatarSlot(ServerPlayer player, int slot, String choice) {
		BenderData d = Benders.data(player);
		if (d.element() != Element.AVATAR) return "not_avatar";
		if (slot < 1 || slot > BenderData.SLOTS) return "bad_slot";
		if (d.avatarChoice(slot) != null) return "already_chosen";
		if (slot > 1 && d.avatarChoice(1) == null) return "choose_main_first";
		if (d.exp() < avatarSlotThreshold(slot)) return "not_enough_exp";
		if (slot == 1) {
			Element main;
			try {
				main = Element.byName(choice);
			} catch (IllegalArgumentException ex) {
				return "bad_choice";
			}
			if (main == Element.AVATAR) return "bad_choice";
			d.setAvatarChoice(1, main.id());
			// an advantage learned before (old saves) that the main element now gives anyway is not an extra one
			d.learnedAdvantages().removeIf(a -> a.owner() == main);
			for (AbilityDef base : Abilities.baseOf(main)) {
				if (base != null) d.unlocked().add(base.id());
			}
			AbilityDef trigger = Abilities.number(main, 1);
			if (trigger != null) d.unlocked().add(trigger.id());
		} else {
			AbilityDef def = Abilities.byId(choice);
			if (def == null || !Abilities.avatarOptions(slot).contains(def)) return "bad_choice";
			d.setAvatarChoice(slot, def.id());
			d.unlocked().add(def.id());
			if (d.layout().get(slot - 1).isEmpty()) d.setSlot(slot - 1, def.id());
			else autoPlace(d, def);
		}
		fireUnlockAchievements(player, d);
		Benders.syncData(player);
		Benders.refreshPublic(player);
		return null;
	}

	private static void fireUnlockAchievements(ServerPlayer player, BenderData d) {
		int count = d.unlocked().size();
		Achievements.fire(player, Achievements.UNLOCK_COUNT, count);
		if (isMaster(d)) Achievements.fire(player, Achievements.ELEMENT_MASTER);
	}

	/** Every ability of the element unlocked (for the avatar: all seven slots chosen). */
	public static boolean isMaster(BenderData d) {
		Element e = d.element();
		if (e == null) return false;
		if (e == Element.AVATAR) {
			for (int s = 1; s <= BenderData.SLOTS; s++) {
				if (d.avatarChoice(s) == null) return false;
			}
			return true;
		}
		for (AbilityDef def : Abilities.ofElement(e)) {
			if (!d.isUnlocked(def.id())) return false;
		}
		return true;
	}

	/** Stat: Fire Nation soldiers this player defeated (Iroh's lightning for the avatar, decision 115). */
	public static final String SOLDIERS_DEFEATED = "soldiers_defeated";

	/** The avatar's fire abilities: the two of a fire base slot plus every fire ability chosen for slots 2-7. */
	public static int avatarFireAbilities(BenderData d) {
		int n = d.mainElement() == Element.FIRE ? 2 : 0;
		for (int s = 2; s <= BenderData.SLOTS; s++) {
			String choice = d.avatarChoice(s);
			AbilityDef def = choice == null ? null : Abilities.byId(choice);
			if (def != null && def.element() == Element.FIRE) n++;
		}
		return n;
	}
}
