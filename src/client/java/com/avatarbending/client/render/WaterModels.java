package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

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

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.WindModels.WindModel;

/**
 * The strings of bloodbending, built from boxes in the Minecraft style and glowing faintly, and the flowing water texture
 * the Avatar State's rings are drawn with. Sizes are in model pixels (16 = one block at scale 1); +Y is up, +Z is forward.
 */
public final class WaterModels {
	public static final Identifier WATER = AvatarBending.id("textures/entity/water/water.png");
	public static final Identifier BLOOD = AvatarBending.id("textures/entity/blood/blood.png");

	private static WindModel thread;

	private WaterModels() {
	}

	/** A thin string along +Z, one block long at scale 1 (bloodbending). */
	static LayerDefinition createThread() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("main", CubeListBuilder.create().texOffs(0, 0).addBox(-0.3f, -0.3f, 0f, 0.6f, 0.6f, 16f), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	public static WindModel thread() {
		if (thread == null) thread = new WindModel(createThread().bakeRoot());
		return thread;
	}

	/** Water: see-through, the texture flowing along, lit by the world, tinted by {@code argb}. */
	public static void water(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light, int argb) {
		float t = state.ageInTicks;
		collector.order(1).submitModel(model, state, pose, RenderTypes.breezeWind(WATER, (t * 0.011f) % 1f, (t * 0.023f) % 1f), light,
				OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}

	/** Bloodbending strings: a faint red glow running along them. */
	public static void blood(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int argb) {
		float t = state.ageInTicks;
		collector.order(2).submitModel(model, state, pose, RenderTypes.energySwirl(BLOOD, (t * 0.05f) % 1f, 0f), WindModels.FULL_BRIGHT,
				OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}
}
