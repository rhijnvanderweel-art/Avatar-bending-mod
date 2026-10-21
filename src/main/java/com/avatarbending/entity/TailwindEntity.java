package com.avatarbending.entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.util.Attr;

/**
 * Air 9: a wind zone around the spot where it was called, blowing the way the bender faced. Everyone except the bender
 * who moves with the wind gets a speed bonus, against it a penalty (an attribute modifier, so players feel it
 * smoothly). The direction is the entity's yaw, so every client draws the wind the same way.
 */
public class TailwindEntity extends BendingEffectEntity {
	public static final Identifier MODIFIER = AvatarBending.id("tailwind");
	private ConfigTree.Section cfg;
	private final Map<UUID, Vec3> lastPos = new HashMap<>();
	private final Set<UUID> affected = new HashSet<>();
	/**
	 * The zone whose speed change each player carries. A player who changes dimension, or whose zone unloads with its
	 * chunk, is out of the zone's reach to clear it; {@link #checkPlayer} clears it then.
	 */
	private static final Map<UUID, TailwindEntity> HOLDER = new HashMap<>();

	public TailwindEntity(EntityType<? extends TailwindEntity> type, Level level) {
		super(type, level);
	}

	public static TailwindEntity spawn(Bender owner, AbilityDef def, boolean harmless, Vec3 pos, float yaw, ConfigTree.Section cfg) {
		ServerLevel level = owner.level();
		TailwindEntity t = new TailwindEntity(ModEntities.TAILWIND, level);
		t.init(owner, def, harmless);
		t.cfg = cfg;
		t.maxLife = cfg.i("durationTicks");
		t.setSize((float) cfg.d("radius"));
		t.setPos(pos.x, pos.y, pos.z);
		t.setYRot(yaw);
		level.addFreshEntity(t);
		return t;
	}

	/** Unit vector the wind blows towards. */
	public Vec3 windDirection() {
		double rad = Math.toRadians(getYRot());
		return new Vec3(-Math.sin(rad), 0, Math.cos(rad));
	}

	@Override
	protected void serverTick(ServerLevel level) {
		if (cfg == null) {
			discard();
			return;
		}
		if (life % 4 != 0) return;
		double radius = size();
		Vec3 wind = windDirection();
		Set<UUID> seen = new HashSet<>();
		List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(radius, 8, radius),
				e -> e.isAlive() && !isOwner(e) && e.distanceToSqr(this) <= radius * radius);
		for (LivingEntity e : list) {
			seen.add(e.getUUID());
			Vec3 prev = lastPos.put(e.getUUID(), e.position());
			if (prev == null || harmless) continue;
			Vec3 moved = new Vec3(e.getX() - prev.x, 0, e.getZ() - prev.z);
			double along = moved.lengthSqr() < 1e-4 ? 0 : moved.normalize().dot(wind);
			double amount = along > 0.35 ? cfg.d("withBonus") * along : along < -0.35 ? -cfg.d("againstPenalty") * -along : 0;
			if (amount == 0) {
				Attr.clear(e, Attributes.MOVEMENT_SPEED, MODIFIER);
			} else {
				Attr.set(e, Attributes.MOVEMENT_SPEED, MODIFIER, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
				affected.add(e.getUUID());
				if (e instanceof ServerPlayer) HOLDER.put(e.getUUID(), this);
			}
		}
		// whoever left the zone loses the modifier
		for (UUID id : new HashSet<>(affected)) {
			if (!seen.contains(id)) release(level, id);
		}
		lastPos.keySet().retainAll(seen);
	}

	private void release(ServerLevel level, UUID id) {
		affected.remove(id);
		Entity e = level.getEntity(id);
		// another zone the entity stands in sets the change again on its next tick
		if (e instanceof LivingEntity le) Attr.clear(le, Attributes.MOVEMENT_SPEED, MODIFIER);
		HOLDER.remove(id, this);
	}

	/** Every player tick: a speed change from a zone that is gone or in another dimension is cleared. */
	public static void checkPlayer(ServerPlayer p) {
		TailwindEntity zone = HOLDER.get(p.getUUID());
		if (zone == null || (!zone.isRemoved() && zone.level() == p.level())) return;
		HOLDER.remove(p.getUUID());
		Attr.clear(p, Attributes.MOVEMENT_SPEED, MODIFIER);
	}

	public static void forget(UUID player) {
		HOLDER.remove(player);
	}

	@Override
	public void remove(RemovalReason reason) {
		if (level() instanceof ServerLevel level) {
			for (UUID id : new HashSet<>(affected)) release(level, id);
		}
		super.remove(reason);
	}
}
