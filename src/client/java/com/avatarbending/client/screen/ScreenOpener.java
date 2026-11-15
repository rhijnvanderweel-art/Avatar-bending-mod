package com.avatarbending.client.screen;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import com.avatarbending.bender.BenderData;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.hud.SpiritHud;
import com.avatarbending.client.sound.ClientSounds;

/** Opens the mod's screens (from keys or from the server's OpenScreen packet). */
public final class ScreenOpener {
	private ScreenOpener() {
	}

	public static void open(String screen, List<String> args) {
		switch (screen) {
			case "element_select" -> openElementSelect(true);
			case "skill_tree" -> openSkillTree();
			case "spirit_minigame" -> Minecraft.getInstance().gui.setScreen(new MinigameScreen(args));
			case "spirit_minigame_close" -> {
				if (Minecraft.getInstance().gui.screen() instanceof MinigameScreen m) m.cancelled();
			}
			case "spirit_dialogue" -> {
				if (Minecraft.getInstance().gui.screen() instanceof SpiritDialogueScreen d) {
					d.update(args);
				} else {
					Minecraft.getInstance().gui.setScreen(new SpiritDialogueScreen(args));
				}
			}
			case "iroh_dialogue" -> {
				if (Minecraft.getInstance().gui.screen() instanceof IrohDialogueScreen d) {
					d.update(args);
				} else {
					Minecraft.getInstance().gui.setScreen(new IrohDialogueScreen(args));
				}
			}
			case "spirit_flash" -> SpiritHud.veil(args.isEmpty() ? "enter" : args.getFirst());
			case "talk" -> Minecraft.getInstance().gui.setScreen(new TalkScreen(args));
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
