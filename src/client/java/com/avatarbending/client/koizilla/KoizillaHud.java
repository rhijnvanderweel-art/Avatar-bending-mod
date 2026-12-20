package com.avatarbending.client.koizilla;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.koizilla.Koizilla;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.hud.FightingHud;
import com.avatarbending.config.BendingConfig;

/**
 * The Koizilla's part of the fighting HUD (decisions 126, 128, 129; its own class since decision 138): the waves lapping
 * round the ability bar while the player becomes the giant and while they are it, and the giant's spirit bar in the
 * stamina bar's place.
 */
final class KoizillaHud {
	private static final Identifier WAVES_BACK = AvatarBending.id("textures/gui/koizilla/waves_back.png");
	private static final Identifier WAVES_MID = AvatarBending.id("textures/gui/koizilla/waves_mid.png");
	private static final Identifier WAVES_FRONT = AvatarBending.id("textures/gui/koizilla/waves_front.png");
	private static final Identifier WAVES_GLOW = AvatarBending.id("textures/gui/koizilla/waves_glow.png");
	private static final Identifier CURL_LEFT = AvatarBending.id("textures/gui/koizilla/waves_curl_left.png");
	private static final Identifier CURL_RIGHT = AvatarBending.id("textures/gui/koizilla/waves_curl_right.png");
	/** The wave textures (tools/koizilla_water_textures.py): three periods of 512 texels, four texels to a GUI pixel. */
	private static final int WAVE_W = 1536, WAVE_H = 128, WAVE_PERIOD = 512, WAVE_REGION_H = 120;

	/**
	 * The waves round the ability bar (decisions 126, 128): smooth water in three layers behind and above the bar, the far
	 * swell, the breaking waves and the near waves with their spray, each sliding its own way at its own pace (in steps
	 * finer than a pixel) and rising and falling, closed at both ends by a crest curling over. La's light glows under them,
	 * pulsing slowly while the form is ready and brightly in the form, where the water stands higher.
	 */
	static void waves(GuiGraphicsExtractor g, int x0, int y0, boolean form, int bottom) {
		float speed = BendingConfig.get().f("koizilla.hudWaveSpeed");
		float t = (System.currentTimeMillis() % 3_600_000L) / 1000f * speed;
		int left = x0 - 30, right = x0 + FightingHud.BAR_W + 30, width = right - left;
		int height = form ? 40 : 30;
		int top = y0 - (form ? 30 : 18);
		int regionW = width * 4;
		g.enableScissor(left, top - 2, right, bottom);
		wave(g, WAVES_BACK, left, top, width, height, regionW, -t * 22f, t * 0.9f, 0f, form ? 0xF0FFFFFF : 0xC8E0E8FF, bottom);
		wave(g, WAVES_MID, left, top, width, height, regionW, t * 38f, t * 1.3f, 1.7f, form ? 0xFFFFFFFF : 0xE8F0F4FF, bottom);
		float pulse = 0.5f + 0.5f * (float) Math.sin(t * 1.6f);
		int glow = Math.round(255 * (form ? 0.55f + 0.3f * pulse : 0.18f + 0.22f * pulse));
		wave(g, WAVES_GLOW, left, top, width, height, regionW, t * 9f, t * 0.6f, 3.1f, glow << 24 | 0xFFFFFF, -1);
		wave(g, WAVES_FRONT, left, top, width, height, regionW, t * 60f, t * 1.7f, 4.4f, form ? 0xFFFFFFFF : 0xF0F4F8FF, bottom);
		// the curling crests at both ends, rising and falling with the breaking waves, their water down to the screen's edge
		float bob = 4f + 3.5f * (float) Math.sin(t * 1.3f + 1.7f);
		int curlW = 64;
		int curl = form ? 0xFFFFFFFF : 0xE8F0F4FF;
		for (int side = 0; side < 2; side++) {
			Identifier tex = side == 0 ? CURL_LEFT : CURL_RIGHT;
			int cx = side == 0 ? left : right - curlW;
			g.blit(RenderPipelines.GUI_TEXTURED, tex, cx, top, 0f, bob, curlW, height, 256, WAVE_REGION_H, 256, WAVE_H, curl);
			if (bottom > top + height) {
				g.blit(RenderPipelines.GUI_TEXTURED, tex, cx, top + height, 0f, bob + WAVE_REGION_H - 6f, curlW,
						bottom - top - height, 256, 6, 256, WAVE_H, curl);
			}
		}
		g.disableScissor();
	}

	/**
	 * One layer of the waves: a window {@code regionW} texels wide, slid {@code shift} texels along and bobbing up and down.
	 * Decision 129: below the window the layer's own deep water goes on down to {@code bottom} (the screen's edge; -1:
	 * not), so the waves no longer end in a straight line halfway down the bar.
	 */
	private static void wave(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int regionW, float shift, float phase, float offset,
			int argb, int bottom) {
		float u = shift % WAVE_PERIOD;
		if (u < 0) u += WAVE_PERIOD;
		float v = 4f + 3.5f * (float) Math.sin(phase + offset);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, regionW, WAVE_REGION_H, WAVE_W, WAVE_H, argb);
		if (bottom > y + h) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y + h, u, v + WAVE_REGION_H - 6f, w, bottom - y - h, regionW, 6,
					WAVE_W, WAVE_H, argb);
		}
	}

	/**
	 * The Koizilla's spirit (decision 128), where the stamina bar is otherwise: a bar of glowing water that empties while
	 * the form lasts. A light runs along it; when it is low it pulses red; the tab shows how much is left.
	 */
	static void spiritBar(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		float frac = Math.clamp(Koizilla.staminaOf(mc.player), 0f, 1f);
		int w = g.guiWidth(), h = g.guiHeight();
		int x = w / 2 - FightingHud.BAR_W / 2, y = h - FightingHud.BAR_H - 8;
		Ui.sprite(g, Sprites.STAMINA_BACKGROUND, x, y, 142, 7);
		int inner = 140;
		int end = x + 1 + Math.round(inner * frac);
		boolean low = frac < BendingConfig.get().f("koizilla.staminaLow");
		int topColor = low ? Ui.lerp(0xFF7FD8FF, 0xFFFF8A8A, 0.5f + 0.5f * Ui.pulse(500)) : 0xFF9FE6FF;
		int bottomColor = low ? 0xFF8A2A3A : 0xFF1D5FB8;
		if (end > x + 1) {
			g.fillGradient(x + 1, y + 1, end, y + 6, topColor, bottomColor);
			// a light running along the water
			long now = System.currentTimeMillis();
			int span = Math.max(1, end - x - 1);
			int sweep = x + 1 + (int) ((now / 12) % (span + 24)) - 12;
			int s0 = Math.max(x + 1, sweep), s1 = Math.min(end, sweep + 10);
			if (s1 > s0) g.fill(s0, y + 1, s1, y + 3, 0x70FFFFFF);
			g.fill(Math.max(x + 1, end - 1), y + 1, end, y + 6, 0xFFE8FAFF);
		}
		Ui.sprite(g, Sprites.STAMINA_OVERLAY, x, y, 142, 7);
		int tx = w / 2 - 10, ty = y - 9;
		Ui.sprite(g, Sprites.STAMINA_TAB, tx, ty, 20, 9);
		String n = Math.round(frac * 100) + "%";
		g.centeredText(mc.font, n, w / 2, ty + 1, low ? 0xFFFF9A8A : 0xFF2A6FB0);
	}

	private KoizillaHud() {
	}
}
