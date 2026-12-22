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
 * Earth shapes for the Avatar State's giant moves, built from boxes in the Minecraft style with original textures: an
 * irregular boulder, small rock chunks (debris), a heaved-up slab and the dust volume. Rock is drawn solid and lit by the
 * world; dust is translucent. The basic earth moves are made of real blocks by the looks (decision 139).
 */
public final class EarthModels {
	public static final Identifier ROCK = AvatarBending.id("textures/entity/earth/rock.png");
	public static final Identifier DUST = AvatarBending.id("textures/entity/earth/dust.png");

	private static WindModel boulder;
	private static WindModel chunk;
	private static WindModel slab;

	private EarthModels() {
	}

	/** A lumpy boulder about one block across: a core with rocks jutting out of it. */
	static LayerDefinition createBoulder() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("core", CubeListBuilder.create().texOffs(0, 0).addBox(-6f, -6f, -6f, 12f, 12f, 12f),
				PartPose.rotation(0.2f, 0.4f, 0.1f));
		root.addOrReplaceChild("a", CubeListBuilder.create().texOffs(0, 24).addBox(-4f, -4f, -4f, 8f, 8f, 8f),
				PartPose.offsetAndRotation(3.5f, 2.5f, 1f, 0.5f, 0.2f, 0.3f));
		root.addOrReplaceChild("b", CubeListBuilder.create().texOffs(32, 24).addBox(-3.5f, -3.5f, -3.5f, 7f, 7f, 7f),
				PartPose.offsetAndRotation(-3f, -3f, 2.5f, -0.3f, 0.7f, 0.2f));
		root.addOrReplaceChild("c", CubeListBuilder.create().texOffs(0, 40).addBox(-3f, -3f, -3f, 6f, 6f, 6f),
				PartPose.offsetAndRotation(1f, -4f, -3.5f, 0.6f, -0.4f, 0.5f));
		root.addOrReplaceChild("d", CubeListBuilder.create().texOffs(24, 40).addBox(-3f, -2.5f, -3f, 6f, 5f, 6f),
				PartPose.offsetAndRotation(-3.5f, 3.5f, -2f, 0.2f, 0.9f, -0.4f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** A small rock: debris, falling stones. */
	static LayerDefinition createChunk() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("main", CubeListBuilder.create().texOffs(0, 0).addBox(-4f, -4f, -4f, 8f, 8f, 8f), PartPose.ZERO);
		root.addOrReplaceChild("bump", CubeListBuilder.create().texOffs(32, 0).addBox(-2.5f, -2.5f, -2.5f, 5f, 5f, 5f),
				PartPose.offsetAndRotation(2.5f, 2f, 1f, 0.4f, 0.6f, 0.2f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** A heaved-up block of earth: a rough block with a broken, jutting top (Titan Wall). Centred, one block. */
	static LayerDefinition createSlab() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("main", CubeListBuilder.create().texOffs(0, 0).addBox(-8f, -8f, -8f, 16f, 16f, 16f), PartPose.ZERO);
		root.addOrReplaceChild("jut1", CubeListBuilder.create().texOffs(0, 32).addBox(-3.5f, -3f, -3.5f, 7f, 6f, 7f),
				PartPose.offsetAndRotation(3f, -8f, -2f, 0.3f, 0.5f, 0.2f));
		root.addOrReplaceChild("jut2", CubeListBuilder.create().texOffs(28, 32).addBox(-3f, -2.5f, -3f, 6f, 5f, 6f),
				PartPose.offsetAndRotation(-4f, -7.5f, 3f, -0.2f, 0.9f, -0.3f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	public static WindModel slab() {
		if (slab == null) slab = new WindModel(createSlab().bakeRoot());
		return slab;
	}

	public static WindModel boulder() {
		if (boulder == null) boulder = new WindModel(createBoulder().bakeRoot());
		return boulder;
	}

	public static WindModel chunk() {
		if (chunk == null) chunk = new WindModel(createChunk().bakeRoot());
		return chunk;
	}

	/** Solid rock, lit by the world at {@code light}. */
	public static void rock(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light) {
		collector.submitModel(model, state, pose, RenderTypes.entitySolid(ROCK), light, OverlayTexture.NO_OVERLAY, EntityRenderState.NO_OUTLINE);
	}

	/** Solid rock tinted by {@code argb} (the colour of the ground it was torn from). */
	public static void rock(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light, int argb) {
		collector.submitModel(model, state, pose, RenderTypes.entitySolid(ROCK), light, OverlayTexture.NO_OVERLAY, argb, null,
				EntityRenderState.NO_OUTLINE);
	}

	/** Translucent drifting dust. */
	public static void dust(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light, int argb) {
		float drift = (state.ageInTicks * 0.01f) % 1f;
		collector.order(1).submitModel(model, state, pose, RenderTypes.breezeWind(DUST, drift, drift * 0.5f), light,
				OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}
}
