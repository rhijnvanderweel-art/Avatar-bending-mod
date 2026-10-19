package com.avatarbending.ability.earth;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/** Shared rules of earthbending: which material rises from the ground, finding the ground, and earth hits. */
public final class EarthCombat {
	private EarthCombat() {
	}

	/** Earth hit: armor-ignoring earth damage plus fixed knockback. Returns the damage dealt (0 if blocked). */
	public static float hit(Bender attacker, LivingEntity target, AbilityDef def, float damage, Vec3 dir, double knockback,
			double knockbackUp, boolean harmless) {
		if (harmless) return 0;
		float dealt = BendingDamage.hurt(attacker, target, def, BendingDamage.Kind.EARTH, damage);
		if (dealt > 0) BendingDamage.knockback(attacker, target, dir, knockback, knockbackUp);
		return dealt;
	}

	/**
	 * The block an earthbender pulls up from the ground below: dirt from grass and dirt, sandstone from sand, the stone
	 * itself from natural stone, otherwise the configured block ({@link #configuredBlock()}).
	 */
	public static BlockState material(BlockState ground) {
		if (ground.is(Blocks.GRASS_BLOCK) || ground.is(BlockTags.DIRT)) return Blocks.DIRT.defaultBlockState();
		if (ground.is(Blocks.SAND)) return Blocks.SANDSTONE.defaultBlockState();
		if (ground.is(Blocks.RED_SAND)) return Blocks.RED_SANDSTONE.defaultBlockState();
		if (ground.is(Blocks.GRAVEL)) return Blocks.COBBLESTONE.defaultBlockState();
		if (ground.is(Blocks.STONE) || ground.is(Blocks.DEEPSLATE) || ground.is(Blocks.TUFF) || ground.is(Blocks.ANDESITE)
				|| ground.is(Blocks.DIORITE) || ground.is(Blocks.GRANITE) || ground.is(Blocks.COBBLESTONE)
				|| ground.is(Blocks.SANDSTONE) || ground.is(Blocks.RED_SANDSTONE) || ground.is(Blocks.CALCITE)) {
			return ground.getBlock().defaultBlockState();
		}
		return configuredBlock();
	}

	/** The block of config {@code earth.tempBlockBlock} (stone): earth from unknown ground and every Rising Pillar. */
	public static BlockState configuredBlock() {
		Identifier id = Identifier.tryParse(BendingConfig.get().s("earth.tempBlockBlock"));
		Block block = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
		return block == null || block == Blocks.AIR ? Blocks.STONE.defaultBlockState() : block.defaultBlockState();
	}

	/** Top of the solid ground at or below {@code from} (searching {@code depth} blocks down), or null. */
	public static BlockPos groundBelow(ServerLevel level, BlockPos from, int depth) {
		for (int dy = 0; dy <= depth; dy++) {
			BlockPos p = from.below(dy);
			if (p.getY() < level.getMinY()) return null;
			BlockState s = level.getBlockState(p);
			if (s.isSolid() && !s.liquid()) return p;
		}
		return null;
	}

	/** Ground near a spot: searches up to 3 blocks up and {@code depth} down. */
	public static BlockPos groundNear(ServerLevel level, BlockPos at, int depth) {
		for (int dy = 3; dy >= 0; dy--) {
			BlockPos p = at.above(dy);
			if (level.getBlockState(p).isSolid() && !level.getBlockState(p.above()).isSolid()) return p;
		}
		return groundBelow(level, at, depth);
	}

	/** Packed id of a block state, sent with earth effects so clients spawn debris of the right block. */
	public static int stateId(BlockState state) {
		return Block.getId(state);
	}

	public static float hardnessLimit(ConfigTree.Section c) {
		return c.has("hardnessLimit") ? c.f("hardnessLimit") : BendingConfig.get().f("earth.blockHardnessLimit");
	}
}
