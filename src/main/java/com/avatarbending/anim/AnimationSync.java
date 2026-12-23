package com.avatarbending.anim;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/**
 * Server side of the animation system: tells every client that can see an entity to play an animation. Only a tiny
 * state is sent (animation id, start tick, seed, target); each client computes the pose itself, so the animation is
 * the same for the bender (first and third person), other players and NPCs.
 */
public final class AnimationSync {
	private record Playing(String animId, long startTick, int seed, int targetId, String channel) {
	}

	/** What each entity is playing per channel, so players who start tracking it late get the same state. */
	private static final Map<UUID, Map<String, Playing>> PLAYING = new HashMap<>();

	private AnimationSync() {
	}

	public static void play(Entity entity, String animId, int seed, int targetId) {
		long start = entity.level().getGameTime();
		AnimationDef def = AnimationRegistry.get(animId);
		String channel = def == null ? "upper" : def.channel.name().toLowerCase(java.util.Locale.ROOT);
		Map<String, Playing> map = PLAYING.computeIfAbsent(entity.getUUID(), u -> new HashMap<>());
		// same replacement rules as the client pose layer: a full-body animation replaces upper and lower, and back
		if (channel.equals("full")) {
			map.remove("upper");
			map.remove("lower");
		} else if (channel.equals("upper") || channel.equals("lower")) {
			map.remove("full");
		}
		map.put(channel, new Playing(animId, start, seed, targetId, channel));
		ServerNet.sendToTrackingAndSelf(entity, new Payloads.AnimPlay(entity.getId(), animId, start, seed, targetId));
	}

	public static void play(Entity entity, String animId) {
		play(entity, animId, entity.getRandom().nextInt(), -1);
	}

	public static void stop(Entity entity, String channel) {
		Map<String, Playing> map = PLAYING.get(entity.getUUID());
		if (map != null) map.remove(channel);
		ServerNet.sendToTrackingAndSelf(entity, new Payloads.AnimStop(entity.getId(), channel));
	}

	/** Stops an animation only if it is still the one playing on its channel: another move may have taken over since. */
	public static void stopIfPlaying(Entity entity, String animId) {
		Map<String, Playing> map = PLAYING.get(entity.getUUID());
		if (map == null) return;
		for (Playing p : map.values()) {
			if (!p.animId.equals(animId)) continue;
			stop(entity, p.channel);
			return;
		}
	}

	public static void stopAll(Entity entity) {
		Map<String, Playing> map = PLAYING.remove(entity.getUUID());
		if (map == null) return;
		for (String channel : map.keySet()) ServerNet.sendToTrackingAndSelf(entity, new Payloads.AnimStop(entity.getId(), channel));
	}

	/** Called when {@code player} starts seeing {@code entity}: replay animations that are still running. */
	public static void onStartTracking(Entity entity, ServerPlayer player) {
		Map<String, Playing> map = PLAYING.get(entity.getUUID());
		if (map == null) return;
		long now = entity.level().getGameTime();
		for (Playing p : map.values()) {
			AnimationDef def = AnimationRegistry.get(p.animId);
			if (def != null && !def.loop && !def.hold && now - p.startTick > def.length + def.blendOut) continue;
			ServerNet.send(player, new Payloads.AnimPlay(entity.getId(), p.animId, p.startTick, p.seed, p.targetId));
		}
	}

	public static void forget(Entity entity) {
		PLAYING.remove(entity.getUUID());
	}
}
