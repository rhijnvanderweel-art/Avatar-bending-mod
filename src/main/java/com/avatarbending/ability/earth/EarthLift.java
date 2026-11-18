package com.avatarbending.ability.earth;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.Aim;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.BlockLump;
import com.avatarbending.entity.LiftedEarth;
import com.avatarbending.net.Fx;
import com.avatarbending.world.BlockJobs;

/**
 * Earth 6 (hold, decision 131: it took Sky Crash's place): hold right click while looking at earth and the ground there
 * starts to shake in a circle that grows from {@code minRadius} to {@code maxRadius} (5) the longer you hold; let go and
 * that piece of ground tears out of the earth (turf, earth and stone, deepest in the middle) and rises to hang in front
 * of you, following where you look. Look at a tree instead and the whole tree comes (logs, leaves and all, however big:
 * trees are the only thing bigger than five blocks across that can be lifted). Right click again to let it go: it falls,
 * hurts whoever it lands on and its blocks go back into the world where it lands. Holding it costs stamina, more the
 * bigger it is; out of stamina, or after {@code maxCarryTicks}, it falls by itself.
 */
public final class EarthLift extends ActiveAbility {
	private BlockPos center;
	private boolean tree;
	private List<BlockPos> treeBlocks = List.of();
	private LiftedEarth mass;
	private int carried;
	private boolean dropped;

	EarthLift(Bender bender) {
		super(bender, Abilities.EARTH_LIFT);
	}

