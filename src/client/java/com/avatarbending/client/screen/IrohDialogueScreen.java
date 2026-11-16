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
 * Talking with Iroh at his tea camp: the same box as the spirit dialogue, with Iroh's portrait; the text appears letter
 * by letter with a low blip. Space, Enter or a click shows the whole line, then goes on; after the last line the
 * choices appear: a cup of tea, ask about lightning, or say goodbye. The server (IrohDialogue) decides what Iroh
 * answers and sends the part to show: {@code greet} (calm or wary, by the player's evil meter), {@code tea},
 * {@code gift}, {@code given_away}, {@code not_fire}, {@code not_master}, {@code known} or {@code troubled}; for the
 * avatar {@code avatar_fire}, {@code avatar_soldiers} or {@code avatar_taught} (decision 115).
 */
public class IrohDialogueScreen extends BendingScreen {
	private static final String KEY = "dialogue.avatarbending.iroh.";
	private static final Identifier PORTRAIT = AvatarBending.id("dialogue/iroh");
	private static final float LETTERS_PER_SECOND = 36f;
	private static final int PROVERBS = 6;

	private final Random random = new Random();
	private String band = "calm";
	private List<Component> lines = new ArrayList<>();
	private boolean waiting;
	private int index;
	private float shown;
	private int lastBlip;
	private long lastNanos;
	private boolean choosing;
	private boolean answered;
	private int bx, by, bw, bh;

	public IrohDialogueScreen(List<String> args) {
		super(Component.translatable("screen.avatarbending.dialogue.iroh_title"));
		hoverSound.sound = "dialogue.hover";
		ClientSounds.ui("dialogue.open");
		update(args);
	}

	/** The server sent (the next part of) the conversation. */
	public void update(List<String> args) {
		if (args.size() > 1) band = args.get(1);
		start(script(args.isEmpty() ? "greet" : args.getFirst()));
		layout();
	}

	private void start(List<Component> next) {
		lines = next;
		waiting = false;
		index = 0;
		shown = 0;
		lastBlip = 0;
		choosing = false;
	}

	private static Component line(String key) {
		return Component.translatable(KEY + key);
	}

	private List<Component> script(String part) {
		List<Component> out = new ArrayList<>();
		switch (part) {
			case "greet" -> {
				String b = "wary".equals(band) ? "wary" : "calm";
				out.add(line("greet_" + b + "_1"));
				out.add(line("greet_" + b + "_2"));
			}
			case "tea" -> {
				out.add(line("tea"));
				out.add(line("proverb_" + random.nextInt(PROVERBS)));
			}
			case "gift" -> {
				out.add(line("lightning_ask"));
				out.add(line("gift_1"));
				out.add(line("gift_2"));
			}
			case "given_away", "not_master", "troubled", "avatar_fire", "avatar_soldiers" -> {
				out.add(line("lightning_ask"));
				out.add(line(part));
			}
			case "avatar_taught" -> {
				out.add(line("lightning_ask"));
				out.add(line("avatar_taught_1"));
				out.add(line("avatar_taught_2"));
				out.add(line("avatar_taught_3"));
			}
			case "not_fire", "known" -> out.add(line(part));
			default -> out.add(line("greet_calm_2"));
		}
		return out;
	}

	@Override
	protected void layout() {
		buttons.clear();
		bw = Math.min(this.width - 16, 340);
		bh = 92;
		bx = (this.width - bw) / 2;
		by = this.height - bh - 12;
		if (!choosing) return;
		String[][] options = {{"iroh_tea", "tea"}, {"iroh_lightning", "lightning"}, {"iroh_bye", "close"}};
		int ow = Math.min(170, bw - 64);
		int oy = by - 6 - options.length * 22;
		for (String[] o : options) {
			String action = o[1];
			PixelButton b = new PixelButton(bx + bw - ow - 4, oy, ow, 20, Component.translatable("screen.avatarbending.dialogue." + o[0]),
					() -> choose(action));
			b.clickSound = "dialogue.choose";
			buttons.add(b);
			oy += 22;
		}
	}

	private void choose(String action) {
		if ("close".equals(action)) {
			onClose();
			return;
		}
		// Iroh thinks it over while the server answers (update)
		ClientPlayNetworking.send(new Payloads.IrohChoice(action));
		start(List.of(line("thinking")));
		waiting = true;
		layout();
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		long now = System.nanoTime();
		float dt = lastNanos == 0 ? 0f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
		lastNanos = now;
		Component line = lines.isEmpty() ? null : lines.get(Math.min(index, lines.size() - 1));
		String full = line == null ? "" : line.getString();
		if (line != null && shown < full.length()) {
			shown = Math.min(full.length(), shown + dt * LETTERS_PER_SECOND);
			int n = (int) shown;
			while (lastBlip < n) {
				char ch = full.charAt(lastBlip);
				lastBlip++;
				if (!Character.isWhitespace(ch) && lastBlip % 2 == 1) {
					ClientSounds.ui("dialogue.blip", 0.7f + (random.nextFloat() * 2f - 1f) * 0.05f);
				}
			}
		}
		Ui.sprite(g, SpiritSprites.DIALOGUE_BOX, bx, by, bw, bh);
		if (line == null) return;
		int portraitX = bx + 8, portraitY = by + 8;
		Ui.sprite(g, PORTRAIT, portraitX, portraitY, 36, 36);
		g.centeredText(this.font, Component.translatable("entity.avatarbending.iroh"), portraitX + 18, portraitY + 40, Ui.TEXT_GOLD);
		int tx = bx + 54, ty = by + 12, tw = bw - 64;
		String part = full.substring(0, Math.min(full.length(), (int) shown));
		List<FormattedCharSequence> rows = this.font.split(Component.literal(part), tw);
		for (int k = 0; k < rows.size() && k < 6; k++) g.text(this.font, rows.get(k), tx, ty + k * 11, Ui.TEXT, false);
		if (shown >= full.length() && !choosing && !waiting && Ui.pulse(900) > 0.4f) {
			g.text(this.font, "▼", bx + bw - 14, by + bh - 14, Ui.TEXT_GOLD, false);
		}
	}

	/** Space, Enter or a click on the box: finish the line, or go to the next one, or show the choices. */
	private void advance() {
		if (choosing || waiting || lines.isEmpty()) return;
		String full = lines.get(index).getString();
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
			ClientPlayNetworking.send(new Payloads.IrohChoice("close"));
			if (!silentClose) {
				ClientSounds.ui("dialogue.close");
				silentClose = true;
			}
		}
		super.onClose();
	}
}
