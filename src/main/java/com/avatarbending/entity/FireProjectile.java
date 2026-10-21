package com.avatarbending.entity;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.fire.FireCombat;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Passives;
import com.avatarbending.bender.Progression;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.TempLights;

/**
 * Flying fire: Fireball (stops at the first hit), Crescent Kick (a horizontal crescent that cuts a slot through soft
 * blocks), Rising Slash (a tall, slightly crooked wall of fire that runs along the ground and carves a thin, wavy cut
 * into it, like a knife) and the Fire Slam fireball (explodes where it lands). Moves in a straight line at constant
 * speed on both sides (the Rising Slash follows the ground height); hits and block changes are decided on the server.
 * Every fire projectile lights its surroundings with temporary light blocks.
 */
public class FireProjectile extends BendingEffectEntity {
	public static final int FIREBALL = 0;
	public static final int CRESCENT = 1;
	public static final int RISING = 2;
	public static final int SLAM = 3;
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(FireProjectile.class, EntityDataSerializers.INT);
	/** Crescent: roll around the flight axis; Rising Slash: sideways lean of the wall (degrees). */
	private static final EntityDataAccessor<Float> LEAN = SynchedEntityData.defineId(FireProjectile.class, EntityDataSerializers.FLOAT);

	private float damage;
	private float igniteSeconds;
	private float knockback;
	private float knockbackUp;
	private double range;
	private double travelled;
	private final Set<UUID> hit = new HashSet<>();
	private int maxCuts;
	private int cutDepth;
	private float hardness;
	private int cutsDone;
	private double wobble;
	private Consumer<Vec3> impact;

	public FireProjectile(EntityType<? extends FireProjectile> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(KIND, FIREBALL);
		builder.define(LEAN, 0f);
	}

	public int kind() {
		return this.entityData.get(KIND);
	}

	public float lean() {
		return this.entityData.get(LEAN);
	}

