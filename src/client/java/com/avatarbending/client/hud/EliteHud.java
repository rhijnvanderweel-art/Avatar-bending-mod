package com.avatarbending.client.hud;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.KeyBindings;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.input.Keys;
import com.avatarbending.config.ConfigTree;

/**
 * Elite mode on the HUD (decision 119): the elite hotbar that replaces the fighting hotbar (bigger slots in a frame of
 * the element's colour with a light running round it, a gold "ELITE" banner, rising sparks and the time left in a
 * shimmering bar), the meter beside the medallion (filling with the bending damage dealt; a pulsing "ELITE" badge with
 * the key when it is ready; the minutes left while it cools down), the banner when it becomes ready, and the lines the
 * bender says during the entry cutscene, typed out above the hotbar.
 */
public final class EliteHud {
	public static final int CELL = 26;
	private static final int PHRASES_PER_ELEMENT = 10;

	private static long phrasesStart = -1;
	private static int phrasesTicks;
	private static Element phrasesElement;
	private static int phraseA, phraseB;
	private static long readyShown = -1;

	private EliteHud() {
	}

	public static void register() {
		FxPlayer.register("elite.phrases", (level, fx, q) -> {
			phrasesStart = level.getGameTime();
			phrasesTicks = Math.max(20, (int) fx.scale());
			phrasesElement = Element.values()[Math.max(0, Math.min(Element.values().length - 1, fx.color()))];
			int seed = fx.seed() & 0x7FFFFFFF;
			phraseA = seed % PHRASES_PER_ELEMENT;
			phraseB = (phraseA + 1 + (seed / PHRASES_PER_ELEMENT) % (PHRASES_PER_ELEMENT - 1)) % PHRASES_PER_ELEMENT;
		});
		FxPlayer.register("elite.ready", (level, fx, q) -> readyShown = level.getGameTime());
	}

	/** The element whose elite hotbar is up for this public state, or null (also null during the entry). */
	public static Element hotbarElement(PublicBenderState pub) {
		int v = pub.visual(com.avatarbending.ability.elite.EliteMode.VISUAL);
		if (v <= 0 || v >= 100) return null;
		Element[] all = Element.values();
		return v - 1 < all.length ? all[v - 1] : null;
	}

	/** How many slots the fighting hotbar has right now: the elite hotbar's moves, or the usual seven. */
	public static int slotCount() {
		Element e = hotbarElement(ClientState.publicState());
		return e == null ? BenderData.SLOTS : Math.max(1, Abilities.eliteOf(e).size());
	}

	// ------------------------------------------------------------------ the elite hotbar

