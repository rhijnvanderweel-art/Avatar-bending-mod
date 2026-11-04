package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.bender.Benders;
import com.avatarbending.world.arena.DuelArenas;

/**
 * The stone of a Fair Duel's platform (decision 119): indestructible, and solid only for the two fighters (the public
 * visual flag {@link DuelArenas#VISUAL}, so the clients agree); everyone and everything else falls straight through.
 */
public class ArenaStoneBlock extends Block {
	public ArenaStoneBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (context instanceof EntityCollisionContext ec) {
			Entity e = ec.getEntity();
			if (e == null || Benders.publicState(e).visual(DuelArenas.VISUAL) == 0) return Shapes.empty();
		}
		return Shapes.block();
	}
}
