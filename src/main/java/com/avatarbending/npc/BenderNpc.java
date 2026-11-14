package com.avatarbending.npc;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Stamina;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.registry.ModItems;
import com.avatarbending.sound.ModSounds;

/**
 * An NPC bender: a player-shaped mob that bends with the real abilities through the same framework as players (same
 * checks, stamina, cooldowns, animations, effects and sounds), driven by {@link BenderCombatGoal} instead of keys. It
 * only ever fights players.
 * <ul>
 * <li>Hostile benders hunt the players they notice and despawn like monsters.</li>
 * <li>Hama hunts every player who comes near her house; defeated, she drops the key to her locked chest.</li>
 * <li>Iroh only attacks players whose {@link EvilMeter evil meter} is high (or who attack him); everyone else can talk
 * to him (right click, {@link IrohDialogue}). Defeated, he drops his lightning scroll if he has not given it away.</li>
 * <li>The Water Tribe benders are peaceful: attack one and the tribe benders nearby fight back.</li>
 * </ul>
 * Only a bending defeat drops anything (exp, Hama's key, Iroh's scroll): see {@link #bendingKill}.
 * Characters and the tribe stay near their home (where they were placed), never despawn, and stay on Peaceful.
 */
public class BenderNpc extends Monster implements Benders.BenderProvider {
	private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(BenderNpc.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> BLUE_FIRE = SynchedEntityData.defineId(BenderNpc.class, EntityDataSerializers.BOOLEAN);
	/** The benders' blessing necklace is drawn on it (off by default; decision 115). */
	private static final EntityDataAccessor<Boolean> SHOW_BLESSING = SynchedEntityData.defineId(BenderNpc.class, EntityDataSerializers.BOOLEAN);
	/**
	 * Hama is only there on full-moon nights (decision 128): the rest of the time she is "away", not drawn, not there to
	 * touch, waiting at her home for the next full moon. She does not leave in the middle of a fight.
	 */
	private static final EntityDataAccessor<Boolean> AWAY = SynchedEntityData.defineId(BenderNpc.class, EntityDataSerializers.BOOLEAN);

	private final NpcVariant variant;
	/**
	 * Created on first use: Mob's constructor calls {@link #registerGoals()} (whose combat goal keeps the bender)
	 * before this class's field initializers run, so a field initializer would hand the goal null.
	 */
	private NpcBender bender;
	private BenderCombatGoal combat;
	/** Iroh: his lightning scroll is gone (given away or dropped). One scroll per Iroh, whoever gets it. */
	private boolean scrollGiven;
	/** When something last hurt it (Hama does not leave in the middle of a fight). */
	private long lastHurtAt = -100000;
	private boolean lowHealthSaid;
	/** Game time of the last bending hit it took (a push into lava or off a cliff still counts as bending). */
	private long lastBendingHit = Long.MIN_VALUE / 2;
	private long nextSpeech;

	public BenderNpc(EntityType<? extends BenderNpc> type, Level level, NpcVariant variant) {
		super(type, level);
		this.variant = variant;
		this.xpReward = variant.resident() ? character().i("xp") : BendingConfig.get().i("npc.xp");
		addVariantGoals();
		if (variant.resident()) setPersistenceRequired();
		// a Kyoshi Warrior's war fan (decision 115)
		if (!variant.bends()) setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
				new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
	}

	/** The variant's own settings ({@code npc.characters.<id>}); only for the characters and the tribe. */
	ConfigTree.Section character() {
		return BendingConfig.get().section("npc.characters." + variant.id());
	}

	public static AttributeSupplier.Builder createAttributes(NpcVariant variant) {
		ConfigTree c = BendingConfig.get();
		String own = "npc.characters." + variant.id() + ".";
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, variant.resident() ? c.d(own + "health") : c.d("npc.health"))
				.add(Attributes.MOVEMENT_SPEED, c.d("npc.speed"))
				.add(Attributes.FOLLOW_RANGE, variant.resident() ? c.d(own + "noticeRange") : c.d("npc.noticeRange"))
				.add(Attributes.ATTACK_DAMAGE, 2.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(SKIN, 0);
		builder.define(BLUE_FIRE, false);
		builder.define(SHOW_BLESSING, false);
		builder.define(AWAY, false);
	}

	/** The goals every NPC bender has (the variant is not known yet here, see the constructor). */
	@Override
	protected void registerGoals() {
		combat = new BenderCombatGoal(this);
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, combat);
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
	}

