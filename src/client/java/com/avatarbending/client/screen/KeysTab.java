package com.avatarbending.client.screen;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.KeyBindings;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.input.Keys;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/**
 * Per-player keys of fighting mode (slots 1-7 and the sub-element bar). They are saved with the player on the server,
 * so they follow the player to every world and server. Fighting mode, skill tree and element keys are vanilla key
 * mappings (Controls screen).
 */
final class KeysTab implements SkillTreeScreen.Tab {
	private static final int ROW = 22;
	private static final List<String> LEFT = KeyBindings.SLOT_BINDINGS;
	private static final List<String> RIGHT = List.of(KeyBindings.SUB_UP, KeyBindings.SUB_DOWN, KeyBindings.SUB_LEFT,
			KeyBindings.SUB_RIGHT);

	private SkillTreeScreen s;
	private int x, y, w, h;
	private String listening;
	private final List<String> order = new ArrayList<>();
	private final List<PixelButton> keyButtons = new ArrayList<>();

	@Override
	public void layout(SkillTreeScreen screen, int x, int y, int w, int h) {
		this.s = screen;
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		listening = null;
		order.clear();
		keyButtons.clear();
		int colW = (w - 10) / 2;
		for (int col = 0; col < 2; col++) {
			List<String> bindings = col == 0 ? LEFT : RIGHT;
			int cx = x + col * (colW + 10);
			for (int r = 0; r < bindings.size(); r++) {
				String binding = bindings.get(r);
				PixelButton b = new PixelButton(cx + colW - 74, y + 22 + r * ROW, 74, 18, () -> keyText(binding),
						() -> listen(binding));
				order.add(binding);
				keyButtons.add(b);
				screen.addButton(b);
			}
		}
		PixelButton reset = new PixelButton(x + colW + 10 + colW - 74, y + h - 22, 74, 18,
				Component.translatable("screen.avatarbending.keys.reset_all"), this::resetAll);
		screen.addButton(reset);
	}

	private Component keyText(String binding) {
		if (binding.equals(listening)) {
			return Component.translatable("screen.avatarbending.keys.listening");
		}
		BenderData d = s.data();
		if (d == null) return Component.empty();
		return com.avatarbending.client.input.FightingInput.key(KeyBindings.keyOf(d, binding)).getDisplayName();
	}

	private void listen(String binding) {
		listening = binding.equals(listening) ? null : binding;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int mx, int my, float delta) {
		BenderData d = s.data();
		Font font = s.getFont();
		g.textWithWordWrap(font, Component.translatable("screen.avatarbending.keys.help"), x, y, w, Ui.TEXT_DIM);
		for (int i = 0; i < order.size(); i++) {
			String binding = order.get(i);
			PixelButton b = keyButtons.get(i);
			int colX = b.x - ((w - 10) / 2 - 74);
			g.text(font, label(binding), colX, b.y + 5, Ui.TEXT, false);
			String key = KeyBindings.keyOf(d, binding);
			boolean modConflict = false;
			for (String other : order) {
				if (!other.equals(binding) && KeyBindings.keyOf(d, other).equals(key)) modConflict = true;
			}
			String vanilla = vanillaUser(key);
			if (binding.equals(listening)) {
				Ui.sprite(g, com.avatarbending.client.gui.Sprites.NODE_RING, b.x - 2, b.y - 2, b.w + 4, b.h + 4,
						Ui.alpha(0xF0CC84, 0.4f + 0.6f * Ui.pulse(800)));
			} else if (modConflict) {
				g.fill(b.x - 2, b.y + b.h, b.x + b.w + 2, b.y + b.h + 1, 0xFFE06060);
			} else if (vanilla != null) {
				g.fill(b.x - 2, b.y + b.h, b.x + b.w + 2, b.y + b.h + 1, 0xFFE0C060);
			}
			if (b.hovered(mx, my)) {
				if (modConflict) s.showTooltip(Component.translatable("screen.avatarbending.keys.conflict_mod"));
				else if (vanilla != null) s.showTooltip(Component.translatable("screen.avatarbending.keys.conflict_vanilla",
						Component.translatable(vanilla)));
			}
		}
		int colW = (w - 10) / 2;
		int nx = x + colW + 10;
		int ny = y + 22 + RIGHT.size() * ROW + 6;
		Component vanillaKeys = Component.translatable("screen.avatarbending.keys.vanilla")
				.append(" (")
				.append(Keys.FIGHTING_MODE.getTranslatedKeyMessage()).append(", ")
				.append(Keys.SKILL_TREE.getTranslatedKeyMessage()).append(", ")
				.append(Keys.CHOOSE_ELEMENT.getTranslatedKeyMessage()).append(")");
		g.textWithWordWrap(font, vanillaKeys, nx, ny, colW, Ui.TEXT_DIM);
	}

	private static Component label(String binding) {
		int slot = KeyBindings.SLOT_BINDINGS.indexOf(binding);
		if (slot >= 0) return Component.translatable("screen.avatarbending.keys.slot", slot + 1);
		return Component.translatable("screen.avatarbending.keys." + binding);
	}

	/** Translation key of a vanilla mapping (other than the hotbar keys, which fighting mode takes over) using this key. */
	private static String vanillaUser(String keyName) {
		Minecraft mc = Minecraft.getInstance();
		for (KeyMapping m : mc.options.keyMappings) {
			if (m.getName().startsWith("key.hotbar.")) continue;
			if (!m.isUnbound() && m.saveString().equals(keyName)) return m.getName();
		}
		return null;
	}

	@Override
	public boolean key(KeyEvent event) {
		if (listening == null) return false;
		String binding = listening;
		listening = null;
		if (event.isEscape()) {
			ClientSounds.ui("ui.click");
			return true;
		}
		InputConstants.Key key = InputConstants.getKey(event);
		String name = key.getName();
		BenderData d = s.data();
		if (name.equals("key.keyboard.backspace") || name.equals("key.keyboard.delete")) {
			d.keys().remove(binding);
			ClientPlayNetworking.send(new Payloads.SetKey(binding, ""));
		} else {
			d.keys().put(binding, name);
			ClientPlayNetworking.send(new Payloads.SetKey(binding, name));
		}
		ClientSounds.ui("ui.keybind_set");
		return true;
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (listening != null) {
			listening = null;
			return true;
		}
		return false;
	}

	private void resetAll() {
		BenderData d = s.data();
		for (String binding : order) {
			if (d.keys().remove(binding) != null) ClientPlayNetworking.send(new Payloads.SetKey(binding, ""));
		}
		listening = null;
		ClientSounds.ui("ui.keybind_set");
	}
}
