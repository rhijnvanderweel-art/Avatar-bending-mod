package com.avatarbending.spirit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;

/**
 * The server half of the meditation mini-game (a timing bar, see MinigameScreen). The bar itself runs on the client,
 * where it can be fair whatever the ping; the server decides everything else: it only accepts a result for a game it
 * opened, from the same spot, after at least the time three hits take, and before the game times out. A failed or
 * abandoned game can be retried after {@code spirit.minigameRetryTicks}.
 */
public final class Minigame {
	private record Session(long openedAt, ResourceKey<Level> dimension, Vec3 pos) {
	}

	private static final Map<UUID, Session> OPEN = new HashMap<>();
	private static final Map<UUID, Long> RETRY_AT = new HashMap<>();

	private Minigame() {
	}

	public static boolean isOpen(ServerPlayer p) {
		return OPEN.containsKey(p.getUUID());
	}

	public static boolean canOffer(ServerPlayer p) {
		return !isOpen(p) && p.level().getGameTime() >= RETRY_AT.getOrDefault(p.getUUID(), 0L);
	}

	/** Opens the timing bar for an avatar who meditated long enough at the oasis. */
	public static void offer(ServerPlayer p) {
		if (!canOffer(p)) return;
		ConfigTree c = BendingConfig.get();
		OPEN.put(p.getUUID(), new Session(p.level().getGameTime(), p.level().dimension(), p.position()));
		ServerNet.send(p, new Payloads.OpenScreen("spirit_minigame", List.of(
				String.valueOf(c.i("spirit.minigame.hits")), String.valueOf(c.d("spirit.minigame.zoneWidth")),
				String.valueOf(c.d("spirit.minigame.zoneShrink")), String.valueOf(c.d("spirit.minigame.sweepsPerSecond")),
				String.valueOf(c.d("spirit.minigame.speedUp")))));
		BendingSounds.play(p, "spirit.veil_calls");
	}

	/** The client's answer: three hits in a row (enter the Spirit World) or a miss / closing the screen. */
	public static void result(ServerPlayer p, boolean success) {
		Session s = OPEN.remove(p.getUUID());
		if (s == null) return;
		ConfigTree c = BendingConfig.get();
		long now = p.level().getGameTime();
		boolean valid = success && p.level().dimension() == s.dimension() && p.position().distanceToSqr(s.pos()) < 4
				&& now - s.openedAt() >= c.i("spirit.minigame.minTicks") && Benders.data(p).element() == Element.AVATAR
				&& p.isAlive();
		if (!valid) {
			RETRY_AT.put(p.getUUID(), now + c.i("spirit.minigame.retryTicks"));
			p.sendOverlayMessage(Component.translatable("message.avatarbending.meditate.minigame_failed"));
			return;
		}
		SpiritWorld.enter(p);
	}

	/** Every second: games left open too long (or after walking away) count as failed. */
	public static void tick(MinecraftServer server) {
		if (OPEN.isEmpty() || server.getTickCount() % 20 != 0) return;
		int timeout = BendingConfig.get().i("spirit.minigame.timeoutTicks");
		OPEN.entrySet().removeIf(e -> {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			Session s = e.getValue();
			boolean stale = p == null || p.level().dimension() != s.dimension() || p.position().distanceToSqr(s.pos()) > 4
					|| p.level().getGameTime() - s.openedAt() > timeout;
			if (stale && p != null) {
				RETRY_AT.put(p.getUUID(), p.level().getGameTime() + BendingConfig.get().i("spirit.minigame.retryTicks"));
				ServerNet.send(p, new Payloads.OpenScreen("spirit_minigame_close", List.of()));
			}
			return stale;
		});
	}

	public static void forget(UUID player) {
		OPEN.remove(player);
		RETRY_AT.remove(player);
	}

	public static void clear() {
		OPEN.clear();
		RETRY_AT.clear();
	}
}