	/**
	 * Creates and adds a fire projectile. {@code size}: fireball diameter, crescent width, or the Rising Slash height,
	 * in blocks.
	 */
	public static FireProjectile spawn(Bender owner, AbilityDef def, boolean harmless, int kind, Vec3 pos, Vec3 dir,
			double speed, float size, float damage, float igniteSeconds, float knockback, float knockbackUp, double range, float lean) {
		ServerLevel level = owner.level();
		FireProjectile p = new FireProjectile(ModEntities.FIRE_PROJECTILE, level);
		p.init(owner, def, harmless);
		p.entityData.set(KIND, kind);
		p.entityData.set(LEAN, lean);
		p.setSize(size);
		p.setColor(FireCombat.color(owner));
		p.damage = damage;
		p.igniteSeconds = igniteSeconds;
		p.knockback = knockback;
		p.knockbackUp = knockbackUp;
		p.range = range;
		p.wobble = level.getRandom().nextDouble() * Math.PI * 2;
		p.maxLife = (int) Math.ceil(range / Math.max(0.1, speed)) + 5;
		p.setPos(pos.x, pos.y, pos.z);
		Vec3 v = dir.normalize().scale(speed);
		p.setDeltaMovement(v);
		p.setYRot((float) (Math.atan2(-v.x, v.z) * 180 / Math.PI));
		p.setXRot((float) (-Math.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)) * 180 / Math.PI));
		level.addFreshEntity(p);
		return p;
	}

	/** Lets the slash cut blocks: at most {@code maxCuts}, up to {@code depth} into the ground, no harder than {@code hardness}. */
	public FireProjectile cutting(int maxCuts, int depth, float hardness) {
		this.maxCuts = maxCuts;
		this.cutDepth = depth;
		this.hardness = hardness;
		return this;
	}

	/** Fire Slam: what happens where the fireball lands (server side). */
	public FireProjectile onImpact(Consumer<Vec3> impact) {
		this.impact = impact;
		return this;
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved() || level() instanceof ServerLevel) return;
		Vec3 p = position().add(getDeltaMovement());
		setPos(p.x, p.y, p.z); // client: same motion as the server, corrected by its updates
	}

	@Override
	protected void serverTick(ServerLevel level) {
		Vec3 v = getDeltaMovement();
		Vec3 from = position();
		Vec3 to = from.add(v);
		if (life % Math.max(1, BendingConfig.get().i("world.lightsPerSourceTicks")) == 0) {
			TempLights.light(level, kind() == RISING ? from.add(0, 1.5, 0) : from, FireCombat.lightLevel());
		}
		switch (kind()) {
			case CRESCENT -> crescentTick(level, from, to, v);
			case RISING -> risingTick(level, from, to, v);
			default -> ballTick(level, from, to, v);
		}
		if (isRemoved()) return;
		travelled += v.length();
		if (travelled >= range) {
			// out of range it fades; Fire Slam's ball explodes only where it hits a block or a creature
			Fx.send(level, "fire.fade", position(), v.normalize(), size(), color());
			discard();
		}
	}

	// ------------------------------------------------------------------ fireball and slam ball

	private void ballTick(ServerLevel level, Vec3 from, Vec3 to, Vec3 v) {
		double reach = size() * 0.5 + 0.3;
		// only the open part of this tick's step reaches anyone: nobody is hit on the far side of a wall
		BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
		for (LivingEntity target : candidates(level, from, end, reach)) {
			AABB box = target.getBoundingBox().inflate(reach);
			if (!box.contains(from) && box.clip(from, end).isEmpty()) continue;
			if (kind() == SLAM) {
				explode(target.position().add(0, target.getBbHeight() * 0.5, 0));
				return;
			}
			hitEntity(level, target, v);
			discard();
			return;
		}
		if (block.getType() != HitResult.Type.MISS) {
			if (kind() == SLAM) {
				explode(block.getLocation());
				return;
			}
			if (!harmless) FireCombat.touchBlock(level, block.getBlockPos(), false);
			Fx.send(level, "fire.burst", block.getLocation(), v.normalize().scale(-1), size(), color());
			BendingSounds.play(level, block.getLocation(), "fire.impact", 0.7f);
			discard();
			return;
		}
		setPos(to.x, to.y, to.z);
	}

	private void explode(Vec3 at) {
		if (impact != null) impact.accept(at);
		discard();
	}

	// ------------------------------------------------------------------ crescent (horizontal blade)

	private void crescentTick(ServerLevel level, Vec3 from, Vec3 to, Vec3 v) {
		Vec3 dir = v.normalize();
		Vec3 side = side(dir);
		double half = size() * 0.5;
		// a wall the blade cannot cut stops it this tick: nobody behind it is reached
		BlockHitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		boolean stopped = wall.getType() != HitResult.Type.MISS
				&& !cuttable(level, wall.getBlockPos(), level.getBlockState(wall.getBlockPos()));
		Vec3 end = stopped ? wall.getLocation() : to;
		AABB swept = new AABB(from, end).inflate(half + 0.5, 0.6, half + 0.5);
		for (LivingEntity target : candidates(level, from, end, half + 1)) {
			if (!target.getBoundingBox().intersects(swept)) continue;
			Vec3 c = target.position().add(0, target.getBbHeight() * 0.5, 0);
			double lateral = Math.abs(c.subtract(end).dot(side));
			if (lateral > half + target.getBbWidth() * 0.5) continue;
			if (end.y < target.getY() - 0.6 || end.y > target.getY() + target.getBbHeight() + 0.6) continue;
			if (!clearLine(level, from, c)) continue; // the blade's wide edge does not reach round corners
			hitEntity(level, target, v);
		}
		if (stopped) {
			Fx.send(level, "fire.burst", end, dir.scale(-1), size() * 0.6f, color());
			BendingSounds.play(level, end, "fire.impact", 0.6f);
			discard();
			return;
		}
		// the blade: a crescent bulging forward, cutting a one-block slot through what it passes
		BlockPos core = BlockPos.containing(to);
		BlockState coreState = level.getBlockState(core);
		if (!coreState.isAir() && !coreState.liquid() && !coreState.canBeReplaced() && !cuttable(level, core, coreState)) {
			Fx.send(level, "fire.burst", to, dir.scale(-1), size() * 0.6f, color());
			BendingSounds.play(level, to, "fire.impact", 0.6f);
			discard();
			return;
		}
		for (double t = -half; t <= half; t += 0.5) {
			double bulge = (1 - (t / half) * (t / half)) * 0.45;
			cutAt(level, BlockPos.containing(to.add(side.scale(t)).add(dir.scale(bulge))), true);
		}
		setPos(to.x, to.y, to.z);
	}

	// ------------------------------------------------------------------ rising slash (vertical wall along the ground)

	private void risingTick(ServerLevel level, Vec3 from, Vec3 to, Vec3 v) {
		Vec3 dir = new Vec3(v.x, 0, v.z).normalize();
		Vec3 side = side(dir);
		double height = size();
		double ground = groundY(level, to);
		if (Double.isNaN(ground)) {
			Fx.send(level, "fire.fade", from.add(0, height * 0.5, 0), dir, 1.5f, color());
			discard();
			return;
		}
		Vec3 base = new Vec3(to.x, ground, to.z);
		AABB wall = new AABB(from.x, ground, from.z, to.x, ground + height, to.z).inflate(0.7, 0, 0.7);
		for (LivingEntity target : candidates(level, from, base.add(0, height, 0), 1.5)) {
			if (target.getBoundingBox().intersects(wall)) hitEntity(level, target, v);
		}
		// a thin, wavy, slightly leaning cut: into the ground and through whatever stands in the wall's way
		double lean = Math.tan(Math.toRadians(lean()));
		double sway = Math.sin(travelled * 0.55 + wobble) * 0.45;
		for (int h = -cutDepth; h < (int) Math.ceil(height); h++) {
			Vec3 p = base.add(side.scale(sway + lean * Math.max(0, h))).add(0, h + 0.5, 0);
			cutAt(level, BlockPos.containing(p), h >= 0);
		}
		setPos(base.x, base.y, base.z);
	}

	/** Top of the ground under (or just above) a point, or NaN over a drop deeper than 4 blocks. */
	private static double groundY(ServerLevel level, Vec3 at) {
		BlockPos start = BlockPos.containing(at.x, at.y + 1.5, at.z);
		for (int dy = 0; dy <= 6; dy++) {
			BlockPos p = start.below(dy);
			if (level.getBlockState(p).isSolid() && !level.getBlockState(p.above()).isSolid()) return p.getY() + 1.0;
		}
		return Double.NaN;
	}

	// ------------------------------------------------------------------ shared

	/** True if the blade cuts through this block (it stops at anything else): griefing on, budget left, breakable. */
	private boolean cuttable(ServerLevel level, BlockPos pos, BlockState state) {
		return !harmless && cutsDone < maxCuts && BlockJobs.griefing(level) && BlockJobs.breakable(level, pos, state, hardness);
	}

	/** Cuts one block if this projectile cuts and the budget allows; lights flammable blocks and melts snow and ice. */
	private void cutAt(ServerLevel level, BlockPos pos, boolean igniteWood) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || harmless) return; // the animtest loop leaves the world as it is
		if (BlockJobs.meltable(state)) {
			BlockJobs.melt(level, pos);
			return;
		}
		if (igniteWood && state.ignitedByLava()) BlockJobs.igniteAround(level, pos);
		if (!cuttable(level, pos, state)) return;
		cutsDone++;
		BlockJobs.cut(level, pos, hardness);
		if (cutsDone % 3 == 1) Fx.send(level, "fire.cut", Vec3.atCenterOf(pos), getDeltaMovement().normalize(), 1f, color());
	}

	private List<LivingEntity> candidates(ServerLevel level, Vec3 from, Vec3 to, double reach) {
		List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(reach + 1.0),
				e -> canAffect(e) && !hit.contains(e.getUUID()));
		list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
		return list;
	}

	private static Vec3 side(Vec3 dir) {
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		return side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
	}

	private void hitEntity(ServerLevel level, LivingEntity target, Vec3 v) {
		hit.add(target.getUUID());
		Vec3 at = target.position().add(0, target.getBbHeight() * 0.5, 0);
		Fx.send(level, "fire.burst", at, v.normalize(), Math.min(2f, size()), color());
		BendingSounds.play(level, at, "fire.impact", 1f);
		float dealt = FireCombat.burn(owner, target, ability, damage, igniteSeconds, v, knockback, knockbackUp, harmless);
		if (dealt <= 0 || owner.player() == null) return;
		if (hit.size() == 1) Progression.awardHit(owner.player(), ability);
		if (kind() == FIREBALL && !Passives.hasEmberSkin(target)) Achievements.fire(owner.player(), Achievements.FIREBALL_IGNITE);
	}
}
