package com.avatarbending.client.screen;

import java.util.List;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Symbols;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/**
 * First-time element selection, after the owner's own design (decision 139): five painted cards over a night landscape
 * under the logo. The card under the mouse grows and lifts out of the row, below it stands what its element is good at, and
 * a button confirms the picked one (the choice is permanent, so a single click never decides it).
 *
 * <p>The pictures are the design's own: {@code tools/element_select_art.py} took it apart. Everything is placed in the
 * design's units and scaled with the window, so the screen looks the same at every GUI scale; a letter's pixel is always a
 * whole number of the screen's, so texts stay crisp.
 */
public class ElementSelectScreen extends BendingScreen {
	/** The size the design was drawn for (GUI pixels of a window of 1344 by 810). */
	private static final float WIDE = 448f;
	private static final float HIGH = 270f;
	private static final float CARD_X = 15f;
	private static final float CARD_STEP = 85f;
	private static final float CARD_Y = 65f;
	private static final int CARD_W = 78;
	private static final int CARD_H = 114;
	/** The pictures' own sizes in pixels, and how many of the design's units a pixel of the landscape takes. */
	private static final int ART_W = 180;
	private static final int ART_H = 263;
	private static final int LAND_W = 1152;
	private static final int LAND_H = 648;
	private static final float LAND = 480f / LAND_W;
	/** The middle of the round frame the symbol stands in, in a card's pixels, and the size of the symbol there. */
	private static final int FRAME_X = 90;
	private static final int FRAME_Y = 72;
	private static final int SYMBOL = 74;
	private static final Identifier LANDSCAPE = AvatarBending.id("textures/gui/element_select/background.png");
	private static final Identifier CHOOSE = AvatarBending.id("screen/choose");
	private static final Identifier CHOOSE_READY = AvatarBending.id("screen/choose_ready");
	private static final Identifier CHOOSE_HOVER = AvatarBending.id("screen/choose_hover");
	private static final int CREAM = 0xFFF3D9;
	private static final Element[] ALL = Element.values();

	private Element picked;
	/** GUI pixels per unit of the design, where its corner lies, and the size of the texts. */
	private float f;
	private float left;
	private float top;
	private float letters;
	private float pixel;
	/** How far each card has come out of the row (0 to 1). */
	private final float[] out = new float[ALL.length];
	private float wash;
	private int washColor = -1;
	/** Milliseconds: when the screen opened, the last frame, and when the choice was confirmed. */
	private long opened;
	private long last;
	private long chosen;

	public ElementSelectScreen() {
		super(Component.translatable("screen.avatarbending.element_select.title"));
	}

	@Override
	protected void layout() {
		int scale = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		f = Math.min(this.width / WIDE, this.height / HIGH);
		left = (this.width - WIDE * f) / 2f;
		top = (this.height - HIGH * f) / 2f;
		pixel = 1f / scale;
		letters = Math.max(1, Math.round(f * scale - 0.1f)) * pixel;
	}

	/** The colour an element's texts and frames take. */
	private static int accent(Element e) {
		return switch (e) {
			case AIR -> 0xFFD98A;
			case WATER -> 0x8FD0FF;
			case FIRE -> 0xFFAC78;
			case EARTH -> 0xB5E08A;
			case AVATAR -> 0xCDB8FF;
		};
	}

	/** The colour the whole screen takes on with an element: air golden, water blue, fire red, earth green, the Avatar light blue. */
	private static int washOf(Element e) {
		return switch (e) {
			case AIR -> 0xE0A21E;
			case WATER -> 0x1F5FD0;
			case FIRE -> 0xC8161F;
			case EARTH -> 0x2E8B2E;
			case AVATAR -> 0x7FD4FF;
		};
	}

	private int cardAt(double mx, double my) {
		for (int i = 0; i < ALL.length; i++) {
			float x = left + f * (CARD_X + CARD_STEP * i), y = top + f * CARD_Y;
			// a lifted card is taller at its top: the mouse does not fall off it
			if (mx >= x && mx < x + f * CARD_W && my >= y - f * 5f * out[i] && my < y + f * CARD_H) return i;
		}
		return -1;
	}

