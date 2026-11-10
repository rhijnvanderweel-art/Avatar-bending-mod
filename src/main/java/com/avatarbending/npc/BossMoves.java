package com.avatarbending.npc;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;

/**
 * Hama's and Iroh's own boss attacks (decision 121), on top of their ordinary bending. Every one is telegraphed: a
 * wind-up animation, a sound and glowing marks on the ground where it will land, so a player who watches can get out
 * of the way. While one runs the boss stands its ground (its ordinary combat pauses). The more players fight it, the
 * more targets the attacks take (and BenderNpc gives it more health), so a party is no easier than one player.
 * <ul>
 * <li><b>Iroh</b>: <i>Dragon's Breath</i> (breathes a cone of fire that sweeps from side to side), <i>Lightning
 * Volley</i> (marks where everyone stands, then a bolt falls on every mark), <i>Ring of Fire</i> (when players crowd
 * him: a ring of fire bursts out from his feet and throws them back; jump it or stand far off).</li>
 * <li><b>Hama</b>: <i>Blood Slam</i> (seizes the marked players' blood, lifts them and slams them down; break her line
 * of sight in time to slip free), <i>Ice Field</i> (frost spreads under everyone, then ice erupts there), <i>Whirlpool</i>
 * (water swirls round her and drags everyone in, hurting those it brings close).</li>
 * </ul>
 * In the second wind (below half health) the attacks come faster.
 */
final class BossMoves {
	private enum Move {
		DRAGON_BREATH, LIGHTNING_VOLLEY, FIRE_RING, BLOOD_SLAM, ICE_FIELD, WHIRLPOOL
	}

	private final BenderNpc npc;
	private final Map<Move, Long> readyAt = new EnumMap<>(Move.class);
	private Move move;
	private int t;
	private long nextAt;
	private Vec3 aim = Vec3.ZERO;
	private final List<Vec3> marks = new ArrayList<>();
	private final List<ServerPlayer> seized = new ArrayList<>();
	private final List<ServerPlayer> hit = new ArrayList<>();

	BossMoves(BenderNpc npc) {
		this.npc = npc;
	}

	/** True while an attack runs (the ordinary combat waits). */
	boolean busy() {
		return move != null;
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("npc.boss.moves");
	}

	private Bender bender() {
		return npc.bender();
	}

	/** Every tick while the boss fights {@code foes}. */
	void tick(ServerLevel level, List<ServerPlayer> foes, boolean enraged) {
		long now = level.getGameTime();
		if (foes.isEmpty()) {
			if (move != null) stop();
			return;
		}
		if (move == null) {
			if (now >= nextAt) choose(level, foes, now, enraged);
			return;
		}
		npc.getNavigation().stop();
		t++;
		switch (move) {
			case DRAGON_BREATH -> breath(level, foes);
			case LIGHTNING_VOLLEY -> volley(level, foes);
			case FIRE_RING -> ring(level, foes);
			case BLOOD_SLAM -> slam(level, foes);
			case ICE_FIELD -> iceField(level, foes);
			case WHIRLPOOL -> whirlpool(level, foes);
		}
	}

	private void choose(ServerLevel level, List<ServerPlayer> foes, long now, boolean enraged) {
		ConfigTree.Section c = cfg();
		RandomSource rnd = level.getRandom();
		List<Move> options = new ArrayList<>();
		boolean crowded = foes.stream().filter(p -> p.distanceToSqr(npc) < 6 * 6).count() >= 2
				|| foes.stream().anyMatch(p -> p.distanceToSqr(npc) < 3 * 3);
		if (npc.variant() == NpcVariant.IROH) {
			options.add(Move.DRAGON_BREATH);
			options.add(Move.LIGHTNING_VOLLEY);
			if (crowded) options.add(Move.FIRE_RING);
		} else {
			options.add(Move.BLOOD_SLAM);
			options.add(Move.ICE_FIELD);
			options.add(Move.WHIRLPOOL);
		}
		options.removeIf(m -> readyAt.getOrDefault(m, 0L) > now);
		if (crowded && options.contains(Move.FIRE_RING)) options = List.of(Move.FIRE_RING);
		if (options.isEmpty()) return;
		move = options.get(rnd.nextInt(options.size()));
		t = 0;
		marks.clear();
		seized.clear();
		hit.clear();
		float speed = enraged ? c.f("enragedCooldownScale") : 1f;
		readyAt.put(move, now + (long) (c.i(key(move) + "Cooldown") * speed));
		nextAt = now + (long) (c.i("gapTicks") * speed);
		ServerPlayer first = nearest(foes);
		aim = first == null ? npc.getLookAngle() : first.getEyePosition().subtract(npc.getEyePosition()).normalize();
		begin(level, foes);
	}

