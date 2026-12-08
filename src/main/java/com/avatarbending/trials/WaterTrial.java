package com.avatarbending.trials;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.block.TrialVeilBlock;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.sound.BendingSounds;

/**
 * The trial of water (decision 135): a long hall flooded to the ankles. Every step faster than a careful creep stirs
 * the water ({@code stir}, shown above the hotbar), a landing from a jump stirs it a lot, and standing still lets it
 * settle again; once it is fully stirred the water ripples up, splashes and takes the player back to the start. The
 * way out is the shimmering veil at the far end. Sneaking is slow enough; walking is not.
 */
final class WaterTrial implements TrialSession {
	private static final int TEAL = 0x9FD8FF;

	private final ServerPlayer p;
	private final ServerLevel level;
	private final AABB pool, exit;
	private Vec3 last;
	private float stir;
	private int airTicks, quietFor;

	WaterTrial(ServerPlayer p, int instance) {
		this.p = p;
		this.level = Trials.level(p.level().getServer());
		TrialLayout.Room r = TrialLayout.room("water");
		BlockPos o = TrialLayout.origin(instance, "water");
		this.pool = r.box("pool").world(o);
		this.exit = r.box("exit").world(o);
		this.last = p.position();
		// the veil at the far end shimmers open: that is the way out
		for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(exit.minX, exit.minY, exit.maxZ - 1),
				BlockPos.containing(exit.maxX - 1, exit.maxY - 1, exit.maxZ))) {
			BlockState st = level.getBlockState(q);
			if (st.is(ModBlocks.TRIAL_VEIL)) level.setBlock(q, st.setValue(TrialVeilBlock.GATE, TrialVeilBlock.Gate.OPEN), Block.UPDATE_CLIENTS);
		}
	}

	@Override
	public String trial() {
		return "water";
	}

	private static ConfigTree.Section cfg() {
		return Trials.cfg().sub("water");
	}

	@Override
	public void tick() {
		if (p.level() != level) return;
		Vec3 now = p.position();
		double dx = now.x - last.x, dz = now.z - last.z;
		double speed = Math.sqrt(dx * dx + dz * dz);
		last = now;
		if (exit.intersects(p.getBoundingBox())) {
			Trials.passTrial(p, "water");
			return;
		}
		ConfigTree.Section c = cfg();
		boolean inPool = now.x >= pool.minX && now.x <= pool.maxX && now.z >= pool.minZ && now.z <= pool.maxZ && now.y < pool.maxY;
		boolean landed = p.onGround() && airTicks >= c.i("landAirTicks");
		airTicks = p.onGround() ? 0 : airTicks + 1;
		float before = stir;
		if (inPool) {
			float calm = c.f("calmSpeed");
			if (speed > calm) {
				stir += (float) (speed - calm) * c.f("stirPerBlock");
				quietFor = 0;
			} else {
				quietFor++;
			}
			if (landed) stir += c.f("landStir");
			// it settles only once the player stands (or creeps) quietly for a moment
			if (quietFor > c.i("settleDelayTicks")) stir -= c.f("settlePerTick");
			long t = p.level().getGameTime();
			if ((speed > 0.02 && t % 3 == 0) || landed) {
				Fx.send(level, "trials.ripple", new Vec3(now.x, pool.minY + 0.15, now.z), Vec3.ZERO, (float) Math.min(3, 0.5 + speed * 6 + stir * 1.5),
						TEAL);
			}
			if ((speed > c.f("calmSpeed") && t % 6 == 0) || landed) {
				BendingSounds.play(level, now, "trials.ripple", Math.min(1.5f, 0.3f + stir));
			}
		} else {
			stir -= c.f("settlePerTick") * 2;
		}
		stir = Math.max(0f, Math.min(1f, stir));
		if (stir >= 1f) {
			fail();
			return;
		}
		// the stirring above the hotbar, once the orb has finished explaining
		if (!Trials.explaining(p) && (stir > 0.04f || before > 0.04f) && p.level().getGameTime() % 4 == 0) {
			int n = Math.round(stir * 10);
			p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.water.stir", "■".repeat(n) + "□".repeat(10 - n)));
		}
	}

	/** The water rippled up: a splash, and back to the start. */
	private void fail() {
		Vec3 at = p.position();
		Fx.send(level, "trials.splash", at.add(0, 0.2, 0), Vec3.ZERO, 1.6f, TEAL);
		BendingSounds.play(level, at, "trials.water_fail", 1f);
		stir = 0;
		quietFor = 0;
		Trials.toStart(p, "water");
		last = p.position();
		p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.water.rippled"));
	}

	@Override
	public void end() {
	}
}
