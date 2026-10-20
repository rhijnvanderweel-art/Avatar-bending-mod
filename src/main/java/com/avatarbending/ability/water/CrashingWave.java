package com.avatarbending.ability.water;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ChargedAbility;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.WaterWave;
import com.avatarbending.net.Fx;
import com.avatarbending.water.WaterDraw;

/**
 * Water 5 (charge): water gathers around the bender while the button is held; released, a wave rolls forward from in
 * front of them. A longer charge makes it wider, taller, faster, longer-reaching and stronger. If the bender jumped just
 * before pressing, they ride on top of the wave. Full moon: a longer charge; a full charge flashes and makes a huge wave
 * that hurts over and over and turns where its rider looks.
 */
final class CrashingWave extends ChargedAbility {
	private boolean ride;
	private boolean fullFlash;
	private int lastJump = -1000;

	CrashingWave(Bender bender) {
		super(bender, Abilities.CRASHING_WAVE);
	}

	@Override
	protected String chargeAnim() {
		return "water/crashing_wave_charge";
	}

	@Override
	protected String releaseAnim() {
		return "water/crashing_wave_release";
	}

	@Override
	protected String chargeChannel() {
		return "full";
	}

	@Override
	protected void onStart() {
		LivingEntity e = entity();
		// "jump right before using it": in the air when the button goes down (or see unleash)
		ride = airborne(e);
		WaterDraw.draw(bender, def, e.position().add(lookFlat().scale(1.2)).add(0, 0.6, 0));
		super.onStart();
		setVisual(1);
	}

	@Override
	protected void onTick() {
		super.onTick();
		if (released) return;
		ConfigTree.Section c = cfg();
		if (age % 4 == 0) Fx.send(level(), "water.gather", entity().position(), lookFlat(), 0.5f + charge(), fullMoon ? 1 : 0);
		if (!fullFlash && c.b("fullChargeBonus") && heldTicks >= c.i("maxChargeTicks")) {
			fullFlash = true;
			setVisual(2);
			Fx.send(level(), "water.wave_full", entity().position().add(0, 1, 0), Vec3.ZERO, 2f, 0);
			cue("water.wave_full");
		}
	}

	private static boolean airborne(LivingEntity e) {
		return !e.onGround() && !e.isInWater() && !e.isPassenger();
	}

	@Override
	protected void onInput(InputAction action) {
		super.onInput(action);
		if (action == InputAction.JUMP || action == InputAction.DOUBLE_JUMP) lastJump = age;
	}

	@Override
	protected void unleash() {
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		// also a jump just before letting go, or still in the air from one
		if (!e.isPassenger() && (airborne(e) || age - lastJump <= c.i("rideJumpWindowTicks"))) ride = true;
		float p = fullFlash ? 1f : power;
		Vec3 dir = lookFlat();
		Vec3 start = e.position().add(dir.scale(ride ? 0.2 : 1.6));
		BlockPos below = BlockPos.containing(start.x, start.y + 0.5, start.z);
		for (int i = 0; i < 4 && !level().getBlockState(below.below()).isSolid() && level().getFluidState(below.below()).isEmpty(); i++) {
			below = below.below();
		}
		start = new Vec3(start.x, below.getY(), start.z);
		WaterWave.Params params = new WaterWave.Params(
				lerp(c.f("widthMin"), c.f("widthMax"), p), lerp(c.f("heightMin"), c.f("heightMax"), p),
				lerp(c.d("speedMin"), c.d("speedMax"), p), lerp(c.d("rangeMin"), c.d("rangeMax"), p),
				lerp(c.f("damageMin"), c.f("damageMax"), p), lerp(c.d("knockbackMin"), c.d("knockbackMax"), p),
				c.i("hitInterval"), c.d("carryStrength"), c.i("wallTolerance"), c.b("steerable") ? c.d("steerDegreesPerTick") : 0,
				fullFlash);
		WaterWave.spawn(bender, def, harmless(), start, dir, params, ride && !harmless());
		setVisual(0);
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static double lerp(double a, double b, float t) {
		return a + (b - a) * t;
	}
}
