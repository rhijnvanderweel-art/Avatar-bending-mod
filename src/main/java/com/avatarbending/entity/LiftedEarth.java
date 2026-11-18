package com.avatarbending.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.ability.earth.EarthCombat;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.BlockJobs;

/**
 * A mass of ground or a whole tree held up by Earth Lift (decision 131): the real blocks taken out of the world, as a
 * {@link BlockLump} round its origin (the middle of a block), kept upright and on the world's grid so it can be set down
 * block for block. It rises out of its hole, hangs where its bender holds it (the ability steers it), and once let go
 * falls; where it lands it hurts whoever is under it and its blocks go back into the world where there is room for them
 * (in harmless mode it only vanishes). Blocks that find no room are lost, as when a mass falls into the void.
 */
public class LiftedEarth extends BendingEffectEntity {
	public static final int RISING = 0;
	public static final int HELD = 1;
	public static final int FALLING = 2;
	private static final EntityDataAccessor<String> LUMP = SynchedEntityData.defineId(LiftedEarth.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(LiftedEarth.class, EntityDataSerializers.INT);
	private static final String CFG = "abilities.earth.earth_lift";

	private List<int[]> blocks = List.of();
	private float radius = 1f;
	/** The blocks with nothing of the mass under them: what it lands on. */
	private List<int[]> bottom = List.of();
	private Vec3 target = Vec3.ZERO;
	private boolean landed;

	public LiftedEarth(EntityType<? extends LiftedEarth> type, Level level) {
		super(type, level);
		this.maxLife = Integer.MAX_VALUE;
		this.noPhysics = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(LUMP, "");
		builder.define(STATE, RISING);
	}

	/** A mass of {@code lump} whose origin block's middle is at {@code at}, rising towards {@code to}. */
	public static LiftedEarth spawn(ServerLevel level, Bender owner, AbilityDef ability, boolean harmless, String lump, Vec3 at, Vec3 to) {
		LiftedEarth e = ModEntities.LIFTED_EARTH.create(level, EntitySpawnReason.TRIGGERED);
		if (e == null) return null;
		e.init(owner, ability, harmless);
		e.entityData.set(LUMP, lump);
		e.decode();
		e.setPos(at.x, at.y, at.z);
		e.target = to;
		level.addFreshEntity(e);
		return e;
	}

	public List<int[]> blocks() {
		return blocks;
	}

	public float radius() {
		return radius;
	}

	public int state() {
		return this.entityData.get(STATE);
	}

	/** Where it is held (the ability moves this every tick). */
	public void holdAt(Vec3 to) {
		this.target = to;
	}

	/** Let go: from now on it falls, with {@code push} (blocks a tick) as its first motion. */
	public void drop(Vec3 push) {
		if (state() == FALLING) return;
		this.entityData.set(STATE, FALLING);
		setDeltaMovement(push);
	}

	public boolean falling() {
		return state() == FALLING;
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (LUMP.equals(accessor)) {
			decode();
			setPos(position());
		}
	}

	private void decode() {
		blocks = BlockLump.decode(this.entityData.get(LUMP));
		radius = Math.max(1f, BlockLump.radius(blocks));
		Set<Long> filled = new HashSet<>();
		for (int[] b : blocks) filled.add(BlockPos.asLong(b[0], b[1], b[2]));
		List<int[]> low = new ArrayList<>();
		for (int[] b : blocks) {
			if (!filled.contains(BlockPos.asLong(b[0], b[1] - 1, b[2]))) low.add(b);
		}
		bottom = low;
	}

	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		// the whole mass, so it is drawn while any of it is in view
		return new AABB(at, at).inflate(Math.max(0.5, radius));
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}

