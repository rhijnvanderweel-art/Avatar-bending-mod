package com.avatarbending.shots;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.block.EntranceSealBlock;
import com.avatarbending.debug.StructurePlacer;
import com.avatarbending.world.entrance.Entrances;

/**
 * Screenshots of the element entrances in a real client (decision 130). The other shots use the game test's superflat
 * world, where a shaft would be four blocks deep, so this one makes its world with the normal preset (the test's seed
 * and frozen time otherwise) and places a water and a fire entrance on dry land near the spawn: each domed shrine
 * (decision 131) from a corner, from the foot of its steps and under its dome, the glyph seen from the seal, the seal
 * opened, then the shaft from inside looking down and up, halfway down and at its bottom. The player flies in creative, so nothing falls. Pictures {@code e<nn>-<element>-...}.
 */
public class EntranceShots implements FabricClientGameTest {
	private static final int WIDTH = 854, HEIGHT = 480;

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(5));
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(creator -> {
			Holder<WorldPreset> normal = creator.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET)
					.getOrThrow(WorldPresets.NORMAL);
			creator.setWorldType(new WorldCreationUiState.WorldTypeEntry(normal));
		}).create()) {
			world.getConnection().waitForChunksRender();
			TestServerContext server = world.getServer();
			server.runCommand("gamemode creative @a");
			server.runCommand("time set 6000");
			server.runCommand("weather clear");
			context.runOnClient(mc -> {
				mc.options.renderDistance().set(8);
				mc.options.setCameraType(CameraType.FIRST_PERSON);
			});
			int n = 0;
			for (Element element : new Element[] {Element.WATER, Element.FIRE}) {
				// one entrance failing (a timeout, a spot not found) must not stop the shots after it
				try {
					n = entrance(context, server, element, element == Element.WATER ? 96 : -96, n);
				} catch (Throwable t) {
					AvatarBending.LOGGER.warn("Shots: the {} entrance's pictures failed: {}", element, t.toString());
				}
			}
		}
	}

	/** One entrance placed on land {@code away} blocks from the player, photographed; returns the next picture number. */
	private static int entrance(ClientGameTestContext context, TestServerContext server, Element element, int away, int n) {
		String name = element.name().toLowerCase(java.util.Locale.ROOT);
		BlockPos seal = server.computeOnServer(srv -> {
			ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
			ServerLevel level = p.level();
			BlockPos land = land(level, (int) p.getX() + away, (int) p.getZ() + away);
			if (land == null) return null;
			BoundingBox box = StructurePlacer.place(srv, level, name + "_entrance", land.getX(), land.getZ());
			if (box == null) return null;
			for (BlockPos q : BlockPos.betweenClosed(box.minX(), Math.max(level.getMinY(), box.minY()), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
				var st = level.getBlockState(q);
				if (st.getBlock() instanceof EntranceSealBlock && st.getValue(EntranceSealBlock.PART) == 4) return q.immutable();
			}
			return null;
		});
		if (seal == null) {
			AvatarBending.LOGGER.info("Shots: no {} entrance could be placed", name);
			return n;
		}
		int bottom = server.computeOnServer(srv -> srv.overworld().getMinY());
		AvatarBending.LOGGER.info("Shots: the {} entrance's seal at {}, its shaft down to {}", name, seal.toShortString(), bottom);
		Vec3 middle = Vec3.atCenterOf(seal);
		// outside (decision 131: the domed shrine), the whole of it from a corner
		view(server, seal, new Vec3(24.5, 14, 24.5), middle.add(0, 6, 0));
		// a few hundred blocks from where the world began: give the chunks time to arrive and be drawn (waiting for every
		// chunk to render timed out under software rendering in the first run)
		context.waitTicks(200);
		shot(context, String.format("e%02d-%s-outside", n++, name));
		// from the foot of the steps on one side
		view(server, seal, new Vec3(0.5, 2, 18.5), middle.add(0, 6, 0));
		context.waitTicks(20);
		shot(context, String.format("e%02d-%s-front", n++, name));
		// under the dome from the dais' edge on an axis (clear of the braziers): the seal in its halo, the braziers, the
		// lanterns, the glyph above
		view(server, seal, new Vec3(0.5, 1, 6.5), middle.add(0, 4, 0));
		context.waitTicks(20);
		shot(context, String.format("e%02d-%s-dome", n++, name));
		// on the seal, looking straight up at the glyph
		view(server, seal, new Vec3(0.5, 1, 0.5), middle.add(0, 15, 0.01));
		context.waitTicks(20);
		shot(context, String.format("e%02d-%s-glyph", n++, name));
		// hanging over it, the seal opened, looking straight down into the shaft (from beside it the curb hid the hole)
		view(server, seal, new Vec3(0.5, 5, 0.5), middle.add(0.01, -20, 0));
		server.runOnServer(srv -> {
			ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
			Entrances.open(p.level(), new Entrances.Seal(seal, element), p);
		});
		context.waitTicks(8);
		shot(context, String.format("e%02d-%s-opening", n++, name));
		context.waitTicks(30);
		shot(context, String.format("e%02d-%s-open", n++, name));
		// inside the shaft, twenty blocks down: looking down, then up at the light of the opening
		view(server, seal, new Vec3(0.5, -20, 0.5), middle.add(0, -60, 0.01));
		context.waitTicks(40);
		shot(context, String.format("e%02d-%s-shaft-down", n++, name));
		view(server, seal, new Vec3(0.5, -20, 0.5), middle.add(0.01, 0, 0));
		context.waitTicks(10);
		shot(context, String.format("e%02d-%s-shaft-up", n++, name));
		// halfway down, looking along the wall
		int half = (seal.getY() + bottom) / 2 - seal.getY();
		view(server, seal, new Vec3(0.5, half, 0.5), middle.add(4, half - 6, 0));
		context.waitTicks(30);
		shot(context, String.format("e%02d-%s-shaft-wall", n++, name));
		// near the bottom: the glow, the hole through the bedrock (decision 131: no last layer left) and the void below
		int low = bottom + 8 - seal.getY();
		view(server, seal, new Vec3(0.5, low, 0.5), middle.add(0, low - 30, 0.01));
		context.waitTicks(30);
		shot(context, String.format("e%02d-%s-shaft-bottom", n++, name));
		return n;
	}

	/** Dry land near x, z (the nearest of a few rings of spots): the first air block over it, or null. */
	private static BlockPos land(ServerLevel level, int x0, int z0) {
		for (int r = 0; r <= 384; r += 48) {
			int spots = Math.max(1, r / 12);
			for (int a = 0; a < spots; a++) {
				double angle = a * Math.PI * 2 / spots;
				int x = x0 + (int) Math.round(Math.cos(angle) * r), z = z0 + (int) Math.round(Math.sin(angle) * r);
				level.getChunk(x >> 4, z >> 4);
				int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				if (y > 64 && y < 150 && level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) return new BlockPos(x, y, z);
			}
		}
		return null;
	}

	/** The player at {@code seal + offset}, flying (so they hang there), looking at {@code target}. */
	private static void view(TestServerContext server, BlockPos seal, Vec3 offset, Vec3 target) {
		server.runOnServer(srv -> {
			ServerPlayer p = srv.getPlayerList().getPlayers().get(0);
			Vec3 at = Vec3.atBottomCenterOf(seal).add(offset.x - 0.5, offset.y, offset.z - 0.5);
			Vec3 d = target.subtract(at.add(0, p.getEyeHeight(), 0));
			float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
			float pitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			p.teleport(new TeleportTransition(p.level(), at, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
		});
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(WIDTH, HEIGHT).disableCounterPrefix());
		AvatarBending.LOGGER.info("Shots: {}", name);
	}
}
