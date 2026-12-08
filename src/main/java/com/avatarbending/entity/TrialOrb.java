package com.avatarbending.entity;

import java.util.UUID;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.trials.Trials;

/**
 * The white shining orb of the Avatar trials (decision 135): it greets the player in the trials hall, waits at the
 * start of every trial and answers a right click ({@link Trials#talkToOrb}). It belongs to one player's trials
 * ({@code owner}) and the room it waits in ({@code room}); it is made again whenever its player comes into a room and
 * never saved. It cannot be hurt, pushed or killed. While it speaks it bounces ({@link #talking()}, drawn by its
 * renderer); now and then it sheds a spark.
 */
public class TrialOrb extends Entity {
	private static final EntityDataAccessor<Boolean> TALKING = SynchedEntityData.defineId(TrialOrb.class, EntityDataSerializers.BOOLEAN);

	private UUID owner;
	private String room = "hall";

	public TrialOrb(EntityType<? extends TrialOrb> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(TALKING, false);
	}

	public void setup(UUID owner, String room) {
		this.owner = owner;
		this.room = room;
	}

	public UUID owner() {
		return owner;
	}

	public String room() {
		return room;
	}

	public boolean talking() {
		return this.entityData.get(TALKING);
	}

	public void setTalking(boolean talking) {
		this.entityData.set(TALKING, talking);
	}

	@Override
	public void tick() {
		super.tick();
		setDeltaMovement(Vec3.ZERO);
		if (level().isClientSide()) {
			if (this.random.nextInt(talking() ? 2 : 6) == 0) {
				double a = this.random.nextDouble() * Math.PI * 2;
				level().addParticle(ParticleTypes.END_ROD, getX() + Math.cos(a) * 0.45, getY() + getBbHeight() * 0.5 + (this.random.nextDouble() - 0.5) * 0.5,
						getZ() + Math.sin(a) * 0.45, Math.cos(a) * 0.01, 0.01, Math.sin(a) * 0.01);
			}
			return;
		}
		// an orb whose player is gone (logged out, left the trials) goes too
		if (this.tickCount % 20 == 0 && !Trials.orbWanted(this)) discard();
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) Trials.talkToOrb(p, this);
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean isPickable() {
		return true;
	}

	/** Seen from across any room of the trials (its glow is far bigger than its box). */
	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 96 * 96;
	}

	@Override
	public boolean isAttackable() {
		return false;
	}

	@Override
	public boolean skipAttackInteraction(Entity attacker) {
		return true;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
	}
}