	public static void drawBar(GuiGraphicsExtractor g, Font font, BenderData data, PublicBenderState pub, Element element, int w, int h, float pt,
			ConfigTree cfg) {
		List<AbilityDef> moves = Abilities.eliteOf(element);
		int n = Math.max(1, moves.size());
		int barW = n * CELL + 12;
		int barH = CELL + 10;
		int x0 = w / 2 - barW / 2;
		int y0 = h - barH - 1;
		int color = element.color();
		long ms = System.currentTimeMillis();
		float pulse = Ui.pulse(1200);
		// the panel: dark, a band of the element's colour fading up from the bottom
		g.fill(x0, y0, x0 + barW, y0 + barH, 0xE0100E16);
		for (int k = 0; k < 8; k++) {
			g.fill(x0 + 1, y0 + barH - 1 - k, x0 + barW - 1, y0 + barH - k, Ui.alpha(color, 0.22f * (1 - k / 8f)));
		}
		// a double frame: the outer line in the element's colour, breathing; the inner one gold
		frame(g, x0, y0, barW, barH, Ui.alpha(color, 0.65f + 0.35f * pulse));
		frame(g, x0 + 2, y0 + 2, barW - 4, barH - 4, Ui.alpha(0xF0CC84, 0.55f));
		// a light running round the frame
		int perim = 2 * (barW + barH);
		for (int k = 0; k < 2; k++) {
			int pos = (int) ((ms / 6 + k * perim / 2) % perim);
			for (int t = 0; t < 14; t++) {
				int[] xy = onFrame(x0, y0, barW, barH, (pos - t + perim) % perim);
				g.fill(xy[0], xy[1], xy[0] + 1, xy[1] + 1, Ui.alpha(0xFFFFFF, 0.9f * (1 - t / 14f)));
			}
		}
		// corner gems
		for (int[] c : new int[][] {{x0 - 1, y0 - 1}, {x0 + barW - 2, y0 - 1}, {x0 - 1, y0 + barH - 2}, {x0 + barW - 2, y0 + barH - 2}}) {
			g.fill(c[0], c[1], c[0] + 3, c[1] + 3, Ui.opaque(Ui.lerp(color, 0xFFFFFF, 0.4f + 0.4f * pulse)));
		}
		// the banner over it: ELITE and the element
		String title = Component.translatable("hud.avatarbending.elite.title", Component.translatable(element.translationKey())).getString();
		int tw = font.width(title);
		int tx = w / 2 - tw / 2;
		int ty = y0 - 11;
		g.fill(tx - 6, ty - 2, tx + tw + 6, ty + 9, 0xC0100E16);
		g.fill(tx - 6, ty + 9, tx + tw + 6, ty + 10, Ui.alpha(color, 0.9f));
		g.text(font, title, tx, ty, Ui.lerp(0xFFF0CC84, 0xFFFFFFFF, pulse * 0.5f), true);
		// sparks rising from the bar
		for (int k = 0; k < 10; k++) {
			long life = 1400 + (k * 137) % 900;
			float f = ((ms + k * 311L) % life) / (float) life;
			int sx = x0 + 4 + (int) ((k * 53 + (ms / life) * 97) % (barW - 8));
			int sy = y0 - (int) (f * 18);
			g.fill(sx, sy, sx + 1, sy + 1, Ui.alpha(Ui.lerp(color, 0xFFFFFF, 0.5f), 0.8f * (1 - f)));
		}
		// the slots
		boolean keys = com.avatarbending.client.input.FightingInput.keysScheme();
		for (int i = 0; i < n; i++) {
			int cx = x0 + 6 + i * CELL;
			int cy = y0 + 5;
			boolean selected = !ClientState.subActive && ClientState.slot == i;
			g.fill(cx, cy, cx + CELL - 2, cy + CELL - 2, 0xFF07060A);
			g.fill(cx + 1, cy + 1, cx + CELL - 3, cy + CELL - 3, Ui.alpha(color, 0.18f + (selected ? 0.25f : 0f)));
			frame(g, cx, cy, CELL - 2, CELL - 2, selected ? Ui.lerp(0xFFFFFFFF, Ui.opaque(color), 0.3f * pulse) : Ui.alpha(color, 0.7f));
			AbilityDef def = i < moves.size() ? moves.get(i) : null;
			if (def != null) {
				Ui.sprite(g, Sprites.ability(def), cx + 2, cy + 2, 20, 20);
				boolean running = pub.visual(def.id()) != 0;
				if (running) Ui.sprite(g, Sprites.ACTIVE_GLOW, cx + 1, cy + 1, 22, 22, Ui.alpha(color, 0.55f + 0.45f * Ui.pulse(900)));
				float cd = ClientState.cooldownFraction(def.id(), pt);
				if (cd > 0) {
					int top = cy + 2 + Math.round(20 * (1 - cd));
					g.fill(cx + 2, cy + 2, cx + 22, cy + 22, 0x60000000);
					g.fill(cx + 2, top, cx + 22, cy + 22, 0x90000000);
					float secs = ClientState.cooldownSecondsLeft(def.id());
					if (cfg.b("client.hud.showCooldownSeconds") && secs >= 0.05f) {
						g.centeredText(font, Integer.toString((int) Math.ceil(secs)), cx + 12, cy + 8, 0xFFFFFFFF);
					}
				}
			}
			if (cfg.b("client.hud.showSlotNumbers")) {
				String label = FightingHud.keyLabel(Keys.keyName(KeyBindings.SLOT_BINDINGS.get(i)));
				g.text(font, label, cx + 2, cy + CELL - 11, keys ? 0xFFF0CC84 : 0xFFD8D2C4, true);
			}
		}
		// the time left, under the slots
		float left = ClientState.cooldownFraction(com.avatarbending.ability.elite.EliteMode.TIMER, pt);
		int tx0 = x0 + 6, tx1 = x0 + barW - 6;
		g.fill(tx0, y0 + barH - 4, tx1, y0 + barH - 2, 0xA0000000);
		if (left > 0) {
			int fill = tx0 + Math.round((tx1 - tx0) * left);
			g.fill(tx0, y0 + barH - 4, fill, y0 + barH - 2, Ui.opaque(Ui.lerp(color, 0xFFFFFF, 0.25f)));
			int glint = tx0 + (int) ((ms / 8) % Math.max(1, fill - tx0 + 1));
			g.fill(glint, y0 + barH - 4, Math.min(fill, glint + 3), y0 + barH - 2, 0xFFFFFFFF);
		}
	}

