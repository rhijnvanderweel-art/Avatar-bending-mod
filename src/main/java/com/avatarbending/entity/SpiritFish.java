package com.avatarbending.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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

import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.spirit.SpiritTrade;

/**
 * Tui (variant 0, the white koi) and La (variant 1, the black koi). They circle the middle of their pond forever,
 * opposite each other, and cannot be hurt, pushed, burned or killed (not even with {@code /kill}). The spirit versions
 * in the Spirit World glow and are see-through; right clicking one of those opens the spirit dialogue.
 * <p>
 * The orbit is computed from the game time on both sides (no movement packets needed for it to look smooth). The
 * centre is found once, from the spirit water around the fish (so a rotated template still works), and saved.
 */
public class SpiritFish extends Entity {
	public static final int TUI = 0;
	public static final int LA = 1;

	private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(SpiritFish.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> SPIRIT = SynchedEntityData.defineId(SpiritFish.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> CENTER_X = SynchedEntityData.defineId(SpiritFish.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> CENTER_Y = SynchedEntityData.defineId(SpiritFish.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> CENTER_Z = SynchedEntityData.defineId(SpiritFish.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> HAS_CENTER = SynchedEntityData.defineId(SpiritFish.class, EntityDataSerializers.BOOLEAN);

	public SpiritFish(EntityType<? extends SpiritFish> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(VARIANT, TUI);
		builder.define(SPIRIT, false);
		builder.define(CENTER_X, 0f);
		builder.define(CENTER_Y, 0f);
		builder.define(CENTER_Z, 0f);
		builder.define(HAS_CENTER, false);
	}

	public int variant() {
		return this.entityData.get(VARIANT);
	}

	public boolean spirit() {
		return this.entityData.get(SPIRIT);
	}

	public void setup(int variant, boolean spirit) {
		this.entityData.set(VARIANT, variant == LA ? LA : TUI);
		this.entityData.set(SPIRIT, spirit);
	}

	@Override
	public void tick() {
		super.tick();
		if (!this.entityData.get(HAS_CENTER)) {
			if (level().isClientSide()) return;
			findCenter();
		}
		Vec3 p = orbit(level().getGameTime());
		Vec3 next = orbit(level().getGameTime() + 1);
		setPos(p.x, p.y, p.z);
		setDeltaMovement(Vec3.ZERO);
		// face along the circle; the tail swings in the renderer
		float yaw = (float) Math.toDegrees(Math.atan2(-(next.x - p.x), next.z - p.z));
		setYRot(yaw);
		if (level().isClientSide()) {
			// the spirit fish leave a faint trail of light; the oasis fish now and then break the surface
			if (spirit() && this.random.nextInt(3) == 0) {
				level().addParticle(ParticleTypes.GLOW, getX() + (this.random.nextDouble() - 0.5) * 0.6, getY() + 0.2,
						getZ() + (this.random.nextDouble() - 0.5) * 0.6, 0, 0.01, 0);
			} else if (!spirit() && this.random.nextInt(40) == 0) {
				level().addParticle(ParticleTypes.BUBBLE_POP, getX(), getY() + 0.5, getZ(), 0, 0.02, 0);
			}
		}
	}

	/** The middle of the circle it swims (its own spot until the centre is known). */
	public Vec3 pondCenter() {
		if (!this.entityData.get(HAS_CENTER)) return position();
		return new Vec3(this.entityData.get(CENTER_X), this.entityData.get(CENTER_Y), this.entityData.get(CENTER_Z));
	}

	/** Where the fish is at a given game time: on a circle around the pond's centre, Tui and La half a turn apart. */
	private Vec3 orbit(long time) {
		double period = Math.max(20, BendingConfig.get().d("spirit.fishOrbitTicks"));
		double r = BendingConfig.get().d("spirit.fishOrbitRadius");
		double a = time / period * Math.PI * 2 + (variant() == LA ? Math.PI : 0);
		double bob = Math.sin(time / 23.0 + variant() * 1.7) * 0.04;
		return new Vec3(this.entityData.get(CENTER_X) + Math.cos(a) * r, this.entityData.get(CENTER_Y) + bob,
				this.entityData.get(CENTER_Z) + Math.sin(a) * r);
	}

	/** The middle of the spirit water within 6 blocks (the pond the template put us in), or our own spot. */
	private void findCenter() {
		BlockPos at = blockPosition();
		double sx = 0, sz = 0;
		int n = 0;
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-6, -1, -6), at.offset(6, 1, 6))) {
			if (level().getBlockState(q).is(ModBlocks.SPIRIT_WATER)) {
				sx += q.getX() + 0.5;
				sz += q.getZ() + 0.5;
				n++;
			}
		}
		this.entityData.set(CENTER_X, (float) (n > 0 ? sx / n : getX()));
		this.entityData.set(CENTER_Y, (float) getY());
		this.entityData.set(CENTER_Z, (float) (n > 0 ? sz / n : getZ()));
		this.entityData.set(HAS_CENTER, true);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) {
			if (spirit()) {
				SpiritTrade.open(p, this);
			} else {
				p.sendOverlayMessage(Component.translatable("message.avatarbending.spirit.fish_" + (variant() == LA ? "la" : "tui")));
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean isPickable() {
		return true;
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

	/** Not even {@code /kill}: the moon and the ocean spirits cannot die. */
	@Override
	public void kill(ServerLevel level) {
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
		setup(input.getIntOr("Variant", TUI), input.getBooleanOr("Spirit", false));
		if (input.getBooleanOr("HasCenter", false)) {
			this.entityData.set(CENTER_X, input.getFloatOr("CenterX", (float) getX()));
			this.entityData.set(CENTER_Y, input.getFloatOr("CenterY", (float) getY()));
			this.entityData.set(CENTER_Z, input.getFloatOr("CenterZ", (float) getZ()));
			this.entityData.set(HAS_CENTER, true);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putInt("Variant", variant());
		output.putBoolean("Spirit", spirit());
		boolean has = this.entityData.get(HAS_CENTER);
		output.putBoolean("HasCenter", has);
		if (has) {
			output.putFloat("CenterX", this.entityData.get(CENTER_X));
			output.putFloat("CenterY", this.entityData.get(CENTER_Y));
			output.putFloat("CenterZ", this.entityData.get(CENTER_Z));
		}
	}
}