	private static String key(Move m) {
		return switch (m) {
			case DRAGON_BREATH -> "breath";
			case LIGHTNING_VOLLEY -> "volley";
			case FIRE_RING -> "ring";
			case BLOOD_SLAM -> "slam";
			case ICE_FIELD -> "ice";
			case WHIRLPOOL -> "whirlpool";
		};
	}

	/** How many marks a targeted attack sets: one per player, at least {@code min}. */
	private int count(List<ServerPlayer> foes, int min) {
		return Math.max(min, foes.size());
	}

	private void begin(ServerLevel level, List<ServerPlayer> foes) {
		switch (move) {
			case DRAGON_BREATH -> {
				AnimationSync.play(npc, "fire/inferno_blast_start");
				BendingSounds.play(npc, "npc.boss_breath");
			}
			case LIGHTNING_VOLLEY -> {
				AnimationSync.play(npc, "lightning/lightning_strike_charge");
				BendingSounds.play(npc, "lightning.charge");
			}
			case FIRE_RING -> {
				AnimationSync.play(npc, "fire/fire_slam");
				BendingSounds.play(npc, "npc.boss_ring");
			}
			case BLOOD_SLAM -> {
				AnimationSync.play(npc, "blood/puppet_master_start");
				BendingSounds.play(npc, "npc.boss_grab");
			}
			case ICE_FIELD -> {
				AnimationSync.play(npc, "water/icefall");
				BendingSounds.play(npc, "npc.boss_frost");
			}
			case WHIRLPOOL -> {
				AnimationSync.play(npc, "water/crashing_wave_charge");
				BendingSounds.play(npc, "npc.boss_whirlpool");
			}
		}
		npc.say("move_" + key(move));
	}

	private void stop() {
		move = null;
		t = 0;
		marks.clear();
		seized.clear();
		hit.clear();
	}

	// ------------------------------------------------------------------ Iroh

	/** Dragon's Breath: a wind-up, then a cone of fire sweeping from side to side across where the target stood. */
	private void breath(ServerLevel level, List<ServerPlayer> foes) {
		ConfigTree.Section c = cfg();
		int windup = c.i("breathWindup"), length = c.i("breathTicks");
		Vec3 eye = npc.getEyePosition();
		if (t < windup) {
			if (t % 3 == 0) Fx.send(level, "npc.boss_glow", eye, Vec3.ZERO, 1f, 0xFF7A1E);
			return;
		}
		float f = (t - windup) / (float) length;
		// the sweep: across the aim, out to each side and back
		double swing = Math.toRadians(c.f("breathSweepDegrees")) * Math.sin(f * Math.PI * 2);
		Vec3 dir = rotateY(aim, swing);
		if (t % 2 == 0) Fx.send(level, "npc.boss_breath", eye.add(dir.scale(0.8)), dir, (float) c.d("breathRange"), 0xFF7A1E);
		if ((t - windup) % 8 == 0) {
			for (ServerPlayer p : foes) {
				Vec3 to = p.position().add(0, p.getBbHeight() * 0.5, 0).subtract(eye);
				double d = to.length();
				if (d > c.d("breathRange") || to.normalize().dot(dir) < Math.cos(Math.toRadians(c.f("breathHalfAngle"))) || !sees(level, eye, p)) continue;
				if (BendingDamage.pierce(bender(), p, Abilities.FLAME_STREAM, BendingDamage.Kind.FIRE, c.f("breathDamage")) > 0) {
					BendingDamage.ignite(p, 4f);
				}
			}
		}
		if (t >= windup + length) {
			AnimationSync.play(npc, "fire/inferno_blast_end");
			stop();
		}
	}

