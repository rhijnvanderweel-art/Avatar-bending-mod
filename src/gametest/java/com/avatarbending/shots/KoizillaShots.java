package com.avatarbending.shots;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import net.minecraft.client.CameraType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.InputAction;
import com.avatarbending.ability.koizilla.Koizilla;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.ability.koizilla.KoizillaEntities;

/**
 * Screenshots of the Koizilla in a real client (decision 127), for checking how it looks before the owner sees it: the
 * CI's shots job runs this under a virtual display with software OpenGL and prints the pictures into its log. A flat
 * world (the test world's own settings), the player made the giant at once, then from behind and from the front, at
 * night and by day, a punch, a smash, Glacier Spikes and the domain, each caught on the tick that matters. The moves are
 * started on the server the way the world test does it; the view is set through the test's own input.
 */
public class KoizillaShots implements FabricClientGameTest {
	private static final int WIDTH = 854, HEIGHT = 480;
	/** The view distance for the pictures: its fog must lie beyond the giant, about 70 blocks from the camera. */
	private static final int FOG_CHUNKS = 8;

	@Override
	public void runTest(ClientGameTestContext context) {
		// few chunks to draw in software at first (at 8 or more they never all finish); see FOG_CHUNKS for the pictures
		context.runOnClient(mc -> mc.options.renderDistance().set(5));
		step("making the world");
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			step("world made");
			TestServerConnection link = world.getConnection();
			TestServerContext server = world.getServer();
			link.waitForChunksRender();
			server.runCommand("time set 18000");
			server.runCommand("weather clear");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ElementService.assign(p, Element.WATER);
				Koizilla.grant(p, true);
			});
			context.waitTicks(5);
			// the first element brings up the question how the fighting hotbar should work
			context.setScreen(() -> null);
			server.runOnServer(s -> {
				if (!Koizilla.becomeNow(player(s))) throw new IllegalStateException("the Koizilla form did not begin");
			});
			context.waitTicks(20);
			context.setScreen(() -> null);
			step("the giant stands");
			// the fog moves out with the view distance; the chunks beyond are not waited for
			context.runOnClient(mc -> mc.options.renderDistance().set(FOG_CHUNKS));

			view(context, CameraType.THIRD_PERSON_BACK, 12f);
			context.waitTicks(10);
			shot(context, "01-night-behind");
			view(context, CameraType.THIRD_PERSON_FRONT, 8f);
			context.waitTicks(10);
			shot(context, "02-night-front");
			server.runCommand("time set 6000");
			context.waitTicks(10);
			shot(context, "03-day-front");
			view(context, CameraType.THIRD_PERSON_BACK, 12f);
			context.waitTicks(10);
			shot(context, "04-day-behind");

			// a punch, from behind, on the tick it lands
			press(server, 0f, InputAction.LEFT_PRESS, InputAction.LEFT_RELEASE, 0);
			context.waitTicks(BendingConfig.get().i("abilities.koizilla.fists.punchHitTick"));
			shot(context, "05-punch-impact");
			context.waitTicks(20);

			// a smash, from the front: aimed looking down, seen looking ahead
			view(context, CameraType.THIRD_PERSON_FRONT, 6f);
			context.waitTicks(5);
			press(server, 65f, InputAction.LEFT_PRESS, InputAction.LEFT_RELEASE, 0);
			context.waitTicks(BendingConfig.get().i("abilities.koizilla.fists.smashHitTick"));
			shot(context, "06-smash-impact-front");
			context.waitTicks(10);
			shot(context, "07-smash-after-front");
			context.waitTicks(20);

			// night: Glacier Spikes, then the domain
			server.runCommand("time set 18000");
			view(context, CameraType.THIRD_PERSON_BACK, 20f);
			context.waitTicks(5);
			press(server, 35f, InputAction.RIGHT_PRESS, InputAction.RIGHT_RELEASE, 3);
			context.waitTicks(BendingConfig.get().i("abilities.koizilla.ice_spikes.castTicks") + 12);
			shot(context, "08-spikes-burst");
			context.waitTicks(40);
			shot(context, "09-spikes-standing");

			press(server, 10f, InputAction.RIGHT_PRESS, InputAction.RIGHT_RELEASE, 2);
			context.waitTicks(30);
			shot(context, "10-domain-cutscene");
			context.waitTicks(100);
			context.setScreen(() -> null);
			view(context, CameraType.THIRD_PERSON_BACK, 25f);
			context.waitTicks(10);
			shot(context, "11-domain-behind");
			view(context, CameraType.THIRD_PERSON_FRONT, 10f);
			context.waitTicks(10);
			shot(context, "12-domain-front");

			// decision 128: the water form (slot 5), poured out of the giant, by day; decision 129: the giant turns to water
			// and slumps into a pool its own size, which draws in slowly to the size the player steers
			server.runCommand("time set 6000");
			context.waitTicks(60);
			view(context, CameraType.THIRD_PERSON_BACK, 25f);
			press(server, 10f, InputAction.RIGHT_PRESS, InputAction.RIGHT_RELEASE, 4);
			context.waitTicks(BendingConfig.get().i("koizilla.revertTicks") / 2);
			shot(context, "13-water-form-melting");
			context.waitTicks(BendingConfig.get().i("abilities.koizilla.water_form.formTicks") / 2);
			shot(context, "13b-water-form-pool");
			context.waitTicks(BendingConfig.get().i("abilities.koizilla.water_form.formTicks") / 2 + 20);
			shot(context, "14-water-form-behind");
			view(context, CameraType.THIRD_PERSON_FRONT, 15f);
			context.waitTicks(10);
			shot(context, "15-water-form-front");

			// decision 129: back to the giant: the water swells into a tower, the giant's shape forms in it, the giant stands
			view(context, CameraType.THIRD_PERSON_BACK, 20f);
			press(server, 10f, InputAction.RIGHT_PRESS, InputAction.RIGHT_RELEASE, 4);
			int regrow = BendingConfig.get().i("abilities.koizilla.water_form.regrowTicks");
			context.waitTicks(regrow * 3 / 10);
			shot(context, "16-regrow-tower");
			context.waitTicks(regrow * 4 / 10);
			shot(context, "17-regrow-giant-forming");
			context.waitTicks(regrow * 3 / 10 + 8);
			shot(context, "18-risen-wet");
			context.waitTicks(30);

			// decision 129: a sea poured out round the giant on the ground (the first try filled it at the rider's height, in
			// the air), a whirlpool opened on it off to the front right (so the giant does not hide it) and Spirit
			// Regeneration drawing the sea up into the giant
			int[] sea = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				p.setYRot(0f);
				int x = p.getBlockX(), z = p.getBlockZ();
				// the ground away from the craters the smashes left
				int y = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x - 60, z - 60);
				return new int[] {x, y, z, p.level().getMinY()};
			});
			int sx = sea[0], sy = sea[1], sz = sea[2];
			// (the test world is flat: its ground lies four blocks over the bottom of the world, where a fill must stop; the
			// bottom layer stays, so the sea has a floor)
			int floor = Math.max(sy - 6, sea[3] + 1);
			step("a sea from y " + floor + " to " + (sy - 1));
			// the game fills at most 32768 blocks at once: slices 20 blocks deep
			for (int z0 = sz - 30; z0 <= sz + 70; z0 += 20) {
				int z1 = Math.min(sz + 70, z0 + 19);
				server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:water", sx - 30, floor, z0, sx + 70, sy - 1, z1));
				server.runCommand(String.format("fill %d %d %d %d %d %d minecraft:air", sx - 30, sy, z0, sx + 70, sy + 12, z1));
			}
			// from the giant's camera, high over its crest, the ground lies beyond the fog of eight chunks: the fog moves out
			// (the chunks already drawn are what the pictures need)
			context.runOnClient(mc -> mc.options.renderDistance().set(14));
			context.waitTicks(100);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				com.avatarbending.entity.WhirlpoolEntity pool = KoizillaEntities.WHIRLPOOL.create(p.level(),
						net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
				if (pool == null) return;
				pool.init(new com.avatarbending.bender.PlayerBender(p), com.avatarbending.ability.koizilla.KoizillaMoves.WHIRLPOOL, true);
				pool.setPos(sx + 40.5, sy - 0.1, sz + 40.5);
				pool.setup(24f, 12f, 600);
				p.level().addFreshEntity(pool);
			});
			view(context, CameraType.THIRD_PERSON_BACK, 40f);
			context.waitTicks(60);
			shot(context, "19-whirlpool-behind");
			view(context, CameraType.THIRD_PERSON_BACK, 60f);
			context.waitTicks(10);
			shot(context, "20-whirlpool-above");
			// looking down at the giant, so the water round its feet and the streams rising from it are above the hotbar
			view(context, CameraType.THIRD_PERSON_BACK, 35f);
			press(server, 10f, InputAction.RIGHT_PRESS, InputAction.RIGHT_RELEASE, 6);
			context.waitTicks(BendingConfig.get().i("abilities.koizilla.spirit_regeneration.channelTicks") * 2 / 3 + 2);
			// what runs on the server and what the client draws of it, for the log
			server.runOnServer(s -> step("Spirit Regeneration running on the server: "
					+ (AbilityRunner.active(new com.avatarbending.bender.PlayerBender(player(s)), com.avatarbending.ability.koizilla.KoizillaMoves.REGEN.id()) != null)));
			context.runOnClient(mc -> step("regeneration streams at client time " + (mc.level == null ? -1 : mc.level.getGameTime()) + ": "
					+ com.avatarbending.client.render.KoizillaRegenVisuals.describe()));
			shot(context, "21-regeneration");
			// (the front camera looks the other way up: a raised head is a camera looking down)
			view(context, CameraType.THIRD_PERSON_FRONT, -30f);
			context.waitTicks(6);
			shot(context, "21b-regeneration-front");

			// the regeneration again as water, where the camera stands close (from the giant's far camera its chest lies
			// at the hotbar's edge and the streams below it)
			view(context, CameraType.THIRD_PERSON_BACK, 25f);
			press(server, 10f, InputAction.RIGHT_PRESS, InputAction.RIGHT_RELEASE, 4);
			context.waitTicks(BendingConfig.get().i("abilities.koizilla.water_form.formTicks") + 20);
			server.runOnServer(s -> com.avatarbending.bender.Benders.runtime(player(s)).clearCooldowns());
			press(server, 10f, InputAction.RIGHT_PRESS, InputAction.RIGHT_RELEASE, 6);
			context.waitTicks(BendingConfig.get().i("abilities.koizilla.spirit_regeneration.channelTicks") * 2 / 3);
			context.runOnClient(mc -> step("water form regeneration: " + com.avatarbending.client.render.KoizillaRegenVisuals.describe()));
			shot(context, "22-regeneration-water-form");
			context.waitTicks(30);
		}
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	/** The camera on this side of the player, the player's eyes this many degrees down. */
	private static void view(ClientGameTestContext context, CameraType type, float pitch) {
		context.runOnClient(mc -> {
			mc.options.setCameraType(type);
			if (mc.player != null) {
				mc.player.setXRot(pitch);
				mc.player.xRotO = pitch;
			}
		});
	}

	/** A press (and release) of a move's button on the server, with the player looking {@code pitch} degrees down. */
	private static void press(TestServerContext server, float pitch, InputAction down, InputAction up, int slot) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.setXRot(pitch);
			AbilityRunner.handleInput(p, down, false, slot, false);
			AbilityRunner.handleInput(p, up, false, slot, false);
		});
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(WIDTH, HEIGHT).disableCounterPrefix());
		step("screenshot " + name);
	}

	/** A line in the log for every step, so a slow or stuck run shows how far it came. */
	private static void step(String what) {
		AvatarBending.LOGGER.info("Koizilla shots: {}", what);
	}
}
