package com.avatarbending.ability.koizilla;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.Aim;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.BlockLump;
import com.avatarbending.entity.KoiChunk;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.Craters;

/**
 * The Koizilla's first move (decision 126): its fists. It runs for as long as the form lasts, costs nothing and has
 * no cooldown; one blow simply has to be over before the next begins.
 *
 * <ul>
 * <li><b>A click</b> punches at what the player looks at, with one fist and then the other. Looking down far enough
 * ({@code smashPitch}) it brings both fists down on the ground instead.</li>
 * <li><b>Holding the button</b> ({@code grabHoldTicks}) grabs: a creature under the crosshair is taken into the hand;
 * otherwise a piece of the ground is torn out, its blocks still joined as they lay ({@link BlockLump}).</li>
 * <li><b>The next click</b> throws what the hand holds at what the player looks at: the lump flies as a
 * {@link KoiChunk}, a creature is flung and hurt where it lands.</li>
 * </ul>
 *
 * Everything lands on the moment of the body's own motion: the giant's model is posed by the clients from the action
 * synced on {@link KoizillaEntity}, and the blow, its damage, its sound and the broken ground come {@code *HitTick}
 * ticks after the action began, when the fist arrives. The ground breaks the way the blow fell: a punch drives an
 * oval pit into whatever it hits, along the blow, and throws the pit's edge out as rubble; a smash leaves a bowl
 * under each fist with cracks running out, and a ring of force tears up what stands round it.
 */
final class KoizillaFists extends ActiveAbility {
	/** A creature the giant threw, until it lands. */
	private record Thrown(LivingEntity entity, int at) {
	}

	private KoizillaEntity body;
	/** Age at which the button went down (-1: not held, or the press was used up). */
	private int pressedAt = -1;
	private int busyUntil;
	/** The action whose moment is still to come (0: none). */
	private int pending;
	private int pendingAt;
	private int arm;
	private Vec3 aim = Vec3.ZERO;
	private Vec3 facing = new Vec3(0, 0, 1);
	private boolean leftNext;
	private LivingEntity grabTarget;
	private LivingEntity held;
	private int heldSince;
	private String lump = "";
	private final List<Thrown> thrown = new ArrayList<>();

	KoizillaFists(Bender bender) {
		super(bender, Abilities.KOI_FISTS);
	}

	@Override
	public boolean wantsLeftClick() {
		return true;
	}

	@Override
	protected void onToggleOff() {
		// the fists are the form: only the form's end puts them away
	}

	@Override
	protected void onStart() {
		body = Koizilla.body(entity());
		if (body == null) finish(EndReason.INTERRUPTED);
	}

	@Override
	protected void onInput(InputAction action) {
		switch (action) {
			case LEFT_PRESS -> {
				if (holding()) startThrow();
				else pressedAt = age;
			}
			case LEFT_RELEASE -> {
				if (pressedAt >= 0) {
					pressedAt = -1;
					strike();
				}
			}
			case RIGHT_PRESS -> {
				if (holding()) startThrow();
				else strike();
			}
			case SNEAK -> {
				if (bender.player() != null) Koizilla.sneak(bender.player());
			}
			default -> {
			}
		}
	}

	private boolean holding() {
		return held != null || !lump.isEmpty();
	}

	private boolean busy() {
		return pending != 0 || age < busyUntil;
	}

