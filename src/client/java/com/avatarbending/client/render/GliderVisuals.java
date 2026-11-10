package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.item.WindStaffItem;

/**
 * The wind staff opened into a glider while its owner glides (decisions 115, 121, 122). It is drawn by GliderLayer on
 * the gliding bender's own model, held in both fists over the back (animation {@code air/staff_glide}), so it turns,
 * pitches and banks exactly with the body and can never drift off it in a turn. When the glide starts it unfolds out
 * of the bare staff ({@code models/mesh/glider_unfold.abm}, over {@code unfoldTicks}); in flight its cloth ripples
 * ({@code models/mesh/glider.abm}, a loop). Both are modelled in tools/blender/build_glider.py, with the cloth's two
 * sides as separate faces (so back faces are culled). This class keeps when each glider opened and samples it for the
 * render state.
 */
public final class GliderVisuals {
	private static final Identifier MESH = AvatarBending.id("models/mesh/glider.abm");
	private static final Identifier UNFOLD_MESH = AvatarBending.id("models/mesh/glider_unfold.abm");
	private static final Identifier TEXTURE = AvatarBending.id("textures/entity/glider/glider.png");
	/** The open wings reach this far to each side, at this distance behind the grips (glider space, see the model). */
	private static final double TIP_SPAN = 1.6, TIP_BACK = 0.55;
	/**
	 * Where the grips sit in the gliding body, in blocks from its feet: along the body towards the head, and out of its
	 * back (the model's root is 1.501 above the feet; the fists meet 0.26 px below it and 9 px behind the back, see
	 * GliderLayer).
	 */
	private static final double GRIP_ALONG = 1.501 - 0.26 / 16.0, GRIP_OUT = 9.0 / 16.0;
	/** When each entity's glider started to open (client game time). */
	private static final Map<Integer, Long> OPENED = new HashMap<>();

	/** The glider on one gliding bender this frame: ticks since it started opening and how fast the bender flies. */
	public record Sample(float age, float speed, float time) {
	}

	public static final RenderStateDataKey<Sample> SAMPLE = RenderStateDataKey.create(() -> "avatarbending:glider");

	private GliderVisuals() {
	}

	public static void clear() {
		OPENED.clear();
	}

	private static boolean open(LivingEntity e, PublicBenderState pub) {
		return pub != null && pub.visual(WindStaffItem.GLIDE_VISUAL) != 0 && e.isFallFlying();
	}

	/** The glider of an entity this frame, or null when it is not gliding on the staff. */
	public static Sample sample(LivingEntity e, PublicBenderState pub, float pt) {
		if (!open(e, pub)) return null;
		long now = e.level().getGameTime();
		long since = OPENED.computeIfAbsent(e.getId(), id -> now);
		return new Sample((now - since) + pt, (float) e.getDeltaMovement().length(), e.tickCount + pt);
	}

	/** Forgets the glider of an entity that stopped gliding, so the next glide unfolds again. */
	public static void update(LivingEntity e, PublicBenderState pub) {
		if (!open(e, pub)) OPENED.remove(e.getId());
	}

	/**
	 * The two wing tips in world space (for the contrails), from the gliding body's own turn: it lies along the view's
	 * pitch and the body's yaw, with the glider out of its back.
	 */
	public static Vec3[] wingTips(LivingEntity e, float pt) {
		float yaw = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot);
		float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());
		double y = Math.toRadians(yaw);
		double p = Math.toRadians(pitch);
		Vec3 along = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
		Vec3 out = new Vec3(-Math.sin(y) * Math.sin(p), Math.cos(p), Math.cos(y) * Math.sin(p));
		Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
		Vec3 side = along.cross(out).normalize();
		Vec3 back = at.add(along.scale(GRIP_ALONG - TIP_BACK)).add(out.scale(GRIP_OUT));
		return new Vec3[] {back.add(side.scale(TIP_SPAN)), back.subtract(side.scale(TIP_SPAN))};
	}

	/**
	 * Draws the glider in glider space (x across the span, y up off the back, z forward along the staff, the grips at
	 * the origin): unfolding at first, then rippling in the wind.
	 */
	public static void draw(PoseStack pose, SubmitNodeCollector collector, Sample s, int light) {
		MeshAsset open = MeshAsset.get(MESH);
		MeshAsset unfold = MeshAsset.get(UNFOLD_MESH);
		if (open == null) return;
		float unfoldTicks = Math.max(1f, (float) BendingConfig.get().d("items.windStaff.unfoldTicks"));
		if (s.age() < unfoldTicks && unfold != null) {
			float frame = s.age() / unfoldTicks * (unfold.frames - 1);
			collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(TEXTURE),
					(pp, buffer) -> unfold.submit(pp, buffer, frame, 0f, 0f, 0xFFFFFF, 1f, light));
		} else {
			// the ripple runs faster the faster it flies
			float frame = s.time() * (0.45f + 0.35f * Math.min(1.5f, s.speed()));
			collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(TEXTURE),
					(pp, buffer) -> open.submitLoop(pp, buffer, frame, 0f, 0f, 0xFFFFFF, 1f, light, false));
		}
	}
}
