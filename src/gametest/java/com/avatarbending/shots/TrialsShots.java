package com.avatarbending.shots;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;

import com.google.gson.JsonObject;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.block.TrialTileBlock;
import com.avatarbending.client.render.TrialOrbRenderer;
import com.avatarbending.client.render.TrialRingRenderer;
import com.avatarbending.entity.TrialOrb;
import com.avatarbending.trials.TrialLayout;
import com.avatarbending.trials.Trials;
import com.avatarbending.trials.TrialBlocks;
import com.avatarbending.trials.TrialsRegistry;

/**
 * Screenshots of the Avatar trials in a real client (decision 135), played through their own code as far as a test can:
 * a waterbender drinks the Potion of Trials and arrives in the hall, the orb's greeting, the yes and the gates opening,
 * the orb up close and the open gates; the water trial (its start with the orb's words above the hotbar, the pool from
 * above, the splash that carries the player back, the orb's menu, then out through the far veil), the earth trial
 * (its start, the spiral from the floor and from the top, then standing on the finish), the hall with two gates sealed,
 * the fire trial (its ledge, the squares flickering red round the safe one, the fire roaring up), and the air trial's
 * course out in the sky (from the platform, the lent elytra from behind, the course from above). The player flies in
 * creative so the camera can hang anywhere; each step is guarded so one failing does not stop the rest. Pictures
 * {@code t<nn>-...}.
 */
public class TrialsShots implements FabricClientGameTest {
	private static final int WIDTH = 854, HEIGHT = 480;

