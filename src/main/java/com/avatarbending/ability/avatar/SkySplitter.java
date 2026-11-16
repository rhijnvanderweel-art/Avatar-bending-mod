package com.avatarbending.ability.avatar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.world.Craters;

/**
 * Sky Splitter (Avatar State, lightning sub-bending; decision 109): the avatar thrusts two fingers at the sky and a
 * colossal bolt splits it, landing at once where they look (up to {@code range}). Everything within {@code radius}
 * is struck (lightning goes through every shield), the ground is blasted into a crater of {@code craterRadius}, and
 * the flash, thunder, screen shake and impact frames reach everyone around.
 */
final class SkySplitter extends AvatarMove {
	private Vec3 target;

	SkySplitter(Bender bender) {
		super(bender, Abilities.SKY_SPLITTER);
	}

	@Override
	protected void begin() {
		target = aimPoint(cfg().d("range"));
		playAnim("avatar/sky_splitter");
		farFx(level(), "lightning.sky_splitter_charge", entity().position().add(0, entity().getBbHeight() + 0.4, 0), Vec3.ZERO, 1f, 0, 96);
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		target = aimPoint(c.d("range")); // where they look when the bolt falls
		Vec3 at = target;
		double radius = c.d("radius");
		boolean hit = false;
		if (!harmless()) {
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, radius + 4, radius),
					e -> e != entity() && e.isAlive() && !e.isSpectator())) {
				double d = e.position().distanceTo(at);
				if (d > radius + e.getBbWidth()) continue;
				float dmg = (float) (c.d("damage") * (1.0 - 0.6 * Math.min(1.0, d / radius)));
				if (BendingDamage.hurt(bender, e, def, BendingDamage.Kind.LIGHTNING, dmg) > 0) hit = true;
				BendingDamage.ignite(e, 6f);
				BendingDamage.knockback(bender, e, e.position().subtract(at), 1.4, 0.7);
			}
			Craters.blast(level, BlockPos.containing(at), c.d("craterRadius"), c.d("craterDepth"), (float) c.d("maxHardness"), true);
			// vanilla bolts for the light flash and the thunder everyone knows (they hurt nothing themselves)
			for (int k = 0; k < c.i("flashBolts"); k++) {
				var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("lightning_bolt"));
				if (type.create(level, EntitySpawnReason.TRIGGERED) instanceof LightningBolt bolt) {
					bolt.snapTo(at.x + (level.getRandom().nextDouble() - 0.5) * 3, at.y, at.z + (level.getRandom().nextDouble() - 0.5) * 3);
					bolt.setVisualOnly(true);
					ServerPlayer caster = bender.player();
					if (caster != null) bolt.setCause(caster);
					level.addFreshEntity(bolt);
				}
			}
		}
		farFx(level, "lightning.sky_splitter", at, Vec3.ZERO, (float) radius, 0, c.d("shakeRadius"));
		cue("lightning.sky_splitter");
		Cinematics.shake(level, at, c.d("shakeRadius"), 1.2f, 30);
		Cinematics.impactFrame(level, at, c.d("shakeRadius") * 0.6, 4);
		fired(hit);
		startCooldown();
		finish(EndReason.FINISHED);
	}

	@Override
	protected void onTick() {
		if (age > 60) finish(EndReason.FINISHED); // the animation never got to its frame
	}
}
