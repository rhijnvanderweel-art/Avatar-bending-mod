package com.avatarbending.entity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;

/**
 * Air 6: a tornado that drifts slowly forward along the ground. It pulls entities in and spins them up; inside it
 * hurts every second. The pull weakens the longer an entity has been caught and stops after
 * {@code immuneAfterTicks}. The bender who made it and other airbenders are never pulled; the bender walking into it
 * on purpose is launched high and lands without fall damage.
 */
public class TwisterEntity extends BendingEffectEntity {
	private ConfigTree.Section cfg;
	private final Map<UUID, Integer> caughtTicks = new HashMap<>();
	private int launchCooldown;
	private boolean ownerWasOutside = true;

	public TwisterEntity(EntityType<? extends TwisterEntity> type, Level level) {
		super(type, level);
	}

	public static TwisterEntity spawn(Bender owner, AbilityDef def, boolean harmless, Vec3 pos, Vec3 drift, ConfigTree.Section cfg) {
		ServerLevel level = owner.level();
		TwisterEntity t = new TwisterEntity(ModEntities.TWISTER, level);
		t.init(owner, def, harmless);
		t.cfg = cfg;
		t.maxLife = cfg.i("durationTicks");
		t.setSize((float) cfg.d("height"));
		t.setPos(pos.x, groundY(level, pos), pos.z);
		t.setDeltaMovement(drift.scale(cfg.d("driftSpeed")));
		level.addFreshEntity(t);
		return t;
	}

	private static double groundY(ServerLevel level, Vec3 pos) {
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(pos));
		double y = top.getY();
		return Math.abs(y - pos.y) <= 4 ? y : pos.y;
	}

	@Override
	public void tick() {
		super.tick();
		if (isRemoved() || level() instanceof ServerLevel) return;
		Vec3 p = position().add(getDeltaMovement());
		setPos(p.x, p.y, p.z);
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (cfg == null) {
			discard();
			return;
		}
		Vec3 next = position().add(getDeltaMovement());
		double ny = groundY(level, next);
		if (ny - getY() > 1.5) {
			// a wall (a Stone Wall too): the twister cannot climb it and keeps spinning where it is
			setDeltaMovement(Vec3.ZERO);
			next = position();
			ny = getY();
		}
		setPos(next.x, ny, next.z);

		double pullRadius = cfg.d("pullRadius");
		double inner = cfg.d("innerRadius");
		double height = size();
		int immuneAfter = cfg.i("immuneAfterTicks");
		Vec3 base = position();
		List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class,
				new AABB(base, base.add(0, height, 0)).inflate(pullRadius, 1, pullRadius), e -> e.isAlive() && !e.isSpectator());
		if (launchCooldown > 0) launchCooldown--;
		for (LivingEntity e : near) {
			Vec3 toAxis = new Vec3(base.x - e.getX(), 0, base.z - e.getZ());
			double dist = toAxis.length();
			if (dist > pullRadius || e.getY() > base.y + height) continue;
			if (isOwner(e)) {
				handleOwner(level, e, dist, inner);
				continue;
			}
			Bender b = Benders.of(e);
			if (b != null && b.hasPassive(Element.AIR)) continue; // airbenders (and air-main avatars) ride it out
			if (harmless) continue; // the animtest loop pulls nobody in
			int caught = caughtTicks.merge(e.getUUID(), 1, Integer::sum);
			if (caught > immuneAfter) continue;
			float grip = 1f - caught / (float) immuneAfter; // escaping gets easier the longer you are in it
			Vec3 radial = dist > 0.01 ? toAxis.normalize() : Vec3.ZERO;
			Vec3 tangent = new Vec3(-radial.z, 0, radial.x);
			double pull = cfg.d("pullStrength") * grip * (dist > inner ? 1.0 : 0.3);
			double lift = dist <= inner ? 0.08 * grip : 0.0;
			Vec3 push = radial.scale(pull).add(tangent.scale(pull * 0.8)).add(0, lift, 0);
			Motion.add(e, push);
			e.resetFallDistance();
			if (dist <= inner && life % 20 == 0 && !harmless) {
				BendingDamage.hurt(owner, e, ability, BendingDamage.Kind.AIR, (float) cfg.d("damagePerSecond"));
			}
		}
		if (life == maxLife - 10) BendingSounds.play(level, position(), "air.twister_end", 1f);
	}

	/** The owner walking in on purpose (from outside, moving inwards) is launched up without fall damage. */
	private void handleOwner(ServerLevel level, LivingEntity e, double dist, double inner) {
		boolean inside = dist <= inner * 0.8;
		if (inside && ownerWasOutside && launchCooldown == 0 && e.onGround()) {
			Motion.set(e, new Vec3(e.getDeltaMovement().x * 0.3, cfg.d("launchVelocity"), e.getDeltaMovement().z * 0.3));
			FallGuard.grant(e, 200);
			BendingSounds.play(level, e.position(), "air.twister_launch", 1f);
			launchCooldown = 30;
		}
		ownerWasOutside = !inside;
	}
}
