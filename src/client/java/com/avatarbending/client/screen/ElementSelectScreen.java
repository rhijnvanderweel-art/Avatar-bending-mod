package com.avatarbending.client.screen;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import com.avatarbending.bender.Element;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/**
 * First-time element selection: five pixel cards with the element symbols, a description panel for the hovered or
 * picked card, and a confirm button (the choice is permanent, so a single click never decides it).
 */
public class ElementSelectScreen extends BendingScreen {
	private static final int GAP = 6;
	private Element picked;
	private int px, py, pw, ph;
	private int cardW, cardH, cardY, cardX0;
	private int descY;
	private PixelButton confirm;

	public ElementSelectScreen() {
		super(Component.translatable("screen.avatarbending.element_select.title"));
	}

	@Override
	protected void layout() {
		pw = Math.min(this.width - 12, 340);
		ph = Math.min(this.height - 12, 236);
		px = (this.width - pw) / 2;
		py = (this.height - ph) / 2;
		cardW = Math.min(60, (pw - 24 - 4 * GAP) / 5);
		cardH = cardW >= 44 ? 72 : 52;
		cardY = py + 26;
		cardX0 = this.width / 2 - (5 * cardW + 4 * GAP) / 2;
		descY = cardY + cardH + 8;
		confirm = new PixelButton(this.width / 2 - 80, py + ph - 28, 160, 20, () -> picked == null
				? Component.translatable("screen.avatarbending.element_select.pick")
				: Component.translatable("screen.avatarbending.element_select.confirm",
						Component.translatable("screen.avatarbending.element_select.who." + picked.id())), this::confirm);
		confirm.clickSound = null;
		buttons.add(confirm);
	}

	private int cardX(int i) {
		return cardX0 + i * (cardW + GAP);
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		confirm.active = picked != null;
		panel(g, px, py, pw, ph);
		g.centeredText(this.font, this.title, this.width / 2, py + 11, Ui.TEXT_GOLD);

		Element hovered = null;
		Element[] all = Element.values();
		for (int i = 0; i < all.length; i++) {
			Element e = all[i];
			int x = cardX(i);
			boolean hover = Ui.inside(mx, my, x, cardY, cardW, cardH);
			boolean sel = e == picked;
			if (hover) hovered = e;
			int y = cardY - (sel ? 3 : hover ? 1 : 0);
			Ui.sprite(g, Sprites.CARD, x, y, cardW, cardH);
			if (sel || hover) {
				float a = sel ? 0.75f + 0.25f * Ui.pulse(1200) : 0.6f;
				Ui.sprite(g, Sprites.CARD_GLOW, x, y, cardW, cardH, Ui.alpha(e.color(), a));
			}
			int icon = cardW >= 44 ? 32 : 16;
			Ui.sprite(g, icon == 32 ? Sprites.element(e) : Sprites.elementSmall(e), x + (cardW - icon) / 2, y + 9, icon, icon);
			Component name = Component.translatable(e.translationKey());
			String text = name.getString();
			if (this.font.width(text) > cardW - 4) text = this.font.plainSubstrByWidth(text, cardW - 4);
			g.centeredText(this.font, text, x + cardW / 2, y + cardH - 16, sel ? Ui.opaque(Ui.shade(e.color(), 0.5f)) : Ui.TEXT);
		}
		hovering(hovered);

		// description of the hovered card, else of the picked one
		Element shown = hovered != null ? hovered : picked;
		int dx = px + 10;
		int dw = pw - 20;
		int dh = py + ph - 34 - descY;
		Ui.sprite(g, Sprites.INSET, dx, descY, dw, dh);
		if (shown == null) {
			g.textWithWordWrap(this.font, Component.translatable("screen.avatarbending.element_select.prompt"),
					dx + 8, descY + 8, dw - 16, Ui.TEXT_DIM);
		} else {
			g.text(this.font, Component.translatable(shown.translationKey()), dx + 8, descY + 7,
					Ui.opaque(Ui.shade(shown.color(), 0.4f)), true);
			g.enableScissor(dx + 2, descY + 2, dx + dw - 2, descY + dh - 2);
			g.textWithWordWrap(this.font, Component.translatable("element.avatarbending." + shown.id() + ".desc"),
					dx + 8, descY + 20, dw - 16, Ui.TEXT);
			g.disableScissor();
		}
	}

	@Override
	protected boolean contentClicked(double mx, double my, int button) {
		Element[] all = Element.values();
		for (int i = 0; i < all.length; i++) {
			if (Ui.inside(mx, my, cardX(i), cardY - 3, cardW, cardH + 3)) {
				if (picked != all[i]) {
					picked = all[i];
					ClientSounds.ui("ui.click");
				}
				return true;
			}
		}
		return false;
	}

	@Override
	protected boolean contentKey(KeyEvent event) {
		if (picked != null && event.isConfirmation()) {
			confirm();
			return true;
		}
		return false;
	}

	private void confirm() {
		if (picked == null) return;
		ClientSounds.ui("ui.element_chosen");
		ClientPlayNetworking.send(new Payloads.ChooseElement(picked.id()));
		silentClose = true;
		onClose();
	}
}
