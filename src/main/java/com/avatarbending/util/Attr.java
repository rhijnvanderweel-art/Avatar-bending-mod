package com.avatarbending.util;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * Transient attribute modifiers (never saved, so a crash or relog can never leave them behind). Attributes are synced
 * to the client, so speed, jump and gravity changes feel smooth for players, unlike velocity pushes.
 */
public final class Attr {
	private Attr() {
	}

	public static void set(LivingEntity e, Holder<Attribute> attribute, Identifier id, double amount, AttributeModifier.Operation op) {
		AttributeInstance inst = e.getAttribute(attribute);
		if (inst == null) return;
		AttributeModifier current = inst.getModifier(id);
		if (current != null && current.amount() == amount && current.operation() == op) return;
		if (current != null) inst.removeModifier(id);
		inst.addTransientModifier(new AttributeModifier(id, amount, op));
	}

	public static void clear(LivingEntity e, Holder<Attribute> attribute, Identifier id) {
		AttributeInstance inst = e.getAttribute(attribute);
		if (inst != null && inst.getModifier(id) != null) inst.removeModifier(id);
	}
}
