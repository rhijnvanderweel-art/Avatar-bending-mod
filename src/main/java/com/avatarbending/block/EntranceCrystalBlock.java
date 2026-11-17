package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.bender.Element;
import com.avatarbending.world.entrance.EntranceMotes;

/**
 * An element crystal (decision 130): glowing clusters growing out of the walls of an entrance's shaft, the lights one
 * falls past on the way down to the void. Shaped and attached like an amethyst cluster (it points away from the wall
 * it grows on); motes of its element drift off its tip ({@link EntranceMotes}). Indestructible.
 */
public class EntranceCrystalBlock extends AmethystClusterBlock {
	private final Element element;

	public EntranceCrystalBlock(Element element, Properties properties) {
		super(7f, 3f, properties);
		this.element = element;
	}

	public Element element() {
		return element;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextFloat() < 0.3f) EntranceMotes.drift(level, element, pos, state.getValue(FACING), random);
	}
}
