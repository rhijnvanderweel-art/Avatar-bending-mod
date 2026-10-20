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
 * Water, ice and blood shapes built from boxes in the Minecraft style with original textures. Water is drawn see-through
 * with its texture flowing along (lit by the world, so it is dark at night); ice is see-through and lit; the strings
 * of bloodbending glow faintly. Sizes are in model pixels (16 = one block at scale 1); +Y is up, +Z is forward.
 */
public final class WaterModels {
	public static final Identifier WATER = AvatarBending.id("textures/entity/water/water.png");
	public static final Identifier ICE = AvatarBending.id("textures/entity/water/ice.png");
	public static final Identifier BLOOD = AvatarBending.id("textures/entity/blood/blood.png");
	private static final float DEG = (float) (Math.PI / 180.0);

	private static WindModel blob;
	private static WindModel tube;
	private static WindModel waveBody;
	private static WindModel waveFoam;
	private static WindModel shield;
	private static WindModel spike;
	private static WindModel iceBlock;
	private static WindModel segment;
	private static WindModel thread;
	private static WindModel sleeve;

	private WaterModels() {
	}

	/** A wobbling ball of water one block across (its layers turn on their own, see WindModel). */
	static LayerDefinition createBlob() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("core", CubeListBuilder.create().texOffs(0, 0).addBox(-5f, -5f, -5f, 10f, 10f, 10f), PartPose.ZERO);
		root.addOrReplaceChild("band", CubeListBuilder.create().texOffs(0, 20).addBox(-7.5f, -3f, -7.5f, 15f, 6f, 15f),
				PartPose.rotation(0f, 0.785f, 0f));
		root.addOrReplaceChild("shell", CubeListBuilder.create().texOffs(0, 41).addBox(-6f, -6f, -6f, 12f, 12f, 12f),
				PartPose.rotation(0.6f, 0f, 0.785f));
		root.addOrReplaceChild("vertical", CubeListBuilder.create().texOffs(40, 0).addBox(-3f, -7f, -7f, 6f, 14f, 14f), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** One storey of the Water Spout: eight upright slabs around a hollow, one block tall, radius half a block. */
	static LayerDefinition createTube() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		for (int k = 0; k < 8; k++) {
			float a = k * (float) Math.PI / 4f;
			root.addOrReplaceChild("seg" + k, CubeListBuilder.create().texOffs(k * 8 % 64, k * 9 % 48).addBox(-3.5f, 0f, -0.9f, 7f, 16f, 1.8f),
					PartPose.offsetAndRotation((float) Math.cos(a) * 7f, 0f, (float) Math.sin(a) * 7f, 0f, -(a + (float) Math.PI / 2f), 0f));
		}
		root.addOrReplaceChild("inner", CubeListBuilder.create().texOffs(0, 40).addBox(-3.5f, 0f, -3.5f, 7f, 16f, 7f), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/**
	 * One block-wide slice of a wave, seen from the side: a low base, the rising body, the crest leaning forward and the
	 * lip curling over the front. About 1.75 blocks tall; the renderer scales it to the wave's height.
	 */
	static LayerDefinition createWaveBody() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("base", CubeListBuilder.create().texOffs(0, 0).addBox(-8f, 0f, -11f, 16f, 5f, 20f), PartPose.ZERO);
		root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 25).addBox(-8f, 4f, -7f, 16f, 11f, 14f), PartPose.ZERO);
		root.addOrReplaceChild("upper", CubeListBuilder.create().texOffs(0, 50).addBox(-8f, 0f, -5f, 16f, 8f, 10f),
				PartPose.offsetAndRotation(0f, 14f, 1.5f, -0.25f, 0f, 0f));
		root.addOrReplaceChild("crest", CubeListBuilder.create().texOffs(30, 0).addBox(-8f, 0f, -4f, 16f, 5f, 9f),
				PartPose.offsetAndRotation(0f, 21f, 4f, -0.5f, 0f, 0f));
		root.addOrReplaceChild("lip", CubeListBuilder.create().texOffs(30, 14).addBox(-8f, -5f, -2f, 16f, 6f, 4f),
				PartPose.offsetAndRotation(0f, 25f, 11f, 0.7f, 0f, 0f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** Foam riding the top of the crest and the curl (drawn white over the wave body). */
	static LayerDefinition createWaveFoam() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("top", CubeListBuilder.create().texOffs(0, 0).addBox(-8.2f, 0f, -4.5f, 16.4f, 2.4f, 10f),
				PartPose.offsetAndRotation(0f, 25.5f, 3.5f, -0.5f, 0f, 0f));
		root.addOrReplaceChild("curl", CubeListBuilder.create().texOffs(0, 14).addBox(-8.2f, -2f, -1.2f, 16.4f, 3f, 2.6f),
				PartPose.offsetAndRotation(0f, 27f, 12.5f, 0.9f, 0f, 0f));
		root.addOrReplaceChild("skirt", CubeListBuilder.create().texOffs(0, 22).addBox(-8.2f, 0f, -1f, 16.4f, 2f, 3f),
				PartPose.offset(0f, 0f, 9f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/**
	 * Tide Shield: a shallow dome of water tiles bulging forward (+Z), one block in radius, thicker in the middle,
	 * with a rim around the edge.
	 */
	static LayerDefinition createShield() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		float r = 22f;
		int k = 0;
		for (int u = -2; u <= 2; u++) {
			for (int v = -2; v <= 2; v++) {
				if (u * u + v * v > 5) continue;
				float ay = u * 0.36f;
				float ax = -v * 0.36f;
				float x = (float) Math.sin(ay) * r * (float) Math.cos(ax);
				float y = (float) Math.sin(-ax) * r;
				float z = (float) (Math.cos(ay) * Math.cos(ax)) * r - r + 2f;
				float depth = u == 0 && v == 0 ? 2.6f : 1.6f;
				root.addOrReplaceChild("tile" + k, CubeListBuilder.create().texOffs(k * 7 % 56, k * 5 % 52).addBox(-3.9f, -3.9f, -depth / 2f, 7.8f, 7.8f, depth),
						PartPose.offsetAndRotation(x, y, z, ax, ay, 0f));
				k++;
			}
		}
		for (int i = 0; i < 12; i++) {
			float a = i * (float) Math.PI / 6f;
			root.addOrReplaceChild("rim" + i, CubeListBuilder.create().texOffs(i * 5 % 60, 56).addBox(-2.8f, -1.2f, -1.2f, 5.6f, 2.4f, 2.4f),
					PartPose.offsetAndRotation((float) Math.cos(a) * 15.5f, (float) Math.sin(a) * 15.5f, -3.5f, 0f, 0f, a + (float) Math.PI / 2f));
		}
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** An ice spike along +Z, base at the origin, about 1.25 blocks long, diamond in cross-section. */
	static LayerDefinition createSpike() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		float rz = 45f * DEG;
		root.addOrReplaceChild("base", CubeListBuilder.create().texOffs(0, 0).addBox(-2.6f, -2.6f, 0f, 5.2f, 5.2f, 6f), PartPose.rotation(0f, 0f, rz));
		root.addOrReplaceChild("mid", CubeListBuilder.create().texOffs(0, 12).addBox(-1.9f, -1.9f, 5.5f, 3.8f, 3.8f, 6f), PartPose.rotation(0f, 0f, rz));
		root.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(0, 24).addBox(-1.15f, -1.15f, 11f, 2.3f, 2.3f, 5.5f), PartPose.rotation(0f, 0f, rz));
		root.addOrReplaceChild("point", CubeListBuilder.create().texOffs(0, 32).addBox(-0.5f, -0.5f, 16f, 1f, 1f, 4f), PartPose.rotation(0f, 0f, rz));
		root.addOrReplaceChild("shard", CubeListBuilder.create().texOffs(24, 0).addBox(-0.8f, -0.8f, 0f, 1.6f, 1.6f, 5f),
				PartPose.offsetAndRotation(1.8f, 1.2f, 1f, -0.35f, 0.4f, rz));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** A block of ice around a frozen creature: a cube with crystals growing out of its corners. Centred, one block. */
	static LayerDefinition createIceBlock() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("cube", CubeListBuilder.create().texOffs(0, 0).addBox(-8f, -8f, -8f, 16f, 16f, 16f), PartPose.ZERO);
		root.addOrReplaceChild("c1", CubeListBuilder.create().texOffs(0, 32).addBox(-1.5f, -1.5f, 0f, 3f, 3f, 7f),
				PartPose.offsetAndRotation(6f, 7f, 5f, -0.7f, 0.6f, 0.785f));
		root.addOrReplaceChild("c2", CubeListBuilder.create().texOffs(0, 32).addBox(-1.2f, -1.2f, 0f, 2.4f, 2.4f, 6f),
				PartPose.offsetAndRotation(-6f, 7f, -5f, -0.8f, -2.4f, 0.785f));
		root.addOrReplaceChild("c3", CubeListBuilder.create().texOffs(0, 32).addBox(-1.4f, -1.4f, 0f, 2.8f, 2.8f, 6f),
				PartPose.offsetAndRotation(6.5f, -6f, -6f, 0.6f, 2.3f, 0.785f));
		root.addOrReplaceChild("c4", CubeListBuilder.create().texOffs(0, 32).addBox(-1f, -1f, 0f, 2f, 2f, 5f),
				PartPose.offsetAndRotation(-6.5f, -2f, 6f, 0.2f, -0.7f, 0.785f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** A short length of water along +Z (half a block long at scale 1): links of the whip and of flowing streams. */
	static LayerDefinition createSegment() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("main", CubeListBuilder.create().texOffs(0, 0).addBox(-1.6f, -1.6f, 0f, 3.2f, 3.2f, 8f), PartPose.ZERO);
		root.addOrReplaceChild("skin", CubeListBuilder.create().texOffs(0, 12).addBox(-1.1f, -1.1f, 0.5f, 2.2f, 2.2f, 7f),
				PartPose.rotation(0f, 0f, 0.785f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** A thin string along +Z, one block long at scale 1 (bloodbending). */
	static LayerDefinition createThread() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("main", CubeListBuilder.create().texOffs(0, 0).addBox(-0.3f, -0.3f, 0f, 0.6f, 0.6f, 16f), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	/** Water wrapped around a forearm (Water Whip at rest): three loose rings and a tail hanging from the hand. */
	static LayerDefinition createSleeve() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		for (int i = 0; i < 3; i++) {
			root.addOrReplaceChild("ring" + i, CubeListBuilder.create().texOffs(0, i * 12).addBox(-3f, -1f, -3f, 6f, 2f, 6f),
					PartPose.offsetAndRotation(0f, -2.5f + i * 3f, 0f, 0.25f * (i - 1), 0.6f * i, 0.2f));
		}
		root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(30, 0).addBox(-1f, 0f, -1f, 2f, 7f, 2f),
				PartPose.offsetAndRotation(0.5f, 4f, 0.5f, 0.3f, 0f, 0.2f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	public static WindModel blob() {
		if (blob == null) blob = new WindModel(createBlob().bakeRoot());
		return blob;
	}

	public static WindModel tube() {
		if (tube == null) tube = new WindModel(createTube().bakeRoot());
		return tube;
	}

	public static WindModel waveBody() {
		if (waveBody == null) waveBody = new WindModel(createWaveBody().bakeRoot());
		return waveBody;
	}

	public static WindModel waveFoam() {
		if (waveFoam == null) waveFoam = new WindModel(createWaveFoam().bakeRoot());
		return waveFoam;
	}

	public static WindModel shield() {
		if (shield == null) shield = new WindModel(createShield().bakeRoot());
		return shield;
	}

	public static WindModel spike() {
		if (spike == null) spike = new WindModel(createSpike().bakeRoot());
		return spike;
	}

	public static WindModel iceBlock() {
		if (iceBlock == null) iceBlock = new WindModel(createIceBlock().bakeRoot());
		return iceBlock;
	}

	public static WindModel segment() {
		if (segment == null) segment = new WindModel(createSegment().bakeRoot());
		return segment;
	}

	public static WindModel thread() {
		if (thread == null) thread = new WindModel(createThread().bakeRoot());
		return thread;
	}

	public static WindModel sleeve() {
		if (sleeve == null) sleeve = new WindModel(createSleeve().bakeRoot());
		return sleeve;
	}

	/** Water: see-through, the texture flowing along, lit by the world, tinted by {@code argb}. */
	public static void water(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light, int argb) {
		float t = state.ageInTicks;
		collector.order(1).submitModel(model, state, pose, RenderTypes.breezeWind(WATER, (t * 0.011f) % 1f, (t * 0.023f) % 1f), light,
				OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}

	/** Foam and spray: the white swirl texture streaming along, see-through, lit by the world. */
	public static void foam(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light, int argb) {
		float t = state.ageInTicks;
		collector.order(1).submitModel(model, state, pose, RenderTypes.breezeWind(WindModels.WIND_TEXTURE, (t * 0.04f) % 1f, 0f), light,
				OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}

	/** Ice: see-through, lit by the world. */
	public static void ice(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int light, int argb) {
		collector.order(1).submitModel(model, state, pose, RenderTypes.entityTranslucent(ICE), light, OverlayTexture.NO_OVERLAY, argb, null,
				EntityRenderState.NO_OUTLINE);
	}

	/** Bloodbending strings: a faint red glow running along them. */
	public static void blood(SubmitNodeCollector collector, WindModel model, EntityRenderState state, PoseStack pose, int argb) {
		float t = state.ageInTicks;
		collector.order(2).submitModel(model, state, pose, RenderTypes.energySwirl(BLOOD, (t * 0.05f) % 1f, 0f), WindModels.FULL_BRIGHT,
				OverlayTexture.NO_OVERLAY, argb, null, EntityRenderState.NO_OUTLINE);
	}
}
