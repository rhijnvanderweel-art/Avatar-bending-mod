package com.avatarbending.ability.air;

import java.util.List;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.util.Motion;

/**
 * Air 7 (toggle): a ball of air around the bender, or (sneak + right click while looking at an entity within
 * {@code giveRange}) around that entity instead. It stops projectiles and anyone trying to walk in, lets its holder
 * breathe underwater, shrinks when it absorbs damage (see {@link WindSpheres}) and bursts in lava. The holder sneaking
 * dismisses it; the bender can also toggle it off.
 */
public final class WindSphere extends ActiveAbility {
	private LivingEntity holder;
	private double radius;
	private boolean formed;
	private boolean wasSneaking;

	WindSphere(Bender bender) {
		super(bender, Abilities.WIND_SPHERE);
	}

	float earthMultiplier() {
		return cfg().f("earthDamageMultiplier");
	}

	@Override
	protected void onStart() {
		LivingEntity user = entity();
		holder = user;
		if (user.isShiftKeyDown()) {
			LivingEntity target = lookTarget(user, cfg().d("giveRange"));
			if (target != null) holder = target;
		}
		wasSneaking = holder.isShiftKeyDown();
		playAnim(holder == user ? "air/wind_sphere_start" : "air/wind_sphere_give");
	}

	private static LivingEntity lookTarget(LivingEntity user, double range) {
		Vec3 eye = user.getEyePosition();
		Vec3 end = eye.add(user.getLookAngle().scale(range));
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(user, eye, end, new AABB(eye, end).inflate(1.0),
				e -> e instanceof LivingEntity le && le.isAlive() && !e.isSpectator(), range * range);
		return hit != null && hit.getEntity() instanceof LivingEntity le ? le : null;
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || formed) return;
		if (!holder.isAlive()) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		formed = true;
		radius = cfg().d("radius");
		// the animtest loop only shows the sphere: no protection, nobody pushed away
		if (!harmless()) WindSpheres.put(holder, this);
		updateVisual();
		fired(false);
	}

	@Override
	protected void onTick() {
		if (!formed) return;
		ConfigTree.Section c = cfg();
		if (age > c.i("maxTicks") || !holder.isAlive() || holder.isRemoved() || holder.isInLava()) {
			finish(EndReason.FINISHED);
			return;
		}
		boolean sneaking = holder.isShiftKeyDown();
		if (sneaking && !wasSneaking && age > 8) {
			finish(EndReason.TOGGLED_OFF);
			return;
		}
		wasSneaking = sneaking;
		if (holder.isUnderWater()) holder.setAirSupply(holder.getMaxAirSupply());
		if (harmless()) return;
		Vec3 center = holder.position().add(0, holder.getBbHeight() * 0.5, 0);
		double r = radius;
		List<Entity> near = level().getEntities(holder, new AABB(center, center).inflate(r + 2.0), e -> e != holder && !e.isSpectator());
		for (Entity e : near) {
			Vec3 ec = e.position().add(0, e.getBbHeight() * 0.5, 0);
			Vec3 out = ec.subtract(center);
			double dist = out.length();
			if (e instanceof Projectile proj) {
				// stop projectiles at the shell: bounce them back weakly
				if (dist < r + 1.2 && proj.getDeltaMovement().dot(out) < 0) {
					Motion.set(proj, proj.getDeltaMovement().scale(-0.25));
					absorb(1.0f);
				}
			} else if (e instanceof LivingEntity le && dist < r + le.getBbWidth() * 0.5) {
				// nobody walks in
				Vec3 push = dist < 1e-3 ? new Vec3(0, 0, 1) : new Vec3(out.x, 0, out.z).normalize();
				Motion.add(le, push.scale(c.d("pushStrength") * 0.3));
			}
		}
	}

	/** Shrinks the sphere by a hit; pops it when it no longer fits the holder. */
	void absorb(float amount) {
		if (!formed || ended()) return;
		radius -= amount * cfg().d("shrinkPerDamage");
		cue("air.sphere_hit");
		Fx.send(level(), "air.sphere_hit", holder.position().add(0, holder.getBbHeight() * 0.5, 0), Vec3.ZERO, (float) radius, 0xFFFFFF);
		if (radius < Math.max(cfg().d("minRadius"), holder.getBbHeight() * 0.55)) finish(EndReason.INTERRUPTED);
		else updateVisual();
	}

	private void updateVisual() {
		WindSpheres.setVisual(holder, (int) Math.round(radius * 100));
	}

	@Override
	protected void onEnd(EndReason reason) {
		if (holder != null) {
			WindSpheres.remove(holder, this);
			WindSpheres.setVisual(holder, 0);
			if (formed) {
				WindSpheres.popSound(level(), holder);
				Fx.send(level(), "air.sphere_pop", holder.position().add(0, holder.getBbHeight() * 0.5, 0), Vec3.ZERO, (float) radius, 0xFFFFFF);
			}
		}
		if (holder == entity()) playAnim("air/wind_sphere_end");
		startCooldown();
	}

	/** Who is inside the sphere; differs from the bender when the sphere was given away. */
	public LivingEntity holder() {
		return holder;
	}
}
