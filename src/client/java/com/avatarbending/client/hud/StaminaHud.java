package com.avatarbending.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import com.avatarbending.bender.BenderData;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.client.extension.ClientExtensions;

/**
 * Stamina bar above the ability slots, only in fighting mode. It takes the place of the experience bar (vanilla XP is
 * not used for bending) and the number sits in a small tab where the XP level number normally is, so hearts, armor
 * and food keep their vanilla positions. Recent loss shows as a pale "ghost" that drains after a short delay.
 */
public final class StaminaHud {
	private static float ghost = -1;
	private static long ghostHoldUntil;
	private static long lastFrame;

	private StaminaHud() {
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
		if (!FightingHud.active()) return;
		// another form's own bar takes the stamina bar's place (decisions 128, 138)
		if (ClientExtensions.staminaBar(g)) return;
		BenderData data = ClientState.data();
		float max = ClientState.maxStamina;
		if (data == null || max <= 0 || ClientState.stamina < 0) return;
		int w = g.guiWidth();
		int h = g.guiHeight();
		float frac = Math.clamp(ClientState.stamina / max, 0f, 1f);
		updateGhost(frac);

		int x = w / 2 - FightingHud.BAR_W / 2;
		int y = h - FightingHud.BAR_H - 8;
		Ui.sprite(g, Sprites.STAMINA_BACKGROUND, x, y, 142, 7);
		int inner = 140;
		int fillEnd = x + 1 + Math.round(inner * frac);
		int ghostEnd = x + 1 + Math.round(inner * ghost);
		if (ghostEnd > fillEnd) g.fill(fillEnd, y + 1, ghostEnd, y + 6, 0xB0F4E8D0);

		int accent = Ui.opaque(Ui.accent(data));
		float low = BendingConfig.get().f("stamina.lowThreshold");
		if (frac <= low) accent = Ui.lerp(accent, 0xFFE04040, 0.35f + 0.5f * Ui.pulse(600));
		Ui.spriteClipped(g, Sprites.STAMINA_FILL, x + 1, y + 1, inner, 5, accent, x + 1, y + 1, fillEnd, y + 6);
		Ui.sprite(g, Sprites.STAMINA_OVERLAY, x, y, 142, 7);

		// number tab between the hearts and the food bar
		int tx = w / 2 - 10;
		int ty = y - 9;
		Ui.sprite(g, Sprites.STAMINA_TAB, tx, ty, 20, 9);
		String n = Integer.toString((int) Math.floor(ClientState.stamina));
		int color = frac <= low ? 0xFFFF9A8A : Ui.opaque(Ui.shade(Ui.accent(data), 0.55f));
		g.centeredText(Minecraft.getInstance().font, n, w / 2, ty + 1, color);
	}

	private static void updateGhost(float frac) {
		long now = System.currentTimeMillis();
		float dt = lastFrame == 0 ? 0 : (now - lastFrame) / 1000f;
		lastFrame = now;
		if (ghost < frac || ghost < 0) {
			ghost = frac;
			return;
		}
		if (ghost > frac && ghostHoldUntil == 0) ghostHoldUntil = now + 400;
		if (now >= ghostHoldUntil) {
			ghost = Math.max(frac, ghost - dt * 0.6f);
			if (ghost <= frac) ghostHoldUntil = 0;
		}
	}
}
