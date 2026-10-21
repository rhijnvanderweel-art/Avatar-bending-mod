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
 */
public final class FightingInput {
	/** Abilities that, while running, take over the left mouse button (no vanilla attack/mining). */
	private static final Set<String> CAPTURES_LEFT_CLICK = Set.of("water.water_whip", "fire.fire_daggers",
			"earth.stone_fists", "earth.boulder_throw", "earth.stone_wall");

	private static final Map<String, Boolean> KEY_STATE = new HashMap<>();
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

		boolean active = ClientState.fighting && mc.gui.screen() == null && !player.isSpectator();
		if (!active) {
			releaseAll();
			return;
		}
		BenderData data = ClientState.data();
		if (data == null) return;

		for (int i = 0; i < BenderData.SLOTS; i++) {
			if (pressed(KeyBindings.keyOf(data, KeyBindings.SLOT_BINDINGS.get(i)))) selectSlot(i);
		}
		if (pressed(KeyBindings.keyOf(data, KeyBindings.SUB_UP))) setSub(true, ClientState.subSlot);
		if (pressed(KeyBindings.keyOf(data, KeyBindings.SUB_DOWN))) setSub(false, 0);
		if (pressed(KeyBindings.keyOf(data, KeyBindings.SUB_LEFT)) && ClientState.subActive) setSub(true, 0);
		if (pressed(KeyBindings.keyOf(data, KeyBindings.SUB_RIGHT)) && ClientState.subActive) setSub(true, 1);

		boolean use = mc.options.keyUse.isDown() && !hasOwnUse(player.getMainHandItem());
		if (use != useDown) {
			useDown = use;
			useDownSince = use ? mc.level.getGameTime() : -1;
			send(use ? InputAction.RIGHT_PRESS : InputAction.RIGHT_RELEASE, player.isShiftKeyDown());
		}
		boolean attack = mc.options.keyAttack.isDown();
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

	/** Ticks the right button has been held for an ability (charge meter), or -1 when it is up. */
	public static int rightHeldTicks() {
		Minecraft mc = Minecraft.getInstance();
		if (!useDown || useDownSince < 0 || mc.level == null) return -1;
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
		KEY_STATE.clear();
	}

	/** True while vanilla right-click use should be suppressed. */
	public static boolean blocksUse(Minecraft mc) {
		return ClientState.fighting && mc.player != null && mc.gui.screen() == null && !hasOwnUse(mc.player.getMainHandItem());
	}

	/** True while vanilla attacking/mining should be suppressed (a running ability uses the left button). */
	public static boolean blocksAttack(Minecraft mc) {
		if (!ClientState.fighting || mc.player == null) return false;
		for (String id : CAPTURES_LEFT_CLICK) {
			if (ClientState.publicState().visual(id) != 0) return true;
		}
		return false;
	}

	/** Mouse wheel in fighting mode: cycles ability slots (Alt + wheel still changes the held item). */
	public static boolean onScroll(int direction) {
		if (!ClientState.fighting || isDown("key.keyboard.left.alt") || isDown("key.keyboard.right.alt")) return false;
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
