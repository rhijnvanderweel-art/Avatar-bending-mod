package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import com.avatarbending.AvatarBending;
import com.avatarbending.entity.SpiritFish;

/**
 * Tui and La: a box-model koi (body, head, tail with a fin that swings behind it, a dorsal fin and two side fins)
 * swimming in a circle. The oasis fish are drawn normally, lit by the world. The Spirit World fish glow and are
 * see-through: drawn emissive and half transparent, with a faint larger halo around them.
 */
public class SpiritFishRenderer extends EntityRenderer<SpiritFish, SpiritFishRenderer.State> {
	private static final Identifier TUI = AvatarBending.id("textures/entity/spirit/tui.png");
	private static final Identifier LA = AvatarBending.id("textures/entity/spirit/la.png");

	public static class State extends EntityRenderState {
		int variant;
		boolean spirit;
		float yaw;
		int seed;
	}

	/** The koi; model space like vanilla mobs (y down, nose towards -z), 16 units per block. */
	static final class FishModel extends EntityModel<EntityRenderState> {
		private final ModelPart body;
		private final ModelPart tail;
		private final ModelPart tailFin;
		private final ModelPart finLeft;
		private final ModelPart finRight;

		FishModel(ModelPart root) {
			super(root, RenderTypes::entityCutout);
			this.body = root.getChild("body");
			this.tail = body.getChild("tail");
			this.tailFin = tail.getChild("tail_fin");
			this.finLeft = body.getChild("fin_left");
			this.finRight = body.getChild("fin_right");
		}

		@Override
		public void setupAnim(EntityRenderState state) {
			super.setupAnim(state);
			float t = state.ageInTicks * 0.32f;
			body.yRot = Mth.sin(t + 1.2f) * 0.07f;
			tail.yRot = Mth.sin(t) * 0.42f;
			tailFin.yRot = Mth.sin(t - 0.9f) * 0.5f;
			finLeft.zRot = -0.25f + Mth.sin(t * 0.8f) * 0.25f;
			finRight.zRot = 0.25f - Mth.sin(t * 0.8f) * 0.25f;
		}
	}

	static LayerDefinition createModel() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-2f, -1.5f, -4f, 4f, 3f, 8f),
				PartPose.ZERO);
		body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 11).addBox(-1.5f, -1.5f, -3f, 3f, 3f, 3f),
				PartPose.offset(0f, 0.2f, -4f));
		body.addOrReplaceChild("dorsal", CubeListBuilder.create().texOffs(20, 11).addBox(0f, -2f, -2f, 0f, 2f, 4f),
				PartPose.offset(0f, -1.5f, 0f));
		body.addOrReplaceChild("fin_left", CubeListBuilder.create().texOffs(20, 17).addBox(0f, 0f, -1f, 3f, 0f, 2f),
				PartPose.offset(2f, 1f, -2f));
		body.addOrReplaceChild("fin_right", CubeListBuilder.create().texOffs(20, 17).addBox(-3f, 0f, -1f, 3f, 0f, 2f),
				PartPose.offset(-2f, 1f, -2f));
		PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 17).addBox(-1f, -1f, 0f, 2f, 2f, 4f),
				PartPose.offset(0f, 0f, 4f));
		tail.addOrReplaceChild("tail_fin", CubeListBuilder.create().texOffs(12, 11).addBox(0f, -2.5f, 0f, 0f, 5f, 4f),
				PartPose.offset(0f, 0f, 3.5f));
		return LayerDefinition.create(mesh, 32, 32);
	}

	private final FishModel model;

	public SpiritFishRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new FishModel(createModel().bakeRoot());
		this.shadowRadius = 0f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SpiritFish entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.variant = entity.variant();
		state.spirit = entity.spirit();
		state.yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		state.seed = entity.getId();
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		Identifier texture = s.variant == SpiritFish.LA ? LA : TUI;
		pose.pushPose();
		pose.translate(0f, 0.18f, 0f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(180f - s.yaw));
		// a slow roll as it turns along the circle
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(Mth.sin(s.ageInTicks * 0.05f + s.seed) * 6f));
		pose.scale(-1f, -1f, 1f);
		if (s.spirit) {
			float pulse = 0.85f + 0.15f * Mth.sin(s.ageInTicks * 0.12f + s.seed);
			int core = ((int) (175 * pulse) << 24) | 0xFFFFFF;
			collector.order(1).submitModel(model, s, pose, RenderTypes.entityTranslucentEmissive(texture), WindModels.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, core, null, EntityRenderState.NO_OUTLINE);
			pose.scale(1.18f, 1.25f, 1.12f);
			int halo = ((int) (70 * pulse) << 24) | (s.variant == SpiritFish.LA ? 0x7A8CFF : 0xBFE6FF);
			collector.order(2).submitModel(model, s, pose, RenderTypes.entityTranslucentEmissive(texture), WindModels.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, halo, null, EntityRenderState.NO_OUTLINE);
		} else {
			collector.order(0).submitModel(model, s, pose, RenderTypes.entityCutout(texture), s.lightCoords, OverlayTexture.NO_OVERLAY, -1,
					null, EntityRenderState.NO_OUTLINE);
		}
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
