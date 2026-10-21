package com.avatarbending.water;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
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

	/** The last search per bender: an ability start asks twice in the same tick (the check, then the draw). */
	private record Found(long tick, BlockPos pos) {
	}

	private static final Map<UUID, Found> LAST = new HashMap<>();

	/** Nearest usable water source, or null. Candidates are tried nearest first, so the first usable one wins. */
	public static BlockPos findSource(Bender b) {
		long now = b.level().getGameTime();
		UUID id = b.entity().getUUID();
		Found last = LAST.get(id);
		if (last != null && last.tick == now) return last.pos;
		BlockPos pos = search(b);
		if (LAST.size() > 256) LAST.clear();
		LAST.put(id, new Found(now, pos));
		return pos;
	}

	private static BlockPos search(Bender b) {
		ServerLevel level = b.level();
		int range = BendingConfig.get().i("water.sourceRange");
		Vec3 eye = b.entity().getEyePosition();
		BlockPos origin = b.entity().blockPosition();
		List<BlockPos> candidates = new ArrayList<>();
		// only the 16 x 16 x 16 sections that hold any water are read (the cube is up to 49 blocks wide)
		BlockPos min = origin.offset(-range, -range, -range);
		BlockPos max = origin.offset(range, range, range);
		for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
			for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
				if (chunk == null) continue;
				for (int sy = min.getY() >> 4; sy <= max.getY() >> 4; sy++) {
					int index = level.getSectionIndexFromSectionY(sy);
					if (index < 0 || index >= chunk.getSectionsCount()) continue;
					LevelChunkSection section = chunk.getSection(index);
					if (section.hasOnlyAir() || !section.maybeHas(st -> st.getFluidState().is(Fluids.WATER))) continue;
					BlockPos from = new BlockPos(Math.max(min.getX(), cx << 4), Math.max(min.getY(), sy << 4), Math.max(min.getZ(), cz << 4));
					BlockPos to = new BlockPos(Math.min(max.getX(), (cx << 4) + 15), Math.min(max.getY(), (sy << 4) + 15),
							Math.min(max.getZ(), (cz << 4) + 15));
					for (BlockPos p : BlockPos.betweenClosed(from, to)) {
						if (Vec3.atCenterOf(p).distanceToSqr(eye) <= (double) range * range && isSourceBlock(level, p)) {
							candidates.add(p.immutable());
						}
					}
				}
			}
		}
		candidates.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(eye)));
		// water right beside the bender always counts, seen or not (a bank, a slab or the bender's own body in the way)
		double near = BendingConfig.get().d("water.nearSourceRange");
		Set<BlockPos> airConnected = null;
		for (BlockPos pos : candidates) {
			if (Vec3.atCenterOf(pos).distanceToSqr(eye) <= near * near) return pos;
			if (canSee(level, b, pos)) return pos;
			if (airConnected == null) airConnected = airRegion(level, origin, range);
			if (touchesRegion(pos, airConnected)) return pos;
		}
		return null;
	}

	/** Visible: a clear line from the eyes to the water's surface or to its middle. */
	private static boolean canSee(ServerLevel level, Bender b, BlockPos target) {
		Vec3 eye = b.entity().getEyePosition();
		Vec3 middle = Vec3.atCenterOf(target);
		return clearTo(level, b, eye, middle.add(0, 0.4, 0), target) || clearTo(level, b, eye, middle, target);
	}

	private static boolean clearTo(ServerLevel level, Bender b, Vec3 eye, Vec3 point, BlockPos target) {
		BlockHitResult hit = level.clip(new ClipContext(eye, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, b.entity()));
		// a hit counts only on the water block itself (or a hair from it): the top of the slab or block covering it
		// is not the water
		return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target)
				|| new AABB(target).inflate(0.1).contains(hit.getLocation());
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
