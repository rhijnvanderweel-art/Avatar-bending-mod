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
 * They only notice someone close ({@code spirits.<kind>.sight}, never far), come in ones and twos round players in the
 * spirit wilds ({@code SpiritSpawner}) and are never saved.
 */
public class Spirit extends PathfinderMob {
	public enum Kind {
		WISP("lantern_wisp", true, 1.2), STAG("hollow_stag", false, 0), SERPENT("ink_serpent", true, 0.9), WATCHER("mask_watcher", true, 0.15),
		CRAB("stone_crab", false, 0);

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

	private final Kind kind;
	private int cooldown, attackAge = -1, alone, blinkCooldown;
	/** The mask watcher (decision 129): how long the player it watches has been looking straight at it. */
	private int stared;
	/** The mask watcher: the one it is behind, striking (a creative player too, who the blow cannot hurt). */
	private Player struck;
	private boolean ranged;
	private Vec3 wander;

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
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 12.0)
				.add(Attributes.ARMOR, kind == Kind.CRAB ? 10.0 : 0.0).add(Attributes.KNOCKBACK_RESISTANCE, kind == Kind.CRAB ? 0.8 : 0.0);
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
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, MOVE);
		builder.define(ANIM_START, 0);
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
		if (kind.floats) steer(server, target, c);
		else if (target != null && attackAge < 0) getNavigation().moveTo(target, 1.15);
		if (attackAge >= 0) {
			attacking(server, target, c);
		} else if (target != null && cooldown == 0) {
			double d = distanceTo(target);
			boolean melee = d <= c.d("attackRange");
			boolean spit = kind == Kind.SERPENT && !melee && d <= c.d("spitRange") && hasLineOfSight(target);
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
			setAnim(MOVE);
			if (kind == Kind.WATCHER && target != null) retreat(server, target, c);
		}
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

	/** It is behind them: a blink, a cry, and its blow on the attack animation's frame. */
	private void behind(ServerLevel server, Player p, ConfigTree.Section c) {
		Vec3 back = Vec3.directionFromRotation(0, p.getYRot()).scale(-c.d("behindDistance"));
		Vec3 spot = null;
		for (Vec3 tryAt : new Vec3[] {back, back.yRot(0.7f), back.yRot(-0.7f), back.scale(0.6)}) {
			Vec3 at = p.position().add(tryAt);
			for (int dy = 1; dy >= -2 && spot == null; dy--) {
				net.minecraft.core.BlockPos feet = net.minecraft.core.BlockPos.containing(at.x, p.getY() + dy, at.z);
				if (server.getBlockState(feet).isAir() && server.getBlockState(feet.above()).isAir() && server.getBlockState(feet.above(2)).isAir()
						&& !server.getBlockState(feet.below()).isAir()) {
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
			if (!server.isLoaded(new net.minecraft.core.BlockPos(x, 0, z))) continue;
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
				com.avatarbending.advancement.Achievements.fire(p, com.avatarbending.advancement.Achievements.SPIRIT_SLAIN);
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
