package com.avatarbending.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/**
 * Talking with Tui and La. A night-blue box at the bottom of the screen with the speaker's portrait and name; the
 * text appears letter by letter with a blip per letter (Tui lower, La higher). Tui and La take turns: the fish you
 * clicked speaks first. Space, Enter or a click shows the whole line at once, then goes on. After the last line the
 * choices appear. The conversation depends on the state the server sent (see SpiritTrade on the server):
 * {@code offer}, {@code nothing}, {@code known}, {@code not_avatar} or {@code done} (after the trade).
 */
public class SpiritDialogueScreen extends BendingScreen {
	private static final String KEY = "dialogue.avatarbending.";
	private static final float LETTERS_PER_SECOND = 38f;

	private record Line(int speaker, String key, Component text) {
	}

	private final int first;
	private final List<String> extras;
	private final Random random = new Random();
	private String state;
	private List<Line> lines = new ArrayList<>();
	private int index;
	private float shown;
	private int lastBlip;
	private long lastNanos;
	/** Choices are showing; confirm = the "are you sure" step of the trade. */
	private boolean choosing;
	private boolean confirm;
	private boolean answered;
	private int bx, by, bw, bh;

	public SpiritDialogueScreen(List<String> args) {
		super(Component.translatable("screen.avatarbending.dialogue.title"));
		int v = 0;
		try {
			v = args.isEmpty() ? 0 : Integer.parseInt(args.get(0));
		} catch (NumberFormatException ignored) {
		}
		// 0 Tui, 1 La; 2 Roku and 3 Kyoshi, the spirits of past Avatars (decision 115)
		this.first = v >= 0 && v <= 3 ? v : 0;
		this.extras = args.size() > 2 ? List.copyOf(args.subList(2, args.size())) : List.of();
		start(args.size() > 1 ? args.get(1) : "nothing");
		hoverSound.sound = "dialogue.hover";
		ClientSounds.ui("dialogue.open");
	}

	/** The server answered (after a trade): the conversation continues with the new state. */
	public void update(List<String> args) {
		start(args.size() > 1 ? args.get(1) : "done");
		layout();
	}

	private void start(String state) {
		// "potential_<state>": Tui and La first teach the avatar water's full potential (decision 115)
		boolean potential = state.startsWith("potential_");
		if (potential) state = state.substring("potential_".length());
		this.state = state;
		this.lines = script(state);
		if (potential) {
			lines.addAll(0, List.of(new Line(first, "potential_1", line("potential_1")), new Line(other(), "potential_2", line("potential_2")),
					new Line(first, "potential_3", line("potential_3")), new Line(other(), "potential_4", line("potential_4"))));
		}
		this.index = 0;
		this.shown = 0;
		this.lastBlip = 0;
		this.choosing = false;
		this.confirm = false;
	}

	private int other() {
		return avatar() ? first : 1 - first;
	}

	/** Roku or Kyoshi rather than the moon and ocean spirits. */
	private boolean avatar() {
		return first >= 2;
	}

	private String spiritName(int speaker) {
		return switch (speaker) {
			case 1 -> "la";
			case 2 -> "roku";
			case 3 -> "kyoshi";
			default -> "tui";
		};
	}

	private Component line(String key, Object... args) {
		return Component.translatable(KEY + key, args);
	}

	private List<Line> script(String state) {
		List<Line> out = new ArrayList<>();
		if (avatar()) {
			// "teach": they give the avatar their element's full potential; "known": they already have it; "stranger":
			// the spirit came for another avatar
			int n = switch (state) {
				case "teach" -> 4;
				case "known" -> 2;
				default -> 1;
			};
			String who = spiritName(first);
			for (int k = 1; k <= n; k++) {
				String key = who + "." + state + "_" + k;
				out.add(new Line(first, key, line(key)));
			}
			return out;
		}
		switch (state) {
			case "offer" -> {
				out.add(new Line(first, "greet", line("greet")));
				out.add(new Line(other(), "offer_1", line("offer_1")));
				out.add(new Line(first, "offer_2", line("offer_2", gifts())));
				out.add(new Line(other(), "offer_3", line("offer_3")));
				out.add(new Line(first, "offer_4", line("offer_4")));
			}
			case "nothing" -> {
				out.add(new Line(first, "greet", line("greet")));
				out.add(new Line(other(), "nothing_1", line("nothing_1")));
				out.add(new Line(first, "nothing_2", line("nothing_2")));
			}
			case "known" -> {
				out.add(new Line(first, "known_1", line("known_1")));
				out.add(new Line(other(), "known_2", line("known_2")));
			}
			case "done" -> {
				out.add(new Line(first, "done_1", line("done_1")));
				out.add(new Line(other(), "done_2", line("done_2")));
			}
			default -> {
				out.add(new Line(first, "not_avatar_1", line("not_avatar_1")));
				out.add(new Line(other(), "not_avatar_2", line("not_avatar_2")));
			}
		}
		return out;
	}

