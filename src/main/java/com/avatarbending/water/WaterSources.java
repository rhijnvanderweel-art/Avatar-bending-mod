package com.avatarbending.water;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;

/**
 * The water-source rule (decision 115, replacing PLAN.md §9's line-of-sight rule): waterbenders pull water out of the
 * air almost anywhere, so most of the world needs no source at all. Only in dry places (desert biomes and the Nether)
 * a still water block within {@code water.sourceRange} is needed, and there walls do not matter: any source block in
 * range counts. Rain and cold biomes still supply water benders and water-main avatars there (Water Bond), and a full
 * waterskin (worn or held) supplies every water ability there without running dry (decision 121).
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
		if (!dryPlace(b)) return true;
		if (hasWaterBondExemption(b)) return true;
		if (waterskin.provides(b, def)) return true; // decision 121: the waterskin supplies every water ability
		return findSource(b) != null;
	}

	/** Deserts and the Nether: the only places where waterbending needs a source. */
	public static boolean dryPlace(Bender b) {
		ServerLevel level = b.level();
		if (level.dimension() == net.minecraft.world.level.Level.NETHER) return true;
		return level.getBiome(b.entity().blockPosition()).is(ConventionalBiomeTags.IS_DESERT);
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

	/** Nearest water source within range (walls or not), or null. */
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
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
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
						double d = Vec3.atCenterOf(p).distanceToSqr(eye);
						if (d <= (double) range * range && d < bestDist && isSourceBlock(level, p)) {
							best = p.immutable();
							bestDist = d;
						}
					}
				}
			}
		}
		return best;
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
