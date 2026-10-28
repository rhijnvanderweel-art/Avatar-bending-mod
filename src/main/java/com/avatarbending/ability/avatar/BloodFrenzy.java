package com.avatarbending.ability.avatar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.Aim;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.Restraints;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.mixin.MobAccess;
import com.avatarbending.net.Fx;

/**
 * Blood Frenzy (Avatar State, bloodbending 1; decision 109): the avatar seizes the blood of every creature around
 * the player they look at and turns all of them on that player for {@code durationTicks}: within {@code radius} of the
 * victim, every mob there is (and every one that comes near) hunts them together, hostile or not: zombies and
 * skeletons with their own attacks, wolves and golems too, and cows, pigs, villagers and the like are driven at the
 * victim by the bloodbending itself and ram them. Bosses join in too (decision 115): the ender dragon strafes the victim,
 * all three wither heads lock on to them, a warden is made furious with them, and brain-driven mobs (piglins, hoglins,
 * goats and the like) get the victim as their attack target.
 */
final class BloodFrenzy extends AvatarMove {
	private record Frenzy(ServerPlayer victim, long until, ServerLevel level) {
	}

	private static final Map<UUID, Frenzy> FRENZIES = new HashMap<>();
	/** Mobs that cannot attack by themselves, driven by the frenzy: last bump per mob. */
	private static final Map<UUID, Long> LAST_RAM = new HashMap<>();
	private static final String SECTION = "abilities.blood.blood_frenzy";

	BloodFrenzy(Bender bender) {
		super(bender, Abilities.BLOOD_FRENZY);
	}

	static LivingEntity victim(Bender b) {
		ConfigTree.Section c = BendingConfig.get().section(SECTION);
		return Aim.entity(b.entity(), c.d("range"), c.d("aimDegrees"), e -> e instanceof Player p && !p.isSpectator() && !p.isCreative());
	}

	@Override
	protected void begin() {
		LivingEntity victim = harmless() ? null : victim(bender);
		playAnim("avatar/blood_frenzy");
		if (!(victim instanceof ServerPlayer p)) {
			finish(harmless() ? EndReason.FINISHED : EndReason.INTERRUPTED);
			return;
		}
		FRENZIES.put(p.getUUID(), new Frenzy(p, level().getGameTime() + cfg().i("durationTicks"), level()));
		farFx(level(), "blood.frenzy", p.position().add(0, 1, 0), Vec3.ZERO, (float) cfg().d("radius"), 0, cfg().d("radius") + 32);
		cue("blood.frenzy");
		fired(true);
		startCooldown();
		finish(EndReason.FINISHED);
	}

	/** Every server tick: each frenzy drives the mobs around its victim. */
	static void tickAll(MinecraftServer server) {
		if (FRENZIES.isEmpty()) return;
		ConfigTree.Section c = BendingConfig.get().section(SECTION);
		for (Frenzy f : new ArrayList<>(FRENZIES.values())) {
			ServerPlayer victim = f.victim;
			long now = f.level.getGameTime();
			if (now >= f.until || !victim.isAlive() || victim.hasDisconnected() || victim.level() != f.level || victim.isSpectator()) {
				FRENZIES.remove(victim.getUUID(), f);
				continue;
			}
			double radius = c.d("radius");
			List<Mob> mobs = f.level.getEntitiesOfClass(Mob.class, new AABB(victim.blockPosition()).inflate(radius),
					m -> m.isAlive() && m.distanceTo(victim) <= radius);
			for (Mob mob : mobs) drive(mob, victim, c, now);
			if (now % 20 == 0) {
				for (Mob mob : mobs) {
					Fx.send(f.level, "blood.pulse", mob.position().add(0, mob.getBbHeight() * 0.5, 0), Vec3.ZERO,
							Math.max(mob.getBbWidth(), mob.getBbHeight()), mob.getId());
				}
			}
		}
		if (server.getTickCount() % 200 == 0) LAST_RAM.clear();
	}

	private static void drive(Mob mob, ServerPlayer victim, ConfigTree.Section c, long now) {
		mob.setTarget(victim);
		// brain-driven mobs read their target from memory, not from setTarget
		if (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
			mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, victim);
		}
		if (mob instanceof EnderDragon dragon) {
			// the dragon flies its own phases: send it strafing at the victim, again after every pass
			if (dragon.getHealth() > 0 && now % c.i("dragonRetargetTicks") == 0) {
				dragon.getPhaseManager().setPhase(EnderDragonPhase.STRAFE_PLAYER);
				dragon.getPhaseManager().getPhase(EnderDragonPhase.STRAFE_PLAYER).setTarget(victim);
			}
			return;
		}
		if (mob instanceof WitherBoss wither) {
			// head 0 follows the target; the two side heads pick their own unless told
			wither.setAlternativeTarget(1, victim.getId());
			wither.setAlternativeTarget(2, victim.getId());
			return;
		}
		if (mob instanceof Warden warden) {
			if (now % 20 == 0) warden.increaseAngerAt(victim, c.i("wardenAnger"), false);
			warden.setAttackTarget(victim);
			return;
		}
		// a mob that attacks by itself (monsters, golems, wolves): pointing it at the victim is enough
		if (mob instanceof Enemy || mob instanceof NeutralMob) return;
		// the rest have no attack: the bloodbending walks them into the victim and rams them into it
		Restraints.restrain(mob, Restraints.Kind.PUPPETED, 5);
		((MobAccess) mob).avatarbending$updateControlFlags();
		mob.getNavigation().moveTo(victim, c.d("speed"));
		mob.getNavigation().tick();
		mob.getLookControl().setLookAt(victim);
		mob.getLookControl().tick();
		mob.getMoveControl().tick();
		mob.getJumpControl().tick();
		double reach = mob.getBbWidth() * 0.5 + victim.getBbWidth() * 0.5 + c.d("reach");
		if (mob.distanceTo(victim) > reach) return;
		Long last = LAST_RAM.get(mob.getUUID());
		if (last != null && now - last < c.i("attackInterval")) return;
		LAST_RAM.put(mob.getUUID(), now);
		float damage = mob.getAttribute(Attributes.ATTACK_DAMAGE) != null
				? (float) Math.max(c.d("attackDamage"), mob.getAttributeValue(Attributes.ATTACK_DAMAGE)) : c.f("attackDamage");
		if (victim.hurtServer((ServerLevel) victim.level(), victim.level().damageSources().mobAttack(mob), damage)) {
			Vec3 push = victim.position().subtract(mob.position());
			if (push.lengthSqr() > 1e-4) com.avatarbending.util.Motion.add(victim, push.normalize().scale(0.4).add(0, 0.2, 0));
		}
	}

	static void forget(UUID player) {
		FRENZIES.remove(player);
	}

	static void clear() {
		FRENZIES.clear();
		LAST_RAM.clear();
	}
}
