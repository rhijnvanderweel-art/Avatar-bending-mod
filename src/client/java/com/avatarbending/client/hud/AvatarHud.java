package com.avatarbending.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import com.avatarbending.client.ClientState;
import com.avatarbending.client.gui.Ui;

/**
 * The Avatar State on the local player's screen: a bright light-blue flash when it begins (also for anyone standing
 * close), then a faint glow pulsing at the screen edges while it lasts. Drawn under the rest of the HUD.
 */
public final class AvatarHud {
	private static final int GLOW = 0x7FD4FF;
	private static float flashStrength;
	private static long flashStart;

	private AvatarHud() {
	}

	/** Starts a screen flash; {@code strength} 0..1. */
	public static void flash(float strength) {
		flashStrength = Math.max(0f, Math.min(1f, strength));
		flashStart = System.nanoTime();
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.options.hideGui) return;
		int w = g.guiWidth();
		int h = g.guiHeight();
		if (flashStrength > 0f) {
			float t = (System.nanoTime() - flashStart) / 1.0e9f / 0.7f;
			if (t >= 1f) {
				flashStrength = 0f;
			} else {
				g.fill(0, 0, w, h, Ui.alpha(GLOW, flashStrength * 0.65f * (1f - t) * (1f - t)));
			}
		}
		if (ClientState.publicState().avatarState()) edges(g, w, h, 0.16f + 0.08f * Ui.pulse(1800));
	}

	/** Light at the screen edges, fading towards the middle, in strips. */
	private static void edges(GuiGraphicsExtractor g, int w, int h, float alpha) {
		int band = Math.max(8, Math.min(w, h) / 6);
		int strips = 10;
		for (int i = 0; i < strips; i++) {
			float f = 1f - i / (float) strips;
			int c = Ui.alpha(GLOW, alpha * f * f / 2f);
			int a = band * i / strips;
			int b = band * (i + 1) / strips;
			g.fill(0, a, w, b, c);
			g.fill(0, h - b, w, h - a, c);
			g.fill(a, band, b, h - band, c);
			g.fill(w - b, band, w - a, h - band, c);
		}
	}
}
