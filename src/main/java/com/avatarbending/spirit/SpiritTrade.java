package com.avatarbending.spirit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.avatar.AvatarMoves;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Advantage;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.SubElement;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.SpiritFish;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;

/**
 * Talking to Tui and La in the Spirit World. Right click a spirit fish and the dialogue opens (the text and options
 * live in SpiritDialogueScreen); the server tells the client which conversation to show:
 * <ul>
 * <li>{@code not_avatar}: only the Avatar may bargain with the spirits.</li>
 * <li>{@code known}: the avatar already bloodbends.</li>
 * <li>{@code nothing}: the avatar has no extra advantage, so there is nothing to give (decision: then there is no
 * trade; see PLAN.md).</li>
 * <li>{@code offer}: bloodbending in exchange for every learned extra advantage (moon and/or sun). The main
 * element's own advantage and the passives are never taken: they are not stored as learned advantages at all.</li>
 * </ul>
 * On an avatar's first talk the state carries the {@link #POTENTIAL} prefix: Tui and La teach them water's full potential
 * (decision 115) before the usual conversation.
 * Choices come back as {@link Payloads.SpiritChoice}; the server checks the player is still in the Spirit World and
 * near the fish before doing anything.
 */
public final class SpiritTrade {
	public static final String NOT_AVATAR = "not_avatar", KNOWN = "known", NOTHING = "nothing", OFFER = "offer", DONE = "done";
	/** Prefix on the state: the spirits first teach the avatar water's full potential, then talk as usual. */
	public static final String POTENTIAL = "potential_";

	/** Which fish each player is talking to (entity id), so a choice can be checked against it. */
	private static final Map<UUID, Integer> TALKING = new HashMap<>();

	private SpiritTrade() {
	}

	public static String state(ServerPlayer p) {
		BenderData d = Benders.data(p);
		if (d.element() != Element.AVATAR) return NOT_AVATAR;
		if (d.hasSub(SubElement.BLOOD)) return KNOWN;
		if (d.learnedAdvantages().isEmpty()) return NOTHING;
		return OFFER;
	}

	public static void open(ServerPlayer p, SpiritFish fish) {
		if (!SpiritWorld.in(p)) return;
		TALKING.put(p.getUUID(), fish.getId());
		List<String> args = new ArrayList<>();
		args.add(String.valueOf(fish.variant()));
		// an avatar's first visit: the moon and the ocean give them water's full potential first (decision 115)
		args.add(AvatarMoves.teach(p, Element.WATER) ? POTENTIAL + state(p) : state(p));
		for (Advantage a : Benders.data(p).learnedAdvantages()) args.add(a.id());
		ServerNet.send(p, new Payloads.OpenScreen("spirit_dialogue", args));
	}

	/**
	 * The fish swimming in the pond at {@code pos} (decision 121: right clicking the pond speaks with them too, since a
	 * fish swimming its circle is a small, moving target), or null if none is within reach.
	 */
	public static SpiritFish fishAt(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
		SpiritFish best = null;
		double bestD = 10 * 10;
		for (SpiritFish f : level.getEntitiesOfClass(SpiritFish.class, new net.minecraft.world.phys.AABB(pos).inflate(10))) {
			double d = f.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos));
			if (d < bestD) {
				bestD = d;
				best = f;
			}
		}
		return best;
	}

	/** A right click on a spirit pond: the nearest fish answers (the spirits speak, the oasis fish are named). */
	public static boolean atPond(ServerPlayer p, net.minecraft.core.BlockPos pos) {
		SpiritFish fish = fishAt(p.level(), pos);
		if (fish == null) return false;
		if (fish.spirit()) open(p, fish);
		else p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(
				"message.avatarbending.spirit.fish_" + (fish.variant() == SpiritFish.LA ? "la" : "tui")));
		return true;
	}

	public static void choose(ServerPlayer p, String choice) {
		Integer fishId = TALKING.get(p.getUUID());
		if (fishId == null || !SpiritWorld.in(p)) return;
		Entity fish = p.level().getEntity(fishId);
		// measured from the pond's middle: the fish keeps swimming its circle while the lines play
		double range = BendingConfig.get().d("spirit.talkRange") + BendingConfig.get().d("spirit.fishOrbitRadius");
		if (!(fish instanceof SpiritFish f) || f.pondCenter().distanceToSqr(p.position()) > range * range) return;
		switch (choice) {
			case "trade" -> trade(p, f);
			case "leave" -> {
				TALKING.remove(p.getUUID());
				SpiritWorld.leave(p);
			}
			case "close" -> TALKING.remove(p.getUUID());
			default -> {
			}
		}
	}

	private static void trade(ServerPlayer p, SpiritFish fish) {
		if (!OFFER.equals(state(p))) {
			// the client waits for an answer: tell it how things stand now
			ServerNet.send(p, new Payloads.OpenScreen("spirit_dialogue", List.of(String.valueOf(fish.variant()), state(p))));
			return;
		}
		BenderData d = Benders.data(p);
		d.learnedAdvantages().clear();
		// the trade is final: the extra advantage cannot be learned again afterwards
		d.setStat(BenderData.EXTRA_TRADED, 1);
		d.subElements().add(SubElement.BLOOD);
		Benders.syncData(p);
		Benders.refreshPublic(p);
		BendingSounds.play(p, "spirit.trade");
		Vec3 mid = fish.position().add(p.position()).scale(0.5).add(0, 1, 0);
		Fx.send(p.level(), "spirit.trade", mid, p.position().subtract(fish.position()), 1f, 0xB0182A);
		Achievements.fire(p, Achievements.FAIR_TRADE);
		ServerNet.send(p, new Payloads.OpenScreen("spirit_dialogue", List.of(String.valueOf(fish.variant()), DONE)));
	}

	public static void forget(UUID player) {
		TALKING.remove(player);
	}

	public static void clear() {
		TALKING.clear();
	}
}
