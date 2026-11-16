package com.avatarbending.shots;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.combat.ClashSimulator;

/**
 * Screenshots of the element abilities in a real client (decision 128): each one is looped with
 * {@code /bending animtest} (harmless) and photographed at two moments, from behind or from the front. Used to see how
 * fire and air look before and after their rework. Pictures are named {@code a<nn>-<ability>-<tick>}.
 */
public class AbilityShots implements FabricClientGameTest {
	private static final int WIDTH = 854, HEIGHT = 480;

	/** An ability to show: its id, from where, and the two moments (ticks after the start). */
	private record Shot(String id, Element element, CameraType view, float pitch, int first, int second) {
	}

	private static final List<Shot> SHOTS = List.of(
			new Shot("fire.fireball", Element.FIRE, CameraType.THIRD_PERSON_BACK, 5f, 6, 14),
			new Shot("fire.flame_stream", Element.FIRE, CameraType.THIRD_PERSON_BACK, 5f, 10, 24),
			new Shot("fire.fire_jet", Element.FIRE, CameraType.THIRD_PERSON_BACK, 10f, 8, 20),
			new Shot("fire.flame_guard", Element.FIRE, CameraType.THIRD_PERSON_FRONT, 5f, 4, 10),
			new Shot("fire.fire_slam", Element.FIRE, CameraType.THIRD_PERSON_BACK, 10f, 12, 24),
			new Shot("fire.fire_daggers", Element.FIRE, CameraType.THIRD_PERSON_FRONT, 5f, 20, 30),
			new Shot("fire.inferno_blast", Element.FIRE, CameraType.THIRD_PERSON_BACK, 5f, 12, 30),
			new Shot("air.gust", Element.AIR, CameraType.THIRD_PERSON_BACK, 5f, 5, 12),
			new Shot("air.vortex_beam", Element.AIR, CameraType.THIRD_PERSON_BACK, 5f, 10, 24),
			new Shot("air.air_scooter", Element.AIR, CameraType.THIRD_PERSON_FRONT, 5f, 10, 24),
			new Shot("air.gale_slash", Element.AIR, CameraType.THIRD_PERSON_BACK, 5f, 24, 34),
			new Shot("air.twister", Element.AIR, CameraType.THIRD_PERSON_BACK, 5f, 12, 30),
			new Shot("air.wind_sphere", Element.AIR, CameraType.THIRD_PERSON_FRONT, 5f, 10, 24),
			new Shot("air.sky_tempest", Element.AIR, CameraType.THIRD_PERSON_BACK, 20f, 16, 40),
			new Shot("air.staff_slash", Element.AIR, CameraType.THIRD_PERSON_BACK, 5f, 6, 12));

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(5));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			TestServerContext server = world.getServer();
			server.runCommand("time set 13000");
			server.runCommand("weather clear");
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			Element current = null;
			int n = 0;
			for (Shot s : SHOTS) {
				n++;
				if (s.element() != current) {
					current = s.element();
					Element e = current;
					server.runOnServer(srv -> {
						ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
						ElementService.assign(p, e);
						ElementService.max(p);
					});
					context.waitTicks(5);
					context.setScreen(() -> null);
				}
				context.runOnClient(mc -> {
					mc.options.setCameraType(s.view());
					if (mc.player != null) {
						mc.player.setXRot(s.pitch());
						mc.player.xRotO = s.pitch();
						mc.player.setYRot(0f);
						mc.player.yRotO = 0f;
					}
				});
				context.waitTicks(3);
				server.runCommand("execute as @a run bending debug animtest " + s.id());
				context.waitTicks(s.first());
				shot(context, String.format("a%02d-%s-%d", n, s.id().replace('.', '_'), s.first()));
				context.waitTicks(s.second() - s.first());
				shot(context, String.format("a%02d-%s-%d", n, s.id().replace('.', '_'), s.second()));
				server.runCommand("execute as @a run bending debug animtest stop");
				context.waitTicks(30);
			}

			// a beam clash (decision 128's rebuilt look): Inferno Blast against a dummy firebender sixteen blocks ahead (in
			// creative, so a lost clash shows no death screen)
			server.runCommand("gamemode creative @a");
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				if (mc.player != null) {
					mc.player.setXRot(4f);
					mc.player.xRotO = 4f;
					mc.player.setYRot(0f);
					mc.player.yRotO = 0f;
				}
			});
			context.waitTicks(5);
			server.runOnServer(srv -> {
				ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
				ElementService.assign(p, Element.FIRE);
				ElementService.max(p);
				p.setYRot(0f);
				p.setXRot(4f);
				String why = ClashSimulator.start(p, Element.FIRE, false, false);
				AvatarBending.LOGGER.info("Shots: clash started ({})", why == null ? "ok" : why);
			});
			context.waitTicks(5);
			context.setScreen(() -> null);
			context.waitTicks(35);
			shot(context, "a90-beam_clash-40");
			context.waitTicks(30);
			shot(context, "a90-beam_clash-70");
			context.waitTicks(60);
			shot(context, "a90-beam_clash-130");
		}
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(WIDTH, HEIGHT).disableCounterPrefix());
		AvatarBending.LOGGER.info("Shots: {}", name);
	}
}
