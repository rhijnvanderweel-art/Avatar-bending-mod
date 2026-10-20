package com.avatarbending.client.gui;

import java.util.Objects;

import com.avatarbending.client.sound.ClientSounds;

/** Plays the hover blip once whenever the mouse moves onto a different button, card, tab or node. */
public final class HoverSound {
	private Object last;
	/** The sound to play; screens with their own look (the spirit dialogue) use their own. */
	public String sound = "ui.hover";

	public void update(Object hovered) {
		if (hovered != null && !Objects.equals(hovered, last)) ClientSounds.ui(sound);
		last = hovered;
	}

	public void reset() {
		last = null;
	}
}
