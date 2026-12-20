package com.avatarbending.client.hud;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Element;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.gui.Sprites;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.sound.ModSounds;

/** Sounds, action-bar hints and toasts for things the server tells the local player. */
public final class Feedback {
	private static boolean lowWarned;
	private static Set<String> lastCooldowns = new HashSet<>();

	private Feedback() {
	}

	public static void onFail(String reason, String abilityId) {
		String sound = "fail." + (reason.contains(".") ? reason.substring(0, reason.indexOf('.')) : reason);
		ClientSounds.ui(ModSounds.exists(sound) ? sound : "fail.generic");
		Component name = abilityId.isEmpty() ? Component.empty() : abilityName(abilityId);
		overlay(Component.translatable("message.avatarbending.fail." + reason, name));
	}

	public static void onUnlock(String kind, String id) {
		if (kind.equals("power") || kind.equals("notice")) {
			notice(id);
			return;
		}
		ClientSounds.ui("ui.unlock");
		ClientSounds.ui("ui.unlock_level");
		UnlockToast toast;
		if (kind.equals("avatar_slot")) {
			toast = new UnlockToast(Component.translatable("toast.avatarbending.avatar_slot.title"),
					Component.translatable("toast.avatarbending.avatar_slot.body", id),
					Sprites.elementSmall(Element.AVATAR), Element.AVATAR.color());
		} else {
			AbilityDef def = Abilities.byId(id);
			toast = new UnlockToast(Component.translatable("toast.avatarbending.unlock.title"), abilityName(id),
					def == null ? Sprites.elementSmall(Element.AVATAR) : Sprites.ability(def),
					def == null ? Element.AVATAR.color() : def.element().color());
		}
		Minecraft.getInstance().gui.toastManager().addToast(toast);
	}

	/** The icon and colour of a notice an extension sends (decision 138). */
	private record NoticeStyle(Element icon, int accent) {
	}

	private static final java.util.Map<String, NoticeStyle> NOTICES = new java.util.concurrent.ConcurrentHashMap<>();

	/** Registers the look of a notice an extension sends ({@code Unlock("notice", id)}; its toast's lang keys and sound). */
	public static void noticeStyle(String id, Element icon, int accent) {
		NOTICES.put(id, new NoticeStyle(icon, accent));
	}

	/**
	 * A one-off notice with its own toast and sound (decision 115): {@code full_moon} and {@code high_noon} when a
	 * bender's abilities reach full power, {@code blue_fire} when a new fire bender's flames turn out blue.
	 */
	private static void notice(String id) {
		NoticeStyle style = NOTICES.get(id);
		Element icon = style != null ? style.icon() : switch (id) {
			case "full_moon" -> Element.WATER;
			default -> Element.FIRE;
		};
		int accent = style != null ? style.accent() : switch (id) {
			case "full_moon" -> 0xBFD8FF;
			case "high_noon" -> 0xFFC23A;
			default -> 0x3F8CF0;
		};
		ClientSounds.ui("status." + id);
		ClientSounds.ui("ui.unlock_level", 0.8f);
		Minecraft.getInstance().gui.toastManager().addToast(new UnlockToast(Component.translatable("toast.avatarbending." + id + ".title"),
				Component.translatable("toast.avatarbending." + id + ".body"), Sprites.elementSmall(icon), accent));
	}

	public static void onStaminaChanged(float before, float now, float max) {
		float low = BendingConfig.get().f("stamina.lowThreshold") * max;
		if (before >= 0 && before > 0.5f && now <= 0.5f) {
			ClientSounds.ui("status.stamina_empty");
			lowWarned = true;
		} else if (!lowWarned && before > low && now <= low && ClientState.fighting) {
			ClientSounds.ui("status.stamina_low");
			lowWarned = true;
		}
		if (now > low) lowWarned = false;
	}

	/** Plays the "ready" ding when a cooldown of an ability in the hotbar disappears. */
	public static void onCooldownsChanged(Set<String> active) {
		if (ClientState.fighting) {
			for (String id : lastCooldowns) {
				if (!active.contains(id) && !id.equals(com.avatarbending.net.ServerNetworking.AVATAR_STATE_TIMER)) {
					ClientSounds.ui("status.cooldown_ready");
					break;
				}
			}
		}
		lastCooldowns = new HashSet<>(active);
	}

	public static Component abilityName(String abilityId) {
		AbilityDef def = Abilities.byId(abilityId);
		return def == null ? Component.literal(abilityId) : Component.translatable(def.translationKey());
	}

	public static void overlay(Component text) {
		Minecraft.getInstance().gui.hud.setOverlayMessage(text, false);
	}
}
