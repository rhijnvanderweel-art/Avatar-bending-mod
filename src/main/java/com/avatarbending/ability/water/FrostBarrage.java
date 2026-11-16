package com.avatarbending.ability.water;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.IceSpike;
import com.avatarbending.net.Fx;
import com.avatarbending.water.WaterDraw;

/**
 * Water 7 (toggle): water from a source freezes into ice spikes floating around the bender's chest and head, all
 * pointing where they look (drawn for everyone from the visual flag: the number left, +100 for the big full-moon
 * spikes). Right click fires one, at most one every {@code fireCooldownTicks}; sneak + right click puts the barrage
 * away, and the spikes that are left drop to the ground and melt. Full moon: three big spikes that also soak.
 */
public final class FrostBarrage extends ActiveAbility {
	private int left;
	private int nextShot;
	private boolean big;

	FrostBarrage(Bender bender) {
		super(bender, Abilities.FROST_BARRAGE);
	}

	/**
	 * Where spike {@code i} of {@code n} floats around a bender at game time {@code t}: a slowly turning ring around
	 * the upper body, alternating between chest and head height. Shared by the server and the renderer (which passes
	 * the frame's interpolated time and facing). The time is a double: a float game time loses the partial tick after
	 * a few days of world time.
	 */
	public static Vec3 orbit(LivingEntity e, int i, int n, double t, boolean big) {
		return orbit(e, i, n, t, big, e.getYRot());
	}

	public static Vec3 orbit(LivingEntity e, int i, int n, double t, boolean big, float yaw) {
		double a = Math.toRadians(-yaw) + i * Math.PI * 2 / Math.max(1, n) + t * 0.035;
		double r = (big ? 1.25 : 0.95) * Math.max(0.6, e.getBbWidth() / 0.6);
		double h = e.getBbHeight() * (i % 2 == 0 ? 0.62 : 0.88) + Math.sin(t * 0.12 + i) * 0.05;
		return e.position().add(Math.sin(a) * r, h, Math.cos(a) * r);
	}

	@Override
	public boolean wantsRightPress(boolean sneaking) {
		return !sneaking;
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		left = c.i("spikes");
		big = c.f("spikeSize") >= 1.5f;
		playAnim("water/frost_barrage_on");
		WaterDraw.draw(bender, def, entity().position().add(0, entity().getBbHeight() * 0.7, 0));
		updateVisual();
	}

	private void updateVisual() {
		setVisual(left <= 0 ? 0 : left + (big ? 100 : 0));
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready")) playAnim("water/frost_barrage_loop");
	}

	@Override
	protected void onInput(InputAction action) {
		if (action == InputAction.RIGHT_PRESS) fire();
	}

	private void fire() {
		if (age < nextShot || left <= 0) return;
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		// the spike nearest the crosshair goes first
		int pick = 0;
		double best = -2;
		for (int i = 0; i < left; i++) {
			Vec3 p = orbit(user, i, left, level().getGameTime(), big).subtract(user.getEyePosition());
			double d = p.normalize().dot(look());
			if (d > best) {
				best = d;
				pick = i;
			}
		}
		Vec3 from = orbit(user, pick, left, level().getGameTime(), big);
		Vec3 aim = user.getEyePosition().add(look().scale(c.d("range")));
		IceSpike.shoot(bender, def, harmless(), from, aim.subtract(from), c.d("speed"), c.f("spikeSize"), c.f("damage"),
				c.d("knockback"), c.f("wetSeconds"), c.d("range"));
		Fx.send(level(), "water.spike_launch", from, look(), c.f("spikeSize"), 0);
		cue("water.spike_fire");
		playAnim(left % 2 == 0 ? "water/frost_barrage_fire_r" : "water/frost_barrage_fire_l");
		left--;
		nextShot = age + c.i("fireCooldownTicks");
		updateVisual();
		fired(false);
		if (left <= 0) finish(EndReason.FINISHED);
	}

	@Override
	protected void onTick() {
		if (age > cfg().i("maxTicks")) finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		// whatever is left drops to the ground and melts
		for (int i = 0; i < left; i++) {
			IceSpike.leftover(bender, def, orbit(user, i, left, level().getGameTime(), big), look(), c.f("spikeSize"), c.i("groundTicks"));
		}
		if (left > 0) cue("water.spike_drop");
		stopAnim("overlay");
		stopAnim("upper");
		playAnim("water/frost_barrage_off");
		startCooldown();
	}
}
