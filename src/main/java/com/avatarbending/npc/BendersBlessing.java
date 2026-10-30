package com.avatarbending.npc;

import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.DamageReducers;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.registry.ModItems;

/**
 * The benders' blessing (decision 115): a necklace that turns aside most damage a player does without bending (swords,
 * bows, maces, spears, fists), so the mod's benders cannot simply be crit to death. Every NPC bender wears one
 * ({@code npc.blessing.npcBlock}; the bosses Hama and Iroh {@code bossBlock}); it is hidden on them unless made
 * visible with {@code /bending blessing}. Players can only get the necklace by command; carried anywhere in their
 * inventory it protects them the same way as an NPC. Bending damage always gets through in full.
 */
public final class BendersBlessing {
	private BendersBlessing() {
	}

	public static void init() {
		DamageReducers.add(BendersBlessing::reduce);
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("npc.blessing");
	}

	private static float reduce(LivingEntity target, DamageSource source, float amount) {
		if (!(source.getEntity() instanceof Player) || source.is(BendingDamage.BENDING_TAG)) return amount;
		float block = protection(target);
		return block <= 0f ? amount : amount * (1f - block);
	}

	/** The share of a player's non-bending damage the target's blessing turns aside (0 = none). */
	public static float protection(LivingEntity target) {
		ConfigTree.Section c = cfg();
		if (target instanceof BenderNpc npc) return npc.variant().kind() == NpcVariant.Kind.CHARACTER ? c.f("bossBlock") : c.f("npcBlock");
		if (target instanceof Player p && carries(p)) return c.f("npcBlock");
		return 0f;
	}

	private static boolean carries(Player p) {
		Container inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (inv.getItem(i).is(ModItems.BENDERS_BLESSING)) return true;
		}
		return false;
	}
}
