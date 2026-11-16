package com.avatarbending.client.screen;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import com.avatarbending.client.gui.HoverSound;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;

/**
 * Base of the mod's screens: pixel buttons, hover/click/close sounds, a tooltip drawn in the mod's style, and
 * content drawing/clicking hooks for custom-drawn things (cards, nodes, slots).
 */
public abstract class BendingScreen extends Screen {
	protected final List<PixelButton> buttons = new ArrayList<>();
	protected final HoverSound hoverSound = new HoverSound();
	private Object hoveredThisFrame;
	private List<FormattedCharSequence> tooltip;
	protected boolean silentClose;

	protected BendingScreen(Component title) {
		super(title);
	}

	@Override
	protected void init() {
		buttons.clear();
		layout();
	}

	/** Computes positions and creates buttons; called on open and on every resize. */
	protected abstract void layout();

	/** Draws everything except the buttons (which are drawn on top). */
	protected abstract void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta);

	/** Mouse clicks that did not hit a button. */
	protected boolean contentClicked(double mx, double my, int button) {
		return false;
	}

	protected boolean contentReleased(double mx, double my, int button) {
		return false;
	}

	protected boolean contentDragged(double mx, double my, int button) {
		return false;
	}

	/** Key presses; return true to consume (Esc included, so screens can close an overlay first). */
	protected boolean contentKey(KeyEvent event) {
		return false;
	}

	/** Marks what the mouse is over this frame (any object with equals), for the hover sound. */
	protected void hovering(Object key) {
		hoveredThisFrame = key;
	}

	protected void tooltip(Component text) {
		tooltip = this.font.split(text, 200);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		super.extractRenderState(g, mx, my, delta);
		hoveredThisFrame = null;
		tooltip = null;
		extractContent(g, mx, my, delta);
		// the content closed the screen (its data went away): its buttons are not drawn any more
		if (net.minecraft.client.Minecraft.getInstance().gui.screen() != this) return;
		for (PixelButton b : buttons) {
			b.draw(g, this.font, mx, my);
			if (b.active && b.hovered(mx, my)) hoveredThisFrame = b;
		}
		hoverSound.update(hoveredThisFrame);
		if (tooltip != null && !tooltip.isEmpty()) drawTooltip(g, mx, my);
	}

	private void drawTooltip(GuiGraphicsExtractor g, int mx, int my) {
		g.nextStratum();
		int w = 0;
		for (FormattedCharSequence line : tooltip) w = Math.max(w, this.font.width(line));
		int h = tooltip.size() * 10 - 1;
		int x = mx + 10;
		int y = my - 4;
		if (x + w + 8 > this.width) x = mx - w - 14;
		if (y + h + 8 > this.height) y = this.height - h - 8;
		Ui.sprite(g, Sprites.INSET, x - 4, y - 4, w + 8, h + 8);
		for (FormattedCharSequence line : tooltip) {
			g.text(this.font, line, x, y, Ui.TEXT, false);
			y += 10;
		}
	}

	/**
	 * The mouse button as 0 = left, 1 = right, 2 = middle, -1 = other. Minecraft 26.x reports SDL button numbers
	 * (left is not 0 there), so screens must never compare {@code event.button()} with literal numbers.
	 */
	static int buttonOf(MouseButtonEvent event) {
		int b = event.button();
		if (b == InputConstants.MOUSE_BUTTON_LEFT) return 0;
		if (b == InputConstants.MOUSE_BUTTON_RIGHT) return 1;
		if (b == InputConstants.MOUSE_BUTTON_MIDDLE) return 2;
		return -1;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int button = buttonOf(event);
		for (PixelButton b : List.copyOf(buttons)) {
			if (button == 0 && b.click(event.x(), event.y())) return true;
		}
		if (contentClicked(event.x(), event.y(), button)) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (contentReleased(event.x(), event.y(), buttonOf(event))) return true;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (contentDragged(event.x(), event.y(), buttonOf(event))) return true;
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (contentKey(event)) return true;
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		if (!silentClose) ClientSounds.ui("ui.screen_close");
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Centered window with the stone/bronze frame. */
	protected static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Ui.sprite(g, Sprites.PANEL, x, y, w, h);
	}
}