	private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int argb) {
		g.fill(x, y, x + w, y + 1, argb);
		g.fill(x, y + h - 1, x + w, y + h, argb);
		g.fill(x, y + 1, x + 1, y + h - 1, argb);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
	}

	/** A point {@code d} pixels along a rectangle's outline, clockwise from its top left corner. */
	private static int[] onFrame(int x, int y, int w, int h, int d) {
		if (d < w) return new int[] {x + d, y};
		d -= w;
		if (d < h) return new int[] {x + w - 1, y + d};
		d -= h;
		if (d < w) return new int[] {x + w - 1 - d, y + h - 1};
		d -= w;
		return new int[] {x, y + h - 1 - Math.min(d, h - 1)};
	}

	// ------------------------------------------------------------------ the meter by the medallion

	/** Over the medallion at ({@code bx}, {@code by}): the meter, the ready badge, or the wait. */
	public static void drawMeter(GuiGraphicsExtractor g, Font font, BenderData data, PublicBenderState pub, int bx, int by, float pt) {
		Element e = data.element();
		if (e == null || e == Element.AVATAR || Abilities.eliteOf(e).isEmpty()) return;
		if (pub.visual(com.avatarbending.ability.elite.EliteMode.VISUAL) > 0) return;
		int color = e.color();
		float cooling = ClientState.cooldownFraction(com.avatarbending.ability.elite.EliteMode.COOLDOWN, pt);
		boolean ready = ClientState.cooldownFraction(com.avatarbending.ability.elite.EliteMode.READY, pt) > 0;
		int y = by - 5;
		g.fill(bx + 1, y, bx + 21, y + 3, 0xA0000000);
		if (cooling > 0) {
			// the wait: a grey bar draining, the minutes beside it
			g.fill(bx + 2, y + 1, bx + 2 + Math.round(18 * cooling), y + 2, 0xFF8A8478);
			int mins = (int) Math.ceil(ClientState.cooldownSecondsLeft(com.avatarbending.ability.elite.EliteMode.COOLDOWN) / 60f);
			g.text(font, mins + "m", bx + 23, y - 3, 0xFF9C968A, true);
		} else if (ready) {
			float p = Ui.pulse(600);
			g.fill(bx + 2, y + 1, bx + 20, y + 2, Ui.opaque(Ui.lerp(color, 0xFFFFFF, p)));
			String badge = Component.translatable("hud.avatarbending.elite.ready", key()).getString();
			g.text(font, badge, bx + 23, y - 3, Ui.lerp(0xFFF0CC84, 0xFFFFFFFF, p), true);
		} else {
			float meter = (float) data.stat(com.avatarbending.ability.elite.EliteMode.METER);
			if (meter > 0) g.fill(bx + 2, y + 1, bx + 2 + Math.round(18 * meter), y + 2, Ui.opaque(color));
		}
	}

	private static String key() {
		return Keys.ELITE == null ? "V" : Keys.ELITE.getTranslatedKeyMessage().getString();
	}

	// ------------------------------------------------------------------ banners and phrases

	/** The element's glow at the edges of the elite bender's screen (decision 120): a slow, heavy pulse, like a heartbeat. */
	private static final Element[] VIGNETTE_ORDER = {Element.AIR, Element.WATER, Element.FIRE, Element.EARTH};
	private static final int[] VIGNETTE = {0xCFE6FF, 0x2A8CFF, 0xFF5A1A, 0x6FBF3A};

	private static void vignette(GuiGraphicsExtractor g, int w, int h, double now) {
		Element e = hotbarElement(ClientState.publicState());
		if (e == null) return;
		int rgb = 0xFFFFFF;
		for (int k = 0; k < VIGNETTE_ORDER.length; k++) if (VIGNETTE_ORDER[k] == e) rgb = VIGNETTE[k];
		// two beats close together, then a rest
		double beat = (now % 30) / 30.0;
		float pulse = (float) (Math.exp(-Math.pow((beat - 0.08) * 14, 2)) + 0.7 * Math.exp(-Math.pow((beat - 0.24) * 14, 2)));
		float strength = 0.16f + 0.12f * pulse;
		int bands = 14, depth = Math.max(18, Math.min(w, h) / 7);
		for (int k = 0; k < bands; k++) {
			float a = strength * (1 - k / (float) bands) * (1 - k / (float) bands);
			int c = Ui.alpha(rgb, a);
			int d0 = depth * k / bands, d1 = depth * (k + 1) / bands;
			g.fill(0, d0, w, d1, c);
			g.fill(0, h - d1, w, h - d0, c);
			g.fill(d0, d1, d1, h - d1, c);
			g.fill(w - d1, d1, w - d0, h - d1, c);
		}
	}

	/** The "ready" banner, and the lines said in the entry cutscene, typed out above the hotbar. */
	public static void drawText(GuiGraphicsExtractor g, net.minecraft.client.DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return; // hidden with the rest of the HUD (F1) by the HUD element registry
		Font font = mc.font;
		int w = g.guiWidth(), h = g.guiHeight();
		double now = mc.level.getGameTime() + delta.getGameTimeDeltaPartialTick(false);
		vignette(g, w, h, now);
		if (readyShown >= 0 && now - readyShown < 70) {
			float a = (float) Math.min(1, Math.min((now - readyShown) / 6.0, (70 - (now - readyShown)) / 12.0));
			String line = Component.translatable("hud.avatarbending.elite.ready_banner", key()).getString();
			int tw = font.width(line);
			g.fill(w / 2 - tw / 2 - 8, h / 3 - 4, w / 2 + tw / 2 + 8, h / 3 + 12, Ui.alpha(0x100E16, 0.75f * a));
			g.centeredText(font, line, w / 2, h / 3, Ui.alpha(0xF0CC84, a));
		}
		if (phrasesStart < 0 || phrasesElement == null) return;
		double t = now - phrasesStart;
		if (t > phrasesTicks + 50) {
			phrasesStart = -1;
			return;
		}
		String el = phrasesElement.name().toLowerCase(java.util.Locale.ROOT);
		String[] lines = {Component.translatable("elite.avatarbending." + el + ".phrase." + phraseA).getString(),
				Component.translatable("elite.avatarbending." + el + ".phrase." + phraseB).getString()};
		double[] starts = {8, phrasesTicks * 0.45};
		int y = h - 78;
		for (int k = 0; k < 2; k++) {
			double lt = t - starts[k];
			if (lt < 0) continue;
			int chars = Math.min(lines[k].length(), (int) (lt * 1.6));
			String shown = lines[k].substring(0, chars);
			float a = (float) Math.min(1, (phrasesTicks + 50 - t) / 20.0);
			int color = Ui.alpha(Ui.lerp(phrasesElement.color(), 0xFFFFFF, 0.6f), Math.max(0, a));
			int tw = font.width(lines[k]);
			g.text(font, "“" + shown + (chars < lines[k].length() ? "_" : "”"), w / 2 - tw / 2, y + k * 11, color, true);
		}
	}
}
