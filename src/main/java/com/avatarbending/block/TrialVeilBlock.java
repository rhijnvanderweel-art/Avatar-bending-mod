package com.avatarbending.block;

import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.bender.Element;
import com.avatarbending.world.entrance.EntranceMotes;

/**
 * The shimmering veil filling a gate of the Avatar trials (decision 135): one in each wall of the trials hall, of its
 * element's colour, and one over the water room's way out. {@code gate} says what it does: {@code closed} it is a pale
 * wall of light nobody passes (before the player has agreed to the trials), {@code open} it shimmers brightly and one
 * walks through it into that trial, {@code sealed} it has gone dark and solid (that trial is done). The game sets the
 * gates of a player's own hall as they go; the room templates hold closed ones. Indestructible like the rest.
 */
public class TrialVeilBlock extends Block {
	public enum Kind implements StringRepresentable {
		AIR, WATER, EARTH, FIRE;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}

		public Element element() {
			return switch (this) {
				case AIR -> Element.AIR;
				case WATER -> Element.WATER;
				case EARTH -> Element.EARTH;
				case FIRE -> Element.FIRE;
			};
		}
	}

	public enum Gate implements StringRepresentable {
		CLOSED, OPEN, SEALED;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);
	public static final EnumProperty<Gate> GATE = EnumProperty.create("gate", Gate.class);

	public TrialVeilBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(KIND, Kind.AIR).setValue(GATE, Gate.CLOSED));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(KIND, GATE);
	}

	/** An open veil is walked through; a closed or sealed one is a wall. */
	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(GATE) == Gate.OPEN ? Shapes.empty() : Shapes.block();
	}

	/** No outline round a veil one walks through. */
	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(GATE) == Gate.OPEN ? Shapes.empty() : Shapes.block();
	}

	/** A gate's veil is one sheet of light: no faces between two of its blocks. */
	@Override
	protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
		return adjacent.is(this) || super.skipRendering(state, adjacent, direction);
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return state.getValue(GATE) != Gate.SEALED;
	}

	/** An open veil breathes motes of its element into the hall now and then. */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		Gate gate = state.getValue(GATE);
		if (gate == Gate.SEALED || random.nextFloat() >= (gate == Gate.OPEN ? 0.18f : 0.04f)) return;
		Direction face = Direction.Plane.HORIZONTAL.getRandomDirection(random);
		if (!level.getBlockState(pos.relative(face)).isAir()) return;
		EntranceMotes.drift(level, state.getValue(KIND).element(), pos, face, random);
	}
}