	@Override
	protected void onTick() {
		body = Koizilla.body(entity());
		if (body == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		ConfigTree.Section c = cfg();
		if (pending != 0 && age >= pendingAt) {
			int what = pending;
			pending = 0;
			land(what, c);
		}
		// a press that is still down becomes a grab
		if (pressedAt >= 0 && !busy() && !holding() && age - pressedAt >= c.i("grabHoldTicks")) {
			pressedAt = -1;
			startGrab(c);
		}
		if (held != null && (!held.isAlive() || held.getVehicle() != body || age - heldSince > c.i("holdMaxTicks"))) letGo();
		landThrown(c);
	}

	// ------------------------------------------------------------------ aiming

	private double reach() {
		return cfg().d("reach") * body.fullHeight();
	}

	/** Where the player looks, up to {@code range} blocks: the first block (or water) hit, or the end of the reach. */
	private Vec3 lookPoint(double range) {
		LivingEntity e = entity();
		Vec3 eye = e.getEyePosition();
		Vec3 end = eye.add(e.getLookAngle().scale(range));
		HitResult hit = level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
		return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
	}

	/**
	 * Where a smash lands (decision 127): on the ground the player looks at, brought between {@code smashNear} and
	 * {@code smashFar} body heights out from the giant's axis, where its fists can reach the ground. Looking at the ground
	 * further out than the fists reach used to aim the blow at a point in the air.
	 */
	private Vec3 smashPoint(ConfigTree.Section c) {
		LivingEntity e = entity();
		double h = body.fullHeight();
		Vec3 axis = body.position();
		Vec3 looked = lookPoint(reach() * 3.0);
		Vec3 flat = new Vec3(looked.x - axis.x, 0, looked.z - axis.z);
		double d = flat.length();
		Vec3 dir = d < 1e-3 ? lookFlat() : flat.scale(1.0 / d);
		Vec3 spot = axis.add(dir.scale(Mth.clamp(d, c.d("smashNear") * h, c.d("smashFar") * h)));
		// down from the height of the chest to the ground there (or the foot of the body if there is none in reach)
		Vec3 top = new Vec3(spot.x, Math.max(axis.y, looked.y + 1.0), spot.z);
		HitResult down = level().clip(new ClipContext(top, new Vec3(spot.x, body.baseY(1f) - h * 0.3, spot.z), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.ANY, e));
		return down.getType() == HitResult.Type.MISS ? new Vec3(spot.x, body.baseY(1f), spot.z) : down.getLocation();
	}

	/** The creature under the crosshair that the giant may strike or grab, or null. */
	private LivingEntity lookedAt(double range, double degrees, boolean grab) {
		LivingEntity me = entity();
		return Aim.entity(me, range, degrees, e -> Koizilla.target(me, e) && (!grab || !Koizilla.unstoppable(e)));
	}

	// ------------------------------------------------------------------ blows

	/** A click: a punch, or with the eyes on the ground a two-fisted smash. */
	private void strike() {
		if (busy() || body == null) return;
		ConfigTree.Section c = cfg();
		LivingEntity me = entity();
		facing = lookFlat();
		if (me.getXRot() >= c.f("smashPitch")) {
			aim = smashPoint(c);
			arm = KoizillaEntity.BOTH;
			begin(KoizillaEntity.SMASH, c.i("smashHitTick"), c.i("smashTicks"));
			BendingSounds.play(me, "koizilla.swing", 1.6f);
			return;
		}
		LivingEntity target = lookedAt(reach(), c.d("aimDegrees"), false);
		Vec3 point = lookPoint(reach());
		if (target != null) {
			Vec3 centre = target.getBoundingBox().getCenter();
			if (centre.distanceToSqr(me.getEyePosition()) <= point.distanceToSqr(me.getEyePosition()) + 4) point = centre;
		}
		aim = point;
		arm = leftNext ? KoizillaEntity.LEFT : KoizillaEntity.RIGHT;
		leftNext = !leftNext;
		begin(KoizillaEntity.PUNCH, c.i("punchHitTick"), c.i("punchTicks"));
		BendingSounds.play(me, "koizilla.swing", 1.2f);
	}

	private void begin(int action, int hitTick, int ticks) {
		body.act(action, arm, aim);
		pending = action;
		pendingAt = age + hitTick;
		busyUntil = age + ticks;
	}

	/** The moment of an action: the fist arrives, the hand closes, the arm lets go. */
	private void land(int action, ConfigTree.Section c) {
		switch (action) {
			case KoizillaEntity.PUNCH -> punch(c);
			case KoizillaEntity.SMASH -> smash(c);
			case KoizillaEntity.GRAB -> take(c);
			case KoizillaEntity.THROW -> release(c);
			default -> {
			}
		}
	}

	private void punch(ConfigTree.Section c) {
		ServerLevel level = level();
		Vec3 from = body.shoulder(arm);
		Vec3 dir = aim.subtract(from);
		dir = dir.lengthSqr() < 1e-4 ? facing : dir.normalize();
		double r = c.d("fistRadius");
		boolean hit = hurtRound(aim, r, c.f("punchDamage"), dir, c.d("punchKnockback"), 0.35);
		dent(level, aim, dir, c.d("punchDentRadius"), c.f("punchHardness"), c.i("punchDebris"));
		BendingSounds.play(level, aim, "koizilla.punch_hit", 2.6f);
		Cinematics.shake(level, aim, r * 10, 0.55f, 10);
		Koizilla.far(level, "koizilla.punch_hit", aim, dir, (float) r, groundAt(level, aim, dir));
		fired(hit);
	}

	private void smash(ConfigTree.Section c) {
		ServerLevel level = level();
		double r = c.d("smashRadius"), crater = c.d("smashCraterRadius");
		Vec3 left = new Vec3(facing.z, 0, -facing.x);
		boolean hit = hurtRound(aim, r, c.f("smashDamage"), null, c.d("smashKnockback"), c.d("smashLift"));
		if (!harmless()) {
			// a bowl under each fist, cracks running out, and a ring of force that tears up what stands round them
			for (int side = -1; side <= 1; side += 2) {
				Vec3 fist = aim.add(left.scale(side * crater * 0.75));
				Craters.blast(level, BlockPos.containing(fist), crater, c.d("smashCraterDepth"), c.f("smashHardness"), false, c.i("smashFissures"));
			}
			Craters.blastWave(level, BlockPos.containing(aim), crater * 1.6, r * c.d("smashWaveScale"), c.i("smashWaveTicks"), c.i("smashWaveStrip"),
					c.f("smashHardness"), c.f("smashWaveFarHardness"), 0);
		}
		BendingSounds.play(level, aim, "koizilla.smash_hit", 3.2f);
		Cinematics.shake(level, aim, r * 8, 1f, 24);
		Koizilla.far(level, "koizilla.smash_hit", aim, facing, (float) r, groundAt(level, aim, new Vec3(0, -1, 0)));
		fired(hit);
	}

	/** The block a blow struck (its state id; 0: air), so the clients throw rubble of it. */
	private static int groundAt(ServerLevel level, Vec3 at, Vec3 dir) {
		for (double k = 0.3; k <= 2.5; k += 0.7) {
			BlockPos p = BlockPos.containing(at.add(dir.scale(k)));
			net.minecraft.world.level.block.state.BlockState s = level.getBlockState(p);
			if (!s.isAir()) return net.minecraft.world.level.block.Block.getId(s);
		}
		return 0;
	}

	/**
	 * Hurts everyone within {@code r} of {@code at}, less towards the edge, and throws them: along {@code dir}, or
	 * away from the middle when {@code dir} is null. Returns true if anyone was hurt.
	 */
	private boolean hurtRound(Vec3 at, double r, float damage, Vec3 dir, double knockback, double lift) {
		if (harmless()) return false;
		LivingEntity me = entity();
		boolean any = false;
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r + 2), e -> Koizilla.target(me, e))) {
			double d = Math.sqrt(e.getBoundingBox().distanceToSqr(at));
			if (d > r) continue;
			float fall = (float) (1 - 0.5 * d / r);
			if (BendingDamage.pierce(bender, e, def, BendingDamage.Kind.WATER, damage * fall) > 0) any = true;
			Vec3 push = dir;
			if (push == null) {
				Vec3 away = e.position().subtract(at);
				push = new Vec3(away.x, 0, away.z);
			}
			push = new Vec3(push.x, 0, push.z);
			push = push.lengthSqr() < 1e-4 ? facing : push.normalize();
			BendingDamage.knockback(bender, e, push, knockback * fall, lift * fall);
		}
		return any;
	}

	/**
	 * The pit a blow drives into whatever it hits: an oval longer along the blow, its edge ragged, sunk a little past
	 * the surface. The blocks of its rim are thrown out as rubble (they fall and land as blocks); the rest is gone.
	 */
	private void dent(ServerLevel level, Vec3 at, Vec3 dir, double radius, float hardness, int debris) {
		if (harmless() || !BlockJobs.griefing(level) || radius <= 0) return;
		Vec3 centre = at.add(dir.scale(radius * 0.35));
		BlockPos base = BlockPos.containing(centre);
		int reach = (int) Math.ceil(radius * 1.3);
		List<BlockPos> rim = new ArrayList<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dy = -reach; dy <= reach; dy++) {
				for (int dz = -reach; dz <= reach; dz++) {
					double along = dx * dir.x + dy * dir.y + dz * dir.z;
					double sx = dx - dir.x * along, sy = dy - dir.y * along, sz = dz - dir.z * along;
					double d = Math.sqrt(along * along / 1.6 + sx * sx + sy * sy + sz * sz);
					p.set(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
					double edge = radius * (0.8 + 0.3 * hash(p));
					if (d > edge) continue;
					BlockState s = level.getBlockState(p);
					if (!BlockJobs.breakable(level, p, s, hardness)) continue;
					if (d > edge - 1.3 && along < 0) rim.add(p.immutable());
					else BlockJobs.blast(level, p, hardness);
				}
			}
		}
		Collections.shuffle(rim, new java.util.Random(base.asLong()));
		RandomSource rnd = level.getRandom();
		for (int i = 0; i < rim.size(); i++) {
			BlockPos q = rim.get(i);
			if (i >= debris) {
				BlockJobs.blast(level, q, hardness);
				continue;
			}
			BlockState s = level.getBlockState(q);
			if (s.isAir()) continue;
			FallingBlockEntity block = FallingBlockEntity.fall(level, q, s);
			block.dropItem = false;
			// back out of the pit, the way the fist came, and to the sides
			Vec3 out = Vec3.atCenterOf(q).subtract(centre).normalize().scale(0.5).subtract(dir.scale(0.45 + rnd.nextDouble() * 0.4));
			block.setDeltaMovement(out.x, Math.abs(out.y) + 0.35 + rnd.nextDouble() * 0.5, out.z);
		}
	}

	/** A steady number 0..1 for a block, so a pit's ragged edge is the same whichever way it is walked. */
	private static double hash(BlockPos p) {
		long h = p.getX() * 73428767L ^ p.getY() * 912931L ^ p.getZ() * 42317861L;
		h = (h ^ (h >>> 13)) * 1274126177L;
		return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0;
	}

	// ------------------------------------------------------------------ grabbing and throwing

	private void startGrab(ConfigTree.Section c) {
		LivingEntity me = entity();
		facing = lookFlat();
		arm = KoizillaEntity.RIGHT;
		grabTarget = lookedAt(reach(), c.d("grabDegrees"), true);
		if (grabTarget != null) {
			aim = grabTarget.getBoundingBox().getCenter();
		} else {
			Vec3 eye = me.getEyePosition();
			Vec3 end = eye.add(me.getLookAngle().scale(reach()));
			HitResult hit = level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
			if (hit.getType() == HitResult.Type.MISS) return; // nothing under the hand
			aim = hit.getLocation();
		}
		begin(KoizillaEntity.GRAB, c.i("grabTakeTick"), c.i("grabTicks"));
		BendingSounds.play(me, "koizilla.swing", 0.9f);
	}

	/** The hand closes: on the creature, or on a piece of the ground. */
	private void take(ConfigTree.Section c) {
		ServerLevel level = level();
		LivingEntity target = grabTarget;
		grabTarget = null;
		if (target != null) {
			if (harmless() || !Koizilla.target(entity(), target) || Koizilla.unstoppable(target)
					|| target.getBoundingBox().distanceToSqr(aim) > c.d("fistRadius") * c.d("fistRadius") * 4) return;
			target.stopRiding();
			if (!target.startRiding(body, true, true)) return;
			held = target;
			heldSince = age;
			body.setHold(KoizillaEntity.HOLD_ENTITY, "");
			BendingSounds.play(level, aim, "koizilla.grab", 2f);
			fired(true);
			return;
		}
		double radius = c.d("chunkRadius");
		float hardness = c.f("chunkHardness");
		// a ragged ball sunk into the ground under the hand: the blocks that are really there, as they lie
		Vec3 centre = aim.add(0, -radius * 0.45, 0);
		BlockPos origin = BlockPos.containing(centre);
		int reach = (int) Math.ceil(radius * 1.2);
		List<BlockPos> positions = new ArrayList<>();
		List<BlockState> states = new ArrayList<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dy = reach; dy >= -reach; dy--) {
			for (int dx = -reach; dx <= reach; dx++) {
				for (int dz = -reach; dz <= reach; dz++) {
					p.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
					double d = Math.sqrt(dx * dx + dy * dy * 1.25 + dz * dz);
					if (d > radius * (0.78 + 0.34 * hash(p))) continue;
					BlockState s = level.getBlockState(p);
					if (!BlockJobs.breakable(level, p, s, hardness)) continue;
					if (positions.size() >= BlockLump.MAX_BLOCKS) continue;
					positions.add(p.immutable());
					states.add(s);
				}
			}
		}
		if (positions.size() < c.i("chunkMinBlocks")) return; // a handful of dirt is not worth holding
		lump = BlockLump.encode(origin, positions, states);
		if (!harmless() && BlockJobs.griefing(level)) {
			for (BlockPos q : positions) BlockJobs.blast(level, q, hardness);
		}
		body.setHold(KoizillaEntity.HOLD_LUMP, lump);
		BendingSounds.play(level, aim, "koizilla.tear", 2.6f);
		Cinematics.shake(level, aim, radius * 10, 0.6f, 14);
		Koizilla.far(level, "koizilla.tear", aim, Vec3.ZERO, (float) radius, net.minecraft.world.level.block.Block.getId(states.get(0)));
		fired(true);
	}

	private void startThrow() {
		if (busy() || body == null) return;
		ConfigTree.Section c = cfg();
		facing = lookFlat();
		arm = KoizillaEntity.RIGHT;
		aim = lookPoint(c.d("throwRange"));
		begin(KoizillaEntity.THROW, c.i("throwReleaseTick"), c.i("throwTicks"));
		BendingSounds.play(entity(), "koizilla.swing", 1.4f);
	}

	/** The arm lets go: the lump flies in an arc to where the player looked, a creature is flung that way. */
	private void release(ConfigTree.Section c) {
		ServerLevel level = level();
		Vec3 from = body.holdPoint();
		Vec3 to = aim.subtract(from);
		double dist = Math.max(1, to.length());
		Vec3 dir = to.scale(1 / dist);
		if (!lump.isEmpty()) {
			double speed = c.d("chunkSpeed");
			// thrown a little high, so that gravity brings it down on the spot
			double lift = 0.5 * c.d("chunkGravity") * dist / speed;
			KoiChunk.spawn(level, bender, def, harmless(), lump, from.add(0, 2, 0), dir.scale(speed).add(0, lift, 0));
			lump = "";
			body.setHold(KoizillaEntity.HOLD_NONE, "");
			BendingSounds.play(level, from, "koizilla.throw", 2.4f);
			fired(true);
		} else if (held != null) {
			LivingEntity e = held;
			held = null;
			body.setHold(KoizillaEntity.HOLD_NONE, "");
			e.stopRiding();
			Motion.set(e, dir.scale(c.d("throwSpeed")).add(0, 0.2, 0));
			FallGuard.grant(e, c.i("throwFlightTicks") + 20);
			thrown.add(new Thrown(e, age));
			BendingSounds.play(level, from, "koizilla.throw", 2f);
			fired(true);
		}
	}

	/** Thrown creatures are hurt where they come down (or after {@code throwFlightTicks}, wherever they are). */
	private void landThrown(ConfigTree.Section c) {
		if (thrown.isEmpty()) return;
		for (Thrown t : new ArrayList<>(thrown)) {
			LivingEntity e = t.entity;
			int flown = age - t.at;
			if (!e.isAlive() || e.isRemoved()) {
				thrown.remove(t);
				continue;
			}
			boolean down = flown >= 4 && (e.onGround() || e.horizontalCollision || e.verticalCollision || e.isInWater());
			if (!down && flown < c.i("throwFlightTicks")) continue;
			thrown.remove(t);
			if (!down) continue;
			ServerLevel level = level();
			Vec3 at = e.position();
			BendingDamage.pierce(bender, e, def, BendingDamage.Kind.EARTH, c.f("throwDamage"));
			if (!e.isInWater()) Craters.blast(level, BlockPos.containing(at), c.d("throwCraterRadius"), 0.5, c.f("punchHardness"), false, 2);
			BendingSounds.play(level, at, "koizilla.chunk_impact", 1.6f);
			Cinematics.shake(level, at, 40, 0.5f, 10);
			Koizilla.far(level, "koizilla.punch_hit", at, new Vec3(0, -1, 0), (float) c.d("throwCraterRadius"), 0);
		}
	}

	/** Opens the hand: a held creature drops. */
	private void letGo() {
		if (held != null) {
			if (body != null && held.getVehicle() == body) held.stopRiding();
			FallGuard.grant(held, 200);
			held = null;
		}
		if (body != null && !body.isRemoved() && lump.isEmpty()) body.setHold(KoizillaEntity.HOLD_NONE, "");
	}

	@Override
	protected void onEnd(EndReason reason) {
		letGo();
		if (!lump.isEmpty() && body != null) {
			// the lump in its hand breaks up
			Koizilla.far(level(), "koizilla.tear", body.holdPoint(), Vec3.ZERO, (float) cfg().d("chunkRadius"), 0);
			lump = "";
			if (!body.isRemoved()) body.setHold(KoizillaEntity.HOLD_NONE, "");
		}
		thrown.clear();
	}
}
