package com.avatarbending.spirit.koh;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Attr;
import com.avatarbending.util.Motion;

/**
 * Koh, the Face Stealer (decision 128): a vast pale centipede of a spirit, fourteen blocks long, with a human mask for a
 * face that he changes for the faces he has stolen (his Blender model: {@code koh_idle}, {@code koh_crawl},
 * {@code koh_strike} and {@code koh_lunge}, and the face plate {@code koh_face} in four looks).
 *
 * <p>He lives in his lair round a dead tree ({@link KohLairBlockEntity}). Whoever comes in, he comes for: he crawls
 * closer, circles them and starts to talk ({@link KohEncounter}: the rules of showing no emotion, the keys, the
 * scares, his face stealing). Right-clicked while he talks, he answers a question ({@link KohTalk}).
 *
 * <p>Attacked before he has started talking to someone, he fights: a boss with a bar, health scaled by the players in
 * the lair, who changes faces every {@code koh.fight.faceSeconds} (the plate turns over in a dark flash) and fights
 * differently in each:
 * <ul>
 * <li><b>monkey face</b>: fast, and slips away whenever he is hit or every few seconds: a blink to somewhere round
 * his prey, then a darting bite;</li>
 * <li><b>monster face</b>: slow but his strikes are crushing and throw people back;</li>
 * <li><b>bender face</b>: keeps his distance and bends every element, each telegraphed: a cone of fire, a blast of air,
 * stone bursting up under everyone, water dragging them in, and lightning on the marks;</li>
 * <li><b>his own face</b> in between: strikes and lunges.</li>
 * </ul>
 * Beaten, he sinks back into the dark (he returns to his lair later) and everyone he has robbed in it gets their face
 * back.
 */
