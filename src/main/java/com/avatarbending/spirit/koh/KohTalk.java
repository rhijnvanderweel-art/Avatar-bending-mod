package com.avatarbending.spirit.koh;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.talk.Talk;
import com.avatarbending.spirit.library.Library;

/**
 * What Koh says (decision 128): his lines in the chat while he stalks someone ({@code npc.avatarbending.koh.*}), and
 * the questions he answers when right-clicked while he talks to them (the talk screen, {@code talk.avatarbending.koh.*}):
 * <ul>
 * <li>where the nearest of Wan Shi Tong's libraries is: he gives its coordinates;</li>
 * <li>to an avatar only: about Tui and La, the moon and the ocean. He talks about them, and at the end, if they asked
 * him for it, he gives them the key secret of reaching them: without it nobody gets to Tui and La in the Spirit World
 * ({@link #knowsSecret}).</li>
 * </ul>
 */
public final class KohTalk {
	/** Bender stat: 1 once Koh has told this avatar the secret of reaching Tui and La. */
	public static final String SECRET = "koh.secret";
	/** Who has asked Koh what: the entity id and how far they got (0 asked, 1 heard about Tui and La). */
	private record Asking(int koh, int step) {
	}

	private static final Map<UUID, Asking> ASKING = new HashMap<>();

	private KohTalk() {
	}

	public static boolean knowsSecret(ServerPlayer p) {
		return Benders.data(p).stat(SECRET) > 0;
	}

	private static Component line(Koh koh, String key) {
		return Component.translatable("chat.avatarbending.npc_says", koh.getDisplayName().copy().withStyle(ChatFormatting.DARK_RED),
				Component.translatable("npc.avatarbending.koh." + key).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)).withStyle(ChatFormatting.DARK_GRAY);
	}

	public static void sayTo(ServerPlayer p, Koh koh, String key) {
		p.sendSystemMessage(line(koh, key));
		BendingSounds.play(koh, "koh.voice");
	}

	public static void sayNear(ServerLevel level, Koh koh, String key) {
		Component l = line(koh, key);
		for (ServerPlayer p : level.players()) {
			if (p.distanceToSqr(koh) < 64 * 64) p.sendSystemMessage(l);
		}
		BendingSounds.play(koh, "koh.voice");
	}

	/** Right-clicked while he talks to them: what would they ask? */
	static void open(ServerLevel level, ServerPlayer p, Koh koh) {
		ASKING.put(p.getUUID(), new Asking(koh.getId(), 0));
		koh.encounter().pause(true);
		List<String> options = new ArrayList<>(List.of("library"));
		if (Benders.data(p).element() == Element.AVATAR) options.add("tui_la");
		options.add("nothing");
		Talk.open(p, "koh", koh.faceName(), List.of("ask_1"), options);
	}

	/** Their answer from the talk screen. */
	public static void choose(ServerPlayer p, String choice) {
		Asking asking = ASKING.remove(p.getUUID());
		if (asking == null || !(p.level() instanceof ServerLevel level) || !(level.getEntity(asking.koh()) instanceof Koh koh)) return;
		switch (choice) {
			case "library" -> {
				BlockPos lib = nearestLibrary(level, p);
				ASKING.put(p.getUUID(), new Asking(koh.getId(), 0));
				if (lib == null) Talk.open(p, "koh", koh.faceName(), List.of("library_none"), List.of("leave"));
				else Talk.open(p, "koh", koh.faceName(), List.of("library_1;" + lib.getX() + "," + lib.getZ(), "library_2"), List.of("leave"));
			}
			case "tui_la" -> {
				if (Benders.data(p).element() != Element.AVATAR) {
					koh.encounter().pause(false);
					return;
				}
				ASKING.put(p.getUUID(), new Asking(koh.getId(), 1));
				Talk.open(p, "koh", koh.faceName(), List.of("tui_la_1", "tui_la_2", "tui_la_3", "tui_la_4", "tui_la_5", "tui_la_6"),
						List.of("secret", "leave"));
			}
			case "secret" -> {
				if (asking.step() != 1) {
					koh.encounter().pause(false);
					return;
				}
				Benders.data(p).setStat(SECRET, 1);
				Benders.syncData(p);
				Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.KOH_SECRET);
				BendingSounds.play(p, "koh.secret", 1f);
				ASKING.put(p.getUUID(), new Asking(koh.getId(), 2));
				Talk.open(p, "koh", koh.faceName(), List.of("secret_1", "secret_2", "secret_3"), List.of("leave"));
			}
			default -> koh.encounter().pause(false);
		}
	}

	/** The nearest of Wan Shi Tong's libraries to {@code p}, searched in the spirit wilds (null if none is found). */
	private static BlockPos nearestLibrary(ServerLevel level, ServerPlayer p) {
		var holder = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(Library.STRUCTURE);
		if (holder.isEmpty()) return null;
		return level.findNearestMapStructure(HolderSet.direct(holder.get()), p.blockPosition(), 100, false);
	}

	/** The client's answer to one of his keys. */
	public static void answer(ServerPlayer p, int id, boolean hit) {
		if (!(p.level() instanceof ServerLevel level)) return;
		for (Koh koh : level.getEntitiesOfClass(Koh.class, p.getBoundingBox().inflate(64))) {
			if (koh.encounter().talkingTo(p)) koh.encounter().answer(level, p, id, hit);
		}
	}

	public static void forget(ServerPlayer p) {
		ASKING.remove(p.getUUID());
	}
}
