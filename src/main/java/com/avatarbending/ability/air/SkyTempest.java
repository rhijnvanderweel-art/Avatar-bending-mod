package com.avatarbending.ability.air;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.combat.Hover;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.AirProjectile;
import com.avatarbending.net.Fx;
import com.avatarbending.util.Motion;

/**
 * Air 8 (tap): launches the bender about {@code riseBlocks} up, then they hang in the air, unable to move, firing air
 * slices (horizontal, vertical and diagonal) wherever they look, for {@code hoverTicks}. Players hover through
 * temporary flight with zero flying speed (restored on every end, and on the next join if the server stopped
 * mid-hover); other entities through no-gravity. Landing afterwards causes no fall damage.
 */
public final class SkyTempest extends ActiveAbility {
	private enum Phase { WINDUP, RISING, HOVER }

	private Phase phase = Phase.WINDUP;
	private double lastY;
	private int phaseAge;
	private int slices;

	SkyTempest(Bender bender) {
		super(bender, Abilities.SKY_TEMPEST);
	}

	@Override
	protected void onStart() {
		playAnim("air/sky_tempest_launch");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		if (phase == Phase.WINDUP) {
			launch();
		} else if (phase == Phase.HOVER) {
			fireSlice();
		}
	}

	private void launch() {
		LivingEntity e = entity();
		Motion.set(e, new Vec3(0, launchVelocity(cfg().d("riseBlocks")), 0));
		// decision 128: everyone near sees the vortex that throws the bender into the sky (scale: how high it reaches)
		Fx.send(level(), "air.tempest_launch", e.position(), new Vec3(0, 1, 0), (float) cfg().d("riseBlocks"), 0xFFFFFF);
		FallGuard.grant(e, cfg().i("fallImmunityTicks"));
		phase = Phase.RISING;
		phaseAge = 0;
		lastY = e.getY();
		fired(false);
		startCooldown();
	}

	/** Upward speed that reaches about {@code height} blocks with vanilla gravity and air drag. */
	static double launchVelocity(double height) {
		double lo = 0.1, hi = 6.0;
		for (int i = 0; i < 40; i++) {
			double mid = (lo + hi) / 2, y = 0, vy = mid;
			while (vy > 0) {
				y += vy;
				vy = (vy - 0.08) * 0.98;
			}
			if (y < height) lo = mid;
			else hi = mid;
		}
		return hi;
	}

	@Override
	protected void onTick() {
		LivingEntity e = entity();
		phaseAge++;
		ConfigTree.Section c = cfg();
		switch (phase) {
			case WINDUP -> {
			}
			case RISING -> {
				boolean stalled = e.getY() <= lastY + 0.02 && phaseAge > 3;
				lastY = e.getY();
				if (stalled || phaseAge > 40) startHover();
			}
			case HOVER -> {
				if (phaseAge > c.i("hoverTicks")) {
					finish(EndReason.FINISHED);
					return;
				}
				if (Hover.droppedOut(e)) {
					finish(EndReason.INTERRUPTED); // the player stopped flying (double jump): let them fall
					return;
				}
				if (!(e instanceof ServerPlayer)) Motion.set(e, Vec3.ZERO);
				if (phaseAge % c.i("sliceIntervalTicks") == 0) {
					playAnim(slices++ % 2 == 0 ? "air/sky_tempest_slice_r" : "air/sky_tempest_slice_l");
				}
			}
		}
	}

	private void startHover() {
		LivingEntity e = entity();
		phase = Phase.HOVER;
		phaseAge = 0;
		Motion.set(e, Vec3.ZERO);
		playAnim("air/sky_tempest_loop");
		setVisual(1);
		Hover.start(e);
	}

	private void fireSlice() {
		ConfigTree.Section c = cfg();
		float roll = (float) (entity().getRandom().nextInt(4) * 45);
		AirProjectile.spawn(bender, def, harmless(), AirProjectile.SLICE, handPos(0.8), look(), c.d("sliceSpeed"),
				(float) c.d("sliceWidth"), (float) c.d("sliceDamage"), 0.5f, 0.1f, c.d("sliceRange"), roll);
	}

	@Override
	protected void onEnd(EndReason reason) {
		LivingEntity e = entity();
		if (phase == Phase.HOVER) {
			Hover.stop(e);
			stopAnim("lower");
			playAnim("air/sky_tempest_end");
			cue("air.tempest_end");
		}
		if (phase != Phase.WINDUP) FallGuard.grant(e, cfg().i("fallImmunityTicks"));
	}
}
