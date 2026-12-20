package com.avatarbending.trials;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;

import com.avatarbending.block.TrialTileBlock;
import com.avatarbending.block.TrialVeilBlock;
import com.avatarbending.block.TrialWaterBlock;

import static com.avatarbending.registry.ModBlocks.register;
import static com.avatarbending.registry.ModBlocks.sacred;

/**
 * The blocks of the Avatar trials (decision 135), all sacred: the veils in the hall's gates, the water trial's still
 * water and the fire trial's floor tiles. Part of the trials' extension (decision 138).
 */
public final class TrialBlocks {
	/** The veil in each gate of the trials hall and over the water room's way out: closed, open or sealed. */
	public static final Block TRIAL_VEIL = register("trial_veil", TrialVeilBlock::new,
			sacred().mapColor(MapColor.QUARTZ).sound(SoundType.AMETHYST).noOcclusion()
					.lightLevel(s -> switch (s.getValue(TrialVeilBlock.GATE)) {
						case OPEN -> 11;
						case CLOSED -> 6;
						case SEALED -> 2;
					})
					.isValidSpawn((s, l, p, t) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
					.isViewBlocking((s, l, p, a) -> false));
	/** The ankle-deep still water of the water trial. */
	public static final Block TRIAL_WATER = register("trial_water", TrialWaterBlock::new,
			sacred().mapColor(MapColor.WATER).sound(SoundType.WET_GRASS).noCollision().noOcclusion().lightLevel(s -> 3)
					.isValidSpawn((s, l, p, t) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
					.isViewBlocking((s, l, p, a) -> false));
	/** A floor tile of the fire trial's grid: idle, warning red, burning. */
	public static final Block TRIAL_TILE = register("trial_tile", TrialTileBlock::new,
			sacred().mapColor(MapColor.COLOR_BLACK).sound(SoundType.DEEPSLATE)
					.lightLevel(s -> switch (s.getValue(TrialTileBlock.PHASE)) {
						case IDLE -> 1;
						case WARN -> 7;
						case BURN -> 15;
					})
					.isValidSpawn((s, l, p, t) -> false));


	private TrialBlocks() {
	}

	/** Registers the blocks (loading the class is enough). */
	public static void init() {
	}
}
