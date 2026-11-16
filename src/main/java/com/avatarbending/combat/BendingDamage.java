package com.avatarbending.combat;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.util.Motion;

/**
 * Every bending hit goes through here. The damage types are tagged {@code bypasses_armor},
 * {@code bypasses_enchantments}, {@code no_knockback} and {@code bypasses_cooldown}: armor points, toughness and armor
 * enchantments never reduce bending damage, and knockback is applied by us with a fixed strength that ignores
 * knockback resistance. Ability-based defenses (shields, walls, stone armor, Wind Sphere, Flame Guard) are checked
 * first, except against lightning, which nothing blocks.
 */
public final class BendingDamage {
	public static final TagKey<DamageType> BENDING_TAG = TagKey.create(Registries.DAMAGE_TYPE, AvatarBending.id("bending"));

	public enum Kind {
		AIR, WATER, FIRE, EARTH, LIGHTNING, ICE, BLOOD;

		public ResourceKey<DamageType> key() {
			return ResourceKey.create(Registries.DAMAGE_TYPE, AvatarBending.id(name().toLowerCase(java.util.Locale.ROOT)));
		}

		public static Kind of(Element element) {
			return switch (element) {
				case AIR -> AIR;
				case WATER -> WATER;
				case FIRE -> FIRE;
				case EARTH, AVATAR -> EARTH;
			};
		}
	}

	/** A pluggable defense (shield, wall, armor). Returns the damage left after the defense (0 = fully blocked). */
	public interface Defense {
		float apply(LivingEntity target, Bender attacker, AbilityDef ability, Kind kind, float amount, Vec3 from);
	}

	private static final List<Defense> DEFENSES = new ArrayList<>();
	/** Targets that bending knockback cannot move right now (inside a Wind Sphere, later stone armor ...). */
	private static final List<java.util.function.Predicate<LivingEntity>> KNOCKBACK_GUARDS = new ArrayList<>();

	private BendingDamage() {
	}

	public static void addDefense(Defense d) {
		DEFENSES.add(d);
	}

	public static void addKnockbackGuard(java.util.function.Predicate<LivingEntity> guard) {
		KNOCKBACK_GUARDS.add(guard);
	}

