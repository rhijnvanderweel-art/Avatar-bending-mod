package com.avatarbending.shots;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Benders;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.spirit.Insanity;
import com.avatarbending.spirit.library.LibraryBlockEntity;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.spirit.SpiritWilds;
import com.avatarbending.world.structure.PartsStructure;

/**
 * Screenshots of round 20's spirit wilds in a real client (decision 128): the land, Wan Shi Tong, Koh, the five wild
 * spirits and a lost soul (each summoned in front of the camera), a stolen face, one of Koh's keys, his jumpscare,
 * the talk screen, Wan Shi Tong's library from outside and its great hall, Koh's lair inside, and the Fog of Lost Souls
 * with the madness at seventy (survival). Pictures are named {@code w<nn>-<what>}; where the player
 * stands, on the server and on the client, is printed into the log with them.
 */
public class SpiritWildsShots implements FabricClientGameTest {
	private static final int WIDTH = 854, HEIGHT = 480;
	/** Where the land shots stood: the library and the lair are placed from here (set and read on the server thread). */
	private static BlockPos start = BlockPos.ZERO;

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
			// into the spirit wilds, onto open land (found by its blocks, not trusted to a heightmap)
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel wilds = s.getLevel(SpiritWilds.LEVEL);
				BlockPos land = findLand(wilds);
				start = land;
				AvatarBending.LOGGER.info("Shots: land at {} ({} under it; heightmap {}, world surface {})", land.toShortString(),
						blockName(wilds, land.below()), wilds.getHeight(Heightmap.Types.MOTION_BLOCKING, land.getX(), land.getZ()),
						wilds.getHeight(Heightmap.Types.WORLD_SURFACE, land.getX(), land.getZ()));
				p.teleport(new TeleportTransition(wilds, Vec3.atBottomCenterOf(land).add(0, 0.1, 0), Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING));
			});
			context.waitTicks(60);
			world.getConnection().waitForChunksRender();
			where(context, server, "arrived");
			// the fog moves out with the view distance; at 8 or more the chunks never all finish in software, so they are not
			// waited for again: a few seconds let the near ones draw
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			context.setScreen(() -> null);
			context.waitTicks(100);
			where(context, server, "land shots");
			look(context, CameraType.FIRST_PERSON, 12f, 0f);
			context.waitTicks(20);
			shot(context, "w01-land");
			look(context, CameraType.FIRST_PERSON, 12f, 180f);
			context.waitTicks(10);
			shot(context, "w02-land-behind");
			look(context, CameraType.THIRD_PERSON_BACK, 25f, 90f);
			context.waitTicks(10);
			shot(context, "w02b-land-third");

			int n = 3;
			for (Subject s : SUBJECTS) {
				look(context, CameraType.FIRST_PERSON, s.pitch(), 0f);
				server.runCommand("kill @e[type=!player]");
				server.runCommand(String.format("execute as @a at @s run summon avatarbending:%s ~ ~ ~%.1f {NoAI:1b,Rotation:[180f,0f]}", s.id(), s.distance()));
				context.waitTicks(25);
				shot(context, String.format("w%02d-%s", n++, s.id()));
			}
			server.runCommand("kill @e[type=!player]");

			// a stolen face, seen from the front (the blindness that comes with it would hide it: cleared for the picture)
			server.runOnServer(s -> com.avatarbending.spirit.koh.FaceTheft.take(player(s)));
			context.waitTicks(10);
			server.runCommand("effect clear @a minecraft:blindness");
			look(context, CameraType.THIRD_PERSON_FRONT, 10f, 0f);
			context.waitTicks(4);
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

			// Wan Shi Tong's library, placed ninety blocks ahead and seen from outside it, above and to one side
			server.runOnServer(s -> PartsStructure.ignoreSiteChecks = true);
			server.runCommand("execute as @a at @s positioned ~ ~ ~90 run place structure avatarbending:wan_shi_tongs_library");
			server.runOnServer(s -> PartsStructure.ignoreSiteChecks = false);
			// a spectator does not fall while the view is waited for
			server.runCommand("gamemode spectator @a");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.teleportTo(p.getX() + 55, p.getY() + 45, p.getZ() + 45);
			});
			context.waitTicks(200);
			where(context, server, "library");
			look(context, CameraType.FIRST_PERSON, 28f, 50f);
			context.waitTicks(20);
			shot(context, String.format("w%02d-library", n++));

			// inside it: the great hall, from the doorway's side, looking at where the guardian stands
			float[] hall = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.level();
				BlockPos g = find(level, start.offset(0, 0, 90), ModBlocks.LIBRARY_GUARDIAN, 80, 70);
				AvatarBending.LOGGER.info("Shots: library guardian's place at {}", g);
				if (g == null) return null;
				BlockPos door = level.getBlockEntity(g) instanceof LibraryBlockEntity be && be.located() && !be.doorCells().isEmpty()
						? be.doorCells().getFirst() : null;
				Vec3 at = Vec3.atBottomCenterOf(g);
				Vec3 way = door == null ? new Vec3(0, 0, 1) : Vec3.atBottomCenterOf(door).subtract(at).multiply(1, 0, 1).normalize();
				Vec3 cam = at.add(way.scale(14)).add(0, 4, 0);
				p.teleportTo(cam.x, cam.y, cam.z);
				return new float[] {(float) Math.toDegrees(Math.atan2(-(at.x - cam.x), at.z - cam.z)), 12f};
			});
			if (hall != null) {
				context.waitTicks(60);
				look(context, CameraType.FIRST_PERSON, hall[1], hall[0]);
				context.waitTicks(10);
				shot(context, String.format("w%02d-library-hall", n++));
			}

			// Koh's lair, placed two hundred blocks off, seen from inside its cavern (with night vision: it is dark)
			server.runOnServer(s -> PartsStructure.ignoreSiteChecks = true);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.teleportTo(start.getX() + 200.5, start.getY() + 20, start.getZ() + 0.5);
			});
			context.waitTicks(40);
			server.runCommand("execute as @a at @s positioned ~ ~-20 ~ run place structure avatarbending:kohs_lair");
			server.runOnServer(s -> PartsStructure.ignoreSiteChecks = false);
			server.runCommand("effect give @a minecraft:night_vision 600 0 true");
			float[] lair = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.level();
				BlockPos c = find(level, start.offset(200, -40, 0), ModBlocks.KOH_LAIR_CENTER, 80, 70);
				AvatarBending.LOGGER.info("Shots: Koh's lair heart at {}", c);
				if (c == null) return null;
				for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}}) {
					for (int dist = 18; dist >= 8; dist -= 2) {
						BlockPos q = c.offset(d[0] * dist, 5, d[1] * dist);
						if (!level.getBlockState(q).isAir() || !level.getBlockState(q.above()).isAir()) continue;
						p.teleportTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5);
						Vec3 at = Vec3.atBottomCenterOf(c);
						return new float[] {(float) Math.toDegrees(Math.atan2(-(at.x - q.getX()), at.z - q.getZ())), -8f};
					}
				}
				p.teleportTo(c.getX() + 0.5, c.getY() + 6, c.getZ() + 12.5);
				return new float[] {180f, 0f};
			});
			if (lair != null) {
				context.waitTicks(80);
				look(context, CameraType.FIRST_PERSON, lair[1], lair[0]);
				context.waitTicks(10);
				shot(context, String.format("w%02d-koh-lair", n++));
			}
			server.runCommand("effect clear @a");

			// the Fog of Lost Souls, on its ground, in survival with the madness at seventy: the meter, the shaking view
			boolean fog = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.level();
				for (int r = 0; r <= 48; r++) {
					for (int i = -r; i <= r; i++) {
						for (int[] d : new int[][] {{i, -r}, {i, r}, {-r, i}, {r, i}}) {
							int x = start.getX() + d[0] * 64, z = start.getZ() + d[1] * 64;
							if (!level.getBiome(new BlockPos(x, -330, z)).is(Insanity.FOG)) continue;
							level.getChunk(x >> 4, z >> 4);
							int y = level.getMaxY();
							while (y > level.getMinY() && level.getBlockState(new BlockPos(x, y, z)).isAir()) y--;
							if (!Insanity.inFog(level, new BlockPos(x, y + 1, z))) continue;
							p.teleportTo(x + 0.5, y + 1.1, z + 0.5);
							AvatarBending.LOGGER.info("Shots: the Fog of Lost Souls at {} {} {}", x, y + 1, z);
							return true;
						}
					}
				}
				return false;
			});
			if (fog) {
				server.runCommand("gamemode survival @a");
				server.runCommand("effect give @a minecraft:resistance 600 4 true");
				server.runOnServer(s -> Benders.data(player(s)).setStat(Insanity.STAT, 700));
				context.waitTicks(100);
				where(context, server, "fog");
				look(context, CameraType.FIRST_PERSON, 4f, 0f);
				context.waitTicks(10);
				shot(context, String.format("w%02d-fog", n++));
				look(context, CameraType.THIRD_PERSON_BACK, 12f, 120f);
				context.waitTicks(10);
				shot(context, String.format("w%02d-fog-third", n));
			}
		}
	}

	/** The first block of {@code block} in a box round {@code around} ({@code r} out, 40 down, {@code up} up), or null. */
	private static BlockPos find(ServerLevel level, BlockPos around, net.minecraft.world.level.block.Block block, int r, int up) {
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		for (int y = Math.max(level.getMinY(), around.getY() - 40); y <= Math.min(level.getMaxY(), around.getY() + up); y++) {
			for (int x = around.getX() - r; x <= around.getX() + r; x++) {
				for (int z = around.getZ() - r; z <= around.getZ() + r; z++) {
					if (level.getBlockState(m.set(x, y, z)).is(block)) return m.immutable();
				}
			}
		}
		return null;
	}

	/**
	 * Open land near the middle of the spirit wilds: the first spot (searching outwards) whose top block is turf, loam or
	 * grass with air over it, found by scanning down the column (the heightmap is not trusted for it).
	 */
	private static BlockPos findLand(ServerLevel wilds) {
		for (int r = 0; r <= 12; r++) {
			for (int i = -r; i <= r; i++) {
				for (int[] d : new int[][] {{i, -r}, {i, r}, {-r, i}, {r, i}}) {
					int x = 8 + d[0] * 24, z = 8 + d[1] * 24;
					wilds.getChunk(x >> 4, z >> 4);
					int y = wilds.getMaxY();
					while (y > wilds.getMinY() && wilds.getBlockState(new BlockPos(x, y, z)).isAir()) y--;
					BlockPos top = new BlockPos(x, y, z);
					String name = blockName(wilds, top);
					if ((name.contains("turf") || name.contains("loam") || name.contains("grass")) && y < wilds.getMaxY() - 24) return top.above();
				}
			}
		}
		return new BlockPos(8, wilds.getHeight(Heightmap.Types.MOTION_BLOCKING, 8, 8), 8);
	}

	private static String blockName(ServerLevel level, BlockPos pos) {
		return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
	}

	/** Where the player is, on the server and on the client, and what is under them on each: printed into the log. */
	private static void where(ClientGameTestContext context, TestServerContext server, String when) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			BlockPos at = p.blockPosition();
			ServerLevel level = p.level();
			AvatarBending.LOGGER.info("Shots: {}: server player in {} at {}, on ground {}, under them {} then {}", when, level.dimension(),
					p.position(), p.onGround(), blockName(level, at.below()), blockName(level, at.below(2)));
		});
		context.runOnClient(mc -> {
			if (mc.player == null || mc.level == null) {
				AvatarBending.LOGGER.info("Shots: {}: no client player", when);
				return;
			}
			BlockPos at = mc.player.blockPosition();
			AvatarBending.LOGGER.info("Shots: {}: client player in {} at {}, on ground {}, under them {}", when,
					mc.level.dimension(), mc.player.position(), mc.player.onGround(),
					BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(at.below()).getBlock()));
		});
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
