package com.avatarbending.ability.earth;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TempBlocks;

/**
 * Earth 3 (hold): a solid 2x2 stone pillar ({@code earth.tempBlockBlock}) rises under the bender while the button is held, carrying
 * them up. It always grows out of real ground: used mid-air, it starts from the ground below and rises until it
 * reaches the bender. At most {@code maxHeight} blocks above its base. The pillar stays (if griefing is allowed and
 * {@code permanent}); otherwise it crumbles away after release.
 */
final class RisingPillar extends ActiveAbility {
	private final List<BlockPos> blocks = new ArrayList<>();
	private BlockPos base;
	private BlockState material;
	private int top;
	private double progress;
	private boolean rising;

	RisingPillar(Bender bender) {
		super(bender, Abilities.RISING_PILLAR);
	}

	/** Start check: there must be ground below within reach. */
	static String check(Bender b) {
		BlockPos ground = EarthCombat.groundBelow(b.level(), b.entity().blockPosition(),
				com.avatarbending.config.BendingConfig.get().i("abilities.earth.rising_pillar.groundSearch"));
		return ground == null ? "no_ground" : null;
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		// the block the feet stand in or on (also slabs, paths and farmland, which are lower than a full block)
		Vec3 at = entity().position();
		BlockPos ground = EarthCombat.groundBelow(level, BlockPos.containing(at.x, at.y - 0.01, at.z), c.i("groundSearch"));
		if (ground == null) {
			finish(EndReason.FINISHED);
			return;
		}
		// the 2x2 pillar is centred on the bender: pick the corner nearest to them
		Vec3 pos = entity().position();
		int x0 = (int) Math.floor(pos.x - 0.5);
		int z0 = (int) Math.floor(pos.z - 0.5);
		base = new BlockPos(x0, ground.getY(), z0);
		material = EarthCombat.configuredBlock();
		top = ground.getY();
		playAnim("earth/rising_pillar_start");
		Fx.send(level, "earth.rise", Vec3.atCenterOf(ground.above()), Vec3.ZERO, 2f, EarthCombat.stateId(level.getBlockState(ground)));
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("release") && !rising) {
			rising = true;
			playAnim("earth/rising_pillar_loop");
			fired(false);
		}
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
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
		if ((y - base.getY()) % 3 == 0) Fx.send(level, "earth.grind", Vec3.atCenterOf(layer.get(0)).add(0.5, 0, 0.5), Vec3.ZERO, 1f,
				EarthCombat.stateId(material));
		return any;
	}

	@Override
	protected void onEnd(EndReason reason) {
		stopAnim("full");
		playAnim("earth/rising_pillar_end");
		if (base == null) {
			startCooldown();
			return;
		}
		int height = top - base.getY();
		if (height > 0 && bender.player() != null && !harmless()) Achievements.fire(bender.player(), Achievements.PILLAR_HEIGHT, height);
		cue("earth.pillar_stop");
		ServerLevel level = level();
		boolean keep = cfg().b("permanent") && BlockJobs.griefing(level) && !harmless();
		if (keep) {
			for (BlockPos p : blocks) TempBlocks.keep(level, p);
		} else {
			// crumble from the top down; whoever stands on it rides it down without fall damage
			List<BlockPos> order = new ArrayList<>(blocks);
			order.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
			int crumbleTicks = 40 + order.size() / 4;
			AABB onTop = new AABB(base.getX() - 1, top, base.getZ() - 1, base.getX() + 3, top + 3, base.getZ() + 3);
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, onTop)) FallGuard.grant(e, crumbleTicks + 100);
			FallGuard.grant(entity(), crumbleTicks + 100);
			for (int i = 0; i < order.size(); i++) {
				BlockPos p = order.get(i);
				Scheduler.later(40 + i / 4, () -> TempBlocks.remove(level, p, true));
			}
		}
		startCooldown();
	}
}
