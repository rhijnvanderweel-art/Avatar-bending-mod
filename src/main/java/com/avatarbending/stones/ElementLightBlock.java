package com.avatarbending.stones;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.bender.Element;

/**
 * A glowing element stone (decision 130): a glyph (in an entrance's ceiling right above its seal, the one looks up at to
 * open it) or a rune stone (round the glyphs, in the shafts' walls, in the trials' rooms). Now and then a mote of its
 * element drifts off a free face ({@link ElementMotes}). Indestructible.
 */
public class ElementLightBlock extends Block {
	private final Element element;
	private final float motes;

	/** @param motes the chance per display tick that a mote drifts off it */
	public ElementLightBlock(Element element, float motes, Properties properties) {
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
		ElementMotes.drift(level, element, pos, face, random);
	}
}
