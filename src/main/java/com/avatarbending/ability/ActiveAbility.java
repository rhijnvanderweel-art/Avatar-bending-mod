package com.avatarbending.ability;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.advancement.Achievements;
import com.avatarbending.anim.AnimationDef;
import com.avatarbending.anim.AnimationRegistry;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Progression;
import com.avatarbending.bender.Stamina;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.sound.BendingSounds;

/**
 * One running use of an ability, for a player or an NPC. Subclasses override the hooks they need. The base class
 * handles the animation timeline (events such as "release" fire on the animation's own frame, together with the
 * sound cues the animation file names), stamina drain for hold/toggle abilities, charge, cooldown and exp.
 */
public abstract class ActiveAbility {
	protected final Bender bender;
	protected final AbilityDef def;
	/** The level the ability started in; it ends when the bender changes dimension, and cleans up here. */
	private final ServerLevel startLevel;
	/** Ticks since start. */
	protected int age;
	/** Full-moon (water + MOON advantage) or noon (Inferno Blast + SUN advantage) variant active for this use. */
	protected boolean fullMoon;
	protected boolean noon;
	/** Ticks the right button has been held (hold/charge abilities). */
	protected int heldTicks;
	protected boolean holding = true;
	/** Stamina actually spent on this use, for the exp award. */
	protected float staminaSpent;
	private boolean ended;
	private EndReason endReason;
	private boolean firedOnce;
	/** Started by /bending debug animtest. */
	boolean debug;
	private final List<Pending> timeline = new ArrayList<>();

	private record Pending(int at, String event, String cue) {
	}

	protected ActiveAbility(Bender bender, AbilityDef def) {
		this.bender = bender;
		this.def = def;
		this.startLevel = bender.level();
	}

	// ------------------------------------------------------------------ hooks for subclasses

	/** Called once after all checks passed and the start cost was paid. */
	protected void onStart() {
	}

	/** Called every server tick while running. */
	protected void onTick() {
	}

	/** An animation event (e.g. "release", "release_2", "impact") reached its frame. */
	protected void onEvent(String event) {
	}

	/** Extra input while running (left click for toggles, sneak to dismount, ...). */
	protected void onInput(InputAction action) {
	}

	/** Right button released (hold and charge abilities). Default: end. */
	protected void onRelease() {
		finish(EndReason.RELEASED);
	}

	/** Toggle abilities: the toggle key was pressed again. Default: end. */
	protected void onToggleOff() {
		finish(EndReason.TOGGLED_OFF);
	}

	/** Cleanup. Always called exactly once, for every end reason. */
	protected void onEnd(EndReason reason) {
	}

	/** The bender took damage while this ability runs (Air Scooter ends when its rider is hit). */
	protected void onBenderHurt(DamageSource source, float amount) {
	}

	/** True if other abilities are blocked while this one runs (Water Whip). */
	public boolean exclusive() {
		return false;
	}

	/** True if this running ability wants left clicks (toggles with attacks). */
	public boolean wantsLeftClick() {
		return false;
	}

	/**
	 * Toggles only: true if pressing the ability's slot again should go to the ability (as RIGHT_PRESS) instead of
	 * toggling it off (Frost Barrage fires a spike; sneak + right click still puts it away).
	 */
	public boolean wantsRightPress(boolean sneaking) {
		return false;
	}

	/**
	 * Toggles that take a held right click (Fire Bow draws its string while it is down): how long the gameplay test and
	 * animtest hold it before letting go. 0: a press is a click.
	 */
	public int pressHoldTicks() {
		return 0;
	}

	// ------------------------------------------------------------------ helpers

	public AbilityDef def() {
		return def;
	}

	public Bender bender() {
		return bender;
	}

	public boolean ended() {
		return ended;
	}

	/** Why it ended (null while it runs). */
	public EndReason endReason() {
		return endReason;
	}

	protected LivingEntity entity() {
		return bender.entity();
	}

	/** The level this use of the ability happens in (where it started, even if the bender has since left it). */
	protected ServerLevel level() {
		return startLevel;
	}

	/** True once the bender is in another level than the one the ability started in. */
	final boolean levelChanged() {
		return bender.entity().level() != startLevel;
	}

	/** Where effects leave the bender: eye height, a little in front. */
	protected Vec3 handPos(double forward) {
		LivingEntity e = bender.entity();
		return e.getEyePosition().add(e.getLookAngle().scale(forward)).add(0, -0.25, 0);
	}

	protected Vec3 look() {
		return bender.entity().getLookAngle();
	}

	/** Look direction flattened to the horizontal plane (unit length). */
	protected Vec3 lookFlat() {
		Vec3 l = bender.entity().getLookAngle();
		Vec3 flat = new Vec3(l.x, 0, l.z);
		return flat.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : flat.normalize();
	}

	/** True while the ability is in its debug loop (animtest): no damage or knockback to others. */
	public boolean harmless() {
		return debug;
	}

	/** This ability's config numbers, with the active variant's overrides. */
	protected ConfigTree.Section cfg() {
		ConfigTree.Section s = BendingConfig.get().section(def.configSection());
		if (fullMoon) return s.variant("fullMoon");
		if (noon) return s.variant("noon");
		return s;
	}

