package com.avatarbending.bender;

import java.util.Locale;

import com.mojang.serialization.Codec;

/** Sub-bending styles. They live in the 2-slot sub-element hotbar and are only learned from scrolls (or the trade). */
public enum SubElement {
	LIGHTNING(Element.FIRE),
	BLOOD(Element.WATER);

	public static final Codec<SubElement> CODEC = Codec.STRING.xmap(SubElement::byName, SubElement::id);

	private final Element parent;

	SubElement(Element parent) {
		this.parent = parent;
	}

	public Element parent() {
		return parent;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static SubElement byName(String name) {
		return valueOf(name.toUpperCase(Locale.ROOT));
	}
}
