package com.avatarbending.ability.avatar;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.TitanWallEntity;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.util.Motion;
import com.avatarbending.world.BlockJobs;

/**
 * Titan Wall (Avatar State, earth 1-3; decision 109). In front of the avatar an enormous wall of rock tears out of
 * the ground ({@code width} wide, {@code height} tall, over {@code riseTicks}); while it rises the avatar cannot be
 * hurt. It stands a moment ({@code holdTicks}), then topples forward ({@code fallTicks}) and slams down flat on the
 * whole area in front: everything under it is crushed ({@code damage}), soft blocks are flattened, and the impact
 * shakes everyone around with impact frames. Whoever is in the impact area (the wall's footprint once it lies down) at
 * any moment before it lands is trapped in it: they cannot leave until the wall has come down, not even over the edge.
 * The avatar watches it all as a cutscene shot in Blender (decision 113) and stays where they are until it lands.
 */
final class TitanWall extends AvatarMove {
	/** Benders raising a wall: they cannot be hurt. */
	private static final Set<UUID> RAISING = new HashSet<>();
	private final Set<UUID> trapped = new HashSet<>();
	private TitanWallEntity wall;
	private Vec3 base;
	private Vec3 dir;
	private Vec3 right;
	private boolean landed;
	private int landedAt;

	TitanWall(Bender bender) {
		super(bender, Abilities.TITAN_WALL);
	}

