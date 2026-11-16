package com.avatarbending.npc;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Stamina;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.sound.BendingSounds;

/**
 * The fight of an NPC bender against a player, driving the real abilities the way a player would: it turns to aim,
 * presses (starts), holds and releases, charges, toggles and left-clicks.
 * <ul>
 * <li>it keeps its preferred distance with ranged moves, strafing from side to side while it faces the target, and
 * closes in with a close-combat toggle (whip, daggers, fists) when it has one ready;</li>
 * <li>when a projectile or a bending effect flies at it, or the player aims a running ability at it, it raises its
 * defence (Tide Shield, Stone Wall) if it has one ready;</li>
 * <li>it never spams: the same stamina and cooldowns as players, plus a short pause between moves.</li>
 * </ul>
 */
public class BenderCombatGoal extends Goal {
	private final BenderNpc npc;
	private final Bender bender;
	private List<NpcMoves.Move> moves = new ArrayList<>();

	/** A pressed, held or charged move and how long it has run. */
	private NpcMoves.Move current;
	private int currentTicks;
	private boolean released;
	private Vec3 aim;
	private Vec3 threat;
	/** A close-combat toggle that is out. */
	private NpcMoves.Move toggle;
	private int strikeIn;
	private int toggleIdle;
	private boolean leftHeld;

	private int pause;
	private int lostSight;
	private int strafeTicks;
	private float strafeDir = 1f;
	private Vec3 lastTargetPos;
	private Vec3 targetVelocity = Vec3.ZERO;

