package com.avatarbending.client.koh;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;
import com.avatarbending.spirit.koh.KohEncounter;

/**
 * Koh on the client (decision 128): the keys he flashes on the screen, the scares, the jumpscare and the lair's sound.
 * <ul>
 * <li>A key: a pale key cap in the middle of the screen with its letter and a ring of darkness closing round it as
 * the time runs out. Pressing that key in time answers it; pressing one of his other keys, or letting it run out, is a
 * miss ({@link Payloads.KohAnswer}; the server keeps its own deadline).</li>
 * <li>His face suddenly before yours: the view jolts and the edges go black for a moment.</li>
 * <li>The jumpscare: his face, the one he wore, fills the screen with a red flash and a hard shake.</li>
 * <li>In his lair a slow drone plays, and while he talks to you a heartbeat under it.</li>
 * </ul>
 */
public final class KohClient {
	/** The keys the server's indices stand for (KohEncounter.KEYS of them). */
	private static final int[] KEYS = {InputConstants.KEY_Y, InputConstants.KEY_U, InputConstants.KEY_I, InputConstants.KEY_O, InputConstants.KEY_H,
			InputConstants.KEY_J, InputConstants.KEY_N, InputConstants.KEY_M, InputConstants.KEY_Z, InputConstants.KEY_V};
	private static final String[] LETTERS = {"Y", "U", "I", "O", "H", "J", "N", "M", "Z", "V"};
	private static final Identifier[] JUMPSCARE = {jumpscare("own"), jumpscare("monkey"), jumpscare("monster"), jumpscare("bender")};

	private static int promptId = -1, promptKey, promptTicks, promptLeft;
	private static final boolean[] wasDown = new boolean[KEYS.length];
	private static int scareTicks, jumpTicks, jumpLength, jumpFace;
	private static boolean inLair, talking;

	private KohClient() {
	}

	private static Identifier jumpscare(String face) {
		return AvatarBending.id("textures/gui/koh/jumpscare_" + face + ".png");
	}

	static {
		if (KEYS.length != KohEncounter.KEYS) throw new IllegalStateException("Koh's keys differ between client and server");
	}

	public static void cue(Payloads.KohCue cue) {
		Minecraft mc = Minecraft.getInstance();
		switch (cue.kind()) {
			case "prompt" -> {
				promptId = cue.id();
				promptKey = Mth.clamp(cue.key(), 0, KEYS.length - 1);
				promptTicks = Math.max(1, cue.ticks());
				promptLeft = promptTicks;
				// a key already held down does not count: it must be pressed now
				for (int i = 0; i < KEYS.length; i++) wasDown[i] = InputConstants.isKeyDown(KEYS[i]);
			}
			case "prompt_clear" -> promptId = -1;
			case "scare" -> {
				scareTicks = Math.max(1, cue.ticks());
				if (mc.player != null) Cinema.localShake(mc.player.position(), 0.9f, 12);
			}
			case "jumpscare" -> {
				jumpFace = Mth.clamp(cue.key(), 0, 3);
				jumpLength = Math.max(10, cue.ticks());
				jumpTicks = jumpLength;
				promptId = -1;
				ClientSounds.ui("koh.scream_ui");
				if (mc.player != null) Cinema.localShake(mc.player.position(), 1.6f, 24);
			}
			case "talk" -> talking = cue.key() == 1;
			case "lair" -> inLair = cue.key() == 1;
			default -> {
			}
		}
	}

	public static void tick(Minecraft mc) {
		LocalPlayer me = mc.player;
		if (me == null || mc.level == null) {
			inLair = talking = false;
			promptId = -1;
			return;
		}
		if (scareTicks > 0) scareTicks--;
		if (jumpTicks > 0) jumpTicks--;
		// the lair's drone, and the heartbeat while he talks to you
		if (inLair) ClientSounds.loop("koh.lair", me, "koh.lair_drone", 0.8f, 1f);
		else ClientSounds.stopLoop("koh.lair");
		if (talking) ClientSounds.loop("koh.dread", me, "koh.heartbeat", 0.9f, 1f);
		else ClientSounds.stopLoop("koh.dread");
		if (promptId < 0 || mc.isPaused()) return;
		for (int i = 0; i < KEYS.length; i++) {
			boolean down = InputConstants.isKeyDown(KEYS[i]);
			boolean pressed = down && !wasDown[i];
			wasDown[i] = down;
			if (!pressed || mc.gui.screen() != null) continue;
			answer(i == promptKey);
			return;
		}
		if (--promptLeft <= 0) answer(false);
	}

