package com.avatarbending.entity;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.Craters;
import com.avatarbending.ability.koizilla.KoizillaEntities;

/**
 * The piece of ground the Koizilla threw (decision 126): a {@link BlockLump} of the real blocks it tore out, flying
 * in an arc and turning over. Where it lands (on the ground, or on the first creature in its way) it hurts everything
 * round it, blasts a crater and breaks up: some of its blocks fly out and come down as blocks again.
 */
public class KoiChunk extends BendingEffectEntity {
	private static final EntityDataAccessor<String> LUMP = SynchedEntityData.defineId(KoiChunk.class, EntityDataSerializers.STRING);
	private static final String CFG = "abilities.koizilla.fists";
	private List<int[]> blocks = List.of();
	private float radius = 1f;

	public KoiChunk(EntityType<? extends KoiChunk> type, Level level) {
		super(type, level);
		this.maxLife = 20 * 20;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(LUMP, "");
	}

	/** Throws {@code lump} from {@code from} with {@code velocity} (blocks a tick). */
	public static KoiChunk spawn(ServerLevel level, Bender owner, AbilityDef ability, boolean harmless, String lump, Vec3 from, Vec3 velocity) {
		KoiChunk chunk = KoizillaEntities.KOI_CHUNK.create(level, EntitySpawnReason.TRIGGERED);
		if (chunk == null) return null;
		chunk.init(owner, ability, harmless);
		chunk.entityData.set(LUMP, lump);
		chunk.decode();
		chunk.setPos(from.x, from.y, from.z);
		chunk.setDeltaMovement(velocity);
		level.addFreshEntity(chunk);
		return chunk;
	}

	/** The lump's blocks: {dx, dy, dz, state id}. */
	public List<int[]> blocks() {
		return blocks;
	}

	public float radius() {
		return radius;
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
	}

	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		// the whole lump, so it is drawn while any of it is in view
		return new AABB(at, at).inflate(Math.max(0.5, radius * 0.8));
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return true;
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved()) return;
		Vec3 v = getDeltaMovement();
		if (!(level() instanceof ServerLevel)) {
			// clients fly it the same way between the server's updates
			setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
			setDeltaMovement(v.x, v.y - BendingConfig.get().d(CFG + ".chunkGravity"), v.z);
		}
	}

	@Override
	protected void serverTick(ServerLevel level) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		Vec3 v = getDeltaMovement();
		Vec3 from = position(), to = from.add(v);
		HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		if (hit.getType() != HitResult.Type.MISS) {
			impact(level, hit.getLocation(), c);
			return;
		}
		// the first creature in its way
		double reach = Math.max(1.5, radius * 0.6);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(reach), this::canAffect)) {
			if (e.getBoundingBox().inflate(reach).clip(from, to).isPresent() || e.getBoundingBox().inflate(reach).contains(to)) {
				impact(level, to, c);
				return;
			}
		}
		setPos(to.x, to.y, to.z);
		setDeltaMovement(v.x, v.y - c.d("chunkGravity"), v.z);
		if (getY() < level.getMinY() - 16) discard();
	}

	private void impact(ServerLevel level, Vec3 at, ConfigTree.Section c) {
		double r = c.d("chunkBlastRadius");
		boolean hitSomeone = false;
		if (!harmless) {
			Vec3 flight = getDeltaMovement().normalize();
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r + 2), this::canAffect)) {
				double d = Math.sqrt(e.getBoundingBox().distanceToSqr(at));
				if (d > r) continue;
				float fall = (float) (1 - 0.6 * d / r);
				if (BendingDamage.pierce(owner, e, ability, BendingDamage.Kind.EARTH, c.f("chunkDamage") * fall) > 0) hitSomeone = true;
				Vec3 away = e.position().subtract(at);
				Vec3 push = new Vec3(away.x, 0, away.z);
				push = push.lengthSqr() < 1e-4 ? new Vec3(flight.x, 0, flight.z) : push.normalize();
				BendingDamage.knockback(owner, e, push, c.d("chunkKnockback") * fall, 0.6 * fall);
			}
			Craters.blast(level, BlockPos.containing(at), r * c.d("chunkCraterScale"), c.d("chunkCraterDepth"), c.f("chunkHardness"), false, c.i("chunkFissures"));
			scatter(level, at, c);
		}
		BendingSounds.play(level, at, "koizilla.chunk_impact", 2.4f);
		Cinematics.shake(level, at, r * 6, 0.8f, 16);
		Fx.send(level, "koizilla.chunk_impact", at, getDeltaMovement(), (float) r, blocks.isEmpty() ? 0 : blocks.get(0)[3]);
		if (hitSomeone && owner != null && owner.player() != null) BendingSounds.play(owner.player(), "koizilla.hit_confirm", 0.6f);
		discard();
	}

	/** Some of the lump's blocks fly out from where it broke and fall as blocks (nothing is dropped as an item). */
	private void scatter(ServerLevel level, Vec3 at, ConfigTree.Section c) {
		if (!BlockJobs.griefing(level) || blocks.isEmpty()) return;
		int count = Math.min(c.i("chunkDebris"), blocks.size());
		RandomSource rnd = level.getRandom();
		for (int k = 0; k < count; k++) {
			int[] b = blocks.get(rnd.nextInt(blocks.size()));
			BlockState state = Block.stateById(b[3]);
			if (state.isAir()) continue;
			BlockPos p = BlockPos.containing(at.x + b[0] * 0.5, at.y + 1 + Math.abs(b[1]) * 0.5, at.z + b[2] * 0.5);
			if (!level.getBlockState(p).isAir()) continue;
			FallingBlockEntity block = FallingBlockEntity.fall(level, p, state);
			block.dropItem = false;
			double a = rnd.nextDouble() * Math.PI * 2, speed = 0.35 + rnd.nextDouble() * 0.7;
			block.setDeltaMovement(Math.cos(a) * speed, 0.5 + rnd.nextDouble() * 0.7, Math.sin(a) * speed);
		}
	}
}
