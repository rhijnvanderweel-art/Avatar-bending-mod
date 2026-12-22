package com.avatarbending.ability.earth;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TempBlocks;

/**
 * Earth 3 (hold), two ways depending on where the bender looks:
 * <ul>
 * <li><b>Looking down</b> (steeper than {@code pillarPitch}): a solid 2x2 stone pillar ({@code earth.tempBlockBlock})
 * rises under the bender while the button is held, carrying them up, at most {@code maxHeight} blocks above its base.
 * Used in mid-air it forms at once from the ground below up to the feet (or, with no ground within
 * {@code groundSearch}, as a chunk of floating rock), so it catches the fall, and then rises.</li>
 * <li><b>Looking ahead</b>: a flat stone bridge, 2 blocks wide. It starts forming exactly at the point looked at (at
 * most {@code bridgeRange} away) and grows back toward the bender, {@code bridgeBlocksPerTick} blocks a tick, then
 * stops. It is level all the way: looking at a point as high as the eyes it forms at the height of the ground under
 * the bender (walk onto it); a point six blocks higher, six blocks higher (above the bender's head). It finishes by
 * itself; the button does not need to be held.</li>
 * </ul>
 * The stone stays (if griefing is allowed and {@code permanent}); otherwise it crumbles away later (the pillar soon after
 * release, the bridge after {@code bridgeStayTicks}), and whoever stands on it lands without fall damage.
 */
final class RisingPillar extends ActiveAbility {
	private final List<BlockPos> blocks = new ArrayList<>();
	private BlockState material;

	// the pillar
	private BlockPos base;
	private int top;
	private double progress;
	private boolean rising;
	/** The ground it breaks out of (0: it is a chunk of rock in the air), and whether its look has been sent. */
	private int groundState;
	private boolean shown;

	// the bridge
	private boolean bridge;
	/** Positions to fill, one group per block of length, from the far end to the bender. */
	private final List<List<BlockPos>> bridgeSteps = new ArrayList<>();
	private int bridgeNext;
	private double bridgeProgress;

	RisingPillar(Bender bender) {
		super(bender, Abilities.RISING_PILLAR);
	}

	/** Works anywhere: on the ground, in mid-air (a floating chunk of rock) or toward any point. */
	static String check(Bender b) {
		return null;
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		material = EarthCombat.configuredBlock();
		if (entity().getXRot() >= c.d("pillarPitch")) startPillar(c);
		else startBridge(c);
	}

	// ------------------------------------------------------------------ the pillar

	private void startPillar(ConfigTree.Section c) {
		ServerLevel level = level();
		LivingEntity user = entity();
		Vec3 at = user.position();
		int feet = (int) Math.floor(at.y + 0.01);
		// the 2x2 pillar is centred on the bender: pick the corner nearest to them
		int x0 = (int) Math.floor(at.x - 0.5);
		int z0 = (int) Math.floor(at.z - 0.5);
		// the block the feet stand in or on (also slabs, paths and farmland, which are lower than a full block)
		BlockPos ground = EarthCombat.groundBelow(level, BlockPos.containing(at.x, at.y - 0.01, at.z), c.i("groundSearch"));
		// nothing below in reach (high over the void, a deep ravine): a chunk of rock forms under the feet instead
		base = ground != null ? new BlockPos(x0, ground.getY(), z0) : new BlockPos(x0, feet - 1 - c.i("floatingDepth"), z0);
		top = base.getY();
		// in mid-air the column forms at once up to the feet, so it catches the bender
		while (top < feet - 1 && top - base.getY() < c.i("maxHeight")) {
			if (!addLayer(level, user)) break;
		}
		groundState = ground == null ? 0 : EarthCombat.stateId(level.getBlockState(ground));
		if (top > base.getY()) {
			FallGuard.grant(user, 40);
			show();
		}
		playAnim("earth/rising_pillar_start");
	}