	private int buttonWidth() {
		return Math.round(162f * f / letters);
	}

	private int buttonHeight() {
		return Math.max(14, Math.round(20f * f / letters));
	}

	private boolean onButton(double mx, double my) {
		float w = buttonWidth() * letters, x = (this.width - w) / 2f, y = top + f * 223f;
		return mx >= x && mx < x + w && my >= y && my < y + buttonHeight() * letters;
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		long now = System.nanoTime() / 1_000_000L;
		if (opened == 0) opened = now;
		float dt = last == 0 ? 0f : Math.min(0.1f, (now - last) / 1000f), age = (now - opened) / 1000f;
		last = now;
		if (chosen != 0 && now - chosen > 420) {
			silentClose = true;
			onClose();
			return;
		}
		int under = chosen != 0 || age < 0.35f ? -1 : cardAt(mx, my);
		Element hovered = under < 0 ? null : ALL[under], shown = hovered != null ? hovered : picked;
		for (int i = 0; i < ALL.length; i++) {
			float to = i == under ? 1f : ALL[i] == picked ? 0.72f : 0f;
			out[i] += (to - out[i]) * Math.min(1f, dt * 14f);
		}
		landscape(g, now);
		wash(g, shown, dt, now);
		for (int i = 0; i < ALL.length; i++) if (i != under && ALL[i] != picked) card(g, i, age, now);
		for (int i = 0; i < ALL.length; i++) if (i != under && ALL[i] == picked) card(g, i, age, now);
		if (under >= 0) card(g, under, age, now);

		float in = ease((age - 0.25f) / 0.4f);
		text(g, this.title, this.width / 2f, top + f * 44f, Ui.alpha(0xFCECCC, in));
		if (shown != null) {
			String key = "element.avatarbending." + shown.id();
			text(g, Component.translatable("screen.avatarbending.element_select.role", Component.translatable(key),
					Component.translatable("screen.avatarbending.element_select.role." + shown.id())), this.width / 2f, top + f * 189f,
					Ui.alpha(accent(shown), in));
			lines(g, Component.translatable(key + ".desc"), top + f * 201f, Ui.alpha(0xE6F4F4, in));
		} else {
			lines(g, Component.translatable("screen.avatarbending.element_select.prompt"), top + f * 201f, Ui.alpha(0xB9C6C6, in));
		}
		button(g, chosen == 0 && onButton(mx, my), in);
		text(g, Component.translatable("screen.avatarbending.element_select.once"), this.width / 2f, top + f * 247f, Ui.alpha(0xD9C79E, in));
		if (chosen != 0) {
			// the choice is made: the screen goes up in the element's colour
			float gone = Math.min(1f, (now - chosen) / 400f);
			g.nextStratum();
			g.fill(0, 0, this.width, this.height, Ui.alpha(Ui.shade(washOf(picked), 0.35f), gone * gone));
		}
		hovering(hovered != null ? hovered : picked != null && chosen == 0 && onButton(mx, my) ? CHOOSE : null);
	}

