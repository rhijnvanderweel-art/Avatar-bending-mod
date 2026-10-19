package com.avatarbending.bender;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.util.Attr;

/**
 * Passives that live on attributes. Light Step (air): fall damage times {@code passives.lightStepFallDamageMultiplier}
 * through the vanilla fall-damage-multiplier attribute, only for air benders and air-main avatars. Checked once a
 * second, so element changes, avatar choices and respawns are picked up without extra hooks.
 */
public final class Passives {
	public static final Identifier LIGHT_STEP = AvatarBending.id("light_step");

	private Passives() {
	}

	public static void tick(ServerPlayer player, Bender bender) {
		if (player.tickCount % 20 != 0) return;
		apply(player, bender);
	}

	public static void apply(LivingEntity entity, Bender bender) {
		if (bender != null && bender.hasPassive(Element.AIR)) {
			double mult = BendingConfig.get().d("passives.lightStepFallDamageMultiplier");
			Attr.set(entity, Attributes.FALL_DAMAGE_MULTIPLIER, LIGHT_STEP, mult - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		} else {
			Attr.clear(entity, Attributes.FALL_DAMAGE_MULTIPLIER, LIGHT_STEP);
		}
	}
}
