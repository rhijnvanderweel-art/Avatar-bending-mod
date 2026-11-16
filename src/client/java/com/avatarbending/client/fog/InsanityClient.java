package com.avatarbending.client.fog;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.bender.Benders;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.hud.FightingHud;
import com.avatarbending.spirit.Insanity;

/**
 * The client side of the Fog of Lost Souls (decision 128).
 *
 * <p>The meter: while its player is in the fog (or the insanity has not drained away yet) a bar over the hotbar shows
 * how far gone they are, a dim violet that turns sickly and pulses as it fills, "POSSESSED" when it is full. The view:
 * the more insanity, the more the world shakes and the darker and greyer the edges of the screen close in, with
 * flickers of black; the server adds the warping (nausea) from {@code nauseaAt} and the slowness. Others: every client
 * sees a player who is far gone trail dark haze and souls.
 */
public final class InsanityClient {
	private static final RandomSource RANDOM = RandomSource.create();
	private static float shown;
	private static long flicker;

	private InsanityClient() {
	}

	/** This player's insanity, as the server last sent it (0..100). */
	private static float own() {
		var data = com.avatarbending.client.ClientState.data();
		return data == null ? 0f : (float) (data.stat(Insanity.STAT) / 10.0);
	}

	/** Every client tick: the shaking view, and the haze round anyone far gone. */
	public static void tick(Minecraft mc) {
		LocalPlayer me = mc.player;
		if (me == null || mc.level == null || mc.isPaused()) return;
		float level = own();
		if (level > 15f && me.tickCount % 5 == 0) Cinema.localShake(me.position(), Math.min(0.9f, (level - 15f) / 85f * 0.9f), 6);
		if (level > 60f && RANDOM.nextInt(Math.max(4, (int) (140 - level))) == 0) flicker = System.currentTimeMillis() + 90 + RANDOM.nextInt(160);
		boolean firstPerson = mc.options.getCameraType().isFirstPerson();
		for (Player p : mc.level.players()) {
			int visual = Benders.publicState(p).visual(Insanity.VISUAL);
			if (visual < 3 || RANDOM.nextInt(12 - Math.min(10, visual)) != 0) continue;
			// the haze is for the others to see: round your own eyes it was a black blot over the view (round 20's pictures)
			if (p == me && firstPerson) continue;
			mc.level.addParticle(RANDOM.nextBoolean() ? ParticleTypes.SMOKE : ParticleTypes.ASH, p.getRandomX(0.6), p.getY() + 0.4 + RANDOM.nextDouble() * 1.6,
					p.getRandomZ(0.6), 0, 0.02, 0);
			if (visual >= 7 && RANDOM.nextInt(3) == 0) mc.level.addParticle(ParticleTypes.SOUL, p.getRandomX(0.4), p.getY() + 1.6, p.getRandomZ(0.4), 0, 0.04, 0);
		}
	}

	/** The meter over the hotbar and the closing-in edges of the view. */
	public static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer me = mc.player;
		if (me == null || mc.level == null) return;
		float level = own();
		boolean inFog = Insanity.inFog(mc.level, me.blockPosition());
		shown += (level - shown) * 0.2f;
		if (!inFog && level <= 0.01f) return;
		int w = g.guiWidth(), h = g.guiHeight();
		float k = Mth.clamp(level / 100f, 0f, 1f);
		// the edges close in: bands of darkness, thicker the further gone
		if (k > 0.05f) {
			int depth = (int) (Math.min(w, h) * 0.32f * k);
			for (int i = 0; i < depth; i += 2) {
				float a = (1f - i / (float) Math.max(1, depth)) * 0.55f * k;
				int col = Ui.alpha(0x14121A, a);
				g.fill(0, i, w, i + 2, col);
				g.fill(0, h - i - 2, w, h - i, col);
				g.fill(i, 0, i + 2, h, col);
				g.fill(w - i - 2, 0, w - i, h, col);
			}
			// a grey veil over everything
			g.fill(0, 0, w, h, Ui.alpha(0x3A3A40, 0.18f * k));
		}
		if (System.currentTimeMillis() < flicker) g.fill(0, 0, w, h, Ui.alpha(0x000000, 0.6f + 0.3f * k));
		// the meter
		int bw = 120, bh = 5;
		int x = w / 2 - bw / 2, y = h - FightingHud.BAR_H - (FightingHud.active() ? 30 : 46);
		g.fill(x - 1, y - 1, x + bw + 1, y + bh + 1, 0xC0101014);
		int fill = Math.round(bw * Mth.clamp(shown / 100f, 0f, 1f));
		int top = Ui.lerp(0xFF8E7FB0, 0xFFC86A7A, k), bottom = Ui.lerp(0xFF3C3260, 0xFF5A1828, k);
		if (k > 0.75f) {
			float pulse = Ui.pulse(Math.max(200, (long) (900 - 600 * k)));
			top = Ui.lerp(top, 0xFFFF6A6A, pulse * 0.5f);
		}
		if (fill > 0) g.fillGradient(x, y, x + fill, y + bh, top, bottom);
		// cracks of light across the bar
		for (int i = 1; i < 10; i++) g.fill(x + i * bw / 10, y, x + i * bw / 10 + 1, y + bh, 0x40000000);
		Component label = level >= 99.9f ? Component.translatable("hud.avatarbending.possessed") : Component.translatable("hud.avatarbending.insanity");
		int color = level >= 99.9f ? (Ui.pulse(400) > 0.5f ? 0xFFFF5A5A : 0xFFFFD0D0) : 0xFFB8B0D0;
		g.centeredText(mc.font, label, w / 2, y - 10, color);
	}
}