	/** The design's landscape, going on as in a mirror where the window is wider and into the dark where it is higher. */
	private void landscape(GuiGraphicsExtractor g, long now) {
		g.fillGradient(0, 0, this.width, this.height / 2, 0xFF0B141E, 0xFF0F1A26);
		g.fillGradient(0, this.height / 2, this.width, this.height, 0xFF121F2A, 0xFF0C1620);
		float s = f * LAND, half = this.width / 2f / s;
		g.pose().pushMatrix();
		g.pose().translate(this.width / 2f, this.height / 2f);
		g.pose().scale(s, s);
		Symbols.picture(g, LANDSCAPE, -LAND_W / 2, -LAND_H / 2, LAND_W, LAND_H, 0, 0, LAND_W, LAND_H, LAND_W, LAND_H, Ui.WHITE);
		// (to the right only as far as the moon's ring, so there is one moon)
		for (int k = 0, x = LAND_W / 2; x < half; k++, x += 142) {
			boolean back = k % 2 == 0;
			Symbols.picture(g, LANDSCAPE, x, -LAND_H / 2, 142, LAND_H, back ? LAND_W : LAND_W - 142, 0, back ? -142 : 142, LAND_H, LAND_W, LAND_H, Ui.WHITE);
		}
		for (int k = 0, x = LAND_W / 2; x < half; k++, x += 330) {
			boolean back = k % 2 == 0;
			Symbols.picture(g, LANDSCAPE, -x - 330, -LAND_H / 2, 330, LAND_H, back ? 330 : 0, 0, back ? -330 : 330, LAND_H, LAND_W, LAND_H, Ui.WHITE);
		}
		// a few stars light up now and then
		for (int k = 0; k < 34; k++) {
			float beat = Mth.sin(now / 1000f * (0.5f + 0.9f * hash(k, 1)) + hash(k, 2) * 6.28f);
			if (beat < 0.35f) continue;
			float a = (beat - 0.35f) / 0.65f;
			int x = Math.round((hash(k, 3) - 0.5f) * 1100f), y = Math.round(-318f + hash(k, 4) * 190f), c = Ui.alpha(0xFFF3D9, a * (0.35f + 0.5f * hash(k, 5)));
			g.fill(x, y, x + 2, y + 2, c);
			if (a > 0.55f && k % 3 == 0) {
				int thin = Ui.alpha(0xFFF3D9, (a - 0.55f) * 0.9f);
				g.fill(x - 3, y, x, y + 2, thin);
				g.fill(x + 2, y, x + 5, y + 2, thin);
				g.fill(x, y - 3, x + 2, y, thin);
				g.fill(x, y + 2, x + 2, y + 5, thin);
			}
		}
		g.pose().popMatrix();
	}

	/** The element's colour over the whole night: a hint of it while the mouse is on a card, more once one is picked. */
	private void wash(GuiGraphicsExtractor g, Element shown, float dt, long now) {
		float to = picked != null ? 1f : shown != null ? 0.32f : 0f;
		wash += (to - wash) * Math.min(1f, dt * 5f);
		if (shown != null) washColor = washColor < 0 ? washOf(shown) : Ui.lerpColor(washColor, washOf(shown), Math.min(1f, dt * 7f));
		if (wash < 0.01f || washColor < 0) return;
		float beat = 0.92f + 0.08f * Mth.sin(now / 600f);
		int deep = Ui.shade(washColor, -0.3f);
		g.fill(0, 0, this.width, this.height, Ui.alpha(deep, 0.16f * wash * beat));
		g.fillGradient(0, this.height / 2, this.width, this.height, Ui.alpha(washColor, 0f), Ui.alpha(washColor, 0.26f * wash * beat));
	}

