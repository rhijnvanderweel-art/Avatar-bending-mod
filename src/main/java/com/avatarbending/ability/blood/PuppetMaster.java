package com.avatarbending.ability.blood;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.Aim;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.Restraints;
import com.avatarbending.ability.avatar.AvatarState;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.mixin.MobAccess;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.util.Attr;

/**
 * Bloodbending 1 (sub hotbar, tap, full moon only). Used by a player it is a {@link Possession} (decision 107): this
 * ability only aims, starts it and ends at once; the possession runs on its own. Used by an NPC (Hama) it is the old
 * hold, described here: the bender seizes the body of the player or mob they look at for
 * {@code durationTicks}. The bender's own movement keys (and jump) now walk the target, in the direction the bender
 * looks, while the bender cannot move. The target cannot move by itself, attack or bend. Players are steered on their
 * own client (the keys are sent to them every tick), mobs through their move and jump controls. An NPC bender (Hama)
 * drags its puppet towards itself. Afterwards the bender is burned out.
 */
final class PuppetMaster extends ActiveAbility {
	/** Visual flag on the controlled creature: the entity id of whoever controls it. */
	static final String TARGET_VISUAL = "blood.puppet";
	private static final Identifier STILL = AvatarBending.id("puppet_master_still");
	private static final Identifier NO_JUMP = AvatarBending.id("puppet_master_no_jump");
	private LivingEntity target;
	/** A player's use: the possession took over (or failed); none of the old hold's ending applies. */
	private boolean possession;

	PuppetMaster(Bender bender) {
		super(bender, Abilities.PUPPET_MASTER);
	}

	@Override
	public boolean exclusive() {
		return true;
	}

