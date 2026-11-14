package com.avatarbending.ability.koizilla;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.sound.BendingSounds;

/**
 * The Koizilla's fourth move (decisions 126, 127): massive spikes of ice out of the ground where the player looks. The
 * giant sweeps a hand low towards the spot ({@code castTicks}) and rips it upwards; at that moment the ice is cast
 * ({@link IceSpikes}, which grows it, strikes with it and lets it crumble) and the move is over, so with its half-second
 * cooldown it can be cast again and again, each cast rising beside the last.
 */
final class KoizillaIceSpikes extends ActiveAbility {
	private KoizillaEntity body;
	private Vec3 aim = Vec3.ZERO;

	KoizillaIceSpikes(Bender bender) {
		super(bender, Abilities.KOI_SPIKES);
	}

	@Override
	protected void onStart() {
		body = Koizilla.body(entity());
		if (body == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		Vec3 eye = e.getEyePosition();
		Vec3 end = eye.add(e.getLookAngle().scale(c.d("range")));
		HitResult hit = level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
		Vec3 point = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation().add(0, 1, 0);
		HitResult down = level().clip(new ClipContext(point, point.add(0, -256, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
		aim = down.getType() == HitResult.Type.MISS ? point : down.getLocation();
		body.act(KoizillaEntity.SPIKES, KoizillaEntity.RIGHT, aim);
		BendingSounds.play(e, "koizilla.spikes_cast", 2f);
		startCooldown();
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (body == null || body.isRemoved()) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		if (age < c.i("castTicks")) return;
		// the hand comes up: the ice runs from the giant's foot to the spot and bursts out
		Vec3 from = new Vec3(body.getX(), body.baseY(1f), body.getZ()).add(lookFlat().scale(body.fullHeight() * 0.12));
		IceSpikes.cast(level(), bender, def, harmless(), from, aim, lookFlat());
		BendingSounds.play(level(), aim, "koizilla.spikes", 4f);
		IceSpikes.shake(level(), aim, c);
		fired(true);
		finish(EndReason.FINISHED);
	}
}
