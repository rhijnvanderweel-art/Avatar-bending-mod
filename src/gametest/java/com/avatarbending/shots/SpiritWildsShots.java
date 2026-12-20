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
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Benders;
import com.avatarbending.debug.StructurePlacer;
import com.avatarbending.spirit.Insanity;
import com.avatarbending.spirit.library.LibraryBlockEntity;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.spirit.SpiritWilds;
import com.avatarbending.spirit.wilds.WildsBlocks;
import com.avatarbending.spirit.wilds.WildsEntities;
import com.avatarbending.spirit.koh.KohCue;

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
	/** Where the library was placed (the server thread writes and reads it). */
	private static BoundingBox libraryBox;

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
			new Subject("lost_soul", 4, 5f),
			// decision 129
			new Subject("bog_lurker", 5, -4f),
			new Subject("root_warden", 7, -8f),
			new Subject("petal_swarm", 4, 0f));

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

			// decision 129: the new lands (and the Fog of Lost Souls), each found by its biome and seen on arrival
			int t = 0;
			for (String land : List.of("spirit_plains", "spirit_dunes", "lantern_marsh", "elder_grove", "petal_drifts", "fog_of_lost_souls",
					// decision 130: the five new lands
					"still_mirror", "drifting_isles", "prism_garden", "glowcap_hollows", "ink_wash_vale")) {
				boolean found = server.computeOnServer(s -> {
					ServerLevel wilds = s.getLevel(SpiritWilds.LEVEL);
					BlockPos b = findLand(wilds, land, start);
					if (b == null) {
						AvatarBending.LOGGER.info("Shots: no {} within 6400 blocks", land);
						return false;
					}
					wilds.getChunk(b.getX() >> 4, b.getZ() >> 4);
					int y = wilds.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ());
					AvatarBending.LOGGER.info("Shots: {} at {} (ground {})", land, b.toShortString(), y);
					player(s).teleport(new TeleportTransition(wilds, new Vec3(b.getX() + 0.5, y + 1.5, b.getZ() + 0.5), Vec3.ZERO, 0f, 0f,
							TeleportTransition.DO_NOTHING));
					return true;
				});
				if (!found) continue;
				context.waitTicks(120);
				look(context, CameraType.THIRD_PERSON_BACK, 18f, 0f);
				context.waitTicks(10);
				shot(context, String.format("b%02d-%s", t++, land));
				look(context, CameraType.FIRST_PERSON, 6f, 120f);
				context.waitTicks(10);
				shot(context, String.format("b%02d-%s-look", t++, land));
				// decision 131: the land from thirty blocks up, so its new growths show
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					p.teleport(new TeleportTransition(p.level(), p.position().add(0, 30, 0), Vec3.ZERO, 0f, 40f, TeleportTransition.DO_NOTHING));
				});
				context.waitTicks(40);
				look(context, CameraType.FIRST_PERSON, 40f, 60f);
				context.waitTicks(10);
				shot(context, String.format("b%02d-%s-above", t++, land));
				look(context, CameraType.FIRST_PERSON, 40f, 240f);
				context.waitTicks(10);
				shot(context, String.format("b%02d-%s-above2", t++, land));
				if (land.equals("drifting_isles")) {
					// decision 130: the floating islands seen from the lake under them
					server.runOnServer(s -> {
						ServerPlayer p = player(s);
						p.getAbilities().flying = true;
						p.onUpdateAbilities();
						p.teleport(new TeleportTransition(p.level(), new Vec3(p.getX(), -338, p.getZ()), Vec3.ZERO, 0f, -35f, TeleportTransition.DO_NOTHING));
					});
					context.waitTicks(20);
					look(context, CameraType.FIRST_PERSON, -35f, 0f);
					context.waitTicks(10);
					shot(context, String.format("b%02d-%s-up", t++, land));
				}
				// decision 129: the wild spirits that came in those seconds (the owner met none in round 20)
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					var spirits = p.level().getEntitiesOfClass(com.avatarbending.npc.Spirit.class, p.getBoundingBox().inflate(48.0));
					AvatarBending.LOGGER.info("Shots: {} wild spirits within 48 blocks in {}: {}", spirits.size(), land,
							spirits.stream().map(e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath()).toList());
				});
			}
			server.runOnServer(s -> player(s).teleport(new TeleportTransition(s.getLevel(SpiritWilds.LEVEL), Vec3.atBottomCenterOf(start).add(0, 0.1, 0),
					Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING)));
			context.waitTicks(60);

			int n = 3;
			for (Subject s : SUBJECTS) {
				look(context, CameraType.FIRST_PERSON, s.pitch(), 0f);
				server.runCommand("kill @e[type=!player]");
				server.runCommand(String.format("execute as @a at @s run summon avatarbending:%s ~ ~ ~%.1f {NoAI:1b,Rotation:[180f,0f]}", s.id(), s.distance()));
				context.waitTicks(25);
				shot(context, String.format("w%02d-%s", n++, s.id()));
			}
			server.runCommand("kill @e[type=!player]");

			// decision 131: Koh crawling, his body bending along his path in one piece (the owner saw two halves walk in
			// round 22), sent back and forth across the view along a weaving line
			look(context, CameraType.FIRST_PERSON, 6f, 0f);
			int kohId = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				var koh = WildsEntities.KOH.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				if (koh == null) return -1;
				koh.snapTo(p.getX() - 14, p.getY(), p.getZ() + 22, -90f, 0f);
				p.level().addFreshEntity(koh);
				return koh.getId();
			});
			if (kohId >= 0) {
				for (int leg = 0; leg < 4; leg++) {
					final double gx = -14 + (leg + 1) * 7, gz = 22 + (leg % 2 == 0 ? 6 : -6);
					server.runOnServer(s -> {
						ServerPlayer p = player(s);
						if (p.level().getEntity(kohId) instanceof com.avatarbending.spirit.koh.Koh koh) {
							koh.debugCrawlTo(new Vec3(p.getX() + gx, p.getY(), p.getZ() + gz));
						}
					});
					context.waitTicks(14);
					if (leg == 1 || leg == 3) shot(context, String.format("w%02d-koh-crawl-%d", n++, leg));
				}
				look(context, CameraType.FIRST_PERSON, 20f, 0f);
				context.waitTicks(2);
				shot(context, String.format("w%02d-koh-crawl-above", n++));
				server.runCommand("kill @e[type=!player]");
			}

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
			server.runOnServer(s -> ServerNet.send(player(s), new KohCue("prompt", 1, 3, 60)));
			context.waitTicks(20);
			shot(context, String.format("w%02d-koh-key", n++));
			server.runOnServer(s -> ServerNet.send(player(s), new KohCue("jumpscare", 0, 0, 40)));
			context.waitTicks(8);
			shot(context, String.format("w%02d-koh-jumpscare", n++));
			context.waitTicks(40);

			// the talk screen
			server.runOnServer(s -> ServerNet.send(player(s), new Payloads.OpenScreen("talk",
					List.of("wan_shi_tong", "", "hall_1", "hall_2", "|", "goodbye"))));
			context.waitTicks(80);
			shot(context, String.format("w%02d-talk", n++));
			context.setScreen(() -> null);

			// Wan Shi Tong's library, placed a hundred and twenty blocks ahead (every chunk it covers generated first: /place
			// structure refuses one this big), seen from outside, above and to one side, then its great hall
			server.runCommand("gamemode spectator @a");
			float[] library = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.level();
				BoundingBox box = StructurePlacer.place(s, level, "wan_shi_tongs_library", start.getX(), start.getZ() + 120);
				AvatarBending.LOGGER.info("Shots: library placed in {}", box);
				if (box == null) return null;
				libraryBox = box;
				Vec3 c = new Vec3((box.minX() + box.maxX() + 1) * 0.5, (box.minY() + box.maxY() + 1) * 0.5, (box.minZ() + box.maxZ() + 1) * 0.5);
				double reach = Math.max(box.maxX() - box.minX() + 1, box.maxZ() - box.minZ() + 1);
				Vec3 cam = c.add(reach * 0.75, (box.maxY() - box.minY() + 1) * 0.5 + 18, -reach * 0.75);
				p.teleportTo(cam.x, cam.y, cam.z);
				return aim(cam, c);
			});
			if (library != null) {
				context.waitTicks(160);
				where(context, server, "library");
				look(context, CameraType.FIRST_PERSON, library[1], library[0]);
				context.waitTicks(20);
				shot(context, String.format("w%02d-library", n++));
				float[] hall = server.computeOnServer(s -> {
					ServerPlayer p = player(s);
					ServerLevel level = p.level();
					BlockPos g = find(level, libraryBox, WildsBlocks.LIBRARY_GUARDIAN);
					AvatarBending.LOGGER.info("Shots: library guardian's place at {}", g);
					if (g == null) return null;
					BlockPos door = level.getBlockEntity(g) instanceof LibraryBlockEntity be && be.located() && !be.doorCells().isEmpty()
							? be.doorCells().getFirst() : null;
					Vec3 at = Vec3.atBottomCenterOf(g);
					Vec3 way = door == null ? new Vec3(0, 0, 1) : Vec3.atBottomCenterOf(door).subtract(at).multiply(1, 0, 1).normalize();
					Vec3 cam = at.add(way.scale(14)).add(0, 4, 0);
					p.teleportTo(cam.x, cam.y, cam.z);
					return aim(cam.add(0, 1.62, 0), at.add(0, 2.5, 0));
				});
				if (hall != null) {
					context.waitTicks(60);
					look(context, CameraType.FIRST_PERSON, hall[1], hall[0]);
					context.waitTicks(10);
					shot(context, String.format("w%02d-library-hall", n++));
				}
			}

			// Koh's lair, placed four hundred blocks off, seen from inside its cavern (with night vision: it is dark)
			server.runCommand("effect give @a minecraft:night_vision 600 0 true");
			float[] lair = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				ServerLevel level = p.level();
				BoundingBox box = StructurePlacer.place(s, level, "kohs_lair", start.getX() + 400, start.getZ());
				AvatarBending.LOGGER.info("Shots: Koh's lair placed in {}", box);
				if (box == null) return null;
				BlockPos c = find(level, box, WildsBlocks.KOH_LAIR_CENTER);
				AvatarBending.LOGGER.info("Shots: Koh's lair heart at {}", c);
				if (c == null) return null;
				Vec3 at = Vec3.atBottomCenterOf(c).add(0, 6, 0);
				for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}}) {
					for (int dist = 18; dist >= 8; dist -= 2) {
						BlockPos q = c.offset(d[0] * dist, 4, d[1] * dist);
						if (!level.getBlockState(q).isAir() || !level.getBlockState(q.above()).isAir()) continue;
						p.teleportTo(q.getX() + 0.5, q.getY(), q.getZ() + 0.5);
						return aim(Vec3.atBottomCenterOf(q).add(0, 1.62, 0), at);
					}
				}
				p.teleportTo(c.getX() + 0.5, c.getY() + 6, c.getZ() + 12.5);
				return new float[] {180f, 0f};
			});
			if (lair != null) {
				context.waitTicks(100);
				look(context, CameraType.FIRST_PERSON, lair[1], lair[0]);
				context.waitTicks(10);
				shot(context, String.format("w%02d-koh-lair", n++));
				// decision 129: the lair closes in black round anyone who is not a spectator (night vision still on, so the
				// software renderer shows something); out again before Koh's rules begin
				server.runCommand("gamemode creative @a");
				context.waitTicks(60);
				shot(context, String.format("w%02d-koh-lair-dark", n++));
				server.runCommand("gamemode spectator @a");
				context.waitTicks(20);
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
				shot(context, String.format("w%02d-fog-third", n++));
				// decision 129: the lost souls the fog brings (the owner found none in round 20): how many, and the nearest
				float[] toward = server.computeOnServer(s -> {
					ServerPlayer p = player(s);
					var souls = p.level().getEntitiesOfClass(com.avatarbending.npc.LostSoul.class, p.getBoundingBox().inflate(48.0));
					AvatarBending.LOGGER.info("Shots: {} lost souls within 48 blocks of the player in the fog", souls.size());
					com.avatarbending.npc.LostSoul nearest = null;
					for (var soul : souls) {
						if (nearest == null || soul.distanceToSqr(p) < nearest.distanceToSqr(p)) nearest = soul;
					}
					if (nearest == null) return null;
					double dx = nearest.getX() - p.getX(), dz = nearest.getZ() - p.getZ();
					return new float[] {(float) Math.toDegrees(Math.atan2(-dx, dz)), nearest.distanceTo(p)};
				});
				if (toward != null) {
					AvatarBending.LOGGER.info("Shots: the nearest lost soul is {} blocks off", toward[1]);
					look(context, CameraType.FIRST_PERSON, 6f, toward[0]);
					context.waitTicks(10);
					shot(context, String.format("w%02d-fog-soul", n));
				}
			}
		}
	}

	/** The first block of {@code block} inside {@code box}, or null. */
	private static BlockPos find(ServerLevel level, BoundingBox box, net.minecraft.world.level.block.Block block) {
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		for (int y = box.minY(); y <= box.maxY(); y++) {
			for (int x = box.minX(); x <= box.maxX(); x++) {
				for (int z = box.minZ(); z <= box.maxZ(); z++) {
					if (level.getBlockState(m.set(x, y, z)).is(block)) return m.immutable();
				}
			}
		}
		return null;
	}

	/** The yaw and pitch (degrees) that look from {@code from} to {@code to}. */
	private static float[] aim(Vec3 from, Vec3 to) {
		Vec3 d = to.subtract(from);
		double flat = Math.sqrt(d.x * d.x + d.z * d.z);
		return new float[] {(float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) Math.toDegrees(Math.atan2(-d.y, flat))};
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

	/**
	 * The nearest place of the wilds' biome {@code land} to {@code from}, searched in rings 48 blocks apart out to 6400
	 * blocks (the level's own biome lookup, which reads the generator where nothing is loaded), deep enough inside it that
	 * the next ring point outwards is that land too; null if there is none.
	 */
	private static BlockPos findLand(ServerLevel wilds, String land, BlockPos from) {
		var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, AvatarBending.id(land));
		for (int r = 0; r <= 6400; r += 48) {
			int steps = Math.max(1, (int) (r * 2 * Math.PI / 48));
			for (int k = 0; k < steps; k++) {
				double a = k * Math.PI * 2 / steps;
				int x = from.getX() + (int) (Math.cos(a) * r), z = from.getZ() + (int) (Math.sin(a) * r);
				int x2 = from.getX() + (int) (Math.cos(a) * (r + 48)), z2 = from.getZ() + (int) (Math.sin(a) * (r + 48));
				if (wilds.getBiome(new BlockPos(x, -330, z)).is(key) && wilds.getBiome(new BlockPos(x2, -330, z2)).is(key)) {
					return new BlockPos(x2, -330, z2);
				}
			}
		}
		return null;
	}
}
