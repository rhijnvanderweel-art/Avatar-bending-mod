package com.avatarbending.bender;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/** Choosing and assigning elements (selection screen, /element, /max). */
public final class ElementService {
	private ElementService() {
	}

	/**
	 * First-time choice from the selection screen. Refused if the player already has an element (only /element can
	 * change it afterwards).
	 */
	public static boolean chooseFromScreen(ServerPlayer player, Element element) {
		if (Benders.data(player).hasElement()) {
			player.sendOverlayMessage(Component.translatable("message.avatarbending.already_chosen",
					Component.translatable(Benders.data(player).element().translationKey())));
			return false;
		}
		assign(player, element);
		return true;
	}

	/** Gives an element (wiping element-specific progress, keeping exp). Fire rolls blue fire. */
	public static void assign(ServerPlayer player, Element element) {
		AbilityRunner.endAll(new PlayerBender(player), com.avatarbending.ability.EndReason.ELEMENT_CHANGED);
		BenderData d = Benders.data(player);
		d.setElement(element);
		// the old element's sub hotbar is gone: back to the main bar (else every click went to an empty sub slot)
		RuntimeState r = Benders.runtime(player);
		r.setSubActive(false);
		r.setSubSlot(0);
		// avatar slots of a new avatar are announced again
		for (int slot = 1; slot <= BenderData.SLOTS; slot++) d.setStat("avatar_slot_notified_" + slot, 0);
		boolean blue = false;
		if (element == Element.FIRE) {
			// given up once, blue fire never comes back (decision 115)
			blue = d.stat(PlayerSettings.BLUE_FIRE_REFUSED) == 0 && player.getRandom().nextDouble() < BendingConfig.get().d("fire.blueFireChance");
			d.setBlueFire(blue);
		}
		Progression.checkUnlocks(player, false);
		Benders.syncData(player);
		Benders.refreshPublic(player);

		Achievements.fire(player, Achievements.CHOOSE_ELEMENT);
		if (element == Element.AVATAR) Achievements.fire(player, Achievements.CHOOSE_AVATAR);
		if (blue) announceBlueFire(player);
	}

	/** The rare blue flame: a toast, a sound and a chat line that says how to give it up (decision 115). */
	private static void announceBlueFire(ServerPlayer player) {
		Achievements.fire(player, Achievements.BLUE_FIRE);
		ServerNet.send(player, new Payloads.Unlock("notice", "blue_fire"));
		player.sendSystemMessage(Component.translatable("message.avatarbending.blue_fire"));
	}

	/** Forces blue fire on or off for a fire bender (debug). */
	public static void setBlueFire(ServerPlayer player, boolean blue) {
		BenderData d = Benders.data(player);
		d.setBlueFire(blue);
		Benders.syncData(player);
		Benders.refreshPublic(player);
		if (blue) announceBlueFire(player);
	}

	/**
	 * /max: every ability of the element unlocked and sub-bending learned. The avatar gets every slot chosen (main
	 * element where it has an option, otherwise air) and, by the rules, no sub-bending.
	 */
	public static void max(ServerPlayer player) {
		BenderData d = Benders.data(player);
		Element e = d.element();
		if (e == null) return;
		if (e == Element.AVATAR) {
			double top = Progression.avatarSlotThreshold(BenderData.SLOTS);
			d.setExp(Math.max(d.exp(), top));
			if (d.avatarChoice(1) == null) Progression.chooseAvatarSlot(player, 1, Element.AIR.id());
			Element main = d.mainElement();
			for (int slot = 2; slot <= BenderData.SLOTS; slot++) {
				if (d.avatarChoice(slot) != null) continue;
				AbilityDef pick = null;
				for (AbilityDef option : Abilities.avatarOptions(slot)) {
					if (option.element() == main) {
						pick = option;
						break;
					}
				}
				if (pick == null) pick = Abilities.avatarOptions(slot).getFirst();
				Progression.chooseAvatarSlot(player, slot, pick.id());
			}
		} else {
			double top = 0;
			for (AbilityDef def : Abilities.ofElement(e)) top = Math.max(top, Progression.threshold(e, def.number()));
			d.setExp(Math.max(d.exp(), top));
			Progression.checkUnlocks(player, false);
			if (e == Element.WATER) d.subElements().add(SubElement.BLOOD);
			if (e == Element.FIRE) {
				d.subElements().add(SubElement.LIGHTNING);
				Achievements.fire(player, Achievements.LIGHTNING_LEARNED);
			}
		}
		Benders.syncData(player);
		Benders.refreshPublic(player);
	}
}
