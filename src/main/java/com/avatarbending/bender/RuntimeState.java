package com.avatarbending.bender;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Fast-changing state of a bender (players and NPCs): stamina, cooldowns, fighting mode and selected slot.
 * Saved with the entity; sent to the owning player with small dedicated packets instead of attachment sync,
 * because stamina changes every tick.
 */
public final class RuntimeState {
	public static final Codec<RuntimeState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.FLOAT.optionalFieldOf("stamina", -1f).forGetter(s -> s.stamina),
			Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("cooldown_end", Map.of()).forGetter(s -> s.cooldownEnd),
			Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("cooldown_start", Map.of()).forGetter(s -> s.cooldownStart),
			Codec.BOOL.optionalFieldOf("fighting", false).forGetter(s -> s.fighting),
			Codec.INT.optionalFieldOf("selected_slot", 0).forGetter(s -> s.selectedSlot),
			Codec.BOOL.optionalFieldOf("sub_active", false).forGetter(s -> s.subActive),
			Codec.INT.optionalFieldOf("sub_slot", 0).forGetter(s -> s.subSlot),
			Codec.LONG.optionalFieldOf("avatar_state_until", 0L).forGetter(s -> s.avatarStateUntil)
	).apply(i, RuntimeState::new));

	/** Negative means "not initialised yet": filled to max on first tick. */
	private float stamina;
	private long regenBlockedUntil;
	private final Map<String, Long> cooldownEnd = new HashMap<>();
	private final Map<String, Long> cooldownStart = new HashMap<>();
	private boolean fighting;
	private int selectedSlot;
	private boolean subActive;
	private int subSlot;
	/** Game time the avatar state ends at (0 = not in the avatar state). */
	private long avatarStateUntil;
	/** Set whenever something the owning client shows changed; cleared by the sync code. */
	public transient boolean dirtyStamina;
	public transient boolean dirtyCooldowns;
	public transient boolean dirtyMode;

	public RuntimeState() {
		this(-1f, Map.of(), Map.of(), false, 0, false, 0, 0L);
	}

	private RuntimeState(float stamina, Map<String, Long> end, Map<String, Long> start, boolean fighting,
			int selectedSlot, boolean subActive, int subSlot, long avatarStateUntil) {
		this.stamina = stamina;
		this.cooldownEnd.putAll(end);
		this.cooldownStart.putAll(start);
		this.fighting = fighting;
		this.selectedSlot = selectedSlot;
		this.subActive = subActive;
		this.subSlot = subSlot;
		this.avatarStateUntil = avatarStateUntil;
	}

	public long avatarStateUntil() {
		return avatarStateUntil;
	}

	public void setAvatarStateUntil(long gameTime) {
		this.avatarStateUntil = gameTime;
	}

	public RuntimeState copy() {
		RuntimeState c = new RuntimeState(stamina, cooldownEnd, cooldownStart, fighting, selectedSlot, subActive, subSlot, avatarStateUntil);
		c.regenBlockedUntil = regenBlockedUntil;
		return c;
	}

	// ------------------------------------------------------------ stamina

	public float stamina() {
		return stamina;
	}

	public void setStamina(float value) {
		if (value != stamina) dirtyStamina = true;
		stamina = value;
	}

	public long regenBlockedUntil() {
		return regenBlockedUntil;
	}

	public void blockRegenUntil(long gameTime) {
		regenBlockedUntil = Math.max(regenBlockedUntil, gameTime);
	}

	// ------------------------------------------------------------ cooldowns (absolute game time)

	public boolean onCooldown(String id, long now) {
		return cooldownEnd.getOrDefault(id, 0L) > now;
	}

	public long cooldownEnd(String id) {
		return cooldownEnd.getOrDefault(id, 0L);
	}

	public long cooldownStart(String id) {
		return cooldownStart.getOrDefault(id, 0L);
	}

	public void startCooldown(String id, long now, int ticks) {
		if (ticks <= 0) return;
		cooldownStart.put(id, now);
		cooldownEnd.put(id, now + ticks);
		dirtyCooldowns = true;
	}

	public void clearCooldowns() {
		cooldownStart.clear();
		cooldownEnd.clear();
		dirtyCooldowns = true;
	}

	/** Drops finished cooldowns; returns the ids that just became ready (for the "cooldown ready" sound). */
	public java.util.List<String> expireCooldowns(long now) {
		java.util.List<String> ready = new java.util.ArrayList<>();
		var it = cooldownEnd.entrySet().iterator();
		while (it.hasNext()) {
			var e = it.next();
			if (e.getValue() <= now) {
				ready.add(e.getKey());
				cooldownStart.remove(e.getKey());
				it.remove();
			}
		}
		if (!ready.isEmpty()) dirtyCooldowns = true;
		return ready;
	}

	public Map<String, Long> cooldownEnds() {
		return cooldownEnd;
	}

	public Map<String, Long> cooldownStarts() {
		return cooldownStart;
	}

	// ------------------------------------------------------------ mode and selection

	public boolean fighting() {
		return fighting;
	}

	public void setFighting(boolean fighting) {
		if (this.fighting != fighting) dirtyMode = true;
		this.fighting = fighting;
	}

	public int selectedSlot() {
		return selectedSlot;
	}

	public void setSelectedSlot(int slot) {
		if (selectedSlot != slot) dirtyMode = true;
		selectedSlot = slot;
	}

	public boolean subActive() {
		return subActive;
	}

	public void setSubActive(boolean active) {
		if (subActive != active) dirtyMode = true;
		subActive = active;
	}

	public int subSlot() {
		return subSlot;
	}

	public void setSubSlot(int slot) {
		if (subSlot != slot) dirtyMode = true;
		subSlot = slot;
	}
}
