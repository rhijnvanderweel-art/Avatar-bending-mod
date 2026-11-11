package com.avatarbending.ability.avatar;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.DamageReducers;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.PhoenixEntity;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.world.Craters;

/**
 * Phoenix Dive (Avatar State, fire 1-4; decisions 109, 114, 115). The avatar shapes a phoenix of fire and flies it:
 * their camera follows the bird from behind, a little further back than vanilla's third person ({@code cameraDistance};
 * the visual flag holds its entity id), and it flies where they look ({@code speed}, turning by {@code turnRate}),
 * while their own body stands still and takes {@code damageReduction} less damage. When it strikes a block or a
 * creature, presses the key again, flies too far ({@code maxDistance}) or too long ({@code maxTicks}), it explodes: a
 * big ball of fire ({@code radius}), a beam of fire from the sky that stabs into the impact point and stays there for
 * {@code beamTicks}, a crater blasted out at once with flames around it, impact frames and the screen shaking.
 *
 * <p>Decision 125: the explosion wrecks far more. The crater is bigger and breaks nearly everything, and from its rim
 * a blast wave runs out to {@code scorchRadius} over {@code scorchTicks} ({@link Craters#blastWave}): trees and
 * plants go, whatever stands up into it is torn down from the side it comes from, the ground is scorched and set
 * alight, and creatures out there are burnt and thrown when it reaches them.
 */
final class PhoenixDive extends AvatarMove {
	/** Benders flying a phoenix right now (their body takes less damage). */
	private static final Set<UUID> FLYING = new HashSet<>();
	private PhoenixEntity bird;
	private boolean exploded;

	PhoenixDive(Bender bender) {
		super(bender, Abilities.PHOENIX_DIVE);
	}

	static void init() {
		DamageReducers.add((target, source, amount) -> FLYING.contains(target.getUUID())
				? amount * (1f - BendingConfig.get().f("abilities.fire.phoenix_dive.damageReduction")) : amount);
	}

	@Override
	protected void begin() {
		ConfigTree.Section c = cfg();
		holdStill(true);
		playAnim("avatar/phoenix_cast");
		bird = ModEntities.PHOENIX.create(level(), EntitySpawnReason.TRIGGERED);
		if (bird == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		bird.init(bender, def, harmless());
		bird.setColor(bender.blueFire() ? 0x3F8CF0 : 0xFF7A1F);
		Vec3 at = handPos(1.5);
		bird.setPos(at.x, at.y, at.z);
		bird.setDeltaMovement(look().scale(c.d("speed")));
		bird.steer(look(), c.d("speed"), 1.0);
		level().addFreshEntity(bird);
		setVisual(bird.getId());
		FLYING.add(entity().getUUID());
		cue("fire.phoenix_cry");
	}

	@Override
	public boolean wantsRightPress(boolean sneaking) {
		return true;
	}

	@Override
	protected void onInput(InputAction action) {
		if (action == InputAction.RIGHT_PRESS || action == InputAction.LEFT_PRESS) explode(bird.position());
	}

	@Override
	public boolean wantsLeftClick() {
		return true;
	}

	@Override
	protected void onToggleOff() {
		if (bird != null) explode(bird.position());
		else finish(EndReason.TOGGLED_OFF);
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (bird == null || bird.isRemoved()) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		if (bird.struck() != null) {
			explode(bird.struck());
			return;
		}
		if (age > c.i("maxTicks") || bird.position().distanceTo(entity().position()) > c.d("maxDistance")) {
			explode(bird.position());
			return;
		}
		bird.steer(look(), c.d("speed"), c.d("turnRate"));
	}

	private void explode(Vec3 at) {
		if (exploded) return;
		exploded = true;
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		double radius = c.d("radius");
		double scorch = Math.max(radius, c.d("scorchRadius"));
		int scorchTicks = Math.max(1, c.i("scorchTicks"));
		boolean hit = false;
		if (!harmless()) {
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius),
					e -> e != entity() && e.isAlive() && !e.isSpectator())) {
				double d = e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(at);
				if (d > radius + e.getBbWidth()) continue;
				float dmg = (float) (c.d("damage") * (1.0 - 0.65 * Math.min(1.0, d / radius)));
				if (BendingDamage.pierce(bender, e, def, BendingDamage.Kind.FIRE, dmg) > 0) hit = true;
				BendingDamage.ignite(e, 8f);
				BendingDamage.knockback(bender, e, e.position().subtract(at), 1.6, 0.8);
			}
			Craters.blast(level, BlockPos.containing(at), c.d("craterRadius"), c.d("craterDepth"), (float) c.d("maxHardness"), true, c.i("fissures"));
			// decision 125: the blast wave rolls on far beyond the crater, tearing down and burning what stands in its way
			Craters.blastWave(level, BlockPos.containing(at), c.d("craterRadius") * 0.9, scorch, scorchTicks, c.i("scorchStrip"),
					(float) c.d("maxHardness"), (float) c.d("scorchHardness"), c.d("scorchFireChance"));
			scorchCreatures(level, at, radius, scorch, scorchTicks, c.f("scorchDamage"));
		}
		// the direction carries how far and how long the blast wave runs, so every client draws the same wall of fire
		farFx(level, "fire.phoenix_impact", at, new Vec3(scorch, scorchTicks, 0), (float) radius, bender.blueFire() ? 0x3F8CF0 : 0xFF7A1F, c.d("shakeRadius"),
				c.i("beamTicks"));
		cue("fire.phoenix_impact");
		Cinematics.quake(level, at, c.d("shakeRadius"), c);
		Cinematics.impactFrame(level, at, c.d("shakeRadius") * 0.6, 4);
		if (bird != null) bird.discard();
		fired(hit);
		startCooldown();
		finish(EndReason.FINISHED);
	}

	/**
	 * Beyond the fireball the blast wave still burns and throws whoever it reaches, when it reaches them: less the
	 * further out they stand.
	 */
	private void scorchCreatures(ServerLevel level, Vec3 at, double inner, double outer, int ticks, float damage) {
		LivingEntity user = entity();
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(outer),
				e -> e != user && e.isAlive() && !e.isSpectator())) {
			double d = e.position().distanceTo(at);
			if (d <= inner || d > outer) continue;
			double f = (d - inner) / Math.max(1.0, outer - inner);
			com.avatarbending.world.Scheduler.later(Math.max(1, (int) Math.round(ticks * f)), () -> {
				if (!e.isAlive() || e.level() != level) return;
				BendingDamage.pierce(bender, e, def, BendingDamage.Kind.FIRE, (float) (damage * (1.0 - 0.8 * f)));
				BendingDamage.ignite(e, 4f);
				BendingDamage.knockback(bender, e, e.position().subtract(at), 1.3 * (1.0 - 0.7 * f), 0.5);
			});
		}
	}

	@Override
	protected void end(EndReason reason) {
		FLYING.remove(entity().getUUID());
		if (bird != null && !bird.isRemoved()) bird.discard();
		playAnim("avatar/phoenix_end");
	}
}