	@Override
	public void runTest(ClientGameTestContext context) {
		// a short view distance while the world first loads (waiting for eight chunks round timed out under software
		// rendering), then more for the pictures, as the other shots do
		context.runOnClient(mc -> mc.options.renderDistance().set(5));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			TestServerContext server = world.getServer();
			server.runCommand("gamemode creative @a");
			server.runCommand("element @a water");
			context.waitTicks(10);
			context.setScreen(() -> null);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			int[] n = {0};
			step("hall", () -> hall(context, server, n));
			step("water", () -> water(context, server, n));
			step("earth", () -> earth(context, server, n));
			step("sealed", () -> sealed(context, server, n));
			step("fire", () -> fire(context, server, n));
			step("air", () -> air(context, server, n));
		}
	}

	private static void step(String name, Runnable r) {
		try {
			r.run();
		} catch (Throwable t) {
			AvatarBending.LOGGER.warn("Shots: the trials' {} pictures failed: {}", name, t.toString());
		}
	}

	// ================================================================== the hall

	private static void hall(ClientGameTestContext context, TestServerContext server, int[] n) {
		server.runOnServer(s -> Trials.drink(player(s), new ItemStack(TrialsRegistry.POTION_OF_TRIALS)));
		context.waitTicks(40);
		AvatarBending.LOGGER.info("Shots: in the trials: {}, room {}", server.computeOnServer(s -> Trials.inTrialsLevel(player(s))),
				server.computeOnServer(s -> Trials.state(player(s)).room));
		shot(context, n, "hall-arrive");
		probeOrb(context, "arrived");
		server.runOnServer(s -> orb(player(s)));
		// the greeting opens greetDelayTicks after arriving; give its first line time to be written out
		context.waitTicks(80);
		shot(context, n, "orb-greeting");
		server.runOnServer(s -> Trials.choose(player(s), "yes"));
		context.waitTicks(60);
		shot(context, n, "orb-accepted");
		context.setScreen(() -> null);
		// the orb up close, then the open gates of air (north) and earth (west), and the whole hall from a high corner
		view(server, "hall", new Vec3(14.5, 1.6, 17.2), new Vec3(14.5, 2.9, 14.5));
		context.waitTicks(20);
		shot(context, n, "hall-orb");
		probeOrb(context, "the orb up close");
		view(server, "hall", new Vec3(14.5, 1.5, 9.5), new Vec3(14.5, 4, 1));
		context.waitTicks(20);
		shot(context, n, "hall-gate-air");
		view(server, "hall", new Vec3(9.5, 1.5, 14.5), new Vec3(1, 4, 14.5));
		context.waitTicks(20);
		shot(context, n, "hall-gate-earth");
		view(server, "hall", new Vec3(22.5, 9, 22.5), new Vec3(9, 2, 9));
		context.waitTicks(20);
		shot(context, n, "hall-above");
	}

	// ================================================================== water

	private static void water(ClientGameTestContext context, TestServerContext server, int[] n) {
		if (!throughGate(context, server, "water")) return;
		shot(context, n, "water-start");
		probeOrb(context, "the water's start");
		// the pool from above (out of the water, so it stays calm)
		view(server, "water", new Vec3(6.5, 6.5, 5.5), new Vec3(6.5, 1, 30));
		context.waitTicks(25);
		shot(context, n, "water-pool");
		// rushing into the pool: the water ripples up, splashes and carries the player back to the start, facing the splash
		view(server, "water", new Vec3(6.5, 1.1, 13.5), new Vec3(6.5, 1, 30));
		context.waitTicks(3);
		shot(context, n, "water-splash");
		// the orb's menu at the start of a trial
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			TrialOrb orb = orb(p);
			if (orb != null) Trials.talkToOrb(p, orb);
		});
		context.waitTicks(5);
		context.runOnClient(mc -> AvatarBending.LOGGER.info("Shots: the screen after talking to the water's orb: {}",
				mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName()));
		context.waitTicks(65);
		shot(context, n, "water-orb-menu");
		server.runOnServer(s -> Trials.choose(player(s), "stay"));
		context.setScreen(() -> null);
		// the far end, seen from above the water (standing in it after a jump that far would stir it up): the veil over
		// the way out, then through it (the trial passed: back to the hall)
		view(server, "water", new Vec3(6.5, 4.5, 36.5), new Vec3(6.5, 3, 46));
		context.waitTicks(15);
		shot(context, n, "water-exit");
		view(server, "water", new Vec3(6.5, 1, 44.6), new Vec3(6.5, 2, 46));
		context.waitTicks(30);
		AvatarBending.LOGGER.info("Shots: after the water's exit: room {}, passed {}", server.computeOnServer(s -> Trials.state(player(s)).room),
				server.computeOnServer(s -> Trials.state(player(s)).done.toString()));
	}

	// ================================================================== earth

	private static void earth(ClientGameTestContext context, TestServerContext server, int[] n) {
		if (!throughGate(context, server, "earth")) return;
		shot(context, n, "earth-start");
		Vec3 start = TrialLayout.room("earth").start();
		view(server, "earth", new Vec3(start.x, 1, start.z), new Vec3(11, 26, 13.5));
		context.waitTicks(20);
		shot(context, n, "earth-up");
		view(server, "earth", new Vec3(20.5, 34, 13.5), new Vec3(8, 4, 13.5));
		context.waitTicks(20);
		shot(context, n, "earth-down");
		// standing on the finish ledge: the trial is passed
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getAbilities().flying = false;
			p.onUpdateAbilities();
			JsonObject room = TrialLayout.room("earth").json();
			var box = room.getAsJsonArray("finish");
			double x = (box.get(0).getAsJsonArray().get(0).getAsDouble() + box.get(1).getAsJsonArray().get(0).getAsDouble()) / 2;
			double z = (box.get(0).getAsJsonArray().get(2).getAsDouble() + box.get(1).getAsJsonArray().get(2).getAsDouble()) / 2;
			double y = box.get(0).getAsJsonArray().get(1).getAsDouble() + 0.2;
			Vec3 at = TrialLayout.world(Trials.state(p).instance, "earth", new Vec3(x, y, z));
			p.teleport(new TeleportTransition(p.level(), at, Vec3.ZERO, p.getYRot(), 20f, TeleportTransition.DO_NOTHING));
		});
		context.waitTicks(30);
		AvatarBending.LOGGER.info("Shots: after the earth's finish: room {}, passed {}", server.computeOnServer(s -> Trials.state(player(s)).room),
				server.computeOnServer(s -> Trials.state(player(s)).done.toString()));
	}

	/** The hall with the gates of the trials passed sealed (water east, earth west). */
	private static void sealed(ClientGameTestContext context, TestServerContext server, int[] n) {
		view(server, "hall", new Vec3(20.5, 5, 22.5), new Vec3(2, 3, 12));
		context.waitTicks(25);
		shot(context, n, "hall-sealed-earth");
		view(server, "hall", new Vec3(8.5, 5, 22.5), new Vec3(27, 3, 12));
		context.waitTicks(15);
		shot(context, n, "hall-sealed-water");
	}

	// ================================================================== fire

	private static void fire(ClientGameTestContext context, TestServerContext server, int[] n) {
		if (!throughGate(context, server, "fire")) return;
		shot(context, n, "fire-start");
		// over the grid (that starts the rounds), looking along it
		view(server, "fire", new Vec3(11.5, 7, 7), new Vec3(11.5, 1, 20));
		int[] state = {0, -1};
		for (int k = 0; k < 60 && state[0] != 1; k++) {
			context.waitTicks(2);
			state = server.computeOnServer(TrialsShots::fireState);
		}
		context.waitTicks(6);
		shot(context, n, "fire-warn");
		// above the safe square, so the fire passes this player by, looking over the grid
		int safe = state[1];
		if (safe >= 0) {
			JsonObject g = TrialLayout.room("fire").json().getAsJsonObject("grid");
			int tile = g.get("tile").getAsInt(), squares = g.get("squares").getAsInt();
			double x = g.get("x").getAsInt() + (safe % squares) * (tile + 1) + tile / 2.0;
			double z = g.get("z").getAsInt() + (safe / squares) * (tile + 1) + tile / 2.0;
			view(server, "fire", new Vec3(x, 6, z), new Vec3(11.5, 1, 15.5));
		}
		for (int k = 0; k < 60 && state[0] != 2; k++) {
			context.waitTicks(2);
			state = server.computeOnServer(TrialsShots::fireState);
		}
		context.waitTicks(4);
		shot(context, n, "fire-burn");
		AvatarBending.LOGGER.info("Shots: the fire grid's state {}, safe square {}", state[0], state[1]);
		// out through the orb, back to the hall
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			TrialOrb orb = orb(p);
			if (orb != null) Trials.talkToOrb(p, orb);
			Trials.choose(p, "exit");
		});
		context.setScreen(() -> null);
		context.waitTicks(20);
		String after = server.computeOnServer(s -> Trials.state(player(s)).room);
		AvatarBending.LOGGER.info("Shots: after the fire's exit through the orb: room {}", after);
	}

	/** 0: every tile idle, 1: squares flickering red, 2: fire up; and the safe square (the one left idle), or -1. */
	private static int[] fireState(MinecraftServer s) {
		ServerPlayer p = player(s);
		ServerLevel level = Trials.level(s);
		JsonObject g = TrialLayout.room("fire").json().getAsJsonObject("grid");
		int tile = g.get("tile").getAsInt(), squares = g.get("squares").getAsInt();
		BlockPos grid = TrialLayout.origin(Trials.state(p).instance, "fire").offset(g.get("x").getAsInt(), g.get("y").getAsInt(),
				g.get("z").getAsInt());
		int phase = 0, safe = -1;
		for (int k = 0; k < squares * squares; k++) {
			BlockState st = level.getBlockState(grid.offset((k % squares) * (tile + 1), 0, (k / squares) * (tile + 1)));
			if (!st.is(TrialBlocks.TRIAL_TILE)) continue;
			TrialTileBlock.Phase ph = st.getValue(TrialTileBlock.PHASE);
			if (ph == TrialTileBlock.Phase.WARN) phase = Math.max(phase, 1);
			else if (ph == TrialTileBlock.Phase.BURN) phase = 2;
			else safe = k;
		}
		return new int[] {phase, phase == 0 ? -1 : safe};
	}

	// ================================================================== air

	private static void air(ClientGameTestContext context, TestServerContext server, int[] n) {
		context.setScreen(() -> null);
		gate(server, "air");
		// the course is looked for out in the overworld (its chunks are made first); the player waits in the hall meanwhile
		boolean ready = false;
		for (int k = 0; k < 150 && !ready; k++) {
			context.waitTicks(10);
			ready = server.computeOnServer(s -> Trials.inAirTrial(player(s)));
			if (k % 15 == 0 && !ready) {
				AvatarBending.LOGGER.info("Shots: waiting for the air course: searching {}, room {}", server.computeOnServer(s -> Trials.searching(player(s))),
						server.computeOnServer(s -> Trials.state(player(s)).room));
			}
		}
		AvatarBending.LOGGER.info("Shots: the air trial's course found: {}", ready);
		if (!ready) return;
		// far from the world's start: give the chunks time to come and be drawn
		context.waitTicks(160);
		shot(context, n, "air-platform");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(10);
		shot(context, n, "air-elytra");
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		// the course from above and behind the platform, the rings round its loop
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			Vec3 at = p.position();
			Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
			Vec3 eye = at.add(look.scale(-8)).add(0, 14, 0);
			Vec3 target = at.add(look.scale(30)).add(0, -8, 0);
			look(p, eye, target);
		});
		context.waitTicks(20);
		shot(context, n, "air-course");
		context.runOnClient(mc -> AvatarBending.LOGGER.info("Shots: rings drawn {} times, orbs {}", TrialRingRenderer.submits(), TrialOrbRenderer.submits()));
	}

	/** What the client knows of the orb: whether it has it, where, whether it is near enough to draw, and the draws so far. */
	private static void probeOrb(ClientGameTestContext context, String when) {
		context.runOnClient(mc -> {
			int known = 0;
			StringBuilder seen = new StringBuilder();
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!(e instanceof TrialOrb orb)) continue;
				known++;
				seen.append(String.format(" [at %.1f %.1f %.1f, %.1f from the camera, near enough %s]", orb.getX(), orb.getY(), orb.getZ(),
						orb.position().distanceTo(cam), orb.shouldRender(cam.x, cam.y, cam.z)));
			}
			AvatarBending.LOGGER.info("Shots: {}: the client knows {} orb(s){}; orbs drawn {} times so far", when, known, seen, TrialOrbRenderer.submits());
		});
	}

	// ================================================================== helpers

	/** Into a gate of the hall (the trial starts on the server's next tick), then time for its room to be drawn. */
	private static boolean throughGate(ClientGameTestContext context, TestServerContext server, String trial) {
		context.setScreen(() -> null);
		gate(server, trial);
		context.waitTicks(60);
		String room = server.computeOnServer(s -> Trials.state(player(s)).room);
		AvatarBending.LOGGER.info("Shots: through the {} gate, now in {}", trial, room);
		return trial.equals(room);
	}

	private static void gate(TestServerContext server, String trial) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			JsonObject gate = TrialLayout.room("hall").json().getAsJsonObject("gates").getAsJsonObject(trial);
			var box = gate.getAsJsonArray("box");
			var lo = box.get(0).getAsJsonArray();
			var hi = box.get(1).getAsJsonArray();
			Vec3 local = new Vec3((lo.get(0).getAsDouble() + hi.get(0).getAsDouble()) / 2, lo.get(1).getAsDouble() + 0.1,
					(lo.get(2).getAsDouble() + hi.get(2).getAsDouble()) / 2);
			Vec3 at = TrialLayout.world(Trials.state(p).instance, "hall", local);
			p.teleport(new TeleportTransition(p.level(), at, Vec3.ZERO, p.getYRot(), 0f, TeleportTransition.DO_NOTHING));
		});
	}

	/** The player (flying) at a room's template-local spot, looking at another. */
	private static void view(TestServerContext server, String room, Vec3 local, Vec3 target) {
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			int instance = Trials.state(p).instance;
			look(p, TrialLayout.world(instance, room, local), TrialLayout.world(instance, room, target));
		});
	}

	private static void look(ServerPlayer p, Vec3 at, Vec3 target) {
		Vec3 d = target.subtract(at.add(0, p.getEyeHeight(), 0));
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
		p.getAbilities().flying = true;
		p.onUpdateAbilities();
		p.teleport(new TeleportTransition(p.level(), at, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
	}

	/** The player's orb as the trials know it, and whether a search round the player finds it too (both are logged). */
	private static TrialOrb orb(ServerPlayer p) {
		TrialOrb known = Trials.orbOf(p);
		TrialOrb near = null;
		for (TrialOrb orb : p.level().getEntitiesOfClass(TrialOrb.class, p.getBoundingBox().inflate(48))) {
			if (p.getUUID().equals(orb.owner())) near = orb;
		}
		AvatarBending.LOGGER.info("Shots: the player's orb: {}, found round the player: {}", known == null ? "none"
				: (known.isRemoved() ? "removed" : "in " + known.room() + " at " + known.blockPosition().toShortString()), near != null);
		return known != null && !known.isRemoved() ? known : near;
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static void shot(ClientGameTestContext context, int[] n, String name) {
		String file = String.format("t%02d-%s", n[0]++, name);
		context.takeScreenshot(TestScreenshotOptions.of(file).withSize(WIDTH, HEIGHT).disableCounterPrefix());
		AvatarBending.LOGGER.info("Shots: {}", file);
	}
}
