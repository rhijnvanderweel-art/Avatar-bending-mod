package com.avatarbending.client.screen;

import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;
import com.avatarbending.AvatarBending;

/**
 * The meditation mini-game that opens the way into the Spirit World: a beam of moonlight sweeps back and forth along a
 * dark bar; press Space (or click) while it is inside the glowing zone. Three hits in a row open the veil; each hit
 * makes the zone smaller and the beam faster and moves the zone; one miss breaks the meditation. Esc gives up.
 * The numbers come from the server's config. The server decides what the result means.
 */
public class MinigameScreen extends BendingScreen {
	private static final int TRACK_W = 184, TRACK_H = 14;
	private static final int MOON = 0xCFE8FF;

	private final int hits;
	private final float zoneShrink;
	private final float speedUp;
	private final Random random = new Random();
	private float zoneWidth;
	private float sweeps;
	private float zoneStart;
	private int done;
	/** 0 = playing, 1 = won, -1 = missed; the screen closes a moment after it is decided. */
	private int result;
	private long decidedAt;
	private long lastNanos;
	/** Position of the beam along the bar, 0..1, and the way it moves. */
	private float pos;
	private int dir = 1;
	private float flash;
	private int px, py, pw, ph;
	private boolean sent;

	public MinigameScreen(List<String> args) {
		super(Component.translatable("screen.avatarbending.minigame.title"));
		this.hits = Math.max(1, parseInt(args, 0, 3));
		this.zoneWidth = parseFloat(args, 1, 0.24f);
		this.zoneShrink = parseFloat(args, 2, 0.72f);
		this.sweeps = parseFloat(args, 3, 0.9f);
		this.speedUp = parseFloat(args, 4, 1.22f);
		placeZone();
	}

	private static int parseInt(List<String> args, int i, int fallback) {
		try {
			return i < args.size() ? Integer.parseInt(args.get(i)) : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static float parseFloat(List<String> args, int i, float fallback) {
		try {
			return i < args.size() ? Float.parseFloat(args.get(i)) : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	/** A new spot for the zone, away from where the beam is now so a hit is never free. */
	private void placeZone() {
		for (int k = 0; k < 8; k++) {
			zoneStart = 0.05f + random.nextFloat() * (0.9f - zoneWidth);
			if (pos < zoneStart - 0.08f || pos > zoneStart + zoneWidth + 0.08f) return;
		}
	}

	@Override
	protected void layout() {
		pw = Math.min(this.width - 12, 232);
		ph = 104;
		px = (this.width - pw) / 2;
		py = (this.height - ph) / 2;
	}

	@Override
	public void tick() {
		super.tick();
		if (result != 0 && System.currentTimeMillis() - decidedAt > (result > 0 ? 900 : 1100)) {
			silentClose = true;
			onClose();
		}
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		long now = System.nanoTime();
		float dt = lastNanos == 0 ? 0f : Math.min(0.05f, (now - lastNanos) / 1.0e9f);
		lastNanos = now;
		if (result == 0) {
			pos += dir * dt * sweeps * 2f;
			if (pos >= 1f || pos <= 0f) {
				pos = Mth.clamp(pos, 0f, 1f);
				dir = -dir;
				ClientSounds.ui("spirit.minigame_tick", 1f + done * 0.08f);
			}
		}
		flash = Math.max(0f, flash - dt * 3f);

		g.fill(0, 0, this.width, this.height, Ui.alpha(0x05081A, 0.55f));
		Ui.sprite(g, SpiritSprites.DIALOGUE_BOX, px, py, pw, ph);
		g.centeredText(this.font, this.title, this.width / 2, py + 10, Ui.opaque(MOON));
		Component hint = result > 0 ? Component.translatable("screen.avatarbending.minigame.won")
				: result < 0 ? Component.translatable("screen.avatarbending.minigame.missed")
				: Component.translatable("screen.avatarbending.minigame.hint");
		g.centeredText(this.font, hint, this.width / 2, py + 24, result < 0 ? Ui.TEXT_BAD : Ui.TEXT_DIM);

		int tw = Math.min(TRACK_W, pw - 24);
		int tx = (this.width - tw) / 2;
		int ty = py + 44;
		Ui.sprite(g, SpiritSprites.MINIGAME_TRACK, tx, ty, tw, TRACK_H);
		int inner = tw - 6;
		int zx = tx + 3 + Math.round(zoneStart * inner);
		int zw = Math.max(6, Math.round(zoneWidth * inner));
		float glow = 0.65f + 0.35f * Ui.pulse(900);
		Ui.sprite(g, SpiritSprites.MINIGAME_ZONE, zx, ty + 2, zw, TRACK_H - 4, Ui.alpha(MOON, glow));
		int bx = tx + 3 + Math.round(pos * inner) - 2;
		Ui.sprite(g, SpiritSprites.MINIGAME_MARKER, bx, ty - 2, 5, 18);
		if (flash > 0) g.fill(tx, ty, tx + tw, ty + TRACK_H, Ui.alpha(result < 0 ? 0xE06060 : 0xFFFFFF, flash * 0.5f));

		// one moon per hit needed
		int pipW = hits * 13 - 4;
		int pipX = (this.width - pipW) / 2;
		for (int k = 0; k < hits; k++) {
			Ui.sprite(g, k < done ? SpiritSprites.MOON_FULL : SpiritSprites.MOON_EMPTY, pipX + k * 13, ty + 24, 9, 9);
		}
		g.centeredText(this.font, Component.translatable("screen.avatarbending.minigame.keys"), this.width / 2, py + ph - 16, Ui.TEXT_DIM);
	}

	private void press() {
		if (result != 0) return;
		boolean inside = pos >= zoneStart && pos <= zoneStart + zoneWidth;
		if (!inside) {
			result = -1;
			decidedAt = System.currentTimeMillis();
			flash = 1f;
			ClientSounds.ui("spirit.minigame_fail");
			send(false);
			return;
		}
		done++;
		flash = 1f;
		if (done >= hits) {
			result = 1;
			decidedAt = System.currentTimeMillis();
			ClientSounds.ui("spirit.minigame_success");
			send(true);
			return;
		}
		ClientSounds.ui("spirit.minigame_hit", 1f + done * 0.12f);
		zoneWidth *= zoneShrink;
		sweeps *= speedUp;
		placeZone();
	}

	private void send(boolean success) {
		if (sent) return;
		sent = true;
		ClientPlayNetworking.send(new Payloads.MinigameResult(success));
	}

	/** The server ended the game (walked away, timed out): close without answering. */
	public void cancelled() {
		sent = true;
		silentClose = true;
		onClose();
	}

	@Override
	protected boolean contentKey(KeyEvent event) {
		if (event.key() == InputConstants.KEY_SPACE || event.isConfirmation()) {
			press();
			return true;
		}
		return false;
	}

	@Override
	protected boolean contentClicked(double mx, double my, int button) {
		if (button == 0) {
			press();
			return true;
		}
		return false;
	}

	@Override
	public void onClose() {
		if (!sent) {
			ClientSounds.ui("spirit.minigame_fail");
			send(false);
		}
		super.onClose();
	}

	@Override
	public void removed() {
		// closed some other way (another screen, disconnect): the game is lost
		if (!sent) {
			sent = true;
			try {
				ClientPlayNetworking.send(new Payloads.MinigameResult(false));
			} catch (RuntimeException e) {
				AvatarBending.LOGGER.debug("Could not send the mini-game result", e);
			}
		}
		super.removed();
	}
}
