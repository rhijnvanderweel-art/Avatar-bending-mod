package com.avatarbending.client.screen;

import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.Progression;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.sound.ClientSounds;

/** Opens the mod's screens (from keys or from the server's OpenScreen packet). */
public final class ScreenOpener {
	private ScreenOpener() {
	}

	public static void open(String screen, List<String> args) {
		switch (screen) {
			case "element_select" -> openElementSelect(true);
			case "skill_tree" -> openSkillTree();
			default -> {
			}
		}
	}

	public static void openElementSelect(boolean forced) {
		Minecraft mc = Minecraft.getInstance();
		BenderData data = ClientState.data();
		if (data != null && data.hasElement() && !forced) {
			mc.gui.hud.setOverlayMessage(Component.translatable("message.avatarbending.already_chosen",
					Component.translatable(data.element().translationKey())), false);
			ClientSounds.ui("fail.generic");
			return;
		}
		ClientSounds.ui("ui.screen_open");
		mc.gui.setScreen(new ElementSelectScreen());
	}

	/**
	 * Phase 2: prints the progression summary to chat (exp, next threshold, unlocked abilities). The skill tree screen
	 * itself is built in phase 3.
	 */
	public static void openSkillTree() {
		Minecraft mc = Minecraft.getInstance();
		BenderData data = ClientState.data();
		if (mc.player == null || data == null) return;
		if (!data.hasElement()) {
			openElementSelect(false);
			return;
		}
		double next = Progression.nextThreshold(data);
		mc.player.sendSystemMessage(Component.translatable("message.avatarbending.progress",
				Component.translatable(data.element().translationKey()),
				String.format(Locale.ROOT, "%.0f", data.exp()),
				next < 0 ? "-" : String.format(Locale.ROOT, "%.0f", next)));
		Element e = data.element() == Element.AVATAR ? data.mainElement() : data.element();
		if (e == null) return;
		for (AbilityDef def : Abilities.ofElement(e)) {
			boolean unlocked = data.isUnlocked(def.id());
			mc.player.sendSystemMessage(Component.literal((unlocked ? "  + " : "  - "))
					.append(Component.translatable(def.translationKey())));
		}
	}
}
