package com.avatarbending.bender;

import java.util.Locale;

import com.mojang.serialization.Codec;

/**
 * Learned advantages. {@link #MOON} unlocks the full-moon variants of water abilities, {@link #SUN} the noon variant
 * of Inferno Blast. Water benders own MOON and fire benders own SUN by element; avatars own the one of their main
 * element and can learn one extra.
 */
public enum Advantage {
	MOON(Element.WATER),
	SUN(Element.FIRE);

	public static final Codec<Advantage> CODEC = Codec.STRING.xmap(Advantage::byName, Advantage::id);

	private final Element owner;

	Advantage(Element owner) {
		this.owner = owner;
	}

	/** The element this advantage belongs to. */
	public Element owner() {
		return owner;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Advantage byName(String name) {
		return valueOf(name.toUpperCase(Locale.ROOT));
	}
}
