package com.avatarbending.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.EndReason;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Attr;

/**
 * A beam clash (decision 115): two beams met head-on. Both benders are rooted, both beams point straight at each other
 * and meet at the clash point, and everyone involved mashes the jump key: every press pushes the clash point towards
 * the other side ({@code pressesToWin} net presses from the middle to the end), a little harder for an empowered beam
 * (noon, full moon) or the Avatar State's Gale Cannon. The beams' lengths follow the point live, so the side that is
 * winning fills most of the line. When the point reaches a bender (or the time runs out with one side ahead) the winner's
 * beam blasts through: the loser takes {@code obliterateDamage} straight through every guard and is thrown back; both
 * beams end. A side whose beam stops (its bender dies, leaves or is stopped) loses at once. NPC benders press at
 * {@code npcPressesPerSecond}. Both screens switch to a side view and show the meter (sent with {@link Payloads.Clash}).
 *
 * <p>Decision 125: a stronger blast shows and tells. It bears down on the weaker one by itself
 * ({@code strengthDriftPerSecond}), each side's strength goes to the clients (the stronger beam is drawn bigger), and
 * the benders play the struggle: braced while it is even, leaning in and driving forward when ahead, bent back when
 * behind, and at the end the winner's follow-through and the loser blown off their feet, with an impact frame and the
 * ground shaking.
 */
public final class BeamClash {
	private static final Identifier ROOT_SPEED = AvatarBending.id("clash_root_speed");
	private static final Identifier ROOT_JUMP = AvatarBending.id("clash_root_jump");
	private static final List<BeamClash> ALL = new ArrayList<>();
	private static final Map<UUID, BeamClash> BY_USER = new HashMap<>();
	private static int nextId = 1;

	private final int id;
	private final ServerLevel level;
	private final Beams.Beam a;
	private final Beams.Beam b;
	/** -1 (b has pushed the point all the way to a) .. +1 (a has pushed it all the way to b). */
	private double progress;
	private int age;
	private int pressesA;
	private int pressesB;
	private boolean over;
	/** How each side stands in the struggle, for its animation: 1 driving the other back, 0 holding, -1 buckling. */
	private int stanceA;
	private int stanceB;
	private final RandomSource random = RandomSource.create();

	private BeamClash(ServerLevel level, Beams.Beam a, Beams.Beam b) {
		this.id = nextId++;
		this.level = level;
		this.a = a;
		this.b = b;
	}

	static void start(ServerLevel level, Beams.Beam a, Beams.Beam b) {
		if (BY_USER.containsKey(a.user.getUUID()) || BY_USER.containsKey(b.user.getUUID())) return;
		BeamClash clash = new BeamClash(level, a, b);
		a.clash = clash;
		b.clash = clash;
		ALL.add(clash);
		BY_USER.put(a.user.getUUID(), clash);
		BY_USER.put(b.user.getUUID(), clash);
		if (a.user instanceof ServerPlayer pa) com.avatarbending.advancement.Achievements.fire(pa, com.avatarbending.advancement.Achievements.BEAM_CLASH);
		if (b.user instanceof ServerPlayer pb) com.avatarbending.advancement.Achievements.fire(pb, com.avatarbending.advancement.Achievements.BEAM_CLASH);
		root(a.user, true);
		root(b.user, true);
		Vec3 p = clash.point();
		BendingSounds.play(level, p, "clash.start", 1.5f);
		Fx.send(level, "clash.start", p, Vec3.ZERO, 2f, 0);
		AnimationSync.play(a.user, "common/clash_hold");
		AnimationSync.play(b.user, "common/clash_hold");
		clash.broadcast(true, 0);
	}

	/**
	 * The struggle shows on the benders themselves (decision 125): the side that is driving the point back leans in
	 * and walks its beam forward, the side being driven back bends backwards under it, and in between both brace. A
	 * side changes its stance only once the point is clearly past the line (and back before it), so it does not
	 * flicker between two.
	 */
	private void stances() {
		ConfigTree.Section c = cfg();
		double lead = c.d("stanceLead"), back = lead * 0.6;
		int wantA = stance(stanceA, progress, lead, back);
		int wantB = stance(stanceB, -progress, lead, back);
		if (wantA != stanceA) AnimationSync.play(a.user, stanceAnim(stanceA = wantA));
		if (wantB != stanceB) AnimationSync.play(b.user, stanceAnim(stanceB = wantB));
	}

	private static int stance(int now, double ahead, double lead, double back) {
		if (ahead > lead || now == 1 && ahead > back) return 1;
		if (ahead < -lead || now == -1 && ahead < -back) return -1;
		return 0;
	}

	private static String stanceAnim(int stance) {
		return stance > 0 ? "common/clash_drive" : stance < 0 ? "common/clash_buckle" : "common/clash_hold";
	}

