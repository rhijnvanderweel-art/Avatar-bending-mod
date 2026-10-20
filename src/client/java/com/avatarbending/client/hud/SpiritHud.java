package com.avatarbending.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import com.avatarbending.bender.Element;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;

/**
 * The meditation progress ring (below the crosshair: a ring of pixels that fills, with the sun for the Fire Temple
 * and the moon for the oasis and the Spirit World) and the soft white-blue veil that covers the screen for a moment
 * when crossing into or out of the Spirit World.
 */
public final class SpiritHud {
	public static final int NONE = 0, TEMPLE = 1, OASIS = 2, MOON = 3, WAKE = 4;
	private static final int VEIL = 0xDCEBFF;
	private static int kind;
	private static float progress;
	private static float shownProgress;
	private static long veilStart;
	private static boolean veil;

	private SpiritHud() {
	}

	public static void progress(int k, float p) {
		if (k != kind) shownProgress = 0f;
		kind = k;
		progress = p;
	}

	/** Crossing the veil: the screen washes white-blue and clears again. */
	public static void veil(String direction) {
		veil = true;
		veilStart = System.nanoTime();
		ClientSounds.ui(direction.equals("enter") ? "spirit.veil_in" : "spirit.veil_out");
	}

	public static void reset() {
		kind = NONE;
		progress = 0f;
		veil = false;
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		int w = g.guiWidth(), h = g.guiHeight();
		if (veil) {
			float t = (System.nanoTime() - veilStart) / 1.0e9f / 1.8f;
			if (t >= 1f) {
				veil = false;
			} else {
				float a = t < 0.15f ? t / 0.15f : 1f - (t - 0.15f) / 0.85f;
				g.fill(0, 0, w, h, Ui.alpha(VEIL, 0.9f * a));
			}
		}
		if (kind == NONE) return;
		shownProgress += (progress - shownProgress) * 0.25f;
		int cx = w / 2, cy = h / 2 + 28;
		int color = kind == TEMPLE ? 0xFFB040 : 0xBFE3FF;
		// 24 pixel dots in a ring; lit ones up to the progress
		int dots = 24;
		for (int k = 0; k < dots; k++) {
			double a = -Math.PI / 2 + k / (double) dots * Math.PI * 2;
			int x = cx + (int) Math.round(Math.cos(a) * 11);
			int y = cy + (int) Math.round(Math.sin(a) * 11);
			boolean lit = k < Math.round(shownProgress * dots);
			g.fill(x - 1, y - 1, x + 1, y + 1, lit ? Ui.opaque(color) : Ui.alpha(0x1A2142, 0.7f));
		}
		if (kind == TEMPLE) {
			Ui.sprite(g, Sprites.elementSmall(Element.FIRE), cx - 8, cy - 8, 16, 16);
		} else {
			g.fill(cx - 4, cy - 4, cx + 4, cy + 4, Ui.alpha(color, 0.35f + 0.25f * Ui.pulse(1400)));
			g.fill(cx - 3, cy - 5, cx + 3, cy + 5, Ui.alpha(color, 0.55f));
			g.fill(cx - 5, cy - 3, cx + 5, cy + 3, Ui.alpha(color, 0.55f));
		}
		Component label = Component.translatable("hud.avatarbending.meditate." + switch (kind) {
			case TEMPLE -> "temple";
			case OASIS -> "oasis";
			case MOON -> "moon";
			default -> "wake";
		});
		g.centeredText(mc.font, label, cx, cy + 16, Ui.alpha(color, 0.9f));
	}
}
