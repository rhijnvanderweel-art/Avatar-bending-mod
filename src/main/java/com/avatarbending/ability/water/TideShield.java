package com.avatarbending.ability.water;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.DamageReducers;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.AirProjectile;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.entity.IceSpike;
import com.avatarbending.net.Fx;
import com.avatarbending.util.Motion;
import com.avatarbending.water.WaterCombat;
import com.avatarbending.water.WaterDraw;
import com.avatarbending.world.Scheduler;

/**
 * Water 2 (hold right click, base slot): a curved shield of water in front of the bender. From the front it stops every
 * bending attack (lightning aside), projectiles, melee hits and creatures walking in. Every hit wears it down (fire
 * twice as fast); worn out, it bursts. Full moon: bigger, lasts longer, and fire wears it no faster than anything else.
 */
final class TideShield extends ActiveAbility {
	private static final Map<UUID, TideShield> UP = new HashMap<>();

	private float health;
	private float maxHealth;
	private boolean formed;
	private boolean burst;

	TideShield(Bender bender) {
		super(bender, Abilities.TIDE_SHIELD);
	}

	static void init() {
		BendingDamage.addDefense((target, attacker, ability, kind, amount, from) -> {
			TideShield s = UP.get(target.getUUID());
			if (s == null || s.ended() || !s.faces(from)) return amount;
			s.absorb(amount, kind == BendingDamage.Kind.FIRE, from);
			return 0;
		});
		// ordinary hits from the front (swords, arrows that got through): the water takes them too
		DamageReducers.add((target, source, amount) -> {
			TideShield s = UP.get(target.getUUID());
			if (s == null || s.ended() || source.is(BendingDamage.BENDING_TAG)) return amount;
			Vec3 from = source.getSourcePosition();
			if (from == null || !s.faces(from)) return amount;
			s.absorb(amount, isFire(source), from);
			return 0;
		});
	}

	private static boolean isFire(DamageSource source) {
		return source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE);
	}

	static void clear() {
		UP.clear();
	}

	/** True if {@code target} holds up a Tide Shield facing {@code from}. */
	static boolean shielded(LivingEntity target, Vec3 from) {
		TideShield s = UP.get(target.getUUID());
		return s != null && !s.ended() && s.faces(from);
	}

	/** Bending that is not damage (a freeze, bloodbending) comes from {@code from}: true if the shield took it. */
	static boolean takes(LivingEntity target, Vec3 from, float wear) {
		if (!shielded(target, from)) return false;
		UP.get(target.getUUID()).absorb(wear, false, from);
		return true;
	}

	@Override
	protected void onStart() {
		playAnim("water/tide_shield_start");
		WaterDraw.draw(bender, def, center());
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || formed) return;
		formed = true;
		maxHealth = health = cfg().f("health");
		UP.put(entity().getUUID(), this);
		playAnim("water/tide_shield_loop");
		updateVisual();
		fired(false);
	}

	/** Where the shield stands: in front of the bender's eyes, a little below. */
	Vec3 center() {
		return entity().getEyePosition().add(look().scale(cfg().d("distance"))).add(0, -0.3, 0);
	}

	/** True if something at {@code from} is in front of the bender (within the shield's angle). */
	boolean faces(Vec3 from) {
		Vec3 to = from.subtract(entity().getEyePosition());
		if (to.lengthSqr() < 1e-4) return true;
		double dot = to.normalize().dot(look());
		return dot >= Math.cos(Math.toRadians(cfg().d("frontDegrees")));
	}

	/** A hit on the shield wears it down; worn out, it bursts. */
	void absorb(float amount, boolean fire, Vec3 from) {
		if (burst) return;
		float wear = amount * (fire ? cfg().f("fireWearMultiplier") : 1f);
		health -= wear;
		Vec3 c = center();
		Vec3 dir = from.subtract(c);
		Fx.send(level(), "water.shield_hit", c, dir.lengthSqr() < 1e-4 ? look() : dir.normalize(), (float) cfg().d("radius"), fire ? 1 : 0);
		cue(fire ? "water.shield_hiss" : "water.shield_hit");
		if (fire) WaterCombat.steam(level(), c, 1f);
		if (health <= 0) {
			burst = true;
			Fx.send(level(), "water.shield_burst", c, look(), (float) cfg().d("radius"), 0);
			cue("water.shield_burst");
			Scheduler.later(0, () -> finish(EndReason.INTERRUPTED));
		} else {
			updateVisual();
		}
	}

	/** Visual flag: 1 normal, 2 full moon; tens = how worn it is (0-3). */
	private void updateVisual() {
		int wear = maxHealth <= 0 ? 0 : Math.min(3, (int) ((1f - health / maxHealth) * 4f));
		setVisual((fullMoon ? 2 : 1) + 10 * wear);
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (!formed || harmless()) return; // animtest: the shield is shown, it pushes and swallows nothing
		LivingEntity user = entity();
		Vec3 center = center();
		Vec3 look = look();
		double r = c.d("radius");
		for (Entity e : level().getEntities(user, new AABB(center, center).inflate(r + 1.5),
				e -> e.isAlive() && !e.isSpectator() && e.getVehicle() != user)) {
			Vec3 rel = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(center);
			double along = rel.dot(look);
			double lateral = rel.subtract(look.scale(along)).length();
			if (lateral > r + e.getBbWidth() * 0.5 || Math.abs(along) > 1.2) continue;
			if (e instanceof BendingEffectEntity fx && isAttack(fx) && !ownedByUser(fx, user)) {
				if (fx.getDeltaMovement().dot(look) < 0) block(fx);
			} else if (e instanceof Projectile proj) {
				if (proj.getOwner() != user && proj.getDeltaMovement().dot(look) < 0) {
					Motion.set(proj, proj.getDeltaMovement().scale(-0.2).add(0, -0.1, 0));
					absorb(3f, proj.isOnFire(), proj.position());
				}
			} else if (e instanceof LivingEntity le && along > -0.6) {
				// nobody walks through the water from the front
				Motion.add(le, look.scale(c.d("pushStrength") * 0.3));
			}
		}
		if (c.b("extinguish") && age % 4 == 0) WaterCombat.quench(level(), new AABB(center, center).inflate(r, r, r));
	}

	private static boolean isAttack(BendingEffectEntity e) {
		return e instanceof FireProjectile || e instanceof AirProjectile || e instanceof IceSpike
				|| (e instanceof EarthBoulder b && (b.state() == EarthBoulder.FLYING || b.state() == EarthBoulder.FALLING));
	}

	private static boolean ownedByUser(BendingEffectEntity e, LivingEntity user) {
		return e.ownerEntity() == user;
	}

	/** A bending projectile hits the water: it is stopped and swallowed. */
	private void block(BendingEffectEntity fx) {
		boolean fire = fx instanceof FireProjectile;
		float wear = fx instanceof EarthBoulder ? 8f : 4f;
		absorb(wear * Math.max(1f, fx.size()), fire, fx.position());
		fx.discard();
	}

	@Override
	protected void onEnd(EndReason reason) {
		UP.remove(entity().getUUID(), this);
		stopAnim("upper");
		playAnim("water/tide_shield_end");
		if (formed && !burst) {
			Fx.send(level(), "water.shield_fall", center(), look(), (float) cfg().d("radius"), 0);
			cue("water.shield_end");
		}
		startCooldown();
	}
}
