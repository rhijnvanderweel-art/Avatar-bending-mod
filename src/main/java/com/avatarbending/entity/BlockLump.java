package com.avatarbending.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A lump of real blocks that travels as one thing (decision 126): the piece of ground the Koizilla tears out, holds
 * and throws. The blocks keep their places relative to each other, so the lump looks like it came straight out of the
 * ground. It goes to the clients as one string, like the tsunami's trees: per block 12 hex digits, its offset from the
 * lump's middle (x, y, z, each +128) and its block state id.
 */
public final class BlockLump {
	/** At most this many blocks fit in one synced string. */
	public static final int MAX_BLOCKS = 2600;

	private BlockLump() {
	}

	/** The blocks at {@code positions} with their {@code states}, seen from {@code origin}. */
	public static String encode(BlockPos origin, List<BlockPos> positions, List<BlockState> states) {
		int n = Math.min(MAX_BLOCKS, positions.size());
		StringBuilder sb = new StringBuilder(n * 12);
		for (int i = 0; i < n; i++) {
			BlockPos p = positions.get(i);
			int dx = Mth.clamp(p.getX() - origin.getX(), -127, 127) + 128;
			int dy = Mth.clamp(p.getY() - origin.getY(), -127, 127) + 128;
			int dz = Mth.clamp(p.getZ() - origin.getZ(), -127, 127) + 128;
			sb.append(String.format("%02x%02x%02x%06x", dx, dy, dz, Block.getId(states.get(i)) & 0xFFFFFF));
		}
		return sb.toString();
	}

	/** The lump's blocks: {dx, dy, dz, state id} each. */
	public static List<int[]> decode(String s) {
		List<int[]> out = new ArrayList<>(s.length() / 12);
		for (int i = 0; i + 12 <= s.length(); i += 12) {
			try {
				int dx = Integer.parseInt(s, i, i + 2, 16) - 128;
				int dy = Integer.parseInt(s, i + 2, i + 4, 16) - 128;
				int dz = Integer.parseInt(s, i + 4, i + 6, 16) - 128;
				int id = Integer.parseInt(s, i + 6, i + 12, 16);
				out.add(new int[] {dx, dy, dz, id});
			} catch (NumberFormatException e) {
				break;
			}
		}
		return out;
	}

	/** How far the lump reaches from its middle, in blocks. */
	public static float radius(List<int[]> blocks) {
		float r = 0f;
		for (int[] b : blocks) r = Math.max(r, (float) Math.sqrt(b[0] * b[0] + b[1] * b[1] + b[2] * b[2]) + 0.9f);
		return r;
	}
}
