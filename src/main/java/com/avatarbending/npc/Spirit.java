package com.avatarbending.npc;

import java.util.List;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.world.Scheduler;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;
import com.avatarbending.spirit.wilds.WildsBlocks;
import com.avatarbending.spirit.wilds.WildsEntities;

/**
 * A wild spirit of the spirit wilds (decision 128). Five kinds, each with its own Blender model and its own attack,
 * timed to the attack animation's blow frame ({@code models/mesh/creatures.json}):
 * <ul>
 * <li>the lantern wisp floats and, close by, flares: a burst of light that burns and blinds everyone round it;</li>
 * <li>the hollow stag charges with its antlers lowered and throws what it hits;</li>
 * <li>the ink serpent swims through the air, spits ink from a distance (blinding, if it lands) and bites up close;</li>
 * <li>the mask watcher stares (decision 129): it hangs still, always facing the nearest player, and creeps closer while
 * they look away; look straight at it for a second and it is behind your back, striking (weakening) and draining your
 * life into its own, then gone again to stare from further off;</li>
 * <li>the stone crab is slow and hard, and slams both claws down: a shock of crystals that slows.</li>
 * </ul>
 * Decision 129 added three for the new lands, each with its own way of hunting:
 * <ul>
 * <li>the bog lurker (the Lantern Marsh) lies hidden in the water, only its two eyes and the lure over its brow
 * showing; come near and it rises, lunges and grabs you, dragging you down and hurting you every second until you hurt
 * it enough to break free or it lets go, then sinks and waits somewhere else;</li>
 * <li>the root warden (the Elder Grove) stands like a dead stump until someone comes close or hits it; awake, it walks
 * after them, sweeps them away up close and, from further off, slams the ground: cracks run to where they stand and
 * roots burst up there a moment later, holding whoever did not move;</li>
 * <li>the petal swarm (the Petal Drifts) is a cloud of glowing moths that settles on you, stinging and blinding;
 * each blow splits it into two smaller swarms (twice), and fire hurts it double.</li>
 * </ul>
 * They only notice someone close ({@code spirits.<kind>.sight}, never far), come in ones and twos round players in the
 * spirit wilds ({@code SpiritSpawner}) and are never saved.
 */
public class Spirit extends PathfinderMob {
	public enum Kind {
		WISP("lantern_wisp", true, 1.2), STAG("hollow_stag", false, 0), SERPENT("ink_serpent", true, 0.9), WATCHER("mask_watcher", true, 0.15),
		CRAB("stone_crab", false, 0),
		// decision 129: the spirits of the new lands
		LURKER("bog_lurker", false, 0), WARDEN("root_warden", false, 0), SWARM("petal_swarm", true, 1.2);

		public final String id;
		public final boolean floats;
		/** How high over the ground a floating kind keeps itself. */
		public final double hover;

		Kind(String id, boolean floats, double hover) {
			this.id = id;
			this.floats = floats;
			this.hover = hover;
		}

		public ConfigTree.Section cfg() {
			return BendingConfig.get().section("spirits." + id);
		}
	}

