package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;

import com.avatarbending.bender.PublicBenderState;

/**
 * Earth on the body, for every viewer, from the bender's public visual flags: Stone Armor (a full suit of hewn rock
 * over the body, modelled in Blender per body part and climbing up from the feet as it forms, darker and cracked as it
 * wears down; decision 118) and Stone Fists (stone gauntlets on both hands). Works for any humanoid model (players and
 * NPC benders).
 */
public class EarthLayers<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	/** Ticks since the wearer's Stone Armor formed (set on the render state by LivingEntityRendererMixin). */
	public static final RenderStateDataKey<Float> ARMOR_AGE = RenderStateDataKey.create(() -> "avatarbending:armor_age");
	private static final float ARMOR_GROW_TICKS = 16f;
	private static final Identifier ROCK = AvatarBending.id("textures/entity/earth/stone_armor_rock.png");
	private static final Identifier ROCK_CRACKED = AvatarBending.id("textures/entity/earth/stone_armor_rock_cracked.png");
	private static final Identifier[] ARMOR_PARTS = {
			AvatarBending.id("models/mesh/stone_armor_head.abm"), AvatarBending.id("models/mesh/stone_armor_body.abm"),
			AvatarBending.id("models/mesh/stone_armor_right_arm.abm"), AvatarBending.id("models/mesh/stone_armor_left_arm.abm"),
			AvatarBending.id("models/mesh/stone_armor_right_leg.abm"), AvatarBending.id("models/mesh/stone_armor_left_leg.abm")};

	public EarthLayers(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub == null) return;
		int armor = pub.visual("earth.stone_armor");
		if (armor != 0) {
			int tint = armor >= 3 ? 0xFFA49A8E : armor == 2 ? 0xFFCFC8BE : 0xFFFFFFFF;
			if (!rockArmor(pose, collector, state, light, armor, tint)) {
				// the old look, when the Blender meshes cannot be read
				collector.order(1).submitModel(EarthModels.armor(), state, pose, RenderTypes.armorCutoutNoCull(EarthModels.STONE_ARMOR), light,
						OverlayTexture.NO_OVERLAY, tint, null, state.outlineColor);
			}
		}
		if (pub.visual("earth.stone_fists") != 0) {
			for (HumanoidArm arm : HumanoidArm.values()) {
				pose.pushPose();
				getParentModel().translateToHand(state, arm, pose);
				pose.translate((arm == HumanoidArm.LEFT ? 1f : -1f) / 16f, 8.5f / 16f, 0f);
				gauntlet(pose, collector, state, light);
				pose.popPose();
			}
		}
	}

	/**
	 * Stone Armor as hewn rock (decision 118): a Blender mesh on each of the wearer's model parts (posed with them, so
	 * it follows every animation), grown in from the feet up over {@code ARMOR_GROW_TICKS} when the armour forms;
	 * darker and cracked as it wears. Returns false when the meshes cannot be read.
	 */
	private boolean rockArmor(PoseStack pose, SubmitNodeCollector collector, S state, int light, int wear, int tint) {
		M model = getParentModel();
		Float age = state.getData(ARMOR_AGE);
		float frame = Math.min(1f, (age == null ? 1e6f : age) / ARMOR_GROW_TICKS) * 8f;
		Identifier texture = wear >= 2 ? ROCK_CRACKED : ROCK;
		ModelPart[] parts = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
		for (int i = 0; i < parts.length; i++) {
			MeshAsset mesh = MeshAsset.get(ARMOR_PARTS[i]);
			if (mesh == null) return false;
			if (!parts[i].visible) continue;
			pose.pushPose();
			parts[i].translateAndRotate(pose);
			// the mesh is written with y up and z forward; a model part has y down and faces -z
			pose.scale(1f, -1f, -1f);
			collector.order(1).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(texture),
					(p, buffer) -> mesh.submit(p, buffer, frame, 0f, 0f, tint, 1f, light));
			pose.popPose();
		}
		return true;
	}

	/** First person: the gauntlet on the visible arm. */
	public static void firstPersonFist(PoseStack pose, SubmitNodeCollector collector, ModelPart arm, boolean right, int light) {
		pose.pushPose();
		arm.translateAndRotate(pose);
		pose.translate((right ? -1f : 1f) / 16f, 8.5f / 16f, 0f);
		gauntlet(pose, collector, new EntityRenderState(), light);
		pose.popPose();
	}

	/**
	 * A stone gauntlet (decision 131: round 22's lumpy rock on the fist looked buggy and wrong): a block of real stone
	 * round the fist, a cobblestone striking face with knuckles on it where the fist leads, and shards of cobblestone
	 * on the back of the hand and the wrist. In the hand's own frame (y runs down the arm to the fist).
	 */
	private static void gauntlet(PoseStack pose, SubmitNodeCollector collector, EntityRenderState state, int light) {
		BlockCubes.Material s = BlockCubes.material(net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), net.minecraft.core.BlockPos.ZERO);
		BlockCubes.Material c = BlockCubes.material(net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), net.minecraft.core.BlockPos.ZERO);
		java.util.List<BlockCubes.Cube> cubes = java.util.List.of(
				// the block round the fist
				new BlockCubes.Cube(-0.17f, -0.17f, -0.17f, 0.34f, 0.37f, 0.34f, s, BlockCubes.ALL),
				// the striking face and its knuckles
				new BlockCubes.Cube(-0.15f, 0.2f, -0.15f, 0.3f, 0.07f, 0.3f, c, BlockCubes.ALL),
				new BlockCubes.Cube(-0.14f, 0.27f, -0.13f, 0.08f, 0.06f, 0.08f, c, BlockCubes.ALL),
				new BlockCubes.Cube(-0.04f, 0.27f, -0.14f, 0.08f, 0.07f, 0.08f, c, BlockCubes.ALL),
				new BlockCubes.Cube(0.06f, 0.27f, -0.12f, 0.08f, 0.05f, 0.08f, c, BlockCubes.ALL),
				// shards on the back of the hand and round the wrist
				new BlockCubes.Cube(-0.08f, -0.08f, 0.15f, 0.14f, 0.16f, 0.07f, c, BlockCubes.ALL),
				new BlockCubes.Cube(0.15f, -0.12f, -0.05f, 0.07f, 0.13f, 0.12f, c, BlockCubes.ALL),
				new BlockCubes.Cube(-0.22f, -0.04f, -0.02f, 0.07f, 0.11f, 0.1f, c, BlockCubes.ALL),
				new BlockCubes.Cube(-0.13f, -0.25f, -0.13f, 0.26f, 0.09f, 0.26f, c, BlockCubes.ALL));
		BlockCubes.submit(collector, pose, cubes, light);
	}

}
