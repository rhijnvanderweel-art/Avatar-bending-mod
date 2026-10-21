package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.bender.Benders;

/**
 * A frozen creature stops mid-motion: the first frame after the ice closes in is remembered (walk cycle, body and head
 * turn, swing, idle sway, crouch, the bending animation's time) and every later frame shows exactly that, until it thaws.
 */
public final class FrozenPoses {
	private record Snap(long time, float age, float walkPos, float walkSpeed, float bodyRot, float yRot, float xRot, float swing,
			float swim, boolean crouch) {
	}

	private static final Map<Integer, Snap> SNAPS = new HashMap<>();
	/**
	 * Humanoid details the player renderer fills in after the living-entity part (crouch, swim, riding), applied at the
	 * model instead: a frozen crouch, "stands on its ride" for Water Spout and Crashing Wave riders, and no crouch while
	 * meditating.
	 */
	public record Humanoid(boolean frozen, float swim, boolean crouch, boolean standingRider, boolean meditating) {
	}

	public static final RenderStateDataKey<Humanoid> HUMANOID = RenderStateDataKey.create(() -> "avatarbending:frozen_humanoid");

	private FrozenPoses() {
	}

	/**
	 * Once per client tick: forgets creatures that thawed or are gone. Off-screen entities are never rendered, so
	 * {@link #apply} alone would keep an old snapshot for a mob that thawed out of view and froze again later.
	 */
	public static void tick() {
		var level = Minecraft.getInstance().level;
		if (level == null) {
			SNAPS.clear();
			return;
		}
		SNAPS.keySet().removeIf(id -> !(level.getEntity(id) instanceof LivingEntity e) || !frozen(e));
	}

	public static void clear() {
		SNAPS.clear();
	}

	public static boolean frozen(LivingEntity e) {
		return Benders.publicState(e).visual("water.frozen") != 0;
	}

	/** Game time at which this creature froze (for the bending animation), or -1 if it is not frozen. */
	public static long frozenAt(LivingEntity e) {
		if (!frozen(e)) return -1;
		Snap s = SNAPS.get(e.getId());
		if (s != null) return s.time;
		var level = Minecraft.getInstance().level;
		return level == null ? -1 : level.getGameTime();
	}

	/** Called after the render state was filled: remembers the first frozen frame, or replays it. */
	public static void apply(LivingEntity e, LivingEntityRenderState s) {
		if (!frozen(e)) {
			SNAPS.remove(e.getId());
			return;
		}
		Snap snap = SNAPS.get(e.getId());
		if (snap == null) {
			var level = Minecraft.getInstance().level;
			SNAPS.put(e.getId(), new Snap(level == null ? 0 : level.getGameTime(), s.ageInTicks, s.walkAnimationPos, s.walkAnimationSpeed,
					s.bodyRot, s.yRot, s.xRot, s instanceof ArmedEntityRenderState a ? a.swingAnimation : 0f,
					s instanceof HumanoidRenderState h ? h.swimAmount : 0f, s instanceof HumanoidRenderState h2 && h2.isCrouching));
			return;
		}
		s.ageInTicks = snap.age;
		s.walkAnimationPos = snap.walkPos;
		s.walkAnimationSpeed = snap.walkSpeed;
		s.bodyRot = snap.bodyRot;
		s.yRot = snap.yRot;
		s.xRot = snap.xRot;
		if (s instanceof ArmedEntityRenderState a) a.swingAnimation = snap.swing;
	}

	/** Frozen humanoid details to apply at the model (see {@link #HUMANOID}), or null. */
	public static Humanoid humanoid(LivingEntity e, boolean standingRider) {
		Snap snap = frozen(e) ? SNAPS.get(e.getId()) : null;
		boolean meditating = Benders.publicState(e).visual("common.meditate") != 0;
		if (snap == null && !standingRider && !meditating) return null;
		return new Humanoid(snap != null, snap == null ? 0f : snap.swim, snap != null && snap.crouch, standingRider, meditating);
	}

	/** At the start of HumanoidModel.setupAnim. */
	public static void applyToModel(HumanoidRenderState h) {
		Humanoid d = h.getData(HUMANOID);
		if (d == null) return;
		if (d.standingRider()) h.isPassenger = false;
		// meditating: the player holds sneak, but sits cross-legged instead of crouching (animation common/meditate)
		if (d.meditating()) h.isCrouching = false;
		if (d.frozen()) {
			h.swimAmount = d.swim();
			h.isCrouching = d.crouch();
		}
	}
}