	/** "the moon's blessing and the sun's fire" from the extra advantages the server listed. */
	private Component gifts() {
		List<Component> names = new ArrayList<>();
		for (String id : extras) names.add(Component.translatable(KEY + "gift." + id));
		if (names.isEmpty()) return Component.empty();
		if (names.size() == 1) return names.getFirst();
		return Component.translatable(KEY + "gift.and", names.get(0), names.get(1));
	}

	@Override
	protected void layout() {
		buttons.clear();
		bw = Math.min(this.width - 16, 340);
		bh = 92;
		bx = (this.width - bw) / 2;
		by = this.height - bh - 12;
		if (!choosing) return;
		List<String[]> options = new ArrayList<>();
		if (avatar()) {
			options.add(new String[] {"farewell", "close"});
		} else if (confirm) {
			options.add(new String[] {"confirm_yes", "trade"});
			options.add(new String[] {"confirm_no", "back"});
		} else {
			if ("offer".equals(state)) options.add(new String[] {"accept", "ask"});
			options.add(new String[] {"stay", "close"});
			options.add(new String[] {"return", "leave"});
		}
		int ow = Math.min(150, (bw - 56 - 8) / 1);
		int oy = by - 6 - options.size() * 22;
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
		switch (action) {
			case "ask" -> {
				confirm = true;
				layout();
			}
			case "back" -> {
				confirm = false;
				layout();
			}
			case "trade" -> {
				// the server checks and answers with the "done" conversation (or nothing if it refuses)
				ClientPlayNetworking.send(new Payloads.SpiritChoice("trade"));
				choosing = false;
				confirm = false;
				lines = List.of(new Line(other(), "trading", line("trading")));
				index = 0;
				shown = 0;
				lastBlip = 0;
				layout();
			}
			case "leave" -> {
				answered = true;
				ClientPlayNetworking.send(new Payloads.SpiritChoice("leave"));
				silentClose = true;
				ClientSounds.ui("dialogue.close");
				onClose();
			}
			default -> onClose();
		}
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		long now = System.nanoTime();
		float dt = lastNanos == 0 ? 0f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
		lastNanos = now;
		Line line = lines.isEmpty() ? null : lines.get(Math.min(index, lines.size() - 1));
		String full = line == null ? "" : line.text().getString();
		if (line != null && shown < full.length()) {
			shown = Math.min(full.length(), shown + dt * LETTERS_PER_SECOND);
			int n = (int) shown;
			while (lastBlip < n) {
				char ch = full.charAt(lastBlip);
				lastBlip++;
				if (!Character.isWhitespace(ch) && lastBlip % 2 == 1) blip(line.speaker());
			}
		}

		Ui.sprite(g, SpiritSprites.DIALOGUE_BOX, bx, by, bw, bh);
		if (line == null) return;
		// portrait and name
		int portraitX = bx + 10, portraitY = by + 12;
		Ui.sprite(g, switch (line.speaker()) {
			case 1 -> SpiritSprites.PORTRAIT_LA;
			case 2 -> SpiritSprites.PORTRAIT_ROKU;
			case 3 -> SpiritSprites.PORTRAIT_KYOSHI;
			default -> SpiritSprites.PORTRAIT_TUI;
		}, portraitX, portraitY, 32, 32);
		String nameKey = line.speaker() >= 2 ? "entity.avatarbending.avatar_spirit." + spiritName(line.speaker())
				: "entity.avatarbending.spirit_fish." + spiritName(line.speaker());
		g.centeredText(this.font, Component.translatable(nameKey), portraitX + 16, portraitY + 38, Ui.TEXT_GOLD);
		// the text so far, wrapped
		int tx = bx + 54, ty = by + 12, tw = bw - 64;
		String part = full.substring(0, Math.min(full.length(), (int) shown));
		List<FormattedCharSequence> rows = this.font.split(Component.literal(part), tw);
		for (int k = 0; k < rows.size() && k < 6; k++) g.text(this.font, rows.get(k), tx, ty + k * 11, Ui.TEXT, false);
		boolean lineDone = shown >= full.length();
		if (lineDone && !choosing && !"trading".equals(line.key())) {
			// a blinking arrow: more to come
			if (Ui.pulse(900) > 0.4f) g.text(this.font, "▼", bx + bw - 14, by + bh - 14, Ui.TEXT_GOLD, false);
		}
	}

	private void blip(int speaker) {
		float base = switch (speaker) {
			case 1 -> 1.35f;
			case 2 -> 0.6f;
			case 3 -> 1.0f;
			default -> 0.75f;
		};
		ClientSounds.ui("dialogue.blip", base + (random.nextFloat() * 2f - 1f) * 0.06f);
	}

	/** Space, Enter or a click on the box: finish the line, or go to the next one, or show the choices. */
	private void advance() {
		if (choosing || lines.isEmpty()) return;
		Line line = lines.get(index);
		String full = line.text().getString();
		if (shown < full.length()) {
			shown = full.length();
			lastBlip = full.length();
			return;
		}
		if ("trading".equals(line.key())) return; // waiting for the server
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
			ClientPlayNetworking.send(new Payloads.SpiritChoice("close"));
			if (!silentClose) {
				ClientSounds.ui("dialogue.close");
				silentClose = true;
			}
		}
		super.onClose();
	}
}
