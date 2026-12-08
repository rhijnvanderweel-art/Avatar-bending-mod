package com.avatarbending.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.avatarbending.trials.Trials;

/**
 * The Potion of Trials (decision 135): crafted from the dragon egg ringed by four diamonds. Drunk, it takes the player
 * to the hall of the Avatar trials ({@link Trials#drink}); the bottle is used up then, even in creative (there is only
 * one, and losing it brings the egg back). A player it refuses (already the Avatar, no element yet, in the middle of
 * something) keeps it.
 */
public class PotionOfTrialsItem extends Item {
	public PotionOfTrialsItem(Properties properties) {
		super(properties);
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
		// the bottle is used up inside (before the player's things are taken into keeping), or kept if refused
		if (entity instanceof ServerPlayer p) Trials.drink(p, stack);
		return stack;
	}
}
