package com.avatarbending.npc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.Progression;
import com.avatarbending.bender.SubElement;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.registry.ModItems;
import com.avatarbending.sound.BendingSounds;

/**
 * Talking to Iroh at his tea camp (right click him while he is not fighting you and your evil meter is not high). The
 * conversation lines and choices live in the client's IrohDialogueScreen; the server sends which part to show
 * ({@code OpenScreen("iroh_dialogue", [part, band])}) and acts on the choices that come back ({@link Payloads.IrohChoice}):
 * <ul>
 * <li>{@code tea}: a cup of tea (a few seconds of Regeneration) and a word of advice;</li>
 * <li>{@code lightning}: he gives his lightning scroll to a calm fire bender who mastered fire and does not know
 * lightning yet, once: one scroll per Iroh, for whoever asks first (decision 103). Otherwise he says why not.
 * The avatar he teaches in person instead, without the scroll (decision 115): once they bend at least
 * {@code avatarLightningFireAbilities} fire abilities and defeated {@code avatarLightningSoldiers} Fire Nation
 * soldiers, with a calm heart.</li>
 * </ul>
 */
public final class IrohDialogue {
	/** The parts of the conversation. */
	public static final String GREET = "greet", TEA = "tea", GIFT = "gift", GIVEN_AWAY = "given_away", NOT_FIRE = "not_fire",
			NOT_MASTER = "not_master", KNOWN = "known", TROUBLED = "troubled", AVATAR_FIRE = "avatar_fire",
			AVATAR_SOLDIERS = "avatar_soldiers", AVATAR_TAUGHT = "avatar_taught";

	private static final Map<UUID, Integer> TALKING = new HashMap<>();

	private IrohDialogue() {
	}

	public static void open(ServerPlayer p, BenderNpc iroh) {
		TALKING.put(p.getUUID(), iroh.getId());
		iroh.getNavigation().stop();
		iroh.getLookControl().setLookAt(p);
		BendingSounds.play(iroh, "npc.iroh.voice");
		send(p, GREET);
	}

	private static void send(ServerPlayer p, String part) {
		String band = EvilMeter.band(p).name().toLowerCase(java.util.Locale.ROOT);
		ServerNet.send(p, new Payloads.OpenScreen("iroh_dialogue", List.of(part, band)));
	}

	public static void choose(ServerPlayer p, String choice) {
		Integer id = TALKING.get(p.getUUID());
		if (id == null) return;
		Entity e = p.level().getEntity(id);
		double range = BendingConfig.get().d("npc.characters.iroh.talkRange");
		if (!(e instanceof BenderNpc iroh) || iroh.variant() != NpcVariant.IROH || !iroh.isAlive() || iroh.getTarget() != null
				|| iroh.distanceToSqr(p) > range * range) {
			TALKING.remove(p.getUUID());
			return;
		}
		switch (choice) {
			case "tea" -> tea(p, iroh);
			case "lightning" -> send(p, lightning(p, iroh));
			case "close" -> TALKING.remove(p.getUUID());
			default -> {
			}
		}
	}

	private static void tea(ServerPlayer p, BenderNpc iroh) {
		p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, BendingConfig.get().i("npc.characters.iroh.teaRegenTicks"), 0));
		BendingSounds.play(p, "npc.iroh.tea");
		send(p, TEA);
	}

	/** The scroll, if this player may have it: decides and, for {@link #GIFT}, hands it over. */
	private static String lightning(ServerPlayer p, BenderNpc iroh) {
		BenderData d = Benders.data(p);
		if (d.element() == Element.AVATAR) return avatarLightning(p, d);
		if (iroh.scrollGiven()) return GIVEN_AWAY;
		if (d.element() != Element.FIRE) return NOT_FIRE;
		if (d.hasSub(SubElement.LIGHTNING)) return KNOWN;
		if (!Progression.isMaster(d)) return NOT_MASTER;
		if (EvilMeter.band(p) != EvilMeter.Band.CALM) return TROUBLED;
		iroh.giveScroll();
		ItemStack scroll = new ItemStack(ModItems.LIGHTNING_SCROLL);
		if (!p.getInventory().add(scroll)) p.spawnAtLocation(p.level(), scroll);
		BendingSounds.play(p, "npc.iroh.gift");
		return GIFT;
	}

	/** The avatar learns lightning from Iroh himself, if they are ready. */
	private static String avatarLightning(ServerPlayer p, BenderData d) {
		if (d.hasSub(SubElement.LIGHTNING)) return KNOWN;
		ConfigTree.Section c = BendingConfig.get().section("npc.characters.iroh");
		if (Progression.avatarFireAbilities(d) < c.i("avatarLightningFireAbilities")) return AVATAR_FIRE;
		if (d.stat(Progression.SOLDIERS_DEFEATED) < c.i("avatarLightningSoldiers")) return AVATAR_SOLDIERS;
		if (EvilMeter.band(p) != EvilMeter.Band.CALM) return TROUBLED;
		d.subElements().add(SubElement.LIGHTNING);
		Benders.syncData(p);
		Benders.refreshPublic(p);
		BendingSounds.play(p, "npc.iroh.gift");
		BendingSounds.play(p, "item.scroll_learn");
		Achievements.fire(p, Achievements.LIGHTNING_LEARNED);
		return AVATAR_TAUGHT;
	}

	public static void forget(UUID player) {
		TALKING.remove(player);
	}

	public static void clear() {
		TALKING.clear();
	}
}
