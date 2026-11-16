package com.avatarbending.ability.blood;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.net.Fx;

/**
 * Bloodbending 2 (sub hotbar, tap, full moon only): a twist of the bender's hand makes the arm of the player or mob
 * they look at jerk open; whatever it holds drops to the ground. Afterwards the bender is burned out.
 */
final class Disarm extends ActiveAbility {
	private LivingEntity target;

	Disarm(Bender bender) {
		super(bender, Abilities.DISARM);
	}

	@Override
	protected void onStart() {
		target = harmless() ? null : Bloodbending.target(bender, def.configSection());
		if (target != null && Bloodbending.shieldStops(bender, target)) target = null;
		if (target == null && !harmless()) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		playAnim("blood/disarm");
		if (target == null) return; // animtest with nobody in front: the animation only
		Fx.send(level(), "blood.seize", target.position().add(0, target.getBbHeight() * 0.5, 0), Vec3.ZERO, 1f, target.getId());
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		if (target == null) {
			finish(EndReason.FINISHED);
			return;
		}
		boolean dropped = false;
		if (target.isAlive() && !harmless()) dropped = drop(target);
		Fx.send(level(), "blood.disarm", target.position().add(0, target.getBbHeight() * 0.6, 0), Vec3.ZERO, 1f, target.getId());
		cue("blood.disarm");
		fired(dropped);
		if (!harmless()) Bloodbending.burnOut(entity(), cfg().i("burnOutTicks"));
		startCooldown();
		finish(EndReason.FINISHED);
	}

	/** The held item falls: main hand first, the off hand if the main hand is empty. */
	private boolean drop(LivingEntity e) {
		if (e instanceof ServerPlayer p && !p.getMainHandItem().isEmpty()) {
			p.drop(true);
			return true;
		}
		InteractionHand hand = !e.getMainHandItem().isEmpty() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		ItemStack stack = e.getItemInHand(hand);
		if (stack.isEmpty()) return false;
		e.setItemInHand(hand, ItemStack.EMPTY);
		ItemEntity item = e.spawnAtLocation(level(), stack, (float) (e.getBbHeight() * 0.6));
		if (item != null) {
			item.setPickUpDelay(40);
			item.setDeltaMovement(e.getLookAngle().scale(0.2).add(0, 0.2, 0));
		}
		return true;
	}
}
