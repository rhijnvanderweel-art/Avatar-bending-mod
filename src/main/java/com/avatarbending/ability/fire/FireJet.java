package com.avatarbending.ability.fire;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;
import com.avatarbending.world.Craters;

/**
 * Fire 3 (hold, decision 128): Fire Jet, which replaced Crescent Kick. Fire roars out of the bender's feet and they fly
 * like a jet pack where they look, as long as the button is held: starting at {@code startSpeed}, faster the longer they
 * fly ({@code acceleration} a tick) up to {@code maxSpeed}. Flying into something at speed is a crash: a crater
 * (wider and deeper the faster they went, but never big), and whoever is near is hurt, burned and thrown, more the
 * faster it was. The flyer is never hurt by the landing.
 *
 * <p>A player flies on their own client (the push is applied there every tick from the public visual this sets, so the
 * flight is smooth), the server keeps track of how fast they really go from where they are, and finds the crash: a
 * sudden stop at speed with something solid, or someone, just ahead. Others fly by the server's push.
 */
final class FireJet extends ActiveAbility {
	private Vec3 last;
	private Vec3 lastDir = Vec3.ZERO;
	/** Blocks a tick, measured: now and the fastest of the last few ticks. */
	private double speed, peak;
	private final double[] recent = new double[4];
	private boolean crashed;

	FireJet(Bender bender) {
		super(bender, Abilities.FIRE_JET);
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		last = e.position();
		playAnim("fire/fire_jet_start");
		setVisual(1);
		if (e.onGround()) Motion.add(e, new Vec3(0, c.d("liftoff"), 0));
		FallGuard.grant(e, c.i("maxTicks") + c.i("fallGuardTicks"));
		BendingSounds.play(e, "fire.jet_start", 1.4f);
		Fx.send(level(), "fire.jet_start", e.position(), new Vec3(0, -1, 0), 1f, FireCombat.color(bender));
	}

	/** How fast a flight {@code age} ticks old should go (the same on the flyer's client). */
	static double targetSpeed(ConfigTree.Section c, int age) {
		return Math.min(c.d("maxSpeed"), c.d("startSpeed") + c.d("acceleration") * age);
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		if (age == 6) playAnim("fire/fire_jet_loop");
		if (age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		Vec3 pos = e.position();
		Vec3 moved = pos.subtract(last);
		last = pos;
		speed = moved.length();
		System.arraycopy(recent, 1, recent, 0, recent.length - 1);
		recent[recent.length - 1] = speed;
		double was = peak;
		peak = 0;
		for (double r : recent) peak = Math.max(peak, r);
		// not a player: the server pushes it
		if (!(e instanceof net.minecraft.server.level.ServerPlayer)) {
			Vec3 want = look().scale(targetSpeed(c, age));
			Motion.set(e, e.getDeltaMovement().add(want.subtract(e.getDeltaMovement()).scale(c.d("steer"))));
		}
		if (age % 8 == 0) BendingSounds.play(e, "fire.jet_loop", 0.6f + 0.6f * (float) Math.min(1.0, speed / Math.max(0.1, c.d("maxSpeed"))));
		// a crash: it was going fast and has all but stopped, with something just ahead
		if (age > 4 && was >= c.d("crashMinSpeed") && speed < was * 0.35) {
			Vec3 impact = impact(e, was);
			if (impact != null) {
				crash(impact, was);
				return;
			}
		}
		if (moved.lengthSqr() > 1e-4) lastDir = moved.normalize();
		// into someone at speed
		if (speed >= c.d("crashMinSpeed")) {
			AABB ahead = e.getBoundingBox().expandTowards(moved.scale(1.5)).inflate(0.4);
			List<LivingEntity> hit = level().getEntitiesOfClass(LivingEntity.class, ahead, t -> t != e && t.isAlive() && !t.isSpectator()
					&& !BendingDamage.sameRide(e, t));
			if (!hit.isEmpty()) crash(hit.getFirst().position(), speed);
		}
	}

	/** Where the flyer hit something solid along the way they were going, or null. */
	private Vec3 impact(LivingEntity e, double at) {
		Vec3 from = e.position().add(0, e.getBbHeight() * 0.5, 0);
		Vec3 dir = lastDir.lengthSqr() < 1e-6 ? look() : lastDir;
		HitResult hit = level().clip(new ClipContext(from, from.add(dir.scale(at + 1.6)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
		if (hit.getType() == HitResult.Type.BLOCK) return hit.getLocation();
		// straight down into the ground counts too
		if (e.onGround() && dir.y < -0.35) return e.position();
		return null;
	}

	/** The crash: a crater and a blast as big as the speed, the flyer stopped and unhurt. */
	private void crash(Vec3 at, double v) {
		if (bender.player() != null && !harmless()) {
			com.avatarbending.advancement.Achievements.fire(bender.player(), com.avatarbending.advancement.Achievements.FIRE_JET_CRASH, v);
		}
		if (crashed) return;
		crashed = true;
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		LivingEntity e = entity();
		float f = (float) Mth.clamp((v - c.d("crashMinSpeed")) / Math.max(0.05, c.d("maxSpeed") - c.d("crashMinSpeed")), 0.0, 1.0);
		double radius = Mth.lerp(f, c.d("craterRadiusMin"), c.d("craterRadiusMax"));
		float damage = Mth.lerp(f, c.f("damageMin"), c.f("damageMax"));
		if (!harmless()) {
			Craters.blast(level, BlockPos.containing(at), radius, radius * c.d("craterDepth"), FireCombat.hardnessLimit(c), true);
			double reach = radius * c.d("blastRadiusScale");
			for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(reach), t -> t != e && t.isAlive() && !t.isSpectator())) {
				double d = t.position().distanceTo(at);
				if (d > reach) continue;
				float k = (float) (1.0 - d / reach * 0.6);
				if (BendingDamage.hurt(bender, t, def, BendingDamage.Kind.FIRE, damage * k) > 0) {
					BendingDamage.ignite(t, c.f("igniteSeconds"));
					BendingDamage.knockback(bender, t, t.position().subtract(at), c.d("knockback") * (0.5 + f), 0.35 + 0.3 * f);
				}
			}
		}
		Motion.set(e, Vec3.ZERO);
		FallGuard.grant(e, c.i("fallGuardTicks"));
		e.resetFallDistance();
		BendingSounds.play(level, at, "fire.jet_crash", 1.2f + f);
		Fx.send(level, "fire.jet_crash", at, lastDir, (float) radius, FireCombat.color(bender));
		Cinematics.shake(level, at, 16 + radius * 6, 0.25f + 0.45f * f, 12);
		fired(true);
		finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		LivingEntity e = entity();
		FallGuard.grant(e, cfg().i("fallGuardTicks"));
		e.resetFallDistance();
		stopAnim("full");
		if (!crashed) {
			BendingSounds.play(e, "fire.jet_end", 1f);
			fired(false);
		}
		startCooldown();
	}
}
