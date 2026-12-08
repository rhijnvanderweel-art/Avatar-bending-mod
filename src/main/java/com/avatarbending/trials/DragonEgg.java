package com.avatarbending.trials;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.sound.BendingSounds;

/**
 * The dragon egg's way back (decision 135): a Potion of Trials that is spent without making an Avatar (refused at the
 * orb, given up, burned, blown up, despawned, dropped into the void) puts the egg back on top of the End's exit fountain,
 * where the dragon left it, so the trials can be tried again. Nothing happens if an egg already sits there.
 */
final class DragonEgg {
	private DragonEgg() {
	}

	/** Puts the egg back; returns where an egg now sits on the fountain (null: no End, or nothing to put it on). */
	static BlockPos respawn(MinecraftServer server) {
		ServerLevel end = server.getLevel(Level.END);
		if (end == null) return null;
		// the fountain's middle pillar stands on the End's origin; the dragon puts its egg on top of it the same way
		BlockPos top = end.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, BlockPos.ZERO);
		if (end.getBlockState(top.below()).is(Blocks.DRAGON_EGG)) return top.below();
		if (end.getBlockState(top).is(Blocks.DRAGON_EGG)) return top;
		if (top.getY() <= end.getMinY() + 1) {
			AvatarBending.LOGGER.warn("No End fountain to put the dragon egg back on (nothing at the End's origin)");
			return null;
		}
		end.setBlock(top, Blocks.DRAGON_EGG.defaultBlockState(), Block.UPDATE_ALL);
		BendingSounds.play(end, Vec3.atCenterOf(top), "trials.egg_return", 1f);
		AvatarBending.LOGGER.info("The dragon egg is back on the End's fountain at {}", top);
		return top;
	}
}