	@Override
	protected void serverTick(ServerLevel level) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		if (state() != FALLING) {
			// rising out of its hole, then hanging where its bender holds it: it eases after the hold point
			Vec3 to = target.subtract(position());
			double follow = state() == RISING ? c.d("riseFollow") : c.d("holdFollow");
			Vec3 step = to.scale(follow);
			double max = c.d("maxSpeed");
			if (step.length() > max) step = step.normalize().scale(max);
			setDeltaMovement(step);
			setPos(getX() + step.x, getY() + step.y, getZ() + step.z);
			if (state() == RISING && to.length() < 0.6) this.entityData.set(STATE, HELD);
			return;
		}
		Vec3 v = getDeltaMovement().add(0, -c.d("gravity"), 0);
		double max = c.d("maxFallSpeed");
		if (v.y < -max) v = new Vec3(v.x, -max, v.z);
		Vec3 next = position().add(v);
		if (touches(level, next) || next.y < level.getMinY() - 8) {
			// settle onto what it hit (falling fast it would stop a block or two over it) and land there
			for (int k = 0; k < 80 && !touches(level, position().add(0, -0.05, 0)); k++) setPos(getX(), getY() - 0.05, getZ());
			land(level, c);
			return;
		}
		setDeltaMovement(v);
		setPos(next.x, next.y, next.z);
	}

	/** True if any of its lowest blocks would be in or on something solid at {@code at}. */
	private boolean touches(ServerLevel level, Vec3 at) {
		for (int[] b : bottom) {
			BlockPos p = BlockPos.containing(at.x + b[0], at.y + b[1] - 0.5, at.z + b[2]);
			if (level.getBlockState(p).isSolid()) return true;
		}
		return false;
	}

	/** It comes down: whoever is under it is hurt, its blocks go into the world where they fit, it breaks into dust. */
	private void land(ServerLevel level, ConfigTree.Section c) {
		if (landed) return;
		landed = true;
		// on the grid: the cell its middle is over, its underside rounded to the nearest whole block (it is a hair above
		// what it lands on now)
		BlockPos origin = new BlockPos(net.minecraft.util.Mth.floor(getX()), (int) Math.round(getY() - 0.5), net.minecraft.util.Mth.floor(getZ()));
		if (position().y >= level.getMinY()) {
			AABB box = new AABB(origin).inflate(radius + 0.5);
			if (!harmless) {
				float damage = Math.min(c.f("maxDamage"), c.f("damage") + c.f("damagePerBlock") * blocks.size());
				for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, this::canAffect)) {
					if (!under(e)) continue;
					Vec3 away = e.position().subtract(position());
					Vec3 push = new Vec3(away.x, 0, away.z);
					push = push.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : push.normalize();
					EarthCombat.hit(owner, e, ability, damage, push, c.d("knockback"), c.d("knockbackUp"), false);
				}
				place(level, origin);
			}
			float size = (float) Math.min(6, 1 + Math.sqrt(blocks.size()) / 4);
			Fx.send(level, "earth.lift_land", Vec3.atCenterOf(origin), Vec3.ZERO, size, blocks.isEmpty() ? 0 : blocks.get(0)[3]);
			BendingSounds.play(level, position(), "earth.lift_land", Math.min(3f, 0.8f + blocks.size() / 150f));
			Cinematics.shake(level, position(), 10 + size * 4, Math.min(1f, 0.2f + blocks.size() / 400f), 10);
		}
		discard();
	}

	/** True if {@code e} stands under (or in) the mass as it lands: under one of its lowest blocks, at most three below. */
	private boolean under(LivingEntity e) {
		double reach = 0.5 + e.getBbWidth() / 2 + 0.3;
		for (int[] b : bottom) {
			double x = getX() + b[0], z = getZ() + b[2], y = getY() + b[1];
			if (Math.abs(e.getX() - x) < reach && Math.abs(e.getZ() - z) < reach && e.getY() <= y + 0.5 && e.getY() >= y - 3.5) return true;
		}
		return false;
	}

	/** Its blocks back into the world from the bottom up, each where there is room for it. */
	private void place(ServerLevel level, BlockPos origin) {
		List<int[]> order = new ArrayList<>(blocks);
		order.sort((a, b) -> Integer.compare(a[1], b[1]));
		for (int[] b : order) {
			BlockState state = Block.stateById(b[3]);
			if (state.isAir()) continue;
			BlockJobs.put(level, origin.offset(b[0], b[1], b[2]), state);
		}
	}

	/** Clients: grit trickles from its underside while it hangs. */
	@Override
	protected void clientTick() {
		super.clientTick();
		if (state() == FALLING || bottom.isEmpty() || random.nextInt(3) != 0) return;
		int[] b = bottom.get(random.nextInt(bottom.size()));
		BlockState s = Block.stateById(b[3]);
		if (s.isAir()) return;
		level().addParticle(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.FALLING_DUST, s),
				getX() + b[0] + random.nextDouble() - 0.5, getY() + b[1] - 0.55, getZ() + b[2] + random.nextDouble() - 0.5, 0, 0, 0);
	}

	/** The bender let go of it, or stopped holding it some other way: it comes down (never left hanging). */
	public void release() {
		drop(Vec3.ZERO);
	}
}
