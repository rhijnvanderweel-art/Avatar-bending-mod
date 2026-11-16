package com.avatarbending.spirit.library;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Wan Shi Tong, "he who knows ten thousand things" (decision 128): the guardian of the library, a great owl two and a
 * half times a man's height (his Blender model: {@code wan_shi_tong_idle}, {@code _talk} and {@code _fly}).
 *
 * <p>He keeps to the central hall of his library and turns his head after visitors. Whoever takes his treasure hears
 * from him ({@code taken_*} lines, a turn of the head and the talking animation); while it is out of its chests his
 * seal closes the library ({@link LibraryBlockEntity}). When someone climbs to the dome room he flies up after them
 * (wings beating, rising out of sight and coming down in the dome) and waits there; talked to, he carries them back to
 * the world above, if they carry nothing of his ({@link Library#talk}). He cannot be hurt and is never pushed.
 */
public class WanShiTong extends PathfinderMob {
	public static final int IDLE = 0, TALK = 1, FLY = 2;
	private static final EntityDataAccessor<Integer> ANIM = SynchedEntityData.defineId(WanShiTong.class, EntityDataSerializers.INT);
	/** When the current animation began, in game time (the same on every client). */
	private static final EntityDataAccessor<Integer> ANIM_AT = SynchedEntityData.defineId(WanShiTong.class, EntityDataSerializers.INT);

	private BlockPos anchor;
	private Vec3 hall, room;
	private float hallYaw;
	private boolean inRoom;
	/** A flight between the hall and the dome room: ticks flown (-1 when not flying) and where to. */
	private int flight = -1;
	private boolean flyingUp;
	private int roomEmpty, talkEnds;
	private final Map<UUID, Long> lastLine = new HashMap<>();

	public WanShiTong(EntityType<? extends WanShiTong> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 500.0).add(Attributes.MOVEMENT_SPEED, 0.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("library");
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ANIM, IDLE);
		builder.define(ANIM_AT, 0);
	}

	public int anim() {
		return this.entityData.get(ANIM);
	}

	public int animAt() {
		return this.entityData.get(ANIM_AT);
	}

	private void setAnim(int anim) {
		this.entityData.set(ANIM_AT, (int) level().getGameTime());
		this.entityData.set(ANIM, anim);
	}

	/** Takes up his post at this library: the hall, facing the doorway, and the dome room's middle. */
	public void setHome(LibraryBlockEntity library) {
		this.anchor = library.getBlockPos();
		this.hall = Vec3.atBottomCenterOf(anchor);
		this.hallYaw = library.doorFacing().toYRot();
		this.room = library.room() == null ? null : Vec3.atBottomCenterOf(library.room());
	}

	public BlockPos anchor() {
		return anchor;
	}

	public boolean inRoom() {
		return inRoom && flight < 0;
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) return;
		if (flight >= 0) {
			fly(level);
			return;
		}
		setDeltaMovement(Vec3.ZERO);
		if (anim() == TALK && tickCount >= talkEnds) setAnim(IDLE);
		// he turns his head (and slowly his body) towards the nearest visitor
		Player near = level.getNearestPlayer(this, cfg().d("watchRange"));
		float want = near != null ? yawTo(near.position()) : (inRoom ? getYRot() : hallYaw);
		setYHeadRot(rotateTowards(getYHeadRot(), want, 6f));
		setYBodyRot(rotateTowards(this.yBodyRot, want, 1.5f));
		setYRot(this.yBodyRot);
	}

	private float yawTo(Vec3 at) {
		Vec3 d = at.subtract(position());
		return (float) (Math.atan2(d.z, d.x) * 180 / Math.PI) - 90f;
	}

	private static float rotateTowards(float from, float to, float max) {
		float d = net.minecraft.util.Mth.wrapDegrees(to - from);
		return from + net.minecraft.util.Mth.clamp(d, -max, max);
	}

	// ------------------------------------------------------------------ following visitors to the dome

	/** Called by the library: flies up when someone is in the dome room, back down when it has been empty a while. */
	void watch(LibraryBlockEntity library, List<ServerPlayer> inside) {
		if (hall == null || anchor == null || !anchor.equals(library.getBlockPos())) setHome(library);
		if (flight >= 0 || room == null) return;
		boolean someone = false;
		for (ServerPlayer p : inside) someone |= library.inDome(p);
		if (someone) {
			roomEmpty = 0;
			if (!inRoom) startFlight(true);
		} else if (inRoom && (roomEmpty += 10) > cfg().i("domeReturnTicks")) {
			startFlight(false);
		}
	}

	private void startFlight(boolean up) {
		flight = 0;
		flyingUp = up;
		setNoGravity(true);
		noPhysics = true;
		setAnim(FLY);
		if (level() instanceof ServerLevel level) {
			BendingSounds.play(this, "owl.wings");
			Fx.send(level, "owl.feathers", position().add(0, 2.5, 0), Vec3.ZERO, 1f, 0x3A2A1E);
		}
	}

	/** Forty ticks: rise out of sight where he is, then come down where he is going. */
	private void fly(ServerLevel level) {
		int half = cfg().i("flightTicks") / 2;
		Vec3 to = flyingUp ? room : hall;
		if (flight == 0) BendingSounds.play(this, "owl.hoot");
		if (flight < half) {
			setPos(getX(), getY() + 0.18, getZ());
		} else if (flight == half) {
			Fx.send(level, "owl.feathers", position().add(0, 2.5, 0), Vec3.ZERO, 1f, 0x3A2A1E);
			setPos(to.x, to.y + half * 0.18, to.z);
			BendingSounds.play(this, "owl.wings");
		} else {
			setPos(getX(), Math.max(to.y, getY() - 0.18), getZ());
		}
		if (++flight >= half * 2) {
			setPos(to.x, to.y, to.z);
			flight = -1;
			inRoom = flyingUp;
			setNoGravity(false);
			noPhysics = false;
			setAnim(IDLE);
			Fx.send(level, "owl.feathers", position().add(0, 1.0, 0), Vec3.ZERO, 0.6f, 0x3A2A1E);
		}
	}

	// ------------------------------------------------------------------ talking

	/** Someone just took his treasure: a line for them (never too often), his head turned to them. */
	void taunt(ServerPlayer p) {
		long now = level().getGameTime();
		Long last = lastLine.get(p.getUUID());
		if (last != null && now - last < cfg().i("tauntCooldownTicks")) return;
		lastLine.put(p.getUUID(), now);
		int n = 1 + getRandom().nextInt(cfg().i("tauntLines"));
		Library.say(p, this, "taken_" + n);
		talk();
	}

	/** A line to everyone in the library. */
	void sayTo(List<ServerPlayer> players, String key) {
		for (ServerPlayer p : players) Library.say(p, this, key);
		talk();
	}

	/** The talking animation (beak, head turn), repeated while he speaks. */
	public void talk() {
		if (flight >= 0) return;
		setAnim(TALK);
		talkEnds = tickCount + cfg().i("talkTicks");
		BendingSounds.play(this, "owl.voice");
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p && flight < 0) {
			Vec3 d = p.position().subtract(position());
			setYHeadRot((float) (Math.atan2(d.z, d.x) * 180 / Math.PI) - 90f);
			Library.talk(p, this);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		// /kill and the like still work (the library calls him up again when he is gone)
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
		if (source.getEntity() instanceof ServerPlayer p) {
			long now = level.getGameTime();
			Long last = lastLine.get(p.getUUID());
			if (last == null || now - last > 100) {
				lastLine.put(p.getUUID(), now);
				Library.say(p, this, "hurt");
				talk();
			}
		}
		return false;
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

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (anchor != null) {
			output.putInt("AnchorX", anchor.getX());
			output.putInt("AnchorY", anchor.getY());
			output.putInt("AnchorZ", anchor.getZ());
		}
		output.putBoolean("InRoom", inRoom && flight < 0 ? true : (flight >= 0 && flyingUp));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		if (input.getIntOr("AnchorY", Integer.MIN_VALUE) != Integer.MIN_VALUE) {
			anchor = new BlockPos(input.getIntOr("AnchorX", 0), input.getIntOr("AnchorY", 0), input.getIntOr("AnchorZ", 0));
		}
		inRoom = input.getBooleanOr("InRoom", false);
	}
}
