package com.avatarbending.ability;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.avatar.AvatarMoves;
import com.avatarbending.ability.koizilla.Koizilla;
import com.avatarbending.bender.Advantage;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.bender.Stamina;
import com.avatarbending.bender.SubElement;
import com.avatarbending.bender.TestModes;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.item.WindStaffItem;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.registry.ModEffects;
import com.avatarbending.registry.ModGameRules;
import com.avatarbending.water.WaterSources;
import com.avatarbending.world.TimeConditions;

/**
 * Server-side driver of all abilities for every bender (players from input packets, NPCs from AI). It resolves which
 * ability an input means, runs the shared checks in a fixed order, starts and ticks running abilities, and ends them
 * cleanly on death, logout, stamina loss, burn-out or leaving fighting mode.
 */
public final class AbilityRunner {
	private static final Map<UUID, Session> SESSIONS = new HashMap<>();

	private static final class Session {
		final Bender bender;
		final Map<String, ActiveAbility> active = new LinkedHashMap<>();
		/** Base slot press waiting to become a tap or a hold. */
		long pendingSince = -1;
		AbilityDef pendingTap;
		AbilityDef pendingHold;
		long lastFailFeedback = -1000;

		Session(Bender bender) {
			this.bender = bender;
		}
	}

	private AbilityRunner() {
	}

	private static Session session(Bender b) {
		Session s = SESSIONS.get(b.entity().getUUID());
		if (s != null && s.bender.entity() != b.entity()) {
			// Same UUID, new entity object (respawn or dimension change): the old session belongs to a dead entity.
			endSession(s, EndReason.LOGOUT);
			s = null;
		}
		if (s == null) {
			s = new Session(b);
			SESSIONS.put(b.entity().getUUID(), s);
		}
		return s;
	}

	// ================================================================== queries

	public static boolean isActive(Bender b, String abilityId) {
		Session s = SESSIONS.get(b.entity().getUUID());
		return s != null && s.active.containsKey(abilityId);
	}

	public static ActiveAbility active(Bender b, String abilityId) {
		Session s = SESSIONS.get(b.entity().getUUID());
		return s == null ? null : s.active.get(abilityId);
	}

	public static List<ActiveAbility> allActive(LivingEntity entity) {
		Session s = SESSIONS.get(entity.getUUID());
		return s == null ? List.of() : List.copyOf(s.active.values());
	}

	/** The base slot abilities [tap, hold] of a bender (avatar: of the main element). */
	public static AbilityDef[] baseAbilities(Bender b) {
		Element e = b.isAvatar() ? b.mainElement() : b.element();
		return e == null ? new AbilityDef[2] : Abilities.baseOf(e);
	}

	/** The ability in fighting slot {@code slot} (1-6) or sub slot (0-1). */
	public static AbilityDef slotAbility(Bender b, boolean sub, int slot) {
		if (sub) {
			SubElement se = subElementOf(b);
			if (se == null) return null;
			List<AbilityDef> list = Abilities.ofSub(se);
			return slot >= 0 && slot < list.size() ? list.get(slot) : null;
		}
		ServerPlayer p = b.player();
		if (p == null || slot <= 0 || slot >= BenderData.SLOTS) return null;
		String id = Benders.data(p).layout().get(slot);
		return id.isEmpty() ? null : Abilities.byId(id);
	}

	/** The sub-element a bender can use: lightning for fire benders, blood for water benders and traded avatars. */
	public static SubElement subElementOf(Bender b) {
		for (SubElement s : SubElement.values()) {
			if (b.hasSub(s)) return s;
		}
		return null;
	}

	// ================================================================== input

	public static void handleInput(Bender b, InputAction action, boolean sub, int slot, boolean sneaking) {
		Bender previous = Fx.swapSource(b);
		try {
			input(b, action, sub, slot, sneaking);
		} finally {
			Fx.swapSource(previous);
		}
	}

