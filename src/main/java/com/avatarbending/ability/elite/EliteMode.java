package com.avatarbending.ability.elite;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.TestModes;
import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.sound.BendingSounds;

/**
 * Elite mode (decision 119): every element but the Avatar has it. A bender who deals {@code elite.damageThreshold}
 * bending damage within {@code elite.windowTicks} becomes ready for it (for {@code readyTicks}); pressing the elite key
 * then plays their element's entry cutscene ({@link EliteEntry}) and their fighting hotbar becomes the elite hotbar
 * ({@link Abilities#eliteOf}) for {@code durationTicks}. Leaving it (the key again, the time running out, death,
 * leaving the server, the earth duel) starts a {@code cooldownTicks} wait (10 minutes) before the meter fills again.
 * <p>
 * The state lives here on the server; clients see it through the public visual flag {@link #VISUAL} (the element's
 * number + 1 while elite, + 100 during the entry), the timers {@link #TIMER}, {@link #READY} and {@link #COOLDOWN} in the
 * cooldown sync, and the meter in the bender stat {@link #METER}. The cooldown's end is kept in the bender data, so a
 * relog does not skip it. {@code /bending creative elite} (bender stat {@link #ENDLESS}) gives endless elite mode
 * for testing: no meter, no time limit, no cooldown.
 */
public final class EliteMode {
	public static final String VISUAL = "elite.active";
	public static final String TIMER = "elite.timer";
	public static final String READY = "elite.ready";
	public static final String COOLDOWN = "elite.cooldown";
	public static final String METER = "elite.meter";
	public static final String ENDLESS = "test.endless_elite";
	static final String COOLDOWN_UNTIL = "elite.cooldown_until";
	static final String COOLDOWN_FROM = "elite.cooldown_from";

	/** A bender in elite mode: their element, when the entry began, when the elite hotbar opens, when it ends. */
	private record State(Element element, long enteredAt, long activeFrom, long until) {
	}

	private static final Map<UUID, State> ACTIVE = new HashMap<>();
	/** Recent bending damage per player: (game time, damage). */
	private static final Map<UUID, Deque<double[]>> DEALT = new HashMap<>();
	/** When each ready player's readiness runs out. */
	private static final Map<UUID, Long> READY_UNTIL = new HashMap<>();

	/** An elite mode put aside for a Fair Duel (decision 120): its element and the time it still had. */
	private record Paused(Element element, long left) {
	}

	private static final Map<UUID, Paused> PAUSED = new HashMap<>();

	private EliteMode() {
	}

	static ConfigTree.Section cfg() {
		return BendingConfig.get().section("elite");
	}

	/** True if the bender's element has elite mode (the four elements, not the Avatar). */
	public static boolean hasElite(Element e) {
		return e != null && e != Element.AVATAR && !Abilities.eliteOf(e).isEmpty();
	}

	// ------------------------------------------------------------------ queries

	/** True from the entry cutscene's start until the bender leaves elite mode. */
	public static boolean inElite(ServerPlayer p) {
		return ACTIVE.containsKey(p.getUUID());
	}

	/** True while the elite hotbar is up (after the entry cutscene). */
	public static boolean hotbarActive(Bender b) {
		ServerPlayer p = b.player();
		if (p == null) return false;
		State s = ACTIVE.get(p.getUUID());
		return s != null && p.level().getGameTime() >= s.activeFrom;
	}

	/** The elite ability on elite slot {@code slot} (0-based), or null. */
	public static AbilityDef slotAbility(Bender b, int slot) {
		ServerPlayer p = b.player();
		State s = p == null ? null : ACTIVE.get(p.getUUID());
		if (s == null) return null;
		List<AbilityDef> list = Abilities.eliteOf(s.element);
		return slot >= 0 && slot < list.size() ? list.get(slot) : null;
	}

	/** Start check of an elite ability: players only while their elite hotbar is up; NPCs (the CI test) always. */
	public static String check(Bender b, AbilityDef def) {
		ServerPlayer p = b.player();
		if (p == null) return null;
		State s = ACTIVE.get(p.getUUID());
		if (s == null || p.level().getGameTime() < s.activeFrom || s.element != def.element()) return "elite_only";
		return null;
	}

