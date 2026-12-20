package com.avatarbending.shots;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.bender.Stamina;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.npc.BenderNpc;
import com.avatarbending.npc.NpcVariant;
import com.avatarbending.npc.Npcs;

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
			new Shot("air.staff_slash", Element.AIR, CameraType.THIRD_PERSON_BACK, 5f, 6, 12),
			// decision 129: fire and beams in first person, water and earth with their soft sprites
			new Shot("fire.flame_stream", Element.FIRE, CameraType.FIRST_PERSON, 5f, 10, 24),
			new Shot("fire.inferno_blast", Element.FIRE, CameraType.FIRST_PERSON, 5f, 12, 30),
			new Shot("water.water_whip", Element.WATER, CameraType.THIRD_PERSON_BACK, 5f, 8, 16),
			// decision 131: the wave goes out when the charge is let go (after 40 ticks): from behind and from the front
			new Shot("water.crashing_wave", Element.WATER, CameraType.THIRD_PERSON_BACK, 10f, 46, 58),
			new Shot("water.crashing_wave", Element.WATER, CameraType.THIRD_PERSON_FRONT, 10f, 46, 60),
			new Shot("water.water_cannon", Element.WATER, CameraType.THIRD_PERSON_BACK, 5f, 14, 34),
			new Shot("water.water_cannon", Element.WATER, CameraType.FIRST_PERSON, 5f, 14, 34),
			new Shot("water.frost_barrage", Element.WATER, CameraType.THIRD_PERSON_BACK, 5f, 10, 22),
			new Shot("earth.boulder_throw", Element.EARTH, CameraType.THIRD_PERSON_BACK, 10f, 10, 24),
			new Shot("earth.earth_wave", Element.EARTH, CameraType.THIRD_PERSON_BACK, 10f, 12, 30),
			new Shot("earth.earth_wave", Element.EARTH, CameraType.THIRD_PERSON_FRONT, 15f, 14, 34),
			// decision 131: Earth Lift took Sky Crash's slot; Stone Wall and the rest redrawn with real blocks
			new Shot("earth.stone_wall", Element.EARTH, CameraType.THIRD_PERSON_BACK, 10f, 12, 34),
			new Shot("earth.earth_lift", Element.EARTH, CameraType.THIRD_PERSON_BACK, 18f, 30, 62),
			new Shot("earth.earth_lift", Element.EARTH, CameraType.FIRST_PERSON, 18f, 70, 88),
			new Shot("earth.dust_veil", Element.EARTH, CameraType.THIRD_PERSON_BACK, 10f, 10, 24),
			// decision 130: water and earth revamped (smooth water, faceted ice, rough rock)
			new Shot("water.tide_shield", Element.WATER, CameraType.THIRD_PERSON_FRONT, 5f, 10, 24),
			new Shot("water.icefall", Element.WATER, CameraType.THIRD_PERSON_BACK, 10f, 10, 30),
			new Shot("earth.stone_fists", Element.EARTH, CameraType.THIRD_PERSON_FRONT, 5f, 10, 20));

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
					// decision 130: water and earth by day (at night the first pictures were too dark to judge them, and the
					// full moon turned every water move into its full-moon variant); fire and air at dusk for their glow
					server.runCommand(e == Element.WATER || e == Element.EARTH ? "time set 6000" : "time set 13000");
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

			// decision 131: Earth Lift takes a whole tree (an oak grown seven blocks ahead for it), seen from behind
			server.runOnServer(srv -> {
				ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
				ElementService.assign(p, Element.EARTH);
				ElementService.max(p);
			});
			server.runCommand("time set 6000");
			server.runCommand("execute as @a at @s run place feature minecraft:oak ~ ~ ~7");
			context.waitTicks(5);
			context.setScreen(() -> null);
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				if (mc.player != null) {
					mc.player.setXRot(4f);
					mc.player.xRotO = 4f;
					mc.player.setYRot(0f);
					mc.player.yRotO = 0f;
				}
			});
			context.waitTicks(3);
			server.runCommand("execute as @a run bending debug animtest earth.earth_lift");
			context.waitTicks(30);
			shot(context, "a92-earth_lift-tree-30");
			context.waitTicks(30);
			shot(context, "a92-earth_lift-tree-60");
			context.waitTicks(28);
			shot(context, "a92-earth_lift-tree-88");
			server.runCommand("execute as @a run bending debug animtest stop");
			context.waitTicks(30);
			// the tree goes again (animtest changes nothing, so it still stands seven blocks ahead): it hid the beam clash
			// further on, which takes place fourteen blocks ahead (decision 138: run #463's shots)
			server.runCommand("execute as @a at @s run fill ~-4 ~ ~3 ~4 ~10 ~11 minecraft:air");

			// decision 131: the full moon's Water Whip in first person: its lash comes out of the tentacle, not the arm
			server.runOnServer(srv -> {
				ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
				ElementService.assign(p, Element.WATER);
				ElementService.max(p);
			});
			server.runCommand("time set 18000");
			server.runCommand("bending debug moon force");
			context.waitTicks(5);
			context.setScreen(() -> null);
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				if (mc.player != null) {
					mc.player.setXRot(4f);
					mc.player.xRotO = 4f;
					mc.player.setYRot(180f);
					mc.player.yRotO = 180f;
				}
			});
			context.waitTicks(3);
			server.runCommand("execute as @a run bending debug animtest water.water_whip");
			context.waitTicks(18);
			shot(context, "a93-water_whip-moon-18");
			context.waitTicks(3);
			shot(context, "a93-water_whip-moon-21");
			context.waitTicks(5);
			shot(context, "a93-water_whip-moon-26");
			context.waitTicks(4);
			shot(context, "a93-water_whip-moon-30");
			server.runCommand("execute as @a run bending debug animtest stop");
			server.runCommand("bending debug moon auto");
			context.waitTicks(30);

			// decision 133: fire shot over ice (the owner found it looked very wrong there)
			server.runOnServer(srv -> {
				ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
				ElementService.assign(p, Element.FIRE);
				ElementService.max(p);
			});
			server.runCommand("time set 6000");
			server.runCommand("execute as @a at @s run fill ~-8 ~-1 ~-30 ~8 ~-1 ~-2 minecraft:ice");
			server.runCommand("execute as @a at @s run fill ~-8 ~-1 ~2 ~8 ~-1 ~30 minecraft:ice");
			for (String id : List.of("fire.flame_stream", "fire.fireball")) {
				for (float yaw : new float[] {0f, 180f}) {
					context.setScreen(() -> null);
					context.runOnClient(mc -> {
						mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
						if (mc.player != null) {
							mc.player.setXRot(12f);
							mc.player.xRotO = 12f;
							mc.player.setYRot(yaw);
							mc.player.yRotO = yaw;
						}
					});
					context.waitTicks(3);
					server.runCommand("execute as @a run bending debug animtest " + id);
					context.waitTicks(14);
					shot(context, String.format("a94-ice-%s-%d", id.replace('.', '_'), (int) yaw));
					server.runCommand("execute as @a run bending debug animtest stop");
					context.waitTicks(25);
				}
			}

			// a beam clash (decision 128's rebuilt look) between two dummy firebenders sixteen blocks apart, seen from the side
			// (the third-person camera of a player in the clash would hide it behind the player)
			server.runCommand("gamemode creative @a");
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				if (mc.player != null) {
					mc.player.setXRot(3f);
					mc.player.xRotO = 3f;
					mc.player.setYRot(0f);
					mc.player.yRotO = 0f;
				}
			});
			server.runOnServer(srv -> {
				ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
				ServerLevel level = p.level();
				Vec3 mid = p.position().add(0, 0, 14);
				List<BenderNpc> two = new java.util.ArrayList<>();
				for (int side = -1; side <= 1; side += 2) {
					BenderNpc npc = Npcs.TYPES.get(NpcVariant.FIRE).create(level, EntitySpawnReason.COMMAND);
					if (npc == null) continue;
					float yaw = side < 0 ? -90f : 90f; // the left one faces +x, the right one -x
					npc.snapTo(mid.x + 8 * side, mid.y, mid.z, yaw, 0f);
					npc.setYHeadRot(yaw);
					npc.setYBodyRot(yaw);
					npc.setNoAi(true);
					level.addFreshEntity(npc);
					Stamina.refill(npc.bender());
					two.add(npc);
				}
				for (BenderNpc npc : two) AbilityRunner.forceStart(npc.bender(), Abilities.INFERNO_BLAST, false, false, false);
				AvatarBending.LOGGER.info("Shots: clash between {} dummies", two.size());
			});
			context.waitTicks(22);
			shot(context, "a90-beam_clash-22");
			context.waitTicks(20);
			shot(context, "a90-beam_clash-42");
			context.waitTicks(30);
			shot(context, "a90-beam_clash-72");
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(40);

			// Fire Jet: a dummy firebender hovering on it four blocks up, seen side-on (the player's own camera would put the
			// jets behind the hotbar)
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				if (mc.player != null) {
					// decision 134: looking up at the flyer (the Earth Lift test's tree hid it then; it is cleared away now)
					mc.player.setXRot(-40f);
					mc.player.xRotO = -40f;
					mc.player.setYRot(0f);
					mc.player.yRotO = 0f;
				}
			});
			server.runOnServer(srv -> {
				ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
				ServerLevel level = p.level();
				BenderNpc npc = Npcs.TYPES.get(NpcVariant.FIRE).create(level, EntitySpawnReason.COMMAND);
				if (npc == null) return;
				npc.snapTo(p.getX() + 6, p.getY() + 11, p.getZ() + 9, 90f, 0f);
				npc.setYHeadRot(90f);
				npc.setYBodyRot(90f);
				npc.setNoAi(true);
				level.addFreshEntity(npc);
				Stamina.refill(npc.bender());
				AbilityRunner.forceStart(npc.bender(), Abilities.FIRE_JET, false, false, false);
			});
			context.waitTicks(12);
			shot(context, "a91-fire_jet-hover-12");
			context.waitTicks(16);
			shot(context, "a91-fire_jet-hover-28");
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(20);

			// Fire Jet for real: the player flies on it (the log says how far they went), seen from behind
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				if (mc.player != null) {
					mc.player.setXRot(-6f);
					mc.player.xRotO = -6f;
					mc.player.setYRot(0f);
					mc.player.yRotO = 0f;
				}
			});
			server.runOnServer(srv -> {
				ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
				ElementService.assign(p, Element.FIRE);
				ElementService.max(p);
				ServerNetworking.setFighting(p, true);
				p.setYRot(0f);
				p.setXRot(-6f);
				AvatarBending.LOGGER.info("Shots: Fire Jet flight from {}", p.position());
				AbilityRunner.forceStart(new PlayerBender(p), Abilities.FIRE_JET, false, false, false);
			});
			context.waitTicks(4);
			context.setScreen(() -> null);
			context.waitTicks(26);
			shot(context, "a92-fire_jet_flight-30");
			// decision 134: the flying pose seen from the front (it lies along the flight)
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(4);
			shot(context, "a92-fire_jet_flight-front-34");
			server.runOnServer(srv -> AvatarBending.LOGGER.info("Shots: Fire Jet flight after 30 ticks at {} (server)",
					srv.getPlayerList().getPlayers().get(0).position()));
			context.runOnClient(mc -> AvatarBending.LOGGER.info("Shots: Fire Jet flight after 30 ticks at {} (client)",
					mc.player == null ? null : mc.player.position()));
		}
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(WIDTH, HEIGHT).disableCounterPrefix());
		AvatarBending.LOGGER.info("Shots: {}", name);
	}
}
