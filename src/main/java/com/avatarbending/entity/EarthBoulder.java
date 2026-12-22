package com.avatarbending.entity;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;

/**
 * A boulder of earth. Boulder Throw: it rises out of the ground, floats where it was raised (bobbing) until the
 * bender throws it or it sinks back after a while; thrown, it flies straight where the bender looked. Sky Crash: it
 * falls from high above, speeding up. What happens on impact (damage, crater, dust) is given by the ability.
 */
public class EarthBoulder extends BendingEffectEntity {
	public static final int RISING = 0;
	public static final int FLOATING = 1;
	public static final int FLYING = 2;
	public static final int FALLING = 3;
	public static final int SINKING = 4;
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(EarthBoulder.class, EntityDataSerializers.INT);
	/** Decision 131: the block state id of the ground it was raised from (it is drawn as that ground's real blocks). */
	private static final EntityDataAccessor<Integer> MATERIAL = SynchedEntityData.defineId(EarthBoulder.class, EntityDataSerializers.INT);
	private static final int RISE_TICKS = 8;
	private static final int SINK_TICKS = 16;

	private Vec3 anchor = Vec3.ZERO;
	private Vec3 riseFrom = Vec3.ZERO;
	private int stateAge;
	private int floatTicks;
	private double range;
	private double travelled;
	private double gravity;
	/** (impact point, entity hit directly or null): what the boulder does when it lands or hits. */
	private BiConsumer<Vec3, LivingEntity> impact;

	public EarthBoulder(EntityType<? extends EarthBoulder> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(STATE, RISING);
		builder.define(MATERIAL, 0);
	}

	public int state() {
		return this.entityData.get(STATE);
	}

	/** The block state id of the ground it came from (0: stone). */
	public int material() {
		return this.entityData.get(MATERIAL);
	}

	/** Decision 131: the ground it is made of. */
	public void setMaterial(int stateId) {
		this.entityData.set(MATERIAL, stateId);
	}

	private void setState(int state) {
		this.entityData.set(STATE, state);
		stateAge = 0;
	}

	/** Boulder Throw: rises from {@code ground} to {@code anchor} and floats there for {@code floatTicks}. */
	public static EarthBoulder raise(Bender owner, AbilityDef def, boolean harmless, Vec3 ground, Vec3 anchor, float size, int floatTicks) {
		ServerLevel level = owner.level();
		EarthBoulder b = new EarthBoulder(ModEntities.EARTH_BOULDER, level);
		b.init(owner, def, harmless);
		b.setSize(size);
		b.riseFrom = ground;
		b.anchor = anchor;
		b.floatTicks = floatTicks;
		b.maxLife = floatTicks + 400;
		b.setPos(ground.x, ground.y, ground.z);
		level.addFreshEntity(b);
		return b;
	}

	/** Sky Crash: falls from {@code from} straight down at {@code speed} (speeding up a little). */
	public static EarthBoulder drop(Bender owner, AbilityDef def, boolean harmless, Vec3 from, float size, double speed,
			BiConsumer<Vec3, LivingEntity> impact) {
		ServerLevel level = owner.level();
		EarthBoulder b = new EarthBoulder(ModEntities.EARTH_BOULDER, level);
		b.init(owner, def, harmless);
		b.setSize(size);
		b.entityData.set(STATE, FALLING);
		b.impact = impact;
		b.gravity = 0.06;
		b.range = 256;
		b.maxLife = 200;
		b.setPos(from.x, from.y, from.z);
		b.setDeltaMovement(0, -speed, 0);
		level.addFreshEntity(b);
		return b;
	}

	public boolean floating() {
		return state() == FLOATING || state() == RISING;
	}

	/** Throws a floating boulder along {@code dir}. */
	public void launch(Vec3 dir, double speed, double range, BiConsumer<Vec3, LivingEntity> impact) {
		this.impact = impact;
		this.range = range;
		this.travelled = 0;
		this.gravity = 0;
		setDeltaMovement(dir.normalize().scale(speed));
		setState(FLYING);
	}

	/** Lets a floating boulder sink back into the ground. */
	public void sink() {
		if (state() == FLOATING || state() == RISING) {
			riseFrom = position();
			setState(SINKING);
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved() || level() instanceof ServerLevel) return;
		int s = state();
		if (s == FLYING || s == FALLING) {
			Vec3 p = position().add(getDeltaMovement());
			setPos(p.x, p.y, p.z); // client: same motion as the server, corrected by its updates
		}
	}

	@Override
	protected void serverTick(ServerLevel level) {
		stateAge++;
		switch (state()) {
			case RISING -> {
				double t = Math.min(1.0, stateAge / (double) RISE_TICKS);
				double ease = 1 - (1 - t) * (1 - t);
				Vec3 p = riseFrom.add(anchor.subtract(riseFrom).scale(ease));
				setPos(p.x, p.y, p.z);
				if (t >= 1) setState(FLOATING);
			}
			case FLOATING -> {
				double bob = Math.sin(life * 0.15) * 0.08;
				setPos(anchor.x, anchor.y + bob, anchor.z);
				if (stateAge > floatTicks) sink();
			}
			case SINKING -> {
				Vec3 p = position().add(0, -0.12, 0);
				setPos(p.x, p.y, p.z);
				if (stateAge % 4 == 0) Fx.send(level, "earth.dust", position().add(0, -size() * 0.3, 0), Vec3.ZERO, size() * 0.6f, material());
				if (stateAge > SINK_TICKS) discard();
			}
			case FLYING, FALLING -> flyTick(level);
			default -> {
			}
		}
	}

	private void flyTick(ServerLevel level) {
		Vec3 v = getDeltaMovement();
		if (gravity > 0) {
			v = v.add(0, -gravity, 0);
			setDeltaMovement(v);
		}
		Vec3 from = position();
		Vec3 to = from.add(v);
		double reach = size() * 0.5;
		List<LivingEntity> hits = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(reach + 0.5), this::canAffect);
		for (LivingEntity e : hits) {
			AABB box = e.getBoundingBox().inflate(reach);
			if (box.contains(from) || box.clip(from, to).isPresent()) {
				land(e.position().add(0, e.getBbHeight() * 0.5, 0), e);
				return;
			}
		}
		BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
		if (block.getType() != HitResult.Type.MISS) {
			land(block.getLocation(), null);
			return;
		}
		setPos(to.x, to.y, to.z);
		travelled += v.length();
		if (travelled > range) {
			// out of range: it drops to the ground and shatters there
			gravity = 0.08;
			range = Double.MAX_VALUE;
		}
	}

	private void land(Vec3 at, LivingEntity direct) {
		if (impact != null) impact.accept(at, direct);
		discard();
	}
}