	public static boolean endless(ServerPlayer p) {
		return TestModes.is(p, ENDLESS);
	}

	private static long now(ServerPlayer p) {
		return p.level().getGameTime();
	}

	public static boolean ready(ServerPlayer p) {
		Long until = READY_UNTIL.get(p.getUUID());
		return until != null && until > now(p);
	}

	public static boolean onCooldown(ServerPlayer p) {
		return !endless(p) && Benders.data(p).stat(COOLDOWN_UNTIL) > now(p);
	}

	// ------------------------------------------------------------------ the meter

	/** Bending damage a bender dealt (from BendingDamage): fills their meter. */
	public static void onDealt(Bender attacker, float amount) {
		ServerPlayer p = attacker.player();
		if (p == null || amount <= 0 || !hasElite(attacker.element()) || inElite(p) || suspended(p) || onCooldown(p) || ready(p)) return;
		ConfigTree.Section c = cfg();
		long now = now(p);
		Deque<double[]> dealt = DEALT.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
		dealt.addLast(new double[] {now, amount});
		float sum = sum(dealt, now - c.i("windowTicks"));
		float threshold = Math.max(1f, c.f("damageThreshold"));
		setMeter(p, Math.min(1f, sum / threshold));
		if (sum >= threshold) makeReady(p);
	}

	private static float sum(Deque<double[]> dealt, long since) {
		while (!dealt.isEmpty() && dealt.peekFirst()[0] < since) dealt.pollFirst();
		float sum = 0;
		for (double[] d : dealt) sum += (float) d[1];
		return sum;
	}

	/** The meter as the client shows it, in steps of 5 %, synced only when the step changes. */
	private static void setMeter(ServerPlayer p, float fraction) {
		BenderData d = Benders.data(p);
		double step = Math.round(fraction * 20) / 20.0;
		if (d.stat(METER) == step) return;
		d.setStat(METER, step);
		Benders.syncData(p);
	}

	/** The meter is full: elite mode can be entered for a while. */
	public static void makeReady(ServerPlayer p) {
		DEALT.remove(p.getUUID());
		READY_UNTIL.put(p.getUUID(), now(p) + cfg().i("readyTicks"));
		setMeter(p, 1f);
		Fx.sendTo(p, "elite.ready", p.position(), Vec3.ZERO, 1f, Benders.data(p).element().color());
		BendingSounds.play(p, "elite.ready");
		syncTimers(p);
	}

	// ------------------------------------------------------------------ entering and leaving

	/** The elite key: in, or out again. */
	public static void toggle(ServerPlayer p) {
		if (inElite(p)) {
			State s = ACTIVE.get(p.getUUID());
			if (now(p) >= s.activeFrom) leave(p, true);
			return;
		}
		tryEnter(p);
	}

