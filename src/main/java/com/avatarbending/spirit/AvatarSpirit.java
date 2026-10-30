package com.avatarbending.spirit;

import java.util.UUID;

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
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;

/**
 * The spirit of a past Avatar (decision 115): Roku (variant 0), who steps out of his statue in the Fire Temple at
 * sunset, and Kyoshi (variant 1), who appears by her statue on Kyoshi Island at midnight. Only avatars can see them
 * (the server sends them to nobody else). They float, cannot be hurt or pushed, turn to face the avatar they came for,
 * and fade after {@code spirit.avatars.lifeTicks}. Right clicked by that avatar, they speak and teach their element's full
 * potential ({@link AvatarSpirits#talk}).
 */
public class AvatarSpirit extends PathfinderMob {
	public static final int ROKU = 0, KYOSHI = 1;
	private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(AvatarSpirit.class, EntityDataSerializers.INT);

	private UUID student;
	private int life = com.avatarbending.config.BendingConfig.get().i("spirit.avatars.lifeTicks");

	public AvatarSpirit(EntityType<? extends AvatarSpirit> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
		this.setNoAi(true);
		this.noPhysics = true;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(VARIANT, ROKU);
	}

	public int variant() {
		return this.entityData.get(VARIANT);
	}

	/** The element whose full potential this spirit teaches. */
	public Element element() {
		return variant() == KYOSHI ? Element.EARTH : Element.FIRE;
	}

	public void setup(int variant, UUID student, int life) {
		this.entityData.set(VARIANT, variant == KYOSHI ? KYOSHI : ROKU);
		this.student = student;
		this.life = life;
	}

	public UUID student() {
		return student;
	}

	@Override
	public void tick() {
		super.tick();
		setDeltaMovement(Vec3.ZERO);
		if (!(level() instanceof ServerLevel level)) return;
		if (--life <= 0) {
			AvatarSpirits.fade(level, this);
			return;
		}
		Player who = student == null ? null : level.getPlayerByUUID(student);
		if (who != null) {
			Vec3 d = who.position().subtract(position());
			float yaw = (float) (Math.atan2(d.z, d.x) * 180 / Math.PI) - 90f;
			setYRot(yaw);
			setYHeadRot(yaw);
			setYBodyRot(yaw);
		}
	}

	/** Only avatars see the spirits of the past Avatars. */
	@Override
	public boolean broadcastToPlayer(ServerPlayer player) {
		return Benders.data(player).element() == Element.AVATAR;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) AvatarSpirits.talk(p, this);
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public void kill(ServerLevel level) {
		AvatarSpirits.fade(level, this);
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity entity) {
	}

	@Override
	public boolean canBeHitByProjectile() {
		return false;
	}

	/** They come again when called; they are never saved with the world. */
	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}
}
