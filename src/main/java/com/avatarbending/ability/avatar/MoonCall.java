package com.avatarbending.ability.avatar;

import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.world.CelestialEvents;
import com.avatarbending.world.TimeConditions;

/**
 * Moon Call (Avatar State, bloodbending 2; decision 109): the avatar calls the full moon into the sky of their world,
 * day or night. While it hangs there every water bender in that world bends with the full moon's strength
 * (full-moon abilities, bloodbending), for {@code durationTicks} or until the avatar uses it again to send it away.
 * Like the other sub-bending moves it costs no Avatar State power but has a long cooldown, which starts when the moon
 * is sent away (decision 115). Called by day, it turns night: the world's clock sweeps forward to {@code nightTime}
 * over {@code nightSweepTicks}. Since round 8 it looks wrong on purpose: the ground trembles, and the moon swells far
 * too big, beats like a heart and cracks red while it lights the night (drawn by the client's SummonedMoonRenderer).
 */
final class MoonCall extends AvatarMove {
	MoonCall(Bender bender) {
		super(bender, Abilities.MOON_CALL);
	}

	/** Sending one's own moon away is free (no power, see AvatarMoves.check). */
	static boolean dismissing(Bender b) {
		return CelestialEvents.moonOf(b.level(), b.entity().getUUID());
	}

	@Override
	protected boolean costsPower() {
		return !dismissing(bender);
	}

	@Override
	protected void begin() {
		playAnim("avatar/moon_call");
		Vec3 at = entity().position().add(0, entity().getBbHeight() + 0.5, 0);
		if (dismissing(bender)) {
			if (!harmless()) CelestialEvents.dismissMoon(level());
			farFx(level(), "blood.moon_dismiss", at, Vec3.ZERO, 1f, 0, 128);
			cue("blood.moon_dismiss");
			// the long cooldown starts when the moon is sent away, so it can always be dismissed (decision 115)
			startCooldown();
		} else {
			if (!harmless()) {
				CelestialEvents.summonMoon(level(), entity().getUUID(), cfg().i("durationTicks"));
				// the sun races down and it turns night (decision 115)
				if (!TimeConditions.isNight(level())) CelestialEvents.sweepToTime(level(), cfg().i("nightTime"), cfg().i("nightSweepTicks"));
			}
			farFx(level(), "blood.moon_call", at, Vec3.ZERO, 1f, 0, 256);
			cue("blood.moon_call");
			// the ground trembles as the moon is dragged out of its place (decision 115)
			if (!harmless()) Cinematics.shake(level(), at, cfg().d("summonShakeRadius"), 0.5f, 40);
			fired(true);
		}
		finish(EndReason.FINISHED);
	}
}