	/** Its look (decision 139): the ground breaking open round it, and the great pillar drawn over its blocks. */
	private void show() {
		if (shown) return;
		shown = true;
		Vec3 foot = new Vec3(base.getX() + 1, base.getY() + 1, base.getZ() + 1);
		if (groundState != 0) Fx.send(level(), "earth.rise", foot, new Vec3(1.2, 0, 0), 2f, groundState);
		Fx.send(level(), "earth.pillar", foot, Vec3.ZERO, 2f, EarthCombat.stateId(material));
	}

	@Override
	protected void onEvent(String event) {
		if (!bridge && event.equals("release") && !rising) {
			rising = true;
			show();
			playAnim("earth/rising_pillar_loop");
			fired(false);
		}
	}

	@Override
	protected void onRelease() {
		// the bridge finishes by itself; the pillar stops where it is
		if (bridge) return;
		finish(EndReason.RELEASED);
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (bridge) {
			bridgeTick(c);
			return;
		}
		if (base == null) return;
		if (age > c.i("maxTicks") || top - base.getY() >= c.i("maxHeight")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (!rising) return;
		progress += c.d("blocksPerTick");
		LivingEntity user = entity();
		while (progress >= 1) {
			progress -= 1;
			if (!addLayer(level(), user)) {
				finish(EndReason.FINISHED);
				return;
			}
		}
		FallGuard.grant(user, 40);
	}

	/** One more layer on top; the bender (and anyone standing on the pillar) is lifted onto it. */
	private boolean addLayer(ServerLevel level, LivingEntity user) {
		int y = top + 1;
		List<BlockPos> layer = new ArrayList<>(4);
		for (int dx = 0; dx <= 1; dx++) {
			for (int dz = 0; dz <= 1; dz++) layer.add(new BlockPos(base.getX() + dx, y, base.getZ() + dz));
		}
		for (BlockPos p : layer) {
			// a solid block above is the ceiling; small things in one column (a flower, a torch) only leave a gap there
			if (!TempBlocks.canPlace(level, p) && level.getBlockState(p).isSolid()) return false;
			// the rider stands on the new layer: it needs two free blocks of head room, or it would be pushed into the
			// ceiling (and through a thin one)
			if (level.getBlockState(p.above()).isSolid() || level.getBlockState(p.above(2)).isSolid()) return false;
		}
		AABB space = new AABB(base.getX(), y, base.getZ(), base.getX() + 2, y + 1, base.getZ() + 2);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, space.inflate(0, 0.2, 0))) {
			// lift whoever is in the new layer onto it
			e.teleportTo(e.getX(), y + 1.0, e.getZ());
			e.resetFallDistance();
		}
		boolean any = false;
		for (BlockPos p : layer) {
			if (TempBlocks.place(level, p, material)) {
				blocks.add(p);
				any = true;
			}
		}
		top = y;
		return any;
	}

	// ------------------------------------------------------------------ the bridge

	private void startBridge(ConfigTree.Section c) {
		bridge = true;
		holding = false; // it finishes by itself: no upkeep, the button does not matter
		ServerLevel level = level();
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		Vec3 look = look();
		double range = c.d("bridgeRange");
		BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(range)), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, user));
		Vec3 target = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(range)) : hit.getLocation().subtract(look.scale(0.05));
		// level all the way: at the height of the ground under the bender, moved up or down as far as the point looked
		// at is above or below the eyes
		int maxRise = c.i("bridgeMaxRise");
		int rise = (int) Math.max(-maxRise, Math.min(maxRise, Math.round(target.y - eye.y)));
		int deck = (int) Math.floor(user.getY() + 0.01) - 1 + rise;
		Vec3 to = new Vec3(user.getX(), 0, user.getZ());
		Vec3 from = new Vec3(target.x, 0, target.z);
		Vec3 along = to.subtract(from);
		double length = along.length();
		Vec3 dir = length < 1e-3 ? new Vec3(look.x, 0, look.z).normalize().scale(-1) : along.scale(1 / length);
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		Set<BlockPos> used = new LinkedHashSet<>();
		// one group per half block of length (so diagonal bridges have no gaps), the far end first, one block past the bender
		for (double s = 0; s <= length + 1.0; s += 0.5) {
			List<BlockPos> group = new ArrayList<>(2);
			Vec3 p = from.add(dir.scale(s));
			for (double w : new double[] {-0.5, 0.5}) {
				Vec3 q = p.add(side.scale(w));
				BlockPos b = new BlockPos((int) Math.floor(q.x), deck, (int) Math.floor(q.z));
				if (used.add(b)) group.add(b);
			}
			if (!group.isEmpty()) bridgeSteps.add(group);
		}
		playAnim("earth/stone_wall_start");
		cue("earth.pillar_start");
		Fx.send(level, "earth.bridge", new Vec3(from.x, deck, from.z), dir, (float) length, EarthCombat.stateId(material));
		fired(false);
	}

	private void bridgeTick(ConfigTree.Section c) {
		ServerLevel level = level();
		bridgeProgress += c.d("bridgeBlocksPerTick") * 2; // groups are half a block of length
		while (bridgeProgress >= 1 && bridgeNext < bridgeSteps.size()) {
			bridgeProgress -= 1;
			List<BlockPos> group = bridgeSteps.get(bridgeNext++);
			for (BlockPos p : group) {
				if (!TempBlocks.canPlace(level, p)) continue; // it merges into whatever is already there
				// whoever stands in the way is lifted onto the stone, never buried
				for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(p))) {
					e.teleportTo(e.getX(), p.getY() + 1.0, e.getZ());
					e.resetFallDistance();
				}
				if (TempBlocks.place(level, p, material)) blocks.add(p);
			}
			if (bridgeNext % 4 == 0 && !group.isEmpty()) {
				BendingSounds.play(level, Vec3.atCenterOf(group.get(0)), "earth.v_stone", 0.7f);
			}
		}
		if (bridgeNext >= bridgeSteps.size()) finish(EndReason.FINISHED);
	}

	// ------------------------------------------------------------------ the end

	@Override
	protected void onEnd(EndReason reason) {
		stopAnim("full");
		stopAnim("upper");
		playAnim(bridge ? "earth/stone_wall_end" : "earth/rising_pillar_end");
		startCooldown();
		if (base == null && !bridge) return;
		if (!bridge) {
			int height = top - base.getY();
			if (height > 0 && bender.player() != null && !harmless()) Achievements.fire(bender.player(), Achievements.PILLAR_HEIGHT, height);
		}
		cue("earth.pillar_stop");
		ServerLevel level = level();
		boolean keep = cfg().b("permanent") && BlockJobs.griefing(level) && !harmless();
		if (keep) {
			for (BlockPos p : blocks) TempBlocks.keep(level, p);
			return;
		}
		if (blocks.isEmpty()) return;
		List<BlockPos> order = new ArrayList<>(blocks);
		int delay;
		if (bridge) {
			// the bridge stays a while, then crumbles from its far end to the bender's
			delay = cfg().i("bridgeStayTicks");
		} else {
			// the pillar crumbles from the top down soon after release
			order.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
			delay = 40;
		}
		int crumble = delay + order.size() / 4;
		// whoever stands on it then rides it down without fall damage
		Scheduler.later(delay, () -> {
			AABB area = null;
			for (BlockPos p : order) area = area == null ? new AABB(p) : area.minmax(new AABB(p));
			if (area == null) return;
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area.expandTowards(0, 3, 0).inflate(1, 0, 1))) {
				FallGuard.grant(e, crumble - delay + 100);
			}
		});
		for (int i = 0; i < order.size(); i++) {
			BlockPos p = order.get(i);
			Scheduler.later(delay + i / 4, () -> TempBlocks.remove(level, p, true));
		}
	}
}
