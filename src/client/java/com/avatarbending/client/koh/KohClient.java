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
import com.avatarbending.spirit.koh.KohEncounter;
import com.avatarbending.spirit.koh.KohAnswer;
import com.avatarbending.spirit.koh.KohCue;

/**
 * Koh on the client (decision 128): the keys he flashes on the screen, the scares, the jumpscare and the lair's sound.
 * <ul>
 * <li>A key: a pale key cap in the middle of the screen with its letter and a ring of darkness closing round it as
 * the time runs out. Pressing that key in time answers it; pressing one of his other keys, or letting it run out, is a
 * miss ({@link KohAnswer}; the server keeps its own deadline).</li>
 * <li>His face suddenly before yours: the view jolts and the edges go black for a moment.</li>
 * <li>The jumpscare: his face, the one he wore, fills the screen with a red flash and a hard shake, a different way each
 * time (decision 129): lunging in, strobing, sliding in from the side, rising from below.</li>
 * <li>The dark flickering (a scare of decision 129): the screen goes black a few times, and he is closer each time.</li>
 * <li>His lair is dark (decision 129): the fog closes in black and the edges of the view are dim. No music: whispers
 * far off, the stone creaking, water dripping, things skittering in the walls, breathing, all round you; while he
 * talks to you, your heartbeat.</li>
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
	private static int scareTicks, jumpTicks, jumpLength, jumpFace, jumpStyle;
	private static boolean inLair, talking;
	/** Decision 129: how dark the lair has become (0..1), the next noise in it, the flickers of a scare. */
	private static float dark;
	private static int noiseIn = 40, flickersLeft, flickerEvery, flickerTick;
	private static final String[] NOISES = {"koh.whisper_far", "koh.creak", "koh.drip", "koh.skitter_far", "koh.breath", "koh.whisper_far"};
	private static final java.util.Random NOISE = new java.util.Random();

	private KohClient() {
	}

	private static Identifier jumpscare(String face) {
		return AvatarBending.id("textures/gui/koh/jumpscare_" + face + ".png");
	}

	static {
		if (KEYS.length != KohEncounter.KEYS) throw new IllegalStateException("Koh's keys differ between client and server");
	}

	public static void cue(KohCue cue) {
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
			case "flicker" -> {
				flickersLeft = Math.max(1, cue.key());
				flickerEvery = Math.max(2, cue.ticks());
				flickerTick = 0;
			}
			case "jumpscare" -> {
				jumpFace = Mth.clamp(cue.key(), 0, 3);
				jumpStyle = Math.floorMod(cue.id(), 4);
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
		if (flickersLeft > 0 && ++flickerTick % flickerEvery == 0) {
			flickersLeft--;
			ClientSounds.ui("koh.flicker", 0.9f + NOISE.nextFloat() * 0.2f);
		}
		// the lair is dark, and its noises are all round you (no music, decision 129)
		dark = Mth.clamp(dark + (inLair ? 0.025f : -0.05f), 0f, 1f);
		ClientSounds.stopLoop("koh.lair");
		if (inLair && !mc.isPaused() && --noiseIn <= 0) {
			noiseIn = 45 + NOISE.nextInt(90);
			double a = NOISE.nextDouble() * Math.PI * 2, r = 5 + NOISE.nextDouble() * 10;
			ClientSounds.at(NOISES[NOISE.nextInt(NOISES.length)], me.getX() + Math.cos(a) * r, me.getEyeY() - 2 + NOISE.nextDouble() * 7,
					me.getZ() + Math.sin(a) * r, 0.7f + NOISE.nextFloat() * 0.4f, 0.85f + NOISE.nextFloat() * 0.3f);
		}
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
		ClientPlayNetworking.send(new KohAnswer(promptId, hit));
		ClientSounds.ui(hit ? "koh.prompt_hit" : "koh.prompt_miss");
		promptId = -1;
	}

	/** The lair's dark (decision 129): the fog closes in, black. Called from the fog setup. */
	public static void fog(net.minecraft.client.renderer.fog.FogData fog) {
		if (dark <= 0f) return;
		float end = Mth.lerp(dark, fog.environmentalEnd, 22f);
		fog.environmentalStart = Math.min(fog.environmentalStart, Mth.lerp(dark, fog.environmentalStart, 1.5f));
		fog.environmentalEnd = Math.min(fog.environmentalEnd, end);
		fog.skyEnd = Math.min(fog.skyEnd, end);
		fog.cloudEnd = Math.min(fog.cloudEnd, end);
	}

	public static void fogColor(org.joml.Vector4f color) {
		if (dark <= 0f) return;
		float k = 0.94f * dark;
		color.x += (0.015f - color.x) * k;
		color.y += (0.01f - color.y) * k;
		color.z += (0.02f - color.z) * k;
	}

	public static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		int w = g.guiWidth(), h = g.guiHeight();
		if (dark > 0f) {
			// the edges of the view dim in his lair
			int depth = (int) (Math.min(w, h) * 0.32f);
			for (int i = 0; i < depth; i += 4) {
				int col = Ui.alpha(0x000000, (1f - i / (float) depth) * 0.55f * dark);
				g.fill(0, i, w, i + 4, col);
				g.fill(0, h - i - 4, w, h - i, col);
				g.fill(i, 0, i + 4, h, col);
				g.fill(w - i - 4, 0, w - i, h, col);
			}
		}
		if (flickersLeft > 0 && flickerTick % flickerEvery < 3) g.fill(0, 0, w, h, 0xFF000000);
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

	/**
	 * His face over everything, shaking, with a red flash that fades; how it comes at you changes (decision 129): 0 lunging
	 * in, 1 strobing in and out of the dark, 2 sliding in from the side, 3 rising from below.
	 */
	private static void jumpscare(GuiGraphicsExtractor g, int w, int h) {
		float t = 1f - jumpTicks / (float) jumpLength;
		float alpha = t < 0.75f ? 1f : 1f - (t - 0.75f) / 0.25f;
		float grow = jumpStyle == 0 ? 1.05f + 0.25f * t : 1.12f + 0.08f * t;
		int size = (int) (Math.max(w, h) * grow);
		float shake = jumpStyle == 1 ? 30 : 18;
		int jx = (int) ((Math.random() - 0.5) * shake * (1 - t)), jy = (int) ((Math.random() - 0.5) * shake * (1 - t));
		int x = (w - size) / 2 + jx, y = (h - size) / 2 + jy;
		if (jumpStyle == 2) x += (int) (-w * Math.max(0f, 1f - t * 6f));
		if (jumpStyle == 3) y += (int) (h * Math.max(0f, 1f - t * 5f));
		g.fill(0, 0, w, h, Ui.alpha(0x000000, alpha));
		boolean shown = jumpStyle != 1 || t > 0.5f || ((int) (t * 40)) % 2 == 0;
		int argb = ((int) (255 * alpha) << 24) | 0xFFFFFF;
		if (shown) g.blit(RenderPipelines.GUI_TEXTURED, JUMPSCARE[jumpFace], x, y, 0f, 0f, size, size, 512, 512, 512, 512, argb);
		if (t < 0.25f) g.fill(0, 0, w, h, Ui.alpha(0xB00010, 0.5f * (1f - t / 0.25f)));
	}
}