public class Koh extends PathfinderMob implements com.avatarbending.combat.Boss {
	/** LOOM: face to face, his face dropped to the eyes of the one he scares and his body arched up behind. */
	public static final int IDLE = 0, CRAWL = 1, STRIKE = 2, LUNGE = 3, LOOM = 4;
	public static final int FACE_OWN = 0, FACE_MONKEY = 1, FACE_MONSTER = 2, FACE_BENDER = 3;
	public static final String[] FACE_NAMES = {"own", "monkey", "monster", "bender"};
	private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(Koh.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> ANIM_AT = SynchedEntityData.defineId(Koh.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FACE = SynchedEntityData.defineId(Koh.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FACE_AT = SynchedEntityData.defineId(Koh.class, EntityDataSerializers.INT);
	/** The surface he clings to (decision 129): a {@link net.minecraft.core.Direction} index, the way its face looks. */
	private static final EntityDataAccessor<Integer> SURFACE = SynchedEntityData.defineId(Koh.class, EntityDataSerializers.INT);
	private static final Identifier MONKEY_SPEED = AvatarBending.id("koh_monkey_speed"), MONSTER_SLOW = AvatarBending.id("koh_monster_slow");

	private BlockPos home;
	private final KohEncounter encounter = new KohEncounter(this);
	/** How he gets about: on every surface of his cave (decision 129). */
	private final KohCrawler crawler = new KohCrawler(this);
	/** Where he is crawling to and how fast (blocks a tick); null when he stays. */
	private Vec3 goal;
	private double goalSpeed;
	/** The ground he has covered since his feet last clicked on the stone. */
	private double stride;
	private int still;
	// the fight
	private boolean fighting;
	private final Set<UUID> foes = new HashSet<>();
	private ServerBossEvent bar;
	private int faceTimer, attackTimer = -1, attackKind, blinkCooldown, moveTimer = -1, moveKind, idleTicks;
	private long nextMoveAt, nextDropAt;
	/** The drop from the ceiling (decision 129): where he lands, and how far along it is (-1: none). */
	private Vec3 dropAt;
	private int dropTimer = -1;
	private final List<Vec3> marks = new ArrayList<>();
	private Vec3 aim = Vec3.ZERO;

	/**
	 * The box he crawls in (decision 130): smaller than his hitbox (3.2 by 2.6, for blows), so a rough cave does not stop
	 * every other step of his. His body is drawn clinging to this box's face on the surface he holds.
	 */
	public static final float CRAWL_WIDTH = 2.2f, CRAWL_HEIGHT = 1.6f;

	public Koh(EntityType<? extends Koh> type, Level level) {
		super(type, level);
		setPersistenceRequired();
		this.xpReward = 120;
		// he moves himself, clinging to any surface: no gravity, no pushing, never stuck in the stone
		this.noPhysics = true;
		setNoGravity(true);
	}

	/** The surface he clings to: the way its face looks (UP the floor, DOWN the ceiling, a side a wall). */
	public net.minecraft.core.Direction surface() {
		return net.minecraft.core.Direction.from3DDataValue(this.entityData.get(SURFACE));
	}

	void setSurface(net.minecraft.core.Direction d) {
		if (surface() != d) this.entityData.set(SURFACE, d.get3DDataValue());
	}

	KohCrawler crawler() {
		return crawler;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 400.0).add(Attributes.MOVEMENT_SPEED, 0.26).add(Attributes.FOLLOW_RANGE, 64.0)
				.add(Attributes.ARMOR, 8.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.ATTACK_DAMAGE, 8.0).add(Attributes.STEP_HEIGHT, 1.5);
	}

	static ConfigTree.Section cfg() {
		return BendingConfig.get().section("koh");
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, IDLE);
		builder.define(ANIM_AT, 0);
		builder.define(FACE, FACE_OWN);
		builder.define(FACE_AT, 0);
		builder.define(SURFACE, net.minecraft.core.Direction.UP.get3DDataValue());
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
	}

	public int anim() {
		return this.entityData.get(ANIM);
	}

	public int animAt() {
		return this.entityData.get(ANIM_AT);
	}

	public int face() {
		return this.entityData.get(FACE);
	}

	public int faceAt() {
		return this.entityData.get(FACE_AT);
	}

	public String faceName() {
		return FACE_NAMES[Mth.clamp(face(), 0, 3)];
	}

	void setAnim(int anim) {
		this.entityData.set(ANIM_AT, (int) level().getGameTime());
		this.entityData.set(ANIM, anim);
	}

	/** Changes his face (the plate turns over in a dark flash; the client draws it). */
	void setFace(int face) {
		if (face() == face) return;
		this.entityData.set(FACE_AT, (int) level().getGameTime());
		this.entityData.set(FACE, face);
		if (level() instanceof ServerLevel level) {
			Fx.send(level, "koh.face_change", head(), Vec3.ZERO, 1f, 0x1A0E14);
			BendingSounds.play(this, "koh.face_change");
		}
		applyFace(face);
	}

	private void applyFace(int face) {
		ConfigTree.Section c = cfg().sub("fight");
		if (face == FACE_MONKEY) Attr.set(this, Attributes.MOVEMENT_SPEED, MONKEY_SPEED, c.d("monkeySpeed") - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		else Attr.clear(this, Attributes.MOVEMENT_SPEED, MONKEY_SPEED);
		if (face == FACE_MONSTER) Attr.set(this, Attributes.MOVEMENT_SPEED, MONSTER_SLOW, c.d("monsterSpeed") - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		else Attr.clear(this, Attributes.MOVEMENT_SPEED, MONSTER_SLOW);
	}

	public BlockPos home() {
		return home;
	}

	public void setHome(BlockPos home) {
		this.home = home;
	}

	public KohEncounter encounter() {
		return encounter;
	}

	public boolean fighting() {
		return fighting;
	}

	/** Where his face is: at the front of his body, a little off the surface he clings to. */
	public Vec3 head() {
		net.minecraft.core.Direction n = surface();
		Vec3 up = KohCrawler.unit(n);
		Vec3 fwd = Vec3.directionFromRotation(getXRot(), getYRot());
		return position().add(feetOffset(n, CRAWL_WIDTH, CRAWL_HEIGHT)).add(fwd.scale(cfg().d("headForward"))).add(up.scale(cfg().d("headHeight")));
	}

	/**
	 * Where his feet are from his entity position on a surface facing {@code n} (decision 129): the middle of the side of
	 * his box that touches it (the bottom on the floor, the top on the ceiling, a side on a wall). The renderer stands his
	 * model there.
	 */
	public static Vec3 feetOffset(net.minecraft.core.Direction n, float width, float height) {
		Vec3 up = KohCrawler.unit(n);
		double extent = n.getAxis() == net.minecraft.core.Direction.Axis.Y ? height * 0.5 : width * 0.5;
		return new Vec3(0, height * 0.5, 0).subtract(up.scale(extent));
	}

	// ------------------------------------------------------------------ ticking

	@Override
	public void tick() {
		this.noPhysics = true;
		setDeltaMovement(Vec3.ZERO);
		super.tick();
		if (!(level() instanceof ServerLevel level)) return;
		if (home == null) home = blockPosition();
		if (tickCount == 1 || (tickCount % 20 == 0 && !crawler.fits(level, position()))) {
			// never inside the stone: from a reload, a blink gone wrong, or blocks placed on him
			KohCrawler.Spot free = crawler.spotNear(level, position(), 5);
			if (free != null) crawler.place(free);
		}
		if (fighting) {
			fight(level);
		} else {
			encounter.tick(level);
		}
		double moved = goal != null || crawler.leaping() ? crawler.crawl(level, goal == null ? position() : goal, goalSpeed) : 0;
		if (goal != null && !crawler.leaping() && (position().distanceToSqr(goal) < 0.6 || moved < 0.001 && ++still > 30)) {
			goal = null;
			still = 0;
		} else if (moved > 0.001) {
			still = 0;
		}
		// his many feet on the stone (decision 129): a dry rattle every stride, faster and louder the faster he goes
		stride += moved;
		if (stride > 0.9) {
			stride = 0;
			BendingSounds.play(level, position(), "koh.legs", (float) Math.min(1.4, 0.55 + moved * 2.0));
		}
		// the crawl animation follows his movement; the attacks end on their own
		int a = anim();
		if (a == STRIKE || a == LUNGE) {
			int len = a == STRIKE ? 12 : 8;
			if (level.getGameTime() - animAt() >= len) setAnim(IDLE);
		} else if (a != LOOM) {
			boolean moving = moved > 0.01;
			if (moving && a != CRAWL) setAnim(CRAWL);
			else if (!moving && a == CRAWL && ++idleTicks > 4) {
				idleTicks = 0;
				setAnim(IDLE);
			}
		}
		if (bar != null) bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0f, 1f));
	}

	/**
	 * For the world test (decision 130): crawls him to {@code goals} spots round where he is, one after another, at most
	 * {@code ticksEach} ticks each. Returns how many ticks he spent inside the stone (it must be none) and how many spots
	 * he reached.
	 */
	public int[] crawlCheck(ServerLevel level, int goals, int ticksEach) {
		int inside = 0, reached = 0;
		// where his first tick in the game would put him (he may have been called up inside the stone)
		KohCrawler.Spot startAt = crawler.spotNear(level, position(), 5);
		if (startAt != null) crawler.place(startAt);
		for (int g = 0; g < goals; g++) {
			Vec3 at = position().add(getRandom().nextGaussian() * 12, getRandom().nextGaussian() * 6, getRandom().nextGaussian() * 12);
			KohCrawler.Spot s = crawler.spotNear(level, at, 5);
			if (s == null) continue;
			moveTo(s.pos(), 1.0);
			for (int t = 0; t < ticksEach && goal != null; t++) {
				crawler.crawl(level, goal, goalSpeed);
				if (!crawler.fits(level, position())) inside++;
				if (position().distanceToSqr(goal) < 0.6) {
					goal = null;
					reached++;
				}
			}
			goal = null;
		}
		return new int[] {inside, reached};
	}

	/** Turns to face a point (head and body); not while he crawls, which turns him along his way (decision 130). */
	void faceTowards(Vec3 at, float maxTurn) {
		if (moving()) return;
		Vec3 d = at.subtract(position());
		net.minecraft.core.Direction n = surface();
		if (n.getAxis() != net.minecraft.core.Direction.Axis.Y) {
			// on a wall: his head turned along the wall towards them
			if (d.lengthSqr() > 1e-4) crawler.face(d.normalize(), n);
			return;
		}
		float want = (float) (Math.atan2(d.z, d.x) * 180 / Math.PI) - 90f;
		float yaw = getYRot() + Mth.clamp(Mth.wrapDegrees(want - getYRot()), -maxTurn, maxTurn);
		setYRot(yaw);
		setXRot(0f);
		setYHeadRot(yaw);
		setYBodyRot(yaw);
	}

	/**
	 * Crawls there along the surfaces of the cave ({@link KohCrawler}); {@code speed} scales his crawl
	 * ({@code koh.crawlSpeed} blocks a tick).
	 */
	void moveTo(Vec3 at, double speed) {
		goal = at;
		goalSpeed = cfg().d("crawlSpeed") * speed;
	}

	void stopMoving() {
		goal = null;
	}

	/** For the screenshots (decision 131): crawls him to {@code at} as he crawls about his lair. */
	public void debugCrawlTo(Vec3 at) {
		moveTo(at, 1.0);
	}

	boolean moving() {
		return goal != null || crawler.leaping();
	}

	/**
	 * Moves to a place at once (his blinks and his face-to-face scares): the nearest free spot on any surface round
	 * {@code at}, never inside a block (decision 129). False if there is no room there (he stays).
	 */
	boolean blinkTo(ServerLevel level, Vec3 at) {
		return blinkTo(level, at, true);
	}

	/** As {@link #blinkTo(ServerLevel, Vec3)}; {@code seen} false: he is simply there, no flash and no sound (unseen). */
	boolean blinkTo(ServerLevel level, Vec3 at, boolean seen) {
		KohCrawler.Spot s = crawler.spotNear(level, at, 4);
		if (s == null) return false;
		if (seen) Fx.send(level, "koh.blink", position().add(0, 1.2, 0), Vec3.ZERO, 1f, 0x120A10);
		crawler.place(s);
		goal = null;
		if (seen) {
			Fx.send(level, "koh.blink", position().add(0, 1.2, 0), Vec3.ZERO, 1f, 0x120A10);
			BendingSounds.play(this, "koh.blink");
		}
		return true;
	}

	// ------------------------------------------------------------------ being hurt: a fight, or an emotion

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.getEntity() instanceof ServerPlayer p) {
			// striking at him while he talks to you is the worst emotion of all
			if (!fighting && encounter.talkingTo(p)) {
				encounter.emotion(level, p, "attack");
				return false;
			}
			if (!fighting) startFight(level, p);
			foes.add(p.getUUID());
			// the monkey face slips away from blows
			if (face() == FACE_MONKEY && blinkCooldown <= 0 && getRandom().nextFloat() < cfg().sub("fight").f("monkeyDodgeChance")) {
				blinkCooldown = cfg().sub("fight").i("monkeyBlinkCooldown");
				blinkAround(level, p);
				return false;
			}
		}
		// a fight with him is long (decision 129): he takes only part of every blow
		if (fighting && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) amount *= cfg().sub("fight").f("damageTaken");
		return super.hurtServer(level, source, amount);
	}

	private void startFight(ServerLevel level, ServerPlayer first) {
		fighting = true;
		encounter.release(level);
		foes.add(first.getUUID());
		int players = 0;
		for (ServerPlayer p : level.players()) {
			if (p.distanceToSqr(this) < 64 * 64) players++;
		}
		ConfigTree.Section c = cfg().sub("fight");
		double health = c.d("health") + c.d("healthPerExtraPlayer") * Math.max(0, players - 1);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
		setHealth((float) health);
		bar = new ServerBossEvent(getUUID(), Component.translatable("entity.avatarbending.koh.boss"), BossEvent.BossBarColor.PURPLE,
				BossEvent.BossBarOverlay.NOTCHED_10);
		bar.setDarkenScreen(true);
		// decision 129: no music in his lair, not even for his fight (the owner wants it silent and frightening)
		bar.setPlayBossMusic(false);
		faceTimer = 0;
		nextMoveAt = level.getGameTime() + 60;
		nextDropAt = level.getGameTime() + c.i("dropEvery");
		KohTalk.sayNear(level, this, "fight_start");
		BendingSounds.play(this, "koh.roar");
		Cinematics.shake(level, position(), 40, 0.6f, 20);
		for (ServerPlayer p : level.players()) {
			if (p.distanceToSqr(this) < 64 * 64) Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.KOH_MET);
		}
	}

	private void endFight() {
		fighting = false;
		foes.clear();
		if (bar != null) {
			bar.removeAllPlayers();
			bar = null;
		}
		attackTimer = -1;
		moveTimer = -1;
		dropTimer = -1;
		setFace(FACE_OWN);
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(cfg().sub("fight").d("health"));
		setHealth(getMaxHealth());
	}

	// ------------------------------------------------------------------ the fight

	private void fight(ServerLevel level) {
		ConfigTree.Section c = cfg().sub("fight");
		// who he fights: those who hit him and are still close, in the lair
		List<ServerPlayer> targets = new ArrayList<>();
		for (ServerPlayer p : level.players()) {
			if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.distanceToSqr(this) < c.d("leash") * c.d("leash")) {
				if (foes.contains(p.getUUID()) || p.distanceToSqr(this) < 24 * 24) targets.add(p);
			}
		}
		for (ServerPlayer p : level.players()) {
			boolean show = targets.contains(p);
			if (show && !bar.getPlayers().contains(p)) bar.addPlayer(p);
			else if (!show && bar.getPlayers().contains(p)) bar.removePlayer(p);
		}
		if (targets.isEmpty() || (home != null && distanceToSqr(Vec3.atCenterOf(home)) > c.d("leash") * c.d("leash") * 1.5)) {
			// everyone fled: he goes back to his tree
			endFight();
			if (home != null) moveTo(Vec3.atBottomCenterOf(home), 1.0);
			return;
		}
		ServerPlayer target = targets.getFirst();
		for (ServerPlayer p : targets) {
			if (p.distanceToSqr(this) < target.distanceToSqr(this)) target = p;
		}
		if (blinkCooldown > 0) blinkCooldown--;
		// a new face every few seconds; below half health they come faster
		int faceTicks = (int) (c.i("faceSeconds") * 20 * (getHealth() < getMaxHealth() / 2 ? c.d("secondWindFaster") : 1.0));
		if (++faceTimer >= faceTicks && attackTimer < 0 && moveTimer < 0) {
			faceTimer = 0;
			int next;
			do {
				next = getRandom().nextInt(4);
			} while (next == face());
			setFace(next);
		}
		if (dropTimer >= 0) {
			drop(level, targets, c);
			return;
		}
		if (moveTimer >= 0) {
			benderMove(level, targets, c);
			return;
		}
		if (attackTimer < 0 && face() != FACE_BENDER && level.getGameTime() >= nextDropAt) {
			nextDropAt = level.getGameTime() + c.i("dropEvery") + getRandom().nextInt(60);
			if (startDrop(level, target, c)) return;
		}
		if (attackTimer >= 0) {
			attack(level, target, c);
			return;
		}
		Vec3 at = target.position();
		double d = Math.sqrt(distanceToSqr(at));
		faceTowards(at, 12f);
		switch (face()) {
			case FACE_BENDER -> {
				// keeps away and bends
				if (d < c.d("benderKeepAway")) moveTo(position().add(position().subtract(at).normalize().scale(6)), 1.1);
				else if (d > c.d("benderKeepAway") + 8) moveTo(at, 1.0);
				else stopMoving();
				if (level.getGameTime() >= nextMoveAt) startBenderMove(level, targets, c);
			}
			case FACE_MONKEY -> {
				moveTo(at, 1.3);
				if (blinkCooldown <= 0 && getRandom().nextInt(c.i("monkeyBlinkEvery")) == 0) {
					blinkCooldown = c.i("monkeyBlinkCooldown");
					blinkAround(level, target);
				}
				if (d < c.d("lungeReach")) startAttack(LUNGE);
			}
			default -> {
				moveTo(at, 1.0);
				if (d < c.d("strikeReach")) startAttack(getRandom().nextBoolean() ? STRIKE : LUNGE);
			}
		}
	}

	private void blinkAround(ServerLevel level, ServerPlayer target) {
		// in their sight if the cave allows (on a wall or the ceiling too), round about them otherwise
		KohCrawler.Spot s = crawler.spotInView(level, target, 4, 9, 40);
		if (s != null) {
			Fx.send(level, "koh.blink", position().add(0, 1.2, 0), Vec3.ZERO, 1f, 0x120A10);
			crawler.place(s);
			Fx.send(level, "koh.blink", position().add(0, 1.2, 0), Vec3.ZERO, 1f, 0x120A10);
			BendingSounds.play(this, "koh.blink");
		} else {
			double a = getRandom().nextDouble() * Math.PI * 2, r = 4 + getRandom().nextDouble() * 4;
			blinkTo(level, target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r));
		}
		faceTowards(target.position(), 180f);
	}

	/** Up onto the ceiling over {@code target}, if the cave has one there: dust falls, the stone creaks, then he drops. */
	private boolean startDrop(ServerLevel level, ServerPlayer target, ConfigTree.Section c) {
		KohCrawler.Spot s = crawler.spotNear(level, target.getEyePosition().add(0, 5, 0), 4);
		if (s == null || s.normal() != net.minecraft.core.Direction.DOWN) return false;
		Fx.send(level, "koh.blink", position().add(0, 1.2, 0), Vec3.ZERO, 1f, 0x120A10);
		crawler.place(s);
		stopMoving();
		dropAt = target.position();
		dropTimer = 0;
		BendingSounds.play(this, "koh.creak");
		return true;
	}

	private void drop(ServerLevel level, List<ServerPlayer> targets, ConfigTree.Section c) {
		dropTimer++;
		int warn = c.i("dropTelegraph");
		if (dropTimer < warn) {
			// it follows them a little while he hangs there, the dust showing where he will land
			ServerPlayer t = targets.getFirst();
			dropAt = dropAt.add(t.position().subtract(dropAt).scale(0.15));
			if (dropTimer % 3 == 0) Fx.send(level, "koh.drop_dust", position(), dropAt.subtract(position()), 1f, 0);
			return;
		}
		if (dropTimer == warn) {
			KohCrawler.Spot s = crawler.spotNear(level, dropAt, 3);
			if (s != null) crawler.leap(s, 5);
			setAnim(LUNGE);
			BendingSounds.play(this, "koh.drop");
			return;
		}
		if (dropTimer == warn + 5) {
			Vec3 at = position();
			Fx.send(level, "koh.drop_land", at, Vec3.ZERO, (float) c.d("dropRadius"), 0);
			BendingSounds.play(this, "koh.roar");
			Cinematics.shake(level, at, 18, 0.7f, 14);
			for (ServerPlayer p : level.players()) {
				if (p.isSpectator() || p.position().distanceTo(at) > c.d("dropRadius")) continue;
				if (p.hurtServer(level, damageSources().mobAttack(this), c.f("dropDamage"))) {
					Motion.add(p, p.position().subtract(at).normalize().scale(1.2).add(0, 0.5, 0));
					dread(p);
				}
			}
		}
		if (dropTimer > warn + 14) dropTimer = -1;
	}

	private void startAttack(int kind) {
		attackKind = kind;
		attackTimer = 0;
		stopMoving();
		setAnim(kind);
		BendingSounds.play(this, kind == STRIKE ? "koh.strike" : "koh.lunge");
	}

	/** The blow lands on the animation's hit frame: the strike on its 7th tick, the lunge on its 5th. */
	private void attack(ServerLevel level, ServerPlayer target, ConfigTree.Section c) {
		attackTimer++;
		if (attackTimer < 4) faceTowards(target.position(), 20f);
		if (attackKind == LUNGE && attackTimer >= 3 && attackTimer <= 5) {
			Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
			crawler.crawl(level, position().add(fwd.scale(4)), c.d("lungeSpeed"));
		}
		int hit = attackKind == STRIKE ? 7 : 5;
		if (attackTimer == hit) {
			Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
			Vec3 at = position().add(fwd.scale(attackKind == STRIKE ? c.d("strikeReach") * 0.7 : c.d("lungeReach") * 0.6)).add(0, 1, 0);
			float dmg = (float) switch (face()) {
				case FACE_MONSTER -> c.d("monsterDamage");
				case FACE_MONKEY -> c.d("monkeyDamage");
				default -> c.d("ownDamage");
			};
			double reach = attackKind == STRIKE ? c.d("strikeRadius") : c.d("lungeRadius");
			for (ServerPlayer p : level.players()) {
				if (p.isSpectator() || p.position().add(0, 1, 0).distanceTo(at) > reach) continue;
				if (p.hurtServer(level, damageSources().mobAttack(this), dmg)) {
					double kb = face() == FACE_MONSTER ? c.d("monsterKnockback") : 0.6;
					Motion.add(p, p.position().subtract(position()).normalize().scale(kb).add(0, 0.35, 0));
				}
			}
			Fx.send(level, "koh.strike", at, fwd, face() == FACE_MONSTER ? 1.6f : 1f, 0x2A1820);
			BendingSounds.play(level, at, face() == FACE_MONSTER ? "koh.crush" : "koh.bite", 1f);
			if (face() == FACE_MONSTER) Cinematics.shake(level, at, 16, 0.5f, 10);
		}
		if (attackTimer >= (attackKind == STRIKE ? 12 : 8)) attackTimer = -1;
	}

	// the bender face's moves: 0 fire cone, 1 air blast, 2 earth eruption, 3 water drag, 4 lightning marks
	private void startBenderMove(ServerLevel level, List<ServerPlayer> targets, ConfigTree.Section c) {
		moveKind = getRandom().nextInt(5);
		moveTimer = 0;
		marks.clear();
		stopMoving();
		setAnim(STRIKE);
		ServerPlayer first = targets.getFirst();
		aim = first.position().subtract(position()).normalize();
		if (moveKind == 2 || moveKind == 4) {
			for (ServerPlayer p : targets) marks.add(p.position());
		}
		BendingSounds.play(this, switch (moveKind) {
			case 0 -> "npc.boss_breath";
			case 1 -> "koh.air_gather";
			case 2 -> "koh.earth_gather";
			case 3 -> "npc.boss_whirlpool";
			default -> "lightning.charge";
		});
	}

	private void benderMove(ServerLevel level, List<ServerPlayer> targets, ConfigTree.Section c) {
		int t = moveTimer++;
		int windup = c.i("benderWindup");
		Vec3 head = head();
		switch (moveKind) {
			case 0 -> {
				// fire: a cone breathed from his mask, sweeping a little
				if (t < windup) {
					if (t % 3 == 0) Fx.send(level, "npc.boss_glow", head, Vec3.ZERO, 1f, 0xFF7A1E);
				} else if (t < windup + 30) {
					double sweep = Math.sin((t - windup) / 30.0 * Math.PI * 2) * 0.35;
					Vec3 dir = new Vec3(aim.x * Math.cos(sweep) - aim.z * Math.sin(sweep), 0, aim.x * Math.sin(sweep) + aim.z * Math.cos(sweep)).normalize();
					if (t % 2 == 0) Fx.send(level, "npc.boss_breath", head, dir, (float) c.d("breathRange"), 0xFF7A1E);
					if (t % 5 == 0) {
						for (ServerPlayer p : targets) {
							Vec3 to = p.position().add(0, 1, 0).subtract(head);
							if (to.length() < c.d("breathRange") && to.normalize().dot(dir) > 0.8
									&& p.hurtServer(level, damageSources().mobAttack(this), c.f("breathDamage"))) {
								BendingDamage.ignite(p, 3f);
							}
						}
					}
				} else moveTimer = -1;
			}
			case 1 -> {
				// air: the wind gathers round him, then bursts outwards and throws everyone back
				if (t < windup) {
					if (t % 4 == 0) Fx.send(level, "npc.boss_ring", position().add(0, 0.3, 0), Vec3.ZERO, 6f - t * 0.2f, 0xDDEEFF);
				} else {
					Fx.send(level, "npc.boss_ring", position().add(0, 0.3, 0), Vec3.ZERO, (float) c.d("airRadius"), 0xE8F4FF);
					BendingSounds.play(this, "air.gust");
					for (ServerPlayer p : targets) {
						Vec3 out = p.position().subtract(position());
						if (out.length() < c.d("airRadius")) {
							p.hurtServer(level, damageSources().mobAttack(this), c.f("airDamage"));
							Motion.add(p, out.normalize().scale(c.d("airKnockback")).add(0, 0.5, 0));
						}
					}
					moveTimer = -1;
				}
			}
			case 2 -> {
				// earth: the ground glows under everyone, then stone bursts up there
				if (t < windup + 10) {
					if (t % 3 == 0) for (Vec3 m : marks) Fx.send(level, "npc.boss_mark", m, Vec3.ZERO, (float) c.d("earthRadius"), 0x8A6A40);
				} else {
					for (Vec3 m : marks) {
						Fx.send(level, "koh.earth_burst", m, Vec3.ZERO, (float) c.d("earthRadius"), 0x7A6048);
						BendingSounds.play(level, m, "earth.boulder_impact", 1f);
						for (ServerPlayer p : targets) {
							if (p.position().distanceTo(m) < c.d("earthRadius") && p.hurtServer(level, damageSources().mobAttack(this), c.f("earthDamage"))) {
								Motion.add(p, new Vec3(0, 0.8, 0));
							}
						}
					}
					moveTimer = -1;
				}
			}
			case 3 -> {
				// water: a whirl round him drags everyone in and hurts those it brings close
				if (t < windup + 50) {
					double radius = c.d("waterRadius");
					if (t % 2 == 0) Fx.send(level, "npc.boss_whirlpool", position().add(0, 0.2, 0), Vec3.ZERO, (float) radius, 0x3A8AE6);
					if (t >= windup) {
						for (ServerPlayer p : targets) {
							Vec3 in = position().subtract(p.position());
							double dist = in.length();
							if (dist < radius && dist > 1) {
								Vec3 round = new Vec3(-in.z, 0, in.x).normalize();
								Motion.add(p, in.normalize().scale(c.d("waterPull")).add(round.scale(c.d("waterPull") * 0.6)));
								if (dist < 4 && t % 10 == 0) p.hurtServer(level, damageSources().mobAttack(this), c.f("waterDamage"));
							}
						}
					}
				} else moveTimer = -1;
			}
			default -> {
				// lightning: a mark on everyone, then a bolt on every mark
				if (t < windup + 14) {
					if (t % 3 == 0) for (Vec3 m : marks) Fx.send(level, "npc.boss_mark", m, Vec3.ZERO, (float) c.d("boltRadius"), 0xB8D8FF);
				} else {
					for (Vec3 m : marks) {
						Vec3 sky = m.add(0, 14, 0);
						Fx.send(level, "lightning.bolt", sky, m.subtract(sky), 1f, 0xD8ECFF);
						Fx.send(level, "lightning.bolt", head, sky.subtract(head), 1f, 0xD8ECFF);
						BendingSounds.play(level, m, "lightning.impact", 1f);
						for (ServerPlayer p : targets) {
							if (p.position().distanceTo(m) < c.d("boltRadius")) p.hurtServer(level, damageSources().lightningBolt(), c.f("boltDamage"));
						}
					}
					moveTimer = -1;
				}
			}
		}
		if (moveTimer < 0) {
			setAnim(IDLE);
			int gap = (int) (c.i("benderGap") * (getHealth() < getMaxHealth() / 2 ? c.d("secondWindFaster") : 1.0));
			nextMoveAt = level.getGameTime() + gap;
		}
	}

	// ------------------------------------------------------------------ defeat

	@Override
	public void die(DamageSource source) {
		if (level() instanceof ServerLevel level) {
			KohTalk.sayNear(level, this, "defeated");
			BendingSounds.play(this, "koh.defeat");
			Fx.send(level, "koh.defeat", position().add(0, 1, 0), Vec3.ZERO, 1f, 0x0A0608);
			for (ServerPlayer p : level.players()) {
				if (p.distanceToSqr(this) > 80 * 80) continue;
				if (foes.contains(p.getUUID())) Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.KOH_DEFEATED);
				FaceTheft.restore(p);
			}
			if (home != null && level.getBlockEntity(home) instanceof KohLairBlockEntity lair) lair.defeated(level.getGameTime());
			if (bar != null) bar.removeAllPlayers();
			encounter.release(level);
		}
		super.die(source);
	}

	// ------------------------------------------------------------------ talking

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p && !fighting && level() instanceof ServerLevel level) {
			if (encounter.talkingTo(p)) KohTalk.open(level, p, this);
			else KohTalk.sayTo(p, this, "not_now");
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	@Override
	public void remove(RemovalReason reason) {
		if (bar != null) bar.removeAllPlayers();
		super.remove(reason);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (home != null) {
			output.putInt("HomeX", home.getX());
			output.putInt("HomeY", home.getY());
			output.putInt("HomeZ", home.getZ());
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		if (input.getIntOr("HomeY", Integer.MIN_VALUE) != Integer.MIN_VALUE) {
			home = new BlockPos(input.getIntOr("HomeX", 0), input.getIntOr("HomeY", 0), input.getIntOr("HomeZ", 0));
		}
		// a fight is never saved: he comes back calm
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(cfg().sub("fight").d("health"));
	}

	/** Slowness and darkness for those who come too close while he is angry (he is a spirit of fear). */
	static void dread(ServerPlayer p) {
		p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, true));
	}
}
