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
 * where the dragon left it, so the trials can be tried again. Nothing happens if an egg already sits there. A potion lost
 * in the world is only noted when its item goes ({@link #lost}): the egg is put back at the end of that server tick
 * ({@link #returnLost}), not inside the game's own bookkeeping of the removed item, because putting it back may have to
 * load the End's centre first.
 */
final class DragonEgg {
	/** A potion was lost this tick: the egg goes back at the end of it. */
	private static boolean pending;

	private DragonEgg() {
	}

	/** A Potion of Trials was lost in the world: the egg goes back at the end of this tick. */
	static void lost() {
		pending = true;
	}

	/** Puts the egg back for a potion lost since the last call; returns where it sits (null: none was lost, or no End). */
	static BlockPos returnLost(MinecraftServer server) {
		if (!pending) return null;
		pending = false;
		return respawn(server);
	}

	/** Puts the egg back; returns where an egg now sits on the fountain (null: no End, or nothing to put it on). */
	static BlockPos respawn(MinecraftServer server) {
		ServerLevel end = server.getLevel(Level.END);
		if (end == null) return null;
		// nobody is near the End's centre most of the time, and the height of a chunk that is not loaded reads as the
		// bottom of the world (decision 135: the egg never came back unless someone stood by the fountain): load it first
		end.getChunk(0, 0);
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
