package com.avatarbending.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.Progression;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.gui.Ui;

/** Texts shown about an ability in the skill tree info panel, tooltips and the hotbar tab. */
final class AbilityInfo {
	record Status(Component text, int color) {
	}

	private AbilityInfo() {
	}

	static Component name(AbilityDef def) {
		return Component.translatable(def.translationKey());
	}

	static Component description(AbilityDef def) {
		return Component.translatable(def.descriptionKey());
	}

	static boolean hasFullMoonVariant(AbilityDef def) {
		return def.element() == Element.WATER && def.sub() == null && !def.isPassive();
	}

	static boolean hasNoonVariant(AbilityDef def) {
		return def == Abilities.INFERNO_BLAST;
	}

	/** "Hold · Needs water · Permanent ..." */
	static Component tags(AbilityDef def) {
		List<String> keys = new ArrayList<>();
		keys.add(switch (def.activation()) {
			case TAP -> "tap";
			case HOLD -> "hold";
			case CHARGE -> "charge";
			case TOGGLE -> "toggle";
			case TRIGGER -> "trigger";
			case PASSIVE -> "passive";
		});
		if (def.isBase()) keys.add("base");
		if (def.permanent() && !def.isPassive()) keys.add("permanent");
		if (def.needsWater()) keys.add("water");
		if (def.waterskin() != AbilityDef.WaterskinUse.NONE) keys.add("waterskin");
		if (def.isSub()) keys.add("sub");
		if (hasFullMoonVariant(def)) keys.add("full_moon");
		if (hasNoonVariant(def)) keys.add("noon");
		MutableComponent out = Component.empty();
		for (int k = 0; k < keys.size(); k++) {
			if (k > 0) out.append(" · ");
			out.append(Component.translatable("ability.avatarbending.tag." + keys.get(k)));
		}
		return out;
	}

	/** The Avatar State: running (time left), ready, or the Minecraft days and hours until it is ready again. */
	static Status avatarState(BenderData d) {
		if (ClientState.publicState().avatarState()) {
			int secs = (int) Math.ceil(ClientState.cooldownSecondsLeft(com.avatarbending.net.ServerNetworking.AVATAR_STATE_TIMER));
			return new Status(Component.translatable("gui.avatarbending.avatar_state.active",
					String.format(Locale.ROOT, "%d:%02d", secs / 60, secs % 60)), 0xFF7FD4FF);
		}
		long left = d.avatarStateReadyAt() - ClientState.serverTime();
		if (left <= 0) return new Status(Component.translatable("gui.avatarbending.avatar_state.ready"), Ui.TEXT_GOOD);
		String time = (left / 24000 > 0 ? left / 24000 + "d " : "") + (left % 24000) / 1000 + "h";
		return new Status(Component.translatable("gui.avatarbending.avatar_state.cooldown", time), Ui.TEXT_BAD);
	}

	/** Unlock status of an ability for a single-element bender (the avatar tree builds its own). */
	static Status status(BenderData d, AbilityDef def) {
		if (def == Abilities.AVATAR_STATE) return avatarState(d);
		if (def.isPassive()) return new Status(Component.translatable("screen.avatarbending.status.always"), Ui.TEXT_GOOD);
		if (def.isSub()) return new Status(Component.translatable("screen.avatarbending.status.scroll"), Ui.TEXT_GOOD);
		if (d.isUnlocked(def.id())) {
			boolean inBar = d.layout().contains(def.id());
			return new Status(Component.translatable(inBar ? "screen.avatarbending.status.in_hotbar"
					: "screen.avatarbending.status.unlocked"), Ui.TEXT_GOOD);
		}
		double t = Progression.threshold(def.element(), def.number());
		return new Status(Component.translatable("screen.avatarbending.status.needs", fmt(t - d.exp()), fmt(t)), Ui.TEXT_BAD);
	}

	/** The last exp milestone at or below the current total (start of the exp bar). */
	static double previousThreshold(BenderData d) {
		Element e = d.element();
		if (e == null) return 0;
		double best = 0;
		if (e == Element.AVATAR) {
			for (int s = 1; s <= BenderData.SLOTS; s++) {
				double t = Progression.avatarSlotThreshold(s);
				if (t <= d.exp() && t > best) best = t;
			}
		} else {
			for (AbilityDef def : Abilities.ofElement(e)) {
				double t = Progression.threshold(e, def.number());
				if (t <= d.exp() && t > best && t < Double.MAX_VALUE) best = t;
			}
		}
		return best;
	}

	static String fmt(double v) {
		return String.format(Locale.ROOT, "%.0f", Math.max(0, Math.ceil(v)));
	}
}
