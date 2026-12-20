package com.avatarbending.ability.water;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Restraints;
import com.avatarbending.bender.Benders;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.DamageReducers;
import com.avatarbending.combat.Hover;
import com.avatarbending.mixin.MobAccess;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;
import com.avatarbending.water.WaterCombat;

/**
 * Everyone frozen by Deep Freeze. A frozen creature stays exactly where and how it was: position, facing, even its
 * animation (the client stops it, see the frozen visual flag). It cannot move, turn, attack or bend; mid-air it stays
 * in the air. Fire bending hitting the ice melts it. The full-moon freeze puts a whole group into one block of ice:
 * the next hit on any of them shatters it and deals {@code multiplier} times the damage to all of them.
 */
public final class Freezes {
	/** Visual flag on the frozen entity: 1 = own block of ice, 2+ = id of a shared block (full moon). */
	public static final String VISUAL = "water.frozen";

	private static final class Frozen {
		final LivingEntity entity;
		final Level level;
		final Vec3 pos;
		final float yRot, xRot, bodyRot, headRot;
		long until;
		final int group;
		final float multiplier;
		final boolean hovering;

		Frozen(LivingEntity e, long until, int group, float multiplier, boolean hovering) {
			this.entity = e;
			this.level = e.level();
			this.pos = e.position();
			this.yRot = e.getYRot();
			this.xRot = e.getXRot();
			this.bodyRot = e.yBodyRot;
			this.headRot = e.yHeadRot;
			this.until = until;
			this.group = group;
			this.multiplier = multiplier;
			this.hovering = hovering;
		}
	}

	private static final Map<UUID, Frozen> FROZEN = new HashMap<>();
	private static int nextGroup = 2;
	/** Set while a full-moon shatter spreads its damage, so the spread hits do not trigger again. */
	private static boolean spreading;

	private Freezes() {
	}

	public static void init() {
		DamageReducers.add(Freezes::onHurt);
		// a held creature cannot strike (slimes and magma cubes hurt by touch, outside their AI). Bending damage is not
		// a strike: a held bender cannot start anything, so it comes from what was already on its way (a falling Sky
		// Crash, a thrown boulder), which lands as usual
		DamageReducers.add((target, source, amount) -> source.getEntity() instanceof LivingEntity attacker
				&& source.getDirectEntity() == attacker && !source.is(BendingDamage.BENDING_TAG) && heldStill(attacker) ? 0f : amount);
	}

	private static boolean heldStill(LivingEntity e) {
		return Restraints.is(e, Restraints.Kind.FROZEN) || Restraints.is(e, Restraints.Kind.PUPPETED);
	}

	/** A new id for a full-moon block of ice holding several creatures. */
	public static int newGroup() {
		nextGroup = nextGroup >= 1_000_000 ? 2 : nextGroup + 1;
		return nextGroup;
	}

	public static boolean isFrozen(LivingEntity e) {
		return FROZEN.containsKey(e.getUUID());
	}