	/** Lightning Volley: marks under every player, then a bolt on each mark. */
	private void volley(ServerLevel level, List<ServerPlayer> foes) {
		ConfigTree.Section c = cfg();
		int windup = c.i("volleyWindup");
		if (t == 8) {
			// the marks are set where they stand now: move off them
			int n = count(foes, 2);
			for (int k = 0; k < n; k++) marks.add(foes.get(k % foes.size()).position());
		}
		if (t > 8 && t < windup && t % 3 == 0) {
			for (Vec3 m : marks) Fx.send(level, "npc.boss_mark", m, Vec3.ZERO, (float) c.d("volleyRadius"), 0xB8D8FF);
		}
		if (t == windup) {
			AnimationSync.play(npc, "lightning/lightning_strike_release");
			Vec3 hand = npc.getEyePosition().add(npc.getLookAngle().scale(0.6)).add(0, -0.3, 0);
			for (Vec3 m : marks) {
				Vec3 sky = m.add(0, 14, 0);
				Fx.send(level, "lightning.bolt", sky, m.subtract(sky), 1f, 0xD8ECFF);
				Fx.send(level, "lightning.bolt", hand, sky.subtract(hand), 1f, 0xD8ECFF);
				BendingSounds.play(level, m, "lightning.impact", 1f);
				for (ServerPlayer p : foes) {
					if (p.position().distanceToSqr(m) < c.d("volleyRadius") * c.d("volleyRadius")) {
						BendingDamage.pierce(bender(), p, Abilities.LIGHTNING_STRIKE, BendingDamage.Kind.LIGHTNING, c.f("volleyDamage"));
					}
				}
			}
			stop();
		}
	}

	/** Ring of Fire: a ring of flame bursts out from his feet, throwing back and burning whoever it passes. */
	private void ring(ServerLevel level, List<ServerPlayer> foes) {
		ConfigTree.Section c = cfg();
		int windup = c.i("ringWindup"), grow = c.i("ringTicks");
		Vec3 at = npc.position();
		if (t < windup) {
			if (t % 3 == 0) Fx.send(level, "npc.boss_mark", at, Vec3.ZERO, 2.5f, 0xFF7A1E);
			return;
		}
		double r = c.d("ringRadius") * (t - windup) / (double) grow;
		Fx.send(level, "npc.boss_ring", at.add(0, 0.2, 0), Vec3.ZERO, (float) r, 0xFF7A1E);
		for (ServerPlayer p : foes) {
			if (hit.contains(p)) continue;
			Vec3 rel = p.position().subtract(at);
			double d = Math.hypot(rel.x, rel.z);
			// a jump clears it
			if (Math.abs(d - r) > 1.3 || rel.y > 1.4 || rel.y < -2) continue;
			hit.add(p);
			if (BendingDamage.pierce(bender(), p, Abilities.FIRE_SLAM, BendingDamage.Kind.FIRE, c.f("ringDamage")) > 0) {
				BendingDamage.ignite(p, 3f);
				Vec3 out = new Vec3(rel.x, 0, rel.z).normalize();
				BendingDamage.knockback(bender(), p, out, c.d("ringKnockback"), 0.45);
			}
		}
		if (t >= windup + grow) stop();
	}

	// ------------------------------------------------------------------ Hama

	/** Blood Slam: marks players, then lifts those she still sees and slams them down. */
	private void slam(ServerLevel level, List<ServerPlayer> foes) {
		ConfigTree.Section c = cfg();
		int windup = c.i("slamWindup");
		if (t == 1) {
			int n = Math.min(foes.size(), Math.max(1, (foes.size() + 1) / 2 + (npc.enraged() ? 1 : 0)));
			List<ServerPlayer> byDistance = new ArrayList<>(foes);
			byDistance.sort((a, b) -> Double.compare(a.distanceToSqr(npc), b.distanceToSqr(npc)));
			seized.addAll(byDistance.subList(0, n));
		}
		if (t < windup) {
			if (t % 3 == 0) for (ServerPlayer p : seized) Fx.send(level, "npc.boss_mark", p.position(), Vec3.ZERO, 1.4f, 0x8A1A3A);
			return;
		}
		if (t == windup) {
			// slipped free: out of her sight, or too far
			seized.removeIf(p -> !p.isAlive() || p.distanceToSqr(npc) > c.d("slamRange") * c.d("slamRange") || !sees(level, npc.getEyePosition(), p));
			AnimationSync.play(npc, "blood/puppet_master_loop");
			for (ServerPlayer p : seized) {
				BendingSounds.play(p, "blood.seize");
				Motion.set(p, new Vec3(0, c.d("slamLift"), 0));
			}
		}
		if (t > windup && t < windup + 12) {
			for (ServerPlayer p : seized) {
				Vec3 v = p.getDeltaMovement();
				Motion.set(p, new Vec3(v.x * 0.5, Math.max(v.y, 0.04), v.z * 0.5));
				p.resetFallDistance();
			}
		}
		if (t == windup + 12) {
			for (ServerPlayer p : seized) Motion.set(p, new Vec3(0, -2.6, 0));
		}
		if (t == windup + 16) {
			AnimationSync.play(npc, "blood/puppet_master_end");
			for (ServerPlayer p : seized) {
				p.resetFallDistance();
				BendingDamage.pierce(bender(), p, Abilities.PUPPET_MASTER, BendingDamage.Kind.WATER, c.f("slamDamage"));
				Fx.send(level, "npc.boss_ring", p.position().add(0, 0.1, 0), Vec3.ZERO, 2.5f, 0x8A1A3A);
				BendingSounds.play(p, "npc.boss_slam");
			}
			stop();
		}
	}

