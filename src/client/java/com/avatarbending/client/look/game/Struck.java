package com.avatarbending.client.look.game;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Which face of a block something flew into (decision 139): the server only says where it hit and where it came from. */
final class Struck {
	private Struck() {
	}

	/** The way out of the block struck at {@code at}; {@code back} points back the way it came. Null when nothing solid is there. */
	static Vec3 face(ClientLevel level, Vec3 at, Vec3 back) {
		if (back.lengthSqr() < 1e-6) return null;
		Vec3 b = back.normalize();
		if (level.getBlockState(BlockPos.containing(at.subtract(b.scale(0.3)))).isAir()) return null;
		// the side of the grid its path crossed last before it stopped
		double x = off(at.x, b.x), y = off(at.y, b.y), z = off(at.z, b.z);
		if (y <= x && y <= z) return new Vec3(0, b.y < 0 ? -1 : 1, 0);
		return x <= z ? new Vec3(b.x < 0 ? -1 : 1, 0, 0) : new Vec3(0, 0, b.z < 0 ? -1 : 1);
	}

	/** How far back along the path the nearest side of the grid is, on one axis. */
	private static double off(double at, double back) {
		return Math.abs(at - Math.rint(at)) / Math.max(1e-3, Math.abs(back));
	}
}
