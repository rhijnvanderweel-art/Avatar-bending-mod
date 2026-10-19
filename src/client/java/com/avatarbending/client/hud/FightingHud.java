package com.avatarbending.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.client.ClientState;

/**
 * Fighting-mode HUD (replaces the vanilla hotbar while fighting): 7 ability slots where the hotbar normally is, the
 * stamina bar above them, the normal hotbar drawn vertically on the left. Phase 2 draws it with plain shapes; the
 * pixel-art frame comes in phase 3.
 */
public final class FightingHud {
	private static final int SLOT = 22;

	private FightingHud() {
	}

	public static boolean active() {
		Minecraft mc = Minecraft.getInstance();
		return ClientState.fighting && mc.player != null && !mc.player.isSpectator();
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		BenderData data = ClientState.data();
		if (player == null || data == null) return;
		float pt = delta.getGameTimeDeltaPartialTick(false);
		Font font = mc.font;
		int w = g.guiWidth();
		int h = g.guiHeight();
		Element element = data.element() == Element.AVATAR && data.mainElement() != null ? data.mainElement() : data.element();
		int accent = 0xFF000000 | (element == null ? 0x888888 : element.color());

		// ability slots
		int total = BenderData.SLOTS * SLOT;
		int x0 = w / 2 - total / 2;
		int y0 = h - SLOT - 2;
		for (int i = 0; i < BenderData.SLOTS; i++) {
			int x = x0 + i * SLOT;
			boolean selected = !ClientState.subActive && ClientState.slot == i;
			g.fill(x, y0, x + SLOT - 2, y0 + SLOT - 2, 0xC0101018);
			if (selected) g.outline(x - 1, y0 - 1, SLOT, SLOT, accent);
			String id = i == 0 ? baseLabel(data) : data.layout().get(i);
			AbilityDef def = i == 0 ? null : Abilities.byId(id);
			String label = i == 0 ? id : def == null ? "" : shortName(def);
			if (!label.isEmpty()) g.centeredText(font, label, x + SLOT / 2 - 1, y0 + 6, 0xFFE8E8E8);
			if (def != null) {
				float cd = ClientState.cooldownFraction(def.id(), pt);
				if (cd > 0) g.fill(x, y0 + (int) ((SLOT - 2) * (1 - cd)), x + SLOT - 2, y0 + SLOT - 2, 0x90000000);
			}
			g.text(font, Integer.toString(i + 1), x + 1, y0 + SLOT - 10, 0xFFAAAAAA, true);
		}

		// sub-element slots
		if (!data.subElements().isEmpty()) {
			int sx = x0 + total + 6;
			for (int k = 0; k < 2; k++) {
				int x = sx + k * SLOT;
				g.fill(x, y0, x + SLOT - 2, y0 + SLOT - 2, 0xC0201010);
				if (ClientState.subActive && ClientState.subSlot == k) g.outline(x - 1, y0 - 1, SLOT, SLOT, 0xFFFFD166);
				g.centeredText(font, k == 0 ? "S1" : "S2", x + SLOT / 2 - 1, y0 + 6, 0xFFE8E8E8);
			}
		}

		// stamina bar
		float frac = ClientState.maxStamina <= 0 ? 0 : Math.max(0, ClientState.stamina) / ClientState.maxStamina;
		int barY = y0 - 8;
		g.fill(x0, barY, x0 + total - 2, barY + 5, 0xC0000000);
		g.fill(x0 + 1, barY + 1, x0 + 1 + (int) ((total - 4) * frac), barY + 4, accent);

		// vertical normal hotbar on the left
		int vy = h / 2 - 9 * 20 / 2;
		int selectedItem = player.getInventory().getSelectedSlot();
		for (int i = 0; i < 9; i++) {
			int y = vy + i * 20;
			g.fill(2, y, 22, y + 20, 0x90000000);
			if (i == selectedItem) g.outline(2, y, 20, 20, 0xFFFFFFFF);
			ItemStack stack = player.getInventory().getItem(i);
			if (!stack.isEmpty()) {
				g.item(stack, 4, y + 2);
				g.itemDecorations(font, stack, 4, y + 2);
			}
		}
	}

	private static String baseLabel(BenderData data) {
		return "B";
	}

	private static String shortName(AbilityDef def) {
		String name = Component.translatable(def.translationKey()).getString();
		return name.length() <= 3 ? name : name.substring(0, 3);
	}
}
