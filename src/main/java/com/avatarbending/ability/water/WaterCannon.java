package com.avatarbending.ability.water;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.Beams;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.water.WaterCombat;
import com.avatarbending.water.WaterDraw;

/**
 * Water 8 (charge, decision 115): while the button is held the bender draws water in and presses it into a ball between
 * their hands, smaller and denser the longer they charge; let go and it bursts out as a straight, high-pressure jet
 * for {@code beamTicksMin}-{@code beamTicksMax} ticks (by the charge) that follows the aim. Not long ({@code range}),
 * but it hits hard, pushes back and leaves everyone it touches wet for {@code wetSeconds}. Full moon: thicker, longer
 * and stronger. The jet is one of the clashing beams ({@link Beams}).
 * <p>
 * Public visual: 1-101 while charging (1 + charge percent), 200 + 2 x jet length while firing; +1000 at full moon.
 */
final class WaterCannon extends ActiveAbility {
	private boolean released;
	private boolean firing;
	private float power;
	private int fireStart;
	private int fireTicks;
	private boolean hitAny;
	private final Set<UUID> soaked = new HashSet<>();

	WaterCannon(Bender bender) {
		super(bender, Abilities.WATER_CANNON);
	}

	@Override
	protected void onStart() {
		WaterDraw.draw(bender, def, handPos(0.6));
		playAnim("water/water_cannon_charge");
		setVisual(moonFlag() + 1);
	}

	private int moonFlag() {
		return fullMoon ? 1000 : 0;
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (!released) {
			if (age > BendingConfig.get().i("input.maxChargeHoldTicks")) onRelease();
			else if (age % 3 == 0) {
				setVisual(moonFlag() + 1 + Math.round(charge() * 100));
				if (age % 6 == 0) Fx.send(level(), "water.cannon_charge", handPos(0.7), look(), 0.4f + charge(), fullMoon ? 1 : 0);
			}
			return;
		}
		if (!firing) {
			// the release animation's "release" frame starts the jet; if it never comes, give up
			if (age - fireStart > 20) finish(EndReason.FINISHED);
			return;
		}
		if (age - fireStart > fireTicks && !Beams.clashing(this)) {
			finish(EndReason.FINISHED);
			return;
		}
		jet(c);
	}

	@Override
	protected void onRelease() {
		if (released || ended()) return;
		holding = false;
		float minFraction = BendingConfig.get().f("stamina.chargeMinFraction");
		power = Math.max(minFraction, charge());
		if (!harmless() && !spend(cfg().f("staminaCost") * power)) {
			power = minFraction;
			if (!spend(cfg().f("staminaCost") * power)) {
				finish(EndReason.NO_STAMINA);
				return;
			}
		}
		released = true;
		fireStart = age;
		playAnim("water/water_cannon_release");
	}

	@Override
	protected void onEvent(String event) {
		if (!released || firing || !event.equals("release")) return;
		ConfigTree.Section c = cfg();
		firing = true;
		fireStart = age;
		fireTicks = Math.round(c.f("beamTicksMin") + (c.f("beamTicksMax") - c.f("beamTicksMin")) * power);
		playAnim("water/water_cannon_fire");
		cue("water.cannon_fire");
		Fx.send(level(), "water.cannon_burst", handPos(0.9), look(), 1f + power, fullMoon ? 1 : 0);
	}

	/** One tick of the jet: how far it reaches, whom it hits, and the beam others can clash with. */
	private void jet(ConfigTree.Section c) {
		ServerLevel level = level();
		LivingEntity user = entity();
		Vec3 origin = handPos(0.8);
		Vec3 dir = Beams.direction(this, look());
		double range = c.d("range");
		BlockHitResult wall = level.clip(new ClipContext(origin, origin.add(dir.scale(range)), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, user));
		double length = wall.getType() == HitResult.Type.MISS ? range : wall.getLocation().distanceTo(origin);
		Beams.update(this, user, def, origin, dir, length, c.d("radius"), fullMoon);
		length = Beams.clip(this, origin, length);
		setVisual(moonFlag() + 200 + (int) Math.round(length * 2));
		if (wall.getType() != HitResult.Type.MISS && age % 3 == 0) {
			Fx.send(level, "water.cannon_splash", wall.getLocation(), dir, (float) c.d("radius") * 2f, fullMoon ? 1 : 0);
			WaterCombat.quench(level, new AABB(wall.getBlockPos()).inflate(1));
		}
		if (age % Math.max(1, c.i("hitInterval")) != 0) return;
		double radius = c.d("radius");
		Vec3 end = origin.add(dir.scale(length));
		AABB box = new AABB(origin, end).inflate(radius + 1);
		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != user && e.isAlive() && !e.isSpectator() && !BendingDamage.sameRide(user, e))) {
			Vec3 center = target.position().add(0, target.getBbHeight() * 0.5, 0);
			Vec3 rel = center.subtract(origin);
			double along = rel.dot(dir);
			if (along < 0 || along > length) continue;
			if (rel.subtract(dir.scale(along)).length() > radius + target.getBbWidth() * 0.5) continue;
			float dealt = WaterCombat.hit(bender, target, def, c.f("damage") * (0.6f + 0.4f * power), dir, c.d("knockback"),
					c.d("knockbackUp"), harmless());
			if (soaked.add(target.getUUID()) || age % 20 == 0) WaterCombat.soak(target, c.f("wetSeconds"), harmless());
			if (dealt > 0) {
				cue("water.cannon_hit");
				if (!hitAny) {
					hitAny = true;
					if (bender.player() != null) Progression.awardHit(bender.player(), def);
				}
			}
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		Beams.remove(this);
		setVisual(0);
		if (!released) stopAnim("full");
		if (firing) {
			stopAnim("full");
			playAnim("water/water_cannon_end");
			Fx.send(level(), "water.cannon_end", handPos(0.9), look(), 1f, fullMoon ? 1 : 0);
		}
		if (released) {
			fired(hitAny);
			startCooldown();
		}
	}
}
