package com.avatarbending.client.screen;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import com.avatarbending.bender.Element;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/** Element selection. Phase 2 uses vanilla buttons; phase 3 replaces it with pixel-art cards and descriptions. */
public class ElementSelectScreen extends Screen {
	private Element hovered = Element.AIR;

	public ElementSelectScreen() {
		super(Component.translatable("screen.avatarbending.element_select.title"));
	}

	@Override
	protected void init() {
		int y = this.height / 2 - 60;
		for (Element e : Element.values()) {
			addRenderableWidget(Button.builder(Component.translatable(e.translationKey()), b -> choose(e))
					.bounds(this.width / 2 - 155, y, 110, 20).build());
			y += 24;
		}
	}

	private void choose(Element e) {
		ClientSounds.ui("ui.element_chosen");
		ClientPlayNetworking.send(new Payloads.ChooseElement(e.id()));
		onClose();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		int y = this.height / 2 - 60;
		for (Element e : Element.values()) {
			if (mouseX >= this.width / 2 - 155 && mouseX < this.width / 2 - 45 && mouseY >= y && mouseY < y + 20) hovered = e;
			y += 24;
		}
		g.centeredText(this.font, this.title, this.width / 2, this.height / 2 - 85, 0xFFFFFFFF);
		g.textWithWordWrap(this.font, Component.translatable("element.avatarbending." + hovered.id() + ".desc"),
				this.width / 2 - 35, this.height / 2 - 60, 190, 0xFFE0E0E0);
	}

	@Override
	public void onClose() {
		ClientSounds.ui("ui.screen_close");
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
