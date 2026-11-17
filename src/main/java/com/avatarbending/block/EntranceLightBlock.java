package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.bender.Element;
import com.avatarbending.world.entrance.EntranceMotes;

/**
 * A glowing stone of an element entrance (decision 130): the glyph in the temple's ceiling right above the seal (the
 * one looks up at to open it) and the rune stones round it and in the shaft's walls. Now and then a mote of its element
 * drifts off a free face ({@link EntranceMotes}). Indestructible like the rest of the entrance.
 */
public class EntranceLightBlock extends Block {
	private final Element element;
	private final float motes;

	/** @param motes the chance per display tick that a mote drifts off it */
	public EntranceLightBlock(Element element, float motes, Properties properties) {
		super(properties);
		this.element = element;
		this.motes = motes;
	}

	public Element element() {
		return element;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextFloat() >= motes) return;
		Direction face = Direction.getRandom(random);
		if (!level.getBlockState(pos.relative(face)).isAir()) return;
		EntranceMotes.drift(level, element, pos, face, random);
	}
}
