package com.avatarbending.world.oasis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.block.MoonDialBlock;
import com.avatarbending.block.OasisSealBlock;
import com.avatarbending.block.OasisSealBlockEntity;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.sound.BendingSounds;

/**
 * The riddle of the spirit oasis (decision 118). The oasis lies deep under the Northern Water Tribe's palace; the way
 * down starts in a shrine in the palace hall, closed by a moon seal of carved ice. Four moon dials are set in the
 * shrine's face beside it. Turned so that, read from left to right, they show the moon waking, from her first light to
 * her full face ({@code world.oasis.solution}: waxing crescent, first quarter, waxing gibbous, full), they open the
 * seal: the ice melts away and the tunnel lies open. The seal closes again a while later
 * ({@link OasisSealBlockEntity}) and the dials are turned to other faces. From inside, a right click on the seal opens
 * it. Everything is decided on the server from the blocks themselves, so it works for any number of palaces and players.
 */
public final class OasisSeals {
	private OasisSeals() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("world.oasis");
	}

	// ------------------------------------------------------------------ finding the parts

	/** The key block of the seal nearest to {@code at} (within {@code world.oasis.dialRadius}), or null. */
	public static BlockPos findKey(ServerLevel level, BlockPos at) {
		int r = cfg().i("dialRadius");
		BlockPos best = null;
		double bestD = Double.MAX_VALUE;
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
			BlockState s = level.getBlockState(p);
			if (s.is(ModBlocks.OASIS_SEAL) && s.getValue(OasisSealBlock.KEY)) {
				double d = p.distSqr(at);
				if (d < bestD) {
					bestD = d;
					best = p.immutable();
				}
			}
		}
		return best;
	}

	/** Every block of the seal whose key is at {@code key} (the connected seal blocks around it). */
	public static List<BlockPos> sealBlocks(ServerLevel level, BlockPos key) {
		List<BlockPos> out = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> todo = new ArrayDeque<>();
		todo.add(key);
		seen.add(key);
		while (!todo.isEmpty() && out.size() < 64) {
			BlockPos p = todo.poll();
			if (!level.getBlockState(p).is(ModBlocks.OASIS_SEAL)) continue;
			out.add(p);
			for (Direction d : Direction.values()) {
				BlockPos n = p.relative(d);
				if (n.distManhattan(key) <= 6 && seen.add(n)) todo.add(n);
			}
		}
		return out;
	}

	/** The dials beside the seal (facing the same way, within {@code dialRadius} of the key), left to right as a visitor reads them. */
	public static List<BlockPos> dials(ServerLevel level, BlockPos key, Direction facing) {
		int r = cfg().i("dialRadius");
		List<BlockPos> out = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(key.offset(-r, -r, -r), key.offset(r, r, r))) {
			BlockState s = level.getBlockState(p);
			if (s.is(ModBlocks.MOON_DIAL) && s.getValue(MoonDialBlock.FACING) == facing) out.add(p.immutable());
		}
		// a visitor faces the seal (against its facing): their right is the facing turned anticlockwise
		Direction right = facing.getOpposite().getClockWise();
		out.sort(Comparator.comparingInt(p -> p.getX() * right.getStepX() + p.getZ() * right.getStepZ()));
		return out;
	}

	private static int[] solution() {
		return BendingConfig.get().ints("world.oasis.solution");
	}

	/** True when the dials show the moon's waking, left to right. */
	public static boolean solved(ServerLevel level, List<BlockPos> dials) {
		int[] want = solution();
		if (dials.size() != want.length) return false;
		for (int i = 0; i < want.length; i++) {
			BlockState s = level.getBlockState(dials.get(i));
			if (!s.is(ModBlocks.MOON_DIAL) || s.getValue(MoonDialBlock.PHASE) != want[i]) return false;
		}
		return true;
	}

	// ------------------------------------------------------------------ what players do

	/** A dial was turned: if the dials now tell the riddle's answer, the seal opens. Returns true if it opened. */
	public static boolean dialTurned(ServerLevel level, BlockPos dial) {
		BlockPos key = findKey(level, dial);
		if (key == null) return false;
		BlockState seal = level.getBlockState(key);
		if (seal.getValue(OasisSealBlock.OPEN)) return false;
		if (!solved(level, dials(level, key, seal.getValue(OasisSealBlock.FACING)))) return false;
		open(level, key);
		return true;
	}

	/** Someone behind the closed seal wants out (or back in): it opens without the riddle. */
	public static void openFromInside(ServerLevel level, BlockPos sealBlock) {
		BlockPos key = findKey(level, sealBlock);
		if (key != null) open(level, key);
	}

	/** A right click on the seal from the hall: the riddle carved over it. */
	public static void riddle(ServerPlayer p) {
		p.sendSystemMessage(Component.translatable("message.avatarbending.oasis_seal.title").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		p.sendSystemMessage(Component.translatable("message.avatarbending.oasis_seal.riddle").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		p.sendSystemMessage(Component.translatable("message.avatarbending.oasis_seal.hint").withStyle(ChatFormatting.DARK_GRAY));
	}

	/** True while someone stands in the doorway or just behind or in front of it (the seal then waits to close). */
	public static boolean doorwayOccupied(ServerLevel level, BlockPos key, BlockState seal) {
		AABB box = null;
		for (BlockPos p : sealBlocks(level, key)) box = box == null ? new AABB(p) : box.minmax(new AABB(p));
		if (box == null) return false;
		Direction out = seal.getValue(OasisSealBlock.FACING);
		box = box.expandTowards(out.getStepX() * -2.0, 0, out.getStepZ() * -2.0).expandTowards(out.getStepX(), 0, out.getStepZ());
		return !level.getEntitiesOfClass(LivingEntity.class, box).isEmpty();
	}

	// ------------------------------------------------------------------ opening and closing

	/** The seal melts away: every block of it opens. */
	public static void open(ServerLevel level, BlockPos key) {
		List<BlockPos> blocks = sealBlocks(level, key);
		Vec3 centre = Vec3.ZERO;
		for (BlockPos p : blocks) {
			BlockState s = level.getBlockState(p);
			if (!s.getValue(OasisSealBlock.OPEN)) level.setBlock(p, s.setValue(OasisSealBlock.OPEN, true), Block.UPDATE_CLIENTS);
			centre = centre.add(Vec3.atCenterOf(p));
		}
		if (blocks.isEmpty()) return;
		centre = centre.scale(1.0 / blocks.size());
		if (level.getBlockEntity(key) instanceof OasisSealBlockEntity be) be.opened(level.getGameTime());
		Direction out = level.getBlockState(key).getValue(OasisSealBlock.FACING);
		Fx.send(level, "oasis.seal_open", centre, new Vec3(out.getStepX(), 0, out.getStepZ()), blocks.size(), 0xCFEFFF);
		BendingSounds.play(level, centre, "block.oasis_seal.open", 1.2f);
	}

	/** The ice grows back over the doorway, and the dials are turned to faces that do not tell the answer. */
	public static void close(ServerLevel level, BlockPos key) {
		List<BlockPos> blocks = sealBlocks(level, key);
		Vec3 centre = Vec3.ZERO;
		for (BlockPos p : blocks) {
			BlockState s = level.getBlockState(p);
			if (s.getValue(OasisSealBlock.OPEN)) level.setBlock(p, s.setValue(OasisSealBlock.OPEN, false), Block.UPDATE_CLIENTS);
			centre = centre.add(Vec3.atCenterOf(p));
		}
		if (blocks.isEmpty()) return;
		centre = centre.scale(1.0 / blocks.size());
		scramble(level, dials(level, key, level.getBlockState(key).getValue(OasisSealBlock.FACING)), level.getRandom());
		Fx.send(level, "oasis.seal_close", centre, Vec3.ZERO, blocks.size(), 0xCFEFFF);
		BendingSounds.play(level, centre, "block.oasis_seal.close", 1.0f);
	}

	/** Turns every dial to a random face, never all of them right. */
	public static void scramble(ServerLevel level, List<BlockPos> dials, RandomSource random) {
		int[] want = solution();
		boolean allRight = true;
		for (int i = 0; i < dials.size(); i++) {
			BlockState s = level.getBlockState(dials.get(i));
			if (!s.is(ModBlocks.MOON_DIAL)) continue;
			int phase = random.nextInt(MoonDialBlock.PHASES);
			if (i == dials.size() - 1 && allRight && i < want.length && phase == want[i]) phase = (phase + 1 + random.nextInt(MoonDialBlock.PHASES - 1)) % MoonDialBlock.PHASES;
			if (i >= want.length || phase != want[i]) allRight = false;
			level.setBlock(dials.get(i), s.setValue(MoonDialBlock.PHASE, phase), Block.UPDATE_CLIENTS);
		}
	}
}
