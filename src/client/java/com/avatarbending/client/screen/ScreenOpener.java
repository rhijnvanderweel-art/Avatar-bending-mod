package com.avatarbending.client.screen;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import com.avatarbending.bender.BenderData;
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

	/** K: the skill tree screen (or the element selection while the player has no element). */
	public static void openSkillTree() {
		Minecraft mc = Minecraft.getInstance();
		BenderData data = ClientState.data();
		if (mc.player == null || data == null) return;
		if (!data.hasElement()) {
			openElementSelect(false);
			return;
		}
		ClientSounds.ui("ui.screen_open");
		mc.gui.setScreen(new SkillTreeScreen());
	}
}