	private static void input(Bender b, InputAction action, boolean sub, int slot, boolean sneaking) {
		Session s = session(b);
		switch (action) {
			case SNEAK, JUMP, SCROLL_UP, SCROLL_DOWN -> forwardToAll(s, action);
			case DOUBLE_JUMP -> {
				forwardToAll(s, action);
				if (b.fighting()) startTriggers(b, s);
			}
			case RIGHT_PRESS -> {
				if (!b.fighting()) return;
				// decision 130: on an element entrance's seal, looking straight up, the first slot opens the seal instead
				if (!sub && slot == 0 && b.player() != null && com.avatarbending.world.entrance.Entrances.tryOpen(b.player(), b)) return;
				// a Koizilla's slots 1-4 are its own four moves, whatever the layout holds (decision 126)
				if (Koizilla.involved(b.entity())) {
					pressKoizilla(b, s, sub, slot, sneaking);
					return;
				}
				// the wind staff: gliding, right click boosts (GliderInput sends its own GlideBoost, decision 121); on the
				// ground, the base slot slashes instead of Gust
				if (b.player() != null && WindStaffItem.gliding(b.player())) return;
				if (!sub && slot == 0 && b.player() != null && WindStaffItem.weaponMode(b.player())) {
					tryStart(b, Abilities.STAFF_SLASH);
					return;
				}
				if (!sub && slot == 0) {
					// in the Avatar State the base slot is one state move, tap or hold (decision 109), once its element's
					// full potential is learned (decision 115)
					AbilityDef[] base = baseAbilities(b);
					AbilityDef move = AvatarMoves.active(b) ? AvatarMoves.resolve(b, base[0] != null ? base[0] : base[1]) : null;
					if (move != null && Abilities.isAvatarMove(move)) pressSlot(b, s, move, sneaking);
					else pressBase(b, s, sneaking);
				} else pressSlot(b, s, AvatarMoves.resolve(b, slotAbility(b, sub, slot)), sneaking);
			}
			case RIGHT_RELEASE -> releaseRight(b, s);
			case LEFT_PRESS, LEFT_RELEASE -> {
				for (ActiveAbility a : new ArrayList<>(s.active.values())) {
					if (a.wantsLeftClick()) a.input(action);
				}
			}
		}
	}

	/** A slot pressed by a Koizilla: slot 1 strikes with the fists (they are always out), 2-4 start the other moves. */
	private static void pressKoizilla(Bender b, Session s, boolean sub, int slot, boolean sneaking) {
		List<AbilityDef> moves = Abilities.koizillaMoves();
		if (sub || slot < 0 || slot >= moves.size() || !Koizilla.inForm(b.entity())) return;
		AbilityDef def = moves.get(slot);
		if (def == Abilities.KOI_FISTS) {
			ActiveAbility fists = s.active.get(def.id());
			if (fists != null) fists.input(InputAction.RIGHT_PRESS);
			cleanup(s);
			return;
		}
		pressSlot(b, s, def, sneaking);
	}

	private static void pressBase(Bender b, Session s, boolean sneaking) {
		AbilityDef[] base = baseAbilities(b);
		AbilityDef tap = usable(b, base[0]) ? base[0] : null;
		AbilityDef hold = usable(b, base[1]) ? base[1] : null;
		// decision 135: a toggle in the base slot (water's Water Whip) is switched on and off as in any other slot
		if (tap != null && tap.activation() == AbilityDef.ActivationType.TOGGLE && (hold == null || s.active.containsKey(tap.id()))) {
			pressSlot(b, s, tap, sneaking);
			return;
		}
		if (tap != null && hold != null) {
			s.pendingSince = b.now();
			s.pendingTap = tap;
			s.pendingHold = hold;
		} else if (hold != null) {
			tryStart(b, hold);
		} else if (tap != null) {
			tryStart(b, tap);
		} else if (base[0] != null || base[1] != null) {
			fail(b, s, FailReason.LOCKED, base[0] != null ? base[0] : base[1]);
		}
	}

	/** Unlocked (or, for the base hold, not yet unlocked: then the tap still works alone). */
	private static boolean usable(Bender b, AbilityDef def) {
		return def != null && isUnlocked(b, def);
	}

	private static void pressSlot(Bender b, Session s, AbilityDef def, boolean sneaking) {
		if (def == null) return;
		if (def.activation() == AbilityDef.ActivationType.TOGGLE) {
			ActiveAbility running = s.active.get(def.id());
			if (running != null && running.wantsRightPress(sneaking)) {
				running.input(InputAction.RIGHT_PRESS);
				cleanup(s);
				return;
			}
			if (running != null) {
				running.toggleOff();
				cleanup(s);
				return;
			}
		}
		ActiveAbility running = s.active.get(def.id());
		if (running != null) {
			running.input(InputAction.RIGHT_PRESS);
			return;
		}
		tryStart(b, def);
	}