	/** What it is doing: moving (the loop) or attacking (the one-shot animation from {@link #animStart()}). */
	public static final int MOVE = 0, ATTACK = 1;
	private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(Spirit.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> ANIM_START = SynchedEntityData.defineId(Spirit.class, EntityDataSerializers.INT);
	/** Decision 129: the bog lurker hiding in the water, the root warden asleep as a stump. */
	private static final EntityDataAccessor<Boolean> HIDDEN = SynchedEntityData.defineId(Spirit.class, EntityDataSerializers.BOOLEAN);
	/** Decision 129: how often a petal swarm has split (0 the whole swarm, smaller after each split). */
	private static final EntityDataAccessor<Integer> GENERATION = SynchedEntityData.defineId(Spirit.class, EntityDataSerializers.INT);
	/** The bog lurker holding someone: the attack's last pose is kept (decision 129). */
	public static final int HOLD = 2;

	private final Kind kind;
	private int cooldown, attackAge = -1, alone, blinkCooldown;
	/** The mask watcher (decision 129): how long the player it watches has been looking straight at it. */
	private int stared;
	/** The mask watcher: the one it is behind, striking (a creative player too, who the blow cannot hurt). */
	private Player struck;
	private boolean ranged;
	private Vec3 wander;
	/** The bog lurker (decision 129): who it holds, for how long, the damage taken since, how long it has been up. */
	private LivingEntity held;
	private int holdAge, surfaced;
	private float hurtSinceGrab;
	/** The root warden (decision 129): where its roots will burst and when; how long it has had nobody to hunt. */
	private Vec3 snareAt;
	private int snareTimer, idle;
	/** The petal swarm (decision 129): ticks to its next sting. */
	private int sting;

	public Spirit(EntityType<? extends Spirit> type, Level level, Kind kind) {
		super(type, level);
		this.kind = kind;
		if (kind.floats) setNoGravity(true);
		// Mob's constructor calls registerGoals before kind is set: the goal that depends on the kind is added here
		else if (!level.isClientSide()) this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
		this.xpReward = 6;
	}

	public static AttributeSupplier.Builder attributes(Kind kind) {
		// the numbers are read again from the config when a spirit is made (attributes are fixed at registration)
		double armor = switch (kind) {
			case CRAB -> 10.0;
			case WARDEN -> 8.0;
			case LURKER -> 3.0;
			default -> 0.0;
		};
		double steady = kind == Kind.CRAB ? 0.8 : kind == Kind.WARDEN ? 1.0 : kind == Kind.LURKER ? 0.5 : 0.0;
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 12.0)
				.add(Attributes.ARMOR, armor).add(Attributes.KNOCKBACK_RESISTANCE, steady);
	}

	public Kind kind() {
		return kind;
	}

	/** Sets health, speed and sight from {@code spirits.<kind>} (called once when it appears). */
	public void configure() {
		ConfigTree.Section c = kind.cfg();
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(c.d("health"));
		setHealth((float) c.d("health"));
		getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(c.d("speed"));
		getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(c.d("sight"));
		if (kind == Kind.LURKER || kind == Kind.WARDEN) setHidden(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, MOVE);
		builder.define(ANIM_START, 0);
		builder.define(HIDDEN, false);
		builder.define(GENERATION, 0);
	}

	/** The bog lurker under water or the root warden asleep (decision 129). */
	public boolean hidden() {
		return this.entityData.get(HIDDEN);
	}

	private void setHidden(boolean hidden) {
		this.entityData.set(HIDDEN, hidden);
	}

	/** How often this petal swarm has split. */
	public int generation() {
		return this.entityData.get(GENERATION);
	}

	public int anim() {
		return this.entityData.get(ANIM);
	}

	public int animStart() {
		return this.entityData.get(ANIM_START);
	}

