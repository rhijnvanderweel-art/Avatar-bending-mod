package com.avatarbending.bender;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Anything that bends: a player (driven by input packets) or an NPC bender (driven by AI goals). Abilities only talk
 * to this interface, so the same ability classes, animations and sounds work for both.
 */
public interface Bender {
	LivingEntity entity();

	default ServerLevel level() {
		return (ServerLevel) entity().level();
	}

	default long now() {
		return entity().level().getGameTime();
	}

	/** AIR, WATER, FIRE, EARTH or AVATAR. */
	Element element();

	/** The element whose passive and advantages apply: the element itself, or the avatar's slot-1 element. */
	Element mainElement();

	boolean blueFire();

	RuntimeState runtime();

	boolean hasAdvantage(Advantage advantage);

	boolean hasSub(SubElement sub);

	boolean inAvatarState();

	/** Bloodbending without the full moon (Hama only). */
	default boolean bloodbendsAnytime() {
		return false;
	}

	/** NPC water benders carry their own water (configurable). */
	boolean ignoresWaterSource();

	/** Only players earn bending exp. */
	boolean earnsExp();

	default boolean fighting() {
		return runtime().fighting();
	}

	default ServerPlayer player() {
		return entity() instanceof ServerPlayer p ? p : null;
	}

	default boolean isAvatar() {
		return element() == Element.AVATAR;
	}

	/** True if this bender has the passive of {@code passiveOf} (only the main element's passive counts). */
	default boolean hasPassive(Element passiveOf) {
		if (passiveOf == Element.AVATAR) return element() == Element.AVATAR;
		return mainElement() == passiveOf;
	}
}
