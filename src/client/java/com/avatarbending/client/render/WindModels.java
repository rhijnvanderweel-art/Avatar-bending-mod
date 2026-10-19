package com.avatarbending.client.render;

import org.joml.Matrix4f;
import org.joml.Quaternionfc;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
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

/**
 * The 3D shapes of air effects, drawn with a scrolling translucent wind texture (the same render type vanilla uses for
 * wind charges and breezes, with an original texture). All shapes are built from boxes in the Minecraft style:
 * a swirling ball (Air Scooter, Wind Sphere, Gust), a ring (Twister, Vortex Beam) and a crescent blade (Gale Slash,
 * Sky Tempest slices). Sizes are in model pixels: 16 = one block at scale 1.
 */
public final class WindModels {
	public static final Identifier WIND_TEXTURE = AvatarBending.id("textures/entity/air/wind.png");
	/** Packed light for "fully lit" (wind is drawn bright so it reads in caves and at night). */
	public static final int FULL_BRIGHT = 0xF000F0;
	private static final float DEG = (float) (Math.PI / 180.0);

	private static WindModel ball;
	private static WindModel ring;
	private static WindModel blade;

	private WindModels() {
	}

	/** A model whose ball parts spin from the render state's age (setupAnim runs when the model is drawn). */
	public static final class WindModel extends EntityModel<EntityRenderState> {
		private final ModelPart core;
		private final ModelPart band;
		private final ModelPart shell;
		private final ModelPart vertical;

		WindModel(ModelPart root) {
			super(root, RenderTypes::entityTranslucent);
			this.core = root.hasChild("core") ? root.getChild("core") : null;
			this.band = root.hasChild("band") ? root.getChild("band") : null;
			this.shell = root.hasChild("shell") ? root.getChild("shell") : null;
			this.vertical = root.hasChild("vertical") ? root.getChild("vertical") : null;
		}

		@Override
		public void setupAnim(EntityRenderState state) {
			super.setupAnim(state);
			float t = state.ageInTicks;
			if (core != null) core.yRot = -t * 18f * DEG;
			if (band != null) band.yRot = t * 14f * DEG + 0.785f;
			if (shell != null) {
				shell.yRot = t * 9f * DEG;
				shell.zRot = 0.785f + t * 5f * DEG;
			}
			if (vertical != null) vertical.xRot = t * 16f * DEG;
		}
	}

	/** Swirling ball, one block across: a spinning core, a flat band, a tilted shell and a vertical band. */
	static LayerDefinition createBall() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("core", CubeListBuilder.create().texOffs(0, 46).addBox(-4f, -4f, -4f, 8f, 8f, 8f), PartPose.ZERO);
		root.addOrReplaceChild("band", CubeListBuilder.create().texOffs(0, 0).addBox(-8f, -2.5f, -8f, 16f, 5f, 16f),
				PartPose.rotation(0f, 0.785f, 0f));
		root.addOrReplaceChild("shell", CubeListBuilder.create().texOffs(0, 22).addBox(-6f, -6f, -6f, 12f, 12f, 12f),
				PartPose.rotation(0.785f, 0f, 0.785f));
		root.addOrReplaceChild("vertical", CubeListBuilder.create().texOffs(8, 4).addBox(-2.5f, -7.5f, -7.5f, 5f, 15f, 15f),
				PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** Flat ring of radius 8 (half a block) in the horizontal plane, made of eight tangent segments. */
	static LayerDefinition createRing() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		for (int k = 0; k < 8; k++) {
			float a = k * (float) Math.PI / 4f;
			root.addOrReplaceChild("seg" + k, CubeListBuilder.create().texOffs(k * 8 % 64, k * 7 % 56).addBox(-3.4f, -1.5f, -0.6f, 6.8f, 3f, 1.2f),
					PartPose.offsetAndRotation((float) Math.cos(a) * 8f, 0f, (float) Math.sin(a) * 8f, 0f, -(a + (float) Math.PI / 2f), 0f));
		}
		return LayerDefinition.create(mesh, 64, 64);
	}

	/**
	 * Thin crescent blade in the horizontal plane, bulging forward (+Z), about 1.08 blocks wide: seven segments on an
	 * arc, thickest in the middle.
	 */
	static LayerDefinition createBlade() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		float r = 10f;
		for (int k = 0; k < 7; k++) {
			float th = (-60f + k * 20f) * DEG;
			float depth = 0.6f + 1.4f * (float) Math.cos(th * 1.4f);
			root.addOrReplaceChild("seg" + k, CubeListBuilder.create().texOffs(k * 9 % 64, k * 5 % 56).addBox(-1.9f, -0.35f, -depth / 2f, 3.8f, 0.7f, depth),
					PartPose.offsetAndRotation((float) Math.sin(th) * r, 0f, (float) Math.cos(th) * r - r, 0f, th, 0f));
		}
		return LayerDefinition.create(mesh, 64, 64);
	}

	public static WindModel ball() {
		if (ball == null) ball = new WindModel(createBall().bakeRoot());
		return ball;
	}

	public static WindModel ring() {
		if (ring == null) ring = new WindModel(createRing().bakeRoot());
		return ring;
	}

	public static WindModel blade() {
		if (blade == null) blade = new WindModel(createBlade().bakeRoot());
		return blade;
	}

	/** Rotates the pose (26.3's PoseStack only multiplies by matrices). */
	public static void rotate(PoseStack pose, Quaternionfc rotation) {
		pose.mulPose(new Matrix4f().rotation(rotation));
	}

	/** Draws a wind model with the scrolling wind texture, fully lit, tinted by {@code argb} (alpha = opacity). */
	public static void submit(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int argb) {
		float scroll = (state.ageInTicks * 0.035f) % 1f;
		collector.order(1).submitModel(model, state, pose, RenderTypes.breezeWind(WIND_TEXTURE, scroll, 0f), FULL_BRIGHT,
				OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}
}
