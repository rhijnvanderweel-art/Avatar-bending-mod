package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * The wind staff opened into a glider while its owner glides: the staff along the flight with two orange cloth wings
 * spread to the sides and red tips, drawn in world space above the gliding bender's back (the body lies along the
 * view while gliding, so the glider follows the view's pitch and yaw). The arms reach up to it (animation
 * {@code air/staff_glide}).
 */
public final class GliderVisuals {
	private static final Identifier TEXTURE = AvatarBending.id("textures/entity/air/glider.png");
	private static final Identifier MESH = AvatarBending.id("models/mesh/glider.abm");
	private static final Identifier MESH_TEXTURE = AvatarBending.id("textures/entity/glider/glider.png");
	private static WindModels.WindModel model;

	private GliderVisuals() {
	}

	static LayerDefinition create() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("wing_left", CubeListBuilder.create().texOffs(0, 0).addBox(-19f, -0.5f, -5f, 18f, 1f, 12f), PartPose.ZERO);
		root.addOrReplaceChild("wing_right", CubeListBuilder.create().texOffs(0, 16).addBox(1f, -0.5f, -5f, 18f, 1f, 12f), PartPose.ZERO);
		root.addOrReplaceChild("tip_left", CubeListBuilder.create().texOffs(0, 32).addBox(-21f, -0.5f, -3f, 2f, 1f, 10f), PartPose.ZERO);
		root.addOrReplaceChild("tip_right", CubeListBuilder.create().texOffs(0, 32).addBox(19f, -0.5f, -3f, 2f, 1f, 10f), PartPose.ZERO);
		root.addOrReplaceChild("staff", CubeListBuilder.create().texOffs(64, 0).addBox(-1f, -2.5f, -14f, 2f, 2f, 28f), PartPose.ZERO);
		return LayerDefinition.create(mesh, 128, 64);
	}

	private static WindModels.WindModel model() {
		if (model == null) model = new WindModels.WindModel(create().bakeRoot());
		return model;
	}

	/**
	 * Draws the open glider of a bender gliding on the staff, held in both hands above the head (decision 115): the
	 * Minecraft-style Blender glider ({@code models/mesh/glider.abm}), its staff in the raised hands ({@code
	 * items.windStaff.gliderForward} along the body from the feet, {@code gliderUp} above it); the older box model if the
	 * mesh is missing.
	 */
	public static void render(PoseStack pose, SubmitNodeCollector collector, LivingEntity e, Vec3 cam, float pt) {
		MeshAsset mesh = MeshAsset.get(MESH);
		if (mesh != null) {
			held(pose, collector, e, cam, pt, mesh);
			return;
		}
		float yaw = Mth.rotLerp(pt, e.yRotO, e.getYRot());
		float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());
		double y = Math.toRadians(yaw);
		double p = Math.toRadians(pitch);
		Vec3 look = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
		Vec3 back = new Vec3(-Math.sin(y) * Math.sin(p), Math.cos(p), Math.cos(y) * Math.sin(p));
		Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
		// over the middle of the body (it lies along the view from the feet), an arm's length above the back
		Vec3 center = at.add(look.scale(0.85)).add(back.scale(1.05));
		Vec3 rel = center.subtract(cam);
		pose.pushPose();
		pose.translate(rel.x, rel.y, rel.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(pitch));
		// the cloth ripples a little in the wind
		float flutter = (float) Math.sin((e.tickCount + pt) * 0.9f) * 1.5f;
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(flutter));
		EntityRenderState st = new EntityRenderState();
		st.ageInTicks = e.tickCount + pt;
		int light = EarthVisualsRenderer.lightAt(e.level(), center);
		collector.order(0).submitModel(model(), st, pose, RenderTypes.entitySolid(TEXTURE), light, OverlayTexture.NO_OVERLAY, -1, null,
				EntityRenderState.NO_OUTLINE);
		pose.popPose();
	}

	private static void held(PoseStack pose, SubmitNodeCollector collector, LivingEntity e, Vec3 cam, float pt, MeshAsset mesh) {
		ConfigTree.Section c = BendingConfig.get().section("items.windStaff");
		float yaw = Mth.rotLerp(pt, e.yRotO, e.getYRot());
		float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());
		double y = Math.toRadians(yaw);
		double p = Math.toRadians(pitch);
		Vec3 look = new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
		Vec3 back = new Vec3(-Math.sin(y) * Math.sin(p), Math.cos(p), Math.cos(y) * Math.sin(p));
		Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
		// the body lies along the view while gliding: the raised hands are past the head, the staff in them
		Vec3 center = at.add(look.scale(c.d("gliderForward"))).add(back.scale(c.d("gliderUp")));
		Vec3 rel = center.subtract(cam);
		pose.pushPose();
		pose.translate(rel.x, rel.y, rel.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(pitch));
		float flutter = (float) Math.sin((e.tickCount + pt) * 0.9f) * 1.5f;
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(flutter));
		int light = EarthVisualsRenderer.lightAt(e.level(), center);
		collector.order(0).submitCustomGeometry(pose, RenderTypes.entitySolid(MESH_TEXTURE), (pp, buffer) -> mesh.submit(pp, buffer, 0f, 0f, 0f,
				0xFFFFFF, 1f, light));
		pose.popPose();
	}
}