	/** Ice Field: frost spreads under everyone, then ice erupts there. */
	private void iceField(ServerLevel level, List<ServerPlayer> foes) {
		ConfigTree.Section c = cfg();
		int windup = c.i("iceWindup");
		if (t == 4) for (ServerPlayer p : foes) marks.add(p.position());
		if (t > 4 && t < windup && t % 3 == 0) {
			for (Vec3 m : marks) Fx.send(level, "npc.boss_mark", m, Vec3.ZERO, (float) c.d("iceRadius"), 0xA8E8FF);
		}
		if (t == windup) {
			for (Vec3 m : marks) {
				Fx.send(level, "npc.boss_ice", m, Vec3.ZERO, (float) c.d("iceRadius"), 0xA8E8FF);
				BendingSounds.play(level, m, "water.spike_hit", 1f);
				for (ServerPlayer p : foes) {
					if (p.position().distanceToSqr(m) > c.d("iceRadius") * c.d("iceRadius")) continue;
					if (BendingDamage.pierce(bender(), p, Abilities.ICEFALL, BendingDamage.Kind.WATER, c.f("iceDamage")) > 0) {
						p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2));
						Motion.add(p, new Vec3(0, 0.6, 0));
					}
				}
			}
			stop();
		}
	}

	/** Whirlpool: water swirls round her, dragging everyone in and hurting those it brings close. */
	private void whirlpool(ServerLevel level, List<ServerPlayer> foes) {
		ConfigTree.Section c = cfg();
		int windup = c.i("whirlpoolWindup"), length = c.i("whirlpoolTicks");
		Vec3 at = npc.position();
		double radius = c.d("whirlpoolRadius");
		if (t % 2 == 0) Fx.send(level, "npc.boss_whirlpool", at.add(0, 0.2, 0), Vec3.ZERO, (float) radius, 0x3A8AE6);
		if (t < windup) return;
		for (ServerPlayer p : foes) {
			Vec3 rel = p.position().subtract(at);
			double d = Math.hypot(rel.x, rel.z);
			if (d > radius || d < 0.5) continue;
			Vec3 in = new Vec3(-rel.x, 0, -rel.z).normalize();
			Vec3 round = new Vec3(-in.z, 0, in.x);
			Motion.add(p, in.scale(c.d("whirlpoolPull")).add(round.scale(c.d("whirlpoolPull") * 0.6)));
			if ((t - windup) % 10 == 0 && d < c.d("whirlpoolHurtRadius")) {
				BendingDamage.pierce(bender(), p, Abilities.CRASHING_WAVE, BendingDamage.Kind.WATER, c.f("whirlpoolDamage"));
			}
		}
		if (t >= windup + length) {
			AnimationSync.play(npc, "water/crashing_wave_release");
			stop();
		}
	}

	// ------------------------------------------------------------------ helpers

	private ServerPlayer nearest(List<ServerPlayer> foes) {
		ServerPlayer best = null;
		double bestD = Double.MAX_VALUE;
		for (ServerPlayer p : foes) {
			double d = p.distanceToSqr(npc);
			if (d < bestD) {
				bestD = d;
				best = p;
			}
		}
		return best;
	}

	private boolean sees(ServerLevel level, Vec3 from, ServerPlayer p) {
		return level.clip(new ClipContext(from, p.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc))
				.getType() == HitResult.Type.MISS;
	}

	private static Vec3 rotateY(Vec3 v, double a) {
		double cos = Math.cos(a), sin = Math.sin(a);
		return new Vec3(v.x * cos - v.z * sin, v.y, v.x * sin + v.z * cos).normalize();
	}
}
