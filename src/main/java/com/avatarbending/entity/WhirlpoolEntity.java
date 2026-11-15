package com.avatarbending.entity;

import java.util.List;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.koizilla.Koizilla;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;

/**
 * The Koizilla's whirlpool (decision 128): a funnel of sea, tens of blocks wide, turning round an eye that drops away
 * into the deep. It stands on the water's surface where the giant looked. Everything on or in the water round it is
 * swept round and in, faster nearer the eye, and pulled under at the eye; whatever lives and is inside the funnel is
 * hurt again and again, worst at the eye. Boats and dropped things go round with it. The giant who stirred it, its
 * rider and the pieces of its body are never touched.
 *
 * <p>This entity stands at the middle of the surface. Clients draw the funnel from its radius, depth and age
 * ({@code WhirlpoolRenderer}).
 */
public class WhirlpoolEntity extends BendingEffectEntity {
	private static final EntityDataAccessor<Float> DEPTH = SynchedEntityData.defineId(WhirlpoolEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DURATION = SynchedEntityData.defineId(WhirlpoolEntity.class, EntityDataSerializers.INT);
	private static final String CFG = "abilities.koizilla.whirlpool";
	/** Ticks it takes to open and to close. */
	public static final int OPEN = 30, CLOSE = 40;

	public WhirlpoolEntity(EntityType<? extends WhirlpoolEntity> type, Level level) {
		super(type, level);
		setNoGravity(true);
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DEPTH, 16f);
		builder.define(DURATION, 200);
	}

	/** Server: a whirlpool {@code radius} blocks across the middle, {@code depth} deep at the eye, for {@code duration} ticks. */
	public void setup(float radius, float depth, int duration) {
		setSize(radius);
		this.entityData.set(DEPTH, depth);
		this.entityData.set(DURATION, duration);
		this.maxLife = duration + CLOSE + 5;
	}

	/** The radius of its rim. */
	public float radius() {
		return size();
	}

	public float depth() {
		return this.entityData.get(DEPTH);
	}

	public int duration() {
		return this.entityData.get(DURATION);
	}

	/** 0..1: how open it is (it opens, turns, and closes again). */
	public float strength(float partialTick) {
		float age = tickCount + partialTick;
		float open = Mth.clamp(age / OPEN, 0f, 1f), close = Mth.clamp((duration() + CLOSE - age) / CLOSE, 0f, 1f);
		open = open * open * (3f - 2f * open);
		return Math.min(open, close);
	}

	@Override
	protected void serverTick(ServerLevel level) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		float strength = strength(0f);
		if (strength <= 0f && life > OPEN) {
			discard();
			return;
		}
		Vec3 eye = position();
		double pullRadius = c.d("pullRadius") * Math.max(0.3, strength), radius = radius(), core = c.d("coreRadius");
		double depth = depth();
		AABB box = new AABB(eye.x - pullRadius, eye.y - depth - 6, eye.z - pullRadius, eye.x + pullRadius, eye.y + 4, eye.z + pullRadius);
		Entity owner = ownerEntity();
		KoizillaEntity giant = owner == null ? null : KoizillaEntity.of(owner);
		boolean hurt = !harmless && life % Math.max(1, c.i("damageEvery")) == 0;
		List<Entity> inside = level.getEntities(this, box, e -> e.isAlive() && !e.isSpectator());
		for (Entity e : inside) {
			if (e == owner || e == giant || e instanceof BendingEffectEntity || e instanceof KoiBody || (owner != null && e.getVehicle() == giant)) continue;
			if (e instanceof LivingEntity le && (CutsceneGuard.isProtected(le) || Koizilla.unstoppable(le))) continue;
			if (e instanceof Player p && (p.isCreative() && p.getAbilities().flying)) continue;
			double dx = e.getX() - eye.x, dz = e.getZ() - eye.z;
			double d = Math.sqrt(dx * dx + dz * dz);
			if (d > pullRadius || d < 1e-4) continue;
			// only what is on the water or in it: not a bird high over it
			if (!e.isInWater() && e.getY() > eye.y + 2.5) continue;
			double near = 1.0 - d / pullRadius;
			double spin = c.d("spinSpeed") * (0.35 + 0.65 * near) * strength;
			double pull = c.d("pullSpeed") * (0.3 + 0.7 * near * near) * strength;
			Vec3 swirl = new Vec3(-dz / d * spin - dx / d * pull, 0, dx / d * spin - dz / d * pull);
			double down = d < core ? -c.d("sinkSpeed") * strength : d < radius ? -c.d("sinkSpeed") * 0.25 * near * strength : 0;
			Vec3 v = e.getDeltaMovement();
			// the water carries it: its own motion gives way to the current
			Vec3 next = new Vec3(Mth.lerp(0.35, v.x, swirl.x), down != 0 ? Math.min(v.y, down) : v.y, Mth.lerp(0.35, v.z, swirl.z));
			if (e instanceof LivingEntity le) {
				if (!harmless) Motion.set(le, next);
				if (hurt && d < radius && owner != null && ownerBender() != null) {
					double inner = Mth.clamp(1.0 - d / radius, 0.0, 1.0);
					float dmg = (float) Mth.lerp(inner * inner, c.d("damage"), c.d("coreDamage"));
					BendingDamage.hurt(ownerBender(), le, ability(), BendingDamage.Kind.WATER, dmg);
				}
			} else if (!harmless) {
				Motion.set(e, next);
			}
		}
		if (life % 40 == 1) BendingSounds.play(level, eye, "koizilla.whirlpool_loop", 2.5f * Math.max(0.2f, strength));
	}

	/** Seen from far away: the funnel is far bigger than its box. */
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 512 * 512;
	}
}