	private static void releaseRight(Bender b, Session s) {
		if (s.pendingSince >= 0) {
			AbilityDef tap = s.pendingTap;
			clearPending(s);
			tryStart(b, tap);
		}
		for (ActiveAbility a : new ArrayList<>(s.active.values())) a.input(InputAction.RIGHT_RELEASE);
		cleanup(s);
	}

	private static void forwardToAll(Session s, InputAction action) {
		for (ActiveAbility a : new ArrayList<>(s.active.values())) a.input(action);
		cleanup(s);
	}

	private static void startTriggers(Bender b, Session s) {
		Element e = b.isAvatar() ? b.mainElement() : b.element();
		if (e == null) return;
		for (AbilityDef def : Abilities.ofElement(e)) {
			if (def.activation() == AbilityDef.ActivationType.TRIGGER && !s.active.containsKey(def.id())
					&& AbilityRegistry.get(def.id()) != null && AbilityRegistry.get(def.id()).check(b) == null) {
				tryStart(b, def);
			}
		}
	}

	private static void clearPending(Session s) {
		s.pendingSince = -1;
		s.pendingTap = null;
		s.pendingHold = null;
	}

	// ================================================================== starting

	public static boolean isUnlocked(Bender b, AbilityDef def) {
		if (def.isSub()) return b.hasSub(def.sub());
		if (def.isItem()) return true; // the item itself is the requirement
		ServerPlayer p = b.player();
		if (p == null) return true;
		return Benders.data(p).isUnlocked(def.id());
	}

	public static boolean isBurnedOut(LivingEntity e) {
		return e.level() instanceof net.minecraft.server.level.ServerLevel sl
				&& sl.getGameRules().get(ModGameRules.DO_BURN_OUT)
				&& e.hasEffect(ModEffects.BURN_OUT)
				&& !TestModes.endlessAvatarState(e);
	}

	/** Runs every shared check, then starts the ability. Returns the running instance or null. */
	public static ActiveAbility tryStart(Bender b, AbilityDef def) {
		Session s = session(b);
		LivingEntity e = b.entity();
		// the client never sends input for these, so this only stops modified clients (and stale queued input)
		if (!e.isAlive() || e.isRemoved() || e.isSpectator()) return null;
		// in a possessed body (decision 107): Puppet Master lets go, nothing else bends
		if (com.avatarbending.ability.blood.Possession.isPossessing(e)) {
			if (def == Abilities.PUPPET_MASTER) com.avatarbending.ability.blood.Possession.release(e);
			else sendFail(b, s, "possessing", def);
			return null;
		}
		// bending sleeps in the Avatar trials (decision 135)
		if (com.avatarbending.trials.Trials.bendingBlocked(e)) {
			sendFail(b, s, "trials", def);
			return null;
		}
		// a Koizilla has its four moves and nothing else; nobody else has those (decision 126)
		boolean koi = Abilities.isKoizillaMove(def);
		if (koi != Koizilla.inForm(e) || (!koi && Koizilla.involved(e))) return null;
		if (b.element() == null) return failNull(b, s, FailReason.NO_ELEMENT, def);
		if (!isUnlocked(b, def)) return failNull(b, s, FailReason.LOCKED, def);
		if (!b.fighting() && b.player() != null) return failNull(b, s, FailReason.NOT_FIGHTING, def);
		if (!koi && isBurnedOut(e)) return failNull(b, s, FailReason.BURN_OUT, def);
		if (Restraints.isRestrained(e)) return failNull(b, s, FailReason.RESTRAINED, def);
		for (ActiveAbility a : s.active.values()) {
			if (a.exclusive() && a.def() != def) return failNull(b, s, FailReason.EXCLUSIVE, def);
		}
		if (s.active.containsKey(def.id())) return null;
		if (b.runtime().onCooldown(def.id(), b.now()) && !TestModes.noCooldowns(b)) return failNull(b, s, FailReason.COOLDOWN, def);
		Ability ability = AbilityRegistry.get(def.id());
		if (ability == null) {
			AvatarBending.LOGGER.warn("Ability {} is not implemented yet", def.id());
			return failNull(b, s, FailReason.NOT_IMPLEMENTED, def);
		}
		boolean fullMoon = fullMoonVariant(b, def);
		boolean noon = noonVariant(b, def);
		String section = def.configSection() + (fullMoon ? ".fullMoon" : noon ? ".noon" : "");
		float cost = BendingConfig.get().has(section + ".staminaCost")
				? BendingConfig.get().f(section + ".staminaCost") : BendingConfig.get().f(def.configSection() + ".staminaCost");
		if (def.activation() == AbilityDef.ActivationType.CHARGE) {
			cost *= BendingConfig.get().f("stamina.chargeMinFraction");
		}
		if (!Stamina.canAfford(b, cost)) return failNull(b, s, FailReason.STAMINA, def);
		if (def.needsWater() && !WaterSources.canBend(b, def)) return failNull(b, s, FailReason.NO_WATER, def);
		if (Abilities.isAvatarMove(def)) {
			String why = AvatarMoves.check(b, def);
			if (why != null) {
				sendFail(b, s, why, def);
				return null;
			}
		}
		String custom = ability.check(b);
		if (custom != null) {
			sendFail(b, s, custom, def);
			return null;
		}

		ActiveAbility active = ability.create(b);
		if (def.activation() != AbilityDef.ActivationType.CHARGE) {
			Stamina.spend(b, cost);
			active.staminaSpent += cost;
		}
		s.active.put(def.id(), active);
		active.start(fullMoon, noon);
		cleanup(s);
		// air bent at the sanctuary's doors opens them through their cutscene (decision 118)
		if (b.player() != null && def.element() == Element.AIR) com.avatarbending.world.sanctuary.DoorCutscene.onAirBend(b.player(), def);
		return active;
	}

