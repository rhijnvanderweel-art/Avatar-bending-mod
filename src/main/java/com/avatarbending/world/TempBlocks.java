package com.avatarbending.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import com.avatarbending.AvatarBending;

/**
 * Blocks bending puts into the world for a while (Stone Wall, the pillar when it does not stay). They only ever go into
 * air, replaceable plants or water, so nothing real is destroyed; they are put back exactly when the ability ends,
 * all of them when the server stops, and their positions are saved so a crash cannot leave any behind. Players cannot
 * break them (an explosion can, like normal stone). Lightning passes through them (see LightningBolts).
 */
public final class TempBlocks {
	private record Key(ResourceKey<Level> dimension, BlockPos pos) {
	}

	private record Placed(BlockState placed, boolean water) {
	}

	private static final Map<Key, Placed> BLOCKS = new HashMap<>();

	private TempBlocks() {
	}

	/** True if a temporary block can go here (air, a replaceable plant, or still water). */
	public static boolean canPlace(ServerLevel level, BlockPos pos) {
		// decision 138: nor where an extension says no (decision 128: nothing to wedge into Wan Shi Tong's seal)
		if (com.avatarbending.extension.Extensions.refusesTempBlocks(level, pos)) return false;
		BlockState s = level.getBlockState(pos);
		if (s.isAir()) return true;
		if (s.is(Blocks.WATER)) return s.getFluidState().isSource();
		return s.canBeReplaced() && s.getFluidState().isEmpty() && !s.hasBlockEntity();
	}

	/** Places a temporary block; returns false if the spot is taken. */
	public static boolean place(ServerLevel level, BlockPos pos, BlockState state) {
		if (!level.isLoaded(pos) || !canPlace(level, pos)) return false;
		boolean water = level.getBlockState(pos).is(Blocks.WATER);
		if (!level.setBlock(pos, state, Block.UPDATE_ALL)) return false;
		Key key = new Key(level.dimension(), pos.immutable());
		BLOCKS.put(key, new Placed(state, water));
		saved(level.getServer()).add(key, water, state.getBlock());
		return true;
	}

	public static boolean isTemp(Level level, BlockPos pos) {
		return BLOCKS.containsKey(new Key(level.dimension(), pos));
	}

	/** Puts the original back (air or water). {@code effects} plays the vanilla break particles and sound. */
	public static void remove(ServerLevel level, BlockPos pos, boolean effects) {
		Key key = new Key(level.dimension(), pos.immutable());
		Placed p = BLOCKS.remove(key);
		if (p == null) return;
		restore(level, key, p.water, p.placed.getBlock(), effects);
		saved(level.getServer()).remove(key);
	}

	/** The block stays for good (a pillar that is allowed to remain): it is simply no longer tracked. */
	public static void keep(ServerLevel level, BlockPos pos) {
		Key key = new Key(level.dimension(), pos.immutable());
		if (BLOCKS.remove(key) != null) saved(level.getServer()).remove(key);
	}

	/**
	 * Puts the original back, but only where our block still stands: one that was blown up, melted or replaced since
	 * (a player built on the spot) is left alone. {@code expected} null: an old save without the block, any solid one.
	 */
	private static void restore(ServerLevel level, Key key, boolean water, Block expected, boolean effects) {
		BlockState now = level.getBlockState(key.pos);
		if (now.isAir() || now.liquid()) return; // already gone
		if (expected != null && !now.is(expected)) return;
		if (effects) level.levelEvent(2001, key.pos, Block.getId(now));
		level.setBlock(key.pos, water ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
	}

	/** How many temporary blocks exist right now (the CI gameplay test checks none are left). */
	public static int count() {
		return BLOCKS.size();
	}

	/** Server stopping: every temporary block goes. */
	public static void clearAll(MinecraftServer server) {
		for (Map.Entry<Key, Placed> e : new ArrayList<>(BLOCKS.entrySet())) {
			ServerLevel level = server.getLevel(e.getKey().dimension);
			if (level != null) restore(level, e.getKey(), e.getValue().water, e.getValue().placed.getBlock(), false);
		}
		BLOCKS.clear();
		saved(server).clear();
	}

	/** Server started: temporary blocks left by a crash are removed. */
	public static void removeLeftovers(MinecraftServer server) {
		Saved data = saved(server);
		for (Saved.Entry e : new ArrayList<>(data.entries)) {
			ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, e.dimension()));
			Block expected = e.block().map(BuiltInRegistries.BLOCK::getValue).orElse(null);
			if (level != null) restore(level, new Key(level.dimension(), e.pos()), e.water(), expected, false);
		}
		data.clear();
	}

	private static Saved saved(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(Saved.TYPE);
	}

	/** Positions of the temporary blocks that currently exist, saved with the world. */
	static final class Saved extends SavedData {
		record Entry(Identifier dimension, BlockPos pos, boolean water, Optional<Identifier> block) {
			static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
					Identifier.CODEC.fieldOf("dimension").forGetter(Entry::dimension),
					BlockPos.CODEC.fieldOf("pos").forGetter(Entry::pos),
					Codec.BOOL.optionalFieldOf("water", false).forGetter(Entry::water),
					Identifier.CODEC.optionalFieldOf("block").forGetter(Entry::block)
			).apply(i, Entry::new));
		}

		static final Codec<Saved> CODEC = Entry.CODEC.listOf().xmap(Saved::new, s -> s.entries);
		static final SavedDataType<Saved> TYPE = new SavedDataType<>(AvatarBending.id("temp_blocks"), Saved::new, CODEC, null);

		final List<Entry> entries;

		Saved() {
			this(List.of());
		}

		Saved(List<Entry> entries) {
			this.entries = new ArrayList<>(entries);
		}

		void add(Key key, boolean water, Block block) {
			entries.add(new Entry(key.dimension.identifier(), key.pos, water, Optional.of(BuiltInRegistries.BLOCK.getKey(block))));
			setDirty();
		}

		void remove(Key key) {
			if (entries.removeIf(e -> e.pos.equals(key.pos) && e.dimension.equals(key.dimension.identifier()))) setDirty();
		}

		void clear() {
			if (entries.isEmpty()) return;
			entries.clear();
			setDirty();
		}
	}
}
