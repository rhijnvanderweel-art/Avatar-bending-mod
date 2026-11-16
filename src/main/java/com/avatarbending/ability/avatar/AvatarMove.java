package com.avatarbending.ability.avatar;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.util.Attr;

/**
 * Base of the Avatar State moves (decision 109): pays the state's power when it starts and burns the avatar out
 * when the power is all spent, and has the helpers every giant move uses: a cutscene on the caster's own screen
 * ({@link Cinematics}), the caster held still while it plays, and a far target point.
 */
public abstract class AvatarMove extends ActiveAbility {
	private static final Identifier STILL = AvatarBending.id("avatar_move_still");
	private static final Identifier NO_JUMP = AvatarBending.id("avatar_move_no_jump");
	private boolean held;

	protected AvatarMove(Bender bender, AbilityDef def) {
		super(bender, def);
	}

	@Override
	protected final void onStart() {
		if (!harmless() && costsPower()) AvatarMoves.spend(bender, def);
		if (bender.player() != null && !harmless()) AvatarState.endIntro(bender.player()); // the opening's elements make way for the move
		begin();
	}

	/** False for a use that costs no power (sending one's own summoned moon away). */
	protected boolean costsPower() {
		return true;
	}

	/** The move's own start. */
	protected abstract void begin();

	@Override
	protected final void onEnd(EndReason reason) {
		try {
			end(reason);
		} finally {
			// cut short (toggled off, hurt out of it, logged out): a held casting pose must not stay
			if (reason != EndReason.FINISHED) stopAnim("full");
			holdStill(false);
			if (!harmless()) AvatarMoves.afterMove(bender);
		}
	}

	/** The move's own cleanup. */
	protected void end(EndReason reason) {
	}

	/** Plays a cutscene on the caster's own screen (players only; nobody else sees it). */
	protected void cutscene(String id, int ticks) {
		ServerPlayer p = bender.player();
		if (p != null && !harmless()) Cinematics.cutscene(p, id, ticks);
	}

	/** Keeps the caster where they stand (walking and jumping off) while a cutscene or a cast runs. */
	protected void holdStill(boolean on) {
		LivingEntity e = entity();
		if (on == held) return;
		held = on;
		if (on) {
			Attr.set(e, Attributes.MOVEMENT_SPEED, STILL, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			Attr.set(e, Attributes.JUMP_STRENGTH, NO_JUMP, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		} else {
			Attr.clear(e, Attributes.MOVEMENT_SPEED, STILL);
			Attr.clear(e, Attributes.JUMP_STRENGTH, NO_JUMP);
		}
	}

	/** Where the caster looks, up to {@code range} blocks (the first block hit, or the end of the reach). */
	protected Vec3 aimPoint(double range) {
		LivingEntity e = entity();
		Vec3 eye = e.getEyePosition();
		Vec3 end = eye.add(e.getLookAngle().scale(range));
		HitResult hit = level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
		return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
	}

	/** The ground under a point (the first solid block going down, at most {@code depth} blocks). */
	protected static Vec3 ground(ServerLevel level, Vec3 at, int depth) {
		HitResult hit = level.clip(new ClipContext(at, at.add(0, -depth, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY,
				(net.minecraft.world.entity.Entity) null));
		return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
	}

	/** Sends a burst to everyone in the level within {@code radius} (giant effects are seen from far away). */
	protected static void farFx(ServerLevel level, String id, Vec3 pos, Vec3 dir, float scale, int color, double radius) {
		farFx(level, id, pos, dir, scale, color, radius, level.getRandom().nextInt());
	}

	/** The same with a chosen {@code seed} (some bursts carry a number there, such as how long they last). */
	protected static void farFx(ServerLevel level, String id, Vec3 pos, Vec3 dir, float scale, int color, double radius, int seed) {
		ServerNet.sendAround(level, pos, radius, new Payloads.Fx(id, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y,
				(float) dir.z, scale, color, seed));
	}
}
