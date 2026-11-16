package com.avatarbending.client.screen;

import java.util.List;

import com.google.gson.JsonPrimitive;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.PlayerSettings;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.sound.BendingVolume;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;

/**
 * Settings: mod volume, effect quality and HUD labels from the {@code client} section of the config, plus two that
 * the server keeps per player (decision 115): the fighting hotbar's control scheme, and giving up blue fire for good
 * (a second click confirms; it never comes back).
 */
final class SettingsTab implements SkillTreeScreen.Tab {
	private static final List<String> QUALITIES = List.of("low", "normal", "high");
	private SkillTreeScreen s;
	private int x, y, w;
	private int sliderX, sliderY, sliderW;
	private boolean draggingSlider;
	private long savedHintUntil;
	private PixelButton blueFire;
	private long confirmUntil;

	@Override
	public void layout(SkillTreeScreen screen, int x, int y, int w, int h) {
		this.s = screen;
		this.x = x;
		this.y = y;
		this.w = w;
		int bw = Math.min(220, w - 20);
		int bx = x + (w - bw) / 2;
		sliderX = bx;
		sliderY = y + 8;
		sliderW = bw;
		screen.addButton(new PixelButton(bx, y + 36, bw, 20, () -> Component.translatable("screen.avatarbending.settings.quality",
				Component.translatable("screen.avatarbending.settings.quality." + quality())), this::cycleQuality));
		screen.addButton(new PixelButton(bx, y + 60, bw, 20, () -> Component.translatable("screen.avatarbending.settings.slot_numbers",
				onOff("client.hud.showSlotNumbers")), () -> toggle("client.hud.showSlotNumbers")));
		screen.addButton(new PixelButton(bx, y + 84, bw, 20, () -> Component.translatable("screen.avatarbending.settings.cooldown_seconds",
				onOff("client.hud.showCooldownSeconds")), () -> toggle("client.hud.showCooldownSeconds")));
		screen.addButton(new PixelButton(bx, y + 108, bw, 20, () -> Component.translatable("screen.avatarbending.settings.hotbar_scheme",
				Component.translatable(numberKeys() ? "screen.avatarbending.settings.hotbar_scheme.keys" : "screen.avatarbending.settings.hotbar_scheme.scroll")),
				this::toggleScheme));
		blueFire = new PixelButton(bx, y + 132, bw, 20, () -> Component.translatable(System.currentTimeMillis() < confirmUntil
				? "screen.avatarbending.settings.blue_fire_confirm" : "screen.avatarbending.settings.blue_fire"), this::refuseBlueFire);
		blueFire.visible = false;
		screen.addButton(blueFire);
	}

	private static boolean numberKeys() {
		BenderData d = ClientState.data();
		return d != null && PlayerSettings.numberKeys(d);
	}

	private void toggleScheme() {
		ClientPlayNetworking.send(new Payloads.PlayerSetting("hotbar_scheme", numberKeys() ? "scroll" : "keys"));
		changed();
	}

	/** First click arms, a second click within four seconds gives blue fire up for good. */
	private void refuseBlueFire() {
		long now = System.currentTimeMillis();
		if (now >= confirmUntil) {
			confirmUntil = now + 4000;
			return;
		}
		confirmUntil = 0;
		ClientPlayNetworking.send(new Payloads.PlayerSetting("refuse_blue_fire", ""));
	}

	private static String quality() {
		String q = BendingConfig.local().s("client.effectQuality");
		return QUALITIES.contains(q) ? q : "normal";
	}

	private static Component onOff(String path) {
		return Component.translatable(BendingConfig.local().b(path) ? "screen.avatarbending.settings.on" : "screen.avatarbending.settings.off");
	}

	private void cycleQuality() {
		String next = QUALITIES.get((QUALITIES.indexOf(quality()) + 1) % QUALITIES.size());
		BendingConfig.setLocal("client.effectQuality", new JsonPrimitive(next));
		changed();
	}

	private void toggle(String path) {
		BendingConfig.setLocal(path, new JsonPrimitive(!BendingConfig.local().b(path)));
		changed();
	}

	private void changed() {
		savedHintUntil = System.currentTimeMillis() + 2500;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int mx, int my, float delta) {
		Font font = s.getFont();
		float v = BendingVolume.get();
		boolean hover = Ui.inside(mx, my, sliderX, sliderY, sliderW, 20);
		if (hover) s.hover("volume");
		Ui.sprite(g, Sprites.SLIDER_TRACK, sliderX, sliderY, sliderW, 20);
		int hx = sliderX + Math.round(v * (sliderW - 8));
		Ui.sprite(g, hover || draggingSlider ? Sprites.SLIDER_HANDLE_HOVER : Sprites.SLIDER_HANDLE, hx, sliderY, 8, 20);
		g.centeredText(font, Component.translatable("screen.avatarbending.settings.volume", Math.round(v * 100)),
				sliderX + sliderW / 2, sliderY + 6, hover ? Ui.TEXT_GOLD : Ui.TEXT);
		BenderData d = ClientState.data();
		blueFire.visible = d != null && d.blueFire();
		if (blueFire.visible) {
			g.centeredText(font, Component.translatable("screen.avatarbending.settings.blue_fire_hint"), x + w / 2, y + 155, Ui.TEXT_DIM);
		}
		if (System.currentTimeMillis() < savedHintUntil) {
			g.centeredText(font, Component.translatable("screen.avatarbending.settings.saved"), x + w / 2, y + 168, Ui.TEXT_GOOD);
		}
	}

	private void setFromMouse(double mx) {
		BendingVolume.set((mx - sliderX - 4) / (double) (sliderW - 8));
		changed();
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (button == 0 && Ui.inside(mx, my, sliderX, sliderY, sliderW, 20)) {
			draggingSlider = true;
			setFromMouse(mx);
			return true;
		}
		return false;
	}

	@Override
	public boolean drag(double mx, double my, int button) {
		if (!draggingSlider) return false;
		setFromMouse(mx);
		return true;
	}

	@Override
	public boolean release(double mx, double my, int button) {
		if (!draggingSlider) return false;
		draggingSlider = false;
		ClientSounds.ui("ui.click"); // sample at the new volume
		return true;
	}
}
