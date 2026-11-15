package com.avatarbending.client.input;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.SpawnEggItem;

import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.KeyBindings;
import com.avatarbending.bender.PlayerSettings;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.hud.Feedback;
import com.avatarbending.client.screen.ScreenOpener;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;
import net.minecraft.network.chat.Component;

/**
 * Turns keyboard and mouse input into ability intents while fighting mode is on. The server decides what each
 * click does; the client only sends which slot is selected and when buttons go down and up.
 * <p>
 * Two schemes (decision 115, chosen after picking an element and in the settings tab):
 * <ul>
 * <li>keys (new): an ability key (1-7, 8-9 for sub-bending) uses its slot at once, held like the right button would
 * be; the mouse buttons only bend with an empty hand (for the abilities that strike with clicks), and the wheel
 * scrolls the item hotbar as usual;</li>
 * <li>scroll (old): the keys and the wheel select a slot and the right button uses it.</li>
 * </ul>
 */
public final class FightingInput {
	/** Abilities that, while running, take over the left mouse button (no vanilla attack/mining). */
	private static final Set<String> CAPTURES_LEFT_CLICK = Set.of("water.water_whip", "fire.fire_daggers",
			"earth.stone_fists", "earth.boulder_throw", "earth.stone_wall");

	private static final Map<String, Boolean> KEY_STATE = new HashMap<>();
	/** Keys scheme: the ability key held right now (its binding), and since when. */
	private static String heldKey;
	private static boolean schemeAsked;
	private static long heldKeySince = -1;
	private static boolean useDown;
	private static long useDownSince = -1;
	private static boolean attackDown;
	private static boolean sneakDown;
	private static boolean jumpDown;
	private static long lastJumpPress = -1000;

	private FightingInput() {
	}

