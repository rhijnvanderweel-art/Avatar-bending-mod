package com.avatarbending.ability.avatar;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.MaelstromEntity;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.util.Motion;

/**
 * Sky Maelstrom (Avatar State, air 1-6; decision 109). A cutscene on the avatar's screen: they shoot up into the
 * sky, spinning faster and faster, while a tornado grows from the ground up around them ({@code riseTicks}, up to
 * {@code riseHeight} blocks). At the top the tornado is complete ({@link MaelstromEntity}: about 100 blocks high and
 * 30-40 wide) and the avatar drifts back down on the wind (slow falling, no fall damage). The tornado then roams
 * for {@code durationTicks}; it never touches its own avatar.
 */
final class SkyMaelstrom extends AvatarMove {
	private MaelstromEntity tornado;
	private boolean risen;

	SkyMaelstrom(Bender bender) {
		super(bender, Abilities.SKY_MAELSTROM);
	}

	@Override
	protected void begin() {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		tornado = ModEntities.MAELSTROM.create(level(), EntitySpawnReason.TRIGGERED);
		if (tornado == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		tornado.init(bender, def, harmless());
		tornado.setPos(user.getX(), user.getY(), user.getZ());
		tornado.setup(lookFlat(), c.i("riseTicks"), c.i("durationTicks"));
		level().addFreshEntity(tornado);
		cutscene("sky_maelstrom", c.i("riseTicks"));
		playAnim("avatar/sky_maelstrom_rise");
		cue("air.sky_maelstrom_rise");
		FallGuard.grant(user, c.i("riseTicks") + 400);
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		int rise = c.i("riseTicks");
		if (age <= rise) {
			// up through the forming funnel, faster towards the top
			double f = age / (double) rise;
			double up = c.d("riseHeight") / rise * (0.6 + 0.8 * f);
			if (!harmless()) {
				Motion.set(user, new Vec3(0, up, 0));
				user.resetFallDistance();
			}
			if (age % 4 == 0) farFx(level(), "air.maelstrom_rise", user.position(), Vec3.ZERO, (float) f, 0, 160);
			return;
		}
		if (!risen) {
			risen = true;
			if (!harmless()) {
				user.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, c.i("glideTicks"), 0, false, false, true));
				Motion.set(user, lookFlat().scale(0.6).add(0, 0.2, 0));
			}
			playAnim("avatar/sky_maelstrom_release");
			cue("air.sky_maelstrom_roar");
			Cinematics.shake(level(), tornado.position(), c.d("shakeRadius"), 0.6f, c.i("durationTicks"));
			fired(true);
			startCooldown();
		}
		// on its own clock too: a tornado that wandered into ground nobody keeps loaded stops ticking and would never end
		if (tornado.isRemoved() || age > rise + c.i("durationTicks") + 5) {
			if (!tornado.isRemoved()) tornado.discard();
			finish(EndReason.FINISHED);
		}
	}

	@Override
	protected void end(EndReason reason) {
		if (tornado != null && !tornado.isRemoved() && reason != EndReason.FINISHED) tornado.discard();
	}
}
