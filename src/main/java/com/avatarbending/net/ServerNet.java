package com.avatarbending.net;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Sending helpers for server to client payloads. */
public final class ServerNet {
	private ServerNet() {
	}

	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		if (player != null && ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/** To every player that can see the entity, and the entity itself if it is a player. */
	public static void sendToTrackingAndSelf(Entity entity, CustomPacketPayload payload) {
		for (ServerPlayer p : PlayerLookup.tracking(entity)) send(p, payload);
		if (entity instanceof ServerPlayer self) send(self, payload);
	}

	public static void sendAround(ServerLevel level, Vec3 pos, double radius, CustomPacketPayload payload) {
		for (ServerPlayer p : PlayerLookup.around(level, pos, radius)) send(p, payload);
	}
}