	private static boolean fullMoonVariant(Bender b, AbilityDef def) {
		return def.element() == Element.WATER && !def.isSub() && b.hasAdvantage(Advantage.MOON) && TimeConditions.isFullMoon(b.level());
	}

	private static boolean noonVariant(Bender b, AbilityDef def) {
		return def == Abilities.INFERNO_BLAST && b.hasAdvantage(Advantage.SUN) && TimeConditions.isNoon(b.level());
	}

	private static ActiveAbility failNull(Bender b, Session s, FailReason reason, AbilityDef def) {
		fail(b, s, reason, def);
		return null;
	}

	private static void fail(Bender b, Session s, FailReason reason, AbilityDef def) {
		sendFail(b, s, reason.id(), def);
	}

	private static void sendFail(Bender b, Session s, String reason, AbilityDef def) {
		ServerPlayer p = b.player();
		if (p == null) return;
		long now = b.now();
		if (now - s.lastFailFeedback < BendingConfig.get().i("cooldowns.failSoundIntervalTicks")) return;
		s.lastFailFeedback = now;
		ServerNet.send(p, new Payloads.Fail(reason, def == null ? "" : def.id()));
	}

	// ================================================================== ticking and ending

	/** Called once per server tick. */
	public static void tick(MinecraftServer server) {
		// A snapshot: an ability's tick can kill another bender, whose death handler removes their session.
		for (Map.Entry<UUID, Session> entry : new ArrayList<>(SESSIONS.entrySet())) {
			Session s = entry.getValue();
			if (SESSIONS.get(entry.getKey()) != s) continue;
			LivingEntity e = s.bender.entity();
			if (e.isRemoved() || !e.isAlive()) {
				endSession(s, e.isAlive() ? EndReason.LOGOUT : EndReason.DEATH);
				SESSIONS.remove(entry.getKey(), s);
				continue;
			}
			Bender previous = Fx.swapSource(s.bender);
			try {
				tickSession(s);
			} finally {
				Fx.swapSource(previous);
			}
		}
	}

	private static void tickSession(Session s) {
		Bender b = s.bender;
		if (s.pendingSince >= 0 && b.now() - s.pendingSince > BendingConfig.get().i("input.tapMaxTicks")) {
			AbilityDef hold = s.pendingHold;
			clearPending(s);
			tryStart(b, hold);
		}
		if (s.active.isEmpty()) return;
		EndReason forced = null;
		if (b.entity().isSpectator()) forced = EndReason.INTERRUPTED;
		else if (Koizilla.inForm(b.entity())) forced = null; // nothing cuts a Koizilla's moves short but the end of the form
		else if (isBurnedOut(b.entity())) forced = EndReason.BURN_OUT;
		else if (Restraints.isRestrained(b.entity())) forced = EndReason.RESTRAINED;
		else if (!b.fighting() && b.player() != null) forced = EndReason.LEFT_FIGHTING;
		for (ActiveAbility a : new ArrayList<>(s.active.values())) {
			if (a.levelChanged()) a.finish(EndReason.INTERRUPTED);
			else if (forced != null && !(a.debug && forced == EndReason.LEFT_FIGHTING)) a.finish(forced);
			else a.tick();
		}
		cleanup(s);
	}