	/** Freezes a creature for {@code ticks}. {@code group} 0 = its own ice; {@code multiplier} > 1 = full-moon shatter. */
	public static void freeze(LivingEntity e, int ticks, int group, float multiplier) {
		if (!(e.level() instanceof ServerLevel level) || !e.isAlive()) return;
		if (com.avatarbending.combat.CutsceneGuard.isProtected(e)) return; // nobody freezes in a cutscene (decision 118)
		if (com.avatarbending.extension.Extensions.unstoppable(e)) return; // nor does a Koizilla (decisions 126, 138)
		long until = level.getGameTime() + ticks;
		Frozen old = FROZEN.get(e.getUUID());
		if (old != null) {
			old.until = Math.max(old.until, until);
			Restraints.restrain(e, Restraints.Kind.FROZEN, (int) (old.until - level.getGameTime()));
			return;
		}
		// players need flight to stay up without a kick; mobs are put back in place every tick (see hold), so they never
		// get NoGravity that could be saved with them
		boolean hover = e instanceof ServerPlayer && !e.onGround() && !e.isInWater();
		if (hover) Hover.start(e);
		FROZEN.put(e.getUUID(), new Frozen(e, until, group, multiplier, hover));
		Restraints.restrain(e, Restraints.Kind.FROZEN, ticks);
		Motion.set(e, Vec3.ZERO);
		e.clearFire();
		if (e instanceof Mob mob) {
			mob.getNavigation().stop();
			mob.getMoveControl().setWait();
			((MobAccess) mob).avatarbending$updateControlFlags();
		}
		Benders.setPublic(e, Benders.publicState(e).withVisual(VISUAL, group > 0 ? group : 1));
		Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0);
		Fx.send(level, "water.freeze", mid, Vec3.ZERO, Math.max(e.getBbWidth(), e.getBbHeight()), e.getId());
		BendingSounds.play(level, mid, "water.freeze", 1f);
	}

	/** Ends a freeze. {@code shatter} breaks the ice with a burst of shards; otherwise it melts. */
	public static void thaw(LivingEntity e, boolean shatter) {
		Frozen f = FROZEN.remove(e.getUUID());
		if (f == null) return;
		release(f, shatter);
	}

	private static void release(Frozen f, boolean shatter) {
		LivingEntity e = f.entity;
		Restraints.release(e, Restraints.Kind.FROZEN);
		if (f.hovering) Hover.stop(e);
		Benders.setPublic(e, Benders.publicState(e).withVisual(VISUAL, 0));
		if (e instanceof Mob mob) ((MobAccess) mob).avatarbending$updateControlFlags();
		if (e.level() instanceof ServerLevel level && e.isAlive()) {
			Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0);
			Fx.send(level, shatter ? "water.ice_shatter" : "water.ice_melt", mid, Vec3.ZERO, Math.max(e.getBbWidth(), e.getBbHeight()), 0);
			BendingSounds.play(level, mid, shatter ? "water.ice_shatter" : "water.ice_melt", 1f);
		}
	}

	/** Holds every frozen creature still. Called once per server tick, after entities moved. */
	public static void tick(MinecraftServer server) {
		if (FROZEN.isEmpty()) return;
		List<Frozen> done = new ArrayList<>();
		for (Iterator<Frozen> it = FROZEN.values().iterator(); it.hasNext(); ) {
			Frozen f = it.next();
			LivingEntity e = f.entity;
			if (e.isRemoved() || !e.isAlive()) {
				it.remove();
				Restraints.release(e, Restraints.Kind.FROZEN);
				if (f.hovering) Hover.stop(e); // a player who died frozen in the air respawns with their own flight state
				continue;
			}
			if (e.level() != f.level || e.level().getGameTime() >= f.until || e.isInLava()) {
				it.remove();
				done.add(f);
				continue;
			}
			hold(f);
		}
		for (Frozen f : done) release(f, false);
	}

	private static void hold(Frozen f) {
		LivingEntity e = f.entity;
		e.setDeltaMovement(Vec3.ZERO);
		e.resetFallDistance();
		if (e instanceof ServerPlayer p) {
			// players move on their own client, which keeps them still; only correct a real drift
			if (p.position().distanceToSqr(f.pos) > 0.36) p.connection.teleport(f.pos.x, f.pos.y, f.pos.z, f.yRot, f.xRot);
			return;
		}
		if (e.position().distanceToSqr(f.pos) > 1e-4) e.setPos(f.pos.x, f.pos.y, f.pos.z);
		e.setYRot(f.yRot);
		e.setXRot(f.xRot);
		e.yRotO = f.yRot;
		e.xRotO = f.xRot;
		e.yBodyRot = f.bodyRot;
		e.yBodyRotO = f.bodyRot;
		e.yHeadRot = f.headRot;
		e.yHeadRotO = f.headRot;
		if (e instanceof Mob mob) mob.getNavigation().stop();
	}

	/**
	 * Damage reducer hook: fire bending melts the ice (normal damage); a full-moon block of ice shatters on the next hit
	 * and every creature in it takes {@code multiplier} times the damage.
	 */
	private static float onHurt(LivingEntity target, DamageSource source, float amount) {
		Frozen f = FROZEN.get(target.getUUID());
		if (f == null || spreading) return amount;
		if (source.is(BendingDamage.Kind.FIRE.key())) {
			thaw(target, false);
			return amount;
		}
		if (f.multiplier <= 1f) return amount;
		List<Frozen> group = new ArrayList<>();
		for (Frozen other : FROZEN.values()) {
			if (other != f && f.group > 1 && other.group == f.group) group.add(other);
		}
		thaw(target, true);
		float boosted = amount * f.multiplier;
		if (target.level() instanceof ServerLevel level) {
			spreading = true;
			try {
				for (Frozen other : group) {
					thaw(other.entity, true);
					other.entity.hurtServer(level, source, boosted);
				}
			} finally {
				spreading = false;
			}
		}
		return boosted;
	}

	/** Soaked creatures within {@code radius} of a point (the full-moon freeze spreads to them). */
	public static List<LivingEntity> around(LivingEntity center, double radius) {
		return center.level().getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(radius),
				e -> e != center && e.isAlive() && !e.isSpectator() && e.distanceTo(center) <= radius);
	}

	/** Water puts out the soaked creature's fire too: used when the full-moon freeze spreads. */
	public static boolean wet(LivingEntity e) {
		return WaterCombat.isWet(e);
	}

	public static void clear() {
		for (Frozen f : new ArrayList<>(FROZEN.values())) {
			Restraints.release(f.entity, Restraints.Kind.FROZEN);
			if (f.hovering) Hover.stop(f.entity);
		}
		FROZEN.clear();
	}
}
