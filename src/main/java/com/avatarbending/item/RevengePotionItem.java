package com.avatarbending.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.avatarbending.world.raid.FireNationRaid;

/**
 * The Fire Nation revenge potion (decision 115): a defeated Fire Nation soldier sometimes drops it. Drunk in an air
 * temple's village or on Kyoshi Island it calls a Fire Nation raid on that place ({@link FireNationRaid}); anywhere
 * else nothing happens and the bottle is kept.
 */
public class RevengePotionItem extends Item {
	public RevengePotionItem(Properties properties) {
		super(properties);
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
		if (entity instanceof ServerPlayer p && FireNationRaid.start(p) && !p.isCreative()) stack.shrink(1);
		return stack;
	}
}
