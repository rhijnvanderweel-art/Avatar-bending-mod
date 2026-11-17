package com.avatarbending.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Prism crystal (decision 130): the see-through, softly glowing crystal of the Prism Garden in the spirit wilds, in five
 * hues ({@code hue}: rose, amber, mint, azure, violet). The garden's spires are built of it, each spire one hue. Like
 * glass, the faces between two crystal blocks are not drawn, so a spire reads as one solid shape.
 */
public class PrismCrystalBlock extends Block {
	public static final IntegerProperty HUE = IntegerProperty.create("hue", 0, 4);

	public PrismCrystalBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(HUE, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(HUE);
	}

	@Override
	protected boolean skipRendering(BlockState state, BlockState neighbour, Direction direction) {
		return neighbour.is(this) || super.skipRendering(state, neighbour, direction);
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}
}
