package com.avatarbending.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.sound.BendingSounds;

/**
 * What the characters and the tribe say, as chat lines ({@code <Iroh> ...}) to the players around, with a short voice
 * sound per speaker ({@code npc.<id>.voice}). Every line is a lang key {@code npc.avatarbending.<id>.<line>}.
 */
public final class NpcSpeech {
	private NpcSpeech() {
	}

	/** To everyone within {@code npc.speechRange}. */
	public static void say(BenderNpc npc, String key) {
		if (!(npc.level() instanceof ServerLevel level)) return;
		double r = BendingConfig.get().d("npc.speechRange");
		Component line = line(npc, key);
		for (ServerPlayer p : level.players()) {
			if (p.distanceToSqr(npc) <= r * r) p.sendSystemMessage(line);
		}
		BendingSounds.play(npc, "npc." + npc.variant().id() + ".voice");
	}

	/** To one player (an answer when they talk to it). */
	public static void sayTo(ServerPlayer p, BenderNpc npc, String key) {
		p.sendSystemMessage(line(npc, key));
		BendingSounds.play(npc, "npc." + npc.variant().id() + ".voice");
	}

	private static Component line(BenderNpc npc, String key) {
		return Component.translatable("chat.avatarbending.npc_says", npc.getDisplayName().copy().withStyle(ChatFormatting.GOLD),
				Component.translatable("npc.avatarbending." + key).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY);
	}
}