	/**
	 * Damages {@code target} with a bending ability. Applies avatar/main-element/blue-fire multipliers, runs ability
	 * defenses, then deals armor-ignoring damage. Returns the damage dealt (0 if blocked or the target was immune).
	 */
	public static float hurt(Bender attacker, LivingEntity target, AbilityDef ability, Kind kind, float base) {
		if (target == attacker.entity() || !target.isAlive()) return 0;
		ServerLevel level = attacker.level();
		float amount = base * Modifiers.damage(attacker, ability) * againstCreature(target) * againstBeam(ability, target);
		Vec3 from = attacker.entity().position();
		if (kind != Kind.LIGHTNING) { // Lightning Strike goes through every shield, sphere and guard
			for (Defense d : DEFENSES) {
				amount = d.apply(target, attacker, ability, kind, amount, from);
				if (amount <= 0) return 0;
			}
		}
		DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(kind.key()),
				attacker.entity(), attacker.entity());
		boolean hadArmor = target.getArmorValue() > 0;
		cookIfFire(target, kind);
		if (!target.hurtServer(level, source, amount)) return 0;
		lastStand(attacker, target);
		if (hadArmor) Achievements.fire(attacker.player(), Achievements.ARMOR_HIT);
		return amount;
	}

	/**
	 * Damage that goes through every shield, sphere and guard (the Avatar State's giant moves, decision 109): the same
	 * multipliers as {@link #hurt}, but no defense is asked.
	 */
	public static float pierce(Bender attacker, LivingEntity target, AbilityDef ability, Kind kind, float base) {
		if (target == attacker.entity() || !target.isAlive()) return 0;
		ServerLevel level = attacker.level();
		float amount = base * Modifiers.damage(attacker, ability) * againstCreature(target) * againstBeam(ability, target);
		DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(kind.key()),
				attacker.entity(), attacker.entity());
		cookIfFire(target, kind);
		if (!target.hurtServer(level, source, amount)) return 0;
		lastStand(attacker, target);
		return amount;
	}

	/** The beams (decision 129): what pours damage on whoever stands in it for as long as it is held. */
	private static final java.util.Set<String> BEAMS = java.util.Set.of("fire.inferno_blast", "fire.flame_stream", "water.water_cannon",
			"air.gale_cannon");

	/**
	 * How much of a beam's damage reaches {@code target} (decision 129). A player can step out of a beam or shield
	 * themselves; the mod's people cannot, so a beam melted bosses in seconds: against a bender
	 * {@code combat.beams.vsBender} of it, against a boss (Hama, Iroh, Koh) {@code vsBoss}. Anything else takes all of it.
	 */
	public static float againstBeam(AbilityDef ability, LivingEntity target) {
		if (ability == null || !BEAMS.contains(ability.id()) || target instanceof net.minecraft.world.entity.player.Player) return 1f;
		com.avatarbending.config.ConfigTree.Section c = com.avatarbending.config.BendingConfig.get().section("combat.beams");
		if (target instanceof com.avatarbending.spirit.koh.Koh || (target instanceof com.avatarbending.npc.BenderNpc npc
				&& npc.variant().kind() == com.avatarbending.npc.NpcVariant.Kind.CHARACTER)) return c.f("vsBoss");
		if (target instanceof com.avatarbending.npc.BenderNpc || target instanceof Benders.BenderProvider) return c.f("vsBender");
		return 1f;
	}

	/** Creatures the mod treats as big game: bending hits them harder (decision 128). */
	public static final TagKey<net.minecraft.world.entity.EntityType<?>> BIG_GAME = TagKey.create(Registries.ENTITY_TYPE, AvatarBending.id("big_game"));

	/**
	 * How much harder bending hits {@code target} than a player (decision 128): players and the mod's own people (Koh
	 * too, decision 129) take the plain damage (it is kept low so nobody is one-shot through armor that does not count); every other creature takes
	 * {@code combat.mobs.damageMultiplier} times as much, big game ({@link #BIG_GAME}) {@code bigGameMultiplier} times,
	 * and a creature with a lot of health a little more again.
	 */
	public static float againstCreature(LivingEntity target) {
		if (target instanceof net.minecraft.world.entity.player.Player || target instanceof Benders.BenderProvider
				|| target instanceof com.avatarbending.npc.BenderNpc || target instanceof com.avatarbending.spirit.koh.Koh) return 1f;
		com.avatarbending.config.ConfigTree.Section c = com.avatarbending.config.BendingConfig.get().section("combat.mobs");
		float m = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(target.getType()).is(BIG_GAME)
				? c.f("bigGameMultiplier") : c.f("damageMultiplier");
		float over = target.getMaxHealth() - c.f("healthFrom");
		if (over > 0) m *= 1f + Math.min(c.f("healthBonusMax"), over / Math.max(1f, c.f("healthPer")));
		return m;
	}

	/**
	 * Animals hit by fire bending are set alight for a moment first, so one that dies drops its meat cooked (vanilla
	 * cooks the drops of an animal that burns when it dies; decision 115).
	 */
	private static void cookIfFire(LivingEntity target, Kind kind) {
		if (kind == Kind.FIRE && target instanceof net.minecraft.world.entity.animal.Animal && !target.fireImmune()) {
			target.igniteForSeconds(Math.max(1f, target.getRemainingFireTicks() / 20f));
		}
	}

	/**
	 * Flame Guard turning a blocked attack back on its attacker: exactly {@code amount}, as fire from the guard. It goes
	 * past every defense, so it can never be blocked and bounced back again (two guards would trade it forever).
	 */
	public static float reflect(Bender guard, LivingEntity target, float amount) {
		if (target == guard.entity() || !target.isAlive() || amount <= 0) return 0;
		ServerLevel level = guard.level();
		DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Kind.FIRE.key()),
				guard.entity(), guard.entity());
		cookIfFire(target, Kind.FIRE);
		return target.hurtServer(level, source, amount) ? amount : 0;
	}

	/**
	 * True if {@code e} shares a ride with the bender (the horse or happy ghast they sit on, someone riding with them):
	 * bending leaves its own mount alone, as it leaves the bender alone.
	 */
	public static boolean sameRide(net.minecraft.world.entity.Entity bender, net.minecraft.world.entity.Entity e) {
		return bender != e && bender.getRootVehicle() == e.getRootVehicle();
	}

	/** Sets a target on fire, unless it has Ember Skin (fire benders and fire-main avatars only burn from damage). */
	/** Decision 128: a player who kills a player or a bender with bending while on their last hearts ("Last Stand"). */
	private static void lastStand(Bender attacker, LivingEntity target) {
		net.minecraft.server.level.ServerPlayer p = attacker.player();
		if (p == null || !target.isDeadOrDying()) return;
		if (!(target instanceof net.minecraft.world.entity.player.Player || target instanceof com.avatarbending.npc.BenderNpc)) return;
		if (p.getHealth() <= com.avatarbending.config.BendingConfig.get().f("combat.lastStandHealth")) {
			com.avatarbending.advancement.Achievements.fire(p, com.avatarbending.advancement.Achievements.LAST_STAND);
		}
	}

	public static void ignite(LivingEntity target, float seconds) {
		Bender b = Benders.of(target);
		if (b != null && b.hasPassive(Element.FIRE)) return;
		// decision 121: bending fire burns far shorter than lava or a fire block, so spamming Fireball cannot stack up
		// burn damage; it still burns a little (fire.igniteScale, at most fire.igniteMaxSeconds)
		var c = com.avatarbending.config.BendingConfig.get();
		float burn = Math.min(seconds * c.f("fire.igniteScale"), c.f("fire.igniteMaxSeconds"));
		if (burn > 0) target.igniteForSeconds(burn);
	}

	/**
	 * Fixed knockback: the same push for everyone (armor and knockback resistance ignored), boosted in water and
	 * lava so it travels the same distance there.
	 */
	public static void knockback(Bender attacker, LivingEntity target, Vec3 direction, double strength, double lift) {
		if (CutsceneGuard.isProtected(target)) return; // decision 118: nothing moves someone in a cutscene
		for (var guard : KNOCKBACK_GUARDS) {
			if (guard.test(target)) return;
		}
		double s = strength * Modifiers.knockback(attacker);
		if (target.isInWater() || target.isInLava()) s *= BendingConfig.get().d("combat.fluidKnockbackCompensation");
		Vec3 flat = new Vec3(direction.x, 0, direction.z);
		if (flat.lengthSqr() < 1e-6) flat = new Vec3(0, 0, 0);
		else flat = flat.normalize();
		Vec3 push = flat.scale(s).add(0, lift, 0);
		target.setDeltaMovement(target.getDeltaMovement().scale(0.25));
		Motion.add(target, push); // also reaches a player target's own client
	}
}
