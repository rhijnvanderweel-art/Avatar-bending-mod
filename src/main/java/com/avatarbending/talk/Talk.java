package com.avatarbending.talk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/**
 * Conversations with a speaker's portrait (decisions 128 and 135): the server picks the lines and the answers the
 * player may give; the client's TalkScreen shows them letter by letter in a dialogue box with the speaker's portrait
 * ({@code OpenScreen("talk", [speaker, face, lines..., "|", options...])}, the lines and options being lang keys
 * {@code talk.avatarbending.<speaker>.<key>} and {@code ...option.<key>}). The answer comes back as {@link TalkChoice}
 * and goes to the speaker's own code, registered with {@link #speaker}.
 * <p>
 * A library of the extensions that talk (decision 138): a jar holds it only when it holds one of them, and its packet
 * exists only once a speaker is registered.
 */
public final class Talk {
	/** What a speaker does with the player's answer ("close" when they closed the screen). */
	@FunctionalInterface
	public interface Listener {
		void choose(ServerPlayer player, String choice);
	}

	private static final Map<String, Listener> SPEAKERS = new HashMap<>();
	private static boolean ready;

	private Talk() {
	}

	/** Registers a speaker's answers (during an extension's start-up); the first speaker registers the packet. */
	public static synchronized void speaker(String speaker, Listener listener) {
		if (!ready) {
			ready = true;
			PayloadTypeRegistry.serverboundPlay().register(TalkChoice.TYPE, TalkChoice.CODEC);
			ServerPlayNetworking.registerGlobalReceiver(TalkChoice.TYPE, (p, ctx) -> choose(ctx.player(), p.speaker(), p.choice()));
		}
		SPEAKERS.put(speaker, listener);
	}

	public static void open(ServerPlayer p, String speaker, List<String> lines, List<String> options) {
		open(p, speaker, "", lines, options);
	}

	/** {@code face}: which picture of the speaker to show (Koh's faces); empty for the usual one. */
	public static void open(ServerPlayer p, String speaker, String face, List<String> lines, List<String> options) {
		List<String> args = new ArrayList<>();
		args.add(speaker);
		args.add(face);
		args.addAll(lines);
		args.add("|");
		args.addAll(options);
		ServerNet.send(p, new Payloads.OpenScreen("talk", args));
	}

	/** The player's answer (or "close" when they closed the screen). */
	private static void choose(ServerPlayer p, String speaker, String choice) {
		Listener l = SPEAKERS.get(speaker);
		if (l != null) l.choose(p, choice);
	}
}
