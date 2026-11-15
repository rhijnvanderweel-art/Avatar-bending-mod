package com.avatarbending.shots;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.CameraType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import com.avatarbending.AvatarBending;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.spirit.SpiritWilds;
import com.avatarbending.world.structure.PartsStructure;

/**
 * Screenshots of round 20's spirit wilds in a real client (decision 128): the land, Wan Shi Tong, Koh, the five wild
 * spirits and a lost soul (each summoned in front of the camera), a stolen face, one of Koh's keys, his jumpscare,
 * the talk screen, and Wan Shi Tong's library from above. Pictures are named {@code w<nn>-<what>}.
 */
public class SpiritWildsShots implements FabricClientGameTest {
	private static final int WIDTH = 854, HEIGHT = 480;

	/** Who to summon and photograph: the entity id, how far in front, the camera's pitch. */
	private record Subject(String id, double distance, float pitch) {
	}

	private static final List<Subject> SUBJECTS = List.of(
			new Subject("wan_shi_tong", 9, -12f),
			new Subject("koh", 16, -6f),
			new Subject("lantern_wisp", 5, 0f),
			new Subject("hollow_stag", 6, 0f),
			new Subject("ink_serpent", 6, 0f),
			new Subject("mask_watcher", 5, 0f),
			new Subject("stone_crab", 5, 10f),
			new Subject("lost_soul", 4, 5f));

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(5));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			TestServerContext server = world.getServer();
			server.runCommand("time set 6000");
			server.runCommand("weather clear");
			server.runCommand("gamerule doMobSpawning false");
			server.runCommand("gamemode creative @a");
			// into the spirit wilds, onto its ground
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				var wilds = s.getLevel(SpiritWilds.LEVEL);
				wilds.getChunk(0, 0);
				int y = wilds.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 8, 8);
				p.teleport(new net.minecraft.world.level.portal.TeleportTransition(wilds, new net.minecraft.world.phys.Vec3(8.5, y + 0.1, 8.5),
						net.minecraft.world.phys.Vec3.ZERO, 0f, 0f, net.minecraft.world.level.portal.TeleportTransition.DO_NOTHING));
			});
			context.waitTicks(60);
			world.getConnection().waitForChunksRender();
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			context.setScreen(() -> null);
			look(context, CameraType.FIRST_PERSON, 0f, 0f);
			context.waitTicks(20);
			shot(context, "w01-land");
			look(context, CameraType.FIRST_PERSON, 0f, 180f);
			context.waitTicks(10);
			shot(context, "w02-land-behind");

			int n = 3;
			for (Subject s : SUBJECTS) {
				look(context, CameraType.FIRST_PERSON, s.pitch(), 0f);
				server.runCommand("kill @e[type=!player]");
				server.runCommand(String.format("execute as @a at @s run summon avatarbending:%s ~ ~ ~%.1f {NoAI:1b,Rotation:[180f,0f]}", s.id(), s.distance()));
				context.waitTicks(25);
				shot(context, String.format("w%02d-%s", n++, s.id()));
			}
			server.runCommand("kill @e[type=!player]");

			// a stolen face, seen from the front
			server.runOnServer(s -> com.avatarbending.spirit.koh.FaceTheft.take(player(s)));
			context.waitTicks(10);
			look(context, CameraType.THIRD_PERSON_FRONT, 0f, 0f);
			context.waitTicks(10);
			shot(context, String.format("w%02d-faceless", n++));
			server.runOnServer(s -> com.avatarbending.spirit.koh.FaceTheft.restore(player(s)));
			look(context, CameraType.FIRST_PERSON, 0f, 0f);

			// one of Koh's keys, then his jumpscare
			server.runOnServer(s -> ServerNet.send(player(s), new Payloads.KohCue("prompt", 1, 3, 60)));
			context.waitTicks(20);
			shot(context, String.format("w%02d-koh-key", n++));
			server.runOnServer(s -> ServerNet.send(player(s), new Payloads.KohCue("jumpscare", 0, 0, 40)));
			context.waitTicks(8);
			shot(context, String.format("w%02d-koh-jumpscare", n++));
			context.waitTicks(40);

			// the talk screen
			server.runOnServer(s -> ServerNet.send(player(s), new Payloads.OpenScreen("talk",
					List.of("wan_shi_tong", "", "hall_1", "hall_2", "|", "goodbye"))));
			context.waitTicks(80);
			shot(context, String.format("w%02d-talk", n++));
			context.setScreen(() -> null);

			// Wan Shi Tong's library, placed here and seen from above
			server.runOnServer(s -> PartsStructure.ignoreSiteChecks = true);
			server.runCommand("execute as @a at @s positioned ~ ~ ~120 run place structure avatarbending:wan_shi_tongs_library");
			server.runOnServer(s -> PartsStructure.ignoreSiteChecks = false);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.teleportTo(p.getX() + 70, p.getY() + 70, p.getZ() + 60);
			});
			context.waitTicks(40);
			world.getConnection().waitForChunksRender();
			look(context, CameraType.FIRST_PERSON, 30f, 120f);
			context.waitTicks(20);
			shot(context, String.format("w%02d-library", n));
		}
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static void look(ClientGameTestContext context, CameraType type, float pitch, float yaw) {
		context.runOnClient(mc -> {
			mc.options.setCameraType(type);
			if (mc.player != null) {
				mc.player.setXRot(pitch);
				mc.player.xRotO = pitch;
				mc.player.setYRot(yaw);
				mc.player.yRotO = yaw;
			}
		});
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(WIDTH, HEIGHT).disableCounterPrefix());
		AvatarBending.LOGGER.info("Shots: {}", name);
	}
}
