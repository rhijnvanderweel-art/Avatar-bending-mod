package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * The wind staff opened into a glider while its owner glides (decisions 115, 121), drawn for everyone in world space
 * above the gliding bender's back: the body lies along the view while gliding, the arms reach up to the staff (animation
 * {@code air/staff_glide}), so the glider follows the view's pitch and yaw, and banks a little into turns. When the
 * glide starts it unfolds out of the bare staff ({@code models/mesh/glider_unfold.abm}, over {@code unfoldTicks}); in
 * flight its cloth ripples ({@code models/mesh/glider.abm}, a loop). Both are modelled in tools/blender/build_glider.py,
 * with the cloth's two sides as separate faces (so back faces are culled).
 */
public final class GliderVisuals {
	private static final Identifier MESH = AvatarBending.id("models/mesh/glider.abm");
	private static final Identifier UNFOLD_MESH = AvatarBending.id("models/mesh/glider_unfold.abm");
	private static final Identifier TEXTURE = AvatarBending.id("textures/entity/glider/glider.png");
	/** The open wings reach this far to each side, at this distance behind the grips (glider space, see the model). */
	private static final double TIP_SPAN = 1.6, TIP_BACK = 0.55;
	/** When each entity's glider started to open (client game time). */
	private static final Map<Integer, Long> OPENED = new HashMap<>();

	private GliderVisuals() {
	}

	public static void clear() {
		OPENED.clear();
	}

	/** Where the glider sits and how it is turned this frame: [centre, forward, up, side] in world space. */
	private static Vec3[] frame(LivingEntity e, float pt) {
		ConfigTree.Section c = BendingConfig.get().section("items.windStaff");
		float yaw = Mth.rotLerp(pt, e.yRotO, e.getYRot());
		float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());
		double y = Math.toRadians(yaw);
		double p = Math.toRadians(pitch);
		Vec3 look = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
		Vec3 up = new Vec3(-Math.sin(y) * Math.sin(p), Math.cos(p), Math.cos(y) * Math.sin(p));
		Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
		Vec3 centre = at.add(look.scale(c.d("gliderForward"))).add(up.scale(c.d("gliderUp")));
		return new Vec3[] {centre, look, up, look.cross(up).normalize()};
	}

	/** The two wing tips in world space (for the contrails). */
	public static Vec3[] wingTips(LivingEntity e, float pt) {
		Vec3[] f = frame(e, pt);
		Vec3 back = f[0].subtract(f[1].scale(TIP_BACK));
		return new Vec3[] {back.add(f[3].scale(TIP_SPAN)), back.subtract(f[3].scale(TIP_SPAN))};
	}

	/** Draws the glider of a bender gliding on the staff: unfolding at first, then rippling in the wind. */
	public static void render(PoseStack pose, SubmitNodeCollector collector, LivingEntity e, Vec3 cam, float pt) {
		MeshAsset open = MeshAsset.get(MESH);
		MeshAsset unfold = MeshAsset.get(UNFOLD_MESH);
		if (open == null) return;
		long now = e.level().getGameTime();
		long since = OPENED.computeIfAbsent(e.getId(), id -> now);
		float age = (now - since) + pt;
		float unfoldTicks = Math.max(1f, (float) BendingConfig.get().d("items.windStaff.unfoldTicks"));
		Vec3[] f = frame(e, pt);
		Vec3 rel = f[0].subtract(cam);
		float yaw = Mth.rotLerp(pt, e.yRotO, e.getYRot());
		float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());
		// a little bank into turns
		float bank = Mth.clamp(Mth.wrapDegrees(e.getYRot() - e.yRotO) * 1.5f, -16f, 16f);
		pose.pushPose();
		pose.translate(rel.x, rel.y, rel.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(pitch));
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(-bank));
		int light = EarthVisualsRenderer.lightAt(e.level(), f[0]);
		if (age < unfoldTicks && unfold != null) {
			float frame = age / unfoldTicks * (unfold.frames - 1);
			collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(TEXTURE),
					(pp, buffer) -> unfold.submit(pp, buffer, frame, 0f, 0f, 0xFFFFFF, 1f, light));
		} else {
			// the ripple runs faster the faster it flies
			float speed = (float) e.getDeltaMovement().length();
			float frame = (e.tickCount + pt) * (0.45f + 0.35f * Math.min(1.5f, speed));
			collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(TEXTURE),
					(pp, buffer) -> open.submitLoop(pp, buffer, frame, 0f, 0f, 0xFFFFFF, 1f, light, false));
		}
		pose.popPose();
	}

	/** Forgets the glider of an entity that stopped gliding, so the next glide unfolds again. */
	public static void closed(LivingEntity e) {
		OPENED.remove(e.getId());
	}
}
