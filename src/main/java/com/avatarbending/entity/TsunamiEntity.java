package com.avatarbending.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.util.Motion;
import com.avatarbending.world.BlockJobs;

/**
 * Ocean's Wrath's tsunami (decisions 109, 115): a wall of water {@code height} high and {@code width} wide that rises in
 * front of the avatar and rolls away along the ground. Its whole body sweeps up everything under it (from
 * {@code backReach} behind to {@code frontReach} ahead of its centre, in wave heights: damage every {@code hitInterval},
 * a shove forward and up), its front tears out plants, leaves and other soft blocks near the ground, and it drenches
 * whoever it carries (their fire goes out). Drawn by its own renderer from a model made in Blender (decision
 * 113): a breaking wall of water that swells, curls into a barrel and plunges over its life. Synced: the current
 * height (size), its facing (yaw), its width and its length of life.
 */
public class TsunamiEntity extends BendingEffectEntity {
	private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> FULL_HEIGHT = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(TsunamiEntity.class, EntityDataSerializers.INT);
	private final Map<UUID, Integer> lastHit = new HashMap<>();
	private Vec3 dir = new Vec3(0, 0, 1);
	private int riseTicks = 30;

	public TsunamiEntity(EntityType<? extends TsunamiEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(WIDTH, 60f);
		builder.define(FULL_HEIGHT, 100f);
		builder.define(LIFE, 220);
	}

	public float width() {
		return entityData.get(WIDTH);
	}

	public float fullHeight() {
		return entityData.get(FULL_HEIGHT);
	}

	/** How many ticks the wave rolls in all (its shape curls over through them). */
	public int lifeTicks() {
		return entityData.get(LIFE);
	}

	/** Server: the wave's shape and course. */
	public void setup(Vec3 direction, float width, float height, int life, int rise) {
		dir = new Vec3(direction.x, 0, direction.z).normalize();
		entityData.set(WIDTH, width);
		entityData.set(FULL_HEIGHT, height);
		setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
		maxLife = life;
		entityData.set(LIFE, life);
		riseTicks = Math.max(1, rise);
		setSize(0f);
	}

	@Override
	protected void serverTick(ServerLevel level) {
		ConfigTree.Section c = BendingConfig.get().section("abilities.water.oceans_wrath");
		float grow = Math.min(1f, life / (float) riseTicks);
		// it falls back into the sea over its last second
		float fade = Math.min(1f, (maxLife - life) / 20f);
		setSize(fullHeight() * grow * Math.max(0.05f, fade));
		Vec3 next = position().add(dir.scale(c.d("speed")));
		// follow the ground (the wave's foot runs along the surface)
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(next.x), (int) Math.floor(next.z));
		double y = position().y + Math.max(-1.0, Math.min(1.0, ground - position().y));
		setPos(next.x, y, next.z);
		if (harmless || size() < 2f) return;
		Vec3 right = new Vec3(-dir.z, 0, dir.x);
		double half = width() * 0.5;
		// the wave's whole body sweeps: from its back edge to its curling front (decision 115)
		double back = c.d("backReach") * size(), front = c.d("frontReach") * size();
		double reach = Math.max(half, Math.max(back, front)) + 2;
		AABB box = new AABB(position(), position()).inflate(reach, 0, reach).expandTowards(0, size(), 0);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> canAffect(e))) {
			Vec3 rel = e.position().subtract(position());
			double along = rel.dot(dir);
			double across = rel.dot(right);
			if (along < -back || along > front || Math.abs(across) > half || rel.y > size()) continue;
			Integer last = lastHit.get(e.getUUID());
			if (last == null || life - last >= c.i("hitInterval")) {
				lastHit.put(e.getUUID(), life);
				if (owner != null) BendingDamage.pierce(owner, e, ability, BendingDamage.Kind.WATER, c.f("damage"));
			}
			// swept along with the front, lifted into the water
			Vec3 carry = dir.scale(c.d("speed") * c.d("push")).add(0, c.d("lift") * (1.0 - Math.min(1.0, rel.y / size())), 0);
			Motion.set(e, carry);
			e.resetFallDistance();
			e.clearFire();
		}
		if (life % 2 == 0 && BlockJobs.griefing(level)) tearGround(level, right, half, front, c);
		if (life % 4 == 0) Fx.send(level, "water.tsunami_spray", position().add(dir.scale(front)).add(0, Math.min(size(), 6), 0), dir, (float) half, 0);
	}

	/** Soft things in a strip along the front at ground level go: plants, leaves, snow. */
	private void tearGround(ServerLevel level, Vec3 right, double half, double front, ConfigTree.Section c) {
		float hardness = (float) c.d("breakHardness");
		Vec3 strip = position().add(dir.scale(front));
		for (double s = -half; s <= half; s += 1.0) {
			Vec3 p = strip.add(right.scale(s));
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(p.x), (int) Math.floor(p.z));
			for (int dy = 0; dy <= c.i("breakHeight"); dy++) {
				BlockPos pos = BlockPos.containing(p.x, top - 1 + dy, p.z);
				BlockState st = level.getBlockState(pos);
				if (st.isAir()) continue;
				if (st.is(BlockTags.LEAVES) || st.canBeReplaced() || st.getDestroySpeed(level, pos) <= hardness) {
					BlockJobs.blast(level, pos, Math.max(hardness, 0.2f));
				}
			}
		}
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 512 * 512;
	}
}
