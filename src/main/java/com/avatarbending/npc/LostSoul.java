package com.avatarbending.npc;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;

import com.avatarbending.sound.BendingSounds;

/**
 * A lost soul (decision 128): someone the Fog of Lost Souls has taken. They wander its valley slowly and aimlessly,
 * their heads hanging, staring at the ground; they never look at anyone and never fight, and a dark haze rises off them
 * now and then. Four of them look different ({@link #VARIANTS} skins). They come round whoever is in the fog
 * ({@code LostSoulSpawner}) and fade away when nobody has been near for a while; they are never saved.
 */
public class LostSoul extends PathfinderMob {
	public static final int VARIANTS = 4;
	private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(LostSoul.class, EntityDataSerializers.INT);
	/** Server: ticks without anyone near. */
	private int alone;

	public LostSoul(EntityType<? extends LostSoul> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 16.0).add(Attributes.MOVEMENT_SPEED, 0.16).add(Attributes.FOLLOW_RANGE, 6.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(VARIANT, 0);
	}

	public void setVariant(int v) {
		this.entityData.set(VARIANT, Math.floorMod(v, VARIANTS));
	}

	public int variant() {
		return this.entityData.get(VARIANT);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel server) {
			boolean near = server.getNearestPlayer(this, 96.0) != null;
			alone = near ? 0 : alone + 1;
			if (alone > 400) discard();
		} else if (random.nextInt(6) == 0) {
			// the haze of the fog that has them
			level().addParticle(random.nextBoolean() ? ParticleTypes.SMOKE : ParticleTypes.ASH, getRandomX(0.5), getY() + 0.6 + random.nextDouble() * 1.4,
					getRandomZ(0.5), 0, 0.02, 0);
			if (random.nextInt(4) == 0) level().addParticle(ParticleTypes.SOUL, getRandomX(0.4), getY() + 1.5, getRandomZ(0.4), 0, 0.03, 0);
		}
	}

	@Override
	public void playAmbientSound() {
		if (level() instanceof ServerLevel server) BendingSounds.play(server, position(), "fog.lost_soul_moan", 0.7f);
	}

	@Override
	public int getAmbientSoundInterval() {
		return 220;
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
