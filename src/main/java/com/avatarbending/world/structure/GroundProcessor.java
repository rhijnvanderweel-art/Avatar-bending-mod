package com.avatarbending.world.structure;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Moves every column of a ground part onto the ground of that column: the template layer {@code ground} replaces the
 * top block. Unlike vanilla's gravity processor it reads the ground as it is now (after the buildings of the same
 * structure filled and cut it), looking down from the natural surface. Blocks outside the chunk being placed are dropped
 * before anything is read (they are placed with their own chunk), so it never reaches into ungenerated chunks.
 * Used only in code (never serialised), so it has no registered type.
 */
final class GroundProcessor implements StructureProcessor {
	private static final MapCodec<GroundProcessor> CODEC = MapCodec.unit(() -> new GroundProcessor(0));

	private final int ground;
	private final Map<Long, Integer> tops = new HashMap<>();

	GroundProcessor(int ground) {
		this.ground = ground;
	}

	@Override
	public StructureBlockInfo processBlock(LevelReader level, BlockPos targetPosition, BlockPos referencePos, BlockPos templateRelativePos,
			StructureBlockInfo info, StructurePlaceSettings settings) {
		BlockPos pos = info.pos();
		BoundingBox box = settings.getBoundingBox();
		if (box != null && (pos.getX() < box.minX() || pos.getX() > box.maxX() || pos.getZ() < box.minZ() || pos.getZ() > box.maxZ())) return null;
		int top = tops.computeIfAbsent(BlockPos.asLong(pos.getX(), 0, pos.getZ()), k -> top(level, pos.getX(), pos.getZ()));
		return new StructureBlockInfo(new BlockPos(pos.getX(), top + templateRelativePos.getY() - ground, pos.getZ()), info.state(), info.nbt());
	}

	/** The top ground block of a column: solid, not a tree, not a plant; water counts (paths lie on its surface). */
	private static int top(LevelReader level, int x, int z) {
		int natural = level.getHeight(PartPiece.surface(level), x, z) - 1;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int y = natural + 10; y >= natural - 16; y--) {
			BlockState s = level.getBlockState(p.set(x, y, z));
			if (s.isAir() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)) continue;
			if (!s.getFluidState().isEmpty()) return y;
			if (s.canBeReplaced()) continue;
			return y;
		}
		return natural;
	}

	@Override
	public MapCodec<? extends StructureProcessor> codec() {
		return CODEC;
	}
}
