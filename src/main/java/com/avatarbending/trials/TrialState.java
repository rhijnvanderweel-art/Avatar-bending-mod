package com.avatarbending.trials;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Where a player stands with the Avatar trials (decision 135), saved on the player and kept through death: whether they
 * are in the trials now, which instance of the trials dimension is theirs, the room they are in, whether they agreed to
 * the trials, which trials they have passed, where to bring them back to and everything they carried when they drank
 * the potion, and the effects that were on them (given back when they leave, however they leave: a crash in between
 * cannot lose them). The instance stays theirs after the trials end, so a second attempt uses the same place.
 */
public final class TrialState {
	/** Where the player drank the potion. */
	public record Return(ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch) {
		public static final Codec<Return> CODEC = RecordCodecBuilder.create(i -> i.group(
				Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Return::dimension),
				Vec3.CODEC.fieldOf("pos").forGetter(Return::pos),
				Codec.FLOAT.optionalFieldOf("yaw", 0f).forGetter(Return::yaw),
				Codec.FLOAT.optionalFieldOf("pitch", 0f).forGetter(Return::pitch)
		).apply(i, Return::new));
	}

	public static final Codec<TrialState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.optionalFieldOf("active", false).forGetter(s -> s.active),
			Codec.INT.optionalFieldOf("instance", -1).forGetter(s -> s.instance),
			Codec.STRING.optionalFieldOf("room", "").forGetter(s -> s.room),
			Codec.BOOL.optionalFieldOf("accepted", false).forGetter(s -> s.accepted),
			Codec.STRING.listOf().optionalFieldOf("done", List.of()).forGetter(s -> s.done),
			Return.CODEC.optionalFieldOf("back").forGetter(s -> Optional.ofNullable(s.back)),
			ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(s -> s.items),
			Codec.STRING.optionalFieldOf("element", "").forGetter(s -> s.element),
			MobEffectInstance.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(s -> s.effects)
	).apply(i, TrialState::new));

	/** In the trials now (from drinking until leaving). */
	public boolean active;
	/** Which instance of the trials dimension is this player's (-1: none yet). */
	public int instance;
	/** The room the player is in: "hall", "air", "water", "earth", "fire", or "" outside. */
	public String room;
	/** Said yes to the orb (the gates open). */
	public boolean accepted;
	/** The trials passed this time ("air", "water", "earth", "fire"). */
	public final List<String> done;
	/** Where the player drank the potion. */
	public Return back;
	/** Everything the player carried (all inventory slots, armour and off hand included). */
	public List<ItemStack> items;
	/** The element the player had before (the Avatar's main element if they pass). */
	public String element;
	/** The effects that were on the player (taken off at the door: the trials are passed unaided). */
	public List<MobEffectInstance> effects;

	public TrialState() {
		this(false, -1, "", false, List.of(), Optional.empty(), List.of(), "", List.of());
	}

	private TrialState(boolean active, int instance, String room, boolean accepted, List<String> done, Optional<Return> back,
			List<ItemStack> items, String element, List<MobEffectInstance> effects) {
		this.active = active;
		this.instance = instance;
		this.room = room;
		this.accepted = accepted;
		this.done = new ArrayList<>(done);
		this.back = back.orElse(null);
		this.items = new ArrayList<>(items);
		this.element = element;
		this.effects = new ArrayList<>(effects);
	}

	public boolean passed(String trial) {
		return done.contains(trial);
	}

	/** Forgets one attempt (keeps the instance). */
	public void clear() {
		active = false;
		room = "";
		accepted = false;
		done.clear();
		back = null;
		items = new ArrayList<>();
		element = "";
		effects = new ArrayList<>();
	}
}
