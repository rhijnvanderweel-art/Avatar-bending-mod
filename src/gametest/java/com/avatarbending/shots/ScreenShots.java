package com.avatarbending.shots;

import java.lang.reflect.Field;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.ChatVisiblity;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.bender.Stamina;
import com.avatarbending.client.screen.ElementSelectScreen;
import com.avatarbending.client.screen.SkillTreeScreen;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.world.TimeConditions;

/**
 * The mod's own screens as a player sees them (decision 139): the element selection in windows of several shapes, with the
 * mouse on a card and with one picked, and for every element the skill tree, the hotbar tab and the symbols in fighting
 * mode. Pictures are named {@code screen-<what>}; the shots job prints them at their full size.
 */
public class ScreenShots implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		// the design's own window, the one a game starts with, a square one and a very wide one
		select(context, "design", 1344, 810, 3, Element.FIRE, false);
		select(context, "picked", 1344, 810, 3, Element.WATER, true);
		select(context, "start", 854, 480, 2, Element.AIR, false);
		select(context, "square", 1024, 768, 2, Element.EARTH, true);
		select(context, "wide", 1720, 720, 2, Element.AVATAR, true);
		context.runOnClient(mc -> mc.options.renderDistance().set(3));
		size(context, 960, 540, 2);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.runOnClient(mc -> {
				mc.options.chatVisibility().set(ChatVisiblity.HIDDEN);
				mc.options.setCameraType(CameraType.FIRST_PERSON);
			});
			TestServerContext server = world.getServer();
			for (Element e : Element.values()) bender(context, server, e, e.id());
			server.runOnServer(srv -> TimeConditions.setMoon(TimeConditions.Override.FORCE));
			bender(context, server, Element.WATER, "water-moon");
			server.runOnServer(srv -> TimeConditions.setMoon(TimeConditions.Override.AUTO));
		}
	}

	private static void size(ClientGameTestContext context, int w, int h, int scale) {
		// the size first: a small window does not take a large scale; and once more, so the new scale is reckoned with
		context.getInput().resizeWindow(w - 2, h - 2);
		context.waitTick();
		context.runOnClient(mc -> mc.options.guiScale().set(scale));
		context.waitTick();
		context.getInput().resizeWindow(w, h);
		context.waitTicks(2);
	}

	private static void select(ClientGameTestContext context, String name, int w, int h, int scale, Element on, boolean pick) {
		size(context, w, h, scale);
		context.getInput().setCursorPos(2, 2);
		context.setScreen(ElementSelectScreen::new);
		context.waitTicks(30);
		// the design's units, as the screen reckons them
		float f = Math.min(w / 448f, h / 270f), left = (w - 448f * f) / 2f, top = (h - 270f * f) / 2f;
		context.getInput().setCursorPos(left + f * (15 + 85 * on.ordinal() + 39), top + f * 150);
		context.waitTicks(16);
		if (pick) {
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(4);
			context.getInput().setCursorPos(w / 2.0, top + f * 233);
			context.waitTicks(30);
		}
		picture(context, "select-" + name);
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	private static void bender(ClientGameTestContext context, TestServerContext server, Element e, String name) {
		server.runOnServer(srv -> {
			ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
			ElementService.assign(p, e);
			ElementService.max(p);
			ServerNetworking.setFighting(p, true);
			Stamina.refill(new PlayerBender(p));
		});
		context.waitTicks(12);
		context.setScreen(() -> null);
		context.runOnClient(mc -> mc.gui.toastManager().clear());
		context.waitTicks(3);
		picture(context, "hud-" + name);
		context.getInput().setCursorPos(2, 2);
		for (int tab = 0; tab < 2; tab++) {
			int open = tab;
			context.runOnClient(mc -> tab(open));
			context.setScreen(SkillTreeScreen::new);
			context.waitTicks(6);
			context.runOnClient(mc -> mc.gui.toastManager().clear());
			picture(context, (tab == 0 ? "tree-" : "hotbar-") + name);
		}
		context.runOnClient(mc -> tab(0));
		context.setScreen(() -> null);
		context.waitTicks(2);
	}

	/** The tab the skill tree opens on is the one it was closed with. */
	private static void tab(int tab) {
		try {
			Field last = SkillTreeScreen.class.getDeclaredField("lastTab");
			last.setAccessible(true);
			last.setInt(null, tab);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of("screen-" + name).disableCounterPrefix());
		AvatarBending.LOGGER.info("Shots: screen {}", name.toLowerCase(Locale.ROOT));
	}
}