	public BenderCombatGoal(BenderNpc npc) {
		this.npc = npc;
		this.bender = npc.bender();
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	private static ConfigTree cfg() {
		return BendingConfig.get();
	}

	private LivingEntity target() {
		LivingEntity t = npc.getTarget();
		if (t == null || !t.isAlive()) return null;
		if (t instanceof Player p && (p.isCreative() || p.isSpectator())) return null;
		return t;
	}

	@Override
	public boolean canUse() {
		// the Kyoshi Warriors do not bend: they fight with a vanilla melee goal instead
		return target() != null && npc.variant().bends();
	}

	@Override
	public boolean canContinueToUse() {
		return target() != null && lostSight < cfg().i("npc.giveUpTicks");
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void start() {
		moves = NpcMoves.of(npc.variant());
		pause = 12;
		lostSight = 0;
		lastTargetPos = null;
		BendingSounds.play(npc, "npc.notice");
		AnimationSync.play(npc, "common/stance_enter");
	}

	@Override
	public void stop() {
		AbilityRunner.endAll(bender, EndReason.LEFT_FIGHTING);
		current = null;
		toggle = null;
		leftHeld = false;
		npc.getNavigation().stop();
		if (npc.isAlive()) AnimationSync.play(npc, "common/stance_exit");
	}

	@Override
	public void tick() {
		LivingEntity target = target();
		if (target == null) return;
		double d = npc.distanceTo(target);
		boolean see = npc.getSensing().hasLineOfSight(target);
		lostSight = see ? 0 : lostSight + 1;
		Vec3 pos = target.position();
		targetVelocity = lastTargetPos == null ? Vec3.ZERO : pos.subtract(lastTargetPos);
		lastTargetPos = pos;
		npc.getLookControl().setLookAt(target, 30f, 30f);
		// a boss attack of Hama's or Iroh's runs: it does the fighting for now (decision 121)
		if (npc.bossBusy()) {
			npc.getNavigation().stop();
			return;
		}

		if (current != null) runCurrent(target, d, see);
		if (toggle != null) runToggle(target, d, see);
		if (current == null) {
			pause--;
			// incoming attacks are checked often (projectiles are fast); new attacks only every think interval
			if (npc.tickCount % 2 == 0 && defend(target, d)) {
				// raised a defence
			} else if (pause <= 0 && npc.tickCount % Math.max(1, cfg().i("npc.thinkIntervalTicks")) == 0) {
				decide(target, d, see);
			}
		}
		move(target, d, see);
	}

	/** What the NPC is doing, for the gameplay test's log. */
	String state() {
		return "move=" + (current == null ? "-" : current.def().id() + "@" + currentTicks) + " toggle="
				+ (toggle == null ? "-" : toggle.def().id()) + " pause=" + pause + " lostSight=" + lostSight;
	}

	/** After the entity moved: face the aim again, so abilities that tick at the end of the server tick hit where it aims. */
	void reaim() {
		LivingEntity target = target();
		if (target == null) return;
		if (current != null && aim != null) NpcAim.face(npc, aim);
		else if (toggle != null) NpcAim.face(npc, chest(target));
	}

	// ================================================================== moves

	private void runCurrent(LivingEntity target, double d, boolean see) {
		currentTicks++;
		NpcMoves.Move m = current;
		if (!AbilityRunner.isActive(bender, m.def().id())) {
			finishCurrent();
			return;
		}
		aim = m.role() == NpcMoves.Role.DEFENSE ? (threat != null ? threat : target.getEyePosition()) : aimPoint(target, d, m);
		NpcAim.face(npc, aim);
		switch (m.use()) {
			case HOLD, CHARGE -> {
				boolean lost = m.role() != NpcMoves.Role.DEFENSE && (d > m.maxRange() + 3 || !see);
				if (!released && (currentTicks >= m.useTicks() || lost)) release(m);
			}
			case TAP_THEN_CLICK -> {
				// click until it is thrown (the boulder only flies while it is in front of where the NPC aims)
				if (currentTicks >= m.useTicks() && see && (currentTicks - m.useTicks()) % 4 == 0) {
					AbilityRunner.npcInput(bender, m.def(), InputAction.LEFT_PRESS);
					AbilityRunner.npcInput(bender, m.def(), InputAction.LEFT_RELEASE);
				}
			}
			default -> {
			}
		}
		// something that never ends by itself: stop waiting for it
		if (currentTicks > m.useTicks() + 200) {
			if (!released) release(m);
			finishCurrent();
		}
	}

	private void release(NpcMoves.Move m) {
		AbilityRunner.npcInput(bender, m.def(), InputAction.RIGHT_RELEASE);
		released = true;
	}

	private void finishCurrent() {
		current = null;
		threat = null;
		pause = cfg().i("npc.pauseBetweenMovesTicks") + npc.getRandom().nextInt(10);
	}

	private void runToggle(LivingEntity target, double d, boolean see) {
		NpcMoves.Move m = toggle;
		if (!AbilityRunner.isActive(bender, m.def().id())) {
			toggle = null;
			leftHeld = false;
			return;
		}
		// a click, not a hold (holding the button blocks with Stone Fists)
		if (leftHeld) {
			AbilityRunner.npcInput(bender, m.def(), InputAction.LEFT_RELEASE);
			leftHeld = false;
		}
		if (--strikeIn <= 0 && see && d <= m.maxRange() + target.getBbWidth() * 0.5 && current == null) {
			NpcAim.face(npc, chest(target));
			AbilityRunner.npcInput(bender, m.def(), InputAction.LEFT_PRESS);
			leftHeld = true;
			strikeIn = m.useTicks() + npc.getRandom().nextInt(6);
		}
		toggleIdle = (d > m.maxRange() * 2.5 || !see) ? toggleIdle + 1 : 0;
		if (toggleIdle > 80) {
			AbilityRunner.npcToggleOff(bender, m.def());
			toggle = null;
			pause = cfg().i("npc.pauseBetweenMovesTicks");
		}
	}

	/** Raises a ready defence against something coming at the NPC. True if it did. */
	private boolean defend(LivingEntity target, double d) {
		NpcMoves.Move defence = null;
		for (NpcMoves.Move m : moves) {
			if (m.role() == NpcMoves.Role.DEFENSE && ready(m)) defence = m;
		}
		if (defence == null || toggle != null) return false;
		Vec3 incoming = threat(target, d);
		if (incoming == null || npc.getRandom().nextDouble() >= cfg().d("npc.defendChance")) return false;
		threat = incoming;
		start(defence, incoming);
		return current != null;
	}

	private void decide(LivingEntity target, double d, boolean see) {
		if (toggle != null || !see) return;
		List<NpcMoves.Move> options = new ArrayList<>();
		List<Integer> weights = new ArrayList<>();
		for (NpcMoves.Move m : moves) {
			if (m.role() == NpcMoves.Role.DEFENSE || !ready(m)) continue;
			int w;
			if (m.role() == NpcMoves.Role.MELEE) {
				// take the close-combat toggle out when the target is close, or now and then to close in
				if (d < m.engage() + 3) w = 4;
				else if (d < 14) w = 1;
				else continue;
			} else {
				if (d < m.minRange() || d > m.maxRange()) continue;
				w = 3;
			}
			options.add(m);
			weights.add(w);
		}
		if (options.isEmpty()) return;
		int total = 0;
		for (int w : weights) total += w;
		int roll = npc.getRandom().nextInt(total);
		for (int k = 0; k < options.size(); k++) {
			roll -= weights.get(k);
			if (roll < 0) {
				NpcMoves.Move m = options.get(k);
				start(m, aimPoint(target, d, m));
				return;
			}
		}
	}

	private void start(NpcMoves.Move m, Vec3 at) {
		NpcAim.face(npc, at);
		if (AbilityRunner.npcStart(bender, m.def()) == null) {
			pause = 6;
			return;
		}
		if (m.use() == NpcMoves.Use.TOGGLE) {
			toggle = m;
			strikeIn = 6;
			toggleIdle = 0;
		} else {
			current = m;
			currentTicks = 0;
			released = false;
			aim = at;
		}
	}

	/** Off cooldown and affordable (the start runs every check again; this only keeps it from picking what cannot work). */
	private boolean ready(NpcMoves.Move m) {
		if (AbilityRunner.isActive(bender, m.def().id())) return false;
		if (bender.runtime().onCooldown(m.def().id(), bender.now())) return false;
		String section = m.def().configSection();
		float cost = cfg().has(section + ".staminaCost") ? cfg().f(section + ".staminaCost") : 0f;
		return Stamina.canAfford(bender, cost);
	}

	/**
	 * Something coming at the NPC: a projectile or bending effect flying its way, or the target aiming a running ability
	 * at it. Returns where it comes from.
	 */
	private Vec3 threat(LivingEntity target, double d) {
		double range = cfg().d("npc.threatRange");
		Vec3 me = npc.position().add(0, npc.getBbHeight() * 0.5, 0);
		for (Entity e : npc.level().getEntities(npc, npc.getBoundingBox().inflate(range),
				e -> e instanceof Projectile || e instanceof BendingEffectEntity)) {
			Entity owner = e instanceof Projectile p ? p.getOwner() : ((BendingEffectEntity) e).ownerEntity();
			if (owner == npc || owner instanceof BenderNpc) continue;
			Vec3 v = new Vec3(e.getX() - e.xo, e.getY() - e.yo, e.getZ() - e.zo);
			if (v.lengthSqr() < 0.01) continue;
			Vec3 to = me.subtract(e.position());
			if (v.normalize().dot(to.normalize()) > 0.85) return e.position();
		}
		if (d < range && !AbilityRunner.allActive(target).isEmpty()) {
			Vec3 toMe = me.subtract(target.getEyePosition()).normalize();
			if (target.getLookAngle().dot(toMe) > 0.95) return target.getEyePosition();
		}
		return null;
	}

	// ================================================================== movement and aim

	private void move(LivingEntity target, double d, boolean see) {
		// charging, defending and aiming the boulder at the target happen standing still
		boolean rooted = current != null && (current.use() == NpcMoves.Use.CHARGE || current.use() == NpcMoves.Use.TAP_THEN_CLICK
				|| current.role() == NpcMoves.Role.DEFENSE);
		// distances are centre to centre: in close combat a bigger target is reached from further away
		double want = toggle != null ? toggle.engage() + target.getBbWidth() * 0.5 : cfg().d("npc.preferredDistance");
		if (!see || d > want + 8) {
			if (!rooted && (npc.tickCount % 10 == 0 || npc.getNavigation().isDone())) npc.getNavigation().moveTo(target, 1.0);
			return;
		}
		npc.getNavigation().stop();
		// with a close-combat move out it closes in to within its strike reach (stopping short of it, it never swings)
		float forward = d > want + (toggle != null ? 0.3 : 1.2) ? 0.6f : d < want - 1.5 ? -0.5f : 0f;
		if (--strafeTicks <= 0) {
			strafeDir = npc.getRandom().nextBoolean() ? 1f : -1f;
			strafeTicks = 30 + npc.getRandom().nextInt(50);
		}
		float side = strafeDir * (current != null ? 0.25f : 0.45f);
		if (toggle != null && d < want + 1) side *= 0.4f;
		if (rooted) {
			forward = 0f;
			side = 0f;
		}
		npc.getMoveControl().strafe(forward, side);
		NpcAim.face(npc, current != null && aim != null ? aim : chest(target));
	}

	private static Vec3 chest(LivingEntity target) {
		return target.position().add(0, target.getBbHeight() * 0.6, 0);
	}

	/** Where to aim a move at: the chest, a little ahead of a moving target for ranged moves. */
	private Vec3 aimPoint(LivingEntity target, double d, NpcMoves.Move m) {
		Vec3 chest = chest(target);
		if (m.role() != NpcMoves.Role.RANGED) return chest;
		double lead = Mth.clamp(d / 1.6, 0, 14);
		return chest.add(targetVelocity.x * lead, 0, targetVelocity.z * lead);
	}
}
