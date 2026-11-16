package com.avatarbending.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;

/** Small drawing helpers shared by the HUD and the screens. Colors are ARGB ints. */
public final class Ui {
	public static final int TEXT = 0xFFE8E2D4;
	public static final int TEXT_DIM = 0xFF9C968A;
	public static final int TEXT_GOLD = 0xFFF0CC84;
	public static final int TEXT_BAD = 0xFFE06060;
	public static final int TEXT_GOOD = 0xFF7EE08A;
	public static final int WHITE = 0xFFFFFFFF;
	public static final int BLUE_FIRE = 0x3F8CF0;

	private Ui() {
	}

	public static void sprite(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, w, h);
	}

	/** Sprite multiplied by an ARGB color (white sprites take the color, alpha fades it). */
	public static void sprite(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int argb) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, w, h, argb);
	}

	/** Draws only the part of a sprite inside the given rectangle (bars filled partially). */
	public static void spriteClipped(GuiGraphicsExtractor g, Identifier id, int x, int y, int w, int h, int argb,
			int clipX0, int clipY0, int clipX1, int clipY1) {
		if (clipX1 <= clipX0 || clipY1 <= clipY0) return;
		g.enableScissor(clipX0, clipY0, clipX1, clipY1);
		sprite(g, id, x, y, w, h, argb);
		g.disableScissor();
	}

	public static int opaque(int rgb) {
		return 0xFF000000 | (rgb & 0xFFFFFF);
	}

	public static int alpha(int rgb, float a) {
		return ((int) (Math.clamp(a, 0f, 1f) * 255) << 24) | (rgb & 0xFFFFFF);
	}

	/** Mixes two rgb colours: t = 0 gives {@code a}, 1 gives {@code b}. */
	public static int lerpColor(int a, int b, float t) {
		int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
		int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
		int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return r << 16 | g << 8 | bl;
	}

	/** Mixes rgb towards white (f > 0) or black (f < 0). */
	public static int shade(int rgb, float f) {
		int r = (rgb >> 16) & 0xFF, gr = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
		if (f >= 0) {
			r += (int) ((255 - r) * f);
			gr += (int) ((255 - gr) * f);
			b += (int) ((255 - b) * f);
		} else {
			r = (int) (r * (1 + f));
			gr = (int) (gr * (1 + f));
			b = (int) (b * (1 + f));
		}
		return (rgb & 0xFF000000) | (r << 16) | (gr << 8) | b;
	}

	public static int lerp(int a, int b, float t) {
		t = Math.clamp(t, 0f, 1f);
		int out = 0;
		for (int shift = 0; shift <= 24; shift += 8) {
			int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
			out |= ((int) (ca + (cb - ca) * t) & 0xFF) << shift;
		}
		return out;
	}

	/** 0..1 sine pulse with the given period in milliseconds. */
	public static float pulse(long periodMs) {
		double t = (System.currentTimeMillis() % periodMs) / (double) periodMs;
		return (float) (0.5 + 0.5 * Math.sin(t * Math.PI * 2));
	}

	public static boolean inside(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	/** The element whose look the player's UI takes (the avatar's main element once chosen). */
	public static Element uiElement(BenderData data) {
		if (data == null || data.element() == null) return null;
		return data.element();
	}

	/** Accent color of the player's UI: element color, blue for blue-fire firebenders. */
	public static int accent(BenderData data) {
		Element e = uiElement(data);
		if (e == null) return 0xB0A890;
		if (e == Element.FIRE && data.blueFire()) return BLUE_FIRE;
		return e.color();
	}
}
