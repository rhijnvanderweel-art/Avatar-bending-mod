package com.avatarbending.client.screen;

import java.util.function.Supplier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;

/**
 * A pixel-art button drawn and clicked by {@link BendingScreen} (not a vanilla widget, so it keeps the mod's look and
 * its own click/hover sounds).
 */
public final class PixelButton {
	public int x;
	public int y;
	public int w;
	public int h;
	public boolean active = true;
	public boolean visible = true;
	public String clickSound = "ui.click";
	private Supplier<Component> label;
	private final Runnable action;

	public PixelButton(int x, int y, int w, int h, Supplier<Component> label, Runnable action) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		this.label = label;
		this.action = action;
	}

	public PixelButton(int x, int y, int w, int h, Component label, Runnable action) {
		this(x, y, w, h, () -> label, action);
	}

	public void setLabel(Supplier<Component> label) {
		this.label = label;
	}

	public boolean hovered(double mx, double my) {
		return visible && Ui.inside(mx, my, x, y, w, h);
	}

	public void draw(GuiGraphicsExtractor g, Font font, int mx, int my) {
		if (!visible) return;
		boolean hover = active && hovered(mx, my);
		Ui.sprite(g, !active ? Sprites.BUTTON_DISABLED : hover ? Sprites.BUTTON_HOVER : Sprites.BUTTON, x, y, w, h);
		Component text = label.get();
		int color = !active ? Ui.TEXT_DIM : hover ? Ui.TEXT_GOLD : Ui.TEXT;
		String shown = text.getString();
		if (font.width(shown) > w - 8) shown = font.plainSubstrByWidth(shown, w - 12) + "..";
		g.centeredText(font, shown, x + w / 2, y + (h - 8) / 2, color);
	}

	/** Runs the action when clicked; returns whether the click was used. */
	public boolean click(double mx, double my) {
		if (!visible || !hovered(mx, my)) return false;
		if (!active) {
			ClientSounds.ui("fail.generic");
			return true;
		}
		if (clickSound != null) ClientSounds.ui(clickSound);
		action.run();
		return true;
	}
}