	private void card(GuiGraphicsExtractor g, int i, float age, long now) {
		Element e = ALL[i];
		float in = ease((age - 0.08f - 0.06f * i) / 0.42f);
		if (in <= 0.01f) return;
		float o = out[i], s = f * (1f + 0.075f * o);
		float cx = left + f * (CARD_X + CARD_STEP * i + CARD_W / 2f), cy = top + f * (CARD_Y + CARD_H / 2f - 3.5f * o + 16f * (1f - in));
		boolean chosenOne = e == picked;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale(s, s);
		int hw = CARD_W / 2, hh = CARD_H / 2;
		for (int k = 1; k <= 3; k++) g.fill(-hw - k + 1, -hh + 2 + k, hw + k - 1, hh + 1 + k, Ui.alpha(0x03080C, 0.10f * in * (0.6f + o)));
		if (o > 0.01f) {
			// the frame the design puts round the card under the mouse; the picked one's burns
			float burn = chosenOne ? 0.85f + 0.15f * Mth.sin(now / 260f) : 0.53f;
			outline(g, hw + 1, hh + 1, Ui.alpha(accent(e), burn * Math.min(1f, o * 1.3f) * in));
			if (chosenOne) {
				outline(g, hw + 2, hh + 2, Ui.alpha(accent(e), 0.34f * burn * in));
				outline(g, hw + 3, hh + 3, Ui.alpha(accent(e), 0.14f * burn * in));
			}
		}
		g.pose().scale(CARD_W / (float) ART_W, CARD_W / (float) ART_W);
		g.pose().translate(-ART_W / 2f, -ART_H / 2f);
		int white = Ui.alpha(0xFFFFFF, in);
		Symbols.picture(g, AvatarBending.id("textures/gui/element_select/card_" + e.id() + ".png"), 0, 0, ART_W, ART_H, 0, 0, ART_W, ART_H, ART_W, ART_H, white);
		if (e == Element.AVATAR) {
			// the four elements round the middle, as in the design
			Element[] four = {Element.AIR, Element.FIRE, Element.WATER, Element.EARTH};
			for (int k = 0; k < 4; k++) {
				Symbols.draw(g, Sprites.elementSmall(four[k]), FRAME_X - 38 + 39 * (k % 2), FRAME_Y - 37 + 36 * (k / 2), 37, 37, white);
			}
		} else {
			Symbols.draw(g, Sprites.element(e), FRAME_X - SYMBOL / 2, FRAME_Y - SYMBOL / 2, SYMBOL, SYMBOL, white);
		}
		g.pose().popMatrix();
		if (o > 0.02f) motes(g, e, cx, cy, s, o * in, now);
		Component name = Component.translatable(e.translationKey());
		text(g, name, cx, cy + s * (98f - hh), Ui.alpha(chosenOne ? Ui.shade(accent(e), 0.45f) : CREAM, in));
	}

	private static void outline(GuiGraphicsExtractor g, int hw, int hh, int argb) {
		g.outline(-hw, -hh, hw * 2, hh * 2, argb);
	}

	/** What the element sends up round a card that stands out: embers, drops, streaks of wind, leaves. */
	private void motes(GuiGraphicsExtractor g, Element e, float cx, float cy, float s, float strength, long now) {
		float t = now / 1000f;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		// quarter units: they glide instead of hopping from pixel to pixel
		g.pose().scale(s / 4f, s / 4f);
		for (int k = 0; k < 18; k++) {
			float a = hash(k, 11), b = hash(k, 12), c = hash(k, 13);
			float life = frac(t * (0.24f + 0.22f * b) + a), x, y;
			int w = 4, h = 4, color;
			Element of = e == Element.AVATAR ? ALL[k % 4] : e;
			switch (of) {
				case FIRE -> {
					x = (b - 0.5f) * 92f + Mth.sin(life * 7f + c * 6f) * 3f;
					y = 58f - life * (78f + 60f * c);
					color = k % 3 == 0 ? 0xFFF6B0 : k % 3 == 1 ? 0xFFB23E : 0xFF7821;
				}
				case WATER -> {
					x = (b - 0.5f) * 94f + Mth.sin(life * 5f + c * 6f) * 2f;
					y = 60f - life * (70f + 40f * c);
					color = k % 3 == 0 ? 0xD7FBFF : 0x38C2FF;
					h = 6;
				}
				case AIR -> {
					x = -62f + life * 124f;
					y = (b - 0.5f) * 122f + Mth.sin(life * 6f + c * 6f) * 5f;
					color = k % 3 == 0 ? 0xFFFDE5 : 0xFFD98A;
					w = 6 + (int) (10f * c);
					h = 3;
				}
				default -> {
					x = (b - 0.5f) * 96f + Mth.sin(life * 6f + c * 6f) * 8f;
					y = -60f + life * (110f + 20f * c);
					color = k % 3 == 0 ? 0xD8924E : k % 3 == 1 ? 0x9DCB56 : 0xFFF4B3;
					w = 5;
				}
			}
			float fade = Mth.sin(life * Mth.PI);
			int px = Math.round(x * 4f), py = Math.round(y * 4f);
			g.fill(px, py, px + w, py + h, Ui.alpha(color, fade * strength * 0.9f));
		}
		g.pose().popMatrix();
	}