	/** Who it fights and where it walks, by variant. */
	private void addVariantGoals() {
		// players only: they fight back against a player who hits them
		// a player out of sight is chased for npc.giveUpTicks, not vanilla's 3 seconds
		int memory = BendingConfig.get().i("npc.giveUpTicks");
		HurtByTargetGoal retaliate = new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return BenderNpc.this.getLastHurtByMob() instanceof Player && super.canUse();
			}

			@Override
			protected void alertOther(Mob mob, LivingEntity target) {
				// a peaceful people stands together (the tribe, the nomads, the warriors), nobody else joins in
				if (mob instanceof BenderNpc other && other.variant == variant) super.alertOther(mob, target);
			}
		};
		if (variant.kind() == NpcVariant.Kind.PEACEFUL) retaliate.setAlertOthers();
		// the Kyoshi Warriors fight with their fans instead of bending (decision 115)
		if (!variant.bends()) {
			this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
			// vanilla's melee goal only starts with a path; without one, walk straight at the target
			this.goalSelector.addGoal(3, new ChargeGoal());
		}
		retaliate.setUnseenMemoryTicks(memory);
		this.targetSelector.addGoal(1, retaliate);
		switch (variant.kind()) {
			case HOSTILE -> {
				this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
				NearestAttackableTargetGoal<Player> notice = new NearestAttackableTargetGoal<>(this, Player.class, true);
				notice.setUnseenMemoryTicks(memory);
				this.targetSelector.addGoal(2, notice);
			}
			case CHARACTER -> {
				this.goalSelector.addGoal(4, new HomeGoal());
				// Hama: everyone; Iroh: only players whose evil meter is high
				NearestAttackableTargetGoal<Player> notice = new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
						(target, level) -> variant != NpcVariant.IROH
								|| target instanceof ServerPlayer p && EvilMeter.band(p) == EvilMeter.Band.EVIL);
				notice.setUnseenMemoryTicks(memory);
				this.targetSelector.addGoal(2, notice);
			}
			case PEACEFUL -> {
				this.goalSelector.addGoal(4, new HomeGoal());
				this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
			}
		}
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

	/** Iroh: has his scroll already gone to someone? */
	public boolean scrollGiven() {
		return scrollGiven;
	}

	void giveScroll() {
		scrollGiven = true;
	}

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
			SpawnGroupData groupData) {
		this.entityData.set(SKIN, getRandom().nextInt(variant.skins()));
		if (variant.element() == com.avatarbending.bender.Element.FIRE && variant.hostile()) {
			this.entityData.set(BLUE_FIRE, getRandom().nextDouble() < BendingConfig.get().d("npc.blueFireChance"));
		}
		if (variant.resident()) setHomeTo(blockPosition(), character().i("homeRadius"));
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
		if (variant.resident() && !hasHome()) setHomeTo(blockPosition(), character().i("homeRadius"));
		if (variant == NpcVariant.HAMA && fullMoonOnly((ServerLevel) level())) return;
		// after movement: face the aim again, so the abilities ticking at the end of the server tick fire where it looks
		if (combat != null) combat.reaim();
		Stamina.tick(bender());
		bender().runtime().expireCooldowns(level().getGameTime());
		boolean fighting = getTarget() != null;
		Benders.setPublic(this, Benders.publicState(this).withElement(variant.element(), blueFire()).withFighting(fighting));
		if (variant.kind() == NpcVariant.Kind.CHARACTER) boss((ServerLevel) level());
		if (fighting && !lowHealthSaid && variant.kind() == NpcVariant.Kind.CHARACTER && getHealth() < getMaxHealth() * 0.3f) {
			lowHealthSaid = true;
			say("low");
		}
	}

	/** True while Hama is away (not a full-moon night): nothing to see, hit, push or talk to. */
	public boolean away() {
		return this.entityData.get(AWAY);
	}

	/**
	 * Hama comes on full-moon nights only (decision 128). Out of them, once she is not fighting, she leaves in a swirl of
	 * mist and waits, unseen and untouchable, at her home; when the full moon rises she steps out of the mist there.
	 * Returns true while she is away (the rest of her tick is skipped).
	 */
	private boolean fullMoonOnly(ServerLevel level) {
		boolean fighting = getTarget() != null || level.getGameTime() - lastHurtAt < 200;
		boolean present = com.avatarbending.world.TimeConditions.isFullMoon(level) || fighting;
		if (!present && !away()) {
			com.avatarbending.net.Fx.send(level, "spirit.kyoshi_mist", position().add(0, 1, 0), net.minecraft.world.phys.Vec3.ZERO, 1f, 0);
			com.avatarbending.sound.BendingSounds.play(this, "npc.hama.voice", 0.6f);
			this.entityData.set(AWAY, true);
			setTarget(null);
			getNavigation().stop();
			setInvisible(true);
			if (hasHome()) {
				BlockPos home = getHomePosition();
				teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
			}
			if (bossBar != null) bossBar.removeAllPlayers();
		} else if (present && away()) {
			this.entityData.set(AWAY, false);
			setInvisible(false);
			com.avatarbending.net.Fx.send(level, "spirit.kyoshi_mist", position().add(0, 1, 0), net.minecraft.world.phys.Vec3.ZERO, 1f, 0);
			com.avatarbending.sound.BendingSounds.play(this, "npc.hama.voice", 0.8f);
		}
		if (away()) {
			setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
			getNavigation().stop();
			if (getTarget() != null) setTarget(null);
			return true;
		}
		return false;
	}

	@Override
	public boolean isPickable() {
		return !away() && super.isPickable();
	}

	@Override
	public boolean isPushable() {
		return !away() && super.isPushable();
	}

	@Override
	public void setTarget(LivingEntity target) {
		LivingEntity before = getTarget();
		super.setTarget(target);
		if (target instanceof Player && before != target && level() instanceof ServerLevel) {
			switch (variant) {
				case HAMA -> say("notice");
				case IROH -> say(target instanceof ServerPlayer p && EvilMeter.band(p) == EvilMeter.Band.EVIL ? "notice_evil" : "defend");
				case TRIBE, AIR_NOMAD, KYOSHI_WARRIOR -> say("defend");
				default -> {
				}
			}
		}
	}

	/** A line over the heads of the players around (characters and the tribe only), at most every few seconds. */
	void say(String line) {
		if (!variant.resident() || !(level() instanceof ServerLevel)) return;
		long now = level().getGameTime();
		if (now < nextSpeech) return;
		nextSpeech = now + 60;
		NpcSpeech.say(this, variant.id() + "." + line);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND || (variant != NpcVariant.IROH && variant.kind() != NpcVariant.Kind.PEACEFUL)) {
			return super.mobInteract(player, hand);
		}
		if (getTarget() != null) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) {
			if (variant == NpcVariant.IROH) {
				if (EvilMeter.band(p) == EvilMeter.Band.EVIL) setTarget(p);
				else IrohDialogue.open(p, this);
			} else {
				getLookControl().setLookAt(p);
				NpcSpeech.sayTo(p, this, variant.id() + ".greet_" + getRandom().nextInt(4));
			}
		}
		return InteractionResult.SUCCESS;
	}

	// ------------------------------------------------------------------ the bosses (decision 115)

	private net.minecraft.server.level.ServerBossEvent bossBar;
	private boolean enraged;
	/** Decision 121: their own telegraphed attacks, and how many players they last fought (their health scales). */
	private BossMoves bossMoves;
	private int lastParty;

	/** True while a boss attack runs: the ordinary combat waits. */
	public boolean bossBusy() {
		return bossMoves != null && bossMoves.busy();
	}

	boolean enraged() {
		return enraged;
	}

	/**
	 * Hama and Iroh fight like bosses: a boss bar for the players near them while they fight, and below
	 * {@code npc.boss.enrageHealth} of their health a second wind (faster, tougher, a line and a burst).
	 */
	private void boss(ServerLevel level) {
		ConfigTree.Section c = BendingConfig.get().section("npc.boss");
		if (bossBar == null) {
			bossBar = new net.minecraft.server.level.ServerBossEvent(getUUID(), getDisplayName(), variant == NpcVariant.HAMA
					? net.minecraft.world.BossEvent.BossBarColor.PURPLE : net.minecraft.world.BossEvent.BossBarColor.RED,
					net.minecraft.world.BossEvent.BossBarOverlay.NOTCHED_10);
		}
		bossBar.setProgress(Math.max(0f, Math.min(1f, getHealth() / getMaxHealth())));
		boolean fighting = getTarget() instanceof Player;
		double r = c.d("barRange");
		// decision 121: the more players fight them, the more health they have (the share they had is kept)
		java.util.List<ServerPlayer> foes = new java.util.ArrayList<>();
		if (fighting) {
			for (ServerPlayer p : level.players()) {
				if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.distanceToSqr(this) < r * r) foes.add(p);
			}
			int party = Math.max(1, foes.size());
			if (party != lastParty) {
				float share = getHealth() / getMaxHealth();
				com.avatarbending.util.Attr.set(this, net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH,
						com.avatarbending.AvatarBending.id("boss_party"), c.d("healthPerExtraPlayer") * (party - 1),
						net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
				setHealth(share * getMaxHealth());
				lastParty = party;
			}
		}
		if (bossMoves == null) {
			bossMoves = new BossMoves(this);
			// a boss saved before decision 121 keeps the health it was made with: give it its current base health
			var maxHealth = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
			double base = BendingConfig.get().d("npc.characters." + variant.id() + ".health");
			if (maxHealth != null && maxHealth.getBaseValue() != base) {
				float share = getHealth() / getMaxHealth();
				maxHealth.setBaseValue(base);
				setHealth(share * getMaxHealth());
			}
		}
		bossMoves.tick(level, foes, enraged);
		for (ServerPlayer p : level.players()) {
			boolean show = fighting && p.distanceToSqr(this) < r * r;
			boolean shown = bossBar.getPlayers().contains(p);
			if (show && !shown) bossBar.addPlayer(p);
			else if (!show && shown) bossBar.removePlayer(p);
		}
		if (!enraged && fighting && getHealth() < getMaxHealth() * c.f("enrageHealth")) {
			enraged = true;
			int ticks = c.i("enrageTicks");
			addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED, ticks, c.i("enrageSpeed")));
			addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, ticks, c.i("enrageResistance")));
			nextSpeech = 0;
			say("enraged");
			com.avatarbending.net.Fx.send(level, "npc.boss_enrage", position().add(0, 1, 0), net.minecraft.world.phys.Vec3.ZERO, 1f,
					variant == NpcVariant.HAMA ? 0x8A1A3A : 0xFF7A1F);
			com.avatarbending.sound.BendingSounds.play(this, "npc.boss_enrage");
		}
		if (!fighting && getHealth() >= getMaxHealth()) enraged = false;
	}

	@Override
	public void remove(RemovalReason reason) {
		if (bossBar != null) bossBar.removeAllPlayers();
		super.remove(reason);
	}

	public boolean showBlessing() {
		return this.entityData.get(SHOW_BLESSING);
	}

	public void setShowBlessing(boolean show) {
		this.entityData.set(SHOW_BLESSING, show);
	}

	@Override
	public void die(DamageSource source) {
		if (bossBar != null) bossBar.removeAllPlayers();
		if (level() instanceof ServerLevel && variant.kind() == NpcVariant.Kind.CHARACTER) {
			nextSpeech = 0;
			say("defeated");
		}
		super.die(source);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (away()) return false;
		if (source.getEntity() != null) lastHurtAt = level.getGameTime();
		if (source.is(BendingDamage.BENDING_TAG)) lastBendingHit = level.getGameTime();
		return super.hurtServer(level, source, amount);
	}

	/**
	 * Only bending defeats a bender (decision 108): killed by a bending hit, or by the world (a fall, lava, the void)
	 * soon after one. A sword, a mace, an arrow or anything else with an attacker behind it is no bending kill.
	 */
	public boolean bendingKill(DamageSource source) {
		if (source.is(BendingDamage.BENDING_TAG)) return true;
		return source.getEntity() == null && level().getGameTime() - lastBendingHit <= BendingConfig.get().i("npc.bendingKillWindowTicks");
	}

	/** Killed without bending: nothing drops, no exp, no key (Hama) and no scroll (Iroh). */
	@Override
	protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
		if (bendingKill(source)) super.dropAllDeathLoot(level, source);
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
		super.dropCustomDeathLoot(level, source, killedByPlayer);
		if (variant == NpcVariant.HAMA) {
			spawnAtLocation(level, new ItemStack(ModItems.HAMAS_KEY));
		} else if (variant == NpcVariant.IROH && !scrollGiven) {
			scrollGiven = true;
			spawnAtLocation(level, new ItemStack(ModItems.LIGHTNING_SCROLL));
		} else if (variant == NpcVariant.SOLDIER && getRandom().nextDouble() < BendingConfig.get().d("world.raid.potionDropChance")) {
			// decision 115: the potion that calls a Fire Nation raid
			spawnAtLocation(level, new ItemStack(ModItems.FIRE_NATION_REVENGE_POTION));
		}
	}

	// ------------------------------------------------------------------ residents: home, persistence, peace

	@Override
	public boolean removeWhenFarAway(double distance) {
		return !variant.resident() && super.removeWhenFarAway(distance);
	}

	@Override
	public boolean requiresCustomPersistence() {
		return variant.resident() || super.requiresCustomPersistence();
	}

	/** The peaceful ones keep you up only while they are fighting you. */
	@Override
	public boolean isPreventingPlayerRest(ServerLevel level, Player player) {
		if (variant == NpcVariant.IROH || variant.kind() == NpcVariant.Kind.PEACEFUL) return getTarget() == player;
		return super.isPreventingPlayerRest(level, player);
	}

	/** Golems and other mobs leave Iroh and the tribe alone unless they are fighting. */
	@Override
	public boolean canBeSeenAsEnemy() {
		if (away()) return false;
		if (variant == NpcVariant.IROH || variant.kind() == NpcVariant.Kind.PEACEFUL) return getTarget() != null && super.canBeSeenAsEnemy();
		return super.canBeSeenAsEnemy();
	}

	@Override
	public SoundSource getSoundSource() {
		return variant == NpcVariant.IROH || variant.kind() == NpcVariant.Kind.PEACEFUL ? SoundSource.NEUTRAL : super.getSoundSource();
	}

	/**
	 * A Kyoshi Warrior's fallback when no path to the target can be found (vanilla's melee goal then never starts):
	 * walk straight at it, jumping over steps, and strike when in reach.
	 */
	private final class ChargeGoal extends Goal {
		private int cooldown;

		ChargeGoal() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity t = getTarget();
			return t != null && t.isAlive();
		}

		@Override
		public void tick() {
			LivingEntity t = getTarget();
			if (t == null) return;
			getLookControl().setLookAt(t, 30f, 30f);
			if (isWithinMeleeAttackRange(t)) {
				if (--cooldown <= 0 && level() instanceof ServerLevel server) {
					cooldown = 20;
					doHurtTarget(server, t);
				}
				return;
			}
			getMoveControl().setWantedPosition(t.getX(), t.getY(), t.getZ(), 1.2);
			if (horizontalCollision && onGround()) getJumpControl().jump();
		}
	}

	/** Walks back home when there is nothing to fight and it is too far away. */
	private final class HomeGoal extends Goal {
		HomeGoal() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return getTarget() == null && hasHome() && !isWithinHome();
		}

		@Override
		public boolean canContinueToUse() {
			return getTarget() == null && !getNavigation().isDone();
		}

		@Override
		public void start() {
			BlockPos home = getHomePosition();
			getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.9);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Skin", skin());
		output.putBoolean("BlueFire", blueFire());
		output.putBoolean("ScrollGiven", scrollGiven);
		output.putBoolean("ShowBlessing", showBlessing());
		if (hasHome()) {
			BlockPos home = getHomePosition();
			output.putBoolean("HasAvatarHome", true);
			output.putInt("AvatarHomeX", home.getX());
			output.putInt("AvatarHomeY", home.getY());
			output.putInt("AvatarHomeZ", home.getZ());
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(SKIN, Math.floorMod(input.getIntOr("Skin", 0), variant.skins()));
		this.entityData.set(BLUE_FIRE, input.getBooleanOr("BlueFire", false));
		this.scrollGiven = input.getBooleanOr("ScrollGiven", false);
		this.entityData.set(SHOW_BLESSING, input.getBooleanOr("ShowBlessing", false));
		if (variant.resident() && input.getBooleanOr("HasAvatarHome", false)) {
			setHomeTo(new BlockPos(input.getIntOr("AvatarHomeX", 0), input.getIntOr("AvatarHomeY", 0), input.getIntOr("AvatarHomeZ", 0)),
					character().i("homeRadius"));
		}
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