	static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !RAISING.contains(entity.getUUID()));
	}

	@Override
	protected void begin() {
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		dir = lookFlat();
		right = new Vec3(-dir.z, 0, dir.x);
		Vec3 at = entity().position().add(dir.scale(c.d("distance")));
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x), (int) Math.floor(at.z));
		base = new Vec3(at.x, ground, at.z);
		wall = ModEntities.TITAN_WALL.create(level, EntitySpawnReason.TRIGGERED);
		if (wall == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		wall.init(bender, def, harmless());
		wall.setPos(base.x, base.y, base.z);
		int life = c.i("riseTicks") + c.i("holdTicks") + c.i("fallTicks") + c.i("crumbleTicks") + 5;
		wall.setup((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), c.f("width"), c.f("height"), life);
		level.addFreshEntity(wall);
		holdStill(true);
		if (!harmless()) RAISING.add(entity().getUUID());
		// the whole rise, stand and fall as a cutscene (decision 113); the avatar stays put until the wall is down
		cutscene("titan_wall", c.i("riseTicks") + c.i("holdTicks") + c.i("fallTicks") + c.i("cutsceneSettleTicks"));
		playAnim("avatar/titan_wall_raise");
		cue("earth.titan_wall_rise");
		Cinematics.shake(level, base, c.d("shakeRadius"), 0.5f, c.i("riseTicks"));
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (wall == null || wall.isRemoved()) {
			finish(landed ? EndReason.FINISHED : EndReason.INTERRUPTED);
			return;
		}
		int rise = c.i("riseTicks"), hold = c.i("holdTicks"), fall = c.i("fallTicks");
		if (age <= rise) {
			double f = age / (double) rise;
			wall.setSize((float) (c.d("height") * (1 - (1 - f) * (1 - f))));
			if (age % 4 == 0) farFx(level(), "earth.titan_wall_rise", base, dir, c.f("width"), 0, c.d("shakeRadius"));
		} else if (age == rise + 1) {
			RAISING.remove(entity().getUUID());
			playAnim("avatar/titan_wall_push");
		} else if (age > rise + hold && !landed) {
			double f = Math.min(1.0, (age - rise - hold) / (double) fall);
			wall.setTilt((float) (90 * f * f)); // it tips slowly, then crashes down
			if (f >= 1.0) land(c);
		}
		if (!landed) trap(c);
		if (landed) {
			int crumble = c.i("crumbleTicks");
			wall.setCrumble(Math.min(1f, (age - landedAt) / (float) crumble));
			if (age - landedAt >= crumble) {
				wall.discard();
				finish(EndReason.FINISHED);
			}
		}
	}

	/** Position of {@code p} in the wall's own frame: x = across (0 = middle), y = up, z = forward from its foot. */
	private Vec3 local(Vec3 p) {
		Vec3 rel = p.subtract(base);
		return new Vec3(rel.dot(right), rel.y, rel.dot(dir));
	}

	private boolean inArea(Vec3 l, ConfigTree.Section c) {
		return Math.abs(l.x) <= c.d("width") * 0.5 && l.z >= -1 && l.z <= c.d("height") && l.y > -6 && l.y < c.d("areaHeight");
	}

	/** Whoever is in the impact area stays there until the wall lands. */
	private void trap(ConfigTree.Section c) {
		if (harmless()) return;
		ServerLevel level = level();
		double w = c.d("width") * 0.5, h = c.d("height");
		Vec3 far = base.add(dir.scale(h));
		AABB box = new AABB(base, far).inflate(w + 4, 0, w + 4).expandTowards(0, c.d("areaHeight"), 0).move(0, -6, 0);
		double edge = c.d("trapMargin");
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != entity() && e.isAlive() && !e.isSpectator())) {
			Vec3 l = local(e.position());
			if (inArea(l, c)) {
				trapped.add(e.getUUID());
			}
			if (!trapped.contains(e.getUUID())) continue;
			// held inside the area: across within the width, forward between the foot and the far end
			double x = Math.max(-w + edge, Math.min(w - edge, l.x));
			double z = Math.max(edge, Math.min(h - edge, l.z));
			if (x == l.x && z == l.z) continue;
			Vec3 back = base.add(right.scale(x)).add(dir.scale(z));
			if (e instanceof ServerPlayer p) p.teleportTo(back.x, e.getY(), back.z);
			else e.setPos(back.x, e.getY(), back.z);
			Motion.set(e, Vec3.ZERO);
		}
	}

	private void land(ConfigTree.Section c) {
		landed = true;
		landedAt = age;
		holdStill(false);
		ServerLevel level = level();
		boolean hit = false;
		Vec3 center = base.add(dir.scale(c.d("height") * 0.5));
		if (!harmless()) {
			double w = c.d("width") * 0.5, h = c.d("height");
			AABB box = new AABB(base, base.add(dir.scale(h))).inflate(w + 2, 0, w + 2).expandTowards(0, c.d("areaHeight"), 0).move(0, -6, 0);
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != entity() && e.isAlive() && !e.isSpectator())) {
				if (!inArea(local(e.position()), c)) continue;
				if (BendingDamage.pierce(bender, e, def, BendingDamage.Kind.EARTH, c.f("damage")) > 0) hit = true;
				Motion.set(e, new Vec3(0, -1.5, 0));
			}
			flatten(level, c);
		}
		trapped.clear();
		farFx(level, "earth.titan_wall_impact", base, dir, c.f("width"), 0, c.d("shakeRadius"));
		cue("earth.titan_wall_impact");
		Cinematics.shake(level, center, c.d("shakeRadius"), 1.8f, 50);
		Cinematics.impactFrame(level, center, c.d("shakeRadius") * 0.6, 5);
		fired(hit);
		startCooldown();
	}

	/** Plants, leaves and logs under the wall are crushed (soft things only: the ground itself stays). */
	private void flatten(ServerLevel level, ConfigTree.Section c) {
		if (!BlockJobs.griefing(level)) return;
		double w = c.d("width") * 0.5, h = c.d("height");
		int above = c.i("flattenHeight");
		for (double z = 0; z <= h; z += 1) {
			for (double x = -w; x <= w; x += 1) {
				Vec3 p = base.add(right.scale(x)).add(dir.scale(z));
				int bx = (int) Math.floor(p.x), bz = (int) Math.floor(p.z);
				int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
				int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
				for (int y = ground - 1; y < Math.min(Math.max(top, ground + 1), ground + above); y++) {
					BlockPos pos = new BlockPos(bx, y, bz);
					BlockState st = level.getBlockState(pos);
					if (st.is(BlockTags.LEAVES) || st.is(BlockTags.LOGS) || st.canBeReplaced()) {
						BlockJobs.blast(level, pos, 3f);
					}
				}
			}
		}
	}

	@Override
	protected void end(EndReason reason) {
		RAISING.remove(entity().getUUID());
		if (wall != null && !wall.isRemoved() && reason != EndReason.FINISHED) wall.discard();
	}
}
