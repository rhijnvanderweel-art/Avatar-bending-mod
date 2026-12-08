package com.avatarbending.spirit;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/**
 * Conversations with the spirits of the spirit wilds (decision 128): Wan Shi Tong and Koh, and the white orb of the
 * Avatar trials (decision 135). The server picks the lines
 * and the answers the player may give; the client's TalkScreen shows them letter by letter in a dialogue box with the
 * speaker's portrait ({@code OpenScreen("talk", [speaker, face, lines..., "|", options...])}, the lines and options
 * being lang keys {@code talk.avatarbending.<speaker>.<key>} and {@code ...option.<key>}). The answer comes back as
 * {@link Payloads.TalkChoice} and goes to the speaker's own code.
 */
public final class Talk {
	private Talk() {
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
	public static void choose(ServerPlayer p, String speaker, String choice) {
		switch (speaker) {
			case "wan_shi_tong" -> com.avatarbending.spirit.library.Library.choose(p, choice);
			case "koh" -> com.avatarbending.spirit.koh.KohTalk.choose(p, choice);
			case "trial_orb" -> com.avatarbending.trials.Trials.choose(p, choice);
			default -> {
			}
		}
	}
}
