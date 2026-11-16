package com.avatarbending.bender;

import java.util.Locale;

import com.mojang.serialization.Codec;

/** A bender's element. {@link #AVATAR} can learn from all four; its main element is decided by avatar slot 1. */
public enum Element {
	AIR(0xE8892B),
	WATER(0x2E6FD8),
	FIRE(0xD7263D),
	EARTH(0x3F7D32),
	AVATAR(0x4FB3FF);

	public static final Codec<Element> CODEC = Codec.STRING.xmap(Element::byName, Element::id);
	public static final Element[] CLASSIC = {AIR, WATER, FIRE, EARTH};

	private final int color;

	Element(int color) {
		this.color = color;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** Main HUD/UI tint of the element (ARGB without alpha). */
	public int color() {
		return color;
	}

	public String translationKey() {
		return "element.avatarbending." + id();
	}

	public static Element byName(String name) {
		return valueOf(name.toUpperCase(Locale.ROOT));
	}

	public static Element byId(int ordinal) {
		Element[] values = values();
		return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
	}
}