	/** Enters elite mode if the bender may; tells them why not otherwise. */
	public static boolean tryEnter(ServerPlayer p) {
		BenderData d = Benders.data(p);
		Bender b = Benders.of(p);
		String why = null;
		if (b == null || !hasElite(d.element())) why = "no_element";
		else if (!b.fighting()) why = "not_fighting";
		else if (suspended(p)) why = "in_duel";
		else if (CutsceneGuard.isProtected(p)) why = "busy";
		else if (onCooldown(p)) why = "cooldown";
		else if (!ready(p) && !endless(p)) why = "not_ready";
		if (why != null) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.elite." + why,
					Math.max(1, (int) Math.ceil((d.stat(COOLDOWN_UNTIL) - now(p)) / 1200.0))));
			BendingSounds.play(p, "fail.generic");
			return false;
		}
		enter(p, d.element());
		return true;
	}

	/** Enters elite mode now (no checks): the entry cutscene plays, then the elite hotbar opens. */
	public static void enter(ServerPlayer p, Element element) {
		ConfigTree.Section c = cfg();
		long now = now(p);
		int entry = EliteEntry.ticks(element);
		long until = endless(p) ? Long.MAX_VALUE : now + entry + c.i("durationTicks");
		AbilityRunner.endAll(p, EndReason.INTERRUPTED);
		READY_UNTIL.remove(p.getUUID());
		DEALT.remove(p.getUUID());
		ACTIVE.put(p.getUUID(), new State(element, now, now + entry, until));
		setMeter(p, 0f);
		setVisual(p, element.ordinal() + 1 + 100);
		EliteEntry.play(p, element, entry);
		UUID id = p.getUUID();
		com.avatarbending.world.Scheduler.later(entry, () -> {
			ServerPlayer q = p.level().getServer().getPlayerList().getPlayer(id);
			State s = ACTIVE.get(id);
			if (q == null || s == null || s.enteredAt != now) return;
			setVisual(q, element.ordinal() + 1);
			q.sendOverlayMessage(Component.translatable("message.avatarbending.elite.entered", Component.translatable(element.translationKey())));
		});
		syncTimers(p);
	}

	/**
	 * Leaves elite mode: the elite abilities end, the normal hotbar comes back and the cooldown starts (not in endless
	 * testing mode). {@code effects}: the light and sound of letting the power go.
	 */
	public static void leave(ServerPlayer p, boolean effects) {
		State s = ACTIVE.remove(p.getUUID());
		if (s == null) return;
		for (ActiveAbility a : AbilityRunner.allActive(p)) {
			if (Abilities.isElite(a.def())) a.finish(EndReason.INTERRUPTED);
		}
		setVisual(p, 0);
		long now = now(p);
		if (!endless(p)) {
			BenderData d = Benders.data(p);
			d.setStat(COOLDOWN_FROM, now);
			d.setStat(COOLDOWN_UNTIL, now + cfg().i("cooldownTicks"));
			Benders.syncData(p);
		}
		if (effects) {
			Fx.send(p.level(), "elite.leave", p.position(), Vec3.ZERO, 1f, s.element.color());
			BendingSounds.play(p, "elite.leave");
		}
		syncTimers(p);
	}

	private static void setVisual(ServerPlayer p, int value) {
		Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, value));
	}

	/**
	 * Puts elite mode aside for a Fair Duel (decision 120): the elite moves end and the normal hotbar comes back for the
	 * fight, but no cooldown starts and the time left is kept; {@link #resume} gives it back when the duel is over.
	 */
	public static void suspend(ServerPlayer p) {
		State s = ACTIVE.remove(p.getUUID());
		if (s == null) return;
		for (ActiveAbility a : AbilityRunner.allActive(p)) {
			if (Abilities.isElite(a.def())) a.finish(EndReason.INTERRUPTED);
		}
		long left = s.until == Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(20, s.until - Math.max(now(p), s.activeFrom));
		PAUSED.put(p.getUUID(), new Paused(s.element, left));
		setVisual(p, 0);
		syncTimers(p);
	}

	/** True while the player's elite mode waits for their duel to end. */
	public static boolean suspended(ServerPlayer p) {
		return PAUSED.containsKey(p.getUUID());
	}

	/** The duel is over and the bender is back on the ground: their elite mode comes back with the time it had left. */
	public static void resume(ServerPlayer p) {
		Paused z = PAUSED.remove(p.getUUID());
		if (z == null || !p.isAlive() || Benders.data(p).element() != z.element) return;
		long now = now(p);
		ACTIVE.put(p.getUUID(), new State(z.element, now, now, z.left == Long.MAX_VALUE ? Long.MAX_VALUE : now + z.left));
		setVisual(p, z.element.ordinal() + 1);
		Fx.send(p.level(), "elite.resume", p.position(), Vec3.ZERO, 1f, z.element.color());
		BendingSounds.play(p, "elite.resume");
		p.sendOverlayMessage(Component.translatable("message.avatarbending.elite.entered", Component.translatable(z.element.translationKey())));
		syncTimers(p);
	}

	/** A paused elite mode that will not come back (the bender lost the duel or left): its cooldown starts. */
	private static void dropPaused(ServerPlayer p) {
		if (PAUSED.remove(p.getUUID()) == null || endless(p)) return;
		BenderData d = Benders.data(p);
		long now = now(p);
		d.setStat(COOLDOWN_FROM, now);
		d.setStat(COOLDOWN_UNTIL, now + cfg().i("cooldownTicks"));
		Benders.syncData(p);
		syncTimers(p);
	}

	/** The elite timers in the cooldown sync are out of date. */
	private static void syncTimers(ServerPlayer p) {
		Benders.runtime(p).dirtyCooldowns = true;
		ServerNetworking.syncRuntime(p, false);
	}

	/** The pseudo-cooldowns the HUD draws: time left in elite mode, readiness left, the wait before the next one. */
	public static void putTimers(ServerPlayer p, Map<String, long[]> map) {
		long now = now(p);
		State s = ACTIVE.get(p.getUUID());
		if (s != null && s.until != Long.MAX_VALUE) map.put(TIMER, new long[] {s.activeFrom, s.until});
		Long ready = READY_UNTIL.get(p.getUUID());
		if (ready != null && ready > now) map.put(READY, new long[] {ready - cfg().i("readyTicks"), ready});
		BenderData d = Benders.data(p);
		if (s == null && d.stat(COOLDOWN_UNTIL) > now && !endless(p)) {
			map.put(COOLDOWN, new long[] {(long) d.stat(COOLDOWN_FROM), (long) d.stat(COOLDOWN_UNTIL)});
		}
	}

	// ------------------------------------------------------------------ ticking and housekeeping

	/** Every server tick: elite mode runs out, readiness runs out. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % 5 != 0) return;
		// old damage drops out of the window, so the meter drains while the bender stops dealing it
		if (server.getTickCount() % 20 == 0) {
			for (UUID id : List.copyOf(DEALT.keySet())) {
				ServerPlayer p = server.getPlayerList().getPlayer(id);
				if (p == null) {
					DEALT.remove(id);
					continue;
				}
				Deque<double[]> dealt = DEALT.get(id);
				float sum = sum(dealt, now(p) - cfg().i("windowTicks"));
				if (dealt.isEmpty()) DEALT.remove(id);
				if (!ready(p)) setMeter(p, Math.min(1f, sum / Math.max(1f, cfg().f("damageThreshold"))));
			}
		}
		for (UUID id : List.copyOf(ACTIVE.keySet())) {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			State s = ACTIVE.get(id);
			if (p == null) {
				ACTIVE.remove(id);
				continue;
			}
			if (now(p) >= s.until || !hasElite(Benders.data(p).element())) leave(p, true);
		}
		for (UUID id : List.copyOf(READY_UNTIL.keySet())) {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p == null || READY_UNTIL.get(id) <= now(p)) {
				READY_UNTIL.remove(id);
				if (p != null) {
					setMeter(p, 0f);
					syncTimers(p);
				}
			}
		}
	}

	/** Testing switch: endless elite mode on (enters now) or off (leaves, no cooldown). */
	public static void setEndless(ServerPlayer p, boolean on) {
		TestModes.set(p, ENDLESS, on);
		if (on) {
			BenderData d = Benders.data(p);
			d.setStat(COOLDOWN_UNTIL, 0);
			Benders.syncData(p);
			if (!inElite(p) && hasElite(d.element())) enter(p, d.element());
		} else {
			leave(p, true);
			BenderData d = Benders.data(p);
			d.setStat(COOLDOWN_UNTIL, 0);
			Benders.syncData(p);
			syncTimers(p);
		}
	}

	/** Testing: the meter is full now and any cooldown is gone. */
	public static void forceReady(ServerPlayer p) {
		BenderData d = Benders.data(p);
		d.setStat(COOLDOWN_UNTIL, 0);
		Benders.syncData(p);
		makeReady(p);
	}

	/** The bender died: elite mode ends (and its cooldown starts). */
	public static void onDeath(ServerPlayer p) {
		leave(p, false);
		dropPaused(p);
		READY_UNTIL.remove(p.getUUID());
		DEALT.remove(p.getUUID());
	}

	public static void forget(ServerPlayer p) {
		leave(p, false);
		dropPaused(p);
		READY_UNTIL.remove(p.getUUID());
		DEALT.remove(p.getUUID());
	}

	public static void clear() {
		ACTIVE.clear();
		PAUSED.clear();
		DEALT.clear();
		READY_UNTIL.clear();
	}
}
