package com.avatarbending.shots;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.fire.FireCombat;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.client.ClientState;

/**
 * The owner's blue fire bug (decision 128): blue fire given with the command fell back to orange after a death. This
 * gives a player fire and blue fire, kills them, respawns them, and checks every place the colour comes from: the
 * server's data, the colour the server sends with every effect, the client's own data (the hotbar icons) and the public
 * state everyone else draws from. It logs what it found and fails if any of them lost the blue.
 */
public class BlueFireChecks implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			TestServerContext server = world.getServer();
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ElementService.assign(p, Element.FIRE);
				ElementService.setBlueFire(p, true);
			});
			context.waitTicks(10);
			context.setScreen(() -> null);
			String before = report(context, server, "before death");
			server.runCommand("kill @a");
			context.waitTicks(20);
			context.runOnClient(mc -> {
				if (mc.player != null) mc.player.respawn();
			});
			context.waitTicks(60);
			context.setScreen(() -> null);
			String after = report(context, server, "after death");
			if (before.contains("false") || after.contains("false")) {
				throw new AssertionError("blue fire lost: " + before + " / " + after);
			}
		}
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static String report(ClientGameTestContext context, TestServerContext server, String when) {
		boolean serverData = server.computeOnServer(s -> Benders.data(player(s)).blueFire());
		boolean serverColour = server.computeOnServer(s -> FireCombat.color(new PlayerBender(player(s))) == FireCombat.BLUE);
		boolean clientData = context.computeOnClient(mc -> {
			BenderData d = ClientState.data();
			return d != null && d.blueFire();
		});
		boolean clientPublic = context.computeOnClient(mc -> ClientState.publicState().blueFire());
		String line = "server data " + serverData + ", server colour " + serverColour + ", client data " + clientData + ", client public " + clientPublic;
		AvatarBending.LOGGER.info("Blue fire check ({}): {}", when, line);
		return line;
	}
}
