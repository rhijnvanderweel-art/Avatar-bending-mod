package com.avatarbending.ability.earth;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.util.Attr;

/**
 * Earth 4 (toggle): rock climbs up the body and covers it completely except for a slit at the eyes (drawn for everyone
 * as an armour layer). Every hit, bending or not, is reduced by {@code damageReduction}; the absorbed part wears the
 * armour down and at {@code armorHealth} it breaks off. The bender is four times slower while wearing it.
 */
final class StoneArmor extends ActiveAbility {
	private static final Identifier SLOW = AvatarBending.id("stone_armor_slow");
	private float absorbed;
	private boolean broken;

	StoneArmor(Bender bender) {
		super(bender, Abilities.STONE_ARMOR);
	}

	@Override
	protected void onStart() {
		playAnim("earth/stone_armor_on");
		ConfigTree.Section c = cfg();
		Attr.set(entity(), Attributes.MOVEMENT_SPEED, SLOW, c.d("speedMultiplier") - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		EarthGuards.armor(entity(), this);
		setVisual(1);
		fired(false);
	}

	/** Takes its share of a hit; returns what gets through. Breaks when worn out. */
	float absorb(float amount) {
		if (harmless()) return amount;
		ConfigTree.Section c = cfg();
		float blocked = amount * c.f("damageReduction");
		absorbed += blocked;
		float health = c.f("armorHealth");
		// the visual darkens and cracks as the armour wears: 1 fresh, 2 cracked, 3 about to break
		setVisual(absorbed > health * 0.66f ? 3 : absorbed > health * 0.33f ? 2 : 1);
		Fx.send(level(), "earth.chip", entity().position().add(0, entity().getBbHeight() * 0.6, 0), Vec3.ZERO, 1f, 0);
		if (absorbed >= health && !broken) {
			broken = true;
			com.avatarbending.world.Scheduler.later(0, () -> finish(EndReason.FINISHED));
		}
		return amount - blocked;
	}

	@Override
	protected void onTick() {
		if (age > cfg().i("maxTicks")) finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		LivingEntity e = entity();
		Attr.clear(e, Attributes.MOVEMENT_SPEED, SLOW);
		EarthGuards.armor(e, null);
		playAnim("earth/stone_armor_off");
		Fx.send(level(), "earth.armor_off", e.position(), Vec3.ZERO, broken ? 1.5f : 1f, 0);
		cue(broken ? "earth.armor_break" : "earth.armor_off");
		startCooldown();
	}
}