	@Override
	protected void onStart() {
		if (bender.player() != null && !harmless()) {
			startPossession(bender.player());
			return;
		}
		target = harmless() ? null : Bloodbending.target(bender, def.configSection());
		if (target != null && Bloodbending.shieldStops(bender, target)) target = null;
		if (target == null) {
			// animtest never takes anyone's body: the animation only. A Tide Shield in the way: nothing happens.
			if (harmless()) playAnim("blood/puppet_master_start");
			else finish(EndReason.INTERRUPTED);
			return;
		}
		LivingEntity user = entity();
		// the bender's keys now belong to the puppet: a water spout under them would follow the same keys
		if (user.isPassenger()) user.stopRiding();
		Restraints.restrain(target, Restraints.Kind.PUPPETED, 10);
		if (target instanceof Mob mob) {
			mob.getNavigation().stop();
			mob.setTarget(null);
			((MobAccess) mob).avatarbending$updateControlFlags();
		}
		Attr.set(user, Attributes.MOVEMENT_SPEED, STILL, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Attr.set(user, Attributes.JUMP_STRENGTH, NO_JUMP, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setVisual(target.getId());
		Benders.setPublic(target, Benders.publicState(target).withVisual(TARGET_VISUAL, user.getId()));
		playAnim("blood/puppet_master_start");
		Fx.send(level(), "blood.seize", target.position().add(0, target.getBbHeight() * 0.5, 0), Vec3.ZERO,
				Math.max(target.getBbWidth(), target.getBbHeight()), target.getId());
		if (target instanceof Mob && bender.player() != null && !harmless()) Achievements.fire(bender.player(), Achievements.PUPPET_MOB);
		fired(true);
	}

	private void startPossession(ServerPlayer user) {
		possession = true;
		ConfigTree.Section c = cfg();
		LivingEntity aimed = Aim.entity(user, c.d("range"), c.d("aimDegrees"), Possession::canPossess);
		if (aimed == null || Bloodbending.shieldStops(bender, aimed) || !Possession.begin(user, aimed)) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		if (aimed instanceof Mob) Achievements.fire(user, Achievements.PUPPET_MOB);
		fired(true);
		finish(EndReason.FINISHED);
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready")) playAnim("blood/puppet_master_loop");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		if (target == null) {
			if (age > c.i("durationTicks")) finish(EndReason.FINISHED);
			return;
		}
		// an NPC (Hama) lets go sooner than a player would: npc.puppetTicks
		int duration = bender.player() == null ? BendingConfig.get().i("npc.puppetTicks") : c.i("durationTicks");
		if (!target.isAlive() || target.isRemoved() || target.level() != user.level() || age > duration
				|| target.distanceTo(user) > c.d("maxDistance") || AvatarState.active(target)) {
			finish(EndReason.FINISHED);
			return;
		}
		// keep the hold fresh; it lapses by itself a moment after the ability ends, whatever happens
		Restraints.restrain(target, Restraints.Kind.PUPPETED, 10);
		// an NPC (Hama) has no keys: she drags her puppet towards her ("back", as she faces it), then holds it still
		Input keys = user instanceof ServerPlayer p ? p.getLastClientInput()
				: new Input(false, target.distanceTo(user) > 3.0, false, false, false, false, false);
		float yaw = user.getYRot();
		if (target instanceof ServerPlayer tp) {
			ServerNet.send(tp, new Payloads.Puppet(true, yaw, pack(keys)));
		} else if (target instanceof Mob mob && !Restraints.is(mob, Restraints.Kind.FROZEN)) {
			drive(mob, keys, yaw, c.d("speedModifier"));
		}
		if (age % 10 == 0) {
			Fx.send(level(), "blood.pulse", target.position().add(0, target.getBbHeight() * 0.5, 0), Vec3.ZERO,
					Math.max(target.getBbWidth(), target.getBbHeight()), target.getId());
		}
	}

	static int pack(Input in) {
		return (in.forward() ? Payloads.Puppet.FORWARD : 0) | (in.backward() ? Payloads.Puppet.BACK : 0)
				| (in.left() ? Payloads.Puppet.LEFT : 0) | (in.right() ? Payloads.Puppet.RIGHT : 0) | (in.jump() ? Payloads.Puppet.JUMP : 0);
	}

	/** Walks a mob the way the bender's keys point (relative to where the bender looks). */
	private static void drive(Mob mob, Input in, float yaw, double speed) {
		mob.getNavigation().stop();
		double rad = Math.toRadians(yaw);
		Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
		Vec3 left = new Vec3(Math.cos(rad), 0, Math.sin(rad));
		double f = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
		double s = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
		Vec3 wish = forward.scale(f).add(left.scale(s));
		if (wish.lengthSqr() > 1e-4) {
			Vec3 to = mob.position().add(wish.normalize().scale(2.0));
			mob.getMoveControl().setWantedPosition(to.x, mob.getY(), to.z, speed);
		} else {
			mob.getMoveControl().setWait();
			mob.setYRot(yaw);
			mob.setYBodyRot(yaw);
			mob.setYHeadRot(yaw);
		}
		if (in.jump() && mob.onGround()) mob.getJumpControl().jump();
		// the mob's own AI step is skipped while it is held (MobMixin): run its controls here
		mob.getMoveControl().tick();
		mob.getJumpControl().tick();
	}

	@Override
	protected void onEnd(EndReason reason) {
		if (possession) return; // Possession gives the cooldown and the burn-out when it ends
		LivingEntity user = entity();
		Attr.clear(user, Attributes.MOVEMENT_SPEED, STILL);
		Attr.clear(user, Attributes.JUMP_STRENGTH, NO_JUMP);
		if (target != null) {
			Restraints.release(target, Restraints.Kind.PUPPETED);
			Benders.setPublic(target, Benders.publicState(target).withVisual(TARGET_VISUAL, 0));
			if (target instanceof ServerPlayer tp) ServerNet.send(tp, new Payloads.Puppet(false, 0, 0));
			if (target instanceof Mob mob) ((MobAccess) mob).avatarbending$updateControlFlags();
			Fx.send(level(), "blood.release", target.position().add(0, target.getBbHeight() * 0.5, 0), Vec3.ZERO, 1f, target.getId());
		}
		stopAnim("upper");
		playAnim("blood/puppet_master_end");
		cue("blood.release");
		if (!harmless() && target != null) Bloodbending.burnOut(user, cfg().i("burnOutTicks"));
		startCooldown();
	}
}
