package com.avatarbending.water;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;

/**
 * The water-source rule (PLAN.md §9): a still water block within {@code water.sourceRange} (24) that the bender can see,
 * or that is connected to the bender through air. Rain and cold biomes remove the need, but only for water benders
 * and water-main avatars (Water Bond passive). A worn, filled waterskin counts for the abilities that allow it.
 */
public final class WaterSources {
	/** Blocks that look like water but never count as a source (the spirit oasis). */
	public static final TagKey<Block> NOT_A_SOURCE = TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
			AvatarBending.id("not_a_bending_source"));

	/** Optional hook for the waterskin (registered by the item phase). */
	public interface WaterskinCheck {
		boolean provides(Bender bender, AbilityDef def);
	}

	private static WaterskinCheck waterskin = (b, d) -> false;

	private WaterSources() {
	}

	public static void setWaterskinCheck(WaterskinCheck check) {
		waterskin = check;
	}

	/** True if the bender may use a (W) ability right now. */
	public static boolean canBend(Bender b, AbilityDef def) {
		if (b.ignoresWaterSource()) return true;
		if (hasWaterBondExemption(b)) return true;
		if (def.waterskin() != AbilityDef.WaterskinUse.NONE && waterskin.provides(b, def)) return true;
		return findSource(b) != null;
	}

	/** Rain at the bender or a cold biome, for water benders and water-main avatars only. */
	public static boolean hasWaterBondExemption(Bender b) {
		if (!b.hasPassive(Element.WATER)) return false;
		ServerLevel level = b.level();
		BlockPos pos = b.entity().blockPosition();
		if (level.isRainingAt(pos.above())) return true;
		Holder<Biome> biome = level.getBiome(pos);
		return biome.is(ConventionalBiomeTags.IS_COLD) || biome.is(ConventionalBiomeTags.IS_SNOWY)
				|| biome.is(ConventionalBiomeTags.IS_TAIGA) || biome.is(ConventionalBiomeTags.IS_ICY)
				|| biome.value().getBaseTemperature() <= BendingConfig.get().f("water.coldBiomeMaxTemperature");
	}

	public static boolean isSourceBlock(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.is(NOT_A_SOURCE)) return false;
		FluidState fluid = state.getFluidState();
		return fluid.is(Fluids.WATER) && fluid.isSource();
	}

	/** Nearest usable water source, or null. Candidates are tried nearest first, so the first usable one wins. */
	public static BlockPos findSource(Bender b) {
		ServerLevel level = b.level();
		int range = BendingConfig.get().i("water.sourceRange");
		Vec3 eye = b.entity().getEyePosition();
		BlockPos origin = b.entity().blockPosition();
		List<BlockPos> candidates = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(origin.offset(-range, -range, -range), origin.offset(range, range, range))) {
			if (Vec3.atCenterOf(p).distanceToSqr(eye) <= (double) range * range && isSourceBlock(level, p)) candidates.add(p.immutable());
		}
		candidates.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(eye)));
		Set<BlockPos> airConnected = null;
		for (BlockPos pos : candidates) {
			if (canSee(level, b, pos)) return pos;
			if (airConnected == null) airConnected = airRegion(level, origin, range);
			if (touchesRegion(pos, airConnected)) return pos;
		}
		return null;
	}

	private static boolean canSee(ServerLevel level, Bender b, BlockPos target) {
		Vec3 eye = b.entity().getEyePosition();
		BlockHitResult hit = level.clip(new ClipContext(eye, Vec3.atCenterOf(target), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, b.entity()));
		return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target)
				|| hit.getLocation().distanceToSqr(Vec3.atCenterOf(target)) < 1.0;
	}

	/** Air blocks reachable from the bender without passing through solid blocks, limited to the source range. */
	private static Set<BlockPos> airRegion(ServerLevel level, BlockPos start, int range) {
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(start);
		queue.add(start.above());
		int limit = BendingConfig.get().i("water.airSearchLimit");
		while (!queue.isEmpty() && seen.size() < limit) {
			BlockPos p = queue.poll();
			if (!seen.add(p)) continue;
			for (Direction dir : Direction.values()) {
				BlockPos n = p.relative(dir);
				if (seen.contains(n) || n.distManhattan(start) > range * 2) continue;
				BlockState s = level.getBlockState(n);
				if (s.isAir() || (!s.isSolid() && s.getFluidState().isEmpty())) queue.add(n);
			}
		}
		return seen;
	}

	private static boolean touchesRegion(BlockPos water, Set<BlockPos> region) {
		for (Direction dir : Direction.values()) {
			if (region.contains(water.relative(dir))) return true;
		}
		return false;
	}

	/**
	 * Connected water source blocks around {@code start}, counted up to {@code cap} (Water Spout needs a big body of
	 * water: a lake, a river or the sea, not a puddle).
	 */
	public static int bodySize(ServerLevel level, BlockPos start, int cap) {
		if (!isSourceBlock(level, start)) return 0;
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(start.immutable());
		while (!queue.isEmpty() && seen.size() < cap) {
			BlockPos p = queue.poll();
			if (!seen.add(p)) continue;
			for (Direction dir : Direction.values()) {
				BlockPos n = p.relative(dir);
				if (!seen.contains(n) && isSourceBlock(level, n)) queue.add(n);
			}
		}
		return seen.size();
	}

	/** The water block the entity is in or standing on (up to two blocks below its feet), or null. */
	public static BlockPos waterAtFeet(ServerLevel level, net.minecraft.world.entity.Entity e) {
		BlockPos feet = BlockPos.containing(e.getX(), e.getY() + 0.2, e.getZ());
		for (int dy = 0; dy <= 2; dy++) {
			BlockPos p = feet.below(dy);
			if (level.getFluidState(p).is(Fluids.WATER)) return p;
			if (!level.getBlockState(p).isAir() && level.getFluidState(p).isEmpty()) return null;
		}
		return null;
	}
}
