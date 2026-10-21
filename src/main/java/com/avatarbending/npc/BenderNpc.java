package com.avatarbending.npc;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Stamina;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.sound.ModSounds;

/**
 * A hostile bender: a player-shaped monster that bends with the real abilities through the same framework as players
 * (same checks, stamina, cooldowns, animations, effects and sounds), driven by {@link BenderCombatGoal} instead of
 * keys. Hostile to players only: it never targets other mobs, and only fights back against players.
 */
public class BenderNpc extends Monster implements Benders.BenderProvider {
	private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(BenderNpc.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> BLUE_FIRE = SynchedEntityData.defineId(BenderNpc.class, EntityDataSerializers.BOOLEAN);

	private final NpcVariant variant;
	/**
	 * Created on first use: Mob's constructor calls {@link #registerGoals()} (whose combat goal keeps the bender)
	 * before this class's field initializers run, so a field initializer would hand the goal null.
	 */
	private NpcBender bender;
	private BenderCombatGoal combat;

	public BenderNpc(EntityType<? extends BenderNpc> type, Level level, NpcVariant variant) {
		super(type, level);
		this.variant = variant;
		this.xpReward = BendingConfig.get().i("npc.xp");
	}

	public static AttributeSupplier.Builder createAttributes() {
		ConfigTree c = BendingConfig.get();
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, c.d("npc.health"))
				.add(Attributes.MOVEMENT_SPEED, c.d("npc.speed"))
				.add(Attributes.FOLLOW_RANGE, c.d("npc.noticeRange"))
				.add(Attributes.ATTACK_DAMAGE, 2.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(SKIN, 0);
		builder.define(BLUE_FIRE, false);
	}

	@Override
	protected void registerGoals() {
		combat = new BenderCombatGoal(this);
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, combat);
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		// players only: they fight back against a player who hits them and go after players they notice
		// a player out of sight is chased for npc.giveUpTicks, not vanilla's 3 seconds
		int memory = BendingConfig.get().i("npc.giveUpTicks");
		HurtByTargetGoal retaliate = new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return BenderNpc.this.getLastHurtByMob() instanceof Player && super.canUse();
			}
		};
		retaliate.setUnseenMemoryTicks(memory);
		this.targetSelector.addGoal(1, retaliate);
		NearestAttackableTargetGoal<Player> notice = new NearestAttackableTargetGoal<>(this, Player.class, true);
		notice.setUnseenMemoryTicks(memory);
		this.targetSelector.addGoal(2, notice);
	}

	@Override
	public Bender bender() {
		if (bender == null) bender = new NpcBender(this);
		return bender;
	}

	public NpcVariant variant() {
		return variant;
	}

	public int skin() {
		return this.entityData.get(SKIN);
	}

	public boolean blueFire() {
		return this.entityData.get(BLUE_FIRE);
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
			SpawnGroupData groupData) {
		this.entityData.set(SKIN, getRandom().nextInt(NpcVariant.SKINS));
		if (variant.element() == com.avatarbending.bender.Element.FIRE) {
			this.entityData.set(BLUE_FIRE, getRandom().nextDouble() < BendingConfig.get().d("npc.blueFireChance"));
		}
		return super.finalizeSpawn(level, difficulty, reason, groupData);
	}

	/** What the combat AI is doing (the gameplay test logs it). */
	public String combatState() {
		return combat == null ? "no combat goal" : combat.state();
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel)) return;
		// after movement: face the aim again, so the abilities ticking at the end of the server tick fire where it looks
		if (combat != null) combat.reaim();
		Stamina.tick(bender());
		bender().runtime().expireCooldowns(level().getGameTime());
		boolean fighting = getTarget() != null;
		Benders.setPublic(this, Benders.publicState(this).withElement(variant.element(), blueFire()).withFighting(fighting));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Skin", skin());
		output.putBoolean("BlueFire", blueFire());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(SKIN, Math.floorMod(input.getIntOr("Skin", 0), NpcVariant.SKINS));
		this.entityData.set(BLUE_FIRE, input.getBooleanOr("BlueFire", false));
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return sound("npc.hurt");
	}

	@Override
	protected SoundEvent getDeathSound() {
		return sound("npc.death");
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return getTarget() == null ? sound("npc.idle") : null;
	}

	private static SoundEvent sound(String id) {
		var holder = ModSounds.get(id);
		return holder == null ? null : holder.value();
	}

	@Override
	public int getAmbientSoundInterval() {
		return 240;
	}
}