	private static void answer(boolean hit) {
		ClientPlayNetworking.send(new Payloads.KohAnswer(promptId, hit));
		ClientSounds.ui(hit ? "koh.prompt_hit" : "koh.prompt_miss");
		promptId = -1;
	}

	public static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		int w = g.guiWidth(), h = g.guiHeight();
		if (scareTicks > 0) {
			// the edges go black for a moment
			float k = scareTicks / 30f;
			int depth = (int) (Math.min(w, h) * 0.4f * k);
			for (int i = 0; i < depth; i += 3) {
				int col = Ui.alpha(0x000000, (1f - i / (float) Math.max(1, depth)) * 0.85f * k);
				g.fill(0, i, w, i + 3, col);
				g.fill(0, h - i - 3, w, h - i, col);
				g.fill(i, 0, i + 3, h, col);
				g.fill(w - i - 3, 0, w - i, h, col);
			}
		}
		if (promptId >= 0) prompt(g, mc, w, h);
		if (jumpTicks > 0) jumpscare(g, w, h);
	}

	/** The key cap, its letter and the closing ring of dark. */
	private static void prompt(GuiGraphicsExtractor g, Minecraft mc, int w, int h) {
		float left = Mth.clamp(promptLeft / (float) promptTicks, 0f, 1f);
		int cx = w / 2, cy = h / 2 - 36;
		// the closing ring: a square frame of dark shrinking towards the cap
		int r = (int) (22 + 46 * left);
		int ring = Ui.alpha(0x1A0006, 0.55f + 0.35f * (1f - left));
		g.fill(cx - r, cy - r, cx + r, cy - r + 3, ring);
		g.fill(cx - r, cy + r - 3, cx + r, cy + r, ring);
		g.fill(cx - r, cy - r, cx - r + 3, cy + r, ring);
		g.fill(cx + r - 3, cy - r, cx + r, cy + r, ring);
		// the cap
		boolean urgent = left < 0.35f && Ui.pulse(160) > 0.5f;
		g.fill(cx - 17, cy - 17, cx + 17, cy + 17, 0xE0101010);
		g.fillGradient(cx - 15, cy - 15, cx + 15, cy + 15, urgent ? 0xFFF4D8D8 : 0xFFEDE6DA, urgent ? 0xFFB06060 : 0xFF9A9286);
		g.fill(cx - 15, cy + 11, cx + 15, cy + 15, 0x50000000);
		g.pose().pushMatrix();
		g.pose().translate(cx, cy - 7);
		g.pose().scale(2.5f, 2.5f);
		// no drop shadow: scaled up it smeared the O into a slashed zero
		String letter = LETTERS[promptKey];
		g.text(mc.font, letter, -mc.font.width(letter) / 2, 0, 0xFF1A1014, false);
		g.pose().popMatrix();
	}

	/** His face over everything, shaking, with a red flash that fades. */
	private static void jumpscare(GuiGraphicsExtractor g, int w, int h) {
		float t = 1f - jumpTicks / (float) jumpLength;
		float alpha = t < 0.75f ? 1f : 1f - (t - 0.75f) / 0.25f;
		int size = (int) (Math.max(w, h) * (1.05f + 0.25f * t));
		int jx = (int) ((Math.random() - 0.5) * 18 * (1 - t)), jy = (int) ((Math.random() - 0.5) * 18 * (1 - t));
		int x = (w - size) / 2 + jx, y = (h - size) / 2 + jy;
		g.fill(0, 0, w, h, Ui.alpha(0x000000, alpha));
		int argb = ((int) (255 * alpha) << 24) | 0xFFFFFF;
		g.blit(RenderPipelines.GUI_TEXTURED, JUMPSCARE[jumpFace], x, y, 0f, 0f, size, size, 512, 512, 512, 512, argb);
		if (t < 0.25f) g.fill(0, 0, w, h, Ui.alpha(0xB00010, 0.5f * (1f - t / 0.25f)));
	}
}
