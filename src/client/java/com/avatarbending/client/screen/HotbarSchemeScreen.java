package com.avatarbending.client.screen;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/**
 * Asked once, right after the first element choice (decision 115): how the fighting hotbar is controlled. "Ability
 * keys" bends with the number keys (the mouse only with an empty hand, the wheel scrolls items); "Scroll and click" is
 * the old way (keys and wheel pick a slot, right click uses it). It can be changed later in the settings tab. Esc does
 * not skip the question.
 */
public final class HotbarSchemeScreen extends BendingScreen {
	private int px, py, pw, ph;

	public HotbarSchemeScreen() {
		super(Component.translatable("screen.avatarbending.scheme.title"));
	}

	@Override
	protected void layout() {
		pw = Math.min(this.width - 16, 340);
		ph = Math.min(this.height - 16, 168);
		px = (this.width - pw) / 2;
		py = (this.height - ph) / 2;
		int bw = (pw - 30) / 2;
		buttons.add(new PixelButton(px + 10, py + ph - 30, bw, 20, Component.translatable("screen.avatarbending.scheme.keys"),
				() -> choose("keys")));
		buttons.add(new PixelButton(px + 20 + bw, py + ph - 30, bw, 20, Component.translatable("screen.avatarbending.scheme.scroll"),
				() -> choose("scroll")));
	}

	private void choose(String scheme) {
		ClientPlayNetworking.send(new Payloads.PlayerSetting("hotbar_scheme", scheme));
		ClientSounds.ui("ui.keybind_set");
		silentClose = true;
		onClose();
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		panel(g, px, py, pw, ph);
		g.centeredText(this.font, this.title, px + pw / 2, py + 10, Ui.TEXT_GOLD);
		int bw = (pw - 30) / 2;
		g.textWithWordWrap(this.font, Component.translatable("screen.avatarbending.scheme.keys_desc"), px + 12, py + 28, bw - 4, Ui.TEXT);
		g.textWithWordWrap(this.font, Component.translatable("screen.avatarbending.scheme.scroll_desc"), px + 22 + bw, py + 28, bw - 4,
				Ui.TEXT);
		g.centeredText(this.font, Component.translatable("screen.avatarbending.scheme.later"), px + pw / 2, py + ph - 44, Ui.TEXT_DIM);
	}

	@Override
	protected boolean contentKey(KeyEvent event) {
		// a choice has to be made: Esc does nothing here
		return event.isEscape();
	}
}
