package com.avatarbending.ability.avatar;

import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.world.CelestialEvents;

/**
 * Moon Call (Avatar State, bloodbending 2; decision 109): the avatar calls the full moon into the sky of their world,
 * day or night. While it hangs there every water bender in that world bends with the full moon's strength
 * (full-moon abilities, bloodbending), for {@code durationTicks} or until the avatar uses it again to send it away
 * (sending it away costs no power).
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
		} else {
			if (!harmless()) CelestialEvents.summonMoon(level(), entity().getUUID(), cfg().i("durationTicks"));
			farFx(level(), "blood.moon_call", at, Vec3.ZERO, 1f, 0, 256);
			cue("blood.moon_call");
			fired(true);
		}
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