	private static void cleanup(Session s) {
		s.active.values().removeIf(ActiveAbility::ended);
	}

	private static void endSession(Session s, EndReason reason) {
		for (ActiveAbility a : new ArrayList<>(s.active.values())) a.finish(reason);
		s.active.clear();
	}

	/** Ends everything a bender is running (death, logout, element change, debug). */
	public static void endAll(Bender b, EndReason reason) {
		Session s = SESSIONS.get(b.entity().getUUID());
		if (s != null) endSession(s, reason);
	}

	public static void endAll(LivingEntity e, EndReason reason) {
		Session s = SESSIONS.remove(e.getUUID());
		if (s != null) endSession(s, reason);
	}

	/** Server stopping: end everything so temporary blocks, lights and loops are cleaned up. */
	public static void shutdown() {
		for (Session s : SESSIONS.values()) endSession(s, EndReason.LOGOUT);
		SESSIONS.clear();
	}

	/** The bender took damage: running abilities may react (Air Scooter ends). */
	public static void onHurt(LivingEntity e, net.minecraft.world.damagesource.DamageSource source, float amount) {
		Session s = SESSIONS.get(e.getUUID());
		if (s == null) return;
		for (ActiveAbility a : new ArrayList<>(s.active.values())) a.hurt(source, amount);
		cleanup(s);
	}

	// ================================================================== debug (animtest)

	/** Starts an ability without any checks or costs, marked harmless (no damage, cooldown or exp). */
	public static ActiveAbility debugStart(Bender b, AbilityDef def) {
		// animtest shows the full-moon / noon variant when it is (or is forced to be) full moon / noon
		return forceStart(b, def, true, fullMoonVariant(b, def), noonVariant(b, def));
	}

	/**
	 * Starts an ability without any checks or costs, as the given variant; {@code harmless} as in animtest. The CI
	 * gameplay test uses it (not harmless) to run every ability for real.
	 */
	public static ActiveAbility forceStart(Bender b, AbilityDef def, boolean harmless, boolean fullMoon, boolean noon) {
		Ability ability = AbilityRegistry.get(def.id());
		if (ability == null) return null;
		Session s = session(b);
		ActiveAbility old = s.active.remove(def.id());
		if (old != null) old.finish(EndReason.DEBUG);
		ActiveAbility active = ability.create(b);
		active.debug = harmless;
		s.active.put(def.id(), active);
		Bender previous = Fx.swapSource(b);
		try {
			active.start(fullMoon, noon);
		} finally {
			Fx.swapSource(previous);
		}
		cleanup(s);
		return active;
	}

	/** Sends an input to one running ability (animtest releases holds and charges this way). */
	public static void debugInput(ActiveAbility a, InputAction action) {
		a.input(action);
	}

	public static void debugToggleOff(ActiveAbility a) {
		a.toggleOff();
	}

	// ================================================================== NPC benders (AI instead of input)

	/** An NPC uses an ability: the same checks, costs and cooldowns as a key press. Returns the running instance or null. */
	public static ActiveAbility npcStart(Bender b, AbilityDef def) {
		Bender previous = Fx.swapSource(b);
		try {
			return tryStart(b, def);
		} finally {
			Fx.swapSource(previous);
		}
	}

	/** Sends an input (release a hold or a charge, a left click) to one of an NPC's running abilities. */
	public static boolean npcInput(Bender b, AbilityDef def, InputAction action) {
		Session s = SESSIONS.get(b.entity().getUUID());
		ActiveAbility a = s == null ? null : s.active.get(def.id());
		if (a == null) return false;
		Bender previous = Fx.swapSource(b);
		try {
			a.input(action);
		} finally {
			Fx.swapSource(previous);
		}
		cleanup(s);
		return true;
	}

	/** Puts away one of an NPC's toggles (whip, daggers, fists). */
	public static void npcToggleOff(Bender b, AbilityDef def) {
		Session s = SESSIONS.get(b.entity().getUUID());
		ActiveAbility a = s == null ? null : s.active.get(def.id());
		if (a == null) return;
		a.toggleOff();
		cleanup(s);
	}

	/** Convenience for packet handlers. */
	public static void handleInput(ServerPlayer player, InputAction action, boolean sub, int slot, boolean sneaking) {
		handleInput(new PlayerBender(player), action, sub, slot, sneaking);
	}
}