	/** 0..1 charge from how long the button was held (config key {@code maxChargeTicks}). */
	protected float charge() {
		int max = Math.max(1, cfg().i("maxChargeTicks"));
		return Math.min(1f, heldTicks / (float) max);
	}

	/** Plays an animation on the bender for everyone, and schedules its events and cues on this ability. */
	protected void playAnim(String animId) {
		AnimationSync.play(bender.entity(), animId);
		AnimationDef anim = AnimationRegistry.get(animId);
		if (anim == null) {
			timeline.add(new Pending(age, "release", null));
			return;
		}
		for (Map.Entry<String, Float> e : anim.events.entrySet()) {
			timeline.add(new Pending(age + Math.round(e.getValue()), e.getKey(), anim.cues.get(e.getKey())));
		}
		for (Map.Entry<String, String> e : anim.cues.entrySet()) {
			if (!anim.events.containsKey(e.getKey())) timeline.add(new Pending(age, null, e.getValue()));
		}
		fireDueTimeline();
	}

	protected void stopAnim(String channel) {
		AnimationSync.stop(bender.entity(), channel);
	}

	protected void cue(String cueId) {
		BendingSounds.play(bender.entity(), cueId);
	}

	protected void startCooldown() {
		if (debug || com.avatarbending.bender.TestModes.noCooldowns(bender)) return;
		bender.runtime().startCooldown(def.id(), bender.now(), cfg().i("cooldown"));
	}

	/** Spends extra stamina mid-ability. Returns false if the bender does not have it. */
	protected boolean spend(float cost) {
		if (!Stamina.spend(bender, cost)) return false;
		staminaSpent += cost;
		return true;
	}

	/**
	 * Marks the ability as having actually done something (the release frame happened). Awards bending exp once per
	 * use, fires the "First Bend" and "Moonlit" achievements.
	 */
	protected void fired(boolean hitSomething) {
		ServerPlayer player = bender.player();
		if (firedOnce || player == null || debug) return;
		firedOnce = true;
		Achievements.fire(player, Achievements.FIRST_BEND);
		if (fullMoon) Achievements.fire(player, Achievements.FULL_MOON_USE);
		Achievements.stateMove(player, def.id());
		if (bender.earnsExp()) Progression.award(player, def, Math.max(staminaSpent, cfg().f("staminaCost")), hitSomething);
	}

	/** Sets a visual flag that other clients render (e.g. daggers in hand); cleared automatically on end. */
	protected void setVisual(int value) {
		Benders.setPublic(bender.entity(), Benders.publicState(bender.entity()).withVisual(def.id(), value));
	}

	/** Ends the ability. Safe to call more than once. */
	public final void finish(EndReason reason) {
		if (ended) return;
		ended = true;
		endReason = reason;
		try {
			onEnd(reason);
		} finally {
			Benders.setPublic(bender.entity(), Benders.publicState(bender.entity()).withVisual(def.id(), 0));
		}
	}

	// ------------------------------------------------------------------ runner entry points

	final void start(boolean fullMoon, boolean noon) {
		this.fullMoon = fullMoon;
		this.noon = noon;
		onStart();
	}

	final void tick() {
		if (ended) return;
		age++;
		if (holding && (def.activation() == AbilityDef.ActivationType.HOLD || def.activation() == AbilityDef.ActivationType.CHARGE)) {
			heldTicks++;
		}
		if (!drainUpkeep()) {
			finish(EndReason.NO_STAMINA);
			return;
		}
		fireDueTimeline();
		if (!ended) onTick();
	}

	private boolean drainUpkeep() {
		// a beam held in a clash costs nothing more until the clash is decided (decision 115)
		if (com.avatarbending.combat.Beams.clashing(this)) return true;
		float drain = 0;
		if (def.activation() == AbilityDef.ActivationType.HOLD && holding) drain = cfg().f("staminaPerTick");
		if (def.activation() == AbilityDef.ActivationType.TOGGLE) drain = cfg().f("staminaPerSecond") / 20f;
		// the animtest loop costs nothing (PLAN decision 29)
		if (drain <= 0 || debug) return true;
		staminaSpent += drain;
		return Stamina.drain(bender, drain);
	}

	private void fireDueTimeline() {
		if (timeline.isEmpty()) return;
		List<Pending> due = new ArrayList<>();
		timeline.removeIf(p -> {
			if (p.at <= age) {
				due.add(p);
				return true;
			}
			return false;
		});
		for (Pending p : due) {
			if (ended) return;
			if (p.cue != null) cue(p.cue);
			if (p.event != null) onEvent(p.event);
		}
	}

	final void input(InputAction action) {
		if (ended) return;
		if (action == InputAction.RIGHT_RELEASE && holding) {
			holding = false;
			// letting go during a beam clash does not stop the beam: the clash decides when it ends
			if (com.avatarbending.combat.Beams.clashing(this)) return;
			if (def.activation() == AbilityDef.ActivationType.HOLD || def.activation() == AbilityDef.ActivationType.CHARGE) {
				onRelease();
				return;
			}
		}
		onInput(action);
	}

	final void toggleOff() {
		if (!ended) onToggleOff();
	}

	final void hurt(DamageSource source, float amount) {
		if (!ended) onBenderHurt(source, amount);
	}
}
