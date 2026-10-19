package com.avatarbending.client.gui;

import java.util.Objects;

import com.avatarbending.client.sound.ClientSounds;

/** Plays the hover blip once whenever the mouse moves onto a different button, card, tab or node. */
public final class HoverSound {
	private Object last;

	public void update(Object hovered) {
		if (hovered != null && !Objects.equals(hovered, last)) ClientSounds.ui("ui.hover");
		last = hovered;
	}

	public void reset() {
		last = null;
	}
}