	private void button(GuiGraphicsExtractor g, boolean over, float in) {
		boolean ready = picked != null;
		int w = buttonWidth(), h = buttonHeight();
		g.pose().pushMatrix();
		g.pose().translate(snap((this.width - w * letters) / 2f), snap(top + f * 223f));
		g.pose().scale(letters, letters);
		Ui.sprite(g, !ready ? CHOOSE : over ? CHOOSE_HOVER : CHOOSE_READY, 0, 0, w, h, Ui.alpha(0xFFFFFF, in));
		Component label = ready
				? Component.translatable("screen.avatarbending.element_select.confirm", Component.translatable("screen.avatarbending.element_select.who." + picked.id()))
				: Component.translatable("screen.avatarbending.element_select.pick");
		String shown = label.getString();
		if (this.font.width(shown) > w - 8) shown = this.font.plainSubstrByWidth(shown, w - 12) + "..";
		int color = !ready ? 0x9C968A : over ? 0xFFF6DC : CREAM;
		g.text(this.font, shown, (w - this.font.width(shown)) / 2, (h - 8) / 2, Ui.alpha(color, in), true);
		g.pose().popMatrix();
	}

	/** A text round x, in letters of the screen's size, on whole pixels. */
	private void text(GuiGraphicsExtractor g, Component text, float x, float y, int argb) {
		line(g, text.getVisualOrderText(), x, y, argb);
	}

	private void line(GuiGraphicsExtractor g, FormattedCharSequence text, float x, float y, int argb) {
		g.pose().pushMatrix();
		g.pose().translate(snap(x - this.font.width(text) * letters / 2f), snap(y));
		g.pose().scale(letters, letters);
		g.text(this.font, text, 0, 0, argb, true);
		g.pose().popMatrix();
	}

	/** A sentence under the cards; in a narrow window it takes a second line. */
	private void lines(GuiGraphicsExtractor g, Component text, float y, int argb) {
		List<FormattedCharSequence> all = this.font.split(text, Math.max(60, (int) ((this.width - 12) / letters)));
		for (int k = 0; k < Math.min(2, all.size()); k++) line(g, all.get(k), this.width / 2f, y + k * 10f * letters, argb);
	}

	private float snap(float v) {
		return Math.round(v / pixel) * pixel;
	}

	private static float frac(float v) {
		return v - (float) Math.floor(v);
	}

	private static float hash(int k, int salt) {
		return frac(Mth.sin(k * 127.1f + salt * 311.7f) * 4375.85f);
	}

	private static float ease(float t) {
		float k = Math.clamp(t, 0f, 1f);
		return 1f - (1f - k) * (1f - k) * (1f - k);
	}

	@Override
	protected boolean contentClicked(double mx, double my, int button) {
		if (chosen != 0) return true;
		if (onButton(mx, my)) {
			if (picked != null) confirm();
			else ClientSounds.ui("fail.generic");
			return true;
		}
		int at = cardAt(mx, my);
		if (at < 0) return false;
		pick(ALL[at]);
		return true;
	}

	private void pick(Element e) {
		if (picked == e) return;
		picked = e;
		ClientSounds.ui("ui.click");
	}

	@Override
	protected boolean contentKey(KeyEvent event) {
		if (chosen != 0) return true;
		if (picked != null && event.isConfirmation()) {
			confirm();
			return true;
		}
		if (event.isLeft() || event.isRight()) {
			int n = ALL.length, at = picked == null ? (event.isLeft() ? n : -1) : picked.ordinal();
			pick(ALL[(at + (event.isLeft() ? n - 1 : 1)) % n]);
			return true;
		}
		return false;
	}

	private void confirm() {
		ClientSounds.ui("ui.element_chosen");
		ClientPlayNetworking.send(new Payloads.ChooseElement(picked.id()));
		chosen = System.nanoTime() / 1_000_000L;
	}
}
