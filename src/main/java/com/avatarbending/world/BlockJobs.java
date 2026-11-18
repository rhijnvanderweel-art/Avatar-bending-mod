package com.avatarbending.world;

import java.util.ArrayDeque;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.BendingConfig;

/**
 * Every block change bending makes (cutting, burning, melting, blasting) goes through this queue and is applied with a
 * per-tick budget ({@code world.blockChangesPerTick}), so the huge effects (noon Inferno Blast, later Rising Pillar and
 * Sky Crash) never freeze the server. Nothing is queued unless the vanilla {@code mobGriefing} game rule and the config
 * switch {@code world.bendingGriefing} both allow terrain changes.
 */
public final class BlockJobs {
	/** Blocks bending never breaks (data tag, for structures such as the spirit oasis). */
	public static final TagKey<Block> BENDING_PROOF = TagKey.create(Registries.BLOCK, AvatarBending.id("bending_proof"));
	private static final int MAX_QUEUED = 40000;

	private enum Op {
		/** Break with the vanilla break particles and sound (a few blocks: slashes, cuts). */
		BREAK,
		/** Remove quietly (mass destruction: the client effects come from the ability itself). */
		REMOVE,
		FIRE,
		MELT
	}

	private record Job(ServerLevel level, BlockPos pos, Op op, float maxHardness) {
	}

	private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();

	private BlockJobs() {
	}

	/** True if bending may change terrain in this level right now. */
	public static boolean griefing(ServerLevel level) {
		// the Spirit World island is shared by everyone and only repairs its pond: bending changes nothing there
		if (level.dimension() == com.avatarbending.spirit.SpiritWorld.LEVEL) return false;
		return level.getGameRules().get(GameRules.MOB_GRIEFING) && BendingConfig.get().b("world.bendingGriefing");
	}

	/** True if bending may break this block: solid, not unbreakable, at most {@code maxHardness}, no chest-like block (config). */
	public static boolean breakable(ServerLevel level, BlockPos pos, BlockState state, float maxHardness) {
		if (state.isAir() || state.liquid() || state.is(Blocks.LIGHT) || state.is(BlockTags.FIRE) || state.is(BENDING_PROOF)) return false;
		if (TempBlocks.isTemp(level, pos)) return false; // earth walls are not terrain: they only crumble when their bender lets go
		if (com.avatarbending.spirit.library.Library.protects(level, pos)) return false; // decision 128: the library stands
		if (com.avatarbending.world.entrance.Entrances.protects(level, pos)) return false; // decision 131: so do the entrances
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness < 0 || hardness > maxHardness) return false;
		return !(BendingConfig.get().b("world.protectBlockEntities") && state.hasBlockEntity());
	}

	/**
	 * Takes a block out of the world at once, without drops (decision 131: Earth Lift lifts the ground it takes, so the
	 * block lives on in the lifted mass); true if it was taken. Same rules as {@link #breakable}.
	 */
	public static boolean take(ServerLevel level, BlockPos pos, float maxHardness) {
		if (!griefing(level)) return false;
		BlockState state = level.getBlockState(pos);
		if (!breakable(level, pos, state, maxHardness)) return false;
		return level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
	}

	/**
	 * Puts a block into the world at once where there is room for it (air, a plant, a fluid, snow), not over bending's
	 * own temporary blocks (decision 131: lifted earth set down again); true if it was placed.
	 */
	public static boolean put(ServerLevel level, BlockPos pos, BlockState state) {
		if (!griefing(level) || pos.getY() < level.getMinY() || pos.getY() > level.getMaxY() || TempBlocks.isTemp(level, pos)) return false;
		BlockState here = level.getBlockState(pos);
		if (!(here.isAir() || here.canBeReplaced() || here.liquid())) return false;
		return level.setBlock(pos, state, Block.UPDATE_ALL);
	}

	/** Queues breaking a block (with break particles). */
	public static void cut(ServerLevel level, BlockPos pos, float maxHardness) {
		add(level, pos, Op.BREAK, maxHardness);
	}

	/** Queues removing a block without particles (big blasts). */
	public static void blast(ServerLevel level, BlockPos pos, float maxHardness) {
		add(level, pos, Op.REMOVE, maxHardness);
	}

	/** Queues a fire block in an air block (where vanilla fire could stand). */
	public static void ignite(ServerLevel level, BlockPos pos) {
		add(level, pos, Op.FIRE, 0);
	}

	/** Queues melting snow and ice (fire abilities). */
	public static void melt(ServerLevel level, BlockPos pos) {
		if (!BendingConfig.get().b("fire.meltsSnowAndIce")) return;
		add(level, pos, Op.MELT, 0);
	}

	/** True for blocks fire melts. */
	public static boolean meltable(BlockState state) {
		return state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.ICE)
				|| state.is(Blocks.FROSTED_ICE);
	}

	/** Puts fire next to a flammable block (wood, wool, leaves ...) that a fire ability touched. */
	public static void igniteAround(ServerLevel level, BlockPos burning) {
		for (Direction d : Direction.values()) {
			BlockPos p = burning.relative(d);
			if (level.getBlockState(p).isAir()) {
				ignite(level, p);
				return;
			}
		}
	}

	private static void add(ServerLevel level, BlockPos pos, Op op, float maxHardness) {
		if (!griefing(level) || QUEUE.size() >= MAX_QUEUED) return;
		QUEUE.add(new Job(level, pos.immutable(), op, maxHardness));
	}

	/** Applies queued changes up to the per-tick budget. Called once per server tick. */
	public static void tick(MinecraftServer server) {
		int budget = BendingConfig.get().i("world.blockChangesPerTick");
		boolean drops = BendingConfig.get().b("world.bendingBlockDrops");
		while (budget > 0 && !QUEUE.isEmpty()) {
			Job job = QUEUE.poll();
			if (job.level.getServer() != server || !job.level.isLoaded(job.pos)) continue;
			if (apply(job, drops)) budget--;
		}
	}

	private static boolean apply(Job job, boolean drops) {
		ServerLevel level = job.level;
		BlockPos pos = job.pos;
		BlockState state = level.getBlockState(pos);
		switch (job.op) {
			case BREAK -> {
				if (!breakable(level, pos, state, job.maxHardness)) return false;
				return level.destroyBlock(pos, drops, null, 512);
			}
			case REMOVE -> {
				if (!breakable(level, pos, state, job.maxHardness)) return false;
				return level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
			case FIRE -> {
				if (!state.isAir() || !BaseFireBlock.canBePlacedAt(level, pos, Direction.UP)) return false;
				return level.setBlock(pos, BaseFireBlock.getState(level, pos), Block.UPDATE_ALL_IMMEDIATE);
			}
			case MELT -> {
				// bending's own ice (Deep Freeze) melts back into exactly what was there, and stops being tracked
				if (TempBlocks.isTemp(level, pos)) {
					TempBlocks.remove(level, pos, false);
					return true;
				}
				if (state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE)) {
					// like vanilla ice: in a dimension where water evaporates (the Nether) it melts into nothing
					boolean evaporates = level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos);
					return level.setBlock(pos, evaporates ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
				}
				if (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) {
					return level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
				return false;
			}
		}
		return false;
	}

	/** Server stopping: pending changes are dropped. */
	public static void clear() {
		QUEUE.clear();
	}
}