	private void setAnim(int anim) {
		// in game time, which every client shares (an entity's tickCount starts again on each client that sees it)
		this.entityData.set(ANIM_START, (int) level().getGameTime());
		this.entityData.set(ANIM, anim);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8f));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel server)) return;
		alone = server.getNearestPlayer(this, 96.0) != null ? 0 : alone + 1;
		if (alone > 600) {
			discard();
			return;
		}
		ConfigTree.Section c = kind.cfg();
		LivingEntity target = getTarget();
		if (target != null && (!target.isAlive() || CutsceneGuard.isProtected(target) || distanceTo(target) > c.d("sight") * 1.6
				|| (target instanceof Player p && (p.isCreative() || p.isSpectator())))) {
			setTarget(null);
			target = null;
		}
		if (cooldown > 0) cooldown--;
		if (blinkCooldown > 0) blinkCooldown--;
		if (kind == Kind.WATCHER) {
			if (attackAge >= 0) attacking(server, struck != null && struck.isAlive() ? struck : target, c);
			else watch(server, c);
			return;
		}
		if (kind == Kind.LURKER) {
			lurk(server, c);
			return;
		}
		if (kind == Kind.SWARM) {
			swarm(server, target, c);
			return;
		}
		if (kind == Kind.WARDEN) {
			if (hidden()) {
				// asleep as a stump: nothing moves until someone comes close
				getNavigation().stop();
				setDeltaMovement(getDeltaMovement().multiply(0, 1, 0));
				Player p = nearest(server, c.d("wakeRange"), true);
				if (p != null) wake(server, p);
				return;
			}
			if (snareTimer > 0 && --snareTimer == 0) erupt(server, c);
			idle = target == null ? idle + 1 : 0;
			if (idle > c.i("sleepAfter") && attackAge < 0) {
				setHidden(true);
				BendingSounds.play(server, position(), "spirit.root_warden_idle", 0.8f);
				return;
			}
		}
		if (kind.floats) steer(server, target, c);
		else if (target != null && attackAge < 0) getNavigation().moveTo(target, 1.15);
		if (attackAge >= 0) {
			attacking(server, target, c);
		} else if (target != null && cooldown == 0) {
			double d = distanceTo(target);
			boolean melee = d <= c.d("attackRange");
			boolean spit = (kind == Kind.SERPENT && !melee && d <= c.d("spitRange") && hasLineOfSight(target))
					|| (kind == Kind.WARDEN && !melee && d <= c.d("snareRange") && hasLineOfSight(target));
			if (melee || spit) {
				ranged = spit;
				attackAge = 0;
				setAnim(ATTACK);
				BendingSounds.play(server, position(), "spirit." + kind.id + "_attack", 1f);
			}
		}
	}

	/** Floating kinds: towards their prey (or a wandering point), keeping their height over the ground. */
	private void steer(ServerLevel server, LivingEntity target, ConfigTree.Section c) {
		Vec3 goal;
		if (target != null) {
			Vec3 to = target.position().subtract(position());
			double keep = kind == Kind.SERPENT && distanceTo(target) > c.d("attackRange") ? 0 : 0.8;
			goal = target.position().subtract(new Vec3(to.x, 0, to.z).normalize().scale(keep));
		} else {
			if (wander == null || position().distanceToSqr(wander) < 4 || random.nextInt(200) == 0) {
				wander = position().add(random.nextGaussian() * 8, 0, random.nextGaussian() * 8);
			}
			goal = wander;
		}
		int ground = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(goal.x), Mth.floor(goal.z));
		double y = Math.max(ground, target != null ? target.getY() : ground) + kind.hover + 0.3 * Mth.sin(tickCount * 0.08f);
		Vec3 want = new Vec3(goal.x - getX(), y - getY(), goal.z - getZ());
		double speed = c.d("speed") * (target != null ? 1.0 : 0.5);
		if (want.lengthSqr() > speed * speed) want = want.normalize().scale(speed);
		if (attackAge >= 0 && kind != Kind.SERPENT) want = want.scale(0.2);
		setDeltaMovement(getDeltaMovement().scale(0.7).add(want.scale(0.3)));
		Vec3 v = getDeltaMovement();
		if (v.horizontalDistanceSqr() > 1e-4 || target != null) {
			double fx = target != null ? target.getX() - getX() : v.x, fz = target != null ? target.getZ() - getZ() : v.z;
			float yaw = (float) (Mth.atan2(fz, fx) * (180 / Math.PI)) - 90f;
			setYRot(Mth.approachDegrees(getYRot(), yaw, 12f));
			this.yBodyRot = getYRot();
			this.yHeadRot = getYRot();
		}
	}

	/** The attack in progress: its blow lands on the animation's own frame. */
	private void attacking(ServerLevel server, LivingEntity target, ConfigTree.Section c) {
		int age = attackAge++;
		Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
		switch (kind) {
			case WISP -> {
				if (age == c.i("hitTick")) {
					Fx.send(server, "spirit.wisp_flare", position().add(0, kind.hover, 0), Vec3.ZERO, (float) c.d("burstRadius"), 0);
					for (LivingEntity e : prey(server, position().add(0, kind.hover, 0), c.d("burstRadius"))) {
						if (e.hurtServer(server, damageSources().indirectMagic(this, this), c.f("damage"))) {
							e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, c.i("blindTicks"), 0));
						}
					}
				}
			}
			case STAG -> {
				if (age < c.i("hitTick") && target != null) Motion.set(this, fwd.scale(c.d("chargeSpeed")).add(0, getDeltaMovement().y, 0));
				if (age == c.i("hitTick")) {
					for (LivingEntity e : prey(server, position().add(fwd.scale(1.4)).add(0, 1, 0), 1.9)) {
						if (e.hurtServer(server, damageSources().mobAttack(this), c.f("damage"))) {
							Motion.add(e, fwd.scale(c.d("knockback")).add(0, 0.45, 0));
						}
					}
					Fx.send(server, "spirit.stag_hit", position().add(fwd.scale(1.6)).add(0, 1, 0), fwd, 1f, 0);
				}
			}
			case SERPENT -> {
				if (age == c.i("hitTick") && target != null) {
					if (!ranged) {
						for (LivingEntity e : prey(server, position().add(fwd.scale(1.6)).add(0, 0.8, 0), 1.6)) {
							if (e.hurtServer(server, damageSources().mobAttack(this), c.f("damage"))) {
								e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, c.i("inkTicks"), 1));
							}
						}
					} else {
						spit(server, target, c);
					}
				}
			}
			case WATCHER -> {
				if (age == c.i("hitTick") && target != null && distanceTo(target) <= c.d("attackRange") + 1) {
					if (target.hurtServer(server, damageSources().indirectMagic(this, this), c.f("damage"))) {
						target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, c.i("weakTicks"), 0));
					}
				}
				if (age == c.i("drainTick") && target != null && distanceTo(target) <= c.d("attackRange") + 1.5) {
					if (target.hurtServer(server, damageSources().indirectMagic(this, this), c.f("drain"))) heal(c.f("drain"));
					Fx.send(server, "spirit.watcher_drain", target.position().add(0, 1, 0), position().add(0, 1.2, 0).subtract(target.position().add(0, 1, 0)),
							1f, 0);
				}
			}
			case WARDEN -> {
				if (age == c.i("hitTick")) {
					Vec3 at = position().add(fwd.scale(2.0));
					BendingSounds.play(server, at, "spirit.root_warden_slam", 1.3f);
					if (ranged && target != null) {
						// cracks run from its fists to where they stand; the roots burst there a moment later
						snareAt = target.position();
						snareTimer = c.i("snareDelay");
						Fx.send(server, "spirit.warden_cracks", at, snareAt.subtract(at), (float) c.d("rootRadius"), c.i("snareDelay"));
					} else {
						Fx.send(server, "spirit.warden_slam", at, fwd, (float) c.d("sweepRadius"), 0);
						for (LivingEntity e : prey(server, at.add(0, 0.8, 0), c.d("sweepRadius"))) {
							if (e.hurtServer(server, damageSources().mobAttack(this), c.f("damage"))) {
								Motion.add(e, fwd.scale(c.d("knockback")).add(0, 0.55, 0));
							}
						}
					}
				}
			}
			case LURKER -> {
				if (age < c.i("hitTick") && age >= 2 && target != null) {
					Vec3 to = target.position().subtract(position());
					Motion.set(this, new Vec3(to.x, 0, to.z).normalize().scale(c.d("lungeSpeed")).add(0, getDeltaMovement().y, 0));
				}
				if (age == c.i("hitTick") && target != null && distanceTo(target) <= c.d("attackRange") && !CutsceneGuard.isProtected(target)) {
					held = target;
					holdAge = 0;
					hurtSinceGrab = 0f;
					target.hurtServer(server, damageSources().mobAttack(this), c.f("damage"));
					BendingSounds.play(server, position(), "spirit.bog_lurker_grab", 1.3f);
					Fx.send(server, "spirit.lurker_splash", target.position(), Vec3.ZERO, 1.2f, 0);
				}
			}
			case SWARM -> {
			}
			case CRAB -> {
				if (age == c.i("hitTick")) {
					Vec3 at = position().add(fwd.scale(1.6));
					Fx.send(server, "spirit.crab_slam", at, fwd, (float) c.d("slamRadius"), 0);
					BendingSounds.play(server, at, "spirit.stone_crab_slam", 1.2f);
					for (LivingEntity e : prey(server, at.add(0, 0.5, 0), c.d("slamRadius"))) {
						if (e.hurtServer(server, damageSources().mobAttack(this), c.f("damage"))) {
							e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, c.i("slowTicks"), 1));
							Motion.add(e, new Vec3(0, 0.5, 0));
						}
					}
				}
			}
		}
		if (age >= c.i("attackTicks")) {
			attackAge = -1;
			cooldown = c.i("cooldown");
			setAnim(kind == Kind.LURKER && held != null ? HOLD : MOVE);
			if (kind == Kind.WATCHER && target != null) retreat(server, target, c);
		}
	}

	/** The nearest player within {@code range} that a spirit may hunt (creative players too when {@code anyone}). */
	private Player nearest(ServerLevel server, double range, boolean anyone) {
		Player best = null;
		double bd = range * range;
		for (Player p : server.players()) {
			if (p.isSpectator() || !p.isAlive() || CutsceneGuard.isProtected(p) || (!anyone && p.isCreative())) continue;
			double d = p.distanceToSqr(this);
			if (d < bd) {
				bd = d;
				best = p;
			}
		}
		return best;
	}

	private void face(Vec3 at) {
		Vec3 to = at.subtract(position());
		setYRot((float) (Mth.atan2(to.z, to.x) * (180 / Math.PI)) - 90f);
		this.yBodyRot = getYRot();
		this.yHeadRot = getYRot();
	}

	// ------------------------------------------------------------------ the bog lurker (decision 129)

	/** Hidden, it waits for someone to come near; up, it lunges and grabs; holding, it drags; then it sinks again. */
	private void lurk(ServerLevel server, ConfigTree.Section c) {
		if (held != null) {
			hold(server, c);
			return;
		}
		if (attackAge >= 0) {
			attacking(server, getTarget() != null ? getTarget() : struck, c);
			return;
		}
		if (hidden()) {
			getNavigation().stop();
			setDeltaMovement(getDeltaMovement().multiply(0.2, 1, 0.2));
			Player p = cooldown > 0 ? null : nearest(server, c.d("ambushRange"), true);
			if (p != null) rise(server, p);
			return;
		}
		LivingEntity target = getTarget();
		if (target != null && cooldown == 0 && distanceTo(target) <= c.d("ambushRange")) {
			rise(server, target);
			return;
		}
		if (target != null) getNavigation().moveTo(target, 1.0);
		if (++surfaced > c.i("sinkTicks")) sink(server, c);
	}

	private void rise(ServerLevel server, LivingEntity p) {
		setHidden(false);
		surfaced = 0;
		face(p.position());
		struck = p instanceof Player pl ? pl : null;
		if (!(p instanceof Player pl && pl.isCreative())) setTarget(p);
		attackAge = 0;
		setAnim(ATTACK);
		BendingSounds.play(server, position(), "spirit.bog_lurker_attack", 1.3f);
		Fx.send(server, "spirit.lurker_splash", position(), Vec3.ZERO, 1.6f, 0);
	}

	/** Holding someone: they are pulled into its grip and dragged down, hurt every second, until they break free. */
	private void hold(ServerLevel server, ConfigTree.Section c) {
		holdAge++;
		LivingEntity h = held;
		if (!h.isAlive() || h.level() != server || holdAge > c.i("holdTicks") || hurtSinceGrab >= c.f("breakFree") || distanceTo(h) > 6
				|| CutsceneGuard.isProtected(h)) {
			let(server, c);
			return;
		}
		face(h.position());
		Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
		Vec3 grip = position().add(fwd.scale(1.0)).add(0, 0.9 - Math.min(1.4, holdAge * 0.025), 0);
		Motion.set(h, grip.subtract(h.position()).scale(0.4));
		h.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 10, 4));
		if (holdAge % 20 == 0) {
			h.hurtServer(server, damageSources().mobAttack(this), c.f("dragDamage"));
			BendingSounds.play(server, h.position(), "spirit.bog_lurker_idle", 1f);
			Fx.send(server, "spirit.lurker_splash", h.position(), Vec3.ZERO, 0.7f, 0);
		}
	}

	/** It lets go (or is made to), and sinks a moment later. */
	private void let(ServerLevel server, ConfigTree.Section c) {
		held = null;
		setAnim(MOVE);
		cooldown = c.i("cooldown");
		surfaced = Math.max(0, c.i("sinkTicks") - 30);
	}

	/** Under again: into water nearby if there is any, where it waits hidden. */
	private void sink(ServerLevel server, ConfigTree.Section c) {
		surfaced = 0;
		Fx.send(server, "spirit.lurker_splash", position(), Vec3.ZERO, 1.2f, 0);
		for (int i = 0; i < 10; i++) {
			int x = Mth.floor(getX() + random.nextGaussian() * c.d("relocate")), z = Mth.floor(getZ() + random.nextGaussian() * c.d("relocate"));
			// (a column's loaded check at the creature's own height: y 0 lies outside the spirit wilds, -384 to -1)
			if (!server.isLoaded(new net.minecraft.core.BlockPos(x, getBlockY(), z))) continue;
			int y = server.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
			if (!server.getFluidState(new net.minecraft.core.BlockPos(x, y, z)).isEmpty()) {
				teleportTo(x + 0.5, y, z + 0.5);
				break;
			}
		}
		setTarget(null);
		struck = null;
		setHidden(true);
	}

	// ------------------------------------------------------------------ the root warden (decision 129)

	private void wake(ServerLevel server, LivingEntity by) {
		setHidden(false);
		idle = 0;
		cooldown = 20;
		face(by.position());
		if (!(by instanceof Player p && p.isCreative())) setTarget(by);
		BendingSounds.play(server, position(), "spirit.root_warden_wake", 1.4f);
		Fx.send(server, "spirit.warden_wake", position().add(0, 1.5, 0), Vec3.ZERO, 1f, 0);
	}

	/** The roots burst where the target stood when it slammed the ground: whoever is still there is held fast. */
	private void erupt(ServerLevel server, ConfigTree.Section c) {
		if (snareAt == null) return;
		Fx.send(server, "spirit.warden_roots", snareAt, Vec3.ZERO, (float) c.d("rootRadius"), 0);
		BendingSounds.play(server, snareAt, "spirit.root_warden_roots", 1.3f);
		// a ring of gnarled roots bursts up round the spot and sinks back when the hold ends
		java.util.List<net.minecraft.core.BlockPos> roots = new java.util.ArrayList<>();
		for (int k = 0; k < 6; k++) {
			double a = k * Math.PI / 3 + random.nextDouble() * 0.4;
			net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(snareAt.x + Math.cos(a) * 1.4, snareAt.y, snareAt.z + Math.sin(a) * 1.4);
			int tall = 1 + random.nextInt(2);
			for (int h = 0; h < tall; h++) {
				net.minecraft.core.BlockPos q = b.above(h);
				if (com.avatarbending.world.TempBlocks.place(server, q, WildsBlocks.KOH_ROOTS.defaultBlockState())) roots.add(q);
			}
		}
		Scheduler.later(c.i("rootTicks"), () -> roots.forEach(q -> com.avatarbending.world.TempBlocks.remove(server, q, true)));
		for (LivingEntity e : prey(server, snareAt.add(0, 0.6, 0), c.d("rootRadius"))) {
			if (e.hurtServer(server, damageSources().mobAttack(this), c.f("snareDamage"))) {
				e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, c.i("rootTicks"), 6));
				Motion.set(e, new Vec3(0, 0.1, 0));
			}
		}
		snareAt = null;
	}

	// ------------------------------------------------------------------ the petal swarm (decision 129)

	/** It drifts after its prey and settles on them, stinging and blinding every so often. */
	private void swarm(ServerLevel server, LivingEntity target, ConfigTree.Section c) {
		steer(server, target, c);
		if (target != null && distanceTo(target) <= c.d("attackRange")) {
			if (anim() != ATTACK) setAnim(ATTACK);
			if (++sting >= c.i("stingEvery")) {
				sting = 0;
				if (target.hurtServer(server, damageSources().indirectMagic(this, this), c.f("damage"))) {
					target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, c.i("blindTicks"), 0));
				}
				BendingSounds.play(server, target.position(), "spirit.petal_swarm_attack", 0.9f);
				Fx.send(server, "spirit.swarm_sting", target.position().add(0, 1, 0), Vec3.ZERO, 1f, 0);
			}
		} else if (anim() != MOVE) {
			setAnim(MOVE);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel server, net.minecraft.world.damagesource.DamageSource source, float amount) {
		ConfigTree.Section c = kind.cfg();
		if (kind == Kind.SWARM && source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) amount *= c.f("fireMultiplier");
		boolean hit = super.hurtServer(server, source, amount);
		if (!hit || !isAlive()) return hit;
		switch (kind) {
			case LURKER -> {
				if (held != null) hurtSinceGrab += amount;
				if (hidden() && source.getEntity() instanceof LivingEntity by) rise(server, by);
			}
			case WARDEN -> {
				if (hidden() && source.getEntity() instanceof LivingEntity by) wake(server, by);
			}
			case SWARM -> split(server, c);
			default -> {
			}
		}
		return hit;
	}

	/** Struck, a swarm scatters into two smaller ones (each with half of what is left), at most {@code splits} times. */
	private void split(ServerLevel server, ConfigTree.Section c) {
		if (generation() >= c.i("splits") || getHealth() < 4f) return;
		float half = getHealth() * 0.5f;
		Spirit other = WildsEntities.spiritType(Kind.SWARM).create(server, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
		if (other == null) return;
		other.snapTo(getX() + random.nextGaussian() * 0.8, getY() + 0.3, getZ() + random.nextGaussian() * 0.8, getYRot(), 0f);
		other.configure();
		other.entityData.set(GENERATION, generation() + 1);
		other.getAttribute(Attributes.MAX_HEALTH).setBaseValue(half);
		other.setHealth(half);
		other.setTarget(getTarget());
		this.entityData.set(GENERATION, generation() + 1);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(half);
		setHealth(half);
		server.addFreshEntity(other);
		Fx.send(server, "spirit.swarm_split", position(), Vec3.ZERO, 1f, 0);
		BendingSounds.play(server, position(), "spirit.petal_swarm_split", 1f);
	}

	/**
	 * The mask watcher (decision 129, the owner's idea): it hangs still and stares at the nearest player, turning after
	 * them; while they do not look at it, it creeps closer. Once they have looked straight at it for {@code stareTicks},
	 * it is behind their back and strikes.
	 */
	private void watch(ServerLevel server, ConfigTree.Section c) {
		Player watched = null;
		double best = c.d("stareRange") * c.d("stareRange");
		for (Player p : server.players()) {
			if (p.isSpectator() || !p.isAlive() || CutsceneGuard.isProtected(p)) continue;
			double d = p.distanceToSqr(this);
			if (d < best) {
				best = d;
				watched = p;
			}
		}
		if (watched == null) {
			stared = 0;
			steer(server, null, c);
			return;
		}
		// it never takes its eyes off them
		Vec3 eye = getEyePosition(), theirs = watched.getEyePosition();
		Vec3 to = theirs.subtract(eye);
		float yaw = (float) (Mth.atan2(to.z, to.x) * (180 / Math.PI)) - 90f;
		float pitch = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * (180 / Math.PI));
		setYRot(Mth.approachDegrees(getYRot(), yaw, 20f));
		setXRot(pitch);
		this.yBodyRot = getYRot();
		this.yHeadRot = getYRot();
		// do they look back?
		Vec3 back = eye.subtract(theirs);
		double cos = watched.getViewVector(1f).dot(back.normalize());
		boolean seen = cos > Math.cos(Math.toRadians(c.d("stareAngle"))) && watched.hasLineOfSight(this);
		int ground = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, getBlockX(), getBlockZ());
		double hover = ground + kind.hover + 0.2 * Mth.sin(tickCount * 0.06f) - getY();
		if (seen) {
			if (stared == 0) BendingSounds.play(server, position(), "spirit.mask_watcher_stare", 0.9f);
			stared++;
			setDeltaMovement(getDeltaMovement().scale(0.5).add(0, Mth.clamp(hover, -0.1, 0.1), 0));
		} else {
			stared = Math.max(0, stared - 2);
			// unwatched, it drifts closer
			Vec3 step = Vec3.ZERO;
			if (Math.sqrt(best) > c.d("creepFrom")) step = new Vec3(to.x, 0, to.z).normalize().scale(c.d("speed"));
			setDeltaMovement(getDeltaMovement().scale(0.6).add(step.scale(0.4)).add(0, Mth.clamp(hover, -0.1, 0.1) * 0.4, 0));
		}
		if (stared >= c.i("stareTicks") && cooldown == 0) behind(server, watched, c);
	}

	/** Nothing to bump into at {@code pos} (air, a plant, grass). */
	private static boolean open(ServerLevel level, net.minecraft.core.BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/** It is behind them: a blink, a cry, and its blow on the attack animation's frame. */
	private void behind(ServerLevel server, Player p, ConfigTree.Section c) {
		Vec3 back = Vec3.directionFromRotation(0, p.getYRot()).scale(-c.d("behindDistance"));
		Vec3 spot = null;
		for (Vec3 tryAt : new Vec3[] {back, back.yRot(0.7f), back.yRot(-0.7f), back.scale(0.6)}) {
			Vec3 at = p.position().add(tryAt);
			for (int dy = 1; dy >= -2 && spot == null; dy--) {
				net.minecraft.core.BlockPos feet = net.minecraft.core.BlockPos.containing(at.x, p.getY() + dy, at.z);
				// room to stand (plants do not count: the plains and the fog are full of them, and asking for air there
				// kept it from ever reaching anyone, decision 129) and ground under it
				if (open(server, feet) && open(server, feet.above()) && open(server, feet.above(2)) && !open(server, feet.below())) {
					spot = new Vec3(at.x, feet.getY(), at.z);
				}
			}
			if (spot != null) break;
		}
		stared = 0;
		if (spot == null) {
			cooldown = 20;
			return;
		}
		Fx.send(server, "spirit.watcher_blink", position().add(0, 1, 0), Vec3.ZERO, 1f, 0);
		teleportTo(spot.x, spot.y + kind.hover, spot.z);
		Vec3 to = p.position().subtract(spot);
		setYRot((float) (Mth.atan2(to.z, to.x) * (180 / Math.PI)) - 90f);
		this.yBodyRot = getYRot();
		this.yHeadRot = getYRot();
		Fx.send(server, "spirit.watcher_blink", position().add(0, 1, 0), Vec3.ZERO, 1.4f, 0);
		BendingSounds.play(server, position(), "spirit.mask_watcher_blink", 1.4f);
		BendingSounds.play(server, position(), "spirit.mask_watcher_attack", 1.2f);
		struck = p;
		if (!p.isCreative()) setTarget(p);
		attackAge = 0;
		setAnim(ATTACK);
	}

	/** After its blow it is gone again, out to where it can stare from. */
	private void retreat(ServerLevel server, LivingEntity from, ConfigTree.Section c) {
		for (int i = 0; i < 8; i++) {
			double a = random.nextDouble() * Math.PI * 2, d = c.d("retreatMin") + random.nextDouble() * (c.d("retreatMax") - c.d("retreatMin"));
			int x = Mth.floor(from.getX() + Math.cos(a) * d), z = Mth.floor(from.getZ() + Math.sin(a) * d);
			if (!server.isLoaded(new net.minecraft.core.BlockPos(x, from.getBlockY(), z))) continue;
			int y = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			if (Math.abs(y - from.getY()) > 8) continue;
			Fx.send(server, "spirit.watcher_blink", position().add(0, 1, 0), Vec3.ZERO, 1f, 0);
			teleportTo(x + 0.5, y + kind.hover, z + 0.5);
			setTarget(null);
			struck = null;
			return;
		}
	}

	/** The serpent's ink: it flies to where the prey stood and lands if they are still near it. */
	private void spit(ServerLevel server, LivingEntity target, ConfigTree.Section c) {
		Vec3 from = position().add(0, kind.hover + 0.3, 0);
		Vec3 aim = target.position().add(0, target.getBbHeight() * 0.6, 0);
		int travel = Math.max(2, (int) Math.ceil(from.distanceTo(aim) / c.d("spitSpeed")));
		Fx.send(server, "spirit.ink_spit", from, aim.subtract(from), travel, 0);
		Scheduler.later(travel, () -> {
			if (!isAlive() || !target.isAlive() || target.level() != server) return;
			if (target.getBoundingBox().inflate(0.6).contains(aim) || target.position().add(0, target.getBbHeight() * 0.6, 0).distanceTo(aim) < 1.4) {
				if (target.hurtServer(server, damageSources().indirectMagic(this, this), c.f("spitDamage"))) {
					target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, c.i("inkTicks"), 0));
				}
			}
			Fx.send(server, "spirit.ink_splash", aim, Vec3.ZERO, 1f, 0);
		});
	}

	/** Who a blow at {@code at} within {@code r} hurts: players and creatures, never other spirits. */
	private List<LivingEntity> prey(ServerLevel server, Vec3 at, double r) {
		return server.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r), e -> e != this && e.isAlive() && !(e instanceof Spirit)
				&& !e.isSpectator() && e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(at) <= r + e.getBbWidth() * 0.5
				&& !(e instanceof Player p && p.isCreative()) && !CutsceneGuard.isProtected(e));
	}

	@Override
	public void playAmbientSound() {
		if (level() instanceof ServerLevel server) BendingSounds.play(server, position(), "spirit." + kind.id + "_idle", 0.8f);
	}

	@Override
	protected void playHurtSound(net.minecraft.world.damagesource.DamageSource source) {
		if (level() instanceof ServerLevel server) BendingSounds.play(server, position(), "spirit." + kind.id + "_hurt", 1f);
	}

	@Override
	public void die(net.minecraft.world.damagesource.DamageSource source) {
		if (level() instanceof ServerLevel server) {
			BendingSounds.play(server, position(), "spirit.fade", 1f);
			Fx.send(server, "spirit.fade", position().add(0, getBbHeight() * 0.5, 0), Vec3.ZERO, getBbWidth(), 0);
			if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) {
				com.avatarbending.advancement.Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.SPIRIT_SLAIN);
			}
		}
		super.die(source);
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return true;
	}
}