	/** Refused unless the bender looks at earth or a tree within reach. */
	static String check(Bender b) {
		LivingEntity e = b.entity();
		ConfigTree.Section c = com.avatarbending.config.BendingConfig.get().section(Abilities.EARTH_LIFT.configSection());
		BlockHitResult hit = Aim.block(e, c.d("reach"), false);
		if (hit == null) return "no_earth";
		BlockState s = b.level().getBlockState(hit.getBlockPos());
		if (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES)) return null;
		return earthAt(b.level(), hit.getBlockPos()) == null ? "no_earth" : null;
	}

	/**
	 * True for the natural ground earthbending can lift. Turf is named block by block: in 26.3 the grass block is not in
	 * the {@code #minecraft:dirt} tag (the first world test found no ground and no tree on a lawn).
	 */
	public static boolean earth(BlockState s) {
		return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.ROOTED_DIRT)
				|| s.is(Blocks.MUD) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND)
				|| s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA)
				|| s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.COBBLESTONE)
				|| s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.CALCITE) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.PACKED_MUD)
				|| s.is(Blocks.COARSE_DIRT) || s.is(Blocks.NETHERRACK) || s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL)
				|| s.is(Blocks.END_STONE) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT)
				|| s.is(Blocks.COAL_ORE) || s.is(Blocks.IRON_ORE) || s.is(Blocks.COPPER_ORE) || s.is(Blocks.DEEPSLATE_COAL_ORE)
				|| s.is(Blocks.DEEPSLATE_IRON_ORE) || s.is(Blocks.DEEPSLATE_COPPER_ORE) || s.is(GROUND);
	}

	/** The spirit wilds' own ground (decision 130). */
	private static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> GROUND = net.minecraft.tags.TagKey.create(
			net.minecraft.core.registries.Registries.BLOCK, com.avatarbending.AvatarBending.id("natural_ground"));

	/** The earth block a look at {@code pos} means: the block itself, or the ground under a plant on it; or null. */
	private static BlockPos earthAt(ServerLevel level, BlockPos pos) {
		BlockState s = level.getBlockState(pos);
		if (earth(s)) return pos;
		if (!s.isSolid() && earth(level.getBlockState(pos.below()))) return pos.below();
		return null;
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		BlockHitResult hit = Aim.block(entity(), c.d("reach"), false);
		BlockState looked = hit == null ? null : level().getBlockState(hit.getBlockPos());
		if (looked != null && (looked.is(BlockTags.LOGS) || looked.is(BlockTags.LEAVES))) {
			treeBlocks = tree(level(), hit.getBlockPos(), c);
			if (treeBlocks.isEmpty()) {
				finish(EndReason.FINISHED);
				return;
			}
			tree = true;
			center = treeBlocks.get(0);
		} else {
			center = hit == null ? null : earthAt(level(), hit.getBlockPos());
			if (center == null) {
				finish(EndReason.FINISHED);
				return;
			}
		}
		playAnim("earth/earth_lift_gather");
		cue("earth.lift_gather");
		mark();
	}

	/** The circle (or the tree) that will come up, shown to everyone round it. */
	private void mark() {
		Fx.send(level(), "earth.lift_mark", Vec3.atCenterOf(center), Vec3.ZERO, tree ? 0f : radius(),
				EarthCombat.stateId(level().getBlockState(center)));
	}

	/** How far the circle reaches now: it grows the longer the button is held. */
	private float radius() {
		ConfigTree.Section c = cfg();
		float grow = Math.min(1f, heldTicks / Math.max(1f, c.f("growTicks")));
		return c.f("minRadius") + (c.f("maxRadius") - c.f("minRadius")) * grow;
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (mass == null) {
			if (holding) {
				// while the circle grows it may wander with the look, over earth
				if (!tree) {
					BlockHitResult hit = Aim.block(entity(), c.d("reach"), false);
					BlockPos at = hit == null ? null : earthAt(level(), hit.getBlockPos());
					if (at != null) center = at;
				}
				if (age % 4 == 0) mark();
				if (age > c.i("maxGatherTicks")) onRelease();
			}
			return;
		}
		if (dropped) {
			// the ability (and so its cooldown) waits until the mass has come down
			if (mass.isRemoved()) finish(EndReason.FINISHED);
			return;
		}
		carried++;
		// torn out, then held up with both arms
		if (carried == c.i("ripTicks")) playAnim("earth/earth_lift_hold");
		mass.holdAt(holdPoint(c));
		float cost = c.f("carryStaminaPerTick") * (1f + mass.blocks().size() / 100f);
		if (carried > c.i("maxCarryTicks") || (!harmless() && !spend(cost))) drop();
	}

	/** Where the mass hangs: in front of the bender, a little above their head, further off the bigger it is. */
	private Vec3 holdPoint(ConfigTree.Section c) {
		LivingEntity e = entity();
		Vec3 eye = e.getEyePosition();
		Vec3 look = look();
		Vec3 flat = lookFlat();
		double r = mass == null ? 2 : mass.radius();
		if (tree) {
			// a tree hangs upright, its foot a little above the bender's head
			return eye.add(flat.scale(r * 0.6 + c.d("holdDistance"))).add(0, c.d("holdHeight") * 0.5, 0);
		}
		return eye.add(look.scale(r + c.d("holdDistance"))).add(0, c.d("holdHeight"), 0);
	}

	@Override
	protected void onRelease() {
		if (mass != null || ended()) return;
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		List<BlockPos> take = tree ? treeBlocks : ground(level, center, radius(), c);
		if (take.isEmpty()) {
			finish(EndReason.FINISHED);
			return;
		}
		// the blocks as they lay, round the middle of the origin block; taken out of the world unless harmless
		List<BlockPos> got = new ArrayList<>();
		List<BlockState> states = new ArrayList<>();
		float hardness = EarthCombat.hardnessLimit(c);
		// from the top down, so nothing that falls (sand, gravel) is left hanging over a hole for a tick
		List<BlockPos> order = new ArrayList<>(take);
		order.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
		for (BlockPos p : order) {
			if (got.size() >= BlockLump.MAX_BLOCKS) break;
			BlockState s = level.getBlockState(p);
			if (s.isAir() || !BlockJobs.breakable(level, p, s, hardness)) continue;
			// leaves come along as they grew, but keep themselves once set down elsewhere
			if (s.hasProperty(LeavesBlock.PERSISTENT)) s = s.setValue(LeavesBlock.PERSISTENT, true);
			if (!harmless() && !BlockJobs.take(level, p, hardness)) continue;
			got.add(p);
			states.add(s);
		}
		if (got.isEmpty()) {
			finish(EndReason.FINISHED);
			return;
		}
		// the plants on the lifted ground are torn up with it
		if (!harmless() && !tree) {
			for (BlockPos p : got) {
				BlockPos up = p.above();
				BlockState s = level.getBlockState(up);
				if (!s.isAir() && !s.isSolid() && !s.liquid() && BlockJobs.breakable(level, up, s, hardness)) BlockJobs.take(level, up, hardness);
			}
		}
		String lump = BlockLump.encode(center, got, states);
		mass = LiftedEarth.spawn(level, bender, def, harmless(), lump, Vec3.atCenterOf(center), holdPoint(c));
		if (mass == null) {
			finish(EndReason.FINISHED);
			return;
		}
		playAnim("earth/earth_lift_rip");
		cue("earth.lift_rip");
		float size = (float) Math.min(6, 1 + Math.sqrt(got.size()) / 4);
		Fx.send(level, "earth.lift_rip", Vec3.atCenterOf(center), Vec3.ZERO, size, EarthCombat.stateId(states.get(states.size() - 1)));
		setVisual(1);
		fired(false);
	}

	@Override
	public boolean wantsRightPress(boolean sneaking) {
		return mass != null && !dropped;
	}

	@Override
	protected void onInput(InputAction action) {
		if (action == InputAction.RIGHT_PRESS && mass != null && !dropped) drop();
	}

	/** Lets go of the mass: it falls, given a little of the bender's own motion and a push where they look. */
	private void drop() {
		if (dropped || mass == null) return;
		dropped = true;
		ConfigTree.Section c = cfg();
		Vec3 push = entity().getDeltaMovement().scale(0.5).add(look().scale(c.d("dropPush")));
		mass.drop(new Vec3(push.x, Math.max(0, push.y) * 0.5, push.z));
		setVisual(0);
		playAnim("earth/earth_lift_drop");
		cue("earth.lift_drop");
		startCooldown();
	}

	@Override
	protected void onEnd(EndReason reason) {
		// never left hanging: whatever ends the ability, the mass comes down and its blocks go back into the world
		if (mass != null && !mass.isRemoved() && !mass.falling()) mass.release();
		if (!dropped && mass != null) startCooldown();
		// the gathering or holding loop stops (the drop plays out by itself)
		if (!dropped) stopAnim("full");
	}

	// ------------------------------------------------------------------ what comes up

	/**
	 * The piece of ground (public for the world test): every column within {@code r} of the middle, from its own top (it follows the slope) down a
	 * depth that is greatest in the middle ({@code depthScale} of the radius) and one block at the rim.
	 */
	public static List<BlockPos> ground(ServerLevel level, BlockPos mid, float r, ConfigTree.Section c) {
		List<BlockPos> out = new ArrayList<>();
		int n = (int) Math.ceil(r);
		for (int dx = -n; dx <= n; dx++) {
			for (int dz = -n; dz <= n; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > r) continue;
				BlockPos top = surface(level, mid.offset(dx, 0, dz));
				if (top == null) continue;
				int depth = 1 + (int) Math.floor((1 - (d / r) * (d / r)) * r * c.d("depthScale"));
				for (int k = 0; k < depth; k++) {
					BlockPos p = top.below(k);
					if (!earth(level.getBlockState(p))) break;
					out.add(p);
				}
			}
		}
		return out;
	}

	/** The top earth block of a column, two above to three below {@code at}, or null. */
	private static BlockPos surface(ServerLevel level, BlockPos at) {
		for (int dy = 2; dy >= -3; dy--) {
			BlockPos p = at.above(dy);
			if (earth(level.getBlockState(p)) && !earth(level.getBlockState(p.above())) && !level.getBlockState(p.above()).isSolid()) return p;
		}
		return null;
	}

	/**
	 * The whole tree (public for the world test) whose log or leaf is at {@code start} (logs reach one another even corner to corner; leaves hang on
	 * within {@code treeLeafReach} of its logs). Its foot (the lowest log) comes first. Empty if it is no tree: a tree
	 * stands on earth and carries leaves of its own (a house of logs is no tree).
	 */
	public static List<BlockPos> tree(ServerLevel level, BlockPos start, ConfigTree.Section c) {
		int maxLogs = c.i("treeMaxLogs"), maxBlocks = Math.min(BlockLump.MAX_BLOCKS, c.i("treeMaxBlocks")), reach = c.i("treeLeafReach");
		BlockPos log = start;
		if (!level.getBlockState(start).is(BlockTags.LOGS)) {
			// a leaf: the nearest log of its tree
			log = nearestLog(level, start, reach + 2);
			if (log == null) return List.of();
		}
		Set<BlockPos> logs = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		queue.add(log);
		logs.add(log);
		while (!queue.isEmpty() && logs.size() < maxLogs) {
			BlockPos p = queue.poll();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						BlockPos q = p.offset(dx, dy, dz);
						if (logs.contains(q) || !level.getBlockState(q).is(BlockTags.LOGS)) continue;
						logs.add(q);
						queue.add(q);
					}
				}
			}
		}
		// the leaves: out from the logs through leaves, at most reach steps
		Map<BlockPos, Integer> leaves = new HashMap<>();
		ArrayDeque<BlockPos> front = new ArrayDeque<>(logs);
		Map<BlockPos, Integer> dist = new HashMap<>();
		for (BlockPos p : logs) dist.put(p, 0);
		while (!front.isEmpty() && logs.size() + leaves.size() < maxBlocks) {
			BlockPos p = front.poll();
			int d = dist.get(p);
			if (d >= reach) continue;
			for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
				BlockPos q = p.relative(dir);
				if (dist.containsKey(q)) continue;
				BlockState s = level.getBlockState(q);
				if (!s.is(BlockTags.LEAVES) || (s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT))) continue;
				dist.put(q, d + 1);
				leaves.put(q, d + 1);
				front.add(q);
			}
		}
		// a tree: it has leaves of its own and its lowest log stands on earth
		BlockPos foot = null;
		for (BlockPos p : logs) {
			if (foot == null || p.getY() < foot.getY()) foot = p;
		}
		if (foot == null || leaves.size() < c.i("treeMinLeaves") || !earth(level.getBlockState(foot.below()))) return List.of();
		List<BlockPos> out = new ArrayList<>(logs.size() + leaves.size());
		out.add(foot);
		for (BlockPos p : logs) {
			if (!p.equals(foot)) out.add(p);
		}
		out.addAll(leaves.keySet());
		return out;
	}

	private static BlockPos nearestLog(ServerLevel level, BlockPos from, int r) {
		BlockPos best = null;
		double bestD = Double.MAX_VALUE;
		for (BlockPos p : BlockPos.betweenClosed(from.offset(-r, -r, -r), from.offset(r, r, r))) {
			if (!level.getBlockState(p).is(BlockTags.LOGS)) continue;
			double d = p.distSqr(from);
			if (d < bestD) {
				bestD = d;
				best = p.immutable();
			}
		}
		return best;
	}
}
