package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.WindModels.WindModel;

/**
 * Earth shapes, built from boxes in the Minecraft style with original textures: an irregular boulder, a stone gauntlet
 * (Stone Fists), small rock chunks (debris, the earth wave), the stone armour (a humanoid armour mesh) and the dust
 * volume. Rock is drawn solid and lit by the world; dust is translucent.
 */
public final class EarthModels {
	public static final Identifier ROCK = AvatarBending.id("textures/entity/earth/rock.png");
	public static final Identifier DUST = AvatarBending.id("textures/entity/earth/dust.png");
	public static final Identifier STONE_ARMOR = AvatarBending.id("textures/entity/earth/stone_armor.png");

	private static WindModel boulder;
	private static WindModel gauntlet;
	private static WindModel chunk;
	private static WindModel slab;
	private static HumanoidModel<HumanoidRenderState> armor;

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

	/** Stone gauntlet around a fist (centred on the hand): a thick cuff with knuckles and a few jutting stones. */
	static LayerDefinition createGauntlet() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("cuff", CubeListBuilder.create().texOffs(0, 0).addBox(-2.7f, -4.5f, -2.7f, 5.4f, 6.5f, 5.4f), PartPose.ZERO);
		root.addOrReplaceChild("fist", CubeListBuilder.create().texOffs(0, 16).addBox(-2.9f, 1.5f, -2.9f, 5.8f, 3.2f, 5.8f), PartPose.ZERO);
		root.addOrReplaceChild("knuckle", CubeListBuilder.create().texOffs(28, 0).addBox(-2.4f, 2.2f, -3.6f, 4.8f, 2f, 1.2f), PartPose.ZERO);
		root.addOrReplaceChild("spur", CubeListBuilder.create().texOffs(28, 8).addBox(-1f, -1f, -1f, 2.2f, 2.2f, 2.2f),
				PartPose.offsetAndRotation(2.6f, -2.5f, 0.5f, 0.6f, 0.3f, 0.7f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** A small rock: debris, falling stones, the rolling earth wave. */
	static LayerDefinition createChunk() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("main", CubeListBuilder.create().texOffs(0, 0).addBox(-4f, -4f, -4f, 8f, 8f, 8f), PartPose.ZERO);
		root.addOrReplaceChild("bump", CubeListBuilder.create().texOffs(32, 0).addBox(-2.5f, -2.5f, -2.5f, 5f, 5f, 5f),
				PartPose.offsetAndRotation(2.5f, 2f, 1f, 0.4f, 0.6f, 0.2f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** A heaved-up block of earth for the Earth Wave: a rough block with a broken, jutting top. Centred, one block. */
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

	public static WindModel gauntlet() {
		if (gauntlet == null) gauntlet = new WindModel(createGauntlet().bakeRoot());
		return gauntlet;
	}

	public static WindModel chunk() {
		if (chunk == null) chunk = new WindModel(createChunk().bakeRoot());
		return chunk;
	}

	/** Humanoid armour mesh (vanilla armour layout), posed from the wearer's render state like real armour. */
	public static HumanoidModel<HumanoidRenderState> armor() {
		if (armor == null) {
			armor = new HumanoidModel<>(LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(1.05f), 0f), 64, 32).bakeRoot());
		}
		return armor;
	}

	/** Solid rock, lit by the world at {@code light}. */
	public static void rock(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light) {
		rock(collector, model, state, pose, light, 0xFFFFFFFF);
	}

	/**
	 * Solid rock tinted by {@code argb} (the colour of the ground it was torn from). Decision 130: the boulder, the rock
	 * chips and the Stone Fists' gauntlet are real rough rocks now ({@link com.avatarbending.client.render.organic.Organic#rock},
	 * lumpy and faceted), no longer boxes; the slabs stay slabs.
	 */
	public static void rock(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light, int argb) {
		float radius = model == boulder ? 0.5f : model == chunk ? 0.26f : model == gauntlet ? 0.19f : -1f;
		if (radius > 0f) {
			rough(collector, pose, radius, model == boulder ? 3 : model == chunk ? 11 : 7, model == gauntlet, light, argb);
			return;
		}
		collector.submitModel(model, state, pose, RenderTypes.entitySolid(ROCK), light, OverlayTexture.NO_OVERLAY, argb, null,
				EntityRenderState.NO_OUTLINE);
	}

	/** A rough rock of {@code radius} under the pose (decision 130); a gauntlet is stretched down the arm round the fist. */
	public static void rough(SubmitNodeCollector collector, PoseStack pose, float radius, int seed, boolean gauntlet, int light, int argb) {
		pose.pushPose();
		if (gauntlet) {
			pose.translate(0f, 0.06f, 0f);
			pose.scale(1f, 1.55f, 1f);
		}
		float rough = gauntlet ? 0.16f : 0.24f;
		collector.submitCustomGeometry(pose, RenderTypes.entitySolid(com.avatarbending.client.render.organic.Organic.BOULDER), (p, b) ->
				com.avatarbending.client.render.organic.Organic.rock(p, b, radius, seed, rough, radius * 0.16f, Math.max(0.5f, radius * 2f), argb, light));
		pose.popPose();
	}

	/** Translucent drifting dust. */
	public static void dust(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light, int argb) {
		float drift = (state.ageInTicks * 0.01f) % 1f;
		collector.order(1).submitModel(model, state, pose, RenderTypes.breezeWind(DUST, drift, drift * 0.5f), light,
				OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}
}
