package com.avatarbending.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.util.Motion;
import com.avatarbending.world.BlockJobs;

/**
 * Sky Maelstrom's tornado (decision 109): a funnel {@code height} blocks tall, {@code baseRadius} wide at the ground
 * and {@code topRadius} at the top. It grows from the ground up while the avatar rises inside it ({@code riseTicks}),
 * then wanders slowly the way they faced for {@code durationTicks}. Creatures within {@code pullRadius} are dragged
 * in; inside the funnel they are spun round, hurt every tick ({@code damagePerTick}) and carried slowly up, and at the
 * top flung far out ({@code launchSpeed}) to fall to their death. Loose blocks near its foot (up to
 * {@code blockMaxHardness}) are torn out and circle in the wind ({@code blocksPerTick}, at most {@code maxDebris});
 * when it dies down they fall back as blocks. Its own avatar is never touched. Synced: the current height (size).
 */
public class MaelstromEntity extends BendingEffectEntity {
	private final List<FallingBlockEntity> debris = new ArrayList<>();
	/** Creatures flung out: they are not caught again for a moment. */
	private final Map<UUID, Integer> flung = new HashMap<>();
	private Vec3 drift = Vec3.ZERO;
	private int riseTicks = 100;
	private float spin;

	public MaelstromEntity(EntityType<? extends MaelstromEntity> type, Level level) {
		super(type, level);
	}

	/** Server: how long it takes to form, how long it lasts, and where it drifts. */
	public void setup(Vec3 direction, int rise, int duration) {
		drift = new Vec3(direction.x, 0, direction.z).normalize();
		riseTicks = Math.max(1, rise);
		maxLife = rise + duration;
		setSize(0f);
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("abilities.air.sky_maelstrom");
	}

	/** Radius of the funnel at height {@code h} above its foot. */
	public static double radiusAt(double h, double height, double base, double top) {
		double f = height <= 0 ? 0 : Math.max(0, Math.min(1, h / height));
		return base + (top - base) * f * f;
	}

	@Override
	protected void serverTick(ServerLevel level) {
		ConfigTree.Section c = cfg();
		double fullHeight = c.d("height");
		boolean forming = life < riseTicks;
		float fade = Math.min(1f, (maxLife - life) / 40f);
		setSize((float) (fullHeight * Math.min(1.0, life / (double) riseTicks) * fade));
		double height = size();
		spin += 0.35f;
		if (!forming) {
			// a slow wander, its foot staying on the ground
			Vec3 next = position().add(drift.scale(c.d("speed")))
					.add(Math.sin(life * 0.05) * 0.06, 0, Math.cos(life * 0.043) * 0.06);
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(next.x), (int) Math.floor(next.z));
			setPos(next.x, position().y + Math.max(-0.5, Math.min(0.5, ground - position().y)), next.z);
		}
		double base = c.d("baseRadius"), top = c.d("topRadius");
		if (!harmless) {
			catchCreatures(level, c, height, base, top);
			if (BlockJobs.griefing(level)) tearBlocks(level, c);
		}
		swirlDebris(height, base, top);
		if (life % 5 == 0) Fx.send(level, "air.maelstrom_dust", position(), Vec3.ZERO, (float) base, 0);
	}

	private void catchCreatures(ServerLevel level, ConfigTree.Section c, double height, double base, double top) {
		double pull = c.d("pullRadius");
		AABB box = new AABB(position(), position()).inflate(pull, 0, pull).expandTowards(0, Math.max(4, height), 0).move(0, -3, 0);
		flung.values().removeIf(t -> life - t > 60);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, this::canAffect)) {
			if (flung.containsKey(e.getUUID())) continue;
			Vec3 rel = e.position().subtract(position());
			double h = rel.y;
			Vec3 flat = new Vec3(rel.x, 0, rel.z);
			double d = flat.length();
			if (d > pull || h > height + 2) continue;
			Vec3 in = d < 1e-3 ? Vec3.ZERO : flat.scale(-1 / d);
			Vec3 around = new Vec3(-in.z, 0, in.x);
			double funnel = radiusAt(h, height, base, top);
			if (d > funnel + 1.5) {
				// dragged in, harder the closer
				double k = c.d("pullStrength") * (1.2 - d / pull);
				Motion.add(e, in.scale(k).add(around.scale(k * 0.6)));
				continue;
			}
			// inside: whirled around, carried up, hurt every tick
			Vec3 v = around.scale(c.d("spinSpeed")).add(in.scale((d - funnel * 0.6) * 0.15)).add(0, c.d("liftSpeed"), 0);
			Motion.set(e, v);
			e.resetFallDistance();
			e.setInvulnerableTime(0);
			if (owner != null) BendingDamage.pierce(owner, e, ability, BendingDamage.Kind.AIR, c.f("damagePerTick"));
			if (h >= height * c.d("launchAt")) {
				// flung far out of the top
				Vec3 out = d < 1e-3 ? drift : flat.normalize();
				Motion.set(e, out.scale(c.d("launchSpeed")).add(0, c.d("launchUp"), 0));
				flung.put(e.getUUID(), life);
			}
		}
	}

	private void tearBlocks(ServerLevel level, ConfigTree.Section c) {
		debris.removeIf(FallingBlockEntity::isRemoved);
		if (debris.size() >= c.i("maxDebris")) return;
		double r = c.d("blockRadius");
		float hardness = (float) c.d("blockMaxHardness");
		for (int k = 0; k < c.i("blocksPerTick"); k++) {
			double a = random.nextDouble() * Math.PI * 2;
			double d = Math.sqrt(random.nextDouble()) * r;
			int x = (int) Math.floor(getX() + Math.cos(a) * d), z = (int) Math.floor(getZ() + Math.sin(a) * d);
			BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
			BlockState state = level.getBlockState(top);
			if (!BlockJobs.breakable(level, top, state, hardness)) continue;
			FallingBlockEntity block = FallingBlockEntity.fall(level, top, state);
			block.setNoGravity(true);
			block.dropItem = false;
			debris.add(block);
		}
	}

	/** The torn-out blocks circle in the funnel; when it dies down they are let go and fall as blocks again. */
	private void swirlDebris(double height, double base, double top) {
		boolean ending = life >= maxLife - 2;
		for (FallingBlockEntity b : debris) {
			if (b.isRemoved()) continue;
			if (ending) {
				b.setNoGravity(false);
				continue;
			}
			b.time = 1; // never times out while it flies
			Vec3 rel = b.position().subtract(position());
			double h = Math.max(1, Math.min(height * 0.85, rel.y + 0.3));
			double r = radiusAt(h, height, base, top) * 0.8;
			double a = Math.atan2(rel.z, rel.x) + 0.3;
			Vec3 want = position().add(Math.cos(a) * r, h, Math.sin(a) * r);
			b.setDeltaMovement(want.subtract(b.position()).scale(0.35));
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		for (FallingBlockEntity b : debris) {
			if (!b.isRemoved()) b.setNoGravity(false);
		}
		super.remove(reason);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 512 * 512;
	}

	public float spin() {
		return spin;
	}
}
