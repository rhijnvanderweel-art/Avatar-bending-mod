package com.avatarbending.ability.elite;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;

/**
 * Elite air 3, Tempest Wall (charge): the bender puts both hands together, thrusts them forward and stands steady,
 * held in place while the wind gathers ({@code maxChargeTicks}). Let go once charged ({@code minCharge}) and an
 * enormous blast leaves the hands: narrow at the fists, it fans out to a wall of wind {@code width} wide within
 * {@code spreadDistance} and its front races out to {@code length} ahead over {@code growTicks} (decision 120), up to
 * {@code height} high, and it roars on for {@code blastTicks}. Everyone inside takes {@code damagePerTick} every tick and is driven along with the
 * wind and slowed, so it is very hard to get out of it.
 */
final class TempestWall extends EliteAbility {
	private Vec3 origin;
	private Vec3 dir;
	private int blastFrom = -1;
	private boolean anyHit;

	TempestWall(Bender bender) {
		super(bender, Abilities.ELITE_TEMPEST_WALL);
	}

	@Override
	protected void onStart() {
		playAnim("elite/air_tempest_charge");
		EliteEntry.hold(entity(), true);
		BendingSounds.play(level(), entity().position(), "elite.tempest_charge", 1f);
		Fx.sendSeeded(level(), "elite.tempest_charge", entity().position(), lookFlat(), cfg().i("maxChargeTicks"), 0xE8F4FF,
				entity().getId(), 64);
	}

	@Override
	protected void onRelease() {
		ConfigTree.Section c = cfg();
		if (charge() < c.f("minCharge")) {
			finish(EndReason.RELEASED);
			return;
		}
		origin = entity().position();
		dir = lookFlat();
		blastFrom = age;
		playAnim("elite/air_tempest_release");
		Fx.send(level(), "elite.tempest_wall", origin.add(0, 0.2, 0), dir.scale(c.d("length")), (float) c.d("width"), c.i("blastTicks"));
		BendingSounds.play(level(), origin.add(dir.scale(8)), "elite.tempest_wall", 2f);
		shake(origin, 40, 0.5f, c.i("blastTicks"));
		startCooldown();
	}

	@Override
	protected void onTick() {
		if (blastFrom < 0) return;
		ConfigTree.Section c = cfg();
		if (age - blastFrom > c.i("blastTicks")) {
			fired(anyHit);
			finish(EndReason.FINISHED);
			return;
		}
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		double halfW = c.d("width") / 2, len = c.d("length"), h = c.d("height");
		// decision 120: the blast leaves the fists narrow, fans out to its full width within spreadDistance, and its
		// front races out to the full length over growTicks; only what the wind has reached is in it
		double front = len * Math.pow(Math.min(1.0, (age - blastFrom + 1) / Math.max(1.0, c.d("growTicks"))), 0.7);
		Vec3 far = origin.add(dir.scale(len));
		AABB box = new AABB(origin, far).inflate(Math.abs(side.x) * halfW + 1, 0, Math.abs(side.z) * halfW + 1).expandTowards(0, h, 0)
				.expandTowards(0, -2, 0);
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, box, e -> e != entity() && e.isAlive() && !e.isSpectator())) {
			Vec3 rel = e.position().subtract(origin);
			double along = rel.dot(dir), across = rel.dot(side);
			double widthHere = fanHalfWidth(c, along);
			if (along < 0.5 || along > front || Math.abs(across) > widthHere || rel.y > h * Math.min(1, along / c.d("spreadDistance") + 0.15)
					|| rel.y < -3) continue;
			anyHit |= hit(e, BendingDamage.Kind.AIR, c.f("damagePerTick"), dir, 0, 0) > 0;
			if (harmless()) continue;
			// held in the wind: carried along and pulled towards the middle, so stepping out sideways is nearly hopeless
			Vec3 push = dir.scale(c.d("drift")).add(side.scale(-Math.signum(across) * c.d("pullIn") * Math.min(1, widthHere / halfW)));
			Motion.set(e, push.add(0, Math.max(-0.08, e.getDeltaMovement().y * 0.5), 0));
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 10, 3, false, false, false));
		}
	}

	/** Half the blast's width {@code along} blocks out from the fists: narrow at the hands, full from spreadDistance on. */
	static double fanHalfWidth(ConfigTree.Section c, double along) {
		double start = c.d("startWidth") / 2, full = c.d("width") / 2;
		return start + (full - start) * Math.min(1.0, Math.max(0.0, along) / Math.max(1.0, c.d("spreadDistance")));
	}

	@Override
	protected void onEnd(EndReason reason) {
		EliteEntry.hold(entity(), false);
		if (blastFrom < 0) startCooldown();
	}
}
