package com.avatarbending.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.registry.ModAttachments;

/** Everything the local client knows about its own bender: synced data plus HUD-only state. */
public final class ClientState {
	public static float stamina = -1;
	public static float maxStamina = 100;
	/** Server game time minus client game time when cooldowns were last synced. */
	private static long cooldownOffset;
	private static final Map<String, long[]> COOLDOWNS = new HashMap<>();

	public static boolean fighting;
	public static int slot;
	public static boolean subActive;
	public static int subSlot;

	private ClientState() {
	}

	public static BenderData data() {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) return null;
		return p.getAttached(ModAttachments.BENDER);
	}

	public static PublicBenderState publicState() {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) return PublicBenderState.EMPTY;
		return p.getAttachedOrElse(ModAttachments.PUBLIC, PublicBenderState.EMPTY);
	}

	public static void setCooldowns(long serverNow, Map<String, long[]> map) {
		Minecraft mc = Minecraft.getInstance();
		long clientNow = mc.level == null ? serverNow : mc.level.getGameTime();
		cooldownOffset = serverNow - clientNow;
		COOLDOWNS.clear();
		COOLDOWNS.putAll(map);
	}

	/** The server's game time, estimated from the client's (they differ by the offset of the last cooldown update). */
	public static long serverTime() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level == null ? 0 : mc.level.getGameTime() + cooldownOffset;
	}

	/** Remaining fraction 0..1 of an ability's cooldown (0 = ready). */
	public static float cooldownFraction(String abilityId, float partialTick) {
		long[] se = COOLDOWNS.get(abilityId);
		if (se == null) return 0;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return 0;
		double now = mc.level.getGameTime() + cooldownOffset + partialTick;
		double total = Math.max(1, se[1] - se[0]);
		return (float) Math.clamp((se[1] - now) / total, 0.0, 1.0);
	}

	public static float cooldownSecondsLeft(String abilityId) {
		long[] se = COOLDOWNS.get(abilityId);
		Minecraft mc = Minecraft.getInstance();
		if (se == null || mc.level == null) return 0;
		return Math.max(0, (se[1] - (mc.level.getGameTime() + cooldownOffset)) / 20f);
	}

	public static void reset() {
		stamina = -1;
		COOLDOWNS.clear();
		fighting = false;
		slot = 0;
		subActive = false;
		subSlot = 0;
	}
}
