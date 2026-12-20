package com.avatarbending.client.talk;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import net.minecraft.client.Minecraft;

import com.avatarbending.client.screen.ScreenOpener;
import com.avatarbending.client.screen.TalkScreen;

/**
 * The client side of the conversations library ({@link com.avatarbending.talk.Talk}, decision 138): the extensions that
 * talk register their speakers' voices here (the pitch of the blip each letter makes), and the first one opens the
 * {@code "talk"} screen to the server's packets. A jar without a speaker holds none of it.
 */
public final class TalkClient {
	/** A speaker's blip: {@code base} plus up to {@code spread} more, chosen again for each letter. */
	private record Voice(float base, float spread) {
	}

	private static final Map<String, Voice> VOICES = new HashMap<>();
	private static boolean ready;

	private TalkClient() {
	}

	/** Registers a speaker's voice (during a client extension's start-up). */
	public static synchronized void speaker(String speaker, float base, float spread) {
		if (!ready) {
			ready = true;
			ScreenOpener.register("talk", args -> Minecraft.getInstance().gui.setScreen(new TalkScreen(args)));
		}
		VOICES.put(speaker, new Voice(base, spread));
	}

	/** The pitch of a speaker's next blip (an unknown speaker speaks at 0.62). */
	public static float pitch(String speaker, Random random) {
		Voice v = VOICES.get(speaker);
		if (v == null) return 0.62f;
		return v.base() + (v.spread() > 0 ? random.nextFloat() * v.spread() : 0f);
	}
}
