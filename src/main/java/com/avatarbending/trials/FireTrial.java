package com.avatarbending.trials;

import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.block.TrialTileBlock;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.sound.BendingSounds;

/**
 * The trial of fire (decision 135): a dark hall with a five by five grid of squares. Once the player steps onto the
 * grid, each round every square but one flickers red; two to four seconds later fire roars up from all of those. Anyone
 * not on the one safe square then is caught (unhurt: back to the ledge, the count starting over). Eight rounds in a row
 * pass the trial; the safe square changes every round, and the time given grows with how far away it is, so it can
 * always be reached at a run.
 */
final class FireTrial implements TrialSession {
	private static final int WAITING = 0, WARNING = 1, BURNING = 2, PAUSE = 3;
	private static final int FLAME = 0xFF6A2A;

	private final ServerPlayer p;
	private final ServerLevel level;
	private final BlockPos grid;
	private final int squares, tile;
	private final RandomSource random;
	private int phase = WAITING, timer, safe = -1, rounds;

	FireTrial(ServerPlayer p, int instance) {
		this.p = p;
		this.level = Trials.level(p.level().getServer());
		JsonObject g = TrialLayout.room("fire").json().getAsJsonObject("grid");
		this.grid = TrialLayout.origin(instance, "fire").offset(g.get("x").getAsInt(), g.get("y").getAsInt(), g.get("z").getAsInt());
		this.squares = g.get("squares").getAsInt();
		this.tile = g.get("tile").getAsInt();
		this.random = level.getRandom();
	}

	@Override
	public String trial() {
		return "fire";
	}

	private static ConfigTree.Section cfg() {
		return Trials.cfg().sub("fire");
	}

	/** The corner block of square (sx, sz). */
	private BlockPos corner(int sx, int sz) {
		return grid.offset(sx * (tile + 1), 0, sz * (tile + 1));
	}

	private int size() {
		return squares * (tile + 1) - 1;
	}

	private boolean onGrid(Vec3 at) {
		return at.x >= grid.getX() && at.x <= grid.getX() + size() && at.z >= grid.getZ() && at.z <= grid.getZ() + size();
	}

	/** Whether a point stands on square k (a little over its edge still counts). */
	private boolean onSquare(Vec3 at, int k) {
		BlockPos c = corner(k % squares, k / squares);
		double slack = cfg().d("edgeSlack");
		return at.x >= c.getX() - slack && at.x <= c.getX() + tile + slack && at.z >= c.getZ() - slack && at.z <= c.getZ() + tile + slack;
	}

	private Vec3 middle(int k) {
		BlockPos c = corner(k % squares, k / squares);
		return new Vec3(c.getX() + tile / 2.0, c.getY() + 1.05, c.getZ() + tile / 2.0);
	}

	/** Sets every square but the safe one (all of them for -1) to a phase. */
	private void paint(TrialTileBlock.Phase phase, int except) {
		for (int k = 0; k < squares * squares; k++) {
			TrialTileBlock.Phase want = k == except ? TrialTileBlock.Phase.IDLE : phase;
			BlockPos c = corner(k % squares, k / squares);
			for (int dx = 0; dx < tile; dx++) {
				for (int dz = 0; dz < tile; dz++) {
					BlockPos q = c.offset(dx, 0, dz);
					BlockState st = level.getBlockState(q);
					if (st.is(ModBlocks.TRIAL_TILE) && st.getValue(TrialTileBlock.PHASE) != want) {
						level.setBlock(q, st.setValue(TrialTileBlock.PHASE, want), Block.UPDATE_CLIENTS);
					}
				}
			}
		}
	}

	@Override
	public void tick() {
		if (p.level() != level) return;
		Vec3 at = p.position();
		ConfigTree.Section c = cfg();
		switch (phase) {
			case WAITING -> {
				if (onGrid(at)) {
					phase = PAUSE;
					timer = c.i("firstDelayTicks");
				}
			}
			case PAUSE -> {
				if (--timer <= 0) warn();
			}
			case WARNING -> {
				if (timer % 10 == 0) BendingSounds.play(level, middle(safe), "trials.fire_tick", 1f);
				if (--timer <= 0) burn();
			}
			case BURNING -> {
				if (!onSquare(at, safe)) {
					caught();
					return;
				}
				if (--timer <= 0) {
					paint(TrialTileBlock.Phase.IDLE, -1);
					rounds++;
					BendingSounds.play(p, "trials.fire_round");
					if (rounds >= c.i("rounds")) {
						Trials.passTrial(p, "fire");
						return;
					}
					p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.fire.round", rounds, c.i("rounds")));
					phase = PAUSE;
					timer = c.i("pauseTicks");
				}
			}
			default -> {
			}
		}
	}

	/** A new round: a safe square other than the last one, all the others flicker red. */
	private void warn() {
		ConfigTree.Section c = cfg();
		Vec3 at = p.position();
		int n = squares * squares;
		int pick = -1;
		double maxRun = c.d("maxRun");
		for (int tries = 0; tries < 40 && pick < 0; tries++) {
			int k = random.nextInt(n);
			if (k == safe) continue;
			if (middle(k).subtract(at).horizontalDistance() <= maxRun) pick = k;
		}
		if (pick < 0) pick = (safe + 1 + random.nextInt(n - 1)) % n;
		safe = pick;
		// two to four seconds, never less than a run to the square takes
		double run = middle(safe).subtract(at).horizontalDistance();
		int need = (int) Math.ceil(run / c.d("runSpeed") * 20) + c.i("reactTicks");
		int min = c.i("warnMinTicks"), max = c.i("warnMaxTicks");
		timer = Math.max(need, min + random.nextInt(Math.max(1, max - min + 1)));
		timer = Math.min(timer, Math.max(max, need));
		phase = WARNING;
		paint(TrialTileBlock.Phase.WARN, safe);
		BendingSounds.play(level, middle(safe), "trials.fire_warn", 1f);
		Fx.send(level, "trials.safe", middle(safe), Vec3.ZERO, tile, 0xFFE6A8);
	}

	private void burn() {
		phase = BURNING;
		timer = cfg().i("burnTicks");
		paint(TrialTileBlock.Phase.BURN, safe);
		for (int k = 0; k < squares * squares; k++) {
			if (k != safe) Fx.send(level, "trials.flame", middle(k), Vec3.ZERO, tile, FLAME);
		}
		BendingSounds.play(level, middle(squares * squares / 2), "trials.fire_burst", 1.6f);
	}

	/** Not on the safe square when the fire rose: back to the ledge, the count starting over. */
	private void caught() {
		Vec3 at = p.position();
		Fx.send(level, "trials.flame", at, Vec3.ZERO, 1.2f, FLAME);
		BendingSounds.play(level, at, "trials.burned", 1f);
		paint(TrialTileBlock.Phase.IDLE, -1);
		p.clearFire();
		int had = rounds;
		rounds = 0;
		safe = -1;
		phase = WAITING;
		Trials.toStart(p, "fire");
		p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.fire.caught", had));
	}

	@Override
	public void end() {
		if (phase == WARNING || phase == BURNING) paint(TrialTileBlock.Phase.IDLE, -1);
	}
}
