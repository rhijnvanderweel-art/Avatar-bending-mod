package com.avatarbending.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.BendingConfig;

/**
 * Light from fire and lightning: vanilla has no dynamic light, so fire effects place invisible {@code minecraft:light}
 * blocks in air (or water, waterlogged) along their path and refresh them while they burn. Every light expires a few
 * ticks after its source stops refreshing it, all are removed when the server stops, and the positions are kept in
 * saved data so lights left behind by a crash are removed on the next start.
 */
public final class TempLights {
	private record Key(ResourceKey<Level> dimension, BlockPos pos) {
	}

	private record Light(long expires, boolean waterlogged) {
	}

	private static final Map<Key, Light> LIGHTS = new HashMap<>();
	private static long tick;

	private TempLights() {
	}

	/** Lights the air block at {@code at} (or just above/below it) for a few ticks; refreshing extends it. */
	public static void light(ServerLevel level, Vec3 at, int lightLevel) {
		light(level, at, lightLevel, BendingConfig.get().i("world.tempLight.lifetimeTicks"));
	}

	public static void light(ServerLevel level, Vec3 at, int lightLevel, int ticks) {
		BlockPos base = BlockPos.containing(at);
		int lv = Math.max(1, Math.min(LightBlock.MAX_LEVEL, lightLevel));
		for (BlockPos p : new BlockPos[] {base, base.above(), base.below()}) {
			if (!level.isLoaded(p)) continue;
			Key key = new Key(level.dimension(), p.immutable());
			BlockState state = level.getBlockState(p);
			Light existing = LIGHTS.get(key);
			if (existing != null && state.is(Blocks.LIGHT)) {
				LIGHTS.put(key, new Light(Math.max(existing.expires, tick + ticks), existing.waterlogged));
				if (state.getValue(LightBlock.LEVEL) < lv) level.setBlock(p, state.setValue(LightBlock.LEVEL, lv), Block.UPDATE_CLIENTS);
				return;
			}
			boolean water = state.is(Blocks.WATER) && state.getFluidState().isSource();
			if (!state.isAir() && !water) continue;
			BlockState light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lv).setValue(LightBlock.WATERLOGGED, water);
			if (level.setBlock(p, light, Block.UPDATE_CLIENTS)) {
				LIGHTS.put(key, new Light(tick + ticks, water));
				saved(level.getServer()).add(key);
			}
			return;
		}
	}

	/** Removes expired lights. Called once per server tick. */
	public static void tick(MinecraftServer server) {
		tick++;
		if (LIGHTS.isEmpty()) return;
		for (Iterator<Map.Entry<Key, Light>> it = LIGHTS.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<Key, Light> e = it.next();
			if (e.getValue().expires > tick) continue;
			remove(server, e.getKey(), e.getValue().waterlogged);
			it.remove();
		}
	}

	private static void remove(MinecraftServer server, Key key, boolean waterlogged) {
		ServerLevel level = server.getLevel(key.dimension);
		if (level != null && level.getBlockState(key.pos).is(Blocks.LIGHT)) {
			BlockState back = waterlogged || level.getBlockState(key.pos).getValue(LightBlock.WATERLOGGED)
					? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
			level.setBlock(key.pos, back, Block.UPDATE_ALL);
		}
		saved(server).remove(key);
	}

	/** How many temporary lights exist right now (the CI gameplay test checks none are left). */
	public static int count() {
		return LIGHTS.size();
	}

	/** Server stopping: every temporary light goes. */
	public static void clearAll(MinecraftServer server) {
		for (Map.Entry<Key, Light> e : LIGHTS.entrySet()) remove(server, e.getKey(), e.getValue().waterlogged);
		LIGHTS.clear();
	}

	/** Server started: lights recorded before a crash are removed. */
	public static void removeLeftovers(MinecraftServer server) {
		Saved data = saved(server);
		for (Key key : new ArrayList<>(data.keys())) remove(server, key, false);
		data.clear();
	}

	// ------------------------------------------------------------------ crash safety

	private static Saved saved(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(Saved.TYPE);
	}

	/** Positions of the lights that currently exist, saved with the world. */
	static final class Saved extends SavedData {
		private record Entry(Identifier dimension, BlockPos pos) {
			static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
					Identifier.CODEC.fieldOf("dimension").forGetter(Entry::dimension),
					BlockPos.CODEC.fieldOf("pos").forGetter(Entry::pos)
			).apply(i, Entry::new));
		}

		static final Codec<Saved> CODEC = Entry.CODEC.listOf().xmap(Saved::new, s -> s.entries);
		static final SavedDataType<Saved> TYPE = new SavedDataType<>(AvatarBending.id("temp_lights"), Saved::new, CODEC, null);

		private final List<Entry> entries;

		Saved() {
			this(List.of());
		}

		Saved(List<Entry> entries) {
			this.entries = new ArrayList<>(entries);
		}

		List<Key> keys() {
			List<Key> keys = new ArrayList<>();
			for (Entry e : entries) keys.add(new Key(ResourceKey.create(Registries.DIMENSION, e.dimension), e.pos));
			return keys;
		}

		void add(Key key) {
			entries.add(new Entry(key.dimension.identifier(), key.pos));
			setDirty();
		}

		void remove(Key key) {
			if (entries.remove(new Entry(key.dimension.identifier(), key.pos))) setDirty();
		}

		void clear() {
			if (entries.isEmpty()) return;
			entries.clear();
			setDirty();
		}
	}
}
