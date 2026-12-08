package com.avatarbending.trials;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import com.avatarbending.sound.BendingSounds;

/**
 * The trial of earth (decision 135): a round cave with a parkour of floating stone climbing round its great column in a
 * spiral (about 45 seconds without a fall, {@code tools/gen_trials.py} works it out). Falls do not hurt (nothing hurts in
 * the trials) and simply leave the player at the bottom to climb again; standing on the finish ledge at the top passes
 * the trial.
 */
final class EarthTrial implements TrialSession {
	private final ServerPlayer p;
	private final AABB finish;
	private final double floorY;
	private double highest;

	EarthTrial(ServerPlayer p, int instance) {
		this.p = p;
		TrialLayout.Room r = TrialLayout.room("earth");
		BlockPos o = TrialLayout.origin(instance, "earth");
		this.finish = r.box("finish").world(o);
		this.floorY = o.getY() + r.start().y;
		this.highest = floorY;
	}

	@Override
	public String trial() {
		return "earth";
	}

	@Override
	public void tick() {
		if (!Trials.inTrialsLevel(p)) return;
		if (p.onGround() && finish.intersects(p.getBoundingBox())) {
			Trials.passTrial(p, "earth");
			return;
		}
		if (p.onGround()) {
			// back on the cave's floor after a climb: the orb sighs with you
			if (p.getY() < floorY + 0.6 && highest > floorY + Trials.cfg().d("earth.fallNoticeHeight")) {
				BendingSounds.play(p, "trials.reset");
				p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.earth.fell", (int) Math.round(highest - floorY)));
				highest = floorY;
			} else {
				highest = Math.max(highest, p.getY());
			}
		}
	}

	@Override
	public void end() {
	}
}
