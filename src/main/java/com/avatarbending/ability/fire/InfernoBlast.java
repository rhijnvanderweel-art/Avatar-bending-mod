package com.avatarbending.ability.fire;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.bender.Stamina;
import com.avatarbending.combat.Beams;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.util.Attr;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.TempLights;

/**
 * Fire 8 (hold): the bender plants their feet (cannot walk or jump) and blasts fire from both fists, far bigger and
 * stronger than Flame Stream, setting blocks on fire. With the sun's advantage at noon it becomes Inferno Blast (Noon,
 * decision 115): it starts as a narrow jet at the fists and flares out ({@code flare}) into an enormous blast (about 64
 * blocks long and 48 wide at the end) whose front eats through the terrain slice by slice, through the
 * {@link BlockJobs} queue so the server never stalls. It takes the whole stamina bar at once, and then burns for up to
 * ten seconds without needing any more (let go to stop early).
 */
final class InfernoBlast extends ActiveAbility {
	private static final Identifier ROOT_SPEED = AvatarBending.id("inferno_root_speed");
	private static final Identifier ROOT_JUMP = AvatarBending.id("inferno_root_jump");
	private boolean blasting;
	private int blastStart;
	private boolean hitAny;
	private double front;

	InfernoBlast(Bender bender) {
		super(bender, Abilities.INFERNO_BLAST);
	}

	@Override
	protected void onStart() {
		LivingEntity e = entity();
		Attr.set(e, Attributes.MOVEMENT_SPEED, ROOT_SPEED, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Attr.set(e, Attributes.JUMP_STRENGTH, ROOT_JUMP, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		playAnim(noon ? "fire/inferno_blast_noon_start" : "fire/inferno_blast_start");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || blasting) return;
		blasting = true;
		blastStart = age;
		setVisual(noon ? 2 : 1);
		playAnim("fire/inferno_blast_loop");
		if (noon && bender.player() != null && !harmless()) Achievements.fire(bender.player(), Achievements.NOON_BLAST);
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		user.setDeltaMovement(0, Math.min(0, user.getDeltaMovement().y), 0);
		if (!blasting) {
			if (age > 40) finish(EndReason.FINISHED);
			return;
		}
		if (age - blastStart > c.i("maxTicks") && !Beams.clashing(this)) {
			finish(EndReason.FINISHED);
			return;
		}
		ServerLevel level = level();
		Vec3 origin = handPos(0.8);
		Vec3 dir = Beams.direction(this, look());
		double fullRange = c.d("range");
		double radius = c.d("coneRadius");
		// a clashing beam (decision 115): the core of the blast meets the other beam; the clash cuts it short
		Beams.update(this, user, def, origin, dir, fullRange, Math.max(1.0, radius * 0.25), noon);
		double range = Beams.clip(this, origin, fullRange);
		if (range < fullRange) radius *= range / fullRange;
		if (age % Math.max(1, BendingConfig.get().i("world.lightsPerSourceTicks")) == 0) {
			for (double f : new double[] {0.1, 0.45, 0.85}) TempLights.light(level, origin.add(dir.scale(range * f)), 15);
		}
		if (age % Math.max(1, c.i("hitInterval")) == 0) {
			for (LivingEntity target : FireCombat.cone(level, user, origin, dir, range, radius, c.d("flare"))) {
				float dealt = FireCombat.burn(bender, target, def, c.f("damage"), c.f("igniteSeconds"), dir, c.d("push"), 0.05, harmless());
				if (dealt > 0 && !hitAny) {
					hitAny = true;
					if (bender.player() != null) Progression.awardHit(bender.player(), def);
				}
			}
		}
		if (harmless()) return;
		RandomSource rnd = level.getRandom();
		for (int k = 0; k < c.i("fireBlocksPerTick"); k++) {
			if (rnd.nextDouble() >= c.d("fireBlockChance")) continue;
			Vec3 d = FireCombat.randomConeDir(dir, range, radius * (c.d("flare") > 1 ? 0.8 : 1), rnd);
			BlockHitResult hit = level.clip(new ClipContext(origin, origin.add(d.scale(range)), ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE, user));
			if (hit.getType() == HitResult.Type.MISS) continue;
			FireCombat.touchBlock(level, hit.getBlockPos(), true);
			BlockJobs.ignite(level, hit.getBlockPos().relative(hit.getDirection()));
		}
		if (c.b("destroyBlocks")) carve(level, origin, dir, range, radius, c);
	}

	/** Noon: the blast front advances and removes the soft blocks inside the cone, a slab at a time. */
	private void carve(ServerLevel level, Vec3 origin, Vec3 dir, double range, double radius, ConfigTree.Section c) {
		if (front >= range) return;
		double from = front;
		front = Math.min(range, front + Math.max(1, c.i("destroySlicesPerTick")));
		float hardness = FireCombat.hardnessLimit(c);
		RandomSource rnd = level.getRandom();
		double flare = c.d("flare");
		double rMax = 0.8 + radius * Math.pow(front / range, flare);
		Vec3 a = origin.add(dir.scale(from));
		Vec3 b = origin.add(dir.scale(front));
		BlockPos min = BlockPos.containing(Math.min(a.x, b.x) - rMax, Math.min(a.y, b.y) - rMax, Math.min(a.z, b.z) - rMax);
		BlockPos max = BlockPos.containing(Math.max(a.x, b.x) + rMax, Math.max(a.y, b.y) + rMax, Math.max(a.z, b.z) + rMax);
		for (BlockPos p : BlockPos.betweenClosed(min, max)) {
			Vec3 rel = Vec3.atCenterOf(p).subtract(origin);
			double along = rel.dot(dir);
			if (along < from || along >= front || along < 1.5) continue;
			double allowed = (0.8 + radius * Math.pow(along / range, flare)) * (0.75 + rnd.nextDouble() * 0.3);
			if (rel.subtract(dir.scale(along)).length() > allowed) continue;
			BlockJobs.blast(level, p, hardness);
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		Beams.remove(this);
		LivingEntity e = entity();
		Attr.clear(e, Attributes.MOVEMENT_SPEED, ROOT_SPEED);
		Attr.clear(e, Attributes.JUMP_STRENGTH, ROOT_JUMP);
		stopAnim("full");
		playAnim("fire/inferno_blast_end");
		// noon: the sun's full power costs everything the bender has left, paid when they let go (decision 121), so
		// it blazes for as long as they hold it and they are spent only afterwards
		if (noon && blasting && cfg().b("drainAllStamina") && !harmless()) Stamina.drain(bender, bender.runtime().stamina());
		if (blasting) {
			cue("fire.stream_end");
			fired(hitAny);
			Fx.send(level(), "fire.fade", handPos(1.0), look(), noon ? 3f : 1.5f, FireCombat.color(bender));
		}
		startCooldown();
	}
}
