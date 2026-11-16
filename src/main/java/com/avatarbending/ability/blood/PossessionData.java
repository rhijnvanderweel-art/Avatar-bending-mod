package com.avatarbending.ability.blood;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The data Puppet Master's possession (decision 107) keeps on players: what the possessor owned before taking another
 * body (saved, so a crash in the middle never leaves them with someone else's things), and how the possessor looks
 * to everyone else while it lasts (synced, not saved).
 */
public final class PossessionData {
	private PossessionData() {
	}

	/**
	 * Everything of the possessor's own that the possessed body replaces, and where their own body stands. Saved on the
	 * possessor; given back when the possession ends, or on the next login if the server stopped in between.
	 */
	public record Backup(List<ItemStack> inventory, List<ItemStack> ender, int xpLevel, float xpProgress, int xpTotal,
			float health, int food, float saturation, ResourceKey<Level> dimension, Vec3 pos, float yaw, float pitch) {

		public static final Codec<Backup> CODEC = RecordCodecBuilder.create(i -> i.group(
				ItemStack.OPTIONAL_CODEC.listOf().fieldOf("inventory").forGetter(Backup::inventory),
				ItemStack.OPTIONAL_CODEC.listOf().fieldOf("ender").forGetter(Backup::ender),
				Codec.INT.fieldOf("xp_level").forGetter(Backup::xpLevel),
				Codec.FLOAT.fieldOf("xp_progress").forGetter(Backup::xpProgress),
				Codec.INT.fieldOf("xp_total").forGetter(Backup::xpTotal),
				Codec.FLOAT.fieldOf("health").forGetter(Backup::health),
				Codec.INT.fieldOf("food").forGetter(Backup::food),
				Codec.FLOAT.fieldOf("saturation").forGetter(Backup::saturation),
				Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Backup::dimension),
				Vec3.CODEC.fieldOf("pos").forGetter(Backup::pos),
				Codec.FLOAT.fieldOf("yaw").forGetter(Backup::yaw),
				Codec.FLOAT.fieldOf("pitch").forGetter(Backup::pitch)
		).apply(i, Backup::new));

		static Backup of(ServerPlayer p) {
			return new Backup(copy(p.getInventory()), copy(p.getEnderChestInventory()), p.experienceLevel, p.experienceProgress,
					p.totalExperience, p.getHealth(), p.getFoodData().getFoodLevel(), p.getFoodData().getSaturationLevel(),
					p.level().dimension(), p.position(), p.getYRot(), p.getXRot());
		}

		/** Puts the things back (not the position: the caller teleports). */
		void restore(ServerPlayer p) {
			paste(inventory, p.getInventory());
			paste(ender, p.getEnderChestInventory());
			setXp(p, xpLevel, xpProgress, xpTotal);
			p.getFoodData().setFoodLevel(food);
			p.getFoodData().setSaturation(saturation);
			p.setHealth(Math.min(health, p.getMaxHealth()));
		}
	}

	/**
	 * How a possessor looks to everyone while possessing. {@code bodyId} is the creature they took (its entity id; the
	 * possessor's own model is then not drawn, the creature walks where they walk). Otherwise {@code skin} and
	 * {@code name} are the possessed player's: the possessor is drawn with their skin and name tag.
	 */
	public record Disguise(int bodyId, Optional<UUID> skin, String name) {
		public static final Codec<Disguise> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.optionalFieldOf("body", 0).forGetter(Disguise::bodyId),
				UUIDUtil.CODEC.optionalFieldOf("skin").forGetter(Disguise::skin),
				Codec.STRING.optionalFieldOf("name", "").forGetter(Disguise::name)
		).apply(i, Disguise::new));
	}

	static List<ItemStack> copy(Container c) {
		List<ItemStack> list = new ArrayList<>(c.getContainerSize());
		for (int k = 0; k < c.getContainerSize(); k++) list.add(c.getItem(k).copy());
		return list;
	}

	static void paste(List<ItemStack> from, Container to) {
		for (int k = 0; k < to.getContainerSize(); k++) to.setItem(k, k < from.size() ? from.get(k).copy() : ItemStack.EMPTY);
	}

	/** Sets a player's experience and makes sure the bar on their screen follows. */
	static void setXp(ServerPlayer p, int level, float progress, int total) {
		p.setExperienceLevels(level + 1); // a change, so the next call is one too and the client is told
		p.setExperienceLevels(level);
		p.experienceProgress = progress;
		p.totalExperience = total;
	}
}
