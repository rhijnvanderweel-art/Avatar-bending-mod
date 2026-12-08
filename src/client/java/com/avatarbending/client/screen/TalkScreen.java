package com.avatarbending.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/**
 * A conversation with a spirit of the spirit wilds (decision 128): Wan Shi Tong or Koh, and since decision 135 the white
 * orb of the Avatar trials. The server sends who speaks (and, for Koh, which face he wears), the lines and the answers
 * ({@code OpenScreen("talk", [speaker, face, lines..., "|", options...])}); the box at the bottom shows the speaker's
 * portrait and name, the text letter by letter with a blip per letter (the owl low and slow, Koh low and uneven, the
 * orb high and bubbly), and after the last line the answers. Space, Enter or a click finishes a line or goes on. The answer goes back as {@link Payloads.TalkChoice}; closing the screen answers
 * "close". A line key may carry arguments after a {@code ;} (Koh's coordinates of the nearest library).
 */
public class TalkScreen extends BendingScreen {
	private static final float LETTERS_PER_SECOND = 34f;

	private final String speaker, face;
	private final List<Component> lines = new ArrayList<>();
	private final List<String> options = new ArrayList<>();
	private final Random random = new Random();
	private int index, lastBlip, bx, by, bw, bh;
	private float shown;
	private long lastNanos;
	private boolean choosing, answered;

	public TalkScreen(List<String> args) {
		super(Component.translatable("screen.avatarbending.talk.title"));
		this.speaker = args.isEmpty() ? "wan_shi_tong" : args.get(0);
		this.face = args.size() > 1 ? args.get(1) : "";
		boolean opts = false;
		for (int i = 2; i < args.size(); i++) {
			String a = args.get(i);
			if ("|".equals(a)) {
				opts = true;
				continue;
			}
			if (opts) options.add(a);
			else lines.add(line(a));
		}
		if (options.isEmpty()) options.add("goodbye");
		hoverSound.sound = "dialogue.hover";
		ClientSounds.ui("dialogue.open");
	}

	/** A line key, with arguments after ';' separated by ','. */
	private Component line(String key) {
		String[] parts = key.split(";", 2);
		Object[] args = parts.length > 1 ? (Object[]) parts[1].split(",") : new Object[0];
		return Component.translatable("talk.avatarbending." + speaker + "." + parts[0], args);
	}

	private Identifier portrait() {
		String name = face.isEmpty() ? speaker : speaker + "_" + face;
		return AvatarBending.id("talk/portrait_" + name);
	}

	@Override
	protected void layout() {
		buttons.clear();
		bw = Math.min(this.width - 16, 340);
		bh = 92;
		bx = (this.width - bw) / 2;
		by = this.height - bh - 12;
		if (!choosing) return;
		int ow = Math.min(190, bw - 64);
		int oy = by - 6 - options.size() * 22;
		for (String o : options) {
			PixelButton b = new PixelButton(bx + bw - ow - 4, oy, ow, 20, Component.translatable("talk.avatarbending." + speaker + ".option." + o),
					() -> choose(o));
			b.clickSound = "dialogue.choose";
			buttons.add(b);
			oy += 22;
		}
	}

	private void choose(String option) {
		answered = true;
		ClientPlayNetworking.send(new Payloads.TalkChoice(speaker, option));
		silentClose = true;
		ClientSounds.ui("dialogue.close");
		onClose();
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		long now = System.nanoTime();
		float dt = lastNanos == 0 ? 0f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
		lastNanos = now;
		Component line = lines.isEmpty() ? Component.empty() : lines.get(Math.min(index, lines.size() - 1));
		String full = line.getString();
		if (shown < full.length()) {
			shown = Math.min(full.length(), shown + dt * LETTERS_PER_SECOND);
			while (lastBlip < (int) shown) {
				char ch = full.charAt(lastBlip++);
				if (!Character.isWhitespace(ch) && lastBlip % 2 == 1) blip();
			}
		}
		Ui.sprite(g, SpiritSprites.DIALOGUE_BOX, bx, by, bw, bh);
		int px = bx + 10, py = by + 12;
		Ui.sprite(g, portrait(), px, py, 32, 32);
		g.centeredText(this.font, Component.translatable("entity.avatarbending." + speaker), px + 16, py + 38, Ui.TEXT_GOLD);
		int tx = bx + 54, ty = by + 12, tw = bw - 64;
		List<FormattedCharSequence> rows = this.font.split(Component.literal(full.substring(0, Math.min(full.length(), (int) shown))), tw);
		for (int k = 0; k < rows.size() && k < 6; k++) g.text(this.font, rows.get(k), tx, ty + k * 11, Ui.TEXT, false);
		if (shown >= full.length() && !choosing && Ui.pulse(900) > 0.4f) g.text(this.font, "▼", bx + bw - 14, by + bh - 14, Ui.TEXT_GOLD, false);
	}

	private void blip() {
		// the owl low and slow, Koh low and uneven, the trials' orb high and bubbly (decision 135)
		float base = switch (speaker) {
			case "koh" -> 0.55f + random.nextFloat() * 0.25f;
			case "trial_orb" -> 1.05f + random.nextFloat() * 0.3f;
			default -> 0.62f;
		};
		ClientSounds.ui("dialogue.blip", base + (random.nextFloat() * 2f - 1f) * 0.05f);
	}

	private void advance() {
		if (choosing) return;
		String full = lines.isEmpty() ? "" : lines.get(index).getString();
		if (shown < full.length()) {
			shown = full.length();
			lastBlip = full.length();
			return;
		}
		if (index + 1 < lines.size()) {
			index++;
			shown = 0;
			lastBlip = 0;
			ClientSounds.ui("dialogue.next");
			return;
		}
		choosing = true;
		layout();
	}

	@Override
	protected boolean contentKey(KeyEvent event) {
		if (event.key() == InputConstants.KEY_SPACE || event.isConfirmation()) {
			advance();
			return true;
		}
		return false;
	}

	@Override
	protected boolean contentClicked(double mx, double my, int button) {
		if (button == 0 && Ui.inside(mx, my, bx, by, bw, bh)) {
			advance();
			return true;
		}
		return false;
	}

	@Override
	public void onClose() {
		if (!answered) {
			answered = true;
			ClientPlayNetworking.send(new Payloads.TalkChoice(speaker, "close"));
			if (!silentClose) {
				ClientSounds.ui("dialogue.close");
				silentClose = true;
			}
		}
		super.onClose();
	}
}
