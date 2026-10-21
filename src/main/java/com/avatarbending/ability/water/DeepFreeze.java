package com.avatarbending.ability.water;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.Aim;
import com.avatarbending.ability.EndReason;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.water.WaterCombat;
import com.avatarbending.water.WaterSources;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TempBlocks;

/**
 * Water 4 (tap): look at a Wet creature and freeze it solid where it stands (fire benders thaw sooner). Look at water
 * instead and a big patch of it (radius {@code waterRadius}) freezes into ice that melts away again on its own. Full
 * moon: one Wet target is enough; everyone within {@code spreadRadius} of it is frozen with it in one block of ice, and
 * the next hit on any of them deals {@code damageMultiplier} times the damage to all of them.
 */
final class DeepFreeze extends ActiveAbility {
	private LivingEntity target;
	private BlockPos water;

	DeepFreeze(Bender bender) {
		super(bender, Abilities.DEEP_FREEZE);
	}

	private static String section(Bender b) {
		return Abilities.DEEP_FREEZE.configSection();
	}

	static LivingEntity aimedTarget(Bender b) {
		var c = BendingConfig.get().section(section(b));
		return Aim.entity(b.entity(), c.d("range"), c.d("aimDegrees"), e -> !(e instanceof ArmorStand) && !Freezes.isFrozen(e));
	}

	static BlockPos aimedWater(Bender b) {
		BlockHitResult hit = Aim.block(b.entity(), BendingConfig.get().section(section(b)).d("range"), true);
		if (hit == null) return null;
		BlockPos p = hit.getBlockPos();
		return WaterSources.isSourceBlock(b.level(), p) ? p : null;
	}

	/** A Wet creature in the aim, or water. */
	static String check(Bender b) {
		LivingEntity t = aimedTarget(b);
		if (t != null) return WaterCombat.isWet(t) ? null : "not_wet";
		return aimedWater(b) != null ? null : "no_target";
	}

	@Override
	protected void onStart() {
		target = aimedTarget(bender);
		if (target == null || !WaterCombat.isWet(target)) {
			target = null;
			water = aimedWater(bender);
		}
		playAnim("water/deep_freeze");
		Vec3 at = target != null ? target.position().add(0, target.getBbHeight() * 0.5, 0) : water != null ? Vec3.atCenterOf(water) : handPos(2);
		Fx.send(level(), "water.freeze_beam", handPos(0.5), at.subtract(handPos(0.5)), 1f, 0);
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		boolean done = false;
		if (target != null && target.isAlive()) {
			// a Tide Shield facing the bender takes the cold instead
			boolean blocked = !harmless() && WaterAbilities.shieldTakes(target, entity().getEyePosition(), cfg().f("shieldWear"));
			done = !blocked && freezeCreatures();
		}
		else if (water != null) done = freezeWater(level(), water, cfg().i("waterRadius"), cfg().i("waterMeltTicks"), harmless());
		fired(done);
		startCooldown();
		finish(EndReason.FINISHED);
	}

	private boolean freezeCreatures() {
		ConfigTree.Section c = cfg();
		List<LivingEntity> victims = new ArrayList<>();
		victims.add(target);
		double spread = c.d("spreadRadius");
		if (spread > 0) {
			for (LivingEntity e : Freezes.around(target, spread)) {
				if (e != entity() && !(e instanceof ArmorStand)) victims.add(e);
			}
		}
		if (harmless()) {
			for (LivingEntity e : victims) {
				Fx.send(level(), "water.freeze", e.position().add(0, e.getBbHeight() * 0.5, 0), Vec3.ZERO,
						Math.max(e.getBbWidth(), e.getBbHeight()), e.getId());
			}
			return true;
		}
		int group = victims.size() > 1 || c.f("damageMultiplier") > 1f ? Freezes.newGroup() : 0;
		for (LivingEntity e : victims) {
			Bender vb = Benders.of(e);
			boolean fireBender = vb != null && vb.hasPassive(Element.FIRE);
			Freezes.freeze(e, fireBender ? c.i("fireBenderFreezeTicks") : c.i("freezeTicks"), group, c.f("damageMultiplier"));
		}
		if (bender.player() != null) Achievements.fire(bender.player(), Achievements.DEEP_FREEZE);
		return true;
	}

	private static Vec3 at(BlockPos top) {
		return Vec3.atCenterOf(top).add(0, 0.6, 0);
	}

	/**
	 * The water surface within {@code radius} of the aimed block freezes into temporary ice that turns back into water
	 * after {@code meltTicks} (also when the server stops). Water anyone is in stays water, so nobody is trapped under
	 * the ice. Harmless (animtest): the effect only.
	 */
	/** How deep under a frozen surface block a swimmer keeps it from freezing. */
	private static final int DIVE_DEPTH = 8;

	static boolean freezeWater(ServerLevel level, BlockPos center, int radius, int meltTicks, boolean harmless) {
		List<BlockPos> placed = new ArrayList<>();
		BlockPos top = center;
		while (WaterSources.isSourceBlock(level, top.above()) && top.getY() < center.getY() + 8) top = top.above();
		int frozen = 0;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (dx * dx + dz * dz > radius * radius + radius) continue;
				for (int dy = -1; dy <= 1; dy++) {
					BlockPos p = top.offset(dx, dy, dz);
					if (!WaterSources.isSourceBlock(level, p) || !level.getBlockState(p.above()).isAir()) continue;
					// someone on the surface or swimming below it: no lid of ice over them
					AABB column = new AABB(p).expandTowards(0, 1, 0).expandTowards(0, -DIVE_DEPTH, 0);
					if (!level.getEntitiesOfClass(Entity.class, column, e -> !e.isSpectator()).isEmpty()) break;
					if (harmless || TempBlocks.place(level, p, Blocks.ICE.defaultBlockState())) {
						frozen++;
						if (!harmless) placed.add(p.immutable());
					}
					break;
				}
			}
		}
		if (frozen > 0) {
			Vec3 at = at(top);
			Fx.send(level, "water.freeze_water", at, Vec3.ZERO, radius, 0);
			BendingSounds.play(level, at, "water.freeze", 1.2f);
		}
		if (!placed.isEmpty()) {
			// it melts from the edge inwards over the last second
			for (BlockPos p : placed) {
				double d = Math.sqrt(p.distSqr(top)) / Math.max(1, radius);
				Scheduler.later(meltTicks + (int) ((1 - d) * 20), () -> TempBlocks.remove(level, p, false));
			}
			BlockPos surface = top;
			Scheduler.later(meltTicks, () -> BendingSounds.play(level, at(surface), "water.ice_melt", 1f));
		}
		return frozen > 0;
	}
}
