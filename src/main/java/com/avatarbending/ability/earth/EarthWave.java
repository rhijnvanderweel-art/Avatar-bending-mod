package com.avatarbending.ability.earth;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.EarthWaveMount;

/**
 * Earth 8 (toggle): the ground under the bender heaves up into a big rolling mound of earth that they stand on and
 * steer with their movement keys (much faster than running; it rolls up steps of a block, down slopes, and stops at
 * anything taller). Anyone the mound runs into takes damage and is thrown back hard. It cannot be ridden on water: on
 * water it collapses. Sneak, or toggle again, to step off.
 */
final class EarthWave extends ActiveAbility {
	private final Map<UUID, Integer> lastHit = new HashMap<>();
	private boolean hitAny;
	private EarthWaveMount mount;
	/** Mound position last tick (its movement decides where its front is). */
	private Vec3 lastPos;

	EarthWave(Bender bender) {
		super(bender, Abilities.EARTH_WAVE);
	}

	/** Start check: not in water, ground right below. */
	static String check(Bender b) {
		LivingEntity e = b.entity();
		if (e.isInWater()) return "not_in_water";
		return EarthCombat.groundBelow(b.level(), e.blockPosition().below(), 2) == null ? "no_ground" : null;
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		if (e.isPassenger()) e.stopRiding();
		BlockPos ground = EarthCombat.groundBelow(level(), e.blockPosition().below(), 2);
		double y = ground == null ? e.getY() : ground.getY() + 1.0;
		int material = ground == null ? 0 : EarthCombat.stateId(level().getBlockState(ground));
		mount = EarthWaveMount.spawn(bender, def, harmless(), new Vec3(e.getX(), y, e.getZ()), c.f("height"), material, c.i("maxTicks") + 40);
		lastPos = mount.position();
		com.avatarbending.net.Fx.send(level(), "earth.wave_rise", mount.position(), e.getLookAngle(), c.f("height"), material);
		playAnim("earth/earth_wave_start");
		setVisual(1);
		fired(false);
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready")) playAnim("earth/earth_wave_loop");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		if (mount == null || mount.isRemoved() || user.getVehicle() != mount || age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (age > 3 && mount.onFluid()) {
			finish(EndReason.INTERRUPTED); // rolled onto water: the earth sinks away
			return;
		}
		FallGuard.grant(user, 30);
		Vec3 now = mount.position();
		Vec3 moved = now.subtract(lastPos);
		lastPos = now;
		Vec3 flat = new Vec3(moved.x, 0, moved.z);
		if (flat.lengthSqr() < 0.004) return; // standing still: the mound only rolls (and hits) while moving
		Vec3 dir = flat.normalize();
		Vec3 front = now.add(dir.scale(1.8));
		AABB box = new AABB(front, front).inflate(1.6, 0.2, 1.6).expandTowards(0, c.f("height") + 1.8, 0);
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, box, e -> e != user && e.isAlive() && !e.isSpectator())) {
			Integer last = lastHit.get(e.getUUID());
			if (last != null && age - last < c.i("hitCooldownTicks")) continue;
			lastHit.put(e.getUUID(), age);
			float dealt = EarthCombat.hit(bender, e, def, c.f("damage"), dir, c.d("knockback"), c.d("knockbackUp"), harmless());
			com.avatarbending.net.Fx.send(level(), "earth.chip", e.position().add(0, 0.5, 0), dir, 1.5f, 0);
			cue("earth.wave_hit");
			if (dealt > 0 && !hitAny) {
				hitAny = true;
				if (bender.player() != null) Progression.awardHit(bender.player(), def);
			}
		}
		if (age % 3 == 0) {
			BlockPos below = BlockPos.containing(now.x, now.y - 0.5, now.z);
			com.avatarbending.net.Fx.send(level(), "earth.wave_trail", now, dir, 1f, EarthCombat.stateId(level().getBlockState(below)));
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		LivingEntity e = entity();
		if (mount != null) {
			if (e.getVehicle() == mount) e.stopRiding();
			com.avatarbending.net.Fx.send(level(), "earth.wave_collapse", mount.position(), e.getLookAngle(), cfg().f("height"), mount.material());
			mount.discard();
		}
		FallGuard.grant(e, 40);
		stopAnim("lower");
		playAnim("earth/earth_wave_end");
		cue("earth.wave_end");
		startCooldown();
	}
}