	public static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) return;
		while (Keys.FIGHTING_MODE.consumeClick()) toggleFighting();
		while (Keys.SKILL_TREE.consumeClick()) ScreenOpener.openSkillTree();
		while (Keys.CHOOSE_ELEMENT.consumeClick()) ScreenOpener.openElementSelect(false);

		BenderData data = ClientState.data();
		// right after the first element choice: how should the fighting hotbar work? (asked once, decision 115)
		if (!schemeAsked && data != null && data.hasElement() && data.stat(PlayerSettings.HOTBAR_CHOSEN) == 0 && mc.gui.screen() == null) {
			schemeAsked = true;
			mc.gui.setScreen(new com.avatarbending.client.screen.HotbarSchemeScreen());
		}
		boolean active = ClientState.fighting && mc.gui.screen() == null && !player.isSpectator();
		boolean keysScheme = data != null && PlayerSettings.numberKeys(data);
		// presses of the ability keys outside the keys scheme's own reading must not pile up for later
		if (!active || !keysScheme) Keys.drainFightingClicks();
		if (!active) {
			releaseAll();
			return;
		}
		if (data == null) return;
		Keys.migrate(data);

		if (keysScheme) {
			abilityKeys(mc, player, data);
		} else {
			for (int i = 0; i < BenderData.SLOTS; i++) {
				if (pressed(Keys.keyName(KeyBindings.SLOT_BINDINGS.get(i)))) selectSlot(i);
			}
			for (int k = 0; k < 2; k++) {
				if (pressed(Keys.keyName(KeyBindings.SUB_BINDINGS.get(k)))) setSub(true, k);
			}
			if (pressed(Keys.keyName(KeyBindings.SUB_UP))) setSub(true, ClientState.subSlot);
			if (pressed(Keys.keyName(KeyBindings.SUB_DOWN))) setSub(false, 0);
			if (pressed(Keys.keyName(KeyBindings.SUB_LEFT)) && ClientState.subActive) setSub(true, 0);
			if (pressed(Keys.keyName(KeyBindings.SUB_RIGHT)) && ClientState.subActive) setSub(true, 1);
		}

		// keys scheme: the mouse only bends with an empty hand, so items in hand work as usual
		// (a Koizilla has no use for items: its mouse always bends, decision 126)
		boolean koi = com.avatarbending.client.koizilla.KoizillaClient.form() != 0;
		boolean mouseBends = !keysScheme || koi || player.getMainHandItem().isEmpty();
		// scroll scheme (decision 121): bending comes first, whatever is in either hand (food, a shield, a bow...)
		boolean use = mouseBends && mc.options.keyUse.isDown() && (!keysScheme || koi || !hasOwnUse(player.getMainHandItem()));
		if (use != useDown) {
			useDown = use;
			useDownSince = use ? mc.level.getGameTime() : -1;
			send(use ? InputAction.RIGHT_PRESS : InputAction.RIGHT_RELEASE, player.isShiftKeyDown());
		}
		boolean attack = mouseBends && mc.options.keyAttack.isDown();
		if (attack != attackDown) {
			attackDown = attack;
			send(attack ? InputAction.LEFT_PRESS : InputAction.LEFT_RELEASE, player.isShiftKeyDown());
		}
		boolean sneak = mc.options.keyShift.isDown();
		if (sneak && !sneakDown) send(InputAction.SNEAK, true);
		sneakDown = sneak;
		boolean jump = mc.options.keyJump.isDown();
		if (jump && !jumpDown) {
			long now = mc.level.getGameTime();
			if (now - lastJumpPress <= BendingConfig.get().i("input.doubleJumpWindowTicks")) {
				send(InputAction.DOUBLE_JUMP, player.isShiftKeyDown());
				lastJumpPress = -1000;
			} else {
				send(InputAction.JUMP, player.isShiftKeyDown());
				lastJumpPress = now;
			}
		}
		jumpDown = jump;
	}

	/**
	 * Keys scheme: pressing an ability key selects its slot and presses it, releasing the key releases it, so taps,
	 * holds, charges and toggles work like the right button did. A tap shorter than a tick still counts.
	 */
	private static void abilityKeys(Minecraft mc, LocalPlayer player, BenderData data) {
		if (heldKey != null && !isDown(Keys.keyName(heldKey))) releaseKey();
		for (String binding : KeyBindings.SLOT_BINDINGS) {
			var mapping = Keys.fighting(binding);
			boolean clicked = mapping != null && mapping.consumeClick();
			while (mapping != null && mapping.consumeClick()) {
			}
			if (!pressed(Keys.keyName(binding)) && !clicked) continue;
			if (binding.equals(heldKey)) continue;
			releaseKey();
			selectSlot(KeyBindings.SLOT_BINDINGS.indexOf(binding));
			pressKey(mc, player, binding);
		}
		for (int k = 0; k < 2; k++) {
			String binding = KeyBindings.SUB_BINDINGS.get(k);
			var mapping = Keys.fighting(binding);
			boolean clicked = mapping != null && mapping.consumeClick();
			while (mapping != null && mapping.consumeClick()) {
			}
			if (!pressed(Keys.keyName(binding)) && !clicked) continue;
			if (binding.equals(heldKey) || data.subElements().isEmpty()) continue;
			releaseKey();
			setSub(true, k);
			pressKey(mc, player, binding);
		}
	}

	private static void pressKey(Minecraft mc, LocalPlayer player, String binding) {
		send(InputAction.RIGHT_PRESS, player.isShiftKeyDown());
		if (isDown(Keys.keyName(binding))) {
			heldKey = binding;
			heldKeySince = mc.level.getGameTime();
		} else {
			// tapped and let go within the same tick
			send(InputAction.RIGHT_RELEASE, player.isShiftKeyDown());
		}
	}

	private static void releaseKey() {
		if (heldKey == null) return;
		heldKey = null;
		heldKeySince = -1;
		send(InputAction.RIGHT_RELEASE, false);
	}

	/** Ticks the right button (or, in the keys scheme, the ability key) has been held (charge meter), or -1. */
	public static int rightHeldTicks() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return -1;
		if (heldKey != null && heldKeySince >= 0) return (int) (mc.level.getGameTime() - heldKeySince);
		if (!useDown || useDownSince < 0) return -1;
		return (int) (mc.level.getGameTime() - useDownSince);
	}

	/**
	 * Items with their own right-click use keep working in fighting mode: those with a use animation (food, shield,
	 * bow ...) and those used at once (thrown pearls, snowballs and potions, rods, buckets, flint and steel, eyes of
	 * ender, spawn eggs, the mod's scrolls).
	 */
	public static boolean hasOwnUse(ItemStack stack) {
		if (stack.isEmpty()) return false;
		if (stack.getUseAnimation() != ItemUseAnimation.NONE) return true;
		Item item = stack.getItem();
		return item instanceof ProjectileItem || item instanceof FishingRodItem || item instanceof BucketItem
				|| item instanceof FlintAndSteelItem || item instanceof EnderEyeItem || item instanceof SpawnEggItem
				|| item instanceof com.avatarbending.item.ScrollItem;
	}

	/** Disconnected: forget held buttons and keys without telling a server that is gone. */
	public static void reset() {
		useDown = false;
		attackDown = false;
		useDownSince = -1;
		heldKey = null;
		heldKeySince = -1;
		schemeAsked = false;
		KEY_STATE.clear();
	}

	/**
	 * True while vanilla right-click use should be suppressed: always in the scroll scheme (right click bends, held
	 * items wait until fighting mode is off; decision 121), in the keys scheme only with an empty hand.
	 */
	public static boolean blocksUse(Minecraft mc) {
		if (!ClientState.fighting || mc.player == null || mc.gui.screen() != null) return false;
		if (!keysScheme() || com.avatarbending.client.koizilla.KoizillaClient.form() != 0) return true;
		if (!mc.player.getMainHandItem().isEmpty()) return false;
		return !hasOwnUse(mc.player.getMainHandItem());
	}

	/** True while vanilla attacking/mining should be suppressed (a running ability uses the left button). */
	public static boolean blocksAttack(Minecraft mc) {
		if (!ClientState.fighting || mc.player == null) return false;
		if (com.avatarbending.client.koizilla.KoizillaClient.form() != 0) return true; // the giant's fists, never the player's own hand
		if (keysScheme() && !mc.player.getMainHandItem().isEmpty()) return false;
		for (String id : CAPTURES_LEFT_CLICK) {
			if (ClientState.publicState().visual(id) != 0) return true;
		}
		return false;
	}

	/** True if this player bends with the ability keys (new scheme). */
	public static boolean keysScheme() {
		BenderData data = ClientState.data();
		return data != null && PlayerSettings.numberKeys(data);
	}

	/**
	 * Mouse wheel in fighting mode: in the old scheme it cycles ability slots (Alt + wheel still changes the held item);
	 * in the keys scheme it is vanilla's again, the item hotbar.
	 */
	public static boolean onScroll(int direction) {
		if (!ClientState.fighting || isDown("key.keyboard.left.alt") || isDown("key.keyboard.right.alt")) return false;
		// a running Vortex Beam takes the wheel in either scheme (decision 121): the wheel moves its catch along the beam
		if (ClientState.publicState().visual("air.vortex_beam") != 0) {
			Minecraft mc = Minecraft.getInstance();
			// vanilla's wheel steps one slot to the right for "down"; away from you is the wheel rolled up
			send(direction < 0 ? InputAction.SCROLL_UP : InputAction.SCROLL_DOWN, mc.player != null && mc.player.isShiftKeyDown());
			return true;
		}
		// the Koizilla's water form (decision 128): the wheel makes the water bigger (away from you) or smaller
		if (com.avatarbending.client.koizilla.KoizillaClient.form() != 0 && ClientState.publicState().visual(com.avatarbending.ability.koizilla.Koizilla.WATER) == 1) {
			Minecraft mc = Minecraft.getInstance();
			send(direction < 0 ? InputAction.SCROLL_UP : InputAction.SCROLL_DOWN, mc.player != null && mc.player.isShiftKeyDown());
			return true;
		}
		// a Koizilla cannot change the item in its hand (decision 126): the wheel only walks its moves (scroll scheme)
		if (com.avatarbending.client.koizilla.KoizillaClient.form() != 0) {
			if (!keysScheme()) selectSlot(Math.floorMod((ClientState.subActive ? 0 : ClientState.slot) + direction, com.avatarbending.ability.Abilities.koizillaMoves().size()));
			return true;
		}
		if (keysScheme()) return false;
		if (ClientState.subActive) {
			setSub(true, ClientState.subSlot == 0 ? 1 : 0);
		} else {
			selectSlot(Math.floorMod(ClientState.slot + direction, BenderData.SLOTS));
		}
		return true;
	}

	public static void toggleFighting() {
		BenderData data = ClientState.data();
		if (data == null || !data.hasElement()) {
			Feedback.overlay(Component.translatable("message.avatarbending.choose_first"));
			ClientSounds.ui("fail.generic");
			return;
		}
		boolean on = !ClientState.fighting;
		ClientState.fighting = on;
		ClientSounds.ui(on ? "ui.fighting_on" : "ui.fighting_off");
		ClientPlayNetworking.send(new Payloads.FightingMode(on));
		if (!on) releaseAll();
	}

	private static void selectSlot(int slot) {
		if (ClientState.slot == slot && !ClientState.subActive) return;
		ClientState.slot = slot;
		ClientState.subActive = false;
		ClientSounds.ui("ui.slot");
		ClientPlayNetworking.send(new Payloads.SelectSlot(false, slot));
	}

	private static void setSub(boolean active, int subSlot) {
		BenderData data = ClientState.data();
		if (active && (data == null || data.subElements().isEmpty())) return;
		if (ClientState.subActive == active && ClientState.subSlot == subSlot) return;
		ClientState.subActive = active;
		ClientState.subSlot = subSlot;
		ClientSounds.ui("ui.sub_switch");
		ClientPlayNetworking.send(new Payloads.SelectSlot(active, active ? subSlot : ClientState.slot));
	}

	private static void send(InputAction action, boolean sneaking) {
		int slot = ClientState.subActive ? ClientState.subSlot : ClientState.slot;
		ClientPlayNetworking.send(new Payloads.AbilityInput(action.ordinal(), ClientState.subActive, slot, sneaking));
	}

	/** Sends releases for anything held (screen opened, fighting mode off, focus lost). */
	private static void releaseAll() {
		releaseKey();
		if (useDown) {
			useDown = false;
			useDownSince = -1;
			send(InputAction.RIGHT_RELEASE, false);
		}
		if (attackDown) {
			attackDown = false;
			send(InputAction.LEFT_RELEASE, false);
		}
		KEY_STATE.clear();
	}

	private static boolean isDown(String keyName) {
		InputConstants.Key key = key(keyName);
		return key != InputConstants.UNKNOWN && InputConstants.isKeyDown(key.getValue());
	}

	/** Vanilla throws on a name it does not know (a hand-edited or old save): treat it as unbound. */
	public static InputConstants.Key key(String keyName) {
		try {
			return InputConstants.getKey(keyName);
		} catch (IllegalArgumentException e) {
			return InputConstants.UNKNOWN;
		}
	}

	/** Rising edge of a named keyboard key. */
	private static boolean pressed(String keyName) {
		boolean down = isDown(keyName);
		Boolean before = KEY_STATE.put(keyName, down);
		return down && (before == null || !before);
	}
}