	private static void root(LivingEntity e, boolean on) {
		if (on) {
			Attr.set(e, Attributes.MOVEMENT_SPEED, ROOT_SPEED, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			Attr.set(e, Attributes.JUMP_STRENGTH, ROOT_JUMP, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		} else {
			Attr.clear(e, Attributes.MOVEMENT_SPEED, ROOT_SPEED);
			Attr.clear(e, Attributes.JUMP_STRENGTH, ROOT_JUMP);
		}
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("combat.beamClash");
	}

	/** Eye-level positions of the two benders' hands, roughly: where the beams leave them. */
	private Vec3 originOf(Beams.Beam beam) {
		Beams.Beam other = beam == a ? b : a;
		Vec3 from = beam.user.getEyePosition().add(0, -0.25, 0);
		Vec3 to = other.user.getEyePosition().add(0, -0.25, 0);
		Vec3 d = to.subtract(from);
		return d.lengthSqr() < 1e-4 ? from : from.add(d.normalize().scale(0.8));
	}

	/** The direction a beam in this clash points: straight at the other bender. */
	Vec3 axisFor(Beams.Beam beam) {
		Vec3 from = originOf(beam);
		Vec3 to = originOf(beam == a ? b : a);
		Vec3 d = to.subtract(from);
		return d.lengthSqr() < 1e-4 ? beam.dir : d.normalize();
	}

	/** Where the two beams meet right now. */
	Vec3 point() {
		Vec3 oa = originOf(a);
		Vec3 ob = originOf(b);
		return oa.add(ob.subtract(oa).scale(0.5 + 0.5 * progress));
	}

	/** A press of the jump key by someone in a clash (rate-limited per tick). */
	public static void press(ServerPlayer player) {
		BeamClash clash = BY_USER.get(player.getUUID());
		if (clash == null || clash.over) return;
		int cap = cfg().i("maxPressesPerTick");
		if (clash.a.user == player && clash.pressesA < cap) clash.pressesA++;
		else if (clash.b.user == player && clash.pressesB < cap) clash.pressesB++;
	}

	/** True while this entity is in a clash (its beam's ability is held on). */
	public static boolean inClash(LivingEntity e) {
		return BY_USER.containsKey(e.getUUID());
	}

	static void tickAll() {
		for (BeamClash clash : new ArrayList<>(ALL)) clash.tick();
	}

	private double strength(Beams.Beam beam) {
		ConfigTree.Section c = cfg();
		double s = 1;
		if (beam.empowered) s *= c.d("empoweredMultiplier");
		if (com.avatarbending.ability.Abilities.isAvatarMove(beam.def)) s *= c.d("avatarStateMultiplier");
		return s;
	}

	private void tick() {
		if (over) return;
		ConfigTree.Section c = cfg();
		age++;
		for (Beams.Beam beam : new Beams.Beam[] {a, b}) {
			if (!beam.user.isAlive() || beam.user.isRemoved() || beam.owner.ended() || beam.user.level() != level) {
				forfeit(beam);
				return;
			}
		}
		// NPCs mash at their own steady pace
		double npcChance = c.d("npcPressesPerSecond") / 20.0;
		if (!(a.user instanceof ServerPlayer) && random.nextDouble() < npcChance) pressesA++;
		if (!(b.user instanceof ServerPlayer) && random.nextDouble() < npcChance) pressesB++;
		double step = 1.0 / Math.max(1, c.i("pressesToWin"));
		progress += (pressesA * strength(a) - pressesB * strength(b)) * step;
		// decision 125: the stronger blast bears down by itself; the weaker side has to out-mash it just to hold
		progress += (strength(a) - strength(b)) * c.d("strengthDriftPerSecond") / 20.0;
		pressesA = 0;
		pressesB = 0;
		progress = Math.max(-1, Math.min(1, progress));
		Vec3 p = point();
		if (age % 5 == 0) stances();
		if (age % 4 == 0) Fx.send(level, "clash.point", p, Vec3.ZERO, (float) (1.5 + (a.radius + b.radius)), 0);
		if (age % 10 == 5) {
			// the ground shakes for everyone near, harder the closer the clash is to being decided
			com.avatarbending.ability.avatar.Cinematics.shake(level, p, c.d("shakeRadius"), (float) (c.d("shakeStrength") * (0.5 + 0.5 * Math.abs(progress))), 12);
		}
		if (age % 10 == 0) BendingSounds.play(level, p, "clash.loop", 1.2f);
		if (age % 2 == 0) broadcast(true, 0);
		if (Math.abs(progress) >= 1) end(progress > 0 ? a : b);
		else if (age >= c.i("maxTicks")) end(Math.abs(progress) < 0.02 ? null : progress > 0 ? a : b);
	}

	/** The beam of {@code beam}'s side stopped: the other side wins. */
	void forfeit(Beams.Beam beam) {
		if (over) return;
		end(beam == a ? b : a);
	}

	/** Ends the clash; {@code winner} null is a draw (both beams burst and both benders are thrown back). */
	private void end(Beams.Beam winner) {
		if (over) return;
		over = true;
		ConfigTree.Section c = cfg();
		Vec3 p = point();
		ALL.remove(this);
		BY_USER.remove(a.user.getUUID(), this);
		BY_USER.remove(b.user.getUUID(), this);
		a.clash = null;
		b.clash = null;
		root(a.user, false);
		root(b.user, false);
		broadcast(false, winner == null ? 0 : winner == a ? 1 : 2);
		if (winner == null) {
			Fx.send(level, "clash.draw", p, Vec3.ZERO, 3f, 0);
			BendingSounds.play(level, p, "clash.end", 1.6f);
			for (Beams.Beam beam : new Beams.Beam[] {a, b}) {
				Vec3 away = beam.user.position().subtract(p);
				Bender bender = Benders.of(beam == a ? b.user : a.user);
				if (bender != null && away.lengthSqr() > 1e-4) BendingDamage.knockback(bender, beam.user, away.normalize(), c.d("drawKnockback"), 0.4);
			}
			com.avatarbending.ability.avatar.Cinematics.impactFrame(level, p, c.d("shakeRadius"), 3);
		} else {
			Beams.Beam loser = winner == a ? b : a;
			Bender attacker = Benders.of(winner.user);
			if (winner.user instanceof ServerPlayer wp) com.avatarbending.advancement.Achievements.fire(wp, com.avatarbending.advancement.Achievements.BEAM_CLASH_WON);
			Vec3 axis = axisFor(winner);
			Fx.send(level, "clash.win", originOf(winner), axis, (float) originOf(winner).distanceTo(loser.user.position()) + 8f,
					winner == a ? 1 : 2);
			BendingSounds.play(level, loser.user.position(), "clash.end", 1.8f);
			if (attacker != null && !winner.owner.harmless()) {
				BendingDamage.pierce(attacker, loser.user, winner.def, BendingDamage.Kind.of(winner.def.element()), c.f("obliterateDamage"));
				BendingDamage.knockback(attacker, loser.user, axis, c.d("winKnockback"), 0.6);
			}
			// the blast going through: a flash of black and white, and the ground jumping
			com.avatarbending.ability.avatar.Cinematics.impactFrame(level, loser.user.position(), c.d("shakeRadius"), 4);
			com.avatarbending.ability.avatar.Cinematics.shake(level, loser.user.position(), c.d("shakeRadius"), (float) (c.d("shakeStrength") * 2.5), 20);
		}
		loser(winner).finish(EndReason.INTERRUPTED);
		if (winner != null) winner.owner.finish(EndReason.FINISHED);
		// after the beams' own endings, so these play on top: the winner's follow-through, the loser blown away
		for (Beams.Beam beam : new Beams.Beam[] {a, b}) {
			if (beam.user.isAlive()) AnimationSync.play(beam.user, beam == winner ? "common/clash_win" : "common/clash_lose");
		}
	}

	private com.avatarbending.ability.ActiveAbility loser(Beams.Beam winner) {
		if (winner == null) {
			a.owner.finish(EndReason.INTERRUPTED);
			return b.owner;
		}
		return (winner == a ? b : a).owner;
	}

	/** The clash for everyone around: the two benders, their beams' kinds and the meter. */
	private void broadcast(boolean active, int winner) {
		Payloads.Clash msg = new Payloads.Clash(id, a.user.getId(), b.user.getId(), kind(a), kind(b), (float) strength(a), (float) strength(b),
				(float) progress, active, winner);
		ServerNet.sendAround(level, point(), cfg().d("broadcastRadius"), msg);
		for (Beams.Beam beam : new Beams.Beam[] {a, b}) {
			if (beam.user instanceof ServerPlayer sp && sp.position().distanceTo(point()) > cfg().d("broadcastRadius")) ServerNet.send(sp, msg);
		}
	}

	/** The beam's look on the clients: {@code air}, {@code fire}, {@code blue_fire} or {@code water}, then "+" if empowered. */
	private static String kind(Beams.Beam beam) {
		String k = switch (beam.def.element()) {
			case AIR -> "air";
			case WATER -> "water";
			default -> {
				Bender bender = Benders.of(beam.user);
				yield bender != null && bender.blueFire() ? "blue_fire" : "fire";
			}
		};
		return beam.empowered ? k + "+" : k;
	}

	static void clear() {
		for (BeamClash clash : new ArrayList<>(ALL)) {
			root(clash.a.user, false);
			root(clash.b.user, false);
		}
		ALL.clear();
		BY_USER.clear();
	}
}
